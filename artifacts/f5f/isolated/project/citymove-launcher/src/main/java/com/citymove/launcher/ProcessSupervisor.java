package com.citymove.launcher;

import com.citymove.common.config.AppConfig;
import com.citymove.common.messaging.JmsJndiConnection;
import com.citymove.corba.AdminService;
import com.citymove.corba.AdminServiceHelper;
import com.citymove.corba.BusDTO;
import com.citymove.server.CityMoveIntegratedServer;
import com.citymove.simulator.SimulatorDashboard;
import com.citymove.clients.admin.AdminDashboard;
import com.citymove.clients.control.ControlDashboard;
import com.citymove.clients.passenger.PassengerDashboard;

import javax.jms.Destination;
import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;
import org.omg.CORBA.ORB;
import org.omg.CosNaming.NamingContextExt;
import org.omg.CosNaming.NamingContextExtHelper;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Owns only direct child processes launched here; listeners and applications found before launch are external. */
public final class ProcessSupervisor implements AutoCloseable {
    private static final Path REQUIRED_JDK_HOME=Paths.get("C:\\Program Files\\Java\\jdk1.8.0_202");
    private static final String CORBA_SERVER_HOST_PROPERTY="-Dcom.sun.CORBA.ORBServerHost=127.0.0.1";
    public enum Component {
        ACTIVEMQ("ActiveMQ", "61616", "org.apache.activemq.console.Main", false),
        ORBD("ORBD / CORBA", "1050", "orbd.exe", false),
        SERVER("Integrated Server", "1050 + 9090", CityMoveIntegratedServer.class.getName(), false),
        SIMULATOR("Simulator", "CORBA + TCP 9090", SimulatorDashboard.class.getName(), true),
        ADMINISTRATION("Administration", "CORBA 1050", AdminDashboard.class.getName(), true),
        CONTROL_CENTER("Control Center", "CORBA 1050 + JMS", ControlDashboard.class.getName(), true),
        PASSENGER("Passenger", "CORBA 1050 + JMS", PassengerDashboard.class.getName(), true);

        private final String label;
        private final String ports;
        private final String signature;
        private final boolean application;
        Component(String label, String ports, String signature, boolean application) {
            this.label=label; this.ports=ports; this.signature=signature; this.application=application;
        }
        public String getLabel(){return label;}
        public String getPorts(){return ports;}
        boolean isApplication(){return application;}
        String signature(){return signature;}
    }

    enum StopOutcome { ALREADY_STOPPED, EXITED_NATURALLY, TERMINATED_BY_DESTROY, TERMINATED_FORCIBLY, STILL_RUNNING, REFUSED_UNVERIFIED }

    public interface Listener {
        void onSnapshot(Snapshot snapshot);
        void onLog(String line);
    }

    /** Narrow test seam; production construction keeps the Windows service runtime unchanged. */
    interface RuntimeAdapter {
        WindowsProcessInspector.Inventory inventory();
        boolean verifyManaged(ManagedProcess managed, WindowsProcessInspector.Inventory inventory);
        void onLaunched(ManagedProcess managed);
        void onStopped(ManagedProcess managed);
        boolean isPortOpen(Component component);
        boolean canLaunch(Component component, ComponentStatus status, WindowsProcessInspector.Inventory inventory);
        List<String> commandFor(Component component) throws IOException;
        boolean isHealthy(Component component, ManagedProcess managed, WindowsProcessInspector.Inventory inventory);
        long gracefulStopTimeoutMillis(Component component);
    }

    public static final class ComponentStatus {
        public final Component component;
        public final String state;
        public final String management;
        public final String pid;
        public final String checkedAt;
        public final String detail;
        public final boolean canStart;
        public final boolean canStop;
        ComponentStatus(Component component,String state,String management,String pid,String checkedAt,
                        String detail,boolean canStart,boolean canStop){
            this.component=component;this.state=state;this.management=management;this.pid=pid;
            this.checkedAt=checkedAt;this.detail=detail;this.canStart=canStart;this.canStop=canStop;
        }
    }

    public static final class Snapshot {
        public final Map<Component,ComponentStatus> components;
        public final String globalState;
        public final String checkedAt;
        Snapshot(Map<Component,ComponentStatus> components,String globalState,String checkedAt){
            this.components=Collections.unmodifiableMap(new EnumMap<Component,ComponentStatus>(components));
            this.globalState=globalState;this.checkedAt=checkedAt;
        }
        public ComponentStatus get(Component component){return components.get(component);}
    }

    private static final int PROBE_TIMEOUT_MILLIS=450;
    private static final String TOKEN_PROPERTY="citymove.launcher.token";
    private static final List<Component> START_ORDER=Collections.unmodifiableList(Arrays.asList(
            Component.ACTIVEMQ,Component.ORBD,Component.SERVER,Component.SIMULATOR,
            Component.ADMINISTRATION,Component.CONTROL_CENTER,Component.PASSENGER));
    private static final List<Component> STOP_ORDER;
    static { List<Component> reverse=new ArrayList<Component>(START_ORDER);Collections.reverse(reverse);STOP_ORDER=Collections.unmodifiableList(reverse); }

    private final ExecutorService operations=Executors.newSingleThreadExecutor(r->daemon(r,"citymove-launcher-operations"));
    private final ScheduledExecutorService monitor=Executors.newSingleThreadScheduledExecutor(r->daemon(r,"citymove-launcher-monitor"));
    private final Map<String,ManagedProcess> ownedProcesses=new ConcurrentHashMap<String,ManagedProcess>();
    private final Map<Component,String> lastErrors=new ConcurrentHashMap<Component,String>();
    private final WindowsProcessInspector inspector=new WindowsProcessInspector();
    private final Path projectRoot;
    private final Path logsDirectory;
    private final RuntimeAdapter runtimeAdapter;
    private final String launcherJavaVersion;
    private volatile Listener listener;
    private volatile Snapshot latestSnapshot;
    private volatile boolean closed;

    public ProcessSupervisor(){
        this(null,System.getProperty("java.version"));
    }

    ProcessSupervisor(RuntimeAdapter runtimeAdapter){
        this(runtimeAdapter,System.getProperty("java.version"));
    }

    ProcessSupervisor(RuntimeAdapter runtimeAdapter,String launcherJavaVersion){
        this.runtimeAdapter=runtimeAdapter;
        this.launcherJavaVersion=launcherJavaVersion;
        projectRoot=findProjectRoot();
        Path root=projectRoot==null?Paths.get(System.getProperty("user.dir")):projectRoot;
        logsDirectory=root.resolve("artifacts").resolve("f5d_f5e").resolve("logs");
        monitor.scheduleWithFixedDelay(this::refreshAndPublish,0L,2500L,TimeUnit.MILLISECONDS);
    }

    public void setListener(Listener listener){this.listener=listener;Snapshot current=latestSnapshot;if(current!=null)listener.onSnapshot(current);}
    public CompletableFuture<Snapshot> inspect(){return CompletableFuture.supplyAsync(()->{Snapshot value=latestSnapshot;return value==null?createSnapshot(inspectInventory()):value;},operations);}
    public CompletableFuture<String> startAll(){return submit(this::startAllNow);}
    public CompletableFuture<String> stopManagedServices(){return submit(this::stopManagedNow);}
    public CompletableFuture<String> start(Component component){return submit(()->startNow(component));}
    public CompletableFuture<String> stop(Component component){return submit(()->stopNow(component));}

    public CompletableFuture<String> openLogs(){
        return submit(()->{
            Files.createDirectories(logsDirectory);
            if(!java.awt.Desktop.isDesktopSupported())throw new IOException("L’ouverture du dossier de logs n’est pas prise en charge.");
            java.awt.Desktop.getDesktop().open(logsDirectory.toFile());
            return "Dossier de logs ouvert : "+logsDirectory;
        });
    }

    public Path getLogsDirectory(){return logsDirectory;}
    public static List<Component> startOrder(){return START_ORDER;}
    public static List<Component> stopOrder(){return STOP_ORDER;}
    static boolean canStop(ComponentStatus status){return status!=null&&status.canStop&&"MANAGED".equals(status.management);}
    static boolean shouldLaunch(ComponentStatus status,Component component,WindowsProcessInspector.Inventory inventory){
        if(status!=null&&"RUNNING".equals(status.state))return false;
        if(status!=null&&status.management.startsWith("EXTERNAL"))return false;
        int port=componentPort(component);
        return port==0||inventory.listeners(port).isEmpty()&&!isPortOpen(port);
    }

    static List<String> applicationMainClasses(){
        return Arrays.asList(SimulatorDashboard.class.getName(),AdminDashboard.class.getName(),
                ControlDashboard.class.getName(),PassengerDashboard.class.getName());
    }

    ManagedProcess startOwnedProcess(String key,List<String> command)throws IOException{
        String token=UUID.randomUUID().toString();List<String> tracked=new ArrayList<String>(command);
        if(tracked.get(0).toLowerCase(Locale.ROOT).endsWith("java.exe"))tracked.add(1,"-D"+TOKEN_PROPERTY+"="+token);
        Process process=new ProcessBuilder(tracked).redirectErrorStream(true).start();
        String signature=tracked.get(tracked.size()-1);ManagedProcess managed=new ManagedProcess(process,null,token,tracked,signature,System.currentTimeMillis());
        ownedProcesses.put(key,managed);Thread reader=daemon(()->captureOutput(key,managed,logsDirectory.resolve("test-"+key+".log")),"citymove-test-output-"+key);reader.start();return managed;
    }

    StopOutcome stopOwnedProcess(String key,boolean sendStopCommand,long timeoutMillis)throws InterruptedException{
        ManagedProcess managed=ownedProcesses.get(key);if(managed==null||!managed.isAlive())return StopOutcome.ALREADY_STOPPED;
        if(!verifyManaged(managed,inspectInventory()))return StopOutcome.REFUSED_UNVERIFIED;
        if(sendStopCommand){writeStopLine(managed);if(managed.waitFor(timeoutMillis))return StopOutcome.EXITED_NATURALLY;}
        if(!verifyManaged(managed,inspectInventory()))return StopOutcome.REFUSED_UNVERIFIED;
        managed.process.destroy();if(managed.waitFor(1500L))return StopOutcome.TERMINATED_BY_DESTROY;
        if(!verifyManaged(managed,inspectInventory()))return StopOutcome.REFUSED_UNVERIFIED;
        managed.process.destroyForcibly();if(managed.waitFor(1500L))return StopOutcome.TERMINATED_FORCIBLY;
        return StopOutcome.STILL_RUNNING;
    }

    private CompletableFuture<String> submit(CheckedOperation operation){
        CompletableFuture<String> result=new CompletableFuture<String>();
        if(closed){result.completeExceptionally(new IllegalStateException("Le Launcher est fermé."));return result;}
        operations.execute(()->{
            try{String message=operation.run();result.complete(message);}
            catch(Throwable failure){result.completeExceptionally(failure);log("ERROR : "+usefulMessage(failure));}
            finally{refreshAndPublish();}
        });
        return result;
    }

    private String startAllNow()throws Exception{
        Java8RuntimeGuard.requireCompatible(launcherJavaVersion);
        List<String> results=new ArrayList<String>();
        Set<Component> newlyManaged=new LinkedHashSet<Component>();
        for(Component component:START_ORDER){
            ManagedProcess before=ownedProcesses.get(component.name());
            String result;
            try {
                result=startNow(component);results.add(result);log(result);
            } catch (Exception failure) {
                trackNewManaged(component,before,newlyManaged);
                String message="Start All suspendu à "+component.getLabel()+" : "+usefulMessage(failure);
                results.add(message);rollbackStarted(newlyManaged,results);break;
            }
            trackNewManaged(component,before,newlyManaged);
            ComponentStatus status=createSnapshot(inspectInventory()).get(component);
            if(status==null||!"RUNNING".equals(status.state)){
                String message="Start All suspendu à "+component.getLabel()+" : "+(status==null?result:status.detail);
                results.add(message);rollbackStarted(newlyManaged,results);break;
            }
        }
        return String.join(" ",results);
    }

    private void trackNewManaged(Component component,ManagedProcess before,Set<Component> started){
        ManagedProcess current=ownedProcesses.get(component.name());
        if(current!=null&&current!=before)started.add(component);
    }

    private void rollbackStarted(Set<Component> started,List<String> results){
        for(Component component:STOP_ORDER)if(started.contains(component)){
            try{String result=stopNow(component);results.add("Rollback · "+result);log("Rollback · "+result);}
            catch(Exception failure){String result="Rollback · "+component.getLabel()+" : "+usefulMessage(failure);results.add(result);log(result);}
        }
    }

    private String startNow(Component component)throws Exception{
        Java8RuntimeGuard.requireCompatible(launcherJavaVersion);
        if(component==null)throw new IllegalArgumentException("Choisissez un composant.");
        WindowsProcessInspector.Inventory inventory=inspectInventory();
        ComponentStatus before=createSnapshot(inventory).get(component);
        if(before!=null&&"RUNNING".equals(before.state))return component.getLabel()+" déjà actif · "+before.management+" · PID "+before.pid+". Aucun doublon lancé.";
        boolean launchAllowed=runtimeAdapter==null?shouldLaunch(before,component,inventory)
                :runtimeAdapter.canLaunch(component,before,inventory);
        if(!launchAllowed)throw new IOException(component.getLabel()+" est déjà occupé ou son propriétaire n’est pas vérifié; aucun doublon lancé.");
        checkDependencies(component,createSnapshot(inventory));
        lastErrors.remove(component);
        String key=component.name();
        List<String> command=commandFor(component);
        String result=launchOwned(key,component,command);
        if(!awaitReady(component,18000L)){
            lastErrors.put(component,"Le composant n’a pas confirmé sa disponibilité avant expiration.");
            throw new IOException(component.getLabel()+" non prêt après démarrage. "+latestOutput(key));
        }
        String success=component.getLabel()+" prêt · démarré par ce Launcher · PID "+managedPid(key)+".";
        log(success);return result+" "+success;
    }

    private void checkDependencies(Component component,Snapshot current)throws IOException{
        if(component==Component.ACTIVEMQ||component==Component.ORBD)return;
        if(!isRunning(current,Component.ORBD))throw new IOException("ORBD/CORBA n’est pas disponible; "+component.getLabel()+" n’a pas été lancé.");
        if(component==Component.SERVER&&!isRunning(current,Component.ACTIVEMQ))throw new IOException("ActiveMQ/JMS n’est pas disponible; le serveur n’a pas été lancé.");
        if(component!=Component.SERVER&&!isRunning(current,Component.SERVER))throw new IOException("Le serveur intégré n’est pas disponible; "+component.getLabel()+" n’a pas été lancé.");
        if(component!=Component.SIMULATOR&&!isRunning(current,Component.ACTIVEMQ))throw new IOException("ActiveMQ/JMS n’est pas disponible; "+component.getLabel()+" n’a pas été lancé.");
    }

    private String stopManagedNow()throws Exception{
        List<String> results=new ArrayList<String>();
        for(Component component:STOP_ORDER){
            String result=stopNow(component);if(result!=null&&!result.isEmpty()){results.add(result);log(result);}
        }
        return results.isEmpty()?"Aucun composant géré par ce Launcher n’est actif.":String.join(" ",results);
    }

    private String stopNow(Component component)throws Exception{
        if(component==null)throw new IllegalArgumentException("Choisissez un composant.");
        String key=component.name();ManagedProcess managed=ownedProcesses.get(key);
        if(managed==null)return component.getLabel()+" est externe ou non géré; aucun arrêt demandé.";
        WindowsProcessInspector.Inventory fresh=inspectInventory();
        if(!managed.isAlive()){
            ownedProcesses.remove(key,managed);if(runtimeAdapter!=null)runtimeAdapter.onStopped(managed);return component.getLabel()+" s’est déjà arrêté.";
        }
        if(!verifyManaged(managed,fresh)){
            lastErrors.put(component,"Identité PID/commande non vérifiée; arrêt refusé.");
            return component.getLabel()+" · arrêt refusé : identité du processus non vérifiée.";
        }
        managed.stopping=true;
        log("Arrêt demandé : "+component.getLabel()+" · PID "+managed.pid+" · identité vérifiée.");
        StopOutcome outcome=stopOwnedProcess(key,component);
        if(outcome==StopOutcome.REFUSED_UNVERIFIED){lastErrors.put(component,"Identité du processus non vérifiée après délai; arrêt abandonné.");return component.getLabel()+" · arrêt interrompu, identité non vérifiée.";}
        if(outcome==StopOutcome.STILL_RUNNING){lastErrors.put(component,"Le processus géré est toujours actif après les tentatives d’arrêt.");return component.getLabel()+" · processus toujours actif.";}
        ownedProcesses.remove(key,managed);lastErrors.remove(component);
        if(runtimeAdapter!=null)runtimeAdapter.onStopped(managed);
        String message=component.getLabel()+" arrêté · "+outcome+" · PID "+managed.pid+".";log("Arrêt confirmé : "+message);return message;
    }

    private StopOutcome stopOwnedProcess(String key,Component component)throws Exception{
        ManagedProcess managed=ownedProcesses.get(key);if(managed==null||!managed.isAlive())return StopOutcome.ALREADY_STOPPED;
        if(!verifyManaged(managed,inspectInventory()))return StopOutcome.REFUSED_UNVERIFIED;
        if(runtimeAdapter!=null){writeStopLine(managed);if(managed.waitFor(runtimeAdapter.gracefulStopTimeoutMillis(component)))return StopOutcome.EXITED_NATURALLY;}
        else if(component==Component.SERVER){writeStopLine(managed);if(managed.waitFor(8000L))return StopOutcome.EXITED_NATURALLY;}
        else if(component==Component.ACTIVEMQ){
            if(managed.pid==null)return StopOutcome.REFUSED_UNVERIFIED;
            List<String> stopCommand=activemqStopCommand(managed.pid.intValue());
            Process stop= new ProcessBuilder(stopCommand).directory(activeMqHome().toFile()).redirectErrorStream(true).start();
            String output=readUtility(stop,10000L);
            log("[ActiveMQ stop] "+output.trim());
            if(managed.waitFor(8000L))return StopOutcome.EXITED_NATURALLY;
        }else if(component.isApplication()){
            if(managed.pid==null||!inspector.requestWindowClose(managed.pid.intValue(),managed.token))return StopOutcome.REFUSED_UNVERIFIED;
            if(managed.waitFor(5000L))return StopOutcome.EXITED_NATURALLY;
        }else if(component==Component.ORBD){
            writeStopLine(managed);if(managed.waitFor(1500L))return StopOutcome.EXITED_NATURALLY;
        }
        if(!verifyManaged(managed,inspectInventory()))return StopOutcome.REFUSED_UNVERIFIED;
        managed.process.destroy();if(managed.waitFor(2000L))return StopOutcome.TERMINATED_BY_DESTROY;
        if(!verifyManaged(managed,inspectInventory()))return StopOutcome.REFUSED_UNVERIFIED;
        managed.process.destroyForcibly();if(managed.waitFor(2000L))return StopOutcome.TERMINATED_FORCIBLY;
        return StopOutcome.STILL_RUNNING;
    }

    private static void writeStopLine(ManagedProcess process){
        try{process.process.getOutputStream().write("stop\n".getBytes(StandardCharsets.UTF_8));process.process.getOutputStream().flush();}
        catch(IOException ignored){ }
    }

    private String launchOwned(String key,Component component,List<String> command)throws IOException{
        ManagedProcess old=ownedProcesses.get(key);if(old!=null&&old.isAlive())return component.getLabel()+" déjà géré par ce Launcher.";
        String token=UUID.randomUUID().toString();List<String> tracked=withManagedToken(command,token);
        ProcessBuilder builder=new ProcessBuilder(tracked).redirectErrorStream(true);
        if(projectRoot!=null)builder.directory(projectRoot.toFile());
        if(component==Component.ACTIVEMQ){
            Path home=activeMqHome();builder.directory(home.toFile());
            builder.environment().put("ACTIVEMQ_HOME",home.toString());builder.environment().put("ACTIVEMQ_BASE",home.toString());
            builder.environment().put("ACTIVEMQ_CONF",home.resolve("conf").toString());builder.environment().put("ACTIVEMQ_DATA",home.resolve("data").toString());
            builder.environment().put("JAVA_HOME",jdkHome().toString());
        }
        Process process=builder.start();
        String identitySignature=component==Component.ACTIVEMQ?"activemq.jar":component.signature();
        ManagedProcess managed=new ManagedProcess(process,component,token,tracked,identitySignature,System.currentTimeMillis());
        ownedProcesses.put(key,managed);
        if(runtimeAdapter!=null)runtimeAdapter.onLaunched(managed);
        Path logPath=logsDirectory.resolve(component.name().toLowerCase(Locale.ROOT)+"-"+System.currentTimeMillis()+".log");
        Thread outputReader=daemon(()->captureOutput(key,managed,logPath),"citymove-output-"+key);outputReader.start();
        Thread watcher=daemon(()->{try{process.waitFor();log(component.getLabel()+" exited · PID "+managed.pid+" · code "+process.exitValue()+".");}
            catch(InterruptedException ex){Thread.currentThread().interrupt();}refreshAndPublish();},"citymove-watch-"+key);watcher.start();
        log("Démarrage demandé · "+component.getLabel()+" · commande : "+String.join(" ",tracked));
        return "Commande lancée; contrôle de disponibilité en cours.";
    }

    static List<String> withManagedToken(List<String> command,String token){
        List<String> tracked=new ArrayList<String>(command);
        if(tracked.get(0).toLowerCase(Locale.ROOT).endsWith("java.exe"))tracked.add(1,"-D"+TOKEN_PROPERTY+"="+token);
        else if(tracked.get(0).toLowerCase(Locale.ROOT).endsWith("orbd.exe"))tracked.add(1,"-J-D"+TOKEN_PROPERTY+"="+token);
        return tracked;
    }

    List<String> commandFor(Component component)throws IOException{
        if(runtimeAdapter!=null)return runtimeAdapter.commandFor(component);
        if(component==Component.ACTIVEMQ){
            Path home=activeMqHome(),conf=home.resolve("conf"),data=home.resolve("data");
            List<String> command=new ArrayList<String>();command.add(javaExecutable());
            command.add("-Xms256m");command.add("-Xmx768m");
            command.add("-Djava.util.logging.config.file=logging.properties");command.add("-Djava.security.auth.login.config="+conf.resolve("login.config"));
            command.add("-Dactivemq.classpath="+conf+File.pathSeparator+home.resolve("conf"));command.add("-Dactivemq.home="+home);
            command.add("-Dactivemq.base="+home);command.add("-Dactivemq.conf="+conf);command.add("-Dactivemq.data="+data);
            command.add("-Djava.io.tmpdir="+data.resolve("tmp"));command.add("-jar");command.add(home.resolve("bin").resolve("activemq.jar").toString());command.add("start");
            return command;
        }
        if(component==Component.ORBD)return Arrays.asList(jdkTool("orbd.exe"),"-port","1049","-ORBInitialHost",AppConfig.ORBD_HOST,
                "-ORBInitialPort",String.valueOf(AppConfig.ORBD_PORT),"-J-Dcom.sun.CORBA.ORBServerHost=127.0.0.1");
        if(component==Component.SERVER)return javaCommand(CityMoveIntegratedServer.class.getName(),
                new String[]{AppConfig.ORBD_HOST,String.valueOf(AppConfig.ORBD_PORT),String.valueOf(AppConfig.TCP_SERVER_PORT),AppConfig.TCP_SERVER_BIND_ADDRESS},
                Collections.singletonList(CORBA_SERVER_HOST_PROPERTY));
        Class<?> main=applicationClass(component);return javaCommand(main.getName());
    }

    private List<String> javaCommand(String main,String...args)throws IOException{
        return javaCommand(main,args,Collections.<String>emptyList());
    }

    private List<String> javaCommand(String main,String[] args,List<String> jvmProperties)throws IOException{
        List<String> command=new ArrayList<String>();command.add(javaExecutable());command.add("-Xms32m");command.add("-Xmx768m");
        command.addAll(jvmProperties);
        command.add("-Djava.naming.provider.url="+AppConfig.ACTIVEMQ_BROKER_URL);command.add("-cp");command.add(runtimeClasspath());command.add(main);
        command.addAll(Arrays.asList(args));return command;
    }

    private boolean awaitReady(Component component,long timeoutMillis)throws Exception{
        long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while(System.nanoTime()<deadline){
            ManagedProcess managed=ownedProcesses.get(component.name());if(managed==null||!managed.isAlive())return false;
            WindowsProcessInspector.Inventory inventory=inspectInventory();
            if(!verifyManaged(managed,inventory)){Thread.sleep(250L);continue;}
            if(isHealthy(component,inventory))return true;
            Thread.sleep(250L);
        }
        return false;
    }

    private boolean isHealthy(Component component,WindowsProcessInspector.Inventory inventory){
        try{
            if(runtimeAdapter!=null)return runtimeAdapter.isHealthy(component,ownedProcesses.get(component.name()),inventory);
            switch(component){
                case ACTIVEMQ:
                    if(!isPortOpen(brokerPort()))return false;
                    try(JmsJndiConnection jms=new JmsJndiConnection()){
                        Destination destination=jms.lookupDestination(AppConfig.JNDI_ALERTS_TOPIC);
                        if(destination==null)return false;jms.connection();return true;
                    }
                case ORBD:
                    if(!isPortOpen(AppConfig.ORBD_PORT))return false;
                    ORB namingOrb=ORB.init(new String[]{"-ORBInitialHost",AppConfig.ORBD_HOST,"-ORBInitialPort",String.valueOf(AppConfig.ORBD_PORT)},null);
                    try{namingOrb.resolve_initial_references("NameService");return true;}finally{namingOrb.destroy();}
                case SERVER:
                    if(!isPortOpen(AppConfig.TCP_SERVER_PORT)||!isPortOpen(AppConfig.ORBD_PORT))return false;
                    ORB serverOrb=ORB.init(new String[]{"-ORBInitialHost",AppConfig.ORBD_HOST,"-ORBInitialPort",String.valueOf(AppConfig.ORBD_PORT)},null);
                    try{
                        NamingContextExt naming=NamingContextExtHelper.narrow(serverOrb.resolve_initial_references("NameService"));
                        AdminService admin=AdminServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_ADMIN_SERVICE));
                        BusDTO[] buses=admin.listAllBuses();return buses!=null;
                    }finally{serverOrb.destroy();}
                case SIMULATOR:case ADMINISTRATION:case CONTROL_CENTER:case PASSENGER:
                    return true;
                default:return false;
            }
        }catch(Exception failure){return false;}
    }

    private Snapshot createSnapshot(WindowsProcessInspector.Inventory inventory){
        EnumMap<Component,ComponentStatus> statuses=new EnumMap<Component,ComponentStatus>(Component.class);
        String checked=now();
        for(Component component:Component.values())statuses.put(component,status(component,inventory,checked));
        int running=0,errors=0;for(ComponentStatus status:statuses.values()){if("RUNNING".equals(status.state))running++;if("ERROR".equals(status.state))errors++;}
        String global=errors>0?"ERROR":"RUNNING".equals(statuses.get(Component.SERVER).state)?"RUNNING":running>0?"PARTIAL":"STOPPED";
        return new Snapshot(statuses,global,checked);
    }

    private ComponentStatus status(Component component,WindowsProcessInspector.Inventory inventory,String checked){
        ManagedProcess managed=ownedProcesses.get(component.name());
        WindowsProcessInspector.ProcessRecord verified=managed==null?null:verifyManaged(managed,inventory)?managed.record: null;
        boolean healthy=component.isApplication()?verified!=null:isHealthy(component,inventory);
        if(verified!=null){
            if(healthy)return new ComponentStatus(component,"RUNNING","MANAGED",String.valueOf(verified.pid),checked,managedDetail(component),false,true);
            if(managed.isAlive())return new ComponentStatus(component,"STARTING","MANAGED",String.valueOf(verified.pid),checked,
                    lastErrors.getOrDefault(component,"Processus actif; disponibilité fonctionnelle en attente."),false,true);
        }
        WindowsProcessInspector.ProcessRecord external=findExternalProcess(component,inventory);
        int port=componentPort(component);
        boolean listening=port>0&&((runtimeAdapter==null&&isPortOpen(port))
                ||(runtimeAdapter!=null&&runtimeAdapter.isPortOpen(component))||!inventory.listeners(port).isEmpty());
        if(healthy||external!=null||listening){
            String pid=external==null?listenerPid(component,inventory):String.valueOf(external.pid);
            String management="EXTERNAL / NON GÉRÉ";
            if(component.isApplication()&&external!=null){
                return new ComponentStatus(component,"RUNNING",management,pid,checked,
                        externalDetail(component),false,false);
            }
            if(healthy)return new ComponentStatus(component,"RUNNING",management,pid,checked,externalDetail(component),false,false);
            String detail=lastErrors.getOrDefault(component,component.getLabel()+" détecté, mais son contrôle de disponibilité a échoué.");
            return new ComponentStatus(component,"ERROR",management,pid,checked,detail,false,false);
        }
        String error=lastErrors.get(component);
        if(managed!=null&&managed.isAlive())return new ComponentStatus(component,"ERROR","IDENTITÉ NON VÉRIFIÉE",managed.pid==null?"—":String.valueOf(managed.pid),checked,
                "Le processus a été lancé ici, mais PID/commande/heure de création n’ont pas pu être confirmés. Arrêt désactivé.",false,false);
        return new ComponentStatus(component,error==null?"STOPPED":"ERROR","—","—",checked,error==null?"Aucun processus détecté.":error,error==null||port==0||!listening,false);
    }

    private String managedDetail(Component component){
        switch(component){case ACTIVEMQ:return "Connexion JNDI/JMS confirmée; destination CityMoveAlerts résolue.";
            case ORBD:return "Naming Service CORBA résolu sur 1050.";
            case SERVER:return "TCP 9090 à l’écoute et AdminService CORBA répond.";
            default:return "Processus géré confirmé; l’état interne de l’interface n’est pas exposé.";}
    }

    private String externalDetail(Component component){
        switch(component){case ACTIVEMQ:return "Broker externe; connexion JNDI/JMS et CityMoveAlerts confirmées. Le Launcher ne l’arrêtera pas.";
            case ORBD:return "ORBD externe; NameService répond. Le Launcher ne l’arrêtera pas.";
            case SERVER:return "Serveur externe; TCP 9090 et AdminService CORBA répondent. Le Launcher ne l’arrêtera pas.";
            case SIMULATOR:return "Processus Simulator externe détecté; l’état de connexion et de simulation interne n’est pas exposé. Le Launcher ne l’arrêtera pas.";
            default:return "Dashboard externe détecté. Le Launcher ne démarrera pas de doublon et ne l’arrêtera pas.";}
    }

    private WindowsProcessInspector.ProcessRecord findExternalProcess(Component component,WindowsProcessInspector.Inventory inventory){
        for(WindowsProcessInspector.ProcessRecord record:inventory.processes.values()){
            if(isMatchingProcess(component,record.commandLine,record.name)){
                ManagedProcess managed=ownedProcesses.get(component.name());if(managed==null||!verifyManaged(managed,inventory))return record;
            }
        }
        for(Integer pid:inventory.listeners(componentPort(component))){WindowsProcessInspector.ProcessRecord record=inventory.process(pid);
            if(record!=null)return record;}
        return null;
    }

    static boolean isMatchingProcess(Component component,String commandLine,String processName){
        if(commandLine==null||processName==null)return false;
        String command=commandLine.toLowerCase(Locale.ROOT),name=processName.toLowerCase(Locale.ROOT);
        if(component==Component.ACTIVEMQ)return command.contains("activemq.jar")&&(command.contains(" start")||command.contains(" console"));
        if(component==Component.ORBD)return name.equals("orbd.exe")&&command.contains("-orbinitialport")&&command.contains(String.valueOf(AppConfig.ORBD_PORT));
        return command.contains(component.signature().toLowerCase(Locale.ROOT))
                ||command.contains("-dexec.mainclass="+component.signature().toLowerCase(Locale.ROOT));
    }

    private static String listenerPid(Component component,WindowsProcessInspector.Inventory inventory){
        int port=componentPort(component);Set<Integer> ids=port==0?Collections.<Integer>emptySet():inventory.listeners(port);
        return ids.isEmpty()?"inconnu":String.valueOf(ids.iterator().next());
    }

    private static int componentPort(Component component){
        switch(component){case ACTIVEMQ:return brokerPort();case ORBD:return AppConfig.ORBD_PORT;case SERVER:return AppConfig.TCP_SERVER_PORT;default:return 0;}
    }

    private static int brokerPort(){
        try{return new java.net.URI(AppConfig.ACTIVEMQ_BROKER_URL).getPort();}
        catch(Exception invalidUrl){return 61616;}
    }

    private static boolean isRunning(Snapshot snapshot,Component component){ComponentStatus status=snapshot.get(component);return status!=null&&"RUNNING".equals(status.state);}

    private void refreshAndPublish(){
        if(closed)return;
        try{latestSnapshot=createSnapshot(inspectInventory());Listener current=listener;if(current!=null)current.onSnapshot(latestSnapshot);}
        catch(RuntimeException failure){log("Échec de l’actualisation des services : "+usefulMessage(failure));}
    }

    private WindowsProcessInspector.Inventory inspectInventory(){
        return runtimeAdapter==null?inspector.inspect():runtimeAdapter.inventory();
    }

    private boolean verifyManaged(ManagedProcess managed,WindowsProcessInspector.Inventory inventory){
        return runtimeAdapter==null?managed.verify(inventory):runtimeAdapter.verifyManaged(managed,inventory);
    }

    private void captureOutput(String key,ManagedProcess managed,Path logPath){
        try{
            Files.createDirectories(logsDirectory);
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(managed.process.getInputStream(),StandardCharsets.UTF_8));
                BufferedWriter file=Files.newBufferedWriter(logPath,StandardCharsets.UTF_8)){
                String line;while((line=reader.readLine())!=null){file.write(line);file.newLine();file.flush();
                    synchronized(managed.output){if(managed.output.size()>=100)managed.output.remove(0);managed.output.add(line);}log("["+key+"] "+line);}
            }
        }catch(IOException failure){log("["+key+"] Capture des logs indisponible : "+usefulMessage(failure));}
    }

    private boolean awaitPort(int port,long timeoutMillis)throws InterruptedException{
        long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while(System.nanoTime()<deadline){if(isPortOpen(port))return true;Thread.sleep(100L);}return false;
    }

    private String latestOutput(String key){ManagedProcess process=ownedProcesses.get(key);if(process==null)return "";
        synchronized(process.output){return String.join("\n",process.output);}}

    private String managedPid(String key){ManagedProcess process=ownedProcesses.get(key);return process==null||process.pid==null?"inconnu":String.valueOf(process.pid);}

    private ProcessSupervisor.ManagedProcess findOwned(String key){return ownedProcesses.get(key);}

    static boolean isPortOpen(int port){
        try(Socket socket=new Socket()){socket.connect(new InetSocketAddress(AppConfig.TCP_SERVER_HOST,port),PROBE_TIMEOUT_MILLIS);return true;}
        catch(IOException ignored){return false;}
    }

    String runtimeClasspath()throws IOException{
        Set<String> entries=new LinkedHashSet<String>();addClasspath(entries,System.getProperty("java.class.path"));
        ClassLoader loader=Thread.currentThread().getContextClassLoader();
        while(loader!=null){if(loader instanceof URLClassLoader)for(URL url:((URLClassLoader)loader).getURLs())if("file".equalsIgnoreCase(url.getProtocol()))
            try{entries.add(Paths.get(url.toURI()).toString());}catch(Exception ignored){}loader=loader.getParent();}
        if(entries.isEmpty())throw new IOException("Classpath enfant introuvable.");return String.join(File.pathSeparator,entries);
    }

    private static void addClasspath(Set<String> entries,String classpath){if(classpath==null)return;
        for(String entry:classpath.split(java.util.regex.Pattern.quote(File.pathSeparator)))if(!entry.trim().isEmpty())entries.add(entry);}

    String javaExecutable()throws IOException{return requiredJdkTool("java.exe");}
    String jdkTool(String executable)throws IOException{return requiredJdkTool(executable);}
    private String requiredJdkTool(String executable)throws IOException{
        Path candidate=REQUIRED_JDK_HOME.resolve("bin").resolve(executable);
        if(Files.isRegularFile(candidate))return candidate.toString();
        throw new IOException("Outil JDK 8 requis introuvable : "+candidate);
    }

    private Path jdkHome()throws IOException{return Paths.get(javaExecutable()).getParent().getParent();}
    private Path activeMqHome()throws IOException{Path home=Paths.get("D:\\Apache\\ActiveMQ\\apache-activemq-5.16.8");
        if(!Files.isRegularFile(home.resolve("bin").resolve("activemq.jar")))throw new IOException("ActiveMQ absent : "+home);return home;}

    private List<String> activemqStopCommand(int pid)throws IOException{return Arrays.asList(javaExecutable(),"-jar",activeMqHome().resolve("bin").resolve("activemq.jar").toString(),"stop","--pid",String.valueOf(pid));}

    private Path findProjectRoot(){String configured=System.getProperty("citymove.project.dir");
        if(configured!=null){Path path=Paths.get(configured).toAbsolutePath().normalize();if(looksLikeProject(path))return path;}
        Path current=Paths.get(System.getProperty("user.dir")).toAbsolutePath().normalize();while(current!=null){if(looksLikeProject(current))return current;current=current.getParent();}
        try{Path code=Paths.get(ProcessSupervisor.class.getProtectionDomain().getCodeSource().getLocation().toURI());current=Files.isDirectory(code)?code:code.getParent();
            while(current!=null){if(looksLikeProject(current))return current;current=current.getParent();}}catch(Exception ignored){}return null;}

    private static boolean looksLikeProject(Path path){return Files.isRegularFile(path.resolve("pom.xml"))
            &&Files.isRegularFile(path.resolve("citymove-server/pom.xml"))&&Files.isRegularFile(path.resolve("citymove-clients/pom.xml"));}

    private static Class<?> applicationClass(Component component){
        switch(component){case SIMULATOR:return SimulatorDashboard.class;case ADMINISTRATION:return AdminDashboard.class;
            case CONTROL_CENTER:return ControlDashboard.class;case PASSENGER:return PassengerDashboard.class;
            default:throw new IllegalArgumentException("Ce composant n’est pas une interface : "+component);}
    }

    private static String now(){return new SimpleDateFormat("HH:mm:ss",Locale.ROOT).format(new Date());}
    private static String readUtility(Process process,long timeoutMillis)throws Exception{
        if(!process.waitFor(timeoutMillis,TimeUnit.MILLISECONDS)){process.destroy();return "Commande expirée.";}
        StringBuilder result=new StringBuilder();try(BufferedReader reader=new BufferedReader(new InputStreamReader(process.getInputStream(),StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null)result.append(line).append(' ');}return result.toString();
    }
    private static String usefulMessage(Throwable failure){Throwable cause=failure;while(cause.getCause()!=null&&cause.getCause()!=cause)cause=cause.getCause();
        String message=cause.getMessage();return message==null||message.trim().isEmpty()?cause.getClass().getSimpleName():message;}
    private void log(String line){Listener current=listener;if(current!=null&&!closed)try{current.onLog(now()+" · "+line);}catch(RuntimeException ignored){}}
    private static Thread daemon(Runnable runnable,String name){Thread thread=new Thread(runnable,name);thread.setDaemon(true);return thread;}

    @Override public void close(){closed=true;monitor.shutdownNow();operations.shutdown();}

    static final class ManagedProcess {
        final Process process;final Component component;final String token;final List<String> command;
        final String signature;final long startedAtMillis;final List<String> output=new ArrayList<String>();
        volatile Integer pid;volatile WindowsProcessInspector.ProcessRecord record;volatile boolean stopping;
        ManagedProcess(Process process,Component component,String token,List<String> command,String signature,long startedAtMillis){
            this.process=process;this.component=component;this.token=token;this.command=Collections.unmodifiableList(new ArrayList<String>(command));
            this.signature=signature;this.startedAtMillis=startedAtMillis;
        }
        boolean isAlive(){return process.isAlive();}
        boolean waitFor(long timeoutMillis)throws InterruptedException{return process.waitFor(timeoutMillis,TimeUnit.MILLISECONDS);}
        boolean verify(WindowsProcessInspector.Inventory inventory){
            if(!process.isAlive())return false;
            WindowsProcessInspector.ProcessRecord candidate=inventory.processWithToken(token);
            if(candidate==null||!candidate.commandLine.contains(signature))return false;
            String expected=Paths.get(command.get(0)).getFileName().toString();
            if(!candidate.name.equalsIgnoreCase(expected))return false;
            try{if(!Paths.get(candidate.executable).toAbsolutePath().normalize().toString()
                    .equalsIgnoreCase(Paths.get(command.get(0)).toAbsolutePath().normalize().toString()))return false;}
            catch(RuntimeException invalidPath){return false;}
            if(pid!=null&&pid.intValue()!=candidate.pid)return false;
            if(candidate.startedAtMillis>0&&Math.abs(candidate.startedAtMillis-startedAtMillis)>15000L)return false;
            pid=candidate.pid;record=candidate;return true;
        }
    }

    private interface CheckedOperation{String run()throws Exception;}
}

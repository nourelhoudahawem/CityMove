package com.citymove.launcher;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.Collections;
import java.util.EnumMap;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.HashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProcessSupervisorTest {
    @Test
    void generatedCorbaAndClientCommandsUsePinnedJava8AndManagedToken() throws Exception {
        ProcessSupervisor supervisor = new ProcessSupervisor();
        try {
            String java8 = "C:\\Program Files\\Java\\jdk1.8.0_202\\bin\\java.exe";
            String orbd8 = "C:\\Program Files\\Java\\jdk1.8.0_202\\bin\\orbd.exe";
            assertEquals(java8, supervisor.javaExecutable());

            List<String> orbd = supervisor.commandFor(ProcessSupervisor.Component.ORBD);
            assertEquals(orbd8, orbd.get(0));
            assertTrue(orbd.containsAll(Arrays.asList("-port", "1049", "-ORBInitialHost", "localhost",
                    "-ORBInitialPort", "1050", "-J-Dcom.sun.CORBA.ORBServerHost=127.0.0.1")), orbd.toString());
            List<String> managedOrbd = ProcessSupervisor.withManagedToken(orbd, "test-orbd-token");
            assertTrue(managedOrbd.contains("-J-Dcitymove.launcher.token=test-orbd-token"), managedOrbd.toString());

            List<String> server = supervisor.commandFor(ProcessSupervisor.Component.SERVER);
            assertEquals(java8, server.get(0));
            int propertyIndex = server.indexOf("-Dcom.sun.CORBA.ORBServerHost=127.0.0.1");
            int classIndex = server.indexOf("com.citymove.server.CityMoveIntegratedServer");
            assertTrue(propertyIndex > 0 && propertyIndex < classIndex, server.toString());
            assertTrue(server.contains("-Xms32m") && server.contains("-Xmx768m"), server.toString());
            assertTrue(server.contains("-cp"), server.toString());
            assertEquals(Arrays.asList("localhost", "1050", "9090", "127.0.0.1"),
                    server.subList(classIndex + 1, server.size()));
            assertTrue(ProcessSupervisor.withManagedToken(server, "test-server-token")
                    .contains("-Dcitymove.launcher.token=test-server-token"));

            Map<ProcessSupervisor.Component, String> clients = new EnumMap<ProcessSupervisor.Component, String>(ProcessSupervisor.Component.class);
            clients.put(ProcessSupervisor.Component.SIMULATOR, "com.citymove.simulator.SimulatorDashboard");
            clients.put(ProcessSupervisor.Component.ADMINISTRATION, "com.citymove.clients.admin.AdminDashboard");
            clients.put(ProcessSupervisor.Component.CONTROL_CENTER, "com.citymove.clients.control.ControlDashboard");
            clients.put(ProcessSupervisor.Component.PASSENGER, "com.citymove.clients.passenger.PassengerDashboard");
            for (Map.Entry<ProcessSupervisor.Component, String> client : clients.entrySet()) {
                List<String> command = supervisor.commandFor(client.getKey());
                assertEquals(java8, command.get(0));
                assertTrue(command.contains("-Xms32m") && command.contains("-Xmx768m"), command.toString());
                assertTrue(command.contains("-Djava.naming.provider.url=tcp://localhost:61616"), command.toString());
                assertTrue(command.contains("-cp"), command.toString());
                assertTrue(command.contains(client.getValue()), command.toString());
                assertTrue(ProcessSupervisor.withManagedToken(command, "test-client-token")
                        .contains("-Dcitymove.launcher.token=test-client-token"));
            }
        } finally {
            supervisor.close();
        }
    }

    @Test
    void incompatibleLauncherRuntimeIsRejectedBeforeStartAllOrIndividualStart() throws Exception {
        FixtureRuntime runtime = new FixtureRuntime();
        ProcessSupervisor supervisor = new ProcessSupervisor(runtime, "17.0.1");
        try {
            assertFalse(Java8RuntimeGuard.isCompatible("17.0.1"));
            assertTrue(Java8RuntimeGuard.isCompatible("1.8.0_202"));
            assertThrows(java.io.IOException.class, () -> Java8RuntimeGuard.requireCompatible("17.0.1"));
            java.util.concurrent.ExecutionException allFailure = assertThrows(java.util.concurrent.ExecutionException.class,
                    () -> supervisor.startAll().get(10, TimeUnit.SECONDS));
            assertTrue(allFailure.getCause().getMessage().contains("requires Java 8"), allFailure.getCause().toString());
            java.util.concurrent.ExecutionException componentFailure = assertThrows(java.util.concurrent.ExecutionException.class,
                    () -> supervisor.start(ProcessSupervisor.Component.ORBD).get(10, TimeUnit.SECONDS));
            assertTrue(componentFailure.getCause().getMessage().contains("requires Java 8"), componentFailure.getCause().toString());
            assertTrue(runtime.commands.isEmpty(), "No child command may be generated with an incompatible Launcher JVM.");
            assertTrue(runtime.started.isEmpty(), "The incompatible runtime must be rejected before the first Start All component.");
        } finally {
            supervisor.close();
        }
    }

    @Test
    void startAllAndStopManagedRunFixtureProcessesInDependencyOrder() throws Exception {
        FixtureRuntime runtime = new FixtureRuntime();
        ProcessSupervisor supervisor = new ProcessSupervisor(runtime);
        try {
            String started = supervisor.startAll().get(90, TimeUnit.SECONDS);
            assertTrue(started.contains("prêt"), started);
            assertEquals(ProcessSupervisor.startOrder(), runtime.started, started);
            assertEquals(ProcessSupervisor.Component.values().length, runtime.commands.size());

            String startedAgain = supervisor.startAll().get(60, TimeUnit.SECONDS);
            assertTrue(startedAgain.contains("déjà actif"), startedAgain);
            assertEquals(ProcessSupervisor.Component.values().length, runtime.commands.size(), "No duplicate fixture process should be launched.");

            runtime.stopped.clear();
            String stopped = supervisor.stopManagedServices().get(90, TimeUnit.SECONDS);
            assertTrue(stopped.contains("arrêté"), stopped);
            assertEquals(ProcessSupervisor.stopOrder(), runtime.stopped);
            for (ProcessSupervisor.Component component : ProcessSupervisor.Component.values()) {
                ProcessSupervisor.ComponentStatus status = supervisor.inspect().get(10, TimeUnit.SECONDS).get(component);
                assertFalse("MANAGED".equals(status.management), component + " should no longer be managed after Stop Managed Services.");
            }
        } finally {
            supervisor.stopManagedServices().get(30, TimeUnit.SECONDS);
            supervisor.close();
        }
    }

    @Test
    void startAllRollsBackOnlyNewlyManagedFixturesAfterMidSequenceFailure() throws Exception {
        FixtureRuntime runtime = new FixtureRuntime();
        runtime.exitOn = ProcessSupervisor.Component.CONTROL_CENTER;
        ProcessSupervisor supervisor = new ProcessSupervisor(runtime);
        try {
            String result = supervisor.startAll().get(90, TimeUnit.SECONDS);
            assertTrue(result.contains("Start All suspendu à Control Center"), result);
            assertTrue(result.contains("Rollback"), result);
            assertEquals(Arrays.asList(ProcessSupervisor.Component.ACTIVEMQ, ProcessSupervisor.Component.ORBD,
                    ProcessSupervisor.Component.SERVER, ProcessSupervisor.Component.SIMULATOR,
                    ProcessSupervisor.Component.ADMINISTRATION, ProcessSupervisor.Component.CONTROL_CENTER), runtime.started);
            assertEquals(Arrays.asList(ProcessSupervisor.Component.ADMINISTRATION, ProcessSupervisor.Component.SIMULATOR,
                    ProcessSupervisor.Component.SERVER, ProcessSupervisor.Component.ORBD,
                    ProcessSupervisor.Component.ACTIVEMQ), runtime.stopped);
        } finally {
            supervisor.stopManagedServices().get(30, TimeUnit.SECONDS);
            supervisor.close();
        }
    }

    @Test
    void portConflictBlocksFixtureLaunchAndExternalFixtureSurvivesStopAndClose() throws Exception {
        FixtureRuntime runtime = new FixtureRuntime();
        try (ServerSocket occupied = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            runtime.blockedPort = occupied.getLocalPort();
            runtime.blockedComponent = ProcessSupervisor.Component.ACTIVEMQ;
            ProcessSupervisor supervisor = new ProcessSupervisor(runtime);
            try {
                String refusal;
                try { refusal=supervisor.start(ProcessSupervisor.Component.ACTIVEMQ).get(10, TimeUnit.SECONDS); }
                catch(java.util.concurrent.ExecutionException denied) { refusal=String.valueOf(denied.getCause().getMessage()); }
                assertTrue(refusal.contains("déjà occupé")||refusal.contains("déjà actif")||refusal.contains("Aucun doublon"),refusal);
                assertTrue(runtime.commands.isEmpty(), "No child should be started when its fixture port is occupied.");
            } finally { supervisor.close(); }
        }

        childOutput.clear();
        Process child = startExternalFixture("com.citymove.simulator.SimulatorDashboard");
        FixtureRuntime externalRuntime = new FixtureRuntime();
        externalRuntime.addExternal(ProcessSupervisor.Component.SIMULATOR, "com.citymove.simulator.SimulatorDashboard", child);
        ProcessSupervisor supervisor = new ProcessSupervisor(externalRuntime);
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            boolean ready = false;
            while (System.nanoTime() < deadline && !ready) {
                synchronized (childOutput) { ready = childOutput.contains("fixture-ready"); }
                if (!ready) Thread.sleep(25L);
            }
            assertTrue(ready);
            String result = supervisor.start(ProcessSupervisor.Component.SIMULATOR).get(15, TimeUnit.SECONDS);
            assertTrue(result.contains("déjà actif") || result.contains("EXTERNAL"), result);
            supervisor.stopManagedServices().get(15, TimeUnit.SECONDS);
            supervisor.close();
            assertTrue(child.isAlive(), "Stop Managed Services and closing the Launcher must preserve an external fixture.");
        } finally {
            if (child.isAlive()) { child.getOutputStream().write("stop\n".getBytes("UTF-8")); child.getOutputStream().flush(); child.waitFor(3, TimeUnit.SECONDS); }
            if (child.isAlive()) child.destroyForcibly();
        }
    }

    @Test
    void uncertainManagedIdentityRefusesStopUntilIdentityIsVerified() throws Exception {
        FixtureRuntime runtime = new FixtureRuntime();
        ProcessSupervisor supervisor = new ProcessSupervisor(runtime);
        try {
            supervisor.start(ProcessSupervisor.Component.ACTIVEMQ).get(15, TimeUnit.SECONDS);
            runtime.deniedIdentity = ProcessSupervisor.Component.ACTIVEMQ;
            String refused = supervisor.stop(ProcessSupervisor.Component.ACTIVEMQ).get(10, TimeUnit.SECONDS);
            assertTrue(refused.contains("arrêt refusé"), refused);
            assertTrue(runtime.isFixtureAlive(ProcessSupervisor.Component.ACTIVEMQ));
            runtime.deniedIdentity = null;
            assertTrue(supervisor.stop(ProcessSupervisor.Component.ACTIVEMQ).get(15, TimeUnit.SECONDS).contains("arrêté"));
        } finally {
            runtime.deniedIdentity = null;
            supervisor.stopManagedServices().get(15, TimeUnit.SECONDS);
            supervisor.close();
        }
    }

    private static final List<String> childOutput = new CopyOnWriteArrayList<String>();

    private static Process startExternalFixture(String signature) throws Exception {
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        Process process = new ProcessBuilder(javaExecutable(), "-Xms16m", "-Xmx128m", "-cp",
                classpath, ChildMain.class.getName(), signature).redirectErrorStream(true).start();
        Thread reader = new Thread(() -> {
            try (BufferedReader input = new BufferedReader(new InputStreamReader(process.getInputStream(), "UTF-8"))) {
                String line; while ((line = input.readLine()) != null) childOutput.add(line);
            } catch (Exception ignored) { }
        }, "external-fixture-output");
        reader.setDaemon(true); reader.start(); return process;
    }

    private static final class FixtureRuntime implements ProcessSupervisor.RuntimeAdapter {
        final List<ProcessSupervisor.Component> started = new CopyOnWriteArrayList<ProcessSupervisor.Component>();
        final List<ProcessSupervisor.Component> stopped = new CopyOnWriteArrayList<ProcessSupervisor.Component>();
        final Map<ProcessSupervisor.Component, List<String>> commands = new EnumMap<ProcessSupervisor.Component, List<String>>(ProcessSupervisor.Component.class);
        final Map<Integer, WindowsProcessInspector.ProcessRecord> records = new LinkedHashMap<Integer, WindowsProcessInspector.ProcessRecord>();
        final Map<ProcessSupervisor.Component, Process> externalProcesses = new EnumMap<ProcessSupervisor.Component, Process>(ProcessSupervisor.Component.class);
        final Map<String, Integer> ownedPids = new HashMap<String, Integer>();
        int nextPid = 90000;
        ProcessSupervisor.Component exitOn;
        ProcessSupervisor.Component blockedComponent;
        ProcessSupervisor.Component deniedIdentity;
        int blockedPort = -1;
        final String javaPath = javaExecutable();
        final String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));

        @Override public WindowsProcessInspector.Inventory inventory() {
            return new WindowsProcessInspector.Inventory(new LinkedHashMap<Integer, WindowsProcessInspector.ProcessRecord>(records),
                    Collections.<Integer, Set<Integer>>emptyMap(), null);
        }
        @Override public boolean verifyManaged(ProcessSupervisor.ManagedProcess managed, WindowsProcessInspector.Inventory inventory) {
            if (managed == null || !managed.isAlive() || managed.component == deniedIdentity) return false;
            WindowsProcessInspector.ProcessRecord record = inventory.processWithToken(managed.token);
            if (record == null || !record.commandLine.contains(managed.signature)) return false;
            Integer expected = ownedPids.get(managed.token);
            if (expected == null || expected.intValue() != record.pid || (managed.pid != null && managed.pid.intValue() != record.pid)) return false;
            managed.pid = record.pid; managed.record = record; return true;
        }
        @Override public void onLaunched(ProcessSupervisor.ManagedProcess managed) {
            int pid=nextPid++;
            String line=String.join(" ",managed.command);
            WindowsProcessInspector.ProcessRecord record=new WindowsProcessInspector.ProcessRecord(pid,1,
                    managed.startedAtMillis,"java.exe",javaPath,line);
            ownedPids.put(managed.token,pid);records.put(pid,record);
        }
        @Override public void onStopped(ProcessSupervisor.ManagedProcess managed) {
            Integer pid=ownedPids.remove(managed.token);if(pid!=null)records.remove(pid);
        }
        void addExternal(ProcessSupervisor.Component component,String signature,Process process) {
            int pid=nextPid++;
            String line="java.exe "+ChildMain.class.getName()+" "+signature;
            records.put(pid,new WindowsProcessInspector.ProcessRecord(pid,1,System.currentTimeMillis(),"java.exe",javaPath,line));
            externalProcesses.put(component,process);
        }
        boolean isFixtureAlive(ProcessSupervisor.Component component) {
            String signature=component==ProcessSupervisor.Component.ACTIVEMQ?"activemq.jar":component.signature();
            for (Map.Entry<String,Integer> entry : ownedPids.entrySet()) {
                WindowsProcessInspector.ProcessRecord record=records.get(entry.getValue());
                if(record!=null&&record.commandLine.contains(signature))return true;
            }
            return false;
        }
        @Override public boolean canLaunch(ProcessSupervisor.Component component, ProcessSupervisor.ComponentStatus status,
                                           WindowsProcessInspector.Inventory inventory) {
            if(status!=null&&("RUNNING".equals(status.state)||status.management.startsWith("EXTERNAL")))return false;
            return !isPortOpen(component);
        }
        @Override public boolean isPortOpen(ProcessSupervisor.Component component) {
            return component==blockedComponent&&blockedPort>0;
        }
        @Override public List<String> commandFor(ProcessSupervisor.Component component) throws java.io.IOException {
            String signature=component==ProcessSupervisor.Component.ACTIVEMQ?"activemq.jar":component.signature();
            List<String> command = new ArrayList<String>(Arrays.asList(javaPath, "-Xms16m", "-Xmx128m", "-cp",
                    classpath, ChildMain.class.getName(), signature));
            if (component == exitOn) command.add("exit");
            commands.put(component, command); started.add(component); return command;
        }
        @Override public boolean isHealthy(ProcessSupervisor.Component component, ProcessSupervisor.ManagedProcess managed,
                                           WindowsProcessInspector.Inventory inventory) {
            if (managed != null && managed.isAlive()) synchronized (managed.output) { return managed.output.contains("fixture-ready"); }
            Process external=externalProcesses.get(component);if(external!=null)return external.isAlive();
            for (WindowsProcessInspector.ProcessRecord record : inventory.processes.values())
                if (ProcessSupervisor.isMatchingProcess(component, record.commandLine, record.name)) return true;
            return false;
        }
        @Override public long gracefulStopTimeoutMillis(ProcessSupervisor.Component component) {
            stopped.add(component); return 2000L;
        }
        private static boolean isTcpPortOpen(int port) {
            try (java.net.Socket socket = new java.net.Socket()) {
                socket.connect(new java.net.InetSocketAddress("127.0.0.1", port), 250); return true;
            } catch (java.io.IOException expected) { return false; }
        }
    }

    private static String javaExecutable() {
        return Paths.get(System.getProperty("java.home"), "bin", "java.exe").toString();
    }

    @Test
    void applicationEntrypointsAreFourDistinctProcesses() {
        Set<String> mainClasses = new HashSet<String>(ProcessSupervisor.applicationMainClasses());
        assertEquals(4, mainClasses.size());
        assertTrue(mainClasses.contains("com.citymove.clients.control.ControlDashboard"));
        assertTrue(mainClasses.contains("com.citymove.clients.admin.AdminDashboard"));
        assertTrue(mainClasses.contains("com.citymove.clients.passenger.PassengerDashboard"));
        assertTrue(mainClasses.contains("com.citymove.simulator.SimulatorDashboard"));
    }

    @Test
    void portProbeDetectsOpenAndClosedPorts() throws Exception {
        int port;
        try (ServerSocket listener = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            port = listener.getLocalPort();
            assertTrue(ProcessSupervisor.isPortOpen(port));
        }
        assertFalse(ProcessSupervisor.isPortOpen(port));
    }

    @Test
    void externalDashboardProcessIsRecognizedAndNeverStartedAsDuplicate() {
        String command = "java.exe -Dexec.mainClass=com.citymove.simulator.SimulatorDashboard -Dexec.cleanupDaemonThreads=false";
        assertTrue(ProcessSupervisor.isMatchingProcess(ProcessSupervisor.Component.SIMULATOR, command, "java.exe"));
        ProcessSupervisor.ComponentStatus external = new ProcessSupervisor.ComponentStatus(
                ProcessSupervisor.Component.SIMULATOR, "RUNNING", "EXTERNAL / NON GÉRÉ", "18492",
                "10:00:00", "Processus externe détecté.", false, false);
        WindowsProcessInspector.Inventory inventory = new WindowsProcessInspector.Inventory(
                Collections.<Integer, WindowsProcessInspector.ProcessRecord>emptyMap(),
                Collections.<Integer, Set<Integer>>emptyMap(), null);
        assertFalse(ProcessSupervisor.shouldLaunch(external, ProcessSupervisor.Component.SIMULATOR, inventory));
        assertFalse(ProcessSupervisor.canStop(external));
    }

    @Test
    void lifecycleOrdersRespectDependencies() {
        assertEquals(Arrays.asList(ProcessSupervisor.Component.ACTIVEMQ, ProcessSupervisor.Component.ORBD,
                ProcessSupervisor.Component.SERVER, ProcessSupervisor.Component.SIMULATOR,
                ProcessSupervisor.Component.ADMINISTRATION, ProcessSupervisor.Component.CONTROL_CENTER,
                ProcessSupervisor.Component.PASSENGER), ProcessSupervisor.startOrder());
        assertEquals(Arrays.asList(ProcessSupervisor.Component.PASSENGER, ProcessSupervisor.Component.CONTROL_CENTER,
                ProcessSupervisor.Component.ADMINISTRATION, ProcessSupervisor.Component.SIMULATOR,
                ProcessSupervisor.Component.SERVER, ProcessSupervisor.Component.ORBD,
                ProcessSupervisor.Component.ACTIVEMQ), ProcessSupervisor.stopOrder());
    }

    @Test
    void ownedChildCanBeObservedAndStoppedWithoutTouchingExternalProcesses() throws Exception {
        ProcessSupervisor supervisor = new ProcessSupervisor();
        ProcessSupervisor.ManagedProcess child = null;
        try {
            String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
            child = supervisor.startOwnedProcess("fixture", Arrays.asList(supervisor.javaExecutable(), "-Xms16m", "-Xmx128m", "-cp",
                    classpath, ChildMain.class.getName()));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            boolean ready = false;
            while (System.nanoTime() < deadline && !ready) {
                synchronized (child.output) {
                    ready = child.output.contains("fixture-ready");
                }
                if (!ready) Thread.sleep(25L);
            }
            assertTrue(ready, "The managed process should report that it started. Child output: " + childOutput(child));
            assertTrue(child.process.isAlive());
            assertEquals(ProcessSupervisor.StopOutcome.EXITED_NATURALLY,
                    supervisor.stopOwnedProcess("fixture", true, 2000L));
            assertFalse(child.process.isAlive());
        } finally {
            if (child != null && child.process.isAlive()) supervisor.stopOwnedProcess("fixture", true, 500L);
            supervisor.close();
        }
    }

    @Test
    void processDestroyFallbackIsDistinguishedFromNaturalExit() throws Exception {
        ProcessSupervisor supervisor = new ProcessSupervisor();
        ProcessSupervisor.ManagedProcess child = null;
        try {
            String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
            child = supervisor.startOwnedProcess("fixture-fallback", Arrays.asList(supervisor.javaExecutable(),
                    "-Xms16m", "-Xmx128m", "-cp", classpath, ChildMain.class.getName()));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            boolean ready = false;
            while (System.nanoTime() < deadline && !ready) {
                synchronized (child.output) { ready = child.output.contains("fixture-ready"); }
                if (!ready) Thread.sleep(25L);
            }
            assertTrue(ready, "The managed process should report that it started. Child output: " + childOutput(child));
            assertEquals(ProcessSupervisor.StopOutcome.TERMINATED_BY_DESTROY,
                    supervisor.stopOwnedProcess("fixture-fallback", false, 100L));
            assertFalse(child.process.isAlive());
        } finally {
            if (child != null && child.process.isAlive()) supervisor.stopOwnedProcess("fixture-fallback", false, 100L);
            supervisor.close();
        }
    }

    @Test
    void missingExecutableReturnsAnActionableStartError() throws Exception {
        ProcessSupervisor supervisor = new ProcessSupervisor();
        try {
            Path missing = Paths.get(System.getProperty("user.dir"), "citymove-launcher", "target",
                    "no-such-citymove-java-" + System.nanoTime() + ".exe");
            assertThrows(java.io.IOException.class,
                    () -> supervisor.startOwnedProcess("missing", Arrays.asList(missing.toString())));
        } finally {
            supervisor.close();
        }
    }

    public static final class ChildMain {
        public static void main(String[] args) throws Exception {
            if (args.length > 1 && "exit".equals(args[1])) {
                System.out.println("fixture-exiting"); System.out.flush(); Thread.sleep(50L); return;
            }
            System.out.println("fixture-ready");
            System.out.flush();
            BufferedReader input = new BufferedReader(new InputStreamReader(System.in, "UTF-8"));
            String line;
            while ((line = input.readLine()) != null) if ("stop".equals(line.trim())) { System.out.println("fixture-stopped:"+args[0]); return; }
        }
    }

    private static String childOutput(ProcessSupervisor.ManagedProcess child) {
        synchronized (child.output) {
            return String.join("\\n", child.output);
        }
    }
}

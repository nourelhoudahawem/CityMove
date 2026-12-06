package com.citymove.simulator;

import com.citymove.common.config.AppConfig;
import com.citymove.common.messaging.AlertMessage;
import com.citymove.common.messaging.IncidentMessage;
import com.citymove.corba.BusDTO;
import com.citymove.corba.BusStatus;
import com.citymove.corba.AdminService;
import com.citymove.corba.AdminServiceHelper;
import com.citymove.corba.ControlService;
import com.citymove.corba.ControlServiceHelper;
import com.citymove.corba.PassengerService;
import com.citymove.corba.PassengerServiceHelper;
import com.citymove.corba.LineDTO;
import com.citymove.corba.ScheduledTripDTO;
import com.citymove.corba.ScheduledStopDTO;
import com.citymove.corba.ScheduledArrivalDTO;
import com.citymove.corba.EtaDTO;
import com.citymove.server.CityMoveIntegratedServer;
import com.citymove.clients.control.ControlDashboardFrame;
import com.citymove.clients.passenger.PassengerDashboardFrame;
import com.citymove.simulator.SimulatorDashboardFrame;
import com.citymove.common.messaging.JmsAlertConsumer;
import com.citymove.common.messaging.JmsIncidentConsumer;
import org.apache.activemq.broker.BrokerService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.omg.CORBA.ORB;
import org.omg.CosNaming.NamingContextExt;
import org.omg.CosNaming.NamingContextExtHelper;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import javax.naming.Context;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.awt.GraphicsEnvironment;
import java.awt.event.WindowEvent;
import javax.swing.SwingUtilities;
import javax.swing.JFrame;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JCheckBox;
import javax.swing.JSpinner;

import static org.junit.jupiter.api.Assertions.*;

/** Validation bout en bout avec ORBD et serveur intégré lancés en JVM distinctes. */
class IntegratedServerProcessTest {
    private static BrokerService broker;
    private static String brokerUrl;
    private static String previousProviderUrl;
    @BeforeAll static void startBroker()throws Exception{previousProviderUrl=System.getProperty(Context.PROVIDER_URL);brokerUrl="tcp://localhost:"+freePort();System.setProperty(Context.PROVIDER_URL,brokerUrl);broker=new BrokerService();broker.setBrokerName("CityMoveIntegratedProcessBroker");broker.setPersistent(false);broker.setUseJmx(false);broker.addConnector(brokerUrl);broker.start();assertTrue(broker.waitUntilStarted());}
    @AfterAll static void stopBroker()throws Exception{if(broker!=null){broker.stop();broker.waitUntilStopped();}if(previousProviderUrl==null)System.clearProperty(Context.PROVIDER_URL);else System.setProperty(Context.PROVIDER_URL,previousProviderUrl);}

    @Test void sharesTcpTelemetryWithRemoteCorbaAndPublishesAlertsToJms()throws Exception{
        int namingPort=freePort(),activationPort=freePort(),tcpPort=freePort();String host="127.0.0.1";
        Process orbd=new ProcessBuilder(jdkTool("orbd.exe"),"-port",String.valueOf(activationPort),"-ORBInitialHost",host,"-ORBInitialPort",String.valueOf(namingPort)).redirectErrorStream(true).start();
        Child server=null;BusFleetSimulator fleet=null;ORB orb=null;
        try{
            awaitNameService(host,namingPort,orbd);
            server=startServer(host,namingPort,tcpPort,brokerUrl);String ready=server.output.poll(20,TimeUnit.SECONDS);
            assertNotNull(ready,"serveur intégré sans READY: "+server.log());assertTrue(ready.startsWith("READY CORBA"),server.log());
            orb=ORB.init(new String[]{"-ORBInitialHost",host,"-ORBInitialPort",String.valueOf(namingPort)},null);
            NamingContextExt naming=NamingContextExtHelper.narrow(orb.resolve_initial_references("NameService"));
            AdminService admin=AdminServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_ADMIN_SERVICE));
            ControlService control=ControlServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_CONTROL_SERVICE));
            PassengerService passenger=PassengerServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_PASSENGER_SERVICE));
            for(com.citymove.corba.ScheduledTripDTO trip:admin.listScheduledTrips()) if("DEMO-L1-101".equals(trip.tripId)){admin.removeScheduledTrip(trip.tripId);break;}
            final long seededTimestamp=find(control.getFleetSnapshot(),"BUS-101").lastUpdated;
            try(JmsAlertConsumer controlAlerts=new JmsAlertConsumer();JmsAlertConsumer passengerAlerts=new JmsAlertConsumer();JmsIncidentConsumer incidents=new JmsIncidentConsumer()){
                controlAlerts.subscribe();passengerAlerts.subscribe();incidents.subscribe();
                fleet=new BusFleetSimulator(1,host,tcpPort,150L,null);fleet.start();
                await(()->find(control.getFleetSnapshot(),"BUS-101").lastUpdated>seededTimestamp,5000,"premier état distant du bus");
                BusDTO tcpBus=find(control.getFleetSnapshot(),"BUS-101");
                BusDTO passengerBus=find(passenger.getBusesForLine("L1"),"BUS-101");
                assertEquals(tcpBus.x,passengerBus.x,0.000001);
                assertEquals(tcpBus.y,passengerBus.y,0.000001);
                assertEquals(tcpBus.lastUpdated,passengerBus.lastUpdated);
                assertTrue(passenger.getEstimatedArrivals("ST-2").length>0,"ETA accessible via Passenger après télémétrie TCP");
                fleet.getBuses().get(0).setDelayed(true);
                await(()->find(control.getFleetSnapshot(),"BUS-101").status==BusStatus.EN_RETARD,5000,"état retard résolu par CORBA");
                AlertMessage controlAlert=controlAlerts.receive(5000L);AlertMessage passengerAlert=passengerAlerts.receive(5000L);IncidentMessage incident=incidents.receive(5000L);
                assertNotNull(controlAlert);assertNotNull(passengerAlert);assertNotNull(incident);
                assertEquals("RETARD",controlAlert.getAlertType());assertEquals(controlAlert.getId(),passengerAlert.getId());assertEquals("RETARD",incident.getIncidentType());
                assertTrue(find(control.getRecentAlerts(),controlAlert.getId()));
                fleet.stop();
                control.updateBusStatus("BUS-101",BusStatus.EN_PANNE);
                AlertMessage controlFault=controlAlerts.receive(5000L);
                AlertMessage passengerFault=passengerAlerts.receive(5000L);
                IncidentMessage faultIncident=incidents.receive(5000L);
                assertNotNull(controlFault);assertNotNull(passengerFault);assertNotNull(faultIncident);
                assertEquals("PANNE",controlFault.getAlertType());
                assertEquals(controlFault.getId(),passengerFault.getId());
                assertEquals("PANNE",faultIncident.getIncidentType());
                assertEquals(BusStatus.EN_PANNE,find(control.getFleetSnapshot(),"BUS-101").status);
                control.updateBusStatus("BUS-101",BusStatus.EN_PANNE);
                assertNull(controlAlerts.receive(300L),"Un changement de statut répété ne republie pas d'événement.");
            }
        }finally{
            if(fleet!=null)fleet.close();if(orb!=null)orb.destroy();
            stopServer(server);if(orbd.isAlive()){orbd.destroy();if(!orbd.waitFor(5,TimeUnit.SECONDS))orbd.destroyForcibly();}
        }
    }

    @Test void acceleratedIsolatedProfileRunsAllSixScheduledBusesAcrossTcpCorbaAndJms()throws Exception{
        org.junit.jupiter.api.Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(),"Environnement Swing indisponible pour les deux vues live isolées.");
        int namingPort=freePort(),activationPort=freePort(),tcpPort=freePort();String host="127.0.0.1";
        Process orbd=new ProcessBuilder(jdkTool("orbd.exe"),"-port",String.valueOf(activationPort),"-ORBInitialHost",host,"-ORBInitialPort",String.valueOf(namingPort)).redirectErrorStream(true).start();
        Child server=null;BusFleetSimulator fleet=null;ORB orb=null;
        String previousCorbaHost=System.getProperty("citymove.corba.initialHost"),previousCorbaPort=System.getProperty("citymove.corba.initialPort");
        AtomicReference<ControlDashboardFrame> controlUi=new AtomicReference<ControlDashboardFrame>();
        AtomicReference<PassengerDashboardFrame> passengerUi=new AtomicReference<PassengerDashboardFrame>();
        AtomicReference<SimulatorDashboardFrame> simulatorUi=new AtomicReference<SimulatorDashboardFrame>();
        String previousProfile=System.getProperty("citymove.profile");
        try{
            awaitNameService(host,namingPort,orbd);
            server=startServer(host,namingPort,tcpPort,brokerUrl);String ready=server.output.poll(20,TimeUnit.SECONDS);
            assertNotNull(ready,"serveur intégré sans READY: "+server.log());assertTrue(ready.startsWith("READY CORBA"),server.log());
            orb=ORB.init(new String[]{"-ORBInitialHost",host,"-ORBInitialPort",String.valueOf(namingPort)},null);
            NamingContextExt naming=NamingContextExtHelper.narrow(orb.resolve_initial_references("NameService"));
            AdminService admin=AdminServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_ADMIN_SERVICE));
            ControlService control=ControlServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_CONTROL_SERVICE));
            PassengerService passenger=PassengerServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_PASSENGER_SERVICE));

            for(ScheduledTripDTO trip:admin.listScheduledTrips())admin.removeScheduledTrip(trip.tripId);
            BusDTO[] initialSnapshot=control.getFleetSnapshot();
            assertEquals(6,initialSnapshot.length,"la base isolée commence avec les six bus seedés");
            BusRoute[] routes=BusRoute.seededRoutes();
            long firstDeparture=System.currentTimeMillis()+40_000L;int offset=0;
            for(BusRoute route:routes){
                LineDTO line=null;for(LineDTO candidate:admin.listAllLines())if(route.lineId.equals(candidate.id)){line=candidate;break;}
                assertNotNull(line,"ligne isolée absente: "+route.lineId);
                long departure=firstDeparture+(offset++%2)*5_000L;
                ScheduledStopDTO[] stops=new ScheduledStopDTO[line.stationIds.length];
                for(int i=0;i<stops.length;i++)stops[i]=new ScheduledStopDTO(line.stationIds[i],departure+i*300_000L);
                String tripId="F5F-TEST-"+route.id;
                admin.createScheduledTrip(new ScheduledTripDTO(tripId,route.lineId,route.id,departure,stops));
            }

            System.setProperty("citymove.corba.initialHost",host);
            System.setProperty("citymove.corba.initialPort",String.valueOf(namingPort));
            System.setProperty("citymove.profile","f5f-isolated-test");
            boolean[] acceleratedModeWasOff=new boolean[1];
            SwingUtilities.invokeAndWait(()->{
                try{
                    ControlDashboardFrame controlFrame=new ControlDashboardFrame();
                    PassengerDashboardFrame passengerFrame=new PassengerDashboardFrame();
                    SimulatorDashboardFrame simulatorFrame=new SimulatorDashboardFrame();
                    controlUi.set(controlFrame);passengerUi.set(passengerFrame);simulatorUi.set(simulatorFrame);
                    simulatorFrame.setVisible(true);controlFrame.setVisible(true);passengerFrame.setVisible(true);
                    controlFrame.connect();passengerFrame.connect();
                    acceleratedModeWasOff[0]=!((JCheckBox)readField(simulatorFrame,"acceleratedTestMode")).isSelected();
                    ((JSpinner)readField(simulatorFrame,"port")).setValue(tcpPort);
                }catch(Exception failure){throw new RuntimeException(failure);}
            });
            await(()->Boolean.TRUE.equals(readField(controlUi.get(),"corbaConnected"))
                    &&((Map<?,?>)readField(passengerUi.get(),"busById")).size()==6
                    &&((Map<?,?>)readField(passengerUi.get(),"stationById")).size()==12
                    &&Boolean.TRUE.equals(readField(simulatorUi.get(),"corbaAvailable"))
                    &&((Integer)invoke(readField(simulatorUi.get(),"selectionModel"),"getRowCount"))==6,
                    15_000L,"les trois interfaces chargent les six bus/12 stations depuis CORBA isolé");
            assertTrue(acceleratedModeWasOff[0],"le mode accéléré doit être désactivé par défaut");

            SwingUtilities.invokeAndWait(()->{
                try{
                    ((JCheckBox)readField(simulatorUi.get(),"acceleratedTestMode")).setSelected(true);
                    invoke(simulatorUi.get(),"startSimulation");
                }catch(Exception failure){throw new RuntimeException(failure);}
            });
            await(()->{
                Object instance=readField(simulatorUi.get(),"simulator");
                return instance!=null&&((BusFleetSimulator)instance).isRunning();
            },15_000L,"démarrage accéléré explicitement demandé depuis l’interface Simulator isolée");
            fleet=(BusFleetSimulator)readField(simulatorUi.get(),"simulator");
            assertTrue(fleet.getBuses().size()==6,"l’interface doit lancer les six bus en mode accéléré");

            try(JmsAlertConsumer controlAlerts=new JmsAlertConsumer();
                JmsAlertConsumer passengerAlerts=new JmsAlertConsumer();
                JmsIncidentConsumer incidents=new JmsIncidentConsumer()){
                controlAlerts.subscribe();passengerAlerts.subscribe();incidents.subscribe();
                await(()->{
                    BusDTO[] current=control.getFleetSnapshot();
                    for(BusDTO original:initialSnapshot){BusDTO latest=find(current,original.id);
                        if(latest.lastUpdated<=original.lastUpdated
                                ||(latest.x==original.x&&latest.y==original.y))return false;
                    }
                    return true;
                },100_000L,"télémétrie acquittée et position modifiée pour six bus");
                assertTrue(fleet.getTelemetryMetrics().getSuccessfulMessageCount()>=6L);
                assertNull(fleet.getLastTcpError());

                await(()->{
                    for(BusRoute route:routes){boolean etaAvailable=false;
                        for(ScheduledArrivalDTO arrival:passenger.getScheduledArrivals(route.stationIds[route.stationIds.length-1]))
                            if(("F5F-TEST-"+route.id).equals(arrival.tripId)&&arrival.etaAvailable)etaAvailable=true;
                        if(!etaAvailable)return false;
                    }
                    return true;
                },25_000L,"ETA planifiée et live disponible pour les six courses démarrées");
                fleet.pause();
                Thread.sleep(300L); // allow the single in-flight TCP candidate to settle before snapshot comparison

                for(BusRoute route:routes){
                    BusDTO serverBus=find(control.getFleetSnapshot(),route.id);
                    BusDTO passengerBus=find(passenger.getBusesForLine(route.lineId),route.id);
                    assertEquals(serverBus.x,passengerBus.x,0.000001,route.id+" position Control/Passenger");
                    assertEquals(serverBus.y,passengerBus.y,0.000001,route.id+" position Control/Passenger");
                    assertTrue(Math.abs(serverBus.lastUpdated-passengerBus.lastUpdated)<=1_500L,
                            route.id+" timestamps Control/Passenger remain within one telemetry interval");
                    assertTrue(System.currentTimeMillis()-serverBus.lastUpdated<=5_000L,route.id+" Control timestamp is fresh");
                    assertTrue(System.currentTimeMillis()-passengerBus.lastUpdated<=5_000L,route.id+" Passenger timestamp is fresh");
                    assertTrue(serverBus.lastUpdated>0L,route.id+" timestamp serveur");
                    EtaDTO[] etas=passenger.getEstimatedArrivals(route.stationIds[route.stationIds.length-1]);
                    boolean etaFound=false;for(EtaDTO eta:etas)if(route.id.equals(eta.busId)&&eta.estimatedMinutes>=0)etaFound=true;
                    assertTrue(etaFound,route.id+" ETA Passenger calculable après départ");
                }
                await(()->{
                    Object model=readField(controlUi.get(),"fleetModel");
                    @SuppressWarnings("unchecked") List<BusDTO> controlRows=(List<BusDTO>)invoke(model,"getBuses");
                    @SuppressWarnings("unchecked") Map<String,BusDTO> passengerRows=(Map<String,BusDTO>)readField(passengerUi.get(),"busById");
                    for(BusRoute route:routes){BusDTO cc=find(controlRows.toArray(new BusDTO[controlRows.size()]),route.id);BusDTO p=passengerRows.get(route.id);
                        if(cc==null||p==null||Math.abs(cc.x-p.x)>0.000001||Math.abs(cc.y-p.y)>0.000001)return false;}
                    return true;
                },8_000L,"positions concordantes dans les deux interfaces Swing");

                SimulatedBus delayed=fleet.getBuses().get(0);delayed.setDelayed(true);
                await(()->find(control.getFleetSnapshot(),delayed.getId()).status==BusStatus.EN_RETARD,
                        8_000L,"statut retard remonté à Control Center");
                assertEquals("RETARD",controlAlerts.receive(8_000L).getAlertType());
                assertEquals("RETARD",passengerAlerts.receive(8_000L).getAlertType());
                assertEquals("RETARD",incidents.receive(8_000L).getIncidentType());
                assertEquals(BusStatus.EN_RETARD,find(passenger.getBusesForLine(delayed.telemetry().getLineId()),delayed.getId()).status);
                await(()->{
                    @SuppressWarnings("unchecked") Map<String,BusDTO> passengerRows=(Map<String,BusDTO>)readField(passengerUi.get(),"busById");
                    BusDTO uiBus=passengerRows.get(delayed.getId());
                    return uiBus!=null&&uiBus.status==BusStatus.EN_RETARD;
                },8_000L,"Passenger reflète le retard du bus de test");
                fleet.resume();

                await(()->{
                    for(BusRoute route:routes){BusDTO current=find(control.getFleetSnapshot(),route.id);
                        String destination=route.stationIds[route.stationIds.length-1];
                        if(!destination.equals(current.targetStationId)||current.speedKmh>0.01)return false;
                    }
                    return true;
                },80_000L,"arrivée aux stations terminales des six courses");
            }
        }finally{
            try{closeWindow(simulatorUi.get());}finally{
              try{closeWindow(controlUi.get());}finally{
                try{closeWindow(passengerUi.get());}finally{
                    restoreProperty("citymove.corba.initialHost",previousCorbaHost);restoreProperty("citymove.corba.initialPort",previousCorbaPort);restoreProperty("citymove.profile",previousProfile);
                    if(fleet!=null)fleet.close();if(orb!=null)orb.destroy();
                    try{stopServer(server);}finally{if(orbd.isAlive()){orbd.destroy();if(!orbd.waitFor(5,TimeUnit.SECONDS))orbd.destroyForcibly();}}
                }
              }
            }
        }
    }

    private static Object readField(Object target,String name)throws Exception{Field field=target.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(target);}
    private static Object invoke(Object target,String name)throws Exception{Method method=target.getClass().getDeclaredMethod(name);method.setAccessible(true);return method.invoke(target);}
    private static void closeWindow(JFrame frame)throws Exception{if(frame==null)return;SwingUtilities.invokeAndWait(()->frame.dispatchEvent(new WindowEvent(frame,WindowEvent.WINDOW_CLOSING)));long deadline=System.currentTimeMillis()+5000L;while(frame.isDisplayable()&&System.currentTimeMillis()<deadline)Thread.sleep(25L);if(frame.isDisplayable())throw new AssertionError("Fenêtre de test non fermée proprement: "+frame.getTitle());}
    private static void restoreProperty(String key,String value){if(value==null)System.clearProperty(key);else System.setProperty(key,value);}

    private static Child startServer(String host,int namingPort,int tcpPort,String brokerUrl)throws Exception{
        Process process=new ProcessBuilder(javaExecutable(),"-D"+Context.PROVIDER_URL+"="+brokerUrl,"-cp",classPath(),CityMoveIntegratedServer.class.getName(),host,String.valueOf(namingPort),String.valueOf(tcpPort)).redirectErrorStream(true).start();return new Child(process);
    }
    private static void stopServer(Child child)throws Exception{if(child==null||!child.process.isAlive())return;child.process.getOutputStream().write("stop\n".getBytes(StandardCharsets.UTF_8));child.process.getOutputStream().flush();if(!child.process.waitFor(10,TimeUnit.SECONDS)){child.process.destroyForcibly();fail("Arrêt du serveur intégré expiré: "+child.log());}assertEquals(0,child.process.exitValue(),child.log());}
    private static BusDTO find(BusDTO[] buses,String id){for(BusDTO bus:buses)if(id.equals(bus.id))return bus;throw new AssertionError("Bus absent du snapshot CORBA: "+id);}
    private static boolean find(com.citymove.corba.AlertDTO[] alerts,String id){for(com.citymove.corba.AlertDTO alert:alerts)if(id.equals(alert.id))return true;return false;}
    private interface Condition{boolean check()throws Exception;}
    private static void await(Condition condition,long timeout,String what)throws Exception{long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(timeout);while(System.nanoTime()<deadline){try{if(condition.check())return;}catch(Exception ignored){}Thread.sleep(50L);}fail("Délai dépassé: "+what);}
    private static int freePort()throws Exception{try(ServerSocket socket=new ServerSocket(0)){return socket.getLocalPort();}}
    private static void awaitNameService(String host,int port,Process process)throws Exception{
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(15);Throwable failure=null;
        while(System.nanoTime()<deadline&&process.isAlive()){
            org.omg.CORBA.ORB orb=null;try{orb=org.omg.CORBA.ORB.init(new String[]{"-ORBInitialHost",host,"-ORBInitialPort",String.valueOf(port)},null);orb.resolve_initial_references("NameService");return;}
            catch(Exception ex){failure=ex;Thread.sleep(100L);}finally{if(orb!=null)orb.destroy();}
        }
        fail("ORBD non démarré: "+failure);
    }
    private static String classPath(){String cp=System.getProperty("surefire.test.class.path");if(cp==null)cp=System.getProperty("java.class.path");return cp;}
    private static String javaExecutable(){return jdkTool("java.exe");}
    private static String jdkTool(String tool){File dir=new File(System.getProperty("java.home"));while(dir!=null){File path=new File(new File(dir,"bin"),tool);if(path.isFile())return path.getAbsolutePath();dir=dir.getParentFile();}throw new IllegalStateException("JDK tool absent: "+tool);}
    private static final class Child{
        final Process process;final LinkedBlockingQueue<String> output=new LinkedBlockingQueue<String>();final StringBuilder lines=new StringBuilder();
        Child(Process p){process=p;Thread reader=new Thread(()->{try(BufferedReader in=new BufferedReader(new InputStreamReader(process.getInputStream(),StandardCharsets.UTF_8))){String line;while((line=in.readLine())!=null){synchronized(lines){lines.append(line).append('\n');}output.offer(line);}}catch(Exception ignored){}} ,"citymove-integrated-child-output");reader.setDaemon(true);reader.start();}
        String log(){synchronized(lines){return lines.toString();}}
    }
}

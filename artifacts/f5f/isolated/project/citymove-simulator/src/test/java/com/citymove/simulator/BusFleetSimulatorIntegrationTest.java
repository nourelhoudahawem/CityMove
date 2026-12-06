package com.citymove.simulator;

import com.citymove.common.model.Bus;
import com.citymove.common.model.BusState;
import com.citymove.server.messaging.AlertPublicationService;
import com.citymove.server.messaging.BusCommunicationMonitor;
import com.citymove.server.messaging.IncidentPublicationService;
import com.citymove.common.messaging.JmsAlertConsumer;
import com.citymove.server.messaging.JmsAlertProducer;
import com.citymove.common.messaging.JmsIncidentConsumer;
import com.citymove.server.messaging.JmsIncidentProducer;
import com.citymove.server.messaging.NetworkEventService;
import com.citymove.server.repository.DataSeeder;
import com.citymove.server.repository.NetworkRepository;
import com.citymove.server.tcp.TcpTelemetryServer;
import org.apache.activemq.broker.BrokerService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;
import java.net.ServerSocket;
import javax.naming.Context;

import static org.junit.jupiter.api.Assertions.*;

/** Scénarios réels : simulateur TCP, dépôt serveur et broker ActiveMQ. */
class BusFleetSimulatorIntegrationTest {
    private static BrokerService broker;
    private static String previousProviderUrl;
    private static String brokerUrl;

    @BeforeAll static void startBroker() throws Exception {
        previousProviderUrl=System.getProperty(Context.PROVIDER_URL);
        brokerUrl="tcp://127.0.0.1:"+freePort();
        System.setProperty(Context.PROVIDER_URL,brokerUrl);
        broker=new BrokerService();broker.setBrokerName("CityMoveSimulatorIntegrationBroker");broker.setPersistent(false);broker.setUseJmx(false);
        broker.addConnector(brokerUrl);broker.start();assertTrue(broker.waitUntilStarted());
    }
    @AfterAll static void stopBroker() throws Exception {if(broker!=null){broker.stop();broker.waitUntilStopped();}if(previousProviderUrl==null)System.clearProperty(Context.PROVIDER_URL);else System.setProperty(Context.PROVIDER_URL,previousProviderUrl);}

    @Test void sendsMovingFleetFaultsAndStopsCleanlyWithRealTopicAndQueue() throws Exception {
        NetworkRepository repository=seededRepository();
        try(JmsAlertConsumer control=new JmsAlertConsumer();JmsAlertConsumer passenger=new JmsAlertConsumer();
            JmsIncidentConsumer incident=new JmsIncidentConsumer();JmsAlertProducer alertProducer=new JmsAlertProducer();
            JmsIncidentProducer incidentProducer=new JmsIncidentProducer()) {
            control.subscribe();passenger.subscribe();incident.subscribe();
            NetworkEventService events=new NetworkEventService(new AlertPublicationService(repository,alertProducer),new IncidentPublicationService(repository,incidentProducer));
            try(TcpTelemetryServer tcp=new TcpTelemetryServer(repository,0,events)) {
                tcp.start();long firstTimestamp=repository.findBusById("BUS-101").get().getLastUpdated();
                BusFleetSimulator fleet=new BusFleetSimulator(3,"127.0.0.1",tcp.getPort(),100L,null);
                try {
                    assertEquals(3,fleet.getBuses().size());assertNotEquals(fleet.getBuses().get(0).getId(),fleet.getBuses().get(1).getId());
                    fleet.start();
                    await(()->repository.findBusById("BUS-101").get().getLastUpdated()>firstTimestamp,3000,"première télémétrie TCP");
                    double startX=repository.findBusById("BUS-101").get().getX();
                    await(()->repository.findBusById("BUS-101").get().getX()!=startX,3000,"déplacement du bus");

                    SimulatedBus first=fleet.getBuses().get(0);first.setDelayed(true);
                    await(()->repository.findBusById(first.getId()).get().getStatus()==BusState.EN_RETARD,3000,"état retard dans le repository TCP");
                    assertEquals("RETARD",control.receive(3000).getAlertType());
                    assertEquals("RETARD",passenger.receive(3000).getAlertType());
                    assertEquals("RETARD",incident.receive(3000).getIncidentType());

                    first.breakDown();await(()->repository.findBusById(first.getId()).get().getStatus()==BusState.EN_PANNE,3000,"état panne via TCP");
                    assertEquals("PANNE",control.receive(3000).getAlertType());
                    assertEquals("PANNE",passenger.receive(3000).getAlertType());
                    assertEquals("PANNE",incident.receive(3000).getIncidentType());
                    first.restart();await(()->repository.findBusById(first.getId()).get().getStatus()==BusState.EN_SERVICE,3000,"redémarrage via TCP");
                    assertEquals("REPRISE_SERVICE",control.receive(3000).getAlertType());
                    assertEquals("REPRISE_SERVICE",passenger.receive(3000).getAlertType());
                    assertEquals("REPRISE_SERVICE",incident.receive(3000).getIncidentType());
                    assertNull(control.receive(300),"des télémétries EN_SERVICE répétées ne doivent pas dupliquer REPRISE_SERVICE");
                    assertNull(passenger.receive(300));
                    assertNull(incident.receive(300));

                    Bus serverBus=repository.findBusById(first.getId()).get();long beforeSilence=serverBus.getLastUpdated();
                    first.setTelemetryEnabled(false);Thread.sleep(350L);
                    assertEquals(beforeSilence,repository.findBusById(first.getId()).get().getLastUpdated(),"le silence ne doit plus rafraîchir le serveur");
                    fleet.stop();assertFalse(fleet.isRunning());long stoppedAt=repository.findBusById(first.getId()).get().getLastUpdated();
                    Thread.sleep(250L);assertEquals(stoppedAt,repository.findBusById(first.getId()).get().getLastUpdated());
                } finally {fleet.close();}
            }
        }
    }

    @Test void reconnectsAfterTcpServerReturnsOnTheSamePort() throws Exception {
        NetworkRepository repository=seededRepository();TcpTelemetryServer first=new TcpTelemetryServer(repository,0);first.start();
        int port=first.getPort();long initial=repository.findBusById("BUS-101").get().getLastUpdated();
        BusFleetSimulator fleet=new BusFleetSimulator(1,"127.0.0.1",port,100L,null);
        try {
            fleet.start();await(()->repository.findBusById("BUS-101").get().getLastUpdated()>initial,3000,"connexion initiale");
            first.close();long disconnectedAt=repository.findBusById("BUS-101").get().getLastUpdated();Thread.sleep(350L);
            TcpTelemetryServer restarted=new TcpTelemetryServer(repository,port);restarted.start();
            try {
                await(()->repository.findBusById("BUS-101").get().getLastUpdated()>disconnectedAt,5000,"reconnexion après redémarrage TCP");
            } finally {restarted.close();}
        } finally {fleet.close();first.close();}
    }

    @Test void marksSilentBusOfflinePublishesJmsAndReturnsItOnlineAfterRestart() throws Exception {
        NetworkRepository repository=seededRepository();
        for (Bus seeded : repository.findAllBuses()) if (!"BUS-101".equals(seeded.getId())) repository.removeBus(seeded.getId());
        try(JmsAlertConsumer control=new JmsAlertConsumer();JmsAlertConsumer passenger=new JmsAlertConsumer();
            JmsIncidentConsumer incidents=new JmsIncidentConsumer();JmsAlertProducer alertProducer=new JmsAlertProducer();
            JmsIncidentProducer incidentProducer=new JmsIncidentProducer()) {
            control.subscribe();passenger.subscribe();incidents.subscribe();
            NetworkEventService events=new NetworkEventService(new AlertPublicationService(repository,alertProducer),
                    new IncidentPublicationService(repository,incidentProducer));
            try(TcpTelemetryServer tcp=new TcpTelemetryServer(repository,0,events);
                BusCommunicationMonitor monitor=new BusCommunicationMonitor(repository,events,400L,50L)) {
                tcp.start();monitor.start();BusFleetSimulator fleet=new BusFleetSimulator(1,"127.0.0.1",tcp.getPort(),80L,null);
                try {
                    while (incidents.receive(50L) != null) { /* purge des messages d'autres scénarios du broker partagé */ }
                    long initialTimestamp=repository.findBusById("BUS-101").get().getLastUpdated();
                    fleet.start();await(()->repository.findBusById("BUS-101").get().getLastUpdated()>initialTimestamp,3000,"première télémétrie");
                    fleet.getBuses().get(0).setTelemetryEnabled(false);
                    await(()->repository.findBusById("BUS-101").get().getStatus()==BusState.HORS_LIGNE,3000,"détection hors ligne");
                    assertEquals("SIGNAL_PERDU",control.receive(3000L).getAlertType());
                    assertEquals("SIGNAL_PERDU",passenger.receive(3000L).getAlertType());
                    assertEquals("SIGNAL_PERDU",incidents.receive(3000L).getIncidentType());
                    fleet.getBuses().get(0).restart();
                    await(()->repository.findBusById("BUS-101").get().getStatus()==BusState.EN_SERVICE,3000,"retour en ligne après reprise de télémétrie");
                    assertEquals("REPRISE_SERVICE",control.receive(3000L).getAlertType());
                    assertEquals("REPRISE_SERVICE",passenger.receive(3000L).getAlertType());
                    assertEquals("REPRISE_SERVICE",incidents.receive(3000L).getIncidentType());
                    assertNull(control.receive(300L),"une télémétrie EN_SERVICE répétée ne doit pas dupliquer REPRISE_SERVICE");
                    assertNull(passenger.receive(300L));
                    assertNull(incidents.receive(300L));
                } finally {fleet.close();}
            }
        }
    }

    private static NetworkRepository seededRepository(){NetworkRepository repository=new NetworkRepository();DataSeeder.seed(repository);return repository;}
    private static int freePort() throws Exception {try(ServerSocket socket=new ServerSocket(0)){return socket.getLocalPort();}}
    private interface Check{boolean ready();}
    private static void await(Check condition,long timeoutMillis,String description)throws Exception{
        long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while(System.nanoTime()<deadline){if(condition.ready())return;Thread.sleep(25L);}
        fail("Délai dépassé en attendant "+description);
    }
}

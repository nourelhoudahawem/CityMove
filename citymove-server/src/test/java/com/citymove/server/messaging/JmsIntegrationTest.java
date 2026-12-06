package com.citymove.server.messaging;

import com.citymove.common.messaging.JmsAlertConsumer;
import com.citymove.common.messaging.JmsIncidentConsumer;

import com.citymove.common.config.AppConfig;
import com.citymove.common.messaging.AlertMessage;
import com.citymove.common.messaging.IncidentMessage;
import com.citymove.common.model.Alert;
import com.citymove.common.model.AlertSeverity;
import com.citymove.common.model.Bus;
import com.citymove.common.model.BusState;
import com.citymove.common.model.BusTelemetry;
import com.citymove.common.model.IncidentType;
import com.citymove.common.model.Line;
import com.citymove.common.model.Station;
import com.citymove.common.protocol.TcpJsonCodec;
import com.citymove.common.protocol.TcpResponse;
import com.citymove.common.protocol.TcpTelemetryRequest;
import com.citymove.server.repository.NetworkRepository;
import com.citymove.server.corba.ControlServiceServant;
import com.citymove.server.tcp.TcpTelemetryServer;
import org.apache.activemq.broker.BrokerService;
import org.apache.activemq.command.ActiveMQDestination;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.jms.ConnectionFactory;
import javax.jms.Queue;
import javax.jms.Topic;
import javax.naming.Context;
import javax.naming.InitialContext;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Tests avec un vrai broker ActiveMQ TCP demarre pour toute la classe. */
class JmsIntegrationTest {

    private static BrokerService broker;
    private static String brokerUrl;
    private static String previousProviderUrl;

    @BeforeAll
    static void startBroker() throws Exception {
        previousProviderUrl = System.getProperty(Context.PROVIDER_URL);
        brokerUrl = "tcp://localhost:" + freePort();
        System.setProperty(Context.PROVIDER_URL, brokerUrl);
        startBrokerInstance();
    }

    private static void startBrokerInstance() throws Exception {
        broker = new BrokerService();
        broker.setBrokerName("CityMoveJmsIntegrationBroker");
        broker.setPersistent(false);
        broker.setUseJmx(false);
        broker.setDeleteAllMessagesOnStartup(true);
        broker.addConnector(brokerUrl);
        broker.start();
        assertTrue(broker.waitUntilStarted(), "ActiveMQ broker did not start.");
    }

    @AfterAll
    static void stopBroker() throws Exception {
        stopBrokerInstance();
        if (previousProviderUrl == null) System.clearProperty(Context.PROVIDER_URL);
        else System.setProperty(Context.PROVIDER_URL, previousProviderUrl);
    }

    private static void stopBrokerInstance() throws Exception {
        if (broker != null) {
            broker.stop();
            broker.waitUntilStopped();
            broker = null;
        }
    }

    private static int freePort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    @Test
    void shouldResolveConnectionFactoryTopicAndQueueThroughInitialContext() throws Exception {
        Context context = new InitialContext();
        try {
            ConnectionFactory factory = (ConnectionFactory) context.lookup(AppConfig.JNDI_CONNECTION_FACTORY);
            Topic topic = (Topic) context.lookup(AppConfig.JNDI_ALERTS_TOPIC);
            Queue queue = (Queue) context.lookup(AppConfig.JNDI_INCIDENTS_QUEUE);
            assertNotNull(factory);
            assertEquals(AppConfig.ACTIVEMQ_ALERTS_TOPIC,
                    ((ActiveMQDestination) topic).getPhysicalName());
            assertEquals(AppConfig.ACTIVEMQ_INCIDENTS_QUEUE,
                    ((ActiveMQDestination) queue).getPhysicalName());
        } finally {
            context.close();
        }
    }

    @Test
    void shouldDeliverTopicMessageToBothSubscribersAndQueueMessageToOneConsumer() throws Exception {
        try (JmsAlertConsumer controlCenter = new JmsAlertConsumer();
             JmsAlertConsumer passengers = new JmsAlertConsumer();
             JmsAlertProducer alertProducer = new JmsAlertProducer();
             JmsIncidentConsumer incidentConsumer = new JmsIncidentConsumer();
             JmsIncidentProducer incidentProducer = new JmsIncidentProducer()) {
            controlCenter.subscribe();
            passengers.subscribe();
            incidentConsumer.subscribe();

            AlertMessage alert = new AlertMessage("A-TOPIC", "BUS-9", "PANNE", "CRITICAL",
                    "Bus en panne", System.currentTimeMillis(), false);
            alertProducer.publish(alert);
            assertEquals("A-TOPIC", controlCenter.receive(5000L).getId());
            assertEquals("A-TOPIC", passengers.receive(5000L).getId());

            IncidentMessage incident = new IncidentMessage("I-QUEUE", "BUS-9", "L1", "PANNE",
                    "Bus immobilise", System.currentTimeMillis(), false, 0L);
            incidentProducer.publish(incident);
            assertEquals("I-QUEUE", incidentConsumer.receive(5000L).getId());
        }
    }

    @Test
    void shouldReconnectAnExistingAlertConsumerAfterBrokerRestart() throws Exception {
        try (JmsAlertConsumer control = new JmsAlertConsumer();
             JmsAlertConsumer passenger = new JmsAlertConsumer()) {
            control.subscribe();
            passenger.subscribe();
            assertNull(control.receive(100L));
            assertNull(passenger.receive(100L));
            stopBrokerInstance();
            startBrokerInstance();

            ensureConsumerReconnected(control, 10000L);
            ensureConsumerReconnected(passenger, 10000L);

            try (JmsAlertProducer producer = new JmsAlertProducer()) {
                producer.publish(new AlertMessage("A-RECONNECT", "BUS-1", "PANNE", "CRITICAL",
                        "Reconnexion", System.currentTimeMillis(), false));
                assertEquals("A-RECONNECT", control.receive(5000L).getId());
                assertEquals("A-RECONNECT", passenger.receive(5000L).getId());
            }
        }
    }

    @Test
    void shouldReconnectAnExistingIncidentConsumerAfterBrokerRestart() throws Exception {
        try (JmsIncidentConsumer incidentConsumer = new JmsIncidentConsumer()) {
            incidentConsumer.subscribe();
            assertNull(incidentConsumer.receive(100L));
            stopBrokerInstance();
            startBrokerInstance();

            ensureIncidentConsumerReconnected(incidentConsumer, 10000L);

            try (JmsIncidentProducer producer = new JmsIncidentProducer()) {
                producer.publish(new IncidentMessage("I-RECONNECT", "BUS-3", "L1", "PANNE",
                        "Incident apres reconnexion", System.currentTimeMillis(), false, 0L));
                IncidentMessage received = incidentConsumer.receive(5000L);
                assertNotNull(received);
                assertEquals("I-RECONNECT", received.getId());
            }
        }
    }

    @Test
    void shouldRetryAnIncidentQueuedWhileBrokerIsUnavailable() throws Exception {
        try (JmsIncidentProducer producer = new JmsIncidentProducer()) {
            stopBrokerInstance();
            IncidentMessage expected = new IncidentMessage("I-OUTBOX", "BUS-2", "L1", "PANNE",
                    "Reprise de publication", System.currentTimeMillis(), false, 0L);
            producer.publish(expected);
            assertEquals(1, producer.pendingCount());
            startBrokerInstance();
            awaitOutboxDrained(producer, 10000L);
            try (JmsIncidentConsumer consumer = new JmsIncidentConsumer()) {
                IncidentMessage received = consumer.receive(5000L);
                assertNotNull(received);
                assertEquals(expected.getId(), received.getId());
                assertNull(consumer.receive(200L), "Une publication acceptée ne doit pas être dupliquée.");
            }
        }
    }

    @Test
    void shouldRejectMessagesWhenOutboxCapacityIsReachedAndCloseWithPendingMessages() throws Exception {
        stopBrokerInstance();
        JmsAlertProducer producer = new JmsAlertProducer();
        try {
            for (int i = 0; i < 1000; i++) {
                producer.publish(new AlertMessage("A-CAPACITY-" + i, "BUS-2", "PANNE", "CRITICAL",
                        "Capacité Outbox", System.currentTimeMillis(), false));
            }
            assertEquals(1000, producer.pendingCount());
            assertThrows(javax.jms.JMSException.class, () -> producer.publish(
                    new AlertMessage("A-OVERFLOW", "BUS-2", "PANNE", "CRITICAL",
                            "Dépassement Outbox", System.currentTimeMillis(), false)));
        } finally {
            producer.close();
            startBrokerInstance();
        }
        assertEquals(1000, producer.pendingCount(), "La fermeture signale clairement les messages non envoyés.");
    }

    @Test
    void shouldPublishOnlyImportantTcpStateChangesAndSendIncidentToQueue() throws Exception {
        NetworkRepository repository = new NetworkRepository();
        saveTestRoute(repository);
        repository.saveBus(new Bus("BUS-TCP", "TCP-001", "L1", 40, 10.0, 0.0, 30.0,
                BusState.EN_SERVICE, "ST-2", System.currentTimeMillis()));

        try (JmsAlertConsumer controlCenter = new JmsAlertConsumer();
             JmsAlertConsumer passengers = new JmsAlertConsumer();
             JmsIncidentConsumer incidents = new JmsIncidentConsumer();
             JmsAlertProducer alertProducer = new JmsAlertProducer();
             JmsIncidentProducer incidentProducer = new JmsIncidentProducer()) {
            controlCenter.subscribe();
            passengers.subscribe();
            incidents.subscribe();

            NetworkEventService eventService = new NetworkEventService(
                    new AlertPublicationService(repository, alertProducer),
                    new IncidentPublicationService(repository, incidentProducer));
            try (TcpTelemetryServer tcp = new TcpTelemetryServer(repository, 0, eventService)) {
                tcp.start();
                long baseTimestamp = System.currentTimeMillis() + 100L;
                TcpResponse response = sendTelemetry(tcp.getPort(), BusState.EN_PANNE, 10.0, 0.0, baseTimestamp);
                assertTrue(response.isSuccess());

                AlertMessage controlAlert = controlCenter.receive(5000L);
                AlertMessage passengerAlert = passengers.receive(5000L);
                IncidentMessage incident = incidents.receive(5000L);
                assertNotNull(controlAlert);
                assertNotNull(passengerAlert);
                assertNotNull(incident);
                assertEquals("PANNE", controlAlert.getAlertType());
                assertEquals("BUS-TCP", passengerAlert.getBusId());
                assertEquals(IncidentType.PANNE.name(), incident.getIncidentType());
                assertEquals(1, repository.findAllAlerts().size());
                assertEquals(1, repository.findAllIncidents().size());

                assertTrue(sendTelemetry(tcp.getPort(), BusState.EN_PANNE, 10.0, 0.0, baseTimestamp + 1L).isSuccess());
                assertNull(controlCenter.receive(300L), "A normal repeated telemetry must not create an alert.");
                assertNull(passengers.receive(300L));
                assertNull(incidents.receive(300L));

                assertTrue(sendTelemetry(tcp.getPort(), BusState.EN_SERVICE, 12.0, 30.0, baseTimestamp + 2L).isSuccess());
                assertEquals("REPRISE_SERVICE", controlCenter.receive(5000L).getAlertType());
                assertEquals("REPRISE_SERVICE", passengers.receive(5000L).getAlertType());
                assertEquals(IncidentType.REPRISE_SERVICE.name(), incidents.receive(5000L).getIncidentType());

                assertTrue(sendTelemetry(tcp.getPort(), BusState.EN_SERVICE, 14.0, 30.0, baseTimestamp + 3L).isSuccess());
                assertNull(controlCenter.receive(300L), "Repeated EN_SERVICE telemetry must not duplicate REPRISE_SERVICE.");
                assertNull(passengers.receive(300L));
                assertNull(incidents.receive(300L));

                List<Alert> alerts = repository.findAllAlerts();
                Alert criticalAlert = alerts.stream()
                        .filter(alert -> alert.getSeverity() == AlertSeverity.CRITICAL)
                        .findFirst().orElse(null);
                assertNotNull(criticalAlert, "L'alerte panne critique doit être conservée.");
                assertFalse(criticalAlert.isAcknowledged());
            }
        }
    }

    @Test
    void shouldPublishAlertAndIncidentWhenBusStopsReporting() throws Exception {
        NetworkRepository repository = new NetworkRepository();
        saveTestRoute(repository);
        repository.saveBus(new Bus("BUS-STALE", "STALE-001", "L1", 40, 10.0, 20.0, 30.0,
                BusState.EN_SERVICE, "ST-1", System.currentTimeMillis() - 5000L));

        try (JmsAlertConsumer controlCenter = new JmsAlertConsumer();
             JmsIncidentConsumer incidents = new JmsIncidentConsumer();
             JmsAlertProducer alertProducer = new JmsAlertProducer();
             JmsIncidentProducer incidentProducer = new JmsIncidentProducer();
             BusCommunicationMonitor monitor = new BusCommunicationMonitor(repository,
                     new NetworkEventService(new AlertPublicationService(repository, alertProducer),
                             new IncidentPublicationService(repository, incidentProducer)), 1000L)) {
            controlCenter.subscribe();
            incidents.subscribe();

            monitor.checkForLostBuses();
            AlertMessage alert = controlCenter.receive(5000L);
            IncidentMessage incident = incidents.receive(5000L);
            assertNotNull(alert);
            assertEquals("SIGNAL_PERDU", alert.getAlertType());
            assertNotNull(incident);
            assertEquals("SIGNAL_PERDU", incident.getIncidentType());
            assertEquals(BusState.HORS_LIGNE, repository.findBusById("BUS-STALE").get().getStatus());
        }
    }

    @Test
    void shouldPublishOneEventForAControlStatusChange() throws Exception {
        NetworkRepository repository = new NetworkRepository();
        saveTestRoute(repository);
        repository.saveBus(new Bus("BUS-CONTROL", "CTRL-001", "L1", 40, 0, 0, 0,
                BusState.EN_SERVICE, "ST-1", System.currentTimeMillis()));
        try (JmsAlertConsumer first = new JmsAlertConsumer(); JmsAlertConsumer second = new JmsAlertConsumer();
             JmsIncidentConsumer incidents = new JmsIncidentConsumer();
             JmsAlertProducer alertProducer = new JmsAlertProducer(); JmsIncidentProducer incidentProducer = new JmsIncidentProducer()) {
            first.subscribe();
            second.subscribe();
            incidents.subscribe();

            NetworkEventService events = new NetworkEventService(new AlertPublicationService(repository, alertProducer),
                    new IncidentPublicationService(repository, incidentProducer));
            ControlServiceServant control = new ControlServiceServant(repository, events);
            control.updateBusStatus("BUS-CONTROL", com.citymove.corba.BusStatus.EN_PANNE);
            assertEquals("PANNE", first.receive(5000L).getAlertType());
            assertEquals("PANNE", second.receive(5000L).getAlertType());
            assertEquals("PANNE", incidents.receive(5000L).getIncidentType());
            control.updateBusStatus("BUS-CONTROL", com.citymove.corba.BusStatus.EN_PANNE);
            assertNull(first.receive(300L), "Même état : pas de doublon");
            assertEquals(1, repository.findAllAlerts().size());
            assertEquals(BusState.EN_PANNE, repository.findBusById("BUS-CONTROL").get().getStatus());

            control.updateBusStatus("BUS-CONTROL", com.citymove.corba.BusStatus.EN_SERVICE);
            assertEquals("REPRISE_SERVICE", first.receive(5000L).getAlertType());
            assertEquals("REPRISE_SERVICE", second.receive(5000L).getAlertType());
            assertEquals("REPRISE_SERVICE", incidents.receive(5000L).getIncidentType());
            control.updateBusStatus("BUS-CONTROL", com.citymove.corba.BusStatus.EN_SERVICE);
            assertNull(first.receive(300L), "Même état EN_SERVICE : pas de doublon");
            assertNull(second.receive(300L), "Même état EN_SERVICE : pas de doublon pour le second abonné");
            assertNull(incidents.receive(300L), "Même état EN_SERVICE : pas de doublon");
            assertEquals(2, repository.findAllAlerts().size());
            assertEquals(2, repository.findAllIncidents().size());
            assertEquals(BusState.EN_SERVICE, repository.findBusById("BUS-CONTROL").get().getStatus());

            control.updateBusStatus("BUS-CONTROL", com.citymove.corba.BusStatus.EN_RETARD);
            assertEquals("RETARD", first.receive(5000L).getAlertType());
            assertEquals("RETARD", second.receive(5000L).getAlertType());
            assertEquals("RETARD", incidents.receive(5000L).getIncidentType());
        }
    }

    @Test
    void shouldCloseJmsResourcesCleanly() throws Exception {
        JmsAlertConsumer alertConsumer = new JmsAlertConsumer();
        JmsIncidentConsumer incidentConsumer = new JmsIncidentConsumer();
        JmsAlertProducer alertProducer = new JmsAlertProducer();
        JmsIncidentProducer incidentProducer = new JmsIncidentProducer();

        alertConsumer.subscribe();
        incidentConsumer.subscribe();
        assertTrue(alertConsumer.isConnected());
        assertTrue(incidentConsumer.isConnected());

        alertConsumer.close();
        incidentConsumer.close();
        alertProducer.close();
        incidentProducer.close();

        assertFalse(alertConsumer.isConnected());
        assertFalse(incidentConsumer.isConnected());
    }

    @Test
    void shouldCloseConsumerWhileReceiveIsBlocked() throws Exception {
        final JmsAlertConsumer consumer = new JmsAlertConsumer();
        consumer.subscribe();
        final CountDownLatch receiving = new CountDownLatch(1);
        final java.util.concurrent.FutureTask<Throwable> receive =
                new java.util.concurrent.FutureTask<Throwable>(() -> {
                    receiving.countDown();
                    try { consumer.receive(30000L); return null; }
                    catch (Throwable ex) { return ex; }
                });
        Thread thread = new Thread(receive, "jms-close-receive-test");
        thread.setDaemon(true);
        thread.start();
        assertTrue(receiving.await(2L, TimeUnit.SECONDS));
        consumer.close();
        receive.get(3L, TimeUnit.SECONDS);
        assertFalse(thread.isAlive(), "La fermeture doit débloquer receive sans attendre son délai maximal.");
    }

    private static TcpResponse sendTelemetry(int port, BusState state, double x, double speedKmh, long timestamp)
            throws Exception {
        BusTelemetry telemetry = new BusTelemetry("BUS-TCP", "L1", x, 0.0, speedKmh, state,
                "ST-2", timestamp);
        String json = TcpJsonCodec.encodeRequest(TcpTelemetryRequest.telemetry(telemetry));
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port);
             BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(
                     socket.getOutputStream(), StandardCharsets.UTF_8));
             BufferedReader reader = new BufferedReader(new InputStreamReader(
                     socket.getInputStream(), StandardCharsets.UTF_8))) {
            socket.setSoTimeout(5000);
            writer.write(json);
            writer.newLine();
            writer.flush();
            return TcpJsonCodec.decodeResponse(reader.readLine());
        }
    }

    private static void ensureConsumerReconnected(JmsAlertConsumer consumer, long timeoutMillis) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            try {
                consumer.receive(100L);
                return;
            } catch (javax.jms.JMSException disconnected) {
                Thread.sleep(100L);
            }
        }
        throw new IllegalStateException("Le consommateur d'alertes n'a pas pu se reconnecter.");
    }

    private static void ensureIncidentConsumerReconnected(JmsIncidentConsumer consumer, long timeoutMillis) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            try {
                consumer.receive(100L);
                return;
            } catch (javax.jms.JMSException disconnected) {
                Thread.sleep(100L);
            }
        }
        throw new IllegalStateException("Le consommateur d'incidents n'a pas pu se reconnecter.");
    }

    private static void awaitOutboxDrained(JmsIncidentProducer producer, long timeoutMillis) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            if (producer.pendingCount() == 0) return;
            Thread.sleep(25L);
        }
        throw new IllegalStateException("L'Outbox n'a pas vidé le message après le redémarrage du broker.");
    }

    private static void saveTestRoute(NetworkRepository repository) {
        repository.saveStation(new Station("ST-1", "Station 1", 0.0, 0.0));
        repository.saveStation(new Station("ST-2", "Station 2", 100.0, 0.0));
        repository.saveLine(new Line("L1", "Ligne 1", "#112233", Arrays.asList("ST-1", "ST-2")));
    }
}

package com.citymove.simulator;

import com.citymove.common.config.AppConfig;
import com.citymove.common.messaging.AlertMessage;
import com.citymove.common.messaging.IncidentMessage;
import com.citymove.common.messaging.JmsAlertConsumer;
import com.citymove.common.messaging.JmsIncidentConsumer;
import com.citymove.common.model.BusState;
import com.citymove.common.model.BusTelemetry;
import com.citymove.common.protocol.TcpResponse;
import com.citymove.corba.AdminService;
import com.citymove.corba.AdminServiceHelper;
import com.citymove.corba.AlertDTO;
import com.citymove.corba.BusDTO;
import com.citymove.corba.BusStatus;
import com.citymove.corba.ControlService;
import com.citymove.corba.ControlServiceHelper;
import com.citymove.corba.EtaDTO;
import com.citymove.corba.IncidentDTO;
import com.citymove.corba.PassengerService;
import com.citymove.corba.PassengerServiceHelper;
import com.citymove.corba.ScheduledArrivalDTO;
import com.citymove.corba.ScheduledStopDTO;
import com.citymove.corba.ScheduledTripDTO;
import com.citymove.server.CityMoveIntegratedServer;
import org.apache.activemq.broker.BrokerService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.omg.CORBA.ORB;
import org.omg.CosNaming.NamingContextExt;
import org.omg.CosNaming.NamingContextExtHelper;

import javax.naming.Context;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Integrated F3C verification across CORBA, shared NetworkRepository, TCP telemetry, and JMS. */
class PhaseCF3CoherenceIntegratedTest {
    private static final String HOST = "127.0.0.1";
    private static final String LINE = "F3C-LINE";
    private static final String BUS = "F3C-BUS";
    private static final String ST_A = "F3C-ST-A";
    private static final String ST_B = "F3C-ST-B";
    private static final String ST_C = "F3C-ST-C";
    private static final String TRIP_1 = "F3C-TRIP-1";
    private static final String TRIP_MISSED = "F3C-TRIP-MISSED";

    private static BrokerService broker;
    private static String brokerUrl;
    private static String previousProviderUrl;

    @BeforeAll
    static void startBroker() throws Exception {
        previousProviderUrl = System.getProperty(Context.PROVIDER_URL);
        brokerUrl = "tcp://localhost:" + freePort();
        System.setProperty(Context.PROVIDER_URL, brokerUrl);
        broker = new BrokerService();
        broker.setBrokerName("CityMovePhaseCF3Broker");
        broker.setPersistent(false);
        broker.setUseJmx(false);
        broker.setDeleteAllMessagesOnStartup(true);
        broker.addConnector(brokerUrl);
        broker.start();
        assertTrue(broker.waitUntilStarted(), "Embedded ActiveMQ broker did not start.");
    }

    @AfterAll
    static void stopBroker() throws Exception {
        if (broker != null) {
            broker.stop();
            broker.waitUntilStopped();
            broker = null;
        }
        if (previousProviderUrl == null) System.clearProperty(Context.PROVIDER_URL);
        else System.setProperty(Context.PROVIDER_URL, previousProviderUrl);
    }

    @Test
    void verifiesEndToEndCorbaRepositoryTcpJmsAndPassengerCoherence() throws Exception {
        int namingPort = freePort();
        int activationPort = freePort();
        int tcpPort = freePort();
        Child orbd = new Child(new ProcessBuilder(jdkTool("orbd.exe"), "-port", String.valueOf(activationPort),
                "-ORBInitialHost", HOST,
                "-ORBInitialPort", String.valueOf(namingPort)).redirectErrorStream(true).start());
        Child server = null;
        ORB orb = null;
        try {
            awaitNameService(namingPort, orbd);
            server = startIntegratedServer(namingPort, tcpPort);
            String ready = server.output.poll(25, TimeUnit.SECONDS);
            assertNotNull(ready, "Integrated server did not print READY: " + server.log());
            assertTrue(ready.startsWith("READY CORBA"), server.log());

            orb = ORB.init(new String[]{"-ORBInitialHost", HOST, "-ORBInitialPort", String.valueOf(namingPort)}, null);
            NamingContextExt naming = NamingContextExtHelper.narrow(orb.resolve_initial_references("NameService"));
            AdminService admin = AdminServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_ADMIN_SERVICE));
            ControlService control = ControlServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_CONTROL_SERVICE));
            PassengerService passenger = PassengerServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_PASSENGER_SERVICE));

            try (JmsAlertConsumer controlAlerts = new JmsAlertConsumer();
                 JmsAlertConsumer passengerAlerts = new JmsAlertConsumer();
                 JmsIncidentConsumer incidents = new JmsIncidentConsumer()) {
                controlAlerts.subscribe();
                passengerAlerts.subscribe();
                incidents.subscribe();

                // 1. CORBA creation of route, bus, active trip, and missed trip
                admin.addStation(ST_A, "F3C Origine", 0.0, 0.0);
                admin.addStation(ST_B, "F3C Intermediaire", 10.0, 0.0);
                admin.addStation(ST_C, "F3C Terminus", 20.0, 0.0);
                admin.addLine(LINE, "Ligne F3C", "#224466", new String[]{ST_A, ST_B, ST_C});
                admin.addBus(BUS, "F3C-PLATE", LINE);
                assertEquals(BusStatus.HORS_LIGNE, findBus(control.getFleetSnapshot(), BUS).status);

                control.updateBusStatus(BUS, BusStatus.EN_SERVICE);
                assertBusEventPublishedOnce("REPRISE_SERVICE", controlAlerts, passengerAlerts, incidents);
                control.updateBusStatus(BUS, BusStatus.EN_SERVICE);
                assertNoBusEvent(controlAlerts, passengerAlerts, incidents, 300L);

                long now = System.currentTimeMillis();
                long departure1 = now + 1500L;
                admin.createScheduledTrip(new ScheduledTripDTO(TRIP_1, LINE, BUS, departure1,
                        new ScheduledStopDTO[]{
                                new ScheduledStopDTO(ST_A, departure1),
                                new ScheduledStopDTO(ST_B, departure1 + 60_000L),
                                new ScheduledStopDTO(ST_C, departure1 + 120_000L)
                        }));
                admin.createScheduledTrip(new ScheduledTripDTO(TRIP_MISSED, LINE, "", now - 6_000L,
                        new ScheduledStopDTO[]{
                                new ScheduledStopDTO(ST_A, now - 6_000L),
                                new ScheduledStopDTO(ST_B, now + 60_000L),
                                new ScheduledStopDTO(ST_C, now + 120_000L)
                        }));

                assertNull(findArrival(passenger.getScheduledArrivals(ST_C), TRIP_MISSED),
                        "A missed scheduled trip must not be presented as active or upcoming.");
                ScheduledArrivalDTO plannedBeforeStart = findArrival(passenger.getScheduledArrivals(ST_B), TRIP_1);
                assertNotNull(plannedBeforeStart);
                assertFalse(plannedBeforeStart.etaAvailable, "Planned trip before start must not fabricate live ETA.");

                // 2. Valid TCP scheduled trip start and progression
                awaitWallClock(departure1);
                TcpTelemetryClient tcp = new TcpTelemetryClient(HOST, tcpPort);
                long ts = Math.max(System.currentTimeMillis(), findBus(control.getFleetSnapshot(), BUS).lastUpdated + 10L);
                assertTrue(tcp.send(scheduledTelemetry(0.0, 20.0, BusState.EN_SERVICE, ST_B, ts)).isSuccess());
                ts += 10L;
                assertTrue(tcp.send(scheduledTelemetry(5.0, 15.0, BusState.EN_SERVICE, ST_B, ts)).isSuccess());

                BusDTO remoteControl = findBus(control.getFleetSnapshot(), BUS);
                BusDTO remotePassenger = findBus(passenger.getBusesForLine(LINE), BUS);
                assertEquals(5.0, remoteControl.x, 1e-6);
                assertEquals(remoteControl.x, remotePassenger.x, 1e-6);
                assertEquals(remoteControl.lastUpdated, remotePassenger.lastUpdated);
                assertEquals(BusStatus.EN_SERVICE, remoteControl.status);
                assertNoBusEvent(controlAlerts, passengerAlerts, incidents, 250L);

                ScheduledArrivalDTO activeEta = findArrival(passenger.getScheduledArrivals(ST_B), TRIP_1);
                assertNotNull(activeEta);
                assertTrue(activeEta.etaAvailable, "Active EN_SERVICE trip must expose live ETA.");
                assertTrue(activeEta.estimatedMinutes >= 1);
                assertNotNull(findEta(passenger.getEstimatedArrivals(ST_B), BUS));

                // 3. Rejected TCP telemetry must not alter repository state or publish JMS events
                int alertsBeforeReject = busAlerts(control.getRecentAlerts(), BUS).size();
                int incidentsBeforeReject = busIncidents(control.getRecentIncidents(), BUS).size();
                BusTelemetry wrongTrip = new BusTelemetry(BUS, "WRONG-TRIP", LINE, 8.0, 0.0, 25.0,
                        BusState.EN_PANNE, ST_B, ts + 10L);
                wrongTrip.setMotionMode("SCHEDULED_TRIP");
                assertFalse(tcp.send(wrongTrip).isSuccess(), "Wrong tripId telemetry must be rejected.");
                assertFalse(tcp.send(scheduledTelemetry(8.0, 30.0, BusState.EN_PANNE, ST_B, ts + 11L)).isSuccess(),
                        "Moving EN_PANNE telemetry must be rejected.");

                BusDTO afterRejected = findBus(control.getFleetSnapshot(), BUS);
                assertEquals(remoteControl.x, afterRejected.x, 0.0);
                assertEquals(remoteControl.status, afterRejected.status);
                assertEquals(remoteControl.lastUpdated, afterRejected.lastUpdated);
                assertEquals(alertsBeforeReject, busAlerts(control.getRecentAlerts(), BUS).size());
                assertEquals(incidentsBeforeReject, busIncidents(control.getRecentIncidents(), BUS).size());
                assertNoBusEvent(controlAlerts, passengerAlerts, incidents, 250L);

                // 4. Transition to EN_PANNE -> PANNE once, Passenger ETA disabled, no duplicate
                ts += 20L;
                assertTrue(tcp.send(scheduledTelemetry(5.0, 0.0, BusState.EN_PANNE, ST_B, ts)).isSuccess());
                assertBusEventPublishedOnce("PANNE", controlAlerts, passengerAlerts, incidents);
                assertEquals(BusStatus.EN_PANNE, findBus(control.getFleetSnapshot(), BUS).status);
                assertNull(findEta(passenger.getEstimatedArrivals(ST_B), BUS),
                        "Broken-down bus must not appear in Passenger live ETAs.");
                ScheduledArrivalDTO brokenTripArrival = findArrival(passenger.getScheduledArrivals(ST_B), TRIP_1);
                assertNotNull(brokenTripArrival);
                assertFalse(brokenTripArrival.etaAvailable, "Broken-down trip must disable live ETA.");

                ts += 10L;
                assertTrue(tcp.send(scheduledTelemetry(5.0, 0.0, BusState.EN_PANNE, ST_B, ts)).isSuccess());
                assertNoBusEvent(controlAlerts, passengerAlerts, incidents, 250L);

                // 5. Transition to EN_SERVICE -> REPRISE_SERVICE once, no duplicate on continued EN_SERVICE
                ts += 10L;
                assertTrue(tcp.send(scheduledTelemetry(5.0, 20.0, BusState.EN_SERVICE, ST_B, ts)).isSuccess());
                assertBusEventPublishedOnce("REPRISE_SERVICE", controlAlerts, passengerAlerts, incidents);
                ScheduledArrivalDTO resumedEta = findArrival(passenger.getScheduledArrivals(ST_B), TRIP_1);
                assertNotNull(resumedEta);
                assertTrue(resumedEta.etaAvailable, "Resumed EN_SERVICE trip must restore live ETA.");

                ts += 10L;
                assertTrue(tcp.send(scheduledTelemetry(8.0, 20.0, BusState.EN_SERVICE, ST_B, ts)).isSuccess());
                assertNoBusEvent(controlAlerts, passengerAlerts, incidents, 250L);

                // Transition to EN_RETARD -> RETARD once, then back to EN_SERVICE -> REPRISE_SERVICE once
                ts += 10L;
                assertTrue(tcp.send(scheduledTelemetry(9.0, 10.0, BusState.EN_RETARD, ST_B, ts)).isSuccess());
                assertBusEventPublishedOnce("RETARD", controlAlerts, passengerAlerts, incidents);
                ScheduledArrivalDTO delayedEta = findArrival(passenger.getScheduledArrivals(ST_B), TRIP_1);
                assertNotNull(delayedEta);
                assertTrue(delayedEta.etaAvailable);

                ts += 10L;
                assertTrue(tcp.send(scheduledTelemetry(10.0, 20.0, BusState.EN_SERVICE, ST_C, ts)).isSuccess());
                assertBusEventPublishedOnce("REPRISE_SERVICE", controlAlerts, passengerAlerts, incidents);
                assertNull(findArrival(passenger.getScheduledArrivals(ST_B), TRIP_1),
                        "Passed stop B must be excluded once next target advances to C.");

                // Complete trip at terminus C -> excluded from Passenger scheduled arrivals
                ts += 10L;
                assertTrue(tcp.send(scheduledTelemetry(20.0, 0.0, BusState.EN_SERVICE, ST_C, ts)).isSuccess());
                assertNull(findArrival(passenger.getScheduledArrivals(ST_C), TRIP_1),
                        "Completed scheduled trip must be removed from Passenger arrivals.");
                assertNoBusEvent(controlAlerts, passengerAlerts, incidents, 250L);

                // 6. Signal loss monitored by integrated server -> HORS_LIGNE + SIGNAL_PERDU once
                assertBusEventPublishedOnce("SIGNAL_PERDU", controlAlerts, passengerAlerts, incidents, 45_000L);
                assertEquals(BusStatus.HORS_LIGNE, findBus(control.getFleetSnapshot(), BUS).status);
                assertNull(findEta(passenger.getEstimatedArrivals(ST_C), BUS),
                        "Offline bus must not appear in Passenger live ETAs.");
                assertNoBusEvent(controlAlerts, passengerAlerts, incidents, 6_000L);

                // Recover from HORS_LIGNE via CORBA -> REPRISE_SERVICE once, no duplicate on repeat
                control.updateBusStatus(BUS, BusStatus.EN_SERVICE);
                assertBusEventPublishedOnce("REPRISE_SERVICE", controlAlerts, passengerAlerts, incidents);
                control.updateBusStatus(BUS, BusStatus.EN_SERVICE);
                assertNoBusEvent(controlAlerts, passengerAlerts, incidents, 250L);

                // Verify repository alerts and incidents match the JMS transitions
                List<AlertDTO> busAlerts = busAlerts(control.getRecentAlerts(), BUS);
                List<IncidentDTO> busIncidents = busIncidents(control.getRecentIncidents(), BUS);
                assertEquals(7, busAlerts.size(), "Expected exactly 7 status transition alerts for F3C-BUS.");
                assertEquals(7, busIncidents.size(), "Expected exactly 7 status transition incidents for F3C-BUS.");
                System.out.println("PHASE_C_COHERENCE alerts=" + busAlerts.size()
                        + " incidents=" + busIncidents.size() + " status=PASS");
            }
        } finally {
            if (orb != null) orb.destroy();
            try {
                stopServer(server);
            } finally {
            stopProcess(orbd.process);
            }
        }
    }

    private static BusTelemetry scheduledTelemetry(double x, double speedKmh, BusState state,
                                                   String targetStationId, long timestamp) {
        BusTelemetry telemetry = new BusTelemetry(BUS, TRIP_1, LINE, x, 0.0, speedKmh, state,
                targetStationId, timestamp);
        telemetry.setMotionMode("SCHEDULED_TRIP");
        return telemetry;
    }

    private static void assertBusEventPublishedOnce(String expectedType,
                                                    JmsAlertConsumer controlAlerts,
                                                    JmsAlertConsumer passengerAlerts,
                                                    JmsIncidentConsumer incidents) throws Exception {
        assertBusEventPublishedOnce(expectedType, controlAlerts, passengerAlerts, incidents, 5_000L);
    }

    private static void assertBusEventPublishedOnce(String expectedType,
                                                    JmsAlertConsumer controlAlerts,
                                                    JmsAlertConsumer passengerAlerts,
                                                    JmsIncidentConsumer incidents,
                                                    long timeoutMillis) throws Exception {
        AlertMessage controlAlert = receiveAlertForBus(controlAlerts, BUS, timeoutMillis);
        AlertMessage passengerAlert = receiveAlertForBus(passengerAlerts, BUS, timeoutMillis);
        IncidentMessage incident = receiveIncidentForBus(incidents, BUS, timeoutMillis);
        assertNotNull(controlAlert, "Missing Control Center JMS alert " + expectedType);
        assertNotNull(passengerAlert, "Missing Passenger JMS alert " + expectedType);
        assertNotNull(incident, "Missing JMS incident " + expectedType);
        assertEquals(expectedType, controlAlert.getAlertType());
        assertEquals(expectedType, passengerAlert.getAlertType());
        assertEquals(controlAlert.getId(), passengerAlert.getId());
        assertEquals(expectedType, incident.getIncidentType());
    }

    private static void assertNoBusEvent(JmsAlertConsumer controlAlerts,
                                         JmsAlertConsumer passengerAlerts,
                                         JmsIncidentConsumer incidents,
                                         long windowMillis) throws Exception {
        assertNull(receiveAlertForBus(controlAlerts, BUS, windowMillis),
                "Unexpected duplicate/spurious Control Center alert for " + BUS);
        assertNull(receiveAlertForBus(passengerAlerts, BUS, windowMillis),
                "Unexpected duplicate/spurious Passenger alert for " + BUS);
        assertNull(receiveIncidentForBus(incidents, BUS, windowMillis),
                "Unexpected duplicate/spurious incident for " + BUS);
    }

    private static AlertMessage receiveAlertForBus(JmsAlertConsumer consumer, String busId, long timeoutMillis)
            throws Exception {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while (true) {
            long remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
            if (remaining <= 0L) return null;
            AlertMessage message = consumer.receive(remaining);
            if (message == null) return null;
            if (busId.equals(message.getBusId())) return message;
        }
    }

    private static IncidentMessage receiveIncidentForBus(JmsIncidentConsumer consumer, String busId, long timeoutMillis)
            throws Exception {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while (true) {
            long remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
            if (remaining <= 0L) return null;
            IncidentMessage message = consumer.receive(remaining);
            if (message == null) return null;
            if (busId.equals(message.getBusId())) return message;
        }
    }

    private static List<AlertDTO> busAlerts(AlertDTO[] all, String busId) {
        List<AlertDTO> matches = new ArrayList<AlertDTO>();
        for (AlertDTO alert : all) if (busId.equals(alert.busId)) matches.add(alert);
        return matches;
    }

    private static List<IncidentDTO> busIncidents(IncidentDTO[] all, String busId) {
        List<IncidentDTO> matches = new ArrayList<IncidentDTO>();
        for (IncidentDTO incident : all) if (busId.equals(incident.busId)) matches.add(incident);
        return matches;
    }

    private static BusDTO findBus(BusDTO[] buses, String id) {
        for (BusDTO bus : buses) if (id.equals(bus.id)) return bus;
        throw new AssertionError("Bus absent du snapshot CORBA: " + id);
    }

    private static EtaDTO findEta(EtaDTO[] etas, String busId) {
        for (EtaDTO eta : etas) if (busId.equals(eta.busId)) return eta;
        return null;
    }

    private static ScheduledArrivalDTO findArrival(ScheduledArrivalDTO[] arrivals, String tripId) {
        for (ScheduledArrivalDTO arrival : arrivals) if (tripId.equals(arrival.tripId)) return arrival;
        return null;
    }

    private static void awaitWallClock(long targetMillis) throws InterruptedException {
        while (System.currentTimeMillis() < targetMillis) Thread.sleep(25L);
    }

    private static int freePort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static Child startIntegratedServer(int namingPort, int tcpPort) throws Exception {
        Process process = new ProcessBuilder(jdkTool("java.exe"), "-Xms64m", "-Xmx512m",
                "-D" + Context.PROVIDER_URL + "=" + brokerUrl, "-cp", processClassPath(),
                CityMoveIntegratedServer.class.getName(), HOST, String.valueOf(namingPort),
                String.valueOf(tcpPort), HOST).redirectErrorStream(true).start();
        return new Child(process);
    }

    private static String processClassPath() {
        StringBuilder result = new StringBuilder();
        append(result, new File("citymove-common/target/classes"));
        append(result, new File("citymove-server/target/classes"));
        append(result, new File("citymove-simulator/target/classes"));
        String dependencies = System.getProperty("surefire.test.class.path");
        if (dependencies == null) dependencies = System.getProperty("java.class.path");
        if (dependencies != null && !dependencies.isEmpty()) result.append(File.pathSeparator).append(dependencies);
        return result.toString();
    }

    private static void append(StringBuilder path, File entry) {
        if (path.length() > 0) path.append(File.pathSeparator);
        path.append(entry.getAbsolutePath());
    }

    private static void awaitNameService(int port, Child orbd) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15L);
        Throwable failure = null;
        while (System.nanoTime() < deadline && orbd.process.isAlive()) {
            ORB orb = null;
            try {
                orb = ORB.init(new String[]{"-ORBInitialHost", HOST, "-ORBInitialPort", String.valueOf(port)}, null);
                orb.resolve_initial_references("NameService");
                return;
            } catch (Exception ex) {
                failure = ex;
                Thread.sleep(100L);
            } finally {
                if (orb != null) orb.destroy();
            }
        }
        String exit = orbd.process.isAlive() ? "still running" : "exit=" + orbd.process.exitValue();
        fail("ORBD did not start: " + failure + "; " + exit + "; output=" + orbd.log());
    }

    private static void stopServer(Child child) throws Exception {
        if (child == null || !child.process.isAlive()) return;
        Process process = child.process;
        process.getOutputStream().write("stop\n".getBytes(StandardCharsets.UTF_8));
        process.getOutputStream().flush();
        if (!process.waitFor(20L, TimeUnit.SECONDS)) {
            process.destroy();
            if (!process.waitFor(5L, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                fail("Integrated server did not stop cleanly: " + child.log());
            }
        }
        assertEquals(0, process.exitValue(), child.log());
    }

    private static void stopProcess(Process process) throws Exception {
        if (process == null || !process.isAlive()) return;
        process.destroy();
        if (!process.waitFor(5L, TimeUnit.SECONDS)) process.destroyForcibly();
    }

    private static String jdkTool(String tool) {
        File dir = new File(System.getProperty("java.home"));
        while (dir != null) {
            File path = new File(new File(dir, "bin"), tool);
            if (path.isFile()) return path.getAbsolutePath();
            dir = dir.getParentFile();
        }
        throw new IllegalStateException("JDK executable not found: " + tool);
    }

    private static final class Child {
        final Process process;
        final LinkedBlockingQueue<String> output = new LinkedBlockingQueue<String>();
        final StringBuilder lines = new StringBuilder();

        Child(Process p) {
            process = p;
            Thread reader = new Thread(() -> {
                try (BufferedReader in = new BufferedReader(
                        new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = in.readLine()) != null) {
                        synchronized (lines) {
                            lines.append(line).append('\n');
                        }
                        output.offer(line);
                    }
                } catch (Exception ignored) {
                }
            }, "phase-c-integrated-server-output");
            reader.setDaemon(true);
            reader.start();
        }

        String log() {
            synchronized (lines) {
                return lines.toString();
            }
        }
    }
}

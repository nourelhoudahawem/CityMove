package com.citymove.simulator;

import com.citymove.common.config.AppConfig;
import org.apache.activemq.broker.BrokerService;
import com.citymove.common.model.BusState;
import com.citymove.common.model.BusTelemetry;
import com.citymove.common.protocol.TcpResponse;
import com.citymove.corba.AdminService;
import com.citymove.corba.AdminServiceHelper;
import com.citymove.corba.BusDTO;
import com.citymove.corba.BusStatus;
import com.citymove.corba.ControlService;
import com.citymove.corba.ControlServiceHelper;
import com.citymove.corba.LineDTO;
import com.citymove.corba.PassengerService;
import com.citymove.corba.PassengerServiceHelper;
import com.citymove.corba.ScheduledArrivalDTO;
import com.citymove.corba.ScheduledStopDTO;
import com.citymove.corba.ScheduledTripDTO;
import com.citymove.corba.StationDTO;
import org.junit.jupiter.api.Test;
import org.omg.CORBA.ORB;
import org.omg.CosNaming.NamingContextExt;
import org.omg.CosNaming.NamingContextExtHelper;
import javax.naming.Context;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Read-only phase-A verification harness; it uses the integrated server without starting a JMS broker. */
class PhaseAF3IntegratedScenarioTest {
    private static final String HOST = "127.0.0.1";
    private static final String LINE = "F3-A-LINE";
    private static final String BUS = "F3-A-BUS";
    private static final String FREE_BUS = "F3-A-FREE";
    private static final String A = "F3-A-ST-A";
    private static final String B = "F3-A-ST-B";
    private static final String C = "F3-A-ST-C";

    @Test
    void integratesAdminTripsSimulatorTcpRepositoryAndPassengerWithIsolatedBroker() throws Exception {
        int namingPort = freePort();
        int activationPort = freePort();
        int tcpPort = freePort();
        String brokerUrl = "tcp://localhost:" + freePort();
        String previousProviderUrl = System.getProperty(Context.PROVIDER_URL);
        BrokerService broker = new BrokerService();
        Process namingProcess = null;
        Child server = null;
        TcpDiagnosticProxy proxy = null;
        BusFleetSimulator plannedFleet = null;
        BusFleetSimulator freeFleet = null;
        ORB orb = null;
        try {
            System.setProperty(Context.PROVIDER_URL, brokerUrl);
            broker.setBrokerName("CityMovePhaseAF3Broker");
            broker.setPersistent(false);
            broker.setUseJmx(false);
            broker.addConnector(brokerUrl);
            broker.start();
            assertTrue(broker.waitUntilStarted(), "Embedded ActiveMQ broker did not start.");
            namingProcess = new ProcessBuilder(jdkTool("orbd.exe"), "-port", String.valueOf(activationPort),
                    "-ORBInitialHost", HOST, "-ORBInitialPort", String.valueOf(namingPort))
                    .redirectErrorStream(true).start();
            awaitNameService(namingPort, namingProcess);
            server = startIntegratedServer(namingPort, tcpPort, brokerUrl);
            String ready = server.output.poll(25, TimeUnit.SECONDS);
            assertNotNull(ready, "Integrated server did not print READY: " + server.log());
            assertTrue(ready.startsWith("READY CORBA"), server.log());
            proxy = new TcpDiagnosticProxy(tcpPort);
            proxy.start();

            orb = ORB.init(new String[]{"-ORBInitialHost", HOST, "-ORBInitialPort", String.valueOf(namingPort)}, null);
            NamingContextExt naming = NamingContextExtHelper.narrow(orb.resolve_initial_references("NameService"));
            AdminService admin = AdminServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_ADMIN_SERVICE));
            ControlService control = ControlServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_CONTROL_SERVICE));
            PassengerService passenger = PassengerServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_PASSENGER_SERVICE));

            StationDTO stationA = admin.addStation(A, "F3 phase A · origine", 0.0, 0.0);
            StationDTO stationB = admin.addStation(B, "F3 phase A · arrêt intermédiaire", 10.0, 0.0);
            StationDTO stationC = admin.addStation(C, "F3 phase A · terminus", 20.0, 0.0);
            LineDTO line = admin.addLine(LINE, "F3 phase A", "#123456", new String[]{A, B, C});
            assertEquals(LINE, line.id);
            BusDTO bus = admin.addBus(BUS, "F3-A-PLATE", LINE);
            control.updateBusStatus(BUS, BusStatus.EN_SERVICE);
            assertEquals(BUS, find(admin.listAllBuses(), BUS).id);
            assertEquals(LINE, find(admin.listAllLines(), LINE).id);
            assertEquals(A, find(admin.listAllStations(), A).id);

            long departure1 = System.currentTimeMillis() + 3500L;
            long departure2 = departure1 + 90_000L;
            String trip1 = "F3-A-TRIP-1";
            String trip2 = "F3-A-TRIP-2";
            ScheduledTripDTO first = admin.createScheduledTrip(new ScheduledTripDTO(trip1, LINE, BUS,
                    departure1, new ScheduledStopDTO[]{new ScheduledStopDTO(A, departure1),
                    new ScheduledStopDTO(B, departure1 + 10_000L), new ScheduledStopDTO(C, departure1 + 20_000L)}));
            ScheduledTripDTO second = admin.createScheduledTrip(new ScheduledTripDTO(trip2, LINE, BUS,
                    departure2, new ScheduledStopDTO[]{new ScheduledStopDTO(A, departure2),
                    new ScheduledStopDTO(B, departure2 + 1_000L), new ScheduledStopDTO(C, departure2 + 2_000L)}));
            assertEquals(trip1, first.tripId);
            assertEquals(trip2, second.tripId);
            assertTrue(containsTrip(admin.listScheduledTrips(), trip1));
            assertTrue(containsTrip(admin.listScheduledTrips(), trip2));

            ScheduledArrivalDTO plannedOnly = findArrival(passenger.getScheduledArrivals(B), trip1);
            assertNotNull(plannedOnly, "Passenger CORBA must expose the planned arrival before departure.");
            assertEquals(departure1 + 10_000L, plannedOnly.plannedArrivalAtEpochMillis);
            assertFalse(plannedOnly.etaAvailable, "An inactive course must not have a fabricated live ETA.");

            Map<String, StationDTO> stationMap = new HashMap<String, StationDTO>();
            for (StationDTO station : admin.listAllStations()) stationMap.put(station.id, station);
            String[] stationIds = {A, B, C};
            BusRoute plannedRoute = BusRoute.backendProfile(BUS, bus.plateNumber, LINE, 50, stationIds, stationMap);
            Map<String, List<ScheduledTripPlan>> plans = new LinkedHashMap<String, List<ScheduledTripPlan>>();
            List<ScheduledTripPlan> busPlans = new ArrayList<ScheduledTripPlan>();
            for (ScheduledTripDTO trip : admin.listScheduledTrips()) {
                if (BUS.equals(trip.busId)) busPlans.add(ScheduledTripPlan.fromDto(trip));
            }
            assertEquals(2, busPlans.size());
            plans.put(BUS, busPlans);

            BusDTO beforeInvalid = find(control.getFleetSnapshot(), BUS);
            BusTelemetry wrongTrip = new BusTelemetry(BUS, "WRONG-TRIP", LINE, 1.0, 0.0, 20.0,
                    BusState.EN_SERVICE, B, beforeInvalid.lastUpdated + 1000L);
            wrongTrip.setMotionMode("SCHEDULED_TRIP");
            TcpResponse rejected = new TcpTelemetryClient(HOST, proxy.getPort()).send(wrongTrip);
            assertFalse(rejected.isSuccess(), "The server must reject a mismatched trip identity.");
            BusDTO afterInvalid = find(control.getFleetSnapshot(), BUS);
            assertEquals(beforeInvalid.x, afterInvalid.x, 0.0);
            assertEquals(beforeInvalid.y, afterInvalid.y, 0.0);
            assertEquals(beforeInvalid.lastUpdated, afterInvalid.lastUpdated);

            plannedFleet = new BusFleetSimulator(Collections.singletonList(plannedRoute), HOST, proxy.getPort(),
                    80L, plans, null);
            final BusFleetSimulator runningPlannedFleet = plannedFleet;
            SimulatedBus plannedBus = plannedFleet.getBuses().get(0);
            plannedBus.setSpeedKmh(5.0);
            plannedFleet.start();
            await(() -> "SCHEDULED_TRIP".equals(plannedBus.telemetry().getMotionMode())
                    && trip1.equals(plannedBus.telemetry().getTripId()), 12_000L,
                    "Simulator emission of exact SCHEDULED_TRIP identity");
            await(() -> {
                ScheduledArrivalDTO live = findArrival(passenger.getScheduledArrivals(B), trip1);
                return live != null && live.etaAvailable;
            }, 8_000L, "Passenger live ETA for the active trip");

            ScheduledArrivalDTO live = findArrival(passenger.getScheduledArrivals(B), trip1);
            assertEquals(BUS, live.busId);
            assertEquals(LINE, live.lineId);
            assertEquals(trip1, live.tripId);
            assertTrue(live.estimatedMinutes >= 0);
            assertTrue(live.estimatedArrivalAtEpochMillis > 0L);
            long signedDelayMinutes = Math.round((live.estimatedArrivalAtEpochMillis
                    - live.plannedArrivalAtEpochMillis) / 60_000.0);
            System.out.println("PHASE_A_LIVE_ARRIVAL bus=" + live.busId + " line=" + live.lineId
                    + " trip=" + live.tripId + " etaMin=" + live.estimatedMinutes
                    + " estimatedAt=" + live.estimatedArrivalAtEpochMillis
                    + " plannedAt=" + live.plannedArrivalAtEpochMillis
                    + " signedDelayMin=" + signedDelayMinutes);

            plannedBus.setSpeedKmh(100.0);
            await(() -> {
                BusDTO remote = find(passenger.getBusesForLine(LINE), BUS);
                return C.equals(remote.targetStationId) && Math.abs(remote.x - stationB.x) <= 1.0
                        && Math.abs(remote.y - stationB.y) <= 1.0;
            }, 10_000L, "arrival at B with next target C");
            BusTelemetry atB = plannedBus.telemetry();
            assertEquals("SCHEDULED_TRIP", atB.getMotionMode());
            assertEquals(trip1, atB.getTripId());
            assertEquals(C, atB.getTargetStationId());
            await(() -> {
                BusDTO remote = find(passenger.getBusesForLine(LINE), BUS);
                BusTelemetry local = plannedBus.telemetry();
                return C.equals(remote.targetStationId) && remote.x > stationB.x + 1.0
                        && "SCHEDULED_TRIP".equals(local.getMotionMode())
                        && trip1.equals(local.getTripId()) && runningPlannedFleet.getLastTcpError() == null;
            }, 10_000L, "server ACK of SCHEDULED_TRIP movement from B toward C");
            System.out.println("PHASE_A_SEGMENT_B_TO_C accepted=true tripId=" + trip1
                    + " x=" + find(passenger.getBusesForLine(LINE), BUS).x);
            boolean reachedTerminal = waitUntil(() -> {
                BusDTO remote = find(passenger.getBusesForLine(LINE), BUS);
                return C.equals(remote.targetStationId) && remote.speedKmh <= 0.01
                        && Math.abs(remote.x - stationC.x) <= 1.0 && Math.abs(remote.y - stationC.y) <= 1.0;
            }, 10_000L);
            if (!reachedTerminal) {
                BusDTO remote = find(control.getFleetSnapshot(), BUS);
                BusTelemetry local = plannedBus.telemetry();
                fail("Terminal stop not reached: remote={x=" + remote.x + ",y=" + remote.y + ",speed="
                        + remote.speedKmh + ",target=" + remote.targetStationId + ",updated=" + remote.lastUpdated
                        + "}, local={x=" + local.getX() + ",y=" + local.getY() + ",target="
                        + local.getTargetStationId() + ",mode=" + local.getMotionMode() + ",trip=" + local.getTripId()
                        + ",segment=" + plannedBus.getSegmentIndex() + ",progress=" + plannedBus.getSegmentProgress()
                        + ",schedule=" + plannedBus.scheduleState() + "}, tcpConnected=" + plannedFleet.isTcpConnected()
                        + ", tcpError=" + plannedFleet.getLastTcpError() + ", exchanges="
                        + proxy.aroundB(BUS, trip1, C));
            }

            await(() -> {
                BusTelemetry current = plannedBus.telemetry();
                return "REPOSITIONING".equals(current.getMotionMode()) && current.getTripId() == null;
            }, 35_000L, "non-commercial repositioning between assigned trips");
            BusTelemetry repositioning = plannedBus.telemetry();
            assertNull(repositioning.getTripId());
            System.out.println("PHASE_A_REPOSITIONING speed=" + repositioning.getSpeedKmh()
                    + " x=" + repositioning.getX() + " y=" + repositioning.getY());
            boolean secondStarted = waitUntil(() -> "SCHEDULED_TRIP".equals(plannedBus.telemetry().getMotionMode())
                    && trip2.equals(plannedBus.telemetry().getTripId()), 80_000L);
            if (!secondStarted) {
                BusDTO remote = find(control.getFleetSnapshot(), BUS);
                BusTelemetry local = plannedBus.telemetry();
                fail("Second trip did not start: now=" + System.currentTimeMillis() + " departure2=" + departure2
                        + ", remote={x=" + remote.x + ",y=" + remote.y + ",speed=" + remote.speedKmh
                        + ",target=" + remote.targetStationId + ",updated=" + remote.lastUpdated
                        + "}, local={x=" + local.getX() + ",y=" + local.getY() + ",speed=" + local.getSpeedKmh()
                        + ",target=" + local.getTargetStationId() + ",mode=" + local.getMotionMode()
                        + ",trip=" + local.getTripId() + ",segment=" + plannedBus.getSegmentIndex()
                        + ",progress=" + plannedBus.getSegmentProgress() + ",schedule=" + plannedBus.scheduleState()
                        + ", normalSpeed=" + plannedBus.getSpeedKmh() + "}, tcpError="
                        + plannedFleet.getLastTcpError() + ", repositionTrace=" + proxy.repositionTrace(BUS, 3)
                        + ", exchanges=" + proxy.aroundB(BUS, trip2, C));
            }
            await(() -> {
                BusDTO remote = find(control.getFleetSnapshot(), BUS);
                return C.equals(remote.targetStationId) && remote.speedKmh <= 0.01;
            }, 20_000L, "second trip terminal stop and server acknowledgement");
            await(() -> findArrival(passenger.getScheduledArrivals(C), trip1) == null
                    && findArrival(passenger.getScheduledArrivals(C), trip2) == null,
                    5_000L, "completed scheduled trips removed from Passenger arrival list");
            BusDTO completed = find(control.getFleetSnapshot(), BUS);
            assertEquals(20.0, completed.x, 1.0);
            assertEquals(0.0, completed.y, 1.0);
            assertEquals(completed.x, plannedBus.telemetry().getX(), 1.0,
                    "Simulator local position must match the last server-accepted position.");

            BusDTO free = admin.addBus(FREE_BUS, "F3-A-FREE-PLATE", LINE);
            control.updateBusStatus(FREE_BUS, BusStatus.EN_SERVICE);
            BusRoute freeRoute = BusRoute.backendProfile(FREE_BUS, free.plateNumber, LINE, 50,
                    stationIds, stationMap);
            freeFleet = new BusFleetSimulator(Collections.singletonList(freeRoute), HOST, proxy.getPort(),
                    80L, Collections.<String, List<ScheduledTripPlan>>emptyMap(), null);
            freeFleet.start();
            SimulatedBus freeSim = freeFleet.getBuses().get(0);
            await(() -> "UNSCHEDULED".equals(freeSim.telemetry().getMotionMode())
                    && freeSim.telemetry().getTripId() == null, 5_000L, "UNSCHEDULED telemetry without tripId");
            await(() -> {
                BusDTO remote = find(passenger.getBusesForLine(LINE), FREE_BUS);
                return remote.x != 0.0 || remote.y != 0.0;
            }, 5_000L, "free bus movement accepted through TCP");
            BusDTO remoteFree = find(passenger.getBusesForLine(LINE), FREE_BUS);
            assertEquals(remoteFree.x, freeSim.telemetry().getX(), 1.0,
                    "Free simulator position must match the shared repository.");
            System.out.println("PHASE_A_MODES SCHEDULED_TRIP=PASS REPOSITIONING=PASS UNSCHEDULED=PASS");
            System.out.println("PHASE_A_INVALID_TRIP rejected=true positionUnchanged=true timestampUnchanged=true");
            System.out.println("PHASE_A_SHARED_REPOSITORY bus=" + completed.id + " x=" + completed.x
                    + " y=" + completed.y + " target=" + completed.targetStationId);
        } finally {
            if (plannedFleet != null) plannedFleet.close();
            if (freeFleet != null) freeFleet.close();
            if (proxy != null) proxy.close();
            if (orb != null) orb.destroy();
            try { stopServer(server); }
            finally {
                try { stopProcess(namingProcess); }
                finally {
                    broker.stop();
                    broker.waitUntilStopped();
                    if (previousProviderUrl == null) System.clearProperty(Context.PROVIDER_URL);
                    else System.setProperty(Context.PROVIDER_URL, previousProviderUrl);
                }
            }
        }
    }

    private static boolean containsTrip(ScheduledTripDTO[] trips, String id) {
        for (ScheduledTripDTO trip : trips) if (id.equals(trip.tripId)) return true;
        return false;
    }

    private static ScheduledArrivalDTO findArrival(ScheduledArrivalDTO[] arrivals, String tripId) {
        for (ScheduledArrivalDTO arrival : arrivals) if (tripId.equals(arrival.tripId)) return arrival;
        return null;
    }

    private static BusDTO find(BusDTO[] buses, String id) {
        for (BusDTO bus : buses) if (id.equals(bus.id)) return bus;
        throw new AssertionError("Bus absent du snapshot CORBA: " + id);
    }

    private static LineDTO find(LineDTO[] lines, String id) {
        for (LineDTO line : lines) if (id.equals(line.id)) return line;
        throw new AssertionError("Ligne absente du snapshot CORBA: " + id);
    }

    private static StationDTO find(StationDTO[] stations, String id) {
        for (StationDTO station : stations) if (id.equals(station.id)) return station;
        throw new AssertionError("Station absente du snapshot CORBA: " + id);
    }

    private interface Condition { boolean check() throws Exception; }

    private static void await(Condition condition, long timeoutMillis, String what) throws Exception {
        if (!waitUntil(condition, timeoutMillis)) fail("Délai dépassé : " + what);
    }

    private static boolean waitUntil(Condition condition, long timeoutMillis) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while (System.nanoTime() < deadline) {
            if (condition.check()) return true;
            Thread.sleep(40L);
        }
        return false;
    }

    private static int freePort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) { return socket.getLocalPort(); }
    }

    private static Child startIntegratedServer(int namingPort, int tcpPort, String brokerUrl) throws Exception {
        String classPath = processClassPath();
        Process process = new ProcessBuilder(javaExecutable(), "-D" + Context.PROVIDER_URL + "=" + brokerUrl,
                "-cp", classPath,
                "com.citymove.server.CityMoveIntegratedServer", HOST, String.valueOf(namingPort),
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

    private static String javaExecutable() { return jdkTool("java.exe"); }

    private static String jdkTool(String tool) {
        File directory = new File(System.getProperty("java.home"));
        while (directory != null) {
            File candidate = new File(new File(directory, "bin"), tool);
            if (candidate.isFile()) return candidate.getAbsolutePath();
            directory = directory.getParentFile();
        }
        throw new IllegalStateException("JDK executable not found: " + tool);
    }

    private static void awaitNameService(int port, Process process) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15L);
        Throwable failure = null;
        while (System.nanoTime() < deadline && process.isAlive()) {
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
        fail("ORBD did not start: " + failure);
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
                fail("Integrated server did not stop after graceful termination: " + child.log());
            }
        }
        assertEquals(0, process.exitValue(), child.log());
    }

    private static void stopProcess(Process process) throws Exception {
        if (process == null || !process.isAlive()) return;
        process.destroy();
        if (!process.waitFor(5L, TimeUnit.SECONDS)) process.destroyForcibly();
    }

    /** Test-only loopback proxy recording exact TCP request and response JSON. */
    private static final class TcpDiagnosticProxy implements AutoCloseable {
        private final int destinationPort;
        private final ServerSocket listener;
        private final List<String> exchanges = Collections.synchronizedList(new ArrayList<String>());
        private volatile boolean running;
        private Thread worker;

        TcpDiagnosticProxy(int destinationPort) throws Exception {
            this.destinationPort = destinationPort;
            listener = new ServerSocket(0, 50, InetAddress.getByName(HOST));
        }

        int getPort() { return listener.getLocalPort(); }

        void start() {
            running = true;
            worker = new Thread(() -> {
                while (running) {
                    try { forward(listener.accept()); }
                    catch (Exception ex) { if (running) exchanges.add("PROXY_ERROR " + ex); }
                }
            }, "phase-a-tcp-diagnostic-proxy");
            worker.setDaemon(true);
            worker.start();
        }

        private void forward(Socket incoming) throws Exception {
            try (Socket client = incoming;
                 BufferedReader fromSimulator = new BufferedReader(new InputStreamReader(
                         client.getInputStream(), StandardCharsets.UTF_8));
                 BufferedWriter toSimulator = new BufferedWriter(new OutputStreamWriter(
                         client.getOutputStream(), StandardCharsets.UTF_8));
                 Socket upstream = new Socket(HOST, destinationPort);
                 BufferedReader fromServer = new BufferedReader(new InputStreamReader(
                         upstream.getInputStream(), StandardCharsets.UTF_8));
                 BufferedWriter toServer = new BufferedWriter(new OutputStreamWriter(
                         upstream.getOutputStream(), StandardCharsets.UTF_8))) {
                String request = fromSimulator.readLine();
                toServer.write(request); toServer.newLine(); toServer.flush();
                String response = fromServer.readLine();
                exchanges.add("REQUEST " + request + " RESPONSE " + response);
                toSimulator.write(response); toSimulator.newLine(); toSimulator.flush();
            }
        }

        List<String> aroundB(String busId, String tripId, String stationC) {
            List<String> matching = new ArrayList<String>();
            synchronized (exchanges) {
                for (String exchange : exchanges) {
                    if (exchange.contains("\"busId\":\"" + busId + "\"")) matching.add(exchange);
                }
            }
            for (int i = 0; i < matching.size(); i++) {
                String exchange = matching.get(i);
                if (exchange.contains("\"tripId\":\"" + tripId + "\"")
                        && exchange.contains("\"motionMode\":\"SCHEDULED_TRIP\"")
                        && exchange.contains("\"x\":10.0")
                        && exchange.contains("\"targetStationId\":\"" + stationC + "\"")
                        && exchange.contains("\"success\":true")) {
                    int end = Math.min(matching.size(), i + 4);
                    return new ArrayList<String>(matching.subList(i, end));
                }
            }
            int start = Math.max(0, matching.size() - 6);
            return new ArrayList<String>(matching.subList(start, matching.size()));
        }

        List<String> repositionTrace(String busId, int limit) {
            List<String> matching = new ArrayList<String>();
            synchronized (exchanges) {
                for (String exchange : exchanges) {
                    if (exchange.contains("\"busId\":\"" + busId + "\"")
                            && exchange.contains("\"motionMode\":\"REPOSITIONING\"")) matching.add(exchange);
                }
            }
            if (matching.size() <= limit * 2) return matching;
            List<String> result = new ArrayList<String>(matching.subList(0, limit));
            result.addAll(matching.subList(matching.size() - limit, matching.size()));
            return result;
        }

        @Override public void close() throws Exception {
            running = false;
            listener.close();
            if (worker != null) worker.join(1000L);
        }
    }

    private static final class Child {
        final Process process;
        final LinkedBlockingQueue<String> output = new LinkedBlockingQueue<String>();
        final StringBuilder lines = new StringBuilder();

        Child(Process process) {
            this.process = process;
            Thread reader = new Thread(() -> {
                try (BufferedReader input = new BufferedReader(new InputStreamReader(
                        Child.this.process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = input.readLine()) != null) {
                        synchronized (lines) { lines.append(line).append('\n'); }
                        output.offer(line);
                    }
                } catch (Exception ignored) { }
            }, "phase-a-integrated-server-output");
            reader.setDaemon(true);
            reader.start();
        }

        String log() {
            synchronized (lines) { return lines.toString(); }
        }
    }
}

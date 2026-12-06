package com.citymove.server.tcp;

import com.citymove.common.model.Bus;
import com.citymove.common.model.BusState;
import com.citymove.common.model.BusTelemetry;
import com.citymove.common.model.Line;
import com.citymove.common.model.Station;
import com.citymove.common.model.ScheduledStop;
import com.citymove.common.model.ScheduledTrip;
import com.citymove.common.protocol.TcpJsonCodec;
import com.citymove.common.protocol.TcpResponse;
import com.citymove.common.protocol.TcpTelemetryRequest;
import com.citymove.server.repository.NetworkRepository;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TcpTelemetryServerTest {

    @Test
    void shouldReceiveTelemetryFromARealTcpClient() throws Exception {
        NetworkRepository repository = new NetworkRepository();
        saveTestRoute(repository);
        repository.saveBus(bus("BUS-1"));

        try (TcpTelemetryServer server = new TcpTelemetryServer(repository, 0)) {
            server.start();
            TcpResponse response = exchange(server.getPort(), telemetryRequest("BUS-1", 45.0));

            assertTrue(response.isSuccess());
            assertEquals("BUS-1", response.getBusId());
            assertEquals(45.0, repository.findBusById("BUS-1").get().getSpeedKmh());
        }
    }

    @Test
    void shouldAcceptExactScheduledTripIdAndRejectLegacyProgressForThatBus() throws Exception {
        final long departure = 2000000000000L;
        NetworkRepository repository = new NetworkRepository(() -> departure);
        saveTestRoute(repository);
        repository.saveBus(bus("BUS-1"));
        Instant start = Instant.ofEpochMilli(departure);
        repository.createScheduledTrip(new ScheduledTrip("TRIP-1", "L1", start, Arrays.asList(
                new ScheduledStop("ST-1", start), new ScheduledStop("ST-2", start.plusSeconds(60))))
                .assignTo(bus("BUS-1")));
        BusTelemetry scheduled = new BusTelemetry("BUS-1", "TRIP-1", "L1", 0.0, 0.0, 25.0,
                BusState.EN_SERVICE, "ST-2", departure);

        try (TcpTelemetryServer server = new TcpTelemetryServer(repository, 0)) {
            server.start();
            assertTrue(exchange(server.getPort(), TcpJsonCodec.encodeRequest(
                    TcpTelemetryRequest.telemetry(scheduled))).isSuccess());
            BusTelemetry legacyProgress = new BusTelemetry("BUS-1", "L1", 0.5, 0.5, 25.0,
                    BusState.EN_SERVICE, "ST-2", departure + 1L);
            assertFalse(exchange(server.getPort(), TcpJsonCodec.encodeRequest(
                    TcpTelemetryRequest.telemetry(legacyProgress))).isSuccess());
            assertEquals(0.0, repository.findBusById("BUS-1").get().getX());
        }
    }

    @Test
    void usesLoopbackByDefaultAndAcceptsAnExplicitAddress() throws Exception {
        try (TcpTelemetryServer server = new TcpTelemetryServer(new NetworkRepository(), 0)) {
            server.start();
            assertEquals(InetAddress.getByName("127.0.0.1"), server.getBoundAddress());
        }
        try (TcpTelemetryServer server = new TcpTelemetryServer(new NetworkRepository(), 0, null, "127.0.0.1")) {
            server.start();
            assertEquals(InetAddress.getByName("127.0.0.1"), server.getBoundAddress());
        }
    }

    @Test
    void reportsAnInvalidBindAddressClearly() {
        try (TcpTelemetryServer server = new TcpTelemetryServer(new NetworkRepository(), 0, null,
                "citymove.invalid.bind.address")) {
            java.io.IOException error = assertThrows(java.io.IOException.class, server::start);
            assertTrue(error.getMessage().contains("Adresse d'écoute TCP"));
        }
    }

    @Test
    void shouldHandleSeveralClientsAtTheSameTime() throws Exception {
        final int clientCount = 12;
        final NetworkRepository repository = new NetworkRepository();
        saveTestRoute(repository);
        for (int i = 0; i < clientCount; i++) {
            repository.saveBus(bus("BUS-" + i));
        }

        try (TcpTelemetryServer server = new TcpTelemetryServer(repository, 0)) {
            server.start();
            ExecutorService clients = Executors.newFixedThreadPool(clientCount);
            final CountDownLatch ready = new CountDownLatch(clientCount);
            final CountDownLatch start = new CountDownLatch(1);
            try {
                List<Future<TcpResponse>> results = new ArrayList<Future<TcpResponse>>();
                for (int i = 0; i < clientCount; i++) {
                    final int clientNumber = i;
                    results.add(clients.submit(() -> {
                        ready.countDown();
                        if (!start.await(5, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("Clients did not start together.");
                        }
                        return exchange(server.getPort(), telemetryRequest("BUS-" + clientNumber, 50.0 + clientNumber));
                    }));
                }
                assertTrue(ready.await(5, TimeUnit.SECONDS));
                start.countDown();
                for (Future<TcpResponse> result : results) {
                    assertTrue(result.get(10, TimeUnit.SECONDS).isSuccess());
                }
                for (int i = 0; i < clientCount; i++) {
                    assertEquals(50.0 + i, repository.findBusById("BUS-" + i).get().getSpeedKmh());
                }
            } finally {
                clients.shutdownNow();
            }
        }
    }

    @Test
    void shouldReturnAnErrorForAnUnknownBus() throws Exception {
        try (TcpTelemetryServer server = new TcpTelemetryServer(new NetworkRepository(), 0)) {
            server.start();
            TcpResponse response = exchange(server.getPort(), telemetryRequest("MISSING", 20.0));
            assertFalse(response.isSuccess());
            assertEquals("MISSING", response.getBusId());
        }
    }

    @Test
    void shouldRejectTelemetryForAnUnknownLineWithoutChangingTheBus() throws Exception {
        NetworkRepository repository = new NetworkRepository();
        saveTestRoute(repository);
        repository.saveBus(bus("BUS-1"));
        double initialX = repository.findBusById("BUS-1").get().getX();
        long initialTimestamp = repository.findBusById("BUS-1").get().getLastUpdated();
        BusTelemetry telemetry = new BusTelemetry("BUS-1", "L-MISSING", 45.0, 35.0, 50.0,
                BusState.EN_SERVICE, "ST-2", System.currentTimeMillis() + 1000L);

        try (TcpTelemetryServer server = new TcpTelemetryServer(repository, 0)) {
            server.start();
            TcpResponse response = exchange(server.getPort(),
                    TcpJsonCodec.encodeRequest(TcpTelemetryRequest.telemetry(telemetry)));

            assertFalse(response.isSuccess());
            assertEquals("BUS-1", response.getBusId());
            assertEquals(initialX, repository.findBusById("BUS-1").get().getX());
            assertEquals(initialTimestamp, repository.findBusById("BUS-1").get().getLastUpdated());
        }
    }

    private static TcpResponse exchange(int port, String request) throws Exception {
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port);
             BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(
                     socket.getOutputStream(), StandardCharsets.UTF_8));
             BufferedReader reader = new BufferedReader(new InputStreamReader(
                     socket.getInputStream(), StandardCharsets.UTF_8))) {
            socket.setSoTimeout(5000);
            writer.write(request);
            writer.newLine();
            writer.flush();
            return TcpJsonCodec.decodeResponse(reader.readLine());
        }
    }

    private static String telemetryRequest(String busId, double speed) {
        BusTelemetry telemetry = new BusTelemetry(busId, "L1", 0.5, 0.5, speed,
                BusState.EN_SERVICE, "ST-2", System.currentTimeMillis());
        return TcpJsonCodec.encodeRequest(TcpTelemetryRequest.telemetry(telemetry));
    }

    private static Bus bus(String id) {
        return new Bus(id, "123-TN-45", "L1", 50, 1.0, 2.0, 0.0,
                BusState.HORS_LIGNE, "ST-1", 0L);
    }

    private static void saveTestRoute(NetworkRepository repository) {
        repository.saveStation(new Station("ST-1", "Station 1", 0.0, 0.0));
        repository.saveStation(new Station("ST-2", "Station 2", 1.0, 1.0));
        repository.saveLine(new Line("L1", "Ligne 1", "#112233", Arrays.asList("ST-1", "ST-2")));
    }
}

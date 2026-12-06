package com.citymove.simulator;

import com.citymove.common.model.Bus;
import com.citymove.common.protocol.TcpJsonCodec;
import com.citymove.common.protocol.TcpResponse;
import com.citymove.common.protocol.TcpTelemetryRequest;
import com.citymove.server.repository.DataSeeder;
import com.citymove.server.repository.NetworkRepository;
import com.citymove.server.tcp.TcpTelemetryServer;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BusFleetSimulatorRejectionTest {
    @Test
    void explicitBusinessRejectionDoesNotCommitTheLocalStep() throws Exception {
        CountDownLatch received = new CountDownLatch(1);
        try (ServerSocket rejector = new ServerSocket(0)) {
            Thread server = new Thread(() -> {
                try (Socket socket = rejector.accept();
                     BufferedReader reader = new BufferedReader(new InputStreamReader(
                             socket.getInputStream(), StandardCharsets.UTF_8));
                     BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(
                             socket.getOutputStream(), StandardCharsets.UTF_8))) {
                    TcpTelemetryRequest request = TcpJsonCodec.decodeAndValidateRequest(reader.readLine());
                    writer.write(TcpJsonCodec.encodeResponse(TcpResponse.error(
                            request.getTelemetry().getBusId(), "invalid test telemetry")));
                    writer.newLine();
                    writer.flush();
                    received.countDown();
                } catch (Exception ignored) { }
            }, "citymove-rejecting-test-server");
            server.setDaemon(true);
            server.start();

            BusRoute route = new BusRoute("BUS-REJECT", "REJECT-001", "L1", 40,
                    new String[]{"ST-A", "ST-B"}, new double[][]{{0, 0}, {100, 0}}, 0);
            CopyOnWriteArrayList<String> events = new CopyOnWriteArrayList<String>();
            BusFleetSimulator fleet = new BusFleetSimulator(Collections.singletonList(route),
                    "127.0.0.1", rejector.getLocalPort(), 60L, null, (bus, message) -> events.add(message));
            try {
                fleet.start();
                assertTrue(received.await(3L, TimeUnit.SECONDS), "Simulator must send a telemetry candidate.");
                await(() -> fleet.getLastTcpError() != null, 2000L);
                assertTrue(fleet.isTcpConnected(), "An explicit business rejection proves the TCP connection worked.");
                assertEquals("invalid test telemetry", fleet.getLastTcpError());
                assertEquals(0.0, fleet.getBuses().get(0).telemetry().getX(), 1.0e-9,
                        "Rejected movement must remain provisional.");
                assertEquals(0L, fleet.getTelemetryMetrics().getSuccessfulMessageCount());
                assertTrue(events.stream().anyMatch(message -> message.startsWith("Télémétrie refusée")));
            } finally {
                fleet.close();
            }
        }
    }

    @Test
    void networkFailureKeepsTheSameStepPendingUntilTheServerAcceptsIt() throws Exception {
        NetworkRepository repository = new NetworkRepository();
        DataSeeder.seed(repository);
        TcpTelemetryServer first = new TcpTelemetryServer(repository, 0);
        first.start();
        int port = first.getPort();
        BusFleetSimulator fleet = new BusFleetSimulator(1, "127.0.0.1", port, 80L, null);
        try {
            fleet.start();
            await(() -> fleet.getTelemetryMetrics().getSuccessfulMessageCount() >= 1L, 3000L);
            SimulatedBus local = fleet.getBuses().get(0);
            first.close();
            await(() -> !fleet.isTcpConnected() && fleet.getLastTcpError() != null, 3000L);

            double heldPosition = local.telemetry().getX();
            long heldCount = fleet.getTelemetryMetrics().getSuccessfulMessageCount();
            Thread.sleep(240L);
            assertEquals(heldPosition, local.telemetry().getX(), 1.0e-9,
                    "No new movement is committed while the network is unavailable.");
            assertEquals(heldCount, fleet.getTelemetryMetrics().getSuccessfulMessageCount());

            try (TcpTelemetryServer restarted = new TcpTelemetryServer(repository, port)) {
                restarted.start();
                await(() -> fleet.isTcpConnected()
                        && fleet.getTelemetryMetrics().getSuccessfulMessageCount() > heldCount, 4000L);
                Bus accepted = repository.findBusById(local.getId()).get();
                assertEquals(local.telemetry().getX(), accepted.getX(), 1.0e-9,
                        "The resumed Simulator position must match the repository's accepted position.");
            }
        } finally {
            fleet.close();
            first.close();
        }
    }

    private interface Condition { boolean ready(); }

    private static void await(Condition condition, long timeoutMillis) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while (System.nanoTime() < deadline) {
            if (condition.ready()) return;
            Thread.sleep(20L);
        }
        throw new AssertionError("Timed out waiting for Simulator TCP state.");
    }
}

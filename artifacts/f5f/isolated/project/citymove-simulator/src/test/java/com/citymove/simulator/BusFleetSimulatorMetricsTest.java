package com.citymove.simulator;

import com.citymove.server.repository.DataSeeder;
import com.citymove.server.repository.NetworkRepository;
import com.citymove.server.tcp.TcpTelemetryServer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BusFleetSimulatorMetricsTest {
    @Test void metricsStartAtZeroAndUiHasAnExplicitInitialTimeState() {
        BusFleetSimulator fleet = new BusFleetSimulator(1, "127.0.0.1", 65534, 100L, null);
        BusFleetSimulator.TelemetryMetrics metrics = fleet.getTelemetryMetrics();

        assertEquals(0L, metrics.getSuccessfulMessageCount());
        assertEquals(0L, metrics.getLastSuccessfulSendMillis());
        assertEquals("Not sent", SimulatorDashboardFrame.formatLastSent(0L, false));
    }

    @Test void successfulAcknowledgementsUpdateFleetWideMetrics() throws Exception {
        NetworkRepository repository = new NetworkRepository();
        DataSeeder.seed(repository);
        try (TcpTelemetryServer server = new TcpTelemetryServer(repository, 0)) {
            server.start();
            BusFleetSimulator fleet = new BusFleetSimulator(2, "127.0.0.1", server.getPort(), 60L, null);
            try {
                fleet.start();
                await(() -> fleet.getTelemetryMetrics().getSuccessfulMessageCount() >= 2L, 3000L);
                BusFleetSimulator.TelemetryMetrics metrics = fleet.getTelemetryMetrics();
                assertTrue(metrics.getSuccessfulMessageCount() >= 2L);
                assertTrue(metrics.getLastSuccessfulSendMillis() > 0L);
                assertTrue(SimulatorDashboardFrame.formatLastSent(metrics.getLastSuccessfulSendMillis(), true)
                        .matches("\\d{2}:\\d{2}:\\d{2}"));
            } finally {
                fleet.close();
            }
        }
    }

    @Test void failedTcpSendsDoNotChangeSuccessfulMetrics() throws Exception {
        NetworkRepository repository = new NetworkRepository();
        DataSeeder.seed(repository);
        TcpTelemetryServer server = new TcpTelemetryServer(repository, 0);
        server.start();
        BusFleetSimulator fleet = new BusFleetSimulator(1, "127.0.0.1", server.getPort(), 60L, null);
        try {
            fleet.start();
            await(() -> fleet.getTelemetryMetrics().getSuccessfulMessageCount() > 0L, 3000L);
            BusFleetSimulator.TelemetryMetrics beforeFailure = fleet.getTelemetryMetrics();
            server.close();
            await(() -> fleet.getLastTcpError() != null, 3000L);
            Thread.sleep(180L);

            BusFleetSimulator.TelemetryMetrics afterFailure = fleet.getTelemetryMetrics();
            assertEquals(beforeFailure.getSuccessfulMessageCount(), afterFailure.getSuccessfulMessageCount());
            assertEquals(beforeFailure.getLastSuccessfulSendMillis(), afterFailure.getLastSuccessfulSendMillis());
            assertTrue(SimulatorDashboardFrame.formatLastSent(afterFailure.getLastSuccessfulSendMillis(), false)
                    .endsWith("last success"));
        } finally {
            fleet.close();
            server.close();
        }
    }

    @Test void suspendedTelemetryDoesNotIncreaseSuccessfulMetrics() throws Exception {
        NetworkRepository repository = new NetworkRepository();
        DataSeeder.seed(repository);
        try (TcpTelemetryServer server = new TcpTelemetryServer(repository, 0)) {
            server.start();
            BusFleetSimulator fleet = new BusFleetSimulator(1, "127.0.0.1", server.getPort(), 60L, null);
            try {
                fleet.start();
                await(() -> fleet.getTelemetryMetrics().getSuccessfulMessageCount() > 0L, 3000L);
                SimulatedBus bus = fleet.getBuses().get(0);
                bus.setTelemetryEnabled(false);
                Thread.sleep(180L); // Let any send already in flight at suspension finish.
                BusFleetSimulator.TelemetryMetrics suspendedAt = fleet.getTelemetryMetrics();
                Thread.sleep(240L);
                BusFleetSimulator.TelemetryMetrics afterSuspension = fleet.getTelemetryMetrics();

                assertEquals(suspendedAt.getSuccessfulMessageCount(), afterSuspension.getSuccessfulMessageCount());
                assertEquals(suspendedAt.getLastSuccessfulSendMillis(), afterSuspension.getLastSuccessfulSendMillis());
            } finally {
                fleet.close();
            }
        }
    }

    private interface Condition { boolean ready(); }
    private static void await(Condition condition, long timeoutMillis) throws Exception {
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while (System.nanoTime() < deadline) {
            if (condition.ready()) return;
            Thread.sleep(20L);
        }
        throw new AssertionError("Timed out waiting for TCP telemetry metrics.");
    }
}

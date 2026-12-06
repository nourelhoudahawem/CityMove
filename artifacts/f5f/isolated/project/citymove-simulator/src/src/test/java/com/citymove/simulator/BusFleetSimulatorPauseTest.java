package com.citymove.simulator;

import com.citymove.common.model.Bus;
import com.citymove.server.repository.DataSeeder;
import com.citymove.server.repository.NetworkRepository;
import com.citymove.server.tcp.TcpTelemetryServer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BusFleetSimulatorPauseTest {
    @Test void pauseFreezesMovementButKeepsTcpTelemetryWhileTelemetrySuspendDoesNotFreezeMovement() throws Exception {
        NetworkRepository repository = new NetworkRepository();
        DataSeeder.seed(repository);
        try (TcpTelemetryServer server = new TcpTelemetryServer(repository, 0)) {
            server.start();
            BusFleetSimulator fleet = new BusFleetSimulator(1, "127.0.0.1", server.getPort(), 75L, null);
            try {
                long initialTimestamp = repository.findBusById("BUS-101").get().getLastUpdated();
                fleet.start();
                awaitTcp(fleet, () -> repository.findBusById("BUS-101").get().getLastUpdated() > initialTimestamp, 3000L);
                SimulatedBus bus = fleet.getBuses().get(0);
                fleet.pause();
                double pausedX = bus.telemetry().getX();
                long pausedTimestamp = repository.findBusById("BUS-101").get().getLastUpdated();
                long pausedMessageCount = fleet.getTelemetryMetrics().getSuccessfulMessageCount();
                Thread.sleep(250L);
                assertEquals(pausedX, bus.telemetry().getX(), 0.0, "Pause must freeze the simulated position.");
                assertTrue(repository.findBusById("BUS-101").get().getLastUpdated() > pausedTimestamp,
                        "Pause keeps transmitting the frozen position over TCP.");
                assertTrue(fleet.getTelemetryMetrics().getSuccessfulMessageCount() > pausedMessageCount,
                        "Successful TCP messages continue to count while movement is paused.");

                fleet.resume();
                await(() -> bus.telemetry().getX() != pausedX, 2000L);
                bus.setTelemetryEnabled(false);
                Thread.sleep(200L); // Allow a send already in flight at suspension time to finish.
                double silentStart = bus.telemetry().getX();
                long silentTimestamp = repository.findBusById("BUS-101").get().getLastUpdated();
                await(() -> bus.telemetry().getX() != silentStart, 2000L);
                Thread.sleep(125L);
                Bus current = repository.findBusById("BUS-101").get();
                assertEquals(silentTimestamp, current.getLastUpdated(), "Suspending TCP leaves server telemetry unchanged.");
                assertTrue(bus.telemetry().getX() != silentStart, "Suspending TCP must not pause GPS movement.");
                assertNotEquals(pausedX, bus.telemetry().getX());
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
        throw new AssertionError("Timed out waiting for simulator state.");
    }
    private static void awaitTcp(BusFleetSimulator fleet, Condition condition, long timeoutMillis) throws Exception {
        try { await(condition, timeoutMillis); }
        catch (AssertionError failure) { throw new AssertionError("TCP connected=" + fleet.isTcpConnected() + ", last error=" + fleet.getLastTcpError(), failure); }
    }
}

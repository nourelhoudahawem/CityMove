package com.citymove.simulator;

import com.citymove.common.model.Bus;
import com.citymove.common.model.BusState;
import com.citymove.common.model.ScheduledStop;
import com.citymove.common.model.ScheduledTrip;
import com.citymove.server.repository.DataSeeder;
import com.citymove.server.repository.NetworkRepository;
import com.citymove.server.tcp.TcpTelemetryServer;
import com.citymove.corba.ScheduledStopDTO;
import com.citymove.corba.ScheduledTripDTO;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** Vérifie les six profils simulator contre le serveur TCP et les bus du DataSeeder. */
class SixBusSimulatorTcpIntegrationTest {

    @Test
    void acceleratedF5FModeStartsAndMovesAllSixScheduledBusesOverTcp() throws Exception {
        NetworkRepository repository = new NetworkRepository();
        DataSeeder.seed(repository);
        BusRoute[] seededRoutes = BusRoute.seededRoutes();
        Map<String, List<ScheduledTripPlan>> plans = new HashMap<String, List<ScheduledTripPlan>>();
        Map<String, Bus> initial = new HashMap<String, Bus>();
        long firstDeparture = System.currentTimeMillis() + 40_000L;
        int offset = 0;
        for (BusRoute route : seededRoutes) {
            Bus bus = repository.findBusById(route.id).get();
            initial.put(route.id, bus);
            long departure = firstDeparture + (offset++ % 2) * 5_000L;
            List<ScheduledStop> stops = new ArrayList<ScheduledStop>();
            List<ScheduledStopDTO> dtoStops = new ArrayList<ScheduledStopDTO>();
            int stop = 0;
            for (String station : repository.findLineById(route.lineId).get().getStationIds()) {
                long arrival = departure + stop++ * 300_000L;
                stops.add(new ScheduledStop(station, java.time.Instant.ofEpochMilli(arrival)));
                dtoStops.add(new ScheduledStopDTO(station, arrival));
            }
            String tripId = "F5F-TEST-" + route.id;
            ScheduledTrip trip = new ScheduledTrip(tripId, route.lineId,
                    java.time.Instant.ofEpochMilli(departure), stops).assignTo(bus);
            repository.createScheduledTrip(trip);
            ScheduledTripDTO dto = new ScheduledTripDTO(tripId, route.lineId, route.id, departure,
                    dtoStops.toArray(new ScheduledStopDTO[dtoStops.size()]));
            plans.put(route.id, java.util.Collections.singletonList(ScheduledTripPlan.fromDto(dto)));
        }

        try (TcpTelemetryServer server = new TcpTelemetryServer(repository, 0)) {
            server.start();
            BusFleetSimulator fleet = new BusFleetSimulator(Arrays.asList(seededRoutes), "127.0.0.1",
                    server.getPort(), 100L, plans, SimulationPace.ACCELERATED_TEST, null);
            try {
                fleet.start();
                await(() -> allHaveFreshChangedPositions(repository, initial), 100_000L);
                assertTrue(fleet.isTcpConnected(), "La flotte accélérée doit recevoir des ACK TCP.");
                assertTrue(fleet.getLastTcpError() == null, "Aucun refus TCP n'est attendu en profil isolé.");
                assertTrue(fleet.getTelemetryMetrics().getSuccessfulMessageCount() >= 6L,
                        "Au moins une télémétrie positive par bus doit être acquittée.");
                for (BusRoute route : seededRoutes) {
                    Bus accepted = repository.findBusById(route.id).get();
                    assertTrue(accepted.getLastUpdated() > initial.get(route.id).getLastUpdated(), route.id + " timestamp");
                    assertTrue(accepted.getX() != initial.get(route.id).getX()
                            || accepted.getY() != initial.get(route.id).getY(), route.id + " position");
                    assertTrue(repository.findLineById(route.lineId).get().getStationIds()
                            .contains(accepted.getTargetStationId()), route.id + " target station");
                    assertEquals(BusState.EN_SERVICE, accepted.getStatus(), route.id + " remains in service");
                }
            } finally {
                fleet.close();
            }
        }
    }

    @Test
    void sendsPeriodicMovingTelemetryForAllSeededBuses() throws Exception {
        NetworkRepository repository = new NetworkRepository();
        DataSeeder.seed(repository);
        Set<String> expectedIds = new HashSet<String>(Arrays.asList(
                "BUS-101", "BUS-102", "BUS-103", "BUS-104", "BUS-105", "BUS-106"));
        assertEquals(expectedIds, busIds(repository.findAllBuses()));
        Map<String, Bus> initialBuses = new HashMap<String, Bus>();
        for (Bus bus : repository.findAllBuses()) initialBuses.put(bus.getId(), bus);

        try (TcpTelemetryServer server = new TcpTelemetryServer(repository, 0)) {
            server.start();
            BusFleetSimulator fleet = new BusFleetSimulator(6, "127.0.0.1", server.getPort(), 100L, null);
            try {
                assertEquals(expectedIds, simulatorIds(fleet));
                fleet.start();
                await(() -> allHaveMovingTelemetry(repository, expectedIds, initialBuses), 6000L);
                for (String id : expectedIds) {
                    Bus bus = repository.findBusById(id).get();
                    assertTrue(bus.getLastUpdated() > 0L, id + " a un horodatage de télémétrie");
                    assertTrue(bus.getSpeedKmh() > 0.0 && bus.getSpeedKmh() <= 150.0, id + " a une vitesse valide");
                    assertEquals(BusState.EN_SERVICE, bus.getStatus(), id + " est en service");
                    assertTrue(Double.isFinite(bus.getX()) && Double.isFinite(bus.getY()), id + " a une position finie");
                }
                long previousTimestamp = repository.findBusById("BUS-101").get().getLastUpdated();
                double previousX = repository.findBusById("BUS-101").get().getX();
                await(() -> {
                    Bus latest = repository.findBusById("BUS-101").get();
                    return latest.getLastUpdated() > previousTimestamp && latest.getX() != previousX;
                }, 3000L);
            } finally {
                fleet.close();
            }
        }
    }

    @Test
    void assignedBusCanSendStationaryTelemetryWhileWaitingForItsFutureDeparture() throws Exception {
        NetworkRepository repository = new NetworkRepository();
        DataSeeder.seed(repository);
        long departure = System.currentTimeMillis() + 30_000L;
        java.util.List<ScheduledStop> tripStops = new ArrayList<ScheduledStop>();
        java.util.List<ScheduledStopDTO> tripStopDtos = new ArrayList<ScheduledStopDTO>();
        int stopOffset = 0;
        for (String stationId : repository.findLineById("L1").get().getStationIds()) {
            long arrival = departure + stopOffset++ * 300_000L;
            tripStops.add(new ScheduledStop(stationId, java.time.Instant.ofEpochMilli(arrival)));
            tripStopDtos.add(new ScheduledStopDTO(stationId, arrival));
        }
        repository.createScheduledTrip(new com.citymove.common.model.ScheduledTrip("TRIP-WAITING", "L1",
                java.time.Instant.ofEpochMilli(departure), tripStops)
                .assignTo(repository.findBusById("BUS-101").get()));
        Bus initial = repository.findBusById("BUS-101").get();
        BusRoute route = BusRoute.seededRoutes()[0];
        ScheduledTripDTO dto = new ScheduledTripDTO("TRIP-WAITING", "L1", "BUS-101", departure,
                tripStopDtos.toArray(new ScheduledStopDTO[tripStopDtos.size()]));
        Map<String, java.util.List<ScheduledTripPlan>> plans = new HashMap<String, java.util.List<ScheduledTripPlan>>();
        plans.put("BUS-101", java.util.Collections.singletonList(ScheduledTripPlan.fromDto(dto)));

        try (TcpTelemetryServer server = new TcpTelemetryServer(repository, 0)) {
            server.start();
            BusFleetSimulator fleet = new BusFleetSimulator(Arrays.asList(route), "127.0.0.1",
                    server.getPort(), 80L, plans, null);
            try {
                fleet.start();
                await(() -> repository.findBusById("BUS-101").get().getLastUpdated() > initial.getLastUpdated(), 3000L);
                Bus accepted = repository.findBusById("BUS-101").get();
                assertEquals(initial.getX(), accepted.getX(), 1.0e-9);
                assertEquals(initial.getY(), accepted.getY(), 1.0e-9);
                assertEquals("ST-2", accepted.getTargetStationId());
                assertTrue(fleet.getTelemetryMetrics().getSuccessfulMessageCount() > 0L,
                        "The server ACK must confirm the waiting heartbeat.");
                assertEquals(0L, repository.findActiveScheduledTripProgress("BUS-101").isPresent() ? 1L : 0L,
                        "A waiting heartbeat must not start the commercial trip early.");
            } finally {
                fleet.close();
            }
        }
    }

    @Test
    void sendsDelayBreakdownRestartAndTelemetryPauseAndResume() throws Exception {
        NetworkRepository repository = new NetworkRepository();
        DataSeeder.seed(repository);
        long initialTimestamp = repository.findBusById("BUS-101").get().getLastUpdated();
        try (TcpTelemetryServer server = new TcpTelemetryServer(repository, 0)) {
            server.start();
            BusFleetSimulator fleet = new BusFleetSimulator(1, "127.0.0.1", server.getPort(), 80L, null);
            try {
                fleet.start();
                await(() -> repository.findBusById("BUS-101").get().getLastUpdated() > initialTimestamp, 3000L);
                SimulatedBus simulated = fleet.getBuses().get(0);
                simulated.setDelayed(true);
                await(() -> repository.findBusById("BUS-101").get().getStatus() == BusState.EN_RETARD, 3000L);
                assertTrue(repository.findBusById("BUS-101").get().getSpeedKmh() > 0.0
                        && repository.findBusById("BUS-101").get().getSpeedKmh() < 30.0);

                simulated.breakDown();
                await(() -> repository.findBusById("BUS-101").get().getStatus() == BusState.EN_PANNE, 3000L);
                assertEquals(0.0, repository.findBusById("BUS-101").get().getSpeedKmh());

                simulated.restart();
                await(() -> repository.findBusById("BUS-101").get().getStatus() == BusState.EN_SERVICE
                        && repository.findBusById("BUS-101").get().getSpeedKmh() > 0.0, 3000L);

                simulated.setTelemetryEnabled(false);
                Thread.sleep(250L);
                long silentTimestamp = repository.findBusById("BUS-101").get().getLastUpdated();
                Thread.sleep(250L);
                assertEquals(silentTimestamp, repository.findBusById("BUS-101").get().getLastUpdated(),
                        "Aucune télémétrie ne doit arriver pendant la suspension.");
                simulated.setTelemetryEnabled(true);
                await(() -> repository.findBusById("BUS-101").get().getLastUpdated() > silentTimestamp, 3000L);
            } finally {
                fleet.close();
            }
        }
    }

    @Test
    void reconnectsAfterTheTcpServerRestartsOnItsPort() throws Exception {
        NetworkRepository repository = new NetworkRepository();
        DataSeeder.seed(repository);
        TcpTelemetryServer firstServer = new TcpTelemetryServer(repository, 0);
        firstServer.start();
        int port = firstServer.getPort();
        long initialTimestamp = repository.findBusById("BUS-101").get().getLastUpdated();
        BusFleetSimulator fleet = new BusFleetSimulator(1, "127.0.0.1", port, 80L, null);
        try {
            fleet.start();
            await(() -> repository.findBusById("BUS-101").get().getLastUpdated() > initialTimestamp, 3000L);
            firstServer.close();
            Thread.sleep(250L);
            long disconnectedTimestamp = repository.findBusById("BUS-101").get().getLastUpdated();
            try (TcpTelemetryServer restarted = new TcpTelemetryServer(repository, port)) {
                restarted.start();
                await(() -> repository.findBusById("BUS-101").get().getLastUpdated() > disconnectedTimestamp, 5000L);
            }
        } finally {
            fleet.close();
            firstServer.close();
        }
    }

    private static Set<String> busIds(Iterable<Bus> buses) {
        Set<String> result = new HashSet<String>();
        for (Bus bus : buses) result.add(bus.getId());
        return result;
    }

    private static Set<String> simulatorIds(BusFleetSimulator fleet) {
        Set<String> result = new HashSet<String>();
        for (SimulatedBus bus : fleet.getBuses()) result.add(bus.getId());
        return result;
    }

    private static boolean allHaveMovingTelemetry(NetworkRepository repository, Set<String> ids,
                                                  Map<String, Bus> initialBuses) {
        for (String id : ids) {
            Bus bus = repository.findBusById(id).get();
            Bus initial = initialBuses.get(id);
            if (bus.getLastUpdated() <= initial.getLastUpdated()
                    || (bus.getX() == initial.getX() && bus.getY() == initial.getY())
                    || bus.getSpeedKmh() <= 0.0
                    || bus.getStatus() != BusState.EN_SERVICE) return false;
        }
        return true;
    }

    private static boolean allHaveFreshChangedPositions(NetworkRepository repository, Map<String, Bus> initial) {
        for (Map.Entry<String, Bus> entry : initial.entrySet()) {
            Bus bus = repository.findBusById(entry.getKey()).get();
            Bus start = entry.getValue();
            if (bus.getLastUpdated() <= start.getLastUpdated()
                    || (bus.getX() == start.getX() && bus.getY() == start.getY())) return false;
        }
        return true;
    }

    private static void await(Check condition, long timeoutMillis) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while (System.nanoTime() < deadline) {
            if (condition.ready()) return;
            Thread.sleep(25L);
        }
        fail("Les six bus n'ont pas transmis de télémétrie mobile dans le délai prévu.");
    }

    private interface Check { boolean ready(); }
}

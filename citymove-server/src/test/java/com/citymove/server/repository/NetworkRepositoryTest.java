package com.citymove.server.repository;

import com.citymove.common.model.Alert;
import com.citymove.common.model.AlertSeverity;
import com.citymove.common.model.Bus;
import com.citymove.common.model.BusState;
import com.citymove.common.model.BusTelemetry;
import com.citymove.common.model.Incident;
import com.citymove.common.model.IncidentType;
import com.citymove.common.model.Line;
import com.citymove.common.model.ScheduledStop;
import com.citymove.common.model.ScheduledTrip;
import com.citymove.common.model.Station;
import com.citymove.common.protocol.TcpMessageType;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.time.Instant;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NetworkRepositoryTest {

    @Test
    void shouldStoreAndReturnIndependentCopiesOfNetworkObjects() {
        NetworkRepository repository = new NetworkRepository();
        Station station = new Station("ST-1", "Gare", 1.0, 2.0);
        Line line = new Line("L1", "Ligne 1", "#112233", Arrays.asList("ST-1"));
        Bus bus = bus("BUS-1", "L1");
        repository.saveStation(station);
        repository.saveLine(line);
        repository.saveBus(bus);

        station.setName("Modifie");
        bus.setX(999.0);
        assertEquals("Gare", repository.findStationById("ST-1").get().getName());
        assertEquals(0.0, repository.findBusById("BUS-1").get().getX());
        repository.findBusById("BUS-1").get().setX(500.0);
        assertEquals(0.0, repository.findBusById("BUS-1").get().getX());
    }

    @Test
    void shouldApplyTelemetryAndManageAlertsAndIncidents() {
        NetworkRepository repository = new NetworkRepository();
        saveRoute(repository, "L1", "ST-1", "ST-2");
        saveRoute(repository, "L2", "ST-2");
        repository.saveBus(bus("BUS-1", "L1"));
        BusTelemetry telemetry = new BusTelemetry("BUS-1", "L2", 100.0, 0.0, 40.0,
                BusState.EN_RETARD, "ST-2", 123456L);

        assertTrue(repository.applyTelemetry(telemetry, TcpMessageType.TELEMETRY).isPresent());
        Bus updated = repository.findBusById("BUS-1").get();
        assertEquals("L2", updated.getLineId());
        assertEquals(100.0, updated.getX());
        assertEquals(BusState.EN_RETARD, updated.getStatus());
        assertEquals(123456L, updated.getLastUpdated());
        BusTelemetry heartbeat = new BusTelemetry("BUS-1", "L1", 999.0, 999.0, 99.0,
                BusState.EN_SERVICE, "ST-9", 124000L);
        assertTrue(repository.applyTelemetry(heartbeat, TcpMessageType.HEARTBEAT).isPresent());
        Bus afterHeartbeat = repository.findBusById("BUS-1").get();
        assertEquals(100.0, afterHeartbeat.getX());
        assertEquals(40.0, afterHeartbeat.getSpeedKmh());
        assertEquals(BusState.EN_SERVICE, afterHeartbeat.getStatus());

        Alert alert = new Alert("A1", "BUS-1", IncidentType.PANNE, AlertSeverity.WARNING,
                "Panne", 123L, false);
        Incident incident = new Incident("I1", "BUS-1", "L1", IncidentType.PANNE,
                "Panne", 123L, false, 0L);
        repository.saveAlert(alert);
        repository.saveIncident(incident);
        alert.setMessage("Change local");
        repository.findAllAlerts().get(0).setMessage("Change lecture");
        assertEquals("Panne", repository.findAllAlerts().get(0).getMessage());
        assertNotNull(repository.findAllIncidents().get(0));
    }

    @Test
    void exactRetryOfAcceptedTelemetryIsAcknowledgedButChangedRetryIsRejected() {
        NetworkRepository repository = new NetworkRepository();
        saveRoute(repository, "L1", "ST-1", "ST-2");
        repository.saveBus(bus("BUS-1", "L1"));
        BusTelemetry accepted = new BusTelemetry("BUS-1", "L1", 10.0, 0.0, 25.0,
                BusState.EN_SERVICE, "ST-2", 200L);
        accepted.setMotionMode("UNSCHEDULED");

        assertTrue(repository.applyTelemetry(accepted, TcpMessageType.TELEMETRY).isPresent());
        assertTrue(repository.applyTelemetry(accepted, TcpMessageType.TELEMETRY).isPresent(),
                "An identical retry must be acknowledged after an ACK was lost.");
        assertEquals(10.0, repository.findBusById("BUS-1").get().getX());

        BusTelemetry changedRetry = new BusTelemetry("BUS-1", "L1", 20.0, 0.0, 25.0,
                BusState.EN_SERVICE, "ST-2", 200L);
        changedRetry.setMotionMode("UNSCHEDULED");
        assertFalse(repository.applyTelemetry(changedRetry, TcpMessageType.TELEMETRY).isPresent(),
                "A reused timestamp with different movement data must not be accepted.");
        assertEquals(10.0, repository.findBusById("BUS-1").get().getX());
    }

    @Test
    void shouldRequireExistingStationsForLineRelations() {
        NetworkRepository repository = new NetworkRepository();
        repository.saveStation(new Station("ST-1", "Gare", 0.0, 0.0));

        assertThrows(IllegalArgumentException.class,
                () -> repository.saveLine(new Line("L1", "Ligne 1", "#112233", Arrays.asList("ST-MISSING"))));
        repository.saveLine(new Line("L1", "Ligne 1", "#112233", Arrays.asList("ST-1")));
        assertThrows(IllegalArgumentException.class,
                () -> repository.updateLine("L1", "Ligne 1", "#112233", Arrays.asList("ST-MISSING")));
    }

    @Test
    void shouldRequireAnExistingLineWhenSavingOrAssigningABus() {
        NetworkRepository repository = new NetworkRepository();
        repository.saveStation(new Station("ST-1", "Gare", 0.0, 0.0));
        repository.saveLine(new Line("L1", "Ligne 1", "#112233", Arrays.asList("ST-1")));

        assertThrows(IllegalArgumentException.class, () -> repository.saveBus(bus("BUS-1", "L-MISSING")));
        repository.saveBus(bus("BUS-1", "L1"));
        assertFalse(repository.assignBusToLine("BUS-1", "L-MISSING").isPresent());
        assertTrue(repository.assignBusToLine("BUS-1", "L1").isPresent());
    }

    @Test
    void shouldPreventRemovingStationsUsedByLinesOrBuses() {
        NetworkRepository repository = new NetworkRepository();
        saveRoute(repository, "L1", "ST-1", "ST-2");
        repository.saveBus(new Bus("BUS-1", "123-TN-45", "L1", 50, 1.0, 2.0, 0.0,
                BusState.HORS_LIGNE, "ST-2", 100L));

        assertFalse(repository.removeStation("ST-1"), "Une station de ligne ne doit pas être supprimée.");
        assertFalse(repository.removeStation("ST-2"), "Une station cible de bus ne doit pas être supprimée.");
        assertTrue(repository.findStationById("ST-2").isPresent());
    }

    @Test
    void shouldRejectTelemetryWithUnknownLineOrStation() {
        NetworkRepository repository = new NetworkRepository();
        saveRoute(repository, "L1", "ST-1", "ST-2");
        saveRoute(repository, "L2", "ST-2");
        repository.saveBus(bus("BUS-1", "L1"));
        long timestamp = repository.findBusById("BUS-1").get().getLastUpdated();

        BusTelemetry unknownLine = new BusTelemetry("BUS-1", "L-MISSING", 20.0, 30.0, 40.0,
                BusState.EN_SERVICE, "ST-2", timestamp + 10L);
        BusTelemetry unknownStation = new BusTelemetry("BUS-1", "L1", 20.0, 30.0, 40.0,
                BusState.EN_SERVICE, "ST-MISSING", timestamp + 10L);
        BusTelemetry incompatibleLine = new BusTelemetry("BUS-1", "L2", 20.0, 30.0, 40.0,
                BusState.EN_SERVICE, null, timestamp + 10L);
        assertFalse(repository.applyTelemetry(unknownLine, TcpMessageType.TELEMETRY).isPresent());
        assertFalse(repository.applyTelemetry(unknownStation, TcpMessageType.TELEMETRY).isPresent());
        assertFalse(repository.applyTelemetry(incompatibleLine, TcpMessageType.TELEMETRY).isPresent(),
                "Une station cible conservée doit appartenir à la nouvelle ligne.");
        assertEquals(0.0, repository.findBusById("BUS-1").get().getX());
        assertEquals(timestamp, repository.findBusById("BUS-1").get().getLastUpdated());
    }

    @Test
    void shouldRejectTelemetryOutsideTheReportedRouteSegment() {
        NetworkRepository repository = new NetworkRepository();
        saveRoute(repository, "L1", "ST-1", "ST-2");
        repository.saveBus(bus("BUS-1", "L1"));
        long timestamp = repository.findBusById("BUS-1").get().getLastUpdated();
        BusTelemetry offRoute = new BusTelemetry("BUS-1", "L1", 50.0, 20.0, 30.0,
                BusState.EN_SERVICE, "ST-2", timestamp + 1L);

        assertFalse(repository.applyTelemetry(offRoute, TcpMessageType.TELEMETRY).isPresent());
        assertEquals(0.0, repository.findBusById("BUS-1").get().getX());
    }

    @Test
    void shouldRejectOlderTelemetryWithoutReplacingNewerBusData() {
        NetworkRepository repository = new NetworkRepository();
        saveRoute(repository, "L1", "ST-1", "ST-2");
        repository.saveBus(bus("BUS-1", "L1"));
        long currentTimestamp = repository.findBusById("BUS-1").get().getLastUpdated();
        BusTelemetry stale = new BusTelemetry("BUS-1", "L1", 999.0, 888.0, 10.0,
                BusState.EN_PANNE, "ST-2", currentTimestamp - 1L);

        assertFalse(repository.applyTelemetry(stale, TcpMessageType.TELEMETRY).isPresent());
        Bus unchanged = repository.findBusById("BUS-1").get();
        assertEquals(0.0, unchanged.getX());
        assertEquals(0.0, unchanged.getY());
        assertEquals(BusState.EN_SERVICE, unchanged.getStatus());
        assertEquals(currentTimestamp, unchanged.getLastUpdated());
    }

    @Test
    void shouldAllowStationaryBreakdownAndOfflineUpdatesButRejectGpsProgressAtomically() {
        for (BusState stoppedState : Arrays.asList(BusState.EN_PANNE, BusState.HORS_LIGNE)) {
            NetworkRepository repository = new NetworkRepository();
            saveRoute(repository, "L1", "ST-1", "ST-2");
            repository.saveBus(bus("BUS-1", "L1"));
            Bus before = repository.findBusById("BUS-1").get();

            BusTelemetry stateOnly = new BusTelemetry("BUS-1", "L1", before.getX(), before.getY(),
                    0.0, stoppedState, before.getTargetStationId(), before.getLastUpdated() + 1L);
            assertTrue(repository.applyTelemetry(stateOnly, TcpMessageType.TELEMETRY).isPresent());
            Bus stopped = repository.findBusById("BUS-1").get();
            assertEquals(stoppedState, stopped.getStatus());
            assertEquals(before.getX(), stopped.getX());
            assertEquals(before.getY(), stopped.getY());
            assertEquals(0.0, stopped.getSpeedKmh(), 0.0,
                    "A stationary breakdown/offline status may report zero speed.");

            BusTelemetry attemptedProgress = new BusTelemetry("BUS-1", "L1", 10.0, 0.0, 45.0,
                    stoppedState, "ST-2", stopped.getLastUpdated() + 1L);
            assertFalse(repository.applyTelemetry(attemptedProgress, TcpMessageType.TELEMETRY).isPresent());
            Bus unchanged = repository.findBusById("BUS-1").get();
            assertEquals(stoppedState, unchanged.getStatus());
            assertEquals(stopped.getX(), unchanged.getX());
            assertEquals(stopped.getY(), unchanged.getY());
            assertEquals(stopped.getSpeedKmh(), unchanged.getSpeedKmh(), 0.0);
            assertEquals(stopped.getTargetStationId(), unchanged.getTargetStationId());
            assertEquals(stopped.getLastUpdated(), unchanged.getLastUpdated());

            BusTelemetry invalidStationarySpeed = new BusTelemetry("BUS-1", "L1", stopped.getX(), stopped.getY(),
                    Double.NaN, stoppedState, stopped.getTargetStationId(), stopped.getLastUpdated() + 1L);
            assertFalse(repository.applyTelemetry(invalidStationarySpeed, TcpMessageType.TELEMETRY).isPresent());
            Bus stillUnchanged = repository.findBusById("BUS-1").get();
            assertEquals(stopped.getSpeedKmh(), stillUnchanged.getSpeedKmh(), 0.0);
            assertEquals(stopped.getLastUpdated(), stillUnchanged.getLastUpdated());
        }
    }

    @Test
    void rejectedBrokenTripProgressDoesNotAdvanceTheScheduledRun() {
        long departure = 2000000000000L;
        NetworkRepository repository = new NetworkRepository(() -> departure);
        saveRoute(repository, "L1", "ST-1", "ST-2");
        repository.saveBus(new Bus("BUS-1", "123-TN-45", "L1", 50, 0, 0, 0,
                BusState.EN_SERVICE, "ST-1", departure - 1L));
        repository.createScheduledTrip(trip("TRIP-1", "L1", "BUS-1", Instant.ofEpochMilli(departure),
                Instant.ofEpochMilli(departure + 60000L)));

        BusTelemetry brokenStart = new BusTelemetry("BUS-1", "TRIP-1", "L1", 0, 0, 25,
                BusState.EN_PANNE, "ST-2", departure);
        assertFalse(repository.applyTelemetry(brokenStart, TcpMessageType.TELEMETRY).isPresent());
        Bus unchanged = repository.findBusById("BUS-1").get();
        assertEquals(0.0, unchanged.getX());
        assertEquals(0.0, unchanged.getSpeedKmh());
        assertEquals("ST-1", unchanged.getTargetStationId());

        BusTelemetry validStart = new BusTelemetry("BUS-1", "TRIP-1", "L1", 0, 0, 25,
                BusState.EN_SERVICE, "ST-2", departure + 1L);
        assertTrue(repository.applyTelemetry(validStart, TcpMessageType.TELEMETRY).isPresent(),
                "A rejected broken-state message must not reserve or advance the trip.");
    }

    @Test
    void shouldNotAllowLineChangesToInvalidateBusTargetStation() {
        NetworkRepository repository = new NetworkRepository();
        saveRoute(repository, "L1", "ST-1", "ST-2");
        saveRoute(repository, "L2", "ST-2");
        repository.saveBus(bus("BUS-1", "L1"));

        assertThrows(IllegalArgumentException.class,
                () -> repository.updateLine("L1", "Ligne 1", "#112233", Arrays.asList("ST-2")));
        assertThrows(IllegalArgumentException.class,
                () -> repository.assignBusToLine("BUS-1", "L2"));
    }

    @Test
    void shouldSeedOnlyAnEmptyRepository() {
        NetworkRepository repository = new NetworkRepository();
        DataSeeder.seedIfEmpty(repository);
        assertEquals(12, repository.findAllStations().size());
        assertEquals(3, repository.findAllLines().size());
        assertEquals(6, repository.findAllBuses().size());
        assertEquals(6, repository.findAllScheduledTrips().size());
        for (com.citymove.common.model.ScheduledTrip trip : repository.findAllScheduledTrips()) {
            assertTrue(trip.isAssigned());
            assertEquals(trip.getStops().size(), repository.findLineById(trip.getLineId()).get().getStationIds().size());
            assertTrue(trip.getStops().size() >= 2);
            trip.validateAgainst(repository.findLineById(trip.getLineId()).get());
            assertEquals(trip.getLineId(), repository.findBusById(trip.getBusId()).get().getLineId());
        }
        DataSeeder.seedIfEmpty(repository);
        assertEquals(6, repository.findAllBuses().size());
        assertEquals(6, repository.findAllScheduledTrips().size());
    }

    @Test
    void shouldStoreTripsInDepartureOrderAndUpdateWithoutChangingTheirIdentity() {
        NetworkRepository repository = new NetworkRepository();
        saveRoute(repository, "L1", "ST-1", "ST-2");
        Instant start = Instant.parse("2026-12-02T09:00:00Z");
        repository.createScheduledTrip(trip("TRIP-LATER", "L1", null, start.plusSeconds(3600), start.plusSeconds(3900)));
        repository.createScheduledTrip(trip("TRIP-EARLIER", "L1", null, start, start.plusSeconds(600)));

        assertEquals(Arrays.asList("TRIP-EARLIER", "TRIP-LATER"), Arrays.asList(
                repository.findAllScheduledTrips().get(0).getTripId(), repository.findAllScheduledTrips().get(1).getTripId()));
        ScheduledTrip changed = trip("TRIP-EARLIER", "L1", null, start.plusSeconds(60), start.plusSeconds(660));
        assertTrue(repository.updateScheduledTrip(changed).isPresent());
        assertEquals("TRIP-EARLIER", repository.findAllScheduledTrips().get(0).getTripId());
        assertFalse(repository.updateScheduledTrip(trip("TRIP-RENAMED", "L1", null, start, start.plusSeconds(600))).isPresent());
        assertTrue(repository.removeScheduledTrip("TRIP-LATER"));
        assertFalse(repository.removeScheduledTrip("TRIP-LATER"));
    }

    @Test
    void shouldRejectOverlappingTripsForTheSameBusAndLeaveExistingAssignmentsUnchanged() {
        NetworkRepository repository = new NetworkRepository();
        saveRoute(repository, "L1", "ST-1", "ST-2");
        repository.saveBus(bus("BUS-1", "L1"));
        Instant start = Instant.parse("2026-12-02T09:00:00Z");
        repository.createScheduledTrip(trip("TRIP-1", "L1", "BUS-1", start, start.plusSeconds(1800)));

        assertThrows(IllegalArgumentException.class, () -> repository.createScheduledTrip(
                trip("TRIP-2", "L1", "BUS-1", start.plusSeconds(1799), start.plusSeconds(3600))));
        repository.createScheduledTrip(trip("TRIP-2", "L1", "BUS-1", start.plusSeconds(1800), start.plusSeconds(3600)));
        assertThrows(IllegalArgumentException.class, () -> repository.updateScheduledTrip(
                trip("TRIP-1", "L1", "BUS-1", start.plusSeconds(1), start.plusSeconds(3600))));
        assertEquals(start.plusSeconds(1800), repository.findAllScheduledTrips().get(0).getStops().get(1).getPlannedArrivalAt());
        assertEquals(Arrays.asList("TRIP-1", "TRIP-2"), Arrays.asList(
                repository.findAllScheduledTrips().get(0).getTripId(), repository.findAllScheduledTrips().get(1).getTripId()));
    }

    @Test
    void shouldPreventNetworkEditsThatWouldInvalidateExistingTrips() {
        NetworkRepository repository = new NetworkRepository();
        saveRoute(repository, "L1", "ST-1", "ST-2");
        saveRoute(repository, "L2", "ST-1", "ST-2");
        repository.saveBus(bus("BUS-1", "L1"));
        Instant start = Instant.parse("2026-12-02T09:00:00Z");
        repository.createScheduledTrip(trip("TRIP-1", "L1", "BUS-1", start, start.plusSeconds(900)));

        assertThrows(IllegalArgumentException.class,
                () -> repository.updateLine("L1", "Changed", "#112233", Collections.singletonList("ST-1")));
        assertThrows(IllegalArgumentException.class, () -> repository.removeLine("L1"));
        assertThrows(IllegalArgumentException.class, () -> repository.assignBusToLine("BUS-1", "L2"));
        assertThrows(IllegalArgumentException.class, () -> repository.updateBusDetails("BUS-1", "123-TN-45", "L2"));
        assertThrows(IllegalArgumentException.class, () -> repository.removeBus("BUS-1"));
        BusTelemetry routeSwitch = new BusTelemetry("BUS-1", "L2", 50.0, 0.0, 25.0,
                BusState.EN_SERVICE, "ST-2", start.toEpochMilli() + 1L);
        assertFalse(repository.applyTelemetry(routeSwitch, TcpMessageType.TELEMETRY).isPresent());
        assertFalse(repository.removeStation("ST-2"));
        assertEquals(Arrays.asList("ST-1", "ST-2"), repository.findLineById("L1").get().getStationIds());
        assertEquals("L1", repository.findBusById("BUS-1").get().getLineId());
        assertEquals(1, repository.findAllScheduledTrips().size());
    }

    @Test
    void shouldKeepTripsForDifferentLinesAndStationsIndependent() {
        NetworkRepository repository = new NetworkRepository();
        saveRoute(repository, "L1", "ST-1", "ST-2");
        saveRoute(repository, "L2", "ST-3", "ST-4");
        repository.saveBus(bus("BUS-1", "L1"));
        repository.saveBus(new Bus("BUS-2", "123-TN-46", "L2", 50, 0.0, 0.0, 25.0,
                BusState.EN_SERVICE, "ST-3", 100L));
        Instant departure = Instant.parse("2026-12-02T09:00:00Z");
        repository.createScheduledTrip(trip("TRIP-L1", "L1", "BUS-1", departure, departure.plusSeconds(600)));
        ScheduledTrip secondLine = new ScheduledTrip("TRIP-L2", "L2", departure, Arrays.asList(
                new ScheduledStop("ST-3", departure), new ScheduledStop("ST-4", departure.plusSeconds(900))))
                .assignTo(new Bus("BUS-2", "123-TN-46", "L2", 50, 0.0, 0.0, 25.0,
                        BusState.EN_SERVICE, "ST-3", departure.toEpochMilli()));
        repository.createScheduledTrip(secondLine);

        assertEquals(2, repository.findAllScheduledTrips().size());
        assertEquals("L1", repository.findAllScheduledTrips().get(0).getLineId());
        assertEquals("L2", repository.findAllScheduledTrips().get(1).getLineId());
        assertEquals("ST-4", repository.findAllScheduledTrips().get(1).getStops().get(1).getStationId());
    }

    @Test
    void shouldRequireExactTripAssignmentAndAcceptLegacyProgressOnlyForUnscheduledBuses() {
        final long departure = 2000000000000L;
        final long[] clock = {departure};
        NetworkRepository repository = new NetworkRepository(() -> clock[0]);
        saveRoute(repository, "L1", "ST-1", "ST-2");
        saveRoute(repository, "L2", "ST-3", "ST-4");
        repository.saveBus(bus("BUS-1", "L1"));
        repository.saveBus(new Bus("BUS-2", "123-TN-46", "L2", 50, 0, 0, 25,
                BusState.EN_SERVICE, "ST-3", 100L));
        repository.createScheduledTrip(trip("TRIP-1", "L1", "BUS-1", Instant.ofEpochMilli(departure),
                Instant.ofEpochMilli(departure + 60000L)));

        BusTelemetry noTrip = new BusTelemetry("BUS-1", "L1", 1, 0, 25, BusState.EN_SERVICE, "ST-2", departure);
        assertFalse(repository.applyTelemetry(noTrip, TcpMessageType.TELEMETRY).isPresent());
        BusTelemetry wrongBus = new BusTelemetry("BUS-2", "TRIP-1", "L1", 0, 0, 25,
                BusState.EN_SERVICE, "ST-2", departure);
        assertFalse(repository.applyTelemetry(wrongBus, TcpMessageType.TELEMETRY).isPresent());
        BusTelemetry wrongLine = new BusTelemetry("BUS-1", "TRIP-1", "L2", 0, 0, 25,
                BusState.EN_SERVICE, "ST-2", departure);
        assertFalse(repository.applyTelemetry(wrongLine, TcpMessageType.TELEMETRY).isPresent());

        BusTelemetry validStart = new BusTelemetry("BUS-1", "TRIP-1", "L1", 0, 0, 25,
                BusState.EN_SERVICE, "ST-2", departure);
        validStart.setMotionMode("SCHEDULED_TRIP");
        assertTrue(repository.applyTelemetry(validStart, TcpMessageType.TELEMETRY).isPresent());
        BusTelemetry legacyFreeBus = new BusTelemetry("BUS-2", "L2", 1, 0, 25,
                BusState.EN_SERVICE, "ST-4", departure + 1L);
        assertTrue(repository.applyTelemetry(legacyFreeBus, TcpMessageType.TELEMETRY).isPresent());
        BusTelemetry wrongProgress = new BusTelemetry("BUS-1", "TRIP-1", "L1", 0, 0, 25,
                BusState.EN_SERVICE, "ST-1", departure + 2L);
        assertFalse(repository.applyTelemetry(wrongProgress, TcpMessageType.TELEMETRY).isPresent());

        BusTelemetry finish = new BusTelemetry("BUS-1", "TRIP-1", "L1", 100, 0, 0,
                BusState.EN_SERVICE, "ST-2", departure + 30000L);
        assertTrue(repository.applyTelemetry(finish, TcpMessageType.TELEMETRY).isPresent());
        BusTelemetry restartAfterFinish = new BusTelemetry("BUS-1", "TRIP-1", "L1", 100, 0, 25,
                BusState.EN_SERVICE, "ST-2", departure + 30001L);
        assertFalse(repository.applyTelemetry(restartAfterFinish, TcpMessageType.TELEMETRY).isPresent());
    }

    @Test
    void shouldRejectScheduledTripStartBeforeDepartureAndAfterMissedGrace() {
        final long departure = 2000000000000L;
        final long[] clock = {departure - 1L};
        NetworkRepository repository = new NetworkRepository(() -> clock[0]);
        saveRoute(repository, "L1", "ST-1", "ST-2");
        repository.saveBus(bus("BUS-1", "L1"));
        repository.createScheduledTrip(trip("TRIP-1", "L1", "BUS-1", Instant.ofEpochMilli(departure),
                Instant.ofEpochMilli(departure + 60000L)));
        BusTelemetry start = new BusTelemetry("BUS-1", "TRIP-1", "L1", 0, 0, 25,
                BusState.EN_SERVICE, "ST-2", departure);
        assertFalse(repository.applyTelemetry(start, TcpMessageType.TELEMETRY).isPresent());
        clock[0] = departure + 5001L;
        assertFalse(repository.applyTelemetry(start, TcpMessageType.TELEMETRY).isPresent());
    }

    @Test
    void acceptsStationaryWaitingTelemetryForAssignedFutureTripWithoutChangingItsTarget() {
        long now = 2000000000000L;
        NetworkRepository repository = new NetworkRepository(() -> now);
        saveRoute(repository, "L1", "ST-1", "ST-2");
        Bus original = new Bus("BUS-1", "123-TN-45", "L1", 50, 0, 0, 25,
                BusState.EN_SERVICE, "ST-2", now - 1L);
        repository.saveBus(original);
        repository.createScheduledTrip(trip("TRIP-FUTURE", "L1", "BUS-1", Instant.ofEpochMilli(now + 60000L),
                Instant.ofEpochMilli(now + 120000L)));

        BusTelemetry waiting = new BusTelemetry("BUS-1", "L1", 0, 0, 25,
                BusState.EN_SERVICE, "ST-2", now);

        assertTrue(repository.applyTelemetry(waiting, TcpMessageType.TELEMETRY).isPresent());
        Bus updated = repository.findBusById("BUS-1").get();
        assertEquals(original.getX(), updated.getX());
        assertEquals(original.getY(), updated.getY());
        assertEquals(original.getTargetStationId(), updated.getTargetStationId());
        assertEquals(waiting.getTimestamp(), updated.getLastUpdated());
    }

    @Test
    void shouldRequireExplicitModesForAssignedRepositioningAndUnscheduledMovement() {
        long departure = 2000000000000L;
        final long[] clock = {departure + 60001L};
        NetworkRepository repository = new NetworkRepository(() -> clock[0]);
        saveRoute(repository, "L1", "ST-1", "ST-2");
        repository.saveBus(new Bus("BUS-1", "123-TN-45", "L1", 50, 100, 0, 0,
                BusState.EN_SERVICE, "ST-2", departure));
        repository.createScheduledTrip(trip("TRIP-1", "L1", "BUS-1", Instant.ofEpochMilli(departure),
                Instant.ofEpochMilli(departure + 60000L)));
        repository.createScheduledTrip(trip("TRIP-2", "L1", "BUS-1", Instant.ofEpochMilli(departure + 120000L),
                Instant.ofEpochMilli(departure + 180000L)));

        BusTelemetry legacyProgress = new BusTelemetry("BUS-1", "L1", 50, 0, 25,
                BusState.EN_SERVICE, "ST-1", departure + 1L);
        assertFalse(repository.applyTelemetry(legacyProgress, TcpMessageType.TELEMETRY).isPresent(),
                "Legacy no-trip progress must not bypass an assigned course.");

        BusTelemetry mislabeledUnscheduled = new BusTelemetry("BUS-1", "L1", 50, 0, 25,
                BusState.EN_SERVICE, "ST-1", departure + 1L);
        mislabeledUnscheduled.setMotionMode("UNSCHEDULED");
        assertFalse(repository.applyTelemetry(mislabeledUnscheduled, TcpMessageType.TELEMETRY).isPresent(),
                "UNSCHEDULED must be rejected for a bus with assigned trips.");

        BusTelemetry reposition = new BusTelemetry("BUS-1", "L1", 50, 0, 25,
                BusState.EN_SERVICE, "ST-1", departure + 1L);
        reposition.setMotionMode("REPOSITIONING");
        assertTrue(repository.applyTelemetry(reposition, TcpMessageType.TELEMETRY).isPresent(),
                "Explicit repositioning is allowed between the bus's planned courses.");
        Bus unchanged = repository.findBusById("BUS-1").get();

        BusTelemetry missingMode = new BusTelemetry("BUS-1", "L1", 40, 0, 25,
                BusState.EN_SERVICE, "ST-1", departure + 2L);
        assertFalse(repository.applyTelemetry(missingMode, TcpMessageType.TELEMETRY).isPresent());
        Bus stillUnchanged = repository.findBusById("BUS-1").get();
        assertEquals(unchanged.getX(), stillUnchanged.getX());
        assertEquals(unchanged.getSpeedKmh(), stillUnchanged.getSpeedKmh(), 0.0);
        assertEquals(unchanged.getTargetStationId(), stillUnchanged.getTargetStationId());

        clock[0] = departure + 180001L;
        BusTelemetry afterLastCourse = new BusTelemetry("BUS-1", "L1", 40, 0, 25,
                BusState.EN_SERVICE, "ST-1", departure + 3L);
        afterLastCourse.setMotionMode("REPOSITIONING");
        assertFalse(repository.applyTelemetry(afterLastCourse, TcpMessageType.TELEMETRY).isPresent(),
                "Repositioning without an upcoming scheduled course must be rejected.");
        assertEquals(unchanged.getX(), repository.findBusById("BUS-1").get().getX());

        NetworkRepository insideWindow = new NetworkRepository(() -> departure + 30000L);
        saveRoute(insideWindow, "L1", "ST-1", "ST-2");
        insideWindow.saveBus(bus("BUS-1", "L1"));
        insideWindow.createScheduledTrip(trip("TRIP-WINDOW", "L1", "BUS-1", Instant.ofEpochMilli(departure),
                Instant.ofEpochMilli(departure + 60000L)));
        BusTelemetry duringCourse = new BusTelemetry("BUS-1", "L1", 10, 0, 25,
                BusState.EN_SERVICE, "ST-2", departure + 1L);
        duringCourse.setMotionMode("REPOSITIONING");
        assertFalse(insideWindow.applyTelemetry(duringCourse, TcpMessageType.TELEMETRY).isPresent());
        assertEquals(0.0, insideWindow.findBusById("BUS-1").get().getX());
    }

    @Test
    void explicitUnscheduledModeAndLegacyMessagesRemainValidForFreeBuses() {
        NetworkRepository repository = new NetworkRepository();
        saveRoute(repository, "L1", "ST-1", "ST-2");
        repository.saveBus(bus("BUS-FREE", "L1"));

        BusTelemetry legacy = new BusTelemetry("BUS-FREE", "L1", 10, 0, 25,
                BusState.EN_SERVICE, "ST-2", 101L);
        assertTrue(repository.applyTelemetry(legacy, TcpMessageType.TELEMETRY).isPresent());
        BusTelemetry explicit = new BusTelemetry("BUS-FREE", "L1", 20, 0, 25,
                BusState.EN_SERVICE, "ST-2", 102L);
        explicit.setMotionMode("UNSCHEDULED");
        assertTrue(repository.applyTelemetry(explicit, TcpMessageType.TELEMETRY).isPresent());
    }

    private static ScheduledTrip trip(String id, String lineId, String busId, Instant departure, Instant lastArrival) {
        ScheduledTrip trip = new ScheduledTrip(id, lineId, departure, Arrays.asList(
                new ScheduledStop("ST-1", departure), new ScheduledStop("ST-2", lastArrival)));
        if (busId == null) return trip;
        return trip.assignTo(new Bus(busId, "123-TN-45", lineId, 50, 0, 0, 25,
                BusState.EN_SERVICE, "ST-2", departure.toEpochMilli()));
    }

    private static Bus bus(String id, String lineId) {
        return new Bus(id, "123-TN-45", lineId, 50, 0.0, 0.0, 25.0,
                BusState.EN_SERVICE, "ST-1", 100L);
    }

    private static void saveRoute(NetworkRepository repository, String lineId, String... stationIds) {
        for (String stationId : stationIds) {
            if (!repository.findStationById(stationId).isPresent()) {
                double x = "ST-2".equals(stationId) ? 100.0 : 0.0;
                repository.saveStation(new Station(stationId, stationId, x, 0.0));
            }
        }
        if (!repository.findLineById(lineId).isPresent()) {
            repository.saveLine(new Line(lineId, lineId, "#112233", Arrays.asList(stationIds)));
        }
    }
}

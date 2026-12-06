package com.citymove.server.corba;

import com.citymove.common.model.Bus;
import com.citymove.common.model.BusState;
import com.citymove.common.model.BusTelemetry;
import com.citymove.common.model.Line;
import com.citymove.common.model.ScheduledStop;
import com.citymove.common.model.ScheduledTrip;
import com.citymove.common.model.Station;
import com.citymove.common.protocol.TcpMessageType;
import com.citymove.corba.BusStatus;
import com.citymove.corba.CityMoveException;
import com.citymove.corba.ScheduledArrivalDTO;
import com.citymove.server.repository.NetworkRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PassengerScheduledArrivalsTest {
    private static final long NOW = 2_000_000_000_000L;

    @Test
    void returnsOnlyRequestedUpcomingStopAndExactActiveTripEta() throws Exception {
        NetworkRepository repository = repository(true);
        PassengerServiceServant passenger = new PassengerServiceServant(repository);
        startTrip(repository, "TRIP-1", "BUS-1", "L1", NOW);

        ScheduledArrivalDTO[] arrivals = passenger.getScheduledArrivals("B");
        assertEquals(1, arrivals.length);
        ScheduledArrivalDTO arrival = arrivals[0];
        assertEquals("TRIP-1", arrival.tripId);
        assertEquals("BUS-1", arrival.busId);
        assertEquals("L1", arrival.lineId);
        assertEquals("B", arrival.stationId);
        assertEquals(NOW + 10 * 60_000L, arrival.plannedArrivalAtEpochMillis);
        assertTrue(arrival.etaAvailable);
        assertEquals(2, arrival.estimatedMinutes);
        assertEquals(NOW + 2 * 60_000L, arrival.estimatedArrivalAtEpochMillis);
        assertTrue(arrival.statusAvailable);
        assertEquals(BusStatus.EN_SERVICE, arrival.status);

        assertEquals(1, passenger.getScheduledArrivals("C").length);
        assertEquals(0, passenger.getScheduledArrivals("A").length,
                "The departure station has already been passed by the active trip.");
    }

    @Test
    void futureAndUnassignedTripsExposePlanButNeverAnEta() throws Exception {
        NetworkRepository repository = repository(false);
        ScheduledTrip unassigned = new ScheduledTrip("TRIP-FUTURE", "L1",
                Instant.ofEpochMilli(NOW + 60_000L), Arrays.asList(
                stop("A", NOW + 60_000L), stop("B", NOW + 11 * 60_000L), stop("C", NOW + 21 * 60_000L)));
        repository.createScheduledTrip(unassigned);

        ScheduledArrivalDTO[] arrivals = new PassengerServiceServant(repository).getScheduledArrivals("B");
        assertEquals(1, arrivals.length);
        assertEquals("TRIP-FUTURE", arrivals[0].tripId);
        assertEquals("", arrivals[0].busId);
        assertFalse(arrivals[0].etaAvailable);
        assertFalse(arrivals[0].statusAvailable);
    }

    @Test
    void activeRunEtaIsNotCopiedToTheNextTripForTheSameBusAndLine() throws Exception {
        NetworkRepository repository = repository(true);
        startTrip(repository, "TRIP-1", "BUS-1", "L1", NOW);
        repository.createScheduledTrip(trip("TRIP-2", "BUS-1", NOW + 30 * 60_000L));

        ScheduledArrivalDTO[] arrivals = new PassengerServiceServant(repository).getScheduledArrivals("B");
        assertEquals(2, arrivals.length);
        assertEquals("TRIP-1", arrivals[0].tripId);
        assertTrue(arrivals[0].etaAvailable);
        assertEquals("TRIP-2", arrivals[1].tripId);
        assertFalse(arrivals[1].etaAvailable);
    }

    @Test
    void brokenBusKeepsPlannedArrivalButCannotReceiveEta() throws Exception {
        NetworkRepository repository = repository(true);
        startTrip(repository, "TRIP-1", "BUS-1", "L1", NOW);
        for (BusState unavailable : Arrays.asList(BusState.EN_PANNE, BusState.HORS_LIGNE)) {
            repository.updateBusStatus("BUS-1", unavailable);
            ScheduledArrivalDTO arrival = new PassengerServiceServant(repository).getScheduledArrivals("B")[0];
            assertFalse(arrival.etaAvailable);
            assertTrue(arrival.statusAvailable);
            assertEquals(unavailable == BusState.EN_PANNE ? BusStatus.EN_PANNE : BusStatus.HORS_LIGNE, arrival.status);
            repository.updateBusStatus("BUS-1", BusState.EN_SERVICE);
        }
        repository.saveBus(new Bus("BUS-1", "TEST", "L1", 40, 0, 0, 0,
                BusState.EN_SERVICE, "B", NOW));
        assertFalse(new PassengerServiceServant(repository).getScheduledArrivals("B")[0].etaAvailable);
    }

    @Test
    void missedInactiveTripIsNotPresentedAsAnUpcomingArrival() throws Exception {
        NetworkRepository repository = repository(false);
        repository.createScheduledTrip(new ScheduledTrip("TRIP-MISSED", "L1", Instant.ofEpochMilli(NOW - 10_000L),
                Arrays.asList(stop("A", NOW - 10_000L), stop("B", NOW + 10 * 60_000L),
                        stop("C", NOW + 20 * 60_000L))).assignTo(new Bus("BUS-1", "TEST", "L1", 40,
                0, 0, 30, BusState.EN_SERVICE, "B", NOW - 10_000L)));
        assertEquals(0, new PassengerServiceServant(repository).getScheduledArrivals("B").length);
    }

    @Test
    void completedTripAndPassedStopAreNotReportedAsUpcoming() throws Exception {
        NetworkRepository repository = repository(true);
        startTrip(repository, "TRIP-1", "BUS-1", "L1", NOW);
        BusTelemetry finish = new BusTelemetry("BUS-1", "TRIP-1", "L1", 200, 0, 0,
                BusState.EN_SERVICE, "C", NOW + 1);
        finish.setMotionMode("SCHEDULED_TRIP");
        assertTrue(repository.applyTelemetry(finish, TcpMessageType.TELEMETRY).isPresent());

        PassengerServiceServant passenger = new PassengerServiceServant(repository);
        assertEquals(0, passenger.getScheduledArrivals("C").length);
        assertEquals(0, passenger.getScheduledArrivals("A").length);
    }

    @Test
    void unknownStationUsesExistingPassengerServiceErrorContract() {
        assertThrows(CityMoveException.class,
                () -> new PassengerServiceServant(repository(false)).getScheduledArrivals("UNKNOWN"));
    }

    private static NetworkRepository repository(boolean assigned) {
        NetworkRepository repository = new NetworkRepository(() -> NOW);
        repository.saveStation(new Station("A", "A", 0, 0));
        repository.saveStation(new Station("B", "B", 100, 0));
        repository.saveStation(new Station("C", "C", 200, 0));
        repository.saveLine(new Line("L1", "Line 1", "#000000", Arrays.asList("A", "B", "C")));
        repository.saveBus(new Bus("BUS-1", "TEST", "L1", 40, 0, 0, 30,
                BusState.EN_SERVICE, "B", NOW - 1));
        if (assigned) {
            repository.createScheduledTrip(trip("TRIP-1", "BUS-1", NOW));
        }
        return repository;
    }

    private static ScheduledTrip trip(String id, String busId, long departure) {
        ScheduledTrip trip = new ScheduledTrip(id, "L1", Instant.ofEpochMilli(departure), Arrays.asList(
                stop("A", departure), stop("B", departure + 10 * 60_000L), stop("C", departure + 20 * 60_000L)));
        return busId == null ? trip : trip.assignTo(new Bus(busId, "TEST", "L1", 40, 0, 0, 30,
                BusState.EN_SERVICE, "B", departure - 1));
    }

    private static ScheduledStop stop(String id, long time) {
        return new ScheduledStop(id, Instant.ofEpochMilli(time));
    }

    private static void startTrip(NetworkRepository repository, String tripId, String busId,
                                  String lineId, long departure) {
        BusTelemetry start = new BusTelemetry(busId, tripId, lineId, 0, 0, 30,
                BusState.EN_SERVICE, "B", departure);
        start.setMotionMode("SCHEDULED_TRIP");
        Optional<Bus> accepted = repository.applyTelemetry(start, TcpMessageType.TELEMETRY);
        assertTrue(accepted.isPresent(), "The exact scheduled trip should be accepted by the repository.");
    }
}

package com.citymove.server.corba;

import com.citymove.common.model.Bus;
import com.citymove.common.model.BusState;
import com.citymove.common.model.Line;
import com.citymove.common.model.ScheduledStop;
import com.citymove.common.model.ScheduledTrip;
import com.citymove.common.model.Station;
import com.citymove.corba.CityMoveException;
import com.citymove.corba.EtaDTO;
import com.citymove.server.repository.DataSeeder;
import com.citymove.server.repository.NetworkRepository;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PassengerEtaTest {

    @Test
    void shouldCalculateEtaUsingMapScaleAndRealBusSpeed() throws Exception {
        NetworkRepository repository = seededRepository();
        removeScheduledTripsFor(repository, "BUS-101");
        PassengerServiceServant service = new PassengerServiceServant(repository);

        // ST-1 -> ST-2: sqrt(220^2 + 100^2) = 241.66 map units = 2.4166 km.
        assertEquals(5, arrivalFor(service, "ST-2", "BUS-101").estimatedMinutes); // 35 km/h
        repository.saveBus(bus("BUS-101", 120, 520, 60, BusState.EN_SERVICE, "ST-2"));
        assertEquals(3, arrivalFor(service, "ST-2", "BUS-101").estimatedMinutes); // 60 km/h
    }

    @Test
    void shouldNotEstimateArrivalsForBusWaitingAtScheduledOrigin() throws Exception {
        NetworkRepository repository = futureScheduledBusRepository();
        PassengerServiceServant service = new PassengerServiceServant(repository);

        assertEquals(0, service.getEstimatedArrivals("A").length);
        assertEquals(0, service.getEstimatedArrivals("B").length);
    }

    @Test
    void shouldKeepFutureScheduledDepartureAvailableWithoutLiveEta() throws Exception {
        NetworkRepository repository = futureScheduledBusRepository();
        PassengerServiceServant service = new PassengerServiceServant(repository);

        com.citymove.corba.ScheduledArrivalDTO planned = service.getScheduledArrivals("A")[0];
        assertEquals("FUTURE-TRIP", planned.tripId);
        assertFalse(planned.etaAvailable);
        assertEquals(repository.currentTimeMillis() + 60_000L, planned.plannedArrivalAtEpochMillis);
    }

    @Test
    void shouldIncludeIntermediateRouteStationsInRemainingDistance() throws Exception {
        NetworkRepository repository = routeRepository(
                new Station("A", "A", 0, 0), new Station("B", "B", 300, 0),
                new Station("C", "C", 300, 400));
        repository.saveLine(new Line("L", "Ligne test", "#000000", Arrays.asList("A", "B", "C")));
        repository.saveBus(bus("BUS", "L", 150, 0, 30, BusState.EN_SERVICE, "B"));

        // 150 + 400 = 550 unités = 5,5 km; à 30 km/h : 11 minutes.
        assertEquals(11, arrivalFor(new PassengerServiceServant(repository), "C", "BUS").estimatedMinutes);
    }

    @Test
    void shouldReturnNoEtaForBrokenOfflineOrZeroSpeedBus() throws Exception {
        NetworkRepository repository = seededRepository();
        removeOtherBuses(repository, "BUS-101");
        PassengerServiceServant service = new PassengerServiceServant(repository);
        for (BusState state : Arrays.asList(BusState.EN_PANNE, BusState.HORS_LIGNE)) {
            repository.saveBus(bus("BUS-101", 120, 520, 35, state, "ST-2"));
            assertEquals(0, service.getEstimatedArrivals("ST-2").length);
        }
        repository.saveBus(bus("BUS-101", 120, 520, 0, BusState.EN_SERVICE, "ST-2"));
        assertEquals(0, service.getEstimatedArrivals("ST-2").length);
    }

    @Test
    void shouldReturnZeroWhenBusHasReachedDestination() throws Exception {
        NetworkRepository repository = seededRepository();
        removeOtherBuses(repository, "BUS-101");
        repository.saveBus(bus("BUS-101", 340, 420, 35, BusState.EN_SERVICE, "ST-2"));
        assertEquals(0, arrivalFor(new PassengerServiceServant(repository), "ST-2", "BUS-101").estimatedMinutes);
    }

    @Test
    void shouldIgnoreMissingOrInvalidTargetStation() throws Exception {
        NetworkRepository repository = seededRepository();
        removeOtherBuses(repository, "BUS-101");
        PassengerServiceServant service = new PassengerServiceServant(repository);
        repository.saveBus(bus("BUS-101", 120, 520, 35, BusState.EN_SERVICE, null));
        assertEquals(0, service.getEstimatedArrivals("ST-2").length);

        NetworkRepository invalidTargetRepository = new BusOverrideRepository(
                bus("BUS-101", 120, 520, 35, BusState.EN_SERVICE, "UNKNOWN"));
        DataSeeder.seed(invalidTargetRepository);
        removeOtherBuses(invalidTargetRepository, "BUS-101");
        // The override supplies malformed state only for this query; all route geometry remains seeded.
        assertEquals(0, new PassengerServiceServant(invalidTargetRepository).getEstimatedArrivals("ST-2").length);
    }

    @Test
    void shouldRaiseCorbaExceptionWhenDestinationDoesNotExist() {
        PassengerServiceServant service = new PassengerServiceServant(seededRepository());
        assertThrows(CityMoveException.class, () -> service.getEstimatedArrivals("UNKNOWN"));
    }

    private static EtaDTO arrivalFor(PassengerServiceServant service, String stationId, String busId)
            throws CityMoveException {
        for (EtaDTO eta : service.getEstimatedArrivals(stationId)) {
            if (busId.equals(eta.busId)) return eta;
        }
        throw new AssertionError("Aucune ETA pour " + busId);
    }

    private static NetworkRepository seededRepository() {
        NetworkRepository repository = new NetworkRepository();
        DataSeeder.seed(repository);
        return repository;
    }

    private static NetworkRepository routeRepository(Station... stations) {
        NetworkRepository repository = new NetworkRepository();
        for (Station station : stations) repository.saveStation(station);
        return repository;
    }

    private static NetworkRepository futureScheduledBusRepository() {
        long now = 1_800_000_000_000L;
        NetworkRepository repository = new NetworkRepository(() -> now);
        Station origin = new Station("A", "A", 0, 0);
        Station middle = new Station("B", "B", 300, 0);
        Station destination = new Station("C", "C", 300, 400);
        repository.saveStation(origin);
        repository.saveStation(middle);
        repository.saveStation(destination);
        repository.saveLine(new Line("L", "Ligne test", "#000000", Arrays.asList("A", "B", "C")));
        Bus bus = bus("BUS", "L", 0, 0, 30, BusState.EN_SERVICE, "B");
        repository.saveBus(bus);
        Instant departure = Instant.ofEpochMilli(now + 60_000L);
        ScheduledTrip trip = new ScheduledTrip("FUTURE-TRIP", "L", departure, Arrays.asList(
                new ScheduledStop("A", departure),
                new ScheduledStop("B", departure.plusSeconds(60L)),
                new ScheduledStop("C", departure.plusSeconds(120L))));
        repository.createScheduledTrip(trip.assignTo(bus));
        return repository;
    }

    private static Bus bus(String id, double x, double y, double speed, BusState state, String target) {
        return bus(id, "L1", x, y, speed, state, target);
    }

    private static Bus bus(String id, String lineId, double x, double y, double speed, BusState state, String target) {
        return new Bus(id, "TEST", lineId, 40, x, y, speed, state, target, System.currentTimeMillis());
    }

    private static void removeOtherBuses(NetworkRepository repository, String keepId) {
        for (Bus existing : repository.findAllBuses()) {
            if (!keepId.equals(existing.getId())) repository.removeBus(existing.getId());
        }
    }

    private static void removeScheduledTripsFor(NetworkRepository repository, String busId) {
        for (ScheduledTrip trip : repository.findAllScheduledTrips()) {
            if (busId.equals(trip.getBusId())) repository.removeScheduledTrip(trip.getTripId());
        }
    }

    private static final class BusOverrideRepository extends NetworkRepository {
        private final Bus override;
        private BusOverrideRepository(Bus override) { this.override = override; }
        @Override public List<Bus> findBusesByLine(String lineId) {
            if ("L1".equals(lineId)) return Collections.singletonList(override);
            return super.findBusesByLine(lineId);
        }
    }
}

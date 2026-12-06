package com.citymove.server.corba;

import com.citymove.common.model.Alert;
import com.citymove.common.model.AlertSeverity;
import com.citymove.common.model.Incident;
import com.citymove.common.model.IncidentType;
import com.citymove.corba.BusStatus;
import com.citymove.corba.CityMoveException;
import com.citymove.corba.ScheduledStopDTO;
import com.citymove.corba.ScheduledTripDTO;
import com.citymove.server.repository.DataSeeder;
import com.citymove.server.repository.NetworkRepository;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CorbaServantsTest {

    @Test
    void shouldManageScheduledTripsAndPreserveExistingAdminOperations() throws Exception {
        NetworkRepository repository = seededRepository();
        AdminServiceServant admin = new AdminServiceServant(repository);
        long departure = 1_797_000_000_000L;
        ScheduledStopDTO[] stops = l1Stops(departure);
        ScheduledTripDTO created = admin.createScheduledTrip(new ScheduledTripDTO(
                "TRIP-CORBA", "L1", "BUS-101", departure, stops));
        assertEquals("TRIP-CORBA", created.tripId);
        assertEquals(departure, created.departureAtEpochMillis);
        assertEquals(1, admin.listScheduledTrips().length);

        CityMoveException tooFewStations = assertThrows(CityMoveException.class, () -> admin.createScheduledTrip(
                new ScheduledTripDTO("TRIP-ONE-STOP", "L1", "BUS-101", departure,
                        new ScheduledStopDTO[]{new ScheduledStopDTO("ST-1", departure)})));
        assertTrue(tooFewStations.reason.contains("deux stations distinctes"));
        assertEquals(1, admin.listScheduledTrips().length,
                "A rejected trip must not change the repository.");

        ScheduledTripDTO changed = admin.updateScheduledTrip(new ScheduledTripDTO(
                "TRIP-CORBA", "L1", "BUS-101", departure + 60_000L, l1Stops(departure + 60_000L)));
        assertEquals("TRIP-CORBA", changed.tripId, "L'identité n'est pas remplacée pendant une modification.");
        assertEquals(departure + 60_000L, changed.departureAtEpochMillis);

        CityMoveException overlap = assertThrows(CityMoveException.class, () -> admin.createScheduledTrip(
                new ScheduledTripDTO("TRIP-OVERLAP", "L1", "BUS-101", departure + 600_000L, l1Stops(departure + 600_000L))));
        assertTrue(overlap.reason.contains("déjà affecté"));
        CityMoveException lineChange = assertThrows(CityMoveException.class,
                () -> admin.assignBusToLine("BUS-101", "L2"));
        assertTrue(lineChange.reason.contains("course"));
        CityMoveException removeBus = assertThrows(CityMoveException.class,
                () -> admin.removeBus("BUS-101"));
        assertTrue(removeBus.reason.contains("course planifiée"));

        assertEquals(6, admin.listAllBuses().length);
        assertEquals(3, admin.listAllLines().length);
        admin.removeScheduledTrip("TRIP-CORBA");
        assertEquals(0, admin.listScheduledTrips().length);
        admin.removeBus("BUS-101");
        assertEquals(5, admin.listAllBuses().length);
    }

    @Test
    void shouldManageAndQueryNetworkThroughServants() throws Exception {
        NetworkRepository repository = seededRepository();
        AdminServiceServant admin = new AdminServiceServant(repository);
        ControlServiceServant control = new ControlServiceServant(repository);
        PassengerServiceServant passenger = new PassengerServiceServant(repository);

        assertEquals(6, admin.listAllBuses().length);
        assertEquals(3, admin.listAllLines().length);
        assertEquals(12, admin.listAllStations().length);
        assertEquals(5, passenger.getStationsForLine("L1").length);
        assertEquals(2, passenger.getBusesForLine("L1").length);
        assertTrue(passenger.getEstimatedArrivals("ST-2").length > 0);

        admin.addStation("ST-NEW", "Nouvelle", 2.0, 3.0);
        admin.updateStation("ST-NEW", "Station modifiée", 4.0, 5.0);
        assertEquals("Station modifiée", repository.findStationById("ST-NEW").get().getName());
        admin.addLine("L-NEW", "Nouvelle ligne", "#ABCDEF", new String[]{"ST-NEW"});
        admin.updateLine("L-NEW", "Ligne modifiée", "#112233", new String[]{"ST-NEW"});
        admin.addBus("BUS-NEW", "123-TN-NEW", "L-NEW");
        admin.updateBus("BUS-NEW", "123-TN-UPDATED", "L-NEW");
        assertEquals("123-TN-UPDATED", repository.findBusById("BUS-NEW").get().getPlateNumber());
        assertEquals(1, passenger.getBusesForLine("L-NEW").length);
        admin.assignBusToLine("BUS-NEW", "L1");
        assertEquals(3, passenger.getBusesForLine("L1").length);

        control.updateBusStatus("BUS-NEW", BusStatus.EN_PANNE);
        assertEquals(BusStatus.EN_PANNE, statusFor(control, "BUS-NEW"));
        repository.saveAlert(new Alert("A-1", "BUS-NEW", IncidentType.PANNE,
                AlertSeverity.CRITICAL, "Panne", 10L, false));
        repository.saveIncident(new Incident("I-1", "BUS-NEW", "L1", IncidentType.PANNE,
                "Panne", 11L, false, 0L));
        assertEquals(1, control.getRecentAlerts().length);
        assertEquals("I-1", control.getRecentIncidents()[0].id);
        control.resolveIncident("I-1");
        assertTrue(control.getRecentIncidents()[0].resolved);
        assertTrue(repository.findAllIncidents().get(0).getResolvedAt() > 0L);
        control.acknowledgeAlert("A-1");
        assertTrue(control.getRecentAlerts()[0].acknowledged);

        assertThrows(CityMoveException.class, () -> passenger.getBusesForLine("MISSING"));
        assertThrows(CityMoveException.class, () -> admin.removeStation("ST-NEW"));
        assertThrows(CityMoveException.class, () -> admin.removeLine("L1"));
        admin.removeBus("BUS-NEW");
        admin.removeLine("L-NEW");
        admin.removeStation("ST-NEW");
        assertFalse(repository.findLineById("L-NEW").isPresent());
    }

    private static NetworkRepository seededRepository() {
        NetworkRepository repository = new NetworkRepository();
        DataSeeder.seed(repository);
        return repository;
    }

    private static ScheduledStopDTO[] l1Stops(long departure) {
        return new ScheduledStopDTO[]{
                new ScheduledStopDTO("ST-1", departure),
                new ScheduledStopDTO("ST-2", departure + 300_000L),
                new ScheduledStopDTO("ST-8", departure + 600_000L),
                new ScheduledStopDTO("ST-3", departure + 900_000L),
                new ScheduledStopDTO("ST-4", departure + 1_200_000L)
        };
    }

    private static BusStatus statusFor(ControlServiceServant control, String busId) {
        for (com.citymove.corba.BusDTO bus : control.getFleetSnapshot()) {
            if (busId.equals(bus.id)) {
                return bus.status;
            }
        }
        return null;
    }
}

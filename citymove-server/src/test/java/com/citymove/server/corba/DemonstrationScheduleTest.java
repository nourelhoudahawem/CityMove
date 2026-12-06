package com.citymove.server.corba;

import com.citymove.corba.ScheduledArrivalDTO;
import com.citymove.corba.ScheduledTripDTO;
import com.citymove.server.repository.DataSeeder;
import com.citymove.server.repository.NetworkRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DemonstrationScheduleTest {
    @Test
    void seededTripsAreSharedByAdministrationAndPassengerServices() throws Exception {
        NetworkRepository repository = new NetworkRepository();
        DataSeeder.seedIfEmpty(repository);
        AdminServiceServant admin = new AdminServiceServant(repository);
        PassengerServiceServant passenger = new PassengerServiceServant(repository);

        ScheduledTripDTO[] trips = admin.listScheduledTrips();
        assertEquals(6, trips.length);
        Set<String> buses = new HashSet<String>();
        Set<String> lines = new HashSet<String>();
        long earliestDeparture = Long.MAX_VALUE;
        for (ScheduledTripDTO trip : trips) {
            assertTrue(trip.tripId.startsWith("DEMO-"));
            assertTrue(trip.departureAtEpochMillis > Instant.now().toEpochMilli());
            assertTrue(trip.stops.length >= 2);
            assertTrue(buses.add(trip.busId), "Each seeded bus must receive exactly one demonstration trip.");
            lines.add(trip.lineId);
            earliestDeparture = Math.min(earliestDeparture, trip.departureAtEpochMillis);

            ScheduledArrivalDTO[] atOrigin = passenger.getScheduledArrivals(trip.stops[0].stationId);
            boolean visible = false;
            for (ScheduledArrivalDTO arrival : atOrigin) {
                if (trip.tripId.equals(arrival.tripId) && trip.busId.equals(arrival.busId)
                        && trip.lineId.equals(arrival.lineId)) visible = true;
            }
            assertTrue(visible, "Passenger must receive the exact seeded run at its origin station.");
            for (com.citymove.corba.ScheduledStopDTO stop : trip.stops) {
                boolean stopVisible = false;
                for (ScheduledArrivalDTO arrival : passenger.getScheduledArrivals(stop.stationId)) {
                    if (trip.tripId.equals(arrival.tripId) && trip.busId.equals(arrival.busId)
                            && trip.lineId.equals(arrival.lineId)
                            && stop.stationId.equals(arrival.stationId)
                            && stop.plannedArrivalAtEpochMillis == arrival.plannedArrivalAtEpochMillis) {
                        stopVisible = true;
                        break;
                    }
                }
                assertTrue(stopVisible, "Passenger must receive every planned stop for " + trip.tripId
                        + " at " + stop.stationId + ".");
            }
        }
        assertEquals(6, buses.size());
        assertEquals(3, lines.size());
        assertEquals(LocalTime.of(6, 0), Instant.ofEpochMilli(earliestDeparture)
                .atZone(ZoneId.of("Africa/Tunis")).toLocalTime());
    }
}

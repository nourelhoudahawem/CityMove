package com.citymove.server;

import com.citymove.common.model.ScheduledTrip;
import com.citymove.server.repository.DataSeeder;
import com.citymove.server.repository.NetworkRepository;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class F5FTestDataSeederTest {
    @Test
    void createsSixSeparateSoonDepartingTestTripsWithoutChangingProductionSeeder() {
        NetworkRepository isolated = new NetworkRepository();
        DataSeeder.seed(isolated);
        long before = System.currentTimeMillis();

        F5FTestDataSeeder.seed(isolated);

        assertEquals(6, isolated.findAllBuses().size());
        assertEquals(6, isolated.findAllScheduledTrips().size());
        for (ScheduledTrip trip : isolated.findAllScheduledTrips()) {
            assertTrue(trip.getTripId().startsWith("F5F-TEST-"));
            assertTrue(trip.getDepartureAt().toEpochMilli() >= before + 59_000L);
        }

        NetworkRepository normal = new NetworkRepository();
        DataSeeder.seedIfEmpty(normal);
        assertEquals(6, normal.findAllScheduledTrips().size());
        for (ScheduledTrip trip : normal.findAllScheduledTrips()) {
            assertTrue(trip.getTripId().startsWith("DEMO-"));
        }
    }
}

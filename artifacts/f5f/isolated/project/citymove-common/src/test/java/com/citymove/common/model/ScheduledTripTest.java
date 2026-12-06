package com.citymove.common.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScheduledTripTest {
    private static final Instant DEPARTURE = Instant.parse("2030-06-15T10:00:00Z");

    private ScheduledTrip trip(String lineId, String... stationIds) {
        List<ScheduledStop> stops = new ArrayList<ScheduledStop>();
        for (int i = 0; i < stationIds.length; i++) {
            stops.add(new ScheduledStop(stationIds[i], DEPARTURE.plusSeconds(i * 360L)));
        }
        return new ScheduledTrip("TRIP-1", lineId, DEPARTURE, stops);
    }

    @Test void storesOrderedDatedPassagesAndProtectsItsStopList() {
        List<ScheduledStop> input = new ArrayList<ScheduledStop>(Arrays.asList(
                new ScheduledStop("ST-1", DEPARTURE),
                new ScheduledStop("ST-2", DEPARTURE.plusSeconds(360))));
        ScheduledTrip trip = new ScheduledTrip("TRIP-1", "L1", DEPARTURE, input);
        input.clear();

        assertEquals(2, trip.getStops().size());
        assertEquals("ST-2", trip.getStops().get(1).getStationId());
        assertEquals(DEPARTURE.plusSeconds(360), trip.getStopAtStation("ST-2").get().getPlannedArrivalAt());
        assertFalse(trip.getStopAtStation("ST-9").isPresent());
        assertThrows(UnsupportedOperationException.class, () -> trip.getStops().clear());
    }

    @Test void requiresValidIdentityAndAChronologicalRoute() {
        assertThrows(IllegalArgumentException.class, () -> new ScheduledTrip(" ", "L1", DEPARTURE,
                Collections.singletonList(new ScheduledStop("ST-1", DEPARTURE))));
        assertThrows(IllegalArgumentException.class, () -> new ScheduledTrip("TRIP-1", "L1", DEPARTURE,
                Collections.<ScheduledStop>emptyList()));
        assertThrows(IllegalArgumentException.class, () -> new ScheduledTrip("TRIP-1", "L1", DEPARTURE,
                Collections.singletonList(new ScheduledStop("ST-1", DEPARTURE))));
        assertThrows(IllegalArgumentException.class, () -> new ScheduledStop("ST-1", null));
        assertThrows(IllegalArgumentException.class, () -> new ScheduledTrip("TRIP-1", "L1", DEPARTURE,
                Arrays.asList(new ScheduledStop("ST-1", DEPARTURE.plusSeconds(1)))));
        assertThrows(IllegalArgumentException.class, () -> new ScheduledTrip("TRIP-1", "L1", DEPARTURE,
                Arrays.asList(new ScheduledStop("ST-1", DEPARTURE),
                        new ScheduledStop("ST-2", DEPARTURE.minusSeconds(1)))));
        assertThrows(IllegalArgumentException.class, () -> trip("L1", "ST-1", "ST-1"));
        assertThrows(IllegalArgumentException.class, () -> new ScheduledTrip("TRIP-1", "L1", DEPARTURE,
                Arrays.asList(new ScheduledStop("ST-1", DEPARTURE),
                        new ScheduledStop("ST-2", DEPARTURE))));
    }

    @Test void validatesLineIdentityAndExactStationOrder() {
        Line line = new Line("L1", "Line 1", "#123456", Arrays.asList("ST-1", "ST-2", "ST-3"));
        trip("L1", "ST-1", "ST-2", "ST-3").validateAgainst(line);
        assertThrows(IllegalArgumentException.class,
                () -> trip("L2", "ST-1", "ST-2", "ST-3").validateAgainst(line));
        assertThrows(IllegalArgumentException.class,
                () -> trip("L1", "ST-1", "ST-3", "ST-2").validateAgainst(line));
        assertThrows(IllegalArgumentException.class,
                () -> trip("L1", "ST-1", "ST-2").validateAgainst(line));
        assertThrows(IllegalArgumentException.class,
                () -> trip("L1", "ST-1", "ST-2", "ST-3").validateAgainst(null));
    }

    @Test void assignsOnlyToABusOnTheSameLineAndKeepsInstancesImmutable() {
        ScheduledTrip unassigned = trip("L1", "ST-1", "ST-2");
        Bus bus = new Bus("BUS-101", "PLATE", "L1", 40, 0, 0, 30,
                BusState.EN_SERVICE, "ST-2", 1L);
        ScheduledTrip assigned = unassigned.assignTo(bus);

        assertFalse(unassigned.isAssigned());
        assertTrue(assigned.isAssigned());
        assertEquals("BUS-101", assigned.getBusId());
        assertSame(assigned, assigned.assignTo(bus));
        assertNotSame(assigned, assigned.unassign());
        assertFalse(assigned.unassign().isAssigned());
        assertTrue(assigned.isAssigned());

        Bus otherLine = new Bus("BUS-201", "PLATE", "L2", 40, 0, 0, 30,
                BusState.EN_SERVICE, "ST-2", 1L);
        assertThrows(IllegalArgumentException.class, () -> unassigned.assignTo(otherLine));
        Bus otherBus = new Bus("BUS-102", "PLATE2", "L1", 40, 0, 0, 30,
                BusState.EN_SERVICE, "ST-2", 1L);
        assertThrows(IllegalArgumentException.class, () -> assigned.assignTo(otherBus));
    }
}

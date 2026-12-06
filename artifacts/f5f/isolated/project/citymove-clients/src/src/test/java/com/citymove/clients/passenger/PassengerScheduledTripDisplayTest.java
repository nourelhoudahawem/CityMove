package com.citymove.clients.passenger;

import com.citymove.corba.BusStatus;
import com.citymove.corba.LineDTO;
import com.citymove.corba.ScheduledArrivalDTO;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PassengerScheduledTripDisplayTest {
    private static final LineDTO L2 = new LineDTO("L2", "Ligne 2", "#43A047",
            new String[]{"ST-5", "ST-10", "ST-2", "ST-6", "ST-7"});

    @Test
    void rejectsThePartialL2RoutePreviouslyRenderedAsPortToPlaceRepublique() {
        assertFalse(PassengerScheduledTripDisplay.hasContiguousRemainingStops(Arrays.asList(
                arrival("ST-5"), arrival("ST-2")), L2));
    }

    @Test
    void acceptsCompleteRouteAndContiguousRemainingSuffixForAnActiveTrip() {
        assertTrue(PassengerScheduledTripDisplay.hasContiguousRemainingStops(Arrays.asList(
                arrival("ST-5"), arrival("ST-10"), arrival("ST-2"), arrival("ST-6"), arrival("ST-7")), L2));
        assertTrue(PassengerScheduledTripDisplay.hasContiguousRemainingStops(Arrays.asList(
                arrival("ST-2"), arrival("ST-6"), arrival("ST-7")), L2));
    }

    @Test
    void rejectsMissingIntermediateOrTerminalStops() {
        assertFalse(PassengerScheduledTripDisplay.hasContiguousRemainingStops(Arrays.asList(
                arrival("ST-5"), arrival("ST-2"), arrival("ST-6"), arrival("ST-7")), L2));
        assertFalse(PassengerScheduledTripDisplay.hasContiguousRemainingStops(Collections.singletonList(
                arrival("ST-5")), L2));
    }

    private static ScheduledArrivalDTO arrival(String stationId) {
        return new ScheduledArrivalDTO("TRIP-L2", "BUS-103", "L2", stationId,
                2_000_000_000_000L, false, 0, 0L, true, BusStatus.EN_SERVICE);
    }
}

package com.citymove.clients.passenger;

import com.citymove.corba.BusStatus;
import com.citymove.corba.ScheduledArrivalDTO;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PassengerScheduledArrivalDisplayTest {
    private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");
    private static final long NOW = LocalDateTime.of(2026, 1, 15, 10, 30)
            .atZone(TUNIS).toInstant().toEpochMilli();

    @Test
    void displaysPlannedTimeEtaEstimatedTimeAndPositiveDelayInTunisTime() {
        TimeZone original = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Honolulu"));
        PassengerScheduledArrivalDisplay.Row row;
        try {
            row = PassengerScheduledArrivalDisplay.create(arrival(15, 20, BusStatus.EN_RETARD), "L1", "S2", NOW);
        } finally {
            TimeZone.setDefault(original);
        }
        assertEquals("BUS-1", row.busId);
        assertEquals("10:45", row.plannedArrival);
        assertEquals("15 min", row.plannedRemaining);
        assertEquals("20 min", row.eta);
        assertEquals("10:50", row.estimatedArrival);
        assertEquals("Delayed", row.status);
        assertEquals("+5 min", row.delay);
    }

    @Test
    void calculatesEarlyAndOnTimeArrivals() {
        assertEquals("-3 min", PassengerScheduledArrivalDisplay.create(
                arrival(15, 12, BusStatus.EN_SERVICE), "L1", "S2", NOW).delay);
        assertEquals("0 min", PassengerScheduledArrivalDisplay.create(
                arrival(15, 15, BusStatus.EN_SERVICE), "L1", "S2", NOW).delay);
    }

    @Test
    void unavailableEtaOrUnusableStatusNeverProducesDelay() {
        ScheduledArrivalDTO missing = arrival(15, 20, BusStatus.EN_SERVICE);
        missing.etaAvailable = false;
        PassengerScheduledArrivalDisplay.Row row = PassengerScheduledArrivalDisplay.create(missing, "L1", "S2", NOW);
        assertEquals("ETA unavailable", row.eta);
        assertEquals("Delay unavailable", row.delay);

        assertEquals("Delay unavailable", PassengerScheduledArrivalDisplay.create(
                arrival(15, 20, BusStatus.EN_PANNE), "L1", "S2", NOW).delay);
    }

    @Test
    void refusesArrivalForAnotherLineOrStation() {
        ScheduledArrivalDTO value = arrival(15, 20, BusStatus.EN_SERVICE);
        assertFalse(PassengerScheduledArrivalDisplay.matches(value, "L2", "S2"));
        assertFalse(PassengerScheduledArrivalDisplay.matches(value, "L1", "S3"));
        assertTrue(PassengerScheduledArrivalDisplay.matches(value, "L1", "S2"));
    }

    @Test
    void unassignedOrInconsistentEtaCannotProduceDelay() {
        ScheduledArrivalDTO noBus = arrival(15, 20, BusStatus.EN_SERVICE);
        noBus.busId = "";
        assertEquals("ETA unavailable", PassengerScheduledArrivalDisplay.create(noBus, "L1", "S2", NOW).eta);

        ScheduledArrivalDTO invalid = arrival(15, -1, BusStatus.EN_SERVICE);
        assertEquals("Delay unavailable", PassengerScheduledArrivalDisplay.create(invalid, "L1", "S2", NOW).delay);
    }

    private static ScheduledArrivalDTO arrival(int plannedMinutes, int etaMinutes, BusStatus status) {
        long planned = NOW + plannedMinutes * 60_000L;
        long estimated = NOW + Math.max(etaMinutes, 0) * 60_000L;
        return new ScheduledArrivalDTO("TRIP-1", "BUS-1", "L1", "S2", planned,
                true, etaMinutes, estimated, true, status);
    }
}

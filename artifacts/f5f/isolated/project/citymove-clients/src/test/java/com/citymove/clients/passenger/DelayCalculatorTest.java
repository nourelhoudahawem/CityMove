package com.citymove.clients.passenger;

import com.citymove.corba.BusStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DelayCalculatorTest {
    private static final long NOW = 10L * 60L * 60L * 1000L;
    private static final String TRIP = "L1-2030-06-15-10:00";

    private DelayCalculator.PlannedArrival planned(String trip, String bus, String line, String station, int minute) {
        return new DelayCalculator.PlannedArrival(trip, bus, line, station, NOW + minute * 60_000L);
    }

    private DelayCalculator.Result calculate(DelayCalculator.PlannedArrival planned, BusStatus status,
                                             Integer eta, String trip, String bus, String line, String station) {
        return DelayCalculator.calculate(planned, bus, line, station, trip, status, 30.0, eta, NOW);
    }

    @Test void onTimeAndFiveMinuteDelayUseEtaAsRemainingTime() {
        DelayCalculator.PlannedArrival run = planned(TRIP, "BUS-101", "L1", "ST-2", 15);
        assertEquals(0L, calculate(run, BusStatus.EN_SERVICE, 15, TRIP, "BUS-101", "L1", "ST-2").signedMinutes);
        assertEquals(5L, calculate(run, BusStatus.EN_RETARD, 20, TRIP, "BUS-101", "L1", "ST-2").signedMinutes);
    }

    @Test void earlyArrivalIsRepresentedAsNegativeDelay() {
        DelayCalculator.Result result = calculate(planned(TRIP, "BUS-101", "L1", "ST-2", 15),
                BusStatus.EN_SERVICE, 12, TRIP, "BUS-101", "L1", "ST-2");
        assertTrue(result.available);
        assertEquals(-3L, result.signedMinutes);
        assertEquals("-3 min", result.display());
    }

    @Test void missingOrMismatchedTripCannotBeComparedToAnotherDeparture() {
        DelayCalculator.PlannedArrival run = planned(TRIP, "BUS-101", "L1", "ST-2", 15);
        assertFalse(calculate(null, BusStatus.EN_SERVICE, 15, TRIP, "BUS-101", "L1", "ST-2").available);
        assertFalse(calculate(run, BusStatus.EN_SERVICE, 15, null, "BUS-101", "L1", "ST-2").available);
        assertFalse(calculate(run, BusStatus.EN_SERVICE, 15, "different-run", "BUS-101", "L1", "ST-2").available);
        assertFalse(calculate(run, BusStatus.EN_SERVICE, 15, TRIP, "BUS-102", "L1", "ST-2").available);
    }

    @Test void mismatchedLinesAndStationsAreRejected() {
        DelayCalculator.PlannedArrival l1 = planned(TRIP, "BUS-101", "L1", "ST-2", 15);
        assertFalse(calculate(l1, BusStatus.EN_SERVICE, 15, TRIP, "BUS-101", "L2", "ST-2").available);
        assertFalse(calculate(l1, BusStatus.EN_SERVICE, 15, TRIP, "BUS-101", "L1", "ST-6").available);
        DelayCalculator.PlannedArrival l2 = planned("L2-10:00", "BUS-103", "L2", "ST-6", 15);
        assertEquals(5L, calculate(l2, BusStatus.EN_SERVICE, 20, "L2-10:00", "BUS-103", "L2", "ST-6").signedMinutes);
    }

    @Test void breakdownOfflineAndMissingEtaAreUnavailable() {
        DelayCalculator.PlannedArrival run = planned(TRIP, "BUS-101", "L1", "ST-2", 15);
        assertFalse(calculate(run, BusStatus.EN_PANNE, 20, TRIP, "BUS-101", "L1", "ST-2").available);
        assertFalse(calculate(run, BusStatus.HORS_LIGNE, 20, TRIP, "BUS-101", "L1", "ST-2").available);
        assertFalse(calculate(run, BusStatus.EN_SERVICE, null, TRIP, "BUS-101", "L1", "ST-2").available);
        assertFalse(calculate(run, BusStatus.EN_SERVICE, -1, TRIP, "BUS-101", "L1", "ST-2").available);
        assertFalse(DelayCalculator.calculate(run,"BUS-101","L1","ST-2",TRIP,BusStatus.EN_SERVICE,0.0,20,NOW).available);
        assertFalse(DelayCalculator.calculate(run,"BUS-101","L1","ST-2",TRIP,BusStatus.EN_SERVICE,Double.NaN,20,NOW).available);
    }

    @Test void refreshedEtaProducesARefreshedDelay() {
        DelayCalculator.PlannedArrival run = planned(TRIP, "BUS-101", "L1", "ST-2", 15);
        assertEquals(5L, calculate(run, BusStatus.EN_SERVICE, 20, TRIP, "BUS-101", "L1", "ST-2").signedMinutes);
        assertEquals(2L, calculate(run, BusStatus.EN_SERVICE, 17, TRIP, "BUS-101", "L1", "ST-2").signedMinutes);
    }

    @Test void validatedServerEtaCanBeComparedWithoutDuplicatingSpeedValidation() {
        DelayCalculator.PlannedArrival run = planned(TRIP, "BUS-101", "L1", "ST-2", 15);
        assertEquals(5L, DelayCalculator.calculate(run, "BUS-101", "L1", "ST-2", TRIP,
                BusStatus.EN_SERVICE, 20, NOW).signedMinutes);
        assertFalse(DelayCalculator.calculate(run, "BUS-101", "L1", "ST-2", "OTHER",
                BusStatus.EN_SERVICE, 20, NOW).available);
    }
}

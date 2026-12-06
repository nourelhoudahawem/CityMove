package com.citymove.clients.passenger;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PassengerScheduleCompatibilityTest {
    @Test
    void onlyMissingCorbaOperationSelectsDemonstrationFallback() {
        assertTrue(PassengerScheduleCompatibility.shouldUseDemoSchedule(new org.omg.CORBA.BAD_OPERATION()));
        assertFalse(PassengerScheduleCompatibility.shouldUseDemoSchedule(new org.omg.CORBA.COMM_FAILURE()));
        assertFalse(PassengerScheduleCompatibility.shouldUseDemoSchedule(new java.net.SocketTimeoutException()));
    }

    @Test
    void oldServerMissingOperationSelectsDemoFallbackWithoutScheduleRows() throws Exception {
        PassengerScheduleCompatibility.Result result = PassengerScheduleCompatibility.request(() -> {
            throw new org.omg.CORBA.BAD_OPERATION();
        });
        assertFalse(result.supported);
        assertTrue(result.arrivals.isEmpty());
    }

    @Test
    void networkFailurePropagatesInsteadOfSelectingSimulatedSchedule() {
        assertThrows(org.omg.CORBA.COMM_FAILURE.class, () -> PassengerScheduleCompatibility.request(() -> {
            throw new org.omg.CORBA.COMM_FAILURE();
        }));
        assertThrows(java.net.SocketTimeoutException.class, () -> PassengerScheduleCompatibility.request(() -> {
            throw new java.net.SocketTimeoutException("timeout");
        }));
    }
}

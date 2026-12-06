package com.citymove.clients.passenger;

import com.citymove.corba.ScheduledArrivalDTO;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;

/** Identifies the one CORBA error that means an older server lacks the additive schedule operation. */
final class PassengerScheduleCompatibility {
    private PassengerScheduleCompatibility() { }

    static boolean shouldUseDemoSchedule(Throwable failure) {
        return failure instanceof org.omg.CORBA.BAD_OPERATION;
    }

    static Result request(Callable<ScheduledArrivalDTO[]> operation) throws Exception {
        try {
            ScheduledArrivalDTO[] values = operation.call();
            List<ScheduledArrivalDTO> arrivals = new ArrayList<ScheduledArrivalDTO>();
            if (values != null) for (ScheduledArrivalDTO value : values) if (value != null) arrivals.add(value);
            return new Result(true, arrivals);
        } catch (Exception failure) {
            if (shouldUseDemoSchedule(failure)) return new Result(false, Collections.<ScheduledArrivalDTO>emptyList());
            throw failure;
        }
    }

    static final class Result {
        final boolean supported;
        final List<ScheduledArrivalDTO> arrivals;
        private Result(boolean supported, List<ScheduledArrivalDTO> arrivals) {
            this.supported = supported;
            this.arrivals = arrivals;
        }
    }
}

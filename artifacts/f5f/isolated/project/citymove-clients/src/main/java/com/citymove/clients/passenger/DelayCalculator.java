package com.citymove.clients.passenger;

import com.citymove.corba.BusStatus;

/** Calculates a signed delay only when live data identifies the exact planned run. */
final class DelayCalculator {
    private static final long MILLIS_PER_MINUTE = 60_000L;

    private DelayCalculator() { }

    static Result calculate(PlannedArrival planned, String busId, String lineId, String stationId,
                            String liveTripId, BusStatus status, double speedKmh, Integer etaMinutes, long nowMillis) {
        if (planned == null || empty(liveTripId) || empty(busId) || empty(lineId) || empty(stationId)
                || !planned.busId.equals(busId) || !planned.lineId.equals(lineId)
                || !planned.stationId.equals(stationId) || !planned.tripId.equals(liveTripId)
                || status == null || (status.value() != BusStatus._EN_SERVICE
                && status.value() != BusStatus._EN_RETARD) || !Double.isFinite(speedKmh) || speedKmh <= 0.0
                || etaMinutes == null || etaMinutes < 0) {
            return Result.unavailable();
        }
        long estimatedArrivalMillis = nowMillis + etaMinutes.longValue() * MILLIS_PER_MINUTE;
        long signedMinutes = Math.round((estimatedArrivalMillis - planned.plannedArrivalMillis)
                / (double) MILLIS_PER_MINUTE);
        return Result.available(signedMinutes);
    }

    /** Calculates from a server ETA that was already validated against live speed and GPS data. */
    static Result calculate(PlannedArrival planned, String busId, String lineId, String stationId,
                            String liveTripId, BusStatus status, Integer etaMinutes, long nowMillis) {
        if (planned == null || empty(liveTripId) || empty(busId) || empty(lineId) || empty(stationId)
                || !planned.tripId.equals(liveTripId) || !planned.busId.equals(busId)
                || !planned.lineId.equals(lineId) || !planned.stationId.equals(stationId)
                || status == null || (status.value() != BusStatus._EN_SERVICE
                && status.value() != BusStatus._EN_RETARD) || etaMinutes == null || etaMinutes < 0) {
            return Result.unavailable();
        }
        long estimatedArrivalMillis = nowMillis + etaMinutes.longValue() * MILLIS_PER_MINUTE;
        long signedMinutes = Math.round((estimatedArrivalMillis - planned.plannedArrivalMillis)
                / (double) MILLIS_PER_MINUTE);
        return Result.available(signedMinutes);
    }

    private static boolean empty(String value) { return value == null || value.trim().isEmpty(); }

    static final class PlannedArrival {
        final String tripId;
        final String busId;
        final String lineId;
        final String stationId;
        final long plannedArrivalMillis;

        PlannedArrival(String tripId, String busId, String lineId, String stationId, long plannedArrivalMillis) {
            this.tripId = tripId; this.busId = busId; this.lineId = lineId;
            this.stationId = stationId; this.plannedArrivalMillis = plannedArrivalMillis;
        }
    }

    static final class Result {
        final boolean available;
        final long signedMinutes;
        private Result(boolean available, long signedMinutes) { this.available = available; this.signedMinutes = signedMinutes; }
        static Result unavailable() { return new Result(false, 0L); }
        static Result available(long signedMinutes) { return new Result(true, signedMinutes); }
        String display() { return available ? (signedMinutes > 0 ? "+" : "") + signedMinutes + " min" : "Delay unavailable"; }
    }
}

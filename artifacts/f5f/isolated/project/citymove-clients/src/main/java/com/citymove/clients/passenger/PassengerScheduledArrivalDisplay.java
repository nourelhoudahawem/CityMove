package com.citymove.clients.passenger;

import com.citymove.corba.BusStatus;
import com.citymove.corba.ScheduledArrivalDTO;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Passenger-facing formatting for one server-sourced scheduled arrival. */
final class PassengerScheduledArrivalDisplay {
    private static final ZoneId DISPLAY_ZONE = ZoneId.of("Africa/Tunis");
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm").withZone(DISPLAY_ZONE);
    private static final long MILLIS_PER_MINUTE = 60_000L;

    private PassengerScheduledArrivalDisplay() { }

    static boolean matches(ScheduledArrivalDTO arrival, String lineId, String stationId) {
        return arrival != null && same(arrival.lineId, lineId) && same(arrival.stationId, stationId);
    }

    static Row create(ScheduledArrivalDTO arrival, String lineId, String stationId, long nowMillis) {
        if (!matches(arrival, lineId, stationId)) return Row.unavailable();
        String plannedAt = clock(arrival.plannedArrivalAtEpochMillis);
        long untilPlanned = arrival.plannedArrivalAtEpochMillis - nowMillis;
        String plannedRemaining = untilPlanned <= 0L ? "0 min"
                : (((untilPlanned + MILLIS_PER_MINUTE - 1L) / MILLIS_PER_MINUTE) + " min");
        String status = arrival.statusAvailable ? PassengerArrivalDisplay.status(arrival.status) : "Unavailable";
        if (!hasUsableEta(arrival, nowMillis)) {
            return new Row(arrival.busId == null || arrival.busId.isEmpty() ? "—" : arrival.busId,
                    plannedAt, plannedRemaining, "ETA unavailable", "Unavailable", status,
                    "Delay unavailable");
        }
        DelayCalculator.PlannedArrival planned = new DelayCalculator.PlannedArrival(arrival.tripId, arrival.busId,
                arrival.lineId, arrival.stationId, arrival.plannedArrivalAtEpochMillis);
        int remainingEta = remainingEtaMinutes(arrival, nowMillis);
        DelayCalculator.Result delay = DelayCalculator.calculate(planned, arrival.busId, arrival.lineId,
                arrival.stationId, arrival.tripId, arrival.status, Integer.valueOf(remainingEta), nowMillis);
        return new Row(arrival.busId, plannedAt, plannedRemaining, remainingEta + " min",
                clock(arrival.estimatedArrivalAtEpochMillis), status,
                delay.available ? delay.display() : "Delay unavailable");
    }

    static Row liveEta(String busId, BusStatus status, Integer etaMinutes, long nowMillis) {
        if (etaMinutes == null || etaMinutes < 0 || status == null) {
            return new Row(busId == null ? "—" : busId, "—", "—", "ETA unavailable",
                    "Unavailable", status == null ? "Unavailable" : PassengerArrivalDisplay.status(status),
                    "Delay unavailable");
        }
        return new Row(busId == null ? "—" : busId, "—", "—", etaMinutes + " min",
                clock(nowMillis + etaMinutes.longValue() * MILLIS_PER_MINUTE),
                PassengerArrivalDisplay.status(status), "Delay unavailable");
    }

    private static boolean hasUsableEta(ScheduledArrivalDTO arrival, long nowMillis) {
        return arrival.etaAvailable && arrival.estimatedMinutes >= 0
                && arrival.estimatedArrivalAtEpochMillis > 0L && arrival.statusAvailable
                && arrival.status != null && (arrival.status.value() == BusStatus._EN_SERVICE
                || arrival.status.value() == BusStatus._EN_RETARD)
                && !empty(arrival.tripId) && !empty(arrival.busId) && !empty(arrival.lineId)
                && !empty(arrival.stationId)
                && arrival.estimatedArrivalAtEpochMillis >= nowMillis - MILLIS_PER_MINUTE
                && Math.abs((arrival.estimatedArrivalAtEpochMillis - nowMillis)
                - arrival.estimatedMinutes * MILLIS_PER_MINUTE) <= 2L * MILLIS_PER_MINUTE;
    }

    private static int remainingEtaMinutes(ScheduledArrivalDTO arrival, long nowMillis) {
        long remaining = arrival.estimatedArrivalAtEpochMillis - nowMillis;
        return remaining <= 0L ? 0 : (int) Math.min(Integer.MAX_VALUE,
                (remaining + MILLIS_PER_MINUTE - 1L) / MILLIS_PER_MINUTE);
    }

    private static String clock(long epochMillis) { return CLOCK.format(Instant.ofEpochMilli(epochMillis)); }
    private static boolean empty(String value) { return value == null || value.trim().isEmpty(); }
    private static boolean same(String a, String b) { return !empty(a) && a.equals(b); }

    static final class Row {
        final String busId;
        final String plannedArrival;
        final String plannedRemaining;
        final String eta;
        final String estimatedArrival;
        final String status;
        final String delay;

        private Row(String busId, String plannedArrival, String plannedRemaining, String eta,
                    String estimatedArrival, String status, String delay) {
            this.busId = busId;
            this.plannedArrival = plannedArrival;
            this.plannedRemaining = plannedRemaining;
            this.eta = eta;
            this.estimatedArrival = estimatedArrival;
            this.status = status;
            this.delay = delay;
        }

        private static Row unavailable() {
            return new Row("—", "—", "—", "ETA unavailable", "Unavailable",
                    "Unavailable", "Delay unavailable");
        }
    }
}

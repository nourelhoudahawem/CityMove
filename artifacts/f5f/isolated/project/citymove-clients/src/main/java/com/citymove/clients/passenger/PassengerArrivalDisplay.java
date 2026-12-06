package com.citymove.clients.passenger;

import com.citymove.corba.BusDTO;
import com.citymove.corba.BusStatus;
import com.citymove.corba.EtaDTO;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Formats one bus's status and server ETA as separate passenger-facing values. */
final class PassengerArrivalDisplay {
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

    private PassengerArrivalDisplay() { }

    static Row create(BusDTO bus, EtaDTO eta, String selectedLineId, String selectedStationId, LocalTime now) {
        String status = status(bus == null ? null : bus.status);
        if (bus == null || eta == null || now == null || !eligible(bus.status)
                || !Double.isFinite(bus.speedKmh) || bus.speedKmh <= 0.0 || eta.estimatedMinutes < 0
                || !same(bus.id, eta.busId) || !same(selectedLineId, bus.lineId)
                || !same(bus.lineId, eta.lineId) || !same(selectedStationId, eta.stationId)
                || eta.status == null || bus.status.value() != eta.status.value()) {
            return new Row(status, "—", "Unavailable");
        }
        return new Row(status, eta.estimatedMinutes + " min",
                now.plusMinutes(eta.estimatedMinutes).format(CLOCK));
    }

    static String status(BusStatus status) {
        if (status == null) return "Unavailable";
        switch (status.value()) {
            case BusStatus._EN_SERVICE: return "In service";
            case BusStatus._EN_RETARD: return "Delayed";
            case BusStatus._EN_PANNE: return "Breakdown";
            case BusStatus._HORS_LIGNE: return "Out of service";
            default: return "Unavailable";
        }
    }

    private static boolean eligible(BusStatus status) {
        return status != null && (status.value() == BusStatus._EN_SERVICE
                || status.value() == BusStatus._EN_RETARD);
    }

    private static boolean same(String a, String b) {
        return a != null && !a.trim().isEmpty() && a.equals(b);
    }

    static final class Row {
        final String busStatus;
        final String timeRemaining;
        final String estimatedArrival;

        private Row(String status, String remaining, String arrival) {
            busStatus = status;
            timeRemaining = remaining;
            estimatedArrival = arrival;
        }
    }
}

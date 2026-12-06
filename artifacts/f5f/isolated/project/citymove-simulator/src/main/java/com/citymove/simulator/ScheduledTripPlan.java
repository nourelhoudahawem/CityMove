package com.citymove.simulator;

import com.citymove.corba.ScheduledStopDTO;
import com.citymove.corba.ScheduledTripDTO;

import java.util.HashSet;
import java.util.Set;

/** Validated immutable view of one repository-assigned course for simulation. */
final class ScheduledTripPlan {
    static final long START_GRACE_MILLIS = 5000L;

    final String tripId;
    final String busId;
    final String lineId;
    final long departureAtMillis;
    final String[] stationIds;
    final long[] plannedArrivalAtMillis;

    private ScheduledTripPlan(String tripId, String busId, String lineId, long departureAtMillis,
                              String[] stationIds, long[] plannedArrivalAtMillis) {
        this.tripId = tripId;
        this.busId = busId;
        this.lineId = lineId;
        this.departureAtMillis = departureAtMillis;
        this.stationIds = stationIds;
        this.plannedArrivalAtMillis = plannedArrivalAtMillis;
    }

    static ScheduledTripPlan fromDto(ScheduledTripDTO dto) {
        if (dto == null || blank(dto.tripId) || blank(dto.busId) || blank(dto.lineId)
                || dto.departureAtEpochMillis <= 0L || dto.stops == null || dto.stops.length < 2) {
            throw new IllegalArgumentException("Course planifiée incomplète ou non affectée.");
        }
        String[] stations = new String[dto.stops.length];
        long[] arrivals = new long[dto.stops.length];
        Set<String> unique = new HashSet<String>();
        long previous = 0L;
        for (int i = 0; i < dto.stops.length; i++) {
            ScheduledStopDTO stop = dto.stops[i];
            if (stop == null || blank(stop.stationId) || !unique.add(stop.stationId)) {
                throw new IllegalArgumentException("Arrêts invalides dans la course " + dto.tripId + ".");
            }
            if (i == 0 && stop.plannedArrivalAtEpochMillis != dto.departureAtEpochMillis) {
                throw new IllegalArgumentException("Le premier arrêt doit correspondre au départ planifié.");
            }
            if (i > 0 && stop.plannedArrivalAtEpochMillis <= previous) {
                throw new IllegalArgumentException("Les heures d'arrivée de la course doivent être croissantes.");
            }
            stations[i] = stop.stationId;
            arrivals[i] = stop.plannedArrivalAtEpochMillis;
            previous = arrivals[i];
        }
        return new ScheduledTripPlan(dto.tripId, dto.busId, dto.lineId, dto.departureAtEpochMillis,
                stations, arrivals);
    }

    void validateAgainst(BusRoute route) {
        if (route == null || !busId.equals(route.id) || !lineId.equals(route.lineId)
                || stationIds.length != route.stationIds.length) {
            throw new IllegalArgumentException("La course " + tripId + " ne correspond pas au bus et à la ligne.");
        }
        for (int i = 0; i < stationIds.length; i++) {
            if (!stationIds[i].equals(route.stationIds[i])) {
                throw new IllegalArgumentException("L'ordre des stations de la course " + tripId
                        + " ne correspond pas à la ligne du bus.");
            }
        }
    }

    private static boolean blank(String value) { return value == null || value.trim().isEmpty(); }
}

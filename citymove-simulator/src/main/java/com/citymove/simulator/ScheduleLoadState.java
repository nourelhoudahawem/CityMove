package com.citymove.simulator;

import java.util.List;
import java.util.Map;

/** Thread-safe status and request gate for the Admin schedule snapshot. */
final class ScheduleLoadState {
    enum Status { UNAVAILABLE, LOADING, LOADED, EMPTY }

    private Status status = Status.UNAVAILABLE;
    private boolean inFlight;
    private long lastAttemptMillis;
    private long loadedAtMillis;
    private int tripCount;
    private String reason = "Planning non encore chargé.";

    synchronized boolean begin(long nowMillis, long retryIntervalMillis, boolean force) {
        if (inFlight || (!force && lastAttemptMillis > 0L
                && nowMillis - lastAttemptMillis < retryIntervalMillis)) return false;
        inFlight = true;
        lastAttemptMillis = nowMillis;
        status = Status.LOADING;
        reason = null;
        return true;
    }

    synchronized void loaded(int count, long nowMillis) {
        if (count < 0) throw new IllegalArgumentException("Le nombre de courses ne peut pas être négatif.");
        inFlight = false;
        tripCount = count;
        loadedAtMillis = nowMillis;
        status = count == 0 ? Status.EMPTY : Status.LOADED;
        reason = null;
    }

    synchronized void unavailable(String message) {
        inFlight = false;
        status = Status.UNAVAILABLE;
        reason = message == null || message.trim().isEmpty() ? "Erreur Admin/CORBA non détaillée." : message;
    }

    synchronized Status status() { return status; }
    synchronized boolean inFlight() { return inFlight; }
    synchronized int tripCount() { return tripCount; }
    synchronized long loadedAtMillis() { return loadedAtMillis; }
    synchronized String reason() { return reason; }
    synchronized boolean canStartScheduled() { return status == Status.LOADED && tripCount > 0; }

    static String missingBusAssignments(Iterable<String> busIds, Map<String, ? extends List<?>> plans) {
        StringBuilder missing = new StringBuilder();
        for (String busId : busIds) {
            List<?> assigned = plans == null ? null : plans.get(busId);
            if (assigned == null || assigned.isEmpty()) {
                if (missing.length() > 0) missing.append(", ");
                missing.append(busId);
            }
        }
        return missing.toString();
    }
}

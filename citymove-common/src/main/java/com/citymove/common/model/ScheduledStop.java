package com.citymove.common.model;

import java.io.Serializable;
import java.time.Instant;

/** The planned arrival time for one station within a scheduled trip. */
public final class ScheduledStop implements Serializable {
    private static final long serialVersionUID = 1L;

    private final String stationId;
    private final Instant plannedArrivalAt;

    public ScheduledStop(String stationId, Instant plannedArrivalAt) {
        if (stationId == null || stationId.trim().isEmpty()) {
            throw new IllegalArgumentException("Station ID is required.");
        }
        if (plannedArrivalAt == null) {
            throw new IllegalArgumentException("Planned station arrival time is required.");
        }
        this.stationId = stationId;
        this.plannedArrivalAt = plannedArrivalAt;
    }

    public String getStationId() {
        return stationId;
    }

    public Instant getPlannedArrivalAt() {
        return plannedArrivalAt;
    }
}

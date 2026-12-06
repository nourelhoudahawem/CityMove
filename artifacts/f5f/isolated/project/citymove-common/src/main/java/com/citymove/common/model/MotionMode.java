package com.citymove.common.model;

/** Classifies the purpose of GPS movement carried by a TCP telemetry message. */
public enum MotionMode {
    SCHEDULED_TRIP,
    REPOSITIONING,
    UNSCHEDULED;

    public static MotionMode fromWireValue(String value) {
        if (value == null) return null;
        for (MotionMode mode : values()) {
            if (mode.name().equals(value)) return mode;
        }
        throw new IllegalArgumentException("Valeur motionMode non supportée : " + value);
    }

    public void validateTripId(String tripId) {
        boolean hasTripId = tripId != null && !tripId.trim().isEmpty();
        if (this == SCHEDULED_TRIP && !hasTripId) {
            throw new IllegalArgumentException("motionMode SCHEDULED_TRIP exige un tripId.");
        }
        if (this != SCHEDULED_TRIP && hasTripId) {
            throw new IllegalArgumentException("motionMode " + name() + " ne peut pas porter un tripId commercial.");
        }
    }
}

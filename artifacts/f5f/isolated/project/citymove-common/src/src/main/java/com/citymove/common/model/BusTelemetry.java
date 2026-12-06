package com.citymove.common.model;

import java.io.Serializable;

/**
 * Mesure periodique transmise par un simulateur de bus via TCP.
 */
public class BusTelemetry implements Serializable {

    private static final long serialVersionUID = 1L;

    private String busId;
    private String tripId;
    private String motionMode;
    private String lineId;
    private double x;
    private double y;
    private double speedKmh;
    private BusState status;
    private String targetStationId;
    private long timestamp;

    public BusTelemetry() {
    }

    public BusTelemetry(String busId,
                        String lineId,
                        double x,
                        double y,
                        double speedKmh,
                        BusState status,
                        String targetStationId,
                        long timestamp) {
        this.busId = busId;
        this.lineId = lineId;
        this.x = x;
        this.y = y;
        this.speedKmh = speedKmh;
        this.status = status;
        this.targetStationId = targetStationId;
        this.timestamp = timestamp;
    }

    /** Constructor with optional scheduled-trip identity; the legacy constructor remains source-compatible. */
    public BusTelemetry(String busId, String tripId, String lineId, double x, double y, double speedKmh,
                        BusState status, String targetStationId, long timestamp) {
        this(busId, lineId, x, y, speedKmh, status, targetStationId, timestamp);
        this.tripId = tripId;
    }

    public String getBusId() {
        return busId;
    }

    public String getTripId() { return tripId; }

    public void setTripId(String tripId) { this.tripId = tripId; }

    /** Null means the message uses the legacy TCP telemetry format. */
    public String getMotionMode() { return motionMode; }

    public void setMotionMode(String motionMode) { this.motionMode = motionMode; }

    public void setBusId(String busId) {
        this.busId = busId;
    }

    public String getLineId() {
        return lineId;
    }

    public void setLineId(String lineId) {
        this.lineId = lineId;
    }

    public double getX() {
        return x;
    }

    public void setX(double x) {
        this.x = x;
    }

    public double getY() {
        return y;
    }

    public void setY(double y) {
        this.y = y;
    }

    public double getSpeedKmh() {
        return speedKmh;
    }

    public void setSpeedKmh(double speedKmh) {
        this.speedKmh = speedKmh;
    }

    public BusState getStatus() {
        return status;
    }

    public void setStatus(BusState status) {
        this.status = status;
    }

    public String getTargetStationId() {
        return targetStationId;
    }

    public void setTargetStationId(String targetStationId) {
        this.targetStationId = targetStationId;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
}

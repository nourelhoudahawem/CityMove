package com.citymove.common.model;

import java.io.Serializable;

/**
 * Represente un bus du reseau urbain avec sa position et son etat courant.
 */
public class Bus implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;
    private String plateNumber;
    private String lineId;
    private int capacity;
    private double x;
    private double y;
    private double speedKmh;
    private BusState status;
    private String targetStationId;
    private long lastUpdated;

    public Bus() {
        this.status = BusState.HORS_LIGNE;
    }

    public Bus(String id,
               String plateNumber,
               String lineId,
               int capacity,
               double x,
               double y,
               double speedKmh,
               BusState status,
               String targetStationId,
               long lastUpdated) {
        this.id = id;
        this.plateNumber = plateNumber;
        this.lineId = lineId;
        this.capacity = capacity;
        this.x = x;
        this.y = y;
        this.speedKmh = speedKmh;
        this.status = status == null ? BusState.HORS_LIGNE : status;
        this.targetStationId = targetStationId;
        this.lastUpdated = lastUpdated;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getPlateNumber() {
        return plateNumber;
    }

    public void setPlateNumber(String plateNumber) {
        this.plateNumber = plateNumber;
    }

    public String getLineId() {
        return lineId;
    }

    public void setLineId(String lineId) {
        this.lineId = lineId;
    }

    public int getCapacity() {
        return capacity;
    }

    public void setCapacity(int capacity) {
        this.capacity = capacity;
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

    public long getLastUpdated() {
        return lastUpdated;
    }

    public void setLastUpdated(long lastUpdated) {
        this.lastUpdated = lastUpdated;
    }
}

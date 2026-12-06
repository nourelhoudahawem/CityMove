package com.citymove.common.model;

import java.io.Serializable;

/**
 * Estimation du temps d'arrivee (ETA) d'un bus a une station donnee.
 */
public class Eta implements Serializable {

    private static final long serialVersionUID = 1L;

    private String busId;
    private String plateNumber;
    private String lineId;
    private String stationId;
    private int estimatedMinutes;
    private BusState status;

    public Eta() {
    }

    public Eta(String busId,
               String plateNumber,
               String lineId,
               String stationId,
               int estimatedMinutes,
               BusState status) {
        this.busId = busId;
        this.plateNumber = plateNumber;
        this.lineId = lineId;
        this.stationId = stationId;
        this.estimatedMinutes = estimatedMinutes;
        this.status = status;
    }

    public String getBusId() {
        return busId;
    }

    public void setBusId(String busId) {
        this.busId = busId;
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

    public String getStationId() {
        return stationId;
    }

    public void setStationId(String stationId) {
        this.stationId = stationId;
    }

    public int getEstimatedMinutes() {
        return estimatedMinutes;
    }

    public void setEstimatedMinutes(int estimatedMinutes) {
        this.estimatedMinutes = estimatedMinutes;
    }

    public BusState getStatus() {
        return status;
    }

    public void setStatus(BusState status) {
        this.status = status;
    }
}

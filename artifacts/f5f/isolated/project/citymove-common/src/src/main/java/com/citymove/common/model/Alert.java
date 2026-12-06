package com.citymove.common.model;

import java.io.Serializable;

/**
 * Alerte generee par le serveur lors d'une anomalie (retard, panne, perte de signal).
 */
public class Alert implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;
    private String busId;
    private IncidentType alertType;
    private AlertSeverity severity;
    private String message;
    private long timestamp;
    private boolean acknowledged;

    public Alert() {
    }

    public Alert(String id,
                 String busId,
                 IncidentType alertType,
                 AlertSeverity severity,
                 String message,
                 long timestamp,
                 boolean acknowledged) {
        this.id = id;
        this.busId = busId;
        this.alertType = alertType;
        this.severity = severity;
        this.message = message;
        this.timestamp = timestamp;
        this.acknowledged = acknowledged;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getBusId() {
        return busId;
    }

    public void setBusId(String busId) {
        this.busId = busId;
    }

    public IncidentType getAlertType() {
        return alertType;
    }

    public void setAlertType(IncidentType alertType) {
        this.alertType = alertType;
    }

    public AlertSeverity getSeverity() {
        return severity;
    }

    public void setSeverity(AlertSeverity severity) {
        this.severity = severity;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public boolean isAcknowledged() {
        return acknowledged;
    }

    public void setAcknowledged(boolean acknowledged) {
        this.acknowledged = acknowledged;
    }
}

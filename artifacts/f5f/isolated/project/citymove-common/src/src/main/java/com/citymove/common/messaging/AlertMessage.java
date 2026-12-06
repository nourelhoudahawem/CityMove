package com.citymove.common.messaging;

import com.citymove.common.model.Alert;

/** Format JSON partage pour la diffusion d'une alerte CityMove. */
public class AlertMessage {

    private String id;
    private String busId;
    private String alertType;
    private String severity;
    private String message;
    private long timestamp;
    private boolean acknowledged;

    public AlertMessage() {
    }

    public AlertMessage(String id, String busId, String alertType, String severity, String message,
                        long timestamp, boolean acknowledged) {
        this.id = id;
        this.busId = busId;
        this.alertType = alertType;
        this.severity = severity;
        this.message = message;
        this.timestamp = timestamp;
        this.acknowledged = acknowledged;
    }

    public static AlertMessage from(Alert alert) {
        if (alert == null) {
            throw new IllegalArgumentException("L'alerte est obligatoire.");
        }
        return new AlertMessage(alert.getId(), alert.getBusId(),
                alert.getAlertType() == null ? "" : alert.getAlertType().name(),
                alert.getSeverity() == null ? "" : alert.getSeverity().name(),
                alert.getMessage(), alert.getTimestamp(), alert.isAcknowledged());
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getBusId() { return busId; }
    public void setBusId(String busId) { this.busId = busId; }
    public String getAlertType() { return alertType; }
    public void setAlertType(String alertType) { this.alertType = alertType; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }
    public boolean isAcknowledged() { return acknowledged; }
    public void setAcknowledged(boolean acknowledged) { this.acknowledged = acknowledged; }
}

package com.citymove.common.messaging;

import com.citymove.common.model.Incident;

/** Format JSON partage pour la transmission d'un incident CityMove. */
public class IncidentMessage {

    private String id;
    private String busId;
    private String lineId;
    private String incidentType;
    private String description;
    private long reportedAt;
    private boolean resolved;
    private long resolvedAt;

    public IncidentMessage() {
    }

    public IncidentMessage(String id, String busId, String lineId, String incidentType, String description,
                           long reportedAt, boolean resolved, long resolvedAt) {
        this.id = id;
        this.busId = busId;
        this.lineId = lineId;
        this.incidentType = incidentType;
        this.description = description;
        this.reportedAt = reportedAt;
        this.resolved = resolved;
        this.resolvedAt = resolvedAt;
    }

    public static IncidentMessage from(Incident incident) {
        if (incident == null) {
            throw new IllegalArgumentException("L'incident est obligatoire.");
        }
        return new IncidentMessage(incident.getId(), incident.getBusId(), incident.getLineId(),
                incident.getType() == null ? "" : incident.getType().name(), incident.getDescription(),
                incident.getReportedAt(), incident.isResolved(), incident.getResolvedAt());
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getBusId() { return busId; }
    public void setBusId(String busId) { this.busId = busId; }
    public String getLineId() { return lineId; }
    public void setLineId(String lineId) { this.lineId = lineId; }
    public String getIncidentType() { return incidentType; }
    public void setIncidentType(String incidentType) { this.incidentType = incidentType; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public long getReportedAt() { return reportedAt; }
    public void setReportedAt(long reportedAt) { this.reportedAt = reportedAt; }
    public boolean isResolved() { return resolved; }
    public void setResolved(boolean resolved) { this.resolved = resolved; }
    public long getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(long resolvedAt) { this.resolvedAt = resolvedAt; }
}

package com.citymove.common.model;

import java.io.Serializable;

/**
 * Incident trace sur un bus ou une ligne jusqu'a sa resolution.
 */
public class Incident implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;
    private String busId;
    private String lineId;
    private IncidentType type;
    private String description;
    private long reportedAt;
    private boolean resolved;
    private long resolvedAt;

    public Incident() {
    }

    public Incident(String id,
                    String busId,
                    String lineId,
                    IncidentType type,
                    String description,
                    long reportedAt,
                    boolean resolved,
                    long resolvedAt) {
        this.id = id;
        this.busId = busId;
        this.lineId = lineId;
        this.type = type;
        this.description = description;
        this.reportedAt = reportedAt;
        this.resolved = resolved;
        this.resolvedAt = resolvedAt;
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

    public String getLineId() {
        return lineId;
    }

    public void setLineId(String lineId) {
        this.lineId = lineId;
    }

    public IncidentType getType() {
        return type;
    }

    public void setType(IncidentType type) {
        this.type = type;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public long getReportedAt() {
        return reportedAt;
    }

    public void setReportedAt(long reportedAt) {
        this.reportedAt = reportedAt;
    }

    public boolean isResolved() {
        return resolved;
    }

    public void setResolved(boolean resolved) {
        this.resolved = resolved;
    }

    public long getResolvedAt() {
        return resolvedAt;
    }

    public void setResolvedAt(long resolvedAt) {
        this.resolvedAt = resolvedAt;
    }
}

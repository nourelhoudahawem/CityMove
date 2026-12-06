package com.citymove.common.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Represente une ligne de bus composee d'une sequence ordonnee de stations.
 */
public class Line implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;
    private String name;
    private String colorHex;
    private List<String> stationIds;

    public Line() {
        this.stationIds = new ArrayList<String>();
    }

    public Line(String id, String name, String colorHex, List<String> stationIds) {
        this.id = id;
        this.name = name;
        this.colorHex = colorHex;
        this.stationIds = stationIds == null
                ? new ArrayList<String>()
                : new ArrayList<String>(stationIds);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getColorHex() {
        return colorHex;
    }

    public void setColorHex(String colorHex) {
        this.colorHex = colorHex;
    }

    public List<String> getStationIds() {
        return Collections.unmodifiableList(stationIds);
    }

    public void setStationIds(List<String> stationIds) {
        this.stationIds = stationIds == null
                ? new ArrayList<String>()
                : new ArrayList<String>(stationIds);
    }
}

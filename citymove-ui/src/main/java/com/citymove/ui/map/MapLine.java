package com.citymove.ui.map;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable map projection of a line and its ordered station identifiers. */
public final class MapLine {
    private final String id,name; private final Color color; private final List<String> stationIds;
    public MapLine(String id,String name,Color color,List<String> stationIds){if(id==null||name==null||color==null||stationIds==null)throw new IllegalArgumentException("Line id, name, color and ordered stations are required.");this.id=id;this.name=name;this.color=color;this.stationIds=Collections.unmodifiableList(new ArrayList<String>(stationIds));}
    public String getId(){return id;} public String getName(){return name;} public Color getColor(){return color;} public List<String> getStationIds(){return stationIds;}
}

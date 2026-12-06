package com.citymove.ui.map;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable snapshot for a map view. Build it from existing application data; it performs no I/O or calculations. */
public final class NetworkMapData {
    private final List<MapLine> lines; private final List<MapStation> stations; private final List<MapBus> buses;
    private final String selectedLineId,selectedBusId,selectedStationId;
    public NetworkMapData(List<MapLine> lines,List<MapStation> stations,List<MapBus> buses,String selectedLineId,String selectedBusId,String selectedStationId){this.lines=copy(lines);this.stations=copy(stations);this.buses=copy(buses);this.selectedLineId=selectedLineId;this.selectedBusId=selectedBusId;this.selectedStationId=selectedStationId;}
    private static <T> List<T> copy(List<T> values){return Collections.unmodifiableList(new ArrayList<T>(values==null?Collections.<T>emptyList():values));}
    public List<MapLine> getLines(){return lines;} public List<MapStation> getStations(){return stations;} public List<MapBus> getBuses(){return buses;} public String getSelectedLineId(){return selectedLineId;} public String getSelectedBusId(){return selectedBusId;} public String getSelectedStationId(){return selectedStationId;}
}

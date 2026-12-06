package com.citymove.simulator;

import com.citymove.common.model.CityMoveNetworkDefinition;
import com.citymove.common.model.Line;
import com.citymove.common.model.Station;
import com.citymove.corba.StationDTO;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Profil de ligne et de bus aligné sur les bus et stations du DataSeeder. */
final class BusRoute {
    final String id;
    final String plate;
    final String lineId;
    final int capacity;
    final String[] stationIds;
    final double[][] points;
    final int startIndex;

    BusRoute(String id, String plate, String lineId, int capacity,
             String[] stationIds, double[][] points, int startIndex) {
        this.id=id; this.plate=plate; this.lineId=lineId; this.capacity=capacity;
        this.stationIds=stationIds; this.points=points; this.startIndex=startIndex;
    }

    String targetStation(int index) { return stationIds[(index + 1) % stationIds.length]; }

    static BusRoute[] seededRoutes() {
        Map<String, Station> stations = new HashMap<String, Station>();
        for (Station station : CityMoveNetworkDefinition.createStations()) {
            stations.put(station.getId(), station);
        }
        Map<String, Line> lines = new HashMap<String, Line>();
        for (Line line : CityMoveNetworkDefinition.createLines()) {
            lines.put(line.getId(), line);
        }
        return new BusRoute[]{
            route("BUS-101","112-TN-401","L1",60,0,lines,stations),
            route("BUS-102","112-TN-402","L1",60,2,lines,stations),
            route("BUS-103","115-TN-501","L2",55,0,lines,stations),
            route("BUS-104","115-TN-502","L2",55,3,lines,stations),
            route("BUS-105","118-TN-601","L3",50,0,lines,stations),
            route("BUS-106","118-TN-602","L3",50,2,lines,stations)
        };
    }

    static BusRoute withLine(BusRoute base, String lineId, String[] orderedStationIds,
                             Map<String, StationDTO> stations) {
        if (base == null || lineId == null || orderedStationIds == null || orderedStationIds.length < 2)
            throw new IllegalArgumentException("A route needs a bus profile, line and at least two stations.");
        double[][] points = new double[orderedStationIds.length][2];
        for (int i = 0; i < orderedStationIds.length; i++) {
            StationDTO station = stations.get(orderedStationIds[i]);
            if (station == null) throw new IllegalArgumentException("Missing coordinates for station " + orderedStationIds[i]);
            points[i][0] = station.x; points[i][1] = station.y;
        }
        return new BusRoute(base.id, base.plate, lineId, base.capacity, orderedStationIds.clone(), points,
                base.startIndex % orderedStationIds.length);
    }

    static BusRoute backendProfile(String id, String plate, String lineId, int capacity,
                                   String[] orderedStationIds, Map<String, StationDTO> stations) {
        BusRoute template = new BusRoute(id, plate, lineId, capacity, new String[0], new double[0][2], 0);
        return withLine(template, lineId, orderedStationIds, stations);
    }

    private static BusRoute route(String id, String plate, String lineId, int capacity, int startIndex,
                                  Map<String, Line> lines, Map<String, Station> stations) {
        Line line = lines.get(lineId);
        List<String> ids = line.getStationIds();
        String[] stationIds = ids.toArray(new String[ids.size()]);
        double[][] points = new double[stationIds.length][2];
        for (int i = 0; i < stationIds.length; i++) {
            Station station = stations.get(stationIds[i]);
            points[i][0] = station.getX();
            points[i][1] = station.getY();
        }
        return new BusRoute(id, plate, lineId, capacity, stationIds, points, startIndex);
    }
}

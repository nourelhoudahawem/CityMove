package com.citymove.common.model;

import java.util.Arrays;
import java.util.List;

/** Donnees geographiques communes au serveur et au simulateur. */
public final class CityMoveNetworkDefinition {
    public static final double MAP_UNITS_PER_KILOMETRE = 100.0;

    private CityMoveNetworkDefinition() { }

    public static List<Station> createStations() {
        return Arrays.asList(
                new Station("ST-1", "Gare Centrale", 120.0, 520.0),
                new Station("ST-2", "Place Republique", 340.0, 420.0),
                new Station("ST-3", "Campus Nord", 620.0, 220.0),
                new Station("ST-4", "Technopole", 860.0, 140.0),
                new Station("ST-5", "Port Commercial", 150.0, 180.0),
                new Station("ST-6", "Hopital Habib", 560.0, 480.0),
                new Station("ST-7", "Stade Municipal", 820.0, 560.0),
                new Station("ST-8", "Cite Jardin", 470.0, 290.0),
                new Station("ST-9", "Parc Urbain", 220.0, 620.0),
                new Station("ST-10", "Marche Central", 360.0, 260.0),
                new Station("ST-11", "Zone Industrielle", 690.0, 360.0),
                new Station("ST-12", "Aeroport", 900.0, 350.0));
    }

    public static List<Line> createLines() {
        return Arrays.asList(
                new Line("L1", "Ligne 1 : Gare - Technopole", "#1E88E5",
                        Arrays.asList("ST-1", "ST-2", "ST-8", "ST-3", "ST-4")),
                new Line("L2", "Ligne 2 : Port - Stade", "#43A047",
                        Arrays.asList("ST-5", "ST-10", "ST-2", "ST-6", "ST-7")),
                new Line("L3", "Ligne 3 : Parc - Aeroport", "#FB8C00",
                        Arrays.asList("ST-9", "ST-2", "ST-11", "ST-12")));
    }
}

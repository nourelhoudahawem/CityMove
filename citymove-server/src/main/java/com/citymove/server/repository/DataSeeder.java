package com.citymove.server.repository;

import com.citymove.common.model.Bus;
import com.citymove.common.model.BusState;
import com.citymove.common.model.CityMoveNetworkDefinition;
import com.citymove.common.model.Line;
import com.citymove.common.model.Station;
import com.citymove.common.model.ScheduledStop;
import com.citymove.common.model.ScheduledTrip;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

/**
 * Initialise un jeu de donnees urbain realiste (stations, lignes et bus) pour les tests et demos.
 */
public final class DataSeeder {

    private DataSeeder() {
    }

    public static void seedIfEmpty(NetworkRepository repository) {
        if (repository == null) {
            throw new IllegalArgumentException("repository ne peut pas etre nul.");
        }
        if (repository.isEmpty()) {
            seed(repository);
            seedDemonstrationTrips(repository);
        }
    }

    public static void seed(NetworkRepository repository) {
        if (repository == null) {
            throw new IllegalArgumentException("repository ne peut pas etre nul.");
        }

        Map<String, Station> stations = new HashMap<String, Station>();
        for (Station s : CityMoveNetworkDefinition.createStations()) {
            repository.saveStation(s);
            stations.put(s.getId(), s);
        }

        for (Line line : CityMoveNetworkDefinition.createLines()) repository.saveLine(line);

        // 6 bus initiaux repartis sur les 3 lignes
        long now = System.currentTimeMillis();
        repository.saveBus(new Bus("BUS-101", "112-TN-401", "L1", 60,
                stations.get("ST-1").getX(), stations.get("ST-1").getY(), 35.0, BusState.EN_SERVICE, "ST-2", now));
        repository.saveBus(new Bus("BUS-102", "112-TN-402", "L1", 60,
                stations.get("ST-8").getX(), stations.get("ST-8").getY(), 32.0, BusState.EN_SERVICE, "ST-3", now));
        repository.saveBus(new Bus("BUS-103", "115-TN-501", "L2", 55,
                stations.get("ST-5").getX(), stations.get("ST-5").getY(), 30.0, BusState.EN_SERVICE, "ST-10", now));
        repository.saveBus(new Bus("BUS-104", "115-TN-502", "L2", 55,
                stations.get("ST-6").getX(), stations.get("ST-6").getY(), 28.0, BusState.EN_SERVICE, "ST-7", now));
        repository.saveBus(new Bus("BUS-105", "118-TN-601", "L3", 50,
                stations.get("ST-9").getX(), stations.get("ST-9").getY(), 34.0, BusState.EN_SERVICE, "ST-2", now));
        repository.saveBus(new Bus("BUS-106", "118-TN-602", "L3", 50,
                stations.get("ST-11").getX(), stations.get("ST-11").getY(), 36.0, BusState.EN_SERVICE, "ST-12", now));
    }

    /** Adds one complete, visibly simulated service for each seeded bus on the next demo service day. */
    private static void seedDemonstrationTrips(NetworkRepository repository) {
        ZoneId zone = ZoneId.of("Africa/Tunis");
        LocalDate today = LocalDate.now(zone);
        LocalDateTime nextService = LocalDateTime.of(today, LocalTime.of(6, 0));
        if (!nextService.atZone(zone).toInstant().isAfter(Instant.now())) nextService = nextService.plusDays(1);
        Instant serviceStart = nextService.atZone(zone).toInstant();
        addTrip(repository, "DEMO-L1-101", "BUS-101", "L1", serviceStart);
        addTrip(repository, "DEMO-L1-102", "BUS-102", "L1", serviceStart.plusSeconds(15 * 60L));
        addTrip(repository, "DEMO-L2-103", "BUS-103", "L2", serviceStart);
        addTrip(repository, "DEMO-L2-104", "BUS-104", "L2", serviceStart.plusSeconds(15 * 60L));
        addTrip(repository, "DEMO-L3-105", "BUS-105", "L3", serviceStart);
        addTrip(repository, "DEMO-L3-106", "BUS-106", "L3", serviceStart.plusSeconds(15 * 60L));
    }

    private static void addTrip(NetworkRepository repository, String tripId, String busId, String lineId,
                                Instant departure) {
        Line line = repository.findLineById(lineId).orElseThrow(
                () -> new IllegalStateException("Demo line missing: " + lineId));
        com.citymove.common.model.Bus bus = repository.findBusById(busId).orElseThrow(
                () -> new IllegalStateException("Demo bus missing: " + busId));
        List<ScheduledStop> stops = new ArrayList<ScheduledStop>();
        for (int i = 0; i < line.getStationIds().size(); i++) {
            stops.add(new ScheduledStop(line.getStationIds().get(i), departure.plusSeconds(i * 5 * 60L)));
        }
        repository.createScheduledTrip(new ScheduledTrip(tripId, lineId, departure, stops).assignTo(bus));
    }
}

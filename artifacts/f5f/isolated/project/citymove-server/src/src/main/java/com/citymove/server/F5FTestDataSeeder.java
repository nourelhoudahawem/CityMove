package com.citymove.server;

import com.citymove.common.model.Line;
import com.citymove.common.model.ScheduledStop;
import com.citymove.common.model.ScheduledTrip;
import com.citymove.server.repository.NetworkRepository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Synthetic F5F schedules for a separate, explicitly selected test server profile. */
final class F5FTestDataSeeder {
    private static final String[][] ASSIGNMENTS = {
            {"BUS-101", "L1"}, {"BUS-102", "L1"},
            {"BUS-103", "L2"}, {"BUS-104", "L2"},
            {"BUS-105", "L3"}, {"BUS-106", "L3"}
    };

    private F5FTestDataSeeder() { }

    static void seed(NetworkRepository repository) {
        long firstDeparture = System.currentTimeMillis() + 60_000L;
        int offset = 0;
        for (String[] assignment : ASSIGNMENTS) {
            String busId = assignment[0];
            String lineId = assignment[1];
            Line line = repository.findLineById(lineId).orElseThrow(
                    () -> new IllegalStateException("F5F test line missing: " + lineId));
            long departure = firstDeparture + (offset++ % 2) * 5_000L;
            List<ScheduledStop> stops = new ArrayList<ScheduledStop>();
            int index = 0;
            for (String stationId : line.getStationIds()) {
                stops.add(new ScheduledStop(stationId, Instant.ofEpochMilli(departure + index++ * 300_000L)));
            }
            repository.createScheduledTrip(new ScheduledTrip("F5F-TEST-" + busId, lineId,
                    Instant.ofEpochMilli(departure), stops)
                    .assignTo(repository.findBusById(busId).orElseThrow(
                            () -> new IllegalStateException("F5F test bus missing: " + busId))));
        }
        if (repository.findAllBuses().size() != 6) {
            throw new IllegalStateException("F5F isolated fixture must contain six buses.");
        }
    }
}

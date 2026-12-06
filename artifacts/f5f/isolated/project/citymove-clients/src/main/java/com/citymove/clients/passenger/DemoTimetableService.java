package com.citymove.clients.passenger;

import com.citymove.common.model.CityMoveNetworkDefinition;
import com.citymove.common.model.NetworkGeometry;
import com.citymove.corba.LineDTO;
import com.citymove.corba.StationDTO;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/** Creates clearly identified, simulated timetable passages from the current route geometry. */
final class DemoTimetableService {
    private static final String RESOURCE = "/com/citymove/clients/passenger/demo-timetable.properties";
    private final LocalTime serviceStart;
    private final LocalTime serviceEnd;
    private final int headwayMinutes;
    private final double planningSpeedKmh;
    private final int dwellMinutes;

    private DemoTimetableService(LocalTime serviceStart, LocalTime serviceEnd, int headwayMinutes,
                                 double planningSpeedKmh, int dwellMinutes) {
        if (serviceStart == null || serviceEnd == null || !serviceStart.isBefore(serviceEnd)
                || headwayMinutes < 1 || !Double.isFinite(planningSpeedKmh) || planningSpeedKmh <= 0.0
                || dwellMinutes < 0) {
            throw new IllegalArgumentException("Invalid simulated timetable configuration.");
        }
        this.serviceStart = serviceStart;
        this.serviceEnd = serviceEnd;
        this.headwayMinutes = headwayMinutes;
        this.planningSpeedKmh = planningSpeedKmh;
        this.dwellMinutes = dwellMinutes;
    }

    static DemoTimetableService loadDefault() {
        Properties properties = new Properties();
        try (InputStream input = DemoTimetableService.class.getResourceAsStream(RESOURCE)) {
            if (input == null) throw new IllegalStateException("Simulated timetable configuration is missing.");
            properties.load(input);
            return fromProperties(properties);
        } catch (IOException | RuntimeException failure) {
            throw new IllegalStateException("Could not load the simulated timetable configuration.", failure);
        }
    }

    static DemoTimetableService fromProperties(Properties properties) {
        if (properties == null || !Boolean.parseBoolean(properties.getProperty("demo", "false"))) {
            throw new IllegalArgumentException("The timetable must be explicitly marked as demonstration data.");
        }
        return new DemoTimetableService(
                LocalTime.parse(required(properties, "service.start")),
                LocalTime.parse(required(properties, "service.end")),
                Integer.parseInt(required(properties, "headway.minutes")),
                Double.parseDouble(required(properties, "planning.speed.kmh")),
                Integer.parseInt(required(properties, "stop.dwell.minutes")));
    }

    List<ScheduledArrival> nextArrivals(LineDTO line, List<StationDTO> stations, String stationId,
                                        LocalDateTime now, int limit) {
        if (line == null || line.id == null || line.stationIds == null || stations == null
                || stationId == null || now == null || limit <= 0) return Collections.emptyList();
        int targetIndex = indexOf(line.stationIds, stationId);
        if (targetIndex < 0) return Collections.emptyList();

        Map<String, StationDTO> stationById = new HashMap<String, StationDTO>();
        for (StationDTO station : stations) if (station != null && station.id != null) stationById.put(station.id, station);
        List<StationDTO> route = new ArrayList<StationDTO>();
        for (int i = 0; i <= targetIndex; i++) {
            StationDTO station = stationById.get(line.stationIds[i]);
            if (station == null || !Double.isFinite(station.x) || !Double.isFinite(station.y)) return Collections.emptyList();
            route.add(station);
        }

        long offsetMinutes = 0L;
        for (int i = 1; i < route.size(); i++) {
            StationDTO from = route.get(i - 1), to = route.get(i);
            double distance = NetworkGeometry.distance(from.x, from.y, to.x, to.y);
            double minutes = distance / CityMoveNetworkDefinition.MAP_UNITS_PER_KILOMETRE
                    / planningSpeedKmh * 60.0;
            offsetMinutes += (long) Math.ceil(minutes);
            if (i < targetIndex) offsetMinutes += dwellMinutes;
        }

        List<ScheduledArrival> result = new ArrayList<ScheduledArrival>();
        for (int dayOffset = 0; dayOffset <= 1 && result.size() < limit; dayOffset++) {
            LocalDate date = now.toLocalDate().plusDays(dayOffset);
            LocalDateTime serviceStartAt = date.atTime(serviceStart);
            LocalDateTime serviceEndAt = date.atTime(serviceEnd);
            for (LocalDateTime departure = serviceStartAt; departure.isBefore(serviceEndAt);
                 departure = departure.plusMinutes(headwayMinutes)) {
                LocalDateTime arrival = departure.plusMinutes(offsetMinutes);
                if (arrival.isBefore(now) || arrival.isAfter(serviceEndAt)) continue;
                result.add(new ScheduledArrival(line.id, stationId, departure, arrival));
            }
        }
        Collections.sort(result, Comparator.comparing(ScheduledArrival::getArrivalAt));
        return result.size() <= limit ? result : new ArrayList<ScheduledArrival>(result.subList(0, limit));
    }

    private static int indexOf(String[] values, String id) {
        if (values == null) return -1;
        for (int i = 0; i < values.length; i++) if (id.equals(values[i])) return i;
        return -1;
    }

    private static String required(Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException("Missing timetable setting: " + key);
        return value.trim();
    }

    static final class ScheduledArrival {
        private final String lineId;
        private final String stationId;
        private final LocalDateTime originDepartureAt;
        private final LocalDateTime arrivalAt;

        ScheduledArrival(String lineId, String stationId, LocalDateTime originDepartureAt, LocalDateTime arrivalAt) {
            this.lineId = lineId;
            this.stationId = stationId;
            this.originDepartureAt = originDepartureAt;
            this.arrivalAt = arrivalAt;
        }

        String getLineId() { return lineId; }
        String getStationId() { return stationId; }
        LocalDateTime getOriginDepartureAt() { return originDepartureAt; }
        LocalDateTime getArrivalAt() { return arrivalAt; }
    }
}

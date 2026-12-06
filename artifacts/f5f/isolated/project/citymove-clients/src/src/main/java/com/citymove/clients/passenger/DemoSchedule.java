package com.citymove.clients.passenger;

import com.citymove.corba.LineDTO;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;

/** Local, simulated timetable. It is independent of live bus positions and ETA data. */
final class DemoSchedule {
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private final LocalTime serviceStart;
    private final LocalTime serviceEnd;
    private final int headwayMinutes;
    private final int segmentMinutes;

    DemoSchedule(LocalTime start, LocalTime end, int headway, int segment) {
        if (start == null || end == null || !start.isBefore(end) || headway < 1 || segment < 1)
            throw new IllegalArgumentException("Invalid demonstration timetable configuration");
        serviceStart = start; serviceEnd = end; headwayMinutes = headway; segmentMinutes = segment;
    }

    static DemoSchedule load() {
        Properties p = new Properties();
        try (InputStream in = DemoSchedule.class.getResourceAsStream("/passenger-schedule.properties")) {
            if (in != null) p.load(in);
        } catch (IOException e) { throw new IllegalStateException("Cannot load demonstration timetable", e); }
        return new DemoSchedule(LocalTime.parse(p.getProperty("service.start", "06:00")),
                LocalTime.parse(p.getProperty("service.end", "22:00")),
                Integer.parseInt(p.getProperty("headway.minutes", "20")),
                Integer.parseInt(p.getProperty("segment.minutes", "6")));
    }

    List<LocalTime> departures(LineDTO line, String stationId) {
        if (line == null || line.stationIds == null || stationId == null) return Collections.emptyList();
        int index = -1;
        for (int i = 0; i < line.stationIds.length; i++) if (stationId.equals(line.stationIds[i])) { index = i; break; }
        if (index < 0) return Collections.emptyList();
        List<LocalTime> times = new ArrayList<LocalTime>();
        for (LocalTime origin = serviceStart; !origin.isAfter(serviceEnd); origin = origin.plusMinutes(headwayMinutes)) {
            LocalTime atStation = origin.plusMinutes((long) index * segmentMinutes);
            if (!atStation.isAfter(serviceEnd)) times.add(atStation);
        }
        return Collections.unmodifiableList(times);
    }

    List<LocalTime> nextDepartures(LineDTO line, String stationId, LocalTime now, int limit) {
        if (now == null || limit < 1) return Collections.emptyList();
        List<LocalTime> result = new ArrayList<LocalTime>();
        for (LocalTime time : departures(line, stationId)) if (!time.isBefore(now) && result.size() < limit) result.add(time);
        return result;
    }

    static String format(LocalTime time) { return CLOCK.format(time); }
    static String countdown(LocalTime time, LocalTime now) {
        long seconds = Math.max(0, java.time.Duration.between(now, time).getSeconds());
        long minutes = (seconds + 59) / 60;
        return minutes + " min";
    }
}

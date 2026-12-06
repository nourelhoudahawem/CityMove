package com.citymove.clients.passenger;

import com.citymove.corba.LineDTO;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class DemoScheduleTest {
    private final DemoSchedule schedule = new DemoSchedule(LocalTime.of(6, 0), LocalTime.of(22, 0), 20, 6);

    @Test void computesOrderedTimesForRealRouteStops() {
        LineDTO line = new LineDTO("L1", "Line 1", "#000000", new String[]{"ST-1", "ST-2", "ST-8"});
        assertEquals(Arrays.asList(LocalTime.of(6, 0), LocalTime.of(6, 20)), schedule.nextDepartures(line, "ST-1", LocalTime.of(6, 0), 2));
        assertEquals(LocalTime.of(6, 6), schedule.departures(line, "ST-2").get(0));
        assertEquals(LocalTime.of(6, 12), schedule.departures(line, "ST-8").get(0));
        assertTrue(schedule.nextDepartures(line, "NOT-A-STOP", LocalTime.NOON, 3).isEmpty());
    }

    @Test void filtersAlreadyPassedDeparturesAndHonorsTheConfiguredWindow() {
        LineDTO line = new LineDTO("L2", "Line 2", "#000000", new String[]{"ST-5"});
        assertEquals(Arrays.asList(LocalTime.of(6, 20), LocalTime.of(6, 40)), schedule.nextDepartures(line, "ST-5", LocalTime.of(6, 20), 2));
        assertEquals(LocalTime.of(22, 0), schedule.departures(line, "ST-5").get(48));
    }

    @Test void loadsTheConfigurableBundledDemonstrationSchedule() {
        DemoSchedule configured = DemoSchedule.load();
        LineDTO line = new LineDTO("L3", "Line 3", "#000000", new String[]{"ST-9", "ST-2", "ST-11", "ST-12"});
        assertEquals(LocalTime.of(6, 12), configured.departures(line, "ST-11").get(0));
        assertEquals(LocalTime.of(21, 58), configured.departures(line, "ST-12").get(configured.departures(line, "ST-12").size() - 1));
    }
}

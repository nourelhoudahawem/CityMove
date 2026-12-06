package com.citymove.clients.admin;

import com.citymove.corba.ScheduledStopDTO;
import com.citymove.corba.ScheduledTripDTO;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScheduledTripTableModelTest {
    @Test
    void displaysTripTimesInAfricaTunis() {
        long departure = Instant.parse("2026-12-02T09:00:00Z").toEpochMilli();
        long arrival = Instant.parse("2026-12-02T09:25:00Z").toEpochMilli();
        ScheduledTripTableModel model = new ScheduledTripTableModel();
        model.setRows(new ScheduledTripDTO[]{new ScheduledTripDTO("TRIP-1", "L1", "BUS-1", departure,
                new ScheduledStopDTO[]{new ScheduledStopDTO("ST-1", departure), new ScheduledStopDTO("ST-2", arrival)})});

        assertEquals("2026-12-02 10:00", model.getValueAt(0, 3));
        assertEquals("2026-12-02 10:25", model.getValueAt(0, 4));
        assertEquals("BUS-1", model.getValueAt(0, 2));
    }
}

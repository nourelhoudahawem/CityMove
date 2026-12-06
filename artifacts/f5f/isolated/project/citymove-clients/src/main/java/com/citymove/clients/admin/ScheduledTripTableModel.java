package com.citymove.clients.admin;

import com.citymove.corba.ScheduledTripDTO;

import javax.swing.table.AbstractTableModel;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Table model for the Administration scheduled-trips page. */
final class ScheduledTripTableModel extends AbstractTableModel {
    private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(TUNIS);
    private static final String[] COLUMNS = {"Trip ID", "Line", "Bus", "Departure (Tunis)", "Final arrival (Tunis)", "Stops"};
    private ScheduledTripDTO[] rows = new ScheduledTripDTO[0];

    void setRows(ScheduledTripDTO[] value) {
        rows = value == null ? new ScheduledTripDTO[0] : value.clone();
        fireTableDataChanged();
    }

    ScheduledTripDTO getRow(int row) { return rows[row]; }

    @Override public int getRowCount() { return rows.length; }
    @Override public int getColumnCount() { return COLUMNS.length; }
    @Override public String getColumnName(int column) { return COLUMNS[column]; }

    @Override public Object getValueAt(int rowIndex, int columnIndex) {
        ScheduledTripDTO trip = rows[rowIndex];
        switch (columnIndex) {
            case 0: return trip.tripId;
            case 1: return trip.lineId;
            case 2: return trip.busId == null || trip.busId.trim().isEmpty() ? "Unassigned" : trip.busId;
            case 3: return TIME.format(Instant.ofEpochMilli(trip.departureAtEpochMillis));
            case 4:
                if (trip.stops == null || trip.stops.length == 0) return "—";
                return TIME.format(Instant.ofEpochMilli(trip.stops[trip.stops.length - 1].plannedArrivalAtEpochMillis));
            case 5: return trip.stops == null ? 0 : trip.stops.length;
            default: throw new IndexOutOfBoundsException("Unknown column: " + columnIndex);
        }
    }
}

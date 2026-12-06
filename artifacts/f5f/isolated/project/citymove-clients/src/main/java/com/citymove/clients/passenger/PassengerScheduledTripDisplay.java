package com.citymove.clients.passenger;

import com.citymove.corba.LineDTO;
import com.citymove.corba.ScheduledArrivalDTO;

import java.util.List;

/** Guards the planning screen against presenting a partial stop list as a full route. */
final class PassengerScheduledTripDisplay {
    private PassengerScheduledTripDisplay() { }

    static boolean hasContiguousRemainingStops(List<ScheduledArrivalDTO> stops, LineDTO line) {
        if (stops == null || stops.isEmpty() || line == null || line.stationIds == null
                || line.stationIds.length < 2) return false;
        int previousIndex = -1;
        for (ScheduledArrivalDTO stop : stops) {
            if (stop == null || stop.stationId == null) return false;
            int index = indexOf(line.stationIds, stop.stationId);
            if (index < 0 || (previousIndex >= 0 && index != previousIndex + 1)) return false;
            previousIndex = index;
        }
        // Active trips may omit stations already passed, but the remaining list must reach
        // the line terminus. A missing intermediate or terminal stop is never displayed as complete.
        return previousIndex == line.stationIds.length - 1;
    }

    private static int indexOf(String[] stationIds, String stationId) {
        for (int i = 0; i < stationIds.length; i++) {
            if (stationId.equals(stationIds[i])) return i;
        }
        return -1;
    }
}

package com.citymove.common.model;

import java.io.Serializable;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Immutable, dated occurrence of a line journey, optionally assigned to one bus.
 * Station passage times are absolute instants so later ETA comparisons are
 * independent of the viewer's local time zone.
 */
public final class ScheduledTrip implements Serializable {
    private static final long serialVersionUID = 1L;

    private final String tripId;
    private final String lineId;
    private final String busId;
    private final Instant departureAt;
    private final List<ScheduledStop> stops;

    public ScheduledTrip(String tripId, String lineId, Instant departureAt, List<ScheduledStop> stops) {
        this(tripId, lineId, null, departureAt, stops);
    }

    private ScheduledTrip(String tripId, String lineId, String busId, Instant departureAt,
                          List<ScheduledStop> stops) {
        requireText(tripId, "Trip ID is required.");
        requireText(lineId, "Line ID is required.");
        if (busId != null && busId.trim().isEmpty()) {
            throw new IllegalArgumentException("Assigned bus ID must be null or non-empty.");
        }
        if (departureAt == null) {
            throw new IllegalArgumentException("Trip departure time is required.");
        }
        if (stops == null || stops.size() < 2) {
            throw new IllegalArgumentException("A scheduled trip must contain at least two distinct stations.");
        }

        List<ScheduledStop> copy = new ArrayList<ScheduledStop>(stops.size());
        Set<String> stationIds = new HashSet<String>();
        Instant previousArrival = null;
        for (int i = 0; i < stops.size(); i++) {
            ScheduledStop stop = stops.get(i);
            if (stop == null) {
                throw new IllegalArgumentException("Scheduled stops cannot contain null entries.");
            }
            if (!stationIds.add(stop.getStationId())) {
                throw new IllegalArgumentException("A station can occur only once in a scheduled trip: " + stop.getStationId());
            }
            Instant arrival = stop.getPlannedArrivalAt();
            if (i == 0 && !departureAt.equals(arrival)) {
                throw new IllegalArgumentException("The first station arrival must equal the trip departure time.");
            }
            if (previousArrival != null && !arrival.isAfter(previousArrival)) {
                throw new IllegalArgumentException("Scheduled station arrivals must increase in route order.");
            }
            copy.add(stop);
            previousArrival = arrival;
        }

        this.tripId = tripId;
        this.lineId = lineId;
        this.busId = busId;
        this.departureAt = departureAt;
        this.stops = Collections.unmodifiableList(copy);
    }

    public String getTripId() {
        return tripId;
    }

    public String getLineId() {
        return lineId;
    }

    /** Returns null while the trip has not been assigned to a bus. */
    public String getBusId() {
        return busId;
    }

    public boolean isAssigned() {
        return busId != null;
    }

    public Instant getDepartureAt() {
        return departureAt;
    }

    public List<ScheduledStop> getStops() {
        return stops;
    }

    public Optional<ScheduledStop> getStopAtStation(String stationId) {
        if (stationId == null) return Optional.empty();
        for (ScheduledStop stop : stops) {
            if (stationId.equals(stop.getStationId())) return Optional.of(stop);
        }
        return Optional.empty();
    }

    /** Ensures this trip follows the complete ordered station sequence of its line. */
    public void validateAgainst(Line line) {
        if (line == null || !lineId.equals(line.getId())) {
            throw new IllegalArgumentException("Scheduled trip line does not match the supplied line.");
        }
        List<String> lineStationIds = line.getStationIds();
        if (lineStationIds == null || lineStationIds.size() != stops.size()) {
            throw new IllegalArgumentException("Scheduled trip must contain every station on its line in order.");
        }
        for (int i = 0; i < stops.size(); i++) {
            if (lineStationIds.get(i) == null || !lineStationIds.get(i).equals(stops.get(i).getStationId())) {
                throw new IllegalArgumentException("Scheduled trip station order does not match line " + lineId + ".");
            }
        }
    }

    /** Returns a new trip assigned to a bus on the same line. */
    public ScheduledTrip assignTo(Bus bus) {
        if (bus == null || bus.getId() == null || bus.getId().trim().isEmpty()) {
            throw new IllegalArgumentException("A bus with an ID is required for trip assignment.");
        }
        if (!lineId.equals(bus.getLineId())) {
            throw new IllegalArgumentException("The assigned bus must belong to line " + lineId + ".");
        }
        if (busId != null && !busId.equals(bus.getId())) {
            throw new IllegalArgumentException("Trip is already assigned to bus " + busId + ".");
        }
        if (bus.getId().equals(busId)) return this;
        return new ScheduledTrip(tripId, lineId, bus.getId(), departureAt, stops);
    }

    /** Returns a new unassigned trip, leaving this instance unchanged. */
    public ScheduledTrip unassign() {
        return busId == null ? this : new ScheduledTrip(tripId, lineId, null, departureAt, stops);
    }

    private static void requireText(String value, String message) {
        if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException(message);
    }
}

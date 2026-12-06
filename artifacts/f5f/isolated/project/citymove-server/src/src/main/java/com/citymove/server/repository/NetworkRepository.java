package com.citymove.server.repository;

import com.citymove.common.model.Alert;
import com.citymove.common.model.Bus;
import com.citymove.common.model.BusState;
import com.citymove.common.model.BusTelemetry;
import com.citymove.common.model.Incident;
import com.citymove.common.model.Line;
import com.citymove.common.model.NetworkGeometry;
import com.citymove.common.model.MotionMode;
import com.citymove.common.model.ScheduledTrip;
import com.citymove.common.model.Station;
import com.citymove.common.protocol.TcpMessageType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.time.Instant;
import java.util.Set;
import java.util.HashSet;
import java.util.function.LongSupplier;

/**
 * Depot central thread-safe stockant l'etat du reseau (bus, lignes, stations, alertes, incidents).
 */
public class NetworkRepository {

    private final ConcurrentHashMap<String, Bus> buses = new ConcurrentHashMap<String, Bus>();
    private final ConcurrentHashMap<String, Line> lines = new ConcurrentHashMap<String, Line>();
    private final ConcurrentHashMap<String, Station> stations = new ConcurrentHashMap<String, Station>();
    private final ConcurrentHashMap<String, Alert> alerts = new ConcurrentHashMap<String, Alert>();
    private final ConcurrentHashMap<String, Incident> incidents = new ConcurrentHashMap<String, Incident>();
    private final ConcurrentHashMap<String, ScheduledTrip> scheduledTrips = new ConcurrentHashMap<String, ScheduledTrip>();
    private final ConcurrentHashMap<String, TripRun> activeScheduledTripsByBus = new ConcurrentHashMap<String, TripRun>();
    private final ConcurrentHashMap<String, AcceptedTelemetry> lastAcceptedTelemetries =
            new ConcurrentHashMap<String, AcceptedTelemetry>();
    private final Set<String> completedScheduledTripIds = Collections.newSetFromMap(
            new ConcurrentHashMap<String, Boolean>());
    private final LongSupplier scheduleClock;

    public NetworkRepository() { this(System::currentTimeMillis); }

    /** Clock injection keeps scheduled-run validation deterministic in unit tests. */
    public NetworkRepository(LongSupplier scheduleClock) {
        if (scheduleClock == null) throw new IllegalArgumentException("Schedule clock is required.");
        this.scheduleClock = scheduleClock;
    }

    public long currentTimeMillis() { return scheduleClock.getAsLong(); }

    public synchronized void saveStation(Station station) {
        validateStation(station);
        stations.put(station.getId(), copyStation(station));
    }

    public Optional<Station> findStationById(String stationId) {
        if (stationId == null) {
            return Optional.empty();
        }
        Station found = stations.get(stationId);
        return found == null ? Optional.<Station>empty() : Optional.of(copyStation(found));
    }

    public synchronized boolean removeStation(String stationId) {
        if (stationId == null || !stations.containsKey(stationId) || isStationReferenced(stationId)
                || isStationUsedByScheduledTrip(stationId)) {
            return false;
        }
        return stations.remove(stationId) != null;
    }

    public synchronized Optional<Station> updateStation(String id, String name, double x, double y) {
        if (id == null || !stations.containsKey(id)) return Optional.empty();
        validateStation(new Station(id, name, x, y));
        Station updated = stations.computeIfPresent(id, (key, current) -> new Station(id, name, x, y));
        return updated == null ? Optional.<Station>empty() : Optional.of(copyStation(updated));
    }

    public List<Station> findAllStations() {
        List<Station> result = new ArrayList<Station>();
        for (Station s : stations.values()) {
            result.add(copyStation(s));
        }
        Collections.sort(result, new Comparator<Station>() {
            @Override
            public int compare(Station a, Station b) {
                return a.getId().compareTo(b.getId());
            }
        });
        return result;
    }

    public synchronized void saveLine(Line line) {
        validateLine(line);
        validateExistingBusTargets(line.getId(), line.getStationIds());
        validateScheduledTripsForLine(line);
        lines.put(line.getId(), copyLine(line));
    }

    public Optional<Line> findLineById(String lineId) {
        if (lineId == null) {
            return Optional.empty();
        }
        Line found = lines.get(lineId);
        return found == null ? Optional.<Line>empty() : Optional.of(copyLine(found));
    }

    public synchronized boolean removeLine(String lineId) {
        if (lineId != null && isLineUsedByScheduledTrip(lineId)) {
            throw new IllegalArgumentException("La ligne " + lineId + " est utilisée par une course planifiée. Supprimez ou modifiez d'abord cette course.");
        }
        if (lineId == null || !lines.containsKey(lineId) || isLineAssigned(lineId)) {
            return false;
        }
        return lines.remove(lineId) != null;
    }

    public synchronized Optional<Line> updateLine(String id, String name, String colorHex, List<String> stationIds) {
        if (id == null || !lines.containsKey(id)) return Optional.empty();
        Line candidate = new Line(id, name, colorHex, stationIds);
        validateLine(candidate);
        validateExistingBusTargets(id, candidate.getStationIds());
        validateScheduledTripsForLine(candidate);
        Line updated = lines.computeIfPresent(id, (key, current) -> new Line(id, name, colorHex, stationIds));
        return updated == null ? Optional.<Line>empty() : Optional.of(copyLine(updated));
    }

    public boolean acknowledgeAlert(String alertId) {
        if (alertId == null) {
            return false;
        }
        Alert updated = alerts.computeIfPresent(alertId, (id, current) -> {
            Alert next = copyAlert(current);
            next.setAcknowledged(true);
            return next;
        });
        return updated != null;
    }

    public List<Line> findAllLines() {
        List<Line> result = new ArrayList<Line>();
        for (Line l : lines.values()) {
            result.add(copyLine(l));
        }
        Collections.sort(result, new Comparator<Line>() {
            @Override
            public int compare(Line a, Line b) {
                return a.getId().compareTo(b.getId());
            }
        });
        return result;
    }

    public synchronized void saveBus(Bus bus) {
        validateBusRelation(bus);
        validateBusLineForScheduledTrips(bus.getId(), bus.getLineId());
        buses.put(bus.getId(), copyBus(bus));
        lastAcceptedTelemetries.remove(bus.getId());
    }

    public Optional<Bus> findBusById(String busId) {
        if (busId == null) {
            return Optional.empty();
        }
        Bus found = buses.get(busId);
        return found == null ? Optional.<Bus>empty() : Optional.of(copyBus(found));
    }

    public synchronized boolean removeBus(String busId) {
        if (isBusAssignedToScheduledTrip(busId)) {
            throw new IllegalArgumentException("Le bus " + busId + " est affecté à une course planifiée. Supprimez ou modifiez d'abord cette course.");
        }
        if (busId == null || buses.remove(busId) == null) return false;
        lastAcceptedTelemetries.remove(busId);
        return true;
    }

    public synchronized Optional<Bus> updateBusDetails(String id, String plateNumber, String lineId) {
        if (id == null || lineId == null || !lines.containsKey(lineId)) return Optional.empty();
        validateBusLineForScheduledTrips(id, lineId);
        Bus updated = buses.computeIfPresent(id, (key, current) -> {
            validateTargetStation(lineId, current.getTargetStationId());
            Bus next = copyBus(current); next.setPlateNumber(plateNumber); next.setLineId(lineId);
            next.setLastUpdated(System.currentTimeMillis()); return next;
        });
        return updated == null ? Optional.<Bus>empty() : Optional.of(copyBus(updated));
    }

    public List<Bus> findAllBuses() {
        List<Bus> result = new ArrayList<Bus>();
        for (Bus b : buses.values()) {
            result.add(copyBus(b));
        }
        Collections.sort(result, new Comparator<Bus>() {
            @Override
            public int compare(Bus a, Bus b) {
                return a.getId().compareTo(b.getId());
            }
        });
        return result;
    }

    public List<Bus> findBusesByLine(String lineId) {
        if (lineId == null) {
            return Collections.emptyList();
        }
        List<Bus> result = new ArrayList<Bus>();
        for (Bus b : buses.values()) {
            if (lineId.equals(b.getLineId())) {
                result.add(copyBus(b));
            }
        }
        Collections.sort(result, new Comparator<Bus>() {
            @Override
            public int compare(Bus a, Bus b) {
                return a.getId().compareTo(b.getId());
            }
        });
        return result;
    }

    public synchronized Optional<Bus> assignBusToLine(String busId, String lineId) {
        if (busId == null || lineId == null || !lines.containsKey(lineId)) {
            return Optional.empty();
        }
        validateBusLineForScheduledTrips(busId, lineId);
        Bus updated = buses.computeIfPresent(busId, (id, current) -> {
            validateTargetStation(lineId, current.getTargetStationId());
            Bus next = copyBus(current);
            next.setLineId(lineId);
            next.setLastUpdated(System.currentTimeMillis());
            return next;
        });
        return updated == null ? Optional.<Bus>empty() : Optional.of(copyBus(updated));
    }

    /**
     * Met a jour de maniere atomique la position et l'etat d'un bus existant.
     */
    public synchronized Optional<Bus> applyTelemetry(BusTelemetry telemetry, TcpMessageType messageType) {
        if (telemetry == null || telemetry.getBusId() == null || messageType == null) {
            return Optional.empty();
        }
        Bus current = buses.get(telemetry.getBusId());
        if (current == null) {
            return Optional.empty();
        }
        if (telemetry.getTimestamp() <= current.getLastUpdated()) {
            AcceptedTelemetry accepted = lastAcceptedTelemetries.get(telemetry.getBusId());
            if (telemetry.getTimestamp() == current.getLastUpdated() && accepted != null
                    && accepted.matches(telemetry, messageType, current)) {
                return Optional.of(copyBus(current));
            }
            return Optional.empty();
        }
        MotionMode motionMode = null;
        if (messageType == TcpMessageType.TELEMETRY) {
            try {
                motionMode = MotionMode.fromWireValue(telemetry.getMotionMode());
                if (motionMode != null) motionMode.validateTripId(telemetry.getTripId());
                validateMotionModeAssignment(current, telemetry, motionMode);
            } catch (IllegalArgumentException rejected) {
                return Optional.empty();
            }
        }
        BusState resultingStatus = telemetry.getStatus() == null ? current.getStatus() : telemetry.getStatus();
        if (messageType == TcpMessageType.TELEMETRY && isStationaryStatus(resultingStatus)) {
            String reportedTarget = telemetry.getTargetStationId();
            if (!same(current.getLineId(), telemetry.getLineId())
                    || !samePosition(current, telemetry)
                    || (reportedTarget != null && !same(current.getTargetStationId(), reportedTarget))
                    || !Double.isFinite(telemetry.getSpeedKmh())
                    || telemetry.getSpeedKmh() < 0.0
                    || telemetry.getSpeedKmh() > 0.01) {
                return Optional.empty();
            }
            return applyStatusOnly(current, telemetry, messageType);
        }
        ScheduledRunUpdate scheduledRunUpdate = null;
        if (messageType == TcpMessageType.TELEMETRY) {
            Line line = lines.get(telemetry.getLineId());
            String targetStationId = telemetry.getTargetStationId() == null
                    ? current.getTargetStationId() : telemetry.getTargetStationId();
            if (line == null || !isTargetOnLine(line, targetStationId)) {
                return Optional.empty();
            }
            List<NetworkGeometry.RoutePoint> route = new ArrayList<NetworkGeometry.RoutePoint>();
            for (String stationId : line.getStationIds()) {
                Station station = stations.get(stationId);
                if (station == null) return Optional.empty();
                route.add(new NetworkGeometry.RoutePoint(stationId, station.getX(), station.getY()));
            }
            if (!NetworkGeometry.isOnTargetSegment(telemetry.getX(), telemetry.getY(), route,
                    targetStationId, 1.0)) {
                return Optional.empty();
            }
            if (!current.getLineId().equals(telemetry.getLineId())
                    && isBusAssignedToScheduledTrip(current.getId())) return Optional.empty();
            if (motionMode == null || motionMode == MotionMode.SCHEDULED_TRIP) {
                try {
                    scheduledRunUpdate = validateScheduledTelemetry(current, telemetry, line);
                } catch (IllegalArgumentException rejected) {
                    return Optional.empty();
                }
            }
        }
        Bus next = copyBus(current);
        if (messageType == TcpMessageType.TELEMETRY) {
            next.setLineId(telemetry.getLineId());
            next.setX(telemetry.getX());
            next.setY(telemetry.getY());
            next.setSpeedKmh(telemetry.getSpeedKmh());
            if (telemetry.getTargetStationId() != null) {
                next.setTargetStationId(telemetry.getTargetStationId());
            }
        }
        if (telemetry.getStatus() != null) {
            next.setStatus(telemetry.getStatus());
        }
        next.setLastUpdated(telemetry.getTimestamp());
        buses.put(telemetry.getBusId(), next);
        if (scheduledRunUpdate != null) {
            if (scheduledRunUpdate.completed) {
                activeScheduledTripsByBus.remove(telemetry.getBusId());
                completedScheduledTripIds.add(scheduledRunUpdate.tripId);
            } else {
                activeScheduledTripsByBus.put(telemetry.getBusId(), scheduledRunUpdate.run);
            }
        }
        rememberAcceptedTelemetry(telemetry, messageType, next);
        return Optional.of(copyBus(next));
    }

    private Optional<Bus> applyStatusOnly(Bus current, BusTelemetry telemetry, TcpMessageType messageType) {
        Bus next = copyBus(current);
        if (telemetry.getStatus() != null) next.setStatus(telemetry.getStatus());
        next.setSpeedKmh(telemetry.getSpeedKmh());
        next.setLastUpdated(telemetry.getTimestamp());
        buses.put(current.getId(), next);
        rememberAcceptedTelemetry(telemetry, messageType, next);
        return Optional.of(copyBus(next));
    }

    private void rememberAcceptedTelemetry(BusTelemetry telemetry, TcpMessageType messageType, Bus result) {
        lastAcceptedTelemetries.put(telemetry.getBusId(), new AcceptedTelemetry(telemetry, messageType, result));
    }

    private static boolean isStationaryStatus(BusState status) {
        return status == BusState.EN_PANNE || status == BusState.HORS_LIGNE;
    }

    private void validateMotionModeAssignment(Bus current, BusTelemetry telemetry, MotionMode motionMode) {
        String tripId = telemetry.getTripId();
        if (motionMode == MotionMode.SCHEDULED_TRIP) {
            ScheduledTrip trip = scheduledTrips.get(tripId);
            if (trip == null || !current.getId().equals(trip.getBusId())
                    || !current.getLineId().equals(trip.getLineId())
                    || !trip.getLineId().equals(telemetry.getLineId())) {
                throw new IllegalArgumentException("SCHEDULED_TRIP doit correspondre au tripId, au bus et à la ligne affectés.");
            }
            return;
        }

        if (motionMode == MotionMode.UNSCHEDULED && isBusAssignedToScheduledTrip(current.getId())) {
            throw new IllegalArgumentException("UNSCHEDULED est réservé aux bus sans course planifiée affectée.");
        }
        if (motionMode == MotionMode.REPOSITIONING) {
            if (!isBusAssignedToScheduledTrip(current.getId())) {
                throw new IllegalArgumentException("REPOSITIONING est réservé aux bus ayant une course planifiée affectée.");
            }
            if (activeScheduledTripsByBus.containsKey(current.getId())) {
                throw new IllegalArgumentException("Un bus ne peut pas se repositionner pendant une course active.");
            }
            long now = scheduleClock.getAsLong();
            boolean hasUpcomingTrip = false;
            for (ScheduledTrip trip : scheduledTrips.values()) {
                if (current.getId().equals(trip.getBusId())) {
                    if (withinPlannedWindow(trip, now)) {
                        throw new IllegalArgumentException("Un repositionnement est interdit pendant la période de la course "
                                + trip.getTripId() + ".");
                    }
                    if (trip.getDepartureAt().toEpochMilli() > now) hasUpcomingTrip = true;
                }
            }
            if (!hasUpcomingTrip) {
                throw new IllegalArgumentException("REPOSITIONING exige une prochaine course affectée encore à venir.");
            }
            return;
        }

        if (motionMode == null && (tripId == null || tripId.trim().isEmpty())
                && isBusAssignedToScheduledTrip(current.getId())
                && (!samePosition(current, telemetry)
                || !same(current.getTargetStationId(), telemetry.getTargetStationId()))) {
            throw new IllegalArgumentException("Une progression d'un bus affecté exige motionMode et un tripId commercial valide.");
        }
    }

    public synchronized Optional<Bus> updateBusStatus(String busId, BusState status) {
        if (busId == null || status == null) {
            return Optional.empty();
        }
        Bus updated = buses.computeIfPresent(busId, (id, current) -> {
            Bus next = copyBus(current);
            next.setStatus(status);
            next.setLastUpdated(System.currentTimeMillis());
            return next;
        });
        return updated == null ? Optional.<Bus>empty() : Optional.of(copyBus(updated));
    }

    /** Passe un bus hors ligne uniquement si sa derniere telemetrie est anterieure a la limite. */
    public synchronized Optional<Bus> markBusOfflineIfStale(String busId, long staleBeforeTimestamp) {
        if (busId == null) {
            return Optional.empty();
        }
        Bus current = buses.get(busId);
        if (current == null || current.getLastUpdated() >= staleBeforeTimestamp
                || current.getStatus() == BusState.HORS_LIGNE) {
            return Optional.empty();
        }
        Bus updated = copyBus(current);
        updated.setStatus(BusState.HORS_LIGNE);
        buses.put(busId, updated);
        return Optional.of(copyBus(updated));
    }

    public void saveAlert(Alert alert) {
        validateId(alert == null ? null : alert.getId(), "Alert");
        alerts.put(alert.getId(), copyAlert(alert));
    }

    public List<Alert> findAllAlerts() {
        List<Alert> result = new ArrayList<Alert>();
        for (Alert alert : alerts.values()) {
            result.add(copyAlert(alert));
        }
        return result;
    }

    public void saveIncident(Incident incident) {
        validateId(incident == null ? null : incident.getId(), "Incident");
        incidents.put(incident.getId(), copyIncident(incident));
    }

    public boolean resolveIncident(String incidentId) {
        if (incidentId == null) return false;
        Incident updated = incidents.computeIfPresent(incidentId, (id, current) -> {
            Incident next = copyIncident(current);
            if (!next.isResolved()) { next.setResolved(true); next.setResolvedAt(System.currentTimeMillis()); }
            return next;
        });
        return updated != null;
    }

    public List<Incident> findAllIncidents() {
        List<Incident> result = new ArrayList<Incident>();
        for (Incident incident : incidents.values()) {
            result.add(copyIncident(incident));
        }
        return result;
    }

    public synchronized void createScheduledTrip(ScheduledTrip trip) {
        validateScheduledTrip(trip);
        if (scheduledTrips.containsKey(trip.getTripId())) {
            throw new IllegalArgumentException("Une course avec cet identifiant existe déjà : " + trip.getTripId());
        }
        validateNoBusTripOverlap(trip, null);
        scheduledTrips.put(trip.getTripId(), trip);
    }

    public synchronized Optional<ScheduledTrip> updateScheduledTrip(ScheduledTrip trip) {
        if (trip == null || !scheduledTrips.containsKey(trip.getTripId())) return Optional.empty();
        if (isScheduledTripActive(trip.getTripId())) {
            throw new IllegalArgumentException("La course " + trip.getTripId() + " est en cours et ne peut pas être modifiée.");
        }
        validateScheduledTrip(trip);
        validateNoBusTripOverlap(trip, trip.getTripId());
        scheduledTrips.put(trip.getTripId(), trip);
        return Optional.of(trip);
    }

    public List<ScheduledTrip> findAllScheduledTrips() {
        List<ScheduledTrip> result = new ArrayList<ScheduledTrip>(scheduledTrips.values());
        Collections.sort(result, new Comparator<ScheduledTrip>() {
            @Override public int compare(ScheduledTrip a, ScheduledTrip b) {
                int time = a.getDepartureAt().compareTo(b.getDepartureAt());
                return time != 0 ? time : a.getTripId().compareTo(b.getTripId());
            }
        });
        return result;
    }

    /** Snapshot of the active scheduled run and bus state used for exact passenger ETA matching. */
    public synchronized Optional<ScheduledTripProgress> findActiveScheduledTripProgress(String busId) {
        if (busId == null) return Optional.empty();
        TripRun run = activeScheduledTripsByBus.get(busId);
        ScheduledTrip trip = run == null ? null : scheduledTrips.get(run.tripId);
        Bus bus = buses.get(busId);
        if (run == null || trip == null || bus == null) return Optional.empty();
        return Optional.of(new ScheduledTripProgress(trip, run.nextTargetIndex, copyBus(bus)));
    }

    public synchronized boolean isScheduledTripCompleted(String tripId) {
        return tripId != null && completedScheduledTripIds.contains(tripId);
    }

    public synchronized boolean removeScheduledTrip(String tripId) {
        if (isScheduledTripActive(tripId)) {
            throw new IllegalArgumentException("La course " + tripId + " est en cours et ne peut pas être supprimée.");
        }
        return tripId != null && scheduledTrips.remove(tripId) != null;
    }

    private ScheduledRunUpdate validateScheduledTelemetry(Bus current, BusTelemetry telemetry, Line line) {
        String tripId = telemetry.getTripId();
        if (tripId == null || tripId.trim().isEmpty()) {
            TripRun active = activeScheduledTripsByBus.get(current.getId());
            boolean positionChanged = !samePosition(current, telemetry)
                    || !same(current.getTargetStationId(), telemetry.getTargetStationId());
            if (active != null && positionChanged) {
                throw new IllegalArgumentException("Une télémétrie de progression doit identifier la course active " + active.tripId + ".");
            }
            if (positionChanged) {
                long now = scheduleClock.getAsLong();
                for (ScheduledTrip trip : scheduledTrips.values()) {
                    if (current.getId().equals(trip.getBusId()) && withinPlannedWindow(trip, now)) {
                        throw new IllegalArgumentException("Le bus " + current.getId() + " doit transmettre le tripId "
                                + trip.getTripId() + " pendant cette course planifiée.");
                    }
                }
            }
            return null;
        }

        ScheduledTrip trip = scheduledTrips.get(tripId);
        if (trip == null || !current.getId().equals(trip.getBusId())
                || !trip.getLineId().equals(current.getLineId())
                || !trip.getLineId().equals(telemetry.getLineId())
                || !trip.getLineId().equals(line.getId())) {
            throw new IllegalArgumentException("Le tripId ne correspond pas exactement au bus et à sa ligne affectés.");
        }

        List<com.citymove.common.model.ScheduledStop> stops = trip.getStops();
        int lastIndex = stops.size() - 1;
        String finalStationId = stops.get(lastIndex).getStationId();
        if (completedScheduledTripIds.contains(tripId)) {
            if (!finalStationId.equals(telemetry.getTargetStationId()) || telemetry.getSpeedKmh() > 0.01
                    || !nearStation(telemetry.getX(), telemetry.getY(), finalStationId)) {
                throw new IllegalArgumentException("La course " + tripId + " est déjà terminée.");
            }
            return new ScheduledRunUpdate(tripId, null, true);
        }

        TripRun run = activeScheduledTripsByBus.get(current.getId());
        if (run != null && !run.tripId.equals(tripId)) {
            throw new IllegalArgumentException("Le bus exécute déjà la course " + run.tripId + ".");
        }
        long now = scheduleClock.getAsLong();
        if (run == null) {
            long latestStart = trip.getDepartureAt().toEpochMilli() + 5000L;
            if (now < trip.getDepartureAt().toEpochMilli() || now > latestStart) {
                throw new IllegalArgumentException("La course " + tripId + " est en attente ou manquée; elle ne peut pas démarrer tardivement.");
            }
            String firstTarget = stops.get(1).getStationId();
            if (!firstTarget.equals(telemetry.getTargetStationId())
                    || !nearStation(telemetry.getX(), telemetry.getY(), stops.get(0).getStationId())) {
                throw new IllegalArgumentException("Le bus doit être à la station de départ avant de commencer la course " + tripId + ".");
            }
            run = new TripRun(tripId, 1);
        }

        int targetIndex = scheduledStopIndex(stops, telemetry.getTargetStationId());
        if (targetIndex < run.nextTargetIndex || targetIndex > lastIndex) {
            throw new IllegalArgumentException("La progression des stations de la course " + tripId + " doit rester dans l'ordre.");
        }
        boolean completed = targetIndex == lastIndex && telemetry.getSpeedKmh() <= 0.01
                && nearStation(telemetry.getX(), telemetry.getY(), finalStationId);
        return new ScheduledRunUpdate(tripId, new TripRun(tripId, targetIndex), completed);
    }

    private static int scheduledStopIndex(List<com.citymove.common.model.ScheduledStop> stops, String stationId) {
        if (stationId == null) return -1;
        for (int i = 0; i < stops.size(); i++) if (stationId.equals(stops.get(i).getStationId())) return i;
        return -1;
    }

    private boolean nearStation(double x, double y, String stationId) {
        Station station = stations.get(stationId);
        return station != null && NetworkGeometry.distance(x, y, station.getX(), station.getY()) <= 1.0;
    }

    private static boolean samePosition(Bus bus, BusTelemetry telemetry) {
        return Double.compare(bus.getX(), telemetry.getX()) == 0
                && Double.compare(bus.getY(), telemetry.getY()) == 0;
    }

    private static boolean same(String a, String b) { return a == null ? b == null : a.equals(b); }

    private static boolean withinPlannedWindow(ScheduledTrip trip, long now) {
        Instant end = trip.getStops().get(trip.getStops().size() - 1).getPlannedArrivalAt();
        return now >= trip.getDepartureAt().toEpochMilli() && now <= end.toEpochMilli();
    }

    private boolean isScheduledTripActive(String tripId) {
        if (tripId == null) return false;
        for (TripRun run : activeScheduledTripsByBus.values()) if (tripId.equals(run.tripId)) return true;
        return false;
    }

    private static final class TripRun {
        final String tripId;
        final int nextTargetIndex;
        TripRun(String tripId, int nextTargetIndex) { this.tripId = tripId; this.nextTargetIndex = nextTargetIndex; }
    }

    public static final class ScheduledTripProgress {
        private final ScheduledTrip trip;
        private final int nextTargetIndex;
        private final Bus bus;

        private ScheduledTripProgress(ScheduledTrip trip, int nextTargetIndex, Bus bus) {
            this.trip = trip;
            this.nextTargetIndex = nextTargetIndex;
            this.bus = bus;
        }

        public ScheduledTrip getTrip() { return trip; }
        public int getNextTargetIndex() { return nextTargetIndex; }
        public Bus getBus() { return copyBus(bus); }
    }

    private static final class ScheduledRunUpdate {
        final String tripId;
        final TripRun run;
        final boolean completed;
        ScheduledRunUpdate(String tripId, TripRun run, boolean completed) {
            this.tripId = tripId; this.run = run; this.completed = completed;
        }
    }

    public boolean isEmpty() {
        return buses.isEmpty() && lines.isEmpty() && stations.isEmpty();
    }

    private static void validateId(String id, String entityName) {
        if (id == null || id.trim().isEmpty()) {
            throw new IllegalArgumentException(entityName + " id obligatoire.");
        }
    }

    private void validateStation(Station station) {
        if (station == null) throw new IllegalArgumentException("Station obligatoire.");
        validateId(station.getId(), "Station");
        requireText(station.getName(), "Nom de station obligatoire.");
        if (!Double.isFinite(station.getX()) || !Double.isFinite(station.getY())) {
            throw new IllegalArgumentException("Les coordonnées de la station doivent être finies.");
        }
    }

    private void validateLine(Line line) {
        if (line == null) throw new IllegalArgumentException("Ligne obligatoire.");
        validateId(line.getId(), "Line");
        requireText(line.getName(), "Nom de ligne obligatoire.");
        List<String> stationIds = line.getStationIds();
        if (stationIds.isEmpty()) throw new IllegalArgumentException("Une ligne doit contenir au moins une station.");
        for (String stationId : stationIds) {
            if (stationId == null || !stations.containsKey(stationId)) {
                throw new IllegalArgumentException("Station introuvable pour la ligne : " + stationId);
            }
        }
    }

    private void validateScheduledTrip(ScheduledTrip trip) {
        if (trip == null) throw new IllegalArgumentException("Course planifiée obligatoire.");
        if (trip.getStops().size() < 2) {
            throw new IllegalArgumentException("La course " + trip.getTripId()
                    + " doit comporter au moins deux stations distinctes.");
        }
        Line line = lines.get(trip.getLineId());
        if (line == null) throw new IllegalArgumentException("Ligne introuvable pour la course : " + trip.getLineId());
        trip.validateAgainst(line);
        if (trip.isAssigned()) {
            Bus bus = buses.get(trip.getBusId());
            if (bus == null) throw new IllegalArgumentException("Bus introuvable pour la course : " + trip.getBusId());
            if (!trip.getLineId().equals(bus.getLineId())) {
                throw new IllegalArgumentException("Le bus " + bus.getId() + " n'appartient pas à la ligne " + trip.getLineId() + ".");
            }
        }
    }

    private void validateNoBusTripOverlap(ScheduledTrip candidate, String replacingTripId) {
        if (!candidate.isAssigned()) return;
        Instant candidateStart = candidate.getDepartureAt();
        Instant candidateEnd = candidate.getStops().get(candidate.getStops().size() - 1).getPlannedArrivalAt();
        for (ScheduledTrip existing : scheduledTrips.values()) {
            if (existing.getTripId().equals(replacingTripId) || !candidate.getBusId().equals(existing.getBusId())) continue;
            Instant existingStart = existing.getDepartureAt();
            Instant existingEnd = existing.getStops().get(existing.getStops().size() - 1).getPlannedArrivalAt();
            if (candidateStart.isBefore(existingEnd) && existingStart.isBefore(candidateEnd)) {
                throw new IllegalArgumentException("Le bus " + candidate.getBusId() + " est déjà affecté à la course "
                        + existing.getTripId() + " pendant cette période.");
            }
        }
    }

    private void validateScheduledTripsForLine(Line candidate) {
        for (ScheduledTrip trip : scheduledTrips.values()) {
            if (candidate.getId().equals(trip.getLineId())) {
                try {
                    trip.validateAgainst(candidate);
                } catch (IllegalArgumentException ex) {
                    throw new IllegalArgumentException("La modification de la ligne invaliderait la course "
                            + trip.getTripId() + " : " + ex.getMessage(), ex);
                }
            }
        }
    }

    private void validateBusLineForScheduledTrips(String busId, String newLineId) {
        for (ScheduledTrip trip : scheduledTrips.values()) {
            if (busId != null && busId.equals(trip.getBusId()) && !trip.getLineId().equals(newLineId)) {
                throw new IllegalArgumentException("Le bus " + busId + " est affecté à la course " + trip.getTripId()
                        + " sur la ligne " + trip.getLineId() + ". Modifiez d'abord cette course.");
            }
        }
    }

    private boolean isBusAssignedToScheduledTrip(String busId) {
        if (busId == null) return false;
        for (ScheduledTrip trip : scheduledTrips.values()) if (busId.equals(trip.getBusId())) return true;
        return false;
    }

    private boolean isLineUsedByScheduledTrip(String lineId) {
        for (ScheduledTrip trip : scheduledTrips.values()) if (lineId.equals(trip.getLineId())) return true;
        return false;
    }

    private boolean isStationUsedByScheduledTrip(String stationId) {
        for (ScheduledTrip trip : scheduledTrips.values()) {
            for (com.citymove.common.model.ScheduledStop stop : trip.getStops()) {
                if (stationId.equals(stop.getStationId())) return true;
            }
        }
        return false;
    }

    private void validateBusRelation(Bus bus) {
        if (bus == null) throw new IllegalArgumentException("Bus obligatoire.");
        validateId(bus.getId(), "Bus");
        String lineId = bus.getLineId();
        Line line = lineId == null ? null : lines.get(lineId);
        if (line == null) throw new IllegalArgumentException("Ligne introuvable pour le bus : " + lineId);
        validateTargetStation(line, bus.getTargetStationId());
    }

    private void validateTargetStation(String lineId, String stationId) {
        Line line = lines.get(lineId);
        if (line == null) throw new IllegalArgumentException("Ligne introuvable : " + lineId);
        validateTargetStation(line, stationId);
    }

    private void validateTargetStation(Line line, String stationId) {
        if (stationId == null || stationId.trim().isEmpty()) return;
        if (!stations.containsKey(stationId) || !line.getStationIds().contains(stationId)) {
            throw new IllegalArgumentException("La station cible doit exister sur la ligne " + line.getId() + " : " + stationId);
        }
    }

    private static boolean isTargetOnLine(Line line, String stationId) {
        return stationId == null || stationId.trim().isEmpty()
                || line.getStationIds().contains(stationId);
    }

    private void validateExistingBusTargets(String lineId, List<String> stationIds) {
        for (Bus bus : buses.values()) {
            String target = bus.getTargetStationId();
            if (lineId.equals(bus.getLineId()) && target != null && !target.trim().isEmpty()
                    && !stationIds.contains(target)) {
                throw new IllegalArgumentException("La modification de la ligne rend invalide la station cible du bus " + bus.getId());
            }
        }
    }

    private boolean isStationReferenced(String stationId) {
        for (Line line : lines.values()) {
            if (line.getStationIds().contains(stationId)) return true;
        }
        for (Bus bus : buses.values()) {
            if (stationId.equals(bus.getTargetStationId())) return true;
        }
        return false;
    }

    private boolean isLineAssigned(String lineId) {
        for (Bus bus : buses.values()) {
            if (lineId.equals(bus.getLineId())) return true;
        }
        return false;
    }

    private static void requireText(String value, String message) {
        if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException(message);
    }

    private static Station copyStation(Station source) {
        return new Station(source.getId(), source.getName(), source.getX(), source.getY());
    }

    private static Line copyLine(Line source) {
        return new Line(source.getId(), source.getName(), source.getColorHex(), source.getStationIds());
    }

    private static Bus copyBus(Bus source) {
        return new Bus(
                source.getId(),
                source.getPlateNumber(),
                source.getLineId(),
                source.getCapacity(),
                source.getX(),
                source.getY(),
                source.getSpeedKmh(),
                source.getStatus(),
                source.getTargetStationId(),
                source.getLastUpdated()
        );
    }

    private static final class AcceptedTelemetry {
        private final BusTelemetry telemetry;
        private final TcpMessageType messageType;
        private final Bus result;

        private AcceptedTelemetry(BusTelemetry telemetry, TcpMessageType messageType, Bus result) {
            this.telemetry = copyTelemetry(telemetry);
            this.messageType = messageType;
            this.result = copyBus(result);
        }

        private boolean matches(BusTelemetry candidate, TcpMessageType candidateType, Bus current) {
            return messageType == candidateType
                    && sameTelemetry(telemetry, candidate)
                    && sameBus(result, current);
        }

        private static BusTelemetry copyTelemetry(BusTelemetry source) {
            BusTelemetry copy = new BusTelemetry(source.getBusId(), source.getTripId(), source.getLineId(),
                    source.getX(), source.getY(), source.getSpeedKmh(), source.getStatus(),
                    source.getTargetStationId(), source.getTimestamp());
            copy.setMotionMode(source.getMotionMode());
            return copy;
        }

        private static boolean sameTelemetry(BusTelemetry a, BusTelemetry b) {
            return same(a.getBusId(), b.getBusId()) && same(a.getTripId(), b.getTripId())
                    && same(a.getMotionMode(), b.getMotionMode()) && same(a.getLineId(), b.getLineId())
                    && Double.compare(a.getX(), b.getX()) == 0 && Double.compare(a.getY(), b.getY()) == 0
                    && Double.compare(a.getSpeedKmh(), b.getSpeedKmh()) == 0
                    && a.getStatus() == b.getStatus()
                    && same(a.getTargetStationId(), b.getTargetStationId())
                    && a.getTimestamp() == b.getTimestamp();
        }

        private static boolean sameBus(Bus a, Bus b) {
            return same(a.getId(), b.getId()) && same(a.getPlateNumber(), b.getPlateNumber())
                    && same(a.getLineId(), b.getLineId()) && a.getCapacity() == b.getCapacity()
                    && Double.compare(a.getX(), b.getX()) == 0 && Double.compare(a.getY(), b.getY()) == 0
                    && Double.compare(a.getSpeedKmh(), b.getSpeedKmh()) == 0
                    && a.getStatus() == b.getStatus()
                    && same(a.getTargetStationId(), b.getTargetStationId())
                    && a.getLastUpdated() == b.getLastUpdated();
        }
    }

    private static Alert copyAlert(Alert source) {
        return new Alert(source.getId(), source.getBusId(), source.getAlertType(), source.getSeverity(),
                source.getMessage(), source.getTimestamp(), source.isAcknowledged());
    }

    private static Incident copyIncident(Incident source) {
        return new Incident(source.getId(), source.getBusId(), source.getLineId(), source.getType(),
                source.getDescription(), source.getReportedAt(), source.isResolved(), source.getResolvedAt());
    }
}

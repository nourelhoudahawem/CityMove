package com.citymove.simulator;

import com.citymove.common.model.BusState;
import com.citymove.common.model.BusTelemetry;
import com.citymove.common.model.CityMoveNetworkDefinition;
import com.citymove.common.model.MotionMode;
import com.citymove.common.model.NetworkGeometry;
import com.citymove.common.protocol.TcpProtocol;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Etat mutable et synchronisé d'un bus simulé. */
public final class SimulatedBus {
    private static final long STATION_DWELL_MILLIS = 1200L;
    private final BusRoute route;
    private final List<ScheduledTripPlan> scheduledTrips;
    private final List<String> scheduleEvents = new ArrayList<String>();
    private double normalSpeedKmh;
    private int segmentIndex;
    private double progress;
    private long dwellRemainingMillis;
    private double x;
    private double y;
    private BusState status = BusState.EN_SERVICE;
    private boolean delayed;
    private boolean telemetryEnabled = true;
    private boolean scheduleAnnounced;
    private int scheduledTripIndex;
    private long waitUntilScheduledEndMillis;
    private SchedulePhase schedulePhase;

    SimulatedBus(BusRoute route, double normalSpeedKmh) {
        this(route, normalSpeedKmh, Collections.<ScheduledTripPlan>emptyList());
    }

    SimulatedBus(BusRoute route, double normalSpeedKmh, List<ScheduledTripPlan> plannedTrips) {
        this.route=route; this.normalSpeedKmh=normalSpeedKmh; this.segmentIndex=route.startIndex;
        double[] start=route.points[segmentIndex]; x=start[0]; y=start[1];
        List<ScheduledTripPlan> sorted = plannedTrips == null
                ? new ArrayList<ScheduledTripPlan>() : new ArrayList<ScheduledTripPlan>(plannedTrips);
        Collections.sort(sorted, new Comparator<ScheduledTripPlan>() {
            @Override public int compare(ScheduledTripPlan a, ScheduledTripPlan b) {
                int time = Long.compare(a.departureAtMillis, b.departureAtMillis);
                return time != 0 ? time : a.tripId.compareTo(b.tripId);
            }
        });
        for (ScheduledTripPlan trip : sorted) trip.validateAgainst(route);
        scheduledTrips=Collections.unmodifiableList(sorted);
        schedulePhase=scheduledTrips.isEmpty()?SchedulePhase.UNSCHEDULED:
                (segmentIndex==0?SchedulePhase.WAITING:SchedulePhase.REPOSITIONING);
    }

    private SimulatedBus(SimulatedBus source) {
        route = source.route;
        scheduledTrips = source.scheduledTrips;
        scheduleEvents.addAll(source.scheduleEvents);
        normalSpeedKmh = source.normalSpeedKmh;
        segmentIndex = source.segmentIndex;
        progress = source.progress;
        dwellRemainingMillis = source.dwellRemainingMillis;
        x = source.x;
        y = source.y;
        status = source.status;
        delayed = source.delayed;
        telemetryEnabled = source.telemetryEnabled;
        scheduleAnnounced = source.scheduleAnnounced;
        scheduledTripIndex = source.scheduledTripIndex;
        waitUntilScheduledEndMillis = source.waitUntilScheduledEndMillis;
        schedulePhase = source.schedulePhase;
    }

    /** Calculates a provisional tick without changing the state confirmed so far. */
    synchronized Step prepareStep(long elapsedMillis, long nowMillis) {
        SimulatedBus candidate = new SimulatedBus(this);
        candidate.advance(elapsedMillis, nowMillis);
        return new Step(this, candidate, candidate.telemetry());
    }

    /** Commits movement and schedule state from an acknowledged candidate, preserving live controls. */
    synchronized void commit(Step step) {
        if (step == null || step.owner != this || step.resolved) {
            throw new IllegalArgumentException("L'étape de simulation est invalide ou déjà résolue.");
        }
        SimulatedBus candidate = step.candidate;
        segmentIndex = candidate.segmentIndex;
        progress = candidate.progress;
        dwellRemainingMillis = candidate.dwellRemainingMillis;
        x = candidate.x;
        y = candidate.y;
        scheduleEvents.clear();
        scheduleEvents.addAll(candidate.scheduleEvents);
        scheduleAnnounced = candidate.scheduleAnnounced;
        scheduledTripIndex = candidate.scheduledTripIndex;
        waitUntilScheduledEndMillis = candidate.waitUntilScheduledEndMillis;
        schedulePhase = candidate.schedulePhase;
        step.resolved = true;
    }

    static final class Step {
        private final SimulatedBus owner;
        private final SimulatedBus candidate;
        private final BusTelemetry telemetry;
        private boolean resolved;

        private Step(SimulatedBus owner, SimulatedBus candidate, BusTelemetry telemetry) {
            this.owner = owner;
            this.candidate = candidate;
            this.telemetry = telemetry;
        }

        BusTelemetry telemetry() { return telemetry; }
    }

    public synchronized void advance(long elapsedMillis) {
        advance(elapsedMillis, System.currentTimeMillis());
    }

    synchronized void advance(long elapsedMillis, long nowMillis) {
        if (elapsedMillis <= 0L) return;
        if (scheduledTrips.isEmpty()) {
            advanceCyclic(elapsedMillis);
            return;
        }
        if (status == BusState.EN_PANNE || status == BusState.HORS_LIGNE) return;
        advanceScheduled(elapsedMillis, nowMillis);
    }

    private void advanceCyclic(long elapsedMillis) {
        if (status == BusState.EN_PANNE || status == BusState.HORS_LIGNE || elapsedMillis <= 0L) return;
        double remainingMillis = elapsedMillis;
        while (remainingMillis > 0.0) {
            remainingMillis = consumeDwell(remainingMillis);
            if (remainingMillis <= 0.0) break;
            double effectiveSpeed = effectiveSpeedKmh();
            if (effectiveSpeed <= 0.0) break;
            int next = (segmentIndex + 1) % route.points.length;
            double[] start = route.points[segmentIndex], end = route.points[next];
            double length = NetworkGeometry.distance(start[0], start[1], end[0], end[1]);
            if (length <= 1.0e-9) {
                segmentIndex = next; progress = 0.0; x = end[0]; y = end[1];
                dwellRemainingMillis = STATION_DWELL_MILLIS;
                continue;
            }
            double distanceRemaining = (1.0 - progress) * length;
            double unitsPerMillis = effectiveSpeed * CityMoveNetworkDefinition.MAP_UNITS_PER_KILOMETRE / 3600000.0;
            double travelMillis = distanceRemaining / unitsPerMillis;
            if (remainingMillis + 1.0e-9 >= travelMillis) {
                remainingMillis -= travelMillis; segmentIndex = next; progress = 0.0;
                x = end[0]; y = end[1]; dwellRemainingMillis = STATION_DWELL_MILLIS;
            } else {
                progress += remainingMillis * unitsPerMillis / length;
                NetworkGeometry.Point position = NetworkGeometry.interpolate(start[0], start[1], end[0], end[1], progress);
                x = position.x; y = position.y; remainingMillis = 0.0;
            }
        }
    }

    private void advanceScheduled(long elapsedMillis, long nowMillis) {
        double remaining = elapsedMillis;
        while (remaining > 0.0 && scheduledTripIndex < scheduledTrips.size()) {
            ScheduledTripPlan trip = scheduledTrips.get(scheduledTripIndex);
            if (schedulePhase == SchedulePhase.FINAL_PENDING_ACK || schedulePhase == SchedulePhase.COMPLETE) return;

            if (schedulePhase == SchedulePhase.AFTER_TRIP_WAIT) {
                if (nowMillis < waitUntilScheduledEndMillis) return;
                schedulePhase = SchedulePhase.REPOSITIONING;
                scheduleAnnounced = false;
                continue;
            }

            if (schedulePhase == SchedulePhase.REPOSITIONING_ARRIVED) {
                schedulePhase = SchedulePhase.WAITING;
                scheduleAnnounced = false;
            }

            if (schedulePhase != SchedulePhase.ACTIVE
                    && nowMillis > trip.departureAtMillis + ScheduledTripPlan.START_GRACE_MILLIS) {
                emitScheduleEvent("COURSE_MISSED", trip.tripId,
                        "Départ dépassé; course manquée, horaires conservés.");
                scheduledTripIndex++;
                if (scheduledTripIndex >= scheduledTrips.size()) {
                    schedulePhase = SchedulePhase.COMPLETE;
                    return;
                }
                schedulePhase = repositionPhase();
                scheduleAnnounced = false;
                continue;
            }

            if (schedulePhase != SchedulePhase.ACTIVE && segmentIndex != 0) {
                schedulePhase = SchedulePhase.REPOSITIONING;
                announceSchedulePhase(trip);
                remaining = advanceToStation(remaining, 0);
                if (segmentIndex != 0) return;
                schedulePhase = SchedulePhase.REPOSITIONING_ARRIVED;
                scheduleAnnounced = false;
                return;
            }

            if (nowMillis < trip.departureAtMillis) {
                schedulePhase = SchedulePhase.WAITING;
                announceSchedulePhase(trip);
                return;
            }

            if (schedulePhase != SchedulePhase.ACTIVE) {
                schedulePhase = SchedulePhase.ACTIVE;
                scheduleAnnounced = false;
                emitScheduleEvent("COURSE_STARTED", trip.tripId, "Course planifiée démarrée à sa station d'origine.");
                // First transmit the origin position with tripId so the server can
                // validate the assigned trip's exact start before movement begins.
                return;
            }
            announceSchedulePhase(trip);
            remaining = advanceToStation(remaining, route.points.length - 1);
            if (segmentIndex == route.points.length - 1 && progress == 0.0) {
                schedulePhase = SchedulePhase.FINAL_PENDING_ACK;
                scheduleAnnounced = false;
                emitScheduleEvent("COURSE_FINISHED", trip.tripId, "Dernier arrêt atteint; course exécutée une seule fois.");
                return;
            }
            return;
        }
    }

    private SchedulePhase repositionPhase() {
        return segmentIndex == 0 ? SchedulePhase.WAITING : SchedulePhase.REPOSITIONING;
    }

    private double advanceToStation(double elapsedMillis, int stopIndex) {
        double remaining = elapsedMillis;
        while (remaining > 0.0) {
            remaining = consumeDwell(remaining);
            if (remaining <= 0.0) break;
            double effectiveSpeed = effectiveSpeedKmh();
            if (effectiveSpeed <= 0.0) break;
            int next = (segmentIndex + 1) % route.points.length;
            double[] start = route.points[segmentIndex], end = route.points[next];
            double length = NetworkGeometry.distance(start[0], start[1], end[0], end[1]);
            if (length <= 1.0e-9) {
                segmentIndex = next; progress = 0.0; x = end[0]; y = end[1];
                if (segmentIndex == stopIndex) { dwellRemainingMillis = 0L; return 0.0; }
                dwellRemainingMillis = STATION_DWELL_MILLIS;
                continue;
            }
            double distanceRemaining = (1.0 - progress) * length;
            double unitsPerMillis = effectiveSpeed * CityMoveNetworkDefinition.MAP_UNITS_PER_KILOMETRE / 3600000.0;
            double travelMillis = distanceRemaining / unitsPerMillis;
            if (remaining + 1.0e-9 >= travelMillis) {
                remaining -= travelMillis; segmentIndex = next; progress = 0.0; x = end[0]; y = end[1];
                if (segmentIndex == stopIndex) { dwellRemainingMillis = 0L; return 0.0; }
                dwellRemainingMillis = STATION_DWELL_MILLIS;
            } else {
                progress += remaining * unitsPerMillis / length;
                NetworkGeometry.Point position = NetworkGeometry.interpolate(start[0], start[1], end[0], end[1], progress);
                x = position.x; y = position.y; remaining = 0.0;
            }
        }
        return remaining;
    }

    private double consumeDwell(double remainingMillis) {
        if (dwellRemainingMillis <= 0L) return remainingMillis;
        long stopped = Math.min((long)Math.ceil(remainingMillis), dwellRemainingMillis);
        dwellRemainingMillis -= stopped;
        return remainingMillis - stopped;
    }

    public synchronized BusTelemetry telemetry() {
        boolean finalTelemetry = schedulePhase == SchedulePhase.FINAL_PENDING_ACK;
        ScheduledTripPlan trip = currentTrip();
        String tripId = schedulePhase == SchedulePhase.ACTIVE || finalTelemetry ? trip.tripId : null;
        // Keep the next station as the target while waiting at the origin. Reporting the
        // origin itself changes the server's targetStationId before a commercial trip starts,
        // which the shared repository correctly treats as unassociated bus progress.
        String target = finalTelemetry ? trip.stationIds[trip.stationIds.length - 1]
                : route.targetStation(segmentIndex);
        double speed = status == BusState.EN_PANNE || finalTelemetry || schedulePhase == SchedulePhase.COMPLETE
                ? 0.0 : effectiveSpeedKmh();
        BusTelemetry telemetry = new BusTelemetry(route.id, tripId, route.lineId, x, y, speed, status, target,
                System.currentTimeMillis());
        MotionMode motionMode = schedulePhase == SchedulePhase.ACTIVE || finalTelemetry
                ? MotionMode.SCHEDULED_TRIP
                : (schedulePhase == SchedulePhase.REPOSITIONING
                || schedulePhase == SchedulePhase.REPOSITIONING_ARRIVED) ? MotionMode.REPOSITIONING
                : schedulePhase == SchedulePhase.UNSCHEDULED ? MotionMode.UNSCHEDULED : null;
        if (motionMode != null) telemetry.setMotionMode(motionMode.name());
        return telemetry;
    }

    synchronized void onTelemetryAcknowledged() {
        if (schedulePhase != SchedulePhase.FINAL_PENDING_ACK) return;
        ScheduledTripPlan finished = scheduledTrips.get(scheduledTripIndex);
        waitUntilScheduledEndMillis = finished.plannedArrivalAtMillis[finished.plannedArrivalAtMillis.length - 1];
        scheduledTripIndex++;
        if (scheduledTripIndex >= scheduledTrips.size()) {
            schedulePhase = SchedulePhase.COMPLETE;
        } else {
            schedulePhase = SchedulePhase.AFTER_TRIP_WAIT;
        }
        emitScheduleEvent("COURSE_ACKNOWLEDGED", finished.tripId, "Accusé TCP reçu pour la fin de course.");
    }

    synchronized List<String> drainScheduleEvents() {
        if (scheduleEvents.isEmpty()) return Collections.emptyList();
        List<String> result = new ArrayList<String>(scheduleEvents);
        scheduleEvents.clear();
        return result;
    }

    synchronized String scheduleState() {
        if (schedulePhase == SchedulePhase.UNSCHEDULED) return "Unscheduled simulation";
        ScheduledTripPlan trip = currentTrip();
        String id = trip == null ? "" : trip.tripId;
        switch (schedulePhase) {
            case REPOSITIONING: return "Repositioning · no commercial trip";
            case REPOSITIONING_ARRIVED: return "Repositioning complete · waiting at origin";
            case WAITING: return "Waiting for " + id;
            case ACTIVE: return "Scheduled trip " + id;
            case FINAL_PENDING_ACK: return "Finishing " + id;
            case AFTER_TRIP_WAIT: return "Course complete · waiting for next departure";
            case COMPLETE: return "Scheduled courses complete";
            default: return "Unscheduled simulation";
        }
    }

    private ScheduledTripPlan currentTrip() {
        return scheduledTripIndex < 0 || scheduledTripIndex >= scheduledTrips.size()
                ? null : scheduledTrips.get(scheduledTripIndex);
    }

    private void announceSchedulePhase(ScheduledTripPlan trip) {
        if (scheduleAnnounced) return;
        if (schedulePhase == SchedulePhase.WAITING) emitScheduleEvent("COURSE_WAITING", trip.tripId,
                "En attente de l'heure de départ prévue; aucune avance de l'horloge.");
        else if (schedulePhase == SchedulePhase.REPOSITIONING) emitScheduleEvent("COURSE_REPOSITIONING", "",
                "Repositionnement non commercial vers la station de départ, sans tripId.");
        scheduleAnnounced = true;
    }

    private void emitScheduleEvent(String type, String tripId, String details) {
        scheduleEvents.add(type + "|" + tripId + "|" + details);
    }

    public synchronized void setDelayed(boolean value) { if(status!=BusState.EN_PANNE){delayed=value;status=value?BusState.EN_RETARD:BusState.EN_SERVICE;} }
    public synchronized void setSpeedKmh(double speedKmh) {
        if (!Double.isFinite(speedKmh) || speedKmh < 1.0 || speedKmh > TcpProtocol.MAX_REALISTIC_SPEED_KMH)
            throw new IllegalArgumentException("La vitesse doit être comprise entre 1 et "
                    + TcpProtocol.MAX_REALISTIC_SPEED_KMH + " km/h.");
        normalSpeedKmh = speedKmh;
    }
    public synchronized double getSpeedKmh() { return normalSpeedKmh; }
    public synchronized void breakDown() { status=BusState.EN_PANNE; delayed=false; }
    public synchronized void restart() { status=BusState.EN_SERVICE; delayed=false;telemetryEnabled=true; }
    public synchronized void setTelemetryEnabled(boolean enabled) { telemetryEnabled=enabled; }
    public synchronized boolean isTelemetryEnabled() { return telemetryEnabled; }
    public synchronized double getSegmentProgress() { return progress; }
    public synchronized int getSegmentIndex() { return segmentIndex; }
    public String[] getRouteStationIds() { return route.stationIds.clone(); }
    public int getRouteStartIndex() { return route.startIndex; }
    public int getRouteStationCount() { return route.stationIds.length; }
    public String getId() { return route.id; }
    public String getPlateNumber() { return route.plate; }
    public String getLineId() { return route.lineId; }
    public int getCapacity() { return route.capacity; }

    private double effectiveSpeedKmh() { return delayed ? normalSpeedKmh * 0.35 : normalSpeedKmh; }

    private enum SchedulePhase { UNSCHEDULED, REPOSITIONING, REPOSITIONING_ARRIVED, WAITING, ACTIVE,
        FINAL_PENDING_ACK, AFTER_TRIP_WAIT, COMPLETE }
}

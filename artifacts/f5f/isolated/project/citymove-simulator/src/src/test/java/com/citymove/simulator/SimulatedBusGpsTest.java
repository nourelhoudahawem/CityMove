package com.citymove.simulator;

import com.citymove.common.model.BusState;
import com.citymove.common.protocol.TcpProtocol;
import com.citymove.corba.ScheduledStopDTO;
import com.citymove.corba.ScheduledTripDTO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimulatedBusGpsTest {
    @Test void scheduledTripPlanRequiresAtLeastTwoDistinctStations() {
        long departure = 2000000000000L;
        assertThrows(IllegalArgumentException.class, () -> ScheduledTripPlan.fromDto(
                new ScheduledTripDTO("TRIP-ONE", "L1", "BUS-GPS", departure,
                        new ScheduledStopDTO[]{new ScheduledStopDTO("ST-A", departure)})));
        assertThrows(IllegalArgumentException.class, () -> ScheduledTripPlan.fromDto(
                new ScheduledTripDTO("TRIP-DUP", "L1", "BUS-GPS", departure,
                        new ScheduledStopDTO[]{new ScheduledStopDTO("ST-A", departure),
                                new ScheduledStopDTO("ST-A", departure + 60000L)})));
    }

    private SimulatedBus bus(double speed) {
        BusRoute route = new BusRoute("BUS-GPS", "GPS-001", "L1", 40,
                new String[]{"ST-A", "ST-B"}, new double[][]{{0, 0}, {100, 0}}, 0);
        return new SimulatedBus(route, speed);
    }

    @Test void movesContinuouslyAndUsesConfiguredSpeed() {
        SimulatedBus bus = bus(36.0);
        assertEquals("UNSCHEDULED", bus.telemetry().getMotionMode());
        assertNull(bus.telemetry().getTripId());
        bus.advance(25000L);
        assertEquals(25.0, bus.telemetry().getX(), 1.0e-9);
        assertEquals(0.0, bus.telemetry().getY(), 1.0e-9);
        bus.setSpeedKmh(72.0);
        bus.advance(25000L);
        assertEquals(75.0, bus.telemetry().getX(), 1.0e-9);
        assertEquals(72.0, bus.telemetry().getSpeedKmh(), 1.0e-9);
    }

    @Test void stopsAtStationsAndContinuesAroundTheRoute() {
        SimulatedBus bus = bus(36.0);
        bus.advance(100000L);
        assertEquals(100.0, bus.telemetry().getX(), 1.0e-9);
        assertEquals("ST-A", bus.telemetry().getTargetStationId());
        bus.advance(1000L);
        assertEquals(100.0, bus.telemetry().getX(), 1.0e-9);
        bus.advance(1000L);
        assertEquals(99.2, bus.telemetry().getX(), 1.0e-9);
    }

    @Test void delayBreakdownAndRestartKeepSpeedAndPositionConsistent() {
        SimulatedBus bus = bus(36.0);
        bus.setDelayed(true);
        bus.advance(10000L);
        assertEquals(3.5, bus.telemetry().getX(), 1.0e-9);
        assertEquals(BusState.EN_RETARD, bus.telemetry().getStatus());
        bus.breakDown();
        double stoppedAt = bus.telemetry().getX();
        assertEquals(0.0, bus.telemetry().getSpeedKmh(), 1.0e-9);
        bus.advance(30000L);
        assertEquals(stoppedAt, bus.telemetry().getX(), 1.0e-9);
        bus.restart();
        assertEquals(BusState.EN_SERVICE, bus.telemetry().getStatus());
        assertEquals(36.0, bus.telemetry().getSpeedKmh(), 1.0e-9);
    }

    @Test void telemetryPauseDoesNotInventOrResetPosition() {
        SimulatedBus bus = bus(36.0);
        bus.setTelemetryEnabled(false);
        bus.advance(10000L);
        assertEquals(10.0, bus.telemetry().getX(), 1.0e-9);
        bus.setTelemetryEnabled(true);
        assertEquals(10.0, bus.telemetry().getX(), 1.0e-9);
    }

    @Test void rejectsInvalidConfiguredSpeed() {
        SimulatedBus bus = bus(36.0);
        assertThrows(IllegalArgumentException.class, () -> bus.setSpeedKmh(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> bus.setSpeedKmh(0.0));
        assertThrows(IllegalArgumentException.class, () -> bus.setSpeedKmh(TcpProtocol.MAX_REALISTIC_SPEED_KMH + 1.0));
    }

    @Test void scheduledCourseStartsAtOriginRunsOnceAndDoesNotLoopAfterFinalStop() {
        long departure = 2000000000000L;
        BusRoute route = new BusRoute("BUS-GPS", "GPS-001", "L1", 40,
                new String[]{"ST-A", "ST-B"}, new double[][]{{0, 0}, {100, 0}}, 0);
        SimulatedBus bus = new SimulatedBus(route, 100.0, java.util.Collections.singletonList(plan("TRIP-1", departure)));

        bus.advance(1000L, departure - 1L);
        assertNull(bus.telemetry().getTripId());
        assertNull(bus.telemetry().getMotionMode(), "A stationary wait is not a movement mode.");
        assertEquals("ST-B", bus.telemetry().getTargetStationId(),
                "Waiting at the origin must keep the existing next-station target unchanged.");
        assertEquals(0.0, bus.telemetry().getX(), 1.0e-9);
        bus.advance(1000L, departure);
        assertEquals("TRIP-1", bus.telemetry().getTripId());
        assertEquals("SCHEDULED_TRIP", bus.telemetry().getMotionMode());
        assertEquals(0.0, bus.telemetry().getX(), 1.0e-9, "The first trip telemetry must establish the origin.");
        bus.advance(3600000L, departure + 3600000L);
        assertEquals(100.0, bus.telemetry().getX(), 1.0e-9);
        assertEquals("ST-B", bus.telemetry().getTargetStationId());
        assertEquals("TRIP-1", bus.telemetry().getTripId());
        assertEquals("SCHEDULED_TRIP", bus.telemetry().getMotionMode());
        bus.onTelemetryAcknowledged();
        assertNull(bus.telemetry().getTripId());
        assertNull(bus.telemetry().getMotionMode());
        bus.advance(3600000L, departure + 7200000L);
        assertEquals(100.0, bus.telemetry().getX(), 1.0e-9);
        assertEquals("Scheduled courses complete", bus.scheduleState());
    }

    @Test void scheduledCourseKeepsTripIdentityAcrossIntermediateStop() {
        long departure = 2000000000000L;
        BusRoute route = new BusRoute("BUS-GPS", "GPS-001", "L1", 40,
                new String[]{"ST-A", "ST-B", "ST-C"},
                new double[][]{{0, 0}, {10, 0}, {20, 0}}, 0);
        ScheduledTripPlan plan = ScheduledTripPlan.fromDto(new ScheduledTripDTO("TRIP-MULTI-STOP", "L1",
                "BUS-GPS", departure, new ScheduledStopDTO[]{
                new ScheduledStopDTO("ST-A", departure),
                new ScheduledStopDTO("ST-B", departure + 60000L),
                new ScheduledStopDTO("ST-C", departure + 120000L)}));
        SimulatedBus bus = new SimulatedBus(route, 100.0, java.util.Collections.singletonList(plan));

        SimulatedBus.Step start = bus.prepareStep(100L, departure);
        assertEquals("SCHEDULED_TRIP", start.telemetry().getMotionMode());
        assertEquals("TRIP-MULTI-STOP", start.telemetry().getTripId());
        bus.commit(start);

        SimulatedBus.Step arrivalAtB = bus.prepareStep(3600L, departure + 3600L);
        assertEquals(10.0, arrivalAtB.telemetry().getX(), 1.0e-9);
        assertEquals("ST-C", arrivalAtB.telemetry().getTargetStationId(),
                "At B, the next target must advance to C.");
        assertEquals("SCHEDULED_TRIP", arrivalAtB.telemetry().getMotionMode());
        assertEquals("TRIP-MULTI-STOP", arrivalAtB.telemetry().getTripId());
        assertEquals(0.0, bus.telemetry().getX(), 1.0e-9,
                "Arrival at B remains provisional until its server ACK is committed.");
        bus.commit(arrivalAtB);

        SimulatedBus.Step afterStopB = bus.prepareStep(1200L, departure + 4800L);
        assertEquals(10.0, afterStopB.telemetry().getX(), 1.0e-9);
        assertEquals("ST-C", afterStopB.telemetry().getTargetStationId());
        assertEquals("SCHEDULED_TRIP", afterStopB.telemetry().getMotionMode());
        assertEquals("TRIP-MULTI-STOP", afterStopB.telemetry().getTripId());
        bus.commit(afterStopB);

        SimulatedBus.Step segmentBToC = bus.prepareStep(1800L, departure + 6600L);
        assertEquals(15.0, segmentBToC.telemetry().getX(), 1.0e-9);
        assertEquals("ST-C", segmentBToC.telemetry().getTargetStationId());
        assertEquals("SCHEDULED_TRIP", segmentBToC.telemetry().getMotionMode());
        assertEquals("TRIP-MULTI-STOP", segmentBToC.telemetry().getTripId());
        bus.commit(segmentBToC);

        SimulatedBus.Step terminal = bus.prepareStep(1800L, departure + 8400L);
        assertEquals(20.0, terminal.telemetry().getX(), 1.0e-9);
        assertEquals("ST-C", terminal.telemetry().getTargetStationId());
        assertEquals("SCHEDULED_TRIP", terminal.telemetry().getMotionMode());
        assertEquals("TRIP-MULTI-STOP", terminal.telemetry().getTripId());
        assertEquals(0.0, terminal.telemetry().getSpeedKmh(), 1.0e-9);
        bus.commit(terminal);
        bus.onTelemetryAcknowledged();
        assertEquals("Scheduled courses complete", bus.scheduleState());
        assertNull(bus.telemetry().getTripId());
        assertNull(bus.telemetry().getMotionMode());
        assertEquals(20.0, bus.telemetry().getX(), 1.0e-9,
                "The course stays at C after the terminal ACK.");
    }

    @Test void provisionalStepsCommitOnlyAfterAcknowledgementAndKeepMotionModes() {
        SimulatedBus free = bus(36.0);
        SimulatedBus.Step unscheduled = free.prepareStep(25000L, 1000L);
        assertEquals("UNSCHEDULED", unscheduled.telemetry().getMotionMode());
        assertNull(unscheduled.telemetry().getTripId());
        assertEquals(0.0, free.telemetry().getX(), 1.0e-9);
        free.commit(unscheduled);
        assertEquals(25.0, free.telemetry().getX(), 1.0e-9);

        long departure = 2000000000000L;
        BusRoute route = new BusRoute("BUS-GPS", "GPS-001", "L1", 40,
                new String[]{"ST-A", "ST-B"}, new double[][]{{0, 0}, {100, 0}}, 0);
        SimulatedBus scheduled = new SimulatedBus(route, 100.0,
                java.util.Collections.singletonList(plan("TRIP-STEP", departure)));
        SimulatedBus.Step scheduledStart = scheduled.prepareStep(1000L, departure);
        assertEquals("SCHEDULED_TRIP", scheduledStart.telemetry().getMotionMode());
        assertEquals("TRIP-STEP", scheduledStart.telemetry().getTripId());
        assertNull(scheduled.telemetry().getTripId(), "Unacknowledged course start is not committed.");
        scheduled.commit(scheduledStart);
        assertEquals("TRIP-STEP", scheduled.telemetry().getTripId());
        SimulatedBus.Step scheduledFinish = scheduled.prepareStep(3600000L, departure + 3600000L);
        assertEquals("SCHEDULED_TRIP", scheduledFinish.telemetry().getMotionMode());
        assertEquals(0.0, scheduled.telemetry().getX(), 1.0e-9,
                "The course position remains at the last ACK until the final candidate is accepted.");
        scheduled.commit(scheduledFinish);
        assertEquals(100.0, scheduled.telemetry().getX(), 1.0e-9);
        scheduled.onTelemetryAcknowledged();
        assertEquals("Scheduled courses complete", scheduled.scheduleState());
        scheduled.advance(3600000L, departure + 7200000L);
        assertEquals(100.0, scheduled.telemetry().getX(), 1.0e-9,
                "Acknowledging the final stop must not restart the scheduled course.");

        BusRoute repositionRoute = new BusRoute("BUS-GPS", "GPS-001", "L1", 40,
                new String[]{"ST-A", "ST-B"}, new double[][]{{0, 0}, {100, 0}}, 1);
        SimulatedBus repositioning = new SimulatedBus(repositionRoute, 36.0,
                java.util.Collections.singletonList(plan("TRIP-REPOSITION", departure)));
        SimulatedBus.Step reposition = repositioning.prepareStep(10000L, departure - 10000L);
        assertEquals("REPOSITIONING", reposition.telemetry().getMotionMode());
        assertNull(reposition.telemetry().getTripId());
        assertEquals(100.0, repositioning.telemetry().getX(), 1.0e-9,
                "Unacknowledged repositioning is not committed.");
    }

    @Test void missedScheduledTripIsReportedAndNeverStartedLate() {
        long departure = 2000000000000L;
        BusRoute route = new BusRoute("BUS-GPS", "GPS-001", "L1", 40,
                new String[]{"ST-A", "ST-B"}, new double[][]{{0, 0}, {100, 0}}, 0);
        SimulatedBus bus = new SimulatedBus(route, 36.0, java.util.Collections.singletonList(plan("TRIP-LATE", departure)));
        bus.advance(1000L, departure + ScheduledTripPlan.START_GRACE_MILLIS + 1L);
        assertNull(bus.telemetry().getTripId());
        assertEquals("Scheduled courses complete", bus.scheduleState());
        assertTrue(bus.drainScheduleEvents().toString().contains("COURSE_MISSED|TRIP-LATE"));
        bus.advance(100000L, departure + 120000L);
        assertEquals(0.0, bus.telemetry().getX(), 1.0e-9);
    }

    @Test void successiveCoursesUseSeparateTripIdsAndRepositionWithoutCommercialTripId() {
        long departure = 2000000000000L;
        BusRoute route = new BusRoute("BUS-GPS", "GPS-001", "L1", 40,
                new String[]{"ST-A", "ST-B"}, new double[][]{{0, 0}, {100, 0}}, 0);
        SimulatedBus bus = new SimulatedBus(route, 100.0, java.util.Arrays.asList(
                plan("TRIP-1", departure), plan("TRIP-2", departure + 180000L)));
        bus.advance(1000L, departure);
        bus.advance(40000L, departure + 40000L);
        assertEquals(100.0, bus.telemetry().getX(), 1.0e-9);
        assertEquals("TRIP-1", bus.telemetry().getTripId());
        bus.onTelemetryAcknowledged();
        bus.advance(1000L, departure + 60000L);
        assertTrue(bus.scheduleState().contains("Repositioning"));
        assertNull(bus.telemetry().getTripId(), "Repositioning is not a commercial trip.");
        assertEquals("REPOSITIONING", bus.telemetry().getMotionMode());
        bus.advance(40000L, departure + 100000L);
        assertEquals(0.0, bus.telemetry().getX(), 1.0e-9);
        assertNull(bus.telemetry().getTripId());
        assertEquals("REPOSITIONING", bus.telemetry().getMotionMode(),
                "The arrival step that moves to origin still reports REPOSITIONING.");
        bus.advance(1000L, departure + 101000L);
        assertEquals(0.0, bus.telemetry().getX(), 1.0e-9);
        assertNull(bus.telemetry().getTripId());
        assertNull(bus.telemetry().getMotionMode(), "Waiting at the origin is not a repositioning movement.");
        bus.advance(1000L, departure + 180000L);
        assertEquals("TRIP-2", bus.telemetry().getTripId());
        assertEquals("SCHEDULED_TRIP", bus.telemetry().getMotionMode());
        assertEquals(0.0, bus.telemetry().getX(), 1.0e-9);
    }

    @Test void breakdownAndTelemetrySuspensionKeepThePlannedTripIdentityAndPositionRules() {
        long departure = 2000000000000L;
        BusRoute route = new BusRoute("BUS-GPS", "GPS-001", "L1", 40,
                new String[]{"ST-A", "ST-B"}, new double[][]{{0, 0}, {100, 0}}, 0);
        SimulatedBus bus = new SimulatedBus(route, 36.0, java.util.Collections.singletonList(plan("TRIP-OPS", departure)));
        bus.advance(1000L, departure);
        bus.breakDown();
        double x = bus.telemetry().getX();
        assertEquals("TRIP-OPS", bus.telemetry().getTripId());
        bus.advance(30000L, departure + 30000L);
        assertEquals(x, bus.telemetry().getX(), 1.0e-9);
        bus.restart();
        bus.setTelemetryEnabled(false);
        bus.advance(10000L, departure + 40000L);
        assertEquals(10.0, bus.telemetry().getX(), 1.0e-9);
        assertEquals("TRIP-OPS", bus.telemetry().getTripId());
    }

    private static ScheduledTripPlan plan(String id, long departure) {
        return ScheduledTripPlan.fromDto(new ScheduledTripDTO(id, "L1", "BUS-GPS", departure,
                new ScheduledStopDTO[]{new ScheduledStopDTO("ST-A", departure),
                        new ScheduledStopDTO("ST-B", departure + 60000L)}));
    }
}

package com.citymove.simulator;

import com.citymove.common.model.Bus;
import com.citymove.common.model.BusState;
import com.citymove.common.model.BusTelemetry;
import com.citymove.common.model.MotionMode;
import com.citymove.common.model.ScheduledStop;
import com.citymove.common.model.ScheduledTrip;
import com.citymove.common.protocol.TcpResponse;
import com.citymove.common.protocol.TcpTelemetryRequest;
import com.citymove.corba.ScheduledStopDTO;
import com.citymove.corba.ScheduledTripDTO;
import com.citymove.server.repository.DataSeeder;
import com.citymove.server.repository.NetworkRepository;
import com.citymove.server.tcp.TcpTelemetryServer;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Isolated reproduction of the production Simulator and server request handler; no socket is opened. */
public final class F5QStartWindowHarness {
    private static final String[] BUS_IDS = {"BUS-101", "BUS-103", "BUS-105"};

    public static void main(String[] args) throws Exception {
        for (String scenario : new String[] {"BEFORE", "WITHIN_GRACE", "AFTER_GRACE"}) {
            for (String busId : BUS_IDS) run(scenario, busId);
        }
        runSuccessiveTrips();
    }

    private static void run(String scenario, String busId) throws Exception {
        final long departure = System.currentTimeMillis() + 10_000L;
        final long[] serverClock = {departure - 1000L};
        NetworkRepository repository = new NetworkRepository(() -> serverClock[0]);
        DataSeeder.seed(repository);
        Bus seeded = repository.findBusById(busId).get();
        repository.saveBus(new Bus(seeded.getId(), seeded.getPlateNumber(), seeded.getLineId(),
                seeded.getCapacity(), seeded.getX(), seeded.getY(), seeded.getSpeedKmh(), seeded.getStatus(),
                seeded.getTargetStationId(), 1L));

        BusRoute route = route(busId);
        String tripId = "F5Q-" + scenario + "-" + busId;
        ScheduledStopDTO[] dtoStops = new ScheduledStopDTO[route.stationIds.length];
        List<ScheduledStop> modelStops = new ArrayList<ScheduledStop>();
        for (int i = 0; i < route.stationIds.length; i++) {
            long arrival = departure + i * 300_000L;
            dtoStops[i] = new ScheduledStopDTO(route.stationIds[i], arrival);
            modelStops.add(new ScheduledStop(route.stationIds[i], Instant.ofEpochMilli(arrival)));
        }
        ScheduledTrip modelTrip = new ScheduledTrip(tripId, route.lineId,
                Instant.ofEpochMilli(departure), modelStops).assignTo(seeded);
        repository.createScheduledTrip(modelTrip);
        ScheduledTripDTO dto = new ScheduledTripDTO(tripId, route.lineId, busId, departure, dtoStops);
        SimulatedBus bus = new SimulatedBus(route, 30.0,
                Collections.singletonList(ScheduledTripPlan.fromDto(dto)));

        TcpTelemetryServer serverHandler = new TcpTelemetryServer(repository, 0, null);
        Method process = TcpTelemetryServer.class.getDeclaredMethod("process", TcpTelemetryRequest.class);
        process.setAccessible(true);
        System.out.println("CASE|" + scenario + "|busId=" + busId + "|tripId=" + tripId
                + "|planned=" + departure + "|phase=" + bus.scheduleState());

        if ("BEFORE".equals(scenario)) {
            serverClock[0] = departure - 1000L;
            sendAndCommit(serverHandler, process, repository, bus, 1000L, serverClock[0], "WAITING");
            serverClock[0] = departure;
            sendAndCommit(serverHandler, process, repository, bus, 1000L, serverClock[0], "DEPARTURE");
            serverClock[0] = departure + 1000L;
            sendAndCommit(serverHandler, process, repository, bus, 1000L, serverClock[0], "MOVEMENT");
        } else if ("WITHIN_GRACE".equals(scenario)) {
            serverClock[0] = departure + 3000L;
            sendAndCommit(serverHandler, process, repository, bus, 1000L, serverClock[0], "DEPARTURE");
            serverClock[0] = departure + 4000L;
            sendAndCommit(serverHandler, process, repository, bus, 1000L, serverClock[0], "MOVEMENT");
        } else {
            serverClock[0] = departure + ScheduledTripPlan.START_GRACE_MILLIS + 1L;
            sendAndCommit(serverHandler, process, repository, bus, 1000L, serverClock[0], "LATE");
            Thread.sleep(3L);
            BusTelemetry lateStart = new BusTelemetry(busId, tripId, route.lineId,
                    route.points[0][0], route.points[0][1], 30.0, BusState.EN_SERVICE,
                    route.targetStation(0), serverClock[0] + 1L);
            lateStart.setMotionMode(MotionMode.SCHEDULED_TRIP.name());
            TcpResponse lateResponse = (TcpResponse) process.invoke(serverHandler,
                    TcpTelemetryRequest.telemetry(lateStart));
            System.out.println("RX|LATE_TAGGED_START|busId=" + busId + "|tripId=" + tripId
                    + "|treatmentAt=" + serverClock[0] + "|type=" + lateResponse.getType()
                    + "|success=" + lateResponse.isSuccess() + "|message=" + lateResponse.getMessage());
        }
    }

    private static void runSuccessiveTrips() throws Exception {
        final String busId = "BUS-101";
        final long firstDeparture = System.currentTimeMillis() + 10_000L;
        final long secondDeparture = firstDeparture + 20 * 60_000L;
        final long[] serverClock = {firstDeparture + ScheduledTripPlan.START_GRACE_MILLIS + 1L};
        NetworkRepository repository = new NetworkRepository(() -> serverClock[0]);
        DataSeeder.seed(repository);
        Bus seeded = repository.findBusById(busId).get();
        repository.saveBus(new Bus(seeded.getId(), seeded.getPlateNumber(), seeded.getLineId(),
                seeded.getCapacity(), seeded.getX(), seeded.getY(), seeded.getSpeedKmh(), seeded.getStatus(),
                seeded.getTargetStationId(), 1L));
        BusRoute route = route(busId);
        List<ScheduledTripPlan> plans = new ArrayList<ScheduledTripPlan>();
        for (int tripIndex = 0; tripIndex < 2; tripIndex++) {
            String tripId = tripIndex == 0 ? "F5Q-FIRST-MISSED" : "F5Q-SECOND-FUTURE";
            long departure = tripIndex == 0 ? firstDeparture : secondDeparture;
            ScheduledStopDTO[] dtoStops = new ScheduledStopDTO[route.stationIds.length];
            List<ScheduledStop> modelStops = new ArrayList<ScheduledStop>();
            for (int i = 0; i < route.stationIds.length; i++) {
                long arrival = departure + i * 300_000L;
                dtoStops[i] = new ScheduledStopDTO(route.stationIds[i], arrival);
                modelStops.add(new ScheduledStop(route.stationIds[i], Instant.ofEpochMilli(arrival)));
            }
            repository.createScheduledTrip(new ScheduledTrip(tripId, route.lineId,
                    Instant.ofEpochMilli(departure), modelStops).assignTo(seeded));
            plans.add(ScheduledTripPlan.fromDto(new ScheduledTripDTO(tripId, route.lineId,
                    busId, departure, dtoStops)));
        }
        SimulatedBus bus = new SimulatedBus(route, 30.0, plans);
        TcpTelemetryServer serverHandler = new TcpTelemetryServer(repository, 0, null);
        Method process = TcpTelemetryServer.class.getDeclaredMethod("process", TcpTelemetryRequest.class);
        process.setAccessible(true);
        System.out.println("CASE|SUCCESSIVE|busId=" + busId + "|first=F5Q-FIRST-MISSED"
                + "|second=F5Q-SECOND-FUTURE|firstPlanned=" + firstDeparture
                + "|secondPlanned=" + secondDeparture);
        sendAndCommit(serverHandler, process, repository, bus, 1000L, serverClock[0], "FIRST_MISSED");
        serverClock[0] = secondDeparture;
        sendAndCommit(serverHandler, process, repository, bus, 1000L, serverClock[0], "SECOND_DEPARTURE");
        serverClock[0] = secondDeparture + 1000L;
        sendAndCommit(serverHandler, process, repository, bus, 1000L, serverClock[0], "SECOND_MOVEMENT");
    }

    private static void sendAndCommit(TcpTelemetryServer server, Method process,
                                      NetworkRepository repository, SimulatedBus bus,
                                      long elapsed, long now, String label) throws Exception {
        Thread.sleep(3L);
        SimulatedBus.Step step = bus.prepareStep(elapsed, now);
        step.telemetry().setTimestamp(now);
        System.out.println("TX|" + label + "|phaseBeforeCommit=" + bus.scheduleState()
                + "|treatmentAt=" + now + "|telemetryAt=" + step.telemetry().getTimestamp()
                + "|tripId=" + step.telemetry().getTripId()
                + "|mode=" + step.telemetry().getMotionMode()
                + "|x=" + step.telemetry().getX() + "|y=" + step.telemetry().getY()
                + "|target=" + step.telemetry().getTargetStationId());
        TcpResponse response = (TcpResponse) process.invoke(server, TcpTelemetryRequest.telemetry(step.telemetry()));
        System.out.println("RX|" + label + "|type=" + response.getType() + "|success=" + response.isSuccess()
                + "|message=" + response.getMessage());
        if (response.isSuccess()) {
            bus.commit(step);
            bus.onTelemetryAcknowledged();
            for (String event : bus.drainScheduleEvents()) System.out.println("EVENT|" + event);
        }
        Bus accepted = repository.findBusById(bus.getId()).get();
        System.out.println("STATE|" + label + "|phase=" + bus.scheduleState()
                + "|x=" + accepted.getX() + "|y=" + accepted.getY()
                + "|lastUpdated=" + accepted.getLastUpdated());
    }

    private static BusRoute route(String busId) {
        for (BusRoute route : BusRoute.seededRoutes()) if (route.id.equals(busId)) return route;
        throw new IllegalArgumentException("Unseeded bus " + busId);
    }
}

package com.citymove.simulator;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ScheduleLoadStateTest {
    @Test void adminAvailableOnInitialLoadProducesLoadedState() {
        ScheduleLoadState state = new ScheduleLoadState();
        assertTrue(state.begin(1_000L, 15_000L, true));
        state.loaded(6, 1_200L);
        assertEquals(ScheduleLoadState.Status.LOADED, state.status());
        assertTrue(state.canStartScheduled());
        assertEquals(1_200L, state.loadedAtMillis());
    }

    @Test void unavailableAdminCanBeRetriedWhenServerBecomesAvailable() {
        ScheduleLoadState state = new ScheduleLoadState();
        assertTrue(state.begin(1_000L, 15_000L, true));
        state.unavailable("CORBA unavailable");
        assertFalse(state.canStartScheduled());
        assertFalse(state.begin(2_000L, 15_000L, false));
        assertTrue(state.begin(16_000L, 15_000L, false));
        state.loaded(6, 16_100L);
        assertTrue(state.canStartScheduled());
    }

    @Test void failedFirstRequestThenSuccessfulSecondRequestIsRepresented() {
        ScheduleLoadState state = new ScheduleLoadState();
        assertTrue(state.begin(1L, 0L, true));
        state.unavailable("first request failed");
        assertEquals("first request failed", state.reason());
        assertTrue(state.begin(2L, 0L, true));
        state.loaded(1, 3L);
        assertEquals(ScheduleLoadState.Status.LOADED, state.status());
    }

    @Test void accessibleAdminWithNoTripsIsEmptyAndCannotStart() {
        ScheduleLoadState state = new ScheduleLoadState();
        assertTrue(state.begin(1L, 0L, true));
        state.loaded(0, 2L);
        assertEquals(ScheduleLoadState.Status.EMPTY, state.status());
        assertFalse(state.canStartScheduled());
    }

    @Test void corbaFailureBeforeLaunchNeverMakesPlanningReady() {
        ScheduleLoadState state = new ScheduleLoadState();
        assertTrue(state.begin(1L, 0L, true));
        state.unavailable("NameService resolution refused");
        assertEquals(ScheduleLoadState.Status.UNAVAILABLE, state.status());
        assertFalse(state.canStartScheduled());
    }

    @Test void validPlanSnapshotCanCoverAllSixBuses() {
        List<String> buses = Arrays.asList("BUS-101", "BUS-102", "BUS-103", "BUS-104", "BUS-105", "BUS-106");
        Map<String, List<String>> plans = new LinkedHashMap<String, List<String>>();
        for (String bus : buses) plans.put(bus, Collections.singletonList("TRIP-" + bus));
        assertEquals("", ScheduleLoadState.missingBusAssignments(buses, plans));
        assertEquals("BUS-105", ScheduleLoadState.missingBusAssignments(buses,
                without(plans, "BUS-105")));
    }

    @Test void emptyPlanSnapshotCannotEnableScheduledStart() {
        ScheduleLoadState state = new ScheduleLoadState();
        assertTrue(state.begin(1L, 0L, true));
        state.loaded(0, 2L);
        assertFalse(state.canStartScheduled());
        assertEquals(ScheduleLoadState.Status.EMPTY, state.status());
    }

    @Test void simultaneousAdminAttemptsAreGatedToOneInFlightRequest() throws Exception {
        final ScheduleLoadState state = new ScheduleLoadState();
        final CountDownLatch ready = new CountDownLatch(12);
        final CountDownLatch go = new CountDownLatch(1);
        final AtomicInteger accepted = new AtomicInteger();
        List<Thread> callers = new ArrayList<Thread>();
        for (int i = 0; i < 12; i++) {
            Thread caller = new Thread(new Runnable() {
                @Override public void run() {
                    ready.countDown();
                    try { go.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
                    if (state.begin(10L, 0L, true)) accepted.incrementAndGet();
                }
            });
            callers.add(caller);
            caller.start();
        }
        ready.await();
        go.countDown();
        for (Thread caller : callers) caller.join();
        assertEquals(1, accepted.get());
        assertTrue(state.inFlight());
    }

    @Test void departureToleranceRemainsFiveSeconds() {
        assertEquals(5_000L, ScheduledTripPlan.START_GRACE_MILLIS);
    }

    private static Map<String, List<String>> without(Map<String, List<String>> source, String key) {
        Map<String, List<String>> result = new LinkedHashMap<String, List<String>>(source);
        result.remove(key);
        return result;
    }
}

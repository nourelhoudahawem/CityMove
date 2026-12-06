package com.citymove.common.model;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NetworkGeometryTest {
    private final java.util.List<NetworkGeometry.RoutePoint> route = Arrays.asList(
            new NetworkGeometry.RoutePoint("A", 0, 0),
            new NetworkGeometry.RoutePoint("B", 100, 0),
            new NetworkGeometry.RoutePoint("C", 100, 100),
            new NetworkGeometry.RoutePoint("D", 0, 100));

    @Test void interpolatesBeginningMiddleAndEndOfSegment() {
        assertPoint(0, 0, NetworkGeometry.interpolate(0, 0, 100, 0, 0));
        assertPoint(50, 0, NetworkGeometry.interpolate(0, 0, 100, 0, .5));
        assertPoint(100, 0, NetworkGeometry.interpolate(0, 0, 100, 0, 1));
    }

    @Test void clampsInterpolationAndMeasuresDistance() {
        assertPoint(0, 0, NetworkGeometry.interpolate(0, 0, 100, 0, -1));
        assertPoint(100, 0, NetworkGeometry.interpolate(0, 0, 100, 0, 2));
        assertEquals(5.0, NetworkGeometry.distance(0, 0, 3, 4), 1.0e-9);
    }

    @Test void measuresRemainingDistanceAcrossTurnAndRouteWrap() {
        assertEquals(150.0, NetworkGeometry.remainingDistance(50, 0, route, "B", "C"), 1.0e-9);
        assertEquals(350.0, NetworkGeometry.remainingDistance(50, 0, route, "B", "A"), 1.0e-9);
    }

    @Test void estimatesArrivalWithSharedMapScale() {
        assertEquals(3, NetworkGeometry.etaMinutes(120.0, 30.0));
        assertEquals(0, NetworkGeometry.etaMinutes(0.0, 30.0));
        assertThrows(IllegalArgumentException.class, () -> NetworkGeometry.etaMinutes(10, 0));
    }

    @Test void validatesPositionAgainstReportedTargetSegment() {
        assertTrue(NetworkGeometry.isOnTargetSegment(50, 0, route, "B", 1.0));
        assertTrue(NetworkGeometry.isOnTargetSegment(100, 40, route, "C", 1.0));
        assertFalse(NetworkGeometry.isOnTargetSegment(50, 30, route, "B", 1.0));
        assertFalse(NetworkGeometry.isOnTargetSegment(50, 0, route, "C", 1.0));
    }

    private static void assertPoint(double x, double y, NetworkGeometry.Point actual) {
        assertEquals(x, actual.x, 1.0e-9);
        assertEquals(y, actual.y, 1.0e-9);
    }
}

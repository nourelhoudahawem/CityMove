package com.citymove.common.model;

import java.util.List;

/** Geometry helpers shared by the simulator, ETA service and network map. */
public final class NetworkGeometry {
    private static final double POSITION_EPSILON = 1.0e-6;

    private NetworkGeometry() { }

    public static double distance(double x1, double y1, double x2, double y2) {
        requireFinite(x1, "x1"); requireFinite(y1, "y1");
        requireFinite(x2, "x2"); requireFinite(y2, "y2");
        return Math.hypot(x2 - x1, y2 - y1);
    }

    public static Point interpolate(double x1, double y1, double x2, double y2, double progress) {
        requireFinite(x1, "x1"); requireFinite(y1, "y1");
        requireFinite(x2, "x2"); requireFinite(y2, "y2");
        requireFinite(progress, "progress");
        double ratio = Math.max(0.0, Math.min(1.0, progress));
        return new Point(x1 + (x2 - x1) * ratio, y1 + (y2 - y1) * ratio);
    }

    /** Remaining distance following the route order, from the bus position to the destination. */
    public static double remainingDistance(double x, double y, List<RoutePoint> route,
                                           String targetStationId, String destinationStationId) {
        if (route == null || route.isEmpty()) throw new IllegalArgumentException("Un itinéraire est obligatoire.");
        requireFinite(x, "x"); requireFinite(y, "y");
        int target = indexOf(route, targetStationId);
        int destination = indexOf(route, destinationStationId);
        if (target < 0 || destination < 0) throw new IllegalArgumentException("Station absente de l'itinéraire.");
        RoutePoint targetPoint = route.get(target);
        if (distance(x, y, route.get(destination).x, route.get(destination).y) < POSITION_EPSILON) return 0.0;
        double remaining = distance(x, y, targetPoint.x, targetPoint.y);
        int index = target;
        while (index != destination) {
            int next = (index + 1) % route.size();
            RoutePoint from = route.get(index), to = route.get(next);
            remaining += distance(from.x, from.y, to.x, to.y);
            index = next;
        }
        return remaining;
    }

    public static int etaMinutes(double remainingMapUnits, double speedKmh) {
        requireFinite(remainingMapUnits, "distance restante");
        requireFinite(speedKmh, "vitesse");
        if (remainingMapUnits < 0.0 || speedKmh <= 0.0)
            throw new IllegalArgumentException("Distance ou vitesse ETA invalide.");
        return (int) Math.ceil((remainingMapUnits / CityMoveNetworkDefinition.MAP_UNITS_PER_KILOMETRE)
                / speedKmh * 60.0);
    }

    /** True if the position lies on the segment whose endpoint is the reported next station. */
    public static boolean isOnTargetSegment(double x, double y, List<RoutePoint> route,
                                            String targetStationId, double tolerance) {
        if (route == null || route.isEmpty() || targetStationId == null
                || !Double.isFinite(x) || !Double.isFinite(y)
                || !Double.isFinite(tolerance) || tolerance < 0.0) return false;
        int target = indexOf(route, targetStationId);
        if (target < 0) return false;
        RoutePoint end = route.get(target);
        if (route.size() == 1) return distance(x, y, end.x, end.y) <= tolerance;
        RoutePoint start = route.get((target + route.size() - 1) % route.size());
        double dx = end.x - start.x, dy = end.y - start.y;
        double lengthSquared = dx * dx + dy * dy;
        if (lengthSquared <= POSITION_EPSILON) return distance(x, y, end.x, end.y) <= tolerance;
        double projection = ((x - start.x) * dx + (y - start.y) * dy) / lengthSquared;
        if (projection < -POSITION_EPSILON || projection > 1.0 + POSITION_EPSILON) return false;
        Point nearest = interpolate(start.x, start.y, end.x, end.y, projection);
        return distance(x, y, nearest.x, nearest.y) <= tolerance;
    }

    private static int indexOf(List<RoutePoint> route, String stationId) {
        if (stationId == null) return -1;
        for (int i = 0; i < route.size(); i++) {
            if (stationId.equals(route.get(i).id)) return i;
        }
        return -1;
    }

    private static void requireFinite(double value, String field) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Coordonnée invalide : " + field);
    }

    public static final class Point {
        public final double x;
        public final double y;
        public Point(double x, double y) { this.x = x; this.y = y; }
    }

    public static final class RoutePoint {
        public final String id;
        public final double x;
        public final double y;
        public RoutePoint(String id, double x, double y) {
            if (id == null || id.trim().isEmpty()) throw new IllegalArgumentException("Identifiant de station obligatoire.");
            requireFinite(x, "x station"); requireFinite(y, "y station");
            this.id = id; this.x = x; this.y = y;
        }
    }
}

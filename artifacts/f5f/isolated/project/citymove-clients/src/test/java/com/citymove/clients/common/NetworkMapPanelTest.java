package com.citymove.clients.common;

import com.citymove.corba.BusDTO;
import com.citymove.corba.BusStatus;
import com.citymove.corba.LineDTO;
import com.citymove.corba.StationDTO;
import com.citymove.ui.theme.CityMoveTokens;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

public class NetworkMapPanelTest {
    @Test public void screenTransformRoundTripsAndPanMovesCoordinates() {
        NetworkMapPanel map = sampleMap(); map.setSize(800, 500);
        Point2D.Double screen = map.networkToScreen(50, 25);
        Point2D.Double network = map.screenToNetwork(screen.x, screen.y);
        assertEquals(50, network.x, 0.0001); assertEquals(25, network.y, 0.0001);
        map.panBy(30, -20);
        Point2D.Double moved = map.networkToScreen(50, 25);
        assertEquals(screen.x + 30, moved.x, 0.0001); assertEquals(screen.y - 20, moved.y, 0.0001);
    }

    @Test public void zoomChangesViewportScale() {
        NetworkMapPanel map = sampleMap(); map.setSize(800, 500);
        Point2D.Double initial = map.networkToScreen(100, 50);
        map.setZoom(2.0);
        Point2D.Double zoomed = map.networkToScreen(100, 50);
        assertEquals(2.0, map.getZoom(), 0.0);
        assertTrue(initial.distance(map.networkToScreen(0, 0)) < zoomed.distance(map.networkToScreen(0, 0)));
    }

    @Test public void busSelectionAndLineFilterUseSnapshots() {
        NetworkMapPanel map = sampleMap(); map.setSize(800, 500);
        Point2D.Double p = map.networkToScreen(50, 25);
        assertEquals("BUS-1", map.selectBusAt(p.x, p.y).id);
        map.setLineFilter("L2");
        assertTrue(map.getVisibleBusIds().isEmpty());
        map.setLineFilter(null);
        assertEquals(Arrays.asList("BUS-1"), map.getVisibleBusIds());
    }

    @Test public void passengerMapFadesBySelectionWithoutHidingOtherLineBuses() {
        NetworkMapPanel map = new NetworkMapPanel(false, true);
        LineDTO first = new LineDTO("L1", "Line 1", "#2F6FED", new String[]{"S1", "S2"});
        LineDTO second = new LineDTO("L2", "Line 2", "#8B5CF6", new String[]{"S3", "S4"});
        StationDTO[] stations = {new StationDTO("S1", "A", 0, 0), new StationDTO("S2", "B", 1, 0),
                new StationDTO("S3", "C", 0, 1), new StationDTO("S4", "D", 1, 1)};
        BusDTO[] buses = {new BusDTO("B1", "P1", "L1", .5, 0, 20, BusStatus.EN_SERVICE, "S2", 1L),
                new BusDTO("B2", "P2", "L2", .5, 1, 20, BusStatus.EN_SERVICE, "S4", 1L)};
        map.setNetwork(new LineDTO[]{first, second}, stations, buses);
        map.setLineFilter("L1");
        assertEquals(Arrays.asList("B1", "B2"), map.getVisibleBusIds());
    }

    @Test public void bothMapPresentationsUseCenteredRoundedBusMarkersAndSharedStatusColors() {
        BusStatus[] statuses = {BusStatus.EN_SERVICE, BusStatus.EN_RETARD, BusStatus.EN_PANNE, BusStatus.HORS_LIGNE};
        Color[] colors = {CityMoveTokens.ACTIVE, CityMoveTokens.DELAYED, CityMoveTokens.BROKEN, CityMoveTokens.OFFLINE};
        for (boolean passenger : new boolean[]{false, true}) {
            for (int i = 0; i < statuses.length; i++) {
                NetworkMapPanel map = busMap(passenger, statuses[i]);
                BufferedImage image = render(map);
                Point2D.Double center = map.networkToScreen(50, 25);
                Point marker = canvasPoint(map, center);
                int x = marker.x, y = marker.y;

                assertEquals(colors[i].getRGB(), image.getRGB(x, y - 7),
                        "Both presentations use the shared fill for " + statuses[i]);
                assertEquals(colors[i].getRGB(), image.getRGB(x + 17, y),
                        "The rounded marker extends beyond the old circular marker");
                assertTrue(hasWhiteTextNearCenter(image, x, y), "Bus ID is drawn inside the marker");
            }
        }
    }

    @Test public void selectedBusKeepsTheSharedAccentHaloAndNavyOutline() {
        NetworkMapPanel map = busMap(false, BusStatus.EN_SERVICE);
        map.selectBus("BUS-1", false);
        BufferedImage selected = render(map);
        BufferedImage unselected = render(busMap(false, BusStatus.EN_SERVICE));
        Point2D.Double center = map.networkToScreen(50, 25);
        Point marker = canvasPoint(map, center);
        int x = marker.x, y = marker.y;

        Color outlinePixel = new Color(selected.getRGB(x + 22, y), true);
        int navyDistance = Math.abs(outlinePixel.getRed() - CityMoveTokens.NAVY.getRed())
                + Math.abs(outlinePixel.getGreen() - CityMoveTokens.NAVY.getGreen())
                + Math.abs(outlinePixel.getBlue() - CityMoveTokens.NAVY.getBlue());
        assertTrue(navyDistance < 40, "Selected marker outline uses the shared navy token.");
        assertNotEquals(unselected.getRGB(x + 26, y), selected.getRGB(x + 26, y));
    }

    @Test public void stationSelectionUsesTheStationCoordinates() {
        NetworkMapPanel map = sampleMap(); map.setSize(800, 500);
        Point2D.Double p = map.networkToScreen(0, 0);
        assertEquals("S1", map.selectStationAt(p.x, p.y).id);
        assertEquals("S1", map.getSelectedStationId());
    }

    private NetworkMapPanel sampleMap() {
        NetworkMapPanel map = new NetworkMapPanel();
        LineDTO line = new LineDTO("L1", "Ligne 1", "#1E88E5", new String[]{"S1", "S2"});
        StationDTO[] stations = {new StationDTO("S1", "Station 1", 0, 0), new StationDTO("S2", "Station 2", 100, 50)};
        BusDTO bus = new BusDTO("BUS-1", "AA-000", "L1", 50, 25, 30, BusStatus.EN_SERVICE, "S2", 1L);
        map.setNetwork(new LineDTO[]{line}, stations, new BusDTO[]{bus});
        return map;
    }

    private NetworkMapPanel busMap(boolean passenger, BusStatus status) {
        NetworkMapPanel map = new NetworkMapPanel(false, passenger);
        LineDTO line = new LineDTO("L1", "Line 1", "#2F6FED", new String[]{"S1", "S2"});
        StationDTO[] stations = {new StationDTO("S1", "A", 0, 0), new StationDTO("S2", "B", 100, 50)};
        BusDTO bus = new BusDTO("BUS-1", "P1", "L1", 50, 25, 30, status, "S2", 1L);
        map.setNetwork(new LineDTO[]{line}, stations, new BusDTO[]{bus});
        map.setLineFilter("L1");
        map.setSize(800, 500);
        map.doLayout();
        return map;
    }

    private BufferedImage render(NetworkMapPanel map) {
        BufferedImage image = new BufferedImage(800, 500, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        map.paint(graphics);
        graphics.dispose();
        return image;
    }

    private boolean hasWhiteTextNearCenter(BufferedImage image, int x, int y) {
        for (int px = x - 10; px <= x + 10; px++) {
            for (int py = y - 4; py <= y + 4; py++) {
                if (image.getRGB(px, py) == CityMoveTokens.SURFACE.getRGB()) return true;
            }
        }
        return false;
    }

    private Point canvasPoint(NetworkMapPanel map, Point2D.Double point) {
        java.awt.Component canvas = map.getComponent(1);
        return new Point((int) Math.round(point.x) + canvas.getX(),
                (int) Math.round(point.y) + canvas.getY());
    }
}

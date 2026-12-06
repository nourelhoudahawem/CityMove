package com.citymove.clients.common;

import com.citymove.corba.BusDTO;
import com.citymove.corba.LineDTO;
import com.citymove.corba.StationDTO;
import com.citymove.ui.icon.CityMoveIcons;
import com.citymove.ui.component.MapControls;

import javax.swing.BorderFactory;
import com.citymove.ui.theme.CityMoveTokens;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JToolBar;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** Interactive schematic view of the server's route, station and bus snapshots. */
public final class NetworkMapPanel extends JPanel {
    private static final Color BACKGROUND = CityMoveTokens.SUBTLE;
    private static final Color TEXT = CityMoveTokens.NAVY;
    private static final Color MUTED = CityMoveTokens.TEXT_SECONDARY;
    private static final Color[] FALLBACK_COLORS = {
            CityMoveTokens.LINE_1, CityMoveTokens.LINE_2, CityMoveTokens.LINE_3
    };

    private final MapCanvas canvas = new MapCanvas();
    private JLayeredPane passengerMapLayer;
    private final JComboBox<LineChoice> lineFilter = new JComboBox<LineChoice>();
    private final JLabel zoomLabel = new JLabel("100%");
    private LineDTO[] lines = new LineDTO[0];
    private StationDTO[] stations = new StationDTO[0];
    private BusDTO[] buses = new BusDTO[0];
    private String selectedLineId;
    /** Enables the public passenger map's faded network presentation without changing map/GPS behavior. */
    private boolean passengerPresentation;
    private String selectedBusId;
    private String selectedStationId;
    private Consumer<BusDTO> busSelectionListener;
    private Consumer<StationDTO> stationSelectionListener;
    private Consumer<String> lineFilterListener;
    private boolean rebuildingFilter;
    private double zoom = 1.0;
    private double panX;
    private double panY;
    private double minX;
    private double maxX = 1.0;
    private double minY;
    private double maxY = 1.0;

    public NetworkMapPanel() {
        this(true);
    }

    public NetworkMapPanel(boolean showLineFilter) {
        this(showLineFilter, false);
    }

    public NetworkMapPanel(boolean showLineFilter, boolean passengerPresentation) {
        super(new BorderLayout(0, 0));
        this.passengerPresentation = passengerPresentation;
        setBackground(BACKGROUND);
        canvas.setBackground(BACKGROUND);
        setBorder(BorderFactory.createLineBorder(CityMoveTokens.BORDER));
        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        toolbar.setBackground(CityMoveTokens.SURFACE);
        toolbar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, CityMoveTokens.BORDER),
                BorderFactory.createEmptyBorder(4, 6, 4, 6)));
        JLabel title = new JLabel("CityMove network");
        title.setFont(CityMoveTokens.font(Font.BOLD, 12));
        title.setForeground(CityMoveTokens.NAVY);
        toolbar.add(title);
        toolbar.addSeparator();
        lineFilter.setPrototypeDisplayValue(new LineChoice("Line 0 · Route", "L00"));
        lineFilter.setMaximumSize(new Dimension(136, 28));
        lineFilter.addActionListener(event -> {
            if (rebuildingFilter) return;
            Object selected = lineFilter.getSelectedItem();
            String id = selected instanceof LineChoice ? ((LineChoice) selected).id : null;
            selectedLineId = id;
            recenter();
            if (lineFilterListener != null) lineFilterListener.accept(id);
        });
        if (showLineFilter) {
            toolbar.add(lineFilter);
            toolbar.addSeparator();
        }
        add(toolbar, BorderLayout.NORTH);
        if (passengerPresentation) {
            final MapControls controls = new MapControls(
                    event -> setZoom(zoom * 1.2), event -> setZoom(zoom / 1.2), event -> recenter());
            passengerMapLayer = new JLayeredPane() {
                @Override public void doLayout() {
                    canvas.setBounds(0, 0, getWidth(), getHeight());
                    Dimension size = controls.getPreferredSize();
                    controls.setBounds(Math.max(0, getWidth() - size.width - 16), 16,
                            size.width, size.height);
                }
                @Override public Dimension getPreferredSize() { return canvas.getPreferredSize(); }
            };
            passengerMapLayer.setOpaque(false);
            passengerMapLayer.add(canvas, JLayeredPane.DEFAULT_LAYER);
            passengerMapLayer.add(controls, JLayeredPane.PALETTE_LAYER);
            add(passengerMapLayer, BorderLayout.CENTER);
        } else {
            JButton zoomOut = new JButton();
            JButton zoomIn = new JButton();
            JButton recenter = new JButton();
            CityMoveIcons.apply(zoomOut, CityMoveIcons.Name.MINUS, 15, CityMoveTokens.NAVY, "Zoom out");
            CityMoveIcons.apply(zoomIn, CityMoveIcons.Name.PLUS, 15, CityMoveTokens.NAVY, "Zoom in");
            CityMoveIcons.apply(recenter, CityMoveIcons.Name.RECENTER, 15, CityMoveTokens.NAVY, "Recenter map");
            zoomOut.setPreferredSize(new Dimension(26, 26));
            zoomIn.setPreferredSize(new Dimension(26, 26));
            recenter.setPreferredSize(new Dimension(26, 26));
            zoomOut.setMaximumSize(new Dimension(26, 26));
            zoomIn.setMaximumSize(new Dimension(26, 26));
            recenter.setMaximumSize(new Dimension(26, 26));
            zoomLabel.setFont(CityMoveTokens.font(Font.BOLD, 12));
            zoomLabel.setForeground(CityMoveTokens.TEXT_SECONDARY);
            zoomLabel.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 4));
            zoomOut.addActionListener(event -> setZoom(zoom / 1.2));
            zoomIn.addActionListener(event -> setZoom(zoom * 1.2));
            recenter.addActionListener(event -> recenter());
            toolbar.add(zoomOut); toolbar.add(zoomIn); toolbar.add(zoomLabel); toolbar.addSeparator(); toolbar.add(recenter);
            add(canvas, BorderLayout.CENTER);
        }
        add(legend(), BorderLayout.SOUTH);
        setPreferredSize(new Dimension(620, 420));
    }

    @Override public void doLayout() {
        super.doLayout();
        if (passengerMapLayer != null) passengerMapLayer.doLayout();
    }

    public void setNetwork(LineDTO[] lines, StationDTO[] stations, BusDTO[] buses) {
        this.lines = lines == null ? new LineDTO[0] : lines.clone();
        this.stations = stations == null ? new StationDTO[0] : stations.clone();
        this.buses = buses == null ? new BusDTO[0] : buses.clone();
        rebuildLineFilter();
        canvas.repaint();
    }

    public void setLineFilter(String lineId) {
        selectedLineId = lineId;
        for (int i = 0; i < lineFilter.getItemCount(); i++) {
            LineChoice choice = lineFilter.getItemAt(i);
            if (lineId == null ? choice.id == null : lineId.equals(choice.id)) {
                lineFilter.setSelectedIndex(i);
                break;
            }
        }
        canvas.repaint();
    }

    public String getLineFilter() { return selectedLineId; }
    public String getSelectedBusId() { return selectedBusId; }
    public String getSelectedStationId() { return selectedStationId; }
    public double getZoom() { return zoom; }
    public void panBy(double dx, double dy) { panX += dx; panY += dy; canvas.repaint(); }

    public void setOnBusSelected(Consumer<BusDTO> listener) { busSelectionListener = listener; }
    public void setOnStationSelected(Consumer<StationDTO> listener) { stationSelectionListener = listener; }
    public void setOnLineFilterChanged(Consumer<String> listener) { lineFilterListener = listener; }

    public void selectBus(String busId, boolean notify) {
        selectedBusId = busId;
        if (notify && busSelectionListener != null) busSelectionListener.accept(findBus(busId));
        canvas.repaint();
    }

    public void selectStation(String stationId, boolean notify) {
        selectedStationId = stationId;
        if (notify && stationSelectionListener != null) stationSelectionListener.accept(findStation(stationId));
        canvas.repaint();
    }

    public List<String> getVisibleBusIds() {
        List<String> ids = new ArrayList<String>();
        for (BusDTO bus : buses) if (isVisible(bus)) ids.add(bus.id);
        return Collections.unmodifiableList(ids);
    }

    public void recenter() {
        zoom = 1.0; panX = 0.0; panY = 0.0;
        updateZoomLabel(); canvas.repaint();
    }

    public void setZoom(double newZoom) {
        if (!Double.isFinite(newZoom)) return;
        zoom = Math.max(0.65, Math.min(4.0, newZoom));
        updateZoomLabel(); canvas.repaint();
    }

    /** Screen/network conversion is exposed so the map's viewport math can be tested without a display. */
    public Point2D.Double networkToScreen(double x, double y) {
        updateBounds();
        double scale = scale();
        return new Point2D.Double(viewportWidth() / 2.0 + (x - centerX()) * scale * zoom + panX,
                viewportHeight() / 2.0 - (y - centerY()) * scale * zoom + panY);
    }

    public Point2D.Double screenToNetwork(double screenX, double screenY) {
        updateBounds();
        double scale = scale() * zoom;
        return new Point2D.Double(centerX() + (screenX - viewportWidth() / 2.0 - panX) / scale,
                centerY() - (screenY - viewportHeight() / 2.0 - panY) / scale);
    }

    public BusDTO selectBusAt(double screenX, double screenY) {
        List<BusDTO> matches = new ArrayList<BusDTO>();
        for (BusDTO bus : buses) {
            if (!isVisible(bus) || !Double.isFinite(bus.x) || !Double.isFinite(bus.y)) continue;
            Point2D point = networkToScreen(bus.x, bus.y);
            if (point.distance(screenX, screenY) <= 16.0) matches.add(bus);
        }
        if (matches.isEmpty()) return null;
        int index = -1;
        for (int i = 0; i < matches.size(); i++) if (matches.get(i).id.equals(selectedBusId)) index = i;
        BusDTO chosen = matches.get((index + 1) % matches.size());
        selectedStationId = null;
        selectedBusId = chosen.id;
        canvas.repaint();
        if (busSelectionListener != null) busSelectionListener.accept(chosen);
        return chosen;
    }

    public StationDTO selectStationAt(double screenX, double screenY) {
        StationDTO closest = null; double nearest = 14.0;
        for (StationDTO station : stations) {
            if (!stationVisible(station)) continue;
            Point2D point = networkToScreen(station.x, station.y);
            double distance = point.distance(screenX, screenY);
            if (distance < nearest) { nearest = distance; closest = station; }
        }
        if (closest != null) {
            selectedStationId = closest.id; selectedBusId = null; canvas.repaint();
            if (stationSelectionListener != null) stationSelectionListener.accept(closest);
        }
        return closest;
    }

    private JPanel legend() {
        JPanel legend = new JPanel(new java.awt.FlowLayout(
                passengerPresentation ? java.awt.FlowLayout.LEFT : java.awt.FlowLayout.RIGHT,
                10, passengerPresentation ? 8 : 4));
        legend.setBackground(CityMoveTokens.SURFACE);
        legend.setBorder(passengerPresentation
                ? BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(CityMoveTokens.BORDER),
                        BorderFactory.createEmptyBorder(0, 12, 0, 12))
                : BorderFactory.createMatteBorder(1, 0, 0, 0, CityMoveTokens.BORDER));
        legend.add(legendItem(CityMoveTokens.ACTIVE, passengerPresentation?"On time":"Active"));
        legend.add(legendItem(CityMoveTokens.DELAYED, "Delayed"));
        legend.add(legendItem(CityMoveTokens.BROKEN, passengerPresentation?"Out of service":"Broken down"));
        legend.add(legendItem(CityMoveTokens.OFFLINE, "Offline"));
        legend.add(legendItem(CityMoveTokens.NAVY, "Station"));
        return legend;
    }

    private JPanel legendItem(Color color, String text) {
        JPanel item = new JPanel(new BorderLayout(5, 0)); item.setOpaque(false);
        JPanel dot = new JPanel() {
            @Override protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(color);
                g.fillOval(1, (getHeight() - 8) / 2, 8, 8);
                g.dispose();
            }
        };
        dot.setOpaque(false); dot.setPreferredSize(new Dimension(10, 14));
        item.add(dot, BorderLayout.WEST);
        JLabel label = new JLabel(text); label.setFont(CityMoveTokens.font(Font.PLAIN, 11)); label.setForeground(MUTED);
        item.add(label, BorderLayout.CENTER); return item;
    }

    private void rebuildLineFilter() {
        rebuildingFilter = true;
        try {
        Object current = lineFilter.getSelectedItem();
        boolean hadFilter = lineFilter.getItemCount() > 0;
        lineFilter.removeAllItems();
        lineFilter.addItem(new LineChoice("All lines", null));
        for (LineDTO line : lines) lineFilter.addItem(new LineChoice(line.id + " · " + line.name, line.id));
        String desired = selectedLineId;
        if (desired == null && current instanceof LineChoice && ((LineChoice) current).id != null)
            desired = ((LineChoice) current).id;
        if (desired != null) {
            for (int i = 0; i < lineFilter.getItemCount(); i++) {
                if (desired.equals(lineFilter.getItemAt(i).id)) { lineFilter.setSelectedIndex(i); break; }
            }
        } else {
            lineFilter.setSelectedIndex(0);
        }
        if (hadFilter && desired == null) selectedLineId = null;
        } finally { rebuildingFilter = false; }
    }

    private JPanel content() { return canvas; }

    private boolean isVisible(BusDTO bus) { return bus != null && (passengerPresentation || selectedLineId == null || selectedLineId.equals(bus.lineId)); }
    private BusDTO findBus(String id) { if (id != null) for (BusDTO bus : buses) if (id.equals(bus.id)) return bus; return null; }
    private StationDTO findStation(String id) { if (id != null) for (StationDTO station : stations) if (id.equals(station.id)) return station; return null; }

    private Color lineColor(LineDTO line, int index) {
        if (line != null) {
            if ("L1".equals(line.id)) return CityMoveTokens.LINE_1;
            if ("L2".equals(line.id)) return CityMoveTokens.LINE_2;
            if ("L3".equals(line.id)) return CityMoveTokens.LINE_3;
        }
        try { return Color.decode(line.colorHex); }
        catch (RuntimeException ex) { return FALLBACK_COLORS[index % FALLBACK_COLORS.length]; }
    }

    private Color busColor(BusDTO bus) {
        if (bus.status == null) return CityMoveTokens.OFFLINE;
        switch (bus.status.value()) {
            case com.citymove.corba.BusStatus._EN_SERVICE: return CityMoveTokens.ACTIVE;
            case com.citymove.corba.BusStatus._EN_RETARD: return CityMoveTokens.DELAYED;
            case com.citymove.corba.BusStatus._EN_PANNE: return CityMoveTokens.BROKEN;
            default: return CityMoveTokens.OFFLINE;
        }
    }

    private void updateBounds() {
        boolean first = true;
        for (StationDTO station : stations) {
            if (!stationVisible(station) || !Double.isFinite(station.x) || !Double.isFinite(station.y)) continue;
            if (first) { minX = maxX = station.x; minY = maxY = station.y; first = false; }
            else { minX = Math.min(minX, station.x); maxX = Math.max(maxX, station.x); minY = Math.min(minY, station.y); maxY = Math.max(maxY, station.y); }
        }
        if (first) { minX = minY = 0.0; maxX = maxY = 1.0; }
        if (Math.abs(maxX - minX) < 1.0e-6) { minX -= 1.0; maxX += 1.0; }
        if (Math.abs(maxY - minY) < 1.0e-6) { minY -= 1.0; maxY += 1.0; }
    }

    private boolean stationVisible(StationDTO station) {
        if (passengerPresentation) return true;
        if (selectedLineId == null) return true;
        for (LineDTO line : lines) if (selectedLineId.equals(line.id))
            for (String id : line.stationIds) if (station.id.equals(id)) return true;
        return false;
    }

    private double scale() {
        updateBounds();
        int w = viewportWidth(), h = viewportHeight();
        int marginX = Math.min(100, Math.max(40, w / 8));
        int marginY = Math.min(100, Math.max(36, h / 5));
        return Math.max(0.05, Math.min(Math.max(1, w - marginX) / (maxX - minX),
                Math.max(1, h - marginY) / (maxY - minY)));
    }
    private int viewportWidth() { return canvas.getWidth() > 0 ? canvas.getWidth() : getWidth(); }
    private int viewportHeight() { return canvas.getHeight() > 0 ? canvas.getHeight() : getHeight(); }
    private double centerX() { return (minX + maxX) / 2.0; }
    private double centerY() { return (minY + maxY) / 2.0; }
    private void updateZoomLabel() { zoomLabel.setText((int) Math.round(zoom * 100.0) + "%"); }

    private final class MapCanvas extends JPanel {
        private Point dragStart;
        private double dragPanX, dragPanY;

        MapCanvas() {
            setBackground(BACKGROUND);
            setToolTipText("");
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            MouseAdapter mouse = new MouseAdapter() {
                @Override public void mousePressed(MouseEvent event) {
                    dragStart = event.getPoint(); dragPanX = panX; dragPanY = panY;
                }
                @Override public void mouseDragged(MouseEvent event) {
                    if (dragStart == null) return;
                    panX = dragPanX + event.getX() - dragStart.x;
                    panY = dragPanY + event.getY() - dragStart.y;
                    repaint();
                }
                @Override public void mouseReleased(MouseEvent event) {
                    if (dragStart != null && dragStart.distance(event.getPoint()) < 4.0) selectAt(event.getX(), event.getY());
                    dragStart = null;
                }
                @Override public void mouseWheelMoved(MouseWheelEvent event) {
                    double factor = event.getWheelRotation() < 0 ? 1.15 : 1.0 / 1.15;
                    zoomAt(event.getX(), event.getY(), factor);
                }
                @Override public void mouseMoved(MouseEvent event) { setToolTipText(tooltipAt(event.getX(), event.getY())); }
            };
            addMouseListener(mouse); addMouseMotionListener(mouse); addMouseWheelListener(mouse);
        }

        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(CityMoveTokens.GRID);
            for (int x=0;x<getWidth();x+=40) g.drawLine(x,0,x,getHeight());
            for (int y=0;y<getHeight();y+=40) g.drawLine(0,y,getWidth(),y);
            updateBounds();
            drawRoutes(g);
            drawStations(g);
            List<Rectangle> busBounds = drawBuses(g);
            drawStationLabels(g, busBounds);
            g.dispose();
        }

        private void drawRoutes(Graphics2D g) {
            for (int i = 0; i < lines.length; i++) {
                LineDTO line = lines[i];
                if (line.stationIds == null || line.stationIds.length < 2) continue;
                boolean selected = selectedLineId != null && selectedLineId.equals(line.id);
                Color color = lineColor(line, i);
                g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), passengerPresentation ? (selected ? 255 : 72) : (selectedLineId == null || selected ? 205 : 45)));
                g.setStroke(new BasicStroke(passengerPresentation && selected ? 10.0f : selected && selectedLineId != null ? 6.0f : 4.0f,
                        BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                for (int j = 0; j < line.stationIds.length - 1; j++) {
                    StationDTO from = findStation(line.stationIds[j]), to = findStation(line.stationIds[j + 1]);
                    if (from == null || to == null) continue;
                    Point2D a = networkToScreen(from.x, from.y), b = networkToScreen(to.x, to.y);
                    g.drawLine((int) a.getX(), (int) a.getY(), (int) b.getX(), (int) b.getY());
                }
            }
        }

        private void drawStations(Graphics2D g) {
            for (StationDTO station : stations) {
                if (!stationVisible(station) || !Double.isFinite(station.x) || !Double.isFinite(station.y)) continue;
                Point2D point = networkToScreen(station.x, station.y);
                int x = (int) point.getX(), y = (int) point.getY();
                boolean selected = station.id.equals(selectedStationId);
                boolean onSelectedLine = isStationOnSelectedLine(station);
                if (passengerPresentation && selectedLineId != null) g.setComposite(java.awt.AlphaComposite.SrcOver.derive(onSelectedLine ? 0.90f : 0.35f));
                g.setColor(selected ? CityMoveTokens.ACCENT_BRIGHT : CityMoveTokens.SURFACE);
                g.fillOval(x - (selected ? 8 : 6), y - (selected ? 8 : 6), selected ? 16 : 12, selected ? 16 : 12);
                g.setColor(CityMoveTokens.NAVY); g.setStroke(new BasicStroke(2.0f));
                g.drawOval(x - (selected ? 8 : 6), y - (selected ? 8 : 6), selected ? 16 : 12, selected ? 16 : 12);
                g.setComposite(java.awt.AlphaComposite.SrcOver);
            }
        }

        private List<Rectangle> drawBuses(Graphics2D g) {
            List<Rectangle> drawnBounds = new ArrayList<Rectangle>();
            List<PassengerBusLabel> passengerLabels = new ArrayList<PassengerBusLabel>();
            for (BusDTO bus : buses) {
                if (!NetworkMapPanel.this.isVisible(bus) || !Double.isFinite(bus.x) || !Double.isFinite(bus.y)) continue;
                Point2D point = networkToScreen(bus.x, bus.y);
                int x = (int) point.getX(), y = (int) point.getY();
                boolean selected = bus.id.equals(selectedBusId);
                boolean onSelectedLine = selectedLineId == null || selectedLineId.equals(bus.lineId);
                boolean separatePassengerLabel = passengerPresentation && passengerMarkerCollides(bus, x, y);
                if (passengerPresentation && selectedLineId != null) g.setComposite(java.awt.AlphaComposite.SrcOver.derive(onSelectedLine ? 1.0f : 0.35f));
                int width, height, left, top;
                if (separatePassengerLabel) {
                    width = selected ? 18 : 14; height = width;
                    left = x - width / 2; top = y - height / 2;
                    if (selected) { Color halo=CityMoveTokens.ACCENT_BRIGHT;g.setColor(new Color(halo.getRed(),halo.getGreen(),halo.getBlue(),56));g.fillOval(x - 24, y - 24, 48, 48); }
                    g.setColor(busColor(bus));g.fillOval(left,top,width,height);
                    g.setColor(selected?CityMoveTokens.NAVY:CityMoveTokens.SURFACE);g.setStroke(new BasicStroke(selected?2.5f:2.0f));g.drawOval(left,top,width,height);
                    passengerLabels.add(new PassengerBusLabel(bus.id,x,y,onSelectedLine,selected));
                } else {
                    if (selected) { Color halo=CityMoveTokens.ACCENT_BRIGHT;g.setColor(new Color(halo.getRed(),halo.getGreen(),halo.getBlue(),56));g.fillOval(x - 28, y - 28, 56, 56); }
                    g.setColor(busColor(bus));width=passengerPresentation?48:(selected?44:40);height=width/2;left=x-width/2;top=y-height/2;
                    g.fillRoundRect(left,top,width,height,12,12);g.setColor(selected?CityMoveTokens.NAVY:CityMoveTokens.SURFACE);
                    g.setStroke(new BasicStroke(selected?2.5f:2.0f));g.drawRoundRect(left,top,width,height,12,12);
                    g.setFont(CityMoveTokens.font(Font.BOLD,11));g.setColor(CityMoveTokens.SURFACE);java.awt.FontMetrics metrics=g.getFontMetrics();
                    g.drawString(bus.id,x-metrics.stringWidth(bus.id)/2,y+(metrics.getAscent()-metrics.getDescent())/2);
                }
                g.setComposite(java.awt.AlphaComposite.SrcOver);
                drawnBounds.add(new Rectangle(left - 2, top - 2, width + 4, height + 4));
            }
            if (passengerPresentation) drawPassengerBusLabels(g, passengerLabels, drawnBounds);
            return drawnBounds;
        }

        private boolean passengerMarkerCollides(BusDTO bus,int x,int y){
            Rectangle marker=new Rectangle(x-25,y-13,50,26);
            for(BusDTO other:buses){if(other==null||other==bus||!NetworkMapPanel.this.isVisible(other)||!Double.isFinite(other.x)||!Double.isFinite(other.y))continue;Point2D p=networkToScreen(other.x,other.y);if(marker.intersects(new Rectangle((int)p.getX()-25,(int)p.getY()-13,50,26)))return true;}
            return false;
        }

        private void drawPassengerBusLabels(Graphics2D g, List<PassengerBusLabel> labels, List<Rectangle> occupied) {
            List<Rectangle> placed = new ArrayList<Rectangle>();
            int maxW = Math.max(40, getWidth() - 4), maxH = Math.max(40, getHeight() - 4);
            for (PassengerBusLabel label : labels) {
                g.setFont(CityMoveTokens.font(Font.BOLD, 11));java.awt.FontMetrics fm=g.getFontMetrics();
                int padX=5,padY=2,w=fm.stringWidth(label.id)+padX*2,h=fm.getHeight()+padY*2,r=12;
                Rectangle[] candidates = new Rectangle[] {
                        new Rectangle(label.x+r+5,label.y-h/2,w,h), new Rectangle(label.x-w-r-5,label.y-h/2,w,h),
                        new Rectangle(label.x-w/2,label.y-h-r-5,w,h), new Rectangle(label.x-w/2,label.y+r+5,w,h),
                        new Rectangle(label.x+r+7,label.y-h-r-3,w,h), new Rectangle(label.x+r+7,label.y+r+3,w,h),
                        new Rectangle(label.x-w-r-7,label.y-h-r-3,w,h), new Rectangle(label.x-w-r-7,label.y+r+3,w,h),
                        new Rectangle(label.x+r+28,label.y-h/2,w,h), new Rectangle(label.x-w-r-28,label.y-h/2,w,h)
                };
                Rectangle chosen=chooseLabelRect(candidates,occupied,placed,maxW,maxH);placed.add(chosen);occupied.add(chosen);
                int anchorX=Math.max(chosen.x,Math.min(label.x,chosen.x+chosen.width));
                int anchorY=Math.max(chosen.y,Math.min(label.y,chosen.y+chosen.height));
                g.setComposite(java.awt.AlphaComposite.SrcOver.derive(label.onSelectedLine?1.0f:0.55f));
                g.setColor(new Color(93,108,128,155));g.setStroke(new BasicStroke(1.0f));g.drawLine(label.x,label.y,anchorX,anchorY);
                g.setColor(new Color(255,255,255,238));g.fillRoundRect(chosen.x,chosen.y,chosen.width,chosen.height,8,8);
                g.setColor(label.selected?CityMoveTokens.ACCENT_TEXT:new Color(208,217,229));g.drawRoundRect(chosen.x,chosen.y,chosen.width,chosen.height,8,8);
                g.setColor(TEXT);g.drawString(label.id,chosen.x+padX,chosen.y+padY+fm.getAscent());
                g.setComposite(java.awt.AlphaComposite.SrcOver);
            }
        }

        private final class PassengerBusLabel {
            final String id;final int x,y;final boolean onSelectedLine,selected;
            PassengerBusLabel(String id,int x,int y,boolean onSelectedLine,boolean selected){this.id=id;this.x=x;this.y=y;this.onSelectedLine=onSelectedLine;this.selected=selected;}
        }

        private void drawStationLabels(Graphics2D g, List<Rectangle> busBounds) {
            List<Rectangle> placed = new ArrayList<Rectangle>();
            int maxW = Math.max(40, getWidth() - 4);
            int maxH = Math.max(40, getHeight() - 4);
            for (StationDTO station : stations) {
                if (!stationVisible(station) || !Double.isFinite(station.x) || !Double.isFinite(station.y)) continue;
                Point2D point = networkToScreen(station.x, station.y);
                int x = (int) point.getX(), y = (int) point.getY();
                boolean selected = station.id.equals(selectedStationId);
                boolean onSelectedLine = isStationOnSelectedLine(station);
                if (passengerPresentation && selectedLineId != null) {
                    g.setComposite(java.awt.AlphaComposite.SrcOver.derive(onSelectedLine ? 1.0f : 0.65f));
                }
                Font labelFont = CityMoveTokens.font(onSelectedLine ? Font.BOLD : Font.PLAIN,
                        passengerPresentation ? 12 : 11);
                g.setFont(labelFont);
                java.awt.FontMetrics fm = g.getFontMetrics();
                String label = station.name == null ? station.id : station.name;
                int padX = 5, padY = 2;
                int pillW = fm.stringWidth(label) + padX * 2;
                int pillH = fm.getHeight() + padY * 2;
                int r = selected ? 9 : 7;
                Rectangle[] candidates = new Rectangle[] {
                        new Rectangle(x + r + 3, y - pillH - 2, pillW, pillH),
                        new Rectangle(x + r + 3, y + 3, pillW, pillH),
                        new Rectangle(x - r - 3 - pillW, y - pillH - 2, pillW, pillH),
                        new Rectangle(x - r - 3 - pillW, y + 3, pillW, pillH),
                        new Rectangle(x - pillW / 2, y - r - 4 - pillH, pillW, pillH),
                        new Rectangle(x - pillW / 2, y + r + 4, pillW, pillH),
                        new Rectangle(x + r + 26, y - pillH - 6, pillW, pillH),
                        new Rectangle(x + r + 26, y + 8, pillW, pillH)
                };
                Rectangle chosen = chooseLabelRect(candidates, busBounds, placed, maxW, maxH);
                placed.add(chosen);
                g.setColor(new Color(255, 255, 255, 228));
                g.fillRoundRect(chosen.x, chosen.y, chosen.width, chosen.height, 8, 8);
                g.setColor(new Color(208, 217, 229, 210));
                g.setStroke(new BasicStroke(1.0f));
                g.drawRoundRect(chosen.x, chosen.y, chosen.width, chosen.height, 8, 8);
                g.setColor(TEXT);
                g.drawString(label, chosen.x + padX, chosen.y + padY + fm.getAscent());
                g.setComposite(java.awt.AlphaComposite.SrcOver);
            }
        }

        private Rectangle chooseLabelRect(Rectangle[] candidates, List<Rectangle> busBounds,
                                          List<Rectangle> placed, int maxW, int maxH) {
            Rectangle best = candidates[0];
            long bestScore = Long.MAX_VALUE;
            for (Rectangle cand : candidates) {
                Rectangle box = new Rectangle(
                        Math.max(4, Math.min(maxW - cand.width, cand.x)),
                        Math.max(4, Math.min(maxH - cand.height, cand.y)),
                        cand.width, cand.height);
                long score = overlapArea(box, busBounds) * 4L + overlapArea(box, placed) * 3L;
                if (box.x != cand.x || box.y != cand.y) score += 200L;
                if (score == 0L) return box;
                if (score < bestScore) {
                    bestScore = score;
                    best = box;
                }
            }
            return best;
        }

        private long overlapArea(Rectangle box, List<Rectangle> others) {
            long total = 0L;
            for (Rectangle other : others) {
                Rectangle inter = box.intersection(other);
                if (!inter.isEmpty()) {
                    total += (long) inter.width * (long) inter.height;
                }
            }
            return total;
        }

        private void selectAt(double x, double y) {
            BusDTO bus = selectBusAt(x, y);
            if (bus != null) return;
            StationDTO closest = selectStationAt(x, y);
            if (closest != null) {
                return;
            } else {
                selectedBusId = null; selectedStationId = null; repaint();
                if (busSelectionListener != null) busSelectionListener.accept(null);
                if (stationSelectionListener != null) stationSelectionListener.accept(null);
            }
        }

        private void zoomAt(double x, double y, double factor) {
            double oldZoom = zoom;
            setZoom(oldZoom * factor);
            double actualFactor = zoom / oldZoom;
            panX += (x - viewportWidth() / 2.0 - panX) * (1.0 - actualFactor);
            panY += (y - viewportHeight() / 2.0 - panY) * (1.0 - actualFactor);
            repaint();
        }

        private String tooltipAt(double x, double y) {
            for (BusDTO bus : buses) if (NetworkMapPanel.this.isVisible(bus) && networkToScreen(bus.x, bus.y).distance(x, y) <= 14.0)
                return bus.id + " · " + bus.lineId + " · " + bus.status + " · " + Math.round(bus.speedKmh) + " km/h";
            for (StationDTO station : stations) if (stationVisible(station) && networkToScreen(station.x, station.y).distance(x, y) <= 12.0)
                return (station.name == null ? station.id : station.name) + " · " + station.id;
            return "Glisser pour déplacer · molette pour zoomer";
        }
    }

    private boolean isStationOnSelectedLine(StationDTO station) {
        if (selectedLineId == null) return true;
        for (LineDTO line : lines) if (selectedLineId.equals(line.id) && line.stationIds != null)
            for (String id : line.stationIds) if (station.id.equals(id)) return true;
        return false;
    }

    private static final class LineChoice {
        final String label; final String id;
        LineChoice(String label, String id) { this.label = label; this.id = id; }
        @Override public String toString() { return label; }
    }
}

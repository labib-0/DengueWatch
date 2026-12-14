package com.denguewatch.ui;

import com.denguewatch.model.Block;
import com.denguewatch.model.BlockStatus;
import com.denguewatch.model.City;
import com.denguewatch.model.Zone;
import com.denguewatch.service.BlockService;
import com.denguewatch.storage.MapPositionStore;
import com.denguewatch.storage.OsmTileClient;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToolTip;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Calm continuous map view for DengueWatch Dhaka.
 * Primary basemap: CARTO light raster tiles without labels (standard and Retina @2x).
 * Fallback: faded standard OpenStreetMap tiles (or faded static PNGs offline).
 * Draws risk markers (Red 40px, Yellow 32px, Green 14px dot), centered non-overlapping labels,
 * star badge on My area, dark ring on selected area, and in-bounds controls with 12px margins.
 */
public class MapPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    public static final int MIN_ZOOM = 7;
    public static final int MAX_ZOOM = 15;
    private static final int COUNTRY_MAX_ZOOM = 9;
    private static final int CITY_MAX_ZOOM = 13;

    private static final int DHAKA_DEFAULT_ZOOM = 12;
    private static final int AREA_FOCUS_ZOOM = 14;
    private static final double DHAKA_CENTER_LAT = 23.782;
    private static final double DHAKA_CENTER_LON = 90.392;

    // Geographic pan bounds keeping camera near Bangladesh
    public static final double MIN_LAT = 20.0;
    public static final double MAX_LAT = 27.0;
    public static final double MIN_LON = 87.5;
    public static final double MAX_LON = 93.2;

    // Marker sizes specified in diameter -> circle radii (40px, 32px, 14px dot)
    public static final int RED_RADIUS = 20;
    public static final int YELLOW_RADIUS = 16;
    public static final int GREEN_RADIUS = 7;

    private static final int CONTROL_MARGIN = 12;
    private static final Color CANVAS_BG = new Color(242, 245, 248);
    private static final Color SELECTED_RING_COLOR = new Color(15, 23, 42);
    private static final Color YOU_ARE_HERE_BLUE = new Color(29, 78, 216);
    private static final int PIN_HEAD_RADIUS = 14;
    private static final int PIN_HEIGHT_ABOVE_TIP = 34;

    private final BlockService blockService;
    private final MapPositionStore positionStore;
    private final OsmTileClient tileClient;
    private final Consumer<Block> onBlockSelected;
    private final Consumer<Zone> onZoneSelected;

    private double viewLat = DHAKA_CENTER_LAT;
    private double viewLon = DHAKA_CENTER_LON;
    private int viewZoom = DHAKA_DEFAULT_ZOOM;

    private String selectedBlockId;
    private String myAreaBlockId;
    private String hoveredMarkerId;

    private volatile BufferedImage bangladeshImg;
    private volatile BufferedImage dhakaImg;
    private volatile BufferedImage mirpurImg;
    private final Timer tileRepaintTimer;

    private final JButton myAreaJumpBtn = new JButton("My area");
    private final JButton dhakaJumpBtn = new JButton("Dhaka");
    private final JButton zoomInBtn = new JButton("+");
    private final JButton zoomOutBtn = new JButton("−");
    private final JPanel bottomBar = new JPanel(new BorderLayout(10, 4));
    private final JLabel attributionLabel = new JLabel("© OpenStreetMap contributors");
    private JLabel greenLegendLabel;

    private final ArrayList<MarkerHit> lastRenderedHits = new ArrayList<>();

    public MapPanel(BlockService blockService,
                    MapPositionStore positionStore,
                    Consumer<Block> onBlockSelected,
                    Consumer<Zone> onZoneSelected) {
        this(blockService, positionStore, new OsmTileClient(), onBlockSelected, onZoneSelected);
    }

    public MapPanel(BlockService blockService,
                    MapPositionStore positionStore,
                    OsmTileClient tileClient,
                    Consumer<Block> onBlockSelected,
                    Consumer<Zone> onZoneSelected) {
        this.blockService = blockService;
        this.positionStore = positionStore;
        this.tileClient = tileClient;
        this.onBlockSelected = onBlockSelected;
        this.onZoneSelected = onZoneSelected;
        this.tileRepaintTimer = new Timer(20, e -> {
            updateAttributionLabel();
            repaint();
        });
        this.tileRepaintTimer.setRepeats(false);

        loadOfflineFallbackImagesAsync();

        setLayout(new BorderLayout());
        setBackground(CANVAS_BG);
        setPreferredSize(new Dimension(720, 560));

        buildOverlayControls();
        installMouseHandlers();
        updateAttributionLabel();
        updateLegendGreenLabel();
        updateZoomButtons();
    }

    private void loadOfflineFallbackImagesAsync() {
        Thread loader = new Thread(() -> {
            bangladeshImg = OsmTileClient.fadeCalmBasemap(loadImage("bangladesh.png"));
            dhakaImg = OsmTileClient.fadeCalmBasemap(loadImage("dhaka.png"));
            mirpurImg = OsmTileClient.fadeCalmBasemap(loadImage("mirpur.png"));
            if (tileClient.isOfflineDetected()) {
                SwingUtilities.invokeLater(this::repaint);
            }
        }, "offline-map-loader");
        loader.setDaemon(true);
        loader.start();
    }

    private BufferedImage loadImage(String fileName) {
        try (InputStream stream = getClass().getResourceAsStream("/images/" + fileName)) {
            if (stream != null) {
                return ImageIO.read(stream);
            }
        } catch (IOException ignored) {
        }
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader != null) {
            try (InputStream stream = loader.getResourceAsStream("images/" + fileName)) {
                if (stream != null) {
                    return ImageIO.read(stream);
                }
            } catch (IOException ignored) {
            }
        }
        Path[] candidates = {
            Paths.get("resources", "images", fileName),
            Paths.get(".", "resources", "images", fileName)
        };
        for (Path diskPath : candidates) {
            if (Files.exists(diskPath)) {
                try {
                    return ImageIO.read(diskPath.toFile());
                } catch (IOException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    private void buildOverlayControls() {
        // Top-right jump buttons: [My area] [Dhaka] with 12 px outer margins
        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        topBar.setOpaque(false);
        topBar.setBorder(BorderFactory.createEmptyBorder(CONTROL_MARGIN, CONTROL_MARGIN, 0, CONTROL_MARGIN - 8));

        UiStyle.styleSecondaryButton(myAreaJumpBtn, 40);
        UiStyle.styleSecondaryButton(dhakaJumpBtn, 40);
        myAreaJumpBtn.setEnabled(false);
        myAreaJumpBtn.setToolTipText("Pick your area to enable My area quick jump");
        dhakaJumpBtn.setToolTipText("Zoom out to view all 8 Dhaka zones");

        myAreaJumpBtn.addActionListener(e -> jumpToMyArea());
        dhakaJumpBtn.addActionListener(e -> jumpToDhaka());

        topBar.add(myAreaJumpBtn);
        topBar.add(dhakaJumpBtn);
        add(topBar, BorderLayout.NORTH);

        // Right-side zoom buttons: [+] [-] with 12 px outer margins
        JPanel rightControls = new JPanel();
        rightControls.setLayout(new BoxLayout(rightControls, BoxLayout.Y_AXIS));
        rightControls.setOpaque(false);
        rightControls.setBorder(BorderFactory.createEmptyBorder(CONTROL_MARGIN, 0, CONTROL_MARGIN, CONTROL_MARGIN));

        styleZoomButton(zoomInBtn);
        styleZoomButton(zoomOutBtn);
        zoomInBtn.setToolTipText("Zoom in (max level " + MAX_ZOOM + ")");
        zoomOutBtn.setToolTipText("Zoom out");
        zoomInBtn.addActionListener(e -> adjustZoom(1));
        zoomOutBtn.addActionListener(e -> adjustZoom(-1));

        rightControls.add(Box.createVerticalGlue());
        rightControls.add(zoomInBtn);
        rightControls.add(Box.createVerticalStrut(6));
        rightControls.add(zoomOutBtn);
        add(rightControls, BorderLayout.EAST);

        // Bottom bar: one small 3-item legend + always-visible attribution
        bottomBar.setBackground(new Color(255, 255, 255, 245));
        bottomBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UiStyle.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(6, CONTROL_MARGIN, 6, CONTROL_MARGIN)));
        bottomBar.addMouseListener(new MouseAdapter() { });

        JPanel legend = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        legend.setOpaque(false);
        legend.add(makeLegendItem("! High risk", UiStyle.STATUS_RED, Color.WHITE));
        legend.add(makeLegendItem("~ Stay careful", UiStyle.STATUS_YELLOW, new Color(45, 35, 5)));
        greenLegendLabel = makeLegendItem(
                UiStyle.checkSymbol(UiStyle.BODY_FONT) + " " + computeLegendGreenText(),
                UiStyle.STATUS_GREEN, Color.WHITE);
        legend.add(greenLegendLabel);

        attributionLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        attributionLabel.setForeground(UiStyle.TEXT_MUTED);

        bottomBar.add(legend, BorderLayout.WEST);
        bottomBar.add(attributionLabel, BorderLayout.EAST);
        add(bottomBar, BorderLayout.SOUTH);
    }

    private void styleZoomButton(JButton btn) {
        btn.setFont(new Font("SansSerif", Font.BOLD, 20));
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        Dimension size = new Dimension(44, 44);
        btn.setPreferredSize(size);
        btn.setMinimumSize(size);
        btn.setMaximumSize(size);
        btn.setAlignmentX(CENTER_ALIGNMENT);
    }

    private JLabel makeLegendItem(String text, Color bg, Color fg) {
        JLabel label = new JLabel(text);
        label.setOpaque(true);
        label.setBackground(bg);
        label.setForeground(fg);
        label.setFont(new Font("SansSerif", Font.BOLD, 12));
        label.setBorder(BorderFactory.createEmptyBorder(2, 8, 2, 8));
        return label;
    }

    private void installMouseHandlers() {
        MouseAdapter mouseAdapter = new MouseAdapter() {
            private Point dragStart;
            private double startWorldX;
            private double startWorldY;
            private boolean dragged;

            @Override
            public void mousePressed(MouseEvent e) {
                dragStart = e.getPoint();
                startWorldX = OsmTileClient.lonToWorldPixelX(viewLon, viewZoom);
                startWorldY = OsmTileClient.latToWorldPixelY(viewLat, viewZoom);
                dragged = false;
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (dragStart == null) {
                    return;
                }
                int dx = e.getX() - dragStart.x;
                int dy = e.getY() - dragStart.y;
                if (!dragged && Math.hypot(dx, dy) > 4) {
                    dragged = true;
                    setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
                }
                if (dragged) {
                    viewLon = clampLon(OsmTileClient.worldPixelXToLon(startWorldX - dx, viewZoom));
                    viewLat = clampLat(OsmTileClient.worldPixelYToLat(startWorldY - dy, viewZoom));
                    repaint();
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (dragged) {
                    dragged = false;
                    setCursor(Cursor.getDefaultCursor());
                    return;
                }
                handleMapClick(e.getPoint());
            }
        };

        addMouseListener(mouseAdapter);
        addMouseMotionListener(mouseAdapter);
        addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                handleHover(e.getPoint());
            }
        });
        addMouseWheelListener((MouseWheelEvent e) -> {
            if (e.getWheelRotation() < 0) {
                adjustZoom(1);
            } else if (e.getWheelRotation() > 0) {
                adjustZoom(-1);
            }
        });
    }

    public static double clampLat(double lat) {
        return Math.max(MIN_LAT, Math.min(MAX_LAT, lat));
    }

    public static double clampLon(double lon) {
        return Math.max(MIN_LON, Math.min(MAX_LON, lon));
    }

    public Point geoToScreen(double lat, double lon) {
        double centerPxX = OsmTileClient.lonToWorldPixelX(viewLon, viewZoom);
        double centerPxY = OsmTileClient.latToWorldPixelY(viewLat, viewZoom);
        double topLeftPxX = centerPxX - getWidth() / 2.0;
        double topLeftPxY = centerPxY - getHeight() / 2.0;
        int sx = (int) Math.round(OsmTileClient.lonToWorldPixelX(lon, viewZoom) - topLeftPxX);
        int sy = (int) Math.round(OsmTileClient.latToWorldPixelY(lat, viewZoom) - topLeftPxY);
        return new Point(sx, sy);
    }

    public double[] screenToGeo(Point pt) {
        double centerPxX = OsmTileClient.lonToWorldPixelX(viewLon, viewZoom);
        double centerPxY = OsmTileClient.latToWorldPixelY(viewLat, viewZoom);
        double topLeftPxX = centerPxX - getWidth() / 2.0;
        double topLeftPxY = centerPxY - getHeight() / 2.0;
        double lon = OsmTileClient.worldPixelXToLon(topLeftPxX + pt.x, viewZoom);
        double lat = OsmTileClient.worldPixelYToLat(topLeftPxY + pt.y, viewZoom);
        return new double[] { lat, lon };
    }

    public OsmTileClient getTileClient() {
        return tileClient;
    }

    public double getViewLat() {
        return viewLat;
    }

    public double getViewLon() {
        return viewLon;
    }

    public int getViewZoom() {
        return viewZoom;
    }

    public ArrayList<Rectangle> getRenderedLabelBounds() {
        ArrayList<Rectangle> rects = new ArrayList<>();
        for (MarkerHit hit : lastRenderedHits) {
            if (hit.labelRect != null) {
                rects.add(new Rectangle(hit.labelRect));
            }
        }
        return rects;
    }

    public int getRenderedMarkerCount() {
        return lastRenderedHits.size();
    }

    public int getRenderedZoneCount() {
        int count = 0;
        for (MarkerHit hit : lastRenderedHits) {
            if (hit.kind == MarkerKind.ZONE) {
                count++;
            }
        }
        return count;
    }

    public boolean hasRenderedYouAreHerePin() {
        for (MarkerHit hit : lastRenderedHits) {
            if (hit.kind == MarkerKind.YOU_ARE_HERE) {
                return true;
            }
        }
        return false;
    }

    public Point getRenderedMarkerCenter(String id) {
        for (MarkerHit hit : lastRenderedHits) {
            if (id.equals(hit.id)) {
                return new Point(hit.cx, hit.cy);
            }
        }
        return null;
    }

    public Rectangle getRenderedSelectedVisualBounds() {
        if (selectedBlockId == null) {
            return null;
        }
        for (MarkerHit hit : lastRenderedHits) {
            if (selectedBlockId.equals(hit.id)) {
                return hit.visualAndLabelBounds();
            }
        }
        return null;
    }

    public String computeToolTipForId(String id) {
        for (MarkerHit hit : lastRenderedHits) {
            if (id.equals(hit.id)) {
                return buildMarkerTooltip(hit);
            }
        }
        return null;
    }

    public String getRenderedLabelTextForId(String id) {
        for (MarkerHit hit : lastRenderedHits) {
            if (hit.id.equals(id)) {
                return hit.labelText;
            }
        }
        return null;
    }

    public JButton getMyAreaJumpButton() {
        return myAreaJumpBtn;
    }

    public JButton getDhakaJumpButton() {
        return dhakaJumpBtn;
    }

    public JButton getZoomInButton() {
        return zoomInBtn;
    }

    public JButton getZoomOutButton() {
        return zoomOutBtn;
    }

    public JLabel getAttributionLabel() {
        return attributionLabel;
    }

    public JLabel getGreenLegendLabel() {
        return greenLegendLabel;
    }

    public JPanel getBottomBar() {
        return bottomBar;
    }

    public void setMyAreaBlockId(String myAreaBlockId) {
        this.myAreaBlockId = myAreaBlockId;
        myAreaJumpBtn.setVisible(true);
        myAreaJumpBtn.setEnabled(myAreaBlockId != null);
        myAreaJumpBtn.setToolTipText(myAreaBlockId != null
                ? "Jump to your home area (" + myAreaBlockId + ")"
                : "Pick your area to enable My area quick jump");
        repaint();
    }

    public void focusOnBlock(Block block) {
        if (block == null) {
            return;
        }
        this.selectedBlockId = block.getId();
        double[] coords = positionStore.getBlockCoordinates(block.getName());
        this.viewLat = clampLat(coords[0]);
        this.viewLon = clampLon(coords[1]);
        this.viewZoom = Math.min(MAX_ZOOM, AREA_FOCUS_ZOOM);
        updateZoomButtons();
        updateLegendGreenLabel();
        repaint();
    }

    public void jumpToMyArea() {
        if (myAreaBlockId == null) {
            return;
        }
        Block block = blockService.findBlockById(myAreaBlockId);
        if (block != null) {
            focusOnBlock(block);
            if (onBlockSelected != null) {
                onBlockSelected.accept(block);
            }
        }
    }

    public void jumpToDhaka() {
        this.viewLat = clampLat(DHAKA_CENTER_LAT);
        this.viewLon = clampLon(DHAKA_CENTER_LON);
        this.viewZoom = DHAKA_DEFAULT_ZOOM;
        updateZoomButtons();
        updateLegendGreenLabel();
        repaint();
    }

    private void adjustZoom(int delta) {
        int next = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, viewZoom + delta));
        if (next != viewZoom) {
            viewZoom = next;
            updateZoomButtons();
            repaint();
        }
    }

    private void updateZoomButtons() {
        zoomInBtn.setEnabled(viewZoom < MAX_ZOOM);
        zoomOutBtn.setEnabled(viewZoom > MIN_ZOOM);
    }

    private void updateAttributionLabel() {
        String text = tileClient.getAttributionText();
        if (!text.equals(attributionLabel.getText())) {
            attributionLabel.setText(text);
        }
    }

    private void updateLegendGreenLabel() {
        if (greenLegendLabel == null) {
            return;
        }
        String next = UiStyle.checkSymbol(UiStyle.BODY_FONT) + " " + computeLegendGreenText();
        if (!next.equals(greenLegendLabel.getText())) {
            greenLegendLabel.setText(next);
        }
    }

    private String computeLegendGreenText() {
        if (selectedBlockId != null) {
            Block selected = blockService.findBlockById(selectedBlockId);
            if (selected != null && selected.getStatus() == BlockStatus.GREEN) {
                int count = blockService.countRecentVerifiedCases(selected)
                        + blockService.countRecentVerifiedBreedingSites(selected);
                return UiStyle.greenStatusLabel(count);
            }
        }
        for (Block block : blockService.getAllBlocks()) {
            if (block.getStatus() == BlockStatus.GREEN) {
                int count = blockService.countRecentVerifiedCases(block)
                        + blockService.countRecentVerifiedBreedingSites(block);
                if (count > 0) {
                    return UiStyle.greenStatusLabel(count);
                }
            }
        }
        return UiStyle.greenStatusLabel(0);
    }

    private void onTileLoaded() {
        if (!tileRepaintTimer.isRunning()) {
            tileRepaintTimer.start();
        }
    }

    private void handleMapClick(Point point) {
        MarkerHit hit = findHit(point);
        if (hit == null) {
            return;
        }

        if (hit.kind == MarkerKind.CITY) {
            jumpToDhaka();
            return;
        }

        if (hit.kind == MarkerKind.ZONE) {
            Zone zone = blockService.findZoneByName(hit.name);
            if (zone != null) {
                double[] coords = positionStore.getZoneCoordinates(zone.getName());
                this.viewLat = clampLat(coords[0]);
                this.viewLon = clampLon(coords[1]);
                this.viewZoom = Math.min(MAX_ZOOM, AREA_FOCUS_ZOOM);
                updateZoomButtons();
                repaint();
                if (onZoneSelected != null) {
                    onZoneSelected.accept(zone);
                }
            }
            return;
        }

        Block block = blockService.findBlockById(hit.id);
        if (block != null) {
            if (viewZoom <= CITY_MAX_ZOOM) {
                focusOnBlock(block);
            } else {
                this.selectedBlockId = block.getId();
                updateLegendGreenLabel();
                repaint();
            }
            if (onBlockSelected != null) {
                onBlockSelected.accept(block);
            }
        }
    }

    private void handleHover(Point point) {
        MarkerHit hit = findHit(point);
        if (hit != null) {
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText(buildMarkerTooltip(hit));
            if (!hit.id.equals(hoveredMarkerId)) {
                hoveredMarkerId = hit.id;
                repaint();
            }
        } else {
            setCursor(Cursor.getDefaultCursor());
            setToolTipText(null);
            if (hoveredMarkerId != null) {
                hoveredMarkerId = null;
                repaint();
            }
        }
    }

    private String buildMarkerTooltip(MarkerHit hit) {
        if (hit.kind == MarkerKind.CITY) {
            ArrayList<Block> all = blockService.getAllBlocks();
            int total = countRecentReportsInBlocks(all);
            String statusText = UiStyle.statusLabelForCounts(hit.status, total);
            return hit.name + " — " + statusText
                    + " (" + total + " recent reports across " + all.size() + " areas)";
        }
        if (hit.kind == MarkerKind.ZONE) {
            Zone zone = blockService.findZoneByName(hit.name);
            if (zone != null) {
                ArrayList<Block> zoneBlocks = zone.collectBlocks();
                int total = countRecentReportsInBlocks(zoneBlocks);
                String statusText = UiStyle.statusLabelForCounts(hit.status, total);
                String noticeSuffix = "";
                if (zone.hasOfficerMessage()) {
                    String msg = zone.getOfficerMessage();
                    if (msg.length() > 60) {
                        msg = msg.substring(0, 57) + "...";
                    }
                    noticeSuffix = " | Notice: " + msg;
                }
                return hit.name + " — " + statusText
                        + " (" + total + " recent reports across " + zoneBlocks.size()
                        + " areas — click to zoom in)" + noticeSuffix;
            }
            return hit.name + " — " + UiStyle.statusLabelForCounts(hit.status, 0);
        }
        Block block = blockService.findBlockById(hit.id);
        if (block != null) {
            int cases = blockService.countRecentVerifiedCases(block);
            int breeding = blockService.countRecentVerifiedBreedingSites(block);
            int total = cases + breeding;
            String statusText = UiStyle.statusLabelForCounts(hit.status, total);
            String prefix = (hit.kind == MarkerKind.YOU_ARE_HERE || hit.id.equals(myAreaBlockId))
                    ? "You are here: " : "";
            if (total > 0) {
                return prefix + hit.name + " — " + statusText
                        + " (" + total + " recent: " + cases + " " + (cases == 1 ? "case" : "cases")
                        + ", " + breeding + " breeding)";
            }
            if (hit.status == BlockStatus.YELLOW) {
                return prefix + hit.name + " — " + statusText + " (0 new reports after cleanup)";
            }
            return prefix + hit.name + " — " + statusText + " (0 recent reports)";
        }
        return hit.name + " — " + UiStyle.statusLabelForCounts(hit.status, 0);
    }

    @Override
    public Point getToolTipLocation(MouseEvent event) {
        String tipText = getToolTipText(event);
        if (tipText == null || tipText.isBlank() || event == null) {
            return super.getToolTipLocation(event);
        }
        JToolTip tip = createToolTip();
        tip.setTipText(tipText);
        Dimension tipSize = tip.getPreferredSize();
        int tw = Math.max(140, tipSize.width);
        int th = Math.max(26, tipSize.height);
        return chooseNonCoveringToolTipLocation(event.getPoint(), tw, th);
    }

    public Point chooseNonCoveringToolTipLocation(Point cursor, int tw, int th) {
        int bottomReserve = getBottomBarHeight();
        int minX = 8;
        int minY = 8;
        int maxX = Math.max(minX, getWidth() - tw - 8);
        int maxY = Math.max(minY, getHeight() - bottomReserve - th - 8);

        Rectangle selectedProtected = getSelectedMarkerProtectedRect();
        MarkerHit hovered = cursor != null ? findHit(cursor) : null;
        Rectangle hoveredProtected = hovered != null ? expandRect(hovered.visualAndLabelBounds(), 6) : null;

        int anchorX = hovered != null ? hovered.cx : (cursor != null ? cursor.x : getWidth() / 2);
        int anchorY = hovered != null ? hovered.cy : (cursor != null ? cursor.y : getHeight() / 2);
        Rectangle hoveredBox = hovered != null ? hovered.visualAndLabelBounds()
                : new Rectangle(anchorX - 10, anchorY - 10, 20, 20);

        int[][] candidates = {
            { hoveredBox.x + hoveredBox.width + 12, anchorY - th / 2 },
            { hoveredBox.x - tw - 12, anchorY - th / 2 },
            { anchorX - tw / 2, hoveredBox.y - th - 12 },
            { anchorX - tw / 2, hoveredBox.y + hoveredBox.height + 12 },
            { hoveredBox.x + hoveredBox.width + 12, hoveredBox.y - th - 10 },
            { hoveredBox.x - tw - 12, hoveredBox.y - th - 10 },
            { minX, minY + 56 },
            { maxX, minY + 56 }
        };

        Point best = null;
        int bestPenalty = Integer.MAX_VALUE;
        for (int[] c : candidates) {
            int x = Math.max(minX, Math.min(maxX, c[0]));
            int y = Math.max(minY, Math.min(maxY, c[1]));
            Rectangle rect = new Rectangle(x, y, tw, th);
            int penalty = 0;
            if (selectedProtected != null) {
                Rectangle inter = rect.intersection(selectedProtected);
                if (!inter.isEmpty()) {
                    penalty += inter.width * inter.height * 100;
                }
            }
            if (hoveredProtected != null) {
                Rectangle inter = rect.intersection(hoveredProtected);
                if (!inter.isEmpty()) {
                    penalty += inter.width * inter.height;
                }
            }
            if (penalty == 0) {
                return new Point(x, y);
            }
            if (penalty < bestPenalty) {
                bestPenalty = penalty;
                best = new Point(x, y);
            }
        }
        return best != null ? best : new Point(minX, minY + 56);
    }

    private Rectangle getSelectedMarkerProtectedRect() {
        if (selectedBlockId == null) {
            return null;
        }
        for (MarkerHit hit : lastRenderedHits) {
            if (selectedBlockId.equals(hit.id)) {
                return expandRect(hit.visualAndLabelBounds(), 10);
            }
        }
        return null;
    }

    private Rectangle expandRect(Rectangle r, int pad) {
        return new Rectangle(r.x - pad, r.y - pad, r.width + pad * 2, r.height + pad * 2);
    }

    private int countRecentReportsInBlocks(ArrayList<Block> blocks) {
        int total = 0;
        for (Block block : blocks) {
            total += blockService.countRecentVerifiedCases(block)
                    + blockService.countRecentVerifiedBreedingSites(block);
        }
        return total;
    }

    private MarkerHit findHit(Point point) {
        for (int i = lastRenderedHits.size() - 1; i >= 0; i--) {
            MarkerHit hit = lastRenderedHits.get(i);
            if (hit.contains(point)) {
                return hit;
            }
        }
        return null;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        double centerPxX = OsmTileClient.lonToWorldPixelX(viewLon, viewZoom);
        double centerPxY = OsmTileClient.latToWorldPixelY(viewLat, viewZoom);
        double topLeftPxX = centerPxX - getWidth() / 2.0;
        double topLeftPxY = centerPxY - getHeight() / 2.0;

        boolean retina = isRetinaDisplay(g2);
        int drawnTiles = paintLiveTiles(g2, topLeftPxX, topLeftPxY, retina);
        boolean offlineStaticFallback = false;
        Rectangle staticBounds = null;

        if (drawnTiles == 0 && tileClient.isOfflineDetected()) {
            staticBounds = computeStaticBounds();
            BufferedImage fallback = selectOfflineImage();
            if (fallback != null) {
                Object oldHint = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g2.drawImage(fallback, staticBounds.x, staticBounds.y,
                        staticBounds.width, staticBounds.height, null);
                if (oldHint != null) {
                    g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldHint);
                }
                offlineStaticFallback = true;
            }
        }

        drawTieredMarkers(g2, offlineStaticFallback, topLeftPxX, topLeftPxY, staticBounds);
        g2.dispose();

        String expectedAttribution = tileClient.getAttributionText();
        String expectedLegend = UiStyle.checkSymbol(UiStyle.BODY_FONT) + " " + computeLegendGreenText();
        if (!expectedAttribution.equals(attributionLabel.getText())
                || (greenLegendLabel != null && !expectedLegend.equals(greenLegendLabel.getText()))) {
            SwingUtilities.invokeLater(() -> {
                updateAttributionLabel();
                updateLegendGreenLabel();
            });
        }
    }

    private boolean isRetinaDisplay(Graphics2D g2) {
        GraphicsConfiguration gc = g2.getDeviceConfiguration();
        if (gc == null) {
            return false;
        }
        AffineTransform tx = gc.getDefaultTransform();
        return tx != null && (tx.getScaleX() > 1.1 || tx.getScaleY() > 1.1);
    }

    private int paintLiveTiles(Graphics2D g2, double topLeftPxX, double topLeftPxY, boolean retina) {
        int txMin = (int) Math.floor(topLeftPxX / OsmTileClient.TILE_SIZE);
        int txMax = (int) Math.floor((topLeftPxX + getWidth()) / OsmTileClient.TILE_SIZE);
        int tyMin = (int) Math.floor(topLeftPxY / OsmTileClient.TILE_SIZE);
        int tyMax = (int) Math.floor((topLeftPxY + getHeight()) / OsmTileClient.TILE_SIZE);

        int maxIndex = 1 << viewZoom;
        double centerTileX = (topLeftPxX + getWidth() / 2.0) / OsmTileClient.TILE_SIZE;
        double centerTileY = (topLeftPxY + getHeight() / 2.0) / OsmTileClient.TILE_SIZE;

        ArrayList<int[]> tiles = new ArrayList<>();
        for (int tx = txMin; tx <= txMax; tx++) {
            for (int ty = tyMin; ty <= tyMax; ty++) {
                tiles.add(new int[] { tx, ty });
            }
        }
        // Enqueue center tiles first so focused neighborhoods render before outer edges
        tiles.sort((a, b) -> Double.compare(
                tileDistSq(a[0], a[1], centerTileX, centerTileY),
                tileDistSq(b[0], b[1], centerTileX, centerTileY)));

        int drawn = 0;
        for (int[] coord : tiles) {
            int tx = coord[0];
            int ty = coord[1];
            int sx = (int) Math.floor(tx * (double) OsmTileClient.TILE_SIZE - topLeftPxX);
            int sy = (int) Math.floor(ty * (double) OsmTileClient.TILE_SIZE - topLeftPxY);

            if (ty < 0 || ty >= maxIndex) {
                g2.setColor(CANVAS_BG);
                g2.fillRect(sx, sy, OsmTileClient.TILE_SIZE, OsmTileClient.TILE_SIZE);
                continue;
            }

            BufferedImage tile = tileClient.getTile(viewZoom, tx, ty, retina, this::onTileLoaded);
            if (tile != null) {
                // Retina @2x (512px) or standard (256px) both draw at normal 256px tile size
                g2.drawImage(tile, sx, sy, OsmTileClient.TILE_SIZE, OsmTileClient.TILE_SIZE, null);
                drawn++;
            } else {
                drawCachedTileFallback(g2, viewZoom, tx, ty, sx, sy, retina);
            }
        }
        return drawn;
    }

    private static double tileDistSq(int tx, int ty, double cx, double cy) {
        double dx = (tx + 0.5) - cx;
        double dy = (ty + 0.5) - cy;
        return dx * dx + dy * dy;
    }

    private void drawCachedTileFallback(Graphics2D g2,
                                        int zoom,
                                        int tx,
                                        int ty,
                                        int sx,
                                        int sy,
                                        boolean retina) {
        g2.setColor(CANVAS_BG);
        g2.fillRect(sx, sy, OsmTileClient.TILE_SIZE, OsmTileClient.TILE_SIZE);

        Object oldHint = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

        OsmTileClient.AncestorTile ancestor = tileClient.findAncestorTile(zoom, tx, ty, retina);
        if (ancestor != null) {
            g2.drawImage(
                    ancestor.image,
                    sx, sy, sx + OsmTileClient.TILE_SIZE, sy + OsmTileClient.TILE_SIZE,
                    ancestor.srcX1, ancestor.srcY1, ancestor.srcX2, ancestor.srcY2,
                    null);
        } else if (zoom < MAX_ZOOM) {
            int half = OsmTileClient.TILE_SIZE / 2;
            int childZoom = zoom + 1;
            int baseCx = tx << 1;
            int baseCy = ty << 1;
            for (int dx = 0; dx <= 1; dx++) {
                for (int dy = 0; dy <= 1; dy++) {
                    BufferedImage child = tileClient.getMemoryCachedTile(
                            childZoom, baseCx + dx, baseCy + dy, retina);
                    if (child != null) {
                        g2.drawImage(child, sx + dx * half, sy + dy * half, half, half, null);
                    }
                }
            }
        }

        if (oldHint != null) {
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldHint);
        }
    }

    private BufferedImage selectOfflineImage() {
        if (viewZoom <= COUNTRY_MAX_ZOOM) {
            return bangladeshImg;
        }
        if (viewZoom <= CITY_MAX_ZOOM) {
            return dhakaImg;
        }
        return mirpurImg != null ? mirpurImg : dhakaImg;
    }

    private Rectangle computeStaticBounds() {
        BufferedImage img = selectOfflineImage();
        int bottomReserve = getBottomBarHeight();
        int availW = Math.max(120, getWidth());
        int availH = Math.max(120, getHeight() - bottomReserve);
        if (img == null || img.getWidth() <= 0 || img.getHeight() <= 0) {
            return new Rectangle(0, 0, availW, availH);
        }
        double scale = Math.min((double) availW / img.getWidth(), (double) availH / img.getHeight());
        int w = Math.max(100, (int) Math.round(img.getWidth() * scale));
        int h = Math.max(100, (int) Math.round(img.getHeight() * scale));
        return new Rectangle((availW - w) / 2, (availH - h) / 2, w, h);
    }

    private int getBottomBarHeight() {
        int h = bottomBar.getHeight();
        return h > 0 ? h : 36;
    }

    private void drawTieredMarkers(Graphics2D g2,
                                   boolean offlineStaticFallback,
                                   double topLeftPxX,
                                   double topLeftPxY,
                                   Rectangle staticBounds) {
        lastRenderedHits.clear();
        ArrayList<MarkerSpec> specs = buildMarkersForZoom();
        int bottomReserve = getBottomBarHeight();

        // Compute screen positions from coordinates and keep only markers inside the view
        ArrayList<MarkerSpec> visibleSpecs = new ArrayList<>();
        for (MarkerSpec spec : specs) {
            if (offlineStaticFallback && staticBounds != null) {
                String levelKey = viewZoom <= COUNTRY_MAX_ZOOM ? "BANGLADESH"
                        : (viewZoom <= CITY_MAX_ZOOM ? "DHAKA" : "MIRPUR");
                String lookupName = spec.name;
                if (spec.kind == MarkerKind.YOU_ARE_HERE && "DHAKA".equals(levelKey)) {
                    Block b = blockService.findBlockById(spec.id);
                    Zone z = blockService.findZoneForBlock(b);
                    if (z != null) {
                        lookupName = z.getName();
                    }
                } else if (spec.kind == MarkerKind.YOU_ARE_HERE && "BANGLADESH".equals(levelKey)) {
                    lookupName = "Dhaka";
                }
                double[] fxFy = positionStore.getPosition(levelKey, lookupName);
                spec.cx = (int) Math.round(staticBounds.x + fxFy[0] * staticBounds.width);
                spec.cy = (int) Math.round(staticBounds.y + fxFy[1] * staticBounds.height);
            } else {
                spec.cx = (int) Math.round(OsmTileClient.lonToWorldPixelX(spec.lon, viewZoom) - topLeftPxX);
                spec.cy = (int) Math.round(OsmTileClient.latToWorldPixelY(spec.lat, viewZoom) - topLeftPxY);
            }
            if (isMarkerVisible(spec, bottomReserve)) {
                visibleSpecs.add(spec);
            }
        }

        Font priorityFont = new Font("SansSerif", Font.BOLD, 13);
        Font greenFont = new Font("SansSerif", Font.BOLD, 12);
        Font pinSubFont = new Font("SansSerif", Font.BOLD, 10);
        FontMetrics priorityFm = g2.getFontMetrics(priorityFont);
        FontMetrics greenFm = g2.getFontMetrics(greenFont);
        FontMetrics pinSubFm = g2.getFontMetrics(pinSubFont);

        // Nudge markers slightly apart if their centred-below labels/circles collide
        nudgeCollidingMarkers(visibleSpecs, priorityFont, priorityFm, pinSubFm, bottomReserve);

        // Draw order: green (0), yellow (10), red (20), You are here (25), hovered (30), selected (40)
        visibleSpecs.sort((a, b) -> Integer.compare(drawOrder(a), drawOrder(b)));

        for (MarkerSpec spec : visibleSpecs) {
            if (spec.kind == MarkerKind.YOU_ARE_HERE) {
                drawYouAreHerePin(g2, spec);
            } else {
                drawCircle(g2, spec);
            }
        }

        // Reserve control bounds + all visible marker geometries so labels never cover them
        ArrayList<Rectangle> occupied = new ArrayList<>();
        occupied.add(new Rectangle(
                Math.max(0, getWidth() - 220), 0, 220, 62));
        occupied.add(new Rectangle(
                Math.max(0, getWidth() - 68), Math.max(0, getHeight() - bottomReserve - 118), 68, 118));
        for (MarkerSpec spec : visibleSpecs) {
            occupied.add(markerShapeBounds(spec, 2));
        }

        // Priority order for label allocation: selected / hovered > You are here > RED > YELLOW > GREEN
        ArrayList<MarkerSpec> labelOrder = new ArrayList<>(visibleSpecs);
        labelOrder.sort((a, b) -> {
            int cmp = Integer.compare(drawOrder(b), drawOrder(a));
            return cmp != 0 ? cmp : a.name.compareToIgnoreCase(b.name);
        });

        for (MarkerSpec spec : labelOrder) {
            if (!shouldShowLabel(spec)) {
                continue;
            }
            Font labelFont = (spec.status == BlockStatus.GREEN && !spec.isSelected
                    && !spec.isHovered && spec.kind != MarkerKind.YOU_ARE_HERE)
                    ? greenFont : priorityFont;
            FontMetrics fm = labelFont == greenFont ? greenFm : priorityFm;
            String displayText = formatLabelText(spec, labelFont);

            int lw;
            int lh;
            if (spec.kind == MarkerKind.YOU_ARE_HERE) {
                lw = Math.max(pinSubFm.stringWidth("You are here"), fm.stringWidth(displayText)) + 16;
                lh = pinSubFm.getHeight() + fm.getHeight() + 4;
            } else {
                lw = fm.stringWidth(displayText) + 14;
                lh = fm.getHeight() + 4;
            }

            int anchorOffset = spec.kind == MarkerKind.YOU_ARE_HERE ? 5 : (spec.radius + 5);
            Rectangle rect = centeredLabelRect(spec.cx, spec.cy, anchorOffset, lw, lh, bottomReserve);
            if (spec.kind == MarkerKind.YOU_ARE_HERE && (rect == null || overlapArea(rect, occupied) > 0)) {
                rect = findYouAreHereFallbackRect(spec.cx, spec.cy, lw, lh, bottomReserve, occupied);
            }
            if (rect != null && overlapArea(rect, occupied) == 0) {
                spec.labelText = displayText;
                spec.labelFont = labelFont;
                spec.labelRect = rect;
                occupied.add(rect);
            }
        }

        // Draw non-overlapping labels in same draw order: green, yellow, red, selected
        for (MarkerSpec spec : visibleSpecs) {
            Rectangle shapeBounds = markerShapeBounds(spec, 0);
            if (spec.labelRect != null && spec.labelText != null) {
                FontMetrics fm = spec.labelFont == greenFont ? greenFm : priorityFm;
                if (spec.kind == MarkerKind.YOU_ARE_HERE) {
                    drawYouAreHereLabelPill(g2, spec, spec.labelText, spec.labelRect,
                            pinSubFont, pinSubFm, spec.labelFont, fm);
                } else {
                    drawLabelPill(g2, spec, spec.labelText, spec.labelRect, spec.labelFont, fm);
                }
            }
            lastRenderedHits.add(new MarkerHit(spec.kind, spec.id, spec.name,
                    spec.status, spec.cx, spec.cy, spec.radius, shapeBounds, spec.labelRect, spec.labelText));
        }
    }

    private boolean shouldShowLabel(MarkerSpec spec) {
        if (spec.isMyArea || spec.kind == MarkerKind.YOU_ARE_HERE
                || spec.isSelected || spec.isHovered || spec.kind == MarkerKind.CITY) {
            return true;
        }
        // Green: 14 px dot, name shown only on hover or selection (unless My area)
        return spec.status != BlockStatus.GREEN;
    }

    private String formatLabelText(MarkerSpec spec, Font font) {
        if (spec.isMyArea || spec.kind == MarkerKind.YOU_ARE_HERE) {
            return UiStyle.starSymbol(font) + " " + spec.name;
        }
        return spec.name;
    }

    private Rectangle markerShapeBounds(MarkerSpec spec, int pad) {
        if (spec.kind == MarkerKind.YOU_ARE_HERE) {
            int halfW = PIN_HEAD_RADIUS + 4 + pad;
            int top = spec.cy - PIN_HEIGHT_ABOVE_TIP - 4 - pad;
            int bottom = spec.cy + 2 + pad;
            return new Rectangle(spec.cx - halfW, top, halfW * 2, bottom - top);
        }
        int r = spec.radius + pad;
        return new Rectangle(spec.cx - r, spec.cy - r, r * 2, r * 2);
    }

    private void nudgeCollidingMarkers(ArrayList<MarkerSpec> specs,
                                       Font font,
                                       FontMetrics fm,
                                       FontMetrics pinSubFm,
                                       int bottomReserve) {
        if (specs.size() < 2) {
            return;
        }

        int[] origX = new int[specs.size()];
        int[] origY = new int[specs.size()];
        for (int i = 0; i < specs.size(); i++) {
            origX[i] = specs.get(i).cx;
            origY[i] = specs.get(i).cy;
        }

        final int minY = 38;
        int maxY = Math.max(90, getHeight() - bottomReserve - 42);
        int maxX = Math.max(100, getWidth() - 28);

        for (int iter = 0; iter < 26; iter++) {
            boolean moved = false;
            for (int i = 0; i < specs.size(); i++) {
                MarkerSpec a = specs.get(i);
                Rectangle boxA = markerVisualBox(a, font, fm, pinSubFm);
                for (int j = i + 1; j < specs.size(); j++) {
                    MarkerSpec b = specs.get(j);
                    Rectangle boxB = markerVisualBox(b, font, fm, pinSubFm);
                    Rectangle inter = boxA.intersection(boxB);
                    if (inter.isEmpty()) {
                        continue;
                    }
                    moved = true;
                    int pushY = inter.height + 4;
                    int pushX = inter.width + 4;
                    int aPriority = drawOrder(a);
                    int bPriority = drawOrder(b);

                    int driftA = a.kind == MarkerKind.YOU_ARE_HERE ? 48 : 34;
                    int driftB = b.kind == MarkerKind.YOU_ARE_HERE ? 48 : 34;

                    if (aPriority == bPriority) {
                        if (pushY <= pushX) {
                            int step = Math.min(8, Math.max(2, pushY / 2 + 1));
                            int half = Math.max(1, step / 2);
                            int dir = a.cy <= b.cy ? -1 : 1;
                            a.cy = clampShift(a.cy + dir * half, origY[i], driftA, minY, maxY);
                            b.cy = clampShift(b.cy - dir * half, origY[j], driftB, minY, maxY);
                        } else {
                            int step = Math.min(8, Math.max(2, pushX / 2 + 1));
                            int half = Math.max(1, step / 2);
                            int dir = a.cx <= b.cx ? -1 : 1;
                            a.cx = clampShift(a.cx + dir * half, origX[i], driftA, 28, maxX);
                            b.cx = clampShift(b.cx - dir * half, origX[j], driftB, 28, maxX);
                        }
                    } else {
                        // Separate YOU_ARE_HERE and Zone cleanly if needed, otherwise move lower severity
                        int moveTarget = aPriority < bPriority ? i : j;
                        if (a.kind == MarkerKind.YOU_ARE_HERE && b.kind == MarkerKind.ZONE) {
                            moveTarget = i;
                        } else if (b.kind == MarkerKind.YOU_ARE_HERE && a.kind == MarkerKind.ZONE) {
                            moveTarget = j;
                        }
                        MarkerSpec moving = specs.get(moveTarget);
                        MarkerSpec anchor = moveTarget == i ? b : a;
                        int drift = moving.kind == MarkerKind.YOU_ARE_HERE ? 48 : 34;

                        if (moving.kind == MarkerKind.YOU_ARE_HERE && anchor.kind == MarkerKind.ZONE) {
                            // Keep You are here pin at its own area position; shift Zone slightly if needed
                            int stepX = Math.min(8, Math.max(2, pushX / 2 + 1));
                            int dirX = anchor.cx >= moving.cx ? 1 : -1;
                            int idx = specs.indexOf(anchor);
                            anchor.cx = clampShift(anchor.cx + dirX * stepX, origX[idx], 26, 28, maxX);
                        } else if (pushY <= pushX) {
                            int step = Math.min(8, Math.max(2, pushY / 2 + 1));
                            int dir = moving.cy >= anchor.cy ? 1 : -1;
                            moving.cy = clampShift(moving.cy + dir * step, origY[moveTarget], drift, minY, maxY);
                        } else {
                            int step = Math.min(8, Math.max(2, pushX / 2 + 1));
                            int dir = moving.cx >= anchor.cx ? 1 : -1;
                            moving.cx = clampShift(moving.cx + dir * step, origX[moveTarget], drift, 28, maxX);
                        }
                    }
                    boxA = markerVisualBox(a, font, fm, pinSubFm);
                }
            }
            if (!moved) {
                break;
            }
        }
    }

    private int clampShift(int val, int origin, int maxDrift, int minBound, int maxBound) {
        int clampedToOrigin = Math.max(origin - maxDrift, Math.min(origin + maxDrift, val));
        return Math.max(minBound, Math.min(maxBound, clampedToOrigin));
    }

    private Rectangle markerVisualBox(MarkerSpec spec, Font font, FontMetrics fm, FontMetrics pinSubFm) {
        Rectangle shape = markerShapeBounds(spec, 3);
        if (!shouldShowLabel(spec)) {
            return shape;
        }
        String text = formatLabelText(spec, font);
        int lw;
        int lh;
        if (spec.kind == MarkerKind.YOU_ARE_HERE) {
            lw = Math.max(pinSubFm.stringWidth("You are here"), fm.stringWidth(text)) + 16;
            lh = pinSubFm.getHeight() + fm.getHeight() + 4;
        } else {
            lw = fm.stringWidth(text) + 14;
            lh = fm.getHeight() + 4;
        }
        int halfW = Math.max(shape.width / 2, lw / 2 + 3);
        int top = shape.y;
        int bottom = (spec.kind == MarkerKind.YOU_ARE_HERE ? spec.cy + 5 : spec.cy + spec.radius + 5) + lh + 3;
        return new Rectangle(spec.cx - halfW, top, halfW * 2, bottom - top);
    }

    private Rectangle findYouAreHereFallbackRect(int cx,
                                                   int cy,
                                                   int lw,
                                                   int lh,
                                                   int bottomReserve,
                                                   ArrayList<Rectangle> occupied) {
        int[][] candidates = {
            { cx + PIN_HEAD_RADIUS + 8, cy - 20 - lh / 2 },
            { cx - lw / 2, cy - PIN_HEIGHT_ABOVE_TIP - lh - 6 },
            { cx - PIN_HEAD_RADIUS - lw - 8, cy - 20 - lh / 2 },
            { cx + PIN_HEAD_RADIUS + 8, cy + 4 },
            { cx - PIN_HEAD_RADIUS - lw - 8, cy + 4 }
        };
        int maxX = Math.max(20, getWidth() - lw - 6);
        int maxY = Math.max(20, getHeight() - bottomReserve - lh - 6);
        for (int[] c : candidates) {
            int x = Math.max(6, Math.min(c[0], maxX));
            int y = Math.max(6, Math.min(c[1], maxY));
            Rectangle r = new Rectangle(x, y, lw, lh);
            if (overlapArea(r, occupied) == 0) {
                return r;
            }
        }
        return null;
    }

    private Rectangle centeredLabelRect(int cx,
                                        int cy,
                                        int offsetBelowCy,
                                        int lw,
                                        int lh,
                                        int bottomReserve) {
        int x = cx - lw / 2;
        int y = cy + offsetBelowCy;
        if (x < 6 || x + lw > getWidth() - 6 || y < 6 || y + lh > getHeight() - bottomReserve - 6) {
            return null;
        }
        return new Rectangle(x, y, lw, lh);
    }

    private int drawOrder(MarkerSpec spec) {
        if (spec.isSelected) {
            return 40;
        }
        if (spec.isHovered) {
            return 30;
        }
        if (spec.kind == MarkerKind.YOU_ARE_HERE) {
            return 25;
        }
        return switch (spec.status) {
            case GREEN -> 0;
            case YELLOW -> 10;
            case RED -> 20;
        };
    }

    private void drawYouAreHerePin(Graphics2D g2, MarkerSpec spec) {
        int cx = spec.cx;
        int tipY = spec.cy;
        int headCenterY = tipY - 20;
        int r = PIN_HEAD_RADIUS;

        if (spec.isSelected) {
            g2.setColor(SELECTED_RING_COLOR);
            g2.setStroke(new BasicStroke(3.8f));
            g2.drawOval(cx - r - 5, headCenterY - r - 5, (r + 5) * 2, (r + 5) * 2);
        } else if (spec.isHovered) {
            g2.setColor(new Color(59, 130, 246));
            g2.setStroke(new BasicStroke(3.0f));
            g2.drawOval(cx - r - 4, headCenterY - r - 4, (r + 4) * 2, (r + 4) * 2);
        }

        // Royal blue teardrop body with white outline pointing at (cx, tipY)
        int[] triX = { cx - (r - 2), cx + (r - 2), cx };
        int[] triY = { headCenterY + 5, headCenterY + 5, tipY };

        g2.setColor(Color.WHITE);
        g2.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.drawPolygon(triX, triY, 3);
        g2.drawOval(cx - r - 1, headCenterY - r - 1, (r + 1) * 2, (r + 1) * 2);

        g2.setColor(YOU_ARE_HERE_BLUE);
        g2.fillPolygon(triX, triY, 3);
        g2.fillOval(cx - r, headCenterY - r, r * 2, r * 2);

        // Inner area status badge inside the pinhead
        int innerR = 9;
        g2.setColor(UiStyle.statusColor(spec.status));
        g2.fillOval(cx - innerR, headCenterY - innerR, innerR * 2, innerR * 2);
        g2.setColor(Color.WHITE);
        g2.setStroke(new BasicStroke(1.6f));
        g2.drawOval(cx - innerR, headCenterY - innerR, innerR * 2, innerR * 2);

        Font symFont = new Font("SansSerif", Font.BOLD, 12);
        g2.setFont(symFont);
        String sym = UiStyle.statusSymbol(spec.status, symFont);
        FontMetrics fm = g2.getFontMetrics();
        g2.setColor(UiStyle.statusTextColor(spec.status));
        g2.drawString(sym, cx - fm.stringWidth(sym) / 2, headCenterY + fm.getAscent() / 2 - 2);
    }

    private void drawYouAreHereLabelPill(Graphics2D g2,
                                         MarkerSpec spec,
                                         String areaText,
                                         Rectangle rect,
                                         Font subFont,
                                         FontMetrics subFm,
                                         Font areaFont,
                                         FontMetrics areaFm) {
        Color bg = spec.isSelected ? SELECTED_RING_COLOR : new Color(255, 255, 255, 248);
        Color border = spec.isSelected ? SELECTED_RING_COLOR : YOU_ARE_HERE_BLUE;
        Color tagFg = spec.isSelected ? new Color(191, 219, 254) : YOU_ARE_HERE_BLUE;
        Color nameFg = spec.isSelected ? Color.WHITE : UiStyle.TEXT_DARK;

        g2.setColor(bg);
        g2.fillRoundRect(rect.x, rect.y, rect.width, rect.height, 8, 8);
        g2.setColor(border);
        g2.setStroke(new BasicStroke(1.6f));
        g2.drawRoundRect(rect.x, rect.y, rect.width, rect.height, 8, 8);

        String tag = "You are here";
        g2.setFont(subFont);
        g2.setColor(tagFg);
        int tagX = rect.x + (rect.width - subFm.stringWidth(tag)) / 2;
        int tagY = rect.y + subFm.getAscent() + 2;
        g2.drawString(tag, tagX, tagY);

        g2.setFont(areaFont);
        g2.setColor(nameFg);
        int nameX = rect.x + (rect.width - areaFm.stringWidth(areaText)) / 2;
        int nameY = tagY + areaFm.getHeight() - 1;
        g2.drawString(areaText, nameX, nameY);
    }

    private void drawCircle(Graphics2D g2, MarkerSpec spec) {
        int r = spec.radius;
        int cx = spec.cx;
        int cy = spec.cy;

        if (spec.isSelected) {
            g2.setColor(SELECTED_RING_COLOR);
            g2.setStroke(new BasicStroke(3.6f));
            g2.drawOval(cx - r - 4, cy - r - 4, (r + 4) * 2, (r + 4) * 2);
        } else if (spec.isHovered) {
            g2.setColor(new Color(59, 130, 246));
            g2.setStroke(new BasicStroke(3.0f));
            g2.drawOval(cx - r - 4, cy - r - 4, (r + 4) * 2, (r + 4) * 2);
        }

        g2.setColor(UiStyle.statusColor(spec.status));
        g2.fillOval(cx - r, cy - r, r * 2, r * 2);

        g2.setColor(Color.WHITE);
        g2.setStroke(new BasicStroke(r >= YELLOW_RADIUS ? 2.4f : 1.6f));
        g2.drawOval(cx - r, cy - r, r * 2, r * 2);

        // Red (40px): "!", Yellow (32px): "~", Green (14px): clean quiet dot
        if (spec.status == BlockStatus.RED || spec.status == BlockStatus.YELLOW) {
            Font symFont = new Font("SansSerif", Font.BOLD, spec.status == BlockStatus.RED ? 16 : 14);
            g2.setFont(symFont);
            String sym = UiStyle.statusSymbol(spec.status, symFont);
            FontMetrics fm = g2.getFontMetrics();
            g2.setColor(UiStyle.statusTextColor(spec.status));
            g2.drawString(sym, cx - fm.stringWidth(sym) / 2, cy + fm.getAscent() / 2 - 2);
        }
    }

    private int overlapArea(Rectangle rect, ArrayList<Rectangle> occupied) {
        int area = 0;
        for (Rectangle other : occupied) {
            Rectangle inter = rect.intersection(other);
            if (!inter.isEmpty()) {
                area += inter.width * inter.height;
            }
        }
        return area;
    }

    private void drawLabelPill(Graphics2D g2,
                               MarkerSpec spec,
                               String text,
                               Rectangle rect,
                               Font font,
                               FontMetrics fm) {
        Color bg = spec.isSelected ? SELECTED_RING_COLOR : new Color(255, 255, 255, 246);
        Color fg = spec.isSelected ? Color.WHITE : UiStyle.TEXT_DARK;
        Color border = spec.isSelected ? SELECTED_RING_COLOR : new Color(180, 190, 204);

        g2.setColor(bg);
        g2.fillRoundRect(rect.x, rect.y, rect.width, rect.height, 8, 8);
        g2.setColor(border);
        g2.setStroke(new BasicStroke(1.2f));
        g2.drawRoundRect(rect.x, rect.y, rect.width, rect.height, 8, 8);

        g2.setFont(font);
        g2.setColor(fg);
        g2.drawString(text, rect.x + 7, rect.y + fm.getAscent() + 2);
    }

    private boolean isMarkerVisible(MarkerSpec spec, int bottomReserve) {
        Rectangle bounds = markerShapeBounds(spec, 2);
        return bounds.x >= 2
                && bounds.x + bounds.width <= getWidth() - 2
                && bounds.y >= 2
                && bounds.y + bounds.height <= getHeight() - bottomReserve - 2;
    }

    private ArrayList<MarkerSpec> buildMarkersForZoom() {
        ArrayList<MarkerSpec> list = new ArrayList<>();
        Block myHome = myAreaBlockId != null ? blockService.findBlockById(myAreaBlockId) : null;

        if (viewZoom <= COUNTRY_MAX_ZOOM) {
            City dhaka = blockService.getDhakaCity();
            BlockStatus status = dhaka != null ? dhaka.getStatus() : BlockStatus.GREEN;
            double[] geo = positionStore.getDhakaCoordinates();
            list.add(new MarkerSpec(
                    MarkerKind.CITY, "Dhaka", "Dhaka", status,
                    geo[0], geo[1], radiusForStatus(status),
                    false, "Dhaka".equals(hoveredMarkerId), false));
            if (myHome != null) {
                addYouAreHereSpec(list, myHome);
            }
            return list;
        }

        if (viewZoom <= CITY_MAX_ZOOM) {
            for (Zone zone : blockService.getZones()) {
                double[] geo = positionStore.getZoneCoordinates(zone.getName());
                BlockStatus status = zone.getStatus();
                list.add(new MarkerSpec(
                        MarkerKind.ZONE, zone.getId(), zone.getName(), status,
                        geo[0], geo[1], radiusForStatus(status),
                        false, zone.getId().equals(hoveredMarkerId), false));
            }
            if (myHome != null) {
                addYouAreHereSpec(list, myHome);
            }
            return list;
        }

        for (Block block : blockService.getAllBlocks()) {
            double[] geo = positionStore.getBlockCoordinates(block.getName());
            BlockStatus status = block.getStatus();
            boolean isMyArea = block.getId().equals(myAreaBlockId);
            list.add(new MarkerSpec(
                    isMyArea ? MarkerKind.YOU_ARE_HERE : MarkerKind.AREA,
                    block.getId(), block.getName(), status,
                    geo[0], geo[1], radiusForStatus(status),
                    block.getId().equals(selectedBlockId),
                    block.getId().equals(hoveredMarkerId),
                    isMyArea));
        }
        return list;
    }

    private void addYouAreHereSpec(ArrayList<MarkerSpec> list, Block home) {
        double[] homeGeo = positionStore.getBlockCoordinates(home.getName());
        list.add(new MarkerSpec(
                MarkerKind.YOU_ARE_HERE,
                home.getId(), home.getName(), home.getStatus(),
                homeGeo[0], homeGeo[1], PIN_HEAD_RADIUS,
                home.getId().equals(selectedBlockId),
                home.getId().equals(hoveredMarkerId),
                true));
    }

    private int radiusForStatus(BlockStatus status) {
        return switch (status) {
            case RED -> RED_RADIUS;
            case YELLOW -> YELLOW_RADIUS;
            case GREEN -> GREEN_RADIUS;
        };
    }

    private enum MarkerKind {
        CITY, ZONE, AREA, YOU_ARE_HERE
    }

    private static final class MarkerSpec {
        final MarkerKind kind;
        final String id;
        final String name;
        final BlockStatus status;
        final double lat;
        final double lon;
        final int radius;
        final boolean isSelected;
        final boolean isHovered;
        final boolean isMyArea;
        int cx;
        int cy;
        String labelText;
        Font labelFont;
        Rectangle labelRect;

        MarkerSpec(MarkerKind kind,
                   String id,
                   String name,
                   BlockStatus status,
                   double lat,
                   double lon,
                   int radius,
                   boolean isSelected,
                   boolean isHovered,
                   boolean isMyArea) {
            this.kind = kind;
            this.id = id;
            this.name = name;
            this.status = status;
            this.lat = lat;
            this.lon = lon;
            this.radius = radius;
            this.isSelected = isSelected;
            this.isHovered = isHovered;
            this.isMyArea = isMyArea;
        }
    }

    private static final class MarkerHit {
        final MarkerKind kind;
        final String id;
        final String name;
        final BlockStatus status;
        final int cx;
        final int cy;
        final int radius;
        final Rectangle shapeBounds;
        final Rectangle labelRect;
        final String labelText;

        MarkerHit(MarkerKind kind, String id, String name, BlockStatus status,
                  int cx, int cy, int radius, Rectangle shapeBounds,
                  Rectangle labelRect, String labelText) {
            this.kind = kind;
            this.id = id;
            this.name = name;
            this.status = status;
            this.cx = cx;
            this.cy = cy;
            this.radius = radius;
            this.shapeBounds = shapeBounds;
            this.labelRect = labelRect;
            this.labelText = labelText;
        }

        Rectangle visualAndLabelBounds() {
            Rectangle base = new Rectangle(shapeBounds);
            if (labelRect != null) {
                base = base.union(labelRect);
            }
            return base;
        }

        boolean contains(Point p) {
            if (kind == MarkerKind.YOU_ARE_HERE) {
                Rectangle hitShape = new Rectangle(
                        shapeBounds.x - 3, shapeBounds.y - 3,
                        shapeBounds.width + 6, shapeBounds.height + 6);
                if (hitShape.contains(p)) {
                    return true;
                }
            } else {
                double dx = p.x - cx;
                double dy = p.y - cy;
                if (dx * dx + dy * dy <= (radius + 5) * (radius + 5)) {
                    return true;
                }
            }
            return labelRect != null && labelRect.contains(p);
        }
    }
}

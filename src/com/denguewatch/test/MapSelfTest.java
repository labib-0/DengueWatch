package com.denguewatch.test;

import com.denguewatch.model.Block;
import com.denguewatch.model.BlockStatus;
import com.denguewatch.model.Resident;
import com.denguewatch.model.Zone;
import com.denguewatch.service.AuthService;
import com.denguewatch.service.BlockService;
import com.denguewatch.service.TaskService;
import com.denguewatch.storage.DataStore;
import com.denguewatch.storage.MapPositionStore;
import com.denguewatch.storage.OsmTileClient;
import com.denguewatch.ui.BlockDetailsPanel;
import com.denguewatch.ui.MapPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToolTip;
import javax.swing.SwingUtilities;
import java.awt.Dimension;
import java.awt.event.MouseEvent;

/**
 * Standalone plain-Java self-test for the calmer map implementation (no JUnit required).
 * Verifies coordinate projection round-trips, basemap key fallback & image fading,
 * zone worst-status aggregation, non-overlapping labels, control bounds/margins,
 * and renders city/Mirpur PNGs to build/map-check/.
 */
public class MapSelfTest {

    private static int failures = 0;

    private static void report(boolean condition, String description) {
        if (condition) {
            System.out.println("PASS: " + description);
        } else {
            System.out.println("FAIL: " + description);
            failures++;
        }
    }

    public static void main(String[] args) throws Exception {
        testMissingKeyAndWrongKeyFallback();
        testZoneStatusAggregation();
        testMapProjectionControlsLabelsAndRender();

        if (failures > 0) {
            System.out.println("SELF-TEST FAILED (" + failures + " failure(s))");
            System.exit(1);
        }
        System.out.println("ALL MAP SELF-TESTS PASSED");
        System.exit(0);
    }

    private static void testMissingKeyAndWrongKeyFallback() throws Exception {
        Path tempRoot = Files.createTempDirectory("dw-map-key-test");
        try {
            Path cacheDir = tempRoot.resolve("tiles");

            // 1. Missing map.properties selects OSM fallback
            OsmTileClient missingClient = new OsmTileClient(tempRoot.resolve("missing.properties"), cacheDir);
            report(!missingClient.usesCartoBasemap(),
                    "Missing map.properties selects fallback instead of CARTO");
            report("© OpenStreetMap contributors".equals(missingClient.getAttributionText()),
                    "Fallback attribution excludes CARTO when key is missing");

            // 2. Empty carto.apiKey selects fallback
            Path emptyProps = tempRoot.resolve("empty.properties");
            Files.writeString(emptyProps, "carto.apiKey=   \n");
            OsmTileClient emptyClient = new OsmTileClient(emptyProps, cacheDir);
            report(!emptyClient.usesCartoBasemap(),
                    "Blank carto.apiKey selects fallback instead of CARTO");

            // 3. Fallback fading applies grayscale + gentler 42% white wash so roads/rivers stay visible
            BufferedImage colorful = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
            colorful.setRGB(0, 0, new Color(255, 60, 20).getRGB());
            BufferedImage faded = OsmTileClient.fadeCalmBasemap(colorful);
            Color outColor = new Color(faded.getRGB(0, 0), true);
            report(outColor.getRed() == outColor.getGreen()
                    && outColor.getGreen() == outColor.getBlue()
                    && outColor.getRed() >= 150 && outColor.getRed() <= 215,
                    "Fallback fading preserves grayscale road/river detail cleanly (tone="
                            + outColor.getRed() + ")");

            // 4. Error tile & rejected key (HTTP 403 / invalid bytes) trigger fallback and never cache
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            try {
                int port = server.getAddress().getPort();
                server.createContext("/carto", ex -> {
                    byte[] body = "Unauthorized".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    ex.sendResponseHeaders(403, body.length);
                    try (OutputStream os = ex.getResponseBody()) {
                        os.write(body);
                    }
                });
                server.createContext("/osm", ex -> {
                    byte[] pngBytes = createMinimalPngBytes();
                    ex.sendResponseHeaders(200, pngBytes.length);
                    try (OutputStream os = ex.getResponseBody()) {
                        os.write(pngBytes);
                    }
                });
                server.start();

                Path badProps = tempRoot.resolve("bad.properties");
                Files.writeString(badProps, "carto.apiKey=wrong_test_key\n");
                OsmTileClient rejectedClient = new OsmTileClient(
                        badProps,
                        cacheDir,
                        "http://127.0.0.1:" + port + "/carto/{z}/{x}/{y}{scale}.png?key={key}",
                        "http://127.0.0.1:" + port + "/osm/{z}/{x}/{y}.png");
                report(rejectedClient.hasConfiguredKey() && rejectedClient.usesCartoBasemap(),
                        "Configured key detected without printing key");

                rejectedClient.getTile(12, 3076, 1768, false, null);
                long deadline = System.currentTimeMillis() + 2000L;
                while (rejectedClient.getPendingJobCount() > 0 && System.currentTimeMillis() < deadline) {
                    Thread.sleep(50);
                }
                Path badCartoFile = cacheDir.resolve("carto_light_1x/12/3076/1768.png");
                Path osmFallbackFile = cacheDir.resolve("osm_standard/12/3076/1768.png");
                report(!rejectedClient.usesCartoBasemap(),
                        "Rejected key (HTTP 403) switches basemap to fallback");
                report("© OpenStreetMap contributors".equals(rejectedClient.getAttributionText()),
                        "Attribution updates to OSM-only after key rejection");
                report(!Files.exists(badCartoFile),
                        "Rejected CARTO 403 error tile is never cached");
                report(Files.exists(osmFallbackFile),
                        "OSM fallback tile downloaded and cached in its own style directory");
            } finally {
                server.stop(0);
            }
        } finally {
            deleteRecursively(tempRoot);
        }
    }

    private static void testZoneStatusAggregation() {
        Zone zoneAllGreen = new Zone("Z1", "TestGreenZone");
        zoneAllGreen.addChild(new Block("G1", "G1"));
        zoneAllGreen.addChild(new Block("G2", "G2"));
        report(zoneAllGreen.getStatus() == BlockStatus.GREEN,
                "Zone status is GREEN when all areas are GREEN");

        Block y = new Block("Y1", "Y1");
        y.setStatusByOfficer(BlockStatus.YELLOW,
                java.time.LocalDateTime.of(2026, 12, 10, 12, 0));
        Zone zoneYellow = new Zone("Z2", "TestYellowZone");
        zoneYellow.addChild(new Block("G3", "G3"));
        zoneYellow.addChild(y);
        report(zoneYellow.getStatus() == BlockStatus.YELLOW,
                "Zone status is YELLOW when worst area is YELLOW");

        Block r = new Block("R1", "R1");
        r.setStatusByOfficer(BlockStatus.RED,
                java.time.LocalDateTime.of(2026, 12, 10, 12, 5));
        zoneYellow.addChild(r);
        report(zoneYellow.getStatus() == BlockStatus.RED,
                "Zone status is RED when any area is RED");
    }

    private static void testMapProjectionControlsLabelsAndRender() throws Exception {
        Path tempDir = Files.createTempDirectory("dw-map-ui-test");
        Path outDir = Paths.get("build", "map-check");
        Files.createDirectories(outDir);

        try {
            DataStore store = DataStore.loadOrCreate(tempDir.resolve("denguewatch.dat"));
            AuthService auth = new AuthService(store);
            BlockService blockService = new BlockService(store);
            TaskService taskService = new TaskService(store, blockService);
            MapPositionStore positionStore = new MapPositionStore();

            Resident resident = (Resident) auth.login("resident", "1234");
            Block mirpur10 = blockService.requireBlock("Mirpur-10");

            MapPanel[] holder = new MapPanel[1];
            BlockDetailsPanel[] cardHolder = new BlockDetailsPanel[1];
            JFrame[] frameHolder = new JFrame[1];

            SwingUtilities.invokeAndWait(() -> {
                JFrame frame = new JFrame("MapSelfTest");
                frame.setLayout(new BorderLayout());

                BlockDetailsPanel[] detailsRef = new BlockDetailsPanel[1];
                MapPanel[] mapRef = new MapPanel[1];
                MapPanel map = new MapPanel(
                        blockService,
                        positionStore,
                        block -> {
                            if (detailsRef[0] != null) {
                                detailsRef[0].setContext(resident, resident.getMyAreaBlockId(), block);
                            }
                        },
                        zone -> { });
                BlockDetailsPanel details = new BlockDetailsPanel(
                        blockService, taskService, positionStore,
                        block -> {
                            if (mapRef[0] != null && detailsRef[0] != null) {
                                mapRef[0].focusOnBlock(block);
                                detailsRef[0].setContext(resident, resident.getMyAreaBlockId(), block);
                            }
                        }, () -> { }, () -> { });
                mapRef[0] = map;
                detailsRef[0] = details;
                details.setContext(resident, resident.getMyAreaBlockId(), mirpur10);
                map.setMyAreaBlockId(resident.getMyAreaBlockId());

                frame.add(details, BorderLayout.WEST);
                frame.add(map, BorderLayout.CENTER);
                frame.setSize(1100, 720);
                frame.setVisible(true);
                frame.validate();

                holder[0] = map;
                cardHolder[0] = details;
                frameHolder[0] = frame;
            });

            MapPanel map = holder[0];
            JFrame frame = frameHolder[0];

            // Test lat/lon <-> screen conversion at both sizes and zoom tiers
            int[][] sizes = { { 1100, 720 }, { 1440, 900 } };
            for (int[] size : sizes) {
                SwingUtilities.invokeAndWait(() -> {
                    frame.setSize(size[0], size[1]);
                    frame.validate();
                    frame.doLayout();
                });

                // City zoom check (8 zones)
                SwingUtilities.invokeAndWait(() -> {
                    map.jumpToDhaka();
                    paintToImage(map);
                });
                waitForViewportTiles(map);
                SwingUtilities.invokeAndWait(() -> {
                    BufferedImage cityImg = paintToImage(map);
                    verifyProjectionRoundTrip(map, size[0] + "x" + size[1] + " city");
                    verifyNoLabelOverlap(map, "City zoom at " + size[0] + "x" + size[1]);
                    verifyControlsInsideMap(map, "City zoom at " + size[0] + "x" + size[1]);
                    String cityMyLabel = map.getRenderedLabelTextForId("Mirpur-10");
                    report(map.getRenderedZoneCount() == 8
                                    && map.hasRenderedYouAreHerePin()
                                    && cityMyLabel != null && cityMyLabel.contains("Mirpur-10")
                                    && map.getRenderedLabelTextForId("ZONE-DHANMONDI") != null
                                    && map.getRenderedLabelTextForId("ZONE-GULSHAN-BANANI") != null
                                    && map.getRenderedLabelTextForId("ZONE-BADDA") != null,
                            "City zoom shows 8 zones, You are here pin with area name ('" + cityMyLabel
                                    + "'), and non-green zone labels fit cleanly (" + size[0] + "x" + size[1] + ")");
                    savePng(cityImg, outDir.resolve("city_" + size[0] + "x" + size[1] + ".png"));
                });

                // Mirpur zoom check
                SwingUtilities.invokeAndWait(() -> {
                    map.focusOnBlock(mirpur10);
                    paintToImage(map);
                });
                waitForViewportTiles(map);
                SwingUtilities.invokeAndWait(() -> {
                    BufferedImage mirpurImg = paintToImage(map);
                    verifyProjectionRoundTrip(map, size[0] + "x" + size[1] + " Mirpur");
                    verifyNoLabelOverlap(map, "Mirpur zoom at " + size[0] + "x" + size[1]);
                    verifyControlsInsideMap(map, "Mirpur zoom at " + size[0] + "x" + size[1]);
                    String myLabel = map.getRenderedLabelTextForId("Mirpur-10");
                    report(map.hasRenderedYouAreHerePin()
                                    && myLabel != null && (myLabel.contains("★") || myLabel.contains("*")),
                            "My area renders distinct You are here pin with star ('" + myLabel + "') at "
                                    + size[0] + "x" + size[1]);
                    savePng(mirpurImg, outDir.resolve("mirpur_" + size[0] + "x" + size[1] + ".png"));
                });
            }

            // Simulate 150% HiDPI scaling (Windows 150% / macOS Retina) cleanly at 1100x720
            SwingUtilities.invokeAndWait(() -> {
                frame.setSize(1100, 720);
                frame.validate();
                frame.doLayout();
                map.jumpToDhaka();
                BufferedImage hidpiImg = new BufferedImage(
                        Math.max(1, (int) Math.round(map.getWidth() * 1.5)),
                        Math.max(1, (int) Math.round(map.getHeight() * 1.5)),
                        BufferedImage.TYPE_INT_ARGB);
                Graphics2D g2 = hidpiImg.createGraphics();
                g2.scale(1.5, 1.5);
                map.paintAll(g2);
                g2.dispose();
                verifyNoLabelOverlap(map, "150% HiDPI scaling at 1100x720");
                verifyControlsInsideMap(map, "150% HiDPI scaling at 1100x720");
            });

            // Test Green My Area pin visibility at every zoom + green wording + tooltip non-overlap + High-risk nearby
            SwingUtilities.invokeAndWait(() -> {
                Block mirpur1 = blockService.requireBlock("Mirpur-1");
                map.setMyAreaBlockId(mirpur1.getId());
                cardHolder[0].setContext(resident, mirpur1.getId(), mirpur1);
                map.jumpToDhaka();
                paintToImage(map);
                report(map.hasRenderedYouAreHerePin()
                                && map.getRenderedLabelTextForId("Mirpur-1") != null,
                        "Green My area shows distinct You are here pin + name even at City zoom");

                map.focusOnBlock(mirpur1);
                paintToImage(map);
                report(map.hasRenderedYouAreHerePin()
                                && map.getRenderedLabelTextForId("Mirpur-1") != null,
                        "Green My area shows distinct You are here pin + name at close zoom");

                // Verify Green wording ("A few reports, stay alert" when verified recent reports > 0 vs "No major reports" when 0)
                String greenTip = map.computeToolTipForId("Mirpur-1");
                String greenLegend = map.getGreenLegendLabel().getText();
                report(greenTip != null && greenTip.contains("A few reports, stay alert")
                                && greenLegend.contains("A few reports, stay alert")
                                && panelContainsText(cardHolder[0], "A few reports, stay alert"),
                        "Green area with verified reports shows 'A few reports, stay alert' in card, tooltip & legend");

                // Zero-report green block wording check ("No major reports")
                Block isolatedGreen = new Block("ZeroArea", "ZeroArea");
                Zone z = blockService.findZoneByName("Mirpur");
                z.addChild(isolatedGreen);
                store.getBlocks().add(isolatedGreen);
                map.focusOnBlock(isolatedGreen);
                cardHolder[0].setContext(resident, mirpur1.getId(), isolatedGreen);
                paintToImage(map);
                report(panelContainsText(cardHolder[0], "No major reports")
                                && map.getGreenLegendLabel().getText().contains("No major reports"),
                        "Green area with 0 recent reports shows 'No major reports' in card and legend");
                z.getChildren().remove(isolatedGreen);
                store.getBlocks().remove(isolatedGreen);
                map.focusOnBlock(mirpur1);
                cardHolder[0].setContext(resident, mirpur1.getId(), mirpur1);

                // Tooltip must never cover the selected marker
                map.focusOnBlock(mirpur1);
                paintToImage(map);
                Point center = map.getRenderedMarkerCenter("Mirpur-1");
                Rectangle selectedBounds = map.getRenderedSelectedVisualBounds();
                String tipText = map.computeToolTipForId("Mirpur-1");
                map.setToolTipText(tipText);
                JToolTip tip = map.createToolTip();
                tip.setTipText(tipText);
                Dimension tipDim = tip.getPreferredSize();
                Point loc = map.getToolTipLocation(new MouseEvent(
                        map, MouseEvent.MOUSE_MOVED, System.currentTimeMillis(), 0,
                        center.x, center.y - 10, 0, false));
                Rectangle tipRect = new Rectangle(loc.x, loc.y, tipDim.width, tipDim.height);
                report(!tipRect.intersects(selectedBounds),
                        "Tooltip rectangle (" + tipRect + ") does not cover selected marker (" + selectedBounds + ")");

                // High-risk areas now below area card: up to 5, nearest first, clicking selects & moves map
                ArrayList<JButton> highRiskBtns = findHighRiskButtons(cardHolder[0]);
                report(highRiskBtns.size() >= 1 && highRiskBtns.size() <= 5,
                        "High-risk areas now list shows up to 5 entries (" + highRiskBtns.size() + ")");
                highRiskBtns.get(0).doClick();
                paintToImage(map);
                report(cardHolder[0].getSelectedBlock() != null
                                && cardHolder[0].getSelectedBlock().getStatus() == BlockStatus.RED,
                        "Clicking a High-risk areas now item moves map and opens its card");
            });

            // Zoom limit (max 15) and Bangladesh pan bounds check
            SwingUtilities.invokeAndWait(() -> {
                JButton plus = map.getZoomInButton();
                for (int i = 0; i < 6; i++) {
                    plus.doClick();
                }
                report(map.getViewZoom() <= MapPanel.MAX_ZOOM && map.getViewZoom() == 15 && !plus.isEnabled(),
                        "Zoom-in is capped at level 15 (actual zoom=" + map.getViewZoom() + ")");

                double latTooFar = MapPanel.clampLat(45.0);
                double lonTooFar = MapPanel.clampLon(10.0);
                report(latTooFar >= MapPanel.MIN_LAT && latTooFar <= MapPanel.MAX_LAT
                        && lonTooFar >= MapPanel.MIN_LON && lonTooFar <= MapPanel.MAX_LON,
                        "Pan clamp keeps coordinates near Bangladesh");
                frame.dispose();
            });
        } finally {
            deleteRecursively(tempDir);
        }
    }

    private static void verifyProjectionRoundTrip(MapPanel map, String context) {
        double[][] testCoords = {
            { 23.8084, 90.3683 }, // Mirpur-10
            { 23.7541, 90.3714 }, // Dhanmondi-27
            { 23.8689, 90.3992 }  // Uttara Sector 7
        };
        double maxErr = 0.0;
        for (double[] coord : testCoords) {
            Point pt = map.geoToScreen(coord[0], coord[1]);
            double[] back = map.screenToGeo(pt);
            double err = Math.max(Math.abs(back[0] - coord[0]), Math.abs(back[1] - coord[1]));
            maxErr = Math.max(maxErr, err);
        }
        report(maxErr < 0.001,
                "Lat/lon <-> screen conversion round-trip accurate (" + context + ", maxErr="
                        + String.format(java.util.Locale.US, "%.6f", maxErr) + ")");
    }

    private static void verifyNoLabelOverlap(MapPanel map, String context) {
        ArrayList<Rectangle> labels = map.getRenderedLabelBounds();
        boolean overlap = false;
        for (int i = 0; i < labels.size(); i++) {
            for (int j = i + 1; j < labels.size(); j++) {
                if (labels.get(i).intersects(labels.get(j))) {
                    overlap = true;
                    break;
                }
            }
        }
        report(!labels.isEmpty() && !overlap,
                "No visible labels overlap (" + labels.size() + " visible) — " + context);
    }

    private static void verifyControlsInsideMap(MapPanel map, String context) {
        int mw = map.getWidth();
        int mh = map.getHeight();
        Rectangle bottomBounds = map.getBottomBar().getBounds();
        int bottomY = bottomBounds.y > 0 ? bottomBounds.y : mh - 32;

        Component[] controls = {
            map.getMyAreaJumpButton(),
            map.getDhakaJumpButton(),
            map.getZoomInButton(),
            map.getZoomOutButton()
        };
        boolean allOk = true;
        for (Component c : controls) {
            Rectangle b = SwingUtilities.convertRectangle(c.getParent(), c.getBounds(), map);
            boolean inside = c.isShowing()
                    && b.width > 0 && b.height > 0
                    && b.x >= 12
                    && b.y >= 12
                    && b.x + b.width <= mw - 12
                    && b.y + b.height <= bottomY - 12;
            if (!inside) {
                System.out.println("  Control out of 12px margin in " + context + ": " + b
                        + " map=" + mw + "x" + mh + " bottomY=" + bottomY);
                allOk = false;
            }
        }
        JLabel attr = map.getAttributionLabel();
        Rectangle attrBounds = SwingUtilities.convertRectangle(attr.getParent(), attr.getBounds(), map);
        boolean attrVisible = attr.isShowing()
                && !attr.getText().isBlank()
                && attrBounds.x >= 0
                && attrBounds.x + attrBounds.width <= mw
                && attrBounds.y + attrBounds.height <= mh;
        report(allOk && attrVisible,
                "Controls stay inside map (>= 12px margin) and attribution visible — " + context);
    }

    private static void waitForViewportTiles(MapPanel map) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3000L;
        while (map.getTileClient().getPendingJobCount() > 0 && System.currentTimeMillis() < deadline) {
            Thread.sleep(100);
        }
    }

    private static BufferedImage paintToImage(MapPanel map) {
        BufferedImage img = new BufferedImage(
                Math.max(1, map.getWidth()), Math.max(1, map.getHeight()), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = img.createGraphics();
        map.paintAll(g2);
        g2.dispose();
        return img;
    }

    private static void savePng(BufferedImage img, Path file) {
        try {
            ImageIO.write(img, "PNG", file.toFile());
        } catch (Exception ex) {
            throw new RuntimeException("Could not write " + file + ": " + ex.getMessage(), ex);
        }
    }

    private static byte[] createMinimalPngBytes() throws IOException {
        BufferedImage img = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(220, 230, 240));
        g.fillRect(0, 0, 256, 256);
        g.dispose();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageIO.write(img, "PNG", bos);
        return bos.toByteArray();
    }

    private static boolean panelContainsText(java.awt.Container root, String needle) {
        for (Component c : root.getComponents()) {
            if (c instanceof JLabel lbl && lbl.getText() != null && lbl.getText().contains(needle)) {
                return true;
            }
            if (c instanceof javax.swing.JTextArea ta && ta.getText() != null && ta.getText().contains(needle)) {
                return true;
            }
            if (c instanceof java.awt.Container sub && panelContainsText(sub, needle)) {
                return true;
            }
        }
        return false;
    }

    private static ArrayList<JButton> findHighRiskButtons(java.awt.Container root) {
        ArrayList<JButton> list = new ArrayList<>();
        for (Component c : root.getComponents()) {
            if (c instanceof JButton btn && btn.getToolTipText() != null
                    && btn.getToolTipText().startsWith("Jump to ")) {
                list.add(btn);
            } else if (c instanceof java.awt.Container sub) {
                list.addAll(findHighRiskButtons(sub));
            }
        }
        return list;
    }

    private static void deleteRecursively(Path root) {
        if (root == null || !Files.exists(root)) {
            return;
        }
        try (var stream = Files.walk(root)) {
            stream.sorted((a, b) -> b.compareTo(a))
                    .forEach(p -> {
                        try {
                            Files.deleteIfExists(p);
                        } catch (Exception ignored) {
                        }
                    });
        } catch (Exception ignored) {
        }
    }
}

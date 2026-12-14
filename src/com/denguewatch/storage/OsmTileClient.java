package com.denguewatch.storage;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/**
 * Pure Java 17 basemap tile fetcher and per-style cache.
 * Primary basemap: CARTO light raster tiles without labels (standard + Retina @2x).
 * Automatic fallback: standard OpenStreetMap tiles faded in Java (grayscale + white wash)
 * when the CARTO API key is missing, rejected, or CARTO cannot be reached.
 * Both disk cache decoding and HTTP fetches run off the Swing Event Dispatch Thread.
 * Error tiles are never cached and the API key is never logged or exposed.
 */
public class OsmTileClient {

    public static final int TILE_SIZE = 256;

    private static final String USER_AGENT = "DengueWatch-Dhaka-Desktop/1.0";
    private static final Path DEFAULT_PROPERTIES_PATH = Paths.get("map.properties");
    private static final Path DEFAULT_CACHE_ROOT = Paths.get("data", "tiles");

    private final Path propertiesPath;
    private volatile Path cacheRoot;
    private final String cartoUrlTemplate;
    private final String osmUrlTemplate;
    private final String cartoApiKey;
    private final HttpClient httpClient;
    private final Map<String, BufferedImage> memoryCache = new ConcurrentHashMap<>();
    private final Set<String> inFlight = ConcurrentHashMap.newKeySet();
    private final AtomicInteger pendingJobs = new AtomicInteger(0);
    private final ExecutorService diskExecutor;
    private final ExecutorService networkExecutor;

    private volatile boolean cartoRejectedOrUnreachable = false;
    private volatile boolean offlineDetected = false;
    private volatile boolean cartoTileLoaded = false;
    private volatile boolean anyLiveTileLoaded = false;

    public OsmTileClient() {
        this(DEFAULT_PROPERTIES_PATH, resolveWritableCacheRoot(DEFAULT_CACHE_ROOT));
    }

    public OsmTileClient(Path propertiesPath, Path cacheRoot) {
        this(propertiesPath, cacheRoot,
                "https://basemaps.cartocdn.com/rastertiles/light_nolabels/{z}/{x}/{y}{scale}.png?key={key}",
                "https://tile.openstreetmap.org/{z}/{x}/{y}.png");
    }

    public OsmTileClient(Path propertiesPath,
                         Path cacheRoot,
                         String cartoUrlTemplate,
                         String osmUrlTemplate) {
        this.propertiesPath = propertiesPath;
        this.cacheRoot = cacheRoot != null ? cacheRoot : resolveWritableCacheRoot(DEFAULT_CACHE_ROOT);
        this.cartoUrlTemplate = cartoUrlTemplate;
        this.osmUrlTemplate = osmUrlTemplate;
        this.cartoApiKey = loadCartoApiKey(propertiesPath);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(4))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        this.diskExecutor = Executors.newFixedThreadPool(2, runnable -> {
            Thread t = new Thread(runnable, "basemap-disk-loader");
            t.setDaemon(true);
            return t;
        });
        this.networkExecutor = Executors.newFixedThreadPool(6, runnable -> {
            Thread t = new Thread(runnable, "basemap-net-loader");
            t.setDaemon(true);
            return t;
        });
    }

    private static String loadCartoApiKey(Path path) {
        if (path == null || !Files.exists(path)) {
            return "";
        }
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(path)) {
            props.load(in);
            String key = props.getProperty("carto.apiKey");
            return key == null ? "" : key.trim();
        } catch (IOException ignored) {
            return "";
        }
    }

    /**
     * Returns true when CARTO is currently selected as the active basemap style
     * (API key is present and has not been rejected or failed).
     */
    public boolean usesCartoBasemap() {
        return !cartoApiKey.isEmpty() && !cartoRejectedOrUnreachable;
    }

    public boolean hasConfiguredKey() {
        return !cartoApiKey.isEmpty();
    }

    public boolean isOfflineDetected() {
        return offlineDetected;
    }

    public String getAttributionText() {
        if (usesCartoBasemap() && (cartoTileLoaded || !offlineDetected)) {
            return "© OpenStreetMap contributors, © CARTO";
        }
        return "© OpenStreetMap contributors";
    }

    /**
     * Legacy helper delegating to standard (1x) display resolution.
     */
    public BufferedImage getTile(int zoom, int tileX, int tileY, Runnable onLoaded) {
        return getTile(zoom, tileX, tileY, false, onLoaded);
    }

    /**
     * Returns an in-memory tile immediately or schedules async disk-cache lookup
     * (followed by background HTTP fetch if not cached) off the Swing EDT.
     */
    public BufferedImage getTile(int zoom,
                                 int tileX,
                                 int tileY,
                                 boolean retinaDisplay,
                                 Runnable onLoaded) {
        int maxIndex = 1 << zoom;
        if (zoom < 0 || tileY < 0 || tileY >= maxIndex) {
            return null;
        }
        int wrappedX = ((tileX % maxIndex) + maxIndex) % maxIndex;
        TileStyle style = selectStyle(retinaDisplay);
        String cacheKey = buildCacheKey(style, zoom, wrappedX, tileY);

        BufferedImage cached = memoryCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        if (!inFlight.add(cacheKey)) {
            return null;
        }

        pendingJobs.incrementAndGet();
        try {
            diskExecutor.submit(() -> resolveDiskThenNetwork(
                    style, zoom, wrappedX, tileY, cacheKey, onLoaded));
        } catch (RuntimeException ex) {
            inFlight.remove(cacheKey);
            pendingJobs.decrementAndGet();
        }
        return null;
    }

    /**
     * Pure memory lookup for zoomed child fallback (no disk or network I/O).
     */
    public BufferedImage getMemoryCachedTile(int zoom, int tileX, int tileY, boolean retinaDisplay) {
        int maxIndex = 1 << zoom;
        if (zoom < 0 || tileY < 0 || tileY >= maxIndex) {
            return null;
        }
        int wrappedX = ((tileX % maxIndex) + maxIndex) % maxIndex;
        TileStyle style = selectStyle(retinaDisplay);
        return memoryCache.get(buildCacheKey(style, zoom, wrappedX, tileY));
    }

    /**
     * Looks in memoryCache for a coarser ancestor tile (up to 4 zoom levels up)
     * so zooming or panning renders an immediate scaled placeholder with zero gray squares.
     */
    public AncestorTile findAncestorTile(int zoom, int tileX, int tileY, boolean retinaDisplay) {
        int maxIndex = 1 << zoom;
        if (zoom <= 0 || tileY < 0 || tileY >= maxIndex) {
            return null;
        }
        int wrappedX = ((tileX % maxIndex) + maxIndex) % maxIndex;
        TileStyle style = selectStyle(retinaDisplay);

        for (int dz = 1; dz <= 4 && zoom - dz >= 0; dz++) {
            int parentZoom = zoom - dz;
            int px = wrappedX >> dz;
            int py = tileY >> dz;
            BufferedImage parent = memoryCache.get(buildCacheKey(style, parentZoom, px, py));
            if (parent != null) {
                int scale = 1 << dz;
                int subCol = wrappedX & (scale - 1);
                int subRow = tileY & (scale - 1);
                int srcW = parent.getWidth();
                int srcH = parent.getHeight();
                int x1 = (subCol * srcW) / scale;
                int y1 = (subRow * srcH) / scale;
                int x2 = ((subCol + 1) * srcW) / scale;
                int y2 = ((subRow + 1) * srcH) / scale;
                return new AncestorTile(parent, x1, y1, x2, y2);
            }
        }
        return null;
    }

    private void resolveDiskThenNetwork(TileStyle style,
                                        int zoom,
                                        int tileX,
                                        int tileY,
                                        String cacheKey,
                                        Runnable onLoaded) {
        boolean handedOff = false;
        try {
            BufferedImage diskImage = loadCachedTileFromDisk(style, zoom, tileX, tileY);
            if (diskImage != null) {
                BufferedImage prepared = prepareForDisplay(style, diskImage);
                memoryCache.put(cacheKey, prepared);
                if (style.isCarto) {
                    cartoTileLoaded = true;
                }
                anyLiveTileLoaded = true;
                offlineDetected = false;
                notifyLoaded(onLoaded);
                return;
            }

            networkExecutor.submit(() -> {
                try {
                    fetchAndCacheTile(style, zoom, tileX, tileY, cacheKey, onLoaded);
                } finally {
                    inFlight.remove(cacheKey);
                    pendingJobs.decrementAndGet();
                }
            });
            handedOff = true;
        } finally {
            if (!handedOff) {
                inFlight.remove(cacheKey);
                pendingJobs.decrementAndGet();
            }
        }
    }

    private static String buildCacheKey(TileStyle style, int zoom, int tileX, int tileY) {
        return style.dirName + "/" + zoom + "/" + tileX + "/" + tileY;
    }

    private TileStyle selectStyle(boolean retinaDisplay) {
        if (usesCartoBasemap()) {
            return retinaDisplay ? TileStyle.CARTO_2X : TileStyle.CARTO_1X;
        }
        return TileStyle.OSM_FADED;
    }

    private BufferedImage loadCachedTileFromDisk(TileStyle style, int zoom, int tileX, int tileY) {
        Path styleFile = tileDiskPath(style, zoom, tileX, tileY);
        return readImageFile(styleFile);
    }

    private BufferedImage readImageFile(Path file) {
        if (file == null || !Files.exists(file)) {
            return null;
        }
        try {
            return ImageIO.read(file.toFile());
        } catch (IOException ignored) {
            return null;
        }
    }

    private Path tileDiskPath(TileStyle style, int zoom, int tileX, int tileY) {
        return tileDiskPath(cacheRoot, style, zoom, tileX, tileY);
    }

    private static Path tileDiskPath(Path root, TileStyle style, int zoom, int tileX, int tileY) {
        return root.resolve(style.dirName)
                .resolve(String.valueOf(zoom))
                .resolve(String.valueOf(tileX))
                .resolve(tileY + ".png");
    }

    private void fetchAndCacheTile(TileStyle style,
                                   int zoom,
                                   int tileX,
                                   int tileY,
                                   String cacheKey,
                                   Runnable onLoaded) {
        if (style.isCarto) {
            boolean ok = tryFetchStyle(style, zoom, tileX, tileY, cacheKey, onLoaded);
            if (ok) {
                cartoTileLoaded = true;
                anyLiveTileLoaded = true;
                offlineDetected = false;
                return;
            }
            // Key rejected or CARTO unreachable: switch cleanly to faded OSM fallback
            cartoRejectedOrUnreachable = true;
            String osmKey = buildCacheKey(TileStyle.OSM_FADED, zoom, tileX, tileY);
            BufferedImage existingOsm = loadCachedTileFromDisk(TileStyle.OSM_FADED, zoom, tileX, tileY);
            if (existingOsm != null) {
                memoryCache.put(osmKey, prepareForDisplay(TileStyle.OSM_FADED, existingOsm));
                anyLiveTileLoaded = true;
                offlineDetected = false;
                notifyLoaded(onLoaded);
                return;
            }
            boolean osmOk = tryFetchStyle(TileStyle.OSM_FADED, zoom, tileX, tileY, osmKey, onLoaded);
            if (osmOk) {
                anyLiveTileLoaded = true;
                offlineDetected = false;
            } else if (!anyLiveTileLoaded) {
                offlineDetected = true;
            }
            return;
        }

        boolean osmOk = tryFetchStyle(TileStyle.OSM_FADED, zoom, tileX, tileY, cacheKey, onLoaded);
        if (osmOk) {
            anyLiveTileLoaded = true;
            offlineDetected = false;
        } else if (!anyLiveTileLoaded) {
            offlineDetected = true;
        }
    }

    private boolean tryFetchStyle(TileStyle style,
                                  int zoom,
                                  int tileX,
                                  int tileY,
                                  String cacheKey,
                                  Runnable onLoaded) {
        String url = buildTileUrl(style, zoom, tileX, tileY);
        if (url == null) {
            return false;
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", USER_AGENT)
                .header("Accept", "image/png,image/*;q=0.8")
                .timeout(Duration.ofSeconds(6))
                .GET()
                .build();

        try {
            HttpResponse<byte[]> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                return false;
            }
            byte[] bytes = response.body();
            if (bytes == null || bytes.length == 0) {
                return false;
            }
            BufferedImage raw = ImageIO.read(new ByteArrayInputStream(bytes));
            if (raw == null) {
                // Do not cache non-image error payloads
                return false;
            }
            BufferedImage prepared = prepareForDisplay(style, raw);
            memoryCache.put(cacheKey, prepared);
            saveTileToDisk(style, zoom, tileX, tileY, bytes);
            notifyLoaded(onLoaded);
            return true;
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return false;
        }
    }

    private String buildTileUrl(TileStyle style, int zoom, int tileX, int tileY) {
        if (style == TileStyle.OSM_FADED) {
            return osmUrlTemplate
                    .replace("{z}", String.valueOf(zoom))
                    .replace("{x}", String.valueOf(tileX))
                    .replace("{y}", String.valueOf(tileY));
        }
        if (cartoApiKey.isEmpty()) {
            return null;
        }
        String encodedKey = URLEncoder.encode(cartoApiKey, StandardCharsets.UTF_8);
        String scale = (style == TileStyle.CARTO_2X) ? "@2x" : "";
        return cartoUrlTemplate
                .replace("{z}", String.valueOf(zoom))
                .replace("{x}", String.valueOf(tileX))
                .replace("{y}", String.valueOf(tileY))
                .replace("{scale}", scale)
                .replace("{key}", encodedKey);
    }

    private void notifyLoaded(Runnable onLoaded) {
        if (onLoaded != null) {
            SwingUtilities.invokeLater(onLoaded);
        }
    }

    private BufferedImage prepareForDisplay(TileStyle style, BufferedImage raw) {
        if (style == TileStyle.OSM_FADED) {
            return fadeCalmBasemap(raw);
        }
        return raw;
    }

    /**
     * Fades busy map imagery in Java (grayscale conversion followed by a gentle 42% white wash)
     * using batched integer array pixel ops so tiles prepare in under a millisecond.
     */
    public static BufferedImage fadeCalmBasemap(BufferedImage src) {
        if (src == null) {
            return null;
        }
        int w = src.getWidth();
        int h = src.getHeight();
        int[] pixels = new int[w * h];
        src.getRGB(0, 0, w, h, pixels, 0, w);
        for (int i = 0; i < pixels.length; i++) {
            int argb = pixels[i];
            int r = (argb >>> 16) & 0xFF;
            int g = (argb >>> 8) & 0xFF;
            int b = argb & 0xFF;

            int gray = (77 * r + 150 * g + 29 * b + 128) >>> 8;
            int calm = Math.min(255, (gray * 58 + 10710 + 50) / 100);
            pixels[i] = (argb & 0xFF000000) | (calm << 16) | (calm << 8) | calm;
        }
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        out.setRGB(0, 0, w, h, pixels, 0, w);
        return out;
    }

    private static Path resolveWritableCacheRoot(Path preferred) {
        if (isDirectoryWritable(preferred)) {
            return preferred;
        }
        return tempCacheRoot();
    }

    private static Path tempCacheRoot() {
        return Paths.get(System.getProperty("java.io.tmpdir"), "denguewatch-tiles");
    }

    private static boolean isDirectoryWritable(Path dir) {
        if (dir == null) {
            return false;
        }
        try {
            Files.createDirectories(dir);
            return Files.isDirectory(dir) && Files.isWritable(dir);
        } catch (IOException | SecurityException ignored) {
            return false;
        }
    }

    private void saveTileToDisk(TileStyle style, int zoom, int tileX, int tileY, byte[] bytes) {
        Path primaryFile = tileDiskPath(cacheRoot, style, zoom, tileX, tileY);
        if (writeTileAtomically(primaryFile, bytes)) {
            return;
        }
        // Fallback to temp directory if working folder is read-only or locked
        Path fallbackRoot = tempCacheRoot();
        if (!fallbackRoot.equals(cacheRoot)) {
            this.cacheRoot = fallbackRoot;
            writeTileAtomically(tileDiskPath(fallbackRoot, style, zoom, tileX, tileY), bytes);
        }
    }

    private static boolean writeTileAtomically(Path diskFile, byte[] bytes) {
        Path tempFile = null;
        try {
            Path parent = diskFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
                tempFile = Files.createTempFile(parent, "tile-", ".tmp");
                Files.write(tempFile, bytes);
                Files.move(tempFile, diskFile, StandardCopyOption.REPLACE_EXISTING);
            } else {
                Files.write(diskFile, bytes);
            }
            return true;
        } catch (IOException | SecurityException ignored) {
            return false;
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException ignored) {
                }
            }
        }
    }

    public int getPendingJobCount() {
        return pendingJobs.get();
    }

    /**
     * Crop coordinates inside a cached coarser-zoom tile used as an instant placeholder.
     */
    public static final class AncestorTile {
        public final BufferedImage image;
        public final int srcX1;
        public final int srcY1;
        public final int srcX2;
        public final int srcY2;

        AncestorTile(BufferedImage image, int srcX1, int srcY1, int srcX2, int srcY2) {
            this.image = image;
            this.srcX1 = srcX1;
            this.srcY1 = srcY1;
            this.srcX2 = srcX2;
            this.srcY2 = srcY2;
        }
    }

    private enum TileStyle {
        CARTO_1X("carto_light_1x", true),
        CARTO_2X("carto_light_2x", true),
        OSM_FADED("osm_standard", false);

        final String dirName;
        final boolean isCarto;

        TileStyle(String dirName, boolean isCarto) {
            this.dirName = dirName;
            this.isCarto = isCarto;
        }
    }

    // --- Standard Web Mercator projection formulas ---

    public static double lonToWorldPixelX(double lon, int zoom) {
        double n = (1 << zoom) * (double) TILE_SIZE;
        return (lon + 180.0) / 360.0 * n;
    }

    public static double latToWorldPixelY(double lat, int zoom) {
        double clampedLat = Math.max(-85.0511, Math.min(85.0511, lat));
        double latRad = Math.toRadians(clampedLat);
        double n = (1 << zoom) * (double) TILE_SIZE;
        double merc = Math.log(Math.tan(latRad) + 1.0 / Math.cos(latRad));
        return (1.0 - merc / Math.PI) / 2.0 * n;
    }

    public static double worldPixelXToLon(double pixelX, int zoom) {
        double n = (1 << zoom) * (double) TILE_SIZE;
        return pixelX / n * 360.0 - 180.0;
    }

    public static double worldPixelYToLat(double pixelY, int zoom) {
        double n = (1 << zoom) * (double) TILE_SIZE;
        double arg = Math.PI * (1.0 - 2.0 * pixelY / n);
        return Math.toDegrees(Math.atan(Math.sinh(arg)));
    }
}

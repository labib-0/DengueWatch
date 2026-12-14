package com.denguewatch.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Stores both:
 * 1. Real-world GPS (latitude, longitude) coordinates for Dhaka, all 8 zones, and all 48 areas.
 * 2. Normalized (0.0 to 1.0) positions for offline static map images (resources/map_positions.properties).
 */
public class MapPositionStore {

    public static final Path PROPERTIES_PATH = Paths.get("resources", "map_positions.properties");

    private final Map<String, double[]> defaults = new LinkedHashMap<>();
    private final Map<String, double[]> positions = new LinkedHashMap<>();
    private final Map<String, double[]> zoneGeoCoords = new LinkedHashMap<>();
    private final Map<String, double[]> blockGeoCoords = new LinkedHashMap<>();

    public MapPositionStore() {
        registerDefaults();
        registerGeoCoordinates();
        load();
    }

    private void registerDefaults() {
        // Level 1: Bangladesh (aligned to resources/images/bangladesh.png)
        defaults.put(key("BANGLADESH", "Dhaka"), new double[] { 0.4980, 0.4879 });

        // Level 2: Dhaka zones (aligned to resources/images/dhaka.png)
        defaults.put(key("DHAKA", "Uttara"), new double[] { 0.5012, 0.1353 });
        defaults.put(key("DHAKA", "Mirpur"), new double[] { 0.3333, 0.4475 });
        defaults.put(key("DHAKA", "Gulshan-Banani"), new double[] { 0.5545, 0.5297 });
        defaults.put(key("DHAKA", "Badda"), new double[] { 0.7048, 0.6012 });
        defaults.put(key("DHAKA", "Mohammadpur"), new double[] { 0.3412, 0.7138 });
        defaults.put(key("DHAKA", "Farmgate-Tejgaon"), new double[] { 0.4673, 0.7159 });
        defaults.put(key("DHAKA", "Dhanmondi"), new double[] { 0.3848, 0.7817 });
        defaults.put(key("DHAKA", "Motijheel"), new double[] { 0.6739, 0.8827 });

        // Level 3: Mirpur blocks (aligned to resources/images/mirpur.png)
        defaults.put(key("MIRPUR", "Pallabi"), new double[] { 0.4679, 0.2108 });
        defaults.put(key("MIRPUR", "Mirpur-12"), new double[] { 0.5839, 0.2304 });
        defaults.put(key("MIRPUR", "Kalshi"), new double[] { 0.7036, 0.2893 });
        defaults.put(key("MIRPUR", "Mirpur-11"), new double[] { 0.4875, 0.3375 });
        defaults.put(key("MIRPUR", "Mirpur-6"), new double[] { 0.4679, 0.4876 });
        defaults.put(key("MIRPUR", "Mirpur-10"), new double[] { 0.5411, 0.5286 });
        defaults.put(key("MIRPUR", "Mirpur-2"), new double[] { 0.3393, 0.5661 });
        defaults.put(key("MIRPUR", "Mirpur-1"), new double[] { 0.2554, 0.6447 });
        defaults.put(key("MIRPUR", "Kazipara"), new double[] { 0.6054, 0.6929 });
        defaults.put(key("MIRPUR", "Shewrapara"), new double[] { 0.6679, 0.8411 });
    }

    private void registerGeoCoordinates() {
        // Dhaka zones
        zoneGeoCoords.put("Uttara", new double[] { 23.8693, 90.3927 });
        zoneGeoCoords.put("Mirpur", new double[] { 23.8100, 90.3650 });
        zoneGeoCoords.put("Gulshan-Banani", new double[] { 23.7944, 90.4015 });
        zoneGeoCoords.put("Badda", new double[] { 23.7808, 90.4263 });
        zoneGeoCoords.put("Mohammadpur", new double[] { 23.7594, 90.3663 });
        zoneGeoCoords.put("Farmgate-Tejgaon", new double[] { 23.7590, 90.3871 });
        zoneGeoCoords.put("Dhanmondi", new double[] { 23.7465, 90.3735 });
        zoneGeoCoords.put("Motijheel", new double[] { 23.7273, 90.4212 });

        // All 48 Dhaka areas (real OpenStreetMap coordinates)
        // Mirpur
        blockGeoCoords.put("Pallabi", new double[] { 23.8262, 90.3642 });
        blockGeoCoords.put("Mirpur-12", new double[] { 23.8251, 90.3707 });
        blockGeoCoords.put("Kalshi", new double[] { 23.8218, 90.3774 });
        blockGeoCoords.put("Mirpur-11", new double[] { 23.8191, 90.3653 });
        blockGeoCoords.put("Mirpur-6", new double[] { 23.8107, 90.3642 });
        blockGeoCoords.put("Mirpur-10", new double[] { 23.8084, 90.3683 });
        blockGeoCoords.put("Mirpur-2", new double[] { 23.8063, 90.3570 });
        blockGeoCoords.put("Mirpur-1", new double[] { 23.8019, 90.3523 });
        blockGeoCoords.put("Kazipara", new double[] { 23.7992, 90.3719 });
        blockGeoCoords.put("Shewrapara", new double[] { 23.7909, 90.3754 });

        // Uttara
        blockGeoCoords.put("Uttara Sector 1", new double[] { 23.8535, 90.4053 });
        blockGeoCoords.put("Uttara Sector 3", new double[] { 23.8597, 90.4013 });
        blockGeoCoords.put("Uttara Sector 7", new double[] { 23.8689, 90.3992 });
        blockGeoCoords.put("Uttara Sector 11", new double[] { 23.8768, 90.3902 });
        blockGeoCoords.put("Uttara Sector 14", new double[] { 23.8681, 90.3829 });
        blockGeoCoords.put("Diabari", new double[] { 23.8686, 90.3652 });

        // Gulshan-Banani
        blockGeoCoords.put("Banani", new double[] { 23.7944, 90.4015 });
        blockGeoCoords.put("Gulshan-1", new double[] { 23.7800, 90.4154 });
        blockGeoCoords.put("Gulshan-2", new double[] { 23.7969, 90.4137 });
        blockGeoCoords.put("Baridhara", new double[] { 23.8034, 90.4203 });
        blockGeoCoords.put("Niketan", new double[] { 23.7750, 90.4114 });

        // Badda
        blockGeoCoords.put("North Badda", new double[] { 23.7854, 90.4279 });
        blockGeoCoords.put("Middle Badda", new double[] { 23.7808, 90.4263 });
        blockGeoCoords.put("South Badda", new double[] { 23.7751, 90.4218 });
        blockGeoCoords.put("Natun Bazar", new double[] { 23.7975, 90.4240 });
        blockGeoCoords.put("Rampura", new double[] { 23.7683, 90.4220 });

        // Dhanmondi
        blockGeoCoords.put("Dhanmondi-27", new double[] { 23.7541, 90.3714 });
        blockGeoCoords.put("Dhanmondi-15", new double[] { 23.7383, 90.3812 });
        blockGeoCoords.put("Dhanmondi-4", new double[] { 23.7411, 90.3802 });
        blockGeoCoords.put("Kalabagan", new double[] { 23.7471, 90.3832 });
        blockGeoCoords.put("Jigatola", new double[] { 23.7403, 90.3720 });
        blockGeoCoords.put("Green Road", new double[] { 23.7456, 90.3853 });

        // Mohammadpur
        blockGeoCoords.put("Mohammadpur", new double[] { 23.7594, 90.3663 });
        blockGeoCoords.put("Lalmatia", new double[] { 23.7558, 90.3685 });
        blockGeoCoords.put("Adabor", new double[] { 23.7723, 90.3573 });
        blockGeoCoords.put("Shyamoli", new double[] { 23.7744, 90.3654 });
        blockGeoCoords.put("Gabtoli", new double[] { 23.7830, 90.3394 });

        // Farmgate-Tejgaon
        blockGeoCoords.put("Farmgate", new double[] { 23.7590, 90.3871 });
        blockGeoCoords.put("Tejgaon", new double[] { 23.7628, 90.3913 });
        blockGeoCoords.put("Karwan Bazar", new double[] { 23.7513, 90.3928 });
        blockGeoCoords.put("Sher-e-Bangla Nagar", new double[] { 23.7779, 90.3740 });
        blockGeoCoords.put("Mohakhali", new double[] { 23.7799, 90.4083 });

        // Motijheel
        blockGeoCoords.put("Motijheel", new double[] { 23.7273, 90.4212 });
        blockGeoCoords.put("Paltan", new double[] { 23.7318, 90.4114 });
        blockGeoCoords.put("Kakrail", new double[] { 23.7385, 90.4071 });
        blockGeoCoords.put("Shantinagar", new double[] { 23.7385, 90.4139 });
        blockGeoCoords.put("Wari", new double[] { 23.7195, 90.4178 });
        blockGeoCoords.put("Shahbagh", new double[] { 23.7395, 90.3960 });
    }

    public void load() {
        positions.clear();
        for (Map.Entry<String, double[]> entry : defaults.entrySet()) {
            positions.put(entry.getKey(), entry.getValue().clone());
        }

        Properties props = new Properties();
        try (InputStream in = openPropertiesStream()) {
            if (in != null) {
                props.load(in);
            }
        } catch (IOException ignored) {
            return;
        }

        for (String name : props.stringPropertyNames()) {
            String raw = props.getProperty(name);
            if (raw == null) {
                continue;
            }
            String[] parts = raw.split(",");
            if (parts.length != 2) {
                continue;
            }
            try {
                double fx = clamp(Double.parseDouble(parts[0].trim()));
                double fy = clamp(Double.parseDouble(parts[1].trim()));
                positions.put(name.trim(), new double[] { fx, fy });
            } catch (NumberFormatException ignored) {
                // Keep default entry.
            }
        }
    }

    private InputStream openPropertiesStream() throws IOException {
        InputStream cpStream = getClass().getResourceAsStream("/map_positions.properties");
        if (cpStream != null) {
            return cpStream;
        }
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader != null) {
            InputStream loaderStream = loader.getResourceAsStream("map_positions.properties");
            if (loaderStream != null) {
                return loaderStream;
            }
        }
        Path[] candidates = {
            PROPERTIES_PATH,
            Paths.get(".", "resources", "map_positions.properties")
        };
        for (Path candidate : candidates) {
            if (Files.exists(candidate)) {
                return Files.newInputStream(candidate);
            }
        }
        return null;
    }

    public double[] getPosition(String levelName, String placeName) {
        double[] coords = positions.get(key(levelName, placeName));
        if (coords == null) {
            return new double[] { 0.5, 0.5 };
        }
        return coords.clone();
    }

    public double[] getDhakaCoordinates() {
        return new double[] { 23.7644, 90.3890 };
    }

    public double[] getZoneCoordinates(String zoneName) {
        double[] coords = zoneGeoCoords.get(zoneName);
        return coords != null ? coords.clone() : getDhakaCoordinates();
    }

    public double[] getBlockCoordinates(String blockName) {
        double[] coords = blockGeoCoords.get(blockName);
        return coords != null ? coords.clone() : getDhakaCoordinates();
    }

    private static String key(String levelName, String placeName) {
        return levelName.trim().toUpperCase(Locale.ENGLISH) + "."
                + placeName.trim().replace(' ', '_');
    }

    private static double clamp(double value) {
        return Math.max(0.02, Math.min(0.98, value));
    }
}

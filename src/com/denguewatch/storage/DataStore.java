package com.denguewatch.storage;

import com.denguewatch.model.Block;
import com.denguewatch.model.City;
import com.denguewatch.model.CleaningTask;
import com.denguewatch.model.Country;
import com.denguewatch.model.Place;
import com.denguewatch.model.Report;
import com.denguewatch.model.User;
import com.denguewatch.model.Zone;
import com.denguewatch.util.AppClock;
import java.io.IOException;
import java.io.InvalidClassException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;

/**
 * Central in-memory repository persisted via Java serialization to data/denguewatch.dat.
 * Holds the Place hierarchy (Country -> City -> Zone -> Block) plus ArrayLists of
 * users, reports, blocks, cleaning tasks, and the AppClock offset.
 */
public class DataStore implements Serializable {

    private static final long serialVersionUID = 4L;
    public static final Path DEFAULT_DATA_FILE = Paths.get("data", "denguewatch.dat");

    private Country rootCountry;
    private final ArrayList<User> users = new ArrayList<>();
    private final ArrayList<Report> reports = new ArrayList<>();
    private final ArrayList<Block> blocks = new ArrayList<>();
    private final ArrayList<CleaningTask> tasks = new ArrayList<>();
    private final AppClock clock = new AppClock();

    private int nextUserSeq = 1;
    private int nextReportSeq = 1;
    private int nextTaskSeq = 1;

    private transient Path storagePath = DEFAULT_DATA_FILE;

    public Country getRootCountry() {
        return rootCountry;
    }

    public void setRootCountry(Country rootCountry) {
        this.rootCountry = rootCountry;
        this.blocks.clear();
        if (rootCountry != null) {
            this.blocks.addAll(rootCountry.collectBlocks());
        }
    }

    public City getDhakaCity() {
        if (rootCountry == null) {
            return null;
        }
        for (Place child : rootCountry.getChildren()) {
            if (child instanceof City city) {
                return city;
            }
        }
        return null;
    }

    public ArrayList<Zone> getZones() {
        ArrayList<Zone> zones = new ArrayList<>();
        City dhaka = getDhakaCity();
        if (dhaka != null) {
            for (Place child : dhaka.getChildren()) {
                if (child instanceof Zone zone) {
                    zones.add(zone);
                }
            }
        }
        return zones;
    }

    public ArrayList<User> getUsers() {
        return users;
    }

    public ArrayList<Report> getReports() {
        return reports;
    }

    public ArrayList<Block> getBlocks() {
        return blocks;
    }

    public ArrayList<CleaningTask> getTasks() {
        return tasks;
    }

    public AppClock getClock() {
        return clock;
    }

    public String nextUserId() {
        return String.format("U-%03d", nextUserSeq++);
    }

    public String nextReportId() {
        return String.format("R-%04d", nextReportSeq++);
    }

    public String nextTaskId() {
        return String.format("T-%04d", nextTaskSeq++);
    }

    public void save() {
        save(storagePath != null ? storagePath : DEFAULT_DATA_FILE);
    }

    /**
     * Resets all repository collections, counters, and demo clock to 0, then re-seeds demo data.
     */
    public void resetToSeedData() {
        users.clear();
        reports.clear();
        blocks.clear();
        tasks.clear();
        rootCountry = null;
        nextUserSeq = 1;
        nextReportSeq = 1;
        nextTaskSeq = 1;
        clock.reset();
        SeedData.populate(this);
        save();
    }

    public void save(Path filePath) {
        this.storagePath = filePath;
        Path tempFile = null;
        try {
            Path parent = filePath.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path baseName = filePath.getFileName();
            String prefix = (baseName != null ? baseName.toString() : "denguewatch") + ".";
            tempFile = Files.createTempFile(parent, prefix, ".tmp");
            try (ObjectOutputStream out = new ObjectOutputStream(Files.newOutputStream(tempFile))) {
                out.writeObject(this);
            }
            try {
                Files.move(tempFile, filePath,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tempFile, filePath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to save data to " + filePath + ": " + e.getMessage(), e);
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException ignored) {
                }
            }
        }
    }

    public static DataStore loadOrCreate() {
        return loadOrCreate(DEFAULT_DATA_FILE);
    }

    public static DataStore loadOrCreate(Path filePath) {
        if (Files.exists(filePath)) {
            try (ObjectInputStream in = new ObjectInputStream(Files.newInputStream(filePath))) {
                Object loaded = in.readObject();
                if (loaded instanceof DataStore store) {
                    store.storagePath = filePath;
                    return store;
                }
            } catch (InvalidClassException e) {
                throw new IllegalStateException(
                        "Saved data file " + filePath + " is from an older model version. "
                        + "Please delete " + filePath + " and restart to re-seed demo data.", e);
            } catch (IOException | ClassNotFoundException e) {
                throw new IllegalStateException(
                        "Failed to load saved data from " + filePath + ": " + e.getMessage(), e);
            }
        }

        DataStore store = new DataStore();
        store.storagePath = filePath;
        SeedData.populate(store);
        store.save(filePath);
        return store;
    }
}

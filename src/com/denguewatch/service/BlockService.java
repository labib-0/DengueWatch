package com.denguewatch.service;

import com.denguewatch.model.Block;
import com.denguewatch.model.BlockStatus;
import com.denguewatch.model.City;
import com.denguewatch.model.Country;
import com.denguewatch.model.Officer;
import com.denguewatch.model.Place;
import com.denguewatch.model.Report;
import com.denguewatch.model.ReportState;
import com.denguewatch.model.ReportType;
import com.denguewatch.model.Zone;
import com.denguewatch.storage.DataStore;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Locale;

/**
 * Computes 14-day block risk scores & honest recent counts, exposes the Place hierarchy
 * (Country -> City -> Zone -> Block), and enforces manual Officer control over block/zone colors
 * and custom City Corporation zone notices.
 */
public class BlockService {

    public static final int REPORT_WINDOW_DAYS = 14;

    private final DataStore store;

    public BlockService(DataStore store) {
        this.store = store;
    }

    public Country getRootCountry() {
        return store.getRootCountry();
    }

    public City getDhakaCity() {
        return store.getDhakaCity();
    }

    public ArrayList<Zone> getZones() {
        return store.getZones();
    }

    public Zone findZoneByName(String zoneName) {
        if (zoneName == null) {
            return null;
        }
        for (Zone zone : getZones()) {
            if (zone.getName().equalsIgnoreCase(zoneName.trim())) {
                return zone;
            }
        }
        return null;
    }

    public Zone findZoneForBlock(Block block) {
        if (block == null) {
            return null;
        }
        for (Zone zone : getZones()) {
            for (Place child : zone.getChildren()) {
                if (child instanceof Block b && b.getId().equals(block.getId())) {
                    return zone;
                }
            }
        }
        return null;
    }

    public ArrayList<Block> getAllBlocks() {
        return store.getBlocks();
    }

    public ArrayList<Block> getHighRiskBlocks() {
        ArrayList<Block> highRisk = new ArrayList<>();
        for (Block block : store.getBlocks()) {
            if (block.getStatus() == BlockStatus.RED) {
                highRisk.add(block);
            }
        }
        return highRisk;
    }

    /**
     * Searches blocks by area name or parent zone name (case-insensitive),
     * ranking exact and prefix matches before partial or zone-only matches
     * and supporting space/hyphen-tolerant tokens (e.g. "mirpur 10", "uttara 7").
     */
    public ArrayList<Block> searchBlocks(String query) {
        ArrayList<Block> matches = new ArrayList<>();
        if (query == null || query.isBlank()) {
            return matches;
        }
        String rawNeedle = query.trim().toLowerCase(Locale.ENGLISH);
        String normNeedle = normalizeSearchText(rawNeedle);
        String[] tokens = normNeedle.isEmpty() ? new String[0] : normNeedle.split("\\s+");

        ArrayList<SearchCandidate> ranked = new ArrayList<>();
        for (Block block : store.getBlocks()) {
            Zone zone = findZoneForBlock(block);
            int rank = computeSearchRank(block, zone, rawNeedle, normNeedle, tokens);
            if (rank >= 0) {
                ranked.add(new SearchCandidate(block, rank));
            }
        }
        ranked.sort((a, b) -> {
            int cmp = Integer.compare(a.rank, b.rank);
            return cmp != 0 ? cmp : a.block.getName().compareToIgnoreCase(b.block.getName());
        });
        for (SearchCandidate sc : ranked) {
            matches.add(sc.block);
        }
        return matches;
    }

    private int computeSearchRank(Block block,
                                  Zone zone,
                                  String rawNeedle,
                                  String normNeedle,
                                  String[] tokens) {
        String blockRaw = block.getName().toLowerCase(Locale.ENGLISH);
        String blockNorm = normalizeSearchText(blockRaw);
        String zoneNorm = zone != null ? normalizeSearchText(zone.getName()) : "";

        if (blockRaw.equals(rawNeedle) || blockNorm.equals(normNeedle)) {
            return 0;
        }
        if (blockRaw.startsWith(rawNeedle) || blockNorm.startsWith(normNeedle)) {
            return 1;
        }
        for (String word : blockNorm.split("\\s+")) {
            if (word.startsWith(normNeedle)) {
                return 2;
            }
        }
        if (blockRaw.contains(rawNeedle) || blockNorm.contains(normNeedle)) {
            return 3;
        }
        if (tokens.length > 1 && containsAllTokens(blockNorm, tokens)) {
            return 4;
        }
        if (!zoneNorm.isEmpty() && zoneNorm.startsWith(normNeedle)) {
            return 5;
        }
        if (!zoneNorm.isEmpty() && zoneNorm.contains(normNeedle)) {
            return 6;
        }
        String combined = (blockNorm + " " + zoneNorm).trim();
        if (tokens.length > 0 && containsAllTokens(combined, tokens)) {
            return 7;
        }
        return -1;
    }

    private boolean containsAllTokens(String haystack, String[] tokens) {
        for (String token : tokens) {
            if (!token.isEmpty() && !haystack.contains(token)) {
                return false;
            }
        }
        return tokens.length > 0;
    }

    private String normalizeSearchText(String text) {
        if (text == null) {
            return "";
        }
        return text.toLowerCase(Locale.ENGLISH)
                .replace('-', ' ')
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static final class SearchCandidate {
        final Block block;
        final int rank;

        SearchCandidate(Block block, int rank) {
            this.block = block;
            this.rank = rank;
        }
    }

    public Block findBlockById(String blockId) {
        if (blockId == null) {
            return null;
        }
        for (Block block : store.getBlocks()) {
            if (block.getId().equals(blockId) || block.getName().equalsIgnoreCase(blockId.trim())) {
                return block;
            }
        }
        return null;
    }

    public Block requireBlock(String blockId) {
        Block block = findBlockById(blockId);
        if (block == null) {
            throw new IllegalArgumentException("Area not found: " + blockId);
        }
        return block;
    }

    /**
     * Returns all verified reports for this block created within the last 14 days,
     * including reports submitted before the block's last cleaning completion cut-off.
     * Used for honest resident counts and green-area alert wording.
     */
    public ArrayList<Report> getRecentVerifiedReports(Block block) {
        LocalDateTime now = store.getClock().now();
        LocalDateTime windowStart = now.minusDays(REPORT_WINDOW_DAYS);

        ArrayList<Report> recent = new ArrayList<>();
        for (Report report : store.getReports()) {
            if (!report.getBlockId().equals(block.getId())) {
                continue;
            }
            if (report.getState() != ReportState.VERIFIED) {
                continue;
            }
            LocalDateTime createdAt = report.getCreatedAt();
            if (createdAt.isAfter(now)) {
                continue;
            }
            if (!createdAt.isAfter(windowStart)) {
                continue;
            }
            recent.add(report);
        }
        return recent;
    }

    /**
     * Returns verified reports for this block created within the last 14 days
     * and strictly after the block's last approved cleaning completion time.
     * Used solely for risk-score calculation.
     */
    public ArrayList<Report> getActiveVerifiedReports(Block block) {
        LocalDateTime cutoff = block.getLastCleaningDoneCutoff();
        ArrayList<Report> recent = getRecentVerifiedReports(block);
        if (cutoff == null) {
            return recent;
        }
        ArrayList<Report> active = new ArrayList<>();
        for (Report report : recent) {
            if (report.getCreatedAt().isAfter(cutoff)) {
                active.add(report);
            }
        }
        return active;
    }

    /**
     * Sums polymorphic risk points across active verified reports for a block.
     */
    public int calculateScore(Block block) {
        int score = 0;
        for (Report report : getActiveVerifiedReports(block)) {
            score += report.getRiskPoints();
        }
        return score;
    }

    public int countRecentVerifiedCases(Block block) {
        return countReportsByType(getRecentVerifiedReports(block), ReportType.CASE);
    }

    public int countRecentVerifiedBreedingSites(Block block) {
        return countReportsByType(getRecentVerifiedReports(block), ReportType.BREEDING_SITE);
    }

    private int countReportsByType(ArrayList<Report> reports, ReportType reportType) {
        int count = 0;
        for (Report report : reports) {
            if (report.getReportType() == reportType) {
                count++;
            }
        }
        return count;
    }

    /**
     * Allows an officer to set an individual area's risk color manually at any time.
     */
    public void setBlockStatus(Officer officer, String blockId, BlockStatus targetStatus) {
        if (officer == null) {
            throw new IllegalArgumentException("Only a City Corporation Officer can change area color.");
        }
        if (targetStatus == null) {
            throw new IllegalArgumentException("Target color status is required.");
        }
        Block block = requireBlock(blockId);
        block.setStatusByOfficer(targetStatus, store.getClock().now());
        store.save();
    }

    /**
     * Allows an officer to set a whole Dhaka zone's risk color manually at any time
     * (applies to every area inside that zone).
     */
    public void setZoneStatus(Officer officer, String zoneName, BlockStatus targetStatus) {
        if (officer == null) {
            throw new IllegalArgumentException("Only a City Corporation Officer can change zone color.");
        }
        if (targetStatus == null) {
            throw new IllegalArgumentException("Target color status is required.");
        }
        Zone zone = findZoneByName(zoneName);
        if (zone == null) {
            throw new IllegalArgumentException("Zone not found: " + zoneName);
        }
        LocalDateTime now = store.getClock().now();
        for (Block block : zone.collectBlocks()) {
            block.setStatusByOfficer(targetStatus, now);
        }
        store.save();
    }

    /**
     * Sends a custom City Corporation notice from an officer to a specific Dhaka zone.
     */
    public void sendZoneMessage(Officer officer, String zoneName, String message) {
        if (officer == null) {
            throw new IllegalArgumentException("Only a City Corporation Officer can send zone notices.");
        }
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Please enter a notice message to send.");
        }
        Zone zone = findZoneByName(zoneName);
        if (zone == null) {
            throw new IllegalArgumentException("Zone not found: " + zoneName);
        }
        zone.setOfficerMessage(message, store.getClock().now());
        store.save();
    }

    /**
     * Sends a custom City Corporation notice from an officer to all Dhaka zones.
     */
    public void sendMessageToAllZones(Officer officer, String message) {
        if (officer == null) {
            throw new IllegalArgumentException("Only a City Corporation Officer can send zone notices.");
        }
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Please enter a notice message to send.");
        }
        LocalDateTime now = store.getClock().now();
        for (Zone zone : getZones()) {
            zone.setOfficerMessage(message, now);
        }
        store.save();
    }

    /**
     * Clears any custom officer notice on the specified Dhaka zone.
     */
    public void clearZoneMessage(Officer officer, String zoneName) {
        if (officer == null) {
            throw new IllegalArgumentException("Only a City Corporation Officer can clear zone notices.");
        }
        Zone zone = findZoneByName(zoneName);
        if (zone == null) {
            throw new IllegalArgumentException("Zone not found: " + zoneName);
        }
        zone.setOfficerMessage("", null);
        store.save();
    }

    /**
     * Advances the demo clock by the given number of days and saves (without auto-changing colors).
     */
    public void advanceClockDays(int days) {
        store.getClock().advanceDays(days);
        store.save();
    }

    /**
     * Resets demo clock offset to 0 and re-seeds fresh demo data.
     */
    public void resetDemoData() {
        store.resetToSeedData();
    }

    public int countBlocksByStatus(BlockStatus status) {
        int count = 0;
        for (Block block : store.getBlocks()) {
            if (block.getStatus() == status) {
                count++;
            }
        }
        return count;
    }
}

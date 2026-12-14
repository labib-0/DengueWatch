package com.denguewatch.model;

import java.time.LocalDateTime;
import java.util.ArrayList;

/**
 * Leaf Place representing a neighborhood/block in Dhaka.
 * Protects status transitions through officer-authorized domain methods (no public open setter).
 */
public class Block extends Place {

    private static final long serialVersionUID = 4L;
    public static final int RED_THRESHOLD = 6;

    private BlockStatus status;
    private LocalDateTime lastCleaningDoneCutoff;
    private LocalDateTime statusUpdatedAt;

    public Block(String id, String areaName) {
        super(id, areaName);
        this.status = BlockStatus.GREEN;
    }

    @Override
    protected void collectBlocksInto(ArrayList<Block> result) {
        result.add(this);
    }

    /**
     * Changes this block's risk color strictly via an officer decision.
     */
    public void setStatusByOfficer(BlockStatus targetStatus, LocalDateTime updatedAt) {
        if (targetStatus == null) {
            throw new IllegalArgumentException("Target status cannot be null.");
        }
        if (updatedAt == null) {
            throw new IllegalArgumentException("Update timestamp cannot be null.");
        }
        this.status = targetStatus;
        this.statusUpdatedAt = updatedAt;
    }

    /**
     * Records the completion cut-off time of an approved cleaning task for risk score calculation
     * without changing the block's color automatically.
     */
    public void recordCleaningCutoff(LocalDateTime cleanerDoneTime) {
        if (cleanerDoneTime == null) {
            throw new IllegalArgumentException("Cleaning completion timestamp cannot be null.");
        }
        if (this.lastCleaningDoneCutoff == null || cleanerDoneTime.isAfter(this.lastCleaningDoneCutoff)) {
            this.lastCleaningDoneCutoff = cleanerDoneTime;
        }
    }

    @Override
    public BlockStatus getStatus() {
        return status;
    }

    public LocalDateTime getLastCleaningDoneCutoff() {
        return lastCleaningDoneCutoff;
    }

    public LocalDateTime getStatusUpdatedAt() {
        return statusUpdatedAt;
    }
}

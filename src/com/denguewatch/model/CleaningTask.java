package com.denguewatch.model;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Cleaning task assigned to a cleaner for a specific block.
 * Enforces valid state transitions: ASSIGNED -> DONE -> APPROVED (or DONE -> ASSIGNED).
 */
public class CleaningTask implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String id;
    private final String blockId;
    private final String cleanerId;
    private final String assignedByOfficerId;
    private final LocalDateTime assignedAt;

    private TaskState state;
    private boolean areaCleaned;
    private boolean antiMosquitoSprayDone;
    private boolean standingWaterRemoved;
    private LocalDateTime completedAt;
    private LocalDateTime approvedAt;
    private String officerNote;

    public CleaningTask(String id,
                        String blockId,
                        String cleanerId,
                        String assignedByOfficerId,
                        LocalDateTime assignedAt) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Task ID cannot be blank.");
        }
        if (blockId == null || blockId.isBlank()) {
            throw new IllegalArgumentException("Block ID cannot be blank.");
        }
        if (cleanerId == null || cleanerId.isBlank()) {
            throw new IllegalArgumentException("Cleaner ID cannot be blank.");
        }
        if (assignedByOfficerId == null || assignedByOfficerId.isBlank()) {
            throw new IllegalArgumentException("Officer ID cannot be blank.");
        }
        if (assignedAt == null) {
            throw new IllegalArgumentException("Assigned timestamp cannot be null.");
        }
        this.id = id.trim();
        this.blockId = blockId.trim();
        this.cleanerId = cleanerId.trim();
        this.assignedByOfficerId = assignedByOfficerId.trim();
        this.assignedAt = assignedAt;
        this.state = TaskState.ASSIGNED;
        this.officerNote = "";
    }

    /**
     * Returns true while the task is still open (ASSIGNED or DONE, not yet APPROVED).
     */
    public boolean isOpen() {
        return state == TaskState.ASSIGNED || state == TaskState.DONE;
    }

    /**
     * Returns true only when all three required checklist steps are checked.
     */
    public boolean isChecklistComplete() {
        return areaCleaned && antiMosquitoSprayDone && standingWaterRemoved;
    }

    /**
     * Updates the cleaner's checklist items while the task is in ASSIGNED state.
     */
    public void updateChecklist(boolean areaCleaned,
                                boolean antiMosquitoSprayDone,
                                boolean standingWaterRemoved) {
        if (state != TaskState.ASSIGNED) {
            throw new IllegalStateException("Checklist can only be changed while task is ASSIGNED.");
        }
        this.areaCleaned = areaCleaned;
        this.antiMosquitoSprayDone = antiMosquitoSprayDone;
        this.standingWaterRemoved = standingWaterRemoved;
    }

    /**
     * Marks the task as DONE after verifying all checklist items are completed.
     */
    public void markDone(LocalDateTime doneAt) {
        if (state != TaskState.ASSIGNED) {
            throw new IllegalStateException("Only an ASSIGNED task can be marked DONE.");
        }
        if (!isChecklistComplete()) {
            throw new IllegalStateException("Complete all checklist items before marking DONE.");
        }
        if (doneAt == null) {
            throw new IllegalArgumentException("Completion timestamp cannot be null.");
        }
        this.state = TaskState.DONE;
        this.completedAt = doneAt;
    }

    /**
     * Approves a completed (DONE) task and closes it.
     */
    public void approve(LocalDateTime approvedAt, String note) {
        if (state != TaskState.DONE) {
            throw new IllegalStateException("Only a DONE task can be approved.");
        }
        if (approvedAt == null) {
            throw new IllegalArgumentException("Approval timestamp cannot be null.");
        }
        this.state = TaskState.APPROVED;
        this.approvedAt = approvedAt;
        this.officerNote = note == null ? "" : note.trim();
    }

    /**
     * Returns a DONE task back to ASSIGNED so the cleaner can redo the work.
     */
    public void sendBack(String note) {
        if (state != TaskState.DONE) {
            throw new IllegalStateException("Only a DONE task can be returned to ASSIGNED.");
        }
        this.state = TaskState.ASSIGNED;
        this.completedAt = null;
        this.areaCleaned = false;
        this.antiMosquitoSprayDone = false;
        this.standingWaterRemoved = false;
        this.officerNote = note == null ? "" : note.trim();
    }

    public String getId() {
        return id;
    }

    public String getBlockId() {
        return blockId;
    }

    public String getCleanerId() {
        return cleanerId;
    }

    public String getAssignedByOfficerId() {
        return assignedByOfficerId;
    }

    public LocalDateTime getAssignedAt() {
        return assignedAt;
    }

    public TaskState getState() {
        return state;
    }

    public boolean isAreaCleaned() {
        return areaCleaned;
    }

    public boolean isAntiMosquitoSprayDone() {
        return antiMosquitoSprayDone;
    }

    public boolean isStandingWaterRemoved() {
        return standingWaterRemoved;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public LocalDateTime getApprovedAt() {
        return approvedAt;
    }

    public String getOfficerNote() {
        return officerNote;
    }
}

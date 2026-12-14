package com.denguewatch.model;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Abstract base class for resident-submitted dengue reports.
 * Subclasses define risk points polymorphically via {@link #getRiskPoints()}.
 */
public abstract class Report implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String id;
    private final String blockId;
    private final String reporterId;
    private final String locationDetails;
    private final String description;
    private final LocalDateTime createdAt;

    private ReportState state;
    private String reviewedByOfficerId;
    private LocalDateTime reviewedAt;
    private String reviewNote;

    protected Report(String id,
                     String blockId,
                     String reporterId,
                     String locationDetails,
                     String description,
                     LocalDateTime createdAt) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Report ID cannot be blank.");
        }
        if (blockId == null || blockId.isBlank()) {
            throw new IllegalArgumentException("Block ID cannot be blank.");
        }
        if (reporterId == null || reporterId.isBlank()) {
            throw new IllegalArgumentException("Reporter ID cannot be blank.");
        }
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("Description cannot be blank.");
        }
        if (createdAt == null) {
            throw new IllegalArgumentException("Creation timestamp cannot be null.");
        }
        this.id = id.trim();
        this.blockId = blockId.trim();
        this.reporterId = reporterId.trim();
        this.locationDetails = locationDetails == null ? "" : locationDetails.trim();
        this.description = description.trim();
        this.createdAt = createdAt;
        this.state = ReportState.PENDING;
        this.reviewNote = "";
    }

    /**
     * Risk points contributed by this report type when verified.
     */
    public abstract int getRiskPoints();

    /**
     * Report category enum value implemented by subclasses.
     */
    public abstract ReportType getReportType();

    /**
     * Human-readable label for this report type.
     */
    public String getReportTypeLabel() {
        return getReportType().getDisplayName();
    }

    /**
     * Marks a pending report as verified by an officer.
     */
    public void verify(String officerId, LocalDateTime verifiedAt) {
        if (state != ReportState.PENDING) {
            throw new IllegalStateException("Only pending reports can be verified.");
        }
        if (officerId == null || officerId.isBlank()) {
            throw new IllegalArgumentException("Officer ID cannot be blank.");
        }
        if (verifiedAt == null) {
            throw new IllegalArgumentException("Verification time cannot be null.");
        }
        this.state = ReportState.VERIFIED;
        this.reviewedByOfficerId = officerId.trim();
        this.reviewedAt = verifiedAt;
        this.reviewNote = "";
    }

    /**
     * Marks a pending report as rejected by an officer.
     */
    public void reject(String officerId, LocalDateTime rejectedAt, String note) {
        if (state != ReportState.PENDING) {
            throw new IllegalStateException("Only pending reports can be rejected.");
        }
        if (officerId == null || officerId.isBlank()) {
            throw new IllegalArgumentException("Officer ID cannot be blank.");
        }
        if (rejectedAt == null) {
            throw new IllegalArgumentException("Rejection time cannot be null.");
        }
        this.state = ReportState.REJECTED;
        this.reviewedByOfficerId = officerId.trim();
        this.reviewedAt = rejectedAt;
        this.reviewNote = note == null ? "" : note.trim();
    }

    public String getId() {
        return id;
    }

    public String getBlockId() {
        return blockId;
    }

    public String getReporterId() {
        return reporterId;
    }

    public String getLocationDetails() {
        return locationDetails;
    }

    public String getDescription() {
        return description;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public ReportState getState() {
        return state;
    }

    public String getReviewedByOfficerId() {
        return reviewedByOfficerId;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    public String getReviewNote() {
        return reviewNote;
    }
}

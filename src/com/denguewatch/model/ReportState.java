package com.denguewatch.model;

/**
 * Verification lifecycle state of a submitted dengue or breeding-site report.
 */
public enum ReportState {
    PENDING("Pending"),
    VERIFIED("Verified"),
    REJECTED("Rejected");

    private final String displayName;

    ReportState(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}

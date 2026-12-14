package com.denguewatch.model;

/**
 * Identifies the category of a resident report submitted for an area.
 */
public enum ReportType {
    CASE("Dengue Case"),
    BREEDING_SITE("Breeding Site");

    private final String displayName;

    ReportType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}

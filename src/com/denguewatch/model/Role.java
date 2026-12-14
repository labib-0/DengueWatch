package com.denguewatch.model;

/**
 * User roles in the DengueWatch Dhaka application.
 */
public enum Role {
    GUEST("Guest"),
    RESIDENT("Resident"),
    OFFICER("City Officer"),
    CLEANER("Cleaner");

    private final String displayName;

    Role(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}

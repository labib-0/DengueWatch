package com.denguewatch.model;

/**
 * Cleaning crew member who completes assigned block cleaning tasks
 * and submits the sanitation checklist.
 */
public class Cleaner extends User {

    private static final long serialVersionUID = 1L;

    private final String teamCode;

    public Cleaner(String id, String name, String username, String password, String phone, String teamCode) {
        super(id, name, username, password, phone);
        this.teamCode = (teamCode == null || teamCode.isBlank()) ? "Team-1" : teamCode.trim();
    }

    public String getTeamCode() {
        return teamCode;
    }

    @Override
    public String getDashboardTitle() {
        return "Cleaner Dashboard - " + getName() + " (" + teamCode + ")";
    }

    @Override
    public Role getRole() {
        return Role.CLEANER;
    }

    @Override
    public String toString() {
        return getName() + " [" + teamCode + "]";
    }
}

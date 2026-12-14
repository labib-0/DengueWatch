package com.denguewatch.model;

/**
 * City corporation officer who verifies reports, assigns cleaners,
 * and approves or returns completed cleaning tasks.
 */
public class Officer extends User {

    private static final long serialVersionUID = 1L;

    private final String roleLabel;

    public Officer(String id, String name, String username, String password, String phone, String roleLabel) {
        super(id, name, username, password, phone);
        this.roleLabel = (roleLabel == null || roleLabel.isBlank())
                ? "City Corporation Officer"
                : roleLabel.trim();
    }

    @Override
    public String getDashboardTitle() {
        return roleLabel + " - " + getName();
    }

    @Override
    public Role getRole() {
        return Role.OFFICER;
    }
}

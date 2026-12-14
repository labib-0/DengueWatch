package com.denguewatch.model;

import java.time.LocalDateTime;

/**
 * Dhaka zone node (e.g. Mirpur, Dhanmondi) containing Block leaves.
 * Takes the most serious status of its blocks (RED, then YELLOW, then GREEN)
 * and holds an optional City Corporation custom notice for residents in this zone.
 */
public class Zone extends CompositePlace {

    private static final long serialVersionUID = 3L;

    private String officerMessage = "";
    private LocalDateTime officerMessageAt;

    public Zone(String id, String name) {
        super(id, name);
    }

    /**
     * Sets or clears the custom City Corporation announcement shown to residents in this zone.
     */
    public void setOfficerMessage(String message, LocalDateTime sentAt) {
        if (message == null || message.isBlank()) {
            this.officerMessage = "";
            this.officerMessageAt = null;
            return;
        }
        if (sentAt == null) {
            throw new IllegalArgumentException("Notice timestamp cannot be null.");
        }
        this.officerMessage = message.trim();
        this.officerMessageAt = sentAt;
    }

    public String getOfficerMessage() {
        return officerMessage == null ? "" : officerMessage;
    }

    public LocalDateTime getOfficerMessageAt() {
        return officerMessageAt;
    }

    public boolean hasOfficerMessage() {
        return officerMessage != null && !officerMessage.isBlank();
    }
}

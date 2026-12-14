package com.denguewatch.model;

/**
 * Workflow state of a block cleaning task.
 */
public enum TaskState {
    ASSIGNED("Assigned"),
    DONE("Done (Awaiting Approval)"),
    APPROVED("Approved");

    private final String displayName;

    TaskState(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}

package com.denguewatch.model;

/**
 * Risk status of a place in DengueWatch Dhaka, with plain-language labels.
 */
public enum BlockStatus {
    GREEN("No major reports", "OK"),
    YELLOW("Cleaned, stay careful", "~"),
    RED("High risk", "!");

    private final String displayName;
    private final String symbol;

    BlockStatus(String displayName, String symbol) {
        this.displayName = displayName;
        this.symbol = symbol;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getSymbol() {
        return symbol;
    }
}

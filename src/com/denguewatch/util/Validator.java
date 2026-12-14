package com.denguewatch.util;

/**
 * Input validation helper methods shared by services and Swing forms.
 */
public final class Validator {

    private Validator() {
    }

    public static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    public static String requireNonBlank(String value, String fieldName) {
        if (isBlank(value)) {
            throw new IllegalArgumentException(fieldName + " is required.");
        }
        return value.trim();
    }

    public static boolean isValidUsername(String username) {
        if (isBlank(username)) {
            return false;
        }
        return username.trim().matches("^[a-zA-Z0-9._-]{3,24}$");
    }

    public static boolean isValidPassword(String password) {
        return password != null && password.length() >= 4;
    }

    public static boolean isValidPhone(String phone) {
        if (isBlank(phone)) {
            return false;
        }
        return phone.trim().matches("^[0-9+\\-\\s]{7,15}$");
    }

    public static boolean isValidDescription(String description) {
        return !isBlank(description) && description.trim().length() >= 5;
    }
}

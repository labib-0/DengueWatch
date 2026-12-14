package com.denguewatch.model;

import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Abstract base class for all authenticated users in DengueWatch Dhaka.
 * Demonstrates abstraction, encapsulation, inheritance, and polymorphism.
 * Stores salted SHA-256 password hashes (prototype-level local security).
 */
public abstract class User implements Serializable {

    private static final long serialVersionUID = 2L;
    private static final int SALT_BYTES = 16;

    private final String id;
    private String name;
    private final String username;
    private final String passwordSalt;
    private final String passwordHash;
    private String phone;

    /**
     * Constructs a base user with validated fields and salted SHA-256 password hash.
     */
    protected User(String id, String name, String username, String password, String phone) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("User ID cannot be blank.");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Name cannot be blank.");
        }
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Username cannot be blank.");
        }
        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException("Password cannot be blank.");
        }
        this.id = id.trim();
        this.name = name.trim();
        this.username = username.trim().toLowerCase();

        byte[] salt = generateSalt();
        this.passwordSalt = Base64.getEncoder().encodeToString(salt);
        this.passwordHash = Base64.getEncoder().encodeToString(hashPassword(salt, password));
        this.phone = phone == null ? "" : phone.trim();
    }

    private static byte[] generateSalt() {
        byte[] salt = new byte[SALT_BYTES];
        new SecureRandom().nextBytes(salt);
        return salt;
    }

    private static byte[] hashPassword(byte[] salt, String rawPassword) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(salt);
            return digest.digest(rawPassword.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable.", e);
        }
    }

    /**
     * Returns the dashboard title tailored to this user's role.
     */
    public abstract String getDashboardTitle();

    /**
     * Returns the role enum value for this user.
     */
    public abstract Role getRole();

    /**
     * Verifies a candidate password against the stored salted SHA-256 hash.
     */
    public boolean checkPassword(String candidate) {
        if (candidate == null) {
            return false;
        }
        byte[] salt = Base64.getDecoder().decode(passwordSalt);
        byte[] expectedHash = Base64.getDecoder().decode(passwordHash);
        byte[] actualHash = hashPassword(salt, candidate);
        return MessageDigest.isEqual(expectedHash, actualHash);
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Name cannot be blank.");
        }
        this.name = name.trim();
    }

    public String getUsername() {
        return username;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone == null ? "" : phone.trim();
    }

    @Override
    public String toString() {
        return name + " (" + getRole().getDisplayName() + ")";
    }
}

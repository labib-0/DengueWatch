package com.denguewatch.service;

import com.denguewatch.model.Cleaner;
import com.denguewatch.model.Resident;
import com.denguewatch.model.User;
import com.denguewatch.storage.DataStore;
import com.denguewatch.util.Validator;
import java.util.ArrayList;

/**
 * Handles user login, resident registration, and user lookup.
 */
public class AuthService {

    private final DataStore store;

    public AuthService(DataStore store) {
        this.store = store;
    }

    /**
     * Authenticates a user by username and password.
     */
    public User login(String username, String password) {
        String cleanUsername = Validator.requireNonBlank(username, "Username").toLowerCase();
        if (Validator.isBlank(password)) {
            throw new IllegalArgumentException("Password is required.");
        }

        for (User user : store.getUsers()) {
            if (user.getUsername().equalsIgnoreCase(cleanUsername) && user.checkPassword(password)) {
                return user;
            }
        }
        throw new IllegalArgumentException("Invalid username or password.");
    }

    /**
     * Registers a new Resident account and persists the DataStore.
     */
    public Resident registerResident(String name,
                                     String username,
                                     String password,
                                     String phone,
                                     String address) {
        String cleanName = Validator.requireNonBlank(name, "Full name");
        String cleanUsername = Validator.requireNonBlank(username, "Username").toLowerCase();
        if (!Validator.isValidUsername(cleanUsername)) {
            throw new IllegalArgumentException(
                    "Username must be 3-24 characters (letters, digits, ., _, -).");
        }
        if (!Validator.isValidPassword(password)) {
            throw new IllegalArgumentException("Password must be at least 4 characters.");
        }
        if (!Validator.isValidPhone(phone)) {
            throw new IllegalArgumentException("Enter a valid phone number (7-15 digits).");
        }
        String cleanAddress = Validator.requireNonBlank(address, "Address");

        for (User existing : store.getUsers()) {
            if (existing.getUsername().equalsIgnoreCase(cleanUsername)) {
                throw new IllegalArgumentException("Username '" + cleanUsername + "' is already taken.");
            }
        }

        Resident resident = new Resident(
                store.nextUserId(),
                cleanName,
                cleanUsername,
                password,
                phone.trim(),
                cleanAddress);
        store.getUsers().add(resident);
        store.save();
        return resident;
    }

    /**
     * Sets or clears the resident's "My Area" block and saves.
     */
    public void setResidentMyArea(Resident resident, String blockId) {
        if (resident == null) {
            throw new IllegalArgumentException("Resident is required.");
        }
        if (blockId != null && !blockId.isBlank()) {
            boolean found = false;
            for (var block : store.getBlocks()) {
                if (block.getId().equals(blockId)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                throw new IllegalArgumentException("Unknown block ID: " + blockId);
            }
        }
        resident.setMyAreaBlockId(blockId);
        store.save();
    }

    public ArrayList<Cleaner> getAllCleaners() {
        ArrayList<Cleaner> cleaners = new ArrayList<>();
        for (User user : store.getUsers()) {
            if (user instanceof Cleaner cleaner) {
                cleaners.add(cleaner);
            }
        }
        return cleaners;
    }

    public User findUserById(String userId) {
        if (userId == null) {
            return null;
        }
        for (User user : store.getUsers()) {
            if (user.getId().equals(userId)) {
                return user;
            }
        }
        return null;
    }
}

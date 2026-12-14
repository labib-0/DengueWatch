package com.denguewatch.model;

import java.io.Serializable;
import java.util.ArrayList;

/**
 * Abstract base class representing any geographic place in the hierarchy:
 * Country -> City -> Zone -> Block.
 */
public abstract class Place implements Serializable {

    private static final long serialVersionUID = 2L;

    private final String id;
    private final String name;

    protected Place(String id, String name) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Place ID cannot be blank.");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Place name cannot be blank.");
        }
        this.id = id.trim();
        this.name = name.trim();
    }

    /**
     * Returns the current risk status of this place.
     */
    public abstract BlockStatus getStatus();

    /**
     * Collects all leaf Block objects under this place into an ArrayList.
     */
    public ArrayList<Block> collectBlocks() {
        ArrayList<Block> result = new ArrayList<>();
        collectBlocksInto(result);
        return result;
    }

    protected abstract void collectBlocksInto(ArrayList<Block> result);

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    @Override
    public String toString() {
        return name;
    }
}

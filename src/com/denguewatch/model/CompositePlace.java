package com.denguewatch.model;

import java.util.ArrayList;

/**
 * Abstract composite place node (Country, City, Zone) that holds child places
 * and calculates its risk status polymorphically from its children.
 */
public abstract class CompositePlace extends Place {

    private static final long serialVersionUID = 1L;

    private final ArrayList<Place> children = new ArrayList<>();

    protected CompositePlace(String id, String name) {
        super(id, name);
    }

    /**
     * Adds a child place under this composite place.
     */
    public void addChild(Place child) {
        if (child == null || child == this) {
            throw new IllegalArgumentException("Invalid child place.");
        }
        children.add(child);
    }

    public ArrayList<Place> getChildren() {
        return children;
    }

    /**
     * Aggregates the most serious status among all child places (RED > YELLOW > GREEN).
     */
    @Override
    public BlockStatus getStatus() {
        boolean hasYellow = false;
        for (Place child : children) {
            BlockStatus childStatus = child.getStatus();
            if (childStatus == BlockStatus.RED) {
                return BlockStatus.RED;
            }
            if (childStatus == BlockStatus.YELLOW) {
                hasYellow = true;
            }
        }
        return hasYellow ? BlockStatus.YELLOW : BlockStatus.GREEN;
    }

    @Override
    protected void collectBlocksInto(ArrayList<Block> result) {
        for (Place child : children) {
            child.collectBlocksInto(result);
        }
    }
}

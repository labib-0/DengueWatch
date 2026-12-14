package com.denguewatch.model;

/**
 * Top-level country node in the place hierarchy (e.g. Bangladesh).
 */
public class Country extends CompositePlace {

    private static final long serialVersionUID = 2L;

    public Country(String id, String name) {
        super(id, name);
    }
}

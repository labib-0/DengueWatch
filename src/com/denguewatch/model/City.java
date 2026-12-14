package com.denguewatch.model;

/**
 * City node in the place hierarchy (e.g. Dhaka), containing Zone children.
 */
public class City extends CompositePlace {

    private static final long serialVersionUID = 2L;

    public City(String id, String name) {
        super(id, name);
    }
}

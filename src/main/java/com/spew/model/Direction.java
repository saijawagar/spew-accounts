package com.spew.model;

public enum Direction {
    IN("Money In"),
    OUT("Money Out");

    private final String label;

    Direction(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    @Override
    public String toString() {
        return label;
    }
}

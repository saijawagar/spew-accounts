package com.spew.model;

public enum Workspace {
    OFFICE("Office"),
    FAMILY("Family");

    private final String label;

    Workspace(String label) {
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

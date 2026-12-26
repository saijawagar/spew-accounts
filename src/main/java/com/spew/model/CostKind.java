package com.spew.model;

public enum CostKind {
    RAW_MATERIAL("Raw material"),
    LABOUR("Labour"),
    MACHINE_RENT("Machine rent"),
    TRANSPORTATION("Transportation"),
    MISCELLANEOUS("Miscellaneous");

    private final String label;

    CostKind(String label) {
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

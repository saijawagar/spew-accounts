package com.spew.model;

public enum JobStatus {
    QUOTED("Quoted"),
    IN_PROGRESS("In Progress"),
    COMPLETED("Completed");

    private final String label;

    JobStatus(String label) {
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

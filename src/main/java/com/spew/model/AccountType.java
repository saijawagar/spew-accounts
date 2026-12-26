package com.spew.model;

public enum AccountType {
    CASH("Cash in hand"),
    BANK("Bank savings");

    private final String label;

    AccountType(String label) {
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

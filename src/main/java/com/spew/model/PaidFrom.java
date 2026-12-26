package com.spew.model;

public enum PaidFrom {
    CASH_IN_HAND("Cash in hand"),
    BANK_SAVINGS("Bank savings"),
    JOB_ADVANCE("Job advance / customer payment"),
    OWN_POCKET("Other (own pocket)");

    private final String label;

    PaidFrom(String label) {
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

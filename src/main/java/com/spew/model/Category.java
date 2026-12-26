package com.spew.model;

public class Category {
    private long id;
    private String name;
    private Workspace workspace;
    private CostKind costKind; // nullable; set when this category maps to one of the 5 job cost kinds
    private boolean generalExpense; // true for Office General Expenses (rent, electricity, regular fuel, etc.)

    public Category() {
    }

    public Category(long id, String name, Workspace workspace, CostKind costKind, boolean generalExpense) {
        this.id = id;
        this.name = name;
        this.workspace = workspace;
        this.costKind = costKind;
        this.generalExpense = generalExpense;
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Workspace getWorkspace() { return workspace; }
    public void setWorkspace(Workspace workspace) { this.workspace = workspace; }
    public CostKind getCostKind() { return costKind; }
    public void setCostKind(CostKind costKind) { this.costKind = costKind; }
    public boolean isGeneralExpense() { return generalExpense; }
    public void setGeneralExpense(boolean generalExpense) { this.generalExpense = generalExpense; }

    @Override
    public String toString() {
        return name;
    }
}

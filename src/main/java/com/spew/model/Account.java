package com.spew.model;

public class Account {
    private long id;
    private Workspace workspace;
    private AccountType type;
    private String name;
    private long openingBalancePaise;

    public Account() {
    }

    public Account(long id, Workspace workspace, AccountType type, String name, long openingBalancePaise) {
        this.id = id;
        this.workspace = workspace;
        this.type = type;
        this.name = name;
        this.openingBalancePaise = openingBalancePaise;
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public Workspace getWorkspace() { return workspace; }
    public void setWorkspace(Workspace workspace) { this.workspace = workspace; }
    public AccountType getType() { return type; }
    public void setType(AccountType type) { this.type = type; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public long getOpeningBalancePaise() { return openingBalancePaise; }
    public void setOpeningBalancePaise(long openingBalancePaise) { this.openingBalancePaise = openingBalancePaise; }

    @Override
    public String toString() {
        return name;
    }
}

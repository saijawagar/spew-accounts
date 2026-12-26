package com.spew.model;

public class Party {
    private long id;
    private String name;
    private String type; // Customer, Supplier, Worker, Personal
    private String phone;

    public Party() {
    }

    public Party(long id, String name, String type, String phone) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.phone = phone;
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    @Override
    public String toString() {
        return name;
    }
}

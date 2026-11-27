package com.cooldrinks.erp.model;

public class Godown {
    private int id;
    private String name;
    private String location;
    private boolean active = true;

    public Godown() {}
    public Godown(int id, String name, String location, boolean active) {
        this.id = id;
        this.name = name;
        this.location = location;
        this.active = active;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    @Override
    public String toString() { return name; }
}

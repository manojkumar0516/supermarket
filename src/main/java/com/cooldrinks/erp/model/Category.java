package com.cooldrinks.erp.model;

public class Category {
    private int id;
    private String name;
    private boolean active = true;

    public Category() {}
    public Category(int id, String name, boolean active) {
        this.id = id;
        this.name = name;
        this.active = active;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    /** Loyalty points for every Rs.100 spent on this category; null = general rate from Settings. */
    private Double pointsPer100;
    public Double getPointsPer100() { return pointsPer100; }
    public void setPointsPer100(Double pointsPer100) { this.pointsPer100 = pointsPer100; }

    @Override
    public String toString() { return name; }
}

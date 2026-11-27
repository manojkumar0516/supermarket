package com.cooldrinks.erp.model;

public class Route {
    private int id;
    private String name;
    private String area;
    private Integer salesmanId;
    private String salesmanName;
    private Integer vehicleId;
    private String vehicleNo;
    private boolean active = true;

    public Route() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getArea() { return area; }
    public void setArea(String area) { this.area = area; }

    public Integer getSalesmanId() { return salesmanId; }
    public void setSalesmanId(Integer salesmanId) { this.salesmanId = salesmanId; }

    public String getSalesmanName() { return salesmanName; }
    public void setSalesmanName(String salesmanName) { this.salesmanName = salesmanName; }

    public Integer getVehicleId() { return vehicleId; }
    public void setVehicleId(Integer vehicleId) { this.vehicleId = vehicleId; }

    public String getVehicleNo() { return vehicleNo; }
    public void setVehicleNo(String vehicleNo) { this.vehicleNo = vehicleNo; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    @Override
    public String toString() {
        return name;
    }
}

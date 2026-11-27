package com.cooldrinks.erp.model;

import java.util.ArrayList;
import java.util.List;

public class VanLoad {
    private int id;
    private String loadNo;
    private String loadDate;
    private Integer vehicleId;
    private String vehicleNo;
    private Integer routeId;
    private String routeName;
    private Integer salesmanId;
    private String salesmanName;
    private String status = "ON_ROUTE"; // ON_ROUTE or SETTLED
    private int totalLoadedQty;
    private int totalSoldQty;
    private int totalReturnedQty;
    private int totalDamagedQty;
    private double cashCollected;
    private String remarks;
    private String createdBy;
    private String createdAt;
    private String settledAt;

    private List<VanLoadItem> items = new ArrayList<>();

    public VanLoad() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getLoadNo() { return loadNo; }
    public void setLoadNo(String loadNo) { this.loadNo = loadNo; }

    public String getLoadDate() { return loadDate; }
    public void setLoadDate(String loadDate) { this.loadDate = loadDate; }

    public Integer getVehicleId() { return vehicleId; }
    public void setVehicleId(Integer vehicleId) { this.vehicleId = vehicleId; }

    public String getVehicleNo() { return vehicleNo; }
    public void setVehicleNo(String vehicleNo) { this.vehicleNo = vehicleNo; }

    public Integer getRouteId() { return routeId; }
    public void setRouteId(Integer routeId) { this.routeId = routeId; }

    public String getRouteName() { return routeName; }
    public void setRouteName(String routeName) { this.routeName = routeName; }

    public Integer getSalesmanId() { return salesmanId; }
    public void setSalesmanId(Integer salesmanId) { this.salesmanId = salesmanId; }

    public String getSalesmanName() { return salesmanName; }
    public void setSalesmanName(String salesmanName) { this.salesmanName = salesmanName; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public int getTotalLoadedQty() { return totalLoadedQty; }
    public void setTotalLoadedQty(int totalLoadedQty) { this.totalLoadedQty = totalLoadedQty; }

    public int getTotalSoldQty() { return totalSoldQty; }
    public void setTotalSoldQty(int totalSoldQty) { this.totalSoldQty = totalSoldQty; }

    public int getTotalReturnedQty() { return totalReturnedQty; }
    public void setTotalReturnedQty(int totalReturnedQty) { this.totalReturnedQty = totalReturnedQty; }

    public int getTotalDamagedQty() { return totalDamagedQty; }
    public void setTotalDamagedQty(int totalDamagedQty) { this.totalDamagedQty = totalDamagedQty; }

    public double getCashCollected() { return cashCollected; }
    public void setCashCollected(double cashCollected) { this.cashCollected = cashCollected; }

    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }

    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public String getSettledAt() { return settledAt; }
    public void setSettledAt(String settledAt) { this.settledAt = settledAt; }

    public List<VanLoadItem> getItems() { return items; }
    public void setItems(List<VanLoadItem> items) { this.items = items; }
}

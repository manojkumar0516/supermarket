package com.cooldrinks.erp.model;

public class StockAdjustment {
    private int id;
    private String adjustmentNo;
    private String adjustmentDate;
    private int productId;
    private String productName;
    private int qty;
    private String type; // ADD or REDUCE
    private String reason; // Damage, Expiry, Breakage, Free Sample, Shortage, Excess, Correction
    private String remarks;
    private String userName;
    private String createdAt;

    public StockAdjustment() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getAdjustmentNo() { return adjustmentNo; }
    public void setAdjustmentNo(String adjustmentNo) { this.adjustmentNo = adjustmentNo; }

    public String getAdjustmentDate() { return adjustmentDate; }
    public void setAdjustmentDate(String adjustmentDate) { this.adjustmentDate = adjustmentDate; }

    public int getProductId() { return productId; }
    public void setProductId(int productId) { this.productId = productId; }

    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }

    public int getQty() { return qty; }
    public void setQty(int qty) { this.qty = qty; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }

    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
}

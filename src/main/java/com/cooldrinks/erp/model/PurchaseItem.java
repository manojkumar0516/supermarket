package com.cooldrinks.erp.model;

public class PurchaseItem {
    private int id;
    private int purchaseId;
    private int productId;
    private String productName;
    private String productCode;
    private String hsn;
    private String batchNo;
    private String expiryDate;
    private int qty;
    private String unit;
    private double purchaseRate;
    private double landedCost;
    private double mrp;
    private double discount;
    private double taxableAmount;
    private double gstPercent;
    private double total;
    private String categoryName;
    private int packSize = 1;

    public PurchaseItem() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getPurchaseId() { return purchaseId; }
    public void setPurchaseId(int purchaseId) { this.purchaseId = purchaseId; }

    public int getProductId() { return productId; }
    public void setProductId(int productId) { this.productId = productId; }

    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }

    public String getProductCode() { return productCode; }
    public void setProductCode(String productCode) { this.productCode = productCode; }

    public String getHsn() { return hsn; }
    public void setHsn(String hsn) { this.hsn = hsn; }

    public String getBatchNo() { return batchNo; }
    public void setBatchNo(String batchNo) { this.batchNo = batchNo; }

    public String getExpiryDate() { return expiryDate; }
    public void setExpiryDate(String expiryDate) { this.expiryDate = expiryDate; }

    public int getQty() { return qty; }
    public void setQty(int qty) { this.qty = qty; }

    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }

    public double getPurchaseRate() { return purchaseRate; }
    public void setPurchaseRate(double purchaseRate) { this.purchaseRate = purchaseRate; }

    public double getLandedCost() { return landedCost; }
    public void setLandedCost(double landedCost) { this.landedCost = landedCost; }

    public double getMrp() { return mrp; }
    public void setMrp(double mrp) { this.mrp = mrp; }

    public double getBasicAmount() { return Math.round((qty * purchaseRate) * 100.0) / 100.0; }

    public double getDiscount() { return discount; }
    public void setDiscount(double discount) { this.discount = discount; }

    public double getTaxableAmount() { return taxableAmount; }
    public void setTaxableAmount(double taxableAmount) { this.taxableAmount = taxableAmount; }

    public double getGstPercent() { return gstPercent; }
    public void setGstPercent(double gstPercent) { this.gstPercent = gstPercent; }

    public double getTotal() { return total; }
    public void setTotal(double total) { this.total = total; }

    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }

    public int getPackSize() { return packSize > 0 ? packSize : 1; }
    public void setPackSize(int packSize) { this.packSize = packSize > 0 ? packSize : 1; }
}

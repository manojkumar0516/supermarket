package com.cooldrinks.erp.model;

public class DeliveryItem {
    private int id;
    private int challanId;
    private int productId;
    private String productName;
    private int qty;
    private String unit;

    public DeliveryItem() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getChallanId() { return challanId; }
    public void setChallanId(int challanId) { this.challanId = challanId; }

    public int getProductId() { return productId; }
    public void setProductId(int productId) { this.productId = productId; }

    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }

    public int getQty() { return qty; }
    public void setQty(int qty) { this.qty = qty; }

    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
}

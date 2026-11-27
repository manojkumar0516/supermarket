package com.cooldrinks.erp.model;

import java.util.ArrayList;
import java.util.List;

public class DeliveryChallan {
    private int id;
    private String challanNo;
    private String date;
    private int customerId;
    private String customerName;
    private Integer salesmanId;
    private String salesmanName;
    private Integer vehicleId;
    private String vehicleNo;
    private String status; // PENDING, DISPATCHED, DELIVERED, CONVERTED
    private String convertedInvoiceNo;
    private String createdBy;
    private String createdAt;

    private List<DeliveryItem> items = new ArrayList<>();

    public DeliveryChallan() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getChallanNo() { return challanNo; }
    public void setChallanNo(String challanNo) { this.challanNo = challanNo; }

    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }

    public int getCustomerId() { return customerId; }
    public void setCustomerId(int customerId) { this.customerId = customerId; }

    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }

    public Integer getSalesmanId() { return salesmanId; }
    public void setSalesmanId(Integer salesmanId) { this.salesmanId = salesmanId; }

    public String getSalesmanName() { return salesmanName; }
    public void setSalesmanName(String salesmanName) { this.salesmanName = salesmanName; }

    public Integer getVehicleId() { return vehicleId; }
    public void setVehicleId(Integer vehicleId) { this.vehicleId = vehicleId; }

    public String getVehicleNo() { return vehicleNo; }
    public void setVehicleNo(String vehicleNo) { this.vehicleNo = vehicleNo; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getConvertedInvoiceNo() { return convertedInvoiceNo; }
    public void setConvertedInvoiceNo(String convertedInvoiceNo) { this.convertedInvoiceNo = convertedInvoiceNo; }

    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public List<DeliveryItem> getItems() { return items; }
    public void setItems(List<DeliveryItem> items) { this.items = items; }
}

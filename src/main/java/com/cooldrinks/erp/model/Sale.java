package com.cooldrinks.erp.model;

import java.util.ArrayList;
import java.util.List;

public class Sale {
    private int id;
    private String invoiceNo;
    private String invoiceDate;
    private int customerId;
    private String customerName;
    private String customerGstin;
    private Integer salesmanId;
    private String salesmanName;
    private Integer routeId;
    private String routeName;
    private Integer vehicleId;
    private String paymentType; // CASH, UPI, CARD, BANK, CREDIT, MIXED
    private String referenceNo;
    private double subtotal;
    private double discount;
    private double cgst;
    private double sgst;
    private double igst;
    private double roundOff;
    private double grandTotal;
    private double paidAmount;
    private double balanceAmount;
    private String status; // PAID, CREDIT, PARTIAL, CANCELLED
    private int bottlesIssued;
    private int bottlesReturned;
    private int cratesIssued;
    private int cratesReturned;
    private String createdBy;
    private String createdAt;

    private List<SaleItem> items = new ArrayList<>();

    public Sale() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getInvoiceNo() { return invoiceNo; }
    public void setInvoiceNo(String invoiceNo) { this.invoiceNo = invoiceNo; }

    public String getInvoiceDate() { return invoiceDate; }
    public void setInvoiceDate(String invoiceDate) { this.invoiceDate = invoiceDate; }

    public int getCustomerId() { return customerId; }
    public void setCustomerId(int customerId) { this.customerId = customerId; }

    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }

    public String getCustomerGstin() { return customerGstin; }
    public void setCustomerGstin(String customerGstin) { this.customerGstin = customerGstin; }

    public Integer getSalesmanId() { return salesmanId; }
    public void setSalesmanId(Integer salesmanId) { this.salesmanId = salesmanId; }

    public String getSalesmanName() { return salesmanName; }
    public void setSalesmanName(String salesmanName) { this.salesmanName = salesmanName; }

    public Integer getRouteId() { return routeId; }
    public void setRouteId(Integer routeId) { this.routeId = routeId; }

    public String getRouteName() { return routeName; }
    public void setRouteName(String routeName) { this.routeName = routeName; }

    public Integer getVehicleId() { return vehicleId; }
    public void setVehicleId(Integer vehicleId) { this.vehicleId = vehicleId; }

    public String getPaymentType() { return paymentType; }
    public void setPaymentType(String paymentType) { this.paymentType = paymentType; }

    public String getReferenceNo() { return referenceNo; }
    public void setReferenceNo(String referenceNo) { this.referenceNo = referenceNo; }

    public double getSubtotal() { return subtotal; }
    public void setSubtotal(double subtotal) { this.subtotal = subtotal; }

    public double getDiscount() { return discount; }
    public void setDiscount(double discount) { this.discount = discount; }

    public double getCgst() { return cgst; }
    public void setCgst(double cgst) { this.cgst = cgst; }

    public double getSgst() { return sgst; }
    public void setSgst(double sgst) { this.sgst = sgst; }

    public double getIgst() { return igst; }
    public void setIgst(double igst) { this.igst = igst; }

    public double getRoundOff() { return roundOff; }
    public void setRoundOff(double roundOff) { this.roundOff = roundOff; }

    public double getGrandTotal() { return grandTotal; }
    public void setGrandTotal(double grandTotal) { this.grandTotal = grandTotal; }

    public double getPaidAmount() { return paidAmount; }
    public void setPaidAmount(double paidAmount) { this.paidAmount = paidAmount; }

    public double getBalanceAmount() { return balanceAmount; }
    public void setBalanceAmount(double balanceAmount) { this.balanceAmount = balanceAmount; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public int getBottlesIssued() { return bottlesIssued; }
    public void setBottlesIssued(int bottlesIssued) { this.bottlesIssued = bottlesIssued; }

    public int getBottlesReturned() { return bottlesReturned; }
    public void setBottlesReturned(int bottlesReturned) { this.bottlesReturned = bottlesReturned; }

    public int getCratesIssued() { return cratesIssued; }
    public void setCratesIssued(int cratesIssued) { this.cratesIssued = cratesIssued; }

    public int getCratesReturned() { return cratesReturned; }
    public void setCratesReturned(int cratesReturned) { this.cratesReturned = cratesReturned; }

    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public List<SaleItem> getItems() { return items; }
    public void setItems(List<SaleItem> items) { this.items = items; }

    // ---- Loyalty points ----
    private int pointsRedeemed;
    private double pointsValue;
    private int pointsEarned;
    private int pointsBalance;
    public int getPointsRedeemed() { return pointsRedeemed; }
    public void setPointsRedeemed(int pointsRedeemed) { this.pointsRedeemed = pointsRedeemed; }
    public double getPointsValue() { return pointsValue; }
    public void setPointsValue(double pointsValue) { this.pointsValue = pointsValue; }
    public int getPointsEarned() { return pointsEarned; }
    public void setPointsEarned(int pointsEarned) { this.pointsEarned = pointsEarned; }
    public int getPointsBalance() { return pointsBalance; }
    public void setPointsBalance(int pointsBalance) { this.pointsBalance = pointsBalance; }

    /** RETAIL (normal) or WHOLESALE (B2B price) bill. */
    private String priceType = "RETAIL";
    public String getPriceType() { return priceType == null ? "RETAIL" : priceType; }
    public void setPriceType(String priceType) { this.priceType = priceType; }
    public boolean isWholesale() { return "WHOLESALE".equalsIgnoreCase(priceType); }

    /** Money the customer handed over (can be more than the bill; the rest was given back as change). */
    private double cashReceived;
    public double getCashReceived() { return cashReceived; }
    public void setCashReceived(double cashReceived) { this.cashReceived = cashReceived; }
}

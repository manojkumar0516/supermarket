package com.cooldrinks.erp.model;

public class Supplier {
    private int id;
    private String code;
    private String name;
    private String mobile;
    private String address;
    private String gstin;
    private String pan;
    private double openingBalance;
    private int creditDays;
    private String paymentTerms;
    private String bankDetails;
    private boolean active = true;

    private double totalPurchase;
    private double totalPayments;
    private double outstanding;

    public Supplier() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getMobile() { return mobile; }
    public void setMobile(String mobile) { this.mobile = mobile; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public String getGstin() { return gstin; }
    public void setGstin(String gstin) { this.gstin = gstin; }

    public String getPan() { return pan; }
    public void setPan(String pan) { this.pan = pan; }

    public double getOpeningBalance() { return openingBalance; }
    public void setOpeningBalance(double openingBalance) { this.openingBalance = openingBalance; }

    public int getCreditDays() { return creditDays; }
    public void setCreditDays(int creditDays) { this.creditDays = creditDays; }

    public String getPaymentTerms() { return paymentTerms; }
    public void setPaymentTerms(String paymentTerms) { this.paymentTerms = paymentTerms; }

    public String getBankDetails() { return bankDetails; }
    public void setBankDetails(String bankDetails) { this.bankDetails = bankDetails; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public double getTotalPurchase() { return totalPurchase; }
    public void setTotalPurchase(double totalPurchase) { this.totalPurchase = totalPurchase; }

    public double getTotalPayments() { return totalPayments; }
    public void setTotalPayments(double totalPayments) { this.totalPayments = totalPayments; }

    public double getOutstanding() { return outstanding; }
    public void setOutstanding(double outstanding) { this.outstanding = outstanding; }

    @Override
    public String toString() {
        return name;
    }
}

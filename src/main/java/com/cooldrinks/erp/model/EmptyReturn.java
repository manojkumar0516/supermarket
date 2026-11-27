package com.cooldrinks.erp.model;

public class EmptyReturn {
    private int id;
    private String returnNo;
    private String date;
    private int customerId;
    private String customerName;
    private String itemType; // BOTTLE or CRATE
    private int issuedQty;
    private int returnedQty;
    private int balance;
    private String remarks;
    private String createdBy;
    private String createdAt;

    public EmptyReturn() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getReturnNo() { return returnNo; }
    public void setReturnNo(String returnNo) { this.returnNo = returnNo; }

    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }

    public int getCustomerId() { return customerId; }
    public void setCustomerId(int customerId) { this.customerId = customerId; }

    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }

    public String getItemType() { return itemType; }
    public void setItemType(String itemType) { this.itemType = itemType; }

    public int getIssuedQty() { return issuedQty; }
    public void setIssuedQty(int issuedQty) { this.issuedQty = issuedQty; }

    public int getReturnedQty() { return returnedQty; }
    public void setReturnedQty(int returnedQty) { this.returnedQty = returnedQty; }

    public int getBalance() { return balance; }
    public void setBalance(int balance) { this.balance = balance; }

    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }

    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
}

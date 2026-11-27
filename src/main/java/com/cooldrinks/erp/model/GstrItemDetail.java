package com.cooldrinks.erp.model;

public class GstrItemDetail {
    private String date;
    private String billNo;
    private String gstin;
    private String hsn;
    private String itemDescription;
    private int qty;
    private double taxPercent;
    private double taxable;
    private double cgst;
    private double sgst;
    private double total;

    public GstrItemDetail() {}

    public GstrItemDetail(String date, String billNo, String gstin, String hsn, String itemDescription,
                          int qty, double taxPercent, double taxable, double cgst, double sgst, double total) {
        this.date = date;
        this.billNo = billNo;
        this.gstin = gstin;
        this.hsn = hsn;
        this.itemDescription = itemDescription;
        this.qty = qty;
        this.taxPercent = taxPercent;
        this.taxable = taxable;
        this.cgst = cgst;
        this.sgst = sgst;
        this.total = total;
    }

    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }

    public String getBillNo() { return billNo; }
    public void setBillNo(String billNo) { this.billNo = billNo; }

    public String getGstin() { return gstin; }
    public void setGstin(String gstin) { this.gstin = gstin; }

    public String getHsn() { return hsn; }
    public void setHsn(String hsn) { this.hsn = hsn; }

    public String getItemDescription() { return itemDescription; }
    public void setItemDescription(String itemDescription) { this.itemDescription = itemDescription; }

    public int getQty() { return qty; }
    public void setQty(int qty) { this.qty = qty; }

    public double getTaxPercent() { return taxPercent; }
    public void setTaxPercent(double taxPercent) { this.taxPercent = taxPercent; }

    public double getTaxable() { return taxable; }
    public void setTaxable(double taxable) { this.taxable = taxable; }

    public double getCgst() { return cgst; }
    public void setCgst(double cgst) { this.cgst = cgst; }

    public double getSgst() { return sgst; }
    public void setSgst(double sgst) { this.sgst = sgst; }

    public double getTotal() { return total; }
    public void setTotal(double total) { this.total = total; }
}

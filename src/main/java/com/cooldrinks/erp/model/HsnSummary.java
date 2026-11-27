package com.cooldrinks.erp.model;

public class HsnSummary {
    private String hsnCode;
    private String description;
    private int totalQty;
    private double taxableValue;
    private double cgst;
    private double sgst;
    private double igst;
    private double totalTax;

    public HsnSummary() {}

    public String getHsnCode() { return hsnCode; }
    public void setHsnCode(String hsnCode) { this.hsnCode = hsnCode; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public int getTotalQty() { return totalQty; }
    public void setTotalQty(int totalQty) { this.totalQty = totalQty; }

    public double getTaxableValue() { return taxableValue; }
    public void setTaxableValue(double taxableValue) { this.taxableValue = taxableValue; }

    public double getCgst() { return cgst; }
    public void setCgst(double cgst) { this.cgst = cgst; }

    public double getSgst() { return sgst; }
    public void setSgst(double sgst) { this.sgst = sgst; }

    public double getIgst() { return igst; }
    public void setIgst(double igst) { this.igst = igst; }

    public double getTotalTax() { return totalTax; }
    public void setTotalTax(double totalTax) { this.totalTax = totalTax; }
}

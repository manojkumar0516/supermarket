package com.cooldrinks.erp.model;

public class Gstr3bSummary {
    private String category;
    private double taxableValue;
    private double cgst;
    private double sgst;
    private double igst;
    private double totalTax;

    public Gstr3bSummary() {}

    public Gstr3bSummary(String category, double taxableValue, double cgst, double sgst, double igst, double totalTax) {
        this.category = category;
        this.taxableValue = taxableValue;
        this.cgst = cgst;
        this.sgst = sgst;
        this.igst = igst;
        this.totalTax = totalTax;
    }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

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

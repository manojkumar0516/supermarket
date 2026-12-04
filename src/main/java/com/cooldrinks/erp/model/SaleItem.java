package com.cooldrinks.erp.model;

public class SaleItem {
    private int id;
    private int saleId;
    private int productId;
    private String productName;
    private String productCode;
    private String hsn;
    private String batchNo;
    private int qty;
    private String unit;
    private double rate;
    private double discount;
    private double taxableAmount;
    private double gstPercent;
    private double cgst;
    private double sgst;
    private double igst;
    private double total;

    public SaleItem() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getSaleId() { return saleId; }
    public void setSaleId(int saleId) { this.saleId = saleId; }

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

    public int getQty() { return qty; }
    public void setQty(int qty) { this.qty = qty; }

    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }

    public double getRate() { return rate; }
    public void setRate(double rate) { this.rate = rate; }

    public double getDiscount() { return discount; }
    public void setDiscount(double discount) { this.discount = discount; }

    public double getTaxableAmount() { return taxableAmount; }
    public void setTaxableAmount(double taxableAmount) { this.taxableAmount = taxableAmount; }

    public double getGstPercent() { return gstPercent; }
    public void setGstPercent(double gstPercent) { this.gstPercent = gstPercent; }

    public double getCgst() { return cgst; }
    public void setCgst(double cgst) { this.cgst = cgst; }

    public double getSgst() { return sgst; }
    public void setSgst(double sgst) { this.sgst = sgst; }

    public double getIgst() { return igst; }
    public void setIgst(double igst) { this.igst = igst; }

    public double getTotal() { return total; }
    public void setTotal(double total) { this.total = total; }

    private String productNameTamil;
    public String getProductNameTamil() { return productNameTamil; }
    public void setProductNameTamil(String productNameTamil) { this.productNameTamil = productNameTamil; }

    /** MRP for one unit of this line (a box = MRP x pack size). 0 = not known. */
    private double mrp;
    public double getMrp() { return mrp; }
    public void setMrp(double mrp) { this.mrp = mrp; }
}

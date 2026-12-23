package com.cooldrinks.erp.model;

public class CompanySettings {
    private int id;
    private String companyName;
    private String address;
    private String city;
    private String district;
    private String state;
    private String pinCode;
    private String phone;
    private String email;
    private String gstin;
    private String pan;
    private String fssai;
    private String bankName;
    private String accountNumber;
    private String ifsc;
    private String upiId;
    private String invoicePrefix;
    private int startingInvoiceNo;
    private String financialYear;
    private String defaultGstType;
    private String defaultPaymentMode;
    private String logoPath;

    public CompanySettings() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getCompanyName() { return companyName; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }

    public String getDistrict() { return district; }
    public void setDistrict(String district) { this.district = district; }

    public String getState() { return state; }
    public void setState(String state) { this.state = state; }

    public String getPinCode() { return pinCode; }
    public void setPinCode(String pinCode) { this.pinCode = pinCode; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getGstin() { return gstin; }
    public void setGstin(String gstin) { this.gstin = gstin; }

    public String getPan() { return pan; }
    public void setPan(String pan) { this.pan = pan; }

    public String getFssai() { return fssai; }
    public void setFssai(String fssai) { this.fssai = fssai; }

    public String getBankName() { return bankName; }
    public void setBankName(String bankName) { this.bankName = bankName; }

    public String getAccountNumber() { return accountNumber; }
    public void setAccountNumber(String accountNumber) { this.accountNumber = accountNumber; }

    public String getIfsc() { return ifsc; }
    public void setIfsc(String ifsc) { this.ifsc = ifsc; }

    public String getUpiId() { return upiId; }
    public void setUpiId(String upiId) { this.upiId = upiId; }

    public String getInvoicePrefix() { return invoicePrefix; }
    public void setInvoicePrefix(String invoicePrefix) { this.invoicePrefix = invoicePrefix; }

    public int getStartingInvoiceNo() { return startingInvoiceNo; }
    public void setStartingInvoiceNo(int startingInvoiceNo) { this.startingInvoiceNo = startingInvoiceNo; }

    public String getFinancialYear() { return financialYear; }
    public void setFinancialYear(String financialYear) { this.financialYear = financialYear; }

    public String getDefaultGstType() { return defaultGstType; }
    public void setDefaultGstType(String defaultGstType) { this.defaultGstType = defaultGstType; }

    public String getDefaultPaymentMode() { return defaultPaymentMode; }
    public void setDefaultPaymentMode(String defaultPaymentMode) { this.defaultPaymentMode = defaultPaymentMode; }

    public String getLogoPath() { return logoPath; }
    public void setLogoPath(String logoPath) { this.logoPath = logoPath; }

    // ---- Loyalty points ----
    private boolean loyaltyEnabled = true;
    private double loyaltySpendPerPoint = 100.0;
    private double loyaltyPointValue = 1.0;
    private int loyaltyMinRedeem = 100;
    public boolean isLoyaltyEnabled() { return loyaltyEnabled; }
    public void setLoyaltyEnabled(boolean loyaltyEnabled) { this.loyaltyEnabled = loyaltyEnabled; }
    public double getLoyaltySpendPerPoint() { return loyaltySpendPerPoint; }
    public void setLoyaltySpendPerPoint(double loyaltySpendPerPoint) { this.loyaltySpendPerPoint = loyaltySpendPerPoint; }
    public double getLoyaltyPointValue() { return loyaltyPointValue; }
    public void setLoyaltyPointValue(double loyaltyPointValue) { this.loyaltyPointValue = loyaltyPointValue; }
    public int getLoyaltyMinRedeem() { return loyaltyMinRedeem; }
    public void setLoyaltyMinRedeem(int loyaltyMinRedeem) { this.loyaltyMinRedeem = loyaltyMinRedeem; }

    // ---- Receipt printing ----
    private String receiptPrinter;          // printer name; null/empty = Windows default printer
    private int receiptWidthMm = 80;        // 58 or 80 mm thermal roll
    private boolean autoPrint = false;      // print receipt automatically after each bill (off until a printer is chosen)
    private boolean printLogo = false;      // default OFF ("Without Logo"), user can enable With Logo
    public String getReceiptPrinter() { return receiptPrinter; }
    public void setReceiptPrinter(String receiptPrinter) { this.receiptPrinter = receiptPrinter; }
    public int getReceiptWidthMm() { return receiptWidthMm; }
    public void setReceiptWidthMm(int receiptWidthMm) { this.receiptWidthMm = receiptWidthMm; }
    public boolean isAutoPrint() { return autoPrint; }
    public void setAutoPrint(boolean autoPrint) { this.autoPrint = autoPrint; }
    public boolean isPrintLogo() { return printLogo; }
    public void setPrintLogo(boolean printLogo) { this.printLogo = printLogo; }

    // ---- Billing rules ----
    private boolean mobileRequired = true;   // every bill must have a valid customer mobile number
    public boolean isMobileRequired() { return mobileRequired; }
    public void setMobileRequired(boolean mobileRequired) { this.mobileRequired = mobileRequired; }
}

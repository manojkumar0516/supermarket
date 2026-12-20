package com.cooldrinks.erp.model;

public class Customer {
    private int id;
    private String code;
    private String name;
    private String businessName;
    private String mobile;
    private String altMobile;
    private String address;
    private String area;
    private String city;
    private String district;
    private String state;
    private String pin;
    private String gstin;
    private String pan;
    private String customerType; // Retailer, Wholesale, Hotel, Restaurant, Supermarket, Bakery, Tea Shop, Canteen, Other
    private double creditLimit;
    private double openingBalance;
    private String openingBalanceType; // DEBIT, CREDIT
    private String paymentTerms;
    private Integer routeId;
    private String routeName;
    private Integer salesmanId;
    private String salesmanName;
    private String priceLevel; // Retail, Wholesale, Special
    private boolean active = true;
    private int pendingBottles;
    private int pendingCrates;

    // Derived metric calculated from ledger
    private double totalSales;
    private double totalCollection;
    private double outstanding;

    public Customer() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getBusinessName() { return businessName; }
    public void setBusinessName(String businessName) { this.businessName = businessName; }

    public String getMobile() { return mobile; }
    public void setMobile(String mobile) { this.mobile = mobile; }

    public String getAltMobile() { return altMobile; }
    public void setAltMobile(String altMobile) { this.altMobile = altMobile; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public String getArea() { return area; }
    public void setArea(String area) { this.area = area; }

    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }

    public String getDistrict() { return district; }
    public void setDistrict(String district) { this.district = district; }

    public String getState() { return state; }
    public void setState(String state) { this.state = state; }

    public String getPin() { return pin; }
    public void setPin(String pin) { this.pin = pin; }

    public String getGstin() { return gstin; }
    public void setGstin(String gstin) { this.gstin = gstin; }

    public String getPan() { return pan; }
    public void setPan(String pan) { this.pan = pan; }

    public String getCustomerType() { return customerType; }
    public void setCustomerType(String customerType) { this.customerType = customerType; }

    public double getCreditLimit() { return creditLimit; }
    public void setCreditLimit(double creditLimit) { this.creditLimit = creditLimit; }

    public double getOpeningBalance() { return openingBalance; }
    public void setOpeningBalance(double openingBalance) { this.openingBalance = openingBalance; }

    public String getOpeningBalanceType() { return openingBalanceType; }
    public void setOpeningBalanceType(String openingBalanceType) { this.openingBalanceType = openingBalanceType; }

    public String getPaymentTerms() { return paymentTerms; }
    public void setPaymentTerms(String paymentTerms) { this.paymentTerms = paymentTerms; }

    public Integer getRouteId() { return routeId; }
    public void setRouteId(Integer routeId) { this.routeId = routeId; }

    public String getRouteName() { return routeName; }
    public void setRouteName(String routeName) { this.routeName = routeName; }

    public Integer getSalesmanId() { return salesmanId; }
    public void setSalesmanId(Integer salesmanId) { this.salesmanId = salesmanId; }

    public String getSalesmanName() { return salesmanName; }
    public void setSalesmanName(String salesmanName) { this.salesmanName = salesmanName; }

    public String getPriceLevel() { return priceLevel; }
    public void setPriceLevel(String priceLevel) { this.priceLevel = priceLevel; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public int getPendingBottles() { return pendingBottles; }
    public void setPendingBottles(int pendingBottles) { this.pendingBottles = pendingBottles; }

    public int getPendingCrates() { return pendingCrates; }
    public void setPendingCrates(int pendingCrates) { this.pendingCrates = pendingCrates; }

    public double getTotalSales() { return totalSales; }
    public void setTotalSales(double totalSales) { this.totalSales = totalSales; }

    public double getTotalCollection() { return totalCollection; }
    public void setTotalCollection(double totalCollection) { this.totalCollection = totalCollection; }

    public double getOutstanding() { return outstanding; }
    public void setOutstanding(double outstanding) { this.outstanding = outstanding; }

    @Override
    public String toString() {
        return name + (businessName != null && !businessName.isEmpty() ? " (" + businessName + ")" : "");
    }

    // ---- Loyalty points ----
    private int loyaltyPoints;
    public int getLoyaltyPoints() { return loyaltyPoints; }
    public void setLoyaltyPoints(int loyaltyPoints) { this.loyaltyPoints = loyaltyPoints; }
}

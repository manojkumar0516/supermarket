package com.cooldrinks.erp.model;

public class Product {
    private int id;
    private String code;
    private String barcode;
    private String name;
    private String nameTamil;
    private Integer brandId;
    private String brandName;
    private Integer categoryId;
    private String categoryName;
    private String subCategory;
    private String size;
    private Integer unitId;
    private String unitName;
    private int packSize = 1;
    private double purchaseRate;
    private double sellingRate;
    private double wholesaleRate;
    private double retailRate;
    private double boxSellingPrice;
    private double mrp;
    private double gstPercent = 18.0;
    private String hsnCode = "2202";
    private double cessPercent = 0.0;
    private int minStock = 10;
    private int maxStock = 1000;
    private int reorderLevel = 20;
    private int openingStock = 0;
    private double openingStockValue = 0.0;
    private int currentStock = 0;
    private boolean active = true;

    private String taxType = "Inclusive (Tax Included)";
    private String pkgDate;
    private int shelfLifeDays = 0;
    private String expiryDate;
    private String imagePath;
    /** Short search keywords, e.g. Tamil words typed in English letters ("arisi", "paal"). Space/comma separated. */
    private String tags;

    public Product() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public String getBarcode() { return barcode; }
    public void setBarcode(String barcode) { this.barcode = barcode; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getNameTamil() { return nameTamil; }
    public void setNameTamil(String nameTamil) { this.nameTamil = nameTamil; }

    public double getBoxSellingPrice() {
        if (boxSellingPrice > 0) return boxSellingPrice;
        int pack = packSize > 1 ? packSize : 1;
        return Math.round(sellingRate * pack * 100.0) / 100.0;
    }
    public void setBoxSellingPrice(double boxSellingPrice) { this.boxSellingPrice = boxSellingPrice; }

    public Integer getBrandId() { return brandId; }
    public void setBrandId(Integer brandId) { this.brandId = brandId; }

    public String getBrandName() { return brandName; }
    public void setBrandName(String brandName) { this.brandName = brandName; }

    public Integer getCategoryId() { return categoryId; }
    public void setCategoryId(Integer categoryId) { this.categoryId = categoryId; }

    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }

    public String getSubCategory() { return subCategory; }
    public void setSubCategory(String subCategory) { this.subCategory = subCategory; }

    public String getSize() { return size; }
    public void setSize(String size) { this.size = size; }

    public Integer getUnitId() { return unitId; }
    public void setUnitId(Integer unitId) { this.unitId = unitId; }

    public String getUnitName() { return unitName; }
    public void setUnitName(String unitName) { this.unitName = unitName; }

    public int getPackSize() { return packSize; }
    public void setPackSize(int packSize) { this.packSize = packSize; }

    public double getPurchaseRate() { return purchaseRate; }
    public void setPurchaseRate(double purchaseRate) { this.purchaseRate = purchaseRate; }

    public double getBoxBuyPrice() {
        int pack = packSize > 0 ? packSize : 1;
        return Math.round(purchaseRate * pack * 100.0) / 100.0;
    }

    public double getSellingRate() { return sellingRate; }
    public void setSellingRate(double sellingRate) { this.sellingRate = sellingRate; }

    public double getWholesaleRate() { return wholesaleRate; }
    public void setWholesaleRate(double wholesaleRate) { this.wholesaleRate = wholesaleRate; }

    public double getRetailRate() { return retailRate; }
    public void setRetailRate(double retailRate) { this.retailRate = retailRate; }

    public double getMrp() { return mrp; }
    public void setMrp(double mrp) { this.mrp = mrp; }

    public double getGstPercent() { return gstPercent; }
    public void setGstPercent(double gstPercent) { this.gstPercent = gstPercent; }

    public String getHsnCode() { return hsnCode; }
    public void setHsnCode(String hsnCode) { this.hsnCode = hsnCode; }

    public double getCessPercent() { return cessPercent; }
    public void setCessPercent(double cessPercent) { this.cessPercent = cessPercent; }

    public int getMinStock() { return minStock; }
    public void setMinStock(int minStock) { this.minStock = minStock; }

    public int getMaxStock() { return maxStock; }
    public void setMaxStock(int maxStock) { this.maxStock = maxStock; }

    public int getReorderLevel() { return reorderLevel; }
    public void setReorderLevel(int reorderLevel) { this.reorderLevel = reorderLevel; }

    public int getOpeningStock() { return openingStock; }
    public void setOpeningStock(int openingStock) { this.openingStock = openingStock; }

    public double getOpeningStockValue() { return openingStockValue; }
    public void setOpeningStockValue(double openingStockValue) { this.openingStockValue = openingStockValue; }

    public int getCurrentStock() { return currentStock; }
    public void setCurrentStock(int currentStock) { this.currentStock = currentStock; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public String getTaxType() { return taxType; }
    public void setTaxType(String taxType) { this.taxType = taxType; }

    public String getPkgDate() { return pkgDate; }
    public void setPkgDate(String pkgDate) { this.pkgDate = pkgDate; }

    public int getShelfLifeDays() { return shelfLifeDays; }
    public void setShelfLifeDays(int shelfLifeDays) { this.shelfLifeDays = shelfLifeDays; }

    public String getExpiryDate() { return expiryDate; }
    public void setExpiryDate(String expiryDate) { this.expiryDate = expiryDate; }

    public String getImagePath() { return imagePath; }
    public void setImagePath(String imagePath) { this.imagePath = imagePath; }
    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }

    @Override
    public String toString() {
        return name + " (" + code + ")";
    }
}

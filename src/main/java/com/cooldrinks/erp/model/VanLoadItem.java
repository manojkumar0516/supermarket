package com.cooldrinks.erp.model;

import java.util.ArrayList;
import java.util.List;

public class VanLoadItem {
    private int id;
    private int vanLoadId;
    private int productId;
    private String productName;
    private String unit;
    private int loadedQty;
    private int soldQty;
    private int returnedQty;
    private int damagedQty;

    public VanLoadItem() {}

    public VanLoadItem(int productId, String productName, String unit, int loadedQty) {
        this.productId = productId;
        this.productName = productName;
        this.unit = unit;
        this.loadedQty = loadedQty;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getVanLoadId() { return vanLoadId; }
    public void setVanLoadId(int vanLoadId) { this.vanLoadId = vanLoadId; }

    public int getProductId() { return productId; }
    public void setProductId(int productId) { this.productId = productId; }

    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }

    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }

    public int getLoadedQty() { return loadedQty; }
    public void setLoadedQty(int loadedQty) { this.loadedQty = loadedQty; }

    public int getSoldQty() { return soldQty; }
    public void setSoldQty(int soldQty) { this.soldQty = soldQty; }

    public int getReturnedQty() { return returnedQty; }
    public void setReturnedQty(int returnedQty) { this.returnedQty = returnedQty; }

    public int getDamagedQty() { return damagedQty; }
    public void setDamagedQty(int damagedQty) { this.damagedQty = damagedQty; }
}

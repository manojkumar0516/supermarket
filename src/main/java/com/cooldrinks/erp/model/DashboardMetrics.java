package com.cooldrinks.erp.model;

public class DashboardMetrics {
    private double todaySales;
    private double todayPurchase;
    private double todayCollection;
    private double todayExpense;
    private double todayProfit;
    private double totalReceivables;
    private double totalPayables;
    private double stockValue;
    private double cashInHand;
    private double bankBalance;
    private int lowStockCount;
    private int pendingPaymentsCount;
    private int pendingCollectionsCount;

    public DashboardMetrics() {}

    public double getTodaySales() { return todaySales; }
    public void setTodaySales(double todaySales) { this.todaySales = todaySales; }

    public double getTodayPurchase() { return todayPurchase; }
    public void setTodayPurchase(double todayPurchase) { this.todayPurchase = todayPurchase; }

    public double getTodayCollection() { return todayCollection; }
    public void setTodayCollection(double todayCollection) { this.todayCollection = todayCollection; }

    public double getTodayExpense() { return todayExpense; }
    public void setTodayExpense(double todayExpense) { this.todayExpense = todayExpense; }

    public double getTodayProfit() { return todayProfit; }
    public void setTodayProfit(double todayProfit) { this.todayProfit = todayProfit; }

    public double getTotalReceivables() { return totalReceivables; }
    public void setTotalReceivables(double totalReceivables) { this.totalReceivables = totalReceivables; }

    public double getTotalPayables() { return totalPayables; }
    public void setTotalPayables(double totalPayables) { this.totalPayables = totalPayables; }

    public double getStockValue() { return stockValue; }
    public void setStockValue(double stockValue) { this.stockValue = stockValue; }

    public double getStockValueBuy() { return stockValueBuy > 0 ? stockValueBuy : stockValue; }
    public void setStockValueBuy(double stockValueBuy) { this.stockValueBuy = stockValueBuy; }

    public double getStockValueRetail() { return stockValueRetail; }
    public void setStockValueRetail(double stockValueRetail) { this.stockValueRetail = stockValueRetail; }

    public double getStockValueMrp() { return stockValueMrp; }
    public void setStockValueMrp(double stockValueMrp) { this.stockValueMrp = stockValueMrp; }

    private double stockValueBuy;
    private double stockValueRetail;
    private double stockValueMrp;

    public double getCashInHand() { return cashInHand; }
    public void setCashInHand(double cashInHand) { this.cashInHand = cashInHand; }

    public double getBankBalance() { return bankBalance; }
    public void setBankBalance(double bankBalance) { this.bankBalance = bankBalance; }

    public int getLowStockCount() { return lowStockCount; }
    public void setLowStockCount(int lowStockCount) { this.lowStockCount = lowStockCount; }

    public int getPendingPaymentsCount() { return pendingPaymentsCount; }
    public void setPendingPaymentsCount(int pendingPaymentsCount) { this.pendingPaymentsCount = pendingPaymentsCount; }

    public int getPendingCollectionsCount() { return pendingCollectionsCount; }
    public void setPendingCollectionsCount(int pendingCollectionsCount) { this.pendingCollectionsCount = pendingCollectionsCount; }
}

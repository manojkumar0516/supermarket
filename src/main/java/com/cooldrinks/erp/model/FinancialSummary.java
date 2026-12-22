package com.cooldrinks.erp.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class FinancialSummary {
    private String fromDate;
    private String toDate;

    // Income & Gross Profit
    private double grossSales = 0.0;
    private double salesTaxable = 0.0;
    private double salesTax = 0.0;
    private double cogs = 0.0;
    private double grossProfit = 0.0;
    private double grossProfitMargin = 0.0;

    // Expenses & Operating Profit
    private double totalPurchases = 0.0;
    private double totalExpenses = 0.0;
    private double netProfit = 0.0;
    private double netProfitMargin = 0.0;

    // Balance Sheet & Working Capital
    private double cashInHand = 0.0;
    private double bankBalance = 0.0;
    private double stockValuation = 0.0;
    private double customerReceivables = 0.0;
    private double supplierPayables = 0.0;
    private String otherAssetsLabel = "Shop Equipment, Furniture & Deposits";
    private double otherAssetsAmount = 0.0;
    private String otherLiabilitiesLabel = "Loans & Other Payables";
    private double otherLiabilitiesAmount = 0.0;

    // Category Expense Breakdown
    private Map<String, Double> expenseCategoryMap = new HashMap<>();
    private List<ExpenseRow> expenseRows = new ArrayList<>();

    public static class ExpenseRow {
        private String category;
        private double amount;
        private double percentage;

        public ExpenseRow(String category, double amount, double percentage) {
            this.category = category;
            this.amount = amount;
            this.percentage = percentage;
        }

        public String getCategory() { return category; }
        public double getAmount() { return amount; }
        public double getPercentage() { return percentage; }
    }

    // Getters and Setters
    public String getFromDate() { return fromDate; }
    public void setFromDate(String fromDate) { this.fromDate = fromDate; }

    public String getToDate() { return toDate; }
    public void setToDate(String toDate) { this.toDate = toDate; }

    public double getGrossSales() { return grossSales; }
    public void setGrossSales(double grossSales) { this.grossSales = grossSales; }

    public double getSalesTaxable() { return salesTaxable; }
    public void setSalesTaxable(double salesTaxable) { this.salesTaxable = salesTaxable; }

    public double getSalesTax() { return salesTax; }
    public void setSalesTax(double salesTax) { this.salesTax = salesTax; }

    public double getCogs() { return cogs; }
    public void setCogs(double cogs) { this.cogs = cogs; }

    public double getGrossProfit() { return grossProfit; }
    public void setGrossProfit(double grossProfit) { this.grossProfit = grossProfit; }

    public double getGrossProfitMargin() { return grossProfitMargin; }
    public void setGrossProfitMargin(double grossProfitMargin) { this.grossProfitMargin = grossProfitMargin; }

    public double getTotalPurchases() { return totalPurchases; }
    public void setTotalPurchases(double totalPurchases) { this.totalPurchases = totalPurchases; }

    public double getTotalExpenses() { return totalExpenses; }
    public void setTotalExpenses(double totalExpenses) { this.totalExpenses = totalExpenses; }

    public double getNetProfit() { return netProfit; }
    public void setNetProfit(double netProfit) { this.netProfit = netProfit; }

    public double getNetProfitMargin() { return netProfitMargin; }
    public void setNetProfitMargin(double netProfitMargin) { this.netProfitMargin = netProfitMargin; }

    public double getCashInHand() { return cashInHand; }
    public void setCashInHand(double cashInHand) { this.cashInHand = cashInHand; }

    public double getBankBalance() { return bankBalance; }
    public void setBankBalance(double bankBalance) { this.bankBalance = bankBalance; }

    public double getStockValuation() { return stockValuation; }
    public void setStockValuation(double stockValuation) { this.stockValuation = stockValuation; }

    public double getCustomerReceivables() { return customerReceivables; }
    public void setCustomerReceivables(double customerReceivables) { this.customerReceivables = customerReceivables; }

    public String getOtherAssetsLabel() { return otherAssetsLabel; }
    public void setOtherAssetsLabel(String otherAssetsLabel) { this.otherAssetsLabel = otherAssetsLabel; }

    public double getOtherAssetsAmount() { return otherAssetsAmount; }
    public void setOtherAssetsAmount(double otherAssetsAmount) { this.otherAssetsAmount = otherAssetsAmount; }

    public String getOtherLiabilitiesLabel() { return otherLiabilitiesLabel; }
    public void setOtherLiabilitiesLabel(String otherLiabilitiesLabel) { this.otherLiabilitiesLabel = otherLiabilitiesLabel; }

    public double getOtherLiabilitiesAmount() { return otherLiabilitiesAmount; }
    public void setOtherLiabilitiesAmount(double otherLiabilitiesAmount) { this.otherLiabilitiesAmount = otherLiabilitiesAmount; }

    public double getSupplierPayables() { return supplierPayables; }
    public void setSupplierPayables(double supplierPayables) { this.supplierPayables = supplierPayables; }

    public Map<String, Double> getExpenseCategoryMap() { return expenseCategoryMap; }
    public void setExpenseCategoryMap(Map<String, Double> expenseCategoryMap) { this.expenseCategoryMap = expenseCategoryMap; }

    public List<ExpenseRow> getExpenseRows() { return expenseRows; }
    public void setExpenseRows(List<ExpenseRow> expenseRows) { this.expenseRows = expenseRows; }
}

package com.cooldrinks.erp.repository;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.DashboardMetrics;
import com.cooldrinks.erp.model.GstSummary;
import com.cooldrinks.erp.model.Gstr3bSummary;
import com.cooldrinks.erp.model.GstrItemDetail;
import com.cooldrinks.erp.model.HsnSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ReportRepository {
    private static final Logger logger = LoggerFactory.getLogger(ReportRepository.class);

    public DashboardMetrics getDashboardMetrics() {
        DashboardMetrics m = new DashboardMetrics();
        String today = LocalDate.now().toString();

        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement()) {

            // 1. Today's Sales
            ResultSet rs1 = stmt.executeQuery(String.format("SELECT COALESCE(SUM(grand_total), 0) FROM sales WHERE invoice_date = '%s' AND status != 'CANCELLED';", today));
            if (rs1.next()) m.setTodaySales(rs1.getDouble(1));

            // 2. Today's Purchase
            ResultSet rs2 = stmt.executeQuery(String.format("SELECT COALESCE(SUM(grand_total), 0) FROM purchases WHERE invoice_date = '%s' AND status != 'CANCELLED';", today));
            if (rs2.next()) m.setTodayPurchase(rs2.getDouble(1));

            // 3. Today's Collection
            ResultSet rs3 = stmt.executeQuery(String.format("SELECT COALESCE(SUM(amount), 0) FROM receipts WHERE receipt_date = '%s';", today));
            if (rs3.next()) m.setTodayCollection(rs3.getDouble(1));

            // 4. Today's Expense
            ResultSet rs4 = stmt.executeQuery(String.format("SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE expense_date = '%s';", today));
            if (rs4.next()) m.setTodayExpense(rs4.getDouble(1));

            // 5. Total Receivables
            ResultSet rs5 = stmt.executeQuery("SELECT COALESCE(SUM(debit - credit), 0) FROM customer_ledger;");
            if (rs5.next()) m.setTotalReceivables(Math.max(0, rs5.getDouble(1)));

            // 6. Total Payables
            ResultSet rs6 = stmt.executeQuery("SELECT COALESCE(SUM(credit - debit), 0) FROM supplier_ledger;");
            if (rs6.next()) m.setTotalPayables(Math.max(0, rs6.getDouble(1)));

            // 7. Stock Valuation (Buy Cost, Retail Value, MRP Value)
            ResultSet rs7a = stmt.executeQuery("SELECT COALESCE(SUM(CASE WHEN current_stock > 0 THEN current_stock * purchase_rate ELSE 0 END), 0) FROM products WHERE active = 1;");
            double buyVal = rs7a.next() ? rs7a.getDouble(1) : 0;
            m.setStockValue(buyVal);
            m.setStockValueBuy(buyVal);

            ResultSet rs7b = stmt.executeQuery("SELECT COALESCE(SUM(CASE WHEN current_stock > 0 THEN current_stock * selling_rate ELSE 0 END), 0) FROM products WHERE active = 1;");
            if (rs7b.next()) m.setStockValueRetail(rs7b.getDouble(1));

            ResultSet rs7c = stmt.executeQuery("SELECT COALESCE(SUM(CASE WHEN current_stock > 0 THEN current_stock * (CASE WHEN mrp > 0 THEN mrp ELSE selling_rate END) ELSE 0 END), 0) FROM products WHERE active = 1;");
            if (rs7c.next()) m.setStockValueMrp(rs7c.getDouble(1));

            // 8. Cash in hand & 9. Bank balance (from persistent editable Balance Sheet config)
            BalanceSheetConfig bsCfg = getBalanceSheetConfig(conn);
            ResultSet rs8 = stmt.executeQuery("SELECT COALESCE(SUM(paid_amount), 0) FROM sales WHERE payment_type = 'CASH' AND invoice_date = '" + today + "';");
            double cashIn = rs8.next() ? rs8.getDouble(1) : 0;
            ResultSet rs8b = stmt.executeQuery("SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE payment_mode = 'CASH' AND expense_date = '" + today + "';");
            double cashOut = rs8b.next() ? rs8b.getDouble(1) : 0;
            if ("EXACT".equalsIgnoreCase(bsCfg.getCashMode())) {
                m.setCashInHand(bsCfg.getCashInHand());
            } else {
                m.setCashInHand(Math.max(0, bsCfg.getCashInHand() + cashIn - cashOut));
            }
            m.setBankBalance(bsCfg.getBankBalance());

            // 10. Low Stock Items count
            ResultSet rs9 = stmt.executeQuery("SELECT COUNT(*) FROM products WHERE current_stock <= min_stock AND active = 1;");
            if (rs9.next()) m.setLowStockCount(rs9.getInt(1));

            // 11. Today's Gross Profit estimate
            double estProfit = m.getTodaySales() * 0.18 - m.getTodayExpense();
            m.setTodayProfit(Math.max(0, estProfit));

        } catch (SQLException e) {
            logger.error("Error generating dashboard metrics", e);
        }
        return m;
    }

    public List<GstSummary> getGstr1Sales(String fromDate, String toDate) {
        List<GstSummary> list = new ArrayList<>();
        String sql = """
            SELECT s.invoice_no, s.invoice_date, c.name as customer_name, c.gstin,
                   s.subtotal as taxable, s.cgst, s.sgst, s.igst, (s.cgst + s.sgst + s.igst) as total_tax
            FROM sales s
            JOIN customers c ON s.customer_id = c.id
            WHERE s.invoice_date BETWEEN ? AND ? AND s.status != 'CANCELLED'
            ORDER BY s.invoice_date ASC;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, fromDate);
            pstmt.setString(2, toDate);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    GstSummary g = new GstSummary();
                    g.setInvoiceNo(rs.getString("invoice_no"));
                    g.setInvoiceDate(rs.getString("invoice_date"));
                    g.setEntityName(rs.getString("customer_name"));
                    g.setGstin(rs.getString("gstin"));
                    g.setTaxableValue(rs.getDouble("taxable"));
                    g.setCgst(rs.getDouble("cgst"));
                    g.setSgst(rs.getDouble("sgst"));
                    g.setIgst(rs.getDouble("igst"));
                    g.setTotalTax(rs.getDouble("total_tax"));
                    list.add(g);
                }
            }
        } catch (SQLException e) {
            logger.error("Error generating GSTR-1 sales report", e);
        }
        return list;
    }

    public List<HsnSummary> getHsnSummary(String fromDate, String toDate) {
        List<HsnSummary> list = new ArrayList<>();
        String sql = """
            SELECT si.hsn as hsn_code,
                   p.name as description,
                   SUM(si.qty) as total_qty,
                   SUM(si.taxable_amount) as taxable_val,
                   SUM(si.cgst) as total_cgst,
                   SUM(si.sgst) as total_sgst,
                   SUM(si.igst) as total_igst
            FROM sale_items si
            JOIN sales s ON si.sale_id = s.id
            LEFT JOIN products p ON si.product_id = p.id
            WHERE s.invoice_date BETWEEN ? AND ? AND s.status != 'CANCELLED'
            GROUP BY si.hsn, p.name
            ORDER BY si.hsn ASC;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, fromDate);
            pstmt.setString(2, toDate);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    HsnSummary h = new HsnSummary();
                    h.setHsnCode(rs.getString("hsn_code"));
                    h.setDescription(rs.getString("description"));
                    h.setTotalQty(rs.getInt("total_qty"));
                    h.setTaxableValue(rs.getDouble("taxable_val"));
                    h.setCgst(rs.getDouble("total_cgst"));
                    h.setSgst(rs.getDouble("total_sgst"));
                    h.setIgst(rs.getDouble("total_igst"));
                    h.setTotalTax(h.getCgst() + h.getSgst() + h.getIgst());
                    list.add(h);
                }
            }
        } catch (SQLException e) {
            logger.error("Error generating HSN summary", e);
        }
        return list;
    }

    public List<GstrItemDetail> getGstr1ItemWise(String fromDate, String toDate) {
        List<GstrItemDetail> list = new ArrayList<>();
        String sql = """
            SELECT 
                s.invoice_date,
                s.invoice_no,
                COALESCE(c.gstin, 'URD') AS gstin,
                COALESCE(si.hsn, p.hsn_code, '2202') AS hsn,
                COALESCE(p.name, 'Item') AS item_description,
                si.qty,
                COALESCE(si.gst_percent, p.gst_percent, 18.0) AS tax_percent,
                si.taxable_amount AS taxable,
                si.cgst,
                si.sgst,
                si.total
            FROM sale_items si
            JOIN sales s ON si.sale_id = s.id
            LEFT JOIN products p ON si.product_id = p.id
            LEFT JOIN customers c ON s.customer_id = c.id
            WHERE s.invoice_date BETWEEN ? AND ? AND (s.status IS NULL OR s.status != 'CANCELLED')
            ORDER BY s.invoice_date ASC, s.invoice_no ASC;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, fromDate);
            pstmt.setString(2, toDate);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    String date = rs.getString("invoice_date");
                    String billNo = rs.getString("invoice_no");
                    String gstin = rs.getString("gstin");
                    if (gstin == null || gstin.trim().isEmpty()) gstin = "URD";
                    String hsn = rs.getString("hsn");
                    String itemDesc = rs.getString("item_description");
                    int qty = rs.getInt("qty");
                    double taxPct = rs.getDouble("tax_percent");
                    double taxable = rs.getDouble("taxable");
                    double cgst = rs.getDouble("cgst");
                    double sgst = rs.getDouble("sgst");
                    double total = rs.getDouble("total");

                    if (cgst == 0 && sgst == 0 && taxPct > 0 && taxable > 0) {
                        double totalTax = taxable * (taxPct / 100.0);
                        cgst = Math.round((totalTax / 2.0) * 100.0) / 100.0;
                        sgst = cgst;
                    }
                    if (total == 0 && taxable > 0) {
                        total = taxable + cgst + sgst;
                    }

                    list.add(new GstrItemDetail(date, billNo, gstin, hsn, itemDesc, qty, taxPct, taxable, cgst, sgst, total));
                }
            }
        } catch (SQLException e) {
            logger.error("Error generating GSTR-1 item-wise report", e);
        }
        return list;
    }

    public List<GstrItemDetail> getGstr2ItemWise(String fromDate, String toDate) {
        List<GstrItemDetail> list = new ArrayList<>();
        String sql = """
            SELECT 
                pu.invoice_date,
                pu.invoice_no,
                COALESCE(sup.gstin, 'URD') AS gstin,
                COALESCE(pi.hsn, p.hsn_code, '2202') AS hsn,
                COALESCE(p.name, 'Item') AS item_description,
                pi.qty,
                COALESCE(pi.gst_percent, p.gst_percent, 18.0) AS tax_percent,
                pi.taxable_amount AS taxable,
                pi.total
            FROM purchase_items pi
            JOIN purchases pu ON pi.purchase_id = pu.id
            LEFT JOIN products p ON pi.product_id = p.id
            LEFT JOIN suppliers sup ON pu.supplier_id = sup.id
            WHERE pu.invoice_date BETWEEN ? AND ? AND (pu.status IS NULL OR pu.status != 'CANCELLED')
            ORDER BY pu.invoice_date ASC, pu.invoice_no ASC;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, fromDate);
            pstmt.setString(2, toDate);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    String date = rs.getString("invoice_date");
                    String billNo = rs.getString("invoice_no");
                    String gstin = rs.getString("gstin");
                    if (gstin == null || gstin.trim().isEmpty()) gstin = "URD";
                    String hsn = rs.getString("hsn");
                    String itemDesc = rs.getString("item_description");
                    int qty = rs.getInt("qty");
                    double taxPct = rs.getDouble("tax_percent");
                    double taxable = rs.getDouble("taxable");
                    double total = rs.getDouble("total");
                    double totalTax = total - taxable;
                    if (totalTax <= 0 && taxPct > 0) totalTax = taxable * (taxPct / 100.0);
                    double cgst = Math.round((totalTax / 2.0) * 100.0) / 100.0;
                    double sgst = Math.round((totalTax / 2.0) * 100.0) / 100.0;
                    if (total == 0) total = taxable + cgst + sgst;
                    list.add(new GstrItemDetail(date, billNo, gstin, hsn, itemDesc, qty, taxPct, taxable, cgst, sgst, total));
                }
            }
        } catch (SQLException e) {
            logger.error("Error generating GSTR-2 item-wise report", e);
        }
        return list;
    }

    public List<Gstr3bSummary> getGstr3bSummary(String fromDate, String toDate) {
        List<Gstr3bSummary> list = new ArrayList<>();
        // 1. Sales (Outward Supplies)
        double salesTaxable = 0, salesCgst = 0, salesSgst = 0, salesIgst = 0;
        String salesSql = """
            SELECT COALESCE(SUM(subtotal), 0), COALESCE(SUM(cgst), 0), COALESCE(SUM(sgst), 0), COALESCE(SUM(igst), 0)
            FROM sales WHERE invoice_date BETWEEN ? AND ? AND status != 'CANCELLED';
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(salesSql)) {
            pstmt.setString(1, fromDate);
            pstmt.setString(2, toDate);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    salesTaxable = rs.getDouble(1);
                    salesCgst = rs.getDouble(2);
                    salesSgst = rs.getDouble(3);
                    salesIgst = rs.getDouble(4);
                }
            }
        } catch (SQLException e) {
            logger.error("Error querying GSTR-3B sales summary", e);
        }

        // 2. Purchases (Inward Supplies / Eligible ITC)
        double purTaxable = 0, purCgst = 0, purSgst = 0, purIgst = 0;
        String purSql = """
            SELECT COALESCE(SUM(subtotal), 0), COALESCE(SUM(cgst), 0), COALESCE(SUM(sgst), 0), COALESCE(SUM(igst), 0)
            FROM purchases WHERE invoice_date BETWEEN ? AND ? AND status != 'CANCELLED';
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(purSql)) {
            pstmt.setString(1, fromDate);
            pstmt.setString(2, toDate);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    purTaxable = rs.getDouble(1);
                    purCgst = rs.getDouble(2);
                    purSgst = rs.getDouble(3);
                    purIgst = rs.getDouble(4);
                }
            }
        } catch (SQLException e) {
            logger.error("Error querying GSTR-3B purchase summary", e);
        }

        double salesTotalTax = salesCgst + salesSgst + salesIgst;
        double purTotalTax = purCgst + purSgst + purIgst;

        list.add(new Gstr3bSummary("3.1 Outward Taxable Supplies (Sales)", salesTaxable, salesCgst, salesSgst, salesIgst, salesTotalTax));
        list.add(new Gstr3bSummary("4. Eligible ITC / Inward Supplies (Purchases)", purTaxable, purCgst, purSgst, purIgst, purTotalTax));
        list.add(new Gstr3bSummary("5. Net Tax Liability / Payable (Sales - Purchases)", 
            salesTaxable - purTaxable, 
            Math.max(0, salesCgst - purCgst), 
            Math.max(0, salesSgst - purSgst), 
            Math.max(0, salesIgst - purIgst), 
            Math.max(0, salesTotalTax - purTotalTax)));

        return list;
    }

    public com.cooldrinks.erp.model.FinancialSummary getFinancialSummary(String fromDate, String toDate) {
        com.cooldrinks.erp.model.FinancialSummary fs = new com.cooldrinks.erp.model.FinancialSummary();
        fs.setFromDate(fromDate);
        fs.setToDate(toDate);

        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement()) {

            // 1. Gross Sales & Taxable Value
            String sqlSales = String.format("SELECT COALESCE(SUM(grand_total), 0), COALESCE(SUM(subtotal), 0), COALESCE(SUM(cgst + sgst + igst), 0) FROM sales WHERE invoice_date BETWEEN '%s' AND '%s' AND status != 'CANCELLED';", fromDate, toDate);
            ResultSet rsSales = stmt.executeQuery(sqlSales);
            if (rsSales.next()) {
                fs.setGrossSales(rsSales.getDouble(1));
                fs.setSalesTaxable(rsSales.getDouble(2));
                fs.setSalesTax(rsSales.getDouble(3));
            }

            // 2. COGS (Cost of Goods Sold)
            String sqlCogs = String.format("""
                SELECT COALESCE(SUM((si.qty * CASE WHEN UPPER(COALESCE(si.unit,'')) IN ('BOX','CASE','CRATE') THEN MAX(COALESCE(p.pack_size,1),1) ELSE 1 END) * COALESCE(p.purchase_rate, 0)), 0)
                FROM sale_items si
                JOIN sales s ON si.sale_id = s.id
                JOIN products p ON si.product_id = p.id
                WHERE s.invoice_date BETWEEN '%s' AND '%s' AND s.status != 'CANCELLED';
            """, fromDate, toDate);
            ResultSet rsCogs = stmt.executeQuery(sqlCogs);
            double calculatedCogs = rsCogs.next() ? rsCogs.getDouble(1) : 0;
            if (calculatedCogs <= 0 && fs.getGrossSales() > 0) {
                calculatedCogs = fs.getGrossSales() * 0.78; // Fallback COGS estimate (78% of gross sales)
            }
            fs.setCogs(calculatedCogs);

            // Gross Profit
            double grossProfit = fs.getGrossSales() - fs.getCogs();
            fs.setGrossProfit(grossProfit);
            double grossMargin = fs.getGrossSales() > 0 ? (grossProfit / fs.getGrossSales()) * 100.0 : 0.0;
            fs.setGrossProfitMargin(grossMargin);

            // 3. Purchases Total
            String sqlPur = String.format("SELECT COALESCE(SUM(grand_total), 0) FROM purchases WHERE invoice_date BETWEEN '%s' AND '%s' AND status != 'CANCELLED';", fromDate, toDate);
            ResultSet rsPur = stmt.executeQuery(sqlPur);
            if (rsPur.next()) {
                fs.setTotalPurchases(rsPur.getDouble(1));
            }

            // 4. Operating Expenses & Expenses Breakdown
            String sqlExp = String.format("SELECT category, COALESCE(SUM(amount), 0) FROM expenses WHERE expense_date BETWEEN '%s' AND '%s' GROUP BY category;", fromDate, toDate);
            ResultSet rsExp = stmt.executeQuery(sqlExp);
            double totalExp = 0.0;
            Map<String, Double> expMap = new java.util.HashMap<>();
            while (rsExp.next()) {
                String cat = rsExp.getString(1);
                double amt = rsExp.getDouble(2);
                if (cat == null || cat.trim().isEmpty()) cat = "Miscellaneous";
                expMap.put(cat, amt);
                totalExp += amt;
            }
            fs.setTotalExpenses(totalExp);
            fs.setExpenseCategoryMap(expMap);

            List<com.cooldrinks.erp.model.FinancialSummary.ExpenseRow> expRows = new java.util.ArrayList<>();
            for (Map.Entry<String, Double> entry : expMap.entrySet()) {
                double pct = totalExp > 0 ? (entry.getValue() / totalExp) * 100.0 : 0.0;
                expRows.add(new com.cooldrinks.erp.model.FinancialSummary.ExpenseRow(entry.getKey(), entry.getValue(), pct));
            }
            fs.setExpenseRows(expRows);

            // Net Profit
            double netProfit = grossProfit - totalExp;
            fs.setNetProfit(netProfit);
            double netMargin = fs.getGrossSales() > 0 ? (netProfit / fs.getGrossSales()) * 100.0 : 0.0;
            fs.setNetProfitMargin(netMargin);

            // 5. Balance Sheet Indicators (live + optional user overrides from balance_sheet_config)
            BalanceSheetConfig bsCfg = getBalanceSheetConfig(conn);

            // Customer Receivables
            ResultSet rsRec = stmt.executeQuery("SELECT COALESCE(SUM(debit - credit), 0) FROM customer_ledger;");
            double rec = rsRec.next() ? rsRec.getDouble(1) : 0;
            if (rec <= 0) {
                ResultSet rsRecAlt = stmt.executeQuery("SELECT COALESCE(SUM(opening_balance), 0) FROM customers;");
                rec = rsRecAlt.next() ? rsRecAlt.getDouble(1) : 0;
            }
            fs.setCustomerReceivables(bsCfg.getReceivablesOverride() >= 0 ? bsCfg.getReceivablesOverride() : rec);

            // Supplier Payables
            ResultSet rsPay = stmt.executeQuery("SELECT COALESCE(SUM(credit - debit), 0) FROM supplier_ledger;");
            double pay = rsPay.next() ? rsPay.getDouble(1) : 0;
            if (pay <= 0) {
                ResultSet rsPayAlt = stmt.executeQuery("SELECT COALESCE(SUM(opening_balance), 0) FROM suppliers;");
                pay = rsPayAlt.next() ? rsPayAlt.getDouble(1) : 0;
            }
            fs.setSupplierPayables(bsCfg.getPayablesOverride() >= 0 ? bsCfg.getPayablesOverride() : pay);

            // Stock Valuation
            double liveStock = 0;
            ResultSet rsStock = stmt.executeQuery("SELECT COALESCE(SUM(current_stock * purchase_rate), 0) FROM products WHERE active = 1 AND current_stock > 0;");
            if (rsStock.next()) {
                liveStock = rsStock.getDouble(1);
            }
            fs.setStockValuation(bsCfg.getStockOverride() >= 0 ? bsCfg.getStockOverride() : liveStock);

            fs.setOtherAssetsLabel(bsCfg.getOtherAssetsLabel());
            fs.setOtherAssetsAmount(bsCfg.getOtherAssetsAmount());
            fs.setOtherLiabilitiesLabel(bsCfg.getOtherLiabilitiesLabel());
            fs.setOtherLiabilitiesAmount(bsCfg.getOtherLiabilitiesAmount());

            // Cash in hand & bank balance
            DashboardMetrics m = getDashboardMetrics();
            fs.setCashInHand(m.getCashInHand());
            fs.setBankBalance(m.getBankBalance());

        } catch (SQLException e) {
            logger.error("Error generating financial summary report", e);
        }
        return fs;
    }

    // --- EDITABLE BALANCE SHEET CONFIG ---
    public static class BalanceSheetConfig {
        private String cashMode = "AUTO_PLUS_TODAY"; // EXACT or AUTO_PLUS_TODAY
        private double cashInHand = 0.0;
        private double bankBalance = 0.0;
        private String otherAssetsLabel = "Shop Equipment, Furniture & Deposits";
        private double otherAssetsAmount = 0.0;
        private String otherLiabilitiesLabel = "Loans & Other Payables";
        private double otherLiabilitiesAmount = 0.0;
        private double receivablesOverride = -1.0;
        private double stockOverride = -1.0;
        private double payablesOverride = -1.0;

        public String getCashMode() { return cashMode; }
        public void setCashMode(String cashMode) { this.cashMode = cashMode; }
        public double getCashInHand() { return cashInHand; }
        public void setCashInHand(double cashInHand) { this.cashInHand = cashInHand; }
        public double getBankBalance() { return bankBalance; }
        public void setBankBalance(double bankBalance) { this.bankBalance = bankBalance; }
        public String getOtherAssetsLabel() { return otherAssetsLabel; }
        public void setOtherAssetsLabel(String otherAssetsLabel) { this.otherAssetsLabel = otherAssetsLabel; }
        public double getOtherAssetsAmount() { return otherAssetsAmount; }
        public void setOtherAssetsAmount(double otherAssetsAmount) { this.otherAssetsAmount = otherAssetsAmount; }
        public String getOtherLiabilitiesLabel() { return otherLiabilitiesLabel; }
        public void setOtherLiabilitiesLabel(String otherLiabilitiesLabel) { this.otherLiabilitiesLabel = otherLiabilitiesLabel; }
        public double getOtherLiabilitiesAmount() { return otherLiabilitiesAmount; }
        public void setOtherLiabilitiesAmount(double otherLiabilitiesAmount) { this.otherLiabilitiesAmount = otherLiabilitiesAmount; }
        public double getReceivablesOverride() { return receivablesOverride; }
        public void setReceivablesOverride(double receivablesOverride) { this.receivablesOverride = receivablesOverride; }
        public double getStockOverride() { return stockOverride; }
        public void setStockOverride(double stockOverride) { this.stockOverride = stockOverride; }
        public double getPayablesOverride() { return payablesOverride; }
        public void setPayablesOverride(double payablesOverride) { this.payablesOverride = payablesOverride; }
    }

    public BalanceSheetConfig getBalanceSheetConfig() {
        try (Connection conn = DatabaseManager.getConnection()) {
            return getBalanceSheetConfig(conn);
        } catch (SQLException e) {
            logger.error("Error loading balance_sheet_config", e);
            return new BalanceSheetConfig();
        }
    }

    private BalanceSheetConfig getBalanceSheetConfig(Connection conn) {
        BalanceSheetConfig cfg = new BalanceSheetConfig();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM balance_sheet_config WHERE id = 1;")) {
            if (rs.next()) {
                cfg.setCashMode(rs.getString("cash_mode"));
                cfg.setCashInHand(rs.getDouble("cash_in_hand"));
                cfg.setBankBalance(rs.getDouble("bank_balance"));
                String oal = rs.getString("other_assets_label");
                if (oal != null && !oal.isBlank()) cfg.setOtherAssetsLabel(oal);
                cfg.setOtherAssetsAmount(rs.getDouble("other_assets_amount"));
                String oll = rs.getString("other_liabilities_label");
                if (oll != null && !oll.isBlank()) cfg.setOtherLiabilitiesLabel(oll);
                cfg.setOtherLiabilitiesAmount(rs.getDouble("other_liabilities_amount"));
                cfg.setReceivablesOverride(rs.getDouble("receivables_override"));
                cfg.setStockOverride(rs.getDouble("stock_override"));
                cfg.setPayablesOverride(rs.getDouble("payables_override"));
            }
        } catch (SQLException ignored) {}
        return cfg;
    }

    public boolean saveBalanceSheetConfig(BalanceSheetConfig cfg) {
        String sql = """
            INSERT INTO balance_sheet_config (
                id, cash_mode, cash_in_hand, bank_balance,
                other_assets_label, other_assets_amount,
                other_liabilities_label, other_liabilities_amount,
                receivables_override, stock_override, payables_override,
                updated_at
            ) VALUES (1, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
            ON CONFLICT(id) DO UPDATE SET
                cash_mode = excluded.cash_mode,
                cash_in_hand = excluded.cash_in_hand,
                bank_balance = excluded.bank_balance,
                other_assets_label = excluded.other_assets_label,
                other_assets_amount = excluded.other_assets_amount,
                other_liabilities_label = excluded.other_liabilities_label,
                other_liabilities_amount = excluded.other_liabilities_amount,
                receivables_override = excluded.receivables_override,
                stock_override = excluded.stock_override,
                payables_override = excluded.payables_override,
                updated_at = CURRENT_TIMESTAMP;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, cfg.getCashMode() != null ? cfg.getCashMode() : "AUTO_PLUS_TODAY");
            ps.setDouble(2, cfg.getCashInHand());
            ps.setDouble(3, cfg.getBankBalance());
            ps.setString(4, cfg.getOtherAssetsLabel());
            ps.setDouble(5, cfg.getOtherAssetsAmount());
            ps.setString(6, cfg.getOtherLiabilitiesLabel());
            ps.setDouble(7, cfg.getOtherLiabilitiesAmount());
            ps.setDouble(8, cfg.getReceivablesOverride());
            ps.setDouble(9, cfg.getStockOverride());
            ps.setDouble(10, cfg.getPayablesOverride());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error saving balance_sheet_config", e);
            return false;
        }
    }

    // --- DAILY REPORT DATA DTOs & QUERY ---
    public static class DailySalesItemRow {
        private String productName;
        private String category;
        private int totalQty;
        private int packSize;
        private double totalValue;

        public DailySalesItemRow(String productName, String category, int totalQty, int packSize, double totalValue) {
            this.productName = productName;
            this.category = category;
            this.totalQty = totalQty;
            this.packSize = packSize;
            this.totalValue = totalValue;
        }

        public String getProductName() { return productName; }
        public String getCategory() { return category; }
        public int getTotalQty() { return totalQty; }
        public String getCaseQtyStr() { return com.cooldrinks.erp.ui.views.StockOverviewView.formatCaseStock(totalQty, packSize); }
        public double getTotalValue() { return totalValue; }
    }

    public static class DailyInvoiceRow {
        private String invoiceNo;
        private String customerName;
        private double netAmount;
        private double paidAmount;
        private double dueAmount;
        private String paymentType;
        private String createdAt;

        public DailyInvoiceRow(String invoiceNo, String customerName, double netAmount, double paidAmount, double dueAmount, String paymentType, String createdAt) {
            this.invoiceNo = invoiceNo;
            this.customerName = customerName;
            this.netAmount = netAmount;
            this.paidAmount = paidAmount;
            this.dueAmount = dueAmount;
            this.paymentType = paymentType;
            this.createdAt = createdAt;
        }

        public String getInvoiceNo() { return invoiceNo; }
        public String getCustomerName() { return customerName; }
        public double getNetAmount() { return netAmount; }
        public double getPaidAmount() { return paidAmount; }
        public double getDueAmount() { return dueAmount; }
        public String getPaymentType() { return paymentType; }
        public String getCreatedAt() { return createdAt; }
    }

    public static class DailyReportSummary {
        private String date;
        private double totalSales = 0.0;
        private int invoiceCount = 0;
        private double totalCollections = 0.0;
        private double totalPurchases = 0.0;
        private double totalExpenses = 0.0;
        private double netProfit = 0.0;
        private List<DailyInvoiceRow> invoices = new ArrayList<>();
        private List<DailySalesItemRow> itemSales = new ArrayList<>();

        public String getDate() { return date; }
        public void setDate(String date) { this.date = date; }

        public double getTotalSales() { return totalSales; }
        public void setTotalSales(double totalSales) { this.totalSales = totalSales; }

        public int getInvoiceCount() { return invoiceCount; }
        public void setInvoiceCount(int invoiceCount) { this.invoiceCount = invoiceCount; }

        public double getTotalCollections() { return totalCollections; }
        public void setTotalCollections(double totalCollections) { this.totalCollections = totalCollections; }

        public double getTotalPurchases() { return totalPurchases; }
        public void setTotalPurchases(double totalPurchases) { this.totalPurchases = totalPurchases; }

        public double getTotalExpenses() { return totalExpenses; }
        public void setTotalExpenses(double totalExpenses) { this.totalExpenses = totalExpenses; }

        public double getNetProfit() { return netProfit; }
        public void setNetProfit(double netProfit) { this.netProfit = netProfit; }

        public List<DailyInvoiceRow> getInvoices() { return invoices; }
        public List<DailySalesItemRow> getItemSales() { return itemSales; }
    }

    public DailyReportSummary getDailyReportSummary(String dateStr) {
        DailyReportSummary r = new DailyReportSummary();
        r.setDate(dateStr);

        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement()) {

            // 1. Sales & Invoice Count
            String sql1 = String.format("SELECT COALESCE(SUM(grand_total), 0), COUNT(*) FROM sales WHERE invoice_date = '%s' AND status != 'CANCELLED';", dateStr);
            ResultSet rs1 = stmt.executeQuery(sql1);
            if (rs1.next()) {
                r.setTotalSales(rs1.getDouble(1));
                r.setInvoiceCount(rs1.getInt(2));
            }

            // 2. Collections (Receipts)
            String sql2 = String.format("SELECT COALESCE(SUM(amount), 0) FROM receipts WHERE receipt_date = '%s';", dateStr);
            ResultSet rs2 = stmt.executeQuery(sql2);
            if (rs2.next()) r.setTotalCollections(rs2.getDouble(1));

            // 3. Purchases
            String sql3 = String.format("SELECT COALESCE(SUM(grand_total), 0) FROM purchases WHERE invoice_date = '%s' AND status != 'CANCELLED';", dateStr);
            ResultSet rs3 = stmt.executeQuery(sql3);
            if (rs3.next()) r.setTotalPurchases(rs3.getDouble(1));

            // 4. Expenses
            String sql4 = String.format("SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE expense_date = '%s';", dateStr);
            ResultSet rs4 = stmt.executeQuery(sql4);
            if (rs4.next()) r.setTotalExpenses(rs4.getDouble(1));

            // Est Net Profit
            double estProfit = (r.getTotalSales() * 0.20) - r.getTotalExpenses();
            r.setNetProfit(Math.max(0, estProfit));

            // 5. Invoices List
            String sqlInv = String.format("""
                SELECT s.invoice_no, COALESCE(c.name, 'Cash Customer') as customer_name,
                       s.grand_total, s.paid_amount, s.balance_amount AS due_amount, s.payment_type, s.created_at
                FROM sales s
                LEFT JOIN customers c ON s.customer_id = c.id
                WHERE s.invoice_date = '%s' AND s.status != 'CANCELLED'
                ORDER BY s.id DESC;
            """, dateStr);
            ResultSet rsInv = stmt.executeQuery(sqlInv);
            while (rsInv.next()) {
                r.getInvoices().add(new DailyInvoiceRow(
                        rsInv.getString("invoice_no"),
                        rsInv.getString("customer_name"),
                        rsInv.getDouble("grand_total"),
                        rsInv.getDouble("paid_amount"),
                        rsInv.getDouble("due_amount"),
                        rsInv.getString("payment_type"),
                        rsInv.getString("created_at")
                ));
            }

            // 6. Product Sales Items List
            String sqlItems = String.format("""
                SELECT p.name as prod_name, COALESCE(c.name, 'General') as cat_name,
                       SUM((si.qty * CASE WHEN UPPER(COALESCE(si.unit,'')) IN ('BOX','CASE','CRATE') THEN MAX(COALESCE(p.pack_size,1),1) ELSE 1 END)) as total_qty, SUM(si.total) as total_val, COALESCE(p.pack_size, 1) as pack_size
                FROM sale_items si
                JOIN sales s ON si.sale_id = s.id
                JOIN products p ON si.product_id = p.id
                LEFT JOIN categories c ON p.category_id = c.id
                WHERE s.invoice_date = '%s' AND s.status != 'CANCELLED'
                GROUP BY p.id;
            """, dateStr);
            ResultSet rsItems = stmt.executeQuery(sqlItems);
            while (rsItems.next()) {
                r.getItemSales().add(new DailySalesItemRow(
                        rsItems.getString("prod_name"),
                        rsItems.getString("cat_name"),
                        rsItems.getInt("total_qty"),
                        rsItems.getInt("pack_size"),
                        rsItems.getDouble("total_val")
                ));
            }

        } catch (SQLException e) {
            logger.error("Error generating daily report summary for date: {}", dateStr, e);
        }
        return r;
    }

    // --- WEEKLY REPORT DATA DTO & QUERY ---
    public static class WeeklyDayRow {
        private String date;
        private String dayOfWeek;
        private int invoiceCount;
        private double salesTurnover;
        private double purchases;
        private double expenses;
        private double collections;
        private double estProfit;

        public WeeklyDayRow(String date, String dayOfWeek, int invoiceCount, double salesTurnover, double purchases, double expenses, double collections, double estProfit) {
            this.date = date;
            this.dayOfWeek = dayOfWeek;
            this.invoiceCount = invoiceCount;
            this.salesTurnover = salesTurnover;
            this.purchases = purchases;
            this.expenses = expenses;
            this.collections = collections;
            this.estProfit = estProfit;
        }

        public String getDate() { return date; }
        public String getDayOfWeek() { return dayOfWeek; }
        public int getInvoiceCount() { return invoiceCount; }
        public double getSalesTurnover() { return salesTurnover; }
        public double getPurchases() { return purchases; }
        public double getExpenses() { return expenses; }
        public double getCollections() { return collections; }
        public double getEstProfit() { return estProfit; }
    }

    public List<WeeklyDayRow> getWeeklyReportRows(LocalDate startDate, LocalDate endDate) {
        List<WeeklyDayRow> list = new ArrayList<>();
        LocalDate cur = startDate;
        while (!cur.isAfter(endDate)) {
            String dStr = cur.toString();
            String dayName = cur.getDayOfWeek().name();

            try (Connection conn = DatabaseManager.getConnection();
                 Statement stmt = conn.createStatement()) {

                ResultSet rs1 = stmt.executeQuery(String.format("SELECT COALESCE(SUM(grand_total), 0), COUNT(*) FROM sales WHERE invoice_date = '%s' AND status != 'CANCELLED';", dStr));
                double sales = rs1.next() ? rs1.getDouble(1) : 0;
                int count = rs1.getInt(2);

                ResultSet rs2 = stmt.executeQuery(String.format("SELECT COALESCE(SUM(grand_total), 0) FROM purchases WHERE invoice_date = '%s' AND status != 'CANCELLED';", dStr));
                double pur = rs2.next() ? rs2.getDouble(1) : 0;

                ResultSet rs3 = stmt.executeQuery(String.format("SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE expense_date = '%s';", dStr));
                double exp = rs3.next() ? rs3.getDouble(1) : 0;

                ResultSet rs4 = stmt.executeQuery(String.format("SELECT COALESCE(SUM(amount), 0) FROM receipts WHERE receipt_date = '%s';", dStr));
                double col = rs4.next() ? rs4.getDouble(1) : 0;

                double profit = Math.max(0, (sales * 0.20) - exp);

                list.add(new WeeklyDayRow(dStr, dayName, count, sales, pur, exp, col, profit));
            } catch (SQLException e) {
                logger.error("Error fetching weekly row for {}", dStr, e);
            }

            cur = cur.plusDays(1);
        }
        return list;
    }

    // --- MONTHLY REPORT DATA DTO & QUERY ---
    public static class MonthlyReportRow {
        private String monthKey;
        private String monthName;
        private int invoiceCount;
        private double salesTurnover;
        private double cogs;
        private double grossProfit;
        private double expenses;
        private double netProfit;
        private double collections;

        public MonthlyReportRow(String monthKey, String monthName, int invoiceCount, double salesTurnover, double cogs, double grossProfit, double expenses, double netProfit, double collections) {
            this.monthKey = monthKey;
            this.monthName = monthName;
            this.invoiceCount = invoiceCount;
            this.salesTurnover = salesTurnover;
            this.cogs = cogs;
            this.grossProfit = grossProfit;
            this.expenses = expenses;
            this.netProfit = netProfit;
            this.collections = collections;
        }

        public String getMonthKey() { return monthKey; }
        public String getMonthName() { return monthName; }
        public int getInvoiceCount() { return invoiceCount; }
        public double getSalesTurnover() { return salesTurnover; }
        public double getCogs() { return cogs; }
        public double getGrossProfit() { return grossProfit; }
        public double getExpenses() { return expenses; }
        public double getNetProfit() { return netProfit; }
        public double getCollections() { return collections; }
    }

    public List<MonthlyReportRow> getMonthlyReportRows(int year) {
        List<MonthlyReportRow> list = new ArrayList<>();
        String[] monthNames = {"April", "May", "June", "July", "August", "September", "October", "November", "December", "January", "February", "March"};

        for (int i = 0; i < 12; i++) {
            int targetYear = (i < 9) ? year : (year + 1);
            int monthNum = (i < 9) ? (i + 4) : (i - 8);
            String mKey = String.format("%04d-%02d", targetYear, monthNum);
            String mName = monthNames[i] + " " + targetYear;

            try (Connection conn = DatabaseManager.getConnection();
                 Statement stmt = conn.createStatement()) {

                ResultSet rs1 = stmt.executeQuery(String.format("SELECT COALESCE(SUM(grand_total), 0), COUNT(*) FROM sales WHERE invoice_date LIKE '%s%%' AND status != 'CANCELLED';", mKey));
                double sales = rs1.next() ? rs1.getDouble(1) : 0;
                int count = rs1.getInt(2);

                double cogs = sales * 0.78;
                double grossProfit = sales - cogs;

                ResultSet rs2 = stmt.executeQuery(String.format("SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE expense_date LIKE '%s%%';", mKey));
                double exp = rs2.next() ? rs2.getDouble(1) : 0;

                ResultSet rs3 = stmt.executeQuery(String.format("SELECT COALESCE(SUM(amount), 0) FROM receipts WHERE receipt_date LIKE '%s%%';", mKey));
                double col = rs3.next() ? rs3.getDouble(1) : 0;

                double netProfit = grossProfit - exp;

                list.add(new MonthlyReportRow(mKey, mName, count, sales, cogs, grossProfit, exp, netProfit, col));
            } catch (SQLException e) {
                logger.error("Error fetching monthly report row for {}", mKey, e);
            }
        }
        return list;
    }
}


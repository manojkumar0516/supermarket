package com.cooldrinks.erp.repository;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.Receipt;
import com.cooldrinks.erp.model.Sale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.WeekFields;
import java.util.*;

/**
 * Queries per-customer financial activity: Day/Week/Month sales, receipts,
 * outstanding balances, and manual khata/due adjustments.
 */
public class CustomerFinanceRepository {
    private static final Logger logger = LoggerFactory.getLogger(CustomerFinanceRepository.class);

    public enum PeriodType { DAY, WEEK, MONTH }

    public static class CustomerPeriodStats {
        private int customerId;
        private int billCount;
        private double totalBilled;
        private double paidInBills;
        private double receiptsCollected;

        public int getCustomerId() { return customerId; }
        public void setCustomerId(int customerId) { this.customerId = customerId; }

        public int getBillCount() { return billCount; }
        public void setBillCount(int billCount) { this.billCount = billCount; }

        public double getTotalBilled() { return totalBilled; }
        public void setTotalBilled(double totalBilled) { this.totalBilled = totalBilled; }

        public double getPaidInBills() { return paidInBills; }
        public void setPaidInBills(double paidInBills) { this.paidInBills = paidInBills; }

        public double getReceiptsCollected() { return receiptsCollected; }
        public void setReceiptsCollected(double receiptsCollected) { this.receiptsCollected = receiptsCollected; }

        public double getTotalPaid() { return paidInBills + receiptsCollected; }
    }

    public static class PeriodBreakdownRow {
        private final String sortKey;
        private final String periodLabel;
        private int billCount;
        private double totalBilled;
        private double paidInBills;
        private double receiptsCollected;

        public PeriodBreakdownRow(String sortKey, String periodLabel) {
            this.sortKey = sortKey;
            this.periodLabel = periodLabel;
        }

        public String getSortKey() { return sortKey; }
        public String getPeriodLabel() { return periodLabel; }
        public int getBillCount() { return billCount; }
        public double getTotalBilled() { return totalBilled; }
        public double getPaidInBills() { return paidInBills; }
        public double getReceiptsCollected() { return receiptsCollected; }
        public double getTotalPaid() { return paidInBills + receiptsCollected; }
        public double getNetDueChange() { return totalBilled - getTotalPaid(); }
    }

    /**
     * Aggregates bill counts, billed amounts, and collections per customer within an optional date range.
     */
    public Map<Integer, CustomerPeriodStats> getDirectoryFinanceSummary(LocalDate fromDate, LocalDate toDate) {
        Map<Integer, CustomerPeriodStats> map = new HashMap<>();
        boolean hasRange = fromDate != null && toDate != null;

        String salesSql = hasRange
                ? "SELECT customer_id, COUNT(*) AS cnt, COALESCE(SUM(grand_total), 0) AS billed, COALESCE(SUM(paid_amount), 0) AS paid FROM sales WHERE invoice_date BETWEEN ? AND ? GROUP BY customer_id;"
                : "SELECT customer_id, COUNT(*) AS cnt, COALESCE(SUM(grand_total), 0) AS billed, COALESCE(SUM(paid_amount), 0) AS paid FROM sales GROUP BY customer_id;";

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(salesSql)) {
            if (hasRange) {
                ps.setString(1, fromDate.toString());
                ps.setString(2, toDate.toString());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int cid = rs.getInt("customer_id");
                    CustomerPeriodStats s = map.computeIfAbsent(cid, k -> new CustomerPeriodStats());
                    s.setCustomerId(cid);
                    s.setBillCount(rs.getInt("cnt"));
                    s.setTotalBilled(rs.getDouble("billed"));
                    s.setPaidInBills(rs.getDouble("paid"));
                }
            }
        } catch (SQLException e) {
            logger.error("Error loading customer sales summary", e);
        }

        String recSql = hasRange
                ? "SELECT customer_id, COALESCE(SUM(amount), 0) AS collected FROM receipts WHERE receipt_date BETWEEN ? AND ? GROUP BY customer_id;"
                : "SELECT customer_id, COALESCE(SUM(amount), 0) AS collected FROM receipts GROUP BY customer_id;";

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(recSql)) {
            if (hasRange) {
                ps.setString(1, fromDate.toString());
                ps.setString(2, toDate.toString());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int cid = rs.getInt("customer_id");
                    CustomerPeriodStats s = map.computeIfAbsent(cid, k -> new CustomerPeriodStats());
                    s.setCustomerId(cid);
                    s.setReceiptsCollected(rs.getDouble("collected"));
                }
            }
        } catch (SQLException e) {
            logger.error("Error loading customer receipts summary", e);
        }

        return map;
    }

    public List<Sale> getCustomerSales(int customerId, LocalDate fromDate, LocalDate toDate) {
        List<Sale> list = new ArrayList<>();
        boolean hasRange = fromDate != null && toDate != null;
        String sql = hasRange
                ? "SELECT * FROM sales WHERE customer_id = ? AND invoice_date BETWEEN ? AND ? ORDER BY invoice_date DESC, id DESC;"
                : "SELECT * FROM sales WHERE customer_id = ? ORDER BY invoice_date DESC, id DESC;";

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            if (hasRange) {
                ps.setString(2, fromDate.toString());
                ps.setString(3, toDate.toString());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Sale s = new Sale();
                    s.setId(rs.getInt("id"));
                    s.setInvoiceNo(rs.getString("invoice_no"));
                    s.setInvoiceDate(rs.getString("invoice_date"));
                    s.setCustomerId(rs.getInt("customer_id"));
                    s.setPaymentType(rs.getString("payment_type"));
                    s.setGrandTotal(rs.getDouble("grand_total"));
                    s.setPaidAmount(rs.getDouble("paid_amount"));
                    s.setBalanceAmount(rs.getDouble("balance_amount"));
                    s.setStatus(rs.getString("status"));
                    list.add(s);
                }
            }
        } catch (SQLException e) {
            logger.error("Error loading sales for customer {}", customerId, e);
        }
        return list;
    }

    public List<Receipt> getCustomerReceipts(int customerId) {
        List<Receipt> list = new ArrayList<>();
        String sql = "SELECT * FROM receipts WHERE customer_id = ? ORDER BY receipt_date DESC, id DESC;";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Receipt r = new Receipt();
                    r.setId(rs.getInt("id"));
                    r.setReceiptNo(rs.getString("receipt_no"));
                    r.setReceiptDate(rs.getString("receipt_date"));
                    r.setCustomerId(rs.getInt("customer_id"));
                    r.setAmount(rs.getDouble("amount"));
                    r.setPaymentMode(rs.getString("payment_mode"));
                    r.setReferenceNo(rs.getString("reference_no"));
                    r.setRemarks(rs.getString("remarks"));
                    r.setCreatedBy(rs.getString("created_by"));
                    list.add(r);
                }
            }
        } catch (SQLException e) {
            logger.error("Error loading receipts for customer {}", customerId, e);
        }
        return list;
    }

    /**
     * Groups a customer's sales and receipt collections into Day-wise, Week-wise, or Month-wise buckets.
     */
    public List<PeriodBreakdownRow> getCustomerPeriodBreakdown(int customerId, PeriodType type) {
        Map<String, PeriodBreakdownRow> buckets = new HashMap<>();
        DateTimeFormatter dayFmt = DateTimeFormatter.ofPattern("dd MMM yyyy");
        DateTimeFormatter shortDayFmt = DateTimeFormatter.ofPattern("dd MMM");
        DateTimeFormatter monthFmt = DateTimeFormatter.ofPattern("MMM yyyy");
        WeekFields wf = WeekFields.ISO;

        for (Sale s : getCustomerSales(customerId, null, null)) {
            LocalDate d = parseIsoDate(s.getInvoiceDate());
            if (d == null) continue;
            String[] keyAndLabel = formatBucket(d, type, dayFmt, shortDayFmt, monthFmt, wf);
            PeriodBreakdownRow row = buckets.computeIfAbsent(keyAndLabel[0], k -> new PeriodBreakdownRow(keyAndLabel[0], keyAndLabel[1]));
            row.billCount++;
            row.totalBilled += s.getGrandTotal();
            row.paidInBills += s.getPaidAmount();
        }

        for (Receipt r : getCustomerReceipts(customerId)) {
            LocalDate d = parseIsoDate(r.getReceiptDate());
            if (d == null) continue;
            String[] keyAndLabel = formatBucket(d, type, dayFmt, shortDayFmt, monthFmt, wf);
            PeriodBreakdownRow row = buckets.computeIfAbsent(keyAndLabel[0], k -> new PeriodBreakdownRow(keyAndLabel[0], keyAndLabel[1]));
            row.receiptsCollected += r.getAmount();
        }

        List<PeriodBreakdownRow> rows = new ArrayList<>(buckets.values());
        rows.sort((a, b) -> b.getSortKey().compareTo(a.getSortKey()));
        return rows;
    }

    private String[] formatBucket(LocalDate d, PeriodType type,
                                  DateTimeFormatter dayFmt, DateTimeFormatter shortDayFmt,
                                  DateTimeFormatter monthFmt, WeekFields wf) {
        return switch (type) {
            case DAY -> new String[]{d.toString(), d.format(dayFmt)};
            case WEEK -> {
                LocalDate start = d.with(DayOfWeek.MONDAY);
                LocalDate end = start.plusDays(6);
                int weekNum = d.get(wf.weekOfWeekBasedYear());
                int weekYear = d.get(wf.weekBasedYear());
                String key = String.format("%04d-W%02d", weekYear, weekNum);
                String label = "W" + weekNum + " (" + start.format(shortDayFmt) + " - " + end.format(shortDayFmt) + ")";
                yield new String[]{key, label};
            }
            case MONTH -> {
                String key = String.format("%04d-%02d", d.getYear(), d.getMonthValue());
                yield new String[]{key, d.format(monthFmt)};
            }
        };
    }

    private LocalDate parseIsoDate(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            String trimmed = raw.trim();
            if (trimmed.length() >= 10) trimmed = trimmed.substring(0, 10);
            return LocalDate.parse(trimmed);
        } catch (Exception e) {
            return null;
        }
    }

    public String generateNextReceiptNo() {
        String sql = "SELECT COALESCE(MAX(id), 0) + 1 FROM receipts;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) {
                return String.format("RCP-%04d", rs.getInt(1));
            }
        } catch (SQLException e) {
            logger.error("Error generating receipt number", e);
        }
        return "RCP-" + (System.currentTimeMillis() % 100000);
    }

    /**
     * Adds an old balance / credit adjustment entry directly into customer_ledger.
     */
    public boolean addLedgerAdjustment(int customerId, String date, String particular, double debitAmount, double creditAmount) {
        String vNo = "ADJ-" + (System.currentTimeMillis() % 1000000);
        String sql = """
            INSERT INTO customer_ledger (customer_id, date, particular, voucher_type, voucher_no, debit, credit, balance)
            VALUES (?, ?, ?, 'ADJUSTMENT', ?, ?, ?,
                (SELECT COALESCE(SUM(debit - credit), 0) + ? - ? FROM customer_ledger WHERE customer_id = ?));
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            ps.setString(2, date);
            ps.setString(3, particular);
            ps.setString(4, vNo);
            ps.setDouble(5, debitAmount);
            ps.setDouble(6, creditAmount);
            ps.setDouble(7, debitAmount);
            ps.setDouble(8, creditAmount);
            ps.setInt(9, customerId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error adding ledger adjustment for customer {}", customerId, e);
            return false;
        }
    }
}

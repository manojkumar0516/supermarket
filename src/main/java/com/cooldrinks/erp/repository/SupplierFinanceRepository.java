package com.cooldrinks.erp.repository;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.Payment;
import com.cooldrinks.erp.model.Purchase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.WeekFields;
import java.util.*;

/**
 * Queries per-supplier financial activity: purchases, paid amounts, payments made,
 * Day/Week/Month breakdowns, payable outstanding, and manual due adjustments.
 */
public class SupplierFinanceRepository {
    private static final Logger logger = LoggerFactory.getLogger(SupplierFinanceRepository.class);

    public enum PeriodType { DAY, WEEK, MONTH }

    public static class SupplierPeriodStats {
        private int supplierId;
        private int billCount;
        private double totalPurchased;
        private double paidInBills;
        private double paymentsMade;

        public int getSupplierId() { return supplierId; }
        public void setSupplierId(int supplierId) { this.supplierId = supplierId; }

        public int getBillCount() { return billCount; }
        public void setBillCount(int billCount) { this.billCount = billCount; }

        public double getTotalPurchased() { return totalPurchased; }
        public void setTotalPurchased(double totalPurchased) { this.totalPurchased = totalPurchased; }

        public double getPaidInBills() { return paidInBills; }
        public void setPaidInBills(double paidInBills) { this.paidInBills = paidInBills; }

        public double getPaymentsMade() { return paymentsMade; }
        public void setPaymentsMade(double paymentsMade) { this.paymentsMade = paymentsMade; }

        public double getTotalPaid() { return paidInBills + paymentsMade; }
    }

    public static class PeriodBreakdownRow {
        private final String sortKey;
        private final String periodLabel;
        private int billCount;
        private double totalPurchased;
        private double paidInBills;
        private double paymentsMade;

        public PeriodBreakdownRow(String sortKey, String periodLabel) {
            this.sortKey = sortKey;
            this.periodLabel = periodLabel;
        }

        public String getSortKey() { return sortKey; }
        public String getPeriodLabel() { return periodLabel; }
        public int getBillCount() { return billCount; }
        public double getTotalPurchased() { return totalPurchased; }
        public double getPaidInBills() { return paidInBills; }
        public double getPaymentsMade() { return paymentsMade; }
        public double getTotalPaid() { return paidInBills + paymentsMade; }
        public double getNetPayableChange() { return totalPurchased - getTotalPaid(); }
    }

    public Map<Integer, SupplierPeriodStats> getDirectoryFinanceSummary(LocalDate fromDate, LocalDate toDate) {
        Map<Integer, SupplierPeriodStats> map = new HashMap<>();
        boolean hasRange = fromDate != null && toDate != null;

        String purSql = hasRange
                ? "SELECT supplier_id, COUNT(*) AS cnt, COALESCE(SUM(grand_total), 0) AS purchased, COALESCE(SUM(paid_amount), 0) AS paid FROM purchases WHERE status != 'CANCELLED' AND invoice_date BETWEEN ? AND ? GROUP BY supplier_id;"
                : "SELECT supplier_id, COUNT(*) AS cnt, COALESCE(SUM(grand_total), 0) AS purchased, COALESCE(SUM(paid_amount), 0) AS paid FROM purchases WHERE status != 'CANCELLED' GROUP BY supplier_id;";

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(purSql)) {
            if (hasRange) {
                ps.setString(1, fromDate.toString());
                ps.setString(2, toDate.toString());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int sid = rs.getInt("supplier_id");
                    SupplierPeriodStats s = map.computeIfAbsent(sid, k -> new SupplierPeriodStats());
                    s.setSupplierId(sid);
                    s.setBillCount(rs.getInt("cnt"));
                    s.setTotalPurchased(rs.getDouble("purchased"));
                    s.setPaidInBills(rs.getDouble("paid"));
                }
            }
        } catch (SQLException e) {
            logger.error("Error loading supplier purchase summary", e);
        }

        String paySql = hasRange
                ? "SELECT supplier_id, COALESCE(SUM(amount), 0) AS paid FROM payments WHERE payment_date BETWEEN ? AND ? GROUP BY supplier_id;"
                : "SELECT supplier_id, COALESCE(SUM(amount), 0) AS paid FROM payments GROUP BY supplier_id;";

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(paySql)) {
            if (hasRange) {
                ps.setString(1, fromDate.toString());
                ps.setString(2, toDate.toString());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int sid = rs.getInt("supplier_id");
                    SupplierPeriodStats s = map.computeIfAbsent(sid, k -> new SupplierPeriodStats());
                    s.setSupplierId(sid);
                    s.setPaymentsMade(rs.getDouble("paid"));
                }
            }
        } catch (SQLException e) {
            logger.error("Error loading supplier payments summary", e);
        }

        return map;
    }

    public List<Purchase> getSupplierPurchases(int supplierId, LocalDate fromDate, LocalDate toDate) {
        List<Purchase> list = new ArrayList<>();
        boolean hasRange = fromDate != null && toDate != null;
        String sql = hasRange
                ? "SELECT * FROM purchases WHERE supplier_id = ? AND status != 'CANCELLED' AND invoice_date BETWEEN ? AND ? ORDER BY invoice_date DESC, id DESC;"
                : "SELECT * FROM purchases WHERE supplier_id = ? AND status != 'CANCELLED' ORDER BY invoice_date DESC, id DESC;";

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, supplierId);
            if (hasRange) {
                ps.setString(2, fromDate.toString());
                ps.setString(3, toDate.toString());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Purchase p = new Purchase();
                    p.setId(rs.getInt("id"));
                    p.setInvoiceNo(rs.getString("invoice_no"));
                    p.setInvoiceDate(rs.getString("invoice_date"));
                    p.setDueDate(rs.getString("due_date"));
                    p.setSupplierId(rs.getInt("supplier_id"));
                    p.setGrandTotal(rs.getDouble("grand_total"));
                    p.setPaidAmount(rs.getDouble("paid_amount"));
                    p.setBalanceAmount(rs.getDouble("balance_amount"));
                    p.setStatus(rs.getString("status"));
                    list.add(p);
                }
            }
        } catch (SQLException e) {
            logger.error("Error loading purchases for supplier {}", supplierId, e);
        }
        return list;
    }

    public List<Payment> getSupplierPayments(int supplierId) {
        List<Payment> list = new ArrayList<>();
        String sql = "SELECT * FROM payments WHERE supplier_id = ? ORDER BY payment_date DESC, id DESC;";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, supplierId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Payment p = new Payment();
                    p.setId(rs.getInt("id"));
                    p.setPaymentNo(rs.getString("payment_no"));
                    p.setPaymentDate(rs.getString("payment_date"));
                    p.setSupplierId(rs.getInt("supplier_id"));
                    p.setAmount(rs.getDouble("amount"));
                    p.setPaymentMode(rs.getString("payment_mode"));
                    p.setReferenceNo(rs.getString("reference_no"));
                    p.setRemarks(rs.getString("remarks"));
                    p.setCreatedBy(rs.getString("created_by"));
                    list.add(p);
                }
            }
        } catch (SQLException e) {
            logger.error("Error loading payments for supplier {}", supplierId, e);
        }
        return list;
    }

    public List<PeriodBreakdownRow> getSupplierPeriodBreakdown(int supplierId, PeriodType type) {
        Map<String, PeriodBreakdownRow> buckets = new HashMap<>();
        DateTimeFormatter dayFmt = DateTimeFormatter.ofPattern("dd MMM yyyy");
        DateTimeFormatter shortDayFmt = DateTimeFormatter.ofPattern("dd MMM");
        DateTimeFormatter monthFmt = DateTimeFormatter.ofPattern("MMM yyyy");
        WeekFields wf = WeekFields.ISO;

        for (Purchase p : getSupplierPurchases(supplierId, null, null)) {
            LocalDate d = parseIsoDate(p.getInvoiceDate());
            if (d == null) continue;
            String[] kl = formatBucket(d, type, dayFmt, shortDayFmt, monthFmt, wf);
            PeriodBreakdownRow row = buckets.computeIfAbsent(kl[0], k -> new PeriodBreakdownRow(kl[0], kl[1]));
            row.billCount++;
            row.totalPurchased += p.getGrandTotal();
            row.paidInBills += p.getPaidAmount();
        }

        for (Payment pay : getSupplierPayments(supplierId)) {
            LocalDate d = parseIsoDate(pay.getPaymentDate());
            if (d == null) continue;
            String[] kl = formatBucket(d, type, dayFmt, shortDayFmt, monthFmt, wf);
            PeriodBreakdownRow row = buckets.computeIfAbsent(kl[0], k -> new PeriodBreakdownRow(kl[0], kl[1]));
            row.paymentsMade += pay.getAmount();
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

    public String generateNextPaymentNo() {
        String sql = "SELECT COALESCE(MAX(id), 0) + 1 FROM payments;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) {
                return String.format("PAY-%04d", rs.getInt(1));
            }
        } catch (SQLException e) {
            logger.error("Error generating payment number", e);
        }
        return "PAY-" + (System.currentTimeMillis() % 100000);
    }

    /**
     * Adds an old payable balance (credit) or vendor discount/return credit-note adjustment (debit) into supplier_ledger.
     */
    public boolean addLedgerAdjustment(int supplierId, String date, String particular, double creditPayableAmount, double debitReduceAmount) {
        String vNo = "SADJ-" + (System.currentTimeMillis() % 1000000);
        String sql = """
            INSERT INTO supplier_ledger (supplier_id, date, particular, voucher_type, voucher_no, debit, credit, balance)
            VALUES (?, ?, ?, 'ADJUSTMENT', ?, ?, ?,
                (SELECT COALESCE(SUM(credit - debit), 0) + ? - ? FROM supplier_ledger WHERE supplier_id = ?));
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, supplierId);
            ps.setString(2, date);
            ps.setString(3, particular);
            ps.setString(4, vNo);
            ps.setDouble(5, debitReduceAmount);
            ps.setDouble(6, creditPayableAmount);
            ps.setDouble(7, creditPayableAmount);
            ps.setDouble(8, debitReduceAmount);
            ps.setInt(9, supplierId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error adding ledger adjustment for supplier {}", supplierId, e);
            return false;
        }
    }
}

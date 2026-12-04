package com.cooldrinks.erp.repository;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.Expense;
import com.cooldrinks.erp.model.LedgerEntry;
import com.cooldrinks.erp.model.Payment;
import com.cooldrinks.erp.model.Receipt;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class AccountsRepository {
    private static final Logger logger = LoggerFactory.getLogger(AccountsRepository.class);

    public boolean saveReceipt(Receipt receipt) {
        try {
            DatabaseManager.executeTransaction(conn -> {
                // 1. Insert Receipt
                String sql = "INSERT INTO receipts (receipt_no, receipt_date, customer_id, amount, payment_mode, reference_no, remarks, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?);";
                try (PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                    pstmt.setString(1, receipt.getReceiptNo());
                    pstmt.setString(2, receipt.getReceiptDate());
                    pstmt.setInt(3, receipt.getCustomerId());
                    pstmt.setDouble(4, receipt.getAmount());
                    pstmt.setString(5, receipt.getPaymentMode());
                    pstmt.setString(6, receipt.getReferenceNo());
                    pstmt.setString(7, receipt.getRemarks());
                    pstmt.setString(8, receipt.getCreatedBy());
                    pstmt.executeUpdate();
                }

                // 2. Insert Credit entry into Customer Ledger
                String sqlLedger = """
                    INSERT INTO customer_ledger (customer_id, date, particular, voucher_type, voucher_no, debit, credit, balance)
                    VALUES (?, ?, ?, 'RECEIPT', ?, 0.0, ?,
                        (SELECT COALESCE(SUM(debit - credit), 0) - ? FROM customer_ledger WHERE customer_id = ?));
                """;
                try (PreparedStatement pstmtLedger = conn.prepareStatement(sqlLedger)) {
                    pstmtLedger.setInt(1, receipt.getCustomerId());
                    pstmtLedger.setString(2, receipt.getReceiptDate());
                    pstmtLedger.setString(3, "Payment Received via " + receipt.getPaymentMode());
                    pstmtLedger.setString(4, receipt.getReceiptNo());
                    pstmtLedger.setDouble(5, receipt.getAmount());
                    pstmtLedger.setDouble(6, receipt.getAmount());
                    pstmtLedger.setInt(7, receipt.getCustomerId());
                    pstmtLedger.executeUpdate();
                }
            });
            return true;
        } catch (SQLException e) {
            logger.error("Error saving customer receipt: {}", receipt.getReceiptNo(), e);
            return false;
        }
    }

    public boolean saveSupplierPayment(Payment payment) {
        try {
            DatabaseManager.executeTransaction(conn -> {
                // 1. Insert Payment
                String sql = "INSERT INTO payments (payment_no, payment_date, supplier_id, amount, payment_mode, reference_no, remarks, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?);";
                try (PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                    pstmt.setString(1, payment.getPaymentNo());
                    pstmt.setString(2, payment.getPaymentDate());
                    pstmt.setInt(3, payment.getSupplierId());
                    pstmt.setDouble(4, payment.getAmount());
                    pstmt.setString(5, payment.getPaymentMode());
                    pstmt.setString(6, payment.getReferenceNo());
                    pstmt.setString(7, payment.getRemarks());
                    pstmt.setString(8, payment.getCreatedBy());
                    pstmt.executeUpdate();
                }

                // 2. Insert Debit entry into Supplier Ledger
                String sqlLedger = """
                    INSERT INTO supplier_ledger (supplier_id, date, particular, voucher_type, voucher_no, debit, credit, balance)
                    VALUES (?, ?, ?, 'PAYMENT', ?, ?, 0.0,
                        (SELECT COALESCE(SUM(credit - debit), 0) - ? FROM supplier_ledger WHERE supplier_id = ?));
                """;
                try (PreparedStatement pstmtLedger = conn.prepareStatement(sqlLedger)) {
                    pstmtLedger.setInt(1, payment.getSupplierId());
                    pstmtLedger.setString(2, payment.getPaymentDate());
                    pstmtLedger.setString(3, "Payment Made via " + payment.getPaymentMode());
                    pstmtLedger.setString(4, payment.getPaymentNo());
                    pstmtLedger.setDouble(5, payment.getAmount());
                    pstmtLedger.setDouble(6, payment.getAmount());
                    pstmtLedger.setInt(7, payment.getSupplierId());
                    pstmtLedger.executeUpdate();
                }
            });
            return true;
        } catch (SQLException e) {
            logger.error("Error saving supplier payment: {}", payment.getPaymentNo(), e);
            return false;
        }
    }

    public boolean saveExpense(Expense expense) {
        String sql = "INSERT INTO expenses (expense_no, expense_date, category, description, amount, payment_mode, created_by) VALUES (?, ?, ?, ?, ?, ?, ?);";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, expense.getExpenseNo());
            pstmt.setString(2, expense.getExpenseDate());
            pstmt.setString(3, expense.getCategory());
            pstmt.setString(4, expense.getDescription());
            pstmt.setDouble(5, expense.getAmount());
            pstmt.setString(6, expense.getPaymentMode());
            pstmt.setString(7, expense.getCreatedBy());
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error saving expense: {}", expense.getExpenseNo(), e);
            return false;
        }
    }

    public List<Receipt> findAllReceipts() {
        List<Receipt> list = new ArrayList<>();
        String sql = "SELECT r.*, c.name as customer_name FROM receipts r LEFT JOIN customers c ON r.customer_id = c.id ORDER BY r.id DESC;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                Receipt r = new Receipt();
                r.setId(rs.getInt("id"));
                r.setReceiptNo(rs.getString("receipt_no"));
                r.setReceiptDate(rs.getString("receipt_date"));
                r.setCustomerId(rs.getInt("customer_id"));
                r.setCustomerName(rs.getString("customer_name"));
                r.setAmount(rs.getDouble("amount"));
                r.setPaymentMode(rs.getString("payment_mode"));
                r.setReferenceNo(rs.getString("reference_no"));
                r.setRemarks(rs.getString("remarks"));
                r.setCreatedBy(rs.getString("created_by"));
                r.setCreatedAt(rs.getString("created_at"));
                list.add(r);
            }
        } catch (SQLException e) {
            logger.error("Error listing receipts", e);
        }
        return list;
    }

    public List<Expense> findAllExpenses() {
        List<Expense> list = new ArrayList<>();
        String sql = "SELECT * FROM expenses ORDER BY id DESC;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                Expense e = new Expense();
                e.setId(rs.getInt("id"));
                e.setExpenseNo(rs.getString("expense_no"));
                e.setExpenseDate(rs.getString("expense_date"));
                e.setCategory(rs.getString("category"));
                e.setDescription(rs.getString("description"));
                e.setAmount(rs.getDouble("amount"));
                e.setPaymentMode(rs.getString("payment_mode"));
                e.setCreatedBy(rs.getString("created_by"));
                e.setCreatedAt(rs.getString("created_at"));
                list.add(e);
            }
        } catch (SQLException e) {
            logger.error("Error listing expenses", e);
        }
        return list;
    }

    /** A new unique voucher number like EXP-2612031530221. */
    public static String newVoucherNo(String prefix) {
        return prefix + "-" + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyMMddHHmmssSSS"));
    }

    public List<String> findExpenseCategoryNames() {
        List<String> list = new ArrayList<>();
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT name FROM expense_categories WHERE active = 1 ORDER BY name;")) {
            while (rs.next()) list.add(rs.getString(1));
        } catch (SQLException e) {
            logger.error("Error listing expense categories", e);
        }
        return list;
    }

    /** Adds a new expense head (e.g. "Water Can") if it is not there yet. */
    public void addExpenseCategory(String name) {
        if (name == null || name.isBlank()) return;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("INSERT OR IGNORE INTO expense_categories (name) VALUES (?);")) {
            ps.setString(1, name.trim());
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.error("Error adding expense category {}", name, e);
        }
    }

    public List<Expense> findExpensesBetween(String fromDate, String toDate) {
        List<Expense> list = new ArrayList<>();
        String sql = "SELECT * FROM expenses WHERE expense_date BETWEEN ? AND ? ORDER BY expense_date DESC, id DESC;";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, fromDate);
            ps.setString(2, toDate);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Expense e = new Expense();
                    e.setId(rs.getInt("id"));
                    e.setExpenseNo(rs.getString("expense_no"));
                    e.setExpenseDate(rs.getString("expense_date"));
                    e.setCategory(rs.getString("category"));
                    e.setDescription(rs.getString("description"));
                    e.setAmount(rs.getDouble("amount"));
                    e.setPaymentMode(rs.getString("payment_mode"));
                    e.setCreatedBy(rs.getString("created_by"));
                    e.setCreatedAt(rs.getString("created_at"));
                    list.add(e);
                }
            }
        } catch (SQLException e) {
            logger.error("Error listing expenses", e);
        }
        return list;
    }

    public boolean deleteExpense(int id) {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM expenses WHERE id = ?;")) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error deleting expense {}", id, e);
            return false;
        }
    }

    /** Money the customer still has to pay (positive) or advance kept with the shop (negative). */
    public double getCustomerOutstanding(int customerId) {
        String sql = "SELECT COALESCE((SELECT SUM(debit - credit) FROM customer_ledger WHERE customer_id = c.id), c.opening_balance) FROM customers c WHERE c.id = ?;";
        return singleAmount(sql, customerId);
    }

    /** Money the shop still has to pay this supplier. */
    public double getSupplierOutstanding(int supplierId) {
        String sql = "SELECT COALESCE((SELECT SUM(credit - debit) FROM supplier_ledger WHERE supplier_id = s.id), s.opening_balance) FROM suppliers s WHERE s.id = ?;";
        return singleAmount(sql, supplierId);
    }

    private double singleAmount(String sql, int id) {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Math.round(rs.getDouble(1) * 100.0) / 100.0 : 0.0;
            }
        } catch (SQLException e) {
            logger.error("Error reading outstanding for id {}", id, e);
            return 0.0;
        }
    }

    public List<LedgerEntry> getCustomerLedger(int customerId) {
        List<LedgerEntry> list = new ArrayList<>();
        String sql = "SELECT * FROM customer_ledger WHERE customer_id = ? ORDER BY id ASC;";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, customerId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    LedgerEntry entry = new LedgerEntry();
                    entry.setId(rs.getInt("id"));
                    entry.setEntityId(rs.getInt("customer_id"));
                    entry.setDate(rs.getString("date"));
                    entry.setParticular(rs.getString("particular"));
                    entry.setVoucherType(rs.getString("voucher_type"));
                    entry.setVoucherNo(rs.getString("voucher_no"));
                    entry.setDebit(rs.getDouble("debit"));
                    entry.setCredit(rs.getDouble("credit"));
                    entry.setBalance(rs.getDouble("balance"));
                    list.add(entry);
                }
            }
        } catch (SQLException e) {
            logger.error("Error fetching customer ledger for ID: {}", customerId, e);
        }
        return list;
    }

    public List<LedgerEntry> getSupplierLedger(int supplierId) {
        List<LedgerEntry> list = new ArrayList<>();
        String sql = "SELECT * FROM supplier_ledger WHERE supplier_id = ? ORDER BY id ASC;";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, supplierId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    LedgerEntry entry = new LedgerEntry();
                    entry.setId(rs.getInt("id"));
                    entry.setEntityId(rs.getInt("supplier_id"));
                    entry.setDate(rs.getString("date"));
                    entry.setParticular(rs.getString("particular"));
                    entry.setVoucherType(rs.getString("voucher_type"));
                    entry.setVoucherNo(rs.getString("voucher_no"));
                    entry.setDebit(rs.getDouble("debit"));
                    entry.setCredit(rs.getDouble("credit"));
                    entry.setBalance(rs.getDouble("balance"));
                    list.add(entry);
                }
            }
        } catch (SQLException e) {
            logger.error("Error fetching supplier ledger for ID: {}", supplierId, e);
        }
        return list;
    }
}

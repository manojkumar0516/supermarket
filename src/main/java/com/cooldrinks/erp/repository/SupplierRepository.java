package com.cooldrinks.erp.repository;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class SupplierRepository {
    private static final Logger logger = LoggerFactory.getLogger(SupplierRepository.class);

    public List<Supplier> findAll() {
        List<Supplier> list = new ArrayList<>();
        String sql = """
            SELECT s.*,
                   COALESCE((SELECT SUM(credit - debit) FROM supplier_ledger WHERE supplier_id = s.id), s.opening_balance) as calculated_outstanding
            FROM suppliers s
            ORDER BY s.name ASC;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(mapResultSetToSupplier(rs));
            }
        } catch (SQLException e) {
            logger.error("Error listing suppliers", e);
        }
        return list;
    }

    public Optional<Supplier> findById(int id) {
        String sql = """
            SELECT s.*,
                   COALESCE((SELECT SUM(credit - debit) FROM supplier_ledger WHERE supplier_id = s.id), s.opening_balance) as calculated_outstanding
            FROM suppliers s
            WHERE s.id = ?;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToSupplier(rs));
                }
            }
        } catch (SQLException e) {
            logger.error("Error finding supplier by ID: {}", id, e);
        }
        return Optional.empty();
    }

    public boolean save(Supplier s) {
        String sql = """
            INSERT INTO suppliers (code, name, mobile, address, gstin, pan, opening_balance, credit_days, payment_terms, bank_details, active)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            pstmt.setString(1, s.getCode());
            pstmt.setString(2, s.getName());
            pstmt.setString(3, s.getMobile());
            pstmt.setString(4, s.getAddress());
            pstmt.setString(5, s.getGstin());
            pstmt.setString(6, s.getPan());
            pstmt.setDouble(7, s.getOpeningBalance());
            pstmt.setInt(8, s.getCreditDays());
            pstmt.setString(9, s.getPaymentTerms());
            pstmt.setString(10, s.getBankDetails());
            pstmt.setInt(11, s.isActive() ? 1 : 0);
            int rows = pstmt.executeUpdate();
            if (rows > 0) {
                try (ResultSet keys = pstmt.getGeneratedKeys()) {
                    if (keys.next()) {
                        s.setId(keys.getInt(1));
                    }
                }
                if (s.getOpeningBalance() > 0) {
                    insertSupplierLedgerEntry(conn, s.getId(), java.time.LocalDate.now().toString(), "Opening Balance", "OPENING", "SOP-" + s.getCode(), 0.0, s.getOpeningBalance(), s.getOpeningBalance());
                }
                return true;
            }
        } catch (SQLException e) {
            logger.error("Error saving supplier: {}", s.getName(), e);
        }
        return false;
    }

    public boolean update(Supplier s) {
        String sql = """
            UPDATE suppliers SET
                code = ?, name = ?, mobile = ?, address = ?, gstin = ?, pan = ?,
                opening_balance = ?, credit_days = ?, payment_terms = ?, bank_details = ?, active = ?
            WHERE id = ?;
        """;
        try {
            final boolean[] updated = {false};
            DatabaseManager.executeTransaction(conn -> {
                try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                    pstmt.setString(1, s.getCode());
                    pstmt.setString(2, s.getName());
                    pstmt.setString(3, s.getMobile());
                    pstmt.setString(4, s.getAddress());
                    pstmt.setString(5, s.getGstin());
                    pstmt.setString(6, s.getPan());
                    pstmt.setDouble(7, s.getOpeningBalance());
                    pstmt.setInt(8, s.getCreditDays());
                    pstmt.setString(9, s.getPaymentTerms());
                    pstmt.setString(10, s.getBankDetails());
                    pstmt.setInt(11, s.isActive() ? 1 : 0);
                    pstmt.setInt(12, s.getId());
                    updated[0] = pstmt.executeUpdate() > 0;
                }
                if (updated[0]) {
                    syncOpeningBalanceLedger(conn, s);
                }
            });
            return updated[0];
        } catch (SQLException e) {
            logger.error("Error updating supplier ID: {}", s.getId(), e);
            return false;
        }
    }

    private void syncOpeningBalanceLedger(Connection conn, Supplier s) throws SQLException {
        Integer existingId = null;
        try (PreparedStatement check = conn.prepareStatement(
                "SELECT id FROM supplier_ledger WHERE supplier_id = ? AND voucher_type = 'OPENING' LIMIT 1;")) {
            check.setInt(1, s.getId());
            try (ResultSet rs = check.executeQuery()) {
                if (rs.next()) {
                    existingId = rs.getInt("id");
                }
            }
        }
        if (s.getOpeningBalance() > 0) {
            if (existingId != null) {
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE supplier_ledger SET credit = ?, balance = ? WHERE id = ?;")) {
                    upd.setDouble(1, s.getOpeningBalance());
                    upd.setDouble(2, s.getOpeningBalance());
                    upd.setInt(3, existingId);
                    upd.executeUpdate();
                }
            } else {
                insertSupplierLedgerEntry(conn, s.getId(), java.time.LocalDate.now().toString(),
                        "Opening Balance", "OPENING", "SOP-" + s.getCode(), 0.0, s.getOpeningBalance(), s.getOpeningBalance());
            }
        } else if (existingId != null) {
            try (PreparedStatement del = conn.prepareStatement("DELETE FROM supplier_ledger WHERE id = ?;")) {
                del.setInt(1, existingId);
                del.executeUpdate();
            }
        }
    }

    public boolean delete(int id) {
        String sql = "DELETE FROM suppliers WHERE id = ?;";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error deleting supplier ID: {}", id, e);
            return false;
        }
    }

    private void insertSupplierLedgerEntry(Connection conn, int supplierId, String date, String particular, String vType, String vNo, double debit, double credit, double balance) throws SQLException {
        String sql = "INSERT INTO supplier_ledger (supplier_id, date, particular, voucher_type, voucher_no, debit, credit, balance) VALUES (?, ?, ?, ?, ?, ?, ?, ?);";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, supplierId);
            pstmt.setString(2, date);
            pstmt.setString(3, particular);
            pstmt.setString(4, vType);
            pstmt.setString(5, vNo);
            pstmt.setDouble(6, debit);
            pstmt.setDouble(7, credit);
            pstmt.setDouble(8, balance);
            pstmt.executeUpdate();
        }
    }

    private Supplier mapResultSetToSupplier(ResultSet rs) throws SQLException {
        Supplier s = new Supplier();
        s.setId(rs.getInt("id"));
        s.setCode(rs.getString("code"));
        s.setName(rs.getString("name"));
        s.setMobile(rs.getString("mobile"));
        s.setAddress(rs.getString("address"));
        s.setGstin(rs.getString("gstin"));
        s.setPan(rs.getString("pan"));
        s.setOpeningBalance(rs.getDouble("opening_balance"));
        s.setCreditDays(rs.getInt("credit_days"));
        s.setPaymentTerms(rs.getString("payment_terms"));
        s.setBankDetails(rs.getString("bank_details"));
        s.setActive(rs.getInt("active") == 1);
        s.setOutstanding(rs.getDouble("calculated_outstanding"));
        return s;
    }
}

package com.cooldrinks.erp.repository;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.CompanySettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;

public class SettingsRepository {
    private static final Logger logger = LoggerFactory.getLogger(SettingsRepository.class);

    public CompanySettings getCompanySettings() {
        String sql = "SELECT * FROM company_settings LIMIT 1;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) {
                CompanySettings c = new CompanySettings();
                c.setId(rs.getInt("id"));
                c.setCompanyName(rs.getString("company_name"));
                c.setAddress(rs.getString("address"));
                c.setCity(rs.getString("city"));
                c.setDistrict(rs.getString("district"));
                c.setState(rs.getString("state"));
                c.setPinCode(rs.getString("pin_code"));
                c.setPhone(rs.getString("phone"));
                c.setEmail(rs.getString("email"));
                c.setGstin(rs.getString("gstin"));
                c.setPan(rs.getString("pan"));
                c.setFssai(rs.getString("fssai"));
                c.setBankName(rs.getString("bank_name"));
                c.setAccountNumber(rs.getString("account_number"));
                c.setIfsc(rs.getString("ifsc"));
                c.setUpiId(rs.getString("upi_id"));
                c.setInvoicePrefix(rs.getString("invoice_prefix"));
                c.setStartingInvoiceNo(rs.getInt("starting_invoice_no"));
                c.setFinancialYear(rs.getString("financial_year"));
                c.setDefaultGstType(rs.getString("default_gst_type"));
                c.setDefaultPaymentMode(rs.getString("default_payment_mode"));
                c.setLogoPath(rs.getString("logo_path"));
                try {
                    c.setLoyaltyEnabled(rs.getInt("loyalty_enabled") == 1);
                    if (rs.getDouble("loyalty_spend_per_point") > 0) c.setLoyaltySpendPerPoint(rs.getDouble("loyalty_spend_per_point"));
                    if (rs.getDouble("loyalty_point_value") > 0) c.setLoyaltyPointValue(rs.getDouble("loyalty_point_value"));
                    c.setLoyaltyMinRedeem(rs.getInt("loyalty_min_redeem"));
                    c.setReceiptPrinter(rs.getString("receipt_printer"));
                    int w = rs.getInt("receipt_width_mm");
                    c.setReceiptWidthMm(w == 58 ? 58 : 80);
                    c.setAutoPrint(rs.getInt("auto_print") == 1);
                    c.setPrintLogo(rs.getInt("print_logo") == 1);
                    c.setMobileRequired(rs.getInt("mobile_required") == 1);
                } catch (SQLException ignored) {}
                return c;
            }
        } catch (SQLException e) {
            logger.error("Error fetching company settings", e);
        }
        return createDefaultSettings();
    }

    public boolean saveOrUpdate(CompanySettings c) {
        String sql;
        if (c.getId() > 0) {
            sql = """
                UPDATE company_settings SET
                    company_name = ?, address = ?, city = ?, district = ?, state = ?, pin_code = ?,
                    phone = ?, email = ?, gstin = ?, pan = ?, fssai = ?, bank_name = ?, account_number = ?,
                    ifsc = ?, upi_id = ?, invoice_prefix = ?, starting_invoice_no = ?, financial_year = ?,
                    default_gst_type = ?, default_payment_mode = ?, logo_path = ?,
                    loyalty_enabled = ?, loyalty_spend_per_point = ?, loyalty_point_value = ?, loyalty_min_redeem = ?,
                    receipt_printer = ?, receipt_width_mm = ?, auto_print = ?, print_logo = ?, mobile_required = ?,
                    updated_at = CURRENT_TIMESTAMP
                WHERE id = ?;
            """;
        } else {
            sql = """
                INSERT INTO company_settings (
                    company_name, address, city, district, state, pin_code, phone, email, gstin, pan, fssai,
                    bank_name, account_number, ifsc, upi_id, invoice_prefix, starting_invoice_no, financial_year,
                    default_gst_type, default_payment_mode, logo_path,
                    loyalty_enabled, loyalty_spend_per_point, loyalty_point_value, loyalty_min_redeem,
                    receipt_printer, receipt_width_mm, auto_print, print_logo, mobile_required
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
            """;
        }

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, c.getCompanyName());
            pstmt.setString(2, c.getAddress());
            pstmt.setString(3, c.getCity());
            pstmt.setString(4, c.getDistrict());
            pstmt.setString(5, c.getState());
            pstmt.setString(6, c.getPinCode());
            pstmt.setString(7, c.getPhone());
            pstmt.setString(8, c.getEmail());
            pstmt.setString(9, c.getGstin());
            pstmt.setString(10, c.getPan());
            pstmt.setString(11, c.getFssai());
            pstmt.setString(12, c.getBankName());
            pstmt.setString(13, c.getAccountNumber());
            pstmt.setString(14, c.getIfsc());
            pstmt.setString(15, c.getUpiId());
            pstmt.setString(16, c.getInvoicePrefix());
            pstmt.setInt(17, c.getStartingInvoiceNo());
            pstmt.setString(18, c.getFinancialYear());
            pstmt.setString(19, c.getDefaultGstType());
            pstmt.setString(20, c.getDefaultPaymentMode());
            pstmt.setString(21, c.getLogoPath());
            pstmt.setInt(22, c.isLoyaltyEnabled() ? 1 : 0);
            pstmt.setDouble(23, c.getLoyaltySpendPerPoint() > 0 ? c.getLoyaltySpendPerPoint() : 100.0);
            pstmt.setDouble(24, c.getLoyaltyPointValue() > 0 ? c.getLoyaltyPointValue() : 1.0);
            pstmt.setInt(25, Math.max(0, c.getLoyaltyMinRedeem()));
            pstmt.setString(26, c.getReceiptPrinter());
            pstmt.setInt(27, c.getReceiptWidthMm() == 58 ? 58 : 80);
            pstmt.setInt(28, c.isAutoPrint() ? 1 : 0);
            pstmt.setInt(29, c.isPrintLogo() ? 1 : 0);
            pstmt.setInt(30, c.isMobileRequired() ? 1 : 0);

            if (c.getId() > 0) {
                pstmt.setInt(31, c.getId());
            }

            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error saving company settings", e);
            return false;
        }
    }

    public synchronized String generateNextInvoiceNumber() {
        try (Connection conn = DatabaseManager.getConnection()) {
            return generateNextInvoiceNumber(conn);
        } catch (SQLException e) {
            logger.error("Error generating next invoice number", e);
            return "INV-" + System.currentTimeMillis();
        }
    }

    public synchronized String generateNextInvoiceNumber(Connection conn) throws SQLException {
        CompanySettings settings = getCompanySettings();
        String prefix = settings.getInvoicePrefix() != null ? settings.getInvoicePrefix() : "CD/";
        String fy = settings.getFinancialYear() != null ? settings.getFinancialYear() : "2026-27";

        String sql = "SELECT MAX(id) FROM sales;";
        int maxId = 0;
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) {
                maxId = rs.getInt(1);
            }
        }
        int candidateNo = Math.max(settings.getStartingInvoiceNo(), maxId + 1);

        String checkSql = "SELECT COUNT(*) FROM sales WHERE invoice_no = ?;";
        try (PreparedStatement checkStmt = conn.prepareStatement(checkSql)) {
            while (true) {
                String candidateInvoiceNo = String.format("%s%s/%04d", prefix, fy, candidateNo);
                checkStmt.setString(1, candidateInvoiceNo);
                try (ResultSet rs = checkStmt.executeQuery()) {
                    if (rs.next() && rs.getInt(1) == 0) {
                        return candidateInvoiceNo;
                    }
                }
                candidateNo++;
            }
        }
    }

    public synchronized String generateNextReceiptNumber(Connection conn) throws SQLException {
        String sql = "SELECT MAX(id) FROM receipts;";
        int maxId = 0;
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) {
                maxId = rs.getInt(1);
            }
        }
        return String.format("RCT-2026-%04d", maxId + 1);
    }

    private CompanySettings createDefaultSettings() {
        CompanySettings c = new CompanySettings();
        c.setCompanyName("ANNACHI SUPERMARKET");
        c.setAddress("2/89, South Street, Saluppapillayarnatham");
        c.setCity("Madurai");
        c.setPinCode("625706");
        c.setPhone("+91 7871745188");
        c.setGstin("33OCTPK5827E1Z2");
        c.setInvoicePrefix("CD/");
        c.setStartingInvoiceNo(1);
        c.setFinancialYear("2026-27");
        c.setDefaultGstType("INTRA_STATE");
        c.setDefaultPaymentMode("CASH");
        return c;
    }
}

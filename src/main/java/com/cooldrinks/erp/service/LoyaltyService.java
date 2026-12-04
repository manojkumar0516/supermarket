package com.cooldrinks.erp.service;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.Sale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Customer loyalty points.
 *
 * Rules (configurable in Settings, stored in company_settings):
 *  - Earn 1 point for every {@code spendPerPoint} rupees actually paid (default Rs.100).
 *  - Each point is worth {@code pointValue} rupees when redeemed (default Rs.1).
 *  - A customer needs at least {@code minRedeem} points before redeeming (default 100).
 *  - Walk-in customers (no mobile number) never earn or redeem.
 *
 * Redeemed points act like a payment (a voucher) against the bill, so GST on the
 * bill is unchanged. Every change is written to loyalty_transactions, and the
 * customer's balance is kept in customers.loyalty_points. All bill-related calls
 * take the caller's Connection so they commit or roll back together with the bill.
 */
public class LoyaltyService {
    private static final Logger logger = LoggerFactory.getLogger(LoyaltyService.class);

    public static final String EARN = "EARN";
    public static final String REDEEM = "REDEEM";
    public static final String REVERSAL = "REVERSAL";
    public static final String ADJUST = "ADJUST";

    public static class Rules {
        public boolean enabled = true;
        public double spendPerPoint = 100.0;
        public double pointValue = 1.0;
        public int minRedeem = 100;
    }

    public record Txn(String date, String type, int points, int balanceAfter, String invoiceNo, String remarks, String createdBy) {}

    // ------------------------------------------------------------------ rules

    public static Rules loadRules() {
        try (Connection conn = DatabaseManager.getConnection()) {
            return loadRules(conn);
        } catch (SQLException e) {
            logger.error("Error loading loyalty rules", e);
            return new Rules();
        }
    }

    public static Rules loadRules(Connection conn) throws SQLException {
        Rules r = new Rules();
        String sql = "SELECT loyalty_enabled, loyalty_spend_per_point, loyalty_point_value, loyalty_min_redeem FROM company_settings LIMIT 1;";
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            if (rs.next()) {
                r.enabled = rs.getInt(1) == 1;
                r.spendPerPoint = rs.getDouble(2) > 0 ? rs.getDouble(2) : 100.0;
                r.pointValue = rs.getDouble(3) > 0 ? rs.getDouble(3) : 1.0;
                r.minRedeem = Math.max(0, rs.getInt(4));
            }
        }
        return r;
    }

    /** Points earned for an amount actually paid (whole points only), at the general rate. */
    public static int pointsEarnedFor(double amountPaid, Rules r) {
        if (!r.enabled || amountPaid <= 0) return 0;
        return (int) Math.floor((amountPaid + 0.0001) / r.spendPerPoint);
    }

    /** General rate as "points per Rs.100" (used for items whose category has no rate of its own). */
    public static double defaultPer100(Rules r) {
        return 100.0 / r.spendPerPoint;
    }

    /** Points per Rs.100 for every product: its category's rate, or the general rate. */
    public static java.util.Map<Integer, Double> productRates(Connection conn, Rules r) throws SQLException {
        java.util.Map<Integer, Double> map = new java.util.HashMap<>();
        double def = defaultPer100(r);
        String sql = "SELECT p.id, c.points_per_100 FROM products p LEFT JOIN categories c ON p.category_id = c.id;";
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                double rate = rs.getDouble(2);
                boolean noRate = rs.wasNull(); // must be read straight after getDouble
                map.put(rs.getInt(1), noRate ? def : Math.max(0, rate));
            }
        }
        return map;
    }

    /**
     * Points for a bill, category by category: each line earns (line amount x its category rate / 100).
     * When part of the bill is paid with points, only the part paid with money earns
     * (every line is reduced in the same proportion).
     */
    public static int pointsForItems(List<com.cooldrinks.erp.model.SaleItem> items, double moneyPaid, double grandTotal,
                                     java.util.Map<Integer, Double> rates, Rules r) {
        if (!r.enabled || items == null || items.isEmpty() || moneyPaid <= 0 || grandTotal <= 0) return 0;
        double def = defaultPer100(r);
        double raw = 0;
        for (com.cooldrinks.erp.model.SaleItem it : items) {
            if ("WS".equalsIgnoreCase(it.getUnit())) continue; // wholesale-price lines do not earn points
            double rate = rates.getOrDefault(it.getProductId(), def);
            raw += it.getTotal() * rate / 100.0;
        }
        double share = Math.min(1.0, moneyPaid / grandTotal);
        return (int) Math.floor(raw * share + 0.0001);
    }

    /** Same as {@link #pointsForItems} but opens its own connection (for screens showing a preview). */
    public static int previewPoints(List<com.cooldrinks.erp.model.SaleItem> items, double moneyPaid, double grandTotal) {
        Rules r = loadRules();
        if (!r.enabled) return 0;
        try (Connection conn = DatabaseManager.getConnection()) {
            return pointsForItems(items, moneyPaid, grandTotal, productRates(conn, r), r);
        } catch (SQLException e) {
            logger.error("Error working out points preview", e);
            return pointsEarnedFor(moneyPaid, r);
        }
    }

    /** Most points that can be used on a bill: limited by balance and by the bill total. 0 if below the minimum. */
    public static int maxRedeemable(int balance, double billTotal, Rules r) {
        if (!r.enabled || balance < Math.max(1, r.minRedeem)) return 0;
        int byBill = (int) Math.floor((billTotal + 0.0001) / r.pointValue);
        return Math.max(0, Math.min(balance, byBill));
    }

    // --------------------------------------------------------------- balances

    /** Walk-in / counter customer never earns points. */
    public static boolean isEligible(Connection conn, int customerId) throws SQLException {
        String sql = "SELECT code, name, mobile FROM customers WHERE id = ?;";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return false;
                String code = rs.getString(1), name = rs.getString(2), mobile = rs.getString(3);
                if ("WALK-IN".equalsIgnoreCase(code) || "Walk-in Customer".equalsIgnoreCase(name)) return false;
                // 9999999999 was used by older versions as a placeholder for "no mobile"
                return mobile != null && !mobile.isBlank() && !"9999999999".equals(mobile.trim());
            }
        }
    }

    public static int getBalance(int customerId) {
        try (Connection conn = DatabaseManager.getConnection()) {
            return getBalance(conn, customerId);
        } catch (SQLException e) {
            logger.error("Error reading loyalty balance for customer {}", customerId, e);
            return 0;
        }
    }

    public static int getBalance(Connection conn, int customerId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT COALESCE(loyalty_points, 0) FROM customers WHERE id = ?;")) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    // ------------------------------------------------------------ bill hooks

    /**
     * Applies a saved bill: redeems the requested points (validated) and adds earned points.
     * Fills sale.pointsEarned / pointsBalance and stores the points columns on the sales row.
     */
    public static void applySale(Connection conn, Sale sale) throws SQLException {
        Rules r = loadRules(conn);
        boolean eligible = isEligible(conn, sale.getCustomerId());
        int redeem = Math.max(0, sale.getPointsRedeemed());
        double redeemValue = 0.0;

        if (redeem > 0) {
            if (!r.enabled) throw new SQLException("Loyalty points are switched off in Settings.");
            if (!eligible) throw new SQLException("Points can only be used by a customer with a mobile number.");
            int balance = getBalance(conn, sale.getCustomerId());
            if (redeem > balance) throw new SQLException("Customer has only " + balance + " points (tried to use " + redeem + ").");
            if (redeem < r.minRedeem) throw new SQLException("Minimum " + r.minRedeem + " points needed to redeem.");
            redeemValue = round2(redeem * r.pointValue);
            if (redeemValue > sale.getGrandTotal() + 0.01) throw new SQLException("Points value is more than the bill total.");
            addTxn(conn, sale.getCustomerId(), sale.getId(), sale.getInvoiceNo(), REDEEM, -redeem,
                    "Used on bill (Rs." + String.format("%.2f", redeemValue) + " off)", sale.getCreatedBy());
        }

        // Lines sold at the wholesale (B2B) price already have a lower price, so they do not earn points.
        int earned = eligible
                ? pointsForItems(sale.getItems(), sale.getGrandTotal() - redeemValue, sale.getGrandTotal(), productRates(conn, r), r)
                : 0;
        if (earned > 0) {
            addTxn(conn, sale.getCustomerId(), sale.getId(), sale.getInvoiceNo(), EARN, earned,
                    "Earned on bill", sale.getCreatedBy());
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE sales SET points_redeemed = ?, points_value = ?, points_earned = ? WHERE id = ?;")) {
            ps.setInt(1, redeem);
            ps.setDouble(2, redeemValue);
            ps.setInt(3, earned);
            ps.setInt(4, sale.getId());
            ps.executeUpdate();
        }
        sale.setPointsValue(redeemValue);
        sale.setPointsEarned(earned);
        sale.setPointsBalance(eligible ? getBalance(conn, sale.getCustomerId()) : 0);
    }

    /** Undoes all points a bill gave or used (used when a bill is edited or deleted). */
    public static void reverseSale(Connection conn, int saleId, String invoiceNo, String user) throws SQLException {
        List<int[]> nets = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT customer_id, SUM(points) FROM loyalty_transactions WHERE sale_id = ? GROUP BY customer_id;")) {
            ps.setInt(1, saleId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) nets.add(new int[]{rs.getInt(1), rs.getInt(2)});
            }
        }
        for (int[] n : nets) {
            if (n[1] != 0) {
                addTxn(conn, n[0], saleId, invoiceNo, REVERSAL, -n[1], "Bill changed / deleted", user);
            }
        }
    }

    // ------------------------------------------------------- manual + history

    /** Manual correction by the shop (positive adds, negative removes). */
    public static boolean adjust(int customerId, int points, String remarks, String user) {
        if (points == 0) return false;
        try {
            DatabaseManager.executeTransaction(conn -> {
                int balance = getBalance(conn, customerId);
                if (balance + points < 0) throw new SQLException("Balance cannot go below zero (has " + balance + ").");
                addTxn(conn, customerId, null, null, ADJUST, points, remarks, user);
            });
            return true;
        } catch (SQLException e) {
            logger.error("Error adjusting loyalty points for customer {}", customerId, e);
            return false;
        }
    }

    public static List<Txn> history(int customerId) {
        List<Txn> list = new ArrayList<>();
        String sql = """
            SELECT txn_date, txn_type, points, balance_after, invoice_no, remarks, created_by
            FROM loyalty_transactions WHERE customer_id = ? ORDER BY id DESC;
        """;
        try (Connection conn = DatabaseManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new Txn(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getInt(4),
                            rs.getString(5), rs.getString(6), rs.getString(7)));
                }
            }
        } catch (SQLException e) {
            logger.error("Error loading loyalty history for customer {}", customerId, e);
        }
        return list;
    }

    // --------------------------------------------------------------- helpers

    private static void addTxn(Connection conn, int customerId, Integer saleId, String invoiceNo, String type,
                               int points, String remarks, String user) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE customers SET loyalty_points = COALESCE(loyalty_points, 0) + ? WHERE id = ?;")) {
            ps.setInt(1, points);
            ps.setInt(2, customerId);
            ps.executeUpdate();
        }
        int balanceAfter = getBalance(conn, customerId);
        try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO loyalty_transactions (customer_id, sale_id, invoice_no, txn_date, txn_type, points, balance_after, remarks, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?);
            """)) {
            ps.setInt(1, customerId);
            if (saleId != null) ps.setInt(2, saleId); else ps.setNull(2, Types.INTEGER);
            ps.setString(3, invoiceNo);
            ps.setString(4, LocalDate.now().toString());
            ps.setString(5, type);
            ps.setInt(6, points);
            ps.setInt(7, balanceAfter);
            ps.setString(8, remarks);
            ps.setString(9, user);
            ps.executeUpdate();
        }
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}

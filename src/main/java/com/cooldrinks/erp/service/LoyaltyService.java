package com.cooldrinks.erp.service;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.Sale;
import com.cooldrinks.erp.model.SaleItem;
import com.cooldrinks.erp.utils.MobileUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/**
 * Customer loyalty points (Category-wise points on Rs.100+ bills).
 *
 * Rules (configurable in Manage Categories & Settings):
 *  - Each category has configured points (default 1 point if unset).
 *  - When a customer's bill reaches at least {@code spendPerPoint} (default Rs.100),
 *    each distinct non-wholesale category in the bill awards its configured points once,
 *    summed across all categories on the bill.
 *  - Bills below Rs.100 earn 0 points.
 *  - Only customers with a valid 10-digit mobile number earn, accumulate, and redeem points.
 *  - Every earn/redeem/reversal is recorded in {@code loyalty_transactions} and added to
 *    {@code customers.loyalty_points}.
 */
public class LoyaltyService {
    private static final Logger logger = LoggerFactory.getLogger(LoyaltyService.class);

    public static final String EARN = "EARN";
    public static final String REDEEM = "REDEEM";
    public static final String REVERSAL = "REVERSAL";
    public static final String ADJUST = "ADJUST";

    public static class Rules {
        public boolean enabled = true;
        public double spendPerPoint = 100.0; // Minimum bill amount (default Rs.100) to earn category points
        public double pointValue = 1.0;
        public int minRedeem = 100;
    }

    public record Txn(String date, String type, int points, int balanceAfter, String invoiceNo, String remarks, String createdBy) {}

    public record CategoryPoint(int categoryId, String categoryName, int points) {}

    public record BillPointsBreakdown(
            List<CategoryPoint> categories,
            int potentialPoints,
            int awardedPoints,
            boolean thresholdMet,
            double minBillAmount
    ) {
        public String formatCategories() {
            if (categories == null || categories.isEmpty()) return "";
            StringBuilder sb = new StringBuilder();
            for (CategoryPoint cp : categories) {
                if (cp.points() <= 0) continue;
                if (sb.length() > 0) sb.append(", ");
                sb.append(cp.categoryName()).append(" +").append(cp.points());
            }
            return sb.toString();
        }
    }

    private record ProductCategoryInfo(int categoryId, String categoryName, Double ratePer100) {}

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

    public static int pointsEarnedFor(double amountPaid, Rules r) {
        if (!r.enabled || amountPaid <= 0) return 0;
        return (int) Math.floor((amountPaid + 0.0001) / r.spendPerPoint);
    }

    public static double defaultPer100(Rules r) {
        return r.spendPerPoint > 0 ? 100.0 / r.spendPerPoint : 1.0;
    }

    /** Points configured per product (from its category, or 1 if unset). */
    public static Map<Integer, Double> productRates(Connection conn, Rules r) throws SQLException {
        Map<Integer, Double> map = new HashMap<>();
        String sql = "SELECT p.id, c.points_per_100 FROM products p LEFT JOIN categories c ON p.category_id = c.id;";
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                double rate = rs.getDouble(2);
                boolean noRate = rs.wasNull();
                map.put(rs.getInt(1), noRate ? 1.0 : Math.max(0, rate));
            }
        }
        return map;
    }

    private static Map<Integer, ProductCategoryInfo> loadProductCategories(Connection conn) throws SQLException {
        Map<Integer, ProductCategoryInfo> map = new HashMap<>();
        String sql = """
            SELECT p.id, COALESCE(p.category_id, 0) AS cid, COALESCE(c.name, 'General') AS cname, c.points_per_100
            FROM products p
            LEFT JOIN categories c ON p.category_id = c.id;
        """;
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                double raw = rs.getDouble(4);
                Double pts = rs.wasNull() ? null : Math.max(0.0, raw);
                map.put(rs.getInt(1), new ProductCategoryInfo(rs.getInt(2), rs.getString(3), pts));
            }
        }
        return map;
    }

    /**
     * Category-wise loyalty points for a bill, as the shop asked: each category has its own
     * "points for every Rs.100 spent" (Settings > Loyalty Points / Manage Categories; empty = 1).
     * A category earns (amount spent in that category x its rate / 100). Lines sold at the wholesale
     * price (WS) earn nothing. When part of the bill is paid with points, only the part paid with
     * money earns (all categories reduced in the same proportion). Whole points only.
     */
    public static BillPointsBreakdown breakdownForItems(Connection conn, List<SaleItem> items,
                                                        double moneyPaid, double grandTotal, Rules r) throws SQLException {
        if (!r.enabled || items == null || items.isEmpty() || grandTotal <= 0) {
            return new BillPointsBreakdown(List.of(), 0, 0, false, 100.0);
        }

        Map<Integer, ProductCategoryInfo> prodCats = loadProductCategories(conn);
        Map<String, double[]> spent = new LinkedHashMap<>();      // key -> {amount, rate}
        Map<String, String[]> names = new LinkedHashMap<>();      // key -> {id, name}

        for (SaleItem it : items) {
            if ("WS".equalsIgnoreCase(it.getUnit()) || it.getTotal() <= 0) continue;
            ProductCategoryInfo info = prodCats.get(it.getProductId());
            int cid = info != null ? info.categoryId() : 0;
            String cname = info != null && info.categoryName() != null && !info.categoryName().isBlank()
                    ? info.categoryName().trim() : "General";
            double rate = (info != null && info.ratePer100() != null) ? info.ratePer100() : defaultPer100(r);
            String key = cid > 0 ? "id:" + cid : "name:" + cname.toLowerCase();
            spent.computeIfAbsent(key, k -> new double[]{0, rate})[0] += it.getTotal();
            names.putIfAbsent(key, new String[]{String.valueOf(cid), cname});
        }

        double share = Math.max(0, Math.min(1.0, moneyPaid / grandTotal));
        List<CategoryPoint> list = new ArrayList<>();
        double raw = 0;
        for (var en : spent.entrySet()) {
            double catRaw = en.getValue()[0] * en.getValue()[1] / 100.0;
            raw += catRaw;
            String[] n = names.get(en.getKey());
            list.add(new CategoryPoint(Integer.parseInt(n[0]), n[1], (int) Math.floor(catRaw * share + 0.0001)));
        }
        int potential = (int) Math.floor(raw + 0.0001);
        int awarded = (int) Math.floor(raw * share + 0.0001);
        return new BillPointsBreakdown(list, potential, awarded, awarded > 0, 100.0);
    }
    public static int pointsForItems(List<SaleItem> items, double moneyPaid, double grandTotal,
                                     Map<Integer, Double> rates, Rules r) {
        if (!r.enabled || items == null || items.isEmpty()) return 0;
        try (Connection conn = DatabaseManager.getConnection()) {
            return breakdownForItems(conn, items, moneyPaid, grandTotal, r).awardedPoints();
        } catch (SQLException e) {
            logger.error("Error computing category points", e);
            return 0;
        }
    }

    public static BillPointsBreakdown previewBreakdown(List<SaleItem> items, double moneyPaid, double grandTotal) {
        Rules r = loadRules();
        if (!r.enabled) {
            return new BillPointsBreakdown(List.of(), 0, 0, false, r.spendPerPoint);
        }
        try (Connection conn = DatabaseManager.getConnection()) {
            return breakdownForItems(conn, items, moneyPaid, grandTotal, r);
        } catch (SQLException e) {
            logger.error("Error previewing category points breakdown", e);
            return new BillPointsBreakdown(List.of(), 0, 0, false, r.spendPerPoint);
        }
    }

    public static BillPointsBreakdown breakdownForSale(Sale sale) {
        if (sale == null) return new BillPointsBreakdown(List.of(), 0, 0, false, 100.0);
        double moneyPaid = Math.max(0.0, sale.getGrandTotal() - sale.getPointsValue());
        return previewBreakdown(sale.getItems(), moneyPaid, sale.getGrandTotal());
    }

    /** Same as {@link #breakdownForItems} for quick callers needing just the total awarded integer. */
    public static int previewPoints(List<SaleItem> items, double moneyPaid, double grandTotal) {
        return previewBreakdown(items, moneyPaid, grandTotal).awardedPoints();
    }

    /** Most points that can be used on a bill: limited by balance and by the bill total. */
    public static int maxRedeemable(int balance, double billTotal, Rules r) {
        if (!r.enabled || balance <= 0 || r.pointValue <= 0) return 0;
        int byBill = (int) Math.floor((billTotal + 0.0001) / r.pointValue);
        return Math.max(0, Math.min(balance, byBill));
    }

    // --------------------------------------------------------------- balances

    /** Walk-in / counter customers without a 10-digit mobile never earn or carry points. */
    public static boolean isEligible(Connection conn, int customerId) throws SQLException {
        String sql = "SELECT code, name, mobile FROM customers WHERE id = ?;";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return false;
                String code = rs.getString(1), name = rs.getString(2), mobile = rs.getString(3);
                if ("WALK-IN".equalsIgnoreCase(code) || "Walk-in Customer".equalsIgnoreCase(name)) return false;
                String clean = MobileUtils.clean(mobile);
                return clean.length() == 10 && !"9999999999".equals(clean);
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

    /** Previous points balance right before the given sale's redeem/earn transactions were applied. */
    public static int previousBalanceForSale(int customerId, int saleId, int pointsEarned, int pointsRedeemed) {
        if (customerId <= 0) return 0;
        if (saleId > 0) {
            String sql = """
                SELECT points, balance_after FROM loyalty_transactions
                WHERE customer_id = ? AND sale_id = ? AND txn_type != 'REVERSAL'
                ORDER BY id ASC LIMIT 1;
            """;
            try (Connection conn = DatabaseManager.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, customerId);
                ps.setInt(2, saleId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return Math.max(0, rs.getInt("balance_after") - rs.getInt("points"));
                    }
                }
            } catch (SQLException e) {
                logger.debug("Fallback calculating previous balance for sale {}", saleId, e);
            }
        }
        int current = getBalance(customerId);
        return Math.max(0, current - pointsEarned + pointsRedeemed);
    }

    // ------------------------------------------------------------ bill hooks

    /**
     * Applies a saved bill: redeems the requested points (validated) and adds earned category points.
     * Fills sale.pointsEarned / pointsBalance and stores the points columns on the sales row.
     */
    public static void applySale(Connection conn, Sale sale) throws SQLException {
        if ("WHOLESALE".equalsIgnoreCase(sale.getPriceType())) {
            sale.setPointsRedeemed(0);
            sale.setPointsValue(0);
            sale.setPointsEarned(0);
            sale.setPointsBalance(sale.getCustomerId() > 0 ? getBalance(conn, sale.getCustomerId()) : 0);
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE sales SET points_redeemed = 0, points_value = 0, points_earned = 0 WHERE id = ?;")) {
                ps.setInt(1, sale.getId());
                ps.executeUpdate();
            }
            return;
        }
        Rules r = loadRules(conn);
        boolean eligible = isEligible(conn, sale.getCustomerId());
        int redeem = Math.max(0, sale.getPointsRedeemed());
        double redeemValue = 0.0;

        if (redeem > 0) {
            if (!r.enabled) throw new SQLException("Loyalty points are switched off in Settings.");
            if (!eligible) throw new SQLException("Points can only be used by a customer with a 10-digit mobile number.");
            int balance = getBalance(conn, sale.getCustomerId());
            if (redeem > balance) throw new SQLException("Customer has only " + balance + " points (tried to use " + redeem + ").");
            redeemValue = round2(redeem * r.pointValue);
            if (redeemValue > sale.getGrandTotal() + 0.01) throw new SQLException("Points value is more than the bill total.");
            addTxn(conn, sale.getCustomerId(), sale.getId(), sale.getInvoiceNo(), REDEEM, -redeem,
                    "Used on bill (Rs." + String.format("%.2f", redeemValue) + " off)", sale.getCreatedBy());
        }

        BillPointsBreakdown bd = breakdownForItems(conn, sale.getItems(), sale.getGrandTotal() - redeemValue, sale.getGrandTotal(), r);
        int earned = eligible ? bd.awardedPoints() : 0;
        if (earned > 0) {
            String catDetail = bd.formatCategories();
            String remark = catDetail.isEmpty() ? "Earned on bill" : "Earned (" + catDetail + ")";
            addTxn(conn, sale.getCustomerId(), sale.getId(), sale.getInvoiceNo(), EARN, earned,
                    remark, sale.getCreatedBy());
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

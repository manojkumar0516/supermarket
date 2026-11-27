package com.cooldrinks.erp.repository;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.VanLoad;
import com.cooldrinks.erp.model.VanLoadItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class VanLoadRepository {
    private static final Logger logger = LoggerFactory.getLogger(VanLoadRepository.class);
    private final ProductRepository productRepository = new ProductRepository();

    public String generateNextLoadNo() {
        String sql = "SELECT COUNT(*) FROM van_loads;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            int count = rs.next() ? rs.getInt(1) : 0;
            return "VAN/2026-27/" + String.format("%04d", count + 1);
        } catch (SQLException e) {
            logger.error("Error generating load no", e);
            return "VAN/2026-27/0001";
        }
    }

    public boolean saveVanLoadInTransaction(VanLoad load) {
        try {
            DatabaseManager.executeTransaction(conn -> {
                String sqlLoad = """
                    INSERT INTO van_loads (
                        load_no, load_date, vehicle_id, vehicle_no, route_id, route_name,
                        salesman_id, salesman_name, status, total_loaded_qty, remarks, created_by
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'ON_ROUTE', ?, ?, ?);
                """;
                try (PreparedStatement pstmt = conn.prepareStatement(sqlLoad, Statement.RETURN_GENERATED_KEYS)) {
                    pstmt.setString(1, load.getLoadNo());
                    pstmt.setString(2, load.getLoadDate());
                    if (load.getVehicleId() != null) pstmt.setInt(3, load.getVehicleId()); else pstmt.setNull(3, Types.INTEGER);
                    pstmt.setString(4, load.getVehicleNo());
                    if (load.getRouteId() != null) pstmt.setInt(5, load.getRouteId()); else pstmt.setNull(5, Types.INTEGER);
                    pstmt.setString(6, load.getRouteName());
                    if (load.getSalesmanId() != null) pstmt.setInt(7, load.getSalesmanId()); else pstmt.setNull(7, Types.INTEGER);
                    pstmt.setString(8, load.getSalesmanName());
                    pstmt.setInt(9, load.getTotalLoadedQty());
                    pstmt.setString(10, load.getRemarks());
                    pstmt.setString(11, load.getCreatedBy());
                    pstmt.executeUpdate();

                    try (ResultSet keys = pstmt.getGeneratedKeys()) {
                        if (keys.next()) {
                            load.setId(keys.getInt(1));
                        }
                    }
                }

                String sqlItem = """
                    INSERT INTO van_load_items (van_load_id, product_id, product_name, unit, loaded_qty)
                    VALUES (?, ?, ?, ?, ?);
                """;
                try (PreparedStatement pstmtItem = conn.prepareStatement(sqlItem)) {
                    for (VanLoadItem item : load.getItems()) {
                        pstmtItem.setInt(1, load.getId());
                        pstmtItem.setInt(2, item.getProductId());
                        pstmtItem.setString(3, item.getProductName());
                        pstmtItem.setString(4, item.getUnit());
                        pstmtItem.setInt(5, item.getLoadedQty());
                        pstmtItem.executeUpdate();

                        // Deduct loaded stock from main godown
                        productRepository.updateStock(conn, item.getProductId(), -item.getLoadedQty());
                    }
                }
            });
            return true;
        } catch (Exception e) {
            logger.error("Error saving van load transaction", e);
            return false;
        }
    }

    public boolean settleVanLoadInTransaction(VanLoad load) {
        try {
            DatabaseManager.executeTransaction(conn -> {
                String sqlLoad = """
                    UPDATE van_loads SET
                        status = 'SETTLED',
                        total_sold_qty = ?,
                        total_returned_qty = ?,
                        total_damaged_qty = ?,
                        cash_collected = ?,
                        remarks = ?,
                        settled_at = ?
                    WHERE id = ?;
                """;
                try (PreparedStatement pstmt = conn.prepareStatement(sqlLoad)) {
                    pstmt.setInt(1, load.getTotalSoldQty());
                    pstmt.setInt(2, load.getTotalReturnedQty());
                    pstmt.setInt(3, load.getTotalDamagedQty());
                    pstmt.setDouble(4, load.getCashCollected());
                    pstmt.setString(5, load.getRemarks());
                    pstmt.setString(6, LocalDateTime.now().toString());
                    pstmt.setInt(7, load.getId());
                    pstmt.executeUpdate();
                }

                String sqlItem = """
                    UPDATE van_load_items SET
                        sold_qty = ?,
                        returned_qty = ?,
                        damaged_qty = ?
                    WHERE van_load_id = ? AND product_id = ?;
                """;
                try (PreparedStatement pstmtItem = conn.prepareStatement(sqlItem)) {
                    for (VanLoadItem item : load.getItems()) {
                        pstmtItem.setInt(1, item.getSoldQty());
                        pstmtItem.setInt(2, item.getReturnedQty());
                        pstmtItem.setInt(3, item.getDamagedQty());
                        pstmtItem.setInt(4, load.getId());
                        pstmtItem.setInt(5, item.getProductId());
                        pstmtItem.executeUpdate();

                        // RE-ADD returned unsold stock back into Main Godown!
                        if (item.getReturnedQty() > 0) {
                            productRepository.updateStock(conn, item.getProductId(), item.getReturnedQty());
                        }
                    }
                }
            });
            return true;
        } catch (Exception e) {
            logger.error("Error settling van load transaction", e);
            return false;
        }
    }

    public List<VanLoad> findAll() {
        List<VanLoad> list = new ArrayList<>();
        String sql = "SELECT * FROM van_loads ORDER BY id DESC;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                VanLoad vl = mapResultSetToVanLoad(rs);
                vl.setItems(findItemsForVanLoad(vl.getId()));
                list.add(vl);
            }
        } catch (SQLException e) {
            logger.error("Error finding van loads", e);
        }
        return list;
    }

    public List<VanLoad> findActiveLoads() {
        List<VanLoad> list = new ArrayList<>();
        String sql = "SELECT * FROM van_loads WHERE status = 'ON_ROUTE' ORDER BY id DESC;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                VanLoad vl = mapResultSetToVanLoad(rs);
                vl.setItems(findItemsForVanLoad(vl.getId()));
                list.add(vl);
            }
        } catch (SQLException e) {
            logger.error("Error finding active van loads", e);
        }
        return list;
    }

    public Map<Integer, Integer> calculateSoldQtyByProduct(Integer routeId, String loadDate) {
        Map<Integer, Integer> map = new HashMap<>();
        String sql = """
            SELECT si.product_id, SUM(si.qty) as total_sold
            FROM sale_items si
            JOIN sales s ON si.sale_id = s.id
            WHERE s.invoice_date = ? AND (s.status IS NULL OR s.status != 'CANCELLED')
        """;
        if (routeId != null && routeId > 0) {
            sql += " AND s.route_id = " + routeId;
        }
        sql += " GROUP BY si.product_id;";

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, loadDate);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    map.put(rs.getInt("product_id"), rs.getInt("total_sold"));
                }
            }
        } catch (SQLException e) {
            logger.error("Error calculating sold qty for route and date", e);
        }
        return map;
    }

    public List<VanLoadItem> findItemsForVanLoad(int vanLoadId) {
        List<VanLoadItem> items = new ArrayList<>();
        String sql = "SELECT * FROM van_load_items WHERE van_load_id = ?;";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, vanLoadId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    VanLoadItem item = new VanLoadItem();
                    item.setId(rs.getInt("id"));
                    item.setVanLoadId(rs.getInt("van_load_id"));
                    item.setProductId(rs.getInt("product_id"));
                    item.setProductName(rs.getString("product_name"));
                    item.setUnit(rs.getString("unit"));
                    item.setLoadedQty(rs.getInt("loaded_qty"));
                    item.setSoldQty(rs.getInt("sold_qty"));
                    item.setReturnedQty(rs.getInt("returned_qty"));
                    item.setDamagedQty(rs.getInt("damaged_qty"));
                    items.add(item);
                }
            }
        } catch (SQLException e) {
            logger.error("Error finding van load items", e);
        }
        return items;
    }

    private VanLoad mapResultSetToVanLoad(ResultSet rs) throws SQLException {
        VanLoad vl = new VanLoad();
        vl.setId(rs.getInt("id"));
        vl.setLoadNo(rs.getString("load_no"));
        vl.setLoadDate(rs.getString("load_date"));
        vl.setVehicleId(rs.getObject("vehicle_id") != null ? rs.getInt("vehicle_id") : null);
        vl.setVehicleNo(rs.getString("vehicle_no"));
        vl.setRouteId(rs.getObject("route_id") != null ? rs.getInt("route_id") : null);
        vl.setRouteName(rs.getString("route_name"));
        vl.setSalesmanId(rs.getObject("salesman_id") != null ? rs.getInt("salesman_id") : null);
        vl.setSalesmanName(rs.getString("salesman_name"));
        vl.setStatus(rs.getString("status"));
        vl.setTotalLoadedQty(rs.getInt("total_loaded_qty"));
        vl.setTotalSoldQty(rs.getInt("total_sold_qty"));
        vl.setTotalReturnedQty(rs.getInt("total_returned_qty"));
        vl.setTotalDamagedQty(rs.getInt("total_damaged_qty"));
        vl.setCashCollected(rs.getDouble("cash_collected"));
        vl.setRemarks(rs.getString("remarks"));
        vl.setCreatedBy(rs.getString("created_by"));
        vl.setCreatedAt(rs.getString("created_at"));
        vl.setSettledAt(rs.getString("settled_at"));
        return vl;
    }
}

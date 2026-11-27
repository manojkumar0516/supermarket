package com.cooldrinks.erp.repository;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class RouteRepository {
    private static final Logger logger = LoggerFactory.getLogger(RouteRepository.class);

    // Routes
    public List<Route> findAllRoutes() {
        List<Route> list = new ArrayList<>();
        String sql = "SELECT r.*, s.name as salesman_name, v.vehicle_number as vehicle_no FROM routes r LEFT JOIN salesmen s ON r.salesman_id = s.id LEFT JOIN vehicles v ON r.vehicle_id = v.id ORDER BY r.name ASC;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                Route r = new Route();
                r.setId(rs.getInt("id"));
                r.setName(rs.getString("name"));
                r.setArea(rs.getString("area"));
                int sId = rs.getInt("salesman_id"); if (!rs.wasNull()) r.setSalesmanId(sId);
                r.setSalesmanName(rs.getString("salesman_name"));
                int vId = rs.getInt("vehicle_id"); if (!rs.wasNull()) r.setVehicleId(vId);
                r.setVehicleNo(rs.getString("vehicle_no"));
                r.setActive(rs.getInt("active") == 1);
                list.add(r);
            }
        } catch (SQLException e) {
            logger.error("Error listing routes", e);
        }
        return list;
    }

    public boolean saveRoute(Route r) {
        String sql = "INSERT INTO routes (name, area, salesman_id, vehicle_id, active) VALUES (?, ?, ?, ?, ?);";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, r.getName());
            pstmt.setString(2, r.getArea());
            if (r.getSalesmanId() != null) pstmt.setInt(3, r.getSalesmanId()); else pstmt.setNull(3, Types.INTEGER);
            if (r.getVehicleId() != null) pstmt.setInt(4, r.getVehicleId()); else pstmt.setNull(4, Types.INTEGER);
            pstmt.setInt(5, r.isActive() ? 1 : 0);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error saving route", e);
            return false;
        }
    }

    // Salesmen
    public List<Salesman> findAllSalesmen() {
        List<Salesman> list = new ArrayList<>();
        String sql = "SELECT s.*, r.name as route_name FROM salesmen s LEFT JOIN routes r ON s.route_id = r.id ORDER BY s.name ASC;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                Salesman sm = new Salesman();
                sm.setId(rs.getInt("id"));
                sm.setName(rs.getString("name"));
                sm.setMobile(rs.getString("mobile"));
                sm.setAddress(rs.getString("address"));
                int rId = rs.getInt("route_id"); if (!rs.wasNull()) sm.setRouteId(rId);
                sm.setRouteName(rs.getString("route_name"));
                sm.setCommissionPercent(rs.getDouble("commission_percent"));
                sm.setActive(rs.getInt("active") == 1);
                list.add(sm);
            }
        } catch (SQLException e) {
            logger.error("Error listing salesmen", e);
        }
        return list;
    }

    public boolean saveSalesman(Salesman s) {
        String sql = "INSERT INTO salesmen (name, mobile, address, route_id, commission_percent, active) VALUES (?, ?, ?, ?, ?, ?);";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, s.getName());
            pstmt.setString(2, s.getMobile());
            pstmt.setString(3, s.getAddress());
            if (s.getRouteId() != null) pstmt.setInt(4, s.getRouteId()); else pstmt.setNull(4, Types.INTEGER);
            pstmt.setDouble(5, s.getCommissionPercent());
            pstmt.setInt(6, s.isActive() ? 1 : 0);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error saving salesman", e);
            return false;
        }
    }

    // Vehicles
    public List<Vehicle> findAllVehicles() {
        List<Vehicle> list = new ArrayList<>();
        String sql = "SELECT v.*, r.name as route_name FROM vehicles v LEFT JOIN routes r ON v.route_id = r.id ORDER BY v.vehicle_number ASC;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                Vehicle v = new Vehicle();
                v.setId(rs.getInt("id"));
                v.setVehicleNumber(rs.getString("vehicle_number"));
                v.setVehicleType(rs.getString("vehicle_type"));
                v.setDriverName(rs.getString("driver_name"));
                v.setDriverMobile(rs.getString("driver_mobile"));
                v.setCapacity(rs.getString("capacity"));
                int rId = rs.getInt("route_id"); if (!rs.wasNull()) v.setRouteId(rId);
                v.setRouteName(rs.getString("route_name"));
                v.setActive(rs.getInt("active") == 1);
                list.add(v);
            }
        } catch (SQLException e) {
            logger.error("Error listing vehicles", e);
        }
        return list;
    }

    public boolean saveVehicle(Vehicle v) {
        String sql = "INSERT INTO vehicles (vehicle_number, vehicle_type, driver_name, driver_mobile, capacity, route_id, active) VALUES (?, ?, ?, ?, ?, ?, ?);";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, v.getVehicleNumber());
            pstmt.setString(2, v.getVehicleType());
            pstmt.setString(3, v.getDriverName());
            pstmt.setString(4, v.getDriverMobile());
            pstmt.setString(5, v.getCapacity());
            if (v.getRouteId() != null) pstmt.setInt(6, v.getRouteId()); else pstmt.setNull(6, Types.INTEGER);
            pstmt.setInt(7, v.isActive() ? 1 : 0);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error saving vehicle", e);
            return false;
        }
    }

    // Delivery Challans
    public List<DeliveryChallan> findAllDeliveryChallans() {
        List<DeliveryChallan> list = new ArrayList<>();
        String sql = "SELECT dc.*, c.name as customer_name, sm.name as salesman_name, v.vehicle_number as vehicle_no FROM delivery_challans dc LEFT JOIN customers c ON dc.customer_id = c.id LEFT JOIN salesmen sm ON dc.salesman_id = sm.id LEFT JOIN vehicles v ON dc.vehicle_id = v.id ORDER BY dc.id DESC;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                DeliveryChallan dc = new DeliveryChallan();
                dc.setId(rs.getInt("id"));
                dc.setChallanNo(rs.getString("challan_no"));
                dc.setDate(rs.getString("date"));
                dc.setCustomerId(rs.getInt("customer_id"));
                dc.setCustomerName(rs.getString("customer_name"));
                int smId = rs.getInt("salesman_id"); if (!rs.wasNull()) dc.setSalesmanId(smId);
                dc.setSalesmanName(rs.getString("salesman_name"));
                int vId = rs.getInt("vehicle_id"); if (!rs.wasNull()) dc.setVehicleId(vId);
                dc.setVehicleNo(rs.getString("vehicle_no"));
                dc.setStatus(rs.getString("status"));
                dc.setConvertedInvoiceNo(rs.getString("converted_invoice_no"));
                dc.setCreatedBy(rs.getString("created_by"));
                dc.setCreatedAt(rs.getString("created_at"));
                list.add(dc);
            }
        } catch (SQLException e) {
            logger.error("Error listing delivery challans", e);
        }
        return list;
    }

    public Salesman getOrCreateSalesman(String name) {
        if (name == null || name.trim().isEmpty()) return null;
        String trimmed = name.trim();
        for (Salesman s : findAllSalesmen()) {
            if (s.getName() != null && s.getName().equalsIgnoreCase(trimmed)) {
                return s;
            }
        }
        Salesman newSm = new Salesman();
        newSm.setName(trimmed);
        newSm.setActive(true);
        if (saveSalesman(newSm)) {
            for (Salesman s : findAllSalesmen()) {
                if (s.getName() != null && s.getName().equalsIgnoreCase(trimmed)) {
                    return s;
                }
            }
        }
        return newSm;
    }

    public Route getOrCreateRoute(String name) {
        if (name == null || name.trim().isEmpty()) return null;
        String trimmed = name.trim();
        for (Route r : findAllRoutes()) {
            if (r.getName() != null && r.getName().equalsIgnoreCase(trimmed)) {
                return r;
            }
        }
        Route newRoute = new Route();
        newRoute.setName(trimmed);
        newRoute.setArea(trimmed);
        newRoute.setActive(true);
        if (saveRoute(newRoute)) {
            for (Route r : findAllRoutes()) {
                if (r.getName() != null && r.getName().equalsIgnoreCase(trimmed)) {
                    return r;
                }
            }
        }
        return newRoute;
    }
}


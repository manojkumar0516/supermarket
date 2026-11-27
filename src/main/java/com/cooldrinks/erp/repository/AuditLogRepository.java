package com.cooldrinks.erp.repository;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.AuditLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetAddress;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class AuditLogRepository {
    private static final Logger logger = LoggerFactory.getLogger(AuditLogRepository.class);

    public static void log(String username, String action, String entity, String details) {
        String machineName = "UNKNOWN";
        try {
            machineName = InetAddress.getLocalHost().getHostName();
        } catch (Exception ignored) {}

        String sql = "INSERT INTO audit_logs (username, action, entity, details, machine_name) VALUES (?, ?, ?, ?, ?);";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, username != null ? username : "SYSTEM");
            pstmt.setString(2, action);
            pstmt.setString(3, entity);
            pstmt.setString(4, details);
            pstmt.setString(5, machineName);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            logger.error("Error writing audit log entry", e);
        }
    }

    public List<AuditLog> findAll() {
        List<AuditLog> list = new ArrayList<>();
        String sql = "SELECT * FROM audit_logs ORDER BY id DESC LIMIT 200;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                AuditLog a = new AuditLog();
                a.setId(rs.getInt("id"));
                a.setTimestamp(rs.getString("timestamp"));
                a.setUsername(rs.getString("username"));
                a.setAction(rs.getString("action"));
                a.setEntity(rs.getString("entity"));
                a.setDetails(rs.getString("details"));
                a.setMachineName(rs.getString("machine_name"));
                list.add(a);
            }
        } catch (SQLException e) {
            logger.error("Error fetching audit logs", e);
        }
        return list;
    }
}

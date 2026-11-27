package com.cooldrinks.erp.repository;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.EmptyReturn;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class EmptyReturnRepository {
    private static final Logger logger = LoggerFactory.getLogger(EmptyReturnRepository.class);
    private final CustomerRepository customerRepository = new CustomerRepository();

    public boolean saveEmptyReturn(EmptyReturn er) {
        try {
            DatabaseManager.executeTransaction(conn -> {
                String sql = """
                    INSERT INTO empty_returns (return_no, date, customer_id, item_type, issued_qty, returned_qty, balance, remarks, created_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?);
                """;
                try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                    pstmt.setString(1, er.getReturnNo());
                    pstmt.setString(2, er.getDate());
                    pstmt.setInt(3, er.getCustomerId());
                    pstmt.setString(4, er.getItemType());
                    pstmt.setInt(5, er.getIssuedQty());
                    pstmt.setInt(6, er.getReturnedQty());
                    pstmt.setInt(7, er.getIssuedQty() - er.getReturnedQty());
                    pstmt.setString(8, er.getRemarks());
                    pstmt.setString(9, er.getCreatedBy());
                    pstmt.executeUpdate();
                }

                // Update customer pending containers balance
                int bottleDiff = "BOTTLE".equalsIgnoreCase(er.getItemType()) ? (er.getIssuedQty() - er.getReturnedQty()) : 0;
                int crateDiff = "CRATE".equalsIgnoreCase(er.getItemType()) ? (er.getIssuedQty() - er.getReturnedQty()) : 0;
                customerRepository.updateEmptyBalance(conn, er.getCustomerId(), bottleDiff, crateDiff);
            });
            return true;
        } catch (SQLException e) {
            logger.error("Error saving empty container return record", e);
            return false;
        }
    }

    public List<EmptyReturn> findAll() {
        List<EmptyReturn> list = new ArrayList<>();
        String sql = """
            SELECT er.*, c.name as customer_name
            FROM empty_returns er
            LEFT JOIN customers c ON er.customer_id = c.id
            ORDER BY er.id DESC;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                EmptyReturn er = new EmptyReturn();
                er.setId(rs.getInt("id"));
                er.setReturnNo(rs.getString("return_no"));
                er.setDate(rs.getString("date"));
                er.setCustomerId(rs.getInt("customer_id"));
                er.setCustomerName(rs.getString("customer_name"));
                er.setItemType(rs.getString("item_type"));
                er.setIssuedQty(rs.getInt("issued_qty"));
                er.setReturnedQty(rs.getInt("returned_qty"));
                er.setBalance(rs.getInt("balance"));
                er.setRemarks(rs.getString("remarks"));
                er.setCreatedBy(rs.getString("created_by"));
                er.setCreatedAt(rs.getString("created_at"));
                list.add(er);
            }
        } catch (SQLException e) {
            logger.error("Error listing empty container returns", e);
        }
        return list;
    }
}

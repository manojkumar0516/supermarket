package com.cooldrinks.erp.repository;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.Category;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class CategoryRepository {
    private static final Logger logger = LoggerFactory.getLogger(CategoryRepository.class);

    public List<Category> findAll() {
        List<Category> list = new ArrayList<>();
        String sql = "SELECT * FROM categories ORDER BY name ASC;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(new Category(rs.getInt("id"), rs.getString("name"), rs.getInt("active") == 1));
            }
        } catch (SQLException e) {
            logger.error("Error fetching categories", e);
        }
        return list;
    }

    public List<String> findAllNames() {
        List<String> list = new ArrayList<>();
        String sql = "SELECT name FROM categories ORDER BY name ASC;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                String n = rs.getString("name");
                if (n != null && !n.trim().isEmpty()) {
                    list.add(n.trim());
                }
            }
        } catch (SQLException e) {
            logger.error("Error fetching category names", e);
        }
        return list;
    }

    public int getOrCreateCategory(String categoryName) {
        if (categoryName == null || categoryName.trim().isEmpty()) {
            categoryName = "General";
        }
        String name = categoryName.trim();
        String selectSql = "SELECT id FROM categories WHERE LOWER(name) = LOWER(?);";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(selectSql)) {
            pstmt.setString(1, name);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("id");
                }
            }
        } catch (SQLException e) {
            logger.error("Error querying category by name: {}", name, e);
        }

        // Insert new category
        String insertSql = "INSERT INTO categories (name, active) VALUES (?, 1);";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
            pstmt.setString(1, name);
            int rows = pstmt.executeUpdate();
            if (rows > 0) {
                try (ResultSet keys = pstmt.getGeneratedKeys()) {
                    if (keys.next()) {
                        return keys.getInt(1);
                    }
                }
            }
        } catch (SQLException e) {
            logger.error("Error creating new category: {}", name, e);
        }
        return 1;
    }

    public boolean save(String categoryName) {
        if (categoryName == null || categoryName.trim().isEmpty()) return false;
        int id = getOrCreateCategory(categoryName);
        return id > 0;
    }

    public boolean delete(int id) {
        String sql = "DELETE FROM categories WHERE id = ?;";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error deleting category id: {}", id, e);
            return false;
        }
    }
}

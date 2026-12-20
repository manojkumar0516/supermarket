package com.cooldrinks.erp.repository;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.Category;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CategoryRepository {
    private static final Logger logger = LoggerFactory.getLogger(CategoryRepository.class);

    public List<Category> findAll() {
        List<Category> list = new ArrayList<>();
        String sql = "SELECT * FROM categories ORDER BY LOWER(name) ASC;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            boolean hasRate = hasColumn(rs, "points_per_100");
            while (rs.next()) {
                Category c = new Category(rs.getInt("id"), rs.getString("name"), rs.getInt("active") == 1);
                if (hasRate) {
                    double r = rs.getDouble("points_per_100");
                    c.setPointsPer100(rs.wasNull() ? null : r);
                }
                list.add(c);
            }
        } catch (SQLException e) {
            logger.error("Error fetching categories", e);
        }
        return list;
    }

    /** Saves the loyalty points per Rs.100 for a category (null = use the general rate). */
    public boolean savePointsRate(int categoryId, Double pointsPer100) {
        String sql = "UPDATE categories SET points_per_100 = ? WHERE id = ?;";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            if (pointsPer100 == null) pstmt.setNull(1, Types.REAL); else pstmt.setDouble(1, pointsPer100);
            pstmt.setInt(2, categoryId);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error saving points rate for category {}", categoryId, e);
            return false;
        }
    }

    private static boolean hasColumn(ResultSet rs, String column) throws SQLException {
        ResultSetMetaData md = rs.getMetaData();
        for (int i = 1; i <= md.getColumnCount(); i++) {
            if (column.equalsIgnoreCase(md.getColumnLabel(i))) return true;
        }
        return false;
    }

    public List<String> findAllNames() {
        List<String> list = new ArrayList<>();
        String sql = "SELECT name FROM categories ORDER BY LOWER(name) ASC;";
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

    public Map<Integer, Integer> getProductCountsByCategory() {
        Map<Integer, Integer> counts = new HashMap<>();
        String sql = "SELECT category_id, COUNT(*) AS cnt FROM products WHERE category_id IS NOT NULL GROUP BY category_id;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                counts.put(rs.getInt("category_id"), rs.getInt("cnt"));
            }
        } catch (SQLException e) {
            logger.error("Error counting products per category", e);
        }
        return counts;
    }

    public int countProducts(int categoryId) {
        String sql = "SELECT COUNT(*) FROM products WHERE category_id = ?;";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, categoryId);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException e) {
            logger.error("Error counting products in category {}", categoryId, e);
        }
        return 0;
    }

    public boolean existsByName(String name, Integer excludeId) {
        if (name == null || name.trim().isEmpty()) return false;
        String sql = excludeId != null
                ? "SELECT id FROM categories WHERE LOWER(name) = LOWER(?) AND id != ?;"
                : "SELECT id FROM categories WHERE LOWER(name) = LOWER(?);";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, name.trim());
            if (excludeId != null) pstmt.setInt(2, excludeId);
            try (ResultSet rs = pstmt.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            logger.error("Error checking duplicate category {}", name, e);
            return false;
        }
    }

    public int getOrCreateCategory(String categoryName) {
        return getOrCreateCategory(categoryName, null);
    }

    public int getOrCreateCategory(String categoryName, Double pointsPer100) {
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

        // Insert new category with optional category points
        String insertSql = "INSERT INTO categories (name, points_per_100, active) VALUES (?, ?, 1);";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
            pstmt.setString(1, name);
            if (pointsPer100 == null) pstmt.setNull(2, Types.REAL); else pstmt.setDouble(2, pointsPer100);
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
        return save(categoryName, null);
    }

    public boolean save(String categoryName, Double pointsPer100) {
        if (categoryName == null || categoryName.trim().isEmpty()) return false;
        int id = getOrCreateCategory(categoryName, pointsPer100);
        return id > 0;
    }

    public boolean rename(int id, String newName) {
        if (newName == null || newName.trim().isEmpty()) return false;
        String clean = newName.trim();
        if (existsByName(clean, id)) return false;
        String sql = "UPDATE categories SET name = ? WHERE id = ?;";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, clean);
            pstmt.setInt(2, id);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error renaming category id: {}", id, e);
            return false;
        }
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

    /**
     * Deletes a category safely by clearing or reassigning any linked products to "General".
     */
    public boolean deleteAndReassign(int id) {
        try (Connection conn = DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                String currentName = null;
                try (PreparedStatement psName = conn.prepareStatement("SELECT name FROM categories WHERE id = ?;")) {
                    psName.setInt(1, id);
                    try (ResultSet rs = psName.executeQuery()) {
                        if (rs.next()) currentName = rs.getString("name");
                    }
                }

                Integer fallbackId = null;
                if (currentName == null || !"General".equalsIgnoreCase(currentName.trim())) {
                    fallbackId = getOrCreateCategory("General");
                    if (fallbackId == id) fallbackId = null;
                }

                try (PreparedStatement psUpdate = conn.prepareStatement("UPDATE products SET category_id = ? WHERE category_id = ?;")) {
                    if (fallbackId != null) {
                        psUpdate.setInt(1, fallbackId);
                    } else {
                        psUpdate.setNull(1, Types.INTEGER);
                    }
                    psUpdate.setInt(2, id);
                    psUpdate.executeUpdate();
                }

                int deleted;
                try (PreparedStatement psDel = conn.prepareStatement("DELETE FROM categories WHERE id = ?;")) {
                    psDel.setInt(1, id);
                    deleted = psDel.executeUpdate();
                }

                conn.commit();
                return deleted > 0;
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            }
        } catch (SQLException e) {
            logger.error("Error deleting and reassigning category id: {}", id, e);
            return false;
        }
    }
}

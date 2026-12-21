package com.cooldrinks.erp.repository;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.Product;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class ProductRepository {
    private static final Logger logger = LoggerFactory.getLogger(ProductRepository.class);

    public List<Product> findAll() {
        List<Product> list = new ArrayList<>();
        String sql = """
            SELECT p.*, b.name as brand_name, c.name as category_name, u.code as unit_name
            FROM products p
            LEFT JOIN brands b ON p.brand_id = b.id
            LEFT JOIN categories c ON p.category_id = c.id
            LEFT JOIN units u ON p.unit_id = u.id
            ORDER BY CASE WHEN p.code GLOB '[0-9]*' THEN 0 ELSE 1 END, CAST(p.code AS INTEGER) ASC, p.name ASC;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(mapResultSetToProduct(rs));
            }
        } catch (SQLException e) {
            logger.error("Error listing products", e);
        }
        return list;
    }

    public List<Product> search(String query) {
        if (query == null || query.trim().isEmpty()) {
            return findAll();
        }
        String cleanQuery = query.trim();
        String[] parts = cleanQuery.split("\\s+");
        List<Product> list = new ArrayList<>();

        StringBuilder sb = new StringBuilder();
        sb.append("""
            SELECT p.*, b.name as brand_name, c.name as category_name, u.code as unit_name
            FROM products p
            LEFT JOIN brands b ON p.brand_id = b.id
            LEFT JOIN categories c ON p.category_id = c.id
            LEFT JOIN units u ON p.unit_id = u.id
            WHERE\s
        """);

        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append(" AND ");
            sb.append("(p.name LIKE ? OR p.name_tamil LIKE ? OR p.code LIKE ? OR p.barcode LIKE ? OR b.name LIKE ? OR p.tags LIKE ?)");
        }
        sb.append(" ORDER BY p.name ASC;");

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sb.toString())) {
            int paramIndex = 1;
            for (String part : parts) {
                String pattern = "%" + part + "%";
                for (int k = 0; k < 6; k++) pstmt.setString(paramIndex++, pattern);
            }
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    list.add(mapResultSetToProduct(rs));
                }
            }
        } catch (SQLException e) {
            logger.error("Error searching products with query: {}", query, e);
        }

        sortByRelevance(list, cleanQuery);
        return list;
    }

    /**
     * Sorts products by relevance based on search query.
     * Items whose name or code starts with the query appear at the very top.
     */
    public static void sortByRelevance(List<Product> products, String query) {
        if (products == null || products.isEmpty() || query == null || query.isBlank()) {
            return;
        }
        String q = query.trim().toLowerCase();
        products.sort((p1, p2) -> {
            int score1 = calculateRelevanceScore(p1, q);
            int score2 = calculateRelevanceScore(p2, q);
            if (score1 != score2) {
                return Integer.compare(score1, score2);
            }
            // Shorter product name first if both are in top prefix tiers (score <= 200)
            String name1 = p1.getName() != null ? p1.getName() : "";
            String name2 = p2.getName() != null ? p2.getName() : "";
            if (score1 <= 200 && name1.length() != name2.length()) {
                return Integer.compare(name1.length(), name2.length());
            }
            // Fallback: alphabetical
            return name1.compareToIgnoreCase(name2);
        });
    }

    public static int calculateRelevanceScore(Product p, String q) {
        if (p == null) return 9999;

        String name = p.getName() != null ? p.getName().trim().toLowerCase() : "";
        String nameTamil = p.getNameTamil() != null ? p.getNameTamil().trim().toLowerCase() : "";
        String code = p.getCode() != null ? p.getCode().trim().toLowerCase() : "";
        String barcode = p.getBarcode() != null ? p.getBarcode().trim().toLowerCase() : "";
        String brand = p.getBrandName() != null ? p.getBrandName().trim().toLowerCase() : "";

        String[] tagWords = p.getTags() != null ? p.getTags().toLowerCase().split("[\\s,]+") : new String[0];

        // 1. Exact match on Name, Tamil Name, Code, Tag, Barcode
        if (name.equals(q) || nameTamil.equals(q)) return 10;
        for (String t : tagWords) if (!t.isEmpty() && t.equals(q)) return 15;
        if (code.equals(q)) return 20;
        if (barcode.equals(q)) return 30;

        // 1b. A tag word starts with the query (e.g. "ari" -> tag "arisi")
        for (String t : tagWords) if (!t.isEmpty() && t.startsWith(q)) return 105;

        // 2. Name or Tamil Name starts with search query (Top priority for user typing letters)
        // E.g. "Mango 200 ML" or "மாம்பழம்"
        if (name.startsWith(q) || nameTamil.startsWith(q)) return 100;

        // 3. Multi-word phrase where all query tokens exist in product name or Tamil name
        if (q.contains(" ")) {
            String[] queryTokens = q.split("\\s+");
            boolean allTokensInName = true;
            for (String token : queryTokens) {
                if (!name.contains(token) && !nameTamil.contains(token)) {
                    allTokensInName = false;
                    break;
                }
            }
            if (allTokensInName) {
                return 120;
            }
        }

        // 4. Code starts with query
        if (code.startsWith(q)) return 150;

        // 5. Barcode starts with query
        if (barcode.startsWith(q)) return 160;

        // 6. Brand starts with query
        if (brand.startsWith(q)) return 170;

        // 7. Name contains a word that starts with query
        // E.g. "Real Mango" -> word "Mango" starts with "m"
        String[] words = name.split("[\\s,\\-_/()\\[\\]]+");
        boolean matchesNonUnitWord = false;
        boolean matchesUnitWord = false;
        int wordMatchIndex = -1;

        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            if (w.startsWith(q)) {
                // If the word is a measurement unit (like "ml", "pet", "bottle") and user only typed a prefix (like "m"),
                // do not treat it as a primary product identity match
                if (isMeasurementUnit(w) && !w.equals(q)) {
                    matchesUnitWord = true;
                } else {
                    matchesNonUnitWord = true;
                    wordMatchIndex = i;
                    break;
                }
            }
        }

        if (matchesNonUnitWord) {
            return 200 + Math.min(wordMatchIndex * 5, 45);
        }

        // 8. Brand has a word starting with query
        if (!brand.isEmpty()) {
            String[] brandWords = brand.split("[\\s,\\-_/()\\[\\]]+");
            for (String w : brandWords) {
                if (w.startsWith(q)) {
                    return 260;
                }
            }
        }

        // 9. Name contains the query
        int nameIdx = name.indexOf(q);
        if (nameIdx >= 0) {
            boolean isUnitSuffix = matchesUnitWord;
            // Check if match is inside a measurement suffix like "300ml" or "500ml" when typing "m"
            if (!isUnitSuffix && q.equals("m") && nameIdx > 0 && Character.isDigit(name.charAt(nameIdx - 1))) {
                isUnitSuffix = true;
            }
            if (isUnitSuffix) {
                return 450 + Math.min(nameIdx, 40);
            }
            return 300 + Math.min(nameIdx, 90);
        }

        // 10. Code contains query
        int codeIdx = code.indexOf(q);
        if (codeIdx >= 0) {
            return 500 + Math.min(codeIdx, 50);
        }

        // 11. Brand contains query
        int brandIdx = brand.indexOf(q);
        if (brandIdx >= 0) {
            return 600 + Math.min(brandIdx, 50);
        }

        // 12. Barcode contains query
        if (barcode.contains(q)) {
            return 700;
        }

        // 13. Tag contains query
        for (String t : tagWords) if (t.contains(q)) return 750;

        return 900;
    }

    /**
     * True if the product matches what the user typed. Every typed word must appear in the
     * code, barcode, English name, Tamil name, brand or tags. Used for live suggestions.
     */
    public static boolean matches(Product p, String query) {
        if (p == null) return false;
        if (query == null || query.isBlank()) return true;
        String hay = String.join(" ",
                nz(p.getCode()), nz(p.getBarcode()), nz(p.getName()), nz(p.getNameTamil()),
                nz(p.getBrandName()), nz(p.getTags())).toLowerCase();
        for (String token : query.toLowerCase().trim().split("\\s+")) {
            if (!hay.contains(token)) return false;
        }
        return true;
    }

    private static String nz(String s) { return s == null ? "" : s; }

    /** Filters active products by {@link #matches} and orders them by relevance. Shared by every product search. */
    public static List<Product> rank(List<Product> products, String query, int limit) {
        String q = query == null ? "" : query.trim();
        List<Product> out = new ArrayList<>();
        for (Product p : products) {
            if (p.isActive() && matches(p, q)) out.add(p);
        }
        sortByRelevance(out, q);
        return out.size() > limit ? new ArrayList<>(out.subList(0, limit)) : out;
    }

    private static boolean isMeasurementUnit(String word) {
        String w = word.toLowerCase();
        return w.equals("ml") || w.equals("l") || w.equals("ltr") || w.equals("liter") || w.equals("litre")
                || w.equals("litres") || w.equals("gm") || w.equals("g") || w.equals("kg")
                || w.equals("pcs") || w.equals("pc") || w.equals("box") || w.equals("case")
                || w.equals("can") || w.equals("pet") || w.equals("bottle");
    }

    public Optional<Product> findByBarcode(String barcode) {
        String sql = """
            SELECT p.*, b.name as brand_name, c.name as category_name, u.code as unit_name
            FROM products p
            LEFT JOIN brands b ON p.brand_id = b.id
            LEFT JOIN categories c ON p.category_id = c.id
            LEFT JOIN units u ON p.unit_id = u.id
            WHERE p.barcode = ? OR p.code = ?;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, barcode);
            pstmt.setString(2, barcode);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToProduct(rs));
                }
            }
        } catch (SQLException e) {
            logger.error("Error finding product by barcode: {}", barcode, e);
        }
        return Optional.empty();
    }

    /**
     * Generates the next numeric product code continuing from the most recently added product,
     * skipping any already-used codes.
     */
    public String generateNextProductCode() {
        return generateNextProductCodeForCategory(null);
    }

    /**
     * Generates the next serial numeric product code inside the given category's number range
     * (e.g. Fruits & Vegetables 013 -> 014, Soap Items 621 -> 622, Stationery 1760 -> 1761).
     * For a brand-new empty category, picks the next unused 100-item block (1401, 1801, 1901...).
     */
    public String generateNextProductCodeForCategory(String categoryName) {
        try (Connection conn = DatabaseManager.getConnection()) {
            if (categoryName != null && !categoryName.isBlank()) {
                String catSql = """
                    SELECT p.code FROM products p
                    JOIN categories c ON p.category_id = c.id
                    WHERE LOWER(c.name) = LOWER(?) AND p.code GLOB '[0-9]*';
                """;
                long maxNum = -1;
                String maxCode = null;
                try (PreparedStatement ps = conn.prepareStatement(catSql)) {
                    ps.setString(1, categoryName.trim());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            String codeStr = rs.getString(1);
                            if (codeStr == null || codeStr.isBlank()) continue;
                            long val = Long.parseLong(codeStr.trim());
                            if (val > maxNum) {
                                maxNum = val;
                                maxCode = codeStr.trim();
                            }
                        }
                    }
                }

                if (maxCode != null) {
                    boolean zeroPadded = maxCode.startsWith("0") && maxCode.length() > 1;
                    int padWidth = maxCode.length();
                    return findNextUnusedCode(conn, maxNum + 1, zeroPadded, padWidth);
                }

                // Empty / brand-new category: allocate next unused 100-block (skipping 1500-1799 stationery range)
                java.util.Set<Long> usedNums = loadAllNumericCodes(conn);
                for (long base = 100; base <= 99000; base += 100) {
                    if (base >= 1500 && base <= 1799) continue;
                    boolean blockFree = true;
                    for (long x = base; x < base + 100; x++) {
                        if (usedNums.contains(x)) {
                            blockFree = false;
                            break;
                        }
                    }
                    if (blockFree) {
                        return String.valueOf(base + 1);
                    }
                }
            }

            // Fallback: continue after most recently inserted numeric product
            String lastSql = "SELECT code FROM products WHERE code GLOB '[0-9]*' ORDER BY id DESC LIMIT 1;";
            try (Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery(lastSql)) {
                if (rs.next()) {
                    String lastCode = rs.getString(1);
                    if (lastCode != null && !lastCode.isBlank()) {
                        String trimmed = lastCode.trim();
                        return findNextUnusedCode(conn, Long.parseLong(trimmed) + 1,
                                trimmed.startsWith("0") && trimmed.length() > 1, trimmed.length());
                    }
                }
            }
        } catch (Exception e) {
            logger.error("Error generating next product code for category: {}", categoryName, e);
        }
        return "101";
    }

    private String findNextUnusedCode(Connection conn, long startNum, boolean zeroPadded, int padWidth) throws SQLException {
        for (int attempt = 0; attempt < 500; attempt++) {
            long num = startNum + attempt;
            String candidate = zeroPadded ? String.format("%0" + padWidth + "d", num) : String.valueOf(num);
            try (PreparedStatement chk = conn.prepareStatement("SELECT 1 FROM products WHERE code = ? LIMIT 1;")) {
                chk.setString(1, candidate);
                try (ResultSet crs = chk.executeQuery()) {
                    if (!crs.next()) return candidate;
                }
            }
        }
        return String.valueOf(startNum);
    }

    private java.util.Set<Long> loadAllNumericCodes(Connection conn) throws SQLException {
        java.util.Set<Long> used = new java.util.HashSet<>();
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT code FROM products WHERE code GLOB '[0-9]*';")) {
            while (rs.next()) {
                String s = rs.getString(1);
                if (s != null && !s.isBlank()) {
                    try { used.add(Long.parseLong(s.trim())); } catch (NumberFormatException ignored) {}
                }
            }
        }
        return used;
    }

    public Optional<Product> findById(int id) {
        String sql = """
            SELECT p.*, b.name as brand_name, c.name as category_name, u.code as unit_name
            FROM products p
            LEFT JOIN brands b ON p.brand_id = b.id
            LEFT JOIN categories c ON p.category_id = c.id
            LEFT JOIN units u ON p.unit_id = u.id
            WHERE p.id = ?;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToProduct(rs));
                }
            }
        } catch (SQLException e) {
            logger.error("Error finding product by ID: {}", id, e);
        }
        return Optional.empty();
    }

    public boolean save(Product p) {
        p.setCurrentStock(p.getOpeningStock());
        String sql = """
            INSERT INTO products (
                code, barcode, name, name_tamil, brand_id, category_id, sub_category, size, unit_id, pack_size,
                purchase_rate, selling_rate, box_selling_price, wholesale_rate, retail_rate, mrp, gst_percent, hsn_code,
                cess_percent, min_stock, max_stock, reorder_level, opening_stock, opening_stock_value, current_stock, active, image_path, tags, expiry_date
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            setProductParameters(pstmt, p);
            int rows = pstmt.executeUpdate();
            if (rows > 0) {
                try (ResultSet keys = pstmt.getGeneratedKeys()) {
                    if (keys.next()) {
                        p.setId(keys.getInt(1));
                    }
                }
                return true;
            }
        } catch (SQLException e) {
            logger.error("Error saving product: {}", p.getName(), e);
        }
        return false;
    }

    public boolean update(Product p) {
        String sql = """
            UPDATE products SET
                code = ?, barcode = ?, name = ?, name_tamil = ?, brand_id = ?, category_id = ?, sub_category = ?, size = ?,
                unit_id = ?, pack_size = ?, purchase_rate = ?, selling_rate = ?, box_selling_price = ?, wholesale_rate = ?,
                retail_rate = ?, mrp = ?, gst_percent = ?, hsn_code = ?, cess_percent = ?, min_stock = ?,
                max_stock = ?, reorder_level = ?, opening_stock = ?, opening_stock_value = ?, current_stock = ?, active = ?, image_path = ?, tags = ?, expiry_date = ?
            WHERE id = ?;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            setProductParameters(pstmt, p);
            pstmt.setInt(30, p.getId());
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error updating product ID: {}", p.getId(), e);
            return false;
        }
    }

    public void updateStock(Connection conn, int productId, int stockChange) throws SQLException {
        String sql = "UPDATE products SET current_stock = current_stock + ? WHERE id = ?;";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, stockChange);
            pstmt.setInt(2, productId);
            pstmt.executeUpdate();
        }
    }

    public void updateStockAndRate(Connection conn, int productId, int stockChange, double newPurchaseRate) throws SQLException {
        String sql = "UPDATE products SET current_stock = current_stock + ?, purchase_rate = ? WHERE id = ?;";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, stockChange);
            pstmt.setDouble(2, newPurchaseRate);
            pstmt.setInt(3, productId);
            pstmt.executeUpdate();
        }
    }

    /** Updates stock, per-piece purchase rate, and pack size (auto-scaling box selling price if previously unset / 1-pc). */
    public void updateStockRateAndPackSize(Connection conn, int productId, int stockChange,
                                           double newPurchaseRate, int newPackSize) throws SQLException {
        updateStockRateAndPackSize(conn, productId, stockChange, newPurchaseRate, newPackSize, 0.0, null, -1.0);
    }

    /** Updates stock, purchase rate, pack size, and optional supplier-bill MRP/HSN/GST on products. */
    public void updateStockRateAndPackSize(Connection conn, int productId, int stockChange,
                                           double newPurchaseRate, int newPackSize,
                                           double newMrp, String newHsn, double newGstPercent) throws SQLException {
        int pack = Math.max(1, newPackSize);
        int oldPack = 1;
        double oldSell = 0.0;
        double oldBoxSell = 0.0;
        double curMrp = 0.0;
        String curHsn = null;
        double curGst = 0.0;
        try (PreparedStatement q = conn.prepareStatement(
                "SELECT pack_size, selling_rate, box_selling_price, mrp, hsn_code, gst_percent FROM products WHERE id = ?;")) {
            q.setInt(1, productId);
            try (ResultSet rs = q.executeQuery()) {
                if (rs.next()) {
                    oldPack = Math.max(1, rs.getInt("pack_size"));
                    oldSell = rs.getDouble("selling_rate");
                    oldBoxSell = rs.getDouble("box_selling_price");
                    curMrp = rs.getDouble("mrp");
                    curHsn = rs.getString("hsn_code");
                    curGst = rs.getDouble("gst_percent");
                }
            }
        }

        double effMrp = newMrp > 0 ? newMrp : curMrp;
        String effHsn = (newHsn != null && !newHsn.trim().isEmpty()) ? newHsn.trim() : curHsn;
        double effGst = newGstPercent >= 0 ? newGstPercent : curGst;

        boolean shouldScaleBoxSell = pack > 1 && oldSell > 0
                && (oldBoxSell <= 0 || (oldPack <= 1 && Math.abs(oldBoxSell - oldSell) < 0.01));
        if (shouldScaleBoxSell) {
            double scaledBoxSell = Math.round(oldSell * pack * 100.0) / 100.0;
            String sql = "UPDATE products SET current_stock = current_stock + ?, purchase_rate = ?, pack_size = ?, box_selling_price = ?, mrp = ?, hsn_code = ?, gst_percent = ? WHERE id = ?;";
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setInt(1, stockChange);
                pstmt.setDouble(2, newPurchaseRate);
                pstmt.setInt(3, pack);
                pstmt.setDouble(4, scaledBoxSell);
                pstmt.setDouble(5, effMrp);
                pstmt.setString(6, effHsn);
                pstmt.setDouble(7, effGst);
                pstmt.setInt(8, productId);
                pstmt.executeUpdate();
            }
        } else {
            String sql = "UPDATE products SET current_stock = current_stock + ?, purchase_rate = ?, pack_size = ?, mrp = ?, hsn_code = ?, gst_percent = ? WHERE id = ?;";
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setInt(1, stockChange);
                pstmt.setDouble(2, newPurchaseRate);
                pstmt.setInt(3, pack);
                pstmt.setDouble(4, effMrp);
                pstmt.setString(5, effHsn);
                pstmt.setDouble(6, effGst);
                pstmt.setInt(7, productId);
                pstmt.executeUpdate();
            }
        }
    }

    public List<Product> getLowStockItems() {
        List<Product> list = new ArrayList<>();
        String sql = """
            SELECT p.*, b.name as brand_name, c.name as category_name, u.code as unit_name
            FROM products p
            LEFT JOIN brands b ON p.brand_id = b.id
            LEFT JOIN categories c ON p.category_id = c.id
            LEFT JOIN units u ON p.unit_id = u.id
            WHERE p.current_stock <= p.min_stock AND p.active = 1
            ORDER BY p.current_stock ASC;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(mapResultSetToProduct(rs));
            }
        } catch (SQLException e) {
            logger.error("Error getting low stock items", e);
        }
        return list;
    }

    private void setProductParameters(PreparedStatement pstmt, Product p) throws SQLException {
        pstmt.setString(1, p.getCode());
        pstmt.setString(2, p.getBarcode());
        pstmt.setString(3, p.getName());
        pstmt.setString(4, p.getNameTamil());
        if (p.getCategoryName() != null && !p.getCategoryName().trim().isEmpty()) {
            p.setCategoryId(new CategoryRepository().getOrCreateCategory(p.getCategoryName().trim()));
        }
        if (p.getBrandId() != null) pstmt.setInt(5, p.getBrandId()); else pstmt.setNull(5, Types.INTEGER);
        if (p.getCategoryId() != null) pstmt.setInt(6, p.getCategoryId()); else pstmt.setNull(6, Types.INTEGER);
        pstmt.setString(7, p.getSubCategory());
        pstmt.setString(8, p.getSize());
        if (p.getUnitId() != null) pstmt.setInt(9, p.getUnitId()); else pstmt.setNull(9, Types.INTEGER);
        pstmt.setInt(10, p.getPackSize());
        pstmt.setDouble(11, p.getPurchaseRate());
        pstmt.setDouble(12, p.getSellingRate());
        pstmt.setDouble(13, p.getBoxSellingPrice());
        pstmt.setDouble(14, p.getWholesaleRate());
        pstmt.setDouble(15, p.getRetailRate());
        pstmt.setDouble(16, p.getMrp());
        pstmt.setDouble(17, p.getGstPercent());
        pstmt.setString(18, p.getHsnCode());
        pstmt.setDouble(19, p.getCessPercent());
        pstmt.setInt(20, p.getMinStock());
        pstmt.setInt(21, p.getMaxStock());
        pstmt.setInt(22, p.getReorderLevel());
        pstmt.setInt(23, p.getOpeningStock());
        pstmt.setDouble(24, p.getOpeningStockValue());
        pstmt.setInt(25, p.getCurrentStock());
        pstmt.setInt(26, p.isActive() ? 1 : 0);
        pstmt.setString(27, p.getImagePath());
        pstmt.setString(28, normalizeTags(p.getTags()));
        pstmt.setString(29, p.getExpiryDate());
    }

    /** Lower-case, single-space separated tags (commas allowed on input). */
    public static String normalizeTags(String tags) {
        if (tags == null) return null;
        String t = tags.toLowerCase().replace(',', ' ').trim().replaceAll("\\s+", " ");
        return t.isEmpty() ? null : t;
    }

    public boolean delete(int id) {
        String sql = "DELETE FROM products WHERE id = ?;";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error deleting product ID: {}", id, e);
            return false;
        }
    }


    private Product mapResultSetToProduct(ResultSet rs) throws SQLException {
        Product p = new Product();
        p.setId(rs.getInt("id"));
        p.setCode(rs.getString("code"));
        p.setBarcode(rs.getString("barcode"));
        p.setName(rs.getString("name"));
        try {
            p.setNameTamil(rs.getString("name_tamil"));
        } catch (SQLException ignored) {}
        try {
            p.setImagePath(rs.getString("image_path"));
        } catch (SQLException ignored) {}
        try {
            p.setTags(rs.getString("tags"));
        } catch (SQLException ignored) {}
        try {
            p.setExpiryDate(rs.getString("expiry_date"));
        } catch (SQLException ignored) {}
        int bId = rs.getInt("brand_id"); if (!rs.wasNull()) p.setBrandId(bId);
        p.setBrandName(rs.getString("brand_name"));
        int cId = rs.getInt("category_id"); if (!rs.wasNull()) p.setCategoryId(cId);
        p.setCategoryName(rs.getString("category_name"));
        p.setSubCategory(rs.getString("sub_category"));
        p.setSize(rs.getString("size"));
        int uId = rs.getInt("unit_id"); if (!rs.wasNull()) p.setUnitId(uId);
        p.setUnitName(rs.getString("unit_name"));
        p.setPackSize(rs.getInt("pack_size"));
        p.setPurchaseRate(rs.getDouble("purchase_rate"));
        p.setSellingRate(rs.getDouble("selling_rate"));
        try {
            p.setBoxSellingPrice(rs.getDouble("box_selling_price"));
        } catch (SQLException ignored) {}
        p.setWholesaleRate(rs.getDouble("wholesale_rate"));
        p.setRetailRate(rs.getDouble("retail_rate"));
        p.setMrp(rs.getDouble("mrp"));
        p.setGstPercent(rs.getDouble("gst_percent"));
        p.setHsnCode(rs.getString("hsn_code"));
        p.setCessPercent(rs.getDouble("cess_percent"));
        p.setMinStock(rs.getInt("min_stock"));
        p.setMaxStock(rs.getInt("max_stock"));
        p.setReorderLevel(rs.getInt("reorder_level"));
        p.setOpeningStock(rs.getInt("opening_stock"));
        p.setOpeningStockValue(rs.getDouble("opening_stock_value"));
        p.setCurrentStock(rs.getInt("current_stock"));
        p.setActive(rs.getInt("active") == 1);
        return p;
    }

    public List<BatchInfo> findAllBatches() {
        List<BatchInfo> list = new ArrayList<>();
        String sql = """
            SELECT b.*, p.name as product_name, p.code as product_code, c.name as category_name
            FROM batches b
            LEFT JOIN products p ON b.product_id = p.id
            LEFT JOIN categories c ON p.category_id = c.id
            ORDER BY b.expiry_date ASC;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                BatchInfo b = new BatchInfo();
                b.setId(rs.getInt("id"));
                b.setProductId(rs.getInt("product_id"));
                b.setProductCode(rs.getString("product_code"));
                b.setProductName(rs.getString("product_name"));
                b.setCategoryName(rs.getString("category_name"));
                b.setBatchNo(rs.getString("batch_no"));
                b.setExpiryDate(rs.getString("expiry_date"));
                b.setPurchaseRate(rs.getDouble("purchase_rate"));
                b.setQuantity(rs.getInt("quantity"));
                list.add(b);
            }
        } catch (SQLException e) {
            logger.error("Error fetching batches", e);
        }
        return list;
    }

    public static class BatchInfo {
        private int id;
        private int productId;
        private String productCode;
        private String productName;
        private String categoryName;
        private String batchNo;
        private String expiryDate;
        private double purchaseRate;
        private int quantity;

        public int getId() { return id; }
        public void setId(int id) { this.id = id; }
        public int getProductId() { return productId; }
        public void setProductId(int productId) { this.productId = productId; }
        public String getProductCode() { return productCode; }
        public void setProductCode(String productCode) { this.productCode = productCode; }
        public String getProductName() { return productName; }
        public void setProductName(String productName) { this.productName = productName; }
        public String getCategoryName() { return categoryName; }
        public void setCategoryName(String categoryName) { this.categoryName = categoryName; }
        public String getBatchNo() { return batchNo; }
        public void setBatchNo(String batchNo) { this.batchNo = batchNo; }
        public String getExpiryDate() { return expiryDate; }
        public void setExpiryDate(String expiryDate) { this.expiryDate = expiryDate; }
        public double getPurchaseRate() { return purchaseRate; }
        public void setPurchaseRate(double purchaseRate) { this.purchaseRate = purchaseRate; }
        public int getQuantity() { return quantity; }
        public void setQuantity(int quantity) { this.quantity = quantity; }
    }
}

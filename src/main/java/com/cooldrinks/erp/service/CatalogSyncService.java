package com.cooldrinks.erp.service;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.Product;
import com.cooldrinks.erp.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.sql.*;
import java.util.*;
import java.util.prefs.Preferences;

/**
 * Safely merges pre-populated product catalogs into an existing store database:
 * - NEVER deletes existing store products, bills, or stock.
 * - Handles duplicates wisely (matches by barcode -> code -> name):
 *   existing products are kept intact and only missing metadata (Tamil name, barcode, HSN, tags, zero prices) is enriched.
 * - Can run automatically on startup from a bundled /catalog/default_catalog.tsv resource (tracked by SHA-256 so each update runs once)
 *   or manually via Export / Merge Product Pack in Settings.
 */
public class CatalogSyncService {
    private static final Logger logger = LoggerFactory.getLogger(CatalogSyncService.class);
    private static final String BUNDLED_RESOURCE = "/catalog/default_catalog.tsv";
    private static final String PREF_LAST_HASH = "catalogSeedSha256";
    private static final String HEADER = "code\tbarcode\tname\tnameTamil\tcategory\tbrand\thsnCode\tgstPercent\tmrp\tpurchaseRate\tretailRate\twholesaleRate\tunit\tpackSize\ttags";

    public record SyncResult(int added, int enriched, int skipped, String message) {}

    private static Preferences prefs() {
        return Preferences.userRoot().node("supermarket-pos");
    }

    /** Exports all active products into a portable UTF-8 TSV pack for sending to store PCs. */
    public static int exportCatalogPack(File targetFile) throws IOException {
        List<Product> products = new ProductRepository().findAll();
        try (BufferedWriter bw = Files.newBufferedWriter(targetFile.toPath(), StandardCharsets.UTF_8)) {
            bw.write(HEADER);
            bw.newLine();
            int count = 0;
            for (Product p : products) {
                if (!p.isActive()) continue;
                bw.write(String.join("\t",
                        clean(p.getCode()),
                        clean(p.getBarcode()),
                        clean(p.getName()),
                        clean(p.getNameTamil()),
                        clean(p.getCategoryName()),
                        clean(p.getBrandName()),
                        clean(p.getHsnCode()),
                        String.valueOf(p.getGstPercent()),
                        String.valueOf(p.getMrp()),
                        String.valueOf(p.getPurchaseRate()),
                        String.valueOf(p.getRetailRate()),
                        String.valueOf(p.getWholesaleRate()),
                        clean(p.getUnitName()).isEmpty() ? "PCS" : clean(p.getUnitName()),
                        String.valueOf(Math.max(1, p.getPackSize())),
                        clean(p.getTags())
                ));
                bw.newLine();
                count++;
            }
            return count;
        }
    }

    /** Automatically merges a bundled /catalog/default_catalog.tsv resource once per file hash. */
    public static void mergeBundledCatalogIfNeeded() {
        try (InputStream in = CatalogSyncService.class.getResourceAsStream(BUNDLED_RESOURCE)) {
            if (in == null) return;
            byte[] bytes = in.readAllBytes();
            if (bytes.length == 0) return;

            String sha = sha256(bytes);
            if (sha.equals(prefs().get(PREF_LAST_HASH, ""))) {
                return;
            }
            SyncResult res = mergeCatalogStream(new ByteArrayInputStream(bytes));
            prefs().put(PREF_LAST_HASH, sha);
            logger.info("Bundled catalog sync complete: {}", res.message());
        } catch (Exception e) {
            logger.warn("Bundled catalog sync skipped: {}", e.getMessage());
        }
    }

    /** Merges a product pack file into the live database without deleting or duplicating existing products. */
    public static SyncResult mergeCatalogPack(File file) throws Exception {
        try (InputStream in = Files.newInputStream(file.toPath())) {
            return mergeCatalogStream(in);
        }
    }

    public static SyncResult mergeCatalogStream(InputStream in) throws Exception {
        List<Product> incoming = parseCatalogTsv(in);
        if (incoming.isEmpty()) {
            return new SyncResult(0, 0, 0, "No products found in catalog pack.");
        }

        return DatabaseManager.executeTransactionWithResult(conn -> {
            Map<String, Product> byBarcode = new HashMap<>();
            Map<String, Product> byCode = new HashMap<>();
            Map<String, Product> byName = new HashMap<>();
            Set<String> usedCodes = new HashSet<>();

            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT id, code, barcode, name, name_tamil, hsn_code, mrp, retail_rate, tags FROM products")) {
                while (rs.next()) {
                    Product p = mapRow(rs);
                    String bc = norm(p.getBarcode());
                    String code = norm(p.getCode());
                    String name = norm(p.getName());
                    if (!bc.isEmpty()) byBarcode.putIfAbsent(bc, p);
                    if (!code.isEmpty()) {
                        byCode.putIfAbsent(code, p);
                        usedCodes.add(code);
                    }
                    if (!name.isEmpty()) byName.putIfAbsent(name, p);
                }
            }

            int added = 0;
            int enriched = 0;
            int skipped = 0;

            for (Product inc : incoming) {
                if (norm(inc.getName()).isEmpty()) {
                    skipped++;
                    continue;
                }

                // Smart duplicate lookup: barcode -> code -> normalized name
                Product existing = null;
                if (!norm(inc.getBarcode()).isEmpty()) existing = byBarcode.get(norm(inc.getBarcode()));
                if (existing == null && !norm(inc.getCode()).isEmpty()) existing = byCode.get(norm(inc.getCode()));
                if (existing == null) existing = byName.get(norm(inc.getName()));

                if (existing != null) {
                    if (enrichExistingProduct(conn, existing, inc)) {
                        enriched++;
                    } else {
                        skipped++;
                    }
                    continue;
                }

                int catId = ensureLookup(conn, "categories", inc.getCategoryName());
                int brandId = ensureLookup(conn, "brands", inc.getBrandName());
                int unitId = ensureLookup(conn, "units", nz(inc.getUnitName()).isEmpty() ? "PCS" : inc.getUnitName());
                String code = uniqueCode(inc.getCode(), usedCodes);
                double sell = inc.getRetailRate() > 0 ? inc.getRetailRate() : inc.getMrp();

                String insSql = """
                    INSERT INTO products (
                        code, barcode, name, name_tamil, category_id, brand_id, unit_id,
                        hsn_code, gst_percent, mrp, purchase_rate, selling_rate, retail_rate, wholesale_rate,
                        pack_size, current_stock, min_stock, tags, active
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 5, ?, 1);
                """;
                try (PreparedStatement ps = conn.prepareStatement(insSql)) {
                    ps.setString(1, code);
                    ps.setString(2, nzNull(inc.getBarcode()));
                    ps.setString(3, inc.getName().trim());
                    ps.setString(4, nz(inc.getNameTamil()));
                    if (catId > 0) ps.setInt(5, catId); else ps.setNull(5, Types.INTEGER);
                    if (brandId > 0) ps.setInt(6, brandId); else ps.setNull(6, Types.INTEGER);
                    if (unitId > 0) ps.setInt(7, unitId); else ps.setNull(7, Types.INTEGER);
                    ps.setString(8, nz(inc.getHsnCode()));
                    ps.setDouble(9, inc.getGstPercent());
                    ps.setDouble(10, inc.getMrp());
                    ps.setDouble(11, inc.getPurchaseRate());
                    ps.setDouble(12, sell);
                    ps.setDouble(13, inc.getRetailRate());
                    ps.setDouble(14, inc.getWholesaleRate());
                    ps.setInt(15, Math.max(1, inc.getPackSize()));
                    ps.setString(16, nz(inc.getTags()));
                    ps.executeUpdate();
                }

                usedCodes.add(norm(code));
                if (!norm(inc.getBarcode()).isEmpty()) byBarcode.putIfAbsent(norm(inc.getBarcode()), inc);
                byCode.putIfAbsent(norm(code), inc);
                byName.putIfAbsent(norm(inc.getName()), inc);
                added++;
            }

            String msg = String.format("Catalog synced safely: %d added, %d existing enriched, %d duplicates skipped (0 deleted).",
                    added, enriched, skipped);
            return new SyncResult(added, enriched, skipped, msg);
        });
    }

    /** Enriches only missing metadata on an existing product; never overwrites stock or live store prices. */
    private static boolean enrichExistingProduct(Connection conn, Product ex, Product inc) throws SQLException {
        boolean changed = false;
        String newTa = nz(ex.getNameTamil());
        if (newTa.isEmpty() && !nz(inc.getNameTamil()).isEmpty()) { newTa = inc.getNameTamil().trim(); changed = true; }

        String newBc = nz(ex.getBarcode());
        if (newBc.isEmpty() && !nz(inc.getBarcode()).isEmpty()) { newBc = inc.getBarcode().trim(); changed = true; }

        String newHsn = nz(ex.getHsnCode());
        if (newHsn.isEmpty() && !nz(inc.getHsnCode()).isEmpty()) { newHsn = inc.getHsnCode().trim(); changed = true; }

        String newTags = nz(ex.getTags());
        if (newTags.isEmpty() && !nz(inc.getTags()).isEmpty()) { newTags = inc.getTags().trim(); changed = true; }

        double newMrp = ex.getMrp() <= 0 && inc.getMrp() > 0 ? inc.getMrp() : ex.getMrp();
        if (newMrp != ex.getMrp()) changed = true;

        double newRetail = ex.getRetailRate() <= 0 && inc.getRetailRate() > 0 ? inc.getRetailRate() : ex.getRetailRate();
        if (newRetail != ex.getRetailRate()) changed = true;

        if (!changed) return false;

        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE products SET name_tamil = ?, barcode = ?, hsn_code = ?, tags = ?, mrp = ?, retail_rate = ? WHERE id = ?;")) {
            ps.setString(1, newTa);
            ps.setString(2, nzNull(newBc));
            ps.setString(3, newHsn);
            ps.setString(4, newTags);
            ps.setDouble(5, newMrp);
            ps.setDouble(6, newRetail);
            ps.setInt(7, ex.getId());
            ps.executeUpdate();
        }
        return true;
    }

    private static int ensureLookup(Connection conn, String table, String name) throws SQLException {
        String cleanName = nz(name);
        if (cleanName.isEmpty()) return 0;
        try (PreparedStatement sel = conn.prepareStatement("SELECT id FROM " + table + " WHERE LOWER(TRIM(name)) = LOWER(?) LIMIT 1;")) {
            sel.setString(1, cleanName);
            try (ResultSet rs = sel.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        }
        try (PreparedStatement ins = conn.prepareStatement("INSERT OR IGNORE INTO " + table + " (name) VALUES (?);", Statement.RETURN_GENERATED_KEYS)) {
            ins.setString(1, cleanName);
            ins.executeUpdate();
            try (ResultSet keys = ins.getGeneratedKeys()) {
                if (keys.next()) return keys.getInt(1);
            }
        }
        return 0;
    }

    private static String uniqueCode(String preferred, Set<String> usedCodes) {
        String base = nz(preferred).isEmpty() ? "PRD" + (1000 + usedCodes.size()) : preferred.trim();
        String candidate = base;
        int n = 1;
        while (usedCodes.contains(norm(candidate))) {
            candidate = base + "_" + (++n);
        }
        return candidate;
    }

    private static List<Product> parseCatalogTsv(InputStream in) throws IOException {
        List<Product> list = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            boolean first = true;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) continue;
                if (first) {
                    first = false;
                    if (line.startsWith("code\t") || line.startsWith("productCode\t")) continue;
                }
                String[] cols = line.split("\t", -1);
                if (cols.length < 3) continue;
                Product p = new Product();
                p.setCode(col(cols, 0));
                p.setBarcode(col(cols, 1));
                p.setName(col(cols, 2));
                p.setNameTamil(col(cols, 3));
                p.setCategoryName(col(cols, 4));
                p.setBrandName(col(cols, 5));
                p.setHsnCode(col(cols, 6));
                p.setGstPercent(dbl(col(cols, 7)));
                p.setMrp(dbl(col(cols, 8)));
                p.setPurchaseRate(dbl(col(cols, 9)));
                p.setRetailRate(dbl(col(cols, 10)));
                p.setWholesaleRate(dbl(col(cols, 11)));
                p.setUnitName(col(cols, 12));
                p.setPackSize(Math.max(1, (int) dbl(col(cols, 13))));
                p.setTags(col(cols, 14));
                list.add(p);
            }
        }
        return list;
    }

    private static Product mapRow(ResultSet rs) throws SQLException {
        Product p = new Product();
        p.setId(rs.getInt("id"));
        p.setCode(rs.getString("code"));
        p.setBarcode(rs.getString("barcode"));
        p.setName(rs.getString("name"));
        p.setNameTamil(rs.getString("name_tamil"));
        p.setHsnCode(rs.getString("hsn_code"));
        p.setMrp(rs.getDouble("mrp"));
        p.setRetailRate(rs.getDouble("retail_rate"));
        p.setTags(rs.getString("tags"));
        return p;
    }

    private static String col(String[] c, int i) { return i < c.length ? c[i].trim() : ""; }
    private static double dbl(String s) { try { return s.isEmpty() ? 0 : Double.parseDouble(s); } catch (Exception e) { return 0; } }
    private static String clean(String s) { return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim(); }
    private static String nz(String s) { return s == null ? "" : s.trim(); }
    private static String nzNull(String s) { String t = nz(s); return t.isEmpty() ? null : t; }
    private static String norm(String s) { return s == null ? "" : s.trim().toLowerCase(Locale.ROOT); }

    private static String sha256(byte[] data) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest(data)) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}

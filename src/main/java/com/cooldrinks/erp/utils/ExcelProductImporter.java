package com.cooldrinks.erp.utils;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.Product;
import com.cooldrinks.erp.repository.ProductRepository;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Full-data Product Excel import / export / template.
 * Columns are matched by header name (case-insensitive), supporting both older
 * 15-column files and full 21-column exports. Existing codes are updated in place.
 */
public class ExcelProductImporter {
    private static final Logger logger = LoggerFactory.getLogger(ExcelProductImporter.class);

    static final String[] HEADERS = {
        "Category", "Sub Category", "Product Code", "Barcode", "Product Name", "Tamil Name",
        "Search Tags", "Size", "Unit", "Pack Size", "Purchase Rate", "Wholesale Rate",
        "Selling Rate", "Box Selling Rate", "MRP", "GST %", "HSN Code",
        "Min Stock", "Reorder Level", "Stock", "Active"
    };

    public static class ImportResult {
        private int insertedCount = 0;
        private int updatedCount = 0;
        private int failedCount = 0;
        private final List<String> errors = new ArrayList<>();

        public int getSuccessCount() { return insertedCount + updatedCount; }
        public int getInsertedCount() { return insertedCount; }
        public int getUpdatedCount() { return updatedCount; }
        public int getFailedCount() { return failedCount; }
        public List<String> getErrors() { return errors; }

        public void addInserted() { insertedCount++; }
        public void addUpdated() { updatedCount++; }
        public void addError(String err) { failedCount++; errors.add(err); }
    }

    public static boolean generateSampleTemplate(File destinationFile) {
        Object[][] demoData = {
            {"Groceries & Staples", "Rice", "901", "8909000001", "Idly Rice 1kg", "இட்லி அரிசி 1கிலோ", "arisi idly rice", "1kg", "KG", 25, 42.0, 46.0, 50.0, 1200.0, 55.0, 0.0, "1006", 10, 20, 100, "YES"},
            {"Groceries & Staples", "Cooking Oil", "902", "8909000002", "Groundnut Oil 1L", "கடலை எண்ணெய் 1லி", "ennai kadalai oil", "1L", "LTR", 10, 160.0, 175.0, 185.0, 1800.0, 195.0, 5.0, "1508", 5, 10, 40, "YES"},
            {"Dairy & Eggs", "Eggs", "903", "8909000003", "Country Eggs (1 pc)", "நாட்டு முட்டை", "muttai egg", "1pc", "PCS", 30, 6.0, 7.0, 8.0, 225.0, 8.0, 0.0, "0407", 30, 60, 300, "YES"},
            {"Spices & Masalas", "Sakthi Masala", "904", "", "Sambar Powder 100g", "சாம்பார் தூள் 100கி", "sambar thool", "100g", "PCS", 20, 30.0, 34.0, 38.0, 720.0, 40.0, 5.0, "0910", 5, 10, 60, "YES"},
            {"Snacks & Biscuits", "Snacks", "905", "", "Murukku 200g", "முறுக்கு 200கி", "murukku snacks", "200g", "PCS", 20, 35.0, 40.0, 45.0, 860.0, 50.0, 12.0, "2106", 5, 10, 50, "YES"}
        };
        return ExcelExporter.writeTemplateWorkbook("Products Template", HEADERS, demoData, destinationFile);
    }

    public static ImportResult importProductsFromExcel(File excelFile, ProductRepository productRepository) {
        ImportResult result = new ImportResult();
        try (Workbook workbook = ExcelExporter.openWorkbook(excelFile)) {
            Sheet sheet = workbook.getSheetAt(0);
            Map<String, Integer> h = ExcelExporter.readHeaderMap(sheet.getRow(0));

            int cCategory = ExcelExporter.findCol(h, "Category");
            int cSubCat = ExcelExporter.findCol(h, "Sub Category", "SubCategory");
            int cCode = ExcelExporter.findCol(h, "Product Code", "Code", "Item Code");
            int cBarcode = ExcelExporter.findCol(h, "Barcode");
            int cName = ExcelExporter.findCol(h, "Product Name", "Name");
            int cTamil = ExcelExporter.findCol(h, "Tamil Name", "Name Tamil");
            int cTags = ExcelExporter.findCol(h, "Search Tags", "Tags");
            int cSize = ExcelExporter.findCol(h, "Size");
            int cUnit = ExcelExporter.findCol(h, "Unit");
            int cPack = ExcelExporter.findCol(h, "Pack Size");
            int cPurchase = ExcelExporter.findCol(h, "Purchase Rate", "Buy Rate", "Purchase Price");
            int cWholesale = ExcelExporter.findCol(h, "Wholesale Rate", "B2B", "B2B Rate");
            int cSelling = ExcelExporter.findCol(h, "Selling Rate", "Customer Price", "Sell Rate", "Retail Rate");
            int cBox = ExcelExporter.findCol(h, "Box Selling Rate", "Box Rate", "Box Price", "Box Selling Price");
            int cMrp = ExcelExporter.findCol(h, "MRP");
            int cGst = ExcelExporter.findCol(h, "GST %", "GST");
            int cHsn = ExcelExporter.findCol(h, "HSN Code", "HSN");
            int cMinStock = ExcelExporter.findCol(h, "Min Stock");
            int cReorder = ExcelExporter.findCol(h, "Reorder Level");
            int cStock = ExcelExporter.findCol(h, "Stock", "Current Stock", "Total Stock", "Opening Stock");
            int cActive = ExcelExporter.findCol(h, "Active", "Status");

            if (cName < 0) {
                result.addError("Header row must contain a 'Product Name' column.");
                return result;
            }

            List<Product> existingAll = productRepository.findAll();
            Map<String, Product> byCode = new HashMap<>();
            Map<String, Product> byBarcode = new HashMap<>();
            for (Product ep : existingAll) {
                if (ep.getCode() != null && !ep.getCode().isBlank()) {
                    byCode.put(ep.getCode().trim().toLowerCase(), ep);
                }
                if (ep.getBarcode() != null && !ep.getBarcode().isBlank()) {
                    byBarcode.put(ep.getBarcode().trim(), ep);
                }
            }

            Map<String, Integer> unitCache = loadUnitCache();

            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;

                try {
                    String name = ExcelExporter.cellString(ExcelExporter.getCell(row, cName), "");
                    if (name.isBlank()) continue;

                    String rawCode = ExcelExporter.cellString(ExcelExporter.getCell(row, cCode), "");
                    Product existing = !rawCode.isBlank() ? byCode.get(rawCode.toLowerCase()) : null;
                    String code = !rawCode.isBlank() ? rawCode : productRepository.generateNextProductCode();

                    String barcode = ExcelExporter.cellString(ExcelExporter.getCell(row, cBarcode), existing != null ? nz(existing.getBarcode()) : "");
                    if (!barcode.isBlank()) {
                        Product clash = byBarcode.get(barcode);
                        if (clash != null && (existing == null || clash.getId() != existing.getId())) {
                            result.addError("Row " + (i + 1) + ": Barcode '" + barcode + "' already used by [" + clash.getCode() + "] " + clash.getName());
                            continue;
                        }
                    }

                    Product p = existing != null ? existing : new Product();
                    p.setCode(code);
                    p.setBarcode(barcode);
                    p.setName(name);
                    if (cTamil >= 0) p.setNameTamil(ExcelExporter.cellString(ExcelExporter.getCell(row, cTamil), nz(p.getNameTamil())));
                    if (cTags >= 0) p.setTags(ProductRepository.normalizeTags(ExcelExporter.cellString(ExcelExporter.getCell(row, cTags), nz(p.getTags()))));
                    if (cSubCat >= 0) p.setSubCategory(ExcelExporter.cellString(ExcelExporter.getCell(row, cSubCat), nz(p.getSubCategory())));
                    if (cSize >= 0) p.setSize(ExcelExporter.cellString(ExcelExporter.getCell(row, cSize), nz(p.getSize())));

                    String catName = ExcelExporter.cellString(ExcelExporter.getCell(row, cCategory),
                            existing != null && existing.getCategoryName() != null ? existing.getCategoryName() : "General");
                    p.setCategoryName(catName);

                    String unitCode = ExcelExporter.cellString(ExcelExporter.getCell(row, cUnit),
                            existing != null && existing.getUnitName() != null ? existing.getUnitName() : "PCS").toUpperCase();
                    p.setUnitName(unitCode);
                    p.setUnitId(resolveOrCreateUnit(unitCache, unitCode));

                    int packSize = Math.max(1, ExcelExporter.cellInt(ExcelExporter.getCell(row, cPack), existing != null ? Math.max(1, existing.getPackSize()) : 1));
                    p.setPackSize(packSize);

                    double purchaseRate = ExcelExporter.cellDouble(ExcelExporter.getCell(row, cPurchase), existing != null ? existing.getPurchaseRate() : 0.0);
                    double sellingRate = ExcelExporter.cellDouble(ExcelExporter.getCell(row, cSelling), existing != null ? existing.getSellingRate() : 0.0);
                    double wholesaleRate = cWholesale >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cWholesale))
                            ? ExcelExporter.cellDouble(ExcelExporter.getCell(row, cWholesale), sellingRate)
                            : (existing != null ? existing.getWholesaleRate() : sellingRate);
                    double boxRate = cBox >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cBox))
                            ? ExcelExporter.cellDouble(ExcelExporter.getCell(row, cBox), 0.0)
                            : (existing != null ? existing.getBoxSellingPrice() : 0.0);
                    if (boxRate <= 0 && packSize > 1) {
                        boxRate = Math.round(sellingRate * packSize * 100.0) / 100.0;
                    }
                    double mrp = cMrp >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cMrp))
                            ? ExcelExporter.cellDouble(ExcelExporter.getCell(row, cMrp), sellingRate)
                            : (existing != null ? existing.getMrp() : sellingRate);

                    p.setPurchaseRate(purchaseRate);
                    p.setWholesaleRate(wholesaleRate);
                    p.setSellingRate(sellingRate);
                    p.setRetailRate(sellingRate);
                    p.setBoxSellingPrice(boxRate);
                    p.setMrp(mrp);
                    if (cGst >= 0) p.setGstPercent(ExcelExporter.cellDouble(ExcelExporter.getCell(row, cGst), existing != null ? existing.getGstPercent() : 0.0));
                    if (cHsn >= 0) p.setHsnCode(ExcelExporter.cellString(ExcelExporter.getCell(row, cHsn), nz(existing != null ? existing.getHsnCode() : "")));

                    int minStock = cMinStock >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cMinStock))
                            ? ExcelExporter.cellInt(ExcelExporter.getCell(row, cMinStock), 5)
                            : (existing != null ? existing.getMinStock() : 5);
                    int reorder = cReorder >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cReorder))
                            ? ExcelExporter.cellInt(ExcelExporter.getCell(row, cReorder), Math.max(10, minStock * 2))
                            : (existing != null ? existing.getReorderLevel() : 10);
                    p.setMinStock(minStock);
                    p.setReorderLevel(reorder);
                    if (p.getMaxStock() <= 0) p.setMaxStock(1000);

                    if (cStock >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cStock))) {
                        int stock = ExcelExporter.cellInt(ExcelExporter.getCell(row, cStock), 0);
                        p.setOpeningStock(stock);
                        p.setCurrentStock(stock);
                    } else if (existing == null) {
                        p.setOpeningStock(0);
                        p.setCurrentStock(0);
                    }

                    p.setActive(cActive < 0 || ExcelExporter.cellBoolean(ExcelExporter.getCell(row, cActive), true));

                    if (existing != null) {
                        if (productRepository.update(p)) {
                            result.addUpdated();
                            byCode.put(p.getCode().toLowerCase(), p);
                            if (!barcode.isBlank()) byBarcode.put(barcode, p);
                        } else {
                            result.addError("Row " + (i + 1) + ": Could not update product '" + name + "'");
                        }
                    } else {
                        if (productRepository.save(p)) {
                            result.addInserted();
                            byCode.put(p.getCode().toLowerCase(), p);
                            if (!barcode.isBlank()) byBarcode.put(barcode, p);
                        } else {
                            result.addError("Row " + (i + 1) + ": Could not save product '" + name + "'");
                        }
                    }
                } catch (Exception ex) {
                    result.addError("Row " + (i + 1) + ": " + ex.getMessage());
                }
            }
        } catch (Exception e) {
            logger.error("Error reading products excel", e);
            result.addError("Excel File Read Error: " + e.getMessage());
        }
        return result;
    }

    public static boolean exportProductsToExcel(File destinationFile, ProductRepository productRepository) {
        List<String> headers = List.of(HEADERS);
        List<List<Object>> rows = new ArrayList<>();
        for (Product p : productRepository.findAll()) {
            rows.add(List.of(
                nz(p.getCategoryName()),
                nz(p.getSubCategory()),
                nz(p.getCode()),
                nz(p.getBarcode()),
                nz(p.getName()),
                nz(p.getNameTamil()),
                nz(p.getTags()),
                nz(p.getSize()),
                nz(p.getUnitName()).isEmpty() ? "PCS" : nz(p.getUnitName()),
                p.getPackSize(),
                p.getPurchaseRate(),
                p.getWholesaleRate(),
                p.getSellingRate(),
                p.getBoxSellingPrice(),
                p.getMrp(),
                p.getGstPercent(),
                nz(p.getHsnCode()),
                p.getMinStock(),
                p.getReorderLevel(),
                p.getCurrentStock(),
                p.isActive() ? "YES" : "NO"
            ));
        }
        return ExcelExporter.exportToExcel("Products Master", headers, rows, destinationFile);
    }

    private static Map<String, Integer> loadUnitCache() {
        Map<String, Integer> map = new HashMap<>();
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT id, code FROM units;")) {
            while (rs.next()) {
                String c = rs.getString("code");
                if (c != null) map.put(c.trim().toUpperCase(), rs.getInt("id"));
            }
        } catch (Exception e) {
            logger.warn("Could not load units cache", e);
        }
        return map;
    }

    private static Integer resolveOrCreateUnit(Map<String, Integer> cache, String code) {
        String key = (code == null || code.isBlank()) ? "PCS" : code.trim().toUpperCase();
        Integer id = cache.get(key);
        if (id != null) return id;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("INSERT INTO units (code, name, active) VALUES (?, ?, 1);", Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, key);
            ps.setString(2, key);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    int newId = keys.getInt(1);
                    cache.put(key, newId);
                    return newId;
                }
            }
        } catch (Exception ignored) {}
        return cache.getOrDefault("PCS", 6);
    }

    private static String nz(String s) { return s == null ? "" : s.trim(); }
}

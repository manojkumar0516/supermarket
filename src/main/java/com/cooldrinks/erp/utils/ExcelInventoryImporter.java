package com.cooldrinks.erp.utils;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.Product;
import com.cooldrinks.erp.repository.ProductRepository;
import com.cooldrinks.erp.repository.ProductRepository.BatchInfo;
import com.cooldrinks.erp.ui.views.StockOverviewView;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Full-data Inventory Excel export / import / sample template.
 * Supports exporting Stock Overview + Batch & Expiry + Category Summary sheets,
 * and bulk importing/updating stock levels, thresholds, rates, and batch expiry entries.
 */
public class ExcelInventoryImporter {
    private static final Logger logger = LoggerFactory.getLogger(ExcelInventoryImporter.class);

    static final String[] STOCK_HEADERS = {
        "Product Code", "Barcode", "Category", "Product Name", "Tamil Name",
        "Unit", "Pack Size", "Cases", "Loose Pcs", "Total Stock (Pcs)",
        "Min Stock", "Reorder Level", "Max Stock",
        "Purchase Rate", "Wholesale Rate", "Selling Rate", "Box Selling Rate", "MRP",
        "Stock Valuation (Rs.)", "Status", "Batch No", "Expiry Date"
    };

    public static class ImportResult {
        private int updatedProducts = 0;
        private int stockAdjustments = 0;
        private int batchesUpdated = 0;
        private int failedCount = 0;
        private final List<String> errors = new ArrayList<>();

        public int getUpdatedProducts() { return updatedProducts; }
        public int getStockAdjustments() { return stockAdjustments; }
        public int getBatchesUpdated() { return batchesUpdated; }
        public int getFailedCount() { return failedCount; }
        public List<String> getErrors() { return errors; }

        public void addUpdated() { updatedProducts++; }
        public void addAdjusted() { stockAdjustments++; }
        public void addBatchUpdated() { batchesUpdated++; }
        public void addError(String err) { failedCount++; errors.add(err); }
    }

    public static boolean generateSampleTemplate(File destinationFile) {
        String[] headers = {
            "Product Code", "Barcode", "Product Name", "Total Stock (Pcs)",
            "Cases", "Loose Pcs", "Min Stock", "Reorder Level",
            "Purchase Rate", "Selling Rate", "MRP", "Batch No", "Expiry Date"
        };
        Object[][] demoData = {
            {"701", "", "Aachi Turmeric Powder 50g", 50, 0, 50, 5, 10, 12.0, 15.0, 15.0, "BAT-701", LocalDate.now().plusMonths(12).toString()},
            {"401", "", "3 Roses Dust Tea 100g", 24, 0, 24, 5, 10, 87.9, 93.0, 95.0, "BAT-401", LocalDate.now().plusMonths(9).toString()},
            {"403", "", "Boost ₹5 Sachet", "", 2, 5, 15, 30, 4.63, 5.0, 5.0, "BAT-403", LocalDate.now().plusMonths(6).toString()}
        };
        return ExcelExporter.writeTemplateWorkbook("Inventory Import Template", headers, demoData, destinationFile);
    }

    public static boolean exportInventoryToExcel(File destinationFile, ProductRepository productRepository) {
        List<Product> products = productRepository.findAll();
        List<BatchInfo> batches = productRepository.findAllBatches();

        Map<Integer, BatchInfo> latestBatch = new HashMap<>();
        for (BatchInfo b : batches) {
            latestBatch.putIfAbsent(b.getProductId(), b);
        }

        // Sheet 1: Full Stock Overview (Round-trip importable)
        List<List<Object>> stockRows = new ArrayList<>();
        Map<String, StockOverviewView.CategorySummary> catMap = new LinkedHashMap<>();

        for (Product p : products) {
            int stock = p.getCurrentStock();
            int pack = p.getPackSize() > 0 ? p.getPackSize() : 1;
            int cases = (stock > 0 && pack > 1) ? stock / pack : 0;
            int loose = (stock > 0 && pack > 1) ? stock % pack : Math.max(0, stock);
            String status = stock <= 0 ? "OUT OF STOCK" : (stock <= p.getMinStock() ? "LOW STOCK" : "IN STOCK");
            BatchInfo bi = latestBatch.get(p.getId());

            stockRows.add(List.of(
                nz(p.getCode()),
                nz(p.getBarcode()),
                nz(p.getCategoryName()).isEmpty() ? "General" : nz(p.getCategoryName()),
                nz(p.getName()),
                nz(p.getNameTamil()),
                nz(p.getUnitName()).isEmpty() ? "PCS" : nz(p.getUnitName()),
                pack,
                cases,
                loose,
                stock,
                p.getMinStock(),
                p.getReorderLevel(),
                p.getMaxStock(),
                p.getPurchaseRate(),
                p.getWholesaleRate(),
                p.getSellingRate(),
                p.getBoxSellingPrice(),
                p.getMrp(),
                Math.round(stock * p.getPurchaseRate() * 100.0) / 100.0,
                status,
                bi != null ? nz(bi.getBatchNo()) : "",
                bi != null ? nz(bi.getExpiryDate()) : ""
            ));

            String cat = nz(p.getCategoryName()).isEmpty() ? "General" : nz(p.getCategoryName());
            catMap.computeIfAbsent(cat, StockOverviewView.CategorySummary::new).addProduct(p);
        }

        // Sheet 2: Batch & Expiry Details
        List<String> batchHeaders = List.of("Product Code", "Product Name", "Category", "Batch No", "Expiry Date", "Purchase Rate", "Quantity");
        List<List<Object>> batchRows = new ArrayList<>();
        for (BatchInfo b : batches) {
            batchRows.add(List.of(
                nz(b.getProductCode()),
                nz(b.getProductName()),
                nz(b.getCategoryName()),
                nz(b.getBatchNo()),
                nz(b.getExpiryDate()),
                b.getPurchaseRate(),
                b.getQuantity()
            ));
        }

        // Sheet 3: Category Summary
        List<String> catHeaders = List.of("Category", "Products", "Cases + Pcs", "Total Pcs", "Stock Valuation (Rs.)");
        List<List<Object>> catRows = new ArrayList<>();
        for (StockOverviewView.CategorySummary cs : catMap.values()) {
            catRows.add(List.of(
                cs.getCategoryName(),
                cs.getProductCount(),
                cs.getCaseBreakdown(),
                cs.getTotalStockQty(),
                Math.round(cs.getTotalValuation() * 100.0) / 100.0
            ));
        }

        return ExcelExporter.exportSheetsToExcel(List.of(
            new ExcelExporter.SheetSpec("Stock Overview", List.of(STOCK_HEADERS), stockRows),
            new ExcelExporter.SheetSpec("Batch & Expiry", batchHeaders, batchRows),
            new ExcelExporter.SheetSpec("Category Summary", catHeaders, catRows)
        ), destinationFile);
    }

    public static ImportResult importInventoryFromExcel(File excelFile, ProductRepository productRepository) {
        ImportResult result = new ImportResult();
        try (Workbook workbook = ExcelExporter.openWorkbook(excelFile)) {
            Sheet stockSheet = workbook.getSheet("Stock Overview");
            if (stockSheet == null) stockSheet = workbook.getSheetAt(0);

            Map<String, Integer> h = ExcelExporter.readHeaderMap(stockSheet.getRow(0));
            int cCode = ExcelExporter.findCol(h, "Product Code", "Code", "Item Code");
            int cBarcode = ExcelExporter.findCol(h, "Barcode");
            int cName = ExcelExporter.findCol(h, "Product Name", "Name");
            int cTotalStock = ExcelExporter.findCol(h, "Total Stock", "Stock", "Current Stock", "Total Pcs");
            int cCases = ExcelExporter.findCol(h, "Cases", "Boxes");
            int cLoose = ExcelExporter.findCol(h, "Loose Pcs", "Loose");
            int cPack = ExcelExporter.findCol(h, "Pack Size");
            int cMin = ExcelExporter.findCol(h, "Min Stock");
            int cReorder = ExcelExporter.findCol(h, "Reorder Level");
            int cMax = ExcelExporter.findCol(h, "Max Stock");
            int cPurchase = ExcelExporter.findCol(h, "Purchase Rate", "Pur. Rate");
            int cWholesale = ExcelExporter.findCol(h, "Wholesale Rate", "B2B");
            int cSelling = ExcelExporter.findCol(h, "Selling Rate", "Sell Rate");
            int cBox = ExcelExporter.findCol(h, "Box Selling Rate", "Box Rate", "Box Price");
            int cMrp = ExcelExporter.findCol(h, "MRP");
            int cBatch = ExcelExporter.findCol(h, "Batch No", "Batch");
            int cExpiry = ExcelExporter.findCol(h, "Expiry Date", "Expiry");

            if (cCode < 0 && cBarcode < 0 && cName < 0) {
                result.addError("Header row must contain 'Product Code', 'Barcode', or 'Product Name'.");
                return result;
            }

            List<Product> all = productRepository.findAll();
            Map<String, Product> byCode = new HashMap<>();
            Map<String, Product> byBarcode = new HashMap<>();
            Map<String, Product> byName = new HashMap<>();
            for (Product p : all) {
                if (p.getCode() != null && !p.getCode().isBlank()) byCode.put(p.getCode().trim().toLowerCase(), p);
                if (p.getBarcode() != null && !p.getBarcode().isBlank()) byBarcode.put(p.getBarcode().trim(), p);
                if (p.getName() != null && !p.getName().isBlank()) byName.put(p.getName().trim().toLowerCase(), p);
            }

            Sheet finalStockSheet = stockSheet;
            Sheet batchSheet = workbook.getSheet("Batch & Expiry");

            DatabaseManager.executeTransaction(conn -> {
                String today = LocalDate.now().toString();
                for (int i = 1; i <= finalStockSheet.getLastRowNum(); i++) {
                    Row row = finalStockSheet.getRow(i);
                    if (row == null) continue;

                    String code = ExcelExporter.cellString(ExcelExporter.getCell(row, cCode), "");
                    String barcode = ExcelExporter.cellString(ExcelExporter.getCell(row, cBarcode), "");
                    String name = ExcelExporter.cellString(ExcelExporter.getCell(row, cName), "");
                    if (code.isBlank() && barcode.isBlank() && name.isBlank()) continue;

                    Product target = !code.isBlank() ? byCode.get(code.toLowerCase()) : null;
                    if (target == null && !barcode.isBlank()) target = byBarcode.get(barcode);
                    if (target == null && !name.isBlank()) target = byName.get(name.toLowerCase());

                    if (target == null) {
                        result.addError("Row " + (i + 1) + ": Product not found (" + (!code.isBlank() ? code : name) + ")");
                        continue;
                    }

                    int pack = Math.max(1, cPack >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cPack))
                            ? ExcelExporter.cellInt(ExcelExporter.getCell(row, cPack), target.getPackSize())
                            : (target.getPackSize() > 0 ? target.getPackSize() : 1));
                    target.setPackSize(pack);

                    int oldStock = target.getCurrentStock();
                    Integer newStock = null;
                    if (cTotalStock >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cTotalStock))) {
                        newStock = ExcelExporter.cellInt(ExcelExporter.getCell(row, cTotalStock), oldStock);
                    } else if ((cCases >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cCases)))
                            || (cLoose >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cLoose)))) {
                        int cases = ExcelExporter.cellInt(ExcelExporter.getCell(row, cCases), 0);
                        int loose = ExcelExporter.cellInt(ExcelExporter.getCell(row, cLoose), 0);
                        newStock = (cases * pack) + loose;
                    }

                    if (cMin >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cMin))) {
                        target.setMinStock(ExcelExporter.cellInt(ExcelExporter.getCell(row, cMin), target.getMinStock()));
                    }
                    if (cReorder >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cReorder))) {
                        target.setReorderLevel(ExcelExporter.cellInt(ExcelExporter.getCell(row, cReorder), target.getReorderLevel()));
                    }
                    if (cMax >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cMax))) {
                        target.setMaxStock(ExcelExporter.cellInt(ExcelExporter.getCell(row, cMax), target.getMaxStock()));
                    }
                    if (cPurchase >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cPurchase))) {
                        target.setPurchaseRate(ExcelExporter.cellDouble(ExcelExporter.getCell(row, cPurchase), target.getPurchaseRate()));
                    }
                    if (cWholesale >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cWholesale))) {
                        target.setWholesaleRate(ExcelExporter.cellDouble(ExcelExporter.getCell(row, cWholesale), target.getWholesaleRate()));
                    }
                    if (cSelling >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cSelling))) {
                        double sell = ExcelExporter.cellDouble(ExcelExporter.getCell(row, cSelling), target.getSellingRate());
                        target.setSellingRate(sell);
                        target.setRetailRate(sell);
                    }
                    if (cBox >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cBox))) {
                        target.setBoxSellingPrice(ExcelExporter.cellDouble(ExcelExporter.getCell(row, cBox), target.getBoxSellingPrice()));
                    }
                    if (cMrp >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cMrp))) {
                        target.setMrp(ExcelExporter.cellDouble(ExcelExporter.getCell(row, cMrp), target.getMrp()));
                    }
                    if (newStock != null) {
                        target.setCurrentStock(newStock);
                    }

                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE products SET pack_size=?, min_stock=?, reorder_level=?, max_stock=?, "
                                    + "purchase_rate=?, wholesale_rate=?, selling_rate=?, retail_rate=?, "
                                    + "box_selling_price=?, mrp=?, current_stock=? WHERE id=?;")) {
                        ps.setInt(1, target.getPackSize());
                        ps.setInt(2, target.getMinStock());
                        ps.setInt(3, target.getReorderLevel());
                        ps.setInt(4, target.getMaxStock());
                        ps.setDouble(5, target.getPurchaseRate());
                        ps.setDouble(6, target.getWholesaleRate());
                        ps.setDouble(7, target.getSellingRate());
                        ps.setDouble(8, target.getRetailRate());
                        ps.setDouble(9, target.getBoxSellingPrice());
                        ps.setDouble(10, target.getMrp());
                        ps.setInt(11, target.getCurrentStock());
                        ps.setInt(12, target.getId());
                        ps.executeUpdate();
                    }
                    result.addUpdated();

                    if (newStock != null && newStock != oldStock) {
                        int delta = newStock - oldStock;
                        String adjNo = "IMP-" + System.currentTimeMillis() + "-" + i;
                        try (PreparedStatement adj = conn.prepareStatement(
                                "INSERT INTO stock_adjustments (adjustment_no, adjustment_date, product_id, qty, type, reason, remarks, user_name) "
                                        + "VALUES (?, ?, ?, ?, ?, 'Excel Inventory Import', ?, 'ADMIN');")) {
                            adj.setString(1, adjNo);
                            adj.setString(2, today);
                            adj.setInt(3, target.getId());
                            adj.setInt(4, Math.abs(delta));
                            adj.setString(5, delta > 0 ? "ADD" : "REDUCE");
                            adj.setString(6, "Old: " + oldStock + " -> New: " + newStock);
                            adj.executeUpdate();
                        }
                        result.addAdjusted();
                    }

                    String batchNo = ExcelExporter.cellString(ExcelExporter.getCell(row, cBatch), "");
                    String expiryDate = ExcelExporter.cellString(ExcelExporter.getCell(row, cExpiry), "");
                    if (!batchNo.isBlank()) {
                        upsertBatch(conn, target.getId(), batchNo, expiryDate, target.getPurchaseRate(),
                                newStock != null ? newStock : target.getCurrentStock());
                        result.addBatchUpdated();
                    }
                }

                // Also import dedicated Batch & Expiry sheet if provided in the workbook
                if (batchSheet != null && batchSheet != finalStockSheet) {
                    Map<String, Integer> bh = ExcelExporter.readHeaderMap(batchSheet.getRow(0));
                    int bcCode = ExcelExporter.findCol(bh, "Product Code", "Code");
                    int bcName = ExcelExporter.findCol(bh, "Product Name", "Name");
                    int bcBatch = ExcelExporter.findCol(bh, "Batch No", "Batch");
                    int bcExpiry = ExcelExporter.findCol(bh, "Expiry Date", "Expiry");
                    int bcRate = ExcelExporter.findCol(bh, "Purchase Rate", "Rate");
                    int bcQty = ExcelExporter.findCol(bh, "Quantity", "Qty");
                    if (bcBatch >= 0) {
                        for (int r = 1; r <= batchSheet.getLastRowNum(); r++) {
                            Row row = batchSheet.getRow(r);
                            if (row == null) continue;
                            String code = ExcelExporter.cellString(ExcelExporter.getCell(row, bcCode), "");
                            String name = ExcelExporter.cellString(ExcelExporter.getCell(row, bcName), "");
                            String batchNo = ExcelExporter.cellString(ExcelExporter.getCell(row, bcBatch), "");
                            if (batchNo.isBlank()) continue;
                            Product target = !code.isBlank() ? byCode.get(code.toLowerCase()) : byName.get(name.toLowerCase());
                            if (target == null) continue;
                            String exp = ExcelExporter.cellString(ExcelExporter.getCell(row, bcExpiry), "");
                            double rate = ExcelExporter.cellDouble(ExcelExporter.getCell(row, bcRate), target.getPurchaseRate());
                            int qty = ExcelExporter.cellInt(ExcelExporter.getCell(row, bcQty), 0);
                            upsertBatch(conn, target.getId(), batchNo, exp, rate, qty);
                            result.addBatchUpdated();
                        }
                    }
                }
            });
        } catch (Exception e) {
            logger.error("Error importing inventory excel", e);
            result.addError("Excel Import Error: " + e.getMessage());
        }
        return result;
    }

    private static void upsertBatch(Connection conn, int productId, String batchNo, String expiryDate,
                                    double purchaseRate, int quantity) throws SQLException {
        Integer existingId = null;
        try (PreparedStatement check = conn.prepareStatement(
                "SELECT id FROM batches WHERE product_id = ? AND batch_no = ? LIMIT 1;")) {
            check.setInt(1, productId);
            check.setString(2, batchNo);
            try (ResultSet rs = check.executeQuery()) {
                if (rs.next()) existingId = rs.getInt(1);
            }
        }
        if (existingId != null) {
            try (PreparedStatement upd = conn.prepareStatement(
                    "UPDATE batches SET expiry_date=?, purchase_rate=?, quantity=? WHERE id=?;")) {
                upd.setString(1, expiryDate);
                upd.setDouble(2, purchaseRate);
                upd.setInt(3, quantity);
                upd.setInt(4, existingId);
                upd.executeUpdate();
            }
        } else {
            try (PreparedStatement ins = conn.prepareStatement(
                    "INSERT INTO batches (product_id, batch_no, expiry_date, purchase_rate, quantity) VALUES (?, ?, ?, ?, ?);")) {
                ins.setInt(1, productId);
                ins.setString(2, batchNo);
                ins.setString(3, expiryDate);
                ins.setDouble(4, purchaseRate);
                ins.setInt(5, quantity);
                ins.executeUpdate();
            }
        }
    }

    private static String nz(String s) { return s == null ? "" : s.trim(); }
}

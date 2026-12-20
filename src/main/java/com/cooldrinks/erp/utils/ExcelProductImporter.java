package com.cooldrinks.erp.utils;

import com.cooldrinks.erp.model.Product;
import com.cooldrinks.erp.repository.ProductRepository;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Product Excel import / export / template.
 * Columns are matched by header name (case-insensitive), so older files with fewer
 * columns still import. Unknown columns are ignored.
 */
public class ExcelProductImporter {
    private static final Logger logger = LoggerFactory.getLogger(ExcelProductImporter.class);

    /** Column order used for the template and for export. */
    static final String[] HEADERS = {
        "Category", "Product Code", "Barcode", "Product Name", "Tamil Name", "Search Tags",
        "Unit", "Pack Size", "Purchase Rate", "Selling Rate", "Box Selling Rate",
        "MRP", "GST %", "HSN Code", "Stock"
    };

    public static class ImportResult {
        private int successCount = 0;
        private int failedCount = 0;
        private final List<String> errors = new ArrayList<>();

        public int getSuccessCount() { return successCount; }
        public int getFailedCount() { return failedCount; }
        public List<String> getErrors() { return errors; }

        public void addSuccess() { successCount++; }
        public void addError(String err) { failedCount++; errors.add(err); }
    }

    public static boolean generateSampleTemplate(File destinationFile) {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Products Template");

            CellStyle headerStyle = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setBold(true);
            font.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(font);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            Object[][] demoData = {
                {"Groceries & Staples", "901", "8909000001", "Idly Rice 1kg", "இட்லி அரிசி 1கிலோ", "arisi idly rice", "KG", 25, 42.0, 50.0, 1200.0, 55.0, 0.0, "1006", 100},
                {"Groceries & Staples", "902", "8909000002", "Groundnut Oil 1L", "கடலை எண்ணெய் 1லி", "ennai kadalai oil", "LTR", 10, 160.0, 185.0, 1800.0, 195.0, 5.0, "1508", 40},
                {"Dairy & Eggs", "903", "8909000003", "Country Eggs (1 pc)", "நாட்டு முட்டை", "muttai egg", "PCS", 30, 6.0, 8.0, 225.0, 8.0, 0.0, "0407", 300},
                {"Spices & Masalas", "904", "", "Sambar Powder 100g", "சாம்பார் தூள் 100கி", "sambar thool", "PCS", 20, 30.0, 38.0, 720.0, 40.0, 5.0, "0910", 60},
                {"Snacks & Biscuits", "905", "", "Murukku 200g", "முறுக்கு 200கி", "murukku snacks", "PCS", 20, 35.0, 45.0, 860.0, 50.0, 12.0, "2106", 50}
            };

            int rowIdx = 1;
            for (Object[] rowData : demoData) {
                Row row = sheet.createRow(rowIdx++);
                for (int col = 0; col < rowData.length; col++) {
                    Cell cell = row.createCell(col);
                    Object val = rowData[col];
                    if (val instanceof Number n) {
                        cell.setCellValue(n.doubleValue());
                    } else {
                        cell.setCellValue(val.toString());
                    }
                }
            }

            for (int i = 0; i < HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }

            try (FileOutputStream out = new FileOutputStream(destinationFile)) {
                workbook.write(out);
            }
            return true;
        } catch (Exception e) {
            logger.error("Error generating sample template", e);
            return false;
        }
    }

    private static Workbook openWorkbook(File excelFile) throws Exception {
        if (excelFile.getName().toLowerCase().endsWith(".xlsx")) {
            return new org.apache.poi.xssf.usermodel.XSSFWorkbook(excelFile);
        } else if (excelFile.getName().toLowerCase().endsWith(".xls")) {
            try (FileInputStream fis = new FileInputStream(excelFile)) {
                return new org.apache.poi.hssf.usermodel.HSSFWorkbook(fis);
            }
        } else {
            return WorkbookFactory.create(excelFile);
        }
    }

    /** Maps a normalised header name ("productcode") to its column index. */
    private static Map<String, Integer> readHeader(Row header) {
        Map<String, Integer> map = new HashMap<>();
        if (header == null) return map;
        for (Cell c : header) {
            String h = getCellValueAsString(c, "");
            if (!h.isEmpty()) map.put(norm(h), c.getColumnIndex());
        }
        return map;
    }

    private static String norm(String h) {
        return h.toLowerCase().replaceAll("\\(.*?\\)", "").replaceAll("[^a-z0-9%]", "");
    }

    /** Finds the first matching header among aliases; -1 if missing. */
    private static int col(Map<String, Integer> header, String... aliases) {
        for (String a : aliases) {
            Integer idx = header.get(norm(a));
            if (idx != null) return idx;
        }
        return -1;
    }

    private static Cell cell(Row row, int idx) {
        return idx < 0 ? null : row.getCell(idx);
    }

    public static ImportResult importProductsFromExcel(File excelFile, ProductRepository productRepository) {
        ImportResult result = new ImportResult();
        try (Workbook workbook = openWorkbook(excelFile)) {
            Sheet sheet = workbook.getSheetAt(0);
            Map<String, Integer> h = readHeader(sheet.getRow(0));

            int cCategory = col(h, "Category");
            int cCode = col(h, "Product Code", "Code", "Item Code");
            int cBarcode = col(h, "Barcode");
            int cName = col(h, "Product Name", "Name");
            int cTamil = col(h, "Tamil Name", "Name Tamil");
            int cTags = col(h, "Search Tags", "Tags");
            int cUnit = col(h, "Unit");
            int cPack = col(h, "Pack Size");
            int cPurchase = col(h, "Purchase Rate");
            int cSelling = col(h, "Selling Rate");
            int cBox = col(h, "Box Selling Rate", "Box Rate", "Box Price");
            int cWholesale = col(h, "Wholesale Rate");
            int cMrp = col(h, "MRP");
            int cGst = col(h, "GST %", "GST");
            int cHsn = col(h, "HSN Code", "HSN");
            int cStock = col(h, "Stock", "Current Stock", "Opening Stock");

            if (cName < 0) {
                result.addError("Header row must contain a 'Product Name' column.");
                return result;
            }

            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;

                try {
                    String name = getCellValueAsString(cell(row, cName), "");
                    if (name.isBlank()) continue; // skip empty row

                    String code = getCellValueAsString(cell(row, cCode), "");
                    if (code.isBlank()) code = productRepository.generateNextProductCode();

                    int packSize = Math.max(1, (int) getCellValueAsDouble(cell(row, cPack), 1.0));
                    double sellingRate = getCellValueAsDouble(cell(row, cSelling), 0.0);
                    double boxRate = getCellValueAsDouble(cell(row, cBox), 0.0);
                    if (boxRate <= 0 && packSize > 1) boxRate = Math.round(sellingRate * packSize * 100.0) / 100.0;
                    int stock = (int) getCellValueAsDouble(cell(row, cStock), 0.0);

                    Product p = new Product();
                    p.setCode(code);
                    p.setBarcode(getCellValueAsString(cell(row, cBarcode), ""));
                    p.setName(name);
                    p.setNameTamil(getCellValueAsString(cell(row, cTamil), ""));
                    p.setTags(ProductRepository.normalizeTags(getCellValueAsString(cell(row, cTags), "")));
                    p.setCategoryName(getCellValueAsString(cell(row, cCategory), "General"));
                    p.setUnitName(getCellValueAsString(cell(row, cUnit), "PCS"));
                    p.setPackSize(packSize);
                    p.setPurchaseRate(getCellValueAsDouble(cell(row, cPurchase), 0.0));
                    p.setSellingRate(sellingRate);
                    p.setRetailRate(sellingRate);
                    p.setBoxSellingPrice(boxRate);
                    p.setWholesaleRate(getCellValueAsDouble(cell(row, cWholesale), sellingRate));
                    p.setMrp(getCellValueAsDouble(cell(row, cMrp), sellingRate));
                    p.setGstPercent(getCellValueAsDouble(cell(row, cGst), 0.0));
                    p.setHsnCode(getCellValueAsString(cell(row, cHsn), ""));
                    p.setOpeningStock(stock);   // save() sets current stock = opening stock
                    p.setCurrentStock(stock);

                    if (productRepository.findByBarcode(code).isPresent()) {
                        result.addError("Row " + (i + 1) + ": code " + code + " already exists - skipped '" + name + "'");
                        continue;
                    }
                    if (productRepository.save(p)) {
                        result.addSuccess();
                    } else {
                        result.addError("Row " + (i + 1) + ": Could not save product '" + name + "'");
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
                nz(p.getCategoryName()), nz(p.getCode()), nz(p.getBarcode()), nz(p.getName()),
                nz(p.getNameTamil()), nz(p.getTags()), nz(p.getUnitName()),
                p.getPackSize(), p.getPurchaseRate(), p.getSellingRate(), p.getBoxSellingPrice(),
                p.getMrp(), p.getGstPercent(), nz(p.getHsnCode()), p.getCurrentStock()
            ));
        }
        return ExcelExporter.exportToExcel("Products Master", headers, rows, destinationFile);
    }

    private static String nz(String s) { return s == null ? "" : s; }

    private static String getCellValueAsString(Cell cell, String defaultVal) {
        if (cell == null) return defaultVal;
        switch (cell.getCellType()) {
            case STRING:
                String s = cell.getStringCellValue().trim();
                return s.isEmpty() ? defaultVal : s;
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) {
                    return cell.getLocalDateTimeCellValue().toLocalDate().toString();
                }
                long l = (long) cell.getNumericCellValue();
                double d = cell.getNumericCellValue();
                return (d == l) ? String.valueOf(l) : String.valueOf(d);
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            case FORMULA:
                try {
                    return String.valueOf(cell.getNumericCellValue());
                } catch (Exception e) {
                    return cell.getStringCellValue();
                }
            default:
                return defaultVal;
        }
    }

    private static double getCellValueAsDouble(Cell cell, double defaultVal) {
        if (cell == null) return defaultVal;
        switch (cell.getCellType()) {
            case NUMERIC:
            case FORMULA:
                try {
                    return cell.getNumericCellValue();
                } catch (Exception e) {
                    return defaultVal;
                }
            case STRING:
                try {
                    return Double.parseDouble(cell.getStringCellValue().trim());
                } catch (Exception e) {
                    return defaultVal;
                }
            default:
                return defaultVal;
        }
    }
}

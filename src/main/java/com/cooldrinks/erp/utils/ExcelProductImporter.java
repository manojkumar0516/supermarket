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
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class ExcelProductImporter {
    private static final Logger logger = LoggerFactory.getLogger(ExcelProductImporter.class);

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

            // Header Style
            CellStyle headerStyle = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setBold(true);
            font.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(font);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row headerRow = sheet.createRow(0);
            String[] headers = {
                "Category", "Product Code", "Barcode", "Product Name", "Unit",
                "Pack Size", "Purchase Rate", "Selling Rate", "Wholesale Rate",
                "MRP", "GST %", "HSN Code", "Stock"
            };

            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            // Demo Rows
            Object[][] demoData = {
                {"Cool drinks", "CD01", "8901000101", "Coca Cola 500ml PET", "BOTTLE", 24, 30.0, 36.0, 34.0, 40.0, 18.0, "2202", 100},
                {"Chips & Snacks", "CH01", "8902000201", "Lays Potato Chips 50g", "PACKET", 50, 15.0, 20.0, 18.0, 20.0, 12.0, "2106", 200},
                {"Chips & Snacks", "CH02", "8902000202", "Bingo Mad Angles 45g", "PACKET", 50, 15.0, 20.0, 18.0, 20.0, 12.0, "2106", 150},
                {"Biscuits", "BS01", "8903000301", "Britannia Bourbon 100g", "PACKET", 30, 25.0, 30.0, 28.0, 30.0, 18.0, "1905", 120},
                {"Packaged Water", "PW01", "8904000401", "Kinley Mineral Water 1L", "BOTTLE", 12, 12.0, 20.0, 16.0, 20.0, 18.0, "2201", 300}
            };

            int rowIdx = 1;
            for (Object[] rowData : demoData) {
                Row row = sheet.createRow(rowIdx++);
                for (int col = 0; col < rowData.length; col++) {
                    Cell cell = row.createCell(col);
                    Object val = rowData[col];
                    if (val instanceof Number) {
                        cell.setCellValue(((Number) val).doubleValue());
                    } else {
                        cell.setCellValue(val.toString());
                    }
                }
            }

            for (int i = 0; i < headers.length; i++) {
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

    public static ImportResult importProductsFromExcel(File excelFile, ProductRepository productRepository) {
        ImportResult result = new ImportResult();
        try (Workbook workbook = openWorkbook(excelFile)) {

            Sheet sheet = workbook.getSheetAt(0);
            int totalRows = sheet.getLastRowNum();

            for (int i = 1; i <= totalRows; i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;

                try {
                    String category = getCellValueAsString(row.getCell(0), "Cool drinks");
                    String code = getCellValueAsString(row.getCell(1), "PRD-" + (System.currentTimeMillis() % 10000));
                    String barcode = getCellValueAsString(row.getCell(2), "");
                    String name = getCellValueAsString(row.getCell(3), "");

                    if (name.trim().isEmpty()) {
                        continue; // Skip empty row
                    }

                    String unit = getCellValueAsString(row.getCell(4), "BOTTLE");
                    int packSize = (int) getCellValueAsDouble(row.getCell(5), 1.0);
                    double purchaseRate = getCellValueAsDouble(row.getCell(6), 0.0);
                    double sellingRate = getCellValueAsDouble(row.getCell(7), 0.0);
                    double wholesaleRate = getCellValueAsDouble(row.getCell(8), sellingRate);
                    double mrp = getCellValueAsDouble(row.getCell(9), sellingRate);
                    double gstPercent = getCellValueAsDouble(row.getCell(10), 18.0);
                    String hsn = getCellValueAsString(row.getCell(11), "2202");
                    int stock = (int) getCellValueAsDouble(row.getCell(12), 0.0);

                    Product p = new Product();
                    p.setCode(code);
                    p.setBarcode(barcode);
                    p.setName(name);
                    p.setCategoryName(category);
                    p.setUnitName(unit);
                    p.setPackSize(packSize);
                    p.setPurchaseRate(purchaseRate);
                    p.setSellingRate(sellingRate);
                    p.setWholesaleRate(wholesaleRate);
                    p.setMrp(mrp);
                    p.setGstPercent(gstPercent);
                    p.setHsnCode(hsn);
                    p.setOpeningStock(0);
                    p.setCurrentStock(0);

                    boolean ok = productRepository.save(p);
                    if (ok) {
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
        List<String> headers = List.of(
            "Category", "Product Code", "Barcode", "Product Name", "Unit",
            "Pack Size", "Purchase Rate (₹)", "Selling Rate (₹)", "Wholesale Rate (₹)",
            "MRP (₹)", "GST %", "HSN Code", "Current Stock"
        );
        List<List<Object>> rows = new ArrayList<>();
        for (Product p : productRepository.findAll()) {
            rows.add(List.of(
                p.getCategoryName() != null ? p.getCategoryName() : "",
                p.getCode() != null ? p.getCode() : "",
                p.getBarcode() != null ? p.getBarcode() : "",
                p.getName() != null ? p.getName() : "",
                p.getUnitName() != null ? p.getUnitName() : "",
                p.getPackSize(),
                p.getPurchaseRate(),
                p.getSellingRate(),
                p.getWholesaleRate(),
                p.getMrp(),
                p.getGstPercent(),
                p.getHsnCode() != null ? p.getHsnCode() : "",
                p.getCurrentStock()
            ));
        }
        return ExcelExporter.exportToExcel("Products Master", headers, rows, destinationFile);
    }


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
            default:
                return defaultVal;
        }
    }

    private static double getCellValueAsDouble(Cell cell, double defaultVal) {
        if (cell == null) return defaultVal;
        switch (cell.getCellType()) {
            case NUMERIC:
                return cell.getNumericCellValue();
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

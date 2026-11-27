package com.cooldrinks.erp.utils;

import com.cooldrinks.erp.model.Supplier;
import com.cooldrinks.erp.repository.SupplierRepository;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

public class ExcelSupplierImporter {
    private static final Logger logger = LoggerFactory.getLogger(ExcelSupplierImporter.class);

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
            Sheet sheet = workbook.createSheet("Suppliers Template");

            CellStyle headerStyle = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setBold(true);
            font.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(font);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row headerRow = sheet.createRow(0);
            String[] headers = {
                "Code", "Supplier Name", "Mobile", "GSTIN", "Address", "PAN", "Opening Balance"
            };

            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            Object[][] demoData = {
                {"SUP-001", "Coca-Cola India Bottlers", "9840011223", "33AAACC1111A1Z5", "Guindy Industrial Estate, Chennai", "AAACC1111A", 0.0},
                {"SUP-002", "Parle Agro Beverages", "9840022334", "33BBBPP2222B1Z5", "Ambattur Industrial Area, Chennai", "BBBPP2222B", 50000.0},
                {"SUP-003", "Britannia Snack Foods", "9840033445", "33CCCSB3333C1Z5", "SIPCOT Industrial Complex, Hosur", "CCCSB3333C", 0.0}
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
            logger.error("Error generating supplier sample template", e);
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

    public static ImportResult importSuppliersFromExcel(File excelFile, SupplierRepository supplierRepository) {
        ImportResult result = new ImportResult();
        try (Workbook workbook = openWorkbook(excelFile)) {

            Sheet sheet = workbook.getSheetAt(0);
            int totalRows = sheet.getLastRowNum();

            for (int i = 1; i <= totalRows; i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;

                try {
                    String code = getCellValueAsString(row.getCell(0), "SUP-" + (System.currentTimeMillis() % 10000));
                    String name = getCellValueAsString(row.getCell(1), "");
                    if (name.trim().isEmpty()) continue; // skip empty

                    String mobile = getCellValueAsString(row.getCell(2), "");
                    String gstin = getCellValueAsString(row.getCell(3), "");
                    String address = getCellValueAsString(row.getCell(4), "");
                    String pan = getCellValueAsString(row.getCell(5), "");
                    double openingBalance = getCellValueAsDouble(row.getCell(6), 0.0);

                    Supplier s = new Supplier();
                    s.setCode(code);
                    s.setName(name);
                    s.setMobile(mobile);
                    s.setGstin(gstin);
                    s.setAddress(address);
                    s.setPan(pan);
                    s.setOpeningBalance(openingBalance);
                    s.setActive(true);

                    boolean ok = supplierRepository.save(s);
                    if (ok) {
                        result.addSuccess();
                    } else {
                        result.addError("Row " + (i + 1) + ": Could not save supplier '" + name + "'");
                    }
                } catch (Exception ex) {
                    result.addError("Row " + (i + 1) + ": " + ex.getMessage());
                }
            }
        } catch (Exception e) {
            logger.error("Error reading supplier excel", e);
            result.addError("Excel File Read Error: " + e.getMessage());
        }
        return result;
    }

    public static boolean exportSuppliersToExcel(File destinationFile, SupplierRepository supplierRepository) {
        List<String> headers = List.of("Code", "Supplier Name", "Mobile", "GSTIN", "Address", "PAN", "Opening Balance (₹)", "Payable Outstanding (₹)");
        List<List<Object>> rows = new ArrayList<>();
        for (Supplier s : supplierRepository.findAll()) {
            rows.add(List.of(
                s.getCode() != null ? s.getCode() : "",
                s.getName() != null ? s.getName() : "",
                s.getMobile() != null ? s.getMobile() : "",
                s.getGstin() != null ? s.getGstin() : "",
                s.getAddress() != null ? s.getAddress() : "",
                s.getPan() != null ? s.getPan() : "",
                s.getOpeningBalance(),
                s.getOutstanding()
            ));
        }
        return ExcelExporter.exportToExcel("Suppliers Master", headers, rows, destinationFile);
    }

    private static String getCellValueAsString(Cell cell, String defaultVal) {
        if (cell == null) return defaultVal;
        switch (cell.getCellType()) {
            case STRING:
                String s = cell.getStringCellValue().trim();
                return s.isEmpty() ? defaultVal : s;
            case NUMERIC:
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

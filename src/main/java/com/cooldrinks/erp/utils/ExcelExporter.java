package com.cooldrinks.erp.utils;

import com.cooldrinks.erp.model.CompanySettings;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ExcelExporter {
    private static final Logger logger = LoggerFactory.getLogger(ExcelExporter.class);

    public record SheetSpec(String title, List<String> headers, List<List<Object>> rows) {}

    public static <T> boolean exportToExcel(String sheetTitle, List<String> headers, List<List<Object>> rows, File destinationFile) {
        return exportToExcelWithHeader(null, sheetTitle, "", headers, rows, destinationFile);
    }

    public static boolean exportToExcelWithHeader(CompanySettings company, String sheetTitle, String periodText,
                                                  List<String> headers, List<List<Object>> rows, File destinationFile) {
        try (Workbook workbook = new XSSFWorkbook()) {
            writeSheet(workbook, company, sheetTitle, periodText, headers, rows);
            try (FileOutputStream out = new FileOutputStream(destinationFile)) {
                workbook.write(out);
            }
            logger.info("Successfully exported Excel file to {}", destinationFile.getAbsolutePath());
            return true;
        } catch (IOException e) {
            logger.error("Error exporting to Excel: {}", destinationFile.getAbsolutePath(), e);
            return false;
        }
    }

    /** Exports one or more sheets into a single styled .xlsx workbook. */
    public static boolean exportSheetsToExcel(List<SheetSpec> sheets, File destinationFile) {
        try (Workbook workbook = new XSSFWorkbook()) {
            for (SheetSpec spec : sheets) {
                writeSheet(workbook, null, spec.title(), "", spec.headers(), spec.rows());
            }
            try (FileOutputStream out = new FileOutputStream(destinationFile)) {
                workbook.write(out);
            }
            logger.info("Successfully exported multi-sheet Excel file to {}", destinationFile.getAbsolutePath());
            return true;
        } catch (IOException e) {
            logger.error("Error exporting multi-sheet Excel: {}", destinationFile.getAbsolutePath(), e);
            return false;
        }
    }

    /** Generates a styled single-sheet sample import template. */
    public static boolean writeTemplateWorkbook(String sheetTitle, String[] headers, Object[][] demoData, File destinationFile) {
        List<List<Object>> rows = new java.util.ArrayList<>();
        for (Object[] r : demoData) {
            rows.add(java.util.Arrays.asList(r));
        }
        return exportToExcel(sheetTitle, java.util.Arrays.asList(headers), rows, destinationFile);
    }

    private static void writeSheet(Workbook workbook, CompanySettings company, String sheetTitle, String periodText,
                                   List<String> headers, List<List<Object>> rows) {
        Sheet sheet = workbook.createSheet(sanitizeSheetName(sheetTitle));
        int startRowIndex = 0;

        if (company != null) {
            Row compRow = sheet.createRow(startRowIndex++);
            Cell compCell = compRow.createCell(0);
            compCell.setCellValue(company.getCompanyName() != null ? company.getCompanyName() : "ANNACHI SUPERMARKET");
            CellStyle compStyle = workbook.createCellStyle();
            Font compFont = workbook.createFont();
            compFont.setBold(true);
            compFont.setFontHeightInPoints((short) 14);
            compFont.setColor(IndexedColors.DARK_BLUE.getIndex());
            compStyle.setFont(compFont);
            compCell.setCellStyle(compStyle);

            Row subRow = sheet.createRow(startRowIndex++);
            String subInfo = "";
            if (company.getAddress() != null) subInfo += company.getAddress();
            if (company.getGstin() != null) subInfo += (subInfo.isEmpty() ? "" : " | ") + "GSTIN: " + company.getGstin();
            if (company.getPhone() != null) subInfo += (subInfo.isEmpty() ? "" : " | ") + "Ph: " + company.getPhone();
            subRow.createCell(0).setCellValue(subInfo);

            Row titleRow = sheet.createRow(startRowIndex++);
            titleRow.createCell(0).setCellValue(sheetTitle + (periodText.isEmpty() ? "" : " (Period: " + periodText + ")"));
            startRowIndex++;
        }

        CellStyle headerStyle = workbook.createCellStyle();
        Font headerFont = workbook.createFont();
        headerFont.setBold(true);
        headerFont.setColor(IndexedColors.WHITE.getIndex());
        headerStyle.setFont(headerFont);
        headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        headerStyle.setAlignment(HorizontalAlignment.CENTER);

        Row headerRow = sheet.createRow(startRowIndex++);
        for (int i = 0; i < headers.size(); i++) {
            Cell cell = headerRow.createCell(i);
            cell.setCellValue(headers.get(i));
            cell.setCellStyle(headerStyle);
        }

        for (List<Object> rowData : rows) {
            Row row = sheet.createRow(startRowIndex++);
            for (int colNum = 0; colNum < rowData.size(); colNum++) {
                Cell cell = row.createCell(colNum);
                Object val = rowData.get(colNum);
                if (val == null) {
                    cell.setCellValue("");
                } else if (val instanceof Number) {
                    cell.setCellValue(((Number) val).doubleValue());
                } else if (val instanceof Boolean) {
                    cell.setCellValue((Boolean) val);
                } else {
                    cell.setCellValue(val.toString());
                }
            }
        }

        for (int i = 0; i < headers.size(); i++) {
            try {
                sheet.autoSizeColumn(i);
            } catch (Exception ignored) {}
        }
    }

    private static String sanitizeSheetName(String name) {
        if (name == null || name.isBlank()) return "Sheet1";
        String clean = name.replaceAll("[\\\\/?*\\[\\]:]", " ").trim();
        return clean.length() > 31 ? clean.substring(0, 31) : clean;
    }

    // ------------------------------------------------------------------ Shared Import Helpers

    public static Workbook openWorkbook(File excelFile) throws Exception {
        String lower = excelFile.getName().toLowerCase();
        if (lower.endsWith(".xlsx")) {
            try (FileInputStream fis = new FileInputStream(excelFile)) {
                return new XSSFWorkbook(fis);
            }
        } else if (lower.endsWith(".xls")) {
            try (FileInputStream fis = new FileInputStream(excelFile)) {
                return new org.apache.poi.hssf.usermodel.HSSFWorkbook(fis);
            }
        }
        return WorkbookFactory.create(excelFile);
    }

    public static Map<String, Integer> readHeaderMap(Row header) {
        Map<String, Integer> map = new HashMap<>();
        if (header == null) return map;
        for (Cell c : header) {
            String h = cellString(c, "");
            if (!h.isEmpty()) map.put(normHeader(h), c.getColumnIndex());
        }
        return map;
    }

    public static String normHeader(String h) {
        return h == null ? "" : h.toLowerCase().replaceAll("\\(.*?\\)", "").replaceAll("[^a-z0-9%]", "");
    }

    public static int findCol(Map<String, Integer> header, String... aliases) {
        for (String a : aliases) {
            Integer idx = header.get(normHeader(a));
            if (idx != null) return idx;
        }
        return -1;
    }

    public static Cell getCell(Row row, int idx) {
        return (row == null || idx < 0) ? null : row.getCell(idx);
    }

    public static boolean hasValue(Cell cell) {
        return !cellString(cell, "").isBlank();
    }

    public static String cellString(Cell cell, String defaultVal) {
        if (cell == null) return defaultVal;
        CellType type = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        switch (type) {
            case STRING: {
                String s = cell.getStringCellValue().trim();
                return s.isEmpty() ? defaultVal : s;
            }
            case NUMERIC: {
                if (DateUtil.isCellDateFormatted(cell)) {
                    return cell.getLocalDateTimeCellValue().toLocalDate().toString();
                }
                double d = cell.getNumericCellValue();
                BigDecimal bd = BigDecimal.valueOf(d).stripTrailingZeros();
                return bd.toPlainString();
            }
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            default:
                return defaultVal;
        }
    }

    public static double cellDouble(Cell cell, double defaultVal) {
        if (cell == null) return defaultVal;
        CellType type = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        switch (type) {
            case NUMERIC:
                return cell.getNumericCellValue();
            case STRING: {
                String raw = cell.getStringCellValue().replace("₹", "").replace(",", "").trim();
                if (raw.isEmpty()) return defaultVal;
                try {
                    return Double.parseDouble(raw);
                } catch (Exception e) {
                    return defaultVal;
                }
            }
            default:
                return defaultVal;
        }
    }

    public static int cellInt(Cell cell, int defaultVal) {
        return (int) Math.round(cellDouble(cell, defaultVal));
    }

    public static boolean cellBoolean(Cell cell, boolean defaultVal) {
        String s = cellString(cell, "").toLowerCase();
        if (s.isEmpty()) return defaultVal;
        return s.equals("1") || s.equals("true") || s.equals("yes") || s.equals("active") || s.equals("y");
    }
}

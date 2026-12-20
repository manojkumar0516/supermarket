package com.cooldrinks.erp.utils;

import com.cooldrinks.erp.model.CompanySettings;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.List;

public class ExcelExporter {
    private static final Logger logger = LoggerFactory.getLogger(ExcelExporter.class);

    public static <T> boolean exportToExcel(String sheetTitle, List<String> headers, List<List<Object>> rows, File destinationFile) {
        return exportToExcelWithHeader(null, sheetTitle, "", headers, rows, destinationFile);
    }

    public static boolean exportToExcelWithHeader(CompanySettings company, String sheetTitle, String periodText, List<String> headers, List<List<Object>> rows, File destinationFile) {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet(sheetTitle);

            int startRowIndex = 0;

            // Company Header Row Style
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

                startRowIndex++; // blank spacing row
            }

            // Title Row Style
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);

            // Create Header Row
            Row headerRow = sheet.createRow(startRowIndex++);
            for (int i = 0; i < headers.size(); i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers.get(i));
                cell.setCellStyle(headerStyle);
            }

            // Create Data Rows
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

            // Auto-size columns
            for (int i = 0; i < headers.size(); i++) {
                sheet.autoSizeColumn(i);
            }

            // Write File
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
}

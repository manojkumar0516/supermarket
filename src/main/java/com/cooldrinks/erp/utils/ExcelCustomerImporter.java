package com.cooldrinks.erp.utils;

import com.cooldrinks.erp.model.Customer;
import com.cooldrinks.erp.repository.CustomerRepository;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

public class ExcelCustomerImporter {
    private static final Logger logger = LoggerFactory.getLogger(ExcelCustomerImporter.class);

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
            Sheet sheet = workbook.createSheet("Customers Template");

            CellStyle headerStyle = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setBold(true);
            font.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(font);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row headerRow = sheet.createRow(0);
            String[] headers = {
                "Code", "Customer Name", "Business Name", "Mobile",
                "GSTIN", "Address", "City", "Credit Limit", "Opening Balance"
            };

            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            Object[][] demoData = {
                {"CUST-001", "Ramesh Traders", "Ramesh Grocery", "9876543210", "33AAAAA0000A1Z5", "12 Main St", "Madurai", 50000.0, 0.0},
                {"CUST-002", "Suresh Retail", "Suresh Cool Drinks", "9876543211", "33BBBBB0000B1Z5", "45 Cross St", "Trichy", 30000.0, 1500.0},
                {"CUST-003", "Kannan Stores", "Kannan Supermarket", "9876543212", "33CCCCC0000C1Z5", "88 Market Road", "Madurai", 100000.0, 0.0}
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
            logger.error("Error generating customer sample template", e);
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

    public static ImportResult importCustomersFromExcel(File excelFile, CustomerRepository customerRepository) {
        ImportResult result = new ImportResult();
        try (Workbook workbook = openWorkbook(excelFile)) {

            Sheet sheet = workbook.getSheetAt(0);
            int totalRows = sheet.getLastRowNum();

            for (int i = 1; i <= totalRows; i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;

                try {
                    String code = getCellValueAsString(row.getCell(0), "CUST-" + (System.currentTimeMillis() % 10000));
                    String name = getCellValueAsString(row.getCell(1), "");
                    if (name.trim().isEmpty()) continue; // skip empty

                    String businessName = getCellValueAsString(row.getCell(2), name);
                    String mobile = getCellValueAsString(row.getCell(3), "");
                    String gstin = getCellValueAsString(row.getCell(4), "");
                    String address = getCellValueAsString(row.getCell(5), "");
                    String city = getCellValueAsString(row.getCell(6), "");
                    double creditLimit = getCellValueAsDouble(row.getCell(7), 50000.0);
                    double openingBalance = getCellValueAsDouble(row.getCell(8), 0.0);

                    Customer c = new Customer();
                    c.setCode(code);
                    c.setName(name);
                    c.setBusinessName(businessName);
                    c.setMobile(mobile);
                    c.setGstin(gstin);
                    c.setAddress(address);
                    c.setCity(city);
                    c.setCreditLimit(creditLimit);
                    c.setOpeningBalance(openingBalance);
                    c.setOpeningBalanceType("DEBIT");
                    c.setActive(true);

                    boolean ok = customerRepository.save(c);
                    if (ok) {
                        result.addSuccess();
                    } else {
                        result.addError("Row " + (i + 1) + ": Could not save customer '" + name + "'");
                    }
                } catch (Exception ex) {
                    result.addError("Row " + (i + 1) + ": " + ex.getMessage());
                }
            }
        } catch (Exception e) {
            logger.error("Error reading customer excel", e);
            result.addError("Excel File Read Error: " + e.getMessage());
        }
        return result;
    }

    public static boolean exportCustomersToExcel(File destinationFile, CustomerRepository customerRepository) {
        List<String> headers = List.of("Code", "Customer Name", "Business Name", "Mobile", "GSTIN", "Address", "City", "Credit Limit (₹)", "Opening Balance (₹)", "Outstanding Balance (₹)");
        List<List<Object>> rows = new ArrayList<>();
        for (Customer c : customerRepository.findAll()) {
            rows.add(List.of(
                c.getCode() != null ? c.getCode() : "",
                c.getName() != null ? c.getName() : "",
                c.getBusinessName() != null ? c.getBusinessName() : "",
                c.getMobile() != null ? c.getMobile() : "",
                c.getGstin() != null ? c.getGstin() : "",
                c.getAddress() != null ? c.getAddress() : "",
                c.getCity() != null ? c.getCity() : "",
                c.getCreditLimit(),
                c.getOpeningBalance(),
                c.getOutstanding()
            ));
        }
        return ExcelExporter.exportToExcel("Customers Master", headers, rows, destinationFile);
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

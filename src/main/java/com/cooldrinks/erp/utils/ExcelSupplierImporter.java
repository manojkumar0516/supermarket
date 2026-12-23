package com.cooldrinks.erp.utils;

import com.cooldrinks.erp.model.Supplier;
import com.cooldrinks.erp.repository.SupplierRepository;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Full-data Supplier Excel import / export / template.
 * Header-based matching supports both legacy 7-column files and full 12-column exports.
 */
public class ExcelSupplierImporter {
    private static final Logger logger = LoggerFactory.getLogger(ExcelSupplierImporter.class);

    static final String[] HEADERS = {
        "Code", "Supplier Name", "Mobile", "GSTIN", "PAN", "Address",
        "Credit Days", "Payment Terms", "Bank Details",
        "Opening Balance", "Payable Outstanding", "Active"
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
            {"SUP-001", "Karthigai Agency", "9840011223", "33AAACC1111A1Z5", "AAACC1111A", "Main Bazaar, Madurai", 30, "Credit", "", 0.0, 0.0, "YES"},
            {"SUP-002", "Vasu Enterprises", "9840022334", "33BBBPP2222B1Z5", "BBBPP2222B", "Market Road, Madurai", 15, "Cash/UPI", "", 0.0, 0.0, "YES"},
            {"SUP-003", "Santhi Traders", "9840033445", "33CCCSB3333C1Z5", "CCCSB3333C", "East Masi St, Madurai", 30, "Credit", "", 0.0, 0.0, "YES"}
        };
        return ExcelExporter.writeTemplateWorkbook("Suppliers Template", HEADERS, demoData, destinationFile);
    }

    public static ImportResult importSuppliersFromExcel(File excelFile, SupplierRepository supplierRepository) {
        ImportResult result = new ImportResult();
        try (Workbook workbook = ExcelExporter.openWorkbook(excelFile)) {
            Sheet sheet = workbook.getSheetAt(0);
            Map<String, Integer> h = ExcelExporter.readHeaderMap(sheet.getRow(0));

            int cCode = ExcelExporter.findCol(h, "Code", "Supplier Code");
            int cName = ExcelExporter.findCol(h, "Supplier Name", "Name");
            int cMobile = ExcelExporter.findCol(h, "Mobile", "Phone");
            int cGstin = ExcelExporter.findCol(h, "GSTIN");
            int cPan = ExcelExporter.findCol(h, "PAN");
            int cAddress = ExcelExporter.findCol(h, "Address");
            int cCreditDays = ExcelExporter.findCol(h, "Credit Days");
            int cTerms = ExcelExporter.findCol(h, "Payment Terms");
            int cBank = ExcelExporter.findCol(h, "Bank Details");
            int cOpening = ExcelExporter.findCol(h, "Opening Balance");
            int cActive = ExcelExporter.findCol(h, "Active", "Status");

            if (cName < 0) {
                // Legacy 7-column fallback order
                cCode = 0; cName = 1; cMobile = 2; cGstin = 3; cAddress = 4; cPan = 5; cOpening = 6;
            }

            List<Supplier> existingAll = supplierRepository.findAll();
            Map<String, Supplier> byCode = new HashMap<>();
            Map<String, Supplier> byName = new HashMap<>();
            for (Supplier es : existingAll) {
                if (es.getCode() != null && !es.getCode().isBlank()) byCode.put(es.getCode().trim().toLowerCase(), es);
                if (es.getName() != null && !es.getName().isBlank()) byName.put(es.getName().trim().toLowerCase(), es);
            }

            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;

                try {
                    String name = ExcelExporter.cellString(ExcelExporter.getCell(row, cName), "");
                    if (name.isBlank()) continue;

                    String rawCode = ExcelExporter.cellString(ExcelExporter.getCell(row, cCode), "");
                    Supplier existing = !rawCode.isBlank() ? byCode.get(rawCode.toLowerCase()) : null;
                    if (existing == null) existing = byName.get(name.toLowerCase());

                    String code = !rawCode.isBlank() ? rawCode
                            : (existing != null ? existing.getCode() : "SUP-" + ((System.currentTimeMillis() + i) % 100000));

                    Supplier s = existing != null ? existing : new Supplier();
                    s.setCode(code);
                    s.setName(name);
                    if (cMobile >= 0) s.setMobile(ExcelExporter.cellString(ExcelExporter.getCell(row, cMobile), nz(s.getMobile())));
                    if (cGstin >= 0) s.setGstin(ExcelExporter.cellString(ExcelExporter.getCell(row, cGstin), nz(s.getGstin())));
                    if (cPan >= 0) s.setPan(ExcelExporter.cellString(ExcelExporter.getCell(row, cPan), nz(s.getPan())));
                    if (cAddress >= 0) s.setAddress(ExcelExporter.cellString(ExcelExporter.getCell(row, cAddress), nz(s.getAddress())));
                    if (cCreditDays >= 0) s.setCreditDays(ExcelExporter.cellInt(ExcelExporter.getCell(row, cCreditDays), existing != null ? existing.getCreditDays() : 30));
                    if (cTerms >= 0) s.setPaymentTerms(ExcelExporter.cellString(ExcelExporter.getCell(row, cTerms), nz(s.getPaymentTerms())));
                    if (cBank >= 0) s.setBankDetails(ExcelExporter.cellString(ExcelExporter.getCell(row, cBank), nz(s.getBankDetails())));
                    s.setOpeningBalance(ExcelExporter.cellDouble(ExcelExporter.getCell(row, cOpening), existing != null ? existing.getOpeningBalance() : 0.0));
                    s.setActive(cActive < 0 || ExcelExporter.cellBoolean(ExcelExporter.getCell(row, cActive), true));

                    boolean ok = (existing != null) ? supplierRepository.update(s) : supplierRepository.save(s);
                    if (ok) {
                        if (existing != null) result.addUpdated(); else result.addInserted();
                        byCode.put(s.getCode().toLowerCase(), s);
                        byName.put(s.getName().toLowerCase(), s);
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
        List<String> headers = List.of(HEADERS);
        List<List<Object>> rows = new ArrayList<>();
        for (Supplier s : supplierRepository.findAll()) {
            rows.add(List.of(
                nz(s.getCode()),
                nz(s.getName()),
                nz(s.getMobile()),
                nz(s.getGstin()),
                nz(s.getPan()),
                nz(s.getAddress()),
                s.getCreditDays(),
                nz(s.getPaymentTerms()),
                nz(s.getBankDetails()),
                s.getOpeningBalance(),
                s.getOutstanding(),
                s.isActive() ? "YES" : "NO"
            ));
        }
        return ExcelExporter.exportToExcel("Suppliers Master", headers, rows, destinationFile);
    }

    private static String nz(String s) { return s == null ? "" : s.trim(); }
}

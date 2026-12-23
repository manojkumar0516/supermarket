package com.cooldrinks.erp.utils;

import com.cooldrinks.erp.model.Customer;
import com.cooldrinks.erp.repository.CustomerRepository;
import com.cooldrinks.erp.service.LoyaltyService;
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
 * Full-data Customer Excel import / export / template.
 * Header-based matching supports both older 9-column files and full 22-column exports.
 */
public class ExcelCustomerImporter {
    private static final Logger logger = LoggerFactory.getLogger(ExcelCustomerImporter.class);

    static final String[] HEADERS = {
        "Code", "Customer Name", "Business Name", "Mobile", "Alt Mobile",
        "Address", "Area", "City", "District", "State", "Pin",
        "GSTIN", "PAN", "Customer Type", "Price Level", "Credit Limit",
        "Payment Terms", "Opening Balance", "Opening Balance Type",
        "Loyalty Points", "Outstanding Balance", "Active"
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
            {"CUST-001", "Ramesh Traders", "Ramesh Grocery", "9876543210", "", "12 Main St", "Main Bazaar", "Madurai", "Madurai", "Tamil Nadu", "625001", "33AAAAA0000A1Z5", "", "WHOLESALE", "Wholesale", 50000.0, "CREDIT", 0.0, "DEBIT", 25, 0.0, "YES"},
            {"CUST-002", "Suresh Retail", "Suresh Cool Drinks", "9876543211", "", "45 Cross St", "Anna Nagar", "Madurai", "Madurai", "Tamil Nadu", "625020", "", "", "RETAIL", "Retail", 30000.0, "IMMEDIATE", 1500.0, "DEBIT", 10, 1500.0, "YES"},
            {"CUST-003", "Kannan Stores", "Kannan Supermarket", "9876543212", "", "88 Market Road", "Periyar", "Madurai", "Madurai", "Tamil Nadu", "625001", "33CCCCC0000C1Z5", "", "RETAIL", "Retail", 100000.0, "IMMEDIATE", 0.0, "DEBIT", 0, 0.0, "YES"}
        };
        return ExcelExporter.writeTemplateWorkbook("Customers Template", HEADERS, demoData, destinationFile);
    }

    public static ImportResult importCustomersFromExcel(File excelFile, CustomerRepository customerRepository) {
        ImportResult result = new ImportResult();
        try (Workbook workbook = ExcelExporter.openWorkbook(excelFile)) {
            Sheet sheet = workbook.getSheetAt(0);
            Map<String, Integer> h = ExcelExporter.readHeaderMap(sheet.getRow(0));

            int cCode = ExcelExporter.findCol(h, "Code", "Customer Code");
            int cName = ExcelExporter.findCol(h, "Customer Name", "Name");
            int cBusiness = ExcelExporter.findCol(h, "Business Name", "Shop Name");
            int cMobile = ExcelExporter.findCol(h, "Mobile", "Phone");
            int cAltMobile = ExcelExporter.findCol(h, "Alt Mobile", "Alt Phone");
            int cAddress = ExcelExporter.findCol(h, "Address");
            int cArea = ExcelExporter.findCol(h, "Area");
            int cCity = ExcelExporter.findCol(h, "City");
            int cDistrict = ExcelExporter.findCol(h, "District");
            int cState = ExcelExporter.findCol(h, "State");
            int cPin = ExcelExporter.findCol(h, "Pin", "Pincode");
            int cGstin = ExcelExporter.findCol(h, "GSTIN");
            int cPan = ExcelExporter.findCol(h, "PAN");
            int cType = ExcelExporter.findCol(h, "Customer Type", "Type");
            int cPriceLevel = ExcelExporter.findCol(h, "Price Level");
            int cCredit = ExcelExporter.findCol(h, "Credit Limit");
            int cTerms = ExcelExporter.findCol(h, "Payment Terms");
            int cOpening = ExcelExporter.findCol(h, "Opening Balance");
            int cOpenType = ExcelExporter.findCol(h, "Opening Balance Type");
            int cPoints = ExcelExporter.findCol(h, "Loyalty Points", "Points");
            int cActive = ExcelExporter.findCol(h, "Active", "Status");

            if (cName < 0) {
                // Backward compatibility for headerless legacy 9-column files
                cCode = 0; cName = 1; cBusiness = 2; cMobile = 3;
                cGstin = 4; cAddress = 5; cCity = 6; cCredit = 7; cOpening = 8;
            }

            List<Customer> existingAll = customerRepository.findAll();
            Map<String, Customer> byCode = new HashMap<>();
            Map<String, Customer> byMobile = new HashMap<>();
            for (Customer ec : existingAll) {
                if (ec.getCode() != null && !ec.getCode().isBlank()) byCode.put(ec.getCode().trim().toLowerCase(), ec);
                if (ec.getMobile() != null && !ec.getMobile().isBlank() && !"9999999999".equals(ec.getMobile().trim())) {
                    byMobile.put(ec.getMobile().trim(), ec);
                }
            }

            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;

                try {
                    String name = ExcelExporter.cellString(ExcelExporter.getCell(row, cName), "");
                    if (name.isBlank()) continue;

                    String rawCode = ExcelExporter.cellString(ExcelExporter.getCell(row, cCode), "");
                    if ("WALK-IN".equalsIgnoreCase(rawCode)) continue; // keep default Walk-in intact

                    String mobile = ExcelExporter.cellString(ExcelExporter.getCell(row, cMobile), "");
                    Customer existing = !rawCode.isBlank() ? byCode.get(rawCode.toLowerCase()) : null;
                    if (existing == null && !mobile.isBlank() && !"9999999999".equals(mobile)) {
                        existing = byMobile.get(mobile);
                    }

                    String code = !rawCode.isBlank() ? rawCode
                            : (existing != null ? existing.getCode() : "CUST-" + ((System.currentTimeMillis() + i) % 100000));

                    Customer c = existing != null ? existing : new Customer();
                    c.setCode(code);
                    c.setName(name);
                    c.setBusinessName(ExcelExporter.cellString(ExcelExporter.getCell(row, cBusiness), existing != null ? nz(existing.getBusinessName()) : name));
                    if (cMobile >= 0) c.setMobile(mobile);
                    if (cAltMobile >= 0) c.setAltMobile(ExcelExporter.cellString(ExcelExporter.getCell(row, cAltMobile), nz(c.getAltMobile())));
                    if (cAddress >= 0) c.setAddress(ExcelExporter.cellString(ExcelExporter.getCell(row, cAddress), nz(c.getAddress())));
                    if (cArea >= 0) c.setArea(ExcelExporter.cellString(ExcelExporter.getCell(row, cArea), nz(c.getArea())));
                    if (cCity >= 0) c.setCity(ExcelExporter.cellString(ExcelExporter.getCell(row, cCity), nz(c.getCity())));
                    if (cDistrict >= 0) c.setDistrict(ExcelExporter.cellString(ExcelExporter.getCell(row, cDistrict), nz(c.getDistrict())));
                    if (cState >= 0) c.setState(ExcelExporter.cellString(ExcelExporter.getCell(row, cState), nz(c.getState())));
                    if (cPin >= 0) c.setPin(ExcelExporter.cellString(ExcelExporter.getCell(row, cPin), nz(c.getPin())));
                    if (cGstin >= 0) c.setGstin(ExcelExporter.cellString(ExcelExporter.getCell(row, cGstin), nz(c.getGstin())));
                    if (cPan >= 0) c.setPan(ExcelExporter.cellString(ExcelExporter.getCell(row, cPan), nz(c.getPan())));
                    c.setCustomerType(ExcelExporter.cellString(ExcelExporter.getCell(row, cType), existing != null && existing.getCustomerType() != null ? existing.getCustomerType() : "Retailer"));
                    c.setPriceLevel(ExcelExporter.cellString(ExcelExporter.getCell(row, cPriceLevel), existing != null && existing.getPriceLevel() != null ? existing.getPriceLevel() : "Retail"));
                    c.setCreditLimit(ExcelExporter.cellDouble(ExcelExporter.getCell(row, cCredit), existing != null ? existing.getCreditLimit() : 50000.0));
                    c.setPaymentTerms(ExcelExporter.cellString(ExcelExporter.getCell(row, cTerms), existing != null && existing.getPaymentTerms() != null ? existing.getPaymentTerms() : "IMMEDIATE"));
                    c.setOpeningBalance(ExcelExporter.cellDouble(ExcelExporter.getCell(row, cOpening), existing != null ? existing.getOpeningBalance() : 0.0));
                    c.setOpeningBalanceType(ExcelExporter.cellString(ExcelExporter.getCell(row, cOpenType), existing != null && existing.getOpeningBalanceType() != null ? existing.getOpeningBalanceType() : "DEBIT"));
                    c.setActive(cActive < 0 || ExcelExporter.cellBoolean(ExcelExporter.getCell(row, cActive), true));

                    boolean ok = (existing != null) ? customerRepository.update(c) : customerRepository.save(c);
                    if (ok) {
                        if (cPoints >= 0 && ExcelExporter.hasValue(ExcelExporter.getCell(row, cPoints)) && c.getId() > 0) {
                            int targetPts = Math.max(0, ExcelExporter.cellInt(ExcelExporter.getCell(row, cPoints), 0));
                            int curPts = LoyaltyService.getBalance(c.getId());
                            if (targetPts != curPts) {
                                LoyaltyService.adjust(c.getId(), targetPts - curPts, "Excel Customer Import", "ADMIN");
                            }
                        }
                        if (existing != null) result.addUpdated(); else result.addInserted();
                        byCode.put(c.getCode().toLowerCase(), c);
                        if (c.getMobile() != null && !c.getMobile().isBlank()) byMobile.put(c.getMobile(), c);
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
        List<String> headers = List.of(HEADERS);
        List<List<Object>> rows = new ArrayList<>();
        for (Customer c : customerRepository.findAll()) {
            int pts = c.getId() > 0 ? LoyaltyService.getBalance(c.getId()) : 0;
            rows.add(List.of(
                nz(c.getCode()),
                nz(c.getName()),
                nz(c.getBusinessName()),
                nz(c.getMobile()),
                nz(c.getAltMobile()),
                nz(c.getAddress()),
                nz(c.getArea()),
                nz(c.getCity()),
                nz(c.getDistrict()),
                nz(c.getState()),
                nz(c.getPin()),
                nz(c.getGstin()),
                nz(c.getPan()),
                nz(c.getCustomerType()),
                nz(c.getPriceLevel()),
                c.getCreditLimit(),
                nz(c.getPaymentTerms()),
                c.getOpeningBalance(),
                nz(c.getOpeningBalanceType()).isEmpty() ? "DEBIT" : nz(c.getOpeningBalanceType()),
                pts,
                c.getOutstanding(),
                c.isActive() ? "YES" : "NO"
            ));
        }
        return ExcelExporter.exportToExcel("Customers Master", headers, rows, destinationFile);
    }

    private static String nz(String s) { return s == null ? "" : s.trim(); }
}

package com.cooldrinks.erp.repository;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.Sale;
import com.cooldrinks.erp.model.SaleItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class SalesRepository {
    private static final Logger logger = LoggerFactory.getLogger(SalesRepository.class);
    private final ProductRepository productRepository = new ProductRepository();
    private final CustomerRepository customerRepository = new CustomerRepository();

    private String lastErrorMessage = null;

    public String getLastErrorMessage() {
        return lastErrorMessage;
    }

    public boolean saveSaleInTransaction(Sale sale) {
        lastErrorMessage = null;
        try {
            DatabaseManager.executeTransaction(conn -> {
                // Auto-resolve duplicate invoice number conflict
                if (sale.getInvoiceNo() != null && !sale.getInvoiceNo().trim().isEmpty()) {
                    String checkSql = "SELECT COUNT(*) FROM sales WHERE invoice_no = ? AND id != ?;";
                    try (PreparedStatement checkStmt = conn.prepareStatement(checkSql)) {
                        checkStmt.setString(1, sale.getInvoiceNo());
                        checkStmt.setInt(2, sale.getId());
                        try (ResultSet checkRs = checkStmt.executeQuery()) {
                            if (checkRs.next() && checkRs.getInt(1) > 0) {
                                SettingsRepository settingsRepo = new SettingsRepository();
                                String nextNo = settingsRepo.generateNextInvoiceNumber(conn);
                                sale.setInvoiceNo(nextNo);
                            }
                        }
                    }
                }

                // 1. Insert Sales Header
                String sqlSale = """
                    INSERT INTO sales (
                        invoice_no, invoice_date, customer_id, salesman_id, route_id, vehicle_id,
                        payment_type, reference_no, subtotal, discount, cgst, sgst, igst, round_off,
                        grand_total, paid_amount, balance_amount, status, bottles_issued, bottles_returned,
                        crates_issued, crates_returned, created_by
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
                """;
                try (PreparedStatement pstmt = conn.prepareStatement(sqlSale, Statement.RETURN_GENERATED_KEYS)) {
                    pstmt.setString(1, sale.getInvoiceNo());
                    pstmt.setString(2, sale.getInvoiceDate());
                    pstmt.setInt(3, sale.getCustomerId());
                    if (sale.getSalesmanId() != null && sale.getSalesmanId() > 0) pstmt.setInt(4, sale.getSalesmanId()); else pstmt.setNull(4, Types.INTEGER);
                    if (sale.getRouteId() != null && sale.getRouteId() > 0) pstmt.setInt(5, sale.getRouteId()); else pstmt.setNull(5, Types.INTEGER);
                    if (sale.getVehicleId() != null && sale.getVehicleId() > 0) pstmt.setInt(6, sale.getVehicleId()); else pstmt.setNull(6, Types.INTEGER);
                    pstmt.setString(7, sale.getPaymentType());
                    pstmt.setString(8, sale.getReferenceNo());
                    pstmt.setDouble(9, sale.getSubtotal());
                    pstmt.setDouble(10, sale.getDiscount());
                    pstmt.setDouble(11, sale.getCgst());
                    pstmt.setDouble(12, sale.getSgst());
                    pstmt.setDouble(13, sale.getIgst());
                    pstmt.setDouble(14, sale.getRoundOff());
                    pstmt.setDouble(15, sale.getGrandTotal());
                    pstmt.setDouble(16, sale.getPaidAmount());
                    pstmt.setDouble(17, sale.getBalanceAmount());
                    pstmt.setString(18, sale.getStatus());
                    pstmt.setInt(19, sale.getBottlesIssued());
                    pstmt.setInt(20, sale.getBottlesReturned());
                    pstmt.setInt(21, sale.getCratesIssued());
                    pstmt.setInt(22, sale.getCratesReturned());
                    pstmt.setString(23, sale.getCreatedBy());

                    pstmt.executeUpdate();
                    try (ResultSet keys = pstmt.getGeneratedKeys()) {
                        if (keys.next()) {
                            sale.setId(keys.getInt(1));
                        }
                    }
                }

                // 2. Insert Sale Items & Reduce Product Stock
                String sqlItem = """
                    INSERT INTO sale_items (
                        sale_id, product_id, hsn, batch_no, qty, unit, rate, discount,
                        taxable_amount, gst_percent, cgst, sgst, igst, total, mrp
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
                """;
                try (PreparedStatement pstmtItem = conn.prepareStatement(sqlItem)) {
                    for (SaleItem item : sale.getItems()) {
                        pstmtItem.setDouble(15, item.getMrp());
                        pstmtItem.setInt(1, sale.getId());
                        pstmtItem.setInt(2, item.getProductId());
                        pstmtItem.setString(3, item.getHsn());
                        pstmtItem.setString(4, item.getBatchNo());
                        pstmtItem.setInt(5, item.getQty());
                        pstmtItem.setString(6, item.getUnit());
                        pstmtItem.setDouble(7, item.getRate());
                        pstmtItem.setDouble(8, item.getDiscount());
                        pstmtItem.setDouble(9, item.getTaxableAmount());
                        pstmtItem.setDouble(10, item.getGstPercent());
                        pstmtItem.setDouble(11, item.getCgst());
                        pstmtItem.setDouble(12, item.getSgst());
                        pstmtItem.setDouble(13, item.getIgst());
                        pstmtItem.setDouble(14, item.getTotal());
                        pstmtItem.executeUpdate();

                        // Reduce Stock
                        int pieceQty = calculateStockPieceQty(conn, item.getProductId(), item.getUnit(), item.getQty());
                        productRepository.updateStock(conn, item.getProductId(), -pieceQty);
                    }
                }

                // 3. Update Customer Ledger if Credit / Balance > 0
                if (sale.getBalanceAmount() > 0 || "CREDIT".equalsIgnoreCase(sale.getPaymentType())) {
                    String sqlLedger = """
                        INSERT INTO customer_ledger (customer_id, date, particular, voucher_type, voucher_no, debit, credit, balance)
                        VALUES (?, ?, ?, 'SALE', ?, ?, ?, 
                            (SELECT COALESCE(SUM(debit - credit), 0) + ? FROM customer_ledger WHERE customer_id = ?));
                    """;
                    try (PreparedStatement pstmtLedger = conn.prepareStatement(sqlLedger)) {
                        pstmtLedger.setInt(1, sale.getCustomerId());
                        pstmtLedger.setString(2, sale.getInvoiceDate());
                        pstmtLedger.setString(3, "Sales Invoice " + sale.getInvoiceNo());
                        pstmtLedger.setString(4, sale.getInvoiceNo());
                        pstmtLedger.setDouble(5, sale.getGrandTotal());
                        pstmtLedger.setDouble(6, sale.getPaidAmount());
                        pstmtLedger.setDouble(7, sale.getBalanceAmount());
                        pstmtLedger.setInt(8, sale.getCustomerId());
                        pstmtLedger.executeUpdate();
                    }
                }

                // 3b. Retail / wholesale bill type, then loyalty points (earn / redeem) - same transaction as the bill
                savePriceType(conn, sale);
                com.cooldrinks.erp.service.LoyaltyService.applySale(conn, sale);

                // 4. Update Empty Bottle/Crate Balance for Customer
                int bottleNet = sale.getBottlesIssued() - sale.getBottlesReturned();
                int crateNet = sale.getCratesIssued() - sale.getCratesReturned();
                if (bottleNet != 0 || crateNet != 0) {
                    customerRepository.updateEmptyBalance(conn, sale.getCustomerId(), bottleNet, crateNet);

                    // Insert Empty Return record if returned items present
                    if (sale.getBottlesReturned() > 0 || sale.getCratesReturned() > 0) {
                        String sqlEmpty = """
                            INSERT INTO empty_returns (return_no, date, customer_id, item_type, issued_qty, returned_qty, balance, remarks, created_by)
                            VALUES (?, ?, ?, 'BOTTLE_CRATE', ?, ?, ?, ?, ?);
                        """;
                        try (PreparedStatement pstmtEmpty = conn.prepareStatement(sqlEmpty)) {
                            pstmtEmpty.setString(1, "RET-" + sale.getInvoiceNo().replace("/", "-") + "-" + (System.currentTimeMillis() % 10000));
                            pstmtEmpty.setString(2, sale.getInvoiceDate());
                            pstmtEmpty.setInt(3, sale.getCustomerId());
                            pstmtEmpty.setInt(4, sale.getBottlesIssued());
                            pstmtEmpty.setInt(5, sale.getBottlesReturned());
                            pstmtEmpty.setInt(6, bottleNet);
                            pstmtEmpty.setString(7, "Returned against invoice " + sale.getInvoiceNo());
                            pstmtEmpty.setString(8, sale.getCreatedBy());
                            pstmtEmpty.executeUpdate();
                        }
                    }
                }
            });
            return true;
        } catch (Exception e) {
            lastErrorMessage = e.getMessage();
            logger.error("Error committing sales transaction for invoice {}: {}", sale.getInvoiceNo(), e.getMessage(), e);
            return false;
        }
    }

    public boolean saveEstimateInTransaction(Sale estimate) {
        try {
            DatabaseManager.executeTransaction(conn -> {
                // 1. Insert Sales Header with status DUMMY_ESTIMATE
                String sqlSale = """
                    INSERT INTO sales (
                        invoice_no, invoice_date, customer_id, salesman_id, route_id, vehicle_id,
                        payment_type, reference_no, subtotal, discount, cgst, sgst, igst, round_off,
                        grand_total, paid_amount, balance_amount, status, bottles_issued, bottles_returned,
                        crates_issued, crates_returned, created_by
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
                """;
                try (PreparedStatement pstmt = conn.prepareStatement(sqlSale, Statement.RETURN_GENERATED_KEYS)) {
                    pstmt.setString(1, estimate.getInvoiceNo());
                    pstmt.setString(2, estimate.getInvoiceDate());
                    pstmt.setInt(3, estimate.getCustomerId());
                    if (estimate.getSalesmanId() != null) pstmt.setInt(4, estimate.getSalesmanId()); else pstmt.setNull(4, Types.INTEGER);
                    if (estimate.getRouteId() != null) pstmt.setInt(5, estimate.getRouteId()); else pstmt.setNull(5, Types.INTEGER);
                    if (estimate.getVehicleId() != null) pstmt.setInt(6, estimate.getVehicleId()); else pstmt.setNull(6, Types.INTEGER);
                    pstmt.setString(7, estimate.getPaymentType());
                    pstmt.setString(8, estimate.getReferenceNo());
                    pstmt.setDouble(9, estimate.getSubtotal());
                    pstmt.setDouble(10, estimate.getDiscount());
                    pstmt.setDouble(11, estimate.getCgst());
                    pstmt.setDouble(12, estimate.getSgst());
                    pstmt.setDouble(13, estimate.getIgst());
                    pstmt.setDouble(14, estimate.getRoundOff());
                    pstmt.setDouble(15, estimate.getGrandTotal());
                    pstmt.setDouble(16, estimate.getPaidAmount());
                    pstmt.setDouble(17, estimate.getBalanceAmount());
                    pstmt.setString(18, "DUMMY_ESTIMATE");
                    pstmt.setInt(19, estimate.getBottlesIssued());
                    pstmt.setInt(20, estimate.getBottlesReturned());
                    pstmt.setInt(21, estimate.getCratesIssued());
                    pstmt.setInt(22, estimate.getCratesReturned());
                    pstmt.setString(23, estimate.getCreatedBy());

                    pstmt.executeUpdate();
                    try (ResultSet keys = pstmt.getGeneratedKeys()) {
                        if (keys.next()) {
                            estimate.setId(keys.getInt(1));
                        }
                    }
                }

                // 2. Insert Sale Items (Without stock or ledger posting!)
                String sqlItem = """
                    INSERT INTO sale_items (
                        sale_id, product_id, hsn, batch_no, qty, unit, rate, discount,
                        taxable_amount, gst_percent, cgst, sgst, igst, total
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
                """;
                try (PreparedStatement pstmtItem = conn.prepareStatement(sqlItem)) {
                    for (SaleItem item : estimate.getItems()) {
                        pstmtItem.setInt(1, estimate.getId());
                        pstmtItem.setInt(2, item.getProductId());
                        pstmtItem.setString(3, item.getHsn());
                        pstmtItem.setString(4, item.getBatchNo());
                        pstmtItem.setInt(5, item.getQty());
                        pstmtItem.setString(6, item.getUnit());
                        pstmtItem.setDouble(7, item.getRate());
                        pstmtItem.setDouble(8, item.getDiscount());
                        pstmtItem.setDouble(9, item.getTaxableAmount());
                        pstmtItem.setDouble(10, item.getGstPercent());
                        pstmtItem.setDouble(11, item.getCgst());
                        pstmtItem.setDouble(12, item.getSgst());
                        pstmtItem.setDouble(13, item.getIgst());
                        pstmtItem.setDouble(14, item.getTotal());
                        pstmtItem.executeUpdate();
                    }
                }
            });
            return true;
        } catch (SQLException e) {
            logger.error("Error saving estimate transaction: {}", estimate.getInvoiceNo(), e);
            return false;
        }
    }

    public boolean updateSaleInTransaction(Sale updatedSale) {
        lastErrorMessage = null;
        try {
            DatabaseManager.executeTransaction(conn -> {
                // 1. Fetch old sale to revert its stock, ledger, and container impacts
                Optional<Sale> oldSaleOpt = getSaleByInvoiceNo(updatedSale.getInvoiceNo());
                if (oldSaleOpt.isPresent()) {
                    Sale oldSale = oldSaleOpt.get();

                    // Revert old stock
                    for (SaleItem oldItem : oldSale.getItems()) {
                        int oldPieceQty = calculateStockPieceQty(conn, oldItem.getProductId(), oldItem.getUnit(), oldItem.getQty());
                        productRepository.updateStock(conn, oldItem.getProductId(), oldPieceQty);
                    }

                    // Revert old empty container balance
                    int oldBottleNet = oldSale.getBottlesIssued() - oldSale.getBottlesReturned();
                    int oldCrateNet = oldSale.getCratesIssued() - oldSale.getCratesReturned();
                    if (oldBottleNet != 0 || oldCrateNet != 0) {
                        customerRepository.updateEmptyBalance(conn, oldSale.getCustomerId(), -oldBottleNet, -oldCrateNet);
                    }

                    // Undo the old bill's loyalty points
                    com.cooldrinks.erp.service.LoyaltyService.reverseSale(conn, oldSale.getId(), oldSale.getInvoiceNo(), updatedSale.getCreatedBy());

                    // Remove old ledger entry
                    String deleteLedgerSql = "DELETE FROM customer_ledger WHERE voucher_no = ? AND voucher_type = 'SALE';";
                    try (PreparedStatement pstmt = conn.prepareStatement(deleteLedgerSql)) {
                        pstmt.setString(1, oldSale.getInvoiceNo());
                        pstmt.executeUpdate();
                    }

                    // Remove old empty return entry
                    String deleteEmptySql = "DELETE FROM empty_returns WHERE return_no = ?;";
                    try (PreparedStatement pstmt = conn.prepareStatement(deleteEmptySql)) {
                        pstmt.setString(1, "RET-" + oldSale.getInvoiceNo());
                        pstmt.executeUpdate();
                    }

                    // Remove old items
                    String deleteItemsSql = "DELETE FROM sale_items WHERE sale_id = ?;";
                    try (PreparedStatement pstmt = conn.prepareStatement(deleteItemsSql)) {
                        pstmt.setInt(1, oldSale.getId());
                        pstmt.executeUpdate();
                    }
                }

                // 2. Update Sales Header
                String sqlSale = """
                    UPDATE sales SET
                        invoice_date = ?, customer_id = ?, salesman_id = ?, route_id = ?, vehicle_id = ?,
                        payment_type = ?, reference_no = ?, subtotal = ?, discount = ?, cgst = ?, sgst = ?, igst = ?, round_off = ?,
                        grand_total = ?, paid_amount = ?, balance_amount = ?, status = ?, bottles_issued = ?, bottles_returned = ?,
                        crates_issued = ?, crates_returned = ?
                    WHERE invoice_no = ?;
                """;
                try (PreparedStatement pstmt = conn.prepareStatement(sqlSale)) {
                    pstmt.setString(1, updatedSale.getInvoiceDate());
                    pstmt.setInt(2, updatedSale.getCustomerId());
                    if (updatedSale.getSalesmanId() != null) pstmt.setInt(3, updatedSale.getSalesmanId()); else pstmt.setNull(3, Types.INTEGER);
                    if (updatedSale.getRouteId() != null) pstmt.setInt(4, updatedSale.getRouteId()); else pstmt.setNull(4, Types.INTEGER);
                    if (updatedSale.getVehicleId() != null) pstmt.setInt(5, updatedSale.getVehicleId()); else pstmt.setNull(5, Types.INTEGER);
                    pstmt.setString(6, updatedSale.getPaymentType());
                    pstmt.setString(7, updatedSale.getReferenceNo());
                    pstmt.setDouble(8, updatedSale.getSubtotal());
                    pstmt.setDouble(9, updatedSale.getDiscount());
                    pstmt.setDouble(10, updatedSale.getCgst());
                    pstmt.setDouble(11, updatedSale.getSgst());
                    pstmt.setDouble(12, updatedSale.getIgst());
                    pstmt.setDouble(13, updatedSale.getRoundOff());
                    pstmt.setDouble(14, updatedSale.getGrandTotal());
                    pstmt.setDouble(15, updatedSale.getPaidAmount());
                    pstmt.setDouble(16, updatedSale.getBalanceAmount());
                    pstmt.setString(17, updatedSale.getStatus());
                    pstmt.setInt(18, updatedSale.getBottlesIssued());
                    pstmt.setInt(19, updatedSale.getBottlesReturned());
                    pstmt.setInt(20, updatedSale.getCratesIssued());
                    pstmt.setInt(21, updatedSale.getCratesReturned());
                    pstmt.setString(22, updatedSale.getInvoiceNo());
                    pstmt.executeUpdate();
                }

                // Get Sale ID
                int saleId = updatedSale.getId();
                if (saleId <= 0 && oldSaleOpt.isPresent()) {
                    saleId = oldSaleOpt.get().getId();
                    updatedSale.setId(saleId);
                }

                // 3. Insert New Sale Items & Reduce Product Stock
                String sqlItem = """
                    INSERT INTO sale_items (
                        sale_id, product_id, hsn, batch_no, qty, unit, rate, discount,
                        taxable_amount, gst_percent, cgst, sgst, igst, total, mrp
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
                """;
                try (PreparedStatement pstmtItem = conn.prepareStatement(sqlItem)) {
                    for (SaleItem item : updatedSale.getItems()) {
                        pstmtItem.setDouble(15, item.getMrp());
                        pstmtItem.setInt(1, saleId);
                        pstmtItem.setInt(2, item.getProductId());
                        pstmtItem.setString(3, item.getHsn());
                        pstmtItem.setString(4, item.getBatchNo());
                        pstmtItem.setInt(5, item.getQty());
                        pstmtItem.setString(6, item.getUnit());
                        pstmtItem.setDouble(7, item.getRate());
                        pstmtItem.setDouble(8, item.getDiscount());
                        pstmtItem.setDouble(9, item.getTaxableAmount());
                        pstmtItem.setDouble(10, item.getGstPercent());
                        pstmtItem.setDouble(11, item.getCgst());
                        pstmtItem.setDouble(12, item.getSgst());
                        pstmtItem.setDouble(13, item.getIgst());
                        pstmtItem.setDouble(14, item.getTotal());
                        pstmtItem.executeUpdate();

                        // Reduce Stock
                        int pieceQty = calculateStockPieceQty(conn, item.getProductId(), item.getUnit(), item.getQty());
                        productRepository.updateStock(conn, item.getProductId(), -pieceQty);
                    }
                }

                // 4. Update Customer Ledger if Credit / Balance > 0
                if (updatedSale.getBalanceAmount() > 0 || "CREDIT".equalsIgnoreCase(updatedSale.getPaymentType())) {
                    String sqlLedger = """
                        INSERT INTO customer_ledger (customer_id, date, particular, voucher_type, voucher_no, debit, credit, balance)
                        VALUES (?, ?, ?, 'SALE', ?, ?, ?, 
                            (SELECT COALESCE(SUM(debit - credit), 0) + ? FROM customer_ledger WHERE customer_id = ?));
                    """;
                    try (PreparedStatement pstmtLedger = conn.prepareStatement(sqlLedger)) {
                        pstmtLedger.setInt(1, updatedSale.getCustomerId());
                        pstmtLedger.setString(2, updatedSale.getInvoiceDate());
                        pstmtLedger.setString(3, "Sales Invoice " + updatedSale.getInvoiceNo() + " (Updated)");
                        pstmtLedger.setString(4, updatedSale.getInvoiceNo());
                        pstmtLedger.setDouble(5, updatedSale.getGrandTotal());
                        pstmtLedger.setDouble(6, updatedSale.getPaidAmount());
                        pstmtLedger.setDouble(7, updatedSale.getBalanceAmount());
                        pstmtLedger.setInt(8, updatedSale.getCustomerId());
                        pstmtLedger.executeUpdate();
                    }
                }

                // 5. Update Empty Bottle/Crate Balance for Customer
                int bottleNet = updatedSale.getBottlesIssued() - updatedSale.getBottlesReturned();
                int crateNet = updatedSale.getCratesIssued() - updatedSale.getCratesReturned();
                if (bottleNet != 0 || crateNet != 0) {
                    customerRepository.updateEmptyBalance(conn, updatedSale.getCustomerId(), bottleNet, crateNet);

                    if (updatedSale.getBottlesReturned() > 0 || updatedSale.getCratesReturned() > 0) {
                        String sqlEmpty = """
                            INSERT INTO empty_returns (return_no, date, customer_id, item_type, issued_qty, returned_qty, balance, remarks, created_by)
                            VALUES (?, ?, ?, 'BOTTLE_CRATE', ?, ?, ?, ?, ?);
                        """;
                        try (PreparedStatement pstmtEmpty = conn.prepareStatement(sqlEmpty)) {
                            pstmtEmpty.setString(1, "RET-" + updatedSale.getInvoiceNo());
                            pstmtEmpty.setString(2, updatedSale.getInvoiceDate());
                            pstmtEmpty.setInt(3, updatedSale.getCustomerId());
                            pstmtEmpty.setInt(4, updatedSale.getBottlesIssued());
                            pstmtEmpty.setInt(5, updatedSale.getBottlesReturned());
                            pstmtEmpty.setInt(6, bottleNet);
                            pstmtEmpty.setString(7, "Returned against invoice " + updatedSale.getInvoiceNo());
                            pstmtEmpty.setString(8, updatedSale.getCreatedBy());
                            pstmtEmpty.executeUpdate();
                        }
                    }
                }
                // Re-apply bill type and loyalty points for the edited bill
                savePriceType(conn, updatedSale);
                com.cooldrinks.erp.service.LoyaltyService.applySale(conn, updatedSale);
            });
            return true;
        } catch (SQLException e) {
            lastErrorMessage = e.getMessage();
            logger.error("Error updating sales transaction: {}", updatedSale.getInvoiceNo(), e);
            return false;
        }
    }

    public boolean deleteSaleInTransaction(String invoiceNo) {
        try {
            DatabaseManager.executeTransaction(conn -> {
                Optional<Sale> saleOpt = getSaleByInvoiceNo(invoiceNo);
                if (saleOpt.isPresent()) {
                    Sale sale = saleOpt.get();

                    // 1. Revert stock
                    for (SaleItem item : sale.getItems()) {
                        int pieceQty = calculateStockPieceQty(conn, item.getProductId(), item.getUnit(), item.getQty());
                        productRepository.updateStock(conn, item.getProductId(), pieceQty);
                    }

                    // 2. Revert container balances
                    int bottleNet = sale.getBottlesIssued() - sale.getBottlesReturned();
                    int crateNet = sale.getCratesIssued() - sale.getCratesReturned();
                    if (bottleNet != 0 || crateNet != 0) {
                        customerRepository.updateEmptyBalance(conn, sale.getCustomerId(), -bottleNet, -crateNet);
                    }

                    // 3. Delete customer ledger entry
                    String deleteLedgerSql = "DELETE FROM customer_ledger WHERE voucher_no = ? AND voucher_type = 'SALE';";
                    try (PreparedStatement pstmt = conn.prepareStatement(deleteLedgerSql)) {
                        pstmt.setString(1, invoiceNo);
                        pstmt.executeUpdate();
                    }

                    // 4. Delete empty returns
                    String deleteEmptySql = "DELETE FROM empty_returns WHERE return_no = ?;";
                    try (PreparedStatement pstmt = conn.prepareStatement(deleteEmptySql)) {
                        pstmt.setString(1, "RET-" + invoiceNo);
                        pstmt.executeUpdate();
                    }

                    // 5. Delete sale items
                    String deleteItemsSql = "DELETE FROM sale_items WHERE sale_id = ?;";
                    try (PreparedStatement pstmt = conn.prepareStatement(deleteItemsSql)) {
                        pstmt.setInt(1, sale.getId());
                        pstmt.executeUpdate();
                    }

                    // 5b. Undo loyalty points given / used by this bill
                    com.cooldrinks.erp.service.LoyaltyService.reverseSale(conn, sale.getId(), sale.getInvoiceNo(), sale.getCreatedBy());

                    // 6. Delete sale header
                    String deleteSaleSql = "DELETE FROM sales WHERE id = ?;";
                    try (PreparedStatement pstmt = conn.prepareStatement(deleteSaleSql)) {
                        pstmt.setInt(1, sale.getId());
                        pstmt.executeUpdate();
                    }
                }
            });
            return true;
        } catch (SQLException e) {
            logger.error("Error deleting sales transaction: {}", invoiceNo, e);
            return false;
        }
    }

    public List<Sale> findAllSales() {
        List<Sale> list = new ArrayList<>();
        String sql = """
            SELECT s.*, c.name as customer_name, c.gstin as customer_gstin,
                   sm.name as salesman_name, r.name as route_name
            FROM sales s
            LEFT JOIN customers c ON s.customer_id = c.id
            LEFT JOIN salesmen sm ON s.salesman_id = sm.id
            LEFT JOIN routes r ON s.route_id = r.id
            WHERE s.status != 'DUMMY_ESTIMATE' AND s.invoice_no NOT LIKE 'EST/%'
            ORDER BY s.id DESC;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(mapResultSetToSale(rs));
            }
        } catch (SQLException e) {
            logger.error("Error listing sales", e);
        }
        return list;
    }

    public List<Sale> findRecentSales(int limit) {
        List<Sale> list = new ArrayList<>();
        String sql = """
            SELECT s.*, c.name as customer_name, c.gstin as customer_gstin,
                   sm.name as salesman_name, r.name as route_name
            FROM sales s
            LEFT JOIN customers c ON s.customer_id = c.id
            LEFT JOIN salesmen sm ON s.salesman_id = sm.id
            LEFT JOIN routes r ON s.route_id = r.id
            WHERE s.status != 'DUMMY_ESTIMATE' AND s.invoice_no NOT LIKE 'EST/%'
            ORDER BY s.id DESC LIMIT ?;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, limit);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    list.add(mapResultSetToSale(rs));
                }
            }
        } catch (SQLException e) {
            logger.error("Error listing recent sales", e);
        }
        return list;
    }

    public List<Sale> findEstimateSales() {
        List<Sale> list = new ArrayList<>();
        String sql = """
            SELECT s.*, c.name as customer_name, c.gstin as customer_gstin,
                   sm.name as salesman_name, r.name as route_name
            FROM sales s
            LEFT JOIN customers c ON s.customer_id = c.id
            LEFT JOIN salesmen sm ON s.salesman_id = sm.id
            LEFT JOIN routes r ON s.route_id = r.id
            WHERE s.status = 'DUMMY_ESTIMATE' OR s.invoice_no LIKE 'EST/%'
            ORDER BY s.id DESC;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(mapResultSetToSale(rs));
            }
        } catch (SQLException e) {
            logger.error("Error listing estimate sales", e);
        }
        return list;
    }

    public Optional<Sale> getSaleByInvoiceNo(String invoiceNo) {
        String sql = """
            SELECT s.*, c.name as customer_name, c.gstin as customer_gstin,
                   sm.name as salesman_name, r.name as route_name
            FROM sales s
            LEFT JOIN customers c ON s.customer_id = c.id
            LEFT JOIN salesmen sm ON s.salesman_id = sm.id
            LEFT JOIN routes r ON s.route_id = r.id
            WHERE s.invoice_no = ?;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, invoiceNo);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    Sale sale = mapResultSetToSale(rs);
                    sale.setItems(getSaleItems(conn, sale.getId()));
                    return Optional.of(sale);
                }
            }
        } catch (SQLException e) {
            logger.error("Error fetching sale by invoice: {}", invoiceNo, e);
        }
        return Optional.empty();
    }

    public List<SaleItem> getSaleItems(Connection conn, int saleId) throws SQLException {
        List<SaleItem> items = new ArrayList<>();
        String sql = """
            SELECT si.*, p.name as product_name, p.name_tamil as product_name_tamil, p.code as product_code,
                   p.mrp as product_mrp, p.pack_size as product_pack
            FROM sale_items si
            LEFT JOIN products p ON si.product_id = p.id
            WHERE si.sale_id = ?;
        """;
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, saleId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    SaleItem item = new SaleItem();
                    item.setId(rs.getInt("id"));
                    item.setSaleId(rs.getInt("sale_id"));
                    item.setProductId(rs.getInt("product_id"));
                    item.setProductName(rs.getString("product_name"));
                    item.setProductCode(rs.getString("product_code"));
                    item.setProductNameTamil(rs.getString("product_name_tamil"));
                    item.setHsn(rs.getString("hsn"));
                    item.setBatchNo(rs.getString("batch_no"));
                    item.setQty(rs.getInt("qty"));
                    item.setUnit(rs.getString("unit"));
                    item.setRate(rs.getDouble("rate"));
                    item.setDiscount(rs.getDouble("discount"));
                    item.setTaxableAmount(rs.getDouble("taxable_amount"));
                    item.setGstPercent(rs.getDouble("gst_percent"));
                    item.setCgst(rs.getDouble("cgst"));
                    item.setSgst(rs.getDouble("sgst"));
                    item.setIgst(rs.getDouble("igst"));
                    item.setTotal(rs.getDouble("total"));
                    // MRP saved with the bill; older bills fall back to the product's MRP today.
                    double mrp = 0;
                    try { mrp = rs.getDouble("mrp"); } catch (SQLException ignored) {}
                    if (mrp <= 0) {
                        double pm = rs.getDouble("product_mrp");
                        int pack = Math.max(1, rs.getInt("product_pack"));
                        mrp = "BOX".equalsIgnoreCase(item.getUnit()) ? pm * pack : pm;
                    }
                    item.setMrp(mrp);
                    items.add(item);
                }
            }
        }
        return items;
    }

    private static void savePriceType(Connection conn, Sale sale) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE sales SET price_type = ?, cash_received = ? WHERE id = ?;")) {
            ps.setString(1, sale.isWholesale() ? "WHOLESALE" : "RETAIL");
            ps.setDouble(2, Math.max(0, sale.getCashReceived()));
            ps.setInt(3, sale.getId());
            ps.executeUpdate();
        }
    }

    /** All bills of one customer, newest first (for the customer account screen). */
    public List<Sale> findByCustomer(int customerId) {
        List<Sale> list = new ArrayList<>();
        String sql = """
            SELECT s.*, c.name as customer_name, c.gstin as customer_gstin,
                   sm.name as salesman_name, r.name as route_name
            FROM sales s
            LEFT JOIN customers c ON s.customer_id = c.id
            LEFT JOIN salesmen sm ON s.salesman_id = sm.id
            LEFT JOIN routes r ON s.route_id = r.id
            WHERE s.customer_id = ? AND s.status != 'DUMMY_ESTIMATE' AND s.invoice_no NOT LIKE 'EST/%'
            ORDER BY s.id DESC;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, customerId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) list.add(mapResultSetToSale(rs));
            }
        } catch (SQLException e) {
            logger.error("Error listing bills of customer {}", customerId, e);
        }
        return list;
    }

    public List<SaleItem> findSaleItemsBySaleId(int saleId) {
        try (Connection conn = DatabaseManager.getConnection()) {
            return getSaleItems(conn, saleId);
        } catch (SQLException e) {
            logger.error("Error fetching sale items for saleId: {}", saleId, e);
            return new ArrayList<>();
        }
    }

    private Sale mapResultSetToSale(ResultSet rs) throws SQLException {
        Sale s = new Sale();
        s.setId(rs.getInt("id"));
        s.setInvoiceNo(rs.getString("invoice_no"));
        s.setInvoiceDate(rs.getString("invoice_date"));
        s.setCustomerId(rs.getInt("customer_id"));
        s.setCustomerName(rs.getString("customer_name"));
        s.setCustomerGstin(rs.getString("customer_gstin"));
        int smId = rs.getInt("salesman_id"); if (!rs.wasNull()) s.setSalesmanId(smId);
        s.setSalesmanName(rs.getString("salesman_name"));
        int rId = rs.getInt("route_id"); if (!rs.wasNull()) s.setRouteId(rId);
        s.setRouteName(rs.getString("route_name"));
        int vId = rs.getInt("vehicle_id"); if (!rs.wasNull()) s.setVehicleId(vId);
        s.setPaymentType(rs.getString("payment_type"));
        try {
            s.setPointsRedeemed(rs.getInt("points_redeemed"));
            s.setPointsValue(rs.getDouble("points_value"));
            s.setPointsEarned(rs.getInt("points_earned"));
        } catch (SQLException ignored) {}
        try {
            s.setPriceType(rs.getString("price_type"));
            s.setCashReceived(rs.getDouble("cash_received"));
        } catch (SQLException ignored) {}
        s.setReferenceNo(rs.getString("reference_no"));
        s.setSubtotal(rs.getDouble("subtotal"));
        s.setDiscount(rs.getDouble("discount"));
        s.setCgst(rs.getDouble("cgst"));
        s.setSgst(rs.getDouble("sgst"));
        s.setIgst(rs.getDouble("igst"));
        s.setRoundOff(rs.getDouble("round_off"));
        s.setGrandTotal(rs.getDouble("grand_total"));
        s.setPaidAmount(rs.getDouble("paid_amount"));
        s.setBalanceAmount(rs.getDouble("balance_amount"));
        s.setStatus(rs.getString("status"));
        s.setBottlesIssued(rs.getInt("bottles_issued"));
        s.setBottlesReturned(rs.getInt("bottles_returned"));
        s.setCratesIssued(rs.getInt("crates_issued"));
        s.setCratesReturned(rs.getInt("crates_returned"));
        s.setCreatedBy(rs.getString("created_by"));
        s.setCreatedAt(rs.getString("created_at"));
        return s;
    }

    private int calculateStockPieceQty(Connection conn, int productId, String unit, int qty) throws SQLException {
        if (unit != null) {
            String u = unit.trim().toUpperCase();
            if (u.contains("BOX") || u.contains("CASE") || u.contains("CRATE")) {
                String sql = "SELECT pack_size FROM products WHERE id = ?;";
                try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                    pstmt.setInt(1, productId);
                    try (ResultSet rs = pstmt.executeQuery()) {
                        if (rs.next()) {
                            int pack = rs.getInt("pack_size");
                            return qty * (pack > 0 ? pack : 1);
                        }
                    }
                }
            } else if (u.endsWith("KG")) {
                try {
                    double kg = Double.parseDouble(u.substring(0, u.length() - 2).trim());
                    return (int) Math.round(qty * kg);
                } catch (NumberFormatException ignored) {}
            } else if (u.endsWith("G")) {
                try {
                    double gm = Double.parseDouble(u.substring(0, u.length() - 1).trim());
                    return (int) Math.round(qty * (gm / 1000.0));
                } catch (NumberFormatException ignored) {}
            }
        }
        return qty;
    }
}

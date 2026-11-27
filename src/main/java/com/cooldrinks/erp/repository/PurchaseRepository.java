package com.cooldrinks.erp.repository;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.Purchase;
import com.cooldrinks.erp.model.PurchaseItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class PurchaseRepository {
    private static final Logger logger = LoggerFactory.getLogger(PurchaseRepository.class);
    private final ProductRepository productRepository = new ProductRepository();

    public boolean savePurchaseInTransaction(Purchase purchase) {
        try {
            DatabaseManager.executeTransaction(conn -> {
                // 1. Insert Purchase Header
                String sqlPur = """
                    INSERT INTO purchases (
                        invoice_no, invoice_date, due_date, supplier_id, subtotal, discount,
                        cgst, sgst, igst, grand_total, paid_amount, balance_amount, status, created_by
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
                """;
                try (PreparedStatement pstmt = conn.prepareStatement(sqlPur, Statement.RETURN_GENERATED_KEYS)) {
                    pstmt.setString(1, purchase.getInvoiceNo());
                    pstmt.setString(2, purchase.getInvoiceDate());
                    pstmt.setString(3, purchase.getDueDate());
                    pstmt.setInt(4, purchase.getSupplierId());
                    pstmt.setDouble(5, purchase.getSubtotal());
                    pstmt.setDouble(6, purchase.getDiscount());
                    pstmt.setDouble(7, purchase.getCgst());
                    pstmt.setDouble(8, purchase.getSgst());
                    pstmt.setDouble(9, purchase.getIgst());
                    pstmt.setDouble(10, purchase.getGrandTotal());
                    pstmt.setDouble(11, purchase.getPaidAmount());
                    pstmt.setDouble(12, purchase.getBalanceAmount());
                    pstmt.setString(13, purchase.getStatus());
                    pstmt.setString(14, purchase.getCreatedBy());
                    pstmt.executeUpdate();

                    try (ResultSet keys = pstmt.getGeneratedKeys()) {
                        if (keys.next()) {
                            purchase.setId(keys.getInt(1));
                        }
                    }
                }

                // 2. Insert Items, Increase Stock & Add/Update Batches
                String sqlItem = """
                    INSERT INTO purchase_items (
                        purchase_id, product_id, hsn, batch_no, expiry_date, qty, unit,
                        purchase_rate, discount, taxable_amount, gst_percent, total
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
                """;
                try (PreparedStatement pstmtItem = conn.prepareStatement(sqlItem)) {
                    for (PurchaseItem item : purchase.getItems()) {
                        pstmtItem.setInt(1, purchase.getId());
                        pstmtItem.setInt(2, item.getProductId());
                        pstmtItem.setString(3, item.getHsn());
                        pstmtItem.setString(4, item.getBatchNo());
                        pstmtItem.setString(5, item.getExpiryDate());
                        pstmtItem.setInt(6, item.getQty());
                        pstmtItem.setString(7, item.getUnit());
                        pstmtItem.setDouble(8, item.getPurchaseRate());
                        pstmtItem.setDouble(9, item.getDiscount());
                        pstmtItem.setDouble(10, item.getTaxableAmount());
                        pstmtItem.setDouble(11, item.getGstPercent());
                        pstmtItem.setDouble(12, item.getTotal());
                        pstmtItem.executeUpdate();

                        int pieceQty = calculateStockPieceQty(conn, item.getProductId(), item.getUnit(), item.getQty());
                        double pieceRate = calculatePiecePurchaseRate(conn, item.getProductId(), item.getUnit(), item.getPurchaseRate());

                        // Increase Product Stock & Update Purchase Rate
                        productRepository.updateStockAndRate(conn, item.getProductId(), pieceQty, pieceRate);

                        // Save or Update Batch
                        if (item.getBatchNo() != null && !item.getBatchNo().trim().isEmpty()) {
                            saveBatch(conn, item.getProductId(), item.getBatchNo(), item.getExpiryDate(), pieceRate, pieceQty);
                        }
                    }
                }

                // 3. Update Supplier Ledger if balance / credit > 0
                if (purchase.getBalanceAmount() > 0 || purchase.getGrandTotal() > 0) {
                    String sqlLedger = """
                        INSERT INTO supplier_ledger (supplier_id, date, particular, voucher_type, voucher_no, debit, credit, balance)
                        VALUES (?, ?, ?, 'PURCHASE', ?, ?, ?,
                            (SELECT COALESCE(SUM(credit - debit), 0) + ? FROM supplier_ledger WHERE supplier_id = ?));
                    """;
                    try (PreparedStatement pstmtLedger = conn.prepareStatement(sqlLedger)) {
                        pstmtLedger.setInt(1, purchase.getSupplierId());
                        pstmtLedger.setString(2, purchase.getInvoiceDate());
                        pstmtLedger.setString(3, "Purchase Invoice " + purchase.getInvoiceNo());
                        pstmtLedger.setString(4, purchase.getInvoiceNo());
                        pstmtLedger.setDouble(5, purchase.getPaidAmount()); // Debit
                        pstmtLedger.setDouble(6, purchase.getGrandTotal()); // Credit
                        pstmtLedger.setDouble(7, purchase.getBalanceAmount()); // Balance increment
                        pstmtLedger.setInt(8, purchase.getSupplierId());
                        pstmtLedger.executeUpdate();
                    }
                }
            });
            return true;
        } catch (SQLException e) {
            logger.error("Error saving purchase transaction: {}", purchase.getInvoiceNo(), e);
            return false;
        }
    }

    public boolean updatePurchaseInTransaction(Purchase purchase) {
        try {
            DatabaseManager.executeTransaction(conn -> {
                // 1. Fetch old items to revert stock
                List<PurchaseItem> oldItems = findPurchaseItemsInConn(conn, purchase.getId());
                String oldInvoiceNo = purchase.getInvoiceNo();

                for (PurchaseItem oldItem : oldItems) {
                    int oldPieceQty = calculateStockPieceQty(conn, oldItem.getProductId(), oldItem.getUnit(), oldItem.getQty());
                    productRepository.updateStock(conn, oldItem.getProductId(), -oldPieceQty);
                    if (oldItem.getBatchNo() != null && !oldItem.getBatchNo().trim().isEmpty()) {
                        deductBatchStock(conn, oldItem.getProductId(), oldItem.getBatchNo(), oldPieceQty);
                    }
                }

                // 2. Delete old supplier ledger entry for this purchase invoice
                String delLedger = "DELETE FROM supplier_ledger WHERE voucher_type = 'PURCHASE' AND voucher_no = ?;";
                try (PreparedStatement pstmtLedger = conn.prepareStatement(delLedger)) {
                    pstmtLedger.setString(1, oldInvoiceNo);
                    pstmtLedger.executeUpdate();
                }

                // 3. Delete old purchase items
                String delItems = "DELETE FROM purchase_items WHERE purchase_id = ?;";
                try (PreparedStatement pstmtDel = conn.prepareStatement(delItems)) {
                    pstmtDel.setInt(1, purchase.getId());
                    pstmtDel.executeUpdate();
                }

                // 4. Update Purchases Header
                String sqlPur = """
                    UPDATE purchases SET
                        invoice_no = ?, invoice_date = ?, due_date = ?, supplier_id = ?, subtotal = ?, discount = ?,
                        cgst = ?, sgst = ?, igst = ?, grand_total = ?, paid_amount = ?, balance_amount = ?, status = ?, created_by = ?
                    WHERE id = ?;
                """;
                try (PreparedStatement pstmt = conn.prepareStatement(sqlPur)) {
                    pstmt.setString(1, purchase.getInvoiceNo());
                    pstmt.setString(2, purchase.getInvoiceDate());
                    pstmt.setString(3, purchase.getDueDate());
                    pstmt.setInt(4, purchase.getSupplierId());
                    pstmt.setDouble(5, purchase.getSubtotal());
                    pstmt.setDouble(6, purchase.getDiscount());
                    pstmt.setDouble(7, purchase.getCgst());
                    pstmt.setDouble(8, purchase.getSgst());
                    pstmt.setDouble(9, purchase.getIgst());
                    pstmt.setDouble(10, purchase.getGrandTotal());
                    pstmt.setDouble(11, purchase.getPaidAmount());
                    pstmt.setDouble(12, purchase.getBalanceAmount());
                    pstmt.setString(13, purchase.getStatus());
                    pstmt.setString(14, purchase.getCreatedBy());
                    pstmt.setInt(15, purchase.getId());
                    pstmt.executeUpdate();
                }

                // 5. Insert updated items & update stock/batches
                String sqlItem = """
                    INSERT INTO purchase_items (
                        purchase_id, product_id, hsn, batch_no, expiry_date, qty, unit,
                        purchase_rate, discount, taxable_amount, gst_percent, total
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
                """;
                try (PreparedStatement pstmtItem = conn.prepareStatement(sqlItem)) {
                    for (PurchaseItem item : purchase.getItems()) {
                        pstmtItem.setInt(1, purchase.getId());
                        pstmtItem.setInt(2, item.getProductId());
                        pstmtItem.setString(3, item.getHsn());
                        pstmtItem.setString(4, item.getBatchNo());
                        pstmtItem.setString(5, item.getExpiryDate());
                        pstmtItem.setInt(6, item.getQty());
                        pstmtItem.setString(7, item.getUnit());
                        pstmtItem.setDouble(8, item.getPurchaseRate());
                        pstmtItem.setDouble(9, item.getDiscount());
                        pstmtItem.setDouble(10, item.getTaxableAmount());
                        pstmtItem.setDouble(11, item.getGstPercent());
                        pstmtItem.setDouble(12, item.getTotal());
                        pstmtItem.executeUpdate();

                        int pieceQty = calculateStockPieceQty(conn, item.getProductId(), item.getUnit(), item.getQty());
                        double pieceRate = calculatePiecePurchaseRate(conn, item.getProductId(), item.getUnit(), item.getPurchaseRate());

                        // Increase Product Stock & Update Purchase Rate
                        productRepository.updateStockAndRate(conn, item.getProductId(), pieceQty, pieceRate);

                        // Save or Update Batch
                        if (item.getBatchNo() != null && !item.getBatchNo().trim().isEmpty()) {
                            saveBatch(conn, item.getProductId(), item.getBatchNo(), item.getExpiryDate(), pieceRate, pieceQty);
                        }
                    }
                }

                // 6. Update Supplier Ledger
                if (purchase.getBalanceAmount() > 0 || purchase.getGrandTotal() > 0) {
                    String sqlLedger = """
                        INSERT INTO supplier_ledger (supplier_id, date, particular, voucher_type, voucher_no, debit, credit, balance)
                        VALUES (?, ?, ?, 'PURCHASE', ?, ?, ?,
                            (SELECT COALESCE(SUM(credit - debit), 0) + ? FROM supplier_ledger WHERE supplier_id = ?));
                    """;
                    try (PreparedStatement pstmtLedger = conn.prepareStatement(sqlLedger)) {
                        pstmtLedger.setInt(1, purchase.getSupplierId());
                        pstmtLedger.setString(2, purchase.getInvoiceDate());
                        pstmtLedger.setString(3, "Purchase Invoice " + purchase.getInvoiceNo() + " (Updated)");
                        pstmtLedger.setString(4, purchase.getInvoiceNo());
                        pstmtLedger.setDouble(5, purchase.getPaidAmount());
                        pstmtLedger.setDouble(6, purchase.getGrandTotal());
                        pstmtLedger.setDouble(7, purchase.getBalanceAmount());
                        pstmtLedger.setInt(8, purchase.getSupplierId());
                        pstmtLedger.executeUpdate();
                    }
                }
            });
            return true;
        } catch (SQLException e) {
            logger.error("Error updating purchase transaction: {}", purchase.getInvoiceNo(), e);
            return false;
        }
    }

    public boolean deletePurchaseInTransaction(int purchaseId) {
        try {
            DatabaseManager.executeTransaction(conn -> {
                Optional<Purchase> opt = findPurchaseByIdInConn(conn, purchaseId);
                if (opt.isPresent()) {
                    Purchase p = opt.get();
                    for (PurchaseItem item : p.getItems()) {
                        int pieceQty = calculateStockPieceQty(conn, item.getProductId(), item.getUnit(), item.getQty());
                        productRepository.updateStock(conn, item.getProductId(), -pieceQty);
                        if (item.getBatchNo() != null && !item.getBatchNo().trim().isEmpty()) {
                            deductBatchStock(conn, item.getProductId(), item.getBatchNo(), pieceQty);
                        }
                    }

                    // Delete supplier ledger entry
                    String delLedger = "DELETE FROM supplier_ledger WHERE voucher_type = 'PURCHASE' AND voucher_no = ?;";
                    try (PreparedStatement pstmt = conn.prepareStatement(delLedger)) {
                        pstmt.setString(1, p.getInvoiceNo());
                        pstmt.executeUpdate();
                    }

                    // Delete purchase_items
                    String delItems = "DELETE FROM purchase_items WHERE purchase_id = ?;";
                    try (PreparedStatement pstmt = conn.prepareStatement(delItems)) {
                        pstmt.setInt(1, purchaseId);
                        pstmt.executeUpdate();
                    }

                    // Delete purchase header
                    String delPur = "DELETE FROM purchases WHERE id = ?;";
                    try (PreparedStatement pstmt = conn.prepareStatement(delPur)) {
                        pstmt.setInt(1, purchaseId);
                        pstmt.executeUpdate();
                    }
                }
            });
            return true;
        } catch (SQLException e) {
            logger.error("Error deleting purchase transaction ID: {}", purchaseId, e);
            return false;
        }
    }

    public List<Purchase> findAllPurchases() {
        List<Purchase> list = new ArrayList<>();
        String sql = """
            SELECT p.*, s.name as supplier_name, s.gstin as supplier_gstin
            FROM purchases p
            LEFT JOIN suppliers s ON p.supplier_id = s.id
            ORDER BY p.id DESC;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(mapResultSetToPurchase(rs));
            }
        } catch (SQLException e) {
            logger.error("Error listing purchases", e);
        }
        return list;
    }

    public Optional<Purchase> findPurchaseById(int purchaseId) {
        String sql = """
            SELECT p.*, s.name as supplier_name, s.gstin as supplier_gstin
            FROM purchases p
            LEFT JOIN suppliers s ON p.supplier_id = s.id
            WHERE p.id = ?;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, purchaseId);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    Purchase p = mapResultSetToPurchase(rs);
                    p.setItems(findPurchaseItems(purchaseId));
                    return Optional.of(p);
                }
            }
        } catch (SQLException e) {
            logger.error("Error finding purchase by ID: {}", purchaseId, e);
        }
        return Optional.empty();
    }

    public List<PurchaseItem> findPurchaseItems(int purchaseId) {
        try (Connection conn = DatabaseManager.getConnection()) {
            return findPurchaseItemsInConn(conn, purchaseId);
        } catch (SQLException e) {
            logger.error("Error fetching purchase items for purchase ID: {}", purchaseId, e);
            return new ArrayList<>();
        }
    }

    private Optional<Purchase> findPurchaseByIdInConn(Connection conn, int purchaseId) throws SQLException {
        String sql = """
            SELECT p.*, s.name as supplier_name, s.gstin as supplier_gstin
            FROM purchases p
            LEFT JOIN suppliers s ON p.supplier_id = s.id
            WHERE p.id = ?;
        """;
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, purchaseId);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    Purchase p = mapResultSetToPurchase(rs);
                    p.setItems(findPurchaseItemsInConn(conn, purchaseId));
                    return Optional.of(p);
                }
            }
        }
        return Optional.empty();
    }

    private List<PurchaseItem> findPurchaseItemsInConn(Connection conn, int purchaseId) throws SQLException {
        List<PurchaseItem> list = new ArrayList<>();
        String sql = """
            SELECT pi.*, p.name as product_name, p.code as product_code
            FROM purchase_items pi
            LEFT JOIN products p ON pi.product_id = p.id
            WHERE pi.purchase_id = ?
            ORDER BY pi.id ASC;
        """;
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, purchaseId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    PurchaseItem item = new PurchaseItem();
                    item.setId(rs.getInt("id"));
                    item.setPurchaseId(rs.getInt("purchase_id"));
                    item.setProductId(rs.getInt("product_id"));
                    item.setProductName(rs.getString("product_name"));
                    item.setProductCode(rs.getString("product_code"));
                    item.setHsn(rs.getString("hsn"));
                    item.setBatchNo(rs.getString("batch_no"));
                    item.setExpiryDate(rs.getString("expiry_date"));
                    item.setQty(rs.getInt("qty"));
                    item.setUnit(rs.getString("unit"));
                    item.setPurchaseRate(rs.getDouble("purchase_rate"));
                    item.setDiscount(rs.getDouble("discount"));
                    item.setTaxableAmount(rs.getDouble("taxable_amount"));
                    item.setGstPercent(rs.getDouble("gst_percent"));
                    item.setTotal(rs.getDouble("total"));
                    list.add(item);
                }
            }
        }
        return list;
    }

    private void saveBatch(Connection conn, int productId, String batchNo, String expiryDate, double rate, int qty) throws SQLException {
        String checkSql = "SELECT id FROM batches WHERE product_id = ? AND batch_no = ?;";
        boolean exists = false;
        try (PreparedStatement pstmtCheck = conn.prepareStatement(checkSql)) {
            pstmtCheck.setInt(1, productId);
            pstmtCheck.setString(2, batchNo);
            try (ResultSet rs = pstmtCheck.executeQuery()) {
                if (rs.next()) {
                    exists = true;
                }
            }
        }

        if (exists) {
            String updateSql = "UPDATE batches SET quantity = quantity + ?, expiry_date = ?, purchase_rate = ? WHERE product_id = ? AND batch_no = ?;";
            try (PreparedStatement pstmtUpdate = conn.prepareStatement(updateSql)) {
                pstmtUpdate.setInt(1, qty);
                pstmtUpdate.setString(2, expiryDate);
                pstmtUpdate.setDouble(3, rate);
                pstmtUpdate.setInt(4, productId);
                pstmtUpdate.setString(5, batchNo);
                pstmtUpdate.executeUpdate();
            }
        } else {
            String insertSql = "INSERT INTO batches (product_id, batch_no, expiry_date, purchase_rate, quantity) VALUES (?, ?, ?, ?, ?);";
            try (PreparedStatement pstmtInsert = conn.prepareStatement(insertSql)) {
                pstmtInsert.setInt(1, productId);
                pstmtInsert.setString(2, batchNo);
                pstmtInsert.setString(3, expiryDate);
                pstmtInsert.setDouble(4, rate);
                pstmtInsert.setInt(5, qty);
                pstmtInsert.executeUpdate();
            }
        }
    }

    private void deductBatchStock(Connection conn, int productId, String batchNo, int qty) throws SQLException {
        String sql = "UPDATE batches SET quantity = MAX(0, quantity - ?) WHERE product_id = ? AND batch_no = ?;";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, qty);
            pstmt.setInt(2, productId);
            pstmt.setString(3, batchNo);
            pstmt.executeUpdate();
        }
    }

    private Purchase mapResultSetToPurchase(ResultSet rs) throws SQLException {
        Purchase p = new Purchase();
        p.setId(rs.getInt("id"));
        p.setInvoiceNo(rs.getString("invoice_no"));
        p.setInvoiceDate(rs.getString("invoice_date"));
        p.setDueDate(rs.getString("due_date"));
        p.setSupplierId(rs.getInt("supplier_id"));
        p.setSupplierName(rs.getString("supplier_name"));
        p.setSupplierGstin(rs.getString("supplier_gstin"));
        p.setSubtotal(rs.getDouble("subtotal"));
        p.setDiscount(rs.getDouble("discount"));
        p.setCgst(rs.getDouble("cgst"));
        p.setSgst(rs.getDouble("sgst"));
        p.setIgst(rs.getDouble("igst"));
        p.setGrandTotal(rs.getDouble("grand_total"));
        p.setPaidAmount(rs.getDouble("paid_amount"));
        p.setBalanceAmount(rs.getDouble("balance_amount"));
        p.setStatus(rs.getString("status"));
        p.setCreatedBy(rs.getString("created_by"));
        p.setCreatedAt(rs.getString("created_at"));
        return p;
    }

    private int calculateStockPieceQty(Connection conn, int productId, String unit, int qty) throws SQLException {
        if (unit != null && unit.toUpperCase().contains("BOX")) {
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
        }
        return qty;
    }

    private double calculatePiecePurchaseRate(Connection conn, int productId, String unit, double purchaseRate) throws SQLException {
        if (unit != null && unit.toUpperCase().contains("BOX")) {
            String sql = "SELECT pack_size FROM products WHERE id = ?;";
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setInt(1, productId);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        int pack = rs.getInt("pack_size");
                        return purchaseRate / (pack > 0 ? pack : 1);
                    }
                }
            }
        }
        return purchaseRate;
    }
}


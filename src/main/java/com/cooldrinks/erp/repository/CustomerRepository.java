package com.cooldrinks.erp.repository;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.Customer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class CustomerRepository {
    private static final Logger logger = LoggerFactory.getLogger(CustomerRepository.class);

    public List<Customer> findAll() {
        List<Customer> list = new ArrayList<>();
        String sql = """
            SELECT c.*, r.name as route_name, s.name as salesman_name,
                   COALESCE((SELECT SUM(debit - credit) FROM customer_ledger WHERE customer_id = c.id), c.opening_balance) as calculated_outstanding
            FROM customers c
            LEFT JOIN routes r ON c.route_id = r.id
            LEFT JOIN salesmen s ON c.salesman_id = s.id
            ORDER BY c.name ASC;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(mapResultSetToCustomer(rs));
            }
        } catch (SQLException e) {
            logger.error("Error listing customers", e);
        }
        return list;
    }

    public Optional<Customer> findById(int id) {
        String sql = """
            SELECT c.*, r.name as route_name, s.name as salesman_name,
                   COALESCE((SELECT SUM(debit - credit) FROM customer_ledger WHERE customer_id = c.id), c.opening_balance) as calculated_outstanding
            FROM customers c
            LEFT JOIN routes r ON c.route_id = r.id
            LEFT JOIN salesmen s ON c.salesman_id = s.id
            WHERE c.id = ?;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSetToCustomer(rs));
                }
            }
        } catch (SQLException e) {
            logger.error("Error finding customer by ID: {}", id, e);
        }
        return Optional.empty();
    }

    public Customer getOrCreateWalkInCustomer() {
        String findSql = "SELECT * FROM customers WHERE name = 'Walk-in Customer' OR code = 'WALK-IN' LIMIT 1;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(findSql)) {
            if (rs.next()) {
                return mapResultSetToCustomer(rs);
            }
        } catch (SQLException e) {
            logger.error("Error finding Walk-in customer", e);
        }

        // Create Walk-in customer if not present
        Customer walkIn = new Customer();
        walkIn.setCode("WALK-IN");
        walkIn.setName("Walk-in Customer");
        walkIn.setBusinessName("Retail Counter");
        walkIn.setMobile("9999999999");
        walkIn.setCustomerType("RETAIL");
        walkIn.setOpeningBalanceType("DEBIT");
        walkIn.setPaymentTerms("IMMEDIATE");
        walkIn.setPriceLevel("RETAIL");
        walkIn.setActive(true);
        save(walkIn);

        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(findSql)) {
            if (rs.next()) {
                return mapResultSetToCustomer(rs);
            }
        } catch (SQLException e) {
            logger.error("Error retrieving newly created Walk-in customer", e);
        }
        return walkIn;
    }

    public Customer findOrCreateByMobileAndName(String mobile, String name) {
        String cleanMobile = (mobile != null) ? mobile.trim() : "";
        String cleanName = (name != null && !name.trim().isEmpty()) ? name.trim() : "Walk-in Customer";

        if (!cleanMobile.isEmpty()) {
            String sql = "SELECT * FROM customers WHERE mobile = ? LIMIT 1;";
            try (Connection conn = DatabaseManager.getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, cleanMobile);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        Customer existing = mapResultSetToCustomer(rs);
                        if (!"Walk-in Customer".equals(cleanName) && !cleanName.equalsIgnoreCase(existing.getName())) {
                            existing.setName(cleanName);
                            update(existing);
                        }
                        return existing;
                    }
                }
            } catch (SQLException e) {
                logger.error("Error looking up customer by mobile", e);
            }
        }

        // If Walk-in and no mobile, return default walk-in
        if (cleanMobile.isEmpty() && ("Walk-in Customer".equalsIgnoreCase(cleanName) || "Walk-in".equalsIgnoreCase(cleanName))) {
            return getOrCreateWalkInCustomer();
        }

        // Name typed but no mobile: reuse the same-named customer that has no mobile instead of
        // creating a duplicate every bill. (Never give them a fake mobile - they cannot earn points.)
        if (cleanMobile.isEmpty()) {
            String sql = "SELECT * FROM customers WHERE LOWER(name) = LOWER(?) AND (mobile IS NULL OR mobile = '' OR mobile = '9999999999') AND code != 'WALK-IN' LIMIT 1;";
            try (Connection conn = DatabaseManager.getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, cleanName);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        return mapResultSetToCustomer(rs);
                    }
                }
            } catch (SQLException e) {
                logger.error("Error looking up customer by name", e);
            }
        }

        // Create new customer entry for this shopper
        Customer newCust = new Customer();
        newCust.setCode("CUST-" + (System.currentTimeMillis() % 100000));
        // Only a mobile number given: save as "Customer 4321" (name can be edited later in Customers)
        if (!cleanMobile.isEmpty() && "Walk-in Customer".equalsIgnoreCase(cleanName)) {
            cleanName = "Customer " + cleanMobile.substring(Math.max(0, cleanMobile.length() - 4));
        }
        newCust.setName(cleanName);
        newCust.setMobile(cleanMobile.isEmpty() ? null : cleanMobile);
        newCust.setCustomerType("RETAIL");
        newCust.setOpeningBalanceType("DEBIT");
        newCust.setPaymentTerms("IMMEDIATE");
        newCust.setPriceLevel("RETAIL");
        newCust.setActive(true);
        save(newCust);

        if (!cleanMobile.isEmpty()) {
            String sql = "SELECT * FROM customers WHERE mobile = ? LIMIT 1;";
            try (Connection conn = DatabaseManager.getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, cleanMobile);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        return mapResultSetToCustomer(rs);
                    }
                }
            } catch (SQLException e) {
                logger.error("Error fetching newly created customer", e);
            }
        }
        return newCust;
    }

    public List<Customer> search(String query) {
        List<Customer> list = new ArrayList<>();
        String sql = """
            SELECT c.*, r.name as route_name, s.name as salesman_name,
                   COALESCE((SELECT SUM(debit - credit) FROM customer_ledger WHERE customer_id = c.id), c.opening_balance) as calculated_outstanding
            FROM customers c
            LEFT JOIN routes r ON c.route_id = r.id
            LEFT JOIN salesmen s ON c.salesman_id = s.id
            WHERE c.name LIKE ? OR c.code LIKE ? OR c.mobile LIKE ? OR c.business_name LIKE ?
            ORDER BY c.name ASC;
        """;
        String pattern = "%" + query + "%";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, pattern);
            pstmt.setString(2, pattern);
            pstmt.setString(3, pattern);
            pstmt.setString(4, pattern);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    list.add(mapResultSetToCustomer(rs));
                }
            }
        } catch (SQLException e) {
            logger.error("Error searching customers with query: {}", query, e);
        }
        return list;
    }

    public boolean save(Customer c) {
        String sql = """
            INSERT INTO customers (
                code, name, business_name, mobile, alt_mobile, address, area, city, district, state, pin,
                gstin, pan, customer_type, credit_limit, opening_balance, opening_balance_type, payment_terms,
                route_id, salesman_id, price_level, active, pending_bottles, pending_crates
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            setCustomerParameters(pstmt, c);
            int rows = pstmt.executeUpdate();
            if (rows > 0) {
                try (ResultSet keys = pstmt.getGeneratedKeys()) {
                    if (keys.next()) {
                        c.setId(keys.getInt(1));
                    }
                }
                // Also create opening balance entry in customer ledger
                if (c.getOpeningBalance() > 0) {
                    insertLedgerEntry(conn, c.getId(), java.time.LocalDate.now().toString(), "Opening Balance", "OPENING", "OP-" + c.getCode(),
                            "DEBIT".equalsIgnoreCase(c.getOpeningBalanceType()) ? c.getOpeningBalance() : 0.0,
                            "CREDIT".equalsIgnoreCase(c.getOpeningBalanceType()) ? c.getOpeningBalance() : 0.0,
                            c.getOpeningBalance());
                }
                return true;
            }
        } catch (SQLException e) {
            logger.error("Error saving customer: {}", c.getName(), e);
        }
        return false;
    }

    public boolean update(Customer c) {
        String sql = """
            UPDATE customers SET
                code = ?, name = ?, business_name = ?, mobile = ?, alt_mobile = ?, address = ?, area = ?,
                city = ?, district = ?, state = ?, pin = ?, gstin = ?, pan = ?, customer_type = ?,
                credit_limit = ?, opening_balance = ?, opening_balance_type = ?, payment_terms = ?,
                route_id = ?, salesman_id = ?, price_level = ?, active = ?, pending_bottles = ?, pending_crates = ?
            WHERE id = ?;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            setCustomerParameters(pstmt, c);
            pstmt.setInt(25, c.getId());
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error updating customer ID: {}", c.getId(), e);
            return false;
        }
    }

    public boolean delete(int id) {
        String sql = "DELETE FROM customers WHERE id = ?;";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error deleting customer ID: {}", id, e);
            return false;
        }
    }

    public void updateEmptyBalance(Connection conn, int customerId, int bottleChange, int crateChange) throws SQLException {
        String sql = "UPDATE customers SET pending_bottles = MAX(0, pending_bottles + ?), pending_crates = MAX(0, pending_crates + ?) WHERE id = ?;";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, bottleChange);
            pstmt.setInt(2, crateChange);
            pstmt.setInt(3, customerId);
            pstmt.executeUpdate();
        }
    }

    private void setCustomerParameters(PreparedStatement pstmt, Customer c) throws SQLException {
        pstmt.setString(1, c.getCode());
        pstmt.setString(2, c.getName());
        pstmt.setString(3, c.getBusinessName());
        pstmt.setString(4, c.getMobile());
        pstmt.setString(5, c.getAltMobile());
        pstmt.setString(6, c.getAddress());
        pstmt.setString(7, c.getArea());
        pstmt.setString(8, c.getCity());
        pstmt.setString(9, c.getDistrict());
        pstmt.setString(10, c.getState());
        pstmt.setString(11, c.getPin());
        pstmt.setString(12, c.getGstin());
        pstmt.setString(13, c.getPan());
        pstmt.setString(14, c.getCustomerType());
        pstmt.setDouble(15, c.getCreditLimit());
        pstmt.setDouble(16, c.getOpeningBalance());
        pstmt.setString(17, c.getOpeningBalanceType());
        pstmt.setString(18, c.getPaymentTerms());
        if (c.getRouteId() != null) pstmt.setInt(19, c.getRouteId()); else pstmt.setNull(19, Types.INTEGER);
        if (c.getSalesmanId() != null) pstmt.setInt(20, c.getSalesmanId()); else pstmt.setNull(20, Types.INTEGER);
        pstmt.setString(21, c.getPriceLevel());
        pstmt.setInt(22, c.isActive() ? 1 : 0);
        pstmt.setInt(23, c.getPendingBottles());
        pstmt.setInt(24, c.getPendingCrates());
    }

    private void insertLedgerEntry(Connection conn, int customerId, String date, String particular, String vType, String vNo, double debit, double credit, double balance) throws SQLException {
        String sql = "INSERT INTO customer_ledger (customer_id, date, particular, voucher_type, voucher_no, debit, credit, balance) VALUES (?, ?, ?, ?, ?, ?, ?, ?);";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, customerId);
            pstmt.setString(2, date);
            pstmt.setString(3, particular);
            pstmt.setString(4, vType);
            pstmt.setString(5, vNo);
            pstmt.setDouble(6, debit);
            pstmt.setDouble(7, credit);
            pstmt.setDouble(8, balance);
            pstmt.executeUpdate();
        }
    }

    private Customer mapResultSetToCustomer(ResultSet rs) throws SQLException {
        Customer c = new Customer();
        c.setId(rs.getInt("id"));
        c.setCode(rs.getString("code"));
        c.setName(rs.getString("name"));
        c.setBusinessName(rs.getString("business_name"));
        c.setMobile(rs.getString("mobile"));
        c.setAltMobile(rs.getString("alt_mobile"));
        c.setAddress(rs.getString("address"));
        c.setArea(rs.getString("area"));
        c.setCity(rs.getString("city"));
        c.setDistrict(rs.getString("district"));
        c.setState(rs.getString("state"));
        c.setPin(rs.getString("pin"));
        c.setGstin(rs.getString("gstin"));
        c.setPan(rs.getString("pan"));
        c.setCustomerType(rs.getString("customer_type"));
        c.setCreditLimit(rs.getDouble("credit_limit"));
        c.setOpeningBalance(rs.getDouble("opening_balance"));
        c.setOpeningBalanceType(rs.getString("opening_balance_type"));
        c.setPaymentTerms(rs.getString("payment_terms"));
        int rId = rs.getInt("route_id");
        if (!rs.wasNull()) c.setRouteId(rId);
        if (hasColumn(rs, "route_name")) c.setRouteName(rs.getString("route_name"));
        int sId = rs.getInt("salesman_id");
        if (!rs.wasNull()) c.setSalesmanId(sId);
        if (hasColumn(rs, "salesman_name")) c.setSalesmanName(rs.getString("salesman_name"));
        c.setPriceLevel(rs.getString("price_level"));
        c.setActive(rs.getInt("active") == 1);
        c.setPendingBottles(rs.getInt("pending_bottles"));
        if (hasColumn(rs, "loyalty_points")) c.setLoyaltyPoints(rs.getInt("loyalty_points"));
        c.setPendingCrates(rs.getInt("pending_crates"));
        c.setOutstanding(hasColumn(rs, "calculated_outstanding")
                ? rs.getDouble("calculated_outstanding")
                : rs.getDouble("opening_balance"));
        return c;
    }

    // Plain "SELECT * FROM customers" queries don't include joined/computed columns.
    private static boolean hasColumn(ResultSet rs, String column) throws SQLException {
        java.sql.ResultSetMetaData md = rs.getMetaData();
        for (int i = 1; i <= md.getColumnCount(); i++) {
            if (column.equalsIgnoreCase(md.getColumnLabel(i))) return true;
        }
        return false;
    }
}

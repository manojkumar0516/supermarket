package com.cooldrinks.erp.database;

import com.cooldrinks.erp.utils.PasswordUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;

public class DatabaseInitializer {
    private static final Logger logger = LoggerFactory.getLogger(DatabaseInitializer.class);

    public static void initialize() {
        logger.info("Initializing database schema...");
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement()) {

            // 1. Users
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS users (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    username TEXT UNIQUE NOT NULL,
                    password_hash TEXT NOT NULL,
                    full_name TEXT NOT NULL,
                    role TEXT NOT NULL,
                    active INTEGER DEFAULT 1,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            // 2. Company Settings
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS company_settings (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    company_name TEXT NOT NULL,
                    address TEXT,
                    city TEXT,
                    district TEXT,
                    state TEXT,
                    pin_code TEXT,
                    phone TEXT,
                    email TEXT,
                    gstin TEXT,
                    pan TEXT,
                    fssai TEXT,
                    bank_name TEXT,
                    account_number TEXT,
                    ifsc TEXT,
                    upi_id TEXT,
                    invoice_prefix TEXT DEFAULT 'INV/',
                    starting_invoice_no INTEGER DEFAULT 1,
                    financial_year TEXT DEFAULT '2026-27',
                    default_gst_type TEXT DEFAULT 'INTRA_STATE',
                    default_payment_mode TEXT DEFAULT 'CASH',
                    logo_path TEXT,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            // 3. Routes
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS routes (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT UNIQUE NOT NULL,
                    area TEXT,
                    salesman_id INTEGER,
                    vehicle_id INTEGER,
                    active INTEGER DEFAULT 1
                );
            """);

            // 4. Salesmen
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS salesmen (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    mobile TEXT,
                    address TEXT,
                    route_id INTEGER,
                    commission_percent REAL DEFAULT 0.0,
                    active INTEGER DEFAULT 1
                );
            """);

            // 5. Vehicles
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS vehicles (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    vehicle_number TEXT UNIQUE NOT NULL,
                    vehicle_type TEXT,
                    driver_name TEXT,
                    driver_mobile TEXT,
                    capacity TEXT,
                    route_id INTEGER,
                    active INTEGER DEFAULT 1
                );
            """);

            // 6. Customers
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS customers (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    code TEXT UNIQUE NOT NULL,
                    name TEXT NOT NULL,
                    business_name TEXT,
                    mobile TEXT,
                    alt_mobile TEXT,
                    address TEXT,
                    area TEXT,
                    city TEXT,
                    district TEXT,
                    state TEXT,
                    pin TEXT,
                    gstin TEXT,
                    pan TEXT,
                    customer_type TEXT DEFAULT 'Retailer',
                    credit_limit REAL DEFAULT 0.0,
                    opening_balance REAL DEFAULT 0.0,
                    opening_balance_type TEXT DEFAULT 'DEBIT',
                    payment_terms TEXT,
                    route_id INTEGER,
                    salesman_id INTEGER,
                    price_level TEXT DEFAULT 'Retail',
                    active INTEGER DEFAULT 1,
                    pending_bottles INTEGER DEFAULT 0,
                    pending_crates INTEGER DEFAULT 0,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            // 7. Suppliers
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS suppliers (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    code TEXT UNIQUE NOT NULL,
                    name TEXT NOT NULL,
                    mobile TEXT,
                    address TEXT,
                    gstin TEXT,
                    pan TEXT,
                    opening_balance REAL DEFAULT 0.0,
                    credit_days INTEGER DEFAULT 30,
                    payment_terms TEXT,
                    bank_details TEXT,
                    active INTEGER DEFAULT 1,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            // 8. Brands
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS brands (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT UNIQUE NOT NULL,
                    active INTEGER DEFAULT 1
                );
            """);

            // 9. Categories
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS categories (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT UNIQUE NOT NULL,
                    active INTEGER DEFAULT 1
                );
            """);

            // 10. Units
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS units (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    code TEXT UNIQUE NOT NULL,
                    name TEXT NOT NULL,
                    active INTEGER DEFAULT 1
                );
            """);

            // 11. Unit Conversions
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS unit_conversions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    base_unit_id INTEGER NOT NULL,
                    target_unit_id INTEGER NOT NULL,
                    conversion_factor REAL NOT NULL
                );
            """);

            // 12. Godowns
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS godowns (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT UNIQUE NOT NULL,
                    location TEXT,
                    active INTEGER DEFAULT 1
                );
            """);

            // 13. Products
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS products (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    code TEXT UNIQUE NOT NULL,
                    barcode TEXT,
                    name TEXT NOT NULL,
                    name_tamil TEXT,
                    brand_id INTEGER,
                    category_id INTEGER,
                    sub_category TEXT,
                    size TEXT,
                    unit_id INTEGER,
                    pack_size INTEGER DEFAULT 1,
                    purchase_rate REAL DEFAULT 0.0,
                    selling_rate REAL DEFAULT 0.0,
                    box_selling_price REAL DEFAULT 0.0,
                    wholesale_rate REAL DEFAULT 0.0,
                    retail_rate REAL DEFAULT 0.0,
                    mrp REAL DEFAULT 0.0,
                    gst_percent REAL DEFAULT 18.0,
                    hsn_code TEXT DEFAULT '2202',
                    cess_percent REAL DEFAULT 0.0,
                    min_stock INTEGER DEFAULT 10,
                    max_stock INTEGER DEFAULT 1000,
                    reorder_level INTEGER DEFAULT 20,
                    opening_stock INTEGER DEFAULT 0,
                    opening_stock_value REAL DEFAULT 0.0,
                    current_stock INTEGER DEFAULT 0,
                    active INTEGER DEFAULT 1,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            // Migration check: Ensure name_tamil, box_selling_price, and image_path columns exist if DB already created
            try {
                stmt.execute("ALTER TABLE products ADD COLUMN name_tamil TEXT;");
            } catch (SQLException ignored) {}
            try {
                stmt.execute("ALTER TABLE products ADD COLUMN box_selling_price REAL DEFAULT 0.0;");
            } catch (SQLException ignored) {}
            try {
                stmt.execute("ALTER TABLE products ADD COLUMN image_path TEXT;");
            } catch (SQLException ignored) {}
            try {
                stmt.execute("ALTER TABLE products ADD COLUMN tags TEXT;");
            } catch (SQLException ignored) {}
            try {
                stmt.execute("ALTER TABLE products ADD COLUMN expiry_date TEXT;");
            } catch (SQLException ignored) {}

            // Backfill Tamil names & box prices for standard supermarket catalog if missing
            try {
                stmt.execute("""
                    UPDATE products SET 
                        name_tamil = CASE code
                            WHEN '101' THEN 'பொன்னி புழுங்கல் அரிசி 1கிலோ'
                            WHEN '102' THEN 'துவரம் பருப்பு 1கிலோ'
                            WHEN '103' THEN 'டாடா உப்பு 1கிலோ'
                            WHEN '104' THEN 'ஆசிர்வாத் ஆட்டா 5கிலோ'
                            WHEN '105' THEN 'சூரியகாந்தி எண்ணெய் 1லி'
                            WHEN '106' THEN 'கோல்ட் வின்னர் எண்ணெய் 1லி'
                            WHEN '107' THEN 'சர்க்கரை (ஜீனி) 1கிலோ'
                            WHEN '108' THEN 'உளுத்தம் பருப்பு 1கிலோ'
                            WHEN '109' THEN 'பாசிப் பருப்பு 1கிலோ'
                            WHEN '110' THEN 'கடலை மாவு 500கி'
                            WHEN '201' THEN 'ஆவின் பால் 500மி.லி'
                            WHEN '202' THEN 'அமுல் வெண்ணெய் 100கி'
                            WHEN '203' THEN 'மில்கி மிஸ்ட் தயிர் 500கி'
                            WHEN '204' THEN 'மில்கி மிஸ்ட் பனீர் 200கி'
                            WHEN '205' THEN 'அமுல் சீஸ் 200கி'
                            WHEN '301' THEN 'பார்லே-ஜி பிஸ்கட் 250கி'
                            WHEN '302' THEN 'பிரிட்டானியா மேரி கோல்ட் 300கி'
                            WHEN '303' THEN 'மேகி நூடுல்ஸ் 280கி'
                            WHEN '304' THEN 'லேஸ் சிப்ஸ் 50கி'
                            WHEN '305' THEN 'டார்க் பேண்டஸி 100கி'
                            WHEN '401' THEN 'ப்ரூ காபி தூள் 100கி'
                            WHEN '402' THEN 'ரெட் லேபிள் டீத்தூள் 500கி'
                            WHEN '403' THEN 'ஹார்லிக்ஸ் 500கி'
                            WHEN '404' THEN 'கோகோ-கோலா 750மி.லி'
                            WHEN '405' THEN 'ஸ்பிரைட் 750மி.லி'
                            WHEN '501' THEN 'கோல்கேட் பேஸ்ட் 150கி'
                            WHEN '502' THEN 'டெட்டால் சோப் 125கி'
                            WHEN '503' THEN 'கிளினிக் பிளஸ் ஷாம்பு 340மி.லி'
                            WHEN '504' THEN 'ஹெட் & ஷோல்டர்ஸ் ஷாம்பு 180மி.லி'
                            WHEN '601' THEN 'சர்ப் எக்செல் 1கிலோ'
                            WHEN '602' THEN 'விம் ஜெல் 500மி.லி'
                            WHEN '603' THEN 'ஹார்பிக் 500மி.லி'
                            WHEN '604' THEN 'கம்ஃபர்ட் கண்டிஷனர் 860மி.லி'
                            WHEN '701' THEN 'ஆச்சி மிளகாய் தூள் 100கி'
                            WHEN '702' THEN 'ஆச்சி மஞ்சள் தூள் 100கி'
                            WHEN '703' THEN 'எவரெஸ்ட் கரம் மசாலா 100கி'
                            WHEN '704' THEN 'மல்லி தூள் 200கி'
                            ELSE name_tamil
                        END,
                        box_selling_price = CASE code
                            WHEN '101' THEN 1320.0
                            WHEN '102' THEN 1580.0
                            WHEN '103' THEN 630.0
                            WHEN '104' THEN 1050.0
                            WHEN '105' THEN 1300.0
                            WHEN '106' THEN 1340.0
                            WHEN '107' THEN 840.0
                            WHEN '108' THEN 1420.0
                            WHEN '109' THEN 1250.0
                            WHEN '110' THEN 1040.0
                            WHEN '201' THEN 450.0
                            WHEN '202' THEN 1120.0
                            WHEN '203' THEN 460.0
                            WHEN '204' THEN 1100.0
                            WHEN '205' THEN 1680.0
                            WHEN '301' THEN 640.0
                            WHEN '302' THEN 760.0
                            WHEN '303' THEN 1260.0
                            WHEN '304' THEN 570.0
                            WHEN '305' THEN 910.0
                            WHEN '401' THEN 2520.0
                            WHEN '402' THEN 2680.0
                            WHEN '403' THEN 2980.0
                            WHEN '404' THEN 910.0
                            WHEN '405' THEN 910.0
                            WHEN '501' THEN 2520.0
                            WHEN '502' THEN 4050.0
                            WHEN '503' THEN 2380.0
                            WHEN '504' THEN 2100.0
                            WHEN '601' THEN 1680.0
                            WHEN '602' THEN 1290.0
                            WHEN '603' THEN 1120.0
                            WHEN '604' THEN 1700.0
                            WHEN '701' THEN 850.0
                            WHEN '702' THEN 680.0
                            WHEN '703' THEN 1560.0
                            WHEN '704' THEN 1100.0
                            ELSE CASE WHEN box_selling_price > 0 THEN box_selling_price ELSE ROUND(selling_rate * (CASE WHEN pack_size > 0 THEN pack_size ELSE 10 END), 2) END
                        END
                    WHERE name_tamil IS NULL OR box_selling_price = 0 OR box_selling_price IS NULL;
                """);
            } catch (SQLException ex) {
                logger.warn("Notice updating existing products with Tamil/box pricing: {}", ex.getMessage());
            }

            // 14. Batches
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS batches (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    product_id INTEGER NOT NULL,
                    batch_no TEXT NOT NULL,
                    mfg_date TEXT,
                    expiry_date TEXT,
                    purchase_rate REAL DEFAULT 0.0,
                    quantity INTEGER DEFAULT 0,
                    FOREIGN KEY(product_id) REFERENCES products(id)
                );
            """);

            // 15. Sales
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS sales (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    invoice_no TEXT UNIQUE NOT NULL,
                    invoice_date TEXT NOT NULL,
                    customer_id INTEGER NOT NULL,
                    salesman_id INTEGER,
                    route_id INTEGER,
                    vehicle_id INTEGER,
                    payment_type TEXT DEFAULT 'CASH',
                    reference_no TEXT,
                    subtotal REAL DEFAULT 0.0,
                    discount REAL DEFAULT 0.0,
                    cgst REAL DEFAULT 0.0,
                    sgst REAL DEFAULT 0.0,
                    igst REAL DEFAULT 0.0,
                    round_off REAL DEFAULT 0.0,
                    grand_total REAL DEFAULT 0.0,
                    paid_amount REAL DEFAULT 0.0,
                    balance_amount REAL DEFAULT 0.0,
                    status TEXT DEFAULT 'PAID',
                    bottles_issued INTEGER DEFAULT 0,
                    bottles_returned INTEGER DEFAULT 0,
                    crates_issued INTEGER DEFAULT 0,
                    crates_returned INTEGER DEFAULT 0,
                    created_by TEXT,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    updated_by TEXT,
                    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    FOREIGN KEY(customer_id) REFERENCES customers(id)
                );
            """);

            // 16. Sale Items
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS sale_items (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    sale_id INTEGER NOT NULL,
                    product_id INTEGER NOT NULL,
                    hsn TEXT,
                    batch_no TEXT,
                    qty INTEGER NOT NULL,
                    unit TEXT,
                    rate REAL NOT NULL,
                    discount REAL DEFAULT 0.0,
                    taxable_amount REAL NOT NULL,
                    gst_percent REAL DEFAULT 18.0,
                    cgst REAL DEFAULT 0.0,
                    sgst REAL DEFAULT 0.0,
                    igst REAL DEFAULT 0.0,
                    total REAL NOT NULL,
                    FOREIGN KEY(sale_id) REFERENCES sales(id) ON DELETE CASCADE,
                    FOREIGN KEY(product_id) REFERENCES products(id)
                );
            """);

            // 17. Sales Returns
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS sales_returns (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    return_no TEXT UNIQUE NOT NULL,
                    return_date TEXT NOT NULL,
                    sale_id INTEGER,
                    invoice_no TEXT,
                    customer_id INTEGER NOT NULL,
                    total_amount REAL DEFAULT 0.0,
                    reason TEXT,
                    status TEXT DEFAULT 'COMPLETED',
                    created_by TEXT,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            // 18. Sales Return Items
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS sales_return_items (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    return_id INTEGER NOT NULL,
                    product_id INTEGER NOT NULL,
                    qty INTEGER NOT NULL,
                    unit TEXT,
                    rate REAL NOT NULL,
                    total REAL NOT NULL,
                    FOREIGN KEY(return_id) REFERENCES sales_returns(id) ON DELETE CASCADE
                );
            """);

            // 19. Purchases
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS purchases (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    invoice_no TEXT UNIQUE NOT NULL,
                    invoice_date TEXT NOT NULL,
                    due_date TEXT,
                    supplier_id INTEGER NOT NULL,
                    subtotal REAL DEFAULT 0.0,
                    discount REAL DEFAULT 0.0,
                    cgst REAL DEFAULT 0.0,
                    sgst REAL DEFAULT 0.0,
                    igst REAL DEFAULT 0.0,
                    grand_total REAL DEFAULT 0.0,
                    paid_amount REAL DEFAULT 0.0,
                    balance_amount REAL DEFAULT 0.0,
                    status TEXT DEFAULT 'COMPLETED',
                    created_by TEXT,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    FOREIGN KEY(supplier_id) REFERENCES suppliers(id)
                );
            """);

            // 20. Purchase Items
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS purchase_items (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    purchase_id INTEGER NOT NULL,
                    product_id INTEGER NOT NULL,
                    hsn TEXT,
                    batch_no TEXT,
                    expiry_date TEXT,
                    qty INTEGER NOT NULL,
                    unit TEXT,
                    purchase_rate REAL NOT NULL,
                    discount REAL DEFAULT 0.0,
                    taxable_amount REAL NOT NULL,
                    gst_percent REAL DEFAULT 18.0,
                    total REAL NOT NULL,
                    FOREIGN KEY(purchase_id) REFERENCES purchases(id) ON DELETE CASCADE
                );
            """);

            // 21. Purchase Returns
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS purchase_returns (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    return_no TEXT UNIQUE NOT NULL,
                    return_date TEXT NOT NULL,
                    purchase_id INTEGER,
                    supplier_id INTEGER NOT NULL,
                    total_amount REAL DEFAULT 0.0,
                    reason TEXT,
                    created_by TEXT,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            // 22. Purchase Return Items
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS purchase_return_items (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    return_id INTEGER NOT NULL,
                    product_id INTEGER NOT NULL,
                    qty INTEGER NOT NULL,
                    unit TEXT,
                    rate REAL NOT NULL,
                    total REAL NOT NULL,
                    FOREIGN KEY(return_id) REFERENCES purchase_returns(id) ON DELETE CASCADE
                );
            """);

            // 23. Stock Adjustments
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS stock_adjustments (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    adjustment_no TEXT UNIQUE NOT NULL,
                    adjustment_date TEXT NOT NULL,
                    product_id INTEGER NOT NULL,
                    qty INTEGER NOT NULL,
                    type TEXT NOT NULL, -- ADD or REDUCE
                    reason TEXT NOT NULL,
                    remarks TEXT,
                    user_name TEXT,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            // 24. Empty Returns (Bottle/Crate)
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS empty_returns (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    return_no TEXT UNIQUE NOT NULL,
                    date TEXT NOT NULL,
                    customer_id INTEGER NOT NULL,
                    item_type TEXT NOT NULL, -- BOTTLE or CRATE
                    issued_qty INTEGER DEFAULT 0,
                    returned_qty INTEGER DEFAULT 0,
                    balance INTEGER DEFAULT 0,
                    remarks TEXT,
                    created_by TEXT,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            // 25. Receipts
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS receipts (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    receipt_no TEXT UNIQUE NOT NULL,
                    receipt_date TEXT NOT NULL,
                    customer_id INTEGER NOT NULL,
                    amount REAL NOT NULL,
                    payment_mode TEXT DEFAULT 'CASH',
                    reference_no TEXT,
                    remarks TEXT,
                    created_by TEXT,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            // 26. Payments
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS payments (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    payment_no TEXT UNIQUE NOT NULL,
                    payment_date TEXT NOT NULL,
                    supplier_id INTEGER NOT NULL,
                    amount REAL NOT NULL,
                    payment_mode TEXT DEFAULT 'CASH',
                    reference_no TEXT,
                    remarks TEXT,
                    created_by TEXT,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            // 27. Expense Categories
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS expense_categories (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT UNIQUE NOT NULL,
                    active INTEGER DEFAULT 1
                );
            """);

            // 28. Expenses
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS expenses (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    expense_no TEXT UNIQUE NOT NULL,
                    expense_date TEXT NOT NULL,
                    category TEXT NOT NULL,
                    description TEXT,
                    amount REAL NOT NULL,
                    payment_mode TEXT DEFAULT 'CASH',
                    created_by TEXT,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            // 29. Customer Ledger
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS customer_ledger (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    customer_id INTEGER NOT NULL,
                    date TEXT NOT NULL,
                    particular TEXT NOT NULL,
                    voucher_type TEXT NOT NULL,
                    voucher_no TEXT NOT NULL,
                    debit REAL DEFAULT 0.0,
                    credit REAL DEFAULT 0.0,
                    balance REAL DEFAULT 0.0,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            // 30. Supplier Ledger
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS supplier_ledger (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    supplier_id INTEGER NOT NULL,
                    date TEXT NOT NULL,
                    particular TEXT NOT NULL,
                    voucher_type TEXT NOT NULL,
                    voucher_no TEXT NOT NULL,
                    debit REAL DEFAULT 0.0,
                    credit REAL DEFAULT 0.0,
                    balance REAL DEFAULT 0.0,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            // 31. Delivery Challans
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS delivery_challans (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    challan_no TEXT UNIQUE NOT NULL,
                    date TEXT NOT NULL,
                    customer_id INTEGER NOT NULL,
                    salesman_id INTEGER,
                    vehicle_id INTEGER,
                    status TEXT DEFAULT 'PENDING',
                    converted_invoice_no TEXT,
                    created_by TEXT,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
            """);

            // 32. Delivery Items
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS delivery_items (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    challan_id INTEGER NOT NULL,
                    product_id INTEGER NOT NULL,
                    qty INTEGER NOT NULL,
                    unit TEXT,
                    FOREIGN KEY(challan_id) REFERENCES delivery_challans(id) ON DELETE CASCADE
                );
            """);

            // 33. Van Loading & Trip Settlement Header
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS van_loads (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    load_no TEXT UNIQUE NOT NULL,
                    load_date TEXT NOT NULL,
                    vehicle_id INTEGER,
                    vehicle_no TEXT,
                    route_id INTEGER,
                    route_name TEXT,
                    salesman_id INTEGER,
                    salesman_name TEXT,
                    status TEXT DEFAULT 'ON_ROUTE',
                    total_loaded_qty INTEGER DEFAULT 0,
                    total_sold_qty INTEGER DEFAULT 0,
                    total_returned_qty INTEGER DEFAULT 0,
                    total_damaged_qty INTEGER DEFAULT 0,
                    cash_collected REAL DEFAULT 0.0,
                    remarks TEXT,
                    created_by TEXT,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    settled_at TIMESTAMP
                );
            """);

            // 34. Van Loading Items
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS van_load_items (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    van_load_id INTEGER NOT NULL,
                    product_id INTEGER NOT NULL,
                    product_name TEXT NOT NULL,
                    unit TEXT,
                    loaded_qty INTEGER DEFAULT 0,
                    sold_qty INTEGER DEFAULT 0,
                    returned_qty INTEGER DEFAULT 0,
                    damaged_qty INTEGER DEFAULT 0,
                    FOREIGN KEY(van_load_id) REFERENCES van_loads(id) ON DELETE CASCADE
                );
            """);

            // 35. Audit Logs
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS audit_logs (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    timestamp TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    username TEXT NOT NULL,
                    action TEXT NOT NULL,
                    entity TEXT NOT NULL,
                    details TEXT,
                    machine_name TEXT
                );
            """);

            logger.info("Tables checked/created successfully.");

            applyLoyaltySchema(stmt);

            // Seed default master data if empty
            seedInitialData(conn);

            // Category-wise points, wholesale bills, MRP on each bill line (after seeding, so a new
            // database gets the standard categories first).
            applyClientSchema(conn);

        } catch (SQLException e) {
            logger.error("Error initializing database schema", e);
            throw new RuntimeException("Database initialization failed", e);
        }

        // Safely merge any bundled product catalog pack without deleting or overwriting existing store products
        com.cooldrinks.erp.service.CatalogSyncService.mergeBundledCatalogIfNeeded();
    }

    /** Customer loyalty points: balances, per-bill points, settings and a full history table. */
    private static void applyLoyaltySchema(Statement stmt) throws SQLException {
        String[] alters = {
            "ALTER TABLE customers ADD COLUMN loyalty_points INTEGER DEFAULT 0;",
            "ALTER TABLE sales ADD COLUMN points_redeemed INTEGER DEFAULT 0;",
            "ALTER TABLE sales ADD COLUMN points_value REAL DEFAULT 0.0;",
            "ALTER TABLE sales ADD COLUMN points_earned INTEGER DEFAULT 0;",
            "ALTER TABLE company_settings ADD COLUMN loyalty_enabled INTEGER DEFAULT 1;",
            "ALTER TABLE company_settings ADD COLUMN loyalty_spend_per_point REAL DEFAULT 100.0;",
            "ALTER TABLE company_settings ADD COLUMN loyalty_point_value REAL DEFAULT 1.0;",
            "ALTER TABLE company_settings ADD COLUMN loyalty_min_redeem INTEGER DEFAULT 100;",
            // Receipt printing
            "ALTER TABLE company_settings ADD COLUMN receipt_printer TEXT;",
            "ALTER TABLE company_settings ADD COLUMN receipt_width_mm INTEGER DEFAULT 80;",
            "ALTER TABLE company_settings ADD COLUMN auto_print INTEGER DEFAULT 0;",
            "ALTER TABLE company_settings ADD COLUMN print_logo INTEGER DEFAULT 0;",
            // Billing: customer mobile number required on every bill
            "ALTER TABLE company_settings ADD COLUMN mobile_required INTEGER DEFAULT 1;"
        };
        for (String sql : alters) {
            try {
                stmt.execute(sql);
            } catch (SQLException ignored) {
                // column already exists
            }
        }
        stmt.execute("""
            CREATE TABLE IF NOT EXISTS electricity_readings (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                reading_date TEXT NOT NULL UNIQUE,
                morning_start REAL DEFAULT 0.0,
                morning_end REAL DEFAULT 0.0,
                morning_units REAL DEFAULT 0.0,
                evening_start REAL DEFAULT 0.0,
                evening_end REAL DEFAULT 0.0,
                evening_units REAL DEFAULT 0.0,
                total_units REAL DEFAULT 0.0,
                unit_rate REAL DEFAULT 8.5,
                total_cost REAL DEFAULT 0.0,
                notes TEXT,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            );
        """);
        stmt.execute("""
            CREATE TABLE IF NOT EXISTS electricity_monthly_bills (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                bill_month TEXT NOT NULL,
                start_date TEXT NOT NULL,
                end_date TEXT NOT NULL,
                start_reading REAL DEFAULT 0.0,
                end_reading REAL DEFAULT 0.0,
                total_units REAL DEFAULT 0.0,
                unit_rate REAL DEFAULT 8.5,
                fixed_charge REAL DEFAULT 0.0,
                total_amount REAL DEFAULT 0.0,
                status TEXT DEFAULT 'UNPAID',
                paid_date TEXT,
                notes TEXT,
                tariff_type TEXT DEFAULT 'COMMERCIAL',
                slab_breakdown TEXT,
                month_key TEXT,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            );
        """);
        for (String ebAlter : new String[]{
                "ALTER TABLE electricity_monthly_bills ADD COLUMN tariff_type TEXT DEFAULT 'COMMERCIAL';",
                "ALTER TABLE electricity_monthly_bills ADD COLUMN slab_breakdown TEXT;",
                "ALTER TABLE electricity_monthly_bills ADD COLUMN month_key TEXT;"
        }) {
            try { stmt.execute(ebAlter); } catch (SQLException ignored) {}
        }
        stmt.execute("""
            CREATE TABLE IF NOT EXISTS electricity_tariff_slabs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                tariff_type TEXT NOT NULL,
                from_unit REAL NOT NULL,
                to_unit REAL NOT NULL,
                rate_per_unit REAL NOT NULL,
                fixed_charge REAL DEFAULT 0.0
            );
        """);
        ResultSet rsSlabs = stmt.executeQuery("SELECT COUNT(*) FROM electricity_tariff_slabs;");
        if (rsSlabs.next() && rsSlabs.getInt(1) == 0) {
            // Tamil Nadu TNEB Commercial (LT-V Shop) & Domestic (LT-IA Home) official slab ranges
            stmt.execute("""
                INSERT INTO electricity_tariff_slabs (tariff_type, from_unit, to_unit, rate_per_unit, fixed_charge) VALUES
                ('COMMERCIAL', 0, 100, 6.50, 150.0),
                ('COMMERCIAL', 101, 500, 9.05, 0.0),
                ('COMMERCIAL', 501, -1, 9.95, 0.0),
                ('DOMESTIC', 0, 100, 0.00, 0.0),
                ('DOMESTIC', 101, 200, 2.35, 0.0),
                ('DOMESTIC', 201, 400, 4.70, 0.0),
                ('DOMESTIC', 401, 500, 6.30, 0.0),
                ('DOMESTIC', 501, 600, 8.40, 0.0),
                ('DOMESTIC', 601, 800, 9.45, 0.0),
                ('DOMESTIC', 801, 1000, 10.50, 0.0),
                ('DOMESTIC', 1001, -1, 11.55, 0.0);
            """);
        }
        stmt.execute("""
            CREATE TABLE IF NOT EXISTS balance_sheet_config (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                cash_mode TEXT DEFAULT 'AUTO_PLUS_TODAY',
                cash_in_hand REAL DEFAULT 0.0,
                bank_balance REAL DEFAULT 0.0,
                other_assets_label TEXT DEFAULT 'Shop Equipment, Furniture & Deposits',
                other_assets_amount REAL DEFAULT 0.0,
                other_liabilities_label TEXT DEFAULT 'Loans & Other Payables',
                other_liabilities_amount REAL DEFAULT 0.0,
                receivables_override REAL DEFAULT -1.0,
                stock_override REAL DEFAULT -1.0,
                payables_override REAL DEFAULT -1.0,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            );
        """);
        stmt.execute("INSERT OR IGNORE INTO balance_sheet_config (id, cash_mode, cash_in_hand, bank_balance) VALUES (1, 'AUTO_PLUS_TODAY', 0.0, 0.0);");
        stmt.execute("""
            CREATE TABLE IF NOT EXISTS loyalty_transactions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                customer_id INTEGER NOT NULL,
                sale_id INTEGER,
                invoice_no TEXT,
                txn_date TEXT NOT NULL,
                txn_type TEXT NOT NULL,
                points INTEGER NOT NULL,
                balance_after INTEGER NOT NULL,
                remarks TEXT,
                created_by TEXT,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                FOREIGN KEY (customer_id) REFERENCES customers(id)
            );
        """);
        stmt.execute("CREATE INDEX IF NOT EXISTS idx_loyalty_customer ON loyalty_transactions(customer_id);");
        stmt.execute("CREATE INDEX IF NOT EXISTS idx_loyalty_sale ON loyalty_transactions(sale_id);");
        // Performance indexes for instant search, billing, history, and reports on low-end PCs
        for (String idxSql : new String[]{
                "CREATE INDEX IF NOT EXISTS idx_sales_date ON sales(invoice_date);",
                "CREATE INDEX IF NOT EXISTS idx_sales_customer ON sales(customer_id);",
                "CREATE INDEX IF NOT EXISTS idx_sales_invoice_no ON sales(invoice_no);",
                "CREATE INDEX IF NOT EXISTS idx_sale_items_sale ON sale_items(sale_id);",
                "CREATE INDEX IF NOT EXISTS idx_sale_items_product ON sale_items(product_id);",
                "CREATE INDEX IF NOT EXISTS idx_products_code ON products(code);",
                "CREATE INDEX IF NOT EXISTS idx_products_barcode ON products(barcode);",
                "CREATE INDEX IF NOT EXISTS idx_products_name ON products(name);",
                "CREATE INDEX IF NOT EXISTS idx_products_category ON products(category_id);",
                "CREATE INDEX IF NOT EXISTS idx_customers_mobile ON customers(mobile);",
                "CREATE INDEX IF NOT EXISTS idx_purchases_date ON purchases(purchase_date);",
                "CREATE INDEX IF NOT EXISTS idx_purchases_supplier ON purchases(supplier_id);"
        }) {
            try { stmt.execute(idxSql); } catch (SQLException ignored) {}
        }
        // Older versions saved customers without a mobile as 9999999999 (the walk-in number).
        stmt.execute("UPDATE customers SET mobile = NULL WHERE mobile = '9999999999' AND code != 'WALK-IN';");
    }

    /**
     * - categories.points_per_100: loyalty points earned for every Rs.100 spent on that category
     *   (empty = use the general rate from Settings). Filled once with the shop's starting rates.
     * - sales.price_type: RETAIL or WHOLESALE (B2B) bill.
     * - sale_items.mrp: MRP at the time of the bill, so the receipt can show the saving.
     */
    private static void applyClientSchema(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            boolean ratesAddedNow;
            try {
                stmt.execute("ALTER TABLE categories ADD COLUMN points_per_100 REAL;");
                ratesAddedNow = true;
            } catch (SQLException exists) {
                ratesAddedNow = false;
            }
            for (String sql : new String[]{
                    "ALTER TABLE sales ADD COLUMN price_type TEXT DEFAULT 'RETAIL';",
                    "ALTER TABLE sale_items ADD COLUMN mrp REAL DEFAULT 0.0;",
                    "ALTER TABLE sales ADD COLUMN cash_received REAL DEFAULT 0.0;",
                    "ALTER TABLE company_settings ADD COLUMN skip_sample_seed INTEGER DEFAULT 0;",
                    "ALTER TABLE purchases ADD COLUMN po_no TEXT;",
                    "ALTER TABLE purchases ADD COLUMN po_date TEXT;",
                    "ALTER TABLE purchases ADD COLUMN vehicle_no TEXT;",
                    "ALTER TABLE purchases ADD COLUMN eway_bill_no TEXT;",
                    "ALTER TABLE purchases ADD COLUMN tcs_amount REAL DEFAULT 0.0;",
                    "ALTER TABLE purchases ADD COLUMN round_off REAL DEFAULT 0.0;",
                    "ALTER TABLE purchases ADD COLUMN notes TEXT;",
                    "ALTER TABLE purchase_items ADD COLUMN mrp REAL DEFAULT 0.0;",
                    "ALTER TABLE purchase_items ADD COLUMN landed_cost REAL DEFAULT 0.0;",
                    "ALTER TABLE purchase_items ADD COLUMN pack_size INTEGER DEFAULT 1;"}) {
                try { stmt.execute(sql); } catch (SQLException ignored) { /* already there */ }
            }
            if (ratesAddedNow) {
                // Starting rates asked for by the shop (the owner can change them in Settings > Loyalty Points).
                stmt.execute("INSERT OR IGNORE INTO categories (name) VALUES ('Plastics & Stationery');");
                stmt.execute("""
                    UPDATE categories SET points_per_100 = CASE
                        WHEN LOWER(name) LIKE '%drink%' OR LOWER(name) LIKE '%beverage%' THEN 2
                        WHEN LOWER(name) LIKE '%plastic%' OR LOWER(name) LIKE '%stationer%' THEN 2
                        WHEN LOWER(name) LIKE '%household%' OR LOWER(name) LIKE '%cleaning%' THEN 2
                        WHEN LOWER(name) LIKE '%personal%' THEN 2
                        WHEN LOWER(name) LIKE '%snack%' OR LOWER(name) LIKE '%biscuit%' THEN 2
                        WHEN LOWER(name) LIKE '%spice%' OR LOWER(name) LIKE '%masala%' THEN 2
                        ELSE 1 END;
                """);
                logger.info("Category-wise loyalty point rates set up.");
            }
        }
    }

    private static void seedInitialData(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {

            // 1. Check & Create default Admin User (Clean setup: no dummy sample users)
            ResultSet rsUser = stmt.executeQuery("SELECT COUNT(*) FROM users;");
            if (rsUser.next() && rsUser.getInt(1) == 0) {
                String adminHash = PasswordUtils.hashPassword("admin123");
                stmt.execute(String.format(
                    "INSERT INTO users (username, password_hash, full_name, role) VALUES ('admin', '%s', 'System Administrator', 'ADMIN');",
                    adminHash
                ));
                logger.info("Default admin user created (admin / admin123).");
            }

            // 2. Check & Seed Company Settings
            ResultSet rsCompany = stmt.executeQuery("SELECT COUNT(*) FROM company_settings;");
            if (rsCompany.next() && rsCompany.getInt(1) == 0) {
                stmt.execute("""
                    INSERT INTO company_settings (
                        company_name, address, city, district, state, pin_code, phone, email, gstin, pan, fssai,
                        bank_name, account_number, ifsc, upi_id, invoice_prefix, starting_invoice_no, financial_year
                    ) VALUES (
                        'ANNACHI SUPERMARKET', '2/89, South Street, Saluppapillayarnatham', 'Madurai', 'Madurai',
                        'Tamil Nadu', '625706', '+91 9585150200', '', '33OCTPK5827E1Z2',
                        'AAACD1234F', '12423001000555', '', '', '',
                        'SBIBHIM.INSTANT96394965002781410@sbipay', 'CD/', 1, '2026-27'
                    );
                """);
                logger.info("Default company settings seeded.");
            } else {
                stmt.execute("""
                    UPDATE company_settings
                    SET company_name = 'ANNACHI SUPERMARKET',
                        address = CASE WHEN address IS NULL OR address = '' OR address LIKE '%Rajapalayam%' THEN '2/89, South Street, Saluppapillayarnatham' ELSE address END,
                        city = CASE WHEN city IS NULL OR city = '' OR city LIKE '%Rajapalayam%' OR city LIKE '%VIRUDHUNAGAR%' THEN 'Madurai' ELSE city END,
                        pin_code = CASE WHEN pin_code IS NULL OR pin_code = '' OR pin_code = '626117' OR pin_code = '626001' THEN '625706' ELSE pin_code END,
                        phone = CASE WHEN phone IS NULL OR phone = '' OR phone = '9876543210' OR phone = '+91 7871745188' THEN '+91 9585150200' ELSE phone END,
                        upi_id = CASE WHEN upi_id IS NULL OR TRIM(upi_id) = '' THEN 'SBIBHIM.INSTANT96394965002781410@sbipay' ELSE upi_id END,
                        gstin = CASE WHEN gstin IS NULL OR gstin = '' OR gstin = '33AAACD1234F1Z5' THEN '33OCTPK5827E1Z2' ELSE gstin END
                    WHERE UPPER(company_name) LIKE '%COOLDRINKS%'
                       OR UPPER(company_name) LIKE '%MALLIKA%'
                       OR UPPER(company_name) = 'MY SUPERMARKET'
                       OR UPPER(company_name) LIKE '%ANNACHI%';
                """);
            }

            // 3. Units (Standard packaging units for dropdowns)
            ResultSet rsUnit = stmt.executeQuery("SELECT COUNT(*) FROM units;");
            if (rsUnit.next() && rsUnit.getInt(1) == 0) {
                stmt.execute("INSERT INTO units (code, name) VALUES ('BOTTLE', 'Bottle'), ('CAN', 'Can'), ('CASE', 'Case'), ('CRATE', 'Crate'), ('BOX', 'Box'), ('PCS', 'Pieces');");
            }

            // 4. Expense Categories (Standard accounting heads)
            ResultSet rsExpCat = stmt.executeQuery("SELECT COUNT(*) FROM expense_categories;");
            if (rsExpCat.next() && rsExpCat.getInt(1) == 0) {
                stmt.execute("INSERT INTO expense_categories (name) VALUES ('Transport & Fuel'), ('Staff Salary'), ('Electricity'), ('Shop Rent'), ('Vehicle Maintenance'), ('Loading & Unloading'), ('Telephone & Internet'), ('Miscellaneous');");
            }

            // 5. Seed Supermarket Categories if empty
            ResultSet rsCat = stmt.executeQuery("SELECT COUNT(*) FROM categories;");
            if (rsCat.next() && rsCat.getInt(1) == 0) {
                stmt.execute("""
                    INSERT INTO categories (name) VALUES 
                    ('Groceries & Staples'),
                    ('Dairy & Eggs'),
                    ('Snacks & Biscuits'),
                    ('Beverages & Drinks'),
                    ('Personal Care'),
                    ('Household & Cleaning'),
                    ('Spices & Masalas'),
                    ('Fruits & Vegetables');
                """);
                logger.info("Supermarket standard categories seeded.");
            }

            // 6. Seed Common FMCG Supermarket Products only on brand-new DB when skip_sample_seed is 0
            boolean skipSampleSeed = false;
            try (ResultSet rsSkip = stmt.executeQuery("SELECT COALESCE(skip_sample_seed, 0) FROM company_settings LIMIT 1;")) {
                if (rsSkip.next()) skipSampleSeed = rsSkip.getInt(1) == 1;
            } catch (SQLException ignored) {}

            ResultSet rsProd = stmt.executeQuery("SELECT COUNT(*) FROM products;");
            if (!skipSampleSeed && rsProd.next() && rsProd.getInt(1) == 0) {
                stmt.execute("""
                    INSERT INTO products (code, barcode, name, name_tamil, category_id, pack_size, purchase_rate, selling_rate, box_selling_price, retail_rate, mrp, gst_percent, current_stock, unit_id) VALUES
                    ('101', '890103000001', 'Ponni Boiled Rice 1kg', 'பொன்னி புழுங்கல் அரிசி 1கிலோ', 1, 25, 48.0, 56.0, 1320.0, 56.0, 60.0, 0.0, 150, 1),
                    ('102', '890103000002', 'Toor Dal Premium 1kg', 'துவரம் பருப்பு 1கிலோ', 1, 10, 140.0, 165.0, 1580.0, 165.0, 175.0, 0.0, 120, 1),
                    ('103', '890103000003', 'Tata Salt 1kg Pouch', 'டாடா உப்பு 1கிலோ', 1, 24, 22.0, 28.0, 630.0, 28.0, 30.0, 0.0, 200, 1),
                    ('104', '890103000004', 'Aashirvaad Atta 5kg Pack', 'ஆசிர்வாத் ஆட்டா 5கிலோ', 1, 4, 235.0, 275.0, 1050.0, 275.0, 290.0, 5.0, 80, 1),
                    ('105', '890103000005', 'Refined Sunflower Oil 1L', 'சூரியகாந்தி எண்ணெய் 1லி', 1, 10, 115.0, 135.0, 1300.0, 135.0, 145.0, 5.0, 100, 1),
                    ('106', '890103000006', 'Gold Winner Oil 1L Pouch', 'கோல்ட் வின்னர் எண்ணெய் 1லி', 1, 10, 120.0, 138.0, 1340.0, 138.0, 150.0, 5.0, 95, 1),
                    ('107', '890103000007', 'White Sugar 1kg Pack', 'சர்க்கரை (ஜீனி) 1கிலோ', 1, 20, 38.0, 44.0, 840.0, 44.0, 48.0, 0.0, 250, 1),
                    ('108', '890103000008', 'Urad Dal Split 1kg', 'உளுத்தம் பருப்பு 1கிலோ', 1, 10, 125.0, 148.0, 1420.0, 148.0, 160.0, 0.0, 90, 1),
                    ('109', '890103000009', 'Moong Dal 1kg', 'பாசிப் பருப்பு 1கிலோ', 1, 10, 110.0, 130.0, 1250.0, 130.0, 140.0, 0.0, 85, 1),
                    ('110', '890103000010', 'Fortune Besan 500g', 'கடலை மாவு 500கி', 1, 20, 45.0, 55.0, 1040.0, 55.0, 60.0, 5.0, 60, 1),

                    ('201', '890103000021', 'Aavin Milk Blue 500ml', 'ஆவின் பால் 500மி.லி', 2, 20, 21.0, 23.0, 450.0, 23.0, 23.0, 0.0, 100, 1),
                    ('202', '890103000022', 'Amul Butter 100g', 'அமுல் வெண்ணெய் 100கி', 2, 20, 50.0, 58.0, 1120.0, 58.0, 60.0, 12.0, 75, 1),
                    ('203', '890103000023', 'Milky Mist Curd 500g Cup', 'மில்கி மிஸ்ட் தயிர் 500கி', 2, 12, 34.0, 40.0, 460.0, 40.0, 42.0, 5.0, 60, 1),
                    ('204', '890103000024', 'Milky Mist Paneer 200g', 'மில்கி மிஸ்ட் பனீர் 200கி', 2, 10, 95.0, 115.0, 1100.0, 115.0, 125.0, 5.0, 50, 1),
                    ('205', '890103000025', 'Amul Cheese Slices 200g', 'அமுல் சீஸ் 200கி', 2, 12, 120.0, 145.0, 1680.0, 145.0, 155.0, 12.0, 40, 1),

                    ('301', '890103000031', 'Parle-G Biscuit 250g', 'பார்லே-ஜி பிஸ்கட் 250கி', 3, 24, 23.0, 28.0, 640.0, 28.0, 30.0, 18.0, 180, 1),
                    ('302', '890103000032', 'Britannia Marie Gold 300g', 'பிரிட்டானியா மேரி கோல்ட் 300கி', 3, 20, 32.0, 40.0, 760.0, 40.0, 42.0, 18.0, 140, 1),
                    ('303', '890103000033', 'Maggi 2-Minute Noodles 280g', 'மேகி நூடுல்ஸ் 280கி', 3, 24, 44.0, 55.0, 1260.0, 55.0, 60.0, 18.0, 150, 1),
                    ('304', '890103000034', 'Lays Classic Salted 50g', 'லேஸ் சிப்ஸ் 50கி', 3, 30, 16.0, 20.0, 570.0, 20.0, 20.0, 18.0, 100, 1),
                    ('305', '890103000035', 'Sunfeast Dark Fantasy 100g', 'டார்க் பேண்டஸி 100கி', 3, 24, 32.0, 40.0, 910.0, 40.0, 45.0, 18.0, 80, 1),

                    ('401', '890103000041', 'Bru Instant Coffee 100g Jar', 'ப்ரூ காபி தூள் 100கி', 4, 12, 180.0, 215.0, 2520.0, 215.0, 230.0, 18.0, 50, 1),
                    ('402', '890103000042', 'Red Label Tea 500g', 'ரெட் லேபிள் டீத்தூள் 500கி', 4, 12, 195.0, 230.0, 2680.0, 230.0, 250.0, 5.0, 70, 1),
                    ('403', '890103000043', 'Horlicks Health Drink 500g Jar', 'ஹார்லிக்ஸ் 500கி', 4, 12, 215.0, 255.0, 2980.0, 255.0, 275.0, 18.0, 45, 1),
                    ('404', '890103000044', 'Coca-Cola 750ml Pet Bottle', 'கோகோ-கோலா 750மி.லி', 4, 24, 32.0, 40.0, 910.0, 40.0, 40.0, 28.0, 90, 1),
                    ('405', '890103000045', 'Sprite 750ml Pet Bottle', 'ஸ்பிரைட் 750மி.லி', 4, 24, 32.0, 40.0, 910.0, 40.0, 40.0, 28.0, 90, 1),

                    ('501', '890103000051', 'Colgate Total Toothpaste 150g', 'கோல்கேட் பேஸ்ட் 150கி', 5, 24, 88.0, 110.0, 2520.0, 110.0, 120.0, 18.0, 80, 1),
                    ('502', '890103000052', 'Dettol Bathing Soap 125g (Buy 3 Get 1)', 'டெட்டால் சோப் 125கி', 5, 24, 145.0, 175.0, 4050.0, 175.0, 190.0, 18.0, 65, 1),
                    ('503', '890103000053', 'Clinic Plus Shampoo 340ml', 'கிளினிக் பிளஸ் ஷாம்பு 340மி.லி', 5, 12, 170.0, 205.0, 2380.0, 205.0, 225.0, 18.0, 50, 1),
                    ('504', '890103000054', 'Head & Shoulders Shampoo 180ml', 'ஹெட் & ஷோல்டர்ஸ் ஷாம்பு 180மி.லி', 5, 12, 150.0, 180.0, 2100.0, 180.0, 199.0, 18.0, 40, 1),

                    ('601', '890103000061', 'Surf Excel Easy Wash 1kg', 'சர்ப் எக்செல் 1கிலோ', 6, 12, 125.0, 145.0, 1680.0, 145.0, 155.0, 18.0, 110, 1),
                    ('602', '890103000062', 'Vim Dishwash Gel 500ml Bottle', 'விம் ஜெல் 500மி.லி', 6, 12, 92.0, 112.0, 1290.0, 112.0, 125.0, 18.0, 85, 1),
                    ('603', '890103000063', 'Harpic Toilet Cleaner 500ml', 'ஹார்பிக் 500மி.லி', 6, 12, 80.0, 98.0, 1120.0, 98.0, 105.0, 18.0, 90, 1),
                    ('604', '890103000064', 'Comfort Fabric Conditioner 860ml', 'கம்ஃபர்ட் கண்டிஷனர் 860மி.லி', 6, 8, 185.0, 220.0, 1700.0, 220.0, 240.0, 18.0, 45, 1),

                    ('701', '890103000071', 'Aachi Chilli Powder 100g', 'ஆச்சி மிளகாய் தூள் 100கி', 7, 20, 36.0, 45.0, 850.0, 45.0, 48.0, 5.0, 120, 1),
                    ('702', '890103000072', 'Aachi Turmeric Powder 100g', 'ஆச்சி மஞ்சள் தூள் 100கி', 7, 20, 28.0, 36.0, 680.0, 36.0, 40.0, 5.0, 100, 1),
                    ('703', '890103000073', 'Everest Garam Masala 100g', 'எவரெஸ்ட் கரம் மசாலா 100கி', 7, 20, 68.0, 82.0, 1560.0, 82.0, 90.0, 5.0, 80, 1),
                    ('704', '890103000074', 'Coriander Powder 200g Pouch', 'மல்லி தூள் 200கி', 7, 20, 45.0, 58.0, 1100.0, 58.0, 65.0, 5.0, 75, 1);
                """);
                logger.info("Supermarket staple FMCG products seeded.");
            }

            // Search tags for the standard catalog: Tamil words typed in English letters, so staff can
            // find items by the word they actually use ("arisi", "paal", "ennai"). Only fills empty tags.
            stmt.execute("""
                UPDATE products SET tags = CASE code
                    WHEN '101' THEN 'arisi ponni rice' WHEN '102' THEN 'thuvaram paruppu dal toor'
                    WHEN '103' THEN 'uppu salt' WHEN '104' THEN 'atta godhumai maavu wheat'
                    WHEN '105' THEN 'ennai oil sunflower' WHEN '106' THEN 'ennai oil'
                    WHEN '107' THEN 'sakkarai seeni jeeni sugar' WHEN '108' THEN 'ulundhu ulunthu paruppu urad dal'
                    WHEN '109' THEN 'paasi pasi paruppu moong dal' WHEN '110' THEN 'kadalai maavu besan'
                    WHEN '201' THEN 'paal milk aavin' WHEN '202' THEN 'vennai butter'
                    WHEN '203' THEN 'thayir curd' WHEN '204' THEN 'paneer' WHEN '205' THEN 'cheese'
                    WHEN '301' THEN 'biscuit parle' WHEN '302' THEN 'biscuit marie' WHEN '303' THEN 'noodles maggi'
                    WHEN '304' THEN 'chips lays' WHEN '305' THEN 'biscuit chocolate'
                    WHEN '401' THEN 'kaapi coffee bru' WHEN '402' THEN 'tea thool theyilai'
                    WHEN '403' THEN 'horlicks health' WHEN '404' THEN 'coke cool drinks' WHEN '405' THEN 'sprite cool drinks'
                    WHEN '501' THEN 'paste colgate' WHEN '502' THEN 'soap sopu dettol'
                    WHEN '503' THEN 'shampoo' WHEN '504' THEN 'shampoo'
                    WHEN '601' THEN 'soap powder thool surf' WHEN '602' THEN 'paathiram vim dish'
                    WHEN '603' THEN 'toilet harpic' WHEN '604' THEN 'conditioner comfort'
                    WHEN '701' THEN 'milagai thool chilli' WHEN '702' THEN 'manjal thool turmeric'
                    WHEN '703' THEN 'masala garam' WHEN '704' THEN 'malli thool coriander'
                    ELSE tags END
                WHERE (tags IS NULL OR tags = '') AND barcode GLOB '8901030000[0-9][0-9]';
            """);

            // Clean Production setup - No dummy transactions, routes, salesmen, vehicles, godowns, or brands auto-seeded
            logger.info("Database schema & essential tables initialized cleanly.");

        } catch (SQLException e) {
            logger.error("Error seeding initial data", e);
            throw e;
        }
    }

    public static boolean resetDatabaseToFreshState() {
        return resetDatabaseToFreshState(true);
    }

    public static boolean resetDatabaseToFreshState(boolean keepCategories) {
        logger.info("Resetting business database to fresh state (keepCategories={})...", keepCategories);
        java.util.List<String> tablesToTruncate = new java.util.ArrayList<>(java.util.List.of(
            "loyalty_transactions", "sale_items", "sales", "sales_return_items", "sales_returns",
            "purchase_items", "purchases", "purchase_return_items", "purchase_returns",
            "stock_adjustments", "empty_returns", "receipts", "payments", "expenses",
            "customer_ledger", "supplier_ledger", "delivery_items", "delivery_challans",
            "van_load_items", "van_loads", "batches", "products", "customers", "suppliers",
            "salesmen", "vehicles", "routes", "godowns", "brands",
            "unit_conversions", "audit_logs"
        ));
        if (!keepCategories) {
            tablesToTruncate.add("categories");
        }

        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement()) {
            // Ensure latest schema columns exist (e.g. skip_sample_seed) before updating
            applyClientSchema(conn);

            stmt.execute("PRAGMA foreign_keys = OFF;");
            for (String table : tablesToTruncate) {
                try {
                    stmt.execute("DELETE FROM " + table + ";");
                    stmt.execute("DELETE FROM sqlite_sequence WHERE name='" + table + "';");
                } catch (SQLException ex) {
                    logger.warn("Notice resetting table {}: {}", table, ex.getMessage());
                }
            }
            stmt.execute("PRAGMA foreign_keys = ON;");

            // Re-create default Walk-in Customer
            try {
                stmt.execute("""
                    INSERT INTO customers (code, name, business_name, mobile, customer_type, opening_balance_type, payment_terms, price_level, active)
                    VALUES ('WALK-IN', 'Walk-in Customer', 'Retail Counter', '9999999999', 'RETAIL', 'DEBIT', 'IMMEDIATE', 'RETAIL', 1);
                """);
            } catch (SQLException ex) {
                logger.warn("Notice recreating Walk-in customer: {}", ex.getMessage());
            }

            // Remove any sample dummy users, leaving only admin
            try {
                stmt.execute("DELETE FROM users WHERE username != 'admin';");
            } catch (SQLException ex) {
                logger.warn("Notice removing sample users: {}", ex.getMessage());
            }

            // Ensure admin user exists
            ResultSet rsUser = stmt.executeQuery("SELECT COUNT(*) FROM users;");
            if (rsUser.next() && rsUser.getInt(1) == 0) {
                String adminHash = PasswordUtils.hashPassword("admin123");
                stmt.execute(String.format(
                    "INSERT INTO users (username, password_hash, full_name, role) VALUES ('admin', '%s', 'System Administrator', 'ADMIN');",
                    adminHash
                ));
            }

            // Reset invoice counter to 1 and mark skip_sample_seed = 1 so dummy products never re-seed
            try {
                stmt.execute("UPDATE company_settings SET starting_invoice_no = 1, skip_sample_seed = 1;");
            } catch (SQLException ex) {
                logger.warn("Notice resetting invoice counter: {}", ex.getMessage());
            }

            // Optimize and reclaim space
            try {
                stmt.execute("VACUUM;");
            } catch (SQLException ex) {
                logger.warn("Notice running vacuum: {}", ex.getMessage());
            }

            logger.info("Database successfully reset to clean, fresh state.");
            return true;
        } catch (SQLException e) {
            logger.error("Error resetting database", e);
            return false;
        }
    }

    public static void main(String[] args) {
        boolean keepCategories = true;
        if (args != null) {
            for (String a : args) {
                if ("--wipe-categories".equalsIgnoreCase(a)) keepCategories = false;
            }
        }
        System.out.println("Resetting database to fresh state (keepCategories=" + keepCategories + ")...");
        boolean ok = resetDatabaseToFreshState(keepCategories);
        if (ok) {
            System.out.println("SUCCESS: Database reset to completely fresh state!");
        } else {
            System.err.println("FAILED to reset database.");
            System.exit(1);
        }
    }
}

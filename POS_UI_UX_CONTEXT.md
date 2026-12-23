# Annachi Supermarket POS — Comprehensive Architecture, Feature & UI/UX Audit (`POS_UI_UX_CONTEXT.md`)

> **Audit Scope & Methodology:** Every finding, file path, symbol name, SQL table, CSS token, and UI/UX issue in this document was verified directly from the source code in `/Users/muthuhariramar/Development/Anachi Supermarket`. No application code was modified during this audit.

---

## Executive Summary

**Annachi Supermarket POS** (`com.cooldrinks.erp:cooldrinks-erp`, `APP_VERSION = 2.0.0`) is an **offline-first JavaFX 21 desktop POS & retail ERP** originally evolved from a beverage distribution system (`COOLDRINKS ERP`) into a Tamil/English bilingual supermarket billing, inventory, accounting, and GST compliance application.

### Key Architectural Strengths to Preserve
- **100% Offline SQLite (WAL mode)** stored in `%APPDATA%\SupermarketPOS\database\supermarket_pos.db` (Windows) / `~/.supermarket_pos/database/supermarket_pos.db` (macOS), decoupled from the application JAR so updates never overwrite store data.
- **Transactional Integrity:** Sales, purchases, stock deductions, customer/supplier ledgers, and loyalty points execute inside `DatabaseManager.executeTransaction(...)` / `executeTransactionWithResult(...)` with full reversal on edit/delete.
- **Thermal & Bilingual Printing:** Dual thermal print engine (`ReceiptPrinter` + `VectorReceiptRenderer`) supporting 58mm & 76/80mm rolls, 203 DPI raw ESC/POS (`GS v 0`), Tamil (`NotoSansTamil`), outlined monochrome bill logo, and pixel-snapped UPI + WhatsApp QR codes.
- **Bilingual Live UI (`I18n`) & Accessibility (`TextSize`, `SelectAllOnFocus`):** Runtime EN/TA translation via `/i18n/ta.tsv` and global font scaling (`1.0x`, `1.2x`, `1.4x`).

### Prioritized Redesign Opportunities
| Priority | Area | Core Problem | Redesign Opportunity |
| :--- | :--- | :--- | :--- |
| **P0 (Critical)** | **Billing Counter (`SalesBillingView`)** | Duplicate action bars (top + bottom + inline row buttons), misleading `"Hold / History"` button (no hold exists), 13-item crowded top bar, silent 40-tile search cap, `Enter` key trap in Payment modal. | Unified single-row header, true Hold/Park Bill drawer, dedicated keyboard-first scan/cart workspace, clean Payment modal with safe focus handling. |
| **P0 (Critical)** | **Role-Based Access Control (RBAC)** | `MainLayout` exposes all 13 sidebar modules to `CASHIER`; only `CustomerPointsDialog` & `CustomerFinanceDialog` check `isAdmin()`. Cashiers can delete bills, edit Balance Sheet, or clear DB. | Enforce role permissions (`ADMIN`, `CASHIER`, `MANAGER`) in navigation and destructive/financial actions. |
| **P1 (High)** | **Dead / Conflicting Modules** | `MobilePosView` uses GST-exclusive math vs `SalesBillingView` GST-inclusive; `EstimateBillsView` `"NEW ESTIMATE BILL"` opens regular billing; 5+ views are unlinked or orphaned (`RouteDeliveryView`, `EmptyReturnView`, `LedgerView`, `DailyVanLoadView`, `BackupRestoreView`). | Consolidate or remove legacy distribution views; fix `EstimateBillsView` and `MobilePosView` or retire them cleanly. |
| **P1 (High)** | **Design System & CSS Hygiene** | Inline styles override CSS classes across views; `styles.css` has duplicate rule blocks for `.dialog-pane`, `.tab-pane`, `.date-picker`, `.combo-box`; global scrollbars are hidden (`0px` width). | Centralize tokens into one clean theme stylesheet, remove inline style overrides, restore subtle visible scrollbars for discoverability. |
| **P2 (Medium)** | **Performance & Empty/Loading States** | `SalesListView`, `EstimateBillsView`, `StockOverviewView`, and `SupplierMasterView` re-query SQLite on every search keystroke on the FX thread. | Move DB queries off the FX thread (`Task`/async) and filter cached observable lists in memory with clear loading/empty states. |
| **P2 (Medium)** | **Missing Supermarket Workflows** | `sales_returns` and `purchase_returns` tables exist in schema without UI; no bill-level discount, no cash drawer kick (`ESC p`), no weighing scale serial integration. | Build Sales Return / Exchange modal, bill-level discount, and optional ESC/POS cash drawer kick. |

---

## 1. Project Overview

### 1.1 Application Purpose & Target Users
- **Purpose:** End-to-end retail supermarket POS billing, barcode/weight/box sales, purchase & stock management, customer credit & loyalty points, supplier payables, shop expenses, TNEB electricity tracking, GST compliance (GSTR-1/2/3B), financial reports, and encrypted backups.
- **Target Users:** South Indian retail supermarkets & grocery/beverage stores (specifically tailored for **Annachi Supermarket**, Madurai, Tamil Nadu), used by:
  - **Cashiers / Billing Operators:** Fast barcode/search billing, cash/UPI/card/credit checkout, thermal receipt printing, WhatsApp bill sharing.
  - **Store Owners / Admins:** Purchase entry, inventory & expiry tracking, supplier/customer ledger settlement, GST filing exports, P&L/Balance Sheet, loyalty rules, backups, and software updates.

### 1.2 Technology Stack & Versions (`pom.xml`)
- **Language / JDK:** Java `17` (`<maven.compiler.release>17</maven.compiler.release>`, UTF-8)
- **UI Framework:** JavaFX `21.0.2` (`javafx-controls`, `javafx-fxml`, `javafx-graphics`, `javafx-swing`, `javafx-web`) — *programmatic Java UI (no `.fxml` files used)*
- **Build & Packaging:** Apache Maven (`maven-compiler-plugin` `3.12.1`, `javafx-maven-plugin` `0.0.8`, `maven-shade-plugin` `3.5.1` producing fat JAR `cooldrinks-erp-1.0.0.jar`, with `<profile id="windows">` bundling Windows JavaFX natives)
- **Database:** SQLite via `org.xerial:sqlite-jdbc` `3.45.1.0` (WAL journal mode, `foreign_keys = ON`, `busy_timeout = 5000`)
- **Excel Import/Export:** Apache POI `5.2.5` (`poi`, `poi-ooxml`)
- **PDF Generation:** OpenPDF `1.3.39` (`com.github.librepdf:openpdf`)
- **QR / Barcode:** Google ZXing `3.5.3` (`core`, `javase`)
- **Security / Hashing:** `org.mindrot:jbcrypt` `0.4` (BCrypt cost 12) + JDK `AES/GCM/NoPadding` (`PBKDF2WithHmacSHA256`) for `.apos` backups
- **Logging:** SLF4J `2.0.12` + Logback Classic `1.4.14`
- **HTTP / Auto-Update:** `java.net.http.HttpClient` (JDK 17 built-in) backed by Cloudflare Workers + Cloudflare R2 (`annachi-pos-updates.guttbrains.workers.dev`)

### 1.3 Application Architecture & Folder Structure
- **Application Type:** Pure **Desktop Application** (single-JVM JavaFX client with embedded SQLite DB, packaged as an executable shaded JAR with `.bat` launchers for Windows and runnable on macOS/Linux).
- **Architecture Pattern:** Layered MVC-lite / Service-Repository:
  - `Launcher` → `MainApp` (loads bundled Tamil TTF fonts, runs `DatabaseInitializer.initialize()`, installs `I18n`, `TextSize`, `SelectAllOnFocus`, opens `LoginView`) → `MainLayout` (persistent sidebar + header + center `StackPane` router).
  - **UI Views (`ui/views/`):** Directly instantiate `Repository` and `Service` classes (no DI container or ViewModel layer).
  - **Repositories (`repository/`):** Raw JDBC `PreparedStatement`/`ResultSet` queries via `DatabaseManager.getConnection()`.
  - **Database Schema (`DatabaseInitializer.java`):** 40 SQLite tables (`users`, `company_settings`, `routes`, `salesmen`, `vehicles`, `customers`, `suppliers`, `brands`, `categories`, `units`, `unit_conversions`, `godowns`, `products`, `batches`, `sales`, `sale_items`, `sales_returns`, `sales_return_items`, `purchases`, `purchase_items`, `purchase_returns`, `purchase_return_items`, `stock_adjustments`, `empty_returns`, `receipts`, `payments`, `expense_categories`, `expenses`, `customer_ledger`, `supplier_ledger`, `delivery_challans`, `delivery_items`, `van_loads`, `van_load_items`, `audit_logs`, `electricity_readings`, `electricity_monthly_bills`, `electricity_tariff_slabs`, `balance_sheet_config`, `loyalty_transactions`).

```text
src/main/
├── java/com/cooldrinks/erp/
│   ├── Launcher.java, MainApp.java
│   ├── config/AppConfig.java
│   ├── database/ (DatabaseManager, DatabaseInitializer)
│   ├── i18n/I18n.java
│   ├── model/ (33 POJOs/records)
│   ├── repository/ (16 JDBC repositories)
│   ├── service/ (10 services: Auth, Backup, CatalogSync, AppUpdate, Loyalty, Print, PurchasePdf, ReceiptPrinter, VectorReceiptRenderer, TamilTranslator)
│   ├── ui/
│   │   ├── MainLayout.java, IconFactory.java, SelectAllOnFocus.java, TextSize.java
│   │   ├── components/ (CustomerSuggest, LanguageButton, PasswordEye, ProductCell, ProductSearchField, ScreenShortcuts, TextSizeButton)
│   │   └── views/ (19 Views + 6 Dialogs)
│   └── utils/ (AlertUtils, Excel*Importers, ExcelExporter, FormatUtils, MobileUtils, PDFUtils, PasswordUtils)
└── resources/
    ├── css/styles.css
    ├── fonts/ (NotoSansTamil-Regular.ttf, NotoSansTamil-Bold.ttf)
    ├── i18n/ta.tsv
    └── images/ (annachi_logo.png, annachi_logo_outline.png)
```

### 1.4 Existing UI Frameworks, Component Libraries & Styling Methods
- **No external JavaFX UI libraries** (no ControlsFX, JFoenix, MaterialFX, or AtlantaFX).
- **Styling:** Hybrid of global stylesheet (`src/main/resources/css/styles.css`, 1,675 lines) and heavy inline `.setStyle(...)` CSS strings inside Java view classes.
- **Icons:** Custom `IconFactory.java` rendering 24×24 `SVGPath` vector icons.

---

## 2. Complete Feature Inventory

| Module / Feature | Status | Purpose & Current Functionality | User Workflow | Related Files | Dependencies |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **POS Billing Counter** | **Full** | Fast retail/wholesale billing with barcode scan, tile grid, Piece/Box/Weight billing, GST-inclusive math, multi-mode payment, loyalty, thermal print & WhatsApp. | Scan/search item → adjust qty/unit/weight/discount → optional customer mobile → Pay (`F5`) → print/PDF/WhatsApp. | `SalesBillingView`, `SalesRepository`, `LoyaltyService`, `ReceiptPrinter` | `ProductRepository`, `CustomerRepository`, `SettingsRepository`, `AccountsRepository` |
| **Sales History & Bill Viewer** | **Full** | Searchable invoice list, view/reprint thermal or A5 GST PDF, WhatsApp share, edit bill, delete/revert bill. | Open Sales History → search invoice/customer → View/Print, Edit (reloads into `SalesBillingView`), or Delete (reverts stock/ledger/points). | `SalesListView`, `SalesRepository`, `PrintService`, `ReceiptPrinter` | `SalesBillingView`, `LoyaltyService` |
| **Products Catalog** | **Full** | CRUD for products with Tamil auto-translation, auto-SKU per category, barcode, MRP/retail/wholesale/box pricing, GST%, HSN, photo upload, Excel import/export. | Open Products → search/filter → `+ Add Product` / `Edit` / `Excel` import-export / `Categories`. | `ProductMasterView`, `CategoryManagerDialog`, `TamilTranslator`, `ExcelProductImporter` | `ProductRepository`, `CategoryRepository` |
| **Inventory & Stock Overview** | **Full** | 4-tab stock monitor (Cases+Pcs, Low Stock, Expiry/Batches, Category Valuation), quick stock edit, stock inward, stock adjustment, Excel import/export. | Open Inventory → filter/inspect tabs → Quick Edit, Inward, or Stock Adjustment. | `StockOverviewView`, `ExcelInventoryImporter` | `ProductRepository`, `CategoryRepository` |
| **Purchase Entry & History** | **Full** | Supplier purchase invoice entry with Piece/Box mode, editable buy cost/GST/expiry, landed cost sync to product master, All Purchases modal & PDF. | Select supplier & invoice → add items from catalog → edit qty/rate/GST/expiry → Save (`F6`) / Save & PDF (`F7`). | `PurchaseEntryView`, `PurchaseRepository`, `PurchasePdfGenerator` | `ProductRepository`, `SupplierRepository`, `AccountsRepository` |
| **Customers & Loyalty Finance** | **Full** | Customer directory, Walk-in + registered customers, Outstanding Due tab, credit limit checks, 5-tab finance dialog, payment receipts, loyalty points history & admin adjustment. | Open Customers → filter All/Day/Week/Month/Due → Finance modal (`Receive Payment`, `Add Old Due`, `Points`, `Export Ledger`). | `CustomerMasterView`, `CustomerFinanceDialog`, `CustomerPointsDialog`, `LoyaltyService` | `CustomerRepository`, `CustomerFinanceRepository`, `AccountsRepository` |
| **Suppliers & Payables** | **Full** | Supplier directory, payable tracking, 4-tab finance dialog, supplier payment vouchers, old payable adjustments, Excel import/export. | Open Suppliers → search/filter → Finance modal (`Pay Supplier`, `Add Old Payable`, `Export Ledger`). | `SupplierMasterView`, `SupplierFinanceDialog`, `ExcelSupplierImporter` | `SupplierRepository`, `SupplierFinanceRepository`, `AccountsRepository` |
| **Shop Expenses** | **Full** | Daily/monthly expense entry by head & payment mode with today/month totals and delete. | Pick date, head, details, amount, mode → `+ ADD EXPENSE` → filter by month. | `ExpensesView`, `AccountsRepository` | `AuthenticationService` |
| **Electricity Meter & TNEB Billing** | **Full** | Morning/night meter readings, auto unit & cost estimation, monthly TN TNEB LT-V / LT-IA slab calculation, editable tariff slabs, Mark Paid -> Expense. | Enter Morning/Night start & end readings → Save → view Monthly EB Bills → Mark Paid. | `ElectricityView`, `ElectricityRepository` | `AccountsRepository` |
| **GST Compliance Manager** | **Full** (PDF partial) | KPIs (Sales GST vs Purchase ITC vs Net), easy per-product GST% editor, 42-item CBIC HSN guide, GSTR-1, GSTR-2, GSTR-3B, 15-col Excel import/export. | Pick date range → switch tabs (`Setup`, `42 Items`, `GSTR-1/2/3B`) → edit/apply rates or export Excel/PDF. | `GSTComplianceView`, `ReportRepository`, `PDFUtils`, `ExcelExporter` | `ProductRepository`, `SettingsRepository` |
| **Financial Reports & P&L / BS** | **Full** (P&L/BS no export) | Daily, Weekly, Monthly reports (Excel export), P&L statement, editable Balance Sheet Position, embedded GST tab. | Select tab → pick period → View/Refresh → Export Excel (Daily/Weekly/Monthly). | `FinancialReportsView`, `ReportRepository`, `ExcelExporter` | `GSTComplianceView` |
| **Dashboard Overview** | **Full** | 4 KPI cards, quick POS buttons (`F5` new bill), Recent 10 Sales (click to view), Low Stock table, 7-day bar chart. | Landing/overview screen for quick navigation and daily pulse. | `DashboardView`, `ReportRepository` | `SalesRepository`, `ProductRepository`, `SalesListView` |
| **Settings, Backup, Catalog Sync & Updates** | **Full** (User Mgmt read-only) | 8-tab Settings (Shop, Billing, Loyalty, Printer, GST Info, Users, Backup/Catalog Sync/Reset, App Updates via Cloudflare R2). | Open Settings → configure shop/printer/loyalty → Save / Preview / Backup / Sync / Update. | `SettingsView`, `BackupService`, `CatalogSyncService`, `AppUpdateService` | `SettingsRepository`, `CategoryRepository`, `UserRepository` |
| **Bilingual UI & Text Scaling** | **Full** | Live EN/TA UI switching (`/i18n/ta.tsv`), global font scale (`1.0x`/`1.2x`/`1.4x`), numeric select-all on focus. | Click header `EN/தமிழ்` or `A+` buttons; persists in `Preferences`. | `I18n`, `TextSize`, `SelectAllOnFocus`, `LanguageButton`, `TextSizeButton` | `ta.tsv`, bundled Tamil TTF fonts |
| **Customer Ledger (Standalone)** | **Unlinked** | Customer-wise Debit/Credit/Balance ledger + Excel export. Superseded by `CustomerFinanceDialog`. | Accessible only via `MainLayout.loadAccountsView()` (no sidebar button). | `LedgerView`, `AccountsRepository` | `CustomerRepository`, `ExcelExporter` |
| **Data Management Center** | **Unlinked** | Combined Excel import/export + `.db`/`.apos` backup/reset. Duplicated in `SettingsView` & Master views. | Accessible only via `MainLayout.loadBackupView()` (no sidebar button). | `BackupRestoreView`, `BackupService` | `Excel*Importer` |
| **Estimate / Quotation Bills** | **Partial / Broken** | Lists `EST/%` sales and prints quotes, but `NEW ESTIMATE BILL` opens normal billing and `comboFormat` has no listener. | Accessible only via `MainLayout.loadEstimateBillsView()` (no sidebar button). | `EstimateBillsView`, `SalesRepository` | `SalesBillingView` |
| **Mobile POS (Card Grid)** | **Partial / Deprecated** | Card-based POS with Box+Unit spinners and GST-exclusive math; `MainLayout.loadMobilePosView()` redirects to `SalesBillingView`. | Unreachable in normal navigation. | `MobilePosView` | `SalesRepository`, `ProductRepository` |
| **Daily Van Load & Settlement** | **Unlinked** | 3-tab van loading, trip settlement, and history for distribution routes. | Accessible only via `MainLayout.loadDailyVanLoadView()` (no sidebar button). | `DailyVanLoadView`, `VanLoadRepository` | `ProductRepository`, `RouteRepository` |
| **Route Delivery & Empty Returns** | **Orphaned** | Read-only 4-tab route/challan/salesman/vehicle viewer (`RouteDeliveryView`) and bottle/crate return tracker (`EmptyReturnView`). | Completely unreachable (no sidebar button, no `MainLayout` loader). | `RouteDeliveryView`, `EmptyReturnView` | `RouteRepository`, `EmptyReturnRepository` |
| **Sales & Purchase Returns** | **Schema-Only** | `sales_returns`, `sales_return_items`, `purchase_returns`, `purchase_return_items` tables exist in SQLite; zero UI/repository implementation. | Not available to users. | `DatabaseInitializer.java` (L413–515) | — |

---

## 3. Supermarket Billing System Deep-Dive

### 3.1 Barcode Scanning & Product Search
- **Global Scanner Key Capture (`SalesBillingView` L135–149):** `root.addEventFilter(KeyEvent.KEY_TYPED, ...)` routes alphanumeric keystrokes to `txtBarcodeOrCode` whenever focus is not inside another `TextInputControl`.
- **Scan/Code Resolution (`handleScanOrCodeInput`, L1281–1333):** On `Enter`, strips trailing `b`/`box` (when starting with a digit, e.g. `101b` → box mode), checks `productRepository.findByBarcode(input)`, and falls back to `currentFilteredProducts.get(0)` or `productRepository.search(input)`.
- **Search Ranking (`ProductRepository.rank` & `sortByRelevance`, L86–256):** Matches across English name, Tamil name, code, barcode, tags (Tanglish like `"arisi"`, `"paal"`), and category; capped at **40 tiles** in `SalesBillingView` (`30` in `ProductSearchField`).

### 3.2 Quantity, Box & Weight-Based Billing
- **Piece vs Box:** `+ Box (N)` button on tiles (when `packSize > 1 && boxSellingPrice > 0`), `101b`/`101box` scan suffix, or cycling the cart `Unit` column (`PCS` → `WS` → `BOX`).
- **Weight-Based Billing (`F3` / `Kg / Price`, `openWeightAndRateDialog`, L1377–1616):**
  - 12 preset chips: `50 g`, `100 g`, `150 g`, `200 g`, `250 g (¼ Kg)`, `500 g (½ Kg)`, `750 g (¾ Kg)`, `1 Kg`, `1.5 Kg`, `2 Kg`, `5 Kg`, `1 Pc (Reset)`.
  - Editable grams, unit label, base rate/kg, qty, and final line rate; scales MRP proportionally.
- **Stock Deduction Caveat (`SalesRepository.calculateStockPieceQty`, L723–753):** `current_stock` in SQLite is an `INTEGER`. `*G` units divide grams by `1000.0` and `Math.round(...)`, so `1 × 250g` rounds to `0` pieces deducted.

### 3.3 MRP, Selling Price, Discounts & Wholesale
- **MRP & Savings:** Each `SaleItem` stores `mrp` (`p.getMrp() * packSize` for `BOX`). Receipts compute `Total MRP`, `Discount` (`Total MRP - Grand Total`), and `"You saved ₹..."` in green.
- **Price Override & Discounts (`SalesBillingView`):**
  - `Price` toolbar button overrides `item.setRate(r)`.
  - `Discount` toolbar button sets line-level `item.setDiscount(d)` (`net = Math.max(0, rate * qty - disc)`).
  - `Free` toolbar button sets `rate = 0, discount = 0`.
  - **No bill-level discount** (`sale.setDiscount(0.0)` is hardcoded).
- **Wholesale / B2B Mode (`F4`):** Toggles cart between `PCS` (`retailRate`/`sellingRate`) and `WS` (`wholesaleRate`), flags `sale.setPriceType("WHOLESALE")`, prints `"WHOLESALE (B2B) BILL"`, and awards **0 loyalty points**.

### 3.4 GST & Tax Calculations
- **`SalesBillingView`:** **GST-inclusive in MRP** (`taxable = net / (1 + gst% / 100)`, `tax = net - taxable`, split 50/50 CGST/SGST, `igst = 0`).
- **`MobilePosView` (Discrepancy):** Computes **GST-exclusive** (`taxable = qty * rate`, `total = taxable + gst`).

### 3.5 Payment Methods, Credit & Loyalty Points
- **Quick Pay & Payment Modal (`F5`, `openPaymentDialog`, L1717–2120):**
  - Modes: `CASH` (quick tender chips: exact, ceil 50, ceil 100, 500, 1000, 2000, Credit/Due ₹0), `UPI` (live dynamic UPI QR via ZXing), `CARD`, `SPLIT`, `CREDIT`.
  - **Credit Sales:** `confirmCredit()` requires a non-walk-in customer with a valid 10-digit mobile, displays `AccountsRepository.getCustomerOutstanding()`, warns if exceeding `creditLimit`, and records to `customer_ledger`.
  - **Loyalty Points (`LoyaltyService`):** Eligibility requires a non-`WALK-IN` customer with a valid 10-digit mobile (`!= "9999999999"`). Supports category-wise earn rates (`categories.points_per_100`), proportional earn reduction when redeeming points, and **net total after points discount** on receipts & UPI QR.

### 3.6 Hold/Resume, Returns & Shortcuts
- **Hold & Resume Bills:** **Not implemented.** The `"Hold / History"` button in `SalesBillingView` only opens `SalesListView`.
- **Returns / Exchanges:** **Not implemented** (only full bill **Edit** via `updateSaleInTransaction` and **Delete** via `deleteSaleInTransaction` in `SalesListView`).
- **Keyboard Shortcuts (`ScreenShortcuts.whileShowing`):** `F1`/`F2` (Search/Scan), `F3` (Weight/Price), `F4` (Retail/Wholesale), `F5` (Pay & Print), `F9` (Reprint Last Bill); `Enter`/`Esc` in modals.

---

## 4. Inventory & Management Summary

- **Products (`ProductMasterView`):** Code, Barcode, English & Tamil Name (`TamilTranslator` 1,000+ term dictionary + phonetic fallback), Category (`CategoryManagerDialog`), HSN, GST%, Purchase/Retail/Wholesale/Box/MRP rates, Pack Size, Min Stock, Expiry, Product Photo (`AppConfig.getImagesDirectory()`), Tags, and Excel import/export (`ExcelProductImporter`).
- **Stock (`StockOverviewView`):** 4 tabs (`All Stock`, `Low Stock`, `Expiry & Batches`, `Category Summary`), case+loose inward/adjustment dialogs (note: adjustment `comboReason` is not persisted to DB), and `ExcelInventoryImporter`.
- **Purchases (`PurchaseEntryView`):** Supplier invoice entry, Box/EA toggle, landed buy cost & GST/expiry editing, optional buy-price sync to `products`, `customer/supplier_ledger` posting, `All Purchases` history modal, and `PurchasePdfGenerator`.
- **CRM & Suppliers (`CustomerMasterView`, `SupplierMasterView`):** Period filters (`All`/`Day`/`Week`/`Month`), `Due Only` filter, 4–5 tab Finance Modals (`CustomerFinanceDialog`, `SupplierFinanceDialog`), payment receipt/voucher dialogs, due adjustments, and Excel importers.
- **Expenses & Electricity (`ExpensesView`, `ElectricityView`):** Expense head tracking + TN TNEB LT-V / LT-IA morning/night meter reading calculator with editable tariff slabs and 1-click `Mark Paid` → Cash Expense.
- **Reports & GST (`FinancialReportsView`, `GSTComplianceView`):** Daily/Weekly/Monthly reports, P&L, editable Balance Sheet, 42-item CBIC HSN guide, GSTR-1/2/3B, 15-col Excel export/import.
- **Distribution & Returns (`DailyVanLoadView`, `RouteDeliveryView`, `EmptyReturnView`):** Unlinked/orphaned views for van loading, trip settlement, route/challan display, and bottle/crate returns.
- **Catalog Sync (`CatalogSyncService`) & Updates (`AppUpdateService`):** Non-destructive `.tsv` catalog merge (matches by `barcode → code → name`, never deletes store products/stock/prices) + Cloudflare R2/Workers auto-updater with pre-update `BackupService` snapshot.

---

## 5. Complete Screen Inventory

| Screen / Modal | Route / Loader | Source Path | Layout Structure | Key Actions & Filters | Table Columns / Fields | Known UI/UX Problems |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Login Screen** | Startup | `ui/views/LoginView.java` | Centered `VBox` card (`420px`) on `#F8FAFC` | Sign In (`Enter`), Language switch, Forgot Password / Reset to `admin123` | `txtUsername`, `txtPassword` + `PasswordEye` | Forces password change via modal on `admin123`; no Remember Username. |
| **Main Shell** | Root | `ui/MainLayout.java` | `BorderPane`: Collapsible Sidebar (`230px`/`68px`) + Top Header + `StackPane` | 13 nav buttons, Sidebar toggle, `A+` TextSize, `EN/தமிழ்`, User menu (Change Password), Update Ready btn, Sign Out | — | **Zero RBAC hiding** on sidebar; 5 loaders unlinked (`Backup`, `VanLoad`, `Estimate`, `Accounts`, `MobilePos`). |
| **Dashboard** | `Dashboard` | `ui/views/DashboardView.java` | `VBox`: 4 KPI cards + Quick Toolbar + Recent Sales & Low Stock/Chart | `F5` New Bill, Add Product, Customers, Reports, History, Refresh, clickable KPIs | Recent (`Bill #`, `Customer`, `Mode`, `Amount`); Low Stock (`Product`, `Stock Left`) | `todayBills` uses `findRecentSales(100).size()` (not filtered to today); Add Product navigates instead of opening modal. |
| **Billing Counter** | `Billing` | `ui/views/SalesBillingView.java` | `BorderPane`: Top Bar + Left Catalog (`56%`) + Right Cart (`44%`) | `F1-F5`, `F9`, Clear, Logo toggle, Hold/History, Weight/Price, Discount, Free, Quick Pay (2×3) | Cart: `#`, `Product`, `Unit`, `Rate`, `Qty`, `GST%`, `Total`, `x` | Duplicate toolbars, fake `"Hold / History"` label, 13-node crowded top bar, silent 40-tile cap, `Enter` trap in Pay dialog. |
| **Sales History** | `Sales History` | `ui/views/SalesListView.java` | `VBox`: Search toolbar + `TableView` | Search, Export Excel, New Sale, Print/View (`900×700` modal), Edit, Delete | `Invoice No`, `Date`, `Customer`, `Type`, `Mode`, `Total`, `Due`, `Status`, `Actions` | Re-queries DB per keystroke; no date/status/due filters; Excel omits `Type` & `Due`. |
| **Products Catalog** | `Products` | `ui/views/ProductMasterView.java` | `VBox`: Header/Filter card + `TableView` | Search, Category filter, Excel menu, Categories modal, `+ Add Product`, Edit, Delete | `Code`, `Name` (thumb/EN/TA), `Category`, `Piece`, `WS`, `Box`, `Stock`, `Status`, `Actions` | `colBar` defined but omitted; Status hardcodes `<= 10` instead of `minStock`; Form `1180px` > `1100px` min stage. |
| **Inventory & Stock** | `Inventory` | `ui/views/StockOverviewView.java` | `VBox`: Header + 3 KPIs + 4-tab `TabPane` | Cat/Search filter (Tab 1), Excel menu, Stock Adjustment, Quick Edit, Inward | Master (12 cols), Low Stock (6 cols), Batches (6 cols), Cat Summary (5 cols) | Re-queries DB per keystroke; 12-col Master table overflows horizontally; Adjustment `comboReason` discarded. |
| **Purchase Entry** | `Purchases` | `ui/views/PurchaseEntryView.java` | `BorderPane`: Top ribbon + Left Catalog (`33%`) + Right Invoice (`67%`) | `F2`, `F6` Save, `F7` Save+PDF, `+ New Product`, `+ Supplier`, `All Purchases` | `#`, `Item`, `Unit`, `Pack`, `Qty`, `Buy`, `GST%`, `Expiry`, `Total`, `Actions` | `HSN/MRP/Ex-GST/Dis/Taxable` cols built but omitted; Expiry is raw text; Save/Cancel jumps to Billing. |
| **Customers** | `Customers` | `ui/views/CustomerMasterView.java` | `VBox`: 4 KPIs + 2-tab `TabPane` (`All`, `Outstanding`) | Search, `All/Day/Week/Month`, `Due Only`, Excel menu, `+ Add`, Finance, Pay, Points | `Code`, `Name`, `Mobile`, `Bills`, `Purchases`, `Paid`, `Due`, `Points`, `Actions` | Sync DB refresh on FX thread; no `CONSTRAINED_RESIZE_POLICY` on main tables. |
| **Suppliers** | `Suppliers` | `ui/views/SupplierMasterView.java` | `VBox`: 4 KPIs + Toolbar + `TableView` | Search, `All/Day/Week/Month`, `Due Only`, Excel menu, `+ New`, Finance, Pay, Edit, Del | `Code`, `Name`, `Mobile`, `GSTIN`, `Bills`, `Purchased`, `Paid`, `Payable Due`, `Actions` | No dedicated Payable tab; `applyFilters()` queries DB per keystroke. |
| **Shop Expenses** | `Expenses` | `ui/views/ExpensesView.java` | `VBox`: Inline add bar + Month/Totals bar + `TableView` | Add Expense, Month `DatePicker`, Delete | `Date`, `Head`, `Details`, `Amount`, `Paid by`, `Entered by`, `Delete` | Calendar `DatePicker` used for month selection; no Edit expense; no search/head filter. |
| **Electricity (EB)** | `Electricity` | `ui/views/ElectricityView.java` | `VBox`: Header + 4 KPIs + 2-tab `TabPane` | Tariff selector, Slab Editor modal, Save Reading, Mark Paid -> Cash Expense | Daily (11 cols), Monthly EB (11 cols) | `Mark Paid` hardcodes `CASH`; Slab Editor cannot add/remove slab rows. |
| **GST & Tax** | `GST & Tax` | `ui/views/GSTComplianceView.java` | `VBox`: Header + 3 KPIs + Segmented 5-tab bar + Content | Date filter, Refresh, Export Excel/PDF, Quick GST% editor, 42-item CBIC apply | Setup (14 cols), CBIC, GSTR-1/2 (11 cols), GSTR-3B (6 cols) | `Export PDF` does nothing on `MASTER`/`CBIC`; Import matches by exact Name instead of Code; Cess item sets `40%` GST. |
| **Reports & P&L** | `Reports` | `ui/views/FinancialReportsView.java` | `VBox`: Header + 6-tab `TabPane` (lazy tabs 2–6) | Date/Year filters, Export Excel (tabs 1–3), Save/Reset Balance Sheet | Daily, Weekly, Monthly, P&L, Balance Sheet, embedded GST | Tab 6 duplicates `GST & Tax`; Balance Sheet lacks `ScrollPane`; no export for P&L or BS. |
| **Settings** | `Settings` | `ui/views/SettingsView.java` | `VBox` + 8-tab `TabPane` | Shop, Billing, Loyalty, Printer (Preview/PDF/Test), GST Info, Users, Backup/Sync/Reset, Updates | Users (`Username`, `Full Name`, `Role`), Category Points grid | `User Management` tab is read-only (no add/edit/deactivate user UI); 11 `CompanySettings` DB fields have no UI. |
| **Unlinked / Orphaned** | No sidebar | `BackupRestoreView`, `LedgerView`, `EstimateBillsView`, `MobilePosView`, `DailyVanLoadView`, `RouteDeliveryView`, `EmptyReturnView` | Standalone views & tab panes | Various | Various | Unreachable from sidebar; `EstimateBillsView` & `MobilePosView` have broken/conflicting logic. |
| **Key Modals** | Popups | `CustomerFinanceDialog`, `SupplierFinanceDialog`, `CustomerPointsDialog`, `CategoryManagerDialog`, `ChangePasswordDialog`, `AlertUtils` | `Stage` (`APPLICATION_MODAL`) + `Alert` | Receive/Make Payment, Due Adjust, Points Adjust, Category CRUD, Password Change | Ledger, Receipts, Bills, Points History, Categories | `SupplierFinanceDialog` lacks invoice viewer on Purchase Bills; `AlertUtils` wraps standard JavaFX `Alert`. |

---

## 6. Customization System

### 6.1 Database-Persisted Settings (`CompanySettings` / `company_settings`)
- **UI-Editable in `SettingsView`:**
  - *Shop Details:* `companyName` (auto-maps Annachi/Mallika/Cooldrinks to Tamil `"அண்ணாச்சி சூப்பர் மார்க்கெட்"` on TA receipts), `phone` (also builds WhatsApp order QR), `email`, `address`, `city`, `gstin`, `upiId` (builds dynamic UPI QR), `logoPath` (copied to `AppConfig.getImagesDirectory()`).
  - *Billing:* `invoicePrefix`, `startingInvoiceNo`, `mobileRequired` (enforced in `SalesBillingView.checkMobileForBill()`).
  - *Loyalty:* `loyaltyEnabled`, `loyaltySpendPerPoint`, `loyaltyPointValue`, `loyaltyMinRedeem`, plus per-category `points_per_100` (`CategoryRepository`).
  - *Printer:* `receiptPrinter` (OS printer, System Default, or `"Save & Open as PDF (No Printer)"`), `receiptWidthMm` (`58` or `76/80`), `autoPrint`, `printLogo`.
- **Schema-Only (No UI in `SettingsView`):** `district`, `state`, `pinCode`, `pan`, `fssai`, `bankName`, `accountNumber`, `ifsc`, `financialYear`, `defaultGstType`, `defaultPaymentMode`.

### 6.2 User-Local Preferences (`Preferences.userRoot().node("supermarket-pos")`)
- `"language"` (`EN` / `TA`): Live UI translation (`I18n`).
- `"textSize"` (`NORMAL` 1.0x / `LARGE` 1.2x / `EXTRA` 1.4x): Global font & modal scaling (`TextSize`).
- `"billLanguage"` (`TA` / `BILINGUAL` / `EN`): Receipt, PDF & WhatsApp bill language (`ReceiptPrinter`).
- `"escposDirect"` (`boolean`): Raw 203 DPI ESC/POS raster printing (`VectorReceiptRenderer`).
- `"updateManifestUrl"` (`String`): Update check URL (`AppUpdateService`, default `https://annachi-pos-updates.guttbrains.workers.dev/version.json`).
- `"catalogSeedSha256"` (`String`): Last applied bundled `/catalog/default_catalog.tsv` hash (`CatalogSyncService`).

---

## 7. Current Design System (`styles.css` + Inline Styles)

- **Theme:** Light theme only (no dark mode).
- **Color Palette:**
  - *Surfaces:* `#FFFFFF` (cards/tables/inputs), `#F8FAFC` (app `.root`, table headers), `#FAFAFA` (`.sidebar`), `#F1F5F9` / `#F3F4F6` / `#EFEFEF` (hovers/active nav).
  - *Text:* `#0F172A` (primary), `#1E293B` / `#334155` (secondary), `#475569` / `#64748B` (muted/captions), `#94A3B8` / `#9CA3AF` (placeholders).
  - *Accents:* Primary Blue `#2563EB` (`#1D4ED8` hover, `#EFF6FF` tint); Emerald `#10B981` / `#059669` (`#ECFDF5` tint); Danger Red `#EF4444` / `#DC2626` (`#FEF2F2` tint); Amber `#D97706` / `#B45309` (`#FFFBEB` tint); Purple `#7C3AED` (`MobilePosView` / wholesale).
  - *Borders:* `#E2E8F0` (cards), `#CBD5E1` (inputs), `#EAECEF` (sidebar).
- **Typography:** `"System"` (`13px` base, LCD smoothing); Tamil fallback chain (`Nirmala UI`, `Tamil Sangam MN`, `Kohinoor Tamil`, `Tamil MN`, `Noto Sans Tamil`, `Latha`); bundled `NotoSansTamil-Regular.ttf` & `NotoSansTamil-Bold.ttf` for UI + thermal rendering.
- **Sizes & Spacing:** `10–12px` badges/meta/headers, `12.5–14px` body/inputs/buttons, `16–22px` titles/KPIs, `28–32px` POS/Payment hero totals. Padding `6–10px` (controls), `10–20px` (cards/modals).
- **Border Radii:** `4px` (badges), `6–7px` (inputs/buttons), `8–10px` (cards/tables), `12px` (modals), `14–20px` / `999px` (pills).
- **Icons:** `IconFactory` SVG paths (`0.72` sidebar, `0.85` cards).
- **Tables & Forms:** `40px` table header, `46px` row height, uniform `#FFFFFF` rows (no zebra striping), `#EFF6FF` selection. Scrollbars hidden (`0px` width/opacity `0`).
- **Inconsistencies & Duplications:**
  - `styles.css` contains duplicated `.date-picker` / `.date-picker-popup` blocks (L1121–1271 & L1491–1672), duplicated `.dialog-pane` blocks (L651–685 & L1276–1331), and 3 separate `.tab-pane` blocks (L422–445, L1068–1095, L1333–1362) with conflicting `.tab:selected` backgrounds (`#FFFFFF` vs `#EFF6FF`).
  - Heavy reliance on inline `.setStyle(...)` across views (`GSTComplianceView`, `SettingsView`, `BackupRestoreView`, `PurchaseEntryView`, `MobilePosView`), overriding CSS classes.

---

## 8. Hardware & Operational Requirements

- **Barcode Scanners:** Supported via keyboard-wedge USB HID emulation (`SalesBillingView` `KEY_TYPED` filter + `Enter` submit).
- **Thermal Printers:** 58mm (`48mm` content / `384` dots) and 76/80mm (`66mm` content / `512`–`576` dots) via OS print driver (`javax.print` + Java2D `VectorReceiptRenderer`) or direct 203 DPI ESC/POS raster (`GS v 0` + `ESC d 4` + `GS V 66 20`). Automatic PDF fallback when no physical printer or virtual printer is selected.
- **Weighing Scales:** **No serial/USB scale integration**; weight billing is manual via `F3` Weight & Price dialog.
- **Cash Drawers & Customer Displays:** **No integration** (no `ESC p` drawer kick command, no pole/secondary customer display).
- **Offline, Sync & Updates:** 100% offline SQLite WAL; `.db` / `.zip` / AES-GCM `.apos` encrypted backups (`BackupService`); safe non-destructive `.tsv` catalog merge (`CatalogSyncService`); online-optional update check & self-replacing JAR restart (`AppUpdateService` → `annachi-pos-updates.guttbrains.workers.dev`).
- **Screen Resolutions:** Login opens at `1280×768`; `MainLayout` sets `minWidth(1100)`, `minHeight(680)`, and `setMaximized(true)`. `ProductMasterView.showProductForm` (`1180×560`, `minWidth=1020`) is tight on 1024px–1280px screens.

---

## 9. User Roles & Workflows

- **Defined Roles:** `ADMIN` (`AuthenticationService.isAdmin()`) and `CASHIER` (default fallback in `MainLayout`).
- **Actual Permission Enforcement:** **Almost nonexistent.** Only `CustomerPointsDialog` and `CustomerFinanceDialog` (`buildPointsTab`) gate manual point adjustments behind `isAdmin()`. All 13 sidebar tabs and all CRUD/delete/financial/settings/reset actions are exposed to `CASHIER`.
- **Daily Supermarket Operational Workflow (as implemented):**
  1. **Counter Open:** Launch app (`Run_Supermarket_POS.bat`) → `AppUpdateService` silently checks Cloudflare for updates → `LoginView` (`admin` / staff) → default screen is `BILLING COUNTER`.
  2. **Customer Billing:** Scan/search items (`F1`/`F2`), adjust weight (`F3`) or Retail/Wholesale (`F4`), enter customer mobile (auto-lookup + points badge), checkout (`F5`) via Cash/UPI QR/Card/Split/Credit + optional points redeem → thermal receipt prints (`autoPrint` or manual) / WhatsApp share.
  3. **Back-Office / Stock / Purchases:** Receive supplier stock (`PurchaseEntryView`, `F6`/`F7`), adjust/check low stock (`StockOverviewView`), record shop expenses (`ExpensesView`) & morning/night EB meter readings (`ElectricityView`).
  4. **Closing & Reconciliation:** Review `DashboardView` or `FinancialReportsView` (Daily/Weekly/Monthly reports, P&L), collect customer dues (`CustomerMasterView`), pay suppliers (`SupplierMasterView`), and run `.zip` / `.apos` backup (`SettingsView`). *(Note: There is no dedicated Shift Close / Cash Drawer Reconciliation / Z-Report screen.)*

---

## 10. Visual UI/UX Audit

> *Note: Live GUI window screenshots were not captured in this headless agent session; the audit below is grounded directly in the JavaFX layout code, `styles.css`, and the verified 203 DPI thermal bill render.*

1. **Outdated Visual Elements:** Mixing JavaFX Modena defaults with custom inline styles, bright pastel KPI boxes (`FinancialReportsView`), hidden 0px scrollbars (users cannot see scroll position or drag thumbs), and raw text cells for dates (`PurchaseEntryView` expiry).
2. **Poor Visual Hierarchy:** `SalesBillingView` shows 13 items in the top bar plus two separate action toolbars plus inline row buttons, competing with the primary cart & `Pay & Print (F5)` CTA.
3. **Alignment & Spacing Problems:** `ProductMasterView` form (`1180px`) exceeds `MainLayout` min width (`1100px`); `StockOverviewView` Master table (12 columns) overflows horizontally; `PurchaseEntryView` omits 5 defined columns (`HSN`, `MRP`, `Ex-GST`, `Dis`, `Taxable`).
4. **Accessibility Issues:** Hidden scrollbars hurt mouse/touch accessibility; `MobilePosView` renders dark default label text on `#6D28D9` purple; `TextSize` scales fonts globally, which can clip fixed-width labels.
5. **Unnecessary Clicks & Productivity Friction:** `MobilePosView` requires spinning + clicking `ADD TO CART` + opening Checkout modal to remove items; `ExpensesView` uses a day-level `DatePicker` to filter by month; `LedgerView` / `EmptyReturnView` use non-searchable customer `ComboBox`es.
6. **Navigation Difficulties:** Unlinked/duplicate views (`BackupRestoreView` vs `SettingsView`, `GSTComplianceView` in sidebar AND in `FinancialReportsView` Tab 6, `EstimateBillsView` opening normal billing).

---

## 11. Redesign Constraints

### Must Preserve
- **Database & Schema Compatibility:** `%APPDATA%\SupermarketPOS\database\supermarket_pos.db`, WAL mode, all 40 tables, and `DatabaseInitializer` migrations.
- **Transactional Business Logic:** `SalesRepository` & `PurchaseRepository` atomic stock/ledger/loyalty transactions, `LoyaltyService` eligibility & proportional point rules, and `CatalogSyncService` non-destructive merge.
- **Hardware & Printing Pipelines:** `ReceiptPrinter`, `VectorReceiptRenderer` (203 DPI ESC/POS, 58mm/76mm widths, outlined logo, pixel-snapped UPI/WhatsApp QR), `PrintService` (A5 GST invoice + WhatsApp clipboard PDF), and `AppUpdateService` (Cloudflare R2/Workers + pre-update backup).
- **Accessibility & Bilingual Hooks:** `I18n` (`no-translate`, `product-cell-name`, `cart-name` skip classes), `TextSize` (`fixed-text-size` skip class, `ensureModalFits`), `SelectAllOnFocus`, and `ScreenShortcuts.whileShowing`.

### Implementation Maturity Matrix
- **Fully Implemented:** `SalesBillingView`, `SalesListView`, `ProductMasterView`, `StockOverviewView`, `PurchaseEntryView`, `CustomerMasterView` (+ `CustomerFinanceDialog`, `CustomerPointsDialog`), `SupplierMasterView` (+ `SupplierFinanceDialog`), `ExpensesView`, `ElectricityView`, `GSTComplianceView` (except PDF on `MASTER`/`CBIC`), `FinancialReportsView` (except P&L/BS export), `SettingsView` (except User CRUD), `DashboardView`, `AppUpdateService`, `CatalogSyncService`, `BackupService`.
- **Partially Implemented / Broken:** `EstimateBillsView` (no create-estimate mode, dead format dropdown), `MobilePosView` (GST-exclusive mismatch, dead area filter, hardcoded `admin`), `StockOverviewView` adjustment reason (not saved), `SettingsView` User Management (read-only), `MainLayout` RBAC (UI-ungated).
- **Schema-Only / Planned:** Sales Returns (`sales_returns`), Purchase Returns (`purchase_returns`), Unit Conversions (`unit_conversions`), Multi-Godown (`godowns`), Hold/Park Bills, Cash Drawer Kick (`ESC p`), Weighing Scale integration, Shift/Cash Reconciliation (Z-Report).

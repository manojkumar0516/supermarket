# Database & Security Notes (`DATABASE.md`)

- **Engine**: SQLite (WAL mode, `foreign_keys = ON`, `busy_timeout = 5000`).
- **Location**: `~/.supermarket_pos/database/supermarket_pos.db` (macOS) / `%APPDATA%\SupermarketPOS\database\supermarket_pos.db` (Windows). Safe across app updates.
- **Seeded Admin Account (`DatabaseInitializer`)**:
  - Username: `admin`, Role: `ADMIN`, Default password: `admin123` (BCrypt cost 12 hash).
  - First sign-in prompts password change via `ChangePasswordDialog.forceChange()`.
  - Reset path: `Launcher.resetAdminPassword()` (`Reset_Admin_Password.bat` or Login `Forgot password?`) resets `admin` back to `admin123`.
- **Core Tables**: `users`, `company_settings`, `categories`, `products`, `customers`, `suppliers`, `sales`, `sale_items`, `purchases`, `purchase_items`, `expenses`, `electricity_readings`, `electricity_monthly_bills`, `electricity_tariff_slabs`, `customer_ledger`, `supplier_ledger`, `receipts`, `payments`, `loyalty_transactions`, `audit_logs`, `van_loads`, `empty_returns`, `balance_sheet_config`.
- **Transactions**: All bill sales, inward purchases, edits, and deletions execute inside `DatabaseManager.executeTransaction*` with stock and ledger rollbacks.

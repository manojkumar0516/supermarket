# Annachi Supermarket POS — UI & Functional Regression Checklist (`UI_REGRESSION_CHECKLIST.md`)

> All verification tests MUST run against a **disposable SQLite database** (`-Duser.home=<scratch_dir>`) — never against production store data.

## 1. Shell, Navigation & Accessibility
- [x] Application starts cleanly with AtlantaFX `PrimerLight` + `css/themes/light.css` and `0` CSS parse warnings.
- [x] `LoginView`: `admin` / `admin123` login works; `PasswordEye` toggles visibility; `LanguageButton` renders `"தமிழ்"` cleanly (no mojibake).
- [x] `MainLayout`: `AppSidebar` (dark navy `#0F172A`, grouped sections, active `#2563EB`) and `AppTopBar` render cleanly at `1280×768` & `1366×768`; `TextSize` (`1.0x`, `1.2x`, `1.4x`) + `I18n` (`EN` / `TA`) toggle without exceptions.
- [x] All 13 sidebar modules and utility views migrated to Enterprise Blue (`ThemeManager`, `DataTable` `.table-card`, `AppDialog`, `FormSection`/`FormField`, `PageHeader`) and visually verified via automated screenshot harness (`01_login.png`..`17_sales_history.png`).

## 2. Billing Counter (`SalesBillingView`) — Pilot Critical
- [x] Barcode / code scan (`101`, `102b` box suffix) adds items to cart and updates total/GST/loyalty preview.
- [x] Responsive 2-column product catalog grid renders English + Tamil names without price truncation; explicit result count shown (`37 items in view`).
- [ ] Full manual pass on `F3` Weight/Price presets (`50g`–`5kg`), `F4` Retail/Wholesale cart switch, `F9` reprint, `Sales History` button navigation, and `editSale` reload.
- [x] **Payment Modal:** Both **Pay & Print** and **Pay Without Print** buttons present on one shared `executeFinalizeBill(..., printRequested)` path; safe `Enter` handling prevents accidental payment confirmation.
- [x] **Pay Without Print** verified end-to-end on disposable DB: saves invoice (`2 -> 3`), clears cart cleanly, shows non-blocking toast, skips printing.
- [ ] **Pay & Print** print-failure recovery & Physical Hardware (Manual on store PC): USB HID barcode scanner, 58mm & 76/80mm thermal printer, UPI QR scan on paper.

## 3. Products Catalog & Add/Edit Product Modal — Pilot Critical
- [x] `ProductMasterView` loads asynchronously on background thread with loading state, searchable `DataTable`, category + stock status filters, pagination (`Showing 1–25 of 39 products`), `StatusBadge` using `product.getMinStock()`, and visible scrollbars.
- [x] **Add Product Modal:** Unified `AppDialog` with `General Information`, `Pricing`, `Inventory`, `Tax & Additional Details` + `ImageUpload`; persists new product cleanly to SQLite (`Pilot Verification Biscuit 100g` verified).
- [x] `CategoryManagerDialog` opens cleanly in `AppDialog` with points badges and row actions (`06_category_manager_modal.png`).
- [ ] Full manual pass on Edit Product dirty-guard, Auto Tamil translation, Excel Import/Export/Template.

## 4. Build & Packaging
- [x] `mvn clean compile` passes with 0 errors.
- [x] `mvn package -Pwindows -DskipTests` produces `target/cooldrinks-erp-1.0.0.jar`.

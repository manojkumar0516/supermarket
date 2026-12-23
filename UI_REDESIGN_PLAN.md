# Annachi Supermarket POS — Phased UI/UX Redesign Plan (`UI_REDESIGN_PLAN.md`)

## Phase Structure & Pilot Gate

| Phase | Scope | Key Deliverables | Status |
| :--- | :--- | :--- | :--- |
| **Phase 1: Foundation** | Audit, Skill, Design System, AtlantaFX verification, Modular CSS, `ui/design/*`, `ui/components/*` | `POS_UI_UX_CONTEXT.md`, `DESIGN_SYSTEM.md`, `COMPONENT_INVENTORY.md`, `UI_REGRESSION_CHECKLIST.md`, `.agent/skills/annachi-pos-ui-ux/SKILL.md`, modular CSS + reusable components | **In Progress** |
| **Phase 2: App Shell & Login (Pilot)** | `MainLayout.java` (Dark Navy Sidebar + Top Bar + Notifications), `LoginView.java` | Unified Enterprise Blue shell, organized 6-section sidebar, update badge, toast notifications | **Next (Pilot)** |
| **Phase 3: Billing Counter & Payment (Pilot)** | `SalesBillingView.java` + Payment Modal + **Pay & Print** / **Pay Without Print** | Single-row header, 3-col adaptive product grid, spacious cart, shared transactional checkout, safe `Enter` handling | **Next (Pilot)** |
| **Phase 4: Enterprise Tables & Product Modal (Pilot)** | `ProductMasterView.java` + Unified Add/Edit Product Modal + `CategoryManagerDialog` | Shared `DataTable` + `TableToolbar` + `AppDialog` + `ImageUpload`, non-blocking search, `minStock` status fix | **Next (Pilot)** |
| **★ APPROVAL GATE** | **Present Pilot Build & Before/After JavaFX Screenshots** | User reviews Login, Shell, Billing Counter, Payment Modal, Products Table & Add/Edit Product Modal | **Required Gate** |
| **Phase 5: Inventory & Business** | `StockOverviewView`, `PurchaseEntryView`, `CustomerMasterView`, `SupplierMasterView`, `ExpensesView`, `ElectricityView` + Finance/Stock Modals | Apply shared `DataTable`, `TableToolbar`, `AppDialog`, async loading | Pending Approval |
| **Phase 6: Finance & System** | `DashboardView`, `GSTComplianceView`, `FinancialReportsView`, `SettingsView`, remaining modals | Consistent KPI cards, restrained tables, organized Settings navigation | Pending Approval |
| **Phase 7: Final QA & Packaging** | Full regression, `I18n` EN/TA × `TextSize` 1.0x/1.2x/1.4x, 1100×680–1920×1080, Windows shaded JAR | Final screenshots, regression report, packaging verification | Pending Approval |

---

## Prioritized Existing Defect & Security Report (Separate from Visual Redesign)

> Per redesign rules, **financial calculations, database schemas, and role permissions are NOT silently altered** during visual redesign. Defects marked **[Deferred — Needs Approval]** require explicit sign-off before changing business/security logic.

| ID | Severity | Module | Defect Observed in Code | Handling Policy |
| :--- | :--- | :--- | :--- | :--- |
| **DEF-01** | **High (Security)** | `MainLayout.java` & Views | Zero RBAC gating on sidebar modules or destructive actions (`CASHIER` can delete bills, edit Balance Sheet, reset DB). | **[Deferred — Needs Approval]** Documented; preserve existing behavior until RBAC rules are approved. |
| **DEF-02** | **High (Inventory)** | `SalesRepository.calculateStockPieceQty` | `current_stock` is integer; `*G` weight sales divide grams by `1000.0` and `Math.round()`, causing `<500g` sales (e.g., 250g) to deduct `0` stock. | **[Deferred — Needs Approval]** Preserve existing calculation. |
| **DEF-03** | **High (Tax)** | `MobilePosView.java` | Computes GST-exclusive (`rate + gst`), contradicting `SalesBillingView` GST-inclusive-in-MRP; hardcodes `createdBy="admin"`. | **[Deferred — Needs Approval]** View is unreachable in `MainLayout`; keep intact until retirement/fix approval. |
| **DEF-04** | **Medium (UX/Safety)** | `SalesBillingView` Payment Modal | `scene.setOnKeyPressed` triggers `btnComplete.fire()` on `Enter` even when focused on `txtPoints` or `Cancel`. | **Fix in Pilot (Safe Interaction)** — remove unsafe global `Enter` submit in Payment modal. |
| **DEF-05** | **Medium (Perf)** | `SalesListView`, `StockOverviewView`, `SupplierMasterView` | Re-queries SQLite on FX Application Thread on every search keystroke. | **Fix in Phase 4–5 (Safe Async/Cache)** — use background `Task` + cached `FilteredList`. |
| **DEF-06** | **Medium (UX)** | `SalesBillingView` | Button labeled `"Hold / History"` only opens `SalesListView` (no hold/park state exists). | **Fix in Pilot (Label)** — rename to `"Sales History"` (`F8` or toolbar). |
| **DEF-07** | **Medium (Data)** | `DashboardView.java` | `todayBills` uses `findRecentSales(100).size()`, counting up to 100 recent sales across dates instead of today only. | **[Deferred — Needs Approval]** Document beside Dashboard KPI; do not silently change metric query without approval. |
| **DEF-08** | **Medium (Data)** | `StockOverviewView` Adjustment | `comboReason` (`Damage`, `Expiry`, etc.) is shown in UI but not saved to `stock_adjustments`. | **[Deferred — Needs Approval]** Preserve existing `updateStock` call until persistence is approved. |
| **DEF-09** | **Low (Broken Tab)** | `EstimateBillsView.java` | `"NEW ESTIMATE BILL"` opens normal billing; `comboFormat` dropdown has no listener. | **[Deferred — Needs Approval]** Unlinked view; document for post-pilot cleanup. |
| **DEF-10** | **Low (Status)** | `ProductMasterView.java` | `colStatus` checks `st <= 10` instead of `product.getMinStock()`. | **Fix in Pilot (Display Alignment)** — align status badge with `product.getMinStock()` to match `StockOverviewView`. |

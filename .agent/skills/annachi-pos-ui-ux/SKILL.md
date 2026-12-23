---
name: annachi-pos-ui-ux
description: Enterprise Blue UI/UX design system, JavaFX 21 implementation standards, supermarket POS workflows, accessibility rules, and regression verification for Annachi Supermarket POS. Must be followed whenever creating or modifying any screen or dialog.
---

# Annachi Supermarket POS — UI/UX Design Skill

## 1. Visual Identity (Enterprise Blue)
- **Theme Foundation:** `AtlantaFX 2.1.0` (`PrimerLight`) + modular JavaFX CSS (`src/main/resources/css/themes/light.css` importing `tokens.css`, `base.css`, `typography.css`, `navigation.css`, `buttons.css`, `forms.css`, `tables.css`, `dialogs.css`, `components.css`, `billing.css`).
- **Color Palette (Strict):**
  - Primary Accent: `#2563EB` (Hover `#1D4ED8`, Pressed `#1E40AF`, Light `#EFF6FF`, Border `#BFDBFE`)
  - Sidebar (Dark Navy): Background `#0F172A`, Hover `#1E293B`, Text `#CBD5E1`, Active Text `#FFFFFF`, Active Bg `#2563EB`
  - Surfaces: App Bg `#F8FAFC`, Surface `#FFFFFF`, Secondary `#F1F5F9`
  - Text: Primary `#0F172A`, Secondary `#475569`, Muted `#64748B`
  - Borders: Default `#E2E8F0`, Input `#CBD5E1`
  - Semantic (Status only — never module decoration): Success `#16A34A` / `#F0FDF4`, Warning `#D97706` / `#FFFBEB`, Danger `#DC2626` / `#FEF2F2`, Info `#0284C7`
- **Forbidden:** Modena defaults, inline `.setStyle(...)` color overrides when a CSS class exists, glassmorphism, neon/pastel module themes, heavy shadows, emojis as navigation icons, hidden `0px` scrollbars.

## 2. Typography & Bilingual Tamil Rules
- **Font Stack:** Clean sans-serif for English (`Inter`/`System`) + bundled `Noto Sans Tamil` (`NotoSansTamil-Regular.ttf`, `NotoSansTamil-Bold.ttf`).
- **Explicit Tamil Font Safety:** Any label displaying Tamil text (including `LanguageButton`, product Tamil subtitles, and receipt previews) MUST preserve `TextSize` Tamil font family handling or apply `.tamil-text` / `Noto Sans Tamil` so Tamil glyphs never render as mojibake on macOS/Windows.
- **Hierarchy:** Page title `22–26px` semibold, Section `16–18px` semibold, Dialog title `18–22px` semibold, Body/Table `13–14px`, Table header/Field label `12–13px` medium, Supporting `11–12px`, KPI `26–32px`, Billing Payable `32–40px`.

## 3. Spacing, Sizing & Layout Rules (4px Grid)
- Spacing scale: `4, 8, 12, 16, 20, 24, 32, 40px`.
- Page padding: `20–24px`; Card padding: `16–20px`; Component gaps: `8–16px`.
- Heights: Buttons `36–40px`, Inputs `38–42px`, Table rows `40–48px`.
- Radii: Buttons/Inputs `6px`, Cards `8px`, Dialogs `10–12px`.
- Responsive desktop target: `1100×680`, `1280×768`, `1366×768`, `1600×900`, `1920×1080`. Avoid fixed widths that cause horizontal clipping; bind dialog sizes adaptively to `Screen.getPrimary().getVisualBounds()`.

## 4. Shared Components & CSS Architecture
- Use `ui/design/` (`DesignTokens`, `ThemeManager`, `Typography`) and `ui/components/` (`AppSidebar`, `AppTopBar`, `PageHeader`, `ActionToolbar`, `DataTable`, `TableToolbar`, `SearchInput`, `FilterBar`, `StatusBadge`, `MetricCard`, `FormField`, `FormSection`, `ImageUpload`, `AppDialog`, `DialogFooter`, `EmptyState`, `LoadingState`, `ErrorState`, `Notification`).
- **JavaFX CSS Only:** Only valid JavaFX CSS (`-fx-*` properties, looked-up colors). Never use browser CSS (`grid`, `flex`, `var()`).

## 5. Supermarket POS Workflow Rules
- **Billing Counter (`SalesBillingView`):**
  - Keep barcode scan (`KEY_TYPED` + `Enter` + `101b`/`101box`), English/Tamil/Tanglish search, Piece/Box/Weight (`F3`), Retail/Wholesale (`F4`), Price override, Line discount, Free item, Customer lookup + Credit + Loyalty points, and Shortcuts (`F1`/`F2`, `F3`, `F4`, `F5`, `F9`).
  - Rename misleading `"Hold / History"` to `"Sales History"`.
  - Checkout must provide **Pay & Print** (solid blue primary) and **Pay Without Print** (blue-outlined secondary) routed through **one shared transactional save method** (`completeSale(Sale, boolean printRequested)`), disabling buttons while saving and recovering gracefully if printing fails after DB commit.
  - Prevent `Enter` from accidentally confirming payment or destructive modals.
- **Data Tables & Performance:**
  - Never query SQLite on every keystroke on the FX thread; use background `Task`s + cached `ObservableList` / `FilteredList` / `SortedList` with stale-result guards.
  - Right-align currency/numeric columns; keep visible styled scrollbars.
- **Forms & Modals:**
  - Labels above inputs, inline validation next to fields, preserve input values on error, warn on unsaved discard, `SelectAllOnFocus` preserved, no nested dialogs where avoidable.

## 6. Preservation & Safety Invariants
- Never modify SQLite schema, DB paths, `SalesRepository`/`PurchaseRepository` math, `LoyaltyService`, `ReceiptPrinter`/`VectorReceiptRenderer`, `BackupService`, `CatalogSyncService`, `AppUpdateService`, `I18n` (`no-translate`, `product-cell-name`, `cart-name` skip classes), or `TextSize` (`fixed-text-size`) without explicit approval.
- Always test UI changes on a **disposable test database** (`-Duser.home=<scratch_dir>`) and verify English + Tamil at `1.0x`, `1.2x`, and `1.4x` text scales.

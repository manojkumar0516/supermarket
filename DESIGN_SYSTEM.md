# Annachi Supermarket POS — Enterprise Blue Design System (`DESIGN_SYSTEM.md`)

## 1. Foundation & Dependency Evaluation
- **Base Theme:** `AtlantaFX 2.1.0` (`atlantafx.base.theme.PrimerLight`) applied globally via `Application.setUserAgentStylesheet(...)` in `ThemeManager`, layered with our modular Enterprise Blue stylesheets.
  - *Why AtlantaFX:* Eliminates JavaFX Modena 3D gradients and broken default scrollbars/controls out of the box while remaining 100% pure JavaFX CSS.
- **ControlsFX Evaluation:** Evaluated and **not integrated** — custom `CustomerSuggest`, `ProductSearchField`, and `Notification` components already satisfy autocomplete/notifications without exposing internal JavaFX module opens (`--add-opens`) on Java 17–24.
- **Icons:** Existing `IconFactory` (`SVGPath` 24×24 vector paths) retained and standardized across all sidebar, toolbar, table, and dialog icons. Zero emojis in navigation.

## 2. Color Tokens (`tokens.css` & `DesignTokens.java`)

| Token Name | Hex | Role |
| :--- | :--- | :--- |
| `-color-primary` | `#2563EB` | Primary actions, active nav item, focus rings |
| `-color-primary-hover` | `#1D4ED8` | Primary hover |
| `-color-primary-pressed` | `#1E40AF` | Primary active/pressed |
| `-color-primary-light` | `#EFF6FF` | Selected table row, subtle info surface |
| `-color-primary-border` | `#BFDBFE` | Primary outlined button border, focus halo |
| `-color-sidebar-bg` | `#0F172A` | Dark navy sidebar surface |
| `-color-sidebar-hover` | `#1E293B` | Sidebar hover background |
| `-color-sidebar-text` | `#CBD5E1` | Sidebar default label & icon |
| `-color-sidebar-active-text` | `#FFFFFF` | Active sidebar label & icon |
| `-color-bg-app` | `#F8FAFC` | Workspace canvas background |
| `-color-surface` | `#FFFFFF` | Cards, tables, inputs, dialogs, top bar |
| `-color-surface-secondary` | `#F1F5F9` | Subtle headers, segmented tracks, secondary surfaces |
| `-color-text-primary` | `#0F172A` | Headings, primary data |
| `-color-text-secondary` | `#475569` | Body, secondary labels |
| `-color-text-muted` | `#64748B` | Captions, table headers, prompts |
| `-color-border` | `#E2E8F0` | Cards, dividers, table rules |
| `-color-border-input` | `#CBD5E1` | Input & dropdown borders |
| `-color-success` / `-bg` | `#16A34A` / `#F0FDF4` | In Stock, Paid, Savings |
| `-color-warning` / `-bg` | `#D97706` / `#FFFBEB` | Low Stock, Partial, Loyalty/Wholesale badge |
| `-color-danger` / `-bg` | `#DC2626` / `#FEF2F2` | Out of Stock, Expired, Credit Due, Destructive |
| `-color-info` | `#0284C7` | Informational banners |

## 3. Typography & Bilingual Tamil Scale
- **Fonts:** `"System"` (or bundled `Inter` where licensed) + bundled `Noto Sans Tamil` (`NotoSansTamil-Regular.ttf`, `NotoSansTamil-Bold.ttf`).
- **Tamil Rendering Fix:** Explicit `-fx-font-family: "Noto Sans Tamil", "Tamil Sangam MN", "Nirmala UI", "System";` applied to `.tamil-text`, `.product-cell-tamil`, `.cart-name-tamil`, and `LanguageButton` so Tamil glyphs never render as mojibake before `TextSize` pulse runs.
- **Scale (`typography.css` / `Typography.java`):**
  - `.text-page-title`: `22px`, semibold (`600`/`700`), `#0F172A`
  - `.text-dialog-title`: `18px`, semibold, `#0F172A`
  - `.text-section-title`: `16px`, semibold, `#0F172A`
  - `.text-body`: `13.5px`, normal, `#0F172A`
  - `.text-table-header` / `.text-field-label`: `12.5px`, medium (`600`), `#475569`
  - `.text-caption`: `11.5px`, normal, `#64748B`
  - `.text-kpi`: `26px`, bold, `#0F172A`
  - `.text-payable-hero`: `34px`, bold, `#2563EB`

## 4. Spacing, Radii & Control Dimensions
- **4px Grid:** `4, 8, 12, 16, 20, 24, 32, 40px`.
- **Page padding:** `20px`; **Card padding:** `16px`; **Section gap:** `20px`; **Control gap:** `8–12px`.
- **Control heights:** Buttons `36–40px`, Inputs/Combos `38–40px`, Table rows `44px`, Header row `40px`.
- **Radii:** Buttons/Inputs `6px`, Cards/Tables `8px`, Dialogs `10px`.
- **Scrollbars:** Styled visible thin scrollbars (`8px` thumb `#CBD5E1`, hover `#94A3B8`, transparent track) replacing the old hidden `0px` scrollbars.

## 5. Modular CSS File Map (`src/main/resources/css/`)
- `themes/light.css` — Master stylesheet loaded by `ThemeManager`, importing:
  1. `tokens.css` (looked-up color variables)
  2. `base.css` (root, scrollbars, separators, cards)
  3. `typography.css` (type hierarchy + Tamil font classes)
  4. `navigation.css` (dark navy sidebar + white top bar)
  5. `buttons.css` (primary, primary-outline, secondary, subtle, danger, icon, quick-pay)
  6. `forms.css` (text fields, combos, date pickers, validation error state)
  7. `tables.css` (enterprise data grid, numeric right-align, selection, sort arrows)
  8. `dialogs.css` (shared `AppDialog` header/body/footer + `AlertUtils` styles)
  9. `components.css` (`StatusBadge`, `MetricCard`, `EmptyState`, `LoadingState`, `Notification` toast)
  10. `billing.css` (billing counter grid, category pills, cart, checkout summary, payment modal)
- Legacy `styles.css` will remain only as a thin bridge or be cleanly replaced once all views migrate in Phases 2–6.

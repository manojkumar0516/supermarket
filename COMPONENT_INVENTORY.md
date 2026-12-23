# Annachi Supermarket POS — Component Inventory (`COMPONENT_INVENTORY.md`)

## 1. Design Foundation (`com.cooldrinks.erp.ui.design`)
| Component | Status | Purpose |
| :--- | :--- | :--- |
| `DesignTokens` | New | Programmatic constants matching `tokens.css` (Enterprise Blue `#2563EB`, Dark Navy `#0F172A`, spacing 4px scale, radii). |
| `ThemeManager` | New | Applies `AtlantaFX PrimerLight` user-agent stylesheet + loads `css/themes/light.css` onto any `Scene`. |
| `Typography` | New | Helper factories (`pageTitle`, `sectionTitle`, `fieldLabel`, `caption`, `currency`, `kpiValue`) compatible with `TextSize`. |

## 2. Shared Layout & Chrome (`com.cooldrinks.erp.ui.components`)
| Component | Status | Purpose |
| :--- | :--- | :--- |
| `AppSidebar` | New | Dark navy (`#0F172A`) collapsible sidebar (`232px` / `68px`), 6 module groups (`OVERVIEW`, `SALES`, `INVENTORY`, `BUSINESS`, `FINANCE`, `SYSTEM`), vector icons (`IconFactory`), user role card, Sign Out. |
| `AppTopBar` | New | Compact white (`#FFFFFF`) header bar: sidebar toggle, page title + module context breadcrumb, `TextSizeButton`, `LanguageButton`, update indicator pill, user menu. |
| `PageHeader` | New | Standardized view heading + subtitle + right-aligned primary & secondary action slot. |
| `ActionToolbar` | New | Unified button bar with consistent left/right slot alignment. |
| `Notification` | New | Non-blocking toast overlay (`SUCCESS`, `ERROR`, `WARNING`, `INFO`) anchored bottom-right for routine feedback without modal interruption. |

## 3. Data Tables & Filtering (`com.cooldrinks.erp.ui.components`)
| Component | Status | Purpose |
| :--- | :--- | :--- |
| `DataTable<T>` | New | Enterprise `TableView` wrapper with `.enterprise-table`, pagination footer (page size `25`/`50`/`100`, prev/next, `"Showing X–Y of Z"`), `LoadingState`, `EmptyState`, column visibility menu, numeric right-aligned cell helpers. |
| `TableToolbar` | New | Left: `SearchInput` + `FilterBar` + active filter pill/clear; Right: column visibility, Refresh, Import, Export, Primary Add CTA. |
| `SearchInput` | New | Debounced (`180ms`) search `TextField` with embedded vector search icon and clear (`×`) button. |
| `FilterBar` | New | Horizontal filter strip for category/status combos, date pickers, and clear-filters button. |
| `StatusBadge` | New | Pill badge (`SUCCESS`, `WARNING`, `DANGER`, `INFO`, `NEUTRAL`) with icon/text + color (never color alone). |
| `MetricCard` | New | Clean white KPI card (`title`, `value`, `subtitle`, optional blue/semantic accent bar & click handler). |
| `EmptyState` / `LoadingState` / `ErrorState` | New | Unified `TableView` / container placeholders with vector icon, title, message, and optional retry/action button. |

## 4. Forms & Modals (`com.cooldrinks.erp.ui.components`)
| Component | Status | Purpose |
| :--- | :--- | :--- |
| `AppDialog` | New | Reusable `APPLICATION_MODAL` `Stage` builder with consistent Header (title, subtitle, close `×`), scrollable Body, fixed `DialogFooter`, `ThemeManager`, `TextSize` modal fit, `Esc` close, and unsaved-changes guard. |
| `DialogFooter` | New | Right-aligned action footer (`Cancel`/`Close`, secondary/destructive, primary Blue CTA with saving/busy disable guard). |
| `FormSection` | New | Titled section container with subtle header and 1- or 2-column responsive `GridPane`. |
| `FormField` | New | Label-above-control wrapper with `*` required indicator, supporting hint text, inline error label, and error border toggle. |
| `ImageUpload` | New | Product/Shop image preview (`140×140`), placeholder, Browse/Replace `FileChooser`, Remove action, preserving `AppConfig.getImagesDirectory()` storage. |

## 5. Retained & Refactored Existing Components
| Component | Action | Notes |
| :--- | :--- | :--- |
| `IconFactory` | Retain & extend | Add `search`, `close`, `chevron_left`, `chevron_right`, `columns`, `filter`, `shield`, `tag` SVG paths. |
| `LanguageButton` | Fix & retain | Fix explicit Tamil font class so `"தமிழ்"` never renders as mojibake on `LoginView` before pulse. |
| `TextSizeButton` | Retain | Restyle via `buttons.css` (`height 34px`, clean pill). |
| `PasswordEye` | Retain | Restyle via `forms.css` (unified border with password field). |
| `ProductCell` | Retain | Used in `ProductSearchField`; update badge styles to `DesignTokens`. |
| `ProductSearchField` | Retain | Preserves `ProductRepository.rank` autocomplete popup. |
| `CustomerSuggest` | Retain | Preserves 12-row customer mobile/name lookup popup. |
| `ScreenShortcuts` | Retain | Preserves scene-scoped `F1`–`F9` shortcut dispatch. |
| `AlertUtils` | Refactor | Route confirmations/alerts through Enterprise Blue styled `AppDialog` / `Alert` with safe `Enter` behavior. |

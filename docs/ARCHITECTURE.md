# Architecture — Annachi Supermarket POS

## Tech Stack
- **Runtime**: Java 17+, JavaFX 21.0.2 (`controls`, `fxml`, `graphics`, `swing`, `web`), AtlantaFX `2.0.1` (`PrimerLight`).
- **Data / Export**: SQLite JDBC `3.45.1.0`, Apache POI `5.2.5`, OpenPDF `1.3.39`, Google ZXing `3.5.3`, jBCrypt `0.4`.
- **Packaging**: Maven Shade (`cooldrinks-erp-1.0.0.jar`) with `-Pwindows` cross-platform profile.

## Application Shell & Design System
- **Entry**: `Launcher` -> `MainApp` -> `LoginView` -> `MainLayout`.
- **Navigation Shell**: Collapsible modern light `AppSidebar` (`#FFFFFF` surface, `#EFF6FF`/`#2563EB` active pill), compact white `AppTopBar` (search/context, `LanguageButton`, `TextSizeButton`, update indicator, sign out), `Notification` toast overlay.
- **Modular CSS (`src/main/resources/css/`)**: `tokens.css`, `base.css`, `typography.css`, `navigation.css`, `buttons.css`, `forms.css`, `tables.css`, `dialogs.css`, `components.css`, `billing.css`, `themes/light.css`.
- **Reusable UI Primitives (`ui/components/`)**: `DataTable<T>` (borderless `.table-card`, `54px` rows, `twoLineColumn`, `badgeColumn`, `actionsMenuColumn`, numbered pagination), `AppDialog`, `DialogFooter`, `FormSection`, `FormField`, `PageHeader`, `ActionToolbar`, `SearchInput`, `FilterBar`, `MetricCard`, `StatusBadge`, `ImageUpload`, `Notification`.

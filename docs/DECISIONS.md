# Architectural Decisions (`DECISIONS.md`)

- **Enterprise Blue + AtlantaFX PrimerLight (`ThemeManager`)**: Native JavaFX styling over CSS tokens and looked-up colors; avoids web runtimes (`Electron`/`WebView`) and preserves programmatic JavaFX layouts.
- **Shared Table System (`DataTable<T>`)**: Standardized `.table-card` borderless design, `54px` row height, `twoLineColumn` thumbnails/icons, soft pill `StatusBadge`s, `•••` contextual menus, and `25`-row numbered pagination (`< 1 2 3 >`).
- **Shared Modal Framework (`AppDialog` + `DialogFooter`)**: Unified `SMALL`/`MEDIUM`/`LARGE`/`EXPANDED` modal sizing, `Esc` close, dirty guards, and safe non-accidental `Enter` behavior.
- **Separate SQLite DB & `.apos`/`.tsv` Portability**: Store database lives in user app-data rather than inside the application folder so Cloudflare auto-updates never touch live sales/stock data.
- **Cloudflare Workers Update Portal (`guttbrains.workers.dev`)**: Public download portal + JSON manifest branded with GuttBrains (`https://guttbrains.com`) replacing the private GitHub release 404.

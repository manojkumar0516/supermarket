# Services & Update Endpoints (`API.md`)

## Cloudflare Workers Auto-Update Portal (`update-site/`)
- **Base URL**: `https://annachi-pos-updates.guttbrains.workers.dev`
- `GET /` — Public download page with GuttBrains branding (`https://guttbrains.com`), version info, and installer download link.
- `GET /version.json` — Release manifest read by `AppUpdateService` (`version`, `downloadUrl`, `sha256`, `notes`).
- R2-backed binary download served from `update-site` worker.

## Core Internal Services (`com.cooldrinks.erp.service`)
- `AuthenticationService`: BCrypt login, session tracking, RBAC (`ADMIN` / user), audit logging.
- `AppUpdateService`: Checks `version.json`, backs up DB, verifies SHA-256, stages & restarts updated JAR.
- `BackupService`: Full `.zip` backups, raw `.db` backup/restore, AES-256-GCM `.apos` portable bundles.
- `CatalogSyncService`: Merges `.tsv` product packs without deleting existing store data or overwriting duplicates.
- `ReceiptPrinter` & `VectorReceiptRenderer`: 58mm/76mm thermal ESC/POS (`GS v 0`) + JavaFX receipt preview/PDF.
- `LoyaltyService` & `PrintService`: Category-weighted loyalty points and A4/GST/Purchase PDF exports.

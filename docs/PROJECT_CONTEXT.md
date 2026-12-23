# Project Context — Annachi Supermarket POS

- **Product**: Annachi Supermarket POS (`cooldrinks-erp`), offline-first Java 17 + JavaFX 21.0.2 desktop POS & retail ERP for Windows and macOS.
- **Branch**: `redesign/enterprise-blue-pos` (Enterprise Blue UI/UX redesign over AtlantaFX `PrimerLight` + modular CSS).
- **Database**: Embedded SQLite (`wal` mode) stored outside the JAR at `~/.supermarket_pos/database/supermarket_pos.db` (macOS) or `%APPDATA%\SupermarketPOS\database\supermarket_pos.db` (Windows).
- **Update Portal**: Cloudflare Workers + R2 at `https://annachi-pos-updates.guttbrains.workers.dev` (GuttBrains branding linking `https://guttbrains.com`).
- **Key Docs**:
  - `ARCHITECTURE.md` — Layered desktop shell, design tokens, modular CSS, UI components.
  - `DATABASE.md` — SQLite schema overview, auth credentials, backup & catalog sync.
  - `API.md` — Update Worker endpoints, internal services & repository boundaries.
  - `DECISIONS.md`, `CHANGELOG.md`, `TODO.md` — Key architectural decisions and task tracking.

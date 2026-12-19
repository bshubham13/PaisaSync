# PaisaSync

**Every Transaction. One Clear Picture.**

PaisaSync is a personal finance management application designed to provide a unified view of accounts, transactions, budgets, and financial activity across a Spring Boot backend, a React web app, and a native Android Java app.

---

## Features

### Account Management
- Create, edit, and delete accounts (`bank`, `savings`, `wallet`, `cash`).
- Track opening balances alongside backend-derived current balances and transaction counts.
- Deletion guards prevent removing accounts with dependent transactions.

### Transaction Management
- Full ledger support for all four financial classifications:
  - **`EXPENSE`**: Reduces account balance and counts toward expenses and category budgets.
  - **`INCOME`**: Increases account balance and counts toward income.
  - **`TRANSFER`**: Moves money between distinct `fromAccountId` and `toAccountId` accounts as a single logical record without counting as income or expense.
  - **`LOAN_RECEIVED`**: Increases account balance (`categoryId = null`, `legacyType = credit`) and is excluded from income calculations.
- Paginated transaction listing with search (`q`), classification filtering, and archived-category preservation for historical records.

### Budgets
- Monthly (`YYYY-MM`) category-based `EXPENSE` budgets.
- Backend-derived spent, remaining, percentage used, and status (`on_track`, `warning` at 80%, `exceeded` above 100%).
- `INCOME`, `TRANSFER`, and `LOAN_RECEIVED` transactions are excluded from budget spending.

### Analytics & Overview
- Overview dashboard with period selector, balance visibility toggle, income/expense/net-savings KPIs, category breakdown, and cash-flow trends.
- Analytics screen with timeframe presets (`3m`, `6m`, `12m`, `all`) and month selection backed exclusively by server-derived analytics endpoints.

### Data Export (Android)
- Export via Android Storage Access Framework (`ACTION_CREATE_DOCUMENT`) and Sharesheet:
  - **CSV**: Spreadsheet-friendly export with human-readable INR formatting and exact integer paise columns.
  - **JSON**: Structured `schemaVersion: 1` PaisaSync backup preserving integer paise values and entity IDs.
  - **ZIP**: Complete archive containing `transactions.csv`, `accounts.csv`, `categories.csv`, and `budgets.csv`.

### JSON Backup & Restore
- Upload a `schemaVersion: 1` JSON backup to `POST /api/v1/import/json/preview` for dry-run validation (zero database writes).
- Review create, identical-skip, conflict, and invalid counts with explicit confirmation before `POST /api/v1/import/json/commit`.
- Preserves UUIDs, relationships, and all four classifications with idempotent token replay and `SERIALIZABLE` atomic commit.

### Bank CSV Import
- Select `.csv` bank statements on Android via SAF (`ACTION_OPEN_DOCUMENT`) using the `GENERIC` profile and configurable column mapping (`SPLIT_DEBIT_CREDIT`, `SIGNED_AMOUNT`, `AMOUNT_AND_DR_CR`; comma, semicolon, or tab).
- Server-side RFC-4180 parsing, UTF-8 BOM handling, summary/header row filtering, narration cleanup (`NarrationCleaner`), and built-in category suggestions (`CategorySuggestionEngine`).
- Preview classifies rows as `READY`, `POSSIBLE_DUPLICATE`, `ALREADY_IMPORTED`, or `INVALID` with explicit row-level actions (`IMPORT`, `SKIP`, `IMPORT_ANYWAY`) and `EXPENSE` / `INCOME` / `TRANSFER` / `LOAN_RECEIVED` overrides.
- Atomic all-or-nothing commit (`POST /api/v1/import/csv/commit`) with retry replay protection.
- **Note**: Bank CSV Import is distinct from JSON Backup Restore. PaisaSync's exported CSVs are spreadsheet exports and cannot be restored as a complete backup; use JSON export for full backups.

---

## Technology Stack

| Layer | Stack |
|---|---|
| **Backend** | Java 21, Spring Boot 3.4.5, Spring Data JPA / Hibernate, MySQL 8, Flyway, Maven, REST APIs (RFC 7807 `ProblemDetail`) |
| **Web** | React 19 (`19.1.0`), TypeScript (`~5.8.3`), Vite (`^6.3.5`), Tailwind CSS (`^4.3.5`), Recharts (`^3.11.3`), Lucide React, Playwright (`@playwright/test`) |
| **Android** | Native Android (100% Java, `minSdk 26`, `compileSdk`/`targetSdk 36`), MVVM (`ViewModel` + `LiveData`), Retrofit `2.9.0`, OkHttp `4.11.0`, Gson, AndroidX Navigation `2.6.0`, Storage Access Framework |

---

## Architecture

PaisaSync is structured as a **modular monolith** backend with dedicated domain modules (`account`, `category`, `transaction`, `budget`, `analytics`, `restore`, `csv`) serving two clients (Web and Android) backed by MySQL 8.

### Financial Data Integrity
- **Money Representation**: All monetary amounts are stored and calculated as integer paise (`long` / `BIGINT`, where `₹1 = 100 paise`). Floating-point arithmetic (`float`/`double`) is avoided for money.
- **Derived Financial Values**: Account balances, transaction counts, budget progress, and analytics aggregates are computed authoritatively by the backend from the ledger.
- **Import Reliability**: Both JSON Restore and Bank CSV Import enforce preview-before-commit with stateless HMAC-SHA256 tokens (15-minute TTL), workspace fingerprint stale-preview detection (`HTTP 409`), idempotent retry replay, and `SERIALIZABLE` user-locked atomic commits.

---

## Repository Structure

```text
PaisaSync/
├── backend/    # Spring Boot 3.4.5 modular monolith, Flyway migrations (V1–V3), unit & MySQL tests
├── web/        # React 19 + TypeScript + Vite + Tailwind CSS web application & Playwright setup
├── android/    # Native Java Android app (MVVM, Retrofit, Quiet Money dark theme)
├── docs/       # Project documentation
└── README.md   # Project overview and developer setup guide
```

---

## Prerequisites

- **JDK 21** (required for Backend and Android Gradle/AGP)
- **MySQL 8**
- **Node.js and npm** (for Web)
- **Android Studio & Android SDK** with Platform 36 (for Android)
- **Git**

---

## Environment Configuration

Configure local environment variables rather than hardcoding credentials in tracked files:

| Variable | Component | Purpose | Required | Default |
|---|---|---|---|---|
| `DB_URL` | Backend | JDBC connection URL for MySQL | Optional | `jdbc:mysql://localhost:3306/paisasync?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC` |
| `DB_USERNAME` | Backend | MySQL username | Required for MySQL | Empty string |
| `DB_PASSWORD` | Backend | MySQL password | Required for MySQL | Empty string |
| `SERVER_PORT` | Backend | HTTP server port | Optional | `8080` |
| `IMPORT_PREVIEW_TOKEN_SECRET` | Backend | HMAC-SHA256 secret (≥ 32 UTF-8 bytes) for import preview tokens | **Required** | None (fail-fast on startup if missing or < 32 bytes) |
| `VITE_API_MODE` | Web | Enables live backend API mode when set to `true` | Optional | Mock/local mode if unset |

---

## Local Setup and Run Instructions

### 1. Backend
Ensure MySQL 8 is running and set `DB_USERNAME`, `DB_PASSWORD`, and `IMPORT_PREVIEW_TOKEN_SECRET` (at least 32 UTF-8 bytes) in your environment. Flyway migrations (`V1`–`V3`) run automatically on startup.

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

The backend listens on `http://localhost:8080` by default (configurable via `SERVER_PORT`).

### 2. Web
```bash
cd web
npm install
npm run dev
```

Other available scripts in `web/package.json`:
- `npm run build` — Type-check (`tsc -b`) and build production bundle (`vite build`)
- `npm run lint` — Run ESLint (`eslint .`)
- `npm run preview` — Preview production build locally

### 3. Android
1. Open `android/` in Android Studio and complete Gradle sync (with JDK 17/21 configured).
2. Configure the API base URL if needed via `-PapiBaseUrl=...` (defaults to `http://10.0.2.2:8080/` for the Android emulator; use `http://127.0.0.1:8080/` with `adb reverse tcp:8080 tcp:8080` for a physical device).
3. Build the debug APK:
```powershell
cd android
.\gradlew.bat assembleDebug -PapiBaseUrl=http://127.0.0.1:8080/
```

---

## Testing

> **Database Safety**: Never run automated tests against the `paisasync` production database. Backend MySQL integration tests use `paisasync_junit` and are guarded by `TestDatabaseGuard`.

### Backend
Run unit tests and `paisasync_junit` MySQL integration tests (requires `DB_USERNAME`, `DB_PASSWORD`, and `IMPORT_PREVIEW_TOKEN_SECRET` in environment):
```powershell
cd backend
.\mvnw.cmd test "-Dspring.profiles.active=mysql-local"
```
*(Docker-dependent `*TestcontainersTest` suites are automatically skipped if Docker is unavailable.)*

### Android
```powershell
cd android
.\gradlew.bat testDebugUnitTest assembleDebug -PapiBaseUrl=http://127.0.0.1:8080/
```

### Web
```bash
cd web
npm run lint
npm run build
```
*(Playwright E2E scripts `npm run test:e2e` and `npm run test:e2e:ui` are configured in `web/package.json`; no standalone Vitest/Jest unit test suite is configured.)*

---

## Screenshots and UI Preview

*Screenshots are not currently committed to the repository. Add UI previews under `docs/` when publishing.*

---

## Current Project Status and Limitations

- **Single-User Architecture**: PaisaSync currently operates as a single-user application (`DEV_USER_ID`) and does not yet implement user authentication or multi-user authorization.
- **Development Status**: Intended for local/personal development rather than unauthenticated multi-tenant public deployment.
- **Multipart Upload Limit**: Spring Boot's default `1 MB` multipart limit governs HTTP file uploads unless separately configured in `application.yml`.
- **CSV Bank Profiles**: Only the `GENERIC` column-mapping profile is verified; bank-specific presets require real anonymized statement fixtures before being enabled.

---

## Future Roadmap

Potential future enhancements (not yet implemented):
- Multi-user authentication, registration, and session security (Phase 13+).
- Verified bank-specific CSV preset profiles backed by real anonymized statement fixtures.
- Automated Web unit/component test coverage alongside Playwright E2E suites.

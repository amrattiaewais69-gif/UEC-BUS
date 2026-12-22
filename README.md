# UTMS — University Transportation Management System

Production-oriented university bus management, subscription, boarding & live tracking
system. Modular monolith backend (Java 21 / Spring Boot 3) + React SPA/PWA frontend,
MySQL 8, OpenStreetMap/Leaflet, QR-based boarding with strict anti-fraud.

> Status: **Phase 1** (foundation, auth, RBAC, directory, fleet, routes, subscriptions,
> payments, dashboards). See [`ROADMAP.md`](ROADMAP.md).

## Architecture (short)

```
React SPA (Vite/TS/Tailwind, i18n EN+AR/RTL, PWA)
        │  Bearer access token (memory) + HttpOnly refresh cookie
Spring Boot API ── RBAC(@PreAuthorize) ── rate limits ── audit ── envelope errors
        │
MySQL 8 (Hibernate-managed schema, ddl-auto=update)   ·  Email/GPS/Maps behind provider interfaces
```

Full details: [`ARCHITECTURE.md`](ARCHITECTURE.md) · [`DATABASE.md`](DATABASE.md) ·
[`API.md`](API.md) · [`SECURITY.md`](SECURITY.md) · [`ASSUMPTIONS.md`](ASSUMPTIONS.md) ·
[`DEPLOYMENT.md`](DEPLOYMENT.md)

## Tech stack

| Layer | Tech |
|---|---|
| Frontend | React 18, TypeScript, Vite, Tailwind CSS 3, react-router, i18next, Leaflet, vite-plugin-pwa |
| Backend | Java 21, Spring Boot 3.3, Spring Security (JWT + BCrypt via delegating encoder), Spring Data JPA, Bean Validation, springdoc-openapi |
| Database | MySQL 8 (Hibernate-managed schema); embedded PostgreSQL only for legacy tests (zonky, test-scoped) |
| Tests | JUnit 5, Mockito, MockMvc, concurrency tests |
| CI | GitHub Actions |

## Prerequisites

- JDK 21+, Maven 3.9+
- Node.js 20+ / npm 10+
- MySQL 8 (optional locally — see "Database setup"; Docker image provided)

## Repository layout

```
utms/
├── backend/        Spring Boot API + Flyway migrations + tests
├── frontend/       React SPA/PWA
├── database/       SQL helpers, export/backup scripts
├── docs/           diagrams & extra docs
├── docker/         Dockerfiles & compose helpers
├── .github/        CI workflows
├── docker-compose.yml   local full stack (mysql + backend + frontend)
├── ARCHITECTURE.md DATABASE.md API.md SECURITY.md DEPLOYMENT.md ASSUMPTIONS.md ROADMAP.md
└── .env.example
```

## Local setup

```powershell
# 1) environment
copy .env.example .env        # adjust if needed

# 2) database (skip if you have a local MySQL 8)
docker compose up -d db
#  without Docker: create a database "utms" on any MySQL 8 and set DATABASE_URL in .env

# 3) backend  (http://localhost:8080)
cd backend
mvn spring-boot:run "-Dspring-boot.run.profiles=dev"
#  dev profile seeds accounts + sample data on first run

# 4) frontend  (http://localhost:5173, proxies /api -> :8080)
cd frontend
npm install
npm run dev
```

Swagger (dev): http://localhost:8080/swagger-ui.html

### Local MySQL setup (current dev machine)

This PC runs the same stack as the other UEC systems: **Java 21 + Spring Boot 3 + MySQL 8**.
Use the ready-made launchers instead of the generic commands above:

```powershell
# creates/uses database `utms` (user `utms` / `utms-dev-password`) and starts both apps hidden
.\start-utms-dev.bat
# stop later
.\stop-utms-dev.bat
```

- Backend: http://localhost:8090 (`dev` profile; MySQL is the default) — Swagger: http://localhost:8090/swagger-ui.html
- Frontend: http://localhost:5173 (proxies `/api` → `:8090`)
- Dev login: `admin@utms.local` / `Dev!Pass123`
- Credentials live in gitignored `backend/db-local.bat`; edit there if your MySQL password differs.

## User guides (AR / EN, with screenshots)

- In the running app: **http://localhost:5173/help/index.html** (language chooser, like the hospital system)
- Files: `docs/help-index.html`, `docs/bus-guide-ar.html`, `docs/bus-guide-en.html` (copies served from `frontend/public/help/`)
- Common section + an independent sequential track per role (data entry, student, employee, accounting, driver/supervisor, administration) · 32 real screenshots per language (`docs/img/` EN, `docs/img-ar/` AR) · setup order, daily operations, troubleshooting & go-live checklist — formal production wording (no local/dev references), in the official UEC identity (navy/purple + gold, A4 print/PDF).

## Database setup

- Schema: Hibernate creates/updates the MySQL schema from the entities (`ddl-auto=update`). The old PostgreSQL Flyway scripts now live only under `backend/src/test/resources/db/migration/` for the legacy embedded-PostgreSQL test suites.
- Production: same MySQL/Hibernate schema management; back up before upgrades (see `docs/ONPREM.md`).
- Local without Docker: any MySQL 8; connection via `DATABASE_URL`
  (`jdbc:mysql://localhost:3306/utms`), `DATABASE_USERNAME`, `DATABASE_PASSWORD`.
- Legacy integration tests run on an embedded PostgreSQL (zonky, test-scoped only, not shipped) with Flyway —
  no Docker or local database needed for `mvn verify`.

## Environment variables

All secrets are environment variables — see [`.env.example`](.env.example).
Never commit `.env`. Key ones: `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`,
`JWT_SECRET` (≥32 chars), `JWT_ACCESS_EXPIRATION_MS`, `JWT_REFRESH_EXPIRATION_DAYS`,
`MAIL_HOST/PORT/USERNAME/PASSWORD`, `UNIVERSITY_EMAIL_DOMAIN`, `CORS_ALLOWED_ORIGINS`.

## Running tests

```powershell
cd backend;  mvn verify          # unit + integration + security + concurrency tests
cd frontend; npm run build       # typecheck + production build
```

## Default development accounts (dev profile seed)

| Role | Email | Password |
|---|---|---|
| SUPER_ADMIN | admin@utms.local | `Dev!Pass123` |
| TRANSPORT_MANAGER | transport@utms.local | `Dev!Pass123` |
| ACCOUNTING | accounting@utms.local | `Dev!Pass123` |
| DRIVER | driver@utms.local | `Dev!Pass123` |
| BUS_SUPERVISOR | supervisor@utms.local | `Dev!Pass123` |
| STUDENT | student1@utms.local | `Dev!Pass123` |
| EMPLOYEE | employee1@utms.local | `Dev!Pass123` |
| ICT_ADMIN | ict@utms.local | `Dev!Pass123` |

New students can also self-register from the login page (`Create account`, public
`POST /api/auth/register`): university email + password (10+ chars, upper/lower/digit)
+ name + student number + faculty. The account (STUDENT only) and directory profile
are created atomically and the student is signed in, ready to apply. Limited to
10 registrations/hour per IP; allowed email domains are configured via
`UNIVERSITY_EMAIL_DOMAIN` (`uec.edu.eg` + `utms.local` by default, strict).

> Dev seed data only. Production seeding is explicit and restricted.

## Deployment

See [`docs/ONPREM.md`](docs/ONPREM.md): university Windows Server, Docker + MySQL + Caddy,
frontend (Vercel/Cloudflare Pages), custom domain `transport.uec.edu.eg` +
`api.transport.uec.edu.eg`, HTTPS, CORS, email, migrations, backups, CI/CD.

## Security notes

- Server-side enforcement of **all** business rules; the UI hides nothing that the API does not refuse.
- JWT access tokens are short-lived and kept in memory; refresh tokens are HttpOnly cookies with rotation + theft detection.
- QR codes are opaque random tokens stored only as hashes; duplicate scans are impossible at the DB level (row lock + unique constraint).
- Rate limits on login/reset/scan/GPS endpoints; account lockout with progressive delay.
- Audit log is append-only and covers login, payment, subscription, QR, trip, and admin actions.
- PII never appears in URLs, logs, QR payloads, or error messages.

Full threat model & test matrix: [`SECURITY.md`](SECURITY.md).

# UTMS — System Architecture

University Transportation Management System — Production Architecture Document

---

## 1. System Overview

UTMS is a **modular monolith**: a single deployable backend (Spring Boot) composed of
tightly-scoped modules that communicate through service interfaces, plus a SPA frontend
(React + Vite). This gives enterprise-grade structure without the operational cost of
micro-services, and every module can later be extracted into a standalone service if
needed.

```
                       ┌─────────────────────────────────────────────┐
                       │                FRONTEND (SPA + PWA)         │
                       │  React 18 · TypeScript · Vite · Tailwind    │
                       │  i18n (EN/AR + RTL) · Leaflet/OSM maps      │
                       └──────────────────────┬──────────────────────┘
                                              │ HTTPS  (JWT Bearer + HttpOnly refresh cookie)
                       ┌──────────────────────▼──────────────────────┐
                       │              API GATEWAY LAYER              │
                       │  Spring Security filter chain               │
                       │  JWT auth · RBAC · rate limiting · CORS     │
                       │  request-id/trace-id · audit context        │
                       └──────────────────────┬──────────────────────┘
                                              │
        ┌──────────────┬──────────────┬───────┴────────┬──────────────┬──────────────┐
        ▼              ▼              ▼                ▼              ▼              ▼
   ┌─────────┐   ┌──────────┐   ┌──────────┐    ┌───────────┐  ┌──────────┐   ┌──────────┐
   │  auth   │   │  fleet   │   │  route   │    │ subscribe │  │ boarding │   │  audit   │
   │  user   │   │   bus    │   │   stop   │    │  payment  │  │   trip   │   │ settings │
   │  rbac   │   │  driver  │   │   trip   │    │  waiting  │  │   qr     │   │ notify   │
   └─────────┘   └──────────┘   └──────────┘    └───────────┘  └──────────┘   └──────────┘
                                              │
                       ┌──────────────────────▼──────────────────────┐
                       │           MySQL 8 (Hibernate-managed schema)         │
                       │   Flyway migrations · pooling · TLS         │
                       └─────────────────────────────────────────────┘

   External abstraction interfaces (swap without touching core):
   EmailService (SMTP/SES/SendGrid) · GpsProvider · MapProvider
   NotificationChannel (email/SMS/WhatsApp/push) · FileStorage · AuthProvider (JWT→SSO)
```

---

## 2. Technology Stack

| Layer      | Technology                                                        |
|------------|-------------------------------------------------------------------|
| Frontend   | React 18, TypeScript, Vite, Tailwind CSS 3, react-router, i18next, Leaflet (OSM), vite-plugin-pwa |
| Backend    | Java 21, Spring Boot 3.3, Spring Security, Spring Data JPA, Bean Validation, jjwt, springdoc-openapi |
| Database   | MySQL 8 (prod/dev runtime), embedded PostgreSQL via zonky (legacy tests only, test-scoped) |
| Migrations | Flyway (`ddl-auto=validate` in production)                        |
| Email      | Spring Mail behind `EmailService` interface (dev: logging impl)   |
| Maps       | OpenStreetMap + Leaflet (no API key), `MapProvider` abstraction   |
| GPS        | Browser Geolocation API from driver device → `GpsProvider` abstraction |
| Testing    | JUnit 5, Mockito, MockMvc, embedded-PostgreSQL integration tests, concurrency tests |
| CI/CD      | GitHub Actions (build → test → security scan → deploy)            |
| Hosting    | University Windows Server: Docker (Caddy + frontend + backend) + MySQL 8 (see docs/ONPREM.md) |

---

## 3. Module Breakdown (backend packages, `edu.uec.utms.*`)

Each module owns its entities, repositories, services, DTOs and controllers.

| Module       | Responsibility | Key entities |
|--------------|----------------|--------------|
| `common`     | Envelope responses, error codes, global exception handling, pagination, request/trace id, audit context, time config | `AuditLog` |
| `security`   | JWT issue/validate/refresh, filters, rate limiting, brute-force lockout, password hashing | `RefreshToken` |
| `identity`   | Users, roles, permissions, RBAC lookup, password reset | `User`, `Role`, `Permission` |
| `directory`  | Faculties, departments, students, employees, drivers | `Faculty`, `Department`, `Student`, `Employee`, `Driver` |
| `fleet`      | Buses, capacity, bus status, driver assignment | `Bus` |
| `routing`    | Routes, pickup points (stops), custom pickup requests | `Route`, `RouteStop`, `PickupRequest` |
| `scheduling` | Trips, trip lifecycle, cancellations, reassignments | `Trip`, `TripPassenger` |
| `subscription` | Applications, subscription periods, subscriptions, allocation engine, waiting list | `SubscriptionApplication`, `SubscriptionPeriod`, `Subscription`, `WaitingListEntry` |
| `billing`    | Payments, manual verification workflow | `Payment` |
| `credential` | QR credential issue/revoke/rotate, hashed token store | `QrCredential` |
| `boarding`   | Scan validation, boarding records, daily usage, no-shows, employee boarding | `BoardingRecord`, `DailyUsage` |
| `tracking`   | Latest bus location, GPS history with retention, ETA | `BusLocation`, `TripGpsPoint` |
| `notify`     | `EmailService`, `NotificationChannel`, templates, outbox | `Notification` |
| `reporting`  | Read-model queries, KPI aggregates, CSV export | — |
| `settings`   | `SystemSetting` key/value with typed access + caching | `SystemSetting` |

**Rules**
- Controllers contain no business logic → they validate + delegate to services.
- JPA entities are never serialized to clients → DTO mappers everywhere.
- Cross-module calls go through the other module's service interface, never its repository.
- All state changes that matter go through `AuditService` (who/what/when/old/new).

---

## 4. Authentication Model

- **Local auth (Phase 1):** email + password, BCrypt via Spring Security `DelegatingPasswordEncoder` (`{bcrypt}` default, `{argon2}` accepted for migration).
  University-domain validation via `UNIVERSITY_EMAIL_DOMAIN` setting (staff/admin accounts
  may use other domains if explicitly allowed).
- **Access token:** short-lived JWT (default 15 min) in `Authorization: Bearer`.
  Claims: `sub`=userId, `roles`, `sid` (session id). Permissions are **not** trusted from
  the token — they are re-loaded from DB on every request so disabling a user or changing
  a role takes effect immediately.
- **Refresh token:** opaque 256-bit random value, stored **hashed** (SHA-256) server-side,
  delivered as `HttpOnly; Secure; SameSite` cookie, rotated on every refresh
  (reuse of an old token revokes the whole session family → detects theft).
- **Frontend storage:** access token in memory only; session restored on boot via
  `POST /api/auth/refresh`. No tokens in localStorage.
- **Future SSO:** `IdentityProvider` interface (`local`, `entra`, `google`, `saml`) —
  business services only ever ask "who is the current principal?", never "how did they log in?".
- **Brute force:** per-email + per-IP progressive delay and lockout, plus IP rate limits
  on `/api/auth/*`.

```
Login:  POST /auth/login → verify hash → lockout check → create session
        → {accessToken, expiresInSeconds, user{...}} + Set-Cookie(refresh)
Refresh: POST /auth/refresh (cookie) → hash lookup → rotate → new access token
Logout:  POST /auth/logout → revoke session family + clear cookie
```

---

## 5. RBAC Model

Roles → permissions (many-to-many), permissions are strings checked server-side with
`@PreAuthorize("hasAuthority('X')")`. The frontend hides UI, **the backend enforces**.

| Permission | SUPER_ADMIN | TRANSPORT_MANAGER | TRANSPORT_SUPERVISOR | ACCOUNTING | DRIVER | BUS_SUPERVISOR | STUDENT | EMPLOYEE | ICT_ADMIN |
|---|---|---|---|---|---|---|---|---|---|
| USER_MANAGE | ✔ | | | | | | | | ✔ |
| ROUTE_MANAGE / BUS_MANAGE / DRIVER_MANAGE | ✔ | ✔ | | | | | | | |
| DIRECTORY_MANAGE (faculties/departments) | ✔ | ✔ | | | | | | | |
| APPLICATION_REVIEW | ✔ | ✔ | ✔ | | | | | | |
| SUBSCRIPTION_MANAGE | ✔ | ✔ | ✔ | | | | | | |
| STUDENT_MANAGE / EMPLOYEE_MANAGE | ✔ | ✔ | ✔ | | | | | | |
| PAYMENT_VIEW / PAYMENT_CONFIRM | ✔ | ✔ | | ✔ | | | | | |
| TRIP_MANAGE (schedule/cancel/reassign) | ✔ | ✔ | | | | | | | |
| TRIP_MONITOR | ✔ | ✔ | ✔ | | | ✔ | | | |
| TRIP_OPERATE (start/scan/end) | ✔ | ✔ | ✔ | | ✔ | ✔ | | | |
| BOARDING_SCAN (QR + employee boarding) | ✔ | ✔ | ✔ | | ✔ | ✔ | | | |
| QR_MANAGE (issue/revoke/rotate) | ✔ | ✔ | | | | | | | |
| WAITING_LIST_MANAGE (allocate/replay) | ✔ | ✔ | | | | | | | |
| REPORT_VIEW | ✔ | ✔ | ✔ | | | ✔ | | | |
| STUDENT_BOARD (self data) | | | | | | | ✔ | | |
| EMPLOYEE_BOARD | | | | | | | | ✔ | |
| AUDIT_VIEW / SETTINGS_MANAGE | ✔ | | | | | | | | ✔ |
| DASHBOARD_* | ✔ | ✔ | ✔ | ✔ | own trips | own trips | own data | own data | ✔ |

Data scoping (least privilege, enforced in services):
- STUDENT sees only rows where `student.userId = currentUserId`.
- DRIVER/BUS_SUPERVISOR see only passengers of their **active** trips.
- ACCOUNTING sees payment fields only (no operational edits).
- PII never appears in URLs, logs, QR payloads, or error messages.

---

## 6. Data Flow — Core Journeys

### 6.1 Application → Payment → Allocation → QR (Phase 2 completes allocation+QR)

```
Student                Backend                        Accounting           Transport Mgr
   │  POST /transport/applications                       │                     │
   │──────────────────►│ create Application=PENDING      │                     │
   │   (email sent)    │                                │                     │
   │                   │◄────── GET applications ────────│─────────────────────│
   │                   │  approve → Subscription         │                     │
   │                   │  status=PENDING_PAYMENT +       │                     │
   │                   │  Payment(unverified)            │                     │
   │                   │◄──── POST /payments/{id}/confirm (amount, reference) ─│
   │                   │  Payment=PAID + audit           │                     │
   │                   │  ▶ AllocationEngine:            │                     │
   │                   │    lock route capacity row      │                     │
   │                   │    seats left? ─ yes → ACTIVE + seat                  │
   │                   │              └ no → WAITING_LIST (FIFO position)      │
   │                   │  ACTIVE → issue QR credential (random 256-bit,        │
   │                   │           store SHA-256 hash) → email QR              │
   │◄── portal + email ─│                                │                     │
```

### 6.2 Trip lifecycle

```
SCHEDULED ──start──► BOARDING ──depart──► IN_PROGRESS ──arrive──► ARRIVED ──close──► COMPLETED
     │                                  │                              │
     └────────────── cancel(reason) ────┴──────────────────────────────┘──► CANCELLED
```
- Morning trip closes with `ARRIVED_AT_UNIVERSITY`; return trip closes with `END_RETURN_TRIP`.
- A closed trip rejects any new boarding (service check + DB constraint via status check).
- Driver cannot have two non-terminal trips simultaneously (DB exclusion via unique
  partial index on `driver_id WHERE status IN ('BOARDING','IN_PROGRESS')`).

### 6.3 QR validation flow (transactional, anti-fraud)

```
POST /api/boarding/scan {token, tripId}
1. rate-limit by scanner identity
2. hash submitted token (SHA-256) → lookup qr_credentials WHERE token_hash=? AND revoked_at IS NULL
   └ not found → QR_INVALID (generic message; no enumeration hints)
3. load subscription → must be ACTIVE/PAID, date within period else QR_EXPIRED / NOT_SUBSCRIBED
4. trip must be active, bus of trip must serve subscription's route,
   scanner must be assigned to trip (driver/supervisor) → else QR_WRONG_TRIP
5. BEGIN TRANSACTION
   SELECT ... FOR UPDATE on the daily_usage row (student,date)   ← serialization point
   direction = trip.direction (server-derived, never client-supplied)
   if usage[direction] == USED → ROLLBACK → QR_ALREADY_USED (+ details of the earlier boarding)
   insert boarding_record; set usage[direction] = USED
   re-check passenger count ≤ capacity (SELECT FOR UPDATE on trip passenger counter)
   COMMIT
6. one-time notification / audit entry
```
Two simultaneous scans → exactly one COMMIT, the other gets `QR_ALREADY_USED`.
Unique DB constraint `UNIQUE(student_id, service_date, direction, trip_id)` guarantees it
even under race conditions that bypass application locking.

**What is NOT in the QR:** student id, name, any PII — only a random opaque token.

### 6.4 Capacity rule

`occupied = COUNT(active subscription seats assigned to bus) + COUNT(employee riders today) + COUNT(boarded passengers on active trip)`
Enforced server-side inside the allocation transaction with a pessimistic lock on the
route-assignment row. DB CHECK cannot express cross-table counts, so the lock + an
audit-verified recheck are the defense; the UI is never trusted.

### 6.5 Waiting list

Trigger: allocation finds no seat. Entry: `(student, route, pickupPoint, period, priority, position, status)`.
Default policy **FIFO** by requested time (configurable: priority-based, manual).
On release (seat freed, bus reassigned, capacity increased) → `AllocationEngine.replay(routeId)`
proposes candidates; manager can also drag-assign manually. Notifications: "Seat available".

---

## 7. Trip Lifecycle + GPS

- Driver opens `/driver/trip`, browser asks geolocation permission, posts
  `POST /api/gps/location {tripId, lat, lng, speed, heading}` every 10s (configurable) while
  trip is BOARDING/IN_PROGRESS.
- Latest position upserted into `bus_location` (one row per bus → O(1) reads).
  Optional raw history in `trip_gps_point` with configurable retention (default 30 days,
  purged by scheduled job).
- Students poll/subscribe `GET /api/buses/{id}/location` (or SSE in Phase 3) and see the
  bus on Leaflet/OSM with route polyline + stops.
- **ETA:** haversine distance along route polyline to remaining stops ÷ observed average
  speed for that route/time-bucket; falls back to historical average trip duration.
  Always labeled "Estimated arrival".

---

## 8. Deployment Architecture

```
transport.uec.edu.eg          →  Vercel/Cloudflare Pages (React build, HTTPS)
api.transport.uec.edu.eg      →  Render/Railway (Spring Boot jar, free tier)
                                ↳ CORS: only the frontend origin
MySQL 8 on the university server       →  least-privilege app account, local network only
                                ↳ Flyway runs on deploy; ddl-auto=validate
SMTP (university) or provider →  EmailService abstraction
```

- Stateless backend → horizontal scaling possible on any host.
- Environment variables only (`.env.example` documented; `.env` never committed).
- GitHub Actions: install → build → test → (SAST: spotbugs/dependency-check) → deploy;
  deploy job skipped when tests fail.
- Backups: Neon keeps short PITR; `database/export.sh` produces a pg_dump of critical
  tables daily (cron) to object storage — because free-tier guarantees are not enough.

---

## 9. Time, Concurrency, Consistency

- All timestamps `timestamptz`, JVM + DB timezone `Africa/Cairo`; client never sets time
  (server clock authoritative). `Instant` in code, serialized ISO-8601.
- Transactions wrap every multi-step state change. Locking strategy:
  - **Pessimistic** (`SELECT FOR UPDATE`) for capacity allocation and daily QR usage —
    correctness beats throughput at this scale.
  - **Optimistic** (`@Version`) for editable master data (routes, buses, settings).
- Uniqueness enforced at DB level: one ACTIVE subscription per student+period, one active
  trip per driver, one boarding per student/date/direction/trip, unique route codes, unique
  student/employee/bus numbers.

---

## 10. Error Handling & Observability

- One `@RestControllerAdvice` → stable envelope:
  `{success:false, code, message, timestamp, traceId}` (+ field `errors` for 422).
- Stable machine-readable codes (`QR_ALREADY_USED`, `CAPACITY_FULL`, `UNAUTHORIZED`, …)
  so the frontend can localize messages.
- Structured JSON-ish logs with `traceId` (from `X-Request-Id` or generated), userId,
  endpoint, status, duration. Never passwords, tokens, QR secrets or PII payloads.
- `GET /actuator/health` (DB check), `/actuator/info`; springdoc OpenAPI at `/v3/api-docs`.
- Metrics hooks designed for Prometheus/Grafana later — not required for free tier now.

---

## 11. Frontend Architecture

- Feature folders under `src/` (api / components / pages / contexts / i18n / types).
- `AuthContext` owns token-in-memory + silent refresh; `ProtectedRoute` role/permission guard.
- Reusable `DataTable` (search, sort, pagination, export hook), `Modal`, `ConfirmDialog`,
  `ToastProvider`, `FormField`, `StatusBadge`, `EmptyState`, `ErrorBoundary`.
- i18n everywhere (en + ar with RTL flip). PWA installable for driver/supervisor/student.
- Offline policy (Phase 4+): scanner may queue scans in an encrypted local queue, but
  **validation always requires the server** — no offline acceptance that could double-board.

---

## 12. Documentation Map

| Doc | Content |
|-----|---------|
| `ARCHITECTURE.md` | this file |
| `DATABASE.md` | ERD, tables, indexes, constraints, business rules |
| `API.md` | REST endpoints, envelopes, codes, pagination, OpenAPI |
| `SECURITY.md` | threat model, controls, test matrix |
| `DEPLOYMENT.md` | Neon, backend, frontend, domain, HTTPS, CI/CD, backups |
| `ASSUMPTIONS.md` | decisions made where the spec was silent/ambiguous |
| `README.md` | quick start, local setup, default accounts |

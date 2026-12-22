# UTMS — Implementation Roadmap

Phased delivery per spec §97–98. Each phase ends **green**: compiles, tests pass,
documentation updated. Never claim "works" without running the build.

## Status legend
`TODO` · `IN PROGRESS` · `DONE ✅`

---

## Phase 1 — Foundation (current)
| # | Item | Status |
|---|------|--------|
| 1.1 | Architecture / DB / API / Security docs, ASSUMPTIONS, ROADMAP | DONE ✅ |
| 1.2 | Repo skeleton: backend / frontend / database / docs / docker / .github | DONE ✅ |
| 1.3 | Spring Boot project: config, envelope responses, global errors, request-id logging | DONE ✅ |
| 1.4 | Flyway schema V1 (identity, directory, fleet, routing, subscription, payment, audit, settings) | DONE ✅ |
| 1.5 | JWT auth: login/refresh-rotation/logout/me, password reset, lockout, rate limits | DONE ✅ |
| 1.6 | RBAC: roles/permissions tables, `@PreAuthorize` on every endpoint, dev seeder (9 roles) | DONE ✅ |
| 1.7 | Directory CRUD: faculties, departments, students, employees, drivers | DONE ✅ |
| 1.8 | Fleet + routing CRUD: buses, routes, stops, route assignments | DONE ✅ |
| 1.9 | Subscription periods, applications (apply/approve/reject), subscriptions state machine | DONE ✅ |
| 1.10 | Payments: list/confirm/reject with audit | DONE ✅ |
| 1.11 | Dashboards: `/dashboard/summary` role-aware | DONE ✅ |
| 1.12 | Audit log service + read-only endpoint; system settings | DONE ✅ |
| 1.13 | OpenAPI docs, actuator health | DONE ✅ |
| 1.14 | Backend tests: unit + MockMvc integration + RBAC/IDOR/mass-assignment/rate-limit | DONE ✅ |
| 1.15 | Frontend Phase 1 (delegated): auth, layout, i18n EN/AR, all Phase-1 pages, PWA | DONE ✅ |
| 1.16 | docker-compose (postgres + backend + frontend), .env.example | DONE ✅ |
| 1.17 | CI pipeline: build+test both apps, no deploy on red | DONE ✅ |
| 1.18 | README quick start + default accounts | DONE ✅ |

## Phase 2 — Allocation, Waiting list, QR, Trips, Driver — DONE ✅ (46/46 tests green)
- AllocationEngine (seat lock, FIFO waiting list, replay on capacity change) — DONE ✅
- QR credential issue/revoke/rotate (hashed tokens) + email with QR template — DONE ✅
- Boarding: scan validation transaction, daily usage (morning/employee rules), employee boarding — DONE ✅
- Trip lifecycle: create/start/depart/arrive/complete/cancel/reassign + no-show flagging — DONE ✅
- Driver & bus-supervisor dashboard + mobile QR scanner UI (fast approve/deny screens) — DONE ✅
- Tests: duplicate scan, concurrent scan, morning/evening independence, capacity races, trip lifecycle — DONE ✅ (21 new tests)

## Phase 3 — GPS, live tracking, ETA, operations center — DONE ✅ (62/62 tests green)
- GPS ingestion (driver device, open trips only), `bus_location` upsert, retention job for history — DONE ✅
- Leaflet live map: student "My Bus", operations center (all buses, popups, trail overlay) — DONE ✅
- ETA engine (stop polyline + measured/default speed, honest confidence levels) — DONE ✅
- Short-poll live feed (10-15s); driver shares location from the dashboard — DONE ✅

## Phase 4 — Reports, analytics, notifications, import/export, hardening — DONE ✅ (69/69 tests green)
- Notification history (`/notifications/me`) + payment confirmations filed per owner; template registry — DONE ✅ (async outbox deferred: sends stay synchronous, failures never break transactions)
- Reports: daily boarding/trips/subscriptions/payments/utilization/no-shows/employee usage, JSON + CSV — DONE ✅ (PDF export deferred)
- Analytics KPIs on dashboards (reports page + operations feed) — DONE ✅
- Import students/employees/buses/routes CSV with validation preview — DONE ✅
- Audit viewer UI (shipped Phase 1), GPS + daily retention jobs, rate limits (incl. register 10/h, GPS 30/min) — DONE ✅
- Dependency scan in CI (`npm audit --audit-level=high`), backups script + restore drill (DATABASE.md §6) — DONE ✅

## Phase 5 — PWA polish, offline architecture, MFA, SSO readiness
- Installable PWA for driver/supervisor/student, offline *queue design* (never offline acceptance)
- Optional TOTP MFA for privileged roles; Entra/Google SSO via IdentityProvider SPI
- Advanced analytics, scale test (7k students seed), read-replica/caching decisions
- Frontend major upgrades (tailwind 3->4, vite 5->8, react-router 6->7, vite-plugin-pwa 2.x): clears the 12 known
  high/moderate `npm audit` findings (Oct 2026, all need breaking majors; none reachable in the shipped static
  bundle — build-time tooling + one SSR-only path this CSR SPA never uses). CI audit step stays informational
  until this lands.

---

## Quality gates (every phase)
1. `mvn verify` green (unit + integration + concurrency + security tests)
2. `npm run build` green
3. New endpoints have `@PreAuthorize` + tests proving 401/403 paths
4. Docs updated (API.md, DATABASE.md, ARCHITECTURE.md as applicable)
5. No secrets, no PII in logs, no entity serialized directly

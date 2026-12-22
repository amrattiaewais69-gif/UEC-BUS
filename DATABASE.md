# UTMS — Database Design (MySQL 8)

> **Runtime note (2026):** the application runs on **MySQL 8**; the schema is created/updated by Hibernate from the JPA entities (`ddl-auto=update`). The PostgreSQL DDL below describes the original schema design and the legacy Flyway scripts now kept only for the test-scoped embedded-PostgreSQL suites (`backend/src/test/resources/db/migration/`).


Conventions: UUID `uuid` PKs (`gen_random_uuid()`), `timestamptz` timestamps (JVM+DB zone `Africa/Cairo`),
soft-delete via `active boolean` (transactional history is **never** deleted), snake_case,
Flyway migrations in `backend/src/main/resources/db/migration` (`V1__…`). Production:
`ddl-auto=validate`, app user has DML-only grants.

---

## 1. ERD (overview)

```
users ─┬─< user_roles >─ roles ─< role_permissions >─ permissions
       ├─< refresh_tokens
       ├─1─ students                    ├─< subscription_applications
faculties ─< students                   │        │
departments ─< employees ─< (riders)    │        ▼
       └─< drivers                      │   subscription_periods ─< subscriptions >─ routes ─< route_stops
buses >─ drivers (driver_id, backup)    │        │                      │  ▲                │
routes ─< route_stops                   │        ▼                      │  │                │
routes ─< trips ─< trip_passengers ─────┘   payments (1:1 sub)          │  │ (pickup_point)  │
trips ─< boarding_records ─ > qr_credentials ─ subscriptions            │  │                │
subscriptions ─< waiting_list_entries        bus_locations (1 per bus)  └──┘
trips ─< trip_gps_points        system_settings      notifications      audit_logs (append-only)
```

---

## 2. Tables

### 2.1 Identity & security

**users**
| column | type | notes |
|---|---|---|
| id | uuid PK | |
| email | citext UNIQUE | lower-cased |
| password_hash | text NULL | null for future SSO users |
| display_name | text NOT NULL | |
| enabled | boolean default true | disable = immediate lockout |
| failed_attempts | int default 0 | brute-force counter |
| locked_until | timestamptz NULL | progressive lockout |
| email_verified | boolean default false | |
| timezone | text default 'Africa/Cairo' | |
| created_at / updated_at | timestamptz | |
| active | boolean default true | soft delete |

**roles** — `id, name UNIQUE (SUPER_ADMIN, TRANSPORT_MANAGER, …), description`
**permissions** — `id, code UNIQUE (ROUTE_MANAGE, PAYMENT_CONFIRM…), description`
**user_roles** — `UNIQUE(user_id, role_id)`; **role_permissions** — `UNIQUE(role_id, permission_id)`

**refresh_tokens**
| column | notes |
|---|---|
| id uuid PK | |
| user_id FK→users ON DELETE CASCADE | |
| token_hash text | SHA-256 hex of opaque token — raw never stored |
| family_id uuid | rotation family (reuse-detection) |
| expires_at timestamptz, revoked_at timestamptz NULL, created_ip text, user_agent text | |

Indexes: `idx_refresh_hash UNIQUE(token_hash)`, `idx_refresh_user(user_id)`, `idx_refresh_family(family_id)`,
partial `WHERE revoked_at IS NULL AND expires_at > now()`.

### 2.2 Directory

**faculties** — `id, code UNIQUE, name, active, created_at`
**departments** — `id, code UNIQUE, name, active, created_at`

**students**
| column | notes |
|---|---|
| id uuid PK, user_id FK→users UNIQUE NULL | profile may exist before account |
| student_number text UNIQUE NOT NULL | indexed for search |
| full_name text NOT NULL | |
| faculty_id FK→faculties | |
| mobile text | |
| email citext UNIQUE | university domain enforced in service |
| active bool default true | soft delete |
| no_show_count int, consecutive_no_shows int | no-show policy inputs |
| created_at / updated_at | |

Indexes: `trgm` GIN on `full_name` (fuzzy search), `LOWER(student_number)`.

**employees**
`id, employee_number UNIQUE, full_name, department_id FK, mobile, email citext UNIQUE,
transport_eligible bool default false, active bool, created_at, updated_at`

**drivers**
`id, driver_number UNIQUE, user_id FK→users UNIQUE NULL, full_name, license_number, mobile,
email, active bool, created_at` — a driver who logs in has a linked user (role DRIVER).

### 2.3 Fleet

**buses**
| column | notes |
|---|---|
| id uuid PK | |
| bus_number text UNIQUE | "102" |
| plate_number text | |
| capacity int CHECK (capacity > 0 AND capacity <= 200) | students+employees share this |
| status enum | AVAILABLE, ASSIGNED, ON_TRIP, MAINTENANCE, OUT_OF_SERVICE |
| driver_id FK→drivers NULL, backup_driver_id FK→drivers NULL | |
| gps_device_id text NULL | |
| active bool, created_at, updated_at | |
| version bigint | optimistic lock |

### 2.4 Routing

**routes**
`id, route_code UNIQUE ('HARAM-UNI'), route_name, description, origin, destination,
arrival_time time ('07:30'), duration_minutes int, direction enum
(MORNING_TO_UNIVERSITY|RETURN_FROM_UNIVERSITY|BIDIRECTIONAL), active bool,
version, created_at, updated_at`

**route_stops** (pickup points)
`id, route_id FK→routes ON DELETE RESTRICT, stop_name, address, latitude numeric(9,6) CHECK -90..90,
longitude numeric(9,6) CHECK -180..180, sequence int, expected_pickup_time time, active bool,
UNIQUE(route_id, sequence), created_at`
Index: `(route_id, sequence)` for ordered reads.

**pickup_requests** (custom pickup)
`id, student_id FK, route_id FK NULL, subscription_period_id FK NULL, requested_location text,
address text, latitude/longitude NULL, notes text, status enum
(PENDING_TRANSPORT_REVIEW|APPROVED|REJECTED|CONVERTED_TO_STOP),
resolution_note, reviewed_by FK→users, reviewed_at, created_at`

### 2.5 Scheduling

**trips**
| column | notes |
|---|---|
| id uuid PK | |
| route_id FK, bus_id FK, driver_id FK NULL, trip_date date | |
| direction enum | MORNING_TO_UNIVERSITY / RETURN_FROM_UNIVERSITY |
| scheduled_start timestamptz, actual_start timestamptz NULL, actual_end timestamptz NULL | |
| status enum | SCHEDULED, BOARDING, IN_PROGRESS, ARRIVED, COMPLETED, CANCELLED |
| cancel_reason enum NULL, cancel_note text NULL | |
| passenger_count int default 0 | denormalized counter, updated under lock |
| version bigint | |
| created_at/updated_at | |

Constraints: `UNIQUE(route_id, trip_date, direction, scheduled_start)` (no accidental duplicates);
partial unique `UNIQUE(driver_id) WHERE status IN ('BOARDING','IN_PROGRESS')` (one active trip per driver);
partial unique `UNIQUE(bus_id, trip_date, direction) WHERE status IN (…active…)`.
Index: `(trip_date, status)`, `(driver_id, trip_date)`, `(bus_id, trip_date)`.

**trip_passengers** — exact manifest of a trip
`id, trip_id FK, passenger_type enum(STUDENT|EMPLOYEE), student_id FK NULL, employee_id FK NULL,
pickup_stop_id FK→route_stops NULL, boarded bool default false, created_at,
UNIQUE(trip_id, student_id), UNIQUE(trip_id, employee_id)` (NULLs handled by service + app-side checks).

### 2.6 Subscription & billing

**subscription_periods**
`id, name UNIQUE, start_date date, end_date date, CHECK(end_date > start_date), active bool, created_at`

**subscription_applications**
`id, student_id FK, subscription_period_id FK, route_id FK, pickup_point_id FK NULL,
custom_pickup_requested bool default false, custom_location, custom_address, custom_lat/lng NULL,
mobile, notes, status enum(PENDING_TRANSPORT_REVIEW|APPROVED|REJECTED|WAITLISTED),
review_note, reviewed_by FK users, reviewed_at, created_at`
Index: `(student_id, subscription_period_id)`, `(status, created_at)`.

**subscriptions**
| column | notes |
|---|---|
| id uuid PK | |
| student_id FK, subscription_period_id FK, route_id FK | |
| pickup_point_id FK NULL, bus_id FK NULL | bus change = UPDATE, QR untouched |
| status enum | PENDING_PAYMENT, PAYMENT_PENDING_VERIFICATION, PAID, ACTIVE, EXPIRED, CANCELLED, SUSPENDED, WAITING_LIST |
| start_date / end_date date | defaults from period |
| applied_at, approved_at, activated_at, cancelled_at timestamptz | |
| approved_by FK users NULL | |
| fee_amount numeric(10,2) NULL | snapshot of the official route fee at approval; payment confirm validates against it |
| version, created_at, updated_at | |

**Hard constraints**
- Partial unique: `UNIQUE(student_id, subscription_period_id) WHERE status NOT IN ('CANCELLED','EXPIRED','REJECTED')`
  → a student can't hold two live subscriptions for one period.
- CHECK: `bus_id IS NULL OR status IN ('PAID','ACTIVE','SUSPENDED')`.
- FK integrity: service verifies `pickup_point.route_id = route_id` and `bus` serves route
  (route↔bus assignment table `route_assignments` below) before accepting assignment.

**route_assignments** (route + bus + driver roster used by allocation)
`id, route_id FK, bus_id FK, driver_id FK NULL, subscription_period_id FK NULL,
active bool, UNIQUE(route_id, bus_id, subscription_period_id)`
Index for allocation: `(route_id, active)` — this is the row locked `FOR UPDATE` during seat allocation.

**payments**
`id, subscription_id FK UNIQUE (1:1 current payment), amount numeric(10,2) CHECK amount >= 0,
currency char(3) default 'EGP', reference text NULL, notes text,
status enum(UNVERIFIED|PAID|REJECTED|REFUNDED), verified_by FK users NULL, verified_at timestamptz,
rejected_by, rejected_at, created_at, updated_at`
Index: `(status, created_at)`, `(verified_by)`. Every change audited.

**route_fees** (official fee per route × period, V3)
`id, route_id FK, subscription_period_id FK, amount numeric(10,2) CHECK amount >= 0,
currency char(3) default 'EGP', active bool, UNIQUE(route_id, subscription_period_id),
version, created_at, updated_at`
Index: `(route_id, subscription_period_id) WHERE active` → approval snapshot + student display.
Confirm rule: entered amount must equal `subscriptions.fee_amount` when set, else 422
`FEE_MISMATCH` unless justifying notes are provided.

**waiting_list_entries**
`id, student_id FK, subscription_id FK, route_id FK, pickup_point_id FK NULL,
subscription_period_id FK, requested_at timestamptz, priority int default 0, position int,
status enum(WAITING|OFFERED|ALLOCATED|CANCELLED|DECLINED), offered_at, resolved_at,
UNIQUE(student_id, subscription_period_id, route_id)`
Index: `(route_id, status, priority DESC, requested_at)` → FIFO/priority allocation queries.

### 2.7 QR & boarding

**qr_credentials**
| column | notes |
|---|---|
| id uuid PK | |
| subscription_id FK | QR belongs to subscription, **not** to a physical bus |
| token_hash text UNIQUE | SHA-256 hex; raw token never stored |
| token_prefix text | first 6 chars for support lookup (non-secret) |
| status enum | ACTIVE, REVOKED, REPLACED, EXPIRED |
| issued_at, expires_at, revoked_at, revoked_reason, replaced_by FK self NULL | |
| issued_by FK users NULL | |
| qr_image text NULL | rendered QR data URL, stored once at issue; shown to owner only |

**daily_usage** — anti-fraud state, one row per student per service date
`id, student_id FK, service_date date, morning_used bool default false, evening_used bool default false,
morning_boarding_id FK NULL, evening_boarding_id FK NULL,
UNIQUE(student_id, service_date)`
→ `SELECT FOR UPDATE` serialization point for scans (morning=1, evening=1 rule).

**boarding_records** (append-only)
| column | notes |
|---|---|
| id uuid PK | |
| trip_id FK, subscription_id FK NULL, student_id FK NULL, employee_id FK NULL |
| qr_credential_id FK NULL | null for employee manual boarding |
| direction enum | copied from trip (server-side) |
| pickup_stop_id FK NULL | |
| boarded_at timestamptz | server clock |
| result enum | APPROVED, DENIED (denied attempts stored with `denial_code`) |
| denial_code text NULL | QR_ALREADY_USED, SUBSCRIPTION_EXPIRED… |
| scanned_by FK→users | driver/supervisor |
| device_info text NULL | |

Constraints: partial `UNIQUE(trip_id, student_id) WHERE result='APPROVED'`,
partial `UNIQUE(trip_id, employee_id) WHERE result='APPROVED'`.
Index: `(trip_id, result)`, `(student_id, boarded_at DESC)`, `(trip_date via trip)` for daily reports.

**no_show_flags** — `id, student_id, trip_id, flagged_at, resolved bool` (policy engine input).

### 2.8 Tracking

**bus_locations** (latest only — O(1) reads)
`bus_id PK/FK, trip_id FK NULL, latitude numeric(9,6), longitude numeric(9,6),
speed_kph numeric(5,1), heading smallint, recorded_at timestamptz, recorded_by FK users`

**trip_gps_points** (optional history, retention = `gps.history_retention_days` setting, default 30)
`id bigserial, trip_id FK, bus_id FK, latitude, longitude, speed_kph, recorded_at`
Index `(trip_id, recorded_at)`; partition-by-month possible later. Purge job deletes older rows.

### 2.9 Platform

**notifications**
`id, user_id FK, channel enum(EMAIL|SMS|WHATSAPP|PUSH), template_code, subject, body,
status enum(PENDING|SENT|FAILED), attempts, last_error, sent_at, created_at`
Index `(status, created_at)` → outbox polling.

**audit_logs** (immutable — no UPDATE/DELETE API; prod DB role has no grant)
| column | notes |
|---|---|
| id bigserial PK | monotonic |
| actor_user_id uuid NULL, actor_email text NULL, actor_roles text | snapshot even if user deleted |
| action text | LOGIN, PAYMENT_CONFIRM, QR_GENERATE, TRIP_START… |
| entity_type text, entity_id text | |
| old_value jsonb NULL, new_value jsonb NULL | masked (no secrets/PII beyond need) |
| ip inet, user_agent text, request_id text, trace_id text | |
| created_at timestamptz | |

Index: `(created_at DESC)`, `(entity_type, entity_id)`, `(actor_user_id, created_at DESC)`.

**system_settings**
`key PK (text, e.g. 'qr.morning_limit'), value text, type ENUM|INT|BOOL|STRING|JSON,
description, updated_by, updated_at` — typed access + in-process cache with TTL.
Seed defaults: university name/domain, qr limits, gps interval, waiting-list policy FIFO,
no-show threshold, retention days, trip tolerances, rate-limit numbers.

**flyway schema history** — managed by Flyway.

---

## 3. Business rules enforced at DB level

1. One live subscription per student per period → partial unique index (§2.6).
2. One approved boarding per student per trip → partial unique (§2.7).
3. One daily usage row per student/date → unique (§2.7).
4. One active trip per driver / per bus-direction → partial unique (§2.5).
5. Capacity > 0 and sane → CHECK; final capacity guard in service under row lock.
6. Stop sequence unique per route → UNIQUE(route_id, sequence).
7. Trip cannot be double-scheduled → UNIQUE(route,date,direction,scheduled_start).
8. Payments 1:1 with subscription → UNIQUE(subscription_id).
9. Audit & boarding are insert-only (grants + no update endpoints).
10. All FKs RESTRICT for master data (soft-delete instead of orphans), CASCADE only for
    refresh tokens.

---

## 4. Indexing & performance notes (target: 7k students, thousands of scans/day)

- List queries paginated with indexed filters: `subscriptions(status, route_id, created_at)`,
  `trips(trip_date, status)`, `payments(status, created_at)`.
- Fuzzy student search: `pg_trgm` GIN on `students.full_name`; exact lookups on indexed numbers.
- `bus_locations` is a single-row-per-bus upsert → tracking reads are PK hits.
- GPS writes are the hot path: single-row upsert, history insert batched; never aggregate scans on write.
- Counter columns (`trips.passenger_count`) updated under lock to avoid COUNT(*) on every scan.
- Connection pooling: HikariCP with MySQL Connector/J.

---

## 5. Seed & dev data

Dev-only (`dev` profile) seeder creates: 22 permissions, 9 roles, 8 users (one per README
account, password `Dev!Pass123`; `TRANSPORT_SUPERVISOR` is seeded as a role only, no account),
3 faculties (ENG/SCI/MED), 3 departments (IT/HR/MNT), 1 student (Ahmed El-Sayed),
1 employee (Mona Hassan), 3 drivers (DRV-001…003), 4 buses (BUS-001…004, cap 50/45/40/50;
BUS-004 has no driver), 3 routes — R1 Nasr City → Campus, R2 Heliopolis → Campus,
R3 Campus → Nasr City (evening) — with 4 stops each (12 total), 1 subscription period
(4 months from the 1st of the current month, named by term), 4 route assignments in that
period, and 1 system setting (`subscription.default_fee` = 500).
Production seeding is explicit (`/api/admin/seed` restricted to SUPER_ADMIN or manual SQL).

## 6. Backup & retention

- MySQL: nightly `mysqldump` backups via `database/backup-onprem.ps1` (see `docs/ONPREM.md`)
  tables) scheduled externally; restore procedure documented in `DEPLOYMENT.md`.
- Retention jobs: GPS history (30d), notifications (90d), revoked refresh tokens (30d),
  expired sessions (30d). Audit/payment/boarding history kept per policy (§ SECURITY.md 7).

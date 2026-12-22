# UTMS — API Specification (REST, Phase 2 status)

Base path: `/api` · Content type: `application/json` · OpenAPI: `/v3/api-docs` + `/swagger-ui.html`
(springdoc; disabled or API-keyed in production).

---

## 1. Conventions

**Success envelope**
```json
{ "success": true, "data": { ... } }
```
**Page envelope** (`data`)
```json
{ "content": [ ... ], "page": 0, "size": 20, "totalElements": 42, "totalPages": 3 }
```
**Error envelope** (any 4xx/5xx)
```json
{ "success": false, "code": "QR_ALREADY_USED",
  "message": "This QR code has already been used for today's morning trip.",
  "timestamp": "2026-10-08T07:18:32+02:00", "traceId": "8f3a…",
  "errors": [ { "field": "capacity", "message": "must be greater than 0" } ] }
```
`errors` present only on 422 validation failures. `code` is stable and machine-readable;
the frontend localizes it. Stack traces/SQL never appear.

**Status codes:** 200 ok · 201 created · 202 accepted · 204 no content · 400 malformed ·
401 unauthenticated · 403 forbidden (RBAC/ownership) · 404 not found (also used instead of
403 for cross-tenant to avoid existence leaks) · 409 conflict (business state) ·
422 validation · 429 rate limited (`Retry-After`).

**Common headers:** `Authorization: Bearer <jwt>` · `X-Request-Id` (echoed/generated → `traceId`)
· refresh credential in `HttpOnly` cookie.

**List params:** `page` (0-based, default 0), `size` (default 20, max 100), `sort=name,asc`,
`q` (search), plus resource filters (`status`, `routeId`, `dateFrom`, `dateTo`).
Times: ISO-8601 with offset; dates `YYYY-MM-DD`; times `HH:mm`.

**Error codes (selection):** `VALIDATION_FAILED`, `UNAUTHENTICATED`, `TOKEN_EXPIRED`,
`FORBIDDEN`, `NOT_FOUND`, `CONFLICT`, `RATE_LIMITED`, `INVALID_CREDENTIALS`, `ACCOUNT_LOCKED`,
`EMAIL_DOMAIN_INVALID`, `DUPLICATE_RESOURCE`, `CAPACITY_FULL`, `NO_AVAILABLE_SEAT`,
`SUBSCRIPTION_NOT_ACTIVE`, `SUBSCRIPTION_EXPIRED`, `QR_INVALID`, `QR_REVOKED`,
`QR_EXPIRED`, `QR_ALREADY_USED`, `QR_WRONG_ROUTE`, `QR_WRONG_TRIP`, `TRIP_NOT_ACTIVE`, `TRIP_ALREADY_STARTED`,
`TRIP_CLOSED`, `PAYMENT_ALREADY_CONFIRMED`, `FEE_MISMATCH`, `INVALID_STATE_TRANSITION`, `UNAUTHORIZED_SCANNER`.

---

## 2. Authentication

| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/auth/login` | public | `{email,password}` → `{accessToken, expiresInSeconds, user{...}}` + refresh cookie. Rate-limited; lockout aware |
| POST | `/auth/register` | public | student self-signup `{email,password,fullName,studentNumber,facultyId,mobile?}` → account (STUDENT only) + profile + signed in (201). University email domain enforced, 10/hour per IP |
| POST | `/auth/refresh` | cookie | rotates refresh, returns new access token |
| POST | `/auth/logout` | bearer/cookie | revokes session family, clears cookie → 204 |
| GET | `/auth/me` | bearer | current user + roles + permissions |
| POST | `/auth/password/forgot` | public | `{email}` → 202 always (no enumeration), sends reset mail |
| POST | `/auth/password/reset` | public | `{token,newPassword}` → 204 |
| POST | `/auth/password/change` | bearer | `{currentPassword,newPassword}` → 200, revokes other sessions, audited (`PASSWORD_CHANGE`) |

`user` shape: `{id, email, displayName, roles:[], permissions:[]}`.

---

## 3. Users & RBAC (admin)

| Method | Path | Permission |
|---|---|---|
| GET | `/users?page&size&sort&q&enabled` | `USER_MANAGE` |
| POST | `/users` `{email,displayName,password,roles[]}` | `USER_MANAGE` |
| GET | `/users/{id}` | `USER_MANAGE` |
| PUT | `/users/{id}` `{displayName?,roles?,enabled?,password?}` | `USER_MANAGE` |
| POST | `/users/{id}/deactivate` | `USER_MANAGE` |
| GET | `/roles` · GET `/permissions` | `USER_MANAGE` |

---

## 4. Directory

| Method | Path | Permission |
|---|---|---|
| GET/POST/PUT | `/faculties`, `/faculties/{id}` | `DIRECTORY_MANAGE` (GET: any authed) |
| DELETE | `/faculties/{id}` (blocked with 409 while students reference it) | `DIRECTORY_MANAGE` |
| GET/POST/PUT | `/departments`… | `DIRECTORY_MANAGE` |
| DELETE | `/departments/{id}` (blocked with 409 while employees reference it) | `DIRECTORY_MANAGE` |
| GET | `/students?page&size&sort&q&facultyId&active` | `STUDENT_VIEW` |
| GET | `/students/me` | STUDENT (own profile + current subscription) |
| POST/PUT | `/students`, `/students/{id}` | `STUDENT_MANAGE` |
| POST | `/students/{id}/deactivate` | `STUDENT_MANAGE` |
| GET/POST/PUT | `/employees`… · `/employees/{id}/deactivate` | `EMPLOYEE_MANAGE` |
| GET | `/employees/me` (own profile) · `/employees/search-eligible?q` (eligible lookup for scanners) | any authenticated / `BOARDING_SCAN` |
| GET/POST/PUT | `/drivers`… | `DRIVER_MANAGE` |

Student create: `{studentNumber, fullName, facultyId, mobile, email}` — account credentials optional.

---

## 5. Fleet & Routing

| Method | Path | Permission |
|---|---|---|
| GET | `/buses?page&q&status&active` | any authenticated |
| POST/PUT | `/buses`, `/buses/{id}` `{busNumber,plateNumber,capacity,status,driverId?,backupDriverId?,gpsDeviceId?}` | `BUS_MANAGE` |
| POST | `/buses/{id}/status` `{status, reason?}` | `BUS_MANAGE` |
| GET | `/routes?page&q&active` | any authenticated |
| POST/PUT | `/routes`, `/routes/{id}` `{routeCode,routeName,description?,origin,destination,arrivalTime,durationMinutes,direction,active}` | `ROUTE_MANAGE` |
| GET | `/routes/{id}/stops` | any authenticated |
| POST/PUT | `/routes/{id}/stops`, `/routes/{id}/stops/{stopId}` `{stopName,address?,latitude,longitude,sequence,expectedPickupTime,active}` | `ROUTE_MANAGE` |
| GET | `/subscription-periods` · POST/PUT | `SUBSCRIPTION_MANAGE` (GET: any authed) |
| POST | `/routes/{id}/assignments` `{busId,driverId?,periodId?}` · DELETE | `ROUTE_MANAGE` |

---

## 6. Applications (student) & review (manager)

| Method | Path | Permission |
|---|---|---|
| POST | `/transport/applications` `{periodId,routeId,pickupPointId?,customPickupRequested,customLocation?,customAddress?,customLat?,customLng?,mobile?,notes?}` | STUDENT |
| GET | `/transport/applications/me` | STUDENT |
| GET | `/transport/applications?status&routeId&page` | `APPLICATION_REVIEW` |
| POST | `/transport/applications/{id}/approve` `{pickupPointId?,busId?,notes?}` → creates/updates subscription `PENDING_PAYMENT` + payment record | `APPLICATION_REVIEW` |
| POST | `/transport/applications/{id}/reject` `{reason}` | `APPLICATION_REVIEW` |
| POST | `/pickup-requests` (custom pickup, same lifecycle) | STUDENT |

---

## 7. Subscriptions & payments

| Method | Path | Permission |
|---|---|---|
| GET | `/subscriptions?status&routeId&periodId&page` | `SUBSCRIPTION_MANAGE` |
| GET | `/subscriptions/me` | STUDENT |
| GET | `/subscriptions/{id}` | `SUBSCRIPTION_MANAGE` |
| PUT | `/subscriptions/{id}/assign` `{busId,pickupPointId}` — validates route consistency | `SUBSCRIPTION_MANAGE` |
| PUT | `/subscriptions/{id}/status` `{status,reason?}` (state machine guarded) | `SUBSCRIPTION_MANAGE` |
| POST | `/subscriptions/{id}/cancel` `{reason}` | STUDENT (own, before ACTIVE) / manager |
| GET | `/payments?status&q&page&routeId` | `PAYMENT_VIEW` |
| GET | `/payments/{id}` (includes `expectedAmount` from the snapshotted route fee) | `PAYMENT_VIEW` |
| POST | `/payments/{id}/confirm` `{amount,reference?,notes?}` → PAID + audit; amount must equal the snapshotted route fee, or carry justifying notes (else 422 `FEE_MISMATCH`) | `PAYMENT_CONFIRM` |
| POST | `/route-fees` `{routeId,periodId,amount,currency?,active?}` (upsert per route×period) | `SUBSCRIPTION_MANAGE` |
| GET | `/route-fees?routeId&periodId&active` · `/route-fees/lookup?routeId&periodId` | any authenticated |
| POST | `/payments/{id}/reject` `{notes}` | `PAYMENT_CONFIRM` |
| GET | `/payments/history?studentId` | `PAYMENT_VIEW` |

Subscription state machine (server-enforced; same-status is a no-op):
`PENDING_PAYMENT → (payment confirm) PAID` or `→ PAYMENT_PENDING_VERIFICATION → PAID`,
`PAID → ACTIVE → EXPIRED`; branches `→ CANCELLED / → SUSPENDED / → WAITING_LIST` from any
non-terminal state (`SUSPENDED` & `WAITING_LIST → PAID | ACTIVE | CANCELLED`,
`EXPIRED → CANCELLED`, `CANCELLED` terminal). Illegal jump → 409 `INVALID_STATE_TRANSITION`.

---

## 8. Waiting list & allocation (Phase 2 — implemented)

| Method | Path | Permission |
|---|---|---|
| POST | `/waiting-list/join` `{routeId,pickupPointId?,periodId,priority?}` (auto-created on allocation overflow) | any authenticated (own student profile) |
| GET | `/waiting-list?routeId` (FIFO ordered: priority DESC, requestedAt ASC) | `WAITING_LIST_MANAGE` |
| POST | `/allocations/run` `{routeId,periodId}` → assigns buses, moves overflow to waiting list | `WAITING_LIST_MANAGE` |
| POST | `/allocations/replay` `{routeId,periodId}` → promotes oldest WAITING entries while seats free | `WAITING_LIST_MANAGE` |

Run response: `{routeId,periodId,capacity,activeCount,busAssigned,movedToWaiting[]}`.
Replay response: `{routeId,periodId,capacity,activeCount,promotedSubscriptionIds[]}`.
Entry statuses: `WAITING → OFFERED | ALLOCATED | CANCELLED | DECLINED`.

---

## 9. QR & boarding (Phase 2 — implemented)

| Method | Path | Permission |
|---|---|---|
| POST | `/qr/issue` `{subscriptionId}` (ACTIVE only) → `{credentialId,tokenPrefix,rawToken(once),qrImageDataUrl,expiresAt}` + emailed QR | `QR_MANAGE` |
| GET | `/qr/{id}` (metadata + stored image, never secrets) | `QR_MANAGE` |
| GET | `/qr/my` (own active credential: metadata + stored QR image) | STUDENT (own profile) |
| POST | `/qr/{id}/revoke` `{reason?}` | `QR_MANAGE` |
| POST | `/qr/{id}/rotate` → revokes + reissues (old token dies) | `QR_MANAGE` |
| POST | `/boarding/scan` `{tripId,token,deviceInfo?}` → **always 200** with APPROVED/DENIED | `BOARDING_SCAN`; managers anywhere, drivers only own trips |
| POST | `/boarding/employee` `{tripId,employeeId,deviceInfo?}` (eligible employees, no daily cap) | `BOARDING_SCAN` + same trip scoping |
| GET | `/boarding/trips/{tripId}` (boarding log, newest first) | `TRIP_MONITOR` or assigned scanner |
| GET | `/boarding/my-rides` (own approved rides, employee dashboard) | any authenticated (employee profile required) |

Scan response (approved):
```json
{ "success": true, "data": {
  "result": "APPROVED", "denialCode": null, "tripId": "…",
  "direction": "MORNING_TO_UNIVERSITY", "boardedAt": "…", "boardingId": "…",
  "passengerType": "STUDENT", "passengerName": "…", "reference": "S2026…" } }
```
Denied → still 200 with `"result": "DENIED"`, a machine `denialCode` and **no passenger
PII**. Denial codes: `UNAUTHORIZED_SCANNER`, `TRIP_NOT_ACTIVE`, `TRIP_CLOSED`,
`QR_INVALID`, `QR_REVOKED`, `QR_EXPIRED`, `SUBSCRIPTION_NOT_ACTIVE`,
`SUBSCRIPTION_EXPIRED`, `QR_WRONG_ROUTE`, `QR_ALREADY_USED` (same trip or same
day-slot), `CAPACITY_FULL`, `EMPLOYEE_NOT_ELIGIBLE`.

Rules enforced per scan (single transaction, pessimistic trip lock): trip open
(BOARDING/IN_PROGRESS), credential ACTIVE + unexpired, subscription ACTIVE and
covering the trip date, same route, no duplicate APPROVED, one ride per
day-slot (morning/evening independent), free seat. Student `consecutiveNoShows`
resets on every approved boarding; allocated-but-unboarded students are flagged
no-show when the trip completes.

---

## 10. Trips (Phase 2 — implemented)

| Method | Path | Permission |
|---|---|---|
| GET | `/trips?date&status&routeId&driverId&page` | `TRIP_MONITOR` |
| GET | `/trips/{id}` | `TRIP_MONITOR` |
| GET | `/trips/my-trips?date` (calling driver's day) | `TRIP_OPERATE` |
| POST | `/trips` `{routeId,busId,driverId?,tripDate,direction,scheduledStart}` (no double-booking per driver/date/direction; one active trip per driver enforced by DB) | `TRIP_MANAGE` |
| POST | `/trips/{id}/start` → SCHEDULED→BOARDING | `TRIP_MANAGE` or assigned driver (`TRIP_OPERATE`) |
| POST | `/trips/{id}/depart` → BOARDING→IN_PROGRESS (+actualStart) | same |
| POST | `/trips/{id}/arrive` → IN_PROGRESS→ARRIVED | same |
| POST | `/trips/{id}/complete` → ARRIVED→COMPLETED (+actualEnd, no-show flagging) | same |
| POST | `/trips/{id}/cancel` `{reason?,note?}` → CANCELLED from any non-terminal state | same |
| POST | `/trips/{id}/reassign` `{busId?,driverId?}` (SCHEDULED only) | `TRIP_MANAGE` |

Trip state machine (server-enforced; same-status is a no-op, anything else illegal
→ 409 `INVALID_STATE_TRANSITION`). Completing a trip flags allocated-but-unboarded
students as no-shows and bumps their counters.

---

## 11. GPS & tracking (Phase 3 — implemented)

| Method | Path | Permission |
|---|---|---|
| POST | `/gps/location` `{tripId,latitude,longitude,speedKph?,heading?}` → 202 (assigned driver on BOARDING/IN_PROGRESS trips, or `TRIP_MANAGE`; rate-limited 30/min) | `TRIP_OPERATE` |
| GET | `/buses/live` (every known bus + stale flag) | `TRIP_MONITOR` |
| GET | `/buses/{id}/location` (students: own route's bus only) | any authenticated |
| GET | `/routes/{id}/eta?tripId?` (per-stop ETA + confidence; trip optional) | monitor/manager, assigned driver, subscribed student |
| GET | `/trips/{id}/track?limit=200` (chronological trail for map overlay) | `TRIP_MONITOR` / manager / assigned driver |

ETA is dead-reckoning over the stop polyline (haversine + measured/default
speed): confidence HIGH (fresh fix + measured speed), MEDIUM (fresh fix, default
speed), LOW (stale or no fix — `etaMinutes` omitted). Return trips traverse stops
in reverse sequence. Settings: `gps.live_stale_seconds` (120),
`gps.average_speed_kmh` (30), `gps.history_retention_days` (30, daily 03:00 prune).
Per-ping audit rows are deliberately skipped (volume); the trail is the record.

---

## 12. Dashboard, reports, platform

| Method | Path | Permission |
|---|---|---|
| GET | `/dashboard/summary` | role-aware KPIs (see ARCHITECTURE §6) |
| GET | `/dashboard/operations` | `TRIP_MONITOR` — active trips, map feed, late/cancelled |
| GET | `/reports/daily-boarding?date` · `/reports/trips?from&to` · `/reports/subscriptions?status&routeCode` · `/reports/payments?from&to` · `/reports/utilization?from&to` · `/reports/no-shows?from&to` · `/reports/employee-usage?from&to` (each `?format=csv` for Excel-ready download) | `REPORT_VIEW` |
| GET | `/reports/export/{name}?format=csv|pdf&…` | `REPORT_VIEW` (CSV now, PDF later) |
| GET | `/notifications/me` (own history: payment confirmations, QR issues) | any authenticated |
| POST | `/imports/{students,employees,buses,routes}/preview` (multipart CSV → validation, no writes) · `.../commit` (persists valid rows, skips rest with reasons) | `STUDENT/EMPLOYEE/BUS/ROUTE_MANAGE` per type |
| GET | `/audit?page&userId&entityType&action&from&to` | `AUDIT_VIEW` (read-only, immutable) |
| GET | `/settings` · PUT `/settings` | GET any authed (non-secret), PUT `SETTINGS_MANAGE` |
| GET | `/notifications/me` | any authed |
| GET | `/search?q=` (students, buses, routes, drivers, employees, subscriptions, trips by id) | permission-scoped results |
| GET | `/actuator/health` | public |

---

## 13. Versioning & compatibility

- URL versioning reserved (`/api/v1/...` when a breaking change is needed); Phase 1 ships unversioned internal API.
- Additive changes preferred; enum values may grow → frontend must tolerate unknown statuses (render raw value).

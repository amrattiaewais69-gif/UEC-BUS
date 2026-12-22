# UTMS — Security Model

Priority #1 of the project. Principle: **never trust the frontend** — every business rule
is enforced server-side; the UI only hides what the API refuses anyway.

---

## 1. Threat Model (STRIDE-informed, project-specific)

| # | Threat | Vector | Control |
|---|--------|--------|---------|
| T1 | IDOR — student reads another student's data | `GET /students/{id}` with own JWT | Service-layer ownership checks; `/me` endpoints resolve principal from token, never from path; tests assert 403/404 cross-tenant |
| T2 | Privilege escalation — student calls manager API | Direct HTTP to API | `@PreAuthorize` permission checks on every mutating endpoint; permissions loaded from DB per request (not from token claims) |
| T3 | Mass assignment — inject `role=ADMIN` / `status=PAID` in body | Extra JSON fields | Create/Update DTOs are closed shapes; entities never bind from request; Jackson `FAIL_ON_UNKNOWN_PROPERTIES` for strict endpoints |
| T4 | JWT tampering / alg=none / expired replay | Forged Authorization header | HMAC-SHA256 with 256-bit secret, `exp` enforced, issuer+audience claims, constant-time verify, secret from env only |
| T5 | Refresh token theft | XSS / network sniffing | HttpOnly+Secure+SameSite cookie, rotation on every use, reuse-detection revokes token family, short idle timeout |
| T6 | Brute force login | Password spraying | Per-IP rate limit (30/min) + account lockout after 5 failures (423), all attempts audited |
| T7 | QR replay / duplicate boarding | Same QR scanned twice (even simultaneously) | Opaque random token, SHA-256 stored server-side, `SELECT FOR UPDATE` on daily-usage row + `UNIQUE(student,date,direction,trip)` DB constraint → exactly one success |
| T8 | QR enumeration / guessing | Automated token guessing | 256-bit CSPRNG tokens (≈2²⁵⁶ space), generic `QR_INVALID` error, scan endpoint rate-limited per device, failed scans audited |
| T9 | QR duplication across students | Copying another's QR image | QR maps to credential → subscription → student; validation binds to trip+route+bus of the scan |
| T10 | Two scanners race | Simultaneous submits | Transactional serialization (see T7) — tested with a concurrency test |
| T11 | SQL injection | Params in queries | JPA/parameterized queries only; no string-built SQL; repository tests with injection-shaped inputs |
| T12 | XSS | Stored script in names/notes | React auto-escaping (no `dangerouslySetInnerHTML`), output encoding, strict `Content-Security-Policy`, JSON APIs (`X-Content-Type-Options: nosniff`) |
| T13 | CSRF | State-changing cross-site call | Stateless Bearer tokens (not cookie-authenticated for API), refresh cookie `SameSite`, custom headers; no CORS wildcard |
| T14 | CORS abuse | Attacker origin calls API | Explicit allow-list `CORS_ALLOWED_ORIGINS`, credentials only for allowed origins, preflight cached briefly |
| T15 | Unauthorized GPS spoofing / trip tampering | Driver token misuse | GPS posts only accepted for trips assigned to the caller and only in BOARDING/IN_PROGRESS; trip transitions validated against assignment |
| T16 | Unauthorized scan | Any user posting to `/boarding/scan` | `BOARDING_SCAN` authority + pessimistic trip lock; managers anywhere, drivers only their own trips; uniform 200 APPROVED/DENIED with codes, no PII on denial |
| T17 | Sensitive data in logs/URLs/PII leaks | Logging bodies | Logging filter masks `password`, `token`, `qr`, `authorization`; PII only in authorized payloads; error handler never leaks stack/SQL in prod |
| T18 | Session fixation / stale access after disable | Disabled user keeps working | Permissions/enablement re-read from DB per request → immediate revocation; logout revokes session family |
| T19 | Rate-limit bypass | Rotating IPs / headers | Limits keyed on principal (when authed) + IP; behind proxy trust configured `X-Forwarded-For` only from known proxies |
| T20 | Dependency / supply chain | Vulnerable libs | GitHub Actions `npm audit` + Maven `dependency-check`/OWASP plugin, pinned versions, Dependabot |
| T21 | Database over-privilege | App compromise | Dedicated DB role with DML-only grants; migrations run with a separate role; superuser creds never in app env |
| T22 | Transport interception | Network | HTTPS/HSTS in prod, DB TLS (`sslmode=require`), secure cookies |

---

## 2. Authentication

- **Password hashing:** BCrypt via Spring Security `DelegatingPasswordEncoder` (`{bcrypt}` ids; `{argon2}` ids accepted for future migration).
- **Password policy (server-side):** min 10 chars, mixed classes, blocklist of common passwords, deny email-localpart reuse.
- **Access JWT:** 15 min, `sub`/`roles`/`sid`/`iss`/`aud`/`exp`/`jti`. Verified with HMAC-SHA256.
- **Refresh token:** 32 random bytes → cookie; store SHA-256 hash; 14-day absolute / 3-day idle timeout; rotation + reuse detection (old token replay ⇒ revoke family + audit `TOKEN_REUSE`).
- **University domain:** `UNIVERSITY_EMAIL_DOMAIN` setting — students/staff must match; exceptions via explicit allow-list setting.
- **Password reset:** single-use, hashed, 30-min token delivered by email; identical response for unknown emails (no account enumeration).
- **Future SSO (Entra/Google/SAML):** `IdentityProvider` SPI; JWT issuance path unchanged → business code untouched.
- **Admin hardening:** strong password policy, session idle timeout, login rate limits, full audit; optional TOTP MFA architecture reserved (Phase 5).

---

## 3. Authorization (RBAC + data scoping)

- `Role → Permission` many-to-many in DB; API annotated `@PreAuthorize("hasAuthority('PAYMENT_CONFIRM')")`.
- Permissions resolved **per request from DB** (cheap indexed lookup, ready for cache) — a
  token cannot carry stale authority.
- Fine-grained scoping inside services:
  - STUDENT: `WHERE student.user_id = :me`
  - DRIVER/BUS_SUPERVISOR: passengers only for caller's active trip
  - ACCOUNTING: payment entities only; explicit deny on operational mutations
  - EMPLOYEE: own assignment only
- Every endpoint has an explicit `@PreAuthorize`; anonymous access limited to
  `/api/auth/*` (rate-limited), `/actuator/health`, `/v3/api-docs` (disabled in prod or API-keyed).
- Frontend guards are UX only.

---

## 4. QR Credential Security

- Token: `SecureRandom` 32 bytes → base32/base64url string (≤ 256 bits entropy). Contains **no PII, no sequential id**.
- Storage: only `SHA-256(token)` in `qr_credentials`; raw token returned exactly once to the student (portal + email).
- Lifecycle: `ACTIVE → REVOKED → REPLACED` (rotate on suspicion; revoke on expiry/suspension).
  Revocation immediate — validation re-reads DB every scan.
- Validity bound to subscription status & period, not to a physical bus (bus swaps don't invalidate QR).
- Scan path (server): rate-limit → hash → lookup → authorize scanner → **transaction** →
  lock daily usage → direction checks (morning 1×, evening 1×) → capacity recheck → insert → commit.
- Client receives only minimal detail on denial (reason code + safe message).

---

## 5. Transport & Browser Security

Headers (production): `Strict-Transport-Security` (max-age ≥ 1 yr, includeSubDomains),
`Content-Security-Policy` (default-src 'self'; img-src 'self' data: https://tile.openstreetmap.org …),
`X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: strict-origin-when-cross-origin`,
`Permissions-Policy: geolocation=(self)`, `X-XSS-Protection: 0` (CSP instead).
CORS: explicit origin allow-list, no wildcard, credentials allowed only for allow-listed origins.

---

## 6. Rate Limiting & Abuse Control

| Endpoint class | Limit (per IP, see `RateLimitFilter`) |
|---|---|
| `POST /api/auth/login` | 30/min (+ per-account lockout after 5 failures → 423) |
| `POST /api/auth/register` | 30/hour |
| `POST /api/auth/password/*` | 10/hour |
| `POST /api/boarding/scan` | 120/min |
| `POST /api/gps/*` | 30/min |
| Public/read endpoints | 300/min |

Implementation: in-memory sliding-window keyed bucket (single node) behind a
`RateLimitService` interface → Redis-backed impl later without touching filters.
Exceeding → `429` + `Retry-After` + audit entry.

---

## 7. Data Privacy & PII

- Least privilege per role (§3); students see only themselves.
- PII never in: URLs (use opaque UUIDs), QR payloads, logs (masking filter), error messages.
- Logs: no passwords/tokens/QR secrets/authorization headers; field masking for mobile in non-admin logs.
- Retention (configurable): GPS raw 30 days, boarding 24 months, audit log 5 years (immutable), notifications 90 days, expired subscriptions 3 years. Purge jobs never touch audit/payment history without policy approval.
- Audit log is append-only: no update/delete API, DB role has no UPDATE/DELETE grant on `audit_log` in prod.

---

## 8. Concurrency-Safety Guarantees (data integrity as security)

- Last bus seat: allocation runs in a transaction with `SELECT FOR UPDATE` on the
  route-assignment row → only one of two simultaneous allocations succeeds.
- Duplicate QR: daily-usage row lock + unique constraint → exactly one `SUCCESS`, second gets `QR_ALREADY_USED`.
- Trip double-start / driver double-booking: transition guard + partial unique index.
- Closed trip: rejects new boarding (service guard + status constraint).

---

## 9. Security Test Matrix (must pass in CI)

| Category | Cases |
|---|---|
| Broken access control | student→admin endpoint 403; cross-student IDOR 404; driver scans other trip's passenger denied; accounting tries route edit denied |
| AuthN/AuthZ | expired JWT rejected; tampered signature rejected; disabled user rejected immediately; permission removed → immediate 403 |
| Injection | SQLi payloads in search/list filters return empty/safe results, no 500 with stack; XSS payload in stop name stored escaped and rendered inert |
| Mass assignment | `{"role":"SUPER_ADMIN"}` in student create ignored; `status` cannot be forced `PAID` via payment DTO |
| QR | duplicate scan rejected; concurrent duplicate (2 threads) → 1 success/1 rejected; revoked QR rejected; wrong-route QR rejected; invalid token → generic error; >rate limit → 429 |
| Capacity | concurrent allocations → never exceeds capacity; employee counts toward capacity |
| Trip | start twice rejected; end without start rejected; scan on closed trip rejected; unauthorized GPS post rejected |
| Rate limit | 11th login in a minute → 429; header-spoof bypass fails |
| Transport | CORS preflight from disallowed origin fails; security headers present |

---

## 10. Secrets & Configuration

- All secrets via env (`JWT_SECRET`, `DATABASE_URL/USERNAME/PASSWORD`, `MAIL_*`) — `.env.example` committed, `.env` git-ignored.
- Startup fails fast if `JWT_SECRET` missing/short (<32 chars) outside dev.
- Dev-only defaults clearly marked; production profile refuses weak secrets.
- DB least privilege: app role = DML; migration role = DDL (Flyway).

---

## 11. CI Security Gates

GitHub Actions: `mvn verify` (unit+integration+concurrency tests) → OWASP dependency-check →
`npm audit --audit-level=high` → build → deploy only if all green. SpotBugs/Securitás rules
for hard-coded secrets (`gitleaks`) run on every push.

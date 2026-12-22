> **Superseded for production:** the official deployment is now `docs/ONPREM.md` (university Windows Server + Docker + **MySQL 8** + Caddy at `bus.uec.edu.eg`). This document describes the earlier cloud-trial setup and is kept for reference.

# UTMS — Deployment Guide

Target topology (free-tier friendly):

```
transport.uec.edu.eg          → Vercel        (React SPA, static)
api.transport.uec.edu.eg      → Render/Railway (Spring Boot jar)
Neon PostgreSQL (free tier)   → Flyway migrations on boot, ddl-auto=validate
```

A single-host alternative (`docker compose up --build`) runs the whole stack
locally or on any VPS — see §2.

> Nothing in this document is "fire and forget": every step ends with a
> verification command. Run it; don't assume it.

---

## 1. Environment variables

All configuration is environment-only — copy [`.env.example`](.env.example) and
fill it in. `.env` is **never** committed.

| Variable | Production value | Notes |
|---|---|---|
| `DATABASE_URL` | `jdbc:postgresql://<neon-host>/<db>?sslmode=require` | **Prod branch/database** (never the dev one, §3); direct endpoint for Flyway |
| `DATABASE_USERNAME` / `DATABASE_PASSWORD` | Neon role credentials | least-privilege role, not owner |
| `JWT_SECRET` | ≥32 random bytes (`node -e "console.log(require('crypto').randomBytes(48).toString('base64'))"`) | **must** differ per environment |
| `JWT_ACCESS_EXPIRATION_MS` | `900000` (15 min) | shorter = more refresh calls |
| `JWT_REFRESH_EXPIRATION_DAYS` | `14` | absolute refresh lifetime |
| `CORS_ALLOWED_ORIGINS` | `https://transport.uec.edu.eg` | comma-separated **exact** origins, no trailing slash (partial `*` does not match) |
| `SPRING_PROFILES_ACTIVE` | `prod` | `prod` = no dev seed, strict mail, `ddl-auto=validate` |
| `MAIL_HOST/PORT/USERNAME/PASSWORD/FROM` | university SMTP | empty username ⇒ dev logging mailer |
| `MAIL_SMTP_AUTH` / `MAIL_SMTP_STARTTLS` | `true` / `true` | required by Microsoft 365; FROM must equal the mailbox |
| `TZ` | `Africa/Cairo` | matches DB `connection-init-sql` + Hibernate time zone |
| `SERVER_PORT` | unset (Docker image reads `$PORT`) | native jar: start with `-Dserver.port=$PORT` |
| `APP_BOOTSTRAP_ADMIN_ENABLED` | `true` **first boot only** | + `APP_BOOTSTRAP_ADMIN_EMAIL/PASSWORD` (§4); remove after |
| `VITE_API_BASE_URL` | unset (leave empty) | SPA uses same-origin `/api` → Vercel rewrite (§5) |

Cookies: session/refresh cookies are issued `Secure` by default
(`application.yml`) — only disable (`cookie-secure=false`) for local HTTP.

## 2. Local full stack (Docker)

```bash
cp .env.example .env
docker compose up --build
# db (postgres:16) → backend :8080 → frontend :5173 (nginx, /api proxied)
curl -s http://localhost:8080/actuator/health     # {"status":"UP"}
# SPA: http://localhost:5173 — dev accounts in README (dev profile seeds on boot)
```

Compose builds `docker/backend.Dockerfile` (multi-stage Maven → JRE, non-root)
and `docker/frontend.Dockerfile` (multi-stage npm → nginx). To verify images
after changes: `docker compose build && docker compose up -d && docker compose ps`.

## 3. Database (Neon)

1. **New/clean home for production.** The dev database contains seed accounts
   with published passwords — production must NEVER point at it. Either create
   a separate Neon project, or branch the current one (`Branches → New branch`,
   e.g. `prod`) and use the branch's connection string. A fresh branch is
   empty: Flyway migrates V1…Vn on first backend boot (§4 step 3).
2. Create a least-privilege role for the app (schema rights on the prod
   database; keep the owner credentials out of the app env).
3. Connection strings:
   - **Pooled** (pgbouncer, runtime traffic): use for the app if you switch to
     the JDBC **pooled** endpoint.
   - **Direct** (no pooling): required for DDL-ish work — Flyway migrations run
     on app boot, so point `DATABASE_URL` at the direct endpoint
     (`?sslmode=require`) unless you know your pooler supports prepared
     statements the way Flyway needs.
4. First deploy: start the backend once; Flyway applies
   `backend/src/main/resources/db/migration/V*.sql` and the app boots with
   `ddl-auto=validate`. Check logs for `Successfully applied` + `Schema .* is
   up to date`.
5. Free tier has **no PITR** → schedule [`database/export.sh`](database/README.md)
   externally (cron / scheduled GitHub Actions).

Never edit an applied migration — add `V<n>__next_change.sql`.

## 4. Backend (Render / Railway)

Recommended: Docker (reproducible, `$PORT` handled inside the image).

1. New Web Service → **Docker**, repo root, settings:
   - **Dockerfile Path:** `docker/backend.Dockerfile` (context = repo root)
   - **Health check path:** `/actuator/health`
   - Environment: §1 table with `SPRING_PROFILES_ACTIVE=prod`,
     plus first-boot only: `APP_BOOTSTRAP_ADMIN_ENABLED=true`,
     `APP_BOOTSTRAP_ADMIN_EMAIL=admin@uec.edu.eg`,
     `APP_BOOTSTRAP_ADMIN_PASSWORD=<strong-password>`.
2. First boot: logs show Flyway `Successfully applied`, then
   `BOOTSTRAP ADMIN created: admin@uec.edu.eg`. Login works immediately.
3. **Immediately after:** remove the three `APP_BOOTSTRAP_ADMIN_*` vars,
   redeploy/restart, and change the admin password on first login. Never leave
   bootstrap credentials in the environment.
4. Health: `curl -s https://api.transport.uec.edu.eg/actuator/health` → `UP`.
5. Swagger (keep reachable only if you accept the exposure; restrict by IP or
   disable in prod if not needed): `/swagger-ui.html`, spec `/v3/api-docs`.
6. Cold starts on free tiers: set a ping job on `/actuator/health` or accept
   the first-request delay.

Native-jar alternative (no Docker): **Root Directory:** `backend`,
**Build:** `mvn -B -DskipTests package`,
**Start:** `java -Dserver.port=$PORT -jar target/utms-backend-*.jar`
(the `$PORT` flag is required — plain `java -jar` always binds 8080).
Set `JAVA_VERSION=21` if the host defaults older.

Railway is identical apart from `$PORT` handling (Docker image already reads it).

### Capacity notes (tested reasoning for ~2000 students)

Total users don't matter — concurrent peaks do. Measured by design + tests:

| Peak | Behavior |
|---|---|
| Boarding rush (dozens of simultaneous scans) | Each scan holds a pessimistic lock on its trip row; concurrent scans serialize per trip (proven by the 8-thread test). Expect sub-second scans, worst case a few seconds at one crowded door. The unique-DB-guard makes double-boarding impossible even in a race. |
| GPS pings (a bus every ~10s) | A few writes/sec — trivial for Postgres. History pruned daily (30d retention). |
| Morning login rush behind campus NAT | Rate limits are per-IP and intentionally generous (login 30/min, register 30/hour); brute force is stopped by the per-account lockout, not the IP bucket. |
| Reports over a full year (~700k boarding rows) | Aggregations run on indexed columns (`trips(trip_date, status)`); expect well under a second. |

Free-tier realities (Render/Neon): the first request after idle sleeps takes
10–60s (cold start) — users **will** feel this on quiet mornings. Fix with a
paid instance or an uptime ping on `/actuator/health`. Data volume itself is
tiny (KBs per student); the Hikari pool (10) is plenty at this scale.

What was NOT done: a formal load test (k6/Gatling). Recommended before
announcing to all students: replay a morning rush (login → dashboard → scan)
at 5–10x expected concurrency and watch p95 latency + error rate.

## 5. Frontend (Vercel)

1. Import repo → **Root Directory:** `frontend`, **Framework:** Vite,
   **Build:** `npm run build`, **Output:** `dist`.
2. No API env needed: the SPA calls same-origin `/api`, and
   [`frontend/vercel.json`](frontend/vercel.json) rewrites `/api/*` to the API
   host — **replace `API_HOST`** (e.g. `api.transport.uec.edu.eg`) before the
   first deploy, or the proxy targets a placeholder. (Alternative: set
   `VITE_API_BASE_URL=https://<api-host>` at build time and drop the rewrite —
   but then the refresh cookie becomes third-party and needs `SameSite=None`;
   the rewrite keeps cookies first-party.)
3. Smoke test:
   ```bash
   curl -sI https://transport.uec.edu.eg/            # 200, HTML shell
   curl -s  https://transport.uec.edu.eg/api/settings # 200 envelope from Render
   ```

Note: Vercel preview deployments reuse the committed rewrite, so previews
talk to the **production** API — fine for UI checks, never load-test through
them.

Cloudflare Pages alternative: same build/output; add a `_redirects` rule
`/api/* <api-origin>/:splat 200` (or a Worker) instead of `vercel.json`.

## 6. Domains, HTTPS, CORS

| Host | Target | TLS |
|---|---|---|
| `transport.uec.edu.eg` | Vercel project | automatic (Vercel ACME) |
| `api.transport.uec.edu.eg` | Render service | automatic (Render ACME) |

- DNS: `CNAME transport → *.vercel.app`, `CNAME api → *.onrender.com`
  (or the provider's apex guidance), then attach the custom domains in each
  console.
- CORS: `CORS_ALLOWED_ORIGINS=https://transport.uec.edu.eg` on the backend —
  exact origin, no `*` (the API also relies on being unreachable cross-origin
  otherwise). Verify:
  ```bash
  curl -sI -X OPTIONS https://api.transport.uec.edu.eg/api/auth/login \
    -H "Origin: https://transport.uec.edu.eg" -H "Access-Control-Request-Method: POST"
  # expect access-control-allow-* headers; a wrong Origin gets none
  ```
- Cookies: the SPA calls `/api/*` on its own origin (§5 rewrite), so the
  refresh cookie (`utms_rt`, path `/api/auth`) is always first-party;
  `transport.uec.edu.eg` and `api.transport.uec.edu.eg` are also same-site
  (registrable domain `uec.edu.eg`), so the default `SameSite=Lax` is correct
  and `Secure` holds over HTTPS. No `SameSite=None` needed.

## 7. Email

- `MAIL_HOST/PORT/USERNAME/PASSWORD/FROM` = university SMTP;
  `prod` profile enforces `mail.smtp.auth` + `starttls`.
- Microsoft 365 recipe: `MAIL_HOST=smtp.office365.com`, `MAIL_PORT=587`,
  `MAIL_SMTP_AUTH=true`, `MAIL_SMTP_STARTTLS=true`, username = full mailbox,
  `MAIL_FROM` = **the same mailbox** (foreign senders are rejected), SMTP AUTH
  enabled for the mailbox, App Password if MFA is on.
- Dev profile with empty username logs emails instead of sending
  (`[EMAIL-LOG]` lines) — never use in production.
- Verify with a password-reset request: response is always 2xx for unknown
  emails (no enumeration); confirm receipt in the real inbox.

## 8. CI/CD

- [`.github/workflows/ci.yml`](.github/workflows/ci.yml): on push/PR →
  backend `mvn -B verify` (embedded PostgreSQL, no services), frontend
  `npm ci` + `npm run build`. The `npm audit` step is informational
  (continue-on-error): the known high/moderate findings need breaking majors
  and are unreachable in the shipped bundle — see the step comment + ROADMAP
  Phase 5. **Nothing deploys if the build or tests fail.**
- Deploy wiring (Phase 1 is build/test only):
  - Render: enable "Continuous Deployment" on `main` (build+start commands §4),
    which effectively gates deploys on a green build; add a manual
    "Deploy only if CI passed" step or a render-deploy GH Action gated on
    `needs: [backend, frontend]` if you want the strict two-stage pipeline.
  - Vercel: Git integration with "Build and Development Override" from §5;
    ignore builds that fail typecheck (Vercel fails on non-zero `npm run build`).

## 9. Backup & restore

Backup (daily, external schedule — DATABASE.md §6):

```bash
DATABASE_URL="jdbc:postgresql://..." ./database/export.sh /backups
# → /backups/utms-critical-YYYYmmdd-HHMMSS.dump (identity, RBAC, subscriptions,
#   payments, trips, boarding, audit, settings); keeps newest 30
```

Restore drill (test quarterly — restoring under load is not the time to learn
the procedure):

```bash
# 1) put the app in read-only/maintenance mode (stop the Render service)
# 2) restore
pg_restore --clean --if-exists --no-owner \
  -d "jdbc-stripped-postgresql-url" backups/utms-critical-YYYYmmdd-HHMMSS.dump
#    (use the postgresql:// form of DATABASE_URL, jdbc: prefix removed)
# 3) schema consistency: Flyway must report "up to date"
# 4) start the app; verify:
curl -s https://api.transport.uec.edu.eg/actuator/health   # UP
# 5) spot-check an audit page + a known subscription in the UI
```

Note: schema lives in migrations, data in the dump — a dump restored onto a
newer schema (or vice versa) must still satisfy `ddl-auto=validate`; restore
into a database whose Flyway history matches the deployed app version.

## 10. Rollback

- **App:** Render → previous deploy (instant); Vercel → previous deployment.
- **Schema:** never edit applied migrations; roll back by deploying the
  previous app version (older Flyway history) together with a DB restore only
  if a destructive migration shipped — keep migrations expand/contract-safe
  (`ADD` first, `DROP` in a later release) so app rollback alone suffices.
- **Env changes:** keep `.env` history out of git but store values in your
  password manager / GH Secrets.

## 11. Post-deploy verification checklist

```bash
curl -s  https://api.transport.uec.edu.eg/actuator/health        # {"status":"UP"}
curl -s  https://api.transport.uec.edu.eg/v3/api-docs | head -c 200
curl -s  -X POST https://api.transport.uec.edu.eg/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"<admin>","password":"<strong-password>"}'        # 200 + utms_rt cookie
curl -sI https://transport.uec.edu.eg/                           # SPA shell
```

Then in the UI: login as the bootstrap admin, **change its password**,
remove the bootstrap env vars, open `/audit` as admin, create the real
accounts (or let students self-register), and confirm one successful payment
confirmation writes an audit row. Production seeding is explicit — there are
no demo accounts; the bootstrap runner skips itself once any user exists.

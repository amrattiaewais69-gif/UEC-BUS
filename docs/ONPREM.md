# UTMS — On-Prem Production (Windows Server, university datacenter)

Topology: one Windows Server runs everything in Docker (Linux containers);
the database is a local MySQL 8. Public traffic enters through Caddy, which
issues and renews Let's Encrypt HTTPS automatically.

```
Internet ──https──▶ bus.uec.edu.eg:443 ──▶ Caddy ──▶ frontend (nginx:80)
                                                      ├── SPA static files
                                                      └── /api/* ──▶ backend:8080 ──▶ db (mysql:3306)
```

Nothing below is "fire and forget": every step ends with a verification.

---

## 0. Prerequisites (IT)

- Windows Server 2019+, 4 vCPU / 8 GB RAM minimum (2/4 works for the pilot),
  50 GB free disk.
- **Docker Desktop** installed, **Linux containers** mode.
- Firewall: inbound TCP **80 + 443** open to the world (443 alone is not
  enough — ACME HTTP challenge + redirect need port 80).
- DNS: `bus.uec.edu.eg` → **A record** to the server's public IP.
- Campus SMTP relay address for `MAIL_HOST` (or Microsoft 365 mailbox +
  SMTP AUTH; campus networks can usually reach `smtp.office365.com:587`,
  unlike locked-down PaaS egress).

## 1. Install

```powershell
cd C:\UTMS
git clone https://github.com/amrattiaewais69-gif/UTMS.git .
copy .env.prod.example .env.prod
# generate secrets (run each, paste into .env.prod):
[Convert]::ToBase64String([System.Security.Cryptography.RandomNumberGenerator]::GetBytes(24))  # MYSQL_PASSWORD
[Convert]::ToBase64String([System.Security.Cryptography.RandomNumberGenerator]::GetBytes(48))  # JWT_SECRET
```

Fill `.env.prod`: mail relay from IT, bootstrap admin email + strong
password (`APP_BOOTSTRAP_ADMIN_ENABLED=true` for the first boot only).

Validate the stack definition before the first start (catches typos in
compose/env without starting anything):

```powershell
docker compose -f docker-compose.prod.yml --env-file .env.prod config --quiet && echo OK
```

## 2. First boot

```powershell
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build
docker compose -f docker-compose.prod.yml logs -f backend   # watch it
```

Expect: Hibernate creates the MySQL schema, then
`BOOTSTRAP ADMIN created: admin@uec.edu.eg`. Caddy fetches the certificate
on the first HTTPS request (needs DNS already pointing here).

Verify (from any machine):

```powershell
curl -s https://bus.uec.edu.eg/api/actuator/health   # {"status":"UP",...}
```

`https://bus.uec.edu.eg/api/settings` → 401 envelope (backend reachable
through the proxy), and the login page loads.

## 3. Lock down (immediately after first login)

1. Login as the bootstrap admin → **Change password** (user menu).
2. In `.env.prod`: set `APP_BOOTSTRAP_ADMIN_ENABLED=false` and delete the
   bootstrap email/password lines.
3. `docker compose -f docker-compose.prod.yml --env-file .env.prod up -d`
   (recreates backend only) and confirm login still works.

## 4. Nightly backups

```powershell
schtasks /create /tn "UTMS Nightly Backup" `
  /tr "powershell -NoProfile -File 'C:\UTMS\database\backup-onprem.ps1'" `
  /sc daily /st 03:00
```

Dumps land in `C:\UTMS\backups\utms-full-*.sql` (newest 30 kept).
Spot-check monthly: restore one into a scratch container and boot the app
against it (DATABASE.md restore procedure).

## 5. Updates (every release)

```powershell
cd C:\UTMS
git pull
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build
docker compose -f docker-compose.prod.yml logs --tail=30 backend
```

Hibernate updates the MySQL schema from the entities on boot. Rollback =
`git checkout <last-good>`, rebuild, start.

## 6. Troubleshooting

- `docker compose -f docker-compose.prod.yml ps` — all four `running`.
- `... logs --tail=50 backend|caddy|db` — startup, ACME, MySQL errors.
- Certificate not issued: DNS not pointing here yet, or port 80 blocked
  (Caddy logs say `challenge failed`).
- Slow first morning request: normal JVM warm-up, seconds — not the
  minutes-long sleep/wake cycle of free PaaS tiers.

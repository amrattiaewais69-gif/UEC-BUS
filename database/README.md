# database/ — backup scripts (MySQL 8)

| File | Purpose |
|---|---|
| `backup-onprem.ps1` | Nightly full MySQL backup (`mysqldump` inside the `db` container) to timestamped `.sql` archives, newest 30 kept. See `docs/ONPREM.md` §4. |

## Backup (on-prem Windows Server)

```powershell
schtasks /create /tn "UTMS Nightly Backup" `
  /tr "powershell -NoProfile -File 'C:\UTMS\database\backup-onprem.ps1'" `
  /sc daily /st 03:00
```

Dumps land in `C:\UTMS\backups\utms-full-*.sql`.

## Restore (short version)

```powershell
docker compose -f docker-compose.prod.yml exec -T db mysql -uutms_app -p"MYSQL_PASSWORD" utms < .\backups\utms-full-YYYYMMDD-HHMMSS.sql
```

## Schema

The MySQL schema is managed by Hibernate from the JPA entities
(`ddl-auto=update`) and is created automatically on first application start.
The old PostgreSQL Flyway scripts are kept only for the legacy
embedded-PostgreSQL test suites under
`backend/src/test/resources/db/migration/` — they are not part of the
production application.

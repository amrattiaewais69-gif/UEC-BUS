# UTMS — Assumptions & Resolved Ambiguities

The specification was analyzed before coding. Contradictions or gaps found, and the
default decision taken for each. **Nothing here was silently decided** — review and
override if the university policy differs.

## A. Business rules

1. **Manual payment only (Phase 1–2).** No online gateway. Accounting marks `PAID` with
   verifier, amount, reference, timestamp — per spec §13. (Assumption: amount is entered
   manually because fees vary by faculty/period; a `subscription_fee` setting provides the
   default.)
2. **QR validity = subscription, not bus.** Bus/driver changes never regenerate QR (§50).
   QR expires with subscription end date (plus configurable grace hours, default 0).
3. **Morning/evening = trip direction, not clock time.** Anti-fraud check uses
   `trip.direction` (server-derived). A "morning" attempt means any trip with direction
   `MORNING_TO_UNIVERSITY` on that service date — so a late student cannot board a second
   morning bus, and the return trip is independently usable.
4. **Service date = Africa/Cairo calendar day** of the trip, not UTC — a 00:30 trip belongs
   to the next Cairo day.
5. **Employee riders** count toward capacity but need no QR/subscription; they are recorded
   by manual `EMPLOYEE BOARDING` search and limited to 1 boarding per trip (same trip row
   uniqueness). (Assumption: employees may ride both morning and return trips like students;
   enforceable later via a per-direction employee usage rule if policy requires.)
6. **Waiting list default = FIFO** by requested time with optional priority; manager can
   always override manually (§15). Auto-allocation triggers: payment confirmed, seat freed,
   capacity increased, new bus assigned.
7. **No-show:** configurable threshold (default 3 consecutive) → flag + warning; automatic
   suspension only if `no_show.auto_suspend=true` (default **false** — never cancel silently, §49).
8. **Allocation on payment (Phase 2):** Phase 1 ends with `PAID` + manager-assigned
   bus/pickup; the automatic engine lands in Phase 2 as specified in §97.
9. **Trip close semantics:** morning trip closes via `ARRIVED_AT_UNIVERSITY`, return via
   `END_RETURN_TRIP`; both map to terminal `COMPLETED` with distinct event codes for reports.
10. **Custom pickup requests** become `PENDING_TRANSPORT_REVIEW`; approval can convert them
    into a new stop on the route or assign an existing nearby stop (§9).
11. **Capacity** = students + employees on that bus for the trip/period; enforced in the
    allocation transaction under row lock (§21, §60).
12. **Routing directions:** routes are stored with a `direction` (morning/return/
    bidirectional). Example routes in §7 are morning; return trips reference the same route
    with `direction=RETURN_FROM_UNIVERSITY` on the trip row (route itself stays
    BIDIRECTIONAL where both are used).

## B. Technical decisions

13. **Modular monolith** (not microservices) — free-tier friendly; modules isolated by
    package + service interfaces so any module can be extracted later.
14. **Access token in memory + HttpOnly refresh cookie** instead of localStorage JWT (§76):
    XSS cannot exfiltrate a long-lived credential; refresh rotation detects theft.
    Cookie is `SameSite=Lax` same-site (dev proxy) and `SameSite=None; Secure` when the
    frontend and API live on different domains.
15. **Permissions re-read from DB per request** — slight cost, immediate revocation; a cache
    can be added without changing the authorization model.
16. **Rate limiting is in-process** (single free-tier instance). `RateLimitService`
    interface leaves room for Redis when scaling out.
17. **Tests run on embedded PostgreSQL (zonky)** in the JVM — no Docker or local PG
    required, and tests exercise the real Flyway schema (`ddl-auto=validate`) exactly as
    production does. Production: `ddl-auto=validate` + Flyway only.
18. **BCrypt** (Spring `DelegatingPasswordEncoder`, `{bcrypt}`) for password hashing;
    `{argon2}` ids accepted for future migration.
19. **Leaflet + OpenStreetMap** only — no Google Maps, no API keys (§3).
20. **Email:** `EmailService` interface; dev profile logs the mail instead of sending;
    prod profile uses SMTP env vars. Templates are plain HTML with i18n placeholders.
21. **Timezone:** server, DB, and defaults are `Africa/Cairo`; clients receive ISO-8601
    with offset and must not shift times locally (§59).
22. **UUID primary keys** for all business tables; `bigint` for append-only logs
    (audit, GPS points) to keep indexes compact.
23. **PDF export deferred; CSV export ships in Phase 4.** Excel via CSV opens natively
    (avoids paid libs).
24. **Offline scanning:** architecture only in Phase 4/5 (PWA + encrypted queue design);
    never offline acceptance (§62).
25. **MFA/SSO:** interfaces reserved, not implemented in Phase 1 (§77, §5).
26. **Student photos:** not collected in Phase 1 (privacy); boarding screen fields defined
    so a photo URL can be added when university policy approves (§81).
27. **Free-tier hosting picks:** frontend = Vercel, backend = Render, DB = Neon (all
    swappable; DEPLOYMENT.md covers alternatives Railway/Fly/Cloudflare Pages).

## C. Specification tensions found

28. §7 lists one-way route examples while §22 requires trip directions → resolved by
    putting direction on **trip** and allowing BIDIRECTIONAL routes (see 12).
29. §16 says QR per ACTIVE subscription while §50 forbids regeneration on bus change →
    QR keyed to subscription, bus only consulted at scan time for route match.
30. §17 "one scan per morning/evening" vs §18 "check student/subscription/date/trip/
    direction" → implemented exactly as §18: usage row keyed (student, service_date) with
    per-direction flags and trip binding.
31. §39 wants DB-level capacity constraints but cross-table counts can't be CHECK →
    documented as row-lock + unique boarding constraints + invariant tests (SECURITY §8).
32. Spec asks for `PickupPoint` **and** `RouteStop` entities → single entity
    `route_stops` (a pickup point IS a route stop); modeled once, named both ways in docs.

# UTMS — Diagrams

Companion diagrams to [`ARCHITECTURE.md`](../ARCHITECTURE.md) /
[`DATABASE.md`](../DATABASE.md). All relationships are taken from
`backend/src/main/resources/db/migration/V1__init_phase1.sql`.

## 1. Entity–relationship (identity & access)

```mermaid
erDiagram
    users ||--o{ user_roles : "member of"
    roles ||--o{ user_roles : "granted to"
    roles ||--o{ role_permissions : "includes"
    permissions ||--o{ role_permissions : "granted via"
    users ||--o{ refresh_tokens : "session families"
    users ||--o{ password_resets : "reset requests"

    users {
        uuid id PK
        varchar email UK
        varchar display_name
        bool enabled
        int failed_attempts
        timestamptz locked_until
    }
    roles {
        varchar code PK
        varchar name
    }
    permissions {
        varchar code PK
    }
```

## 2. Entity–relationship (directory, fleet, routing)

```mermaid
erDiagram
    faculties ||--o{ students : "enrolled in"
    departments ||--o{ employees : "work in"
    users ||--o| students : "profile"
    users ||--o| employees : "profile"
    users ||--o| drivers : "profile"
    drivers ||--o{ buses : "drives"
    drivers ||--o{ buses : "backs up"
    routes ||--o{ route_stops : "has"
    routes ||--o{ route_assignments : "served by"
    buses ||--o{ route_assignments : "assigned to"
    drivers ||--o{ route_assignments : "drives"
    subscription_periods ||--o{ route_assignments : "valid during"
    routes ||--o{ trips : "run on"
    buses ||--o{ trips : "used for"
    drivers ||--o{ trips : "operates"
    buses ||--o| bus_locations : "last known position"
    trips ||--o{ trip_gps_points : "breadcrumb trail"
```

## 3. Entity–relationship (subscriptions, boarding, audit)

```mermaid
erDiagram
    students ||--o{ subscription_applications : "submits"
    subscription_periods ||--o{ subscription_applications : "for"
    routes ||--o{ subscription_applications : "requests"
    students ||--o{ subscriptions : "holds"
    subscription_periods ||--o{ subscriptions : "valid in"
    routes ||--o{ subscriptions : "on"
    route_stops ||--o{ subscriptions : "picked up at"
    buses ||--o{ subscriptions : "seats on"
    subscriptions ||--o| payments : "paid by (1:1, UNIQUE)"
    subscriptions ||--o{ qr_credentials : "credentials for"
    subscriptions ||--o{ waiting_list_entries : "queued as"
    students ||--o{ waiting_list_entries : "waits in"
    trips ||--o{ boarding_records : "boarded during"
    qr_credentials ||--o{ boarding_records : "scanned"
    students ||--o{ daily_usage : "usage row"
    trips ||--o{ no_show_flags : "flagged on"
    users ||--o{ audit_logs : "acts (actor, no FK)"

    subscriptions {
        varchar status "PENDING_PAYMENT…EXPIRED"
    }
    payments {
        varchar status "UNVERIFIED|PAID|REJECTED|REFUNDED"
    }
```

## 4. Authentication & refresh rotation

Access token lives **in frontend memory only**; refresh token is an **HttpOnly
cookie** (`utms_rt`, path `/api/auth`) that rotates on every use.

```mermaid
sequenceDiagram
    participant B as Browser (SPA)
    participant A as API /api/auth
    participant D as PostgreSQL

    B->>A: POST /api/auth/login {email, password}
    A->>D: find user (LOWER(email)), check lockout
    A-->>B: 200 {accessToken, expiresIn, user} + Set-Cookie utms_rt (HttpOnly)
    Note over B: access token kept in memory,<br/>never in localStorage
    B->>A: POST /api/auth/refresh + Cookie utms_rt + X-Requested-With
    A->>D: validate hash, check family not revoked
    A-->>B: 200 new accessToken + rotated utms_rt (old value dead)
    Note over A,D: replay of an old cookie ⇒ family revoked + audit TOKEN_REUSE
    B->>A: POST /api/auth/logout (X-Requested-With)
    A-->>B: 204, cookie cleared, family revoked
```

Every authenticated request carries `Authorization: Bearer <accessToken>`;
permissions are **re-read from the database per request** — role revocation
takes effect on the very next call.

## 5. Payment confirmation → subscription activation

```mermaid
stateDiagram-v2
    [*] --> PENDING_PAYMENT : application approved
    PENDING_PAYMENT --> PAYMENT_PENDING_VERIFICATION : manual hold (PUT status)
    PENDING_PAYMENT --> PAID : POST /payments/{id}/confirm
    PAYMENT_PENDING_VERIFICATION --> PAID : POST /payments/{id}/confirm
    PAID --> ACTIVE : assign bus + activate
    ACTIVE --> EXPIRED : period end
    PENDING_PAYMENT --> CANCELLED : student cancels
    PAID --> CANCELLED
    ACTIVE --> CANCELLED
    ACTIVE --> SUSPENDED
    SUSPENDED --> PAID
    SUSPENDED --> ACTIVE
    WAITING_LIST --> PAID : allocated seat
    CANCELLED --> [*]
    EXPIRED --> CANCELLED
```

Illegal transitions → `409 INVALID_STATE_TRANSITION` (server-enforced map in
`SubscriptionService.TRANSITIONS`); the payment path is additionally guarded
(only `UNVERIFIED` payments can be confirmed/rejected).

## 6. Request pipeline (single pass)

```mermaid
flowchart TD
    R[HTTP request] --> RID[assign X-Request-Id / traceId]
    RID --> CORS[CORS allow-list]
    CORS --> RL[rate limiter: per-IP bucket]
    RL -->|over budget| L429[429 RATE_LIMITED]
    RL --> AUTH{authenticated?}
    AUTH -->|no| 401[401 UNAUTHENTICATED]
    AUTH -->|Bearer in memory / refresh cookie| PERM["@PreAuthorize:<br/>permissions re-read from DB"]
    PERM -->|missing| 403[403 FORBIDDEN]
    PERM --> CTRL[controller → service → repository]
    CTRL --> AUDIT[audit_logs append for state changes]
    AUDIT --> ENV["envelope {success,data,code,…}"]
    ENV --> ERR[GlobalExceptionHandler<br/>maps ApiException → envelope]
```

## 7. Module map

```mermaid
flowchart LR
    subgraph http [HTTP layer]
        SEC[SecurityConfig / filters] --> CTL[Controllers]
        CTL --> GH[GlobalExceptionHandler]
    end
    subgraph modules [Domain modules]
        ID[identity] --> SEC
        DIR[directory] --> CTL
        FLEET[fleet] --> CTL
        RT[routing] --> CTL
        SUB[subscription] --> CTL
        AUD[common: audit / settings / error] --> CTL
    end
    CTL --> REPO[(PostgreSQL via Flyway)]
```

Package root: `edu.uec.utms.{identity,directory,fleet,routing,subscription,security,platform,notify,common}`
— see [`ARCHITECTURE.md`](../ARCHITECTURE.md) §3.

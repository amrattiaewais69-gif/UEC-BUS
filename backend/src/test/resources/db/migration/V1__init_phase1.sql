-- ============================================================================
-- UTMS initial schema (Phase 1) — PostgreSQL 16 / Neon
-- Conventions: uuid PKs, timestamptz (Africa/Cairo via server/JVM), soft delete
-- via active flags, varchar enums + CHECK constraints, append-only logs.
-- ============================================================================

-- ---------------------------------------------------------------- identity --
CREATE TABLE users (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    email           varchar(255) NOT NULL,
    password_hash   varchar(255),
    display_name    varchar(255) NOT NULL,
    enabled         boolean NOT NULL DEFAULT TRUE,
    failed_attempts integer NOT NULL DEFAULT 0,
    locked_until    timestamptz,
    email_verified  boolean NOT NULL DEFAULT FALSE,
    active          boolean NOT NULL DEFAULT TRUE,
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now(),
    version         bigint NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_users_email ON users (lower(email));

CREATE TABLE roles (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name        varchar(64) NOT NULL UNIQUE,
    description varchar(255)
);

CREATE TABLE permissions (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code        varchar(64) NOT NULL UNIQUE,
    description varchar(255)
);

CREATE TABLE user_roles (
    user_id uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role_id uuid NOT NULL REFERENCES roles (id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, role_id)
);
CREATE INDEX idx_user_roles_role ON user_roles (role_id);

CREATE TABLE role_permissions (
    role_id       uuid NOT NULL REFERENCES roles (id) ON DELETE CASCADE,
    permission_id uuid NOT NULL REFERENCES permissions (id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, permission_id)
);
CREATE INDEX idx_role_permissions_permission ON role_permissions (permission_id);

CREATE TABLE refresh_tokens (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash  varchar(64) NOT NULL UNIQUE,
    family_id   uuid NOT NULL,
    expires_at  timestamptz NOT NULL,
    revoked_at  timestamptz,
    created_ip  varchar(64),
    user_agent  varchar(512),
    created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_tokens_family ON refresh_tokens (family_id);

CREATE TABLE password_resets (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash  varchar(64) NOT NULL UNIQUE,
    expires_at  timestamptz NOT NULL,
    used_at     timestamptz,
    created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_password_resets_user ON password_resets (user_id);

-- -------------------------------------------------------------- directory --
CREATE TABLE faculties (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code       varchar(32) NOT NULL UNIQUE,
    name       varchar(255) NOT NULL,
    active     boolean NOT NULL DEFAULT TRUE,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version    bigint NOT NULL DEFAULT 0
);

CREATE TABLE departments (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code       varchar(32) NOT NULL UNIQUE,
    name       varchar(255) NOT NULL,
    active     boolean NOT NULL DEFAULT TRUE,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version    bigint NOT NULL DEFAULT 0
);

CREATE TABLE students (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id            uuid UNIQUE REFERENCES users (id),
    student_number     varchar(32) NOT NULL UNIQUE,
    full_name          varchar(255) NOT NULL,
    faculty_id         uuid NOT NULL REFERENCES faculties (id),
    mobile             varchar(32),
    email              varchar(255) NOT NULL UNIQUE,
    active             boolean NOT NULL DEFAULT TRUE,
    no_show_count      integer NOT NULL DEFAULT 0,
    consecutive_no_shows integer NOT NULL DEFAULT 0,
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    version            bigint NOT NULL DEFAULT 0
);
CREATE INDEX idx_students_faculty ON students (faculty_id);
CREATE INDEX idx_students_name_trgm ON students USING gin (to_tsvector('simple', full_name));

CREATE TABLE employees (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id            uuid UNIQUE REFERENCES users (id),
    employee_number    varchar(32) NOT NULL UNIQUE,
    full_name          varchar(255) NOT NULL,
    department_id      uuid NOT NULL REFERENCES departments (id),
    mobile             varchar(32),
    email              varchar(255) NOT NULL UNIQUE,
    transport_eligible boolean NOT NULL DEFAULT FALSE,
    active             boolean NOT NULL DEFAULT TRUE,
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    version            bigint NOT NULL DEFAULT 0
);
CREATE INDEX idx_employees_department ON employees (department_id);

CREATE TABLE drivers (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id        uuid UNIQUE REFERENCES users (id),
    driver_number  varchar(32) NOT NULL UNIQUE,
    full_name      varchar(255) NOT NULL,
    license_number varchar(64),
    mobile         varchar(32),
    email          varchar(255) UNIQUE,
    active         boolean NOT NULL DEFAULT TRUE,
    created_at     timestamptz NOT NULL DEFAULT now(),
    updated_at     timestamptz NOT NULL DEFAULT now(),
    version        bigint NOT NULL DEFAULT 0
);

-- ------------------------------------------------------------------ fleet --
CREATE TABLE buses (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    bus_number       varchar(32) NOT NULL UNIQUE,
    plate_number     varchar(32),
    capacity         integer NOT NULL CHECK (capacity > 0 AND capacity <= 200),
    status           varchar(32) NOT NULL DEFAULT 'AVAILABLE'
                     CHECK (status IN ('AVAILABLE','ASSIGNED','ON_TRIP','MAINTENANCE','OUT_OF_SERVICE')),
    driver_id        uuid REFERENCES drivers (id),
    backup_driver_id uuid REFERENCES drivers (id),
    gps_device_id    varchar(64),
    active           boolean NOT NULL DEFAULT TRUE,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    version          bigint NOT NULL DEFAULT 0
);
CREATE INDEX idx_buses_status ON buses (status);

-- ---------------------------------------------------------------- routing --
CREATE TABLE routes (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    route_code       varchar(32) NOT NULL UNIQUE,
    route_name       varchar(128) NOT NULL,
    description      varchar(512),
    origin           varchar(255) NOT NULL,
    destination      varchar(255) NOT NULL,
    arrival_time     time NOT NULL,
    duration_minutes integer NOT NULL CHECK (duration_minutes > 0),
    direction        varchar(32) NOT NULL DEFAULT 'BIDIRECTIONAL'
                     CHECK (direction IN ('MORNING_TO_UNIVERSITY','RETURN_FROM_UNIVERSITY','BIDIRECTIONAL')),
    active           boolean NOT NULL DEFAULT TRUE,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    version          bigint NOT NULL DEFAULT 0
);

CREATE TABLE route_stops (
    id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    route_id             uuid NOT NULL REFERENCES routes (id),
    stop_name            varchar(128) NOT NULL,
    address              varchar(255),
    latitude             numeric(9,6) CHECK (latitude BETWEEN -90 AND 90),
    longitude            numeric(9,6) CHECK (longitude BETWEEN -180 AND 180),
    sequence             integer NOT NULL CHECK (sequence > 0),
    expected_pickup_time time,
    active               boolean NOT NULL DEFAULT TRUE,
    created_at           timestamptz NOT NULL DEFAULT now(),
    updated_at           timestamptz NOT NULL DEFAULT now(),
    version              bigint NOT NULL DEFAULT 0,
    UNIQUE (route_id, sequence)
);
CREATE INDEX idx_route_stops_route ON route_stops (route_id, sequence);

-- ------------------------------------------------------ trips (Phase 2 schema ready) --
CREATE TABLE trips (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    route_id         uuid NOT NULL REFERENCES routes (id),
    bus_id           uuid NOT NULL REFERENCES buses (id),
    driver_id        uuid REFERENCES drivers (id),
    trip_date        date NOT NULL,
    direction        varchar(32) NOT NULL
                     CHECK (direction IN ('MORNING_TO_UNIVERSITY','RETURN_FROM_UNIVERSITY')),
    scheduled_start  timestamptz NOT NULL,
    actual_start     timestamptz,
    actual_end       timestamptz,
    status           varchar(32) NOT NULL DEFAULT 'SCHEDULED'
                     CHECK (status IN ('SCHEDULED','BOARDING','IN_PROGRESS','ARRIVED','COMPLETED','CANCELLED')),
    cancel_reason    varchar(32),
    cancel_note      varchar(512),
    passenger_count  integer NOT NULL DEFAULT 0,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    version          bigint NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_trips_schedule ON trips (route_id, trip_date, direction, scheduled_start);
CREATE UNIQUE INDEX uq_trips_active_driver ON trips (driver_id)
    WHERE status IN ('BOARDING','IN_PROGRESS');
CREATE UNIQUE INDEX uq_trips_active_bus_direction ON trips (bus_id, trip_date, direction)
    WHERE status IN ('BOARDING','IN_PROGRESS','ARRIVED');
CREATE INDEX idx_trips_date_status ON trips (trip_date, status);
CREATE INDEX idx_trips_driver_date ON trips (driver_id, trip_date);
CREATE INDEX idx_trips_bus_date ON trips (bus_id, trip_date);

CREATE TABLE trip_passengers (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    trip_id        uuid NOT NULL REFERENCES trips (id) ON DELETE CASCADE,
    passenger_type varchar(16) NOT NULL CHECK (passenger_type IN ('STUDENT','EMPLOYEE')),
    student_id     uuid REFERENCES students (id),
    employee_id    uuid REFERENCES employees (id),
    pickup_stop_id uuid REFERENCES route_stops (id),
    boarded        boolean NOT NULL DEFAULT FALSE,
    created_at     timestamptz NOT NULL DEFAULT now(),
    CHECK ((passenger_type = 'STUDENT' AND student_id IS NOT NULL)
        OR (passenger_type = 'EMPLOYEE' AND employee_id IS NOT NULL))
);
CREATE UNIQUE INDEX uq_trip_passengers_student ON trip_passengers (trip_id, student_id)
    WHERE student_id IS NOT NULL;
CREATE UNIQUE INDEX uq_trip_passengers_employee ON trip_passengers (trip_id, employee_id)
    WHERE employee_id IS NOT NULL;

-- --------------------------------------------------- subscription & billing --
CREATE TABLE subscription_periods (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name       varchar(128) NOT NULL UNIQUE,
    start_date date NOT NULL,
    end_date   date NOT NULL,
    active     boolean NOT NULL DEFAULT TRUE,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version    bigint NOT NULL DEFAULT 0,
    CHECK (end_date > start_date)
);

CREATE TABLE subscription_applications (
    id                    uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    student_id            uuid NOT NULL REFERENCES students (id),
    subscription_period_id uuid NOT NULL REFERENCES subscription_periods (id),
    route_id              uuid NOT NULL REFERENCES routes (id),
    pickup_point_id       uuid REFERENCES route_stops (id),
    custom_pickup_requested boolean NOT NULL DEFAULT FALSE,
    custom_location       varchar(255),
    custom_address        varchar(512),
    custom_latitude       numeric(9,6),
    custom_longitude      numeric(9,6),
    mobile                varchar(32),
    notes                 varchar(1024),
    status                varchar(32) NOT NULL DEFAULT 'PENDING_TRANSPORT_REVIEW'
                          CHECK (status IN ('PENDING_TRANSPORT_REVIEW','APPROVED','REJECTED','WAITLISTED')),
    review_note           varchar(1024),
    reviewed_by           uuid REFERENCES users (id),
    reviewed_at           timestamptz,
    created_at            timestamptz NOT NULL DEFAULT now(),
    updated_at            timestamptz NOT NULL DEFAULT now(),
    version               bigint NOT NULL DEFAULT 0
);
CREATE INDEX idx_applications_status ON subscription_applications (status, created_at);
CREATE INDEX idx_applications_student ON subscription_applications (student_id, subscription_period_id);

-- route + bus (+driver) roster used by allocation; the row locked FOR UPDATE on seat allocation
CREATE TABLE route_assignments (
    id                     uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    route_id               uuid NOT NULL REFERENCES routes (id),
    bus_id                 uuid NOT NULL REFERENCES buses (id),
    driver_id              uuid REFERENCES drivers (id),
    subscription_period_id uuid REFERENCES subscription_periods (id),
    active                 boolean NOT NULL DEFAULT TRUE,
    created_at             timestamptz NOT NULL DEFAULT now(),
    updated_at             timestamptz NOT NULL DEFAULT now(),
    UNIQUE (route_id, bus_id, subscription_period_id)
);
CREATE INDEX idx_route_assignments_route ON route_assignments (route_id, active);

CREATE TABLE subscriptions (
    id                     uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    student_id             uuid NOT NULL REFERENCES students (id),
    subscription_period_id uuid NOT NULL REFERENCES subscription_periods (id),
    route_id               uuid NOT NULL REFERENCES routes (id),
    pickup_point_id        uuid REFERENCES route_stops (id),
    bus_id                 uuid REFERENCES buses (id),
    status                 varchar(32) NOT NULL DEFAULT 'PENDING_PAYMENT'
                           CHECK (status IN ('PENDING_PAYMENT','PAYMENT_PENDING_VERIFICATION','PAID',
                                             'ACTIVE','EXPIRED','CANCELLED','SUSPENDED','WAITING_LIST')),
    start_date             date,
    end_date               date,
    applied_at             timestamptz NOT NULL DEFAULT now(),
    approved_at            timestamptz,
    activated_at           timestamptz,
    cancelled_at           timestamptz,
    approved_by            uuid REFERENCES users (id),
    created_at             timestamptz NOT NULL DEFAULT now(),
    updated_at             timestamptz NOT NULL DEFAULT now(),
    version                bigint NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_subscription_live_per_period
    ON subscriptions (student_id, subscription_period_id)
    WHERE status NOT IN ('CANCELLED','EXPIRED');
CREATE INDEX idx_subscriptions_status ON subscriptions (status, created_at);
CREATE INDEX idx_subscriptions_route ON subscriptions (route_id, status);
CREATE INDEX idx_subscriptions_bus ON subscriptions (bus_id) WHERE bus_id IS NOT NULL;

CREATE TABLE payments (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    subscription_id uuid NOT NULL UNIQUE REFERENCES subscriptions (id),
    amount          numeric(10,2) NOT NULL CHECK (amount >= 0),
    currency        varchar(3) NOT NULL DEFAULT 'EGP',
    reference       varchar(128),
    notes           varchar(1024),
    status          varchar(32) NOT NULL DEFAULT 'UNVERIFIED'
                    CHECK (status IN ('UNVERIFIED','PAID','REJECTED','REFUNDED')),
    verified_by     uuid REFERENCES users (id),
    verified_at     timestamptz,
    rejected_by     uuid REFERENCES users (id),
    rejected_at     timestamptz,
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now(),
    version         bigint NOT NULL DEFAULT 0
);
CREATE INDEX idx_payments_status ON payments (status, created_at);

CREATE TABLE waiting_list_entries (
    id                     uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    created_at             timestamptz NOT NULL DEFAULT now(),
    updated_at             timestamptz NOT NULL DEFAULT now(),
    version                bigint NOT NULL DEFAULT 0,
    student_id             uuid NOT NULL REFERENCES students (id),
    subscription_id        uuid REFERENCES subscriptions (id),
    route_id               uuid NOT NULL REFERENCES routes (id),
    pickup_point_id        uuid REFERENCES route_stops (id),
    subscription_period_id uuid NOT NULL REFERENCES subscription_periods (id),
    requested_at           timestamptz NOT NULL DEFAULT now(),
    priority               integer NOT NULL DEFAULT 0,
    position               integer NOT NULL,
    status                 varchar(16) NOT NULL DEFAULT 'WAITING'
                           CHECK (status IN ('WAITING','OFFERED','ALLOCATED','CANCELLED','DECLINED')),
    offered_at             timestamptz,
    resolved_at            timestamptz,
    UNIQUE (student_id, subscription_period_id, route_id)
);
CREATE INDEX idx_waiting_order ON waiting_list_entries (route_id, status, priority DESC, requested_at);

-- ---------------------------------------------------------- QR & boarding --
CREATE TABLE qr_credentials (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    subscription_id uuid NOT NULL REFERENCES subscriptions (id),
    token_hash      varchar(64) NOT NULL UNIQUE,
    token_prefix    varchar(8) NOT NULL,
    status          varchar(16) NOT NULL DEFAULT 'ACTIVE'
                    CHECK (status IN ('ACTIVE','REVOKED','REPLACED','EXPIRED')),
    issued_at       timestamptz NOT NULL DEFAULT now(),
    expires_at      timestamptz,
    revoked_at      timestamptz,
    revoked_reason  varchar(255),
    replaced_by     uuid REFERENCES qr_credentials (id),
    issued_by       uuid REFERENCES users (id)
);
CREATE INDEX idx_qr_subscription ON qr_credentials (subscription_id);

CREATE TABLE daily_usage (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    student_id          uuid NOT NULL REFERENCES students (id),
    service_date        date NOT NULL,
    morning_used        boolean NOT NULL DEFAULT FALSE,
    evening_used        boolean NOT NULL DEFAULT FALSE,
    morning_boarding_id uuid,
    evening_boarding_id uuid,
    updated_at          timestamptz NOT NULL DEFAULT now(),
    UNIQUE (student_id, service_date)
);

CREATE TABLE boarding_records (
    id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    trip_id           uuid NOT NULL REFERENCES trips (id),
    subscription_id   uuid REFERENCES subscriptions (id),
    student_id        uuid REFERENCES students (id),
    employee_id       uuid REFERENCES employees (id),
    qr_credential_id  uuid REFERENCES qr_credentials (id),
    direction         varchar(32) NOT NULL
                      CHECK (direction IN ('MORNING_TO_UNIVERSITY','RETURN_FROM_UNIVERSITY')),
    pickup_stop_id    uuid REFERENCES route_stops (id),
    boarded_at        timestamptz NOT NULL DEFAULT now(),
    result            varchar(16) NOT NULL CHECK (result IN ('APPROVED','DENIED')),
    denial_code       varchar(64),
    scanned_by        uuid REFERENCES users (id),
    device_info       varchar(255),
    created_at        timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_boarding_student_trip ON boarding_records (trip_id, student_id)
    WHERE student_id IS NOT NULL AND result = 'APPROVED';
CREATE UNIQUE INDEX uq_boarding_employee_trip ON boarding_records (trip_id, employee_id)
    WHERE employee_id IS NOT NULL AND result = 'APPROVED';
CREATE INDEX idx_boarding_trip_result ON boarding_records (trip_id, result);
CREATE INDEX idx_boarding_student_time ON boarding_records (student_id, boarded_at DESC);

CREATE TABLE no_show_flags (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    student_id uuid NOT NULL REFERENCES students (id),
    trip_id    uuid NOT NULL REFERENCES trips (id),
    flagged_at timestamptz NOT NULL DEFAULT now(),
    resolved   boolean NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_no_show_student ON no_show_flags (student_id, resolved);

-- ---------------------------------------------------------------- tracking --
CREATE TABLE bus_locations (
    bus_id       uuid PRIMARY KEY REFERENCES buses (id),
    trip_id      uuid REFERENCES trips (id),
    latitude     numeric(9,6) NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude    numeric(9,6) NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    speed_kph    numeric(5,1),
    heading      smallint,
    recorded_at  timestamptz NOT NULL DEFAULT now(),
    recorded_by  uuid REFERENCES users (id)
);

CREATE TABLE trip_gps_points (
    id         bigserial PRIMARY KEY,
    trip_id    uuid NOT NULL REFERENCES trips (id) ON DELETE CASCADE,
    bus_id     uuid NOT NULL REFERENCES buses (id),
    latitude   numeric(9,6) NOT NULL,
    longitude  numeric(9,6) NOT NULL,
    speed_kph  numeric(5,1),
    recorded_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_gps_trip_time ON trip_gps_points (trip_id, recorded_at);

-- ------------------------------------------------------------- platform ----
CREATE TABLE notifications (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id       uuid REFERENCES users (id),
    channel       varchar(16) NOT NULL DEFAULT 'EMAIL'
                  CHECK (channel IN ('EMAIL','SMS','WHATSAPP','PUSH')),
    template_code varchar(64) NOT NULL,
    subject       varchar(255),
    body          text,
    status        varchar(16) NOT NULL DEFAULT 'PENDING'
                  CHECK (status IN ('PENDING','SENT','FAILED')),
    attempts      integer NOT NULL DEFAULT 0,
    last_error    varchar(512),
    sent_at       timestamptz,
    created_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_notifications_status ON notifications (status, created_at);
CREATE INDEX idx_notifications_user ON notifications (user_id, created_at DESC);

-- Append-only. Production DB role has no UPDATE/DELETE grant on this table.
CREATE TABLE audit_logs (
    id            bigserial PRIMARY KEY,
    actor_user_id uuid,
    actor_email   varchar(255),
    actor_roles   varchar(512),
    action        varchar(64) NOT NULL,
    entity_type   varchar(64),
    entity_id     varchar(64),
    old_value     text,
    new_value     text,
    ip            varchar(64),
    user_agent    varchar(512),
    request_id    varchar(64),
    created_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_created ON audit_logs (created_at DESC);
CREATE INDEX idx_audit_entity ON audit_logs (entity_type, entity_id);
CREATE INDEX idx_audit_actor ON audit_logs (actor_user_id, created_at DESC);

CREATE TABLE system_settings (
    key         varchar(128) PRIMARY KEY,
    value       text,
    type        varchar(16) NOT NULL DEFAULT 'STRING'
                CHECK (type IN ('STRING','INT','BOOL','ENUM','JSON')),
    description varchar(512),
    updated_by  uuid,
    updated_at  timestamptz NOT NULL DEFAULT now()
);

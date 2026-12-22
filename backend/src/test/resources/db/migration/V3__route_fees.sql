-- ============================================================================
-- UTMS V3 — per-route subscription fees (money discipline).
-- route_fees holds the official fee per (route x period); approvals snapshot
-- it onto subscriptions.fee_amount, and payment confirmation validates the
-- entered amount against the snapshot (mismatches need written justification).
-- ============================================================================

CREATE TABLE route_fees (
    id                     uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    route_id               uuid NOT NULL REFERENCES routes (id),
    subscription_period_id uuid NOT NULL REFERENCES subscription_periods (id),
    amount                 numeric(10,2) NOT NULL CHECK (amount >= 0),
    currency               varchar(3) NOT NULL DEFAULT 'EGP',
    active                 boolean NOT NULL DEFAULT TRUE,
    created_at             timestamptz NOT NULL DEFAULT now(),
    updated_at             timestamptz NOT NULL DEFAULT now(),
    version                bigint NOT NULL DEFAULT 0,
    UNIQUE (route_id, subscription_period_id)
);
CREATE INDEX idx_route_fees_lookup ON route_fees (route_id, subscription_period_id)
    WHERE active = TRUE;

ALTER TABLE subscriptions ADD COLUMN IF NOT EXISTS fee_amount numeric(10,2);

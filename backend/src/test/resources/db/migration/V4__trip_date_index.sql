-- ============================================================================
-- UTMS V4 — date index for trip range reports (Phase 4 capacity hardening).
-- trips(trip_date) feeds the trips/utilization/no-shows/employee-usage
-- reports; without it every range scan walks the whole table.
-- ============================================================================

CREATE INDEX IF NOT EXISTS idx_trips_date_status ON trips (trip_date, status);

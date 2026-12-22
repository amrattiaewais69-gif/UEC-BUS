-- ============================================================================
-- UTMS V2 — store the rendered QR image with the credential (Phase 2 fix).
-- The raw token is cryptographically unrecoverable from its SHA-256 hash, so
-- without a stored image the student app could never display the code again
-- after the one-time issue response. The image is only ever returned to the
-- credential owner (GET /api/qr/my) or once at issue time.
-- ============================================================================

ALTER TABLE qr_credentials ADD COLUMN IF NOT EXISTS qr_image text;

-- Additive v1.1: last commanded idle state, RELEASE command, device health.
-- Existing stations stay LOCKED so a running parlor does not unlock on upgrade.
-- Newly paired stations are set to RELEASED in application code.

ALTER TABLE stations
    ADD COLUMN commanded_state text NOT NULL DEFAULT 'LOCKED'
        CHECK (commanded_state IN ('LOCKED', 'RELEASED'));

ALTER TABLE commands DROP CONSTRAINT commands_type_check;
ALTER TABLE commands ADD CONSTRAINT commands_type_check
    CHECK (type IN ('SESSION_START', 'SESSION_EXTEND', 'LOCK_NOW', 'SYNC', 'UNPAIR', 'RELEASE'));

ALTER TABLE devices
    ADD COLUMN health_json jsonb NOT NULL DEFAULT '{}'::jsonb;

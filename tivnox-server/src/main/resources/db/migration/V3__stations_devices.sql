CREATE TABLE stations (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id uuid NOT NULL REFERENCES tenants (id),
    name text NOT NULL,
    control_mode text NOT NULL DEFAULT 'AGENT' CHECK (control_mode IN ('AGENT', 'GATEWAY')),
    archived_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT stations_name_present CHECK (length(btrim(name)) BETWEEN 1 AND 80)
);

CREATE UNIQUE INDEX stations_tenant_name_uidx ON stations (tenant_id, lower(name)) WHERE archived_at IS NULL;
CREATE INDEX stations_tenant_id_idx ON stations (tenant_id);

CREATE TABLE devices (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id uuid NOT NULL REFERENCES tenants (id),
    station_id uuid REFERENCES stations (id),
    installation_id uuid NOT NULL,
    platform text NOT NULL,
    app_version text NOT NULL,
    capabilities jsonb NOT NULL,
    token_hash text NOT NULL,
    paired_at timestamptz NOT NULL DEFAULT now(),
    revoked_at timestamptz,
    last_seen_at timestamptz
);

CREATE UNIQUE INDEX devices_one_active_station_idx ON devices (station_id) WHERE revoked_at IS NULL AND station_id IS NOT NULL;
CREATE INDEX devices_token_hash_idx ON devices (token_hash);
CREATE INDEX devices_tenant_id_idx ON devices (tenant_id);
CREATE INDEX devices_station_id_idx ON devices (station_id);

CREATE TABLE pairing_requests (
    id uuid PRIMARY KEY,
    code text NOT NULL,
    installation_id uuid NOT NULL,
    platform text NOT NULL,
    app_version text NOT NULL,
    capabilities jsonb NOT NULL,
    poll_secret_hash text NOT NULL,
    status text NOT NULL CHECK (status IN ('PENDING', 'CLAIMED', 'EXPIRED')),
    expires_at timestamptz NOT NULL,
    failed_attempts integer NOT NULL DEFAULT 0,
    claimed_tenant_id uuid,
    claimed_device_id uuid,
    claimed_station_id uuid,
    device_token_once text,
    delivered_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX pairing_requests_active_code_uidx ON pairing_requests (code) WHERE status = 'PENDING';
CREATE INDEX pairing_requests_code_pending_idx ON pairing_requests (code) WHERE status = 'PENDING';

CREATE TABLE console_tickets (
    id uuid PRIMARY KEY,
    tenant_id uuid NOT NULL REFERENCES tenants (id),
    user_id uuid NOT NULL REFERENCES users (id),
    token_hash text NOT NULL,
    expires_at timestamptz NOT NULL,
    used_at timestamptz
);

CREATE INDEX console_tickets_tenant_id_idx ON console_tickets (tenant_id);
CREATE INDEX console_tickets_token_hash_idx ON console_tickets (token_hash);

ALTER TABLE stations ENABLE ROW LEVEL SECURITY;
ALTER TABLE stations FORCE ROW LEVEL SECURITY;
CREATE POLICY stations_tenant ON stations
    USING (tenant_id = current_setting('app.tenant_id', true)::uuid)
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)::uuid);

ALTER TABLE devices ENABLE ROW LEVEL SECURITY;
ALTER TABLE devices FORCE ROW LEVEL SECURITY;
CREATE POLICY devices_tenant ON devices
    USING (tenant_id = current_setting('app.tenant_id', true)::uuid)
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)::uuid);

ALTER TABLE console_tickets ENABLE ROW LEVEL SECURITY;
ALTER TABLE console_tickets FORCE ROW LEVEL SECURITY;
CREATE POLICY console_tickets_tenant ON console_tickets
    USING (tenant_id = current_setting('app.tenant_id', true)::uuid)
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)::uuid);

GRANT SELECT, INSERT, UPDATE ON stations TO tivnox_app;
GRANT SELECT, INSERT, UPDATE ON devices TO tivnox_app;
GRANT SELECT, INSERT, UPDATE ON console_tickets TO tivnox_app;

CREATE FUNCTION tivnox_create_pairing_request(
    p_id uuid,
    p_code text,
    p_installation_id uuid,
    p_platform text,
    p_app_version text,
    p_capabilities jsonb,
    p_poll_secret_hash text,
    p_expires_at timestamptz
) RETURNS void
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
    INSERT INTO pairing_requests (
        id, code, installation_id, platform, app_version, capabilities,
        poll_secret_hash, status, expires_at
    ) VALUES (
        p_id, p_code, p_installation_id, p_platform, p_app_version, p_capabilities,
        p_poll_secret_hash, 'PENDING', p_expires_at
    );
$$;

CREATE FUNCTION tivnox_lock_pairing(p_code text)
RETURNS TABLE (
    id uuid,
    installation_id uuid,
    platform text,
    app_version text,
    capabilities jsonb
)
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT p.id, p.installation_id, p.platform, p.app_version, p.capabilities
    FROM pairing_requests p
    WHERE p.code = p_code AND p.status = 'PENDING' AND p.expires_at > now()
    FOR UPDATE;
$$;

CREATE FUNCTION tivnox_finish_pairing(
    p_id uuid,
    p_tenant_id uuid,
    p_device_id uuid,
    p_station_id uuid,
    p_device_token text
) RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    UPDATE pairing_requests
    SET status = 'CLAIMED',
        claimed_tenant_id = p_tenant_id,
        claimed_device_id = p_device_id,
        claimed_station_id = p_station_id,
        device_token_once = p_device_token
    WHERE id = p_id AND status = 'PENDING';
    IF NOT FOUND THEN
        RAISE EXCEPTION 'pairing_lost';
    END IF;
END;
$$;

CREATE FUNCTION tivnox_record_bad_code(p_code text) RETURNS void
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
    UPDATE pairing_requests
    SET failed_attempts = failed_attempts + 1
    WHERE code = p_code;
$$;

CREATE FUNCTION tivnox_poll_pairing(p_id uuid, p_poll_secret_hash text)
RETURNS TABLE (
    out_status text,
    out_expires_at timestamptz,
    out_device_token text,
    out_device_id uuid,
    out_station_name text
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    request_row pairing_requests%ROWTYPE;
    station text;
BEGIN
    SELECT * INTO request_row FROM pairing_requests WHERE id = p_id;
    IF NOT FOUND OR request_row.poll_secret_hash IS DISTINCT FROM p_poll_secret_hash THEN
        RETURN;
    END IF;
    IF request_row.status = 'PENDING' AND request_row.expires_at <= now() THEN
        UPDATE pairing_requests SET status = 'EXPIRED' WHERE id = p_id AND status = 'PENDING';
        out_status := 'EXPIRED';
        out_expires_at := request_row.expires_at;
        RETURN NEXT;
        RETURN;
    END IF;
    IF request_row.status = 'CLAIMED' THEN
        SELECT s.name INTO station FROM stations s WHERE s.id = request_row.claimed_station_id;
        out_status := 'CLAIMED';
        out_expires_at := request_row.expires_at;
        out_device_id := request_row.claimed_device_id;
        out_station_name := station;
        IF request_row.device_token_once IS NOT NULL THEN
            out_device_token := request_row.device_token_once;
            UPDATE pairing_requests SET device_token_once = NULL, delivered_at = now() WHERE id = p_id;
        END IF;
        RETURN NEXT;
        RETURN;
    END IF;
    out_status := request_row.status;
    out_expires_at := request_row.expires_at;
    RETURN NEXT;
END;
$$;

CREATE FUNCTION tivnox_lookup_device_by_token(p_hash text)
RETURNS TABLE (
    id uuid,
    tenant_id uuid,
    station_id uuid,
    revoked_at timestamptz,
    installation_id uuid,
    app_version text,
    capabilities jsonb
)
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT d.id, d.tenant_id, d.station_id, d.revoked_at, d.installation_id, d.app_version, d.capabilities
    FROM devices d
    WHERE d.token_hash = p_hash;
$$;

CREATE FUNCTION tivnox_stale_devices(p_cutoff timestamptz)
RETURNS TABLE (
    device_id uuid,
    tenant_id uuid,
    station_id uuid
)
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT d.id, d.tenant_id, d.station_id
    FROM devices d
    WHERE d.revoked_at IS NULL
      AND d.station_id IS NOT NULL
      AND (d.last_seen_at IS NULL OR d.last_seen_at < p_cutoff);
$$;

CREATE FUNCTION tivnox_consume_console_ticket(p_hash text)
RETURNS TABLE (
    tenant_id uuid,
    user_id uuid
)
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
    UPDATE console_tickets
    SET used_at = now()
    WHERE token_hash = p_hash AND used_at IS NULL AND expires_at > now()
    RETURNING console_tickets.tenant_id, console_tickets.user_id;
$$;

REVOKE ALL ON FUNCTION tivnox_create_pairing_request(uuid, text, uuid, text, text, jsonb, text, timestamptz) FROM PUBLIC;
REVOKE ALL ON FUNCTION tivnox_lock_pairing(text) FROM PUBLIC;
REVOKE ALL ON FUNCTION tivnox_finish_pairing(uuid, uuid, uuid, uuid, text) FROM PUBLIC;
REVOKE ALL ON FUNCTION tivnox_record_bad_code(text) FROM PUBLIC;
REVOKE ALL ON FUNCTION tivnox_poll_pairing(uuid, text) FROM PUBLIC;
REVOKE ALL ON FUNCTION tivnox_lookup_device_by_token(text) FROM PUBLIC;
REVOKE ALL ON FUNCTION tivnox_stale_devices(timestamptz) FROM PUBLIC;
REVOKE ALL ON FUNCTION tivnox_consume_console_ticket(text) FROM PUBLIC;

GRANT EXECUTE ON FUNCTION tivnox_create_pairing_request(uuid, text, uuid, text, text, jsonb, text, timestamptz) TO tivnox_app;
GRANT EXECUTE ON FUNCTION tivnox_lock_pairing(text) TO tivnox_app;
GRANT EXECUTE ON FUNCTION tivnox_finish_pairing(uuid, uuid, uuid, uuid, text) TO tivnox_app;
GRANT EXECUTE ON FUNCTION tivnox_record_bad_code(text) TO tivnox_app;
GRANT EXECUTE ON FUNCTION tivnox_poll_pairing(uuid, text) TO tivnox_app;
GRANT EXECUTE ON FUNCTION tivnox_lookup_device_by_token(text) TO tivnox_app;
GRANT EXECUTE ON FUNCTION tivnox_stale_devices(timestamptz) TO tivnox_app;
GRANT EXECUTE ON FUNCTION tivnox_consume_console_ticket(text) TO tivnox_app;

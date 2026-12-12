CREATE TABLE sessions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id uuid NOT NULL REFERENCES tenants (id),
    station_id uuid NOT NULL REFERENCES stations (id),
    started_by uuid NOT NULL REFERENCES users (id),
    state text NOT NULL CHECK (state IN ('LOCKED', 'STARTING', 'RUNNING', 'GRACE', 'EXPIRED')),
    paid_seconds integer NOT NULL CHECK (paid_seconds BETWEEN 1 AND 43200),
    grace_seconds integer NOT NULL CHECK (grace_seconds BETWEEN 0 AND 3600),
    extended_seconds integer NOT NULL DEFAULT 0 CHECK (extended_seconds >= 0),
    countdown_seconds integer NOT NULL CHECK (countdown_seconds = 3),
    start_at timestamptz NOT NULL,
    paid_end_at timestamptz NOT NULL,
    lock_at timestamptz NOT NULL,
    ended_at timestamptz,
    end_reason text CHECK (end_reason IS NULL OR end_reason IN ('COMPLETED', 'LOCKED_BY_USER', 'UNPAIRED', 'ERROR')),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX sessions_one_open_idx ON sessions (station_id) WHERE ended_at IS NULL;
CREATE INDEX sessions_station_ended_idx ON sessions (station_id, ended_at);
CREATE INDEX sessions_tenant_id_idx ON sessions (tenant_id);
CREATE INDEX sessions_started_by_idx ON sessions (started_by);
CREATE INDEX sessions_open_deadlines_idx ON sessions (state, start_at, paid_end_at, lock_at) WHERE ended_at IS NULL;

CREATE TABLE commands (
    id uuid PRIMARY KEY,
    tenant_id uuid NOT NULL REFERENCES tenants (id),
    station_id uuid NOT NULL REFERENCES stations (id),
    session_id uuid REFERENCES sessions (id),
    type text NOT NULL CHECK (type IN ('SESSION_START', 'SESSION_EXTEND', 'LOCK_NOW', 'SYNC', 'UNPAIR')),
    payload jsonb NOT NULL,
    status text NOT NULL CHECK (status IN ('PENDING', 'SENT', 'ACKED', 'REJECTED', 'EXPIRED')),
    idempotency_key text,
    created_by uuid REFERENCES users (id),
    created_at timestamptz NOT NULL DEFAULT now(),
    sent_at timestamptz,
    acked_at timestamptz,
    attempts integer NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    expires_at timestamptz
);

CREATE UNIQUE INDEX commands_tenant_key_uidx ON commands (tenant_id, idempotency_key);
CREATE INDEX commands_station_status_idx ON commands (station_id, status);
CREATE INDEX commands_tenant_id_idx ON commands (tenant_id);
CREATE INDEX commands_session_id_idx ON commands (session_id);
CREATE INDEX commands_created_by_idx ON commands (created_by);
CREATE INDEX commands_open_expiry_idx ON commands (expires_at) WHERE status IN ('PENDING', 'SENT');

ALTER TABLE sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE sessions FORCE ROW LEVEL SECURITY;
CREATE POLICY sessions_tenant ON sessions
    USING (tenant_id = current_setting('app.tenant_id', true)::uuid)
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)::uuid);

ALTER TABLE commands ENABLE ROW LEVEL SECURITY;
ALTER TABLE commands FORCE ROW LEVEL SECURITY;
CREATE POLICY commands_tenant ON commands
    USING (tenant_id = current_setting('app.tenant_id', true)::uuid)
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)::uuid);

GRANT SELECT, INSERT, UPDATE ON sessions TO tivnox_app;
GRANT SELECT, INSERT, UPDATE ON commands TO tivnox_app;

-- db-scheduler 17.3.0 postgresql_tables.sql. Not tenant data. No RLS.
CREATE TABLE scheduled_tasks (
    task_name text NOT NULL,
    task_instance text NOT NULL,
    task_data bytea,
    execution_time timestamp with time zone NOT NULL,
    picked boolean NOT NULL,
    picked_by text,
    last_success timestamp with time zone,
    last_failure timestamp with time zone,
    consecutive_failures int,
    last_heartbeat timestamp with time zone,
    version bigint NOT NULL,
    priority smallint,
    PRIMARY KEY (task_name, task_instance)
);

CREATE INDEX execution_time_idx ON scheduled_tasks (execution_time);
CREATE INDEX last_heartbeat_idx ON scheduled_tasks (last_heartbeat);
CREATE INDEX priority_execution_time_idx ON scheduled_tasks (priority DESC, execution_time ASC);

GRANT SELECT, INSERT, UPDATE, DELETE ON scheduled_tasks TO tivnox_app;

CREATE FUNCTION tivnox_due_sessions(p_now timestamptz, p_display_seconds integer)
RETURNS TABLE (id uuid, tenant_id uuid)
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT s.id, s.tenant_id
    FROM sessions s
    WHERE s.ended_at IS NULL
      AND (
        (s.state = 'STARTING' AND s.start_at <= p_now)
        OR (s.state = 'RUNNING' AND s.paid_end_at <= p_now)
        OR (s.state = 'GRACE' AND s.lock_at <= p_now)
        OR (s.state = 'EXPIRED' AND s.lock_at + make_interval(secs => p_display_seconds) <= p_now)
      );
$$;

CREATE FUNCTION tivnox_expired_commands(p_now timestamptz)
RETURNS TABLE (id uuid, tenant_id uuid, station_id uuid)
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT c.id, c.tenant_id, c.station_id
    FROM commands c
    WHERE c.status IN ('PENDING', 'SENT')
      AND c.expires_at IS NOT NULL
      AND c.expires_at <= p_now;
$$;

CREATE FUNCTION tivnox_retry_commands(p_now timestamptz, p_sent_before timestamptz)
RETURNS TABLE (id uuid, tenant_id uuid, station_id uuid, payload text)
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT c.id, c.tenant_id, c.station_id, c.payload::text
    FROM commands c
    WHERE c.status IN ('PENDING', 'SENT')
      AND (c.expires_at IS NULL OR c.expires_at > p_now)
      AND (c.sent_at IS NULL OR c.sent_at <= p_sent_before);
$$;

REVOKE ALL ON FUNCTION tivnox_due_sessions(timestamptz, integer) FROM PUBLIC;
REVOKE ALL ON FUNCTION tivnox_expired_commands(timestamptz) FROM PUBLIC;
REVOKE ALL ON FUNCTION tivnox_retry_commands(timestamptz, timestamptz) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_due_sessions(timestamptz, integer) TO tivnox_app;
GRANT EXECUTE ON FUNCTION tivnox_expired_commands(timestamptz) TO tivnox_app;
GRANT EXECUTE ON FUNCTION tivnox_retry_commands(timestamptz, timestamptz) TO tivnox_app;

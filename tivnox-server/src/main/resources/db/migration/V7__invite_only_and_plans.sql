-- Additive v1.1: invite-only access, platform admin, plan limits, hashed one-time tokens.
-- Applied migrations V1–V6 are not edited.

ALTER TABLE tenants
    ADD COLUMN kind text NOT NULL DEFAULT 'PARLOR'
        CHECK (kind IN ('PARLOR', 'PLATFORM')),
    ADD COLUMN max_stations integer NOT NULL DEFAULT 20
        CHECK (max_stations BETWEEN 1 AND 500),
    ADD COLUMN valid_until timestamptz;

ALTER TABLE users
    ADD COLUMN display_name text,
    ADD COLUMN phone text;

DO $$
DECLARE r record;
BEGIN
    FOR r IN
        SELECT conname
        FROM pg_constraint
        WHERE conrelid = 'users'::regclass
          AND contype = 'c'
          AND pg_get_constraintdef(oid) ILIKE '%role%'
    LOOP
        EXECUTE 'ALTER TABLE users DROP CONSTRAINT ' || quote_ident(r.conname);
    END LOOP;
    FOR r IN
        SELECT conname
        FROM pg_constraint
        WHERE conrelid = 'users'::regclass
          AND contype = 'c'
          AND pg_get_constraintdef(oid) ILIKE '%status%'
    LOOP
        EXECUTE 'ALTER TABLE users DROP CONSTRAINT ' || quote_ident(r.conname);
    END LOOP;
END $$;

ALTER TABLE users
    ADD CONSTRAINT users_role_check CHECK (role IN ('PLATFORM_ADMIN', 'OWNER', 'STAFF')),
    ADD CONSTRAINT users_status_check CHECK (status IN ('INVITED', 'ACTIVE', 'DISABLED'));

INSERT INTO tenants (id, name, status, kind, max_stations)
VALUES ('11111111-1111-4111-8111-111111111111', 'Tivnox platform', 'ACTIVE', 'PLATFORM', 1)
ON CONFLICT (id) DO NOTHING;

CREATE TABLE auth_tokens (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id uuid NOT NULL REFERENCES tenants (id),
    user_id uuid NOT NULL REFERENCES users (id),
    purpose text NOT NULL CHECK (purpose IN ('INVITE', 'RESET')),
    token_hash text NOT NULL,
    expires_at timestamptz NOT NULL,
    used_at timestamptz
);

CREATE UNIQUE INDEX auth_tokens_hash_uidx ON auth_tokens (token_hash);
CREATE INDEX auth_tokens_user_id_idx ON auth_tokens (user_id);

ALTER TABLE auth_tokens ENABLE ROW LEVEL SECURITY;
ALTER TABLE auth_tokens FORCE ROW LEVEL SECURITY;
CREATE POLICY auth_tokens_tenant ON auth_tokens
    USING (tenant_id = current_setting('app.tenant_id', true)::uuid)
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)::uuid);

GRANT SELECT, INSERT, UPDATE ON auth_tokens TO tivnox_app;

CREATE TABLE payment_ledger (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id uuid NOT NULL REFERENCES tenants (id),
    amount_paise integer NOT NULL CHECK (amount_paise >= 0),
    paid_on date NOT NULL,
    mode text NOT NULL,
    reference text NOT NULL,
    period_start date NOT NULL,
    period_end date NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    created_by uuid
);

CREATE INDEX payment_ledger_tenant_idx ON payment_ledger (tenant_id, paid_on DESC);

ALTER TABLE payment_ledger ENABLE ROW LEVEL SECURITY;
ALTER TABLE payment_ledger FORCE ROW LEVEL SECURITY;
CREATE POLICY payment_ledger_tenant ON payment_ledger
    USING (tenant_id = current_setting('app.tenant_id', true)::uuid)
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)::uuid);

GRANT SELECT, INSERT ON payment_ledger TO tivnox_app;

CREATE TABLE plan_reminders (
    tenant_id uuid PRIMARY KEY REFERENCES tenants (id),
    valid_until timestamptz NOT NULL,
    sent_at timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE plan_reminders ENABLE ROW LEVEL SECURITY;
ALTER TABLE plan_reminders FORCE ROW LEVEL SECURITY;
CREATE POLICY plan_reminders_tenant ON plan_reminders
    USING (tenant_id = current_setting('app.tenant_id', true)::uuid)
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)::uuid);

GRANT SELECT, INSERT, UPDATE ON plan_reminders TO tivnox_app;

CREATE FUNCTION tivnox_lookup_auth_token(p_hash text)
RETURNS TABLE (
    id uuid,
    tenant_id uuid,
    user_id uuid,
    purpose text,
    expires_at timestamptz,
    used_at timestamptz
)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT t.id, t.tenant_id, t.user_id, t.purpose, t.expires_at, t.used_at
    FROM auth_tokens t
    WHERE t.token_hash = p_hash;
$$;

REVOKE ALL ON FUNCTION tivnox_lookup_auth_token(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_lookup_auth_token(text) TO tivnox_app;

CREATE FUNCTION tivnox_platform_list_tenants()
RETURNS TABLE (
    id uuid,
    name text,
    status text,
    max_stations integer,
    valid_until timestamptz,
    owner_email text,
    stations_used integer,
    last_login_at timestamptz
)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT
        t.id,
        t.name,
        t.status,
        t.max_stations,
        t.valid_until,
        (
            SELECT u.email FROM users u
            WHERE u.tenant_id = t.id AND u.role = 'OWNER'
            ORDER BY u.email
            LIMIT 1
        ),
        (
            SELECT count(*)::integer FROM stations s
            WHERE s.tenant_id = t.id AND s.archived_at IS NULL
        ),
        (
            SELECT max(u.last_login_at) FROM users u
            WHERE u.tenant_id = t.id
        )
    FROM tenants t
    WHERE t.kind = 'PARLOR'
    ORDER BY t.name;
$$;

REVOKE ALL ON FUNCTION tivnox_platform_list_tenants() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_platform_list_tenants() TO tivnox_app;

CREATE FUNCTION tivnox_platform_list_stations(p_tenant uuid)
RETURNS TABLE (
    id uuid,
    name text,
    archived boolean
)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT s.id, s.name, s.archived_at IS NOT NULL
    FROM stations s
    WHERE s.tenant_id = p_tenant
    ORDER BY s.name;
$$;

REVOKE ALL ON FUNCTION tivnox_platform_list_stations(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_platform_list_stations(uuid) TO tivnox_app;

CREATE FUNCTION tivnox_platform_list_payments(p_tenant uuid)
RETURNS TABLE (
    id uuid,
    amount_paise integer,
    paid_on date,
    mode text,
    reference text,
    period_start date,
    period_end date,
    created_at timestamptz
)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT p.id, p.amount_paise, p.paid_on, p.mode, p.reference, p.period_start, p.period_end, p.created_at
    FROM payment_ledger p
    WHERE p.tenant_id = p_tenant
    ORDER BY p.paid_on DESC, p.created_at DESC;
$$;

REVOKE ALL ON FUNCTION tivnox_platform_list_payments(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_platform_list_payments(uuid) TO tivnox_app;

CREATE FUNCTION tivnox_platform_tenant_status(p_tenant uuid)
RETURNS text
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT t.status FROM tenants t WHERE t.id = p_tenant;
$$;

REVOKE ALL ON FUNCTION tivnox_platform_tenant_status(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_platform_tenant_status(uuid) TO tivnox_app;

CREATE FUNCTION tivnox_due_plan_reminders(p_now timestamptz)
RETURNS TABLE (
    tenant_id uuid,
    name text,
    owner_email text,
    valid_until timestamptz
)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT t.id, t.name, u.email, t.valid_until
    FROM tenants t
    JOIN users u ON u.tenant_id = t.id AND u.role = 'OWNER' AND u.status = 'ACTIVE'
    LEFT JOIN plan_reminders r ON r.tenant_id = t.id AND r.valid_until = t.valid_until
    WHERE t.kind = 'PARLOR'
      AND t.valid_until IS NOT NULL
      AND p_now >= t.valid_until - interval '2 days'
      AND r.tenant_id IS NULL;
$$;

REVOKE ALL ON FUNCTION tivnox_due_plan_reminders(timestamptz) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_due_plan_reminders(timestamptz) TO tivnox_app;

CREATE FUNCTION tivnox_platform_owner(p_tenant uuid)
RETURNS TABLE (id uuid, email text, status text)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT u.id, u.email, u.status
    FROM users u
    WHERE u.tenant_id = p_tenant AND u.role = 'OWNER'
    ORDER BY u.email
    LIMIT 1;
$$;

REVOKE ALL ON FUNCTION tivnox_platform_owner(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_platform_owner(uuid) TO tivnox_app;

CREATE FUNCTION tivnox_platform_invite(
    p_tenant uuid,
    p_user uuid,
    p_name text,
    p_email text,
    p_password_hash text,
    p_max_stations integer,
    p_valid_until timestamptz
)
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    INSERT INTO tenants (id, name, status, kind, max_stations, valid_until)
    VALUES (p_tenant, p_name, 'ACTIVE', 'PARLOR', p_max_stations, p_valid_until);
    INSERT INTO users (id, tenant_id, email, password_hash, role, status)
    VALUES (p_user, p_tenant, lower(p_email), p_password_hash, 'OWNER', 'INVITED');
END;
$$;

REVOKE ALL ON FUNCTION tivnox_platform_invite(uuid, uuid, text, text, text, integer, timestamptz) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_platform_invite(uuid, uuid, text, text, text, integer, timestamptz) TO tivnox_app;

CREATE FUNCTION tivnox_platform_set_status(p_tenant uuid, p_status text)
RETURNS integer
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
    UPDATE tenants SET status = p_status WHERE id = p_tenant AND kind = 'PARLOR';
    SELECT 1;
$$;

REVOKE ALL ON FUNCTION tivnox_platform_set_status(uuid, text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_platform_set_status(uuid, text) TO tivnox_app;

CREATE FUNCTION tivnox_platform_edit_plan(p_tenant uuid, p_max integer, p_valid timestamptz)
RETURNS integer
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
    UPDATE tenants
    SET max_stations = coalesce(p_max, max_stations),
        valid_until = coalesce(p_valid, valid_until)
    WHERE id = p_tenant AND kind = 'PARLOR';
    SELECT 1;
$$;

REVOKE ALL ON FUNCTION tivnox_platform_edit_plan(uuid, integer, timestamptz) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_platform_edit_plan(uuid, integer, timestamptz) TO tivnox_app;

CREATE FUNCTION tivnox_platform_add_payment(
    p_id uuid,
    p_tenant uuid,
    p_amount integer,
    p_paid_on date,
    p_mode text,
    p_reference text,
    p_period_start date,
    p_period_end date,
    p_actor uuid
)
RETURNS void
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
    INSERT INTO payment_ledger (id, tenant_id, amount_paise, paid_on, mode, reference, period_start, period_end, created_by)
    VALUES (p_id, p_tenant, p_amount, p_paid_on, p_mode, p_reference, p_period_start, p_period_end, p_actor);
$$;

REVOKE ALL ON FUNCTION tivnox_platform_add_payment(uuid, uuid, integer, date, text, text, date, date, uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_platform_add_payment(uuid, uuid, integer, date, text, text, date, date, uuid) TO tivnox_app;

CREATE FUNCTION tivnox_expired_plan_tenants(p_now timestamptz, p_grace_days integer)
RETURNS TABLE (tenant_id uuid)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT t.id
    FROM tenants t
    WHERE t.kind = 'PARLOR'
      AND t.valid_until IS NOT NULL
      AND p_now >= t.valid_until + make_interval(days => p_grace_days);
$$;

REVOKE ALL ON FUNCTION tivnox_expired_plan_tenants(timestamptz, integer) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_expired_plan_tenants(timestamptz, integer) TO tivnox_app;

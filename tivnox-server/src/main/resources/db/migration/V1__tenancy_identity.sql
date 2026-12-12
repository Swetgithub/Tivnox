CREATE TABLE tenants (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name text NOT NULL,
    status text NOT NULL CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    final_warning_enabled boolean NOT NULL DEFAULT true,
    default_grace_minutes integer NOT NULL DEFAULT 10 CHECK (default_grace_minutes BETWEEN 0 AND 60),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE users (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id uuid NOT NULL REFERENCES tenants (id),
    email text NOT NULL,
    password_hash text NOT NULL,
    role text NOT NULL CHECK (role IN ('OWNER', 'STAFF')),
    totp_secret_enc bytea,
    totp_enabled boolean NOT NULL DEFAULT false,
    status text NOT NULL CHECK (status IN ('ACTIVE', 'DISABLED')),
    last_login_at timestamptz,
    CONSTRAINT users_email_lowercase CHECK (email = lower(email))
);

CREATE UNIQUE INDEX users_email_uidx ON users (email);
CREATE INDEX users_tenant_id_idx ON users (tenant_id);

CREATE TABLE refresh_tokens (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id uuid NOT NULL REFERENCES tenants (id),
    user_id uuid NOT NULL REFERENCES users (id),
    family_id uuid NOT NULL,
    token_hash text NOT NULL,
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz,
    replaced_by uuid
);

CREATE INDEX refresh_tokens_user_id_idx ON refresh_tokens (user_id);
CREATE INDEX refresh_tokens_tenant_id_idx ON refresh_tokens (tenant_id);
CREATE INDEX refresh_tokens_family_id_idx ON refresh_tokens (family_id);

ALTER TABLE tenants ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenants FORCE ROW LEVEL SECURITY;
CREATE POLICY tenants_self ON tenants
    USING (id = current_setting('app.tenant_id', true)::uuid)
    WITH CHECK (id = current_setting('app.tenant_id', true)::uuid);

ALTER TABLE users ENABLE ROW LEVEL SECURITY;
ALTER TABLE users FORCE ROW LEVEL SECURITY;
CREATE POLICY users_tenant ON users
    USING (tenant_id = current_setting('app.tenant_id', true)::uuid)
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)::uuid);

ALTER TABLE refresh_tokens ENABLE ROW LEVEL SECURITY;
ALTER TABLE refresh_tokens FORCE ROW LEVEL SECURITY;
CREATE POLICY refresh_tokens_tenant ON refresh_tokens
    USING (tenant_id = current_setting('app.tenant_id', true)::uuid)
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)::uuid);

GRANT USAGE ON SCHEMA public TO tivnox_app;
GRANT SELECT, UPDATE ON tenants TO tivnox_app;
GRANT SELECT, INSERT, UPDATE ON users TO tivnox_app;
GRANT SELECT, INSERT, UPDATE ON refresh_tokens TO tivnox_app;

-- Credential lookup runs before a tenant is known (Section 6.2). Owner is the migration role.
CREATE FUNCTION tivnox_lookup_user_by_email(p_email text)
RETURNS TABLE (
    id uuid,
    tenant_id uuid,
    email text,
    password_hash text,
    role text,
    status text,
    totp_enabled boolean
)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT u.id, u.tenant_id, u.email, u.password_hash, u.role, u.status, u.totp_enabled
    FROM users u
    WHERE u.email = lower(p_email);
$$;

REVOKE ALL ON FUNCTION tivnox_lookup_user_by_email(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_lookup_user_by_email(text) TO tivnox_app;

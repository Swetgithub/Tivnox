-- Additive: forced password change, archived parlors, platform owner management.
-- Applied migrations V1–V7 are not edited.

ALTER TABLE users
    ADD COLUMN must_change_password boolean NOT NULL DEFAULT false;

DO $$
DECLARE r record;
BEGIN
    FOR r IN
        SELECT conname
        FROM pg_constraint
        WHERE conrelid = 'tenants'::regclass
          AND contype = 'c'
          AND pg_get_constraintdef(oid) ILIKE '%status%'
    LOOP
        EXECUTE 'ALTER TABLE tenants DROP CONSTRAINT ' || quote_ident(r.conname);
    END LOOP;
END $$;

ALTER TABLE tenants
    ADD CONSTRAINT tenants_status_check CHECK (status IN ('ACTIVE', 'SUSPENDED', 'ARCHIVED'));

CREATE FUNCTION tivnox_platform_list_admins()
RETURNS TABLE (
    tenant_id uuid,
    user_id uuid,
    email text,
    display_name text,
    phone text,
    parlor_name text,
    user_status text,
    tenant_status text,
    max_stations integer,
    valid_until timestamptz,
    stations_used integer,
    last_login_at timestamptz,
    must_change_password boolean
)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT
        t.id,
        u.id,
        u.email,
        u.display_name,
        u.phone,
        t.name,
        u.status,
        t.status,
        t.max_stations,
        t.valid_until,
        (
            SELECT count(*)::integer FROM stations s
            WHERE s.tenant_id = t.id AND s.archived_at IS NULL
        ),
        u.last_login_at,
        u.must_change_password
    FROM tenants t
    JOIN users u ON u.tenant_id = t.id AND u.role = 'OWNER'
    WHERE t.kind = 'PARLOR'
    ORDER BY t.name, u.email;
$$;

REVOKE ALL ON FUNCTION tivnox_platform_list_admins() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_platform_list_admins() TO tivnox_app;

CREATE FUNCTION tivnox_platform_create_owner(
    p_tenant uuid,
    p_user uuid,
    p_name text,
    p_email text,
    p_password_hash text,
    p_display_name text,
    p_phone text,
    p_max_stations integer,
    p_valid_until timestamptz,
    p_must_change boolean
)
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    INSERT INTO tenants (id, name, status, kind, max_stations, valid_until)
    VALUES (p_tenant, p_name, 'ACTIVE', 'PARLOR', p_max_stations, p_valid_until);
    INSERT INTO users (id, tenant_id, email, password_hash, role, status, display_name, phone, must_change_password)
    VALUES (p_user, p_tenant, lower(p_email), p_password_hash, 'OWNER', 'ACTIVE', p_display_name, p_phone, coalesce(p_must_change, true));
END;
$$;

REVOKE ALL ON FUNCTION tivnox_platform_create_owner(uuid, uuid, text, text, text, text, text, integer, timestamptz, boolean) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_platform_create_owner(uuid, uuid, text, text, text, text, text, integer, timestamptz, boolean) TO tivnox_app;

CREATE FUNCTION tivnox_platform_update_admin(
    p_tenant uuid,
    p_email text,
    p_display_name text,
    p_phone text,
    p_parlor_name text,
    p_max_stations integer,
    p_valid_until timestamptz
)
RETURNS integer
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    UPDATE tenants
    SET name = coalesce(nullif(trim(p_parlor_name), ''), name),
        max_stations = coalesce(p_max_stations, max_stations),
        valid_until = coalesce(p_valid_until, valid_until)
    WHERE id = p_tenant AND kind = 'PARLOR';
    UPDATE users
    SET email = coalesce(nullif(lower(trim(p_email)), ''), email),
        display_name = coalesce(p_display_name, display_name),
        phone = coalesce(p_phone, phone)
    WHERE tenant_id = p_tenant AND role = 'OWNER';
    RETURN 1;
END;
$$;

REVOKE ALL ON FUNCTION tivnox_platform_update_admin(uuid, text, text, text, text, integer, timestamptz) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_platform_update_admin(uuid, text, text, text, text, integer, timestamptz) TO tivnox_app;

CREATE FUNCTION tivnox_platform_set_owner_status(p_tenant uuid, p_status text)
RETURNS integer
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
    UPDATE users SET status = p_status
    WHERE tenant_id = p_tenant AND role = 'OWNER' AND status <> 'INVITED';
    SELECT 1;
$$;

REVOKE ALL ON FUNCTION tivnox_platform_set_owner_status(uuid, text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_platform_set_owner_status(uuid, text) TO tivnox_app;

CREATE FUNCTION tivnox_platform_reset_owner_password(p_tenant uuid, p_password_hash text, p_must_change boolean)
RETURNS integer
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    UPDATE users
    SET password_hash = p_password_hash,
        must_change_password = coalesce(p_must_change, true),
        status = CASE WHEN status = 'INVITED' THEN 'ACTIVE' ELSE status END
    WHERE tenant_id = p_tenant AND role = 'OWNER';
    UPDATE refresh_tokens
    SET revoked_at = coalesce(revoked_at, now())
    WHERE tenant_id = p_tenant;
    RETURN 1;
END;
$$;

REVOKE ALL ON FUNCTION tivnox_platform_reset_owner_password(uuid, text, boolean) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_platform_reset_owner_password(uuid, text, boolean) TO tivnox_app;

CREATE FUNCTION tivnox_platform_archive_tenant(p_tenant uuid)
RETURNS integer
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    UPDATE tenants SET status = 'ARCHIVED' WHERE id = p_tenant AND kind = 'PARLOR';
    UPDATE users SET status = 'DISABLED' WHERE tenant_id = p_tenant AND role = 'OWNER';
    UPDATE refresh_tokens SET revoked_at = coalesce(revoked_at, now()) WHERE tenant_id = p_tenant;
    RETURN 1;
END;
$$;

REVOKE ALL ON FUNCTION tivnox_platform_archive_tenant(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_platform_archive_tenant(uuid) TO tivnox_app;

CREATE FUNCTION tivnox_user_must_change_password(p_user uuid)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT coalesce((SELECT u.must_change_password FROM users u WHERE u.id = p_user), false);
$$;

REVOKE ALL ON FUNCTION tivnox_user_must_change_password(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION tivnox_user_must_change_password(uuid) TO tivnox_app;

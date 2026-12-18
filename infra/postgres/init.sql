-- Runs once, on an empty volume, as the postgres superuser.
-- Passwords come from the container environment. Do not put real secrets here.
\getenv owner_password DB_MIGRATION_PASSWORD
\getenv app_password DB_PASSWORD

-- tivnox_owner owns the tables and the SECURITY DEFINER functions. FORCE ROW LEVEL
-- SECURITY applies to the table owner, so this role needs BYPASSRLS or Flyway
-- cannot insert the platform tenant in V7 and login lookup returns no rows.
-- tivnox_app stays NOBYPASSRLS.
CREATE ROLE tivnox_owner LOGIN PASSWORD :'owner_password' NOSUPERUSER NOCREATEDB NOCREATEROLE BYPASSRLS;
CREATE ROLE tivnox_app LOGIN PASSWORD :'app_password' NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;

ALTER DATABASE tivnox OWNER TO tivnox_owner;
GRANT CONNECT ON DATABASE tivnox TO tivnox_owner;
GRANT CONNECT ON DATABASE tivnox TO tivnox_app;

\connect tivnox
ALTER SCHEMA public OWNER TO tivnox_owner;
GRANT USAGE, CREATE ON SCHEMA public TO tivnox_owner;
GRANT USAGE ON SCHEMA public TO tivnox_app;

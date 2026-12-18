package com.tivnox.server.support;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

final class EmbeddedPostgresProvider implements PostgresProvider {

    private final EmbeddedPostgres postgres;
    private final String jdbcUrl;

    EmbeddedPostgresProvider() {
        try {
            postgres = EmbeddedPostgres.builder().start();
        } catch (Exception exception) {
            throw new IllegalStateException("embedded PostgreSQL failed to start", exception);
        }
        jdbcUrl = "jdbc:postgresql://127.0.0.1:" + postgres.getPort() + "/postgres";
        createRoles();
    }

    private void createRoles() {
        try (Connection connection = DriverManager.getConnection(jdbcUrl, "postgres", "postgres");
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    DO $$
                    BEGIN
                      IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'tivnox_owner') THEN
                        CREATE ROLE tivnox_owner LOGIN PASSWORD 'tivnox_owner_test'
                          NOSUPERUSER NOCREATEDB NOCREATEROLE BYPASSRLS;
                      END IF;
                      IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'tivnox_app') THEN
                        CREATE ROLE tivnox_app LOGIN PASSWORD 'tivnox_app_test'
                          NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
                      END IF;
                    END
                    $$;
                    """);
            statement.execute("ALTER DATABASE postgres OWNER TO tivnox_owner");
            statement.execute("GRANT CONNECT ON DATABASE postgres TO tivnox_owner");
            statement.execute("GRANT CONNECT ON DATABASE postgres TO tivnox_app");
            statement.execute("ALTER SCHEMA public OWNER TO tivnox_owner");
            statement.execute("GRANT USAGE, CREATE ON SCHEMA public TO tivnox_owner");
            statement.execute("GRANT USAGE ON SCHEMA public TO tivnox_app");
        } catch (SQLException exception) {
            throw new IllegalStateException("could not create database roles", exception);
        }
    }

    @Override
    public String jdbcUrl() {
        return jdbcUrl;
    }

    @Override
    public String adminUsername() {
        return "tivnox_owner";
    }

    @Override
    public String adminPassword() {
        return "tivnox_owner_test";
    }

    @Override
    public String appUsername() {
        return "tivnox_app";
    }

    @Override
    public String appPassword() {
        return "tivnox_app_test";
    }

    @Override
    public void close() {
        try {
            postgres.close();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}

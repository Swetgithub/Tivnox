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
        jdbcUrl = postgres.getJdbcUrl("postgres", "postgres");
        createAppRole();
    }

    private void createAppRole() {
        try (Connection connection = DriverManager.getConnection(jdbcUrl, adminUsername(), adminPassword());
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    DO $$
                    BEGIN
                      IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'tivnox_app') THEN
                        CREATE ROLE tivnox_app LOGIN PASSWORD 'tivnox_app_test'
                          NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
                      END IF;
                    END
                    $$;
                    """);
            statement.execute("GRANT CONNECT ON DATABASE postgres TO tivnox_app");
            statement.execute("GRANT USAGE ON SCHEMA public TO tivnox_app");
        } catch (SQLException exception) {
            throw new IllegalStateException("could not create tivnox_app", exception);
        }
    }

    @Override
    public String jdbcUrl() {
        return "jdbc:postgresql://localhost:" + postgres.getPort() + "/postgres";
    }

    @Override
    public String adminUsername() {
        return "postgres";
    }

    @Override
    public String adminPassword() {
        return "postgres";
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

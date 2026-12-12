package com.tivnox.server.support;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

import org.testcontainers.containers.PostgreSQLContainer;

final class TestcontainersPostgresProvider implements PostgresProvider {

    private final PostgreSQLContainer<?> container;

    TestcontainersPostgresProvider() {
        container = new PostgreSQLContainer<>("postgres:17");
        container.start();
        try (Connection connection = DriverManager.getConnection(jdbcUrl(), adminUsername(), adminPassword());
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE ROLE tivnox_app LOGIN PASSWORD 'tivnox_app_test'
                      NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS
                    """);
            statement.execute("GRANT CONNECT ON DATABASE " + container.getDatabaseName() + " TO tivnox_app");
            statement.execute("GRANT USAGE ON SCHEMA public TO tivnox_app");
        } catch (Exception exception) {
            throw new IllegalStateException("could not create tivnox_app", exception);
        }
    }

    @Override
    public String jdbcUrl() {
        return container.getJdbcUrl();
    }

    @Override
    public String adminUsername() {
        return container.getUsername();
    }

    @Override
    public String adminPassword() {
        return container.getPassword();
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
        container.close();
    }
}

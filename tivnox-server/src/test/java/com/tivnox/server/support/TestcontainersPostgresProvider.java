package com.tivnox.server.support;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

import org.testcontainers.postgresql.PostgreSQLContainer;

final class TestcontainersPostgresProvider implements PostgresProvider {

    private final PostgreSQLContainer container;
    private final String jdbcUrl;

    TestcontainersPostgresProvider() {
        container = new PostgreSQLContainer("postgres:17");
        container.start();
        jdbcUrl = ipv4(container.getJdbcUrl());
        try (Connection connection = DriverManager.getConnection(
                jdbcUrl, container.getUsername(), container.getPassword());
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE ROLE tivnox_owner LOGIN PASSWORD 'tivnox_owner_test'
                      NOSUPERUSER NOCREATEDB NOCREATEROLE BYPASSRLS
                    """);
            statement.execute("""
                    CREATE ROLE tivnox_app LOGIN PASSWORD 'tivnox_app_test'
                      NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS
                    """);
            statement.execute("ALTER DATABASE " + container.getDatabaseName() + " OWNER TO tivnox_owner");
            statement.execute("GRANT CONNECT ON DATABASE " + container.getDatabaseName() + " TO tivnox_owner");
            statement.execute("GRANT CONNECT ON DATABASE " + container.getDatabaseName() + " TO tivnox_app");
            statement.execute("ALTER SCHEMA public OWNER TO tivnox_owner");
            statement.execute("GRANT USAGE, CREATE ON SCHEMA public TO tivnox_owner");
            statement.execute("GRANT USAGE ON SCHEMA public TO tivnox_app");
        } catch (Exception exception) {
            throw new IllegalStateException("could not create database roles", exception);
        }
    }

    private static String ipv4(String url) {
        return url.replace("://localhost:", "://127.0.0.1:");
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
        container.close();
    }
}

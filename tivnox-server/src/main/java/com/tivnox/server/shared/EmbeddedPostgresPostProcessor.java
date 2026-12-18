package com.tivnox.server.shared;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

/**
 * Starts embedded PostgreSQL only when {@code tivnox.postgres.embedded=true}.
 * Used so the Console can run against the dev profile without Docker. See ADR 0006.
 */
public class EmbeddedPostgresPostProcessor implements EnvironmentPostProcessor, Ordered {

    private static EmbeddedPostgres postgres;

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String flag = environment.getProperty("tivnox.postgres.embedded");
        if (flag == null) {
            flag = System.getenv("TIVNOX_POSTGRES_EMBEDDED");
        }
        if (!"true".equalsIgnoreCase(flag)) {
            return;
        }
        if (postgres == null) {
            try {
                String dataDir = environment.getProperty("tivnox.data-dir");
                if (dataDir == null || dataDir.isBlank()) {
                    dataDir = System.getenv("TIVNOX_DATA_DIR");
                }
                if (dataDir == null || dataDir.isBlank()) {
                    dataDir = ".tivnox-data";
                }
                java.nio.file.Path directory = java.nio.file.Path.of(dataDir).toAbsolutePath();
                java.nio.file.Files.createDirectories(directory);
                postgres = EmbeddedPostgres.builder()
                        .setDataDirectory(directory.toFile())
                        .setCleanDataDirectory(false)
                        .start();
            } catch (Exception exception) {
                throw new IllegalStateException("embedded PostgreSQL failed to start", exception);
            }
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    postgres.close();
                } catch (Exception exception) {
                    // The process is already exiting.
                }
            }));
        }
        String url = "jdbc:postgresql://localhost:" + postgres.getPort() + "/postgres";
        createAppRole(url);
        Map<String, Object> map = new HashMap<>();
        map.put("spring.datasource.url", url);
        map.put("spring.datasource.username", "tivnox_app");
        map.put("spring.datasource.password", "tivnox_app_test");
        map.put("tivnox.migration.url", url);
        map.put("tivnox.migration.username", "postgres");
        map.put("tivnox.migration.password", "postgres");
        environment.getPropertySources().addFirst(new MapPropertySource("embedded-postgres", map));
        System.setProperty("spring.datasource.url", url);
        System.setProperty("spring.datasource.username", "tivnox_app");
        System.setProperty("spring.datasource.password", "tivnox_app_test");
        System.setProperty("tivnox.migration.url", url);
        System.setProperty("tivnox.migration.username", "postgres");
        System.setProperty("tivnox.migration.password", "postgres");
    }

    private static void createAppRole(String url) {
        try (Connection connection = DriverManager.getConnection(url, "postgres", "postgres");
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
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}

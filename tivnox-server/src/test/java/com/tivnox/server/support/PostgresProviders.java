package com.tivnox.server.support;

public final class PostgresProviders {

    private static PostgresProvider provider;

    private PostgresProviders() {
    }

    public static synchronized PostgresProvider get() {
        if (provider == null) {
            String mode = System.getenv().getOrDefault("TIVNOX_PG_PROVIDER", "auto");
            provider = switch (mode) {
                case "testcontainers" -> new TestcontainersPostgresProvider();
                case "embedded" -> new EmbeddedPostgresProvider();
                default -> new EmbeddedPostgresProvider();
            };
            Runtime.getRuntime().addShutdownHook(new Thread(provider::close));
        }
        return provider;
    }
}

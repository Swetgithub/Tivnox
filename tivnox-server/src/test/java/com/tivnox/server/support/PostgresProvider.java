package com.tivnox.server.support;

public interface PostgresProvider extends AutoCloseable {

    String jdbcUrl();

    String adminUsername();

    String adminPassword();

    String appUsername();

    String appPassword();

    @Override
    void close();
}

package com.tivnox.server.tenancy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;

import javax.sql.DataSource;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.flyway.FlywayDataSource;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;

import com.tivnox.server.shared.TenantContext;
import com.zaxxer.hikari.HikariDataSource;

@Configuration
public class TenancyDataConfig {

    @Bean
    @Primary
    DataSource appDataSource(
            @Value("${spring.datasource.url}") String url,
            @Value("${spring.datasource.username}") String username,
            @Value("${spring.datasource.password}") String password) {
        HikariDataSource hikari = DataSourceBuilder.create()
                .type(HikariDataSource.class)
                .url(url)
                .username(username)
                .password(password)
                .build();
        hikari.setPoolName("tivnox-app");
        return hikari;
    }

    @Bean
    @FlywayDataSource
    DataSource flywayDataSource(
            @Value("${tivnox.migration.url}") String url,
            @Value("${tivnox.migration.username}") String username,
            @Value("${tivnox.migration.password}") String password) {
        return DataSourceBuilder.create().url(url).username(username).password(password).build();
    }

    @Bean
    PlatformTransactionManager transactionManager(DataSource appDataSource, TenantContext tenantContext) {
        return new RlsTransactionManager(appDataSource, tenantContext);
    }

    static final class RlsTransactionManager extends DataSourceTransactionManager {

        private final TenantContext tenantContext;

        RlsTransactionManager(DataSource dataSource, TenantContext tenantContext) {
            super(dataSource);
            this.tenantContext = tenantContext;
        }

        @Override
        protected void prepareTransactionalConnection(Connection connection, TransactionDefinition definition)
                throws SQLException {
            super.prepareTransactionalConnection(connection, definition);
            UUID tenantId = tenantContext.current();
            String value = tenantId == null ? "00000000-0000-0000-0000-000000000000" : tenantId.toString();
            try (PreparedStatement statement = connection.prepareStatement(
                    "select set_config('app.tenant_id', ?, true)")) {
                statement.setString(1, value);
                statement.execute();
            }
        }
    }
}

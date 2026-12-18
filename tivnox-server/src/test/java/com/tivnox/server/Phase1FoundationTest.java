package com.tivnox.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import com.tivnox.server.shared.TenantContext;
import com.tivnox.server.support.PostgresProvider;
import com.tivnox.server.support.PostgresProviders;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase1FoundationTest {

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        PostgresProvider provider = PostgresProviders.get();
        registry.add("spring.datasource.url", provider::jdbcUrl);
        registry.add("spring.datasource.username", provider::appUsername);
        registry.add("spring.datasource.password", provider::appPassword);
        registry.add("tivnox.migration.url", provider::jdbcUrl);
        registry.add("tivnox.migration.username", provider::adminUsername);
        registry.add("tivnox.migration.password", provider::adminPassword);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private TenantContext tenantContext;

    @Autowired
    @Qualifier("flywayDataSource")
    private javax.sql.DataSource adminDataSource;

    @Test
    void healthIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void migrationsRunAsTheOwnerAndTheAppRoleCannotBypassRowSecurity() {
        String owner = new JdbcTemplate(adminDataSource).queryForObject("select current_user", String.class);
        Boolean ownerSuper = new JdbcTemplate(adminDataSource).queryForObject(
                "select rolsuper from pg_roles where rolname = current_user", Boolean.class);
        Boolean ownerBypass = new JdbcTemplate(adminDataSource).queryForObject(
                "select rolbypassrls from pg_roles where rolname = current_user", Boolean.class);
        Boolean appBypass = jdbc.queryForObject(
                "select rolbypassrls from pg_roles where rolname = current_user", Boolean.class);
        Integer platformTenants = new JdbcTemplate(adminDataSource).queryForObject(
                "select count(*) from tenants where id = '11111111-1111-4111-8111-111111111111'", Integer.class);

        assertThat(owner).isEqualTo("tivnox_owner");
        assertThat(ownerSuper).isFalse();
        assertThat(ownerBypass).isTrue();
        assertThat(appBypass).isFalse();
        assertThat(platformTenants).isEqualTo(1);
    }

    @Test
    void modulithBoundariesHold() {
        org.springframework.modulith.core.ApplicationModules.of(TivnoxServerApplication.class).verify();
    }

    @Test
    void tenantCannotReadAnotherTenantsUsersEvenWithoutAWhereClause() {
        UUID tenantA = insertTenant("Parlor A");
        UUID tenantB = insertTenant("Parlor B");
        insertUser(tenantA, "a@parlor.test");
        insertUser(tenantB, "b@parlor.test");

        tenantContext.set(tenantA);
        Integer visible = transactions.execute(status ->
                jdbc.queryForObject("select count(*) from users", Integer.class));
        tenantContext.clear();

        assertThat(visible).isEqualTo(1);
    }

    @Test
    void tenantCannotUpdateAnotherTenantsUser() {
        UUID tenantA = insertTenant("Parlor C");
        UUID tenantB = insertTenant("Parlor D");
        UUID userB = insertUser(tenantB, "d@parlor.test");

        tenantContext.set(tenantA);
        Integer updated = transactions.execute(status ->
                jdbc.update("update users set status = 'DISABLED' where id = ?", userB));
        tenantContext.clear();

        assertThat(updated).isZero();
    }

    private UUID insertTenant(String name) {
        return new JdbcTemplate(adminDataSource).queryForObject(
                "insert into tenants (name, status) values (?, 'ACTIVE') returning id",
                UUID.class,
                name);
    }

    private UUID insertUser(UUID tenantId, String email) {
        return new JdbcTemplate(adminDataSource).queryForObject(
                "insert into users (tenant_id, email, password_hash, role, status) values (?, ?, 'x', 'OWNER', 'ACTIVE') returning id",
                UUID.class,
                tenantId,
                email);
    }
}

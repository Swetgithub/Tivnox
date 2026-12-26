package com.tivnox.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tivnox.server.identity.LoginRateLimiter;
import com.tivnox.server.identity.OperatorService;
import com.tivnox.server.identity.PasswordPolicy;
import com.tivnox.server.identity.TotpService;
import com.tivnox.server.support.PostgresProvider;
import com.tivnox.server.support.PostgresProviders;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ConsoleAdminTest {

    private static final String PASSWORD = "correct-horse-1";
    private static final String NEXT = "correct-horse-2";
    private static final String TEMP = "temporary-pass-9";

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
    private ObjectMapper json;
    @Autowired
    private OperatorService operator;
    @Autowired
    private PasswordPolicy passwords;
    @Autowired
    private TotpService totp;
    @Autowired
    private LoginRateLimiter rateLimiter;
    @Autowired
    @Qualifier("flywayDataSource")
    private DataSource adminDataSource;

    private JdbcTemplate admin;

    @BeforeEach
    void reset() {
        rateLimiter.reset();
        admin = new JdbcTemplate(adminDataSource);
    }

    @Test
    void superAdminEnsureRotatesPasswordAndRejectsWeakValues() throws Exception {
        String email = "ensure-" + UUID.randomUUID() + "@platform.test";
        operator.ensurePlatformAdmin(email, PASSWORD);
        login(email, PASSWORD);
        operator.ensurePlatformAdmin(email, NEXT);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized());
        login(email, NEXT);
        Integer count = admin.queryForObject("select count(*) from users where email = ?", Integer.class, email);
        assertThat(count).isEqualTo(1);
        assertThatThrownBy(() -> operator.ensurePlatformAdmin(email, "short"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("password policy");
        assertThatThrownBy(() -> passwords.requireStartupPassword("password"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void resetTwoFactorClearsTotpForPlatformAdmin() throws Exception {
        String email = "reset2fa-" + UUID.randomUUID() + "@platform.test";
        operator.createPlatformAdmin(email, PASSWORD);
        String token = login(email, PASSWORD);
        mockMvc.perform(post("/api/v1/auth/2fa/setup").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        admin.update("update users set totp_enabled = true where email = ?", email);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("TOTP_REQUIRED"));
        operator.resetPlatformAdminTotp(email);
        login(email, PASSWORD);
        Boolean enabled = admin.queryForObject("select totp_enabled from users where email = ?", Boolean.class, email);
        assertThat(enabled).isFalse();
    }

    @Test
    void wrongTotpIsDistinctFromWrongPassword() throws Exception {
        String email = "totp-msg-" + UUID.randomUUID() + "@platform.test";
        operator.createPlatformAdmin(email, PASSWORD);
        String token = login(email, PASSWORD);
        String setup = mockMvc.perform(post("/api/v1/auth/2fa/setup").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String secret = json.readTree(setup).get("secret").asText();
        String code = currentCode(secret);
        mockMvc.perform(post("/api/v1/auth/2fa/enable")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"wrong-password-1\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("AUTH_FAILED"));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"totp\":\"000000\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("TOTP_INVALID"));
    }

    @Test
    void directCreateForcedChangeEditDisableAndIsolation() throws Exception {
        String adminEmail = "admin-" + UUID.randomUUID() + "@platform.test";
        operator.createPlatformAdmin(adminEmail, PASSWORD);
        String adminToken = login(adminEmail, PASSWORD);

        String ownerEmail = "owner-" + UUID.randomUUID() + "@direct.test";
        Instant until = Instant.now().plusSeconds(20L * 24 * 3600);
        MvcResult created = mockMvc.perform(post("/api/v1/platform/admins")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + ownerEmail + "\",\"displayName\":\"Asha\",\"parlorName\":\"Direct parlor\",\"phone\":\"999\",\"maxStations\":3,\"validUntil\":\"" + until + "\",\"password\":\"" + TEMP + "\",\"mustChangePassword\":true}"))
                .andExpect(status().isOk())
                .andReturn();
        String tenantId = json.readTree(created.getResponse().getContentAsString()).get("tenant_id").asText();

        mockMvc.perform(get("/api/v1/platform/admins").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains(ownerEmail, "Direct parlor"));

        String ownerToken = login(ownerEmail, TEMP);
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("\"mustChangePassword\":true"));
        mockMvc.perform(get("/api/v1/stations").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isForbidden())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("PASSWORD_CHANGE_REQUIRED"));
        mockMvc.perform(post("/api/v1/auth/password")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + TEMP + "\",\"newPassword\":\"" + NEXT + "\"}"))
                .andExpect(status().isNoContent());
        ownerToken = login(ownerEmail, NEXT);
        mockMvc.perform(get("/api/v1/stations").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/platform/admins/" + tenantId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Asha R\",\"parlorName\":\"Renamed parlor\",\"maxStations\":4}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/platform/admins?q=renamed").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("Renamed parlor"));

        mockMvc.perform(post("/api/v1/platform/admins/" + tenantId + "/disable")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + ownerEmail + "\",\"password\":\"" + NEXT + "\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/platform/admins/" + tenantId + "/enable")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        login(ownerEmail, NEXT);

        mockMvc.perform(get("/api/v1/platform/admins").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isForbidden());

        String otherEmail = "other-" + UUID.randomUUID() + "@direct.test";
        operator.createTenantAndOwner("Other parlor", otherEmail, PASSWORD);
        String otherToken = login(otherEmail, PASSWORD);
        mockMvc.perform(get("/api/v1/platform/admins").header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/platform/admins")
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"x-" + UUID.randomUUID() + "@direct.test\",\"parlorName\":\"Nope\",\"maxStations\":1,\"validUntil\":\"" + until + "\",\"password\":\"" + TEMP + "\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/platform/admins/" + tenantId + "/archive")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + ownerEmail + "\",\"password\":\"" + NEXT + "\"}"))
                .andExpect(status().isUnauthorized());
        String archived = admin.queryForObject("select status from tenants where id = ?::uuid", String.class, tenantId);
        assertThat(archived).isEqualTo("ARCHIVED");
    }

    private String login(String email, String password) throws Exception {
        return json.readTree(mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("access_token").asText();
    }

    private String currentCode(String secret) {
        for (int value = 0; value < 1_000_000; value++) {
            String candidate = String.format("%06d", value);
            if (totp.matches(secret, candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("no totp code");
    }
}

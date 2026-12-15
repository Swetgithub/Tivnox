package com.tivnox.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tivnox.server.identity.LoginRateLimiter;
import com.tivnox.server.identity.OperatorService;
import com.tivnox.server.identity.TotpService;
import com.tivnox.server.shared.TenantContext;
import com.tivnox.server.shared.TenantGuc;
import com.tivnox.server.support.PostgresProvider;
import com.tivnox.server.support.PostgresProviders;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase7TotpTest {

    private static final String PASSWORD = "correct-horse-1";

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
    private LoginRateLimiter rateLimiter;
    @Autowired
    private TotpService totp;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TransactionTemplate transactions;
    @Autowired
    private TenantContext tenantContext;

    @BeforeEach
    void resetLimiter() {
        rateLimiter.reset();
    }

    @Test
    void ownerEnrolsWithEncryptedSecretAndRecoveryCodeWorksOnce() throws Exception {
        String email = "owner-" + UUID.randomUUID() + "@totp.test";
        operator.createTenantAndOwner("Totp", email, PASSWORD);
        String token = login(email, null);

        String setup = mockMvc.perform(post("/api/v1/auth/2fa/setup").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String secret = json.readTree(setup).get("secret").asText();
        assertThat(json.readTree(setup).get("otpauth_uri").asText()).contains("otpauth://totp/");

        String code = currentCode(secret);
        String enabled = mockMvc.perform(post("/api/v1/auth/2fa/enable")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode recovery = json.readTree(enabled).get("recovery_codes");
        assertThat(recovery.size()).isEqualTo(8);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("TOTP_REQUIRED"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"totp\":\"" + currentCode(secret) + "\"}"))
                .andExpect(status().isOk());

        String recoveryCode = recovery.get(0).asText();
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"totp\":\"" + recoveryCode + "\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"totp\":\"" + recoveryCode + "\"}"))
                .andExpect(status().isUnauthorized());

        byte[] stored = secretAtRest(token);
        assertThat(stored).isNotNull();
        assertThat(new String(stored)).doesNotContain(secret);
        assertThat(totp.decrypt(stored)).isEqualTo(secret);
    }

    @Test
    void staffCannotEnrol() throws Exception {
        String email = "owner-" + UUID.randomUUID() + "@totp-staff.test";
        operator.createTenantAndOwner("TotpStaff", email, PASSWORD);
        String owner = login(email, null);
        String staffEmail = "staff-" + UUID.randomUUID() + "@totp-staff.test";
        mockMvc.perform(post("/api/v1/staff")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + staffEmail + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk());
        String staff = login(staffEmail, null);
        mockMvc.perform(post("/api/v1/auth/2fa/setup").header("Authorization", "Bearer " + staff))
                .andExpect(status().isForbidden());
    }

    private String login(String email, String code) throws Exception {
        String body = code == null
                ? "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"
                : "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"totp\":\"" + code + "\"}";
        return json.readTree(mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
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

    private byte[] secretAtRest(String accessToken) {
        String tid = accessToken.split("\\.")[1];
        String jsonPart = new String(java.util.Base64.getUrlDecoder().decode(tid));
        String tenant = jsonPart.replaceAll(".*\"tid\":\"([^\"]+)\".*", "$1");
        UUID tenantId = UUID.fromString(tenant);
        tenantContext.set(tenantId);
        try {
            return transactions.execute(status -> {
                TenantGuc.apply(jdbc, tenantId);
                return jdbc.queryForObject("select totp_secret_enc from users where totp_enabled = true", byte[].class);
            });
        } finally {
            tenantContext.clear();
        }
    }
}

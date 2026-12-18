package com.tivnox.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tivnox.server.identity.LoginRateLimiter;
import com.tivnox.server.identity.OperatorService;
import com.tivnox.server.identity.TotpService;
import com.tivnox.server.mail.EmailSender;
import com.tivnox.server.support.PostgresProvider;
import com.tivnox.server.support.PostgresProviders;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase22InviteTest {

    private static final String PASSWORD = "correct-horse-1";
    private static final String NEXT = "correct-horse-2";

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
    private TotpService totp;
    @Autowired
    private LoginRateLimiter rateLimiter;
    @Autowired
    @Qualifier("flywayDataSource")
    private DataSource adminDataSource;
    @MockitoBean
    private EmailSender mail;

    private JdbcTemplate admin;

    @BeforeEach
    void reset() {
        rateLimiter.reset();
        admin = new JdbcTemplate(adminDataSource);
    }

    @Test
    void rolesInvitesResetsEntitlementsAndPlatformIsolation() throws Exception {
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@x.test\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized());

        String adminEmail = "admin-" + UUID.randomUUID() + "@platform.test";
        operator.createPlatformAdmin(adminEmail, PASSWORD);
        String adminToken = enrollPlatform(adminEmail);

        mockMvc.perform(get("/api/v1/platform/tenants").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        String ownerEmail = "owner-" + UUID.randomUUID() + "@invite.test";
        operator.createTenantAndOwner("Owner parlor", ownerEmail, PASSWORD);
        String ownerToken = login(ownerEmail, PASSWORD, null);
        mockMvc.perform(get("/api/v1/platform/tenants").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isForbidden());

        MvcResult staffCreated = mockMvc.perform(post("/api/v1/staff")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"staff-" + UUID.randomUUID() + "@invite.test\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String staffToken = login(json.readTree(staffCreated.getResponse().getContentAsString()).get("email").asText(), PASSWORD, null);
        mockMvc.perform(get("/api/v1/platform/tenants").header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/stations").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        String invited = "new-" + UUID.randomUUID() + "@invite.test";
        Instant until = Instant.now().plusSeconds(30L * 24 * 3600);
        MvcResult invitedResult = mockMvc.perform(post("/api/v1/platform/tenants")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + invited + "\",\"parlorName\":\"Invited parlor\",\"maxStations\":1,\"validUntil\":\"" + until + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode inviteBody = json.readTree(invitedResult.getResponse().getContentAsString());
        String tenantId = inviteBody.get("tenant_id").asText();
        String inviteToken = tokenFrom(inviteBody.get("invite_url").asText());

        mockMvc.perform(post("/api/v1/auth/invite")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + inviteToken + "\",\"password\":\"" + NEXT + "\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/auth/invite")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + inviteToken + "\",\"password\":\"" + NEXT + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("TOKEN_INVALID"));
        String invitedOwner = login(invited, NEXT, null);

        mockMvc.perform(get("/api/v1/platform/tenants/" + tenantId + "/stations")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/stations").header("Authorization", "Bearer " + invitedOwner))
                .andExpect(status().isOk())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).doesNotContain("Owner parlor"));

        String expiredInvite = "exp-" + UUID.randomUUID() + "@invite.test";
        MvcResult expiredResult = mockMvc.perform(post("/api/v1/platform/tenants")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + expiredInvite + "\",\"parlorName\":\"Expired invite\",\"maxStations\":2,\"validUntil\":\"" + until + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String expiredToken = tokenFrom(json.readTree(expiredResult.getResponse().getContentAsString()).get("invite_url").asText());
        admin.update("update auth_tokens set expires_at = now() - interval '1 hour' where used_at is null");
        mockMvc.perform(post("/api/v1/auth/invite")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + expiredToken + "\",\"password\":\"" + NEXT + "\"}"))
                .andExpect(status().isBadRequest());

        MvcResult knownForgot = mockMvc.perform(post("/api/v1/auth/forgot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + ownerEmail + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult unknownForgot = mockMvc.perform(post("/api/v1/auth/forgot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"missing-" + UUID.randomUUID() + "@invite.test\"}"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(knownForgot.getResponse().getContentAsString()).isEqualTo(unknownForgot.getResponse().getContentAsString());

        ArgumentCaptor<String> bodies = ArgumentCaptor.forClass(String.class);
        verify(mail, atLeastOnce()).send(anyString(), anyString(), bodies.capture());
        String resetToken = bodies.getAllValues().stream()
                .filter(body -> body.contains("/reset?token="))
                .map(body -> body.substring(body.indexOf("/reset?token=") + "/reset?token=".length()).trim())
                .findFirst()
                .orElseThrow();

        MvcResult ownerLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + ownerEmail + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String refresh = cookieValue(ownerLogin.getResponse().getHeader("Set-Cookie"));
        mockMvc.perform(post("/api/v1/auth/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + resetToken + "\",\"password\":\"" + NEXT + "\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/auth/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + resetToken + "\",\"password\":\"" + NEXT + "\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("Origin", "http://localhost:5173")
                        .header("X-Tivnox-Request", "1")
                        .cookie(new jakarta.servlet.http.Cookie("tivnox_refresh", refresh)))
                .andExpect(status().isUnauthorized());
        login(ownerEmail, NEXT, null);

        mockMvc.perform(post("/api/v1/platform/tenants/" + tenantId + "/suspend")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + invited + "\",\"password\":\"" + NEXT + "\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/platform/tenants/" + tenantId + "/reactivate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        invitedOwner = login(invited, NEXT, null);

        pair(invitedOwner, "PS5-A");
        Started second = startPairing();
        mockMvc.perform(post("/api/v1/stations/pair")
                        .header("Authorization", "Bearer " + invitedOwner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + second.code + "\",\"name\":\"PS5-B\"}"))
                .andExpect(status().isConflict())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("STATION_LIMIT"));

        admin.update("update tenants set valid_until = now() - interval '4 days' where id = ?::uuid", tenantId);
        UUID stationId = firstStation(invitedOwner);
        mockMvc.perform(post("/api/v1/stations/" + stationId + "/sessions")
                        .header("Authorization", "Bearer " + invitedOwner)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paid_minutes\":30,\"grace_minutes\":10}"))
                .andExpect(status().isForbidden())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("SUBSCRIPTION_INACTIVE"));

        mockMvc.perform(patch("/api/v1/auth/profile")
                        .header("Authorization", "Bearer " + invitedOwner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Ravi\",\"phone\":\"999\",\"parlorName\":\"Renamed parlor\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + invitedOwner))
                .andExpect(status().isOk())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("Renamed parlor", "Ravi"));

        mockMvc.perform(post("/api/v1/platform/tenants/" + tenantId + "/payments")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amountPaise\":10000,\"paidOn\":\"2026-12-01\",\"mode\":\"UPI\",\"reference\":\"R1\",\"periodStart\":\"2026-12-01\",\"periodEnd\":\"2026-12-31\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/audit").header("Authorization", "Bearer " + invitedOwner))
                .andExpect(status().isOk())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("PAYMENT_RECORDED"));
    }

    private String enrollPlatform(String email) throws Exception {
        String token = login(email, PASSWORD, null);
        String setup = mockMvc.perform(post("/api/v1/auth/2fa/setup").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String secret = json.readTree(setup).get("secret").asText();
        mockMvc.perform(post("/api/v1/auth/2fa/enable")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + currentCode(secret) + "\"}"))
                .andExpect(status().isOk());
        return login(email, PASSWORD, currentCode(secret));
    }

    private String login(String email, String password, String code) throws Exception {
        String body = code == null
                ? "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"
                : "{\"email\":\"" + email + "\",\"password\":\"" + password + "\",\"totp\":\"" + code + "\"}";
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

    private void pair(String owner, String name) throws Exception {
        Started pairing = startPairing();
        mockMvc.perform(post("/api/v1/stations/pair")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + pairing.code + "\",\"name\":\"" + name + "\"}"))
                .andExpect(status().isOk());
    }

    private Started startPairing() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/device/pairing/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"installation_id\":\"" + UUID.randomUUID() + "\",\"platform\":\"test\",\"app_version\":\"1\",\"capabilities\":[\"local_timer\"]}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = json.readTree(created.getResponse().getContentAsString());
        return new Started(body.get("code").asText());
    }

    private UUID firstStation(String owner) throws Exception {
        JsonNode page = json.readTree(mockMvc.perform(get("/api/v1/stations").header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        return UUID.fromString(page.get("items").get(0).get("id").asText());
    }

    private static String tokenFrom(String url) {
        return url.substring(url.indexOf("token=") + 6);
    }

    private static String cookieValue(String setCookie) {
        return setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';'));
    }

    private record Started(String code) {
    }
}

package com.tivnox.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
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
import com.tivnox.server.support.PostgresProvider;
import com.tivnox.server.support.PostgresProviders;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase2IdentityTest {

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
    private PasswordPolicy passwords;
    @Autowired
    private JwtDecoder jwtDecoder;
    @Autowired
    private LoginRateLimiter rateLimiter;

    @BeforeEach
    void resetLimiter() {
        rateLimiter.reset();
    }

    @Test
    void passwordPolicyUsesArgon2idAndRejectsCommonOrShortPasswords() {
        String hash = passwords.encoder().encode(PASSWORD);
        assertThat(hash).doesNotContain(PASSWORD);
        assertThat(hash.toLowerCase()).contains("argon2");
        org.junit.jupiter.api.Assertions.assertThrows(com.tivnox.server.shared.ApiException.class,
                () -> passwords.check("short"));
        org.junit.jupiter.api.Assertions.assertThrows(com.tivnox.server.shared.ApiException.class,
                () -> passwords.check("password1234"));
    }

    @Test
    void loginRefreshLogoutAndReuseDetection() throws Exception {
        String email = "owner-" + UUID.randomUUID() + "@a.test";
        operator.createTenantAndOwner("Parlor " + email, email, PASSWORD);
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String setCookie = login.getResponse().getHeader("Set-Cookie");
        assertThat(setCookie).contains("HttpOnly", "Secure", "SameSite=Strict");
        assertThat(setCookie.toLowerCase()).doesNotContain("access_token");
        String refresh = setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';'));
        JsonNode body = json.readTree(login.getResponse().getContentAsString());
        Jwt jwt = jwtDecoder.decode(body.get("access_token").asText());
        assertThat(jwt.getClaimAsString("role")).isEqualTo("OWNER");
        assertThat(jwt.getClaimAsString("tid")).isNotBlank();
        assertThat(jwt.getExpiresAt()).isAfter(jwt.getIssuedAt().plusSeconds(14 * 60));

        MvcResult refreshed = mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("Origin", "http://localhost:5173")
                        .header("X-Tivnox-Request", "1")
                        .cookie(new jakarta.servlet.http.Cookie("tivnox_refresh", refresh)))
                .andExpect(status().isOk())
                .andReturn();
        String refresh2 = cookieValue(refreshed.getResponse().getHeader("Set-Cookie"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("Origin", "http://localhost:5173")
                        .header("X-Tivnox-Request", "1")
                        .cookie(new jakarta.servlet.http.Cookie("tivnox_refresh", refresh)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("Origin", "http://localhost:5173")
                        .header("X-Tivnox-Request", "1")
                        .cookie(new jakarta.servlet.http.Cookie("tivnox_refresh", refresh2)))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(new jakarta.servlet.http.Cookie("tivnox_refresh", refresh2)))
                .andExpect(status().isForbidden());

        String access = json.readTree(refreshed.getResponse().getContentAsString()).get("access_token").asText();
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk());
    }

    @Test
    void staffCannotCallOwnerEndpointsAndOtherTenantIsHidden() throws Exception {
        String ownerEmail = "owner-" + UUID.randomUUID() + "@b.test";
        String otherEmail = "owner-" + UUID.randomUUID() + "@c.test";
        operator.createTenantAndOwner("One", ownerEmail, PASSWORD);
        operator.createTenantAndOwner("Two", otherEmail, PASSWORD);
        String ownerToken = tokenFor(ownerEmail);
        String otherToken = tokenFor(otherEmail);

        MvcResult created = mockMvc.perform(post("/api/v1/staff")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"staff-" + UUID.randomUUID() + "@b.test\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String staffEmail = json.readTree(created.getResponse().getContentAsString()).get("email").asText();
        UUID staffId = UUID.fromString(json.readTree(created.getResponse().getContentAsString()).get("id").asText());
        String staffToken = tokenFor(staffEmail);

        mockMvc.perform(post("/api/v1/staff")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nope@b.test\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/audit").header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/staff/" + staffId)
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isNotFound());

        String audit = mockMvc.perform(get("/api/v1/audit").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(audit).contains("STAFF_CREATED");
        assertThat(audit).doesNotContain(PASSWORD);
    }

    @Test
    void loginIsRateLimitedAndUnknownFieldsAreRejected() throws Exception {
        String email = "owner-" + UUID.randomUUID() + "@d.test";
        operator.createTenantAndOwner("Limit", email, PASSWORD);
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\",\"password\":\"wrong-password-1\"}"))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"wrong-password-1\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(result -> assertThat(result.getResponse().getHeader("Retry-After")).isNotBlank())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("retry_after"));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"extra\":true}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("\"errors\""));
    }

    @Test
    void logoutRevokesTheFamilyAndPasswordChangeInvalidatesTheOldPassword() throws Exception {
        String email = "owner-" + UUID.randomUUID() + "@e.test";
        operator.createTenantAndOwner("Rotate", email, PASSWORD);
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String refresh = cookieValue(login.getResponse().getHeader("Set-Cookie"));
        String access = json.readTree(login.getResponse().getContentAsString()).get("access_token").asText();

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + access)
                        .header("Origin", "http://localhost:5173")
                        .header("X-Tivnox-Request", "1")
                        .cookie(new jakarta.servlet.http.Cookie("tivnox_refresh", refresh)))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("Origin", "http://localhost:5173")
                        .header("X-Tivnox-Request", "1")
                        .cookie(new jakarta.servlet.http.Cookie("tivnox_refresh", refresh)))
                .andExpect(status().isUnauthorized());

        MvcResult again = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String access2 = json.readTree(again.getResponse().getContentAsString()).get("access_token").asText();
        mockMvc.perform(post("/api/v1/auth/password")
                        .header("Authorization", "Bearer " + access2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"correct-horse-2\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"correct-horse-2\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void ownerCanReadAndUpdateTenantSettingsAndStaffCannot() throws Exception {
        String ownerEmail = "owner-" + UUID.randomUUID() + "@f.test";
        String otherEmail = "owner-" + UUID.randomUUID() + "@g.test";
        operator.createTenantAndOwner("Settings", ownerEmail, PASSWORD);
        operator.createTenantAndOwner("Other", otherEmail, PASSWORD);
        String ownerToken = tokenFor(ownerEmail);
        String otherToken = tokenFor(otherEmail);

        String defaults = mockMvc.perform(get("/api/v1/settings").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(defaults).contains("\"final_warning_enabled\":true", "\"default_grace_minutes\":10");

        MvcResult created = mockMvc.perform(post("/api/v1/staff")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"staff-" + UUID.randomUUID() + "@f.test\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String staffToken = tokenFor(json.readTree(created.getResponse().getContentAsString()).get("email").asText());
        mockMvc.perform(get("/api/v1/settings").header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/settings")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"default_grace_minutes\":61}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/v1/settings")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"final_warning_enabled\":false,\"default_grace_minutes\":15,\"extra\":true}"))
                .andExpect(status().isBadRequest());

        String updated = mockMvc.perform(patch("/api/v1/settings")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"final_warning_enabled\":false,\"default_grace_minutes\":15}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(updated).contains("\"final_warning_enabled\":false", "\"default_grace_minutes\":15");

        String otherView = mockMvc.perform(get("/api/v1/settings").header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(otherView).contains("\"final_warning_enabled\":true", "\"default_grace_minutes\":10");
    }

    private String tokenFor(String email) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return json.readTree(login.getResponse().getContentAsString()).get("access_token").asText();
    }

    private static String cookieValue(String setCookie) {
        return setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';'));
    }
}

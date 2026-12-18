package com.tivnox.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tivnox.server.identity.OperatorService;
import com.tivnox.server.support.PostgresProvider;
import com.tivnox.server.support.PostgresProviders;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TimeScaleDefaultTest {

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

    @Test
    void testProfileDoesNotCompressMinutesAndMeExposesScaleOne() throws Exception {
        String email = "scale-" + UUID.randomUUID() + "@tivnox.test";
        operator.createTenantAndOwner("Scale", email, PASSWORD);
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String token = json.readTree(login.getResponse().getContentAsString()).get("access_token").asText();
        String me = mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(me).contains("\"timeScale\":1");

        MvcResult pairing = mockMvc.perform(post("/api/v1/device/pairing/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"installation_id\":\"" + UUID.randomUUID()
                                + "\",\"platform\":\"android\",\"app_version\":\"1.0.0\",\"capabilities\":[\"overlay\",\"local_timer\"]}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode pairBody = json.readTree(pairing.getResponse().getContentAsString());
        mockMvc.perform(post("/api/v1/stations/pair")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + pairBody.get("code").asText() + "\",\"name\":\"PS5-90\"}"))
                .andExpect(status().isOk());
        String stations = mockMvc.perform(get("/api/v1/stations").header("Authorization", "Bearer " + token))
                .andReturn().getResponse().getContentAsString();
        String stationId = json.readTree(stations).get("items").get(0).get("id").asText();
        MvcResult started = mockMvc.perform(post("/api/v1/stations/" + stationId + "/sessions")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paid_minutes\":1,\"grace_minutes\":1}"))
                .andExpect(status().isAccepted())
                .andReturn();
        JsonNode session = json.readTree(started.getResponse().getContentAsString()).get("station").get("session");
        Instant startAt = Instant.parse(session.get("start_at").asText());
        Instant paidEnd = Instant.parse(session.get("paid_end_at").asText());
        Instant lockAt = Instant.parse(session.get("lock_at").asText());
        assertThat(paidEnd).isEqualTo(startAt.plusSeconds(60));
        assertThat(lockAt).isEqualTo(paidEnd.plusSeconds(60));
        assertThat(session.get("paid_seconds").asInt()).isEqualTo(60);
        assertThat(session.get("grace_seconds").asInt()).isEqualTo(60);
    }
}

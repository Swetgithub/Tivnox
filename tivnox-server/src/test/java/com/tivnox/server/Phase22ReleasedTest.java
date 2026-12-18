package com.tivnox.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tivnox.server.device.PairingRateLimiter;
import com.tivnox.server.identity.OperatorService;
import com.tivnox.server.shared.TenantContext;
import com.tivnox.server.support.PostgresProvider;
import com.tivnox.server.support.PostgresProviders;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase22ReleasedTest {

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
        registry.add("tivnox.realtime.websocket", () -> "true");
        registry.add("tivnox.session.time-scale", () -> "60");
    }

    @LocalServerPort
    private int port;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private OperatorService operator;
    @Autowired
    private PairingRateLimiter pairingLimits;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TransactionTemplate transactions;
    @Autowired
    private TenantContext tenantContext;

    @BeforeEach
    void resetLimits() {
        pairingLimits.reset();
    }

    @Test
    void newlyPairedIsReleasedStartFromReleasedLockNowAndRelease() throws Exception {
        String owner = ownerToken("rel");
        Started pairing = startPairing();
        UUID stationId = pair(owner, pairing, "PS5-70");
        String deviceToken = pollToken(pairing);
        Collector device = new Collector();
        WebSocketSession socket = deviceSocket(deviceToken, device);
        socket.sendMessage(new TextMessage(hello("RELEASED")));
        String helloAck = await(device, "hello_ack");
        assertThat(helloAck).contains("\"state\":\"RELEASED\"");

        String view = station(owner, stationId);
        assertThat(view).contains("\"view_state\":\"RELEASED\"");

        mockMvc.perform(post("/api/v1/stations/" + stationId + "/sessions")
                        .header("Authorization", "Bearer " + owner)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paid_minutes\":1,\"grace_minutes\":1}"))
                .andExpect(status().isAccepted());
        String start = await(device, "SESSION_START");
        socket.sendMessage(new TextMessage(ack(json.readTree(start).get("id").asText(), "APPLIED")));

        MvcResult locked = mockMvc.perform(post("/api/v1/stations/" + stationId + "/lock")
                        .header("Authorization", "Bearer " + owner)
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isAccepted())
                .andReturn();
        assertThat(json.readTree(locked.getResponse().getContentAsString()).get("station").get("session").isNull()).isTrue();
        String lockCmd = await(device, "LOCK_NOW");
        socket.sendMessage(new TextMessage(ack(json.readTree(lockCmd).get("id").asText(), "APPLIED")));
        assertThat(station(owner, stationId)).contains("\"view_state\":\"LOCKED\"");

        mockMvc.perform(post("/api/v1/stations/" + stationId + "/sessions")
                        .header("Authorization", "Bearer " + owner)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paid_minutes\":1,\"grace_minutes\":0}"))
                .andExpect(status().isAccepted());
        String startLocked = await(device, "SESSION_START");
        socket.sendMessage(new TextMessage(ack(json.readTree(startLocked).get("id").asText(), "APPLIED")));
        mockMvc.perform(post("/api/v1/stations/" + stationId + "/lock")
                        .header("Authorization", "Bearer " + owner)
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isAccepted());
        String lockAgain = await(device, "LOCK_NOW");
        socket.sendMessage(new TextMessage(ack(json.readTree(lockAgain).get("id").asText(), "APPLIED")));

        MvcResult released = mockMvc.perform(post("/api/v1/stations/" + stationId + "/release")
                        .header("Authorization", "Bearer " + owner)
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isAccepted())
                .andReturn();
        assertThat(json.readTree(released.getResponse().getContentAsString()).get("station").get("view_state").asText())
                .isEqualTo("RELEASED");
        String releaseCmd = await(device, "\"cmd\":\"RELEASE\"");
        socket.sendMessage(new TextMessage(ack(json.readTree(releaseCmd).get("id").asText(), "APPLIED")));
        socket.close();
    }

    @Test
    void olderDisplayRejectingReleaseLeavesTheStationLocked() throws Exception {
        String owner = ownerToken("old");
        Started pairing = startPairing();
        UUID stationId = pair(owner, pairing, "PS5-71");
        String deviceToken = pollToken(pairing);
        Collector device = new Collector();
        WebSocketSession socket = deviceSocket(deviceToken, device);
        socket.sendMessage(new TextMessage(hello("LOCKED")));
        await(device, "hello_ack");

        mockMvc.perform(post("/api/v1/stations/" + stationId + "/lock")
                        .header("Authorization", "Bearer " + owner)
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isAccepted());
        String lockCmd = await(device, "LOCK_NOW");
        socket.sendMessage(new TextMessage(ack(json.readTree(lockCmd).get("id").asText(), "APPLIED")));

        MvcResult released = mockMvc.perform(post("/api/v1/stations/" + stationId + "/release")
                        .header("Authorization", "Bearer " + owner)
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isAccepted())
                .andReturn();
        UUID commandId = UUID.fromString(json.readTree(released.getResponse().getContentAsString()).get("command_id").asText());
        String releaseCmd = await(device, "\"cmd\":\"RELEASE\"");
        socket.sendMessage(new TextMessage(ack(json.readTree(releaseCmd).get("id").asText(), "REJECTED")));
        awaitStatus(commandId, owner, "REJECTED");
        assertThat(station(owner, stationId)).contains("\"view_state\":\"LOCKED\"");
        socket.close();
    }

    @Test
    void localReleaseEventIsAuditedAndSetupCheckIsShownAsHealth() throws Exception {
        String owner = ownerToken("health");
        Started pairing = startPairing();
        UUID stationId = pair(owner, pairing, "PS5-72");
        String deviceToken = pollToken(pairing);
        Collector device = new Collector();
        WebSocketSession socket = deviceSocket(deviceToken, device);
        socket.sendMessage(new TextMessage(hello("LOCKED")));
        await(device, "hello_ack");
        socket.sendMessage(new TextMessage(
                "{\"v\":1,\"type\":\"event\",\"id\":\"" + UUID.randomUUID()
                        + "\",\"ts\":\"2026-12-18T00:00:00Z\",\"payload\":{\"name\":\"local_release\"}}"));
        socket.sendMessage(new TextMessage(
                "{\"v\":1,\"type\":\"event\",\"id\":\"" + UUID.randomUUID()
                        + "\",\"ts\":\"2026-12-18T00:00:01Z\",\"payload\":{\"name\":\"setup_check\",\"failed\":[\"overlay\",\"battery\"]}}"));
        Thread.sleep(300);
        String view = station(owner, stationId);
        assertThat(view).contains("overlay", "battery");
        UUID tenant = UUID.fromString(tid(owner));
        tenantContext.set(tenant);
        Integer audited = transactions.execute(status -> jdbc.queryForObject(
                "select count(*) from audit_log where action = 'LOCAL_RELEASE'", Integer.class));
        tenantContext.clear();
        assertThat(audited).isEqualTo(1);
        socket.close();
    }

    private String station(String owner, UUID stationId) throws Exception {
        return mockMvc.perform(get("/api/v1/stations/" + stationId).header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private String ownerToken(String label) throws Exception {
        String email = label + "-" + UUID.randomUUID() + "@phase22.test";
        operator.createTenantAndOwner(label, email, PASSWORD);
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return json.readTree(login.getResponse().getContentAsString()).get("access_token").asText();
    }

    private String tid(String accessToken) throws Exception {
        String payload = new String(java.util.Base64.getUrlDecoder().decode(accessToken.split("\\.")[1]), StandardCharsets.UTF_8);
        return json.readTree(payload).get("tid").asText();
    }

    private Started startPairing() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/device/pairing/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"installation_id\":\"" + UUID.randomUUID()
                                + "\",\"platform\":\"android\",\"app_version\":\"1.0.0\",\"capabilities\":[\"overlay\",\"local_timer\"]}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = json.readTree(created.getResponse().getContentAsString());
        return new Started(UUID.fromString(body.get("pairing_request_id").asText()), body.get("code").asText(),
                body.get("poll_secret").asText());
    }

    private UUID pair(String owner, Started pairing, String name) throws Exception {
        MvcResult paired = mockMvc.perform(post("/api/v1/stations/pair")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + pairing.code + "\",\"name\":\"" + name + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return UUID.fromString(json.readTree(paired.getResponse().getContentAsString()).get("station_id").asText());
    }

    private String pollToken(Started pairing) throws Exception {
        MvcResult poll = mockMvc.perform(get("/api/v1/device/pairing/requests/" + pairing.id)
                        .header("X-Poll-Secret", pairing.secret))
                .andExpect(status().isOk())
                .andReturn();
        return json.readTree(poll.getResponse().getContentAsString()).get("device_token").asText();
    }

    private WebSocketSession deviceSocket(String deviceToken, Collector collector) throws Exception {
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.add(HttpHeaders.AUTHORIZATION, "Bearer " + deviceToken);
        return new StandardWebSocketClient()
                .execute(collector, headers, URI.create("ws://127.0.0.1:" + port + "/ws/device"))
                .get();
    }

    private void awaitStatus(UUID commandId, String owner, String status) throws Exception {
        for (int attempt = 0; attempt < 40; attempt++) {
            tenantContext.set(UUID.fromString(tid(owner)));
            String found;
            try {
                found = transactions.execute(tx -> jdbc.query(
                        "select status from commands where id = ?",
                        (rs, row) -> rs.getString(1),
                        commandId).stream().findFirst().orElse(""));
            } finally {
                tenantContext.clear();
            }
            if (status.equals(found)) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("command did not become " + status);
    }

    private static String hello(String state) {
        return "{\"v\":1,\"type\":\"hello\",\"id\":\"" + UUID.randomUUID()
                + "\",\"ts\":\"2026-12-12T00:00:00Z\",\"payload\":{\"device_id\":\"" + UUID.randomUUID()
                + "\",\"app_version\":\"1.0.0\",\"capabilities\":[\"overlay\",\"local_timer\"],\"state\":\"" + state + "\"}}";
    }

    private static String ack(String commandId, String result) {
        return "{\"v\":1,\"type\":\"ack\",\"id\":\"" + UUID.randomUUID()
                + "\",\"ts\":\"2026-12-12T00:00:01Z\",\"payload\":{\"ref\":\"" + commandId + "\",\"result\":\"" + result + "\"}}";
    }

    private static String await(Collector collector, String contains) throws InterruptedException {
        for (int i = 0; i < 50; i++) {
            for (String message : collector.messages) {
                if (message.contains(contains)) {
                    return message;
                }
            }
            Thread.sleep(50);
        }
        return String.join("\n", collector.messages);
    }

    private record Started(UUID id, String code, String secret) {
    }

    static final class Collector extends TextWebSocketHandler {
        private final List<String> messages = new ArrayList<>();

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) {
            messages.add(message.getPayload());
        }
    }
}

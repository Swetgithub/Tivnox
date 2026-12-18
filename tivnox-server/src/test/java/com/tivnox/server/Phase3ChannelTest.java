package com.tivnox.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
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
import com.tivnox.server.realtime.PresenceSweeper;
import com.tivnox.server.shared.TenantContext;
import com.tivnox.server.support.PostgresProvider;
import com.tivnox.server.support.PostgresProviders;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase3ChannelTest {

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
    private PresenceSweeper presence;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TransactionTemplate transactions;
    @Autowired
    private TenantContext tenantContext;
    @Autowired
    @Qualifier("flywayDataSource")
    private javax.sql.DataSource adminDataSource;

    @BeforeEach
    void resetLimits() {
        pairingLimits.reset();
    }

    @Test
    void ownerPairsADeviceAndAnotherTenantCannotSeeIt() throws Exception {
        String owner = ownerToken("pair");
        String other = ownerToken("other");
        String staff = staffToken(owner);
        Started pairing = startPairing();
        mockMvc.perform(post("/api/v1/stations/pair")
                        .header("Authorization", "Bearer " + staff)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + pairing.code + "\",\"name\":\"PS5-01\"}"))
                .andExpect(status().isForbidden());

        MvcResult paired = mockMvc.perform(post("/api/v1/stations/pair")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + pairing.code + "\",\"name\":\"PS5-01\"}"))
                .andExpect(status().isOk())
                .andReturn();
        UUID stationId = UUID.fromString(json.readTree(paired.getResponse().getContentAsString()).get("station_id").asText());
        JsonNode claimed = json.readTree(poll(pairing, pairing.secret).getResponse().getContentAsString());
        assertThat(claimed.get("status").asText()).isEqualTo("CLAIMED");
        assertThat(claimed.get("device_token").asText()).hasSizeGreaterThan(32);
        JsonNode again = json.readTree(poll(pairing, pairing.secret).getResponse().getContentAsString());
        assertThat(again.get("status").asText()).isEqualTo("CLAIMED");
        assertThat(again.has("device_token")).isFalse();

        String offline = mockMvc.perform(get("/api/v1/stations/" + stationId).header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(offline).contains("\"view_state\":\"OFFLINE\"", "\"control_level\":\"FULL\"");
        mockMvc.perform(get("/api/v1/stations/" + stationId).header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
        String otherList = mockMvc.perform(get("/api/v1/stations").header("Authorization", "Bearer " + other))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(otherList).doesNotContain("PS5-01");

        UUID tenant = UUID.fromString(tid(owner));
        tenantContext.set(tenant);
        Integer visible = transactions.execute(status -> jdbc.queryForObject("select count(*) from stations", Integer.class));
        tenantContext.clear();
        assertThat(visible).isEqualTo(1);
        tenantContext.set(UUID.fromString(tid(other)));
        Integer stolen = transactions.execute(status -> jdbc.update(
                "update stations set name = 'stolen' where id = ?", stationId));
        tenantContext.clear();
        assertThat(stolen).isZero();
    }

    @Test
    void wrongExpiredAndReusedCodesLookTheSameAndGuessingIsLimited() throws Exception {
        String owner = ownerToken("codes");
        Started pairing = startPairing();
        String wrong = mockMvc.perform(post("/api/v1/stations/pair")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"000000\",\"name\":\"PS5-02\"}"))
                .andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();
        new JdbcTemplate(adminDataSource).update("update pairing_requests set expires_at = now() - interval '1 minute' where id = ?", pairing.id);
        String expired = mockMvc.perform(post("/api/v1/stations/pair")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + pairing.code + "\",\"name\":\"PS5-02\"}"))
                .andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();
        assertThat(expired).contains("That code is not valid.");
        assertThat(wrong).contains("That code is not valid.");
        assertThat(expired).doesNotContain("expired");

        Started live = startPairing();
        mockMvc.perform(post("/api/v1/stations/pair")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + live.code + "\",\"name\":\"PS5-03\"}"))
                .andExpect(status().isOk());
        String reused = mockMvc.perform(post("/api/v1/stations/pair")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + live.code + "\",\"name\":\"PS5-04\"}"))
                .andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();
        assertThat(reused).contains("That code is not valid.");

        pairingLimits.reset();
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/stations/pair")
                            .header("Authorization", "Bearer " + owner)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"code\":\"99999" + i + "\",\"name\":\"Nope\"}"))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/v1/stations/pair")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"888888\",\"name\":\"Nope\"}"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void deviceChannelRejectsBadTokensAndIsolatesPresence() throws Exception {
        String ownerA = ownerToken("ws-a");
        String ownerB = ownerToken("ws-b");
        Collector consoleA = console(ownerA);
        Collector consoleB = console(ownerB);
        Started pairing = startPairing();
        MvcResult paired = mockMvc.perform(post("/api/v1/stations/pair")
                        .header("Authorization", "Bearer " + ownerA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + pairing.code + "\",\"name\":\"PS5-09\"}"))
                .andExpect(status().isOk())
                .andReturn();
        UUID stationId = UUID.fromString(json.readTree(paired.getResponse().getContentAsString()).get("station_id").asText());
        JsonNode claimed = json.readTree(poll(pairing, pairing.secret).getResponse().getContentAsString());
        String deviceToken = claimed.get("device_token").asText();
        UUID deviceId = UUID.fromString(claimed.get("device_id").asText());

        assertThat(await(consoleA, stationId.toString())).contains("station.updated");
        assertThat(consoleB.messages).noneMatch(message -> message.contains(stationId.toString()));

        ExecutionException rejected = org.junit.jupiter.api.Assertions.assertThrows(ExecutionException.class,
                () -> deviceSocket("not-a-device-token", new Collector()));
        assertThat(rejected.getMessage()).contains("401");

        Collector device = new Collector();
        WebSocketSession session = deviceSocket(deviceToken, device);
        session.sendMessage(new TextMessage(hello(deviceId)));
        assertThat(await(device, "hello_ack")).contains("\"state\":\"RELEASED\"");
        String released = mockMvc.perform(get("/api/v1/stations/" + stationId).header("Authorization", "Bearer " + ownerA))
                .andReturn().getResponse().getContentAsString();
        assertThat(released).contains("\"view_state\":\"RELEASED\"");

        session.sendMessage(new TextMessage("{\"v\":1,\"type\":\"heartbeat\",\"id\":\"" + UUID.randomUUID() + "\",\"ts\":\"2026-12-12T00:00:00Z\",\"payload\":{}}"));
        session.close();
        WebSocketSession again = deviceSocket(deviceToken, new Collector());
        again.sendMessage(new TextMessage(hello(deviceId)));
        again.close();

        tenantContext.set(UUID.fromString(tid(ownerA)));
        transactions.executeWithoutResult(status -> jdbc.update(
                "update devices set last_seen_at = now() - interval '2 hours' where id = ?", deviceId));
        tenantContext.clear();
        presence.sweep();
        assertThat(await(consoleA, "OFFLINE")).contains(stationId.toString());
        assertThat(consoleB.messages).noneMatch(message -> message.contains(stationId.toString()) && message.contains("OFFLINE"));

        Collector online = new Collector();
        WebSocketSession linked = deviceSocket(deviceToken, online);
        mockMvc.perform(delete("/api/v1/stations/" + stationId).header("Authorization", "Bearer " + ownerA))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/stations/" + stationId + "/unlink").header("Authorization", "Bearer " + ownerA))
                .andExpect(status().isNoContent());
        assertThat(await(online, "UNPAIR")).contains("UNPAIR");
        ExecutionException revoked = org.junit.jupiter.api.Assertions.assertThrows(ExecutionException.class,
                () -> deviceSocket(deviceToken, new Collector()));
        assertThat(revoked.getMessage()).contains("401");
        linked.close();

        String bare = mockMvc.perform(get("/api/v1/stations/" + stationId).header("Authorization", "Bearer " + ownerA))
                .andReturn().getResponse().getContentAsString();
        assertThat(bare).contains("\"view_state\":\"NO_DEVICE\"");
        Started replacement = startPairing();
        mockMvc.perform(post("/api/v1/stations/pair")
                        .header("Authorization", "Bearer " + ownerA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + replacement.code + "\",\"station_id\":\"" + stationId + "\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/stations/" + stationId + "/unlink").header("Authorization", "Bearer " + ownerA))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/stations/" + stationId).header("Authorization", "Bearer " + ownerA))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/stations/" + stationId).header("Authorization", "Bearer " + ownerA))
                .andExpect(status().isNotFound());
    }

    private String ownerToken(String label) throws Exception {
        String email = label + "-" + UUID.randomUUID() + "@phase3.test";
        operator.createTenantAndOwner(label, email, PASSWORD);
        return token(email);
    }

    private String staffToken(String ownerToken) throws Exception {
        String email = "staff-" + UUID.randomUUID() + "@phase3.test";
        mockMvc.perform(post("/api/v1/staff")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk());
        return token(email);
    }

    private String token(String email) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return json.readTree(login.getResponse().getContentAsString()).get("access_token").asText();
    }

    private String tid(String accessToken) {
        String[] parts = accessToken.split("\\.");
        String payload = new String(java.util.Base64.getUrlDecoder().decode(parts[1]), java.nio.charset.StandardCharsets.UTF_8);
        try {
            return json.readTree(payload).get("tid").asText();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private Started startPairing() throws Exception {
        UUID installation = UUID.randomUUID();
        MvcResult created = mockMvc.perform(post("/api/v1/device/pairing/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"installation_id\":\"" + installation + "\",\"platform\":\"android\",\"app_version\":\"1.0.0\",\"capabilities\":[\"overlay\",\"local_timer\"]}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = json.readTree(created.getResponse().getContentAsString());
        return new Started(UUID.fromString(body.get("pairing_request_id").asText()), body.get("code").asText(), body.get("poll_secret").asText());
    }

    private MvcResult poll(Started pairing, String secret) throws Exception {
        return mockMvc.perform(get("/api/v1/device/pairing/requests/" + pairing.id)
                        .header("X-Poll-Secret", secret))
                .andExpect(status().isOk())
                .andReturn();
    }

    private Collector console(String accessToken) throws Exception {
        MvcResult ticket = mockMvc.perform(post("/api/v1/realtime/tickets").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andReturn();
        String raw = json.readTree(ticket.getResponse().getContentAsString()).get("ticket").asText();
        Collector collector = new Collector();
        new StandardWebSocketClient().execute(collector, new WebSocketHttpHeaders(), URI.create("ws://127.0.0.1:" + port + "/ws/console?ticket=" + raw))
                .get();
        return collector;
    }

    private WebSocketSession deviceSocket(String deviceToken, Collector collector) throws Exception {
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.add(HttpHeaders.AUTHORIZATION, "Bearer " + deviceToken);
        return new StandardWebSocketClient()
                .execute(collector, headers, URI.create("ws://127.0.0.1:" + port + "/ws/device"))
                .get();
    }

    private static String hello(UUID deviceId) {
        return "{\"v\":1,\"type\":\"hello\",\"id\":\"" + UUID.randomUUID() + "\",\"ts\":\"2026-12-12T00:00:00Z\",\"payload\":{\"device_id\":\""
                + deviceId + "\",\"app_version\":\"1.0.0\",\"capabilities\":[\"overlay\",\"local_timer\"],\"state\":\"LOCKED\"}}";
    }

    private static String await(Collector collector, String contains) throws InterruptedException {
        for (int i = 0; i < 40; i++) {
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

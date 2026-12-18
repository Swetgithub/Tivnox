package com.tivnox.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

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
import com.tivnox.server.command.CommandService;
import com.tivnox.server.device.PairingRateLimiter;
import com.tivnox.server.identity.OperatorService;
import com.tivnox.server.realtime.PresenceSweeper;
import com.tivnox.server.session.SessionService;
import com.tivnox.server.shared.TenantContext;
import com.tivnox.server.support.PostgresProvider;
import com.tivnox.server.support.PostgresProviders;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase4SessionTest {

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
    private SessionService sessions;
    @Autowired
    private CommandService commands;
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
    void startIsIdempotentRejectedWhileActiveAndHiddenFromAnotherTenant() throws Exception {
        String owner = ownerToken("start");
        String other = ownerToken("other");
        String staff = staffToken(owner);
        Started pairing = startPairing();
        UUID stationId = pair(owner, pairing, "PS5-40");
        Collector otherConsole = console(other);
        String key = UUID.randomUUID().toString();
        MvcResult started = mockMvc.perform(post("/api/v1/stations/" + stationId + "/sessions")
                        .header("Authorization", "Bearer " + staff)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paid_minutes\":1,\"grace_minutes\":1}"))
                .andExpect(status().isAccepted())
                .andReturn();
        JsonNode body = json.readTree(started.getResponse().getContentAsString());
        UUID commandId = UUID.fromString(body.get("command_id").asText());
        JsonNode session = body.get("station").get("session");
        Instant startAt = Instant.parse(session.get("start_at").asText());
        Instant paidEnd = Instant.parse(session.get("paid_end_at").asText());
        Instant lockAt = Instant.parse(session.get("lock_at").asText());
        assertThat(paidEnd).isEqualTo(startAt.plusSeconds(1));
        assertThat(lockAt).isEqualTo(paidEnd.plusSeconds(1));
        assertThat(body.get("station").get("view_state").asText()).isEqualTo("OFFLINE");
        assertThat(body.get("station").get("pending_command").get("type").asText()).isEqualTo("SESSION_START");

        MvcResult replay = mockMvc.perform(post("/api/v1/stations/" + stationId + "/sessions")
                        .header("Authorization", "Bearer " + owner)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paid_minutes\":2,\"grace_minutes\":0}"))
                .andExpect(status().isAccepted())
                .andReturn();
        assertThat(json.readTree(replay.getResponse().getContentAsString()).get("command_id").asText()).isEqualTo(commandId.toString());

        mockMvc.perform(post("/api/v1/stations/" + stationId + "/sessions")
                        .header("Authorization", "Bearer " + owner)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paid_minutes\":1,\"grace_minutes\":0}"))
                .andExpect(status().isConflict())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("SESSION_ACTIVE"));
        mockMvc.perform(post("/api/v1/stations/" + stationId + "/sessions")
                        .header("Authorization", "Bearer " + other)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paid_minutes\":1,\"grace_minutes\":0}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/stations/" + stationId + "/unlink").header("Authorization", "Bearer " + staff))
                .andExpect(status().isForbidden());

        String history = mockMvc.perform(get("/api/v1/stations/" + stationId + "/sessions").header("Authorization", "Bearer " + staff))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(history).contains(session.get("id").asText());

        UUID tenant = UUID.fromString(tid(owner));
        tenantContext.set(tenant);
        Integer visible = transactions.execute(status -> jdbc.queryForObject("select count(*) from sessions", Integer.class));
        tenantContext.clear();
        assertThat(visible).isEqualTo(1);
        tenantContext.set(tenant);
        Integer audited = transactions.execute(status -> jdbc.queryForObject(
                "select count(*) from audit_log where action = 'SESSION_START'", Integer.class));
        tenantContext.clear();
        assertThat(audited).isEqualTo(1);
        tenantContext.set(UUID.fromString(tid(other)));
        Integer stolen = transactions.execute(status -> jdbc.update("update sessions set extended_seconds = 9"));
        tenantContext.clear();
        assertThat(stolen).isZero();
        Thread.sleep(200);
        assertThat(otherConsole.messages).noneMatch(message -> message.contains(commandId.toString()));

        tenantContext.set(tenant);
        TimestampGap gap;
        try {
            gap = transactions.execute(status -> jdbc.queryForObject(
                    "select start_at, expires_at from sessions s join commands c on c.session_id = s.id where c.id = ?",
                    (rs, row) -> new TimestampGap(rs.getTimestamp(1).toInstant(), rs.getTimestamp(2).toInstant()),
                    commandId));
        } finally {
            tenantContext.clear();
        }
        assertThat(gap.expiresAt()).isEqualTo(gap.startAt().plusSeconds(5));
    }

    @Test
    void ackExtendLockAndLateDeliveryKeepDeadlines() throws Exception {
        String owner = ownerToken("ack");
        Started pairing = startPairing();
        UUID stationId = pair(owner, pairing, "PS5-41");
        String deviceToken = pollToken(pairing);
        Collector device = new Collector();
        WebSocketSession socket = deviceSocket(deviceToken, device);
        socket.sendMessage(new TextMessage(hello()));
        assertThat(await(device, "hello_ack")).contains("server_time");

        MvcResult started = mockMvc.perform(post("/api/v1/stations/" + stationId + "/sessions")
                        .header("Authorization", "Bearer " + owner)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paid_minutes\":1,\"grace_minutes\":1}"))
                .andExpect(status().isAccepted())
                .andReturn();
        JsonNode session = json.readTree(started.getResponse().getContentAsString()).get("station").get("session");
        String command = await(device, "SESSION_START");
        JsonNode payload = json.readTree(command).get("payload");
        assertThat(payload.get("start_at").asText()).isEqualTo(session.get("start_at").asText());
        assertThat(payload.get("paid_end_at").asText()).isEqualTo(session.get("paid_end_at").asText());
        assertThat(payload.get("lock_at").asText()).isEqualTo(session.get("lock_at").asText());
        Thread.sleep(4000);
        String afterDelay = mockMvc.perform(get("/api/v1/stations/" + stationId).header("Authorization", "Bearer " + owner))
                .andReturn().getResponse().getContentAsString();
        assertThat(afterDelay).contains(payload.get("paid_end_at").asText(), payload.get("lock_at").asText());
        String commandId = json.readTree(command).get("id").asText();
        socket.sendMessage(new TextMessage(ack(commandId, "APPLIED")));
        socket.sendMessage(new TextMessage(ack(commandId, "APPLIED")));
        awaitStatus(UUID.fromString(commandId), owner, "ACKED");

        UUID sessionId = UUID.fromString(session.get("id").asText());
        new JdbcTemplate(adminDataSource).update("""
                update sessions
                set state = 'RUNNING', start_at = now() - interval '2 minutes',
                    paid_end_at = now() - interval '1 second', lock_at = now() + interval '30 minutes'
                where id = ?
                """, sessionId);
        sessions.mirror();
        String grace = mockMvc.perform(get("/api/v1/stations/" + stationId).header("Authorization", "Bearer " + owner))
                .andReturn().getResponse().getContentAsString();
        assertThat(grace).contains("\"view_state\":\"GRACE\"");
        mockMvc.perform(post("/api/v1/stations/" + stationId + "/sessions/current/extend")
                        .header("Authorization", "Bearer " + owner)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"add_minutes\":2}"))
                .andExpect(status().isAccepted());
        String running = mockMvc.perform(get("/api/v1/stations/" + stationId).header("Authorization", "Bearer " + owner))
                .andReturn().getResponse().getContentAsString();
        assertThat(running).contains("\"state\":\"RUNNING\"", "\"extended_seconds\":2");

        socket.close();
        tenantContext.set(UUID.fromString(tid(owner)));
        transactions.executeWithoutResult(status -> jdbc.update(
                "update devices set last_seen_at = now() - interval '2 hours' where station_id = ?", stationId));
        tenantContext.clear();
        presence.sweep();
        MvcResult locked = mockMvc.perform(post("/api/v1/stations/" + stationId + "/lock")
                        .header("Authorization", "Bearer " + owner)
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isAccepted())
                .andReturn();
        JsonNode lockBody = json.readTree(locked.getResponse().getContentAsString());
        assertThat(lockBody.get("station").get("view_state").asText()).isEqualTo("OFFLINE");
        assertThat(lockBody.get("station").get("pending_command").get("type").asText()).isEqualTo("LOCK_NOW");
        Collector again = new Collector();
        WebSocketSession second = deviceSocket(deviceToken, again);
        second.sendMessage(new TextMessage(hello()));
        String lockCommand = await(again, "LOCK_NOW");
        second.sendMessage(new TextMessage(ack(json.readTree(lockCommand).get("id").asText(), "APPLIED")));
        awaitStatus(UUID.fromString(json.readTree(lockCommand).get("id").asText()), owner, "ACKED");
        second.close();
    }

    @Test
    void mirrorRestoresTimersWithoutDuplicatingTheTransition() throws Exception {
        String owner = ownerToken("mirror");
        Started pairing = startPairing();
        UUID stationId = pair(owner, pairing, "PS5-42");
        MvcResult started = mockMvc.perform(post("/api/v1/stations/" + stationId + "/sessions")
                        .header("Authorization", "Bearer " + owner)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paid_minutes\":60,\"grace_minutes\":10}"))
                .andExpect(status().isAccepted())
                .andReturn();
        UUID sessionId = UUID.fromString(json.readTree(started.getResponse().getContentAsString())
                .get("station").get("session").get("id").asText());
        Integer scheduled = jdbc.queryForObject(
                "select count(*) from scheduled_tasks where task_name = 'session-mirror'", Integer.class);
        assertThat(scheduled).isPositive();
        new JdbcTemplate(adminDataSource).update("""
                update sessions
                set start_at = now() - interval '80 minutes',
                    paid_end_at = now() - interval '20 minutes',
                    lock_at = now() - interval '30 seconds'
                where id = ?
                """, sessionId);
        sessions.mirror();
        Instant ended = endedAt(sessionId);
        String reason = endReason(sessionId);
        sessions.mirror();
        assertThat(endReason(sessionId)).isEqualTo("COMPLETED");
        assertThat(reason).isEqualTo("COMPLETED");
        assertThat(endedAt(sessionId)).isEqualTo(ended);
        Integer rows = new JdbcTemplate(adminDataSource).queryForObject(
                "select count(*) from sessions where id = ?", Integer.class, sessionId);
        assertThat(rows).isEqualTo(1);
    }

    @Test
    void unackedStartExpires() throws Exception {
        String owner = ownerToken("expire");
        Collector console = console(owner);
        Started pairing = startPairing();
        UUID stationId = pair(owner, pairing, "PS5-43");
        MvcResult started = mockMvc.perform(post("/api/v1/stations/" + stationId + "/sessions")
                        .header("Authorization", "Bearer " + owner)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paid_minutes\":1,\"grace_minutes\":0}"))
                .andExpect(status().isAccepted())
                .andReturn();
        UUID commandId = UUID.fromString(json.readTree(started.getResponse().getContentAsString()).get("command_id").asText());
        new JdbcTemplate(adminDataSource).update("update commands set expires_at = now() - interval '1 second' where id = ?", commandId);
        commands.sweep();
        awaitStatus(commandId, owner, "EXPIRED");
        assertThat(await(console, "EXPIRED")).contains(commandId.toString());
    }

    @Test
    void simulatorRunsEveryRequiredScenario() throws Exception {
        String email = "sim-" + UUID.randomUUID() + "@phase4.test";
        operator.createTenantAndOwner("Simulator", email, PASSWORD);
        Path script = Path.of("..", "tivnox-simulator", "simulator.ts").toAbsolutePath();
        for (String scenario : List.of(
                "normal", "drop-connection", "slow-ack", "reject-command", "never-ack", "reboot", "clock-jump", "revoked-token",
                "released-boot", "offline-local-release")) {
            ProcessBuilder builder = new ProcessBuilder("node", "--experimental-strip-types", script.toString(), "--scenario", scenario);
            builder.redirectErrorStream(true);
            builder.environment().put("TIVNOX_BASE_URL", "http://127.0.0.1:" + port);
            builder.environment().put("TIVNOX_EMAIL", email);
            builder.environment().put("TIVNOX_PASSWORD", PASSWORD);
            Process process = builder.start();
            boolean finished = process.waitFor(80, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
            }
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertThat(finished).as(scenario + "\n" + output).isTrue();
            assertThat(process.exitValue()).as(output).isZero();
            assertThat(output).contains("\"ok\":true");
            if ("normal".equals(scenario)) {
                assertThat(output).contains("RUNNING", "GRACE", "EXPIRED", "LOCKED");
            }
        }
    }

    private String ownerToken(String label) throws Exception {
        String email = label + "-" + UUID.randomUUID() + "@phase4.test";
        operator.createTenantAndOwner(label, email, PASSWORD);
        return token(email);
    }

    private String staffToken(String ownerToken) throws Exception {
        String email = "staff-" + UUID.randomUUID() + "@phase4.test";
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
        String payload = new String(java.util.Base64.getUrlDecoder().decode(accessToken.split("\\.")[1]), StandardCharsets.UTF_8);
        try {
            return json.readTree(payload).get("tid").asText();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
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

    private Collector console(String accessToken) throws Exception {
        MvcResult ticket = mockMvc.perform(post("/api/v1/realtime/tickets").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andReturn();
        String raw = json.readTree(ticket.getResponse().getContentAsString()).get("ticket").asText();
        Collector collector = new Collector();
        new StandardWebSocketClient().execute(collector, new WebSocketHttpHeaders(),
                URI.create("ws://127.0.0.1:" + port + "/ws/console?ticket=" + raw)).get();
        return collector;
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

    private Instant endedAt(UUID sessionId) {
        return new JdbcTemplate(adminDataSource).queryForObject("select ended_at from sessions where id = ?",
                (rs, row) -> rs.getTimestamp(1).toInstant(), sessionId);
    }

    private String endReason(UUID sessionId) {
        return new JdbcTemplate(adminDataSource).queryForObject("select end_reason from sessions where id = ?", String.class, sessionId);
    }

    private static String hello() {
        return "{\"v\":1,\"type\":\"hello\",\"id\":\"" + UUID.randomUUID()
                + "\",\"ts\":\"2026-12-12T00:00:00Z\",\"payload\":{\"device_id\":\"" + UUID.randomUUID()
                + "\",\"app_version\":\"1.0.0\",\"capabilities\":[\"overlay\",\"local_timer\"],\"state\":\"LOCKED\"}}";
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

    private record TimestampGap(Instant startAt, Instant expiresAt) {
    }

    static final class Collector extends TextWebSocketHandler {
        private final List<String> messages = new ArrayList<>();

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) {
            messages.add(message.getPayload());
        }
    }
}

package com.tivnox.server;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

class ContractSchemaTest {

    private static final Path CONTRACTS = Path.of("..", "contracts");
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void openApiListsImplementedPhase3Paths() throws Exception {
        String openapi = Files.readString(CONTRACTS.resolve("openapi/tivnox-v1.yaml"));
        for (String path : List.of(
                "/api/v1/device/pairing/requests",
                "/api/v1/stations/pair",
                "/api/v1/stations/{id}/unlink",
                "/api/v1/realtime/tickets",
                "/ws/device",
                "/ws/console",
                "/api/v1/stations/{id}/sessions",
                "/api/v1/stations/{id}/sessions/current/extend",
                "/api/v1/stations/{id}/lock",
                "/api/v1/stations/{id}/release",
                "/api/v1/auth/2fa/setup",
                "/api/v1/auth/2fa/enable",
                "/api/v1/auth/2fa/disable",
                "/api/v1/platform/admins",
                "/api/v1/platform/admins/{id}",
                "/api/v1/platform/admins/{id}/reset-password",
                "/api/v1/platform/admins/{id}/disable",
                "/api/v1/platform/admins/{id}/enable",
                "/api/v1/platform/admins/{id}/resend",
                "/api/v1/platform/admins/{id}/archive")) {
            assertThat(openapi).contains(path);
        }
    }

    @Test
    void deviceExamplesMatchTheEnvelope() throws Exception {
        JsonNode schema = json.readTree(CONTRACTS.resolve("device-protocol/v1/envelope.schema.json").toFile());
        for (String name : List.of(
                "hello.json", "hello-ack.json", "heartbeat.json", "unpair.json", "error.json",
                "session-start.json", "session-extend.json", "lock-now.json", "ack.json", "sync.json",
                "release.json", "hello-ack-locked.json", "sync-released.json", "event-local-release.json",
                "event-setup-check.json")) {
            JsonNode message = json.readTree(CONTRACTS.resolve("device-protocol/v1/examples").resolve(name).toFile());
            assertMatches(schema, message);
        }
    }

    private static void assertMatches(JsonNode schema, JsonNode message) {
        assertThat(message.isObject()).isTrue();
        for (JsonNode required : schema.get("required")) {
            assertThat(message.has(required.asText())).isTrue();
        }
        if (schema.path("additionalProperties").asBoolean(true) == false) {
            message.fieldNames().forEachRemaining(field -> assertThat(schema.get("properties").has(field)).isTrue());
        }
        assertThat(message.get("v").asInt()).isEqualTo(schema.get("properties").get("v").get("const").asInt());
        assertThat(message.get("payload").isObject() || message.get("payload").isNull()).isTrue();
    }
}

package com.tivnox.server.realtime.infra;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class TicketStore {

    private final JdbcTemplate jdbc;

    public TicketStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID tenantId, UUID userId, String tokenHash, Instant expiresAt) {
        jdbc.update(
                "insert into console_tickets (id, tenant_id, user_id, token_hash, expires_at) values (?, ?, ?, ?, ?)",
                id, tenantId, userId, tokenHash, Timestamp.from(expiresAt));
    }

    public Optional<Ticket> consume(String tokenHash) {
        return jdbc.query(
                "select tenant_id, user_id from tivnox_consume_console_ticket(?)",
                (rs, row) -> new Ticket(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class)),
                tokenHash).stream().findFirst();
    }

    public record Ticket(UUID tenantId, UUID userId) {
    }
}

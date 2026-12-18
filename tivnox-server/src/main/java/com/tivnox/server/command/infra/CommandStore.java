package com.tivnox.server.command.infra;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class CommandStore {

    private final JdbcTemplate jdbc;

    public CommandStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<CommandRow> findByKey(String key) {
        List<CommandRow> rows = jdbc.query(
                """
                select id, station_id, type, session_id
                from commands
                where idempotency_key = ?
                """,
                (rs, row) -> new CommandRow(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3),
                        rs.getObject(4, UUID.class)),
                key);
        return rows.stream().findFirst();
    }

    public void insert(UUID id, UUID tenantId, UUID stationId, UUID sessionId, UUID actorId, String type, String key,
            String payloadJson, Instant expiresAt) {
        jdbc.update(
                """
                insert into commands (
                    id, tenant_id, station_id, session_id, type, payload, status, idempotency_key, created_by, expires_at
                ) values (?, ?, ?, ?, ?, cast(? as jsonb), 'PENDING', ?, ?, ?)
                """,
                ps -> {
                    ps.setObject(1, id);
                    ps.setObject(2, tenantId);
                    ps.setObject(3, stationId);
                    if (sessionId == null) {
                        ps.setNull(4, Types.OTHER);
                    } else {
                        ps.setObject(4, sessionId);
                    }
                    ps.setString(5, type);
                    ps.setString(6, payloadJson);
                    if (key == null) {
                        ps.setNull(7, Types.VARCHAR);
                    } else {
                        ps.setString(7, key);
                    }
                    if (actorId == null) {
                        ps.setNull(8, Types.OTHER);
                    } else {
                        ps.setObject(8, actorId);
                    }
                    if (expiresAt == null) {
                        ps.setNull(9, Types.TIMESTAMP_WITH_TIMEZONE);
                    } else {
                        ps.setTimestamp(9, Timestamp.from(expiresAt));
                    }
                });
    }

    public Optional<Pending> latestOpen(UUID stationId) {
        List<Pending> rows = jdbc.query(
                """
                select id, type, status
                from commands
                where station_id = ? and status in ('PENDING', 'SENT')
                order by created_at desc
                limit 1
                """,
                (rs, row) -> new Pending(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3)),
                stationId);
        return rows.stream().findFirst();
    }

    public List<Open> openForStation(UUID stationId) {
        return jdbc.query(
                """
                select id, tenant_id, station_id, payload::text
                from commands
                where station_id = ? and status in ('PENDING', 'SENT')
                order by created_at
                """,
                (rs, row) -> new Open(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getObject(3, UUID.class),
                        rs.getString(4)),
                stationId);
    }

    public int markSent(UUID id, Instant sentAt) {
        return jdbc.update(
                """
                update commands
                set status = 'SENT', sent_at = ?, attempts = attempts + 1
                where id = ? and status in ('PENDING', 'SENT')
                """,
                Timestamp.from(sentAt), id);
    }

    public int acknowledge(UUID id, String status, Instant ackedAt) {
        return jdbc.update(
                """
                update commands
                set status = ?, acked_at = ?
                where id = ? and status in ('PENDING', 'SENT')
                """,
                status, Timestamp.from(ackedAt), id);
    }

    public int expire(UUID id) {
        return jdbc.update(
                """
                update commands
                set status = 'EXPIRED'
                where id = ? and status in ('PENDING', 'SENT')
                """,
                id);
    }

    public List<Open> expireOpen(UUID stationId) {
        return jdbc.query(
                """
                update commands
                set status = 'EXPIRED'
                where station_id = ? and status in ('PENDING', 'SENT')
                returning id, tenant_id, station_id, payload::text
                """,
                (rs, row) -> new Open(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getObject(3, UUID.class),
                        rs.getString(4)),
                stationId);
    }

    public List<Expired> expired(Instant now) {
        return jdbc.query(
                "select id, tenant_id, station_id from tivnox_expired_commands(?)",
                (rs, row) -> new Expired(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getObject(3, UUID.class)),
                Timestamp.from(now));
    }

    public List<Open> retry(Instant now, Instant sentBefore) {
        return jdbc.query(
                "select id, tenant_id, station_id, payload from tivnox_retry_commands(?, ?)",
                (rs, row) -> new Open(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getObject(3, UUID.class),
                        rs.getString(4)),
                Timestamp.from(now), Timestamp.from(sentBefore));
    }

    public Optional<String> status(UUID id) {
        List<String> rows = jdbc.query("select status from commands where id = ?", (rs, row) -> rs.getString(1), id);
        return rows.stream().findFirst();
    }

    public Optional<String> type(UUID id) {
        List<String> rows = jdbc.query("select type from commands where id = ?", (rs, row) -> rs.getString(1), id);
        return rows.stream().findFirst();
    }

    public record CommandRow(UUID id, UUID stationId, String type, UUID sessionId) {
    }

    public record Pending(UUID id, String type, String status) {
    }

    public record Open(UUID id, UUID tenantId, UUID stationId, String payload) {
    }

    public record Expired(UUID id, UUID tenantId, UUID stationId) {
    }
}

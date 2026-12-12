package com.tivnox.server.session.infra;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class SessionStore {

    private final JdbcTemplate jdbc;

    public SessionStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<SessionRow> findOpen(UUID stationId) {
        List<SessionRow> rows = jdbc.query(
                """
                select id, tenant_id, station_id, started_by, state, paid_seconds, grace_seconds, extended_seconds,
                       countdown_seconds, start_at, paid_end_at, lock_at, ended_at, end_reason
                from sessions
                where station_id = ? and ended_at is null
                for update
                """,
                (rs, row) -> map(rs), stationId);
        return rows.stream().findFirst();
    }

    public Optional<SessionRow> lock(UUID id) {
        List<SessionRow> rows = jdbc.query(
                """
                select id, tenant_id, station_id, started_by, state, paid_seconds, grace_seconds, extended_seconds,
                       countdown_seconds, start_at, paid_end_at, lock_at, ended_at, end_reason
                from sessions
                where id = ?
                for update
                """,
                (rs, row) -> map(rs), id);
        return rows.stream().findFirst();
    }

    public void insert(UUID id, UUID tenantId, UUID stationId, UUID startedBy, int paidSeconds, int graceSeconds,
            int countdownSeconds, Instant startAt, Instant paidEndAt, Instant lockAt) {
        jdbc.update(
                """
                insert into sessions (
                    id, tenant_id, station_id, started_by, state, paid_seconds, grace_seconds, extended_seconds,
                    countdown_seconds, start_at, paid_end_at, lock_at
                ) values (?, ?, ?, ?, 'STARTING', ?, ?, 0, ?, ?, ?, ?)
                """,
                id, tenantId, stationId, startedBy, paidSeconds, graceSeconds, countdownSeconds,
                Timestamp.from(startAt), Timestamp.from(paidEndAt), Timestamp.from(lockAt));
    }

    public int updateProgress(UUID id, String state, Instant paidEndAt, Instant lockAt, int extendedSeconds) {
        return jdbc.update(
                """
                update sessions
                set state = ?, paid_end_at = ?, lock_at = ?, extended_seconds = ?
                where id = ? and ended_at is null
                """,
                state, Timestamp.from(paidEndAt), Timestamp.from(lockAt), extendedSeconds, id);
    }

    public int updateState(UUID id, String state) {
        return jdbc.update("update sessions set state = ? where id = ? and ended_at is null", state, id);
    }

    public int complete(UUID id, Instant endedAt, String reason) {
        return jdbc.update(
                """
                update sessions
                set state = 'LOCKED', ended_at = ?, end_reason = ?
                where id = ? and ended_at is null
                """,
                Timestamp.from(endedAt), reason, id);
    }

    public List<SessionRow> history(UUID stationId, UUID cursor, int limit) {
        return jdbc.query(
                """
                select id, tenant_id, station_id, started_by, state, paid_seconds, grace_seconds, extended_seconds,
                       countdown_seconds, start_at, paid_end_at, lock_at, ended_at, end_reason
                from sessions
                where station_id = ?
                  and (
                    ?::uuid is null
                    or (start_at, id) < (select start_at, id from sessions where id = ?)
                  )
                order by start_at desc, id desc
                limit ?
                """,
                (rs, row) -> map(rs), stationId, cursor, cursor, limit);
    }

    public boolean exists(UUID id) {
        Integer count = jdbc.queryForObject("select count(*) from sessions where id = ?", Integer.class, id);
        return count != null && count > 0;
    }

    public List<Due> due(Instant now, int displaySeconds) {
        return jdbc.query(
                "select id, tenant_id from tivnox_due_sessions(?, ?)",
                (rs, row) -> new Due(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class)),
                Timestamp.from(now), displaySeconds);
    }

    private static SessionRow map(java.sql.ResultSet rs) throws java.sql.SQLException {
        Timestamp ended = rs.getTimestamp(13);
        return new SessionRow(
                rs.getObject(1, UUID.class),
                rs.getObject(2, UUID.class),
                rs.getObject(3, UUID.class),
                rs.getObject(4, UUID.class),
                rs.getString(5),
                rs.getInt(6),
                rs.getInt(7),
                rs.getInt(8),
                rs.getInt(9),
                rs.getTimestamp(10).toInstant(),
                rs.getTimestamp(11).toInstant(),
                rs.getTimestamp(12).toInstant(),
                ended == null ? null : ended.toInstant(),
                rs.getString(14));
    }

    public record SessionRow(
            UUID id,
            UUID tenantId,
            UUID stationId,
            UUID startedBy,
            String state,
            int paidSeconds,
            int graceSeconds,
            int extendedSeconds,
            int countdownSeconds,
            Instant startAt,
            Instant paidEndAt,
            Instant lockAt,
            Instant endedAt,
            String endReason) {
    }

    public record Due(UUID id, UUID tenantId) {
    }
}

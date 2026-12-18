package com.tivnox.server.station.infra;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class StationStore {

    private final JdbcTemplate jdbc;

    public StationStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public UUID insert(UUID tenantId, String name) {
        return jdbc.queryForObject(
                "insert into stations (tenant_id, name, control_mode) values (?, ?, 'AGENT') returning id",
                UUID.class, tenantId, name);
    }

    public Optional<StationRow> find(UUID id) {
        List<StationRow> rows = jdbc.query(
                "select id, tenant_id, name, control_mode, archived_at is not null, commanded_state from stations where id = ?",
                (rs, row) -> new StationRow(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3),
                        rs.getString(4), rs.getBoolean(5), rs.getString(6)),
                id);
        return rows.stream().findFirst();
    }

    public List<StationRow> list(String cursor, int limit) {
        return jdbc.query(
                """
                select id, tenant_id, name, control_mode, false, commanded_state
                from stations
                where archived_at is null and (?::text is null or lower(name) > lower(?))
                order by lower(name)
                limit ?
                """,
                (rs, row) -> new StationRow(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3),
                        rs.getString(4), false, rs.getString(6)),
                cursor, cursor, limit);
    }

    public int rename(UUID id, String name) {
        return jdbc.update("update stations set name = ? where id = ? and archived_at is null", name, id);
    }

    public int archive(UUID id) {
        return jdbc.update("update stations set archived_at = now() where id = ? and archived_at is null", id);
    }

    public String commandedState(UUID id) {
        List<String> rows = jdbc.query("select commanded_state from stations where id = ?",
                (rs, row) -> rs.getString(1), id);
        return rows.stream().findFirst().orElse("LOCKED");
    }

    public int setCommandedState(UUID id, String state) {
        return jdbc.update("update stations set commanded_state = ? where id = ? and archived_at is null", state, id);
    }

    public record StationRow(UUID id, UUID tenantId, String name, String controlMode, boolean archived, String commandedState) {
    }
}

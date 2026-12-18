package com.tivnox.server.device.infra;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class DeviceStore {

    private final JdbcTemplate jdbc;

    public DeviceStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insertPairing(UUID id, String code, UUID installationId, String platform, String appVersion,
            String capabilitiesJson, String pollHash, Instant expiresAt) {
        call(
                """
                select tivnox_create_pairing_request(?, ?, ?, ?, ?, cast(? as jsonb), ?, ?)
                """,
                id, code, installationId, platform, appVersion, capabilitiesJson, pollHash, Timestamp.from(expiresAt));
    }

    public Optional<LockedPairing> lockPairing(String code) {
        List<LockedPairing> rows = jdbc.query(
                "select id, installation_id, platform, app_version, capabilities::text from tivnox_lock_pairing(?)",
                (rs, row) -> new LockedPairing(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3),
                        rs.getString(4), rs.getString(5)),
                code);
        return rows.stream().findFirst();
    }

    public void finishPairing(UUID pairingId, UUID tenantId, UUID deviceId, UUID stationId, String rawToken) {
        call("select tivnox_finish_pairing(?, ?, ?, ?, ?)", pairingId, tenantId, deviceId, stationId, rawToken);
    }

    public void recordBadCode(String code) {
        call("select tivnox_record_bad_code(?)", code);
    }

    public Optional<PollRow> poll(UUID id, String pollHash) {
        List<PollRow> rows = jdbc.query(
                "select out_status, out_expires_at, out_device_token, out_device_id, out_station_name from tivnox_poll_pairing(?, ?)",
                (rs, row) -> new PollRow(rs.getString(1), rs.getTimestamp(2).toInstant(), rs.getString(3),
                        rs.getObject(4, UUID.class), rs.getString(5)),
                id, pollHash);
        return rows.stream().findFirst();
    }

    public void insertDevice(UUID id, UUID tenantId, UUID stationId, UUID installationId, String platform,
            String appVersion, String capabilitiesJson, String tokenHash) {
        jdbc.update(
                """
                insert into devices (id, tenant_id, station_id, installation_id, platform, app_version, capabilities, token_hash)
                values (?, ?, ?, ?, ?, ?, cast(? as jsonb), ?)
                """,
                id, tenantId, stationId, installationId, platform, appVersion, capabilitiesJson, tokenHash);
    }

    public Optional<DeviceRow> findByTokenHash(String hash) {
        List<DeviceRow> rows = jdbc.query(
                """
                select id, tenant_id, station_id, revoked_at, installation_id, app_version, capabilities::text
                from tivnox_lookup_device_by_token(?)
                """,
                (rs, row) -> new DeviceRow(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getObject(3, UUID.class),
                        rs.getTimestamp(4) == null ? null : rs.getTimestamp(4).toInstant(), rs.getObject(5, UUID.class),
                        rs.getString(6), rs.getString(7)),
                hash);
        return rows.stream().findFirst();
    }

    public Optional<ActiveDevice> activeForStation(UUID stationId) {
        List<ActiveDevice> rows = jdbc.query(
                """
                select id, app_version, capabilities::text, last_seen_at, revoked_at, health_json::text
                from devices
                where station_id = ? and revoked_at is null
                """,
                (rs, row) -> new ActiveDevice(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3),
                        rs.getTimestamp(4) == null ? null : rs.getTimestamp(4).toInstant(), rs.getString(6)),
                stationId);
        return rows.stream().findFirst();
    }

    public void touch(UUID deviceId, Instant seen) {
        jdbc.update("update devices set last_seen_at = ? where id = ? and revoked_at is null", Timestamp.from(seen), deviceId);
    }

    public void replaceHello(UUID deviceId, String appVersion, String capabilitiesJson) {
        jdbc.update(
                "update devices set app_version = ?, capabilities = cast(? as jsonb), last_seen_at = now() where id = ? and revoked_at is null",
                appVersion, capabilitiesJson, deviceId);
    }

    public void replaceHealth(UUID deviceId, String healthJson) {
        jdbc.update(
                "update devices set health_json = cast(? as jsonb) where id = ? and revoked_at is null",
                healthJson, deviceId);
    }

    public boolean revoke(UUID stationId) {
        return jdbc.update(
                "update devices set revoked_at = now() where station_id = ? and revoked_at is null",
                stationId) > 0;
    }

    public List<StaleDevice> stale(Instant cutoff) {
        return jdbc.query(
                "select device_id, tenant_id, station_id from tivnox_stale_devices(?)",
                (rs, row) -> new StaleDevice(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getObject(3, UUID.class)),
                Timestamp.from(cutoff));
    }

    public boolean isUniqueViolation(DataAccessException exception) {
        Throwable cause = exception.getMostSpecificCause();
        return cause instanceof org.postgresql.util.PSQLException sql && "23505".equals(sql.getSQLState());
    }

    private void call(String sql, Object... args) {
        jdbc.query(sql, rs -> null, args);
    }

    public record LockedPairing(UUID id, UUID installationId, String platform, String appVersion, String capabilitiesJson) {
    }

    public record PollRow(String status, Instant expiresAt, String deviceToken, UUID deviceId, String stationName) {
    }

    public record DeviceRow(UUID id, UUID tenantId, UUID stationId, Instant revokedAt, UUID installationId, String appVersion,
            String capabilitiesJson) {
    }

    public record ActiveDevice(UUID id, String appVersion, String capabilitiesJson, Instant lastSeenAt, String healthJson) {
    }

    public record StaleDevice(UUID deviceId, UUID tenantId, UUID stationId) {
    }
}

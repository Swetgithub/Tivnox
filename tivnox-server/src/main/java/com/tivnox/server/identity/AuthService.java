package com.tivnox.server.identity;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.tivnox.server.audit.AuditWriter;
import com.tivnox.server.shared.TimeScale;
import com.tivnox.server.shared.ApiException;
import com.tivnox.server.shared.TenantContext;
import com.tivnox.server.shared.TenantGuc;

import jakarta.servlet.http.HttpServletRequest;

@Service
public class AuthService {

    public static final String REFRESH_COOKIE = "tivnox_refresh";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final TenantContext tenantContext;
    private final PasswordPolicy passwords;
    private final AccessTokens accessTokens;
    private final AuditWriter audit;
    private final LoginRateLimiter rateLimiter;
    private final TotpService totp;
    private final Clock clock;
    private final TimeScale timeScale;
    private final boolean requireTwoFactor;
    private final long refreshDays;
    private final List<String> allowedOrigins;
    private final SecureRandom random = new SecureRandom();

    public AuthService(
            JdbcTemplate jdbc,
            TransactionTemplate transactions,
            TenantContext tenantContext,
            PasswordPolicy passwords,
            AccessTokens accessTokens,
            AuditWriter audit,
            LoginRateLimiter rateLimiter,
            TotpService totp,
            Clock clock,
            TimeScale timeScale,
            @Value("${tivnox.superadmin.require-2fa:false}") boolean requireTwoFactor,
            @Value("${tivnox.jwt.refresh-days}") long refreshDays,
            @Value("${tivnox.cors.allowed-origins}") String allowedOrigins) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.passwords = passwords;
        this.accessTokens = accessTokens;
        this.audit = audit;
        this.rateLimiter = rateLimiter;
        this.totp = totp;
        this.clock = clock;
        this.timeScale = timeScale;
        this.requireTwoFactor = requireTwoFactor;
        this.refreshDays = refreshDays;
        this.allowedOrigins = List.of(allowedOrigins.split(",")).stream().map(String::trim).toList();
    }

    public JwtDecoder decoder() {
        return accessTokens.decoder();
    }

    public Issued login(String email, String password, String totpCode, String ip) {
        String normalized = email == null ? "" : email.trim().toLowerCase();
        rateLimiter.before(ip, normalized);
        UserRow user = findByEmail(normalized);
        if (user == null || !"ACTIVE".equals(user.status()) || !passwords.encoder().matches(password, user.passwordHash())) {
            rateLimiter.failure(ip, normalized);
            if (user != null) {
                audit.record(user.tenantId(), "USER", user.id(), "LOGIN_FAILURE", "user", user.id(), ip);
            }
            throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_FAILED", "Invalid email or password.");
        }
        if (!"PLATFORM_ADMIN".equals(user.role())) {
            String tenantStatus = jdbc.queryForObject("select tivnox_platform_tenant_status(?)", String.class, user.tenantId());
            if (!"ACTIVE".equals(tenantStatus)) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_FAILED", "Invalid email or password.");
            }
        }
        if (totpEnabled(normalized)) {
            if (totpCode == null || totpCode.isBlank()) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "TOTP_REQUIRED", "A second step is required.");
            }
            if (!consumeSecondFactor(user, totpCode)) {
                rateLimiter.failure(ip, normalized);
                audit.record(user.tenantId(), "USER", user.id(), "LOGIN_FAILURE", "user", user.id(), ip);
                throw new ApiException(HttpStatus.UNAUTHORIZED, "TOTP_INVALID", "That code is not right.");
            }
        }
        rateLimiter.success(normalized);
        Issued issued = issue(user, null);
        audit.record(user.tenantId(), "USER", user.id(), "LOGIN_SUCCESS", "user", user.id(), ip);
        return issued;
    }

    public Issued refresh(String rawToken, HttpServletRequest request, String ip) {
        requireBrowser(request);
        if (rawToken == null || rawToken.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_FAILED", "Authentication is required.");
        }
        TokenRow token = findToken(hash(rawToken));
        if (token == null || token.expiresAt().isBefore(clock.instant())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_FAILED", "Authentication is required.");
        }
        if (token.revokedAt() != null) {
            revokeFamily(token);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_FAILED", "Authentication is required.");
        }
        UserRow user = requireUser(token.userId(), token.tenantId());
        Issued issued = issue(user, token.familyId());
        revokeOne(token, issued.refreshId());
        return issued;
    }

    public void logout(String rawToken, HttpServletRequest request, UUID actorId, UUID tenantId, String ip) {
        requireBrowser(request);
        if (rawToken != null && !rawToken.isBlank()) {
            TokenRow token = findToken(hash(rawToken));
            if (token != null) {
                revokeFamily(token);
            }
        }
        audit.record(tenantId, "USER", actorId, "LOGOUT", "user", actorId, ip);
    }

    public void changePassword(UUID userId, UUID tenantId, String currentPassword, String newPassword, String ip) {
        passwords.check(newPassword);
        tenantContext.set(tenantId);
        try {
            String hash = transactions.execute(status -> jdbc.queryForObject(
                    "select password_hash from users where id = ?", String.class, userId));
            if (hash == null || !passwords.encoder().matches(currentPassword, hash)) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_FAILED", "Invalid email or password.");
            }
            String encoded = passwords.encoder().encode(newPassword);
            transactions.executeWithoutResult(status -> {
                TenantGuc.apply(jdbc, tenantId);
                jdbc.update("update users set password_hash = ?, must_change_password = false where id = ?", encoded, userId);
                jdbc.update("update refresh_tokens set revoked_at = now() where user_id = ? and revoked_at is null", userId);
            });
        } finally {
            tenantContext.clear();
        }
        audit.record(tenantId, "USER", userId, "PASSWORD_CHANGED", "user", userId, ip);
    }

    public Map<String, String> setupTotp(UUID userId, UUID tenantId, String email) {
        String secret = totp.newSecret();
        tenantContext.set(tenantId);
        try {
            transactions.executeWithoutResult(status -> {
                TenantGuc.apply(jdbc, tenantId);
                int updated = jdbc.update(
                        "update users set totp_secret_enc = ? where id = ? and totp_enabled = false",
                        totp.encrypt(secret), userId);
                if (updated != 1) {
                    throw new ApiException(HttpStatus.CONFLICT, "TOTP_ALREADY", "Two-factor is already on.");
                }
            });
        } finally {
            tenantContext.clear();
        }
        return Map.of("secret", secret, "otpauth_uri", totp.uri(email, secret));
    }

    public List<String> enableTotp(UUID userId, UUID tenantId, String code, String ip) {
        tenantContext.set(tenantId);
        List<String> codes;
        try {
            codes = transactions.execute(status -> {
                TenantGuc.apply(jdbc, tenantId);
                byte[] stored = jdbc.queryForObject(
                        "select totp_secret_enc from users where id = ? and totp_enabled = false", byte[].class, userId);
                if (stored == null || !totp.matches(totp.decrypt(stored), code)) {
                    throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_FAILED", "Invalid email or password.");
                }
                jdbc.update("update users set totp_enabled = true where id = ?", userId);
                jdbc.update("delete from recovery_codes where user_id = ?", userId);
                List<String> created = totp.newRecoveryCodes();
                for (String recovery : created) {
                    jdbc.update(
                            "insert into recovery_codes (tenant_id, user_id, code_hash) values (?, ?, ?)",
                            tenantId, userId, hash(recovery));
                }
                return created;
            });
        } finally {
            tenantContext.clear();
        }
        audit.record(tenantId, "USER", userId, "TOTP_ENABLED", "user", userId, ip);
        return codes;
    }

    public void disableTotp(UUID userId, UUID tenantId, String password, String code, String ip) {
        tenantContext.set(tenantId);
        try {
            String role = transactions.execute(status -> {
                TenantGuc.apply(jdbc, tenantId);
                return jdbc.queryForObject("select role from users where id = ?", String.class, userId);
            });
            if ("PLATFORM_ADMIN".equals(role)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "You cannot do that.");
            }
        } finally {
            tenantContext.clear();
        }
        tenantContext.set(tenantId);
        try {
            transactions.executeWithoutResult(status -> {
                TenantGuc.apply(jdbc, tenantId);
                String passwordHash = jdbc.queryForObject("select password_hash from users where id = ?", String.class, userId);
                if (passwordHash == null || !passwords.encoder().matches(password, passwordHash)) {
                    throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_FAILED", "Invalid email or password.");
                }
                UserRow user = new UserRow(userId, tenantId, "", passwordHash, "OWNER", "ACTIVE");
                if (!consumeSecondFactorInTransaction(user, code)) {
                    throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_FAILED", "Invalid email or password.");
                }
                jdbc.update("update users set totp_secret_enc = null, totp_enabled = false where id = ?", userId);
                jdbc.update("delete from recovery_codes where user_id = ?", userId);
            });
        } finally {
            tenantContext.clear();
        }
        audit.record(tenantId, "USER", userId, "TOTP_DISABLED", "user", userId, ip);
    }

    public Me me(UUID userId, UUID tenantId) {
        tenantContext.set(tenantId);
        try {
            return transactions.execute(status -> {
                TenantGuc.apply(jdbc, tenantId);
                return jdbc.queryForObject(
                    """
                    select u.id, u.email, u.role, t.name, u.display_name, u.phone, u.totp_enabled,
                           t.status, t.max_stations, t.valid_until,
                           (select count(*) from stations s where s.archived_at is null),
                           u.must_change_password
                    from users u join tenants t on t.id = u.tenant_id
                    where u.id = ?
                    """,
                    (rs, row) -> new Me(
                            rs.getObject(1, UUID.class),
                            rs.getString(2),
                            rs.getString(3),
                            rs.getString(4),
                            clock.instant(),
                            timeScale.scale(),
                            timeScale.secondsPerOwnerMinute(),
                            rs.getString(5),
                            rs.getString(6),
                            rs.getBoolean(7),
                            rs.getString(8),
                            rs.getInt(9),
                            rs.getTimestamp(10) == null ? null : rs.getTimestamp(10).toInstant(),
                            rs.getInt(11),
                            rs.getBoolean(12),
                            requireTwoFactor),
                    userId);
            });
        } finally {
            tenantContext.clear();
        }
    }

    public static String cookie(String raw, long maxAgeSeconds) {
        return ResponseCookie.from(REFRESH_COOKIE, raw == null ? "" : raw)
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .path("/api/v1/auth")
                .maxAge(maxAgeSeconds)
                .build()
                .toString();
    }

    private Issued issue(UserRow user, UUID familyId) {
        UUID family = familyId == null ? UUID.randomUUID() : familyId;
        String raw = newRawToken();
        UUID refreshId = UUID.randomUUID();
        Instant expires = clock.instant().plusSeconds(refreshDays * 24 * 3600);
        tenantContext.set(user.tenantId());
        try {
            transactions.executeWithoutResult(status -> {
                TenantGuc.apply(jdbc, user.tenantId());
                jdbc.update("update users set last_login_at = now() where id = ?", user.id());
                jdbc.update(
                        """
                        insert into refresh_tokens (id, tenant_id, user_id, family_id, token_hash, expires_at)
                        values (?, ?, ?, ?, ?, ?)
                        """,
                        refreshId, user.tenantId(), user.id(), family, hash(raw), java.sql.Timestamp.from(expires));
            });
        } finally {
            tenantContext.clear();
        }
        String access = accessTokens.issue(user.id(), user.tenantId(), user.role());
        return new Issued(access, raw, refreshId, cookie(raw, refreshDays * 24 * 3600));
    }

    private void revokeOne(TokenRow token, UUID replacedBy) {
        tenantContext.set(token.tenantId());
        try {
            transactions.executeWithoutResult(status -> {
                TenantGuc.apply(jdbc, token.tenantId());
                jdbc.update("update refresh_tokens set revoked_at = now(), replaced_by = ? where id = ?", replacedBy, token.id());
            });
        } finally {
            tenantContext.clear();
        }
    }

    private void revokeFamily(TokenRow token) {
        tenantContext.set(token.tenantId());
        try {
            transactions.executeWithoutResult(status -> {
                TenantGuc.apply(jdbc, token.tenantId());
                jdbc.update(
                        "update refresh_tokens set revoked_at = coalesce(revoked_at, now()) where family_id = ?",
                        token.familyId());
            });
        } finally {
            tenantContext.clear();
        }
    }

    private UserRow requireUser(UUID userId, UUID tenantId) {
        tenantContext.set(tenantId);
        try {
            UserRow user = transactions.execute(status -> {
                TenantGuc.apply(jdbc, tenantId);
                return jdbc.queryForObject(
                        "select id, tenant_id, email, password_hash, role, status from users where id = ?",
                        (rs, row) -> new UserRow(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3),
                                rs.getString(4), rs.getString(5), rs.getString(6)),
                        userId);
            });
            if (user == null || !"ACTIVE".equals(user.status())) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_FAILED", "Authentication is required.");
            }
            return user;
        } finally {
            tenantContext.clear();
        }
    }

    private boolean totpEnabled(String email) {
        Boolean enabled = jdbc.queryForObject(
                "select totp_enabled from tivnox_lookup_user_by_email(?)", Boolean.class, email);
        return Boolean.TRUE.equals(enabled);
    }

    private boolean consumeSecondFactor(UserRow user, String code) {
        tenantContext.set(user.tenantId());
        try {
            Boolean ok = transactions.execute(status -> {
                TenantGuc.apply(jdbc, user.tenantId());
                return consumeSecondFactorInTransaction(user, code);
            });
            return Boolean.TRUE.equals(ok);
        } finally {
            tenantContext.clear();
        }
    }

    private boolean consumeSecondFactorInTransaction(UserRow user, String code) {
        byte[] stored = jdbc.queryForObject("select totp_secret_enc from users where id = ?", byte[].class, user.id());
        if (stored != null && totp.matches(totp.decrypt(stored), code)) {
            return true;
        }
        int used = jdbc.update(
                "update recovery_codes set used_at = now() where user_id = ? and code_hash = ? and used_at is null",
                user.id(), hash(code));
        return used == 1;
    }

    private UserRow findByEmail(String email) {
        List<UserRow> rows = jdbc.query(
                "select id, tenant_id, email, password_hash, role, status from tivnox_lookup_user_by_email(?)",
                (rs, row) -> new UserRow(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3),
                        rs.getString(4), rs.getString(5), rs.getString(6)),
                email);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private TokenRow findToken(String hash) {
        List<TokenRow> rows = jdbc.query(
                "select id, tenant_id, user_id, family_id, expires_at, revoked_at from tivnox_lookup_refresh_token(?)",
                (rs, row) -> new TokenRow(
                        rs.getObject(1, UUID.class),
                        rs.getObject(2, UUID.class),
                        rs.getObject(3, UUID.class),
                        rs.getObject(4, UUID.class),
                        rs.getTimestamp(5).toInstant(),
                        rs.getTimestamp(6) == null ? null : rs.getTimestamp(6).toInstant()),
                hash);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void requireBrowser(HttpServletRequest request) {
        if (!"1".equals(request.getHeader("X-Tivnox-Request"))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "CSRF", "Request was rejected.");
        }
        String origin = request.getHeader("Origin");
        if (origin == null || allowedOrigins.stream().noneMatch(origin::equals)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "CSRF", "Request was rejected.");
        }
    }

    private String newRawToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    public record UserRow(UUID id, UUID tenantId, String email, String passwordHash, String role, String status) {
    }

    public record TokenRow(UUID id, UUID tenantId, UUID userId, UUID familyId, Instant expiresAt, Instant revokedAt) {
    }

    public record Issued(String accessToken, String refreshToken, UUID refreshId, String setCookie) {
    }

    public void updateProfile(UUID userId, UUID tenantId, String displayName, String phone, String parlorName, String ip) {
        tenantContext.set(tenantId);
        try {
            transactions.executeWithoutResult(status -> {
                TenantGuc.apply(jdbc, tenantId);
                jdbc.update("update users set display_name = ?, phone = ? where id = ?", displayName, phone, userId);
                String role = jdbc.queryForObject("select role from users where id = ?", String.class, userId);
                if ("OWNER".equals(role) && parlorName != null && !parlorName.isBlank()) {
                    jdbc.update("update tenants set name = ? where id = ?", parlorName.trim(), tenantId);
                }
            });
        } finally {
            tenantContext.clear();
        }
        audit.record(tenantId, "USER", userId, "PROFILE_UPDATED", "user", userId, ip);
    }

    public record Me(UUID id, String email, String role, String tenantName, Instant serverTime, int timeScale,
            int secondsPerOwnerMinute, String displayName, String phone, boolean totpEnabled, String tenantStatus,
            int maxStations, Instant validUntil, int stationsUsed, boolean mustChangePassword,
            boolean requireTwoFactor) {
    }

    public static final String SET_COOKIE = HttpHeaders.SET_COOKIE;
}

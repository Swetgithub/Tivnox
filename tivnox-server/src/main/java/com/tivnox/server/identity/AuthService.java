package com.tivnox.server.identity;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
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
import com.tivnox.server.shared.ApiException;
import com.tivnox.server.shared.TenantContext;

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
    private final Clock clock;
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
            Clock clock,
            @Value("${tivnox.jwt.refresh-days}") long refreshDays,
            @Value("${tivnox.cors.allowed-origins}") String allowedOrigins) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.passwords = passwords;
        this.accessTokens = accessTokens;
        this.audit = audit;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
        this.refreshDays = refreshDays;
        this.allowedOrigins = List.of(allowedOrigins.split(",")).stream().map(String::trim).toList();
    }

    public JwtDecoder decoder() {
        return accessTokens.decoder();
    }

    public Issued login(String email, String password, String ip) {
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
                jdbc.update("select set_config('app.tenant_id', ?, true)", tenantId.toString());
                jdbc.update("update users set password_hash = ? where id = ?", encoded, userId);
                jdbc.update("update refresh_tokens set revoked_at = now() where user_id = ? and revoked_at is null", userId);
            });
        } finally {
            tenantContext.clear();
        }
        audit.record(tenantId, "USER", userId, "PASSWORD_CHANGED", "user", userId, ip);
    }

    public Me me(UUID userId, UUID tenantId) {
        tenantContext.set(tenantId);
        try {
            return transactions.execute(status -> jdbc.queryForObject(
                    """
                    select u.id, u.email, u.role, t.name
                    from users u join tenants t on t.id = u.tenant_id
                    where u.id = ?
                    """,
                    (rs, row) -> new Me(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3), rs.getString(4), clock.instant()),
                    userId));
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
                jdbc.update("select set_config('app.tenant_id', ?, true)", user.tenantId().toString());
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
                jdbc.update("select set_config('app.tenant_id', ?, true)", token.tenantId().toString());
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
                jdbc.update("select set_config('app.tenant_id', ?, true)", token.tenantId().toString());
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
                jdbc.update("select set_config('app.tenant_id', ?, true)", tenantId.toString());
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

    public record Me(UUID id, String email, String role, String tenantName, Instant serverTime) {
    }

    public static final String SET_COOKIE = HttpHeaders.SET_COOKIE;
}

package com.tivnox.server.identity;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.tivnox.server.audit.AuditWriter;
import com.tivnox.server.mail.EmailSender;
import com.tivnox.server.shared.ApiException;
import com.tivnox.server.shared.TenantContext;
import com.tivnox.server.shared.TenantGuc;

@Service
public class InviteResetService {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final TenantContext tenantContext;
    private final PasswordPolicy passwords;
    private final EmailSender mail;
    private final LoginRateLimiter rateLimiter;
    private final AuditWriter audit;
    private final Clock clock;
    private final String consoleUrl;

    public InviteResetService(
            JdbcTemplate jdbc,
            TransactionTemplate transactions,
            TenantContext tenantContext,
            PasswordPolicy passwords,
            EmailSender mail,
            LoginRateLimiter rateLimiter,
            AuditWriter audit,
            Clock clock,
            @Value("${tivnox.console.url:http://localhost:5173}") String consoleUrl) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.passwords = passwords;
        this.mail = mail;
        this.rateLimiter = rateLimiter;
        this.audit = audit;
        this.clock = clock;
        this.consoleUrl = consoleUrl.endsWith("/") ? consoleUrl.substring(0, consoleUrl.length() - 1) : consoleUrl;
    }

    public String issueInvite(UUID tenantId, UUID userId, String email) {
        return issue(tenantId, userId, email, "INVITE", 48 * 3600, "/invite?token=");
    }

    public void forgot(String email, String ip) {
        String normalized = email == null ? "" : email.trim().toLowerCase();
        rateLimiter.before(ip, "forgot:" + normalized);
        rateLimiter.failure(ip, "forgot:" + normalized);
        List<AuthService.UserRow> rows = jdbc.query(
                "select id, tenant_id, email, password_hash, role, status from tivnox_lookup_user_by_email(?)",
                (rs, row) -> new AuthService.UserRow(
                        rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3),
                        rs.getString(4), rs.getString(5), rs.getString(6)),
                normalized);
        if (!rows.isEmpty() && "ACTIVE".equals(rows.get(0).status())) {
            AuthService.UserRow user = rows.get(0);
            issue(user.tenantId(), user.id(), user.email(), "RESET", 3600, "/reset?token=");
            audit.record(user.tenantId(), "USER", user.id(), "PASSWORD_RESET_REQUESTED", "user", user.id(), ip);
        }
    }

    public void acceptInvite(String rawToken, String password, String ip) {
        consume(rawToken, "INVITE", password, ip, true);
    }

    public void resetPassword(String rawToken, String password, String ip) {
        consume(rawToken, "RESET", password, ip, false);
    }

    private String issue(UUID tenantId, UUID userId, String email, String purpose, long ttlSeconds, String path) {
        String raw = AuthTokens.raw();
        Instant expires = clock.instant().plusSeconds(ttlSeconds);
        tenantContext.set(tenantId);
        try {
            transactions.executeWithoutResult(status -> {
                TenantGuc.apply(jdbc, tenantId);
                jdbc.update(
                        "update auth_tokens set used_at = now() where user_id = ? and purpose = ? and used_at is null",
                        userId, purpose);
                jdbc.update(
                        """
                        insert into auth_tokens (tenant_id, user_id, purpose, token_hash, expires_at)
                        values (?, ?, ?, ?, ?)
                        """,
                        tenantId, userId, purpose, AuthTokens.hash(raw), java.sql.Timestamp.from(expires));
            });
        } finally {
            tenantContext.clear();
        }
        String link = consoleUrl + path + raw;
        String subject = "INVITE".equals(purpose) ? "Set your Tivnox password" : "Reset your Tivnox password";
        mail.send(email, subject, "Open this link once: " + link);
        return link;
    }

    private void consume(String rawToken, String purpose, String password, String ip, boolean invite) {
        passwords.check(password);
        if (rawToken == null || rawToken.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TOKEN_INVALID", "That link is not valid.");
        }
        TokenRow token = lookup(AuthTokens.hash(rawToken));
        if (token == null || !purpose.equals(token.purpose()) || token.usedAt() != null
                || token.expiresAt().isBefore(clock.instant())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TOKEN_INVALID", "That link is not valid.");
        }
        String encoded = passwords.encoder().encode(password);
        tenantContext.set(token.tenantId());
        try {
            transactions.executeWithoutResult(status -> {
                TenantGuc.apply(jdbc, token.tenantId());
                int used = jdbc.update(
                        "update auth_tokens set used_at = now() where id = ? and used_at is null",
                        token.id());
                if (used != 1) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "TOKEN_INVALID", "That link is not valid.");
                }
                if (invite) {
                    jdbc.update(
                            "update users set password_hash = ?, status = 'ACTIVE', must_change_password = false where id = ? and status = 'INVITED'",
                            encoded, token.userId());
                } else {
                    jdbc.update("update users set password_hash = ?, must_change_password = false where id = ? and status = 'ACTIVE'", encoded, token.userId());
                    jdbc.update("update refresh_tokens set revoked_at = now() where user_id = ? and revoked_at is null", token.userId());
                }
            });
        } finally {
            tenantContext.clear();
        }
        audit.record(token.tenantId(), "USER", token.userId(), invite ? "INVITE_ACCEPTED" : "PASSWORD_RESET", "user", token.userId(), ip);
    }

    private TokenRow lookup(String hash) {
        List<TokenRow> rows = jdbc.query(
                "select id, tenant_id, user_id, purpose, expires_at, used_at from tivnox_lookup_auth_token(?)",
                (rs, row) -> new TokenRow(
                        rs.getObject(1, UUID.class),
                        rs.getObject(2, UUID.class),
                        rs.getObject(3, UUID.class),
                        rs.getString(4),
                        rs.getTimestamp(5).toInstant(),
                        rs.getTimestamp(6) == null ? null : rs.getTimestamp(6).toInstant()),
                hash);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private record TokenRow(UUID id, UUID tenantId, UUID userId, String purpose, Instant expiresAt, Instant usedAt) {
    }
}

package com.tivnox.server.realtime;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.tivnox.server.realtime.infra.TicketStore;
import com.tivnox.server.shared.TenantContext;
import com.tivnox.server.shared.TenantGuc;
import com.tivnox.server.shared.TokenHashes;

@Service
public class TicketService {

    private final TicketStore store;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final TenantContext tenantContext;
    private final Clock clock;
    private final long ticketSeconds;
    private final SecureRandom random = new SecureRandom();

    public TicketService(
            TicketStore store,
            JdbcTemplate jdbc,
            TransactionTemplate transactions,
            TenantContext tenantContext,
            Clock clock,
            @Value("${tivnox.console.ticket-seconds}") long ticketSeconds) {
        this.store = store;
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.clock = clock;
        this.ticketSeconds = ticketSeconds;
    }

    public String issue(UUID tenantId, UUID userId) {
        String raw = randomToken();
        tenantContext.set(tenantId);
        try {
            transactions.executeWithoutResult(status -> {
                TenantGuc.apply(jdbc, tenantId);
                store.insert(UUID.randomUUID(), tenantId, userId, TokenHashes.sha256(raw), clock.instant().plusSeconds(ticketSeconds));
            });
        } finally {
            tenantContext.clear();
        }
        return raw;
    }

    public ConsolePrincipal consume(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return store.consume(TokenHashes.sha256(raw)).map(ticket -> new ConsolePrincipal(ticket.tenantId(), ticket.userId())).orElse(null);
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public record ConsolePrincipal(UUID tenantId, UUID userId) {
    }
}

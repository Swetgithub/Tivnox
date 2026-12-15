package com.tivnox.server.command;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import com.tivnox.server.command.infra.CommandStore;
import com.tivnox.server.command.infra.CommandStore.Open;
import com.tivnox.server.session.CommandLog;
import com.tivnox.server.shared.AfterCommit;

import io.micrometer.core.instrument.MeterRegistry;

@Component
public class CommandLogAdapter implements CommandLog {

    private final CommandStore store;
    private final ApplicationEventPublisher events;
    private final MeterRegistry meters;

    public CommandLogAdapter(CommandStore store, ApplicationEventPublisher events, MeterRegistry meters) {
        this.store = store;
        this.events = events;
        this.meters = meters;
    }

    @Override
    public Optional<StoredCommand> findByKey(String idempotencyKey) {
        return store.findByKey(idempotencyKey).map(row -> new StoredCommand(row.id(), row.stationId(), row.type(), row.sessionId()));
    }

    @Override
    public UUID insert(UUID tenantId, UUID stationId, UUID sessionId, UUID actorId, String type, String idempotencyKey,
            String payloadJson, Instant expiresAt) {
        UUID id = UUID.randomUUID();
        store.insert(id, tenantId, stationId, sessionId, actorId, type, idempotencyKey, payloadJson, expiresAt);
        meters.counter("tivnox.commands", "event", "created").increment();
        AfterCommit.run(() -> events.publishEvent(new CommandQueued(tenantId, stationId, id, payloadJson)));
        return id;
    }

    @Override
    public void expireOpen(UUID tenantId, UUID stationId) {
        for (Open row : store.expireOpen(stationId)) {
            meters.counter("tivnox.commands", "event", "expired").increment();
            AfterCommit.run(() -> events.publishEvent(new CommandResolved(row.tenantId(), row.stationId(), row.id(), "EXPIRED", "UNPAIRED")));
        }
    }
}

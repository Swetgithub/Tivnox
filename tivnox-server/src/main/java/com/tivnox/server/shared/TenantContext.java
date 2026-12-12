package com.tivnox.server.shared;

import java.util.UUID;

import org.springframework.stereotype.Component;

@Component
public class TenantContext {

    private final ThreadLocal<UUID> current = new ThreadLocal<>();

    public void set(UUID tenantId) {
        current.set(tenantId);
    }

    public void clear() {
        current.remove();
    }

    public UUID current() {
        return current.get();
    }
}

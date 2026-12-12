package com.tivnox.server.session.domain;

import java.time.Instant;

public final class SessionStateMachine {

    public SessionState advance(SessionState state, Instant now, Instant startAt, Instant paidEndAt, Instant lockAt, Instant returnToLockedAt) {
        SessionState current = state;
        SessionState next = step(current, now, startAt, paidEndAt, lockAt, returnToLockedAt);
        while (next != current) {
            current = next;
            next = step(current, now, startAt, paidEndAt, lockAt, returnToLockedAt);
        }
        return current;
    }

    public SessionState step(SessionState state, Instant now, Instant startAt, Instant paidEndAt, Instant lockAt, Instant returnToLockedAt) {
        return switch (state) {
            case STARTING -> !now.isBefore(startAt) ? SessionState.RUNNING : SessionState.STARTING;
            case RUNNING -> !now.isBefore(paidEndAt) ? SessionState.GRACE : SessionState.RUNNING;
            case GRACE -> !now.isBefore(lockAt) ? SessionState.EXPIRED : SessionState.GRACE;
            case EXPIRED -> !now.isBefore(returnToLockedAt) ? SessionState.LOCKED : SessionState.EXPIRED;
            case LOCKED -> SessionState.LOCKED;
        };
    }

    public Extension extend(SessionState state, Instant paidEndAt, Instant lockAt, long addSeconds, long extendedSeconds, Instant now) {
        if (state != SessionState.RUNNING && state != SessionState.GRACE) {
            throw new IllegalStateException("extend");
        }
        Instant paidEnd = paidEndAt.plusSeconds(addSeconds);
        Instant lock = lockAt.plusSeconds(addSeconds);
        SessionState next = state == SessionState.GRACE && paidEnd.isAfter(now) ? SessionState.RUNNING : state;
        return new Extension(next, paidEnd, lock, extendedSeconds + addSeconds);
    }

    public record Extension(SessionState state, Instant paidEndAt, Instant lockAt, long extendedSeconds) {
    }
}

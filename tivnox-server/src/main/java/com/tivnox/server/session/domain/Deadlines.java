package com.tivnox.server.session.domain;

import java.time.Instant;

public record Deadlines(Instant issuedAt, Instant startAt, Instant paidEndAt, Instant lockAt) {

    public static Deadlines compute(Instant issuedAt, int countdownSeconds, long paidSeconds, long graceSeconds) {
        Instant startAt = issuedAt.plusSeconds(countdownSeconds);
        Instant paidEndAt = startAt.plusSeconds(paidSeconds);
        Instant lockAt = paidEndAt.plusSeconds(graceSeconds);
        return new Deadlines(issuedAt, startAt, paidEndAt, lockAt);
    }
}

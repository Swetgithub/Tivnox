package com.tivnox.server.session.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SessionStateMachineTest {

    private final SessionStateMachine machine = new SessionStateMachine();
    private final Instant issued = Instant.parse("2026-12-12T12:00:00Z");

    @Test
    void sixtyPlusTenUsesAbsoluteDeadlines() {
        int paid = SessionLimits.seconds(60, 60);
        int grace = SessionLimits.seconds(10, 60);
        Deadlines deadlines = Deadlines.compute(issued, SessionLimits.COUNTDOWN_SECONDS, paid, grace);
        assertThat(deadlines.startAt()).isEqualTo(issued.plusSeconds(3));
        assertThat(deadlines.paidEndAt()).isEqualTo(deadlines.startAt().plusSeconds(3600));
        assertThat(deadlines.lockAt()).isEqualTo(deadlines.paidEndAt().plusSeconds(600));
        assertThat(machine.step(SessionState.RUNNING, deadlines.paidEndAt(), deadlines.startAt(), deadlines.paidEndAt(),
                deadlines.lockAt(), deadlines.lockAt().plusSeconds(10))).isEqualTo(SessionState.GRACE);
        assertThat(machine.step(SessionState.GRACE, deadlines.lockAt(), deadlines.startAt(), deadlines.paidEndAt(),
                deadlines.lockAt(), deadlines.lockAt().plusSeconds(10))).isEqualTo(SessionState.EXPIRED);
    }

    @Test
    void lateDeliveryDoesNotMoveDeadlines() {
        Deadlines original = Deadlines.compute(issued, 3, 3600, 600);
        Instant late = original.startAt().plusSeconds(30);
        assertThat(original.paidEndAt()).isEqualTo(original.startAt().plusSeconds(3600));
        assertThat(original.lockAt()).isEqualTo(original.paidEndAt().plusSeconds(600));
        assertThat(machine.advance(SessionState.STARTING, late, original.startAt(), original.paidEndAt(), original.lockAt(),
                original.lockAt().plusSeconds(10))).isEqualTo(SessionState.RUNNING);
        assertThat(original.paidEndAt()).isEqualTo(issued.plusSeconds(3 + 3600));
    }

    @Test
    void restartPastLockCompletesOnce() {
        Deadlines deadlines = Deadlines.compute(issued, 3, 60, 10);
        Instant after = deadlines.lockAt().plusSeconds(10);
        SessionState first = machine.advance(SessionState.STARTING, after, deadlines.startAt(), deadlines.paidEndAt(),
                deadlines.lockAt(), after);
        SessionState second = machine.advance(first, after, deadlines.startAt(), deadlines.paidEndAt(), deadlines.lockAt(), after);
        assertThat(first).isEqualTo(SessionState.LOCKED);
        assertThat(second).isEqualTo(SessionState.LOCKED);
    }

    @ParameterizedTest
    @CsvSource({
            "RUNNING, 0, 900, RUNNING",
            "GRACE, 300, 900, RUNNING",
            "GRACE, 300, 60, GRACE"
    })
    void extendMovesBothDeadlines(String state, long intoGraceSeconds, long addSeconds, String expected) {
        Instant paidEnd = issued.plusSeconds(3600);
        Instant lock = paidEnd.plusSeconds(600);
        Instant now = "GRACE".equals(state) ? paidEnd.plusSeconds(intoGraceSeconds) : paidEnd.minusSeconds(60);
        SessionStateMachine.Extension extension = machine.extend(SessionState.valueOf(state), paidEnd, lock, addSeconds, 0, now);
        assertThat(extension.paidEndAt()).isEqualTo(paidEnd.plusSeconds(addSeconds));
        assertThat(extension.lockAt()).isEqualTo(lock.plusSeconds(addSeconds));
        assertThat(extension.lockAt()).isEqualTo(extension.paidEndAt().plusSeconds(600));
        assertThat(extension.extendedSeconds()).isEqualTo(addSeconds);
        assertThat(extension.state()).isEqualTo(SessionState.valueOf(expected));
    }

    @Test
    void paidAndGraceDeadlinesMatchTheReference() {
        Deadlines deadlines = Deadlines.compute(issued, 3, 3600, 600);
        assertThat(deadlines.issuedAt()).isEqualTo(issued);
        assertThat(deadlines.startAt()).isEqualTo(issued.plusSeconds(3));
        assertThat(deadlines.paidEndAt()).isEqualTo(issued.plusSeconds(3603));
        assertThat(deadlines.lockAt()).isEqualTo(issued.plusSeconds(4203));
    }

    @Test
    void extendDuringGraceReturnsToRunning() {
        Instant paidEnd = issued.plusSeconds(60);
        Instant lock = paidEnd.plusSeconds(10);
        Instant duringGrace = paidEnd.plusSeconds(5);
        SessionStateMachine.Extension extension = machine.extend(SessionState.GRACE, paidEnd, lock, 30, 0, duringGrace);
        assertThat(extension.state()).isEqualTo(SessionState.RUNNING);
        assertThat(extension.paidEndAt()).isEqualTo(paidEnd.plusSeconds(30));
        assertThat(extension.lockAt()).isEqualTo(lock.plusSeconds(30));
        assertThat(extension.extendedSeconds()).isEqualTo(30);
    }

    @Test
    void extendIsRejectedOutsideRunningAndGrace() {
        assertThatThrownBy(() -> machine.extend(SessionState.STARTING, issued, issued, 30, 0, issued))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> machine.extend(SessionState.EXPIRED, issued, issued, 30, 0, issued))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> machine.extend(SessionState.LOCKED, issued, issued, 30, 0, issued))
                .isInstanceOf(IllegalStateException.class);
    }
}

package com.tivnox.control

import com.tivnox.control.protocol.ApplyResult
import com.tivnox.control.protocol.Deadlines
import com.tivnox.control.protocol.DeviceState
import com.tivnox.control.session.SessionEngine
import com.tivnox.control.session.Snapshot
import com.tivnox.control.time.FakeClock
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionEngineTest {
    private val start = Instant.parse("2026-12-12T12:00:03Z")
    private val clock = FakeClock(wallMs = start.toEpochMilli() - 3_000, elapsedMs = 1_000)

    private fun deadlines(
        paidEnd: String = "2026-12-12T13:00:03Z",
        lockAt: String = "2026-12-12T13:10:03Z",
        sessionId: String = "session-1",
    ) = Deadlines(sessionId, "2026-12-12T12:00:03Z", paidEnd, lockAt, 3, 60)

    @Test
    fun lockedIsTheDefault() {
        val engine = SessionEngine(clock)
        assertEquals(DeviceState.LOCKED, engine.state)
        assertNull(engine.deadlines)
    }

    @Test
    fun startThenRunningThenGraceThenExpiredThenLocked() {
        val engine = SessionEngine(clock)
        engine.anchor(clock.wall())
        assertEquals(ApplyResult.APPLIED, engine.apply("c1", "SESSION_START", deadlines()))
        assertEquals(DeviceState.STARTING, engine.state)
        assertEquals("3", engine.countdownLabel())
        clock.advance(3_000)
        assertEquals(DeviceState.RUNNING, engine.tick())
        assertNull(engine.countdownLabel())
        clock.advance(3_600_000)
        assertEquals(DeviceState.GRACE, engine.tick())
        clock.advance(600_000)
        assertEquals(DeviceState.EXPIRED, engine.tick())
        clock.advance(10_000)
        assertEquals(DeviceState.LOCKED, engine.tick())
        assertNull(engine.deadlines)
    }

    @Test
    fun lateStartKeepsOriginalDeadlines() {
        val engine = SessionEngine(clock)
        engine.anchor(clock.wall())
        clock.advance(10_000)
        val original = deadlines()
        engine.apply("c1", "SESSION_START", original)
        assertEquals(DeviceState.RUNNING, engine.state)
        assertEquals(original.paidEndAt, engine.deadlines?.paidEndAt)
        assertEquals(original.lockAt, engine.deadlines?.lockAt)
    }

    @Test
    fun duplicateCommandIdIsIdempotent() {
        val engine = SessionEngine(clock)
        engine.anchor(clock.wall())
        engine.apply("c1", "SESSION_START", deadlines())
        assertEquals(ApplyResult.APPLIED, engine.apply("c1", "SESSION_START", deadlines(sessionId = "other")))
        assertEquals("session-1", engine.deadlines?.sessionId)
    }

    @Test
    fun startWhileActiveIsRejected() {
        val engine = SessionEngine(clock)
        engine.anchor(clock.wall())
        engine.apply("c1", "SESSION_START", deadlines())
        clock.advance(3_000)
        engine.tick()
        assertEquals(ApplyResult.REJECTED, engine.apply("c2", "SESSION_START", deadlines(sessionId = "session-2")))
        assertEquals("session-1", engine.deadlines?.sessionId)
    }

    @Test
    fun extendDuringGraceReturnsToRunning() {
        val engine = SessionEngine(clock)
        engine.anchor(clock.wall())
        engine.apply("c1", "SESSION_START", deadlines())
        clock.advance(3_000 + 3_600_000)
        assertEquals(DeviceState.GRACE, engine.tick())
        val extended = deadlines(paidEnd = "2026-12-12T13:15:03Z", lockAt = "2026-12-12T13:25:03Z")
        assertEquals(ApplyResult.APPLIED, engine.apply("c2", "SESSION_EXTEND", extended))
        assertEquals(DeviceState.RUNNING, engine.state)
        assertEquals(extended.lockAt, engine.deadlines?.lockAt)
    }

    @Test
    fun extendOutsideRunningOrGraceIsRejected() {
        val engine = SessionEngine(clock)
        assertEquals(ApplyResult.REJECTED, engine.apply("c1", "SESSION_EXTEND", deadlines()))
    }

    @Test
    fun lockNowClearsTheSession() {
        val engine = SessionEngine(clock)
        engine.anchor(clock.wall())
        engine.apply("c1", "SESSION_START", deadlines())
        clock.advance(3_000)
        engine.tick()
        assertEquals(ApplyResult.APPLIED, engine.apply("c2", "LOCK_NOW", null, "LOCKED_BY_USER"))
        assertEquals(DeviceState.LOCKED, engine.state)
        assertNull(engine.deadlines)
    }

    @Test
    fun offlinePastLockAtLocksLocally() {
        val engine = SessionEngine(clock)
        engine.anchor(clock.wall())
        engine.apply("c1", "SESSION_START", deadlines())
        engine.restore(engine.snapshot())
        clock.advance(3_000 + 3_600_000 + 600_000 + 10_000)
        assertEquals(DeviceState.LOCKED, engine.boot(engine.snapshot().copy(lastServerTime = clock.wall().minusSeconds(1))))
    }

    @Test
    fun clockMovedBackwardsLocks() {
        val engine = SessionEngine(clock)
        val saved = Snapshot(
            state = DeviceState.RUNNING,
            deadlines = deadlines(),
            lastServerTime = clock.wall(),
        )
        clock.wallMs -= 120_000
        assertEquals(DeviceState.LOCKED, engine.boot(saved))
        assertNull(engine.deadlines)
    }

    @Test
    fun bootReleasedStaysReleased() {
        val engine = SessionEngine(clock)
        assertEquals(
            DeviceState.RELEASED,
            engine.boot(Snapshot(state = DeviceState.RELEASED, lastServerTime = clock.wall())),
        )
    }

    @Test
    fun bootLockedStaysLocked() {
        val engine = SessionEngine(clock)
        assertEquals(DeviceState.LOCKED, engine.boot(Snapshot(state = DeviceState.LOCKED, lastServerTime = clock.wall())))
    }

    @Test
    fun bootResumesASessionWithTimeLeft() {
        val engine = SessionEngine(clock)
        val saved = Snapshot(
            state = DeviceState.RUNNING,
            deadlines = deadlines(),
            lastServerTime = start,
        )
        clock.wallMs = start.toEpochMilli() + 60_000
        clock.elapsedMs = 2_000
        assertEquals(DeviceState.RUNNING, engine.boot(saved))
        assertEquals("session-1", engine.deadlines?.sessionId)
    }

    @Test
    fun bootLocksWhenTheSessionAlreadyExpired() {
        val engine = SessionEngine(clock)
        val saved = Snapshot(
            state = DeviceState.RUNNING,
            deadlines = deadlines(),
            lastServerTime = start,
        )
        clock.wallMs = Instant.parse("2026-12-12T13:10:14Z").toEpochMilli()
        assertEquals(DeviceState.LOCKED, engine.boot(saved))
        assertNull(engine.deadlines)
    }

    @Test
    fun newlyPairedIsReleased() {
        val engine = SessionEngine(clock)
        engine.markNewlyPaired()
        assertEquals(DeviceState.RELEASED, engine.state)
        assertEquals(DeviceState.RELEASED, engine.tick())
    }

    @Test
    fun releaseCommandClearsTheOverlayState() {
        val engine = SessionEngine(clock)
        engine.apply("c1", "LOCK_NOW", null)
        assertEquals(ApplyResult.APPLIED, engine.apply("c2", "RELEASE", null))
        assertEquals(DeviceState.RELEASED, engine.state)
    }

    @Test
    fun unknownCommandIsRejectedIncludingOnAnOlderBuild() {
        val engine = SessionEngine(clock)
        assertEquals(ApplyResult.REJECTED, engine.apply("c1", "NOPE", null))
    }

    @Test
    fun bootWithoutASessionStaysLocked() {
        val engine = SessionEngine(clock)
        assertEquals(DeviceState.LOCKED, engine.boot(Snapshot(lastServerTime = clock.wall())))
    }

    @Test
    fun syncWithNoSessionLocksEvenIfLocalWasRunning() {
        val engine = SessionEngine(clock)
        engine.anchor(clock.wall())
        engine.apply("c1", "SESSION_START", deadlines())
        clock.advance(3_000)
        engine.tick()
        engine.syncFromServer(DeviceState.LOCKED, null)
        assertEquals(DeviceState.LOCKED, engine.state)
    }

    @Test
    fun syncReleasedConvergesWhenTheServerSaysReleased() {
        val engine = SessionEngine(clock)
        engine.syncFromServer(DeviceState.RELEASED, null)
        assertEquals(DeviceState.RELEASED, engine.state)
    }

    @Test
    fun reconnectConvergesToTheServerState() {
        val engine = SessionEngine(clock)
        engine.markNewlyPaired()
        engine.syncFromServer(DeviceState.LOCKED, null)
        assertEquals(DeviceState.LOCKED, engine.state)
        engine.syncFromServer(DeviceState.RELEASED, null)
        assertEquals(DeviceState.RELEASED, engine.state)
    }

    @Test
    fun unpairWipes() {
        val engine = SessionEngine(clock)
        engine.anchor(clock.wall())
        engine.apply("c1", "SESSION_START", deadlines())
        assertEquals(ApplyResult.APPLIED, engine.apply("c2", "UNPAIR", null))
        assertTrue(engine.wiped)
        assertEquals(DeviceState.LOCKED, engine.state)
        assertNull(engine.deadlines)
    }

    @Test
    fun anchoredTimeIgnoresAWallClockJump() {
        val engine = SessionEngine(clock)
        engine.anchor(clock.wall())
        engine.apply("c1", "SESSION_START", deadlines())
        clock.wallMs += 3_600_000
        clock.elapsedMs += 1_000
        assertEquals(DeviceState.STARTING, engine.tick())
    }
}

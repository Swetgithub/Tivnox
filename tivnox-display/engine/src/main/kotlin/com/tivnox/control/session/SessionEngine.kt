package com.tivnox.control.session

import com.tivnox.control.protocol.ApplyResult
import com.tivnox.control.protocol.Deadlines
import com.tivnox.control.protocol.DeviceState
import com.tivnox.control.time.ClockSync
import com.tivnox.control.time.EngineClock
import java.time.Instant

data class Snapshot(
    val state: DeviceState = DeviceState.LOCKED,
    val deadlines: Deadlines? = null,
    val lastServerTime: Instant? = null,
    val appliedCommandIds: Set<String> = emptySet(),
)

/**
 * Local session engine. Deadlines are absolute. The TV does not recompute them from durations.
 * If it cannot decide, it locks.
 */
class SessionEngine(
    private val clock: EngineClock,
    private val sync: ClockSync = ClockSync(),
) {
    var state: DeviceState = DeviceState.LOCKED
        private set
    var deadlines: Deadlines? = null
        private set
    var lastServerTime: Instant? = null
        private set
    private val applied = linkedSetOf<String>()
    var wiped: Boolean = false
        private set

    fun now(): Instant = sync.serverNow(clock)

    fun snapshot(): Snapshot = Snapshot(state, deadlines, lastServerTime, applied.toSet())

    fun restore(saved: Snapshot) {
        state = saved.state
        deadlines = saved.deadlines
        lastServerTime = saved.lastServerTime
        applied.clear()
        applied.addAll(saved.appliedCommandIds)
        sync.clear()
        wiped = false
    }

    /** After reboot, with no server contact. Wall clock only. */
    fun boot(saved: Snapshot): DeviceState {
        restore(saved)
        val last = saved.lastServerTime
        if (last != null && clock.wall().isBefore(last)) {
            return lock()
        }
        if (saved.deadlines == null) {
            return lock()
        }
        return tick()
    }

    fun anchor(serverTime: Instant) {
        lastServerTime = serverTime
        sync.anchor(serverTime, clock.elapsedRealtime())
    }

    fun apply(commandId: String, cmd: String, deadlines: Deadlines?, reason: String? = null): ApplyResult {
        if (commandId in applied) {
            return ApplyResult.APPLIED
        }
        val result = when (cmd) {
            "SESSION_START" -> start(deadlines)
            "SESSION_EXTEND" -> extend(deadlines)
            "LOCK_NOW" -> {
                lock()
                ApplyResult.APPLIED
            }
            "SYNC" -> {
                converge(deadlines, stateFromServer = null)
                ApplyResult.APPLIED
            }
            "UNPAIR" -> {
                wipe()
                ApplyResult.APPLIED
            }
            else -> ApplyResult.REJECTED
        }
        if (result == ApplyResult.APPLIED) {
            applied.add(commandId)
        }
        return result
    }

    fun syncFromServer(serverState: DeviceState?, deadlines: Deadlines?) {
        if (deadlines == null || serverState == null || serverState == DeviceState.LOCKED) {
            lock()
            return
        }
        this.deadlines = deadlines
        state = serverState
        tick()
    }

    fun tick(): DeviceState {
        val current = deadlines
        if (current == null) {
            return lock()
        }
        val moment = now()
        val start = Instant.parse(current.startAt)
        val paid = Instant.parse(current.paidEndAt)
        val lockAt = Instant.parse(current.lockAt)
        val next = when {
            moment.isBefore(start) -> DeviceState.STARTING
            moment.isBefore(paid) -> DeviceState.RUNNING
            moment.isBefore(lockAt) -> DeviceState.GRACE
            moment.isBefore(lockAt.plusSeconds(10)) -> DeviceState.EXPIRED
            else -> DeviceState.LOCKED
        }
        state = next
        if (next == DeviceState.LOCKED) {
            deadlines = null
        }
        return state
    }

    fun countdownLabel(): String? {
        val current = deadlines ?: return null
        if (state != DeviceState.STARTING) {
            return null
        }
        val remaining = java.time.Duration.between(now(), Instant.parse(current.startAt)).seconds + 1
        val shown = remaining.coerceIn(1, current.countdownSeconds.toLong())
        return shown.toString()
    }

    private fun start(next: Deadlines?): ApplyResult {
        if (next == null) {
            return ApplyResult.REJECTED
        }
        if (deadlines != null && deadlines?.sessionId != next.sessionId) {
            return ApplyResult.REJECTED
        }
        deadlines = next
        state = DeviceState.STARTING
        tick()
        return ApplyResult.APPLIED
    }

    private fun extend(next: Deadlines?): ApplyResult {
        val current = deadlines
        if (next == null || current == null) {
            return ApplyResult.REJECTED
        }
        if (state != DeviceState.RUNNING && state != DeviceState.GRACE) {
            return ApplyResult.REJECTED
        }
        if (current.sessionId != next.sessionId) {
            return ApplyResult.REJECTED
        }
        deadlines = next
        tick()
        return ApplyResult.APPLIED
    }

    private fun converge(next: Deadlines?, stateFromServer: DeviceState?) {
        if (next == null) {
            lock()
        } else {
            deadlines = next
            if (stateFromServer != null) {
                state = stateFromServer
            }
            tick()
        }
    }

    private fun lock(): DeviceState {
        state = DeviceState.LOCKED
        deadlines = null
        return state
    }

    private fun wipe() {
        lock()
        applied.clear()
        lastServerTime = null
        sync.clear()
        wiped = true
    }
}

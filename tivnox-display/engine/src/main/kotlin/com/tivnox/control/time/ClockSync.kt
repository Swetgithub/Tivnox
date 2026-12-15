package com.tivnox.control.time

import java.time.Instant

/** Wall clock plus a monotonic elapsed clock. Tests supply both. */
interface EngineClock {
    fun wall(): Instant
    fun elapsedRealtime(): Long
}

class FakeClock(
    var wallMs: Long = 0L,
    var elapsedMs: Long = 0L,
) : EngineClock {
    override fun wall(): Instant = Instant.ofEpochMilli(wallMs)
    override fun elapsedRealtime(): Long = elapsedMs

    fun advance(ms: Long) {
        wallMs += ms
        elapsedMs += ms
    }
}

/**
 * While anchored, session time follows elapsedRealtime, not the wall clock (spec 7.6).
 */
class ClockSync {
    var anchorServer: Instant? = null
        private set
    var anchorElapsed: Long? = null
        private set

    fun anchor(serverTime: Instant, elapsedRealtime: Long) {
        anchorServer = serverTime
        anchorElapsed = elapsedRealtime
    }

    fun clear() {
        anchorServer = null
        anchorElapsed = null
    }

    fun serverNow(clock: EngineClock): Instant {
        val server = anchorServer
        val elapsed = anchorElapsed
        if (server == null || elapsed == null) {
            return clock.wall()
        }
        return server.plusMillis(clock.elapsedRealtime() - elapsed)
    }

    fun anchored(): Boolean = anchorServer != null
}

package com.tivnox.control.release

import com.tivnox.control.time.EngineClock

/**
 * Back ×5 within 5 seconds while locked, only after 30 seconds offline.
 * The release lasts 30 minutes, then locks again if still offline.
 */
class LocalRelease(private val clock: EngineClock) {
    private val presses = ArrayDeque<Long>()
    var releasedUntilElapsed: Long? = null
        private set
    var used: Boolean = false
        private set
    var pendingEvent: Boolean = false
        private set

    fun noteOnline() {
        presses.clear()
    }

    fun onBack(locked: Boolean, lastOnlineElapsed: Long, currentlyOnline: Boolean): Boolean {
        if (!locked || currentlyOnline) {
            presses.clear()
            return false
        }
        val now = clock.elapsedRealtime()
        if (now - lastOnlineElapsed < LocalReleaseRules.OFFLINE_BEFORE_MS) {
            presses.clear()
            return false
        }
        presses.addLast(now)
        while (presses.isNotEmpty() && now - presses.first() > LocalReleaseRules.BACK_WINDOW_MS) {
            presses.removeFirst()
        }
        if (presses.size < LocalReleaseRules.BACK_PRESSES) {
            return false
        }
        presses.clear()
        releasedUntilElapsed = now + LocalReleaseRules.RELEASE_DURATION_MS
        used = true
        pendingEvent = true
        return true
    }

    fun tick(currentlyOnline: Boolean): Boolean {
        val until = releasedUntilElapsed ?: return false
        if (clock.elapsedRealtime() < until) {
            return false
        }
        releasedUntilElapsed = null
        return !currentlyOnline
    }

    fun consumeEvent(): Boolean {
        if (!pendingEvent) {
            return false
        }
        pendingEvent = false
        return true
    }
}

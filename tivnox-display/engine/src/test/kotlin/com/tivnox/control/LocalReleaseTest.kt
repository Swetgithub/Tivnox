package com.tivnox.control

import com.tivnox.control.release.LocalRelease
import com.tivnox.control.release.LocalReleaseRules
import com.tivnox.control.time.FakeClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LocalReleaseTest {
    private val clock = FakeClock(elapsedMs = 100_000)
    private val release = LocalRelease(clock)

    @Test
    fun fiveBacksWithinFiveSecondsReleaseWhenOfflineLongEnough() {
        val lastOnline = clock.elapsedRealtime()
        clock.advance(LocalReleaseRules.OFFLINE_BEFORE_MS)
        repeat(4) {
            assertFalse(release.onBack(locked = true, lastOnlineElapsed = lastOnline, currentlyOnline = false))
            clock.advance(200)
        }
        assertTrue(release.onBack(locked = true, lastOnlineElapsed = lastOnline, currentlyOnline = false))
        assertTrue(release.used)
        assertTrue(release.pendingEvent)
    }

    @Test
    fun sequenceOutsideFiveSecondsDoesNothing() {
        val lastOnline = clock.elapsedRealtime()
        clock.advance(LocalReleaseRules.OFFLINE_BEFORE_MS)
        repeat(4) {
            release.onBack(locked = true, lastOnlineElapsed = lastOnline, currentlyOnline = false)
            clock.advance(200)
        }
        clock.advance(LocalReleaseRules.BACK_WINDOW_MS)
        assertFalse(release.onBack(locked = true, lastOnlineElapsed = lastOnline, currentlyOnline = false))
        assertFalse(release.used)
    }

    @Test
    fun noEffectUntilOfflineForThirtySeconds() {
        val lastOnline = clock.elapsedRealtime()
        clock.advance(LocalReleaseRules.OFFLINE_BEFORE_MS - 1)
        repeat(5) {
            assertFalse(release.onBack(locked = true, lastOnlineElapsed = lastOnline, currentlyOnline = false))
        }
        assertFalse(release.used)
    }

    @Test
    fun noEffectWhileOnline() {
        val lastOnline = clock.elapsedRealtime()
        clock.advance(LocalReleaseRules.OFFLINE_BEFORE_MS)
        repeat(5) {
            assertFalse(release.onBack(locked = true, lastOnlineElapsed = lastOnline, currentlyOnline = true))
        }
        assertFalse(release.used)
    }

    @Test
    fun relocksAfterThirtyMinutesIfStillOffline() {
        val lastOnline = clock.elapsedRealtime()
        clock.advance(LocalReleaseRules.OFFLINE_BEFORE_MS)
        repeat(5) { release.onBack(locked = true, lastOnlineElapsed = lastOnline, currentlyOnline = false) }
        clock.advance(LocalReleaseRules.RELEASE_DURATION_MS - 1)
        assertFalse(release.tick(currentlyOnline = false))
        clock.advance(1)
        assertTrue(release.tick(currentlyOnline = false))
    }

    @Test
    fun reconnectSendsThePendingEventOnce() {
        val lastOnline = clock.elapsedRealtime()
        clock.advance(LocalReleaseRules.OFFLINE_BEFORE_MS)
        repeat(5) { release.onBack(locked = true, lastOnlineElapsed = lastOnline, currentlyOnline = false) }
        assertTrue(release.consumeEvent())
        assertFalse(release.consumeEvent())
        assertEquals(false, release.pendingEvent)
    }
}

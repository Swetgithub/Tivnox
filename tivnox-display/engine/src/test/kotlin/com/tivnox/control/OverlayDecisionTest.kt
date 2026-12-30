package com.tivnox.control

import com.tivnox.control.protocol.DeviceState
import com.tivnox.control.session.OverlayDecision
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OverlayDecisionTest {
    @Test
    fun unpairedNeverOverlays() {
        for (state in DeviceState.entries) {
            val requires = OverlayDecision.stateRequiresOverlay(state, warningVisible = true)
            assertFalse(OverlayDecision.mayShow(paired = false, overlayPermitted = true, stateRequiresOverlay = requires))
            assertFalse(OverlayDecision.mayShow(paired = false, overlayPermitted = false, stateRequiresOverlay = true))
        }
        assertEquals("UNPAIRED", OverlayDecision.visibleState(false, DeviceState.LOCKED))
    }

    @Test
    fun releasedNeverOverlays() {
        assertFalse(OverlayDecision.stateRequiresOverlay(DeviceState.RELEASED))
        assertFalse(
            OverlayDecision.mayShow(
                paired = true,
                overlayPermitted = true,
                stateRequiresOverlay = OverlayDecision.stateRequiresOverlay(DeviceState.RELEASED),
            ),
        )
        assertEquals("RELEASED", OverlayDecision.visibleState(true, DeviceState.RELEASED))
    }

    @Test
    fun lockedOverlaysOnlyWhenPairedAndPermitted() {
        assertTrue(OverlayDecision.stateRequiresOverlay(DeviceState.LOCKED))
        assertTrue(OverlayDecision.mayShow(paired = true, overlayPermitted = true, stateRequiresOverlay = true))
        assertFalse(OverlayDecision.mayShow(paired = true, overlayPermitted = false, stateRequiresOverlay = true))
        assertFalse(OverlayDecision.mayShow(paired = false, overlayPermitted = true, stateRequiresOverlay = true))
        assertEquals("LOCKED", OverlayDecision.visibleState(true, DeviceState.LOCKED))
    }
}

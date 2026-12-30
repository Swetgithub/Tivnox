package com.tivnox.control.session

import com.tivnox.control.protocol.DeviceState

/**
 * Whether the lock overlay may be drawn.
 * An unpaired device never overlays. RELEASED never overlays.
 * LOCKED overlays only when the device is paired and overlay permission is granted.
 */
object OverlayDecision {
    fun stateRequiresOverlay(state: DeviceState, warningVisible: Boolean = false): Boolean {
        return when (state) {
            DeviceState.RELEASED -> false
            DeviceState.RUNNING, DeviceState.GRACE -> warningVisible
            DeviceState.LOCKED,
            DeviceState.STARTING,
            DeviceState.EXPIRED,
            -> true
        }
    }

    fun mayShow(paired: Boolean, overlayPermitted: Boolean, stateRequiresOverlay: Boolean): Boolean {
        return paired && overlayPermitted && stateRequiresOverlay
    }

    fun visibleState(paired: Boolean, engineState: DeviceState): String {
        return if (!paired) "UNPAIRED" else engineState.name
    }
}

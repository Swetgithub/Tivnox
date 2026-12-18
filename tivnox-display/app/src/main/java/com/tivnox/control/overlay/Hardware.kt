package com.tivnox.control.overlay

interface OverlayController {
    fun canDraw(): Boolean
    fun show(text: String, dimFooter: Boolean)
    fun hide()
    fun setBackHandler(handler: (() -> Unit)?)
}

interface AudioController {
    /** Returns the mute state read back from the platform. */
    fun setMuted(muted: Boolean): Boolean
}

interface KioskController {
    fun isDeviceOwner(): Boolean
    fun enterLockTask(): Boolean
}

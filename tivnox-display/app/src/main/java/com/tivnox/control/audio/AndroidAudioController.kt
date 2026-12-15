package com.tivnox.control.audio

import android.content.Context
import android.media.AudioManager
import com.tivnox.control.overlay.AudioController

class AndroidAudioController(context: Context) : AudioController {
    private val audio = context.getSystemService(AudioManager::class.java)

    override fun setMuted(muted: Boolean): Boolean {
        val direction = if (muted) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
        return audio.isStreamMute(AudioManager.STREAM_MUSIC) == muted
    }
}

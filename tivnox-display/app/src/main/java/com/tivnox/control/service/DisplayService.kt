package com.tivnox.control.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.tivnox.control.R
import com.tivnox.control.audio.AndroidAudioController
import com.tivnox.control.net.DeviceConnection
import com.tivnox.control.net.DeviceIdentity
import com.tivnox.control.overlay.AudioController
import com.tivnox.control.overlay.OverlayController
import com.tivnox.control.overlay.WindowOverlayController
import com.tivnox.control.protocol.DeviceState
import com.tivnox.control.security.KeystoreTokenStore
import com.tivnox.control.session.FileStateStore
import com.tivnox.control.session.SessionEngine
import com.tivnox.control.time.EngineClock
import java.time.Instant

object DisplayRuntime {
    @Volatile var code: String? = null
    @Volatile var expiresAt: String? = null
    @Volatile var status: String = "LOCKED"
}

class DisplayService : Service() {
    private val clock = object : EngineClock {
        override fun wall(): Instant = Instant.now()
        override fun elapsedRealtime(): Long = android.os.SystemClock.elapsedRealtime()
    }
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var engine: SessionEngine
    private lateinit var connection: DeviceConnection
    private lateinit var overlay: OverlayController
    private lateinit var audio: AudioController
    private lateinit var stateStore: FileStateStore
    private var graceShownAt = 0L
    private var warnedFinalMinute = false

    private val tick = object : Runnable {
        override fun run() {
            val state = engine.tick()
            stateStore.save(engine.snapshot())
            render(state)
            handler.postDelayed(this, 1000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(1, notification())
        engine = SessionEngine(clock)
        stateStore = FileStateStore(filesDir.resolve("session.txt"))
        stateStore.load()?.let { engine.boot(it) }
        overlay = WindowOverlayController(this)
        audio = AndroidAudioController(this)
        val identity = DeviceIdentity(filesDir)
        connection = DeviceConnection(
            store = KeystoreTokenStore(this),
            engine = engine,
            identity = identity,
            onUi = { code, expires, state ->
                handler.post {
                    DisplayRuntime.code = code
                    DisplayRuntime.expiresAt = expires
                    DisplayRuntime.status = state.name
                    stateStore.save(engine.snapshot())
                    render(state)
                }
            },
            onPermissionMissing = { !overlay.canDraw() },
        )
        connection.start()
        handler.post(tick)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        connection.stop()
        super.onDestroy()
    }

    private fun render(state: DeviceState) {
        DisplayRuntime.status = state.name
        if (!overlay.canDraw()) {
            return
        }
        if (state != DeviceState.GRACE) {
            graceShownAt = 0L
        }
        if (state != DeviceState.RUNNING) {
            warnedFinalMinute = false
        }
        when (state) {
            DeviceState.RUNNING -> {
                val label = finalMinute()
                if (label != null && !warnedFinalMinute) {
                    warnedFinalMinute = true
                    overlay.show(label, false)
                } else {
                    overlay.hide()
                    audio.setMuted(false)
                }
            }
            DeviceState.STARTING -> {
                overlay.show(getString(R.string.game_starting) + " " + (engine.countdownLabel() ?: ""), false)
                audio.setMuted(true)
            }
            DeviceState.GRACE -> {
                if (graceShownAt == 0L) {
                    graceShownAt = clock.elapsedRealtime()
                }
                if (clock.elapsedRealtime() - graceShownAt < 10_000) {
                    overlay.show(getString(R.string.grace_message), false)
                } else {
                    overlay.hide()
                }
                audio.setMuted(false)
            }
            DeviceState.EXPIRED -> {
                overlay.show(getString(R.string.time_over), false)
                audio.setMuted(true)
            }
            DeviceState.LOCKED -> {
                overlay.show(DisplayRuntime.code.orEmpty(), true)
                audio.setMuted(true)
            }
        }
    }

    private fun finalMinute(): String? {
        val deadlines = engine.deadlines ?: return null
        val remaining = java.time.Duration.between(engine.now(), Instant.parse(deadlines.lockAt)).seconds
        return if (remaining in 1..deadlines.finalWarningSeconds.toLong()) getString(R.string.final_minute) else null
    }

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel("tivnox", getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW)
        channel.description = getString(R.string.channel_description)
        manager.createNotificationChannel(channel)
        return Notification.Builder(this, "tivnox")
            .setContentTitle(getString(R.string.notification))
            .setSmallIcon(R.drawable.banner)
            .build()
    }
}

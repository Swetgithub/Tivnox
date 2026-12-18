package com.tivnox.control.ui

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.tivnox.control.R
import com.tivnox.control.service.DisplayRuntime
import com.tivnox.control.service.DisplayService
import com.tivnox.control.setup.SetupCheck

class MainActivity : android.app.Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("tivnox", MODE_PRIVATE) }
    private val refresh = object : Runnable {
        override fun run() {
            if (!prefs.getBoolean("setup_done", false)) {
                renderSetup()
            } else {
                findViewById<TextView>(R.id.code)?.text = DisplayRuntime.code.orEmpty()
                val expiry = DisplayRuntime.expiresAt
                findViewById<TextView>(R.id.status)?.text = if (DisplayRuntime.code != null) {
                    getString(R.string.pair_instruction) + if (expiry.isNullOrBlank()) "" else "\n$expiry"
                } else {
                    DisplayRuntime.status
                }
            }
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startForegroundService(Intent(this, DisplayService::class.java))
        if (!prefs.getBoolean("setup_done", false)) {
            renderSetup()
        } else {
            setContentView(R.layout.activity_main)
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(refresh)
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        super.onPause()
    }

    private fun renderSetup() {
        val items = SetupCheck.run(this, DisplayRuntime.connection)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
            setBackgroundColor(0xFF000000.toInt())
        }
        column.addView(TextView(this).apply {
            text = getString(R.string.setup_title)
            textSize = 28f
            setTextColor(0xFFFFFFFF.toInt())
        })
        for (item in items) {
            column.addView(TextView(this).apply {
                val mark = if (item.ok) "✓" else "✗"
                text = "$mark  ${label(item.id)}"
                textSize = 20f
                setTextColor(if (item.ok) 0xFF8FBFA2.toInt() else 0xFFE09A94.toInt())
                setPadding(0, 16, 0, 0)
            })
            if (!item.ok) {
                column.addView(TextView(this).apply {
                    text = item.instruction + "\n" + item.adb
                    textSize = 16f
                    setTextColor(0xFFB7B1A6.toInt())
                })
            }
        }
        val allOk = items.all { it.ok }
        column.addView(TextView(this).apply {
            text = if (allOk) getString(R.string.setup_continue) else getString(R.string.setup_retry)
            textSize = 20f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 32, 0, 0)
            setOnClickListener {
                if (allOk) {
                    prefs.edit().putBoolean("setup_done", true).apply()
                    setContentView(R.layout.activity_main)
                } else {
                    renderSetup()
                }
            }
        })
        setContentView(ScrollView(this).apply { addView(column) })
    }

    private fun label(id: String): String = when (id) {
        "server" -> getString(R.string.setup_server)
        "paired" -> getString(R.string.setup_paired)
        "overlay" -> getString(R.string.setup_overlay)
        "boot_receiver" -> getString(R.string.setup_boot)
        "notifications" -> getString(R.string.setup_notifications)
        "battery" -> getString(R.string.setup_battery)
        else -> id
    }
}

package com.tivnox.control.ui

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.TextView
import com.tivnox.control.R
import com.tivnox.control.service.DisplayRuntime
import com.tivnox.control.service.DisplayService

class MainActivity : android.app.Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            findViewById<TextView>(R.id.code).text = DisplayRuntime.code.orEmpty()
            val expiry = DisplayRuntime.expiresAt
            findViewById<TextView>(R.id.status).text = if (DisplayRuntime.code != null) {
                getString(R.string.pair_instruction) + if (expiry.isNullOrBlank()) "" else "\n$expiry"
            } else {
                DisplayRuntime.status
            }
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        startForegroundService(Intent(this, DisplayService::class.java))
    }

    override fun onResume() {
        super.onResume()
        handler.post(refresh)
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        super.onPause()
    }
}

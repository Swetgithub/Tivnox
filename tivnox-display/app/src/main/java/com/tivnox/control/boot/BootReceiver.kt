package com.tivnox.control.boot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tivnox.control.service.DisplayService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) {
            return
        }
        context.startForegroundService(Intent(context, DisplayService::class.java))
    }
}

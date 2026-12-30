package com.tivnox.control.boot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.tivnox.control.diag.DisplayLog
import com.tivnox.control.service.DisplayRuntime
import com.tivnox.control.service.DisplayService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED
            && action != Intent.ACTION_LOCKED_BOOT_COMPLETED
            && action != Intent.ACTION_MY_PACKAGE_REPLACED
            && action != "android.intent.action.QUICKBOOT_POWERON"
            && action != "com.htc.intent.action.QUICKBOOT_POWERON"
        ) {
            return
        }
        val start = Intent(context, DisplayService::class.java)
        DisplayLog.i("boot receiver $action")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(start)
            } else {
                context.startService(start)
            }
        } catch (error: RuntimeException) {
            DisplayRuntime.lastError = "boot start failed: ${error.javaClass.simpleName}: ${error.message}"
            DisplayLog.e("boot start failed", error)
        }
    }
}

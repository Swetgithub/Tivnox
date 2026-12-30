package com.tivnox.control.setup

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.tivnox.control.boot.BootReceiver
import com.tivnox.control.net.DeviceConnection
import com.tivnox.control.security.KeystoreTokenStore

data class CheckItem(
    val id: String,
    val ok: Boolean,
    val instruction: String,
    val adb: String,
)

object SetupCheck {
    fun run(context: Context, connection: DeviceConnection?): List<CheckItem> {
        return run(context, connection?.serverReachable() == true)
    }

    fun run(context: Context, serverReachable: Boolean): List<CheckItem> {
        val paired = paired(context)
        val overlay = Settings.canDrawOverlays(context)
        val boot = bootEnabled(context)
        val notifications = notificationsOk(context)
        val battery = batteryOk(context)
        val server = serverReachable
        return listOf(
            CheckItem("server", server, "Connect the TV to the same network as the Tivnox server and wait.", "adb shell ping -c 1 <server-host>"),
            CheckItem("paired", paired, "Enter the 6-digit code on this screen in Tivnox Console.", "adb shell am start -n com.tivnox.control/.ui.MainActivity"),
            CheckItem("overlay", overlay, "Allow Display over other apps for Tivnox. On many TVs: Settings, Apps, Special app access, Display over other apps.", "adb shell appops set com.tivnox.control SYSTEM_ALERT_WINDOW allow"),
            CheckItem("boot_receiver", boot, "Open Tivnox once after install so Android will start it after a power cut.", "adb shell am start -n com.tivnox.control/.ui.MainActivity"),
            CheckItem("notifications", notifications, "Allow notifications for Tivnox so the station service can stay running.", "adb shell pm grant com.tivnox.control android.permission.POST_NOTIFICATIONS"),
            CheckItem("battery", battery, "Set Tivnox battery use to Unrestricted. If that screen is missing, use the adb command.", "adb shell dumpsys deviceidle whitelist +com.tivnox.control"),
        )
    }

    fun failedIds(items: List<CheckItem>): List<String> = items.filter { !it.ok }.map { it.id }

    fun eventPayload(items: List<CheckItem>): String {
        val failed = failedIds(items).joinToString(",") { "\"$it\"" }
        return """{"name":"setup_check","failed":[$failed]}"""
    }

    private fun paired(context: Context): Boolean {
        return try {
            !KeystoreTokenStore(context).read().isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    private fun bootEnabled(context: Context): Boolean {
        val component = ComponentName(context, BootReceiver::class.java)
        val state = context.packageManager.getComponentEnabledSetting(component)
        return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            || state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
    }

    private fun notificationsOk(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) {
            return true
        }
        val granted = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val manager = context.getSystemService(NotificationManager::class.java)
        return granted && manager.areNotificationsEnabled()
    }

    private fun batteryOk(context: Context): Boolean {
        val power = context.getSystemService(PowerManager::class.java)
        return power.isIgnoringBatteryOptimizations(context.packageName)
    }
}

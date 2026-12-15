package com.tivnox.control.kiosk

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.Context
import com.tivnox.control.overlay.KioskController

/** Device Owner and Lock Task. Not verified on a television. */
class DeviceOwnerKiosk(private val context: Context) : KioskController {
    override fun isDeviceOwner(): Boolean {
        val policy = context.getSystemService(DevicePolicyManager::class.java)
        return policy.isDeviceOwnerApp(context.packageName)
    }

    override fun enterLockTask(): Boolean {
        val activity = context as? Activity ?: return false
        if (!isDeviceOwner()) {
            return false
        }
        activity.startLockTask()
        return true
    }
}

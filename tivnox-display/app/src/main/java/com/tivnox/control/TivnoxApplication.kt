package com.tivnox.control

import android.app.Application
import com.tivnox.control.diag.CrashStore
import com.tivnox.control.diag.DisplayLog

class TivnoxApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashStore.install(this)
        DisplayLog.i("application start")
    }
}

package com.tivnox.control.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.tivnox.control.BuildConfig
import com.tivnox.control.R
import com.tivnox.control.diag.CrashStore
import com.tivnox.control.diag.DisplayLog
import com.tivnox.control.security.KeystoreTokenStore
import com.tivnox.control.service.DisplayRuntime
import com.tivnox.control.service.DisplayService
import com.tivnox.control.protocol.DeviceState
import com.tivnox.control.session.OverlayDecision
import com.tivnox.control.setup.SetupCheck
import kotlin.concurrent.thread

class MainActivity : android.app.Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("tivnox", MODE_PRIVATE) }
    @Volatile private var serverOk: Boolean? = null
    private var checkingServer = false
    private var setupSignature = ""

    private val refresh = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        applyInsets()
        DisplayLog.i("activity create")
        showIdentity()
        showCrash()
        requestNotifications()
        startStationService()
        render()
    }

    override fun onResume() {
        super.onResume()
        handler.post(refresh)
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        super.onPause()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val granted = grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        DisplayLog.i("notification permission result granted=$granted")
        render()
    }

    private fun applyInsets() {
        val root = findViewById<View>(R.id.root)
        root.setOnApplyWindowInsetsListener { view, insets ->
            val left: Int
            val top: Int
            val right: Int
            val bottom: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                left = bars.left
                top = bars.top
                right = bars.right
                bottom = bars.bottom
            } else {
                @Suppress("DEPRECATION")
                left = insets.systemWindowInsetLeft
                @Suppress("DEPRECATION")
                top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                right = insets.systemWindowInsetRight
                @Suppress("DEPRECATION")
                bottom = insets.systemWindowInsetBottom
            }
            view.setPadding(left, top, right, bottom)
            insets
        }
        root.requestApplyInsets()
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT < 33) {
            return
        }
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            return
        }
        DisplayLog.i("requesting notification permission")
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 33)
    }

    private fun startStationService() {
        try {
            val intent = Intent(this, DisplayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            DisplayLog.i("service start requested")
        } catch (error: Exception) {
            val text = getString(R.string.service_failed) + " " + error.javaClass.simpleName + ": " + error.message
            DisplayRuntime.lastError = text
            DisplayLog.e("service start failed", error)
            showError(text)
        }
    }

    private fun render() {
        showIdentity()
        showError(DisplayRuntime.lastError)
        val paired = isPaired()
        val setupDone = prefs.getBoolean("setup_done", false)
        val setup = findViewById<LinearLayout>(R.id.setup)
        val code = findViewById<TextView>(R.id.code)
        val status = findViewById<TextView>(R.id.status)
        val pairingCode = DisplayRuntime.code
        when {
            !setupDone -> {
                setup.visibility = View.VISIBLE
                renderSetup(setup)
                if (!paired && !pairingCode.isNullOrBlank()) {
                    code.visibility = View.VISIBLE
                    code.text = pairingCode
                    val expiry = DisplayRuntime.expiresAt
                    status.text = if (expiry.isNullOrBlank()) getString(R.string.pair_instruction) else getString(R.string.pair_instruction_expiry, expiry)
                } else {
                    code.visibility = View.GONE
                    status.text = OverlayDecision.visibleState(paired, engineState())
                }
            }
            !paired && pairingCode.isNullOrBlank() -> {
                setup.visibility = View.GONE
                setup.removeAllViews()
                code.visibility = View.GONE
                status.text = getString(R.string.unpaired_waiting)
            }
            !paired -> {
                setup.visibility = View.GONE
                setup.removeAllViews()
                code.visibility = View.VISIBLE
                code.text = pairingCode
                val expiry = DisplayRuntime.expiresAt
                status.text = if (expiry.isNullOrBlank()) getString(R.string.pair_instruction) else getString(R.string.pair_instruction_expiry, expiry)
            }
            else -> {
                setup.visibility = View.GONE
                setup.removeAllViews()
                code.visibility = View.GONE
                status.text = DisplayRuntime.status
            }
        }
        findViewById<TextView>(R.id.diagnostics).text = diagnostics(paired)
        maybeCheckServer()
    }

    private fun renderSetup(column: LinearLayout) {
        val items = SetupCheck.run(this, serverOk == true)
        val signature = items.joinToString { "${it.id}:${it.ok}" } + ":$serverOk"
        if (signature == setupSignature && column.childCount > 0) {
            return
        }
        setupSignature = signature
        column.removeAllViews()
        column.addView(TextView(this).apply {
            text = getString(R.string.setup_title)
            textSize = 22f
            setTextColor(0xFFF4F0E6.toInt())
        })
        for (item in items) {
            column.addView(TextView(this).apply {
                val mark = if (item.ok) "✓" else "✗"
                text = "$mark  ${label(item.id)}"
                textSize = 18f
                setTextColor(if (item.ok) 0xFF8FBFA2.toInt() else 0xFFE09A94.toInt())
                setPadding(0, dp(12), 0, 0)
            })
            if (!item.ok) {
                column.addView(TextView(this).apply {
                    text = item.instruction + "\n" + item.adb
                    textSize = 16f
                    setTextColor(0xFFD5CBBA.toInt())
                })
            }
        }
        val allOk = items.all { it.ok }
        column.addView(Button(this).apply {
            text = if (allOk) getString(R.string.setup_continue) else getString(R.string.setup_retry)
            textSize = 18f
            isFocusable = true
            isFocusableInTouchMode = true
            minHeight = dp(48)
            minimumHeight = dp(48)
            setOnClickListener {
                if (allOk) {
                    prefs.edit().putBoolean("setup_done", true).apply()
                    DisplayLog.i("setup continue")
                } else {
                    DisplayLog.i("setup check again")
                    serverOk = null
                }
                render()
            }
        })
    }

    private fun diagnostics(paired: Boolean): String {
        val visible = OverlayDecision.visibleState(paired, engineState())
        val notifications = if (Build.VERSION.SDK_INT < 33) {
            "not required"
        } else if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            "granted"
        } else {
            "denied"
        }
        val overlay = if (android.provider.Settings.canDrawOverlays(this)) "granted" else "denied"
        val logs = DisplayLog.snapshot().joinToString("\n")
        return listOf(
            "Diagnostics",
            "model ${Build.MODEL}",
            "Android ${Build.VERSION.RELEASE} API ${Build.VERSION.SDK_INT}",
            "flavor ${BuildConfig.FLAVOR} ${BuildConfig.VERSION_NAME}",
            "server ${BuildConfig.SERVER_URL}",
            "notifications $notifications",
            "overlay $overlay",
            "service ${DisplayRuntime.serviceState}",
            "state $visible",
            "last error ${DisplayRuntime.lastError ?: "none"}",
            "log",
            logs.ifBlank { "(empty)" },
        ).joinToString("\n")
    }

    private fun showIdentity() {
        val paired = isPaired()
        val state = OverlayDecision.visibleState(paired, engineState())
        findViewById<TextView>(R.id.identity).text = listOf(
            "version ${BuildConfig.VERSION_NAME}",
            "flavor ${BuildConfig.FLAVOR}",
            "server ${BuildConfig.SERVER_URL}",
            "state $state",
        ).joinToString("\n")
    }

    private fun showCrash() {
        val crash = CrashStore.read(this) ?: return
        findViewById<TextView>(R.id.crash).apply {
            visibility = View.VISIBLE
            text = getString(R.string.last_crash) + "\n" + crash
        }
    }

    private fun showError(text: String?) {
        val view = findViewById<TextView>(R.id.error)
        if (text.isNullOrBlank()) {
            view.visibility = View.GONE
            view.text = ""
        } else {
            view.visibility = View.VISIBLE
            view.text = text
        }
    }

    private fun maybeCheckServer() {
        if (checkingServer) {
            return
        }
        checkingServer = true
        thread(name = "tivnox-setup-server") {
            val ok = DisplayRuntime.connection?.serverReachable() == true
            handler.post {
                serverOk = ok
                checkingServer = false
            }
        }
    }

    private fun engineState(): DeviceState {
        return runCatching { DeviceState.valueOf(DisplayRuntime.status) }.getOrDefault(DeviceState.LOCKED)
    }

    private fun isPaired(): Boolean {
        return try {
            !KeystoreTokenStore(this).read().isNullOrBlank()
        } catch (error: Exception) {
            DisplayLog.e("token read failed", error)
            false
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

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

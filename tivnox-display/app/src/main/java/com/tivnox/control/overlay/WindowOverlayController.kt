package com.tivnox.control.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView

class WindowOverlayController(private val context: Context) : OverlayController {
    private val window = context.getSystemService(WindowManager::class.java)
    private var root: FrameLayout? = null
    private var backHandler: (() -> Unit)? = null
    private var lockKeys = false

    override fun canDraw(): Boolean = Settings.canDrawOverlays(context)

    override fun setBackHandler(handler: (() -> Unit)?) {
        backHandler = handler
    }

    override fun show(text: String, dimFooter: Boolean) {
        if (!canDraw()) {
            return
        }
        lockKeys = dimFooter
        val view = root ?: FrameLayout(context).also { created ->
            created.setBackgroundColor(Color.BLACK)
            created.isFocusable = true
            created.isFocusableInTouchMode = true
            created.addView(TextView(context).apply {
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                textSize = 42f
            })
            created.setOnKeyListener { _, keyCode, event ->
                if (lockKeys && event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_BACK) {
                    backHandler?.invoke()
                    true
                } else {
                    lockKeys
                }
            }
            window.addView(created, overlayParams(lockKeys))
            root = created
        }
        window.updateViewLayout(view, overlayParams(lockKeys))
        if (lockKeys) {
            view.requestFocus()
        }
        val label = view.getChildAt(0) as TextView
        label.text = text
        label.setTextColor(if (dimFooter) Color.argb(40, 255, 255, 255) else Color.WHITE)
    }

    override fun hide() {
        root?.let { window.removeView(it) }
        root = null
        lockKeys = false
    }

    private fun overlayParams(receiveKeys: Boolean): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (!receiveKeys) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            flags,
            PixelFormat.OPAQUE,
        )
    }
}

package com.tivnox.control.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView

class WindowOverlayController(private val context: Context) : OverlayController {
    private val window = context.getSystemService(WindowManager::class.java)
    private var root: FrameLayout? = null

    override fun canDraw(): Boolean = Settings.canDrawOverlays(context)

    override fun show(text: String, dimFooter: Boolean) {
        if (!canDraw()) {
            return
        }
        val view = root ?: FrameLayout(context).also { created ->
            created.setBackgroundColor(Color.BLACK)
            created.addView(TextView(context).apply {
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                textSize = 42f
            })
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.OPAQUE,
            )
            window.addView(created, params)
            root = created
        }
        val label = view.getChildAt(0) as TextView
        label.text = text
        label.setTextColor(if (dimFooter) Color.argb(40, 255, 255, 255) else Color.WHITE)
    }

    override fun hide() {
        root?.let { window.removeView(it) }
        root = null
    }
}

package com.example.touchblock

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

class BlockService : AccessibilityService() {

    companion object {
        const val PREFS = "touchblock_prefs"
        const val KEY_CODE = "toggle_key"
        const val DOUBLE_PRESS_MS = 500L
        var instance: BlockService? = null
    }

    private var overlay: View? = null
    private var lastPress = 0L

    val isBlocked: Boolean get() = overlay != null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        setBlocked(false)
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        setBlocked(false)
        instance = null
        super.onDestroy()
    }

    override fun onInterrupt() {}

    // גיבוי: אם חלון ההתראות נפתח בזמן חסימה, סוגרים אותו מיד (אנדרואיד 12 ומעלה)
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !isBlocked) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.packageName?.toString() == "com.android.systemui" &&
            Build.VERSION.SDK_INT >= 31
        ) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        }
    }

    // שתי לחיצות מהירות על המקש שנבחר מפעילות או מכבות את החסימה
    override fun onKeyEvent(event: KeyEvent): Boolean {
        val target = getSharedPreferences(PREFS, MODE_PRIVATE)
            .getInt(KEY_CODE, KeyEvent.KEYCODE_VOLUME_DOWN)
        if (event.keyCode != target) return false

        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val now = SystemClock.uptimeMillis()
            if (lastPress != 0L && now - lastPress <= DOUBLE_PRESS_MS) {
                lastPress = 0L
                setBlocked(!isBlocked)
            } else {
                lastPress = now
            }
        }
        return true
    }

    fun setBlocked(block: Boolean) {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        if (block && overlay == null) {
            val view = View(this).apply {
                setOnTouchListener { _, _ -> true }
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                if (Build.VERSION.SDK_INT >= 30) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else if (Build.VERSION.SDK_INT >= 28) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            try {
                wm.addView(view, params)
                overlay = view
            } catch (_: Exception) {
            }
        } else if (!block && overlay != null) {
            try {
                wm.removeView(overlay)
            } catch (_: Exception) {
            }
            overlay = null
        }
    }
}

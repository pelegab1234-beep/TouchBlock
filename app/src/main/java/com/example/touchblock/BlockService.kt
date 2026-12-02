package com.example.touchblock

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

class BlockService : AccessibilityService() {

    companion object {
        const val PREFS = "touchblock_prefs"
        const val KEY_CODE = "toggle_key"
        const val DOUBLE_PRESS_MS = 500L
        const val LEARN_TIMEOUT_MS = 10000L
        var instance: BlockService? = null

        // מקשים שאסור להגדיר, כדי לא לשבור את הניווט בטלפון
        private val FORBIDDEN = setOf(
            KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_APP_SWITCH,
            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_POWER
        )
    }

    private var overlay: View? = null
    private var lastPress = 0L
    private val handler = Handler(Looper.getMainLooper())

    var learning = false
        private set
    var onChanged: (() -> Unit)? = null

    private val stopLearning = Runnable {
        learning = false
        onChanged?.invoke()
    }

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

    // מצב לימוד: המקש הבא שיילחץ יהפוך למקש ההפעלה/כיבוי
    fun startLearning() {
        learning = true
        handler.removeCallbacks(stopLearning)
        handler.postDelayed(stopLearning, LEARN_TIMEOUT_MS)
        onChanged?.invoke()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)

        if (learning) {
            if (event.keyCode in FORBIDDEN) return false
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                prefs.edit().putInt(KEY_CODE, event.keyCode).apply()
                learning = false
                lastPress = 0L
                handler.removeCallbacks(stopLearning)
                Toast.makeText(
                    this,
                    "המקש נשמר: " + KeyEvent.keyCodeToString(event.keyCode).removePrefix("KEYCODE_"),
                    Toast.LENGTH_SHORT
                ).show()
                onChanged?.invoke()
            }
            return true
        }

        val target = prefs.getInt(KEY_CODE, KeyEvent.KEYCODE_VOLUME_DOWN)
        if (event.keyCode != target) return false

        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val now = SystemClock.uptimeMillis()
            if (lastPress != 0L && now - lastPress <= DOUBLE_PRESS_MS) {
                lastPress = 0L
                setBlocked(!isBlocked)
                onChanged?.invoke()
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

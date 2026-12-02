package com.example.touchblock

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.os.SystemClock
import android.provider.Settings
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
        const val KEY_BLOCKED = "blocked"
        const val KEY_BOOT = "boot_count"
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

    private fun bootCount(): Int =
        Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1)

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        // אם המערכת הפעילה מחדש את השירות (באותה הפעלה של הטלפון), מחזירים את החסימה.
        // אחרי הפעלה מחדש של הטלפון החסימה תמיד כבויה.
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val boot = bootCount()
        if (boot != -1 &&
            prefs.getBoolean(KEY_BLOCKED, false) &&
            prefs.getInt(KEY_BOOT, -2) == boot
        ) {
            addOverlay()
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        removeOverlay()
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        removeOverlay()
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
        val changed = block != isBlocked
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean(KEY_BLOCKED, block)
            .putInt(KEY_BOOT, bootCount())
            .apply()
        if (block) addOverlay() else removeOverlay()
        if (changed) vibrate(block)
    }

    // הפעלה: רטט ארוך אחד. כיבוי: שני רטטים קצרים.
    @Suppress("DEPRECATION")
    private fun vibrate(on: Boolean) {
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
                (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                getSystemService(VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = if (on) longArrayOf(0, 300) else longArrayOf(0, 100, 120, 100)
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } catch (_: Exception) {
        }
    }

    private fun addOverlay() {
        if (overlay != null) return
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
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
    }

    private fun removeOverlay() {
        val v = overlay ?: return
        try {
            (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(v)
        } catch (_: Exception) {
        }
        overlay = null
    }
}

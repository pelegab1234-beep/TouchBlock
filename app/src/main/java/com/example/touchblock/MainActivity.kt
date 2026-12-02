package com.example.touchblock

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var keyText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }

        title = "נעילת מגע"
        status = TextView(this).apply { textSize = 18f }
        val enableService = Button(this).apply { text = "1. הפעל שירות נגישות (פעם אחת)" }

        keyText = TextView(this).apply {
            textSize = 16f
            setPadding(0, 48, 0, 0)
        }
        val setKey = Button(this).apply { text = "2. הגדר מקש (ואז לחץ עליו)" }

        val on = Button(this).apply { text = "הפעל חסימת מגע" }
        val off = Button(this).apply { text = "כבה חסימת מגע" }

        listOf(status, enableService, keyText, setKey, on, off).forEach { layout.addView(it) }
        setContentView(layout)

        enableService.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        setKey.setOnClickListener {
            val service = BlockService.instance
            if (service == null) {
                Toast.makeText(this, "שירות הנגישות עדיין לא פעיל", Toast.LENGTH_LONG).show()
            } else {
                service.startLearning()
            }
        }
        on.setOnClickListener { setBlocked(true) }
        off.setOnClickListener { setBlocked(false) }
    }

    private fun setBlocked(block: Boolean) {
        val service = BlockService.instance
        if (service == null) {
            Toast.makeText(this, "שירות הנגישות עדיין לא פעיל", Toast.LENGTH_LONG).show()
        } else {
            service.setBlocked(block)
        }
        refresh()
    }

    private fun refresh() {
        val service = BlockService.instance
        status.text = when {
            service == null -> "שירות נגישות: לא פעיל"
            service.isBlocked -> "שירות פעיל. המגע חסום"
            else -> "שירות פעיל. המגע פועל"
        }
        val code = getSharedPreferences(BlockService.PREFS, MODE_PRIVATE)
            .getInt(BlockService.KEY_CODE, KeyEvent.KEYCODE_VOLUME_DOWN)
        keyText.text = if (service != null && service.learning) {
            "לחץ עכשיו על המקש הרצוי (10 שניות)..."
        } else {
            "מקש נוכחי (שתי לחיצות מהירות): " +
                KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_")
        }
    }

    override fun onResume() {
        super.onResume()
        BlockService.instance?.onChanged = { refresh() }
        refresh()
    }

    override fun onPause() {
        BlockService.instance?.onChanged = null
        super.onPause()
    }
}

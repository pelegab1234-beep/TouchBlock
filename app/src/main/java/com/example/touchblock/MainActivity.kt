package com.example.touchblock

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }

        status = TextView(this).apply { textSize = 18f }

        val enableService = Button(this).apply { text = "1. הפעל שירות נגישות (פעם אחת)" }

        val keyLabel = TextView(this).apply {
            text = "2. מקש להפעלה וכיבוי בשתי לחיצות מהירות:"
            setPadding(0, 48, 0, 0)
        }
        val group = RadioGroup(this)
        val rDown = RadioButton(this).apply {
            text = "הנמכת עוצמה (Volume Down)"
            id = View.generateViewId()
        }
        val rUp = RadioButton(this).apply {
            text = "הגברת עוצמה (Volume Up)"
            id = View.generateViewId()
        }
        group.addView(rDown)
        group.addView(rUp)

        val prefs = getSharedPreferences(BlockService.PREFS, MODE_PRIVATE)
        val saved = prefs.getInt(BlockService.KEY_CODE, KeyEvent.KEYCODE_VOLUME_DOWN)
        group.check(if (saved == KeyEvent.KEYCODE_VOLUME_UP) rUp.id else rDown.id)
        group.setOnCheckedChangeListener { _, id ->
            val code = if (id == rUp.id) KeyEvent.KEYCODE_VOLUME_UP else KeyEvent.KEYCODE_VOLUME_DOWN
            prefs.edit().putInt(BlockService.KEY_CODE, code).apply()
        }

        val on = Button(this).apply { text = "הפעל חסימת מגע" }
        val off = Button(this).apply { text = "כבה חסימת מגע" }

        listOf(status, enableService, keyLabel, group, on, off).forEach { layout.addView(it) }
        setContentView(layout)

        enableService.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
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
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }
}

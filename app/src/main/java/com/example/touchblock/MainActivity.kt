package com.example.touchblock

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }
        val on = Button(this).apply { text = "הפעל חסימת מגע" }
        val off = Button(this).apply { text = "כבה חסימת מגע" }
        layout.addView(on)
        layout.addView(off)
        setContentView(layout)

        on.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            } else {
                startForegroundService(Intent(this, BlockService::class.java))
            }
        }
        off.setOnClickListener {
            stopService(Intent(this, BlockService::class.java))
        }
    }
}

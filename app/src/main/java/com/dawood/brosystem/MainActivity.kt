package com.dawood.brosystem

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val requiredPermissions = arrayOf(
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.CALL_PHONE,
        Manifest.permission.SEND_SMS,
        Manifest.permission.CAMERA
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0A0F1D"))
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 64)
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val title = TextView(this).apply {
            text = "BRO SYSTEM v2.0"
            textSize = 26f
            setTextColor(Color.parseColor("#00E5FF"))
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "Advanced Urdu AI OS Assistant\nWake Word: \"Hi Bro\" / \"Haan Bro\""
            textSize = 14f
            setTextColor(Color.parseColor("#B0BEC5"))
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 48)
        }

        layout.addView(title)
        layout.addView(subtitle)

        layout.addView(createActionButton("1. Grant Core Permissions (Mic, Contacts, Calls)") {
            requestCorePermissions()
        })

        layout.addView(createActionButton("2. Allow Display Over Other Apps (Blue Glow)") {
            if (!Settings.canDrawOverlays(this)) {
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                startActivity(intent)
            } else {
                Toast.makeText(this, "Overlay permission pehle se ON hai!", Toast.LENGTH_SHORT).show()
            }
        })

        layout.addView(createActionButton("3. Enable Bro Accessibility Service (Screen & WhatsApp)") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        layout.addView(createActionButton("4. Set Bro as Default Digital Assistant") {
            try {
                startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        })

        layout.addView(createActionButton("5. Start Bro Background Service Now") {
            startBroService()
        })

        layout.addView(createActionButton("6. Test Blue Glow & Voice Now") {
            val intent = Intent(this, BroOverlayService::class.java).apply {
                action = BroOverlayService.ACTION_TRIGGER_NOW
            }
            startService(intent)
        })

        scroll.addView(layout)
        setContentView(scroll)

        requestCorePermissions()
        if (Settings.canDrawOverlays(this)) {
            startBroService()
        }
    }

    private fun createActionButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#132238"))
            textSize = 14f
            isAllCaps = false
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, 28)
            }
            layoutParams = params
            setPadding(32, 36, 32, 36)
            setOnClickListener { onClick() }
        }
    }

    private fun requestCorePermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val missing = requiredPermissions.filter {
                checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
            }
            if (missing.isNotEmpty()) {
                requestPermissions(missing.toTypedArray(), 101)
            } else {
                Toast.makeText(this, "Saari core permissions granted hain!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun startBroService() {
        val intent = Intent(this, BroOverlayService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        Toast.makeText(this, "Bro Active hai! 'Hi Bro' bolein.", Toast.LENGTH_SHORT).show()
    }
}

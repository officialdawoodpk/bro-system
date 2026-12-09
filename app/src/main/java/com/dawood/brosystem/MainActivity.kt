package com.dawood.brosystem

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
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
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

class MainActivity : AppCompatActivity() {

    private val requiredPermissions = arrayOf(
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.CAMERA,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.CALL_PHONE,
        Manifest.permission.SEND_SMS
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (intent?.action == Intent.ACTION_ASSIST) {
            triggerOverlayAndFinish()
            return
        }

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#070B14"))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 72, 48, 72)
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val title = TextView(this).apply {
            text = "BRO SYSTEM v2.0"
            textSize = 26f
            setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "Urdu Voice • Hi Bro Wake Word • Transparent Blue Glow • Full OS Control"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 40)
        }

        root.addView(title)
        root.addView(subtitle)

        root.addView(createActionButton("1. Grant All Permissions (Mic, Contacts, Torch)") {
            ActivityCompat.requestPermissions(this, requiredPermissions, 101)
        })

        root.addView(createActionButton("2. Allow Display Over Other Apps (Blue Glow)") {
            if (!Settings.canDrawOverlays(this)) {
                val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                startActivity(i)
            } else {
                Toast.makeText(this, "Overlay permission already ON hai!", Toast.LENGTH_SHORT).show()
            }
        })

        root.addView(createActionButton("3. Enable Accessibility (WhatsApp & Screen Control)") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        root.addView(createActionButton("4. Start 'Hi Bro' Hands-Free Listening") {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Pehle Step 2 (Overlay) ON karo!", Toast.LENGTH_LONG).show()
                return@createActionButton
            }
            val serviceIntent = Intent(this, BroOverlayService::class.java).apply {
                action = BroOverlayService.ACTION_START_WAKE_WORD
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            Toast.makeText(this, "Bro Active! Ab 'Hi Bro' bolo", Toast.LENGTH_LONG).show()
        })

        root.addView(createActionButton("⚡ Test Transparent Blue Glow Now") {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Pehle Step 2 (Overlay) ON karo!", Toast.LENGTH_LONG).show()
                return@createActionButton
            }
            val serviceIntent = Intent(this, BroOverlayService::class.java).apply {
                action = BroOverlayService.ACTION_ACTIVATE_NOW
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
        })

        scroll.addView(root)
        setContentView(scroll)
    }

    private fun triggerOverlayAndFinish() {
        val serviceIntent = Intent(this, BroOverlayService::class.java).apply {
            action = BroOverlayService.ACTION_ACTIVATE_NOW
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
        finish()
    }

    private fun createActionButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 14f
            isAllCaps = false
            setPadding(32, 32, 32, 32)
            background = GradientDrawable().apply {
                cornerRadius = 28f
                setColor(Color.parseColor("#0F172A"))
                setStroke(3, Color.parseColor("#0EA5E9"))
            }
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, 24)
            }
            layoutParams = params
            setOnClickListener { onClick() }
        }
    }
}

package com.dawood.brosystem

import android.app.Activity
import android.content.Intent
import android.os.Bundle

class AssistantTriggerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val serviceIntent = Intent(this, BroOverlayService::class.java).apply {
            action = BroOverlayService.ACTION_TRIGGER_NOW
        }
        startService(serviceIntent)
        finish()
    }
}


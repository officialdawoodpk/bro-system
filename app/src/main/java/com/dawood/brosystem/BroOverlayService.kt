package com.dawood.brosystem

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class BroOverlayService : Service(), TextToSpeech.OnInitListener {

    companion object {
        const val ACTION_START_WAKE_WORD = "START_WAKE_WORD"
        const val ACTION_ACTIVATE_NOW = "ACTIVATE_NOW"
        private const val BRAIN_URL = "https://bro-controller.vercel.app/api"
    }

    private lateinit var windowManager: WindowManager
    private var overlayRoot: FrameLayout? = null
    private var statusText: TextView? = null
    private var userText: TextView? = null
    private var replyText: TextView? = null
    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private var isWakeWordMode = true
    private var isOverlayVisible = false
    private val history = JSONArray()

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        tts = TextToSpeech(this, this)
        startForegroundNotification()
        initSpeechRecognizer()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ACTIVATE_NOW -> activateAssistantOverlay()
            ACTION_START_WAKE_WORD -> startWakeWordListening()
        }
        return START_STICKY
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val urLocale = Locale("ur", "PK")
            val res = tts?.setLanguage(urLocale)
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.language = Locale("hi", "IN")
            }
            tts?.setSpeechRate(1.02f)
        }
    }

    private fun startForegroundNotification() {
        val channelId = "bro_system_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Bro System Active", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification = Notification.Builder(this, channelId)
            .setContentTitle("Bro System Active")
            .setContentText("'Hi Bro' bolo ya Power button dabao")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()
        startForeground(1, notification)
    }

    private fun initSpeechRecognizer() {
        mainHandler.post {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (isOverlayVisible) statusText?.text = "● Bro sun raha hai..."
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    if (isOverlayVisible) statusText?.text = "● Soch raha hoon..."
                }
                override fun onError(error: Int) {
                    if (isWakeWordMode && !isOverlayVisible) {
                        mainHandler.postDelayed({ startListeningCycle() }, 600)
                    } else if (isOverlayVisible) {
                        statusText?.text = "● Dobara bolne ke liye 🎤 dabao"
                    }
                }
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spoken = matches?.firstOrNull()?.trim() ?: ""
                    if (spoken.isEmpty()) {
                        if (isWakeWordMode && !isOverlayVisible) startListeningCycle()
                        return
                    }

                    if (!isOverlayVisible && isWakeWordMode) {
                        val lower = spoken.lowercase()
                        if (lower.contains("hi bro") || lower.contains("hey bro") ||
                            lower.contains("haan bro") || lower.contains("bhai") ||
                            lower.contains("ہائے برو") || lower.contains("برو")
                        ) {
                            val cleanCmd = spoken.replace(Regex("(?i)(hi bro|hey bro|haan bro|ہائے برو)"), "").trim()
                            activateAssistantOverlay()
                            if (cleanCmd.length > 2) {
                                processCommand(cleanCmd)
                            }
                        } else {
                            startListeningCycle()
                        }
                    } else {
                        processCommand(spoken)
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (isOverlayVisible && !partial.isNullOrEmpty()) {
                        userText?.text = partial
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    private fun startWakeWordListening() {
        isWakeWordMode = true
        hideOverlay()
        startListeningCycle()
    }

    private fun startListeningCycle() {
        mainHandler.post {
            try {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                }
                speechRecognizer?.startListening(intent)
            } catch (_: Exception) {
                mainHandler.postDelayed({ startListeningCycle() }, 1000)
            }
        }
    }

    private fun activate
  

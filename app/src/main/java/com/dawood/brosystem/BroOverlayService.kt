package com.dawood.brosystem

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class BroOverlayService : Service(), TextToSpeech.OnInitListener {

    companion object {
        const val ACTION_TRIGGER_NOW = "com.dawood.brosystem.TRIGGER_NOW"
        private const val VERCEL_URL = "https://bro-controller.vercel.app/api"
        private const val BRO_TOKEN = "YOUR_BRO_TOKEN_HERE"
    }

    private lateinit var windowManager: WindowManager
    private var overlayContainer: FrameLayout? = null
    private var glowView: BlueEdgeGlowView? = null
    private var statusText: TextView? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var isAwakeMode = false
    private var isSpeaking = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val conversationHistory = JSONArray()

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startForegroundNotification()
        tts = TextToSpeech(this, this)
        initSpeechRecognizer()
        startListeningLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TRIGGER_NOW) {
            activateAssistantOverlay("Ji Dawood, hukam karein...")
        }
        return START_STICKY
    }

    private fun startForegroundNotification() {
        val channelId = "bro_system_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Bro Assistant", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val notification = builder
            .setContentTitle("Bro Assistant Active")
            .setContentText("Say 'Hi Bro' anytime")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1001, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(1001, notification)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts?.setLanguage(Locale("ur", "PK"))
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale("hi", "IN"))
            }
            tts?.setSpeechRate(1.05f)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    isSpeaking = true
                }
                override fun onDone(utteranceId: String?) {
                    isSpeaking = false
                    mainHandler.post {
                        if (isAwakeMode) {
                            updateOverlayStatus("Sun raha hoon...")
                            startListeningLoop()
                        }
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    isSpeaking = false
                }
            })
        }
    }

    private fun initSpeechRecognizer() {
        mainHandler.post {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {
                    glowView?.setAudioLevel(rmsdB)
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    if (!isSpeaking) {
                        mainHandler.postDelayed({ startListeningLoop() }, 400)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull()?.trim() ?: ""
                    if (text.isNotEmpty()) {
                        handleSpokenText(text)
                    } else {
                        startListeningLoop()
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                    if (isAwakeMode && partial.isNotEmpty()) {
                        updateOverlayStatus(partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    private fun startListeningLoop() {
        if (isSpeaking) return
        mainHandler.post {
            try {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                }
                speechRecognizer?.startListening(intent)
            } catch (_: Exception) {
                mainHandler.postDelayed({ startListeningLoop() }, 1000)
            }
        }
    }

    private fun handleSpokenText(rawText: String) {
        val lower = rawText.lowercase()
        val wakeTriggers = listOf("hi bro", "hey bro", "haan bro", "sun bro", "hello bro", "برو", "ہائے برو", "سنو برو")

        if (!isAwakeMode) {
            val triggered = wakeTriggers.any { lower.contains(it) }
            if (triggered) {
                var commandAfterWake = rawText
                for (w in wakeTriggers) {
                    commandAfterWake = commandAfterWake.replace(w, "", ignoreCase = true).trim()
                }
                if (commandAfterWake.length > 2) {
                    activateAssistantOverlay(commandAfterWake)
                    processCommand(commandAfterWake)
                } else {
                    activateAssistantOverlay("Ji Dawood, bolein...")
                    speakUrdu("Ji Dawood, bolein?")
                }
            } else {
                startListeningLoop()
            }
        } else {
            if (lower.contains("band karo") || lower.contains("bye bro") || lower.contains("ruko") || lower == "stop") {
                hideOverlay()
                startListeningLoop()
                return
            }
            updateOverlayStatus(rawText)
            processCommand(rawText)
        }
    }

    private fun activateAssistantOverlay(initialText: String) {
        isAwakeMode = true
        mainHandler.post {
            if (overlayContainer == null) {
                val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                )

                overlayContainer = FrameLayout(this)
                glowView = BlueEdgeGlowView(this)
                overlayContainer?.addView(glowView)

                statusText = TextView(this).apply {
                    text = initialText
                    setTextColor(Color.WHITE)
                    textSize = 16f
                    setPadding(40, 24, 40, 24)
                    setBackgroundColor(Color.parseColor("#B30A192F"))
                    gravity = Gravity.CENTER
                }
                val textParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                    bottomMargin = 140
                }
                overlayContainer?.addView(statusText, textParams)
                windowManager.addView(overlayContainer, params)
            } else {
                statusText?.text = initialText
            }
        }
    }

    private fun updateOverlayStatus(text: String) {
        mainHandler.post { statusText?.text = text }
    }

    private fun hideOverlay() {
        isAwakeMode = false
        mainHandler.post {
            overlayContainer?.let {
                try { windowManager.removeView(it) } catch (_: Exception) {}
            }
            overlayContainer = null
            glowView = null
            statusText = null
        }
    }

    private fun processCommand(userCommand: String) {
        executor.execute {
            try {
                val screenContext = BroAccessibilityService.instance?.getScreenText() ?: ""
                val payload = JSONObject().apply {
                    put("message", userCommand)
                    put("screen_context", screenContext.take(2500))
                    put("history", conversationHistory)
                }

                val conn = (URL(VERCEL_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("x-bro-token", BRO_TOKEN)
                    doOutput = true
                    connectTimeout = 15000
                    readTimeout = 20000
                }

                OutputStreamWriter(conn.outputStream).use { it.write(payload.toString()) }
                val responseStr = conn.inputStream.bufferedReader().use { it.readText() }
                val resJson = JSONObject(responseStr)

                val replyText = resJson.optString("reply", "Ji Dawood, kar diya.")
                val keepListening = resJson.optBoolean("keep_listening", false)
                val actions = resJson.optJSONArray("actions") ?: JSONArray()

                conversationHistory.put(JSONObject().put("role", "user").put("content", userCommand))
                conversationHistory.put(JSONObject().put("role", "assistant").put("content", replyText))
                while (conversationHistory.length() > 8) {
                    conversationHistory.remove(0)
                }

                mainHandler.post {
                    updateOverlayStatus(replyText)
                    for (i in 0 until actions.length()) {
                        val act = actions.getJSONObject(i)
                        val type = act.optString("type")
                        val target = act.optString("target")
                        val query = act.optString("query")
                        val delay = i * 900L
                        mainHandler.postDelayed({
                            BroActionEngine.execute(this@BroOverlayService, type, target, query)
                        }, delay)
                    }
                    speakUrdu(replyText)
                    if (!keepListening) {
                        mainHandler.postDelayed({
                            if (!isSpeaking) hideOverlay()
                        }, 5500)
                    }
                }
            } catch (_: Exception) {
                mainHandler.post {
                    updateOverlayStatus("Network error, dubara koshish karein.")
                    speakUrdu("Maaf kijiye Dawood, internet connection check karein.")
                    mainHandler.postDelayed({ hideOverlay() }, 3500)
                }
            }
        }
    }

    private fun speakUrdu(text: String) {
        val params = Bundle()
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, "BRO_UTTERANCE")
    }

    override fun onDestroy() {
        hideOverlay()
        speechRecognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    inner class BlueEdgeGlowView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var phase = 0f
        private var audioBoost = 0f

        init {
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 2200
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    phase = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun setAudioLevel(rms: Float) {
            audioBoost = (rms.coerceIn(0f, 12f)) * 2.5f
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val thickness = 38f + audioBoost

            val colors = intArrayOf(
                Color.parseColor("#FF00E5FF"),
                Color.parseColor("#AA0077FF"),
                Color.TRANSPARENT
            )

            paint.shader = LinearGradient(0f, 0f, 0f, thickness, colors, null, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, thickness, paint)

            paint.shader = LinearGradient(0f, h, 0f, h - thickness, colors, null, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, h - thickness, w, h, paint)

            paint.shader = LinearGradient(0f, 0f, thickness, 0f, colors, null, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, thickness, h, paint)

            paint.shader = LinearGradient(w, 0f, w - thickness, 0f, colors, null, Shader.TileMode.CLAMP)
            canvas.drawRect(w - thickness, 0f, w, h, paint)
        }
    }
}

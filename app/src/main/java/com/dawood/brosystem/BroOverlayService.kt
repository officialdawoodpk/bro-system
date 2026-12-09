package com.dawood.brosystem

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.*
import android.os.*
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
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
import kotlin.math.sin

class BroOverlayService : Service(), TextToSpeech.OnInitListener {

    companion object {
        const val ACTION_TRIGGER_NOW = "com.dawood.brosystem.TRIGGER_NOW"
        private const val VERCEL_URL = "https://bro-controller.vercel.app/api"
        private const val BRO_TOKEN = "YOUR_BRO_TOKEN_HERE"
    }

    private lateinit var windowManager: WindowManager
    private var overlayContainer: FrameLayout? = null
    private var siriView: SiriOverlayView? = null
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
        startSilentListening()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TRIGGER_NOW) {
            activateSiriUI("Ji Dawood, bolein...")
            startCommandListening()
        }
        return START_STICKY
    }

    private fun startForegroundNotification() {
        val channelId = "bro_siri_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Bro Siri Assistant", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val notification = builder
            .setContentTitle("Bro Siri Active")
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
                    siriView?.setSpeakingState(true)
                }
                override fun onDone(utteranceId: String?) {
                    isSpeaking = false
                    siriView?.setSpeakingState(false)
                    mainHandler.post {
                        if (isAwakeMode) {
                            updateStatus("Sun raha hoon...")
                            startCommandListening()
                        } else {
                            startSilentListening()
                        }
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    isSpeaking = false
                    siriView?.setSpeakingState(false)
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
                    siriView?.setAudioLevel(rmsdB)
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    if (!isSpeaking) {
                        val delay = if (isAwakeMode) 300L else 800L
                        mainHandler.postDelayed({
                            if (isAwakeMode) startCommandListening() else startSilentListening()
                        }, delay)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull()?.trim() ?: ""
                    if (text.isNotEmpty()) {
                        handleSpokenText(text)
                    } else {
                        if (isAwakeMode) startCommandListening() else startSilentListening()
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                    if (isAwakeMode && partial.isNotEmpty()) {
                        updateStatus(partial)
                    } else if (!isAwakeMode && containsWakeWord(partial)) {
                        speechRecognizer?.stopListening()
                        activateSiriUI("Ji Dawood...")
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    private fun containsWakeWord(text: String): Boolean {
        val lower = text.lowercase()
        val triggers = listOf("hi bro", "hey bro", "haan bro", "sun bro", "hello bro", "bro", "برو", "ہائے برو")
        return triggers.any { lower.contains(it) }
    }

    private fun startSilentListening() {
        if (isSpeaking || isAwakeMode) return
        mainHandler.post {
            try {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4000L)
                }
                speechRecognizer?.startListening(intent)
            } catch (_: Exception) {
                mainHandler.postDelayed({ startSilentListening() }, 1200)
            }
        }
    }

    private fun startCommandListening() {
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
                mainHandler.postDelayed({ startCommandListening() }, 600)
            }
        }
    }

    private fun handleSpokenText(rawText: String) {
        val lower = rawText.lowercase()
        if (!isAwakeMode) {
            if (containsWakeWord(rawText)) {
                var cleanCmd = rawText
                listOf("hi bro", "hey bro", "haan bro", "sun bro", "hello bro", "برو", "ہائے برو").forEach {
                    cleanCmd = cleanCmd.replace(it, "", ignoreCase = true).trim()
                }
                if (cleanCmd.length > 2) {
                    activateSiriUI(cleanCmd)
                    processCommand(cleanCmd)
                } else {
                    activateSiriUI("Ji Dawood, hukam karein...")
                    speakUrdu("Ji Dawood?")
                }
            } else {
                startSilentListening()
            }
        } else {
            if (lower.contains("band karo") || lower.contains("bye bro") || lower.contains("ruko") || lower == "stop") {
                hideSiriUI()
                startSilentListening()
                return
            }
            updateStatus(rawText)
            processCommand(rawText)
        }
    }

    private fun activateSiriUI(initialText: String) {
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
                siriView = SiriOverlayView(this)
                overlayContainer?.addView(siriView)

                statusText = TextView(this).apply {
                    text = initialText
                    setTextColor(Color.WHITE)
                    textSize = 16f
                    setPadding(48, 24, 48, 24)
                    setBackgroundColor(Color.parseColor("#CC0B132B"))
                    gravity = Gravity.CENTER
                }
                val textParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                    bottomMargin = 260
                }
                overlayContainer?.addView(statusText, textParams)
                windowManager.addView(overlayContainer, params)
            } else {
                statusText?.text = initialText
            }
        }
    }

    private fun updateStatus(text: String) {
        mainHandler.post { statusText?.text = text }
    }

    private fun hideSiriUI() {
        isAwakeMode = false
        mainHandler.post {
            overlayContainer?.let {
                try { windowManager.removeView(it) } catch (_: Exception) {}
            }
            overlayContainer = null
            siriView = null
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
                while (conversationHistory.length() > 8) conversationHistory.remove(0)

                mainHandler.post {
                    updateStatus(replyText)
                    for (i in 0 until actions.length()) {
                        val act = actions.getJSONObject(i)
                        mainHandler.postDelayed({
                            BroActionEngine.execute(
                                this@BroOverlayService,
                                act.optString("type"),
                                act.optString("target"),
                                act.optString("query")
                            )
                        }, i * 900L)
                    }
                    speakUrdu(replyText)
                    if (!keepListening) {
                        mainHandler.postDelayed({
                            if (!isSpeaking) {
                                hideSiriUI()
                                startSilentListening()
                            }
                        }, 6000)
                    }
                }
            } catch (_: Exception) {
                mainHandler.post {
                    updateStatus("Internet connection check karein.")
                    speakUrdu("Maaf kijiye Dawood, internet connection check karein.")
                    mainHandler.postDelayed({
                        hideSiriUI()
                        startSilentListening()
                    }, 3500)
                }
            }
        }
    }

    private fun speakUrdu(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), "BRO_SIRI_TTS")
    }

    override fun onDestroy() {
        hideSiriUI()
        speechRecognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    inner class SiriOverlayView(context: Context) : View(context) {
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            maskFilter = BlurMaskFilter(28f, BlurMaskFilter.Blur.NORMAL)
        }
        private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            maskFilter = BlurMaskFilter(32f, BlurMaskFilter.Blur.NORMAL)
        }
        private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        private var rotationAngle = 0f
        private var pulsePhase = 0f
        private var audioLevel = 0f
        private var speaking = false
        private val matrix = Matrix()

        private val siriColors = intArrayOf(
            Color.parseColor("#00F5D4"),
            Color.parseColor("#00BBF9"),
            Color.parseColor("#9B5DE5"),
            Color.parseColor("#F15BB5"),
            Color.parseColor("#00F5D4")
        )

        init {
            setLayerType(LAYER_TYPE_SOFTWARE, null)

            ValueAnimator.ofFloat(0f, 360f).apply {
                duration = 3200
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    rotationAngle = it.animatedValue as Float
                    invalidate()
                }
                start()
            }

            ValueAnimator.ofFloat(0f, (Math.PI * 2).toFloat()).apply {
                duration = 1800
                repeatCount = ValueAnimator.INFINITE
                interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener {
                    pulsePhase = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun setAudioLevel(rms: Float) {
            audioLevel = rms.coerceIn(0f, 12f)
        }

        fun setSpeakingState(isSpeakingNow: Boolean) {
            speaking = isSpeakingNow
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f
            val cy = h / 2f

            val sweep = SweepGradient(cx, cy, siriColors, null)
            matrix.reset()
            matrix.postRotate(rotationAngle, cx, cy)
            sweep.setLocalMatrix(matrix)

            val strokeW = 24f + (audioLevel * 2.2f) + (sin(pulsePhase) * 6f)
            borderPaint.shader = sweep
            borderPaint.strokeWidth = strokeW
            val rect = RectF(strokeW / 2f, strokeW / 2f, w - strokeW / 2f, h - strokeW / 2f)
            canvas.drawRoundRect(rect, 68f, 68f, borderPaint)

            val orbCy = h - 135f
            val baseRadius = if (speaking) 54f + sin(pulsePhase * 2f) * 14f else 44f + (audioLevel * 3.2f) + sin(pulsePhase) * 6f

            val orbSweep = SweepGradient(cx, orbCy, siriColors, null)
            matrix.reset()
            matrix.postRotate(-rotationAngle * 1.5f, cx, orbCy)
            orbSweep.setLocalMatrix(matrix)

            orbPaint.shader = orbSweep
            canvas.drawCircle(cx, orbCy, baseRadius + 14f, orbPaint)

            val radial = RadialGradient(
                cx, orbCy, baseRadius,
                intArrayOf(Color.WHITE, Color.parseColor("#00E5FF"), Color.parseColor("#9B5DE5")),
                floatArrayOf(0.15f, 0.65f, 1f),
                Shader.TileMode.CLAMP
            )
            corePaint.shader = radial
            canvas.drawCircle(cx, orbCy, baseRadius * 0.78f, corePaint)
        }
    }
}

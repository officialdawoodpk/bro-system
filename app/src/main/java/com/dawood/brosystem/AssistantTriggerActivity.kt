package com.dawood.brosystem
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.Toast
import java.util.Locale
class AssistantTriggerActivity : Activity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 101); return
        }
        if (BroAccessibilityService.instance == null) {
            Toast.makeText(this, "Enable Bro System in Accessibility", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); finish(); return
        }
        tts = TextToSpeech(this, this)
        startListening()
    }
    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, gr: IntArray) {
        if (gr.isNotEmpty() && gr[0] == PackageManager.PERMISSION_GRANTED) recreate() else finish()
    }
    override fun onInit(s: Int) { if (s == TextToSpeech.SUCCESS) tts?.language = Locale("ur", "PK") }
    private fun startListening() {
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK")
        }
        Toast.makeText(this, "Bro sun raha hai...", Toast.LENGTH_SHORT).show()
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!spoken.isNullOrBlank()) processCommand(spoken) else finish()
            }
            override fun onError(e: Int) { finish() }
            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(r: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(p: Bundle?) {}
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        recognizer?.startListening(intent)
    }
    private fun processCommand(text: String) {
        Thread {
            try {
                val res = BroBrainClient.ask(text)
                val reply = res.optString("reply", "")
                runOnUiThread {
                    if (reply.isNotBlank()) tts?.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "bro_reply")
                    BroAccessibilityService.instance?.executeAction(res)
                    android.os.Handler(mainLooper).postDelayed({ finish() }, 2200)
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Brain error: ${e.message}", Toast.LENGTH_SHORT).show(); finish() }
            }
        }.start()
    }
    override fun onDestroy() { recognizer?.destroy(); tts?.shutdown(); super.onDestroy() }
}

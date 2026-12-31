package com.example.voicectl

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

class MainActivity : AppCompatActivity() {

    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private lateinit var status: TextView
    private val handler = Handler(Looper.getMainLooper())

    private val risky = listOf("post", "send", "pay", "delete",
                               "पोस्ट", "भेजो", "डिलीट")
    private var pendingTap: String? = null

    private val aliases = mapOf(
        "इंस्टाग्राम" to "instagram", "यूट्यूब" to "youtube",
        "व्हाट्सएप" to "whatsapp", "व्हाट्सऐप" to "whatsapp",
        "फेसबुक" to "facebook", "क्रोम" to "chrome"
    )

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 80, 40, 40) }
        status = TextView(this).apply { text = "तैयार"; textSize = 18f }
        val start = Button(this).apply { text = "सुनना शुरू करो" }
        val stop = Button(this).apply { text = "रोको" }
        val acc = Button(this).apply { text = "Accessibility चालू करो" }
        box.addView(status); box.addView(start); box.addView(stop); box.addView(acc)
        setContentView(box)

        acc.setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        start.setOnClickListener {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            } else startListening()
        }
        stop.setOnClickListener { stopListening() }
    }

    private fun startListening() {
        listening = true
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onResults(r: Bundle?) {
                val said = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (said != null) handle(said.trim())
                again()
            }
            override fun onError(e: Int) { again() }
            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(p: Bundle?) {}
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        listen()
    }

    private fun listen() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
        recognizer?.startListening(i)
    }

    private fun again() { if (listening) handler.postDelayed({ listen() }, 400) }

    private fun stopListening() {
        listening = false
        recognizer?.destroy(); recognizer = null
        status.text = "बंद"
    }

    private fun extract(t: String, verbs: List<String>): String? {
        for (v in verbs) {
            if (t.startsWith("$v ")) return t.removePrefix("$v ").trim()
            if (t.endsWith(" $v")) return t.removeSuffix(" $v").trim()
        }
        return null
    }

    private fun handle(raw: String) {
        val t = raw.lowercase()
        status.text = "सुना: $raw"
        val svc = ControlService.instance

        if (t == "हाँ" || t == "हां" || t == "yes") {
            pendingTap?.let { svc?.tapText(it) }
            pendingTap = null
            return
        }
        pendingTap = null

        extract(t, listOf("खोलो", "open"))?.let { openApp(it); return }

        extract(t, listOf("टैप", "दबाओ", "tap", "click"))?.let { target ->
            if (risky.any { target.contains(it) }) {
                pendingTap = target
                status.text = "'$target' दबाऊँ? बोलो हाँ"
            } else svc?.tapText(target)
            return
        }

        extract(t, listOf("लिखो", "type"))?.let { svc?.typeText(it); return }

        when {
            t.contains("नीचे") || t.contains("scroll down") -> svc?.scroll(true)
            t.contains("ऊपर") || t.contains("scroll up") -> svc?.scroll(false)
            t.contains("पीछे") || t == "back" -> svc?.goBack()
            t.contains("होम") || t == "home" -> svc?.goHome()
        }
    }

    private fun openApp(name: String) {
        val want = (aliases[name] ?: name).lowercase()
        val pm = packageManager
        for (app in pm.getInstalledApplications(0)) {
            val label = pm.getApplicationLabel(app).toString().lowercase()
            if (label.contains(want)) {
                pm.getLaunchIntentForPackage(app.packageName)?.let {
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(it)
                    return
                }
            }
        }
        status.text = "ऐप नहीं मिला: $name"
    }

    override fun onDestroy() { stopListening(); super.onDestroy() }
}

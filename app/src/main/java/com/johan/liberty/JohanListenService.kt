package com.johan.liberty

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import java.util.Locale

// "Doom" ke liye lagatar sunne wali service. Sirf tab kaam karti hai jab aap
// tile se ya app se ise chalu karte ho. Notification mein "Band karo" button hai.
// Bola hua kuch save ya bheja nahi jata.
class JohanListenService : Service(), TextToSpeech.OnInitListener {

    companion object {
        const val ACTION_STOP = "com.johan.liberty.STOP_LISTEN"
        const val CHANNEL = "johan_listen"
        const val NOTIF_ID = 4242
        private const val MAX_RUN_MS = 3 * 60 * 60 * 1000L

        @Volatile
        var running = false
    }

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var useOnDevice = true
    private var awaitingUntil = 0L
    private var wakeLock: PowerManager.WakeLock? = null

    // Naam kaun se hain jo bulane par Johan jaagta hai (hey lagana zaroori nahi)
    private val wake = Regex(
        "\\b(?:(?:hey|hi|ok|okay|hello)\\s+)?(?:doom|jarvis|jarvish|selfy|selfie)\\b"
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running) {
            startAsForeground()
            running = true
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            val lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "johan:listen")
            lock.acquire(MAX_RUN_MS + 60000L)
            wakeLock = lock
            handler.postDelayed({
                Toast.makeText(
                    applicationContext,
                    "3 ghante ho gaye, Doom sunna band kar raha hai.",
                    Toast.LENGTH_LONG
                ).show()
                stopSelf()
            }, MAX_RUN_MS)
            tts = TextToSpeech(this, this)
            handler.postDelayed({ listen() }, 800)
        }
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Doom sun raha hai", NotificationManager.IMPORTANCE_LOW)
        )
        val stopPi = PendingIntent.getService(
            this, 0,
            Intent(this, JohanListenService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val openPi = PendingIntent.getActivity(
            this, 1,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notif = Notification.Builder(this, CHANNEL)
            .setContentTitle("Doom sun raha hai (mic chalu)")
            .setContentText("Doom, Jarvis ya Selfy bolo. Band karne ke liye Band karo dabao.")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setContentIntent(openPi)
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel, "Band karo", stopPi
                ).build()
            )
            .build()
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    override fun onInit(state: Int) {
        if (state != TextToSpeech.SUCCESS) return
        val engine = tts ?: return
        val r = engine.setLanguage(Locale("en", "IN"))
        ttsReady = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
        val prefs = getSharedPreferences("johan", MODE_PRIVATE)
        val saved = prefs.getString("voice", null)
        if (saved != null) {
            val v = engine.voices?.firstOrNull { it.name == saved }
            if (v != null) engine.setVoice(v)
        }
        engine.setSpeechRate(prefs.getFloat("rate", 0.85f))
        engine.setPitch(prefs.getFloat("pitch", 0.7f))
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                handler.post { again(300) }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                handler.post { again(300) }
            }
        })
    }

    private fun again(ms: Long) {
        if (!running) return
        handler.postDelayed({ listen() }, ms)
    }

    private fun lowBattery(): Boolean {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return level >= 0 && scale > 0 && level * 100 / scale < 15 && !charging
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onError(error: Int) {
            when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> stopSelf()
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                    useOnDevice = false
                    again(1000)
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> again(2000)
                else -> again(400)
            }
        }
        override fun onResults(results: Bundle?) {
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
            if (text == null) {
                again(300)
            } else {
                handleHeard(text)
            }
        }
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun listen() {
        if (!running) return
        if (lowBattery()) {
            Toast.makeText(
                applicationContext,
                "Battery 15 percent se kam hai, Doom sunna band kar raha hai.",
                Toast.LENGTH_LONG
            ).show()
            stopSelf()
            return
        }
        recognizer?.destroy()
        val r = if (useOnDevice && Build.VERSION.SDK_INT >= 33 &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        ) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
        } else {
            SpeechRecognizer.createSpeechRecognizer(this)
        }
        recognizer = r
        r.setRecognitionListener(listener)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        r.startListening(intent)
    }

    private fun handleHeard(heard: String) {
        val lower = heard.lowercase(Locale.ROOT).trim()
        val now = System.currentTimeMillis()
        val m = wake.find(lower)
        var command: String? = null
        var onlyWake = false
        if (m != null) {
            val after = lower.substring(m.range.last + 1).trim()
            if (after.isEmpty()) onlyWake = true else command = after
        } else if (now < awaitingUntil) {
            command = lower
            awaitingUntil = 0
        }
        when {
            onlyWake -> {
                awaitingUntil = now + 8000
                say("Bolo.")
            }
            command != null -> {
                awaitingUntil = 0
                val reply = handleCommand(applicationContext, command)
                if (reply.endsWith("Haan ya nahi bolo.")) {
                    awaitingUntil = System.currentTimeMillis() + 12000
                }
                say(reply)
            }
            else -> again(300)
        }
    }

    private fun say(text: String) {
        Toast.makeText(applicationContext, text.take(300), Toast.LENGTH_LONG).show()
        val engine = tts
        if (ttsReady && engine != null) {
            engine.speak(text.take(3500), TextToSpeech.QUEUE_FLUSH, null, "johan_listen")
        } else {
            again(1200)
        }
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}

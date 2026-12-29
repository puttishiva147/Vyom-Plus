package com.shiva.vyomplus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * Hands-free "hey TV". Off until the person switches it on; while on, a notification stays up. It uses the
 * phone's own recogniser, on the phone where the phone can do that. Nothing heard is stored.
 */
class WakeService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var onDevice = false
    private var armedUntil = 0L
    private val again = Runnable { listen() }
    private var awake: android.os.PowerManager.WakeLock? = null
    private var greeted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { prefs(this).edit().putBoolean("on", false).apply(); stopSelf(); return START_NOT_STICKY }
        try {
            if (Build.VERSION.SDK_INT >= 30) startForeground(ID, note(tr("Say: \"hey TV, ...\"")), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            else startForeground(ID, note(tr("Say: \"hey TV, ...\"")))
        } catch (e: Exception) { stopSelf(); return START_NOT_STICKY }
        running = true
        VoiceCommands.wakeName = name(this)
        // Without this the processor sleeps soon after the screen goes off and nothing is heard.
        if (awake == null) awake = getSystemService(android.os.PowerManager::class.java)
            .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "vyomplus:wake").apply { acquire() }
        if (recognizer == null) {
            onDevice = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
            make()
            listen()
        }
        return START_STICKY
    }

    private fun note(text: String): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Hands-free voice", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 0, Intent(this, WakeService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(tr("Vyom+ is listening")).setContentText(text).setOngoing(true).addAction(0, tr("Turn off"), stop).build()
    }

    private fun show(text: String) = getSystemService(NotificationManager::class.java).notify(ID, note(text))

    private fun make() {
        recognizer?.destroy()
        recognizer = if (onDevice && Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
        else SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                heard(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty())
                later(60)
            }
            override fun onError(error: Int) {
                // No language pack on the phone itself: fall back to the normal recogniser and say so.
                if (onDevice && (error == 12 || error == 13)) { onDevice = false; make(); show(tr("No offline voice on this phone; using the speech service")) }
                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) stopSelf()
                else later(if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) 60 else 1500)
            }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            // A short buzz as soon as the name is recognised, without waiting for the end of the sentence.
            override fun onPartialResults(partialResults: Bundle?) {
                val some = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                if (!greeted && some.any { VoiceCommands.afterWake(it) != null }) { greeted = true; com.shiva.vyomplus.launcher.orbBuzz(this@WakeService, 2) }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun later(ms: Long) { main.removeCallbacks(again); main.postDelayed(again, ms) }

    private fun listen() {
        val r = recognizer ?: return
        // The voice screen is using the microphone.
        if (android.os.SystemClock.elapsedRealtime() < holdUntil) { r.cancel(); later(1000); return }
        greeted = false
        try {
            r.startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 700L)
                    .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 500L),
            )
        } catch (e: Exception) { later(3000) }
    }

    private fun heard(options: List<String>) {
        if (options.isEmpty()) return
        val after = options.firstNotNullOfOrNull { VoiceCommands.afterWake(it) }
        val armed = System.currentTimeMillis() < armedUntil
        // Anything said without the wake phrase is dropped at once.
        val said = when { after != null -> listOf(after); armed -> options; else -> return }
        if (after == "") {
            armedUntil = System.currentTimeMillis() + 8000
            Toast.makeText(this, tr("Yes?"), Toast.LENGTH_SHORT).show()
            return
        }
        armedUntil = 0
        val commands = said.firstNotNullOfOrNull { text -> VoiceCommands.parseAll(text).takeIf { it.isNotEmpty() } }
        if (commands == null) { show(tr("Did not understand: %s").format(said.first())); return }
        val app = applicationContext
        Thread {
            var problem: String? = null
            commands.forEachIndexed { i, c ->
                if (i > 0) Thread.sleep(if (commands[i - 1].t == "open") 2500 else 400)
                if (problem == null) problem = try { TvLink.run(app, c) } catch (e: Exception) { Health.note(app, "hey tv", e); tr("The TV is not answering") }
            }
            val result = problem ?: commands.joinToString { it.label }
            main.post { if (running) show(result); Toast.makeText(app, result, Toast.LENGTH_SHORT).show() }
        }.start()
    }

    override fun onDestroy() {
        running = false
        main.removeCallbacks(again)
        recognizer?.destroy()
        recognizer = null
        awake?.let { if (it.isHeld) it.release() }
        awake = null
        super.onDestroy()
    }

    companion object {
        private const val ID = 7
        private const val CHANNEL = "vyomplus_wake"
        private const val STOP = "com.shiva.vyomplus.STOP_WAKE"
        @Volatile var running = false; private set
        /** Listening waits until this time (elapsed realtime). */
        @Volatile var holdUntil = 0L

        private fun prefs(context: Context) = context.getSharedPreferences("vyomplus_wake", Context.MODE_PRIVATE)
        fun name(context: Context) = prefs(context).getString("name", "").orEmpty()
        fun setName(context: Context, name: String) { prefs(context).edit().putString("name", name).apply(); VoiceCommands.wakeName = name }
        /** Whether the person has it switched on, also after a restart. */
        fun wanted(context: Context) = prefs(context).getBoolean("on", false)

        fun start(context: Context): Boolean {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) return false
            prefs(context).edit().putBoolean("on", true).apply()
            return try { ContextCompat.startForegroundService(context, Intent(context, WakeService::class.java)); running = true; true }
            catch (e: Exception) { false }
        }

        fun stop(context: Context) { prefs(context).edit().putBoolean("on", false).apply(); running = false; context.stopService(Intent(context, WakeService::class.java)) }
    }
}

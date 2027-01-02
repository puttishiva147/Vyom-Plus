package com.shiva.vyomplus

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Phone microphone -> text with the phone's own speech service, without its pop-up window. Once started it
 * keeps listening, one sentence after another, until stopped. Call on the main thread.
 */
class VoiceController(
    private val ctx: Context,
    private val onPartial: (String) -> Unit,
    private val onFinal: (List<String>) -> Unit,
    private val onLevel: (Float) -> Unit,
    /** [on] is false once listening has ended for good; [problem] then says why, if anything went wrong. */
    private val onState: (on: Boolean, problem: String?) -> Unit,
    /** One long session where the phone's speech service can, so the microphone does not blink between sentences. */
    private val steady: Boolean = false,
) {
    private var rec: SpeechRecognizer? = null
    private var lang = "en-IN"
    private var on = false
    private var failures = 0
    private var muted = false
    private var partial = ""
    private var silences = 0
    private var hushed = false
    private val main = Handler(Looper.getMainLooper())
    private val again = Runnable { listen() }
    private val audio = ctx.getSystemService(AudioManager::class.java)

    fun start(language: String) {
        lang = language
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) { onState(false, tr("No speech service on this phone. Turn on the Google app.")); return }
        stop()
        on = true
        failures = 0
        // The service beeps at every restart; the phone is kept quiet unless something is playing on it.
        if (!audio.isMusicActive && !audio.isStreamMute(AudioManager.STREAM_MUSIC)) { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0); muted = true }
        silences = 0
        if (steady && !audio.isStreamMute(AudioManager.STREAM_SYSTEM)) try { audio.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0); hushed = true } catch (e: SecurityException) {}
        onState(true, null)
        listen()
    }

    private fun end(problem: String) { stop(); onState(false, problem) }

    private fun later(ms: Long) { main.removeCallbacks(again); main.postDelayed(again, ms) }

    private fun listen() {
        if (!on) return
        WakeService.holdUntil = SystemClock.elapsedRealtime() + 20_000
        val r = rec ?: SpeechRecognizer.createSpeechRecognizer(ctx).also { rec = it; it.setRecognitionListener(listener) }
        try {
            r.startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                    .apply {
                        // Newer speech services can tell Hindi from English by themselves.
                        if (android.os.Build.VERSION.SDK_INT >= 34) {
                            putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                            putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED)
                            putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, arrayListOf("en-IN", "hi-IN"))
                            putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, arrayListOf("en-IN", "hi-IN"))
                        }
                    }
                    // A short pause in the middle of a sentence should not end it.
                    .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
                    .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
                    .apply { if (steady && android.os.Build.VERSION.SDK_INT >= 33) putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS) },
            )
        } catch (e: Exception) { end(tr("The microphone did not start")) }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) = onLevel((rmsdB.coerceIn(0f, 10f)) / 10f)
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() = onLevel(0f)
        override fun onEvent(eventType: Int, params: Bundle?) {}
        override fun onError(error: Int) {
            if (!on) return
            // Words already heard are kept even when the service gives up on the sentence.
            if (partial.isNotBlank()) { val kept = partial; partial = ""; onFinal(listOf(kept)); failures = 0; later(150); return }
            if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                failures = 0
                // The keyboard gives up quietly after a long silence instead of restarting for ever.
                if (steady && ++silences >= 4) { stop(); onState(false, null) } else later(150)
                return
            }
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { end(tr("Microphone permission is missing")); return }
            // Busy or dropped service: start afresh, and give up only if it keeps failing.
            rec?.destroy(); rec = null
            if (++failures >= 5) end(tr("The speech service is not answering (error %s). Check the internet and tap the mic.").format(error)) else later(1200)
        }
        override fun onResults(results: Bundle?) {
            if (!on) return
            failures = 0
            partial = ""
            val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            if (heard.isNotEmpty()) onFinal(heard)
            later(150)
        }
        override fun onSegmentResults(segmentResults: Bundle) {
            if (!on) return
            partial = ""; silences = 0; failures = 0
            val heard = segmentResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            if (heard.isNotEmpty()) onFinal(heard)
        }
        override fun onEndOfSegmentedSession() { if (on) later(100) }
        override fun onPartialResults(partialResults: Bundle?) {
            val t = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (!t.isNullOrBlank()) { partial = t; silences = 0; onPartial(t) }
        }
    }

    fun stop() {
        on = false
        partial = ""
        main.removeCallbacks(again)
        try { rec?.destroy() } catch (e: Exception) { /* already gone */ }
        rec = null
        if (hushed) { try { audio.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0) } catch (e: SecurityException) {}; hushed = false }
        if (muted) { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0); muted = false }
        WakeService.holdUntil = 0
    }
}

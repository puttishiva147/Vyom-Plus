package com.shiva.vyomplus

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/** Phone microphone -> text, using the phone's own speech recogniser. Call on the main thread. */
class VoiceController(
    private val ctx: Context,
    private val onPartial: (String) -> Unit,
    private val onFinal: (List<String>) -> Unit,
    private val onState: (listening: Boolean, error: String?) -> Unit,
    /** This phone's in-app recogniser failed; the system's own voice window should be used. */
    private val onBroken: () -> Unit,
) {
    private var rec: SpeechRecognizer? = null

    fun start(lang: String) {
        WakeService.holdUntil = android.os.SystemClock.elapsedRealtime() + 20_000
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            onBroken()
            return
        }
        stop()
        val r = SpeechRecognizer.createSpeechRecognizer(ctx)
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = onState(true, null)
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onError(error: Int) {
                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    onState(false, "Did not catch that")
                } else {
                    // Busy service, missing permission in the speech app, unavailable language and so on.
                    onState(false, "Opening the system voice window (error $error)")
                    onBroken()
                }
            }
            override fun onResults(results: Bundle?) {
                val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                onState(false, null)
                if (heard.isNotEmpty()) onFinal(heard)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val t = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!t.isNullOrBlank()) onPartial(t)
            }
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
        rec = r
        r.startListening(i)
    }

    /** Stops the microphone but keeps the recogniser, so what was already said still arrives. */
    fun finish() { rec?.stopListening() }

    fun stop() {
        rec?.let {
            try { it.stopListening(); it.destroy() } catch (e: Exception) { /* already gone */ }
        }
        rec = null
    }
}

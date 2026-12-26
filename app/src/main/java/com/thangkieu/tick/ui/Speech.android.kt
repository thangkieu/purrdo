package com.thangkieu.tick.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Wraps Android's speech recogniser. It prefers the on-phone recogniser, keeps listening across pauses,
 * and adds each finished sentence to what was already in the box.
 */
actual class Speech actual constructor(private val context: Context) {
    actual var listening by mutableStateOf(false)
        private set
    actual var level by mutableStateOf(0f)
        private set
    actual var onDevice by mutableStateOf(false)
        private set
    var listeningEverStarted by mutableStateOf(false)
        private set
    actual var onText: (String) -> Unit = {}
    actual var onProblem: (String) -> Unit = {}
    /** Called once the last words are in after [stop]. */
    actual var onFinal: () -> Unit = {}

    private var recognizer: SpeechRecognizer? = null
    private var base = ""

    private fun create(): SpeechRecognizer? {
        recognizer?.let { return it }
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            onDevice = true
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else if (SpeechRecognizer.isRecognitionAvailable(context)) {
            onDevice = false
            SpeechRecognizer.createSpeechRecognizer(context)
        } else {
            null
        }
        r?.setRecognitionListener(listener)
        recognizer = r
        return r
    }

    private fun join(a: String, b: String) = listOf(a.trim(), b.trim()).filter { it.isNotEmpty() }.joinToString(" ")

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) { level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() { level = 0f }
        override fun onError(error: Int) {
            if (!listening) { onFinal(); return }
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> listenAgain()
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> { stop(); onProblem("Allow the microphone in settings to talk.") }
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    { stop(); onProblem("Speech needs a connection on this phone right now. You can still type.") }
                else -> { stop(); onProblem("The microphone stopped. Tap to try again, or type.") }
            }
        }
        override fun onResults(results: Bundle?) {
            val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            base = join(base, best)
            onText(base)
            if (listening) listenAgain() else onFinal()
        }
        override fun onPartialResults(partialResults: Bundle?) {
            val part = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (part.isNotBlank()) onText(join(base, part))
        }
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun intent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        .apply {
            // Android 13+ can add commas and full stops, which helps split what you said into tasks.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING, RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY)
            }
        }

    actual fun start(current: String) {
        val r = create()
        if (r == null) {
            onProblem("This phone has no speech recogniser. You can still type.")
            return
        }
        base = current
        listening = true
        listeningEverStarted = true
        r.startListening(intent())
    }

    private fun listenAgain() {
        recognizer?.cancel()
        recognizer?.startListening(intent())
    }

    actual fun stop() {
        if (!listening) return
        listening = false
        level = 0f
        recognizer?.stopListening()
    }

    actual fun release() {
        listening = false
        recognizer?.destroy()
        recognizer = null
    }
}

package com.darkboyjyoti.opencode.ui.components

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Continuous native Android SpeechRecognizer controller with automatic multilingual
 * language detection (Android 13+ EXTRA_ENABLE_LANGUAGE_DETECTION).
 *
 * Automatically restarts listening after pauses/segments so voice typing NEVER auto-cuts
 * until the user explicitly taps Stop, starts typing manually, or sends the message.
 */
class VoiceInputController(
    private val context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onPartialText: (String) -> Unit,
    private val onSegmentCommitted: (String) -> Unit,
    private val onError: (String) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    @Volatile private var keepListening = false
    private var restartRunnable: Runnable? = null

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun buildRecognizerIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4000L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 15000L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
        } else {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
        }
    }

    fun start() {
        cancelScheduledRestart()
        keepListening = true
        onListeningChanged(true)
        startInternal()
    }

    private fun startInternal() {
        if (!keepListening) return
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
            val sr = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (keepListening) onListeningChanged(true)
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit

                override fun onError(error: Int) {
                    if (!keepListening) {
                        onListeningChanged(false)
                        return
                    }
                    when (error) {
                        // Normal silence / pause / busy — seamlessly restart without stopping!
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                        SpeechRecognizer.ERROR_CLIENT -> {
                            scheduleRestart(220L)
                        }
                        else -> {
                            keepListening = false
                            onListeningChanged(false)
                            val msg = when (error) {
                                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
                                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice recognition network error"
                                else -> "Voice input stopped ($error)"
                            }
                            onError(msg)
                            destroyRecognizerOnly()
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    val text = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (text.isNotEmpty()) {
                        onSegmentCommitted(text)
                    }
                    if (keepListening) {
                        scheduleRestart(180L)
                    } else {
                        onListeningChanged(false)
                        destroyRecognizerOnly()
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (!keepListening) return
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        onPartialText(partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            sr.startListening(buildRecognizerIntent())
        }.onFailure { e ->
            keepListening = false
            onListeningChanged(false)
            onError(e.message ?: "Could not start voice input")
            destroyRecognizerOnly()
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        cancelScheduledRestart()
        if (!keepListening) return
        val r = Runnable {
            if (keepListening) startInternal()
        }
        restartRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    private fun cancelScheduledRestart() {
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
    }

    private fun destroyRecognizerOnly() {
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    fun stop() {
        keepListening = false
        cancelScheduledRestart()
        onListeningChanged(false)
        destroyRecognizerOnly()
    }

    fun destroy() {
        stop()
    }
}

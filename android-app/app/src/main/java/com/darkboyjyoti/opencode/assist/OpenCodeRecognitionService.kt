package com.darkboyjyoti.opencode.assist

import android.content.Intent
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/**
 * Minimal RecognitionService companion required by Android's RoleManager / VoiceInteractionManagerService
 * so OpenCode Assistant can be selected and persisted as the system Default Digital Assistant
 * (including on MIUI / HyperOS / AOSP Android 11+).
 */
class OpenCodeRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        runCatching { listener?.error(SpeechRecognizer.ERROR_NO_MATCH) }
    }

    override fun onCancel(listener: Callback?) = Unit

    override fun onStopListening(listener: Callback?) = Unit
}

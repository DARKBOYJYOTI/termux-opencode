package com.darkboyjyoti.opencode.assist

import android.service.voice.VoiceInteractionService

/**
 * Registers OpenCode in Android's Settings -> Default Apps -> Digital Assistant App.
 * Triggering the system assistant gesture (power button hold / corner swipe) invokes
 * [OpenCodeAssistSessionService] which opens [QuickAssistActivity] with both text & voice.
 */
class OpenCodeAssistService : VoiceInteractionService()

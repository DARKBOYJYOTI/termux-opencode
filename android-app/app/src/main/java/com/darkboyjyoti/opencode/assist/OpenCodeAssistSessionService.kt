package com.darkboyjyoti.opencode.assist

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

/**
 * Handles the Android Digital Assistant invocation and immediately launches the
 * translucent [QuickAssistActivity] bottom-sheet overlay (supporting both Text & Voice).
 */
class OpenCodeAssistSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        return OpenCodeAssistSession(this)
    }

    private class OpenCodeAssistSession(context: Context) : VoiceInteractionSession(context) {
        override fun onShow(args: Bundle?, showFlags: Int) {
            super.onShow(args, showFlags)
            val intent = Intent(context, QuickAssistActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(QuickAssistActivity.EXTRA_START_VOICE, false)
                putExtra(QuickAssistActivity.EXTRA_FROM_ASSISTANT, true)
            }
            runCatching { context.startActivity(intent) }
            hide()
        }
    }
}

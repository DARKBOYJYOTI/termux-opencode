package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Per-surface smart auto-follow policy. Touch pauses immediately; only a deliberate
 * toward-end gesture that reaches the exact content end re-enables following.
 */
internal class AutoFollow(initial: Boolean) {
    var enabled: Boolean by mutableStateOf(initial)
        private set

    private var touching = false
    private var towardEnd = false
    private var resumeOnRelease = false

    fun touch(preserveOnTap: Boolean = false) {
        // A drag replaces this decision with its direction and final position.
        resumeOnRelease = preserveOnTap && enabled
        touching = true
        enabled = false
        towardEnd = false
    }

    // Negative vertical scroll delta moves content toward the end.
    fun drag(y: Float) {
        if (y > 0f) {
            enabled = false
            towardEnd = false
            resumeOnRelease = false
        } else if (y < 0f) {
            enabled = false
            towardEnd = true
            resumeOnRelease = false
        }
    }

    fun moved(atEnd: Boolean) {
        if (touching && towardEnd) {
            resumeOnRelease = atEnd
        }
    }

    fun release() {
        touching = false
        if (resumeOnRelease) {
            enabled = true
            towardEnd = false
            resumeOnRelease = false
        }
    }

    fun settle(atEnd: Boolean) {
        if (touching) return
        if (towardEnd && atEnd) {
            enabled = true
        }
        towardEnd = false
        resumeOnRelease = false
    }

    fun resume() {
        enabled = true
        towardEnd = false
        resumeOnRelease = false
    }

    fun pause() {
        enabled = false
        towardEnd = false
        resumeOnRelease = false
    }
}

internal fun contentEndReached(bottom: Int, edge: Int): Boolean = bottom <= edge

// Keep source indices for detail navigation. A live thought occupies the next source slot.
internal fun summaryOrder(steps: Int, liveThought: Boolean): List<Int> =
    ((if (liveThought) steps else steps - 1) downTo 0).toList()

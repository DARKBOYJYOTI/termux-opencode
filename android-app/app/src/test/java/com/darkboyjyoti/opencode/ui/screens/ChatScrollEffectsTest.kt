package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatScrollEffectsTest {
    @Test fun staleOrInitialSubmitNonceIsNeverHandledAgain() {
        assertFalse(shouldHandlePromptSubmit(incomingNonce = 4, lastHandledNonce = 4))
        assertFalse(shouldHandlePromptSubmit(incomingNonce = 0, lastHandledNonce = 4))
        assertTrue(shouldHandlePromptSubmit(incomingNonce = 5, lastHandledNonce = 4))
    }

    @Test fun sendWaitsForImeThenSettlesTwoFramesBeforeScrollingPrompt() {
        assertEquals(SendScrollDecision.WAIT_IME, sendScrollDecision(imeBottomPx = 420, elapsedMs = 0, zeroImeSettleFrames = 0))
        assertEquals(SendScrollDecision.WAIT_IME, sendScrollDecision(imeBottomPx = 1, elapsedMs = SEND_IME_WAIT_TIMEOUT_MS - 1, zeroImeSettleFrames = 0))
        assertEquals(SendScrollDecision.SETTLE_FRAMES, sendScrollDecision(imeBottomPx = 0, elapsedMs = 120, zeroImeSettleFrames = 0))
        assertEquals(SendScrollDecision.SETTLE_FRAMES, sendScrollDecision(imeBottomPx = 0, elapsedMs = 136, zeroImeSettleFrames = 1))
        assertEquals(SendScrollDecision.ANIMATE, sendScrollDecision(imeBottomPx = 0, elapsedMs = 152, zeroImeSettleFrames = 2))
    }

    @Test fun sendFallsBackOnceImeWaitBudgetExpires() {
        assertEquals(
            SendScrollDecision.ANIMATE,
            sendScrollDecision(imeBottomPx = 120, elapsedMs = SEND_IME_WAIT_TIMEOUT_MS, zeroImeSettleFrames = 0),
        )
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Test fun chatListIgnoresFocusBringIntoViewRequests() {
        assertEquals(0f, ChatListBringIntoViewSpec.calculateScrollDistance(-120f, 600f, 800f))
        assertEquals(0f, ChatListBringIntoViewSpec.calculateScrollDistance(1200f, 600f, 800f))
    }
}

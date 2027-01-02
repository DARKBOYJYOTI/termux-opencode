package com.darkboyjyoti.opencode.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReconnectPolicyTest {
    @Test fun retryDelayBacksOffAndCaps() {
        assertEquals(1_000L, ReconnectPolicy.retryDelayMs(1))
        assertEquals(2_000L, ReconnectPolicy.retryDelayMs(2))
        assertEquals(4_000L, ReconnectPolicy.retryDelayMs(3))
        assertEquals(8_000L, ReconnectPolicy.retryDelayMs(4))
        assertEquals(15_000L, ReconnectPolicy.retryDelayMs(5))
        assertEquals(15_000L, ReconnectPolicy.retryDelayMs(50))
        assertEquals(1_000L, ReconnectPolicy.retryDelayMs(0))
    }

    @Test fun reconnectingStateWaitsForRepeatedFailures() {
        assertFalse(ReconnectPolicy.shouldShowReconnecting(0))
        assertFalse(ReconnectPolicy.shouldShowReconnecting(1))
        assertTrue(ReconnectPolicy.shouldShowReconnecting(2))
        assertTrue(ReconnectPolicy.shouldShowReconnecting(3))
    }

    @Test fun serverRestartWaitsForRepeatedProbeFailures() {
        assertFalse(ReconnectPolicy.shouldRestartAfterFailures(0))
        assertFalse(ReconnectPolicy.shouldRestartAfterFailures(1))
        assertTrue(ReconnectPolicy.shouldRestartAfterFailures(2))
    }

    @Test fun localServerRestartsWhenAllowedAndThrottleElapsed() {
        assertTrue(
            ReconnectPolicy.shouldRestartLocalServer(
                isLocalServer = true,
                autoStartTermux = true,
                termuxInstalled = true,
                hasTermuxPermission = true,
                password = "secret",
                elapsedSinceLastRestartMs = ReconnectPolicy.MIN_SERVER_RESTART_INTERVAL_MS,
            )
        )
    }

    @Test fun localServerRestartIsBlockedByMissingPreconditions() {
        fun allowed(
            isLocalServer: Boolean = true,
            autoStartTermux: Boolean = true,
            termuxInstalled: Boolean = true,
            hasTermuxPermission: Boolean = true,
            password: String = "secret",
            elapsedSinceLastRestartMs: Long = 60_000L,
        ) = ReconnectPolicy.shouldRestartLocalServer(
            isLocalServer = isLocalServer,
            autoStartTermux = autoStartTermux,
            termuxInstalled = termuxInstalled,
            hasTermuxPermission = hasTermuxPermission,
            password = password,
            elapsedSinceLastRestartMs = elapsedSinceLastRestartMs,
        )

        assertFalse(allowed(isLocalServer = false))
        assertFalse(allowed(autoStartTermux = false))
        assertFalse(allowed(termuxInstalled = false))
        assertFalse(allowed(hasTermuxPermission = false))
        assertFalse(allowed(password = "   "))
        assertFalse(allowed(elapsedSinceLastRestartMs = ReconnectPolicy.MIN_SERVER_RESTART_INTERVAL_MS - 1))
    }

    @Test fun serverStartWaitCoversColdTermuxStart() {
        assertTrue(
            ReconnectPolicy.SERVER_START_POLL_ATTEMPTS * ReconnectPolicy.SERVER_START_POLL_INTERVAL_MS >= 30_000L
        )
    }
}

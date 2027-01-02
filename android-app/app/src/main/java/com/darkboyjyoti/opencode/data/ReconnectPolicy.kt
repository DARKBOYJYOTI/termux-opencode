package com.darkboyjyoti.opencode.data

/** Pure retry/backoff decisions for keeping the local OpenCode connection alive. */
internal object ReconnectPolicy {
    const val BASE_RETRY_DELAY_MS = 1_000L
    const val MAX_RETRY_DELAY_MS = 15_000L
    const val MIN_SERVER_RESTART_INTERVAL_MS = 20_000L
    const val RECONNECTING_AFTER_FAILURES = 2
    const val RESTART_AFTER_FAILURES = 2

    const val SERVER_START_POLL_ATTEMPTS = 30
    const val SERVER_START_POLL_INTERVAL_MS = 1_000L

    fun retryDelayMs(failedAttempts: Int): Long {
        val exponent = (failedAttempts.coerceAtLeast(1) - 1).coerceAtMost(4)
        return (BASE_RETRY_DELAY_MS shl exponent).coerceAtMost(MAX_RETRY_DELAY_MS)
    }

    fun shouldShowReconnecting(failedAttempts: Int): Boolean =
        failedAttempts >= RECONNECTING_AFTER_FAILURES

    fun shouldRestartAfterFailures(failedProbes: Int): Boolean =
        failedProbes >= RESTART_AFTER_FAILURES

    fun shouldRestartLocalServer(
        isLocalServer: Boolean,
        autoStartTermux: Boolean,
        termuxInstalled: Boolean,
        hasTermuxPermission: Boolean,
        password: String,
        elapsedSinceLastRestartMs: Long,
    ): Boolean = isLocalServer &&
        autoStartTermux &&
        termuxInstalled &&
        hasTermuxPermission &&
        password.isNotBlank() &&
        elapsedSinceLastRestartMs >= MIN_SERVER_RESTART_INTERVAL_MS
}

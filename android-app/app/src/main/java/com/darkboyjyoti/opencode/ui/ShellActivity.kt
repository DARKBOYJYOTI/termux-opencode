package com.darkboyjyoti.opencode.ui

import com.darkboyjyoti.opencode.data.BackgroundShell
import com.darkboyjyoti.opencode.data.OpenCodeApi
import com.darkboyjyoti.opencode.data.parseShellJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.JsonObject

internal class ShellActivity(
    private val api: OpenCodeApi,
    private val state: () -> AppUiState,
) {
    private val revision = MutableStateFlow(0L)

    fun invalidate() = revision.update { it + 1 }

    fun onEvent(info: JsonObject) {
        val sessionId = state().currentSession?.id ?: return
        if (parseShellJob(info, sessionId) != null) invalidate()
    }

    // A lifecycle restart always reloads the current list, even if SSE was offline.
    fun jobs(sessionId: String) = flow {
        val server = api.baseUrl
        revision.collect {
            if (!current(sessionId, server)) return@collect
            val jobs = try {
                api.shellJobs(sessionId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@collect // Older servers still supply shell messages and notices.
            }
            if (current(sessionId, server)) emit(jobs)
        }
    }

    private fun current(id: String, server: String) =
        state().currentSession?.id == id && api.baseUrl == server &&
            state().connection == ConnectionState.CONNECTED

    suspend fun stop(sessionId: String, shell: BackgroundShell) {
        val server = api.baseUrl
        val jobId = requireNotNull(shell.jobId)
        check(current(sessionId, server))
        val active = api.shellJobs(sessionId).any {
            it.jobId == jobId && it.shellId == shell.shellId && it.status == "running"
        }
        if (active && current(sessionId, server)) api.cancelShellJob(jobId)
        invalidate()
    }

    // Only the visible detail observes this flow. Keep the server's byte cursor
    // independent of UTF-16 string length and bound the retained display buffer.
    fun output(sessionId: String, shellId: String) = flow {
        if (!shellId.matches(Regex("[a-zA-Z0-9_-]+"))) return@flow
        val server = api.baseUrl
        val directory = state().currentSession?.location?.directory
        var cursor = 0L
        var text = ""
        var failures = 0
        while (current(sessionId, server)) {
            val chunk = try {
                api.getShellOutput(shellId, cursor, directory)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (!current(sessionId, server)) break
            if (chunk == null) {
                if (++failures == 3) {
                    emit(text + "\nLive output unavailable. Reopen to retry.")
                    break
                }
            } else {
                failures = 0
                if (chunk.cursor > cursor) {
                    cursor = chunk.cursor
                    text += chunk.output
                    if (text.length > 65536) text = "… Earlier output omitted …\n" + text.takeLast(65536)
                    emit(text)
                    if (chunk.truncated) continue
                }
            }
            delay(1000)
        }
    }
}

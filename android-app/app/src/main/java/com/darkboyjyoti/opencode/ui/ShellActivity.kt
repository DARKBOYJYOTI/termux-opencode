package com.darkboyjyoti.opencode.ui

import com.darkboyjyoti.opencode.data.BackgroundShell
import com.darkboyjyoti.opencode.data.OpenCodeApi
import com.darkboyjyoti.opencode.data.parseShellJob
import com.darkboyjyoti.opencode.data.shellStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject

internal class ShellActivity(
    private val api: OpenCodeApi,
    private val state: () -> AppUiState,
    private val refreshMessages: (String) -> Unit,
) {
    private val revision = MutableStateFlow(0L)
    private var eventOwner: Pair<String, String>? = null
    private val finished = linkedMapOf<String, BackgroundShell>()

    fun invalidate() = revision.update { it + 1 }

    fun onEvent(info: JsonObject) {
        val sessionId = state().currentSession?.id ?: return
        val job = parseShellJob(info, sessionId) ?: return
        if (job.status != "running") {
            // The list endpoint drops consumed jobs before their notice can arrive.
            val owner = api.baseUrl to sessionId
            if (eventOwner != owner) finished.clear()
            eventOwner = owner
            finished[job.shellId] = job
            if (finished.size > 64) finished.remove(finished.keys.first())
        }
        invalidate()
    }

    // A lifecycle restart always reloads the current list, even if SSE was offline.
    fun jobs(sessionId: String) = flow {
        val server = api.baseUrl
        var previous = emptyList<BackgroundShell>()
        var retries = 0
        while (current(sessionId, server)) {
            val seen = revision.value
            val jobs = try {
                api.shellJobs(sessionId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (!current(sessionId, server)) break
            val terminal = if (eventOwner == (server to sessionId)) finished.values.toList() else emptyList()
            if (jobs != null) {
                retries = 0
                val known = (jobs + terminal).mapTo(mutableSetOf()) { it.shellId }
                val missing = previous.filter { it.status == "running" && it.shellId !in known }
                if (missing.isNotEmpty()) refreshMessages(sessionId)
                // On reconnect the list may already have dropped a previously seen shell.
                val saved = state().messages.mapNotNull { message ->
                    val id = message.shellId ?: return@mapNotNull null
                    if (message.type != "shell" || !message.isBackgroundShell || message.shellStatus != "running" ||
                        id in known || previous.any { it.shellId == id } || !id.matches(Regex("[a-zA-Z0-9_-]+"))) {
                        return@mapNotNull null
                    }
                    BackgroundShell(id, message.shellCommand.orEmpty(), "unknown", message.createdMs)
                }.distinctBy { it.shellId }.takeLast(8)
                for (job in missing + saved) {
                    if (!current(sessionId, server)) return@flow
                    val info = try {
                        api.getShellInfo(job.shellId, state().currentSession?.location?.directory)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    if (!current(sessionId, server)) return@flow
                    val resolved = shellStatus(info?.status, info?.exitCode)
                    // Only the live job list may confirm a missing shell is still running.
                    val status = if (resolved == "running") "unknown" else resolved
                    previous = previous.filterNot { it.shellId == job.shellId } + job.copy(status = status)
                }
                previous = (previous + jobs + terminal).associateBy { it.shellId }.values.takeLastEntries()
            } else {
                retries++
                previous = (previous + terminal).associateBy { it.shellId }.values.takeLastEntries()
            }
            emit(if (jobs != null) previous else previous.map {
                if (it.status == "running") it.copy(status = "unknown") else it
            })
            if (previous.any { it.status == "running" } || retries in 1..2) {
                withTimeoutOrNull(12_000L) { revision.first { it != seen } }
            } else {
                revision.first { it != seen }
            }
        }
    }

    private fun Collection<BackgroundShell>.takeLastEntries() =
        filter { it.status == "running" } + filter { it.status != "running" }.takeLast(64)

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
    fun output(sessionId: String, shellId: String, running: Boolean) = flow {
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
                if (!running || ++failures == 3) {
                    if (running) emit(text + "\nLive output unavailable. Reopen to retry.")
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
            if (!running) break
            delay(1000)
        }
    }
}

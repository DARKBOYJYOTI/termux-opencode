package com.darkboyjyoti.opencode.data

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal fun JsonObject.field(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull

data class BackgroundShell(
    val shellId: String,
    val command: String,
    val status: String,
    val started: Long = 0,
    val completed: Long = 0,
    val output: String = "",
    // Only the server's job API can grant cancellation, never message text.
    val jobId: String? = null,
    // Historical notice IDs can be job IDs. This alias never authorizes cancellation.
    val noticeId: String? = null,
)

internal fun parseShellJob(info: JsonObject, sessionId: String): BackgroundShell? {
    if (info.field("sessionID") != sessionId || info.field("kind") != "shell") return null
    val time = info["time"] as? JsonObject
    return BackgroundShell(
        shellId = info.field("shellID") ?: return null,
        command = info.field("command").orEmpty(),
        status = info.field("status") ?: return null,
        started = time?.field("started")?.toLongOrNull() ?: 0,
        completed = time?.field("completed")?.toLongOrNull() ?: 0,
        jobId = info.field("id") ?: return null,
    )
}

private val shellHeader = Regex("""^<background-result\s+kind="shell"\s+id="([^"]+)"\s+state="([^"]+)"""")

internal fun parseShellNotice(text: String, metadata: JsonObject? = null, created: Long = 0): BackgroundShell? {
    val raw = text.trim()
    val header = shellHeader.find(raw)
    if (header == null && metadata?.field("source") != "shell") return null
    if (metadata == null && !raw.endsWith("</background-result>")) return null
    val id = metadata?.field("shellID") ?: header?.groupValues?.get(1) ?: return null
    val state = metadata?.field("state") ?: header?.groupValues?.get(2) ?: return null
    val end = raw.lastIndexOf("</background-result>").takeIf { it >= 0 } ?: raw.length
    val start = raw.indexOf("command=\"")
    // Commands are unescaped and may contain quotes or redirects. The server
    // puts the final attribute before a newline; old messages can be inline.
    val boundary = if (start < 0) -1 else {
        raw.indexOf("\">\n", start + 9).takeIf { it >= 0 } ?: raw.indexOf("\">", start + 9)
    }
    val body = if (boundary >= 0) boundary + 2 else raw.indexOf('>') + 1
    val exit = metadata?.field("exit")?.toIntOrNull()
    return BackgroundShell(
        shellId = id,
        command = if (boundary >= 0) raw.substring(start + 9, boundary) else "",
        status = shellStatus(state, exit),
        completed = created,
        output = if (body in 1..end) raw.substring(body, end).trim() else raw,
    )
}

internal fun shellStatus(status: String?, exit: Int?): String = when (status) {
    "running" -> "running"
    "cancelled", "killed" -> "cancelled"
    "exited", "completed", "success" -> if ((exit ?: 0) == 0) "completed" else "error"
    "failed", "error", "timeout" -> "error"
    else -> "unknown"
}

internal fun sessionShells(messages: List<ChatMessage>, jobs: List<BackgroundShell>): List<BackgroundShell> {
    val byId = linkedMapOf<String, BackgroundShell>()
    val aliases = jobs.associateBy { it.jobId }
    val notices = messages.mapNotNull { message ->
        val result = message.backgroundShell ?: if (message.type == "user" &&
            message.text.trimStart().startsWith("<background-result")) {
            parseShellNotice(message.text, created = message.createdMs)
        } else null
        result?.let { aliases[it.shellId]?.let { job -> result.copy(shellId = job.shellId, noticeId = result.shellId) } ?: result }
    }
    val noticeIds = notices.map { it.shellId }.toSet()
    val jobIds = jobs.map { it.shellId }.toSet()
    for (message in messages) {
        val id = message.shellId ?: continue
        if (!message.isBackgroundShell && id !in noticeIds && id !in jobIds) continue
        val status = shellStatus(message.shellStatus, message.shellExit)
        byId[id] = BackgroundShell(id, message.shellCommand.orEmpty(), status,
            message.createdMs, message.completedMs, message.shellOutput.orEmpty())
    }
    for (item in jobs + notices) {
        val old = byId[item.shellId]
        if (old != null && old.status != "unknown" && (item.status == "unknown" ||
                (old.status != "running" && item.status == "running"))) continue
        byId[item.shellId] = item.copy(
            command = old?.command?.takeIf { it.isNotBlank() } ?: item.command,
            output = item.output.ifBlank { old?.output.orEmpty() },
            started = old?.started?.takeIf { it > 0 } ?: item.started,
            completed = item.completed.takeIf { it > 0 } ?: old?.completed ?: 0,
        )
    }
    val liveIds = jobs.filter { it.status == "running" }.mapTo(mutableSetOf()) { it.shellId }
    return byId.values.map {
        if (it.status == "running" && it.shellId !in liveIds) it.copy(status = "unknown") else it
    }.sortedBy { it.started.takeIf { t -> t > 0 } ?: it.completed }
}

internal fun liveRunningShellsForChat(
    shells: List<BackgroundShell>,
    messages: List<ChatMessage>,
): List<BackgroundShell> {
    val announcedIds = messages.mapNotNull { msg ->
        msg.backgroundShell?.shellId ?: msg.shellId ?: if (msg.type == "user" &&
            msg.text.trimStart().startsWith("<background-result")) parseShellNotice(msg.text)?.shellId else null
    }.toSet()
    return shells.distinctBy { it.shellId }.filter { shell ->
        shell.status == "running" && shell.shellId !in announcedIds && shell.jobId !in announcedIds
    }
}

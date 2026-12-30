package com.darkboyjyoti.opencode.ui.screens

import com.darkboyjyoti.opencode.data.BackgroundShell
import com.darkboyjyoti.opencode.data.ChatMessage
import com.darkboyjyoti.opencode.data.ChatPart
import com.darkboyjyoti.opencode.data.SessionInfo
import com.darkboyjyoti.opencode.data.parseShellNotice

internal data class BackgroundResultPill(
    val label: String,
    val targetSubagentId: String? = null,
    val shellId: String? = null,
    val stateTag: String = "completed",
)

internal fun parseBackgroundResultPill(
    text: String,
    childSubagents: List<SessionInfo>,
): BackgroundResultPill? {
    val trimmed = text.trimStart()
    if (!trimmed.startsWith("<background-result")) return null
    val kind = Regex("""kind="([^"]+)"""").find(trimmed)?.groupValues?.getOrNull(1)?.lowercase()
    val stateTag = Regex("""state="([^"]+)"""").find(trimmed)?.groupValues?.getOrNull(1) ?: "completed"
    if (kind == "shell") {
        val shell = parseShellNotice(trimmed)
        val id = shell?.shellId ?: Regex("""id="([^"]+)"""").find(trimmed)?.groupValues?.getOrNull(1)
        return BackgroundResultPill(
            label = shell?.command?.trim()?.ifBlank { null } ?: "Shell",
            shellId = id,
            stateTag = shell?.status ?: stateTag,
        )
    }
    if (kind == "subagent") {
        val attrId = Regex("""(?:session_id|sessionId|id)="([^"]+)"""").find(trimmed)?.groupValues?.getOrNull(1)
        val sesId = Regex("""\bses_[A-Za-z0-9_-]+""").find(trimmed)?.value
        val matched = childSubagents.firstOrNull { sub ->
            (!attrId.isNullOrBlank() && sub.id == attrId) ||
                (!sesId.isNullOrBlank() && sub.id == sesId)
        } ?: childSubagents.firstOrNull { sub ->
            val title = sub.title?.trim().orEmpty()
            title.length >= 3 && trimmed.contains(title, ignoreCase = true)
        }
        val title = matched?.title?.trim()?.takeIf { it.isNotBlank() }
        return BackgroundResultPill(
            label = if (title != null) "$title · $stateTag" else "Subagent · $stateTag",
            targetSubagentId = matched?.id ?: attrId ?: sesId,
            stateTag = stateTag,
        )
    }
    return null
}

internal fun backgroundShellPill(shell: BackgroundShell): BackgroundResultPill =
    BackgroundResultPill(
        label = shell.command.trim().ifBlank { "Shell" },
        shellId = shell.shellId,
        stateTag = shell.status,
    )

internal data class ConversationOutlineItem(
    val messageId: String,
    val title: String,
    val isUser: Boolean,
)

private fun refreshInternalText(text: String): Boolean {
    val trimmed = text.trimStart()
    return trimmed.startsWith("<background-result") ||
        trimmed.startsWith("The server restarted while you were working")
}

internal fun buildConversationOutline(messages: List<ChatMessage>): List<ConversationOutlineItem> =
    messages.mapNotNull { msg ->
        if (msg.isInjectedInstruction) return@mapNotNull null
        val raw = when (msg.type) {
            "user" -> msg.text
            "assistant" -> msg.parts.filterIsInstance<ChatPart.Text>().joinToString("\n") { it.text }
            else -> return@mapNotNull null
        }
        if (refreshInternalText(raw)) return@mapNotNull null
        val line = raw.lineSequence()
            .map { it.trim().trimStart('#', '-', '*', '>', '`', ' ').trim() }
            .firstOrNull { it.isNotBlank() }
            ?: return@mapNotNull null
        ConversationOutlineItem(
            messageId = msg.id,
            title = line.take(80),
            isUser = msg.type == "user",
        )
    }

internal fun buildSessionShareText(title: String?, messages: List<ChatMessage>): String {
    val lines = mutableListOf<String>()
    title?.trim()?.takeIf { it.isNotBlank() }?.let { lines.add("# $it") }
    messages.forEach { msg ->
        when (msg.type) {
            "user" -> {
                if (!refreshInternalText(msg.text)) {
                    val text = msg.text.trim()
                    if (text.isNotEmpty()) lines.add("You: $text")
                }
            }
            "assistant" -> {
                val text = msg.parts.filterIsInstance<ChatPart.Text>().joinToString("\n") { it.text }.trim()
                if (text.isNotEmpty()) lines.add("Assistant: $text")
            }
        }
    }
    return lines.joinToString("\n\n")
}

internal fun localFilePickerMimeTypes(): Array<String> = arrayOf("*/*")

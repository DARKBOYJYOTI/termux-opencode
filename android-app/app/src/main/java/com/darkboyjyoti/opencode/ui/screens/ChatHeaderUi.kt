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
            label = "bg shell",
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
        return BackgroundResultPill(
            label = "subagent",
            targetSubagentId = matched?.id ?: attrId ?: sesId,
            stateTag = stateTag,
        )
    }
    return null
}

internal fun backgroundShellPill(shell: BackgroundShell): BackgroundResultPill =
    BackgroundResultPill(
        label = "bg shell",
        shellId = shell.shellId,
        stateTag = shell.status,
    )

internal fun backgroundPillDisplayLabel(pill: BackgroundResultPill): String {
    val base = when {
        pill.shellId != null || pill.label.startsWith("bg shell", ignoreCase = true) -> "bg shell"
        pill.targetSubagentId != null || pill.label.startsWith("subagent", ignoreCase = true) -> "subagent"
        else -> pill.label
    }
    val state = pill.stateTag.trim()
    return if (state.isNotEmpty() && !base.contains(" · ")) "$base · $state" else base
}

internal data class ConversationOutlineItem(
    val messageId: String,
    val title: String,
    val isUser: Boolean,
    val searchText: String = title,
    val isEarlier: Boolean = false,
)

internal data class ConversationOutlineSearchSection(
    val title: String,
    val items: List<ConversationOutlineItem>,
)

private fun refreshInternalText(text: String): Boolean {
    val trimmed = text.trimStart()
    return trimmed.startsWith("<background-result") ||
        trimmed.startsWith("The server restarted while you were working")
}

private fun conversationOutlineItem(msg: ChatMessage): ConversationOutlineItem? {
    if (msg.isInjectedInstruction) return null
    val raw = when (msg.type) {
        "user" -> msg.text
        "assistant" -> msg.parts.filterIsInstance<ChatPart.Text>().joinToString("\n") { it.text }
        else -> return null
    }
    if (refreshInternalText(raw)) return null
    val line = raw.lineSequence()
        .map { it.trim().trimStart('#', '-', '*', '>', '`', ' ').trim() }
        .firstOrNull { it.isNotBlank() }
        ?: return null
    return ConversationOutlineItem(
        messageId = msg.id,
        title = line.take(80),
        isUser = msg.type == "user",
        searchText = raw,
    )
}

private fun latestCompactionIndex(messages: List<ChatMessage>): Int =
    messages.indexOfLast { it.type == "compaction" }

internal fun buildConversationOutline(
    messages: List<ChatMessage>,
    includeEarlier: Boolean = false,
): List<ConversationOutlineItem> {
    val compactionIndex = latestCompactionIndex(messages)
    val full = messages.mapIndexedNotNull { index, msg ->
        conversationOutlineItem(msg)?.copy(
            isEarlier = compactionIndex >= 0 && index < compactionIndex,
        )
    }
    val newestFirst = full.asReversed()
    return if (includeEarlier) newestFirst else newestFirst.filterNot { it.isEarlier }
}

internal fun conversationOutlineInitialIndex(outline: List<ConversationOutlineItem>): Int = 0

internal fun hasEarlierConversationOutline(messages: List<ChatMessage>): Boolean {
    val compactionIndex = latestCompactionIndex(messages)
    if (compactionIndex <= 0) return false
    return messages.subList(0, compactionIndex).any { conversationOutlineItem(it) != null }
}

internal fun filterConversationOutline(
    outline: List<ConversationOutlineItem>,
    query: String,
): List<ConversationOutlineItem> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return outline
    return outline.filter { item ->
        item.title.contains(trimmed, ignoreCase = true) ||
            item.searchText.contains(trimmed, ignoreCase = true)
    }
}

internal fun searchConversationOutline(
    outline: List<ConversationOutlineItem>,
    query: String,
): List<ConversationOutlineSearchSection> {
    if (query.isBlank()) return emptyList()
    val matches = filterConversationOutline(outline, query)
    if (matches.isEmpty()) return emptyList()
    val current = matches.filterNot { it.isEarlier }
    val earlier = matches.filter { it.isEarlier }
    return buildList {
        if (current.isNotEmpty()) add(ConversationOutlineSearchSection("Current context", current))
        if (earlier.isNotEmpty()) add(ConversationOutlineSearchSection("Earlier", earlier))
    }
}

internal fun conversationOutlineSearchSnippet(
    item: ConversationOutlineItem,
    query: String,
    maxLength: Int = 120,
): String? {
    val trimmedQuery = query.trim()
    if (trimmedQuery.isEmpty() || maxLength <= 0) return null
    if (item.title.contains(trimmedQuery, ignoreCase = true)) return null
    val normalizedText = item.searchText.replace(Regex("\\s+"), " ").trim()
    val normalizedTitle = item.title.replace(Regex("\\s+"), " ").trim()
    val normalizedQuery = trimmedQuery.replace(Regex("\\s+"), " ")
    val matchIndex = normalizedText.indexOf(normalizedQuery, ignoreCase = true)
    if (matchIndex < 0) return null
    val contextBefore = (maxLength - normalizedQuery.length).coerceAtLeast(0) / 2
    val contextAfter = (maxLength - normalizedQuery.length - contextBefore).coerceAtLeast(0)
    var start = (matchIndex - contextBefore).coerceAtLeast(0)
    var end = (matchIndex + normalizedQuery.length + contextAfter).coerceAtMost(normalizedText.length)
    if (start > 0) {
        val nextSpace = normalizedText.indexOf(' ', start)
        if (nextSpace in (start + 1) until matchIndex) start = nextSpace + 1
    }
    if (end < normalizedText.length) {
        val prevSpace = normalizedText.lastIndexOf(' ', end)
        if (prevSpace > matchIndex + normalizedQuery.length) end = prevSpace
    }
    val core = normalizedText.substring(start, end).trim()
    val snippet = buildString {
        if (start > 0) append('…')
        append(core)
        if (end < normalizedText.length) append('…')
    }
    if (snippet == normalizedTitle || snippet == normalizedText) return null
    return snippet
}

internal fun outlineHighlightRanges(text: String, query: String): List<IntRange> {
    val trimmed = query.trim()
    if (trimmed.isEmpty() || text.isEmpty()) return emptyList()
    val ranges = mutableListOf<IntRange>()
    var from = 0
    while (from <= text.length - trimmed.length) {
        val found = text.indexOf(trimmed, from, ignoreCase = true)
        if (found < 0) break
        ranges.add(found until found + trimmed.length)
        from = found + trimmed.length
    }
    return ranges
}

internal const val OUTLINE_OLDER_CONTEXT_HINT = "Scroll down to load older context"

internal fun shouldAutoLoadOlderOutline(
    query: String,
    hasMoreMessages: Boolean,
    isLoadingOlderMessages: Boolean,
    isLoadingMessages: Boolean,
    isScrollInProgress: Boolean,
    lastVisibleItemIndex: Int,
    totalItemsCount: Int,
    olderPageFailed: Boolean = false,
    canScrollForward: Boolean = true,
): Boolean {
    if (query.isNotBlank() || !hasMoreMessages || isLoadingOlderMessages || isLoadingMessages) return false
    if (totalItemsCount <= 0 || lastVisibleItemIndex < 0) return false
    // Failed pages only retry when the user actively scrolls near the end (or taps Retry).
    if (olderPageFailed) return isScrollInProgress && lastVisibleItemIndex >= totalItemsCount - 3
    val threshold = if (isScrollInProgress) 8 else 4
    return !canScrollForward || lastVisibleItemIndex >= totalItemsCount - threshold
}

internal fun resolveConversationOutlineTarget(
    messages: List<ChatMessage>,
    targetId: String,
): String? {
    val index = messages.indexOfFirst { it.id == targetId }
    if (index < 0) return null
    if (messages[index].type != "assistant") return targetId
    var start = index
    while (start > 0 && messages[start - 1].type == "assistant") start--
    return messages[start].id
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

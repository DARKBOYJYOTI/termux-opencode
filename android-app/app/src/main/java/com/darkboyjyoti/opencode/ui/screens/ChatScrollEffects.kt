package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import com.darkboyjyoti.opencode.data.ChatMessage
import com.darkboyjyoti.opencode.data.ChatPart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

internal fun shouldHandlePromptSubmit(incomingNonce: Int, lastHandledNonce: Int): Boolean =
    incomingNonce > lastHandledNonce

/**
 * Chat selection focuses a [androidx.compose.foundation.text.selection.SelectionContainer], whose
 * FocusableNode would otherwise scroll the whole selected message into view. Keep selection
 * anchored where the user long-pressed; outline jumps and user scrolling still use LazyListState.
 */
@OptIn(ExperimentalFoundationApi::class)
internal object ChatListBringIntoViewSpec : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = 0f
}

internal const val SEND_IME_WAIT_TIMEOUT_MS = 650L
internal const val SEND_IME_SETTLE_FRAMES = 2

internal enum class SendScrollDecision { WAIT_IME, SETTLE_FRAMES, ANIMATE }

// Sequential send choreography: let the keyboard and composer finish moving first,
// then let the resting viewport settle for two frames before scrolling the prompt once.
internal fun sendScrollDecision(
    imeBottomPx: Int,
    elapsedMs: Long,
    zeroImeSettleFrames: Int,
): SendScrollDecision = when {
    imeBottomPx > 0 && elapsedMs < SEND_IME_WAIT_TIMEOUT_MS -> SendScrollDecision.WAIT_IME
    imeBottomPx == 0 && zeroImeSettleFrames < SEND_IME_SETTLE_FRAMES -> SendScrollDecision.SETTLE_FRAMES
    else -> SendScrollDecision.ANIMATE
}

internal fun ChatPart.ToolCall.isSubagentToolCall(): Boolean {
    if (!childSessionId.isNullOrBlank()) return true
    val lower = name.trim().lowercase()
    return lower == "task" || lower == "agent" || lower == "subagent" || "subagent" in lower
}

internal fun filterSubagentToolParts(parts: List<ChatPart>): List<ChatPart> =
    parts.filterNot { it is ChatPart.ToolCall && it.isSubagentToolCall() }

internal fun hideSubagentToolActivity(msg: ChatMessage): ChatMessage? {
    if (msg.type != "assistant" || msg.parts.none { it is ChatPart.ToolCall && it.isSubagentToolCall() }) return msg
    val parts = filterSubagentToolParts(msg.parts)
    if (parts.isEmpty() && msg.parts.isNotEmpty() &&
        msg.errorText.isNullOrBlank() && msg.warningText.isNullOrBlank()) return null
    return msg.copy(parts = parts)
}

// Normalize display copies only. A late authoritative update can still replace an unknown result.
internal fun reconcileToolActivity(messages: List<ChatMessage>, busy: Boolean): List<ChatMessage> {
    val latest = if (busy) messages.indexOfLast { it.type == "assistant" || it.type == "user" } else -1
    var result: MutableList<ChatMessage>? = null
    messages.forEachIndexed { index, message ->
        if (message.type != "assistant" || (index == latest && message.completedMs <= 0 && message.errorText.isNullOrBlank())) {
            return@forEachIndexed
        }
        if (!message.isStreaming && message.parts.none {
                it is ChatPart.ToolCall && (it.status == "running" || it.status == "streaming")
            }) return@forEachIndexed
        val parts = message.parts.map { part ->
            if (part is ChatPart.ToolCall && (part.status == "running" || part.status == "streaming") &&
                part.backgroundShell == null) {
                part.copy(status = if (!part.error.isNullOrBlank()) "error" else "unknown")
            } else part
        }
        if (result == null) result = messages.toMutableList()
        result!![index] = message.copy(parts = parts, isStreaming = false)
    }
    return result ?: messages
}

internal fun mergeDisplayMessagesWithLiveStream(
    baseMessages: List<ChatMessage>,
    hasLiveItem: Boolean,
    liveMergedIntoLast: Boolean,
    liveAgent: String,
    resolvedModelLabel: String?,
    pacedStreamingReasoning: String,
    pacedStreamingText: String,
    isCurrentSessionBusy: Boolean,
): List<ChatMessage> {
    if (!isCurrentSessionBusy && !hasLiveItem) return reconcileToolActivity(baseMessages, false)
    if (!liveMergedIntoLast) {
        if (!hasLiveItem) return baseMessages
        val liveParts = buildList {
            if (pacedStreamingReasoning.isNotEmpty()) add(ChatPart.Reasoning(pacedStreamingReasoning))
            if (pacedStreamingText.isNotEmpty()) add(ChatPart.Text(pacedStreamingText))
        }
        return baseMessages + ChatMessage(
            id = "active_assistant_turn",
            type = "assistant",
            agent = liveAgent,
            modelId = resolvedModelLabel,
            parts = liveParts,
            isStreaming = true,
        )
    }
    val last = baseMessages.last()
    val persistedReas = last.parts.filterIsInstance<ChatPart.Reasoning>().joinToString("") { it.text }.trim()
    val persistedTxt = last.parts.filterIsInstance<ChatPart.Text>().joinToString("") { it.text }.trim()
    val mergedParts = last.parts.toMutableList()

    val liveReasTrim = pacedStreamingReasoning.trim()
    if (liveReasTrim.isNotEmpty() && persistedReas != liveReasTrim && !persistedReas.contains(liveReasTrim)) {
        val lastReasIdx = mergedParts.indexOfLast { it is ChatPart.Reasoning }
        val lastToolIdx = mergedParts.indexOfLast { it is ChatPart.ToolCall }
        val lastTxtIdxCheck = mergedParts.indexOfLast { it is ChatPart.Text }
        val lastReasText = (mergedParts.getOrNull(lastReasIdx) as? ChatPart.Reasoning)?.text?.trim().orEmpty()
        if (
            lastReasIdx >= 0 &&
            lastReasIdx > lastToolIdx &&
            lastReasIdx > lastTxtIdxCheck &&
            lastReasText.isNotEmpty() &&
            liveReasTrim.startsWith(lastReasText)
        ) {
            mergedParts[lastReasIdx] = ChatPart.Reasoning(pacedStreamingReasoning)
        } else {
            val unsavedReas = if (persistedReas.isNotEmpty() && liveReasTrim.startsWith(persistedReas)) {
                liveReasTrim.removePrefix(persistedReas).trimStart()
            } else {
                pacedStreamingReasoning
            }
            if (unsavedReas.isNotBlank()) {
                mergedParts.add(ChatPart.Reasoning(unsavedReas))
            }
        }
    }

    val liveTxtTrim = pacedStreamingText.trim()
    if (liveTxtTrim.isNotEmpty() && persistedTxt != liveTxtTrim && !persistedTxt.contains(liveTxtTrim)) {
        val lastTxtIdx = mergedParts.indexOfLast { it is ChatPart.Text }
        val lastToolIdx = mergedParts.indexOfLast { it is ChatPart.ToolCall }
        val lastTxtText = (mergedParts.getOrNull(lastTxtIdx) as? ChatPart.Text)?.text?.trim().orEmpty()
        if (
            lastTxtIdx >= 0 &&
            lastTxtIdx > lastToolIdx &&
            lastTxtText.isNotEmpty() &&
            liveTxtTrim.startsWith(lastTxtText)
        ) {
            mergedParts[lastTxtIdx] = ChatPart.Text(pacedStreamingText)
        } else {
            val unsavedTxt = if (persistedTxt.isNotEmpty() && liveTxtTrim.startsWith(persistedTxt)) {
                liveTxtTrim.removePrefix(persistedTxt).trimStart()
            } else {
                pacedStreamingText
            }
            if (unsavedTxt.isNotBlank()) {
                mergedParts.add(ChatPart.Text(unsavedTxt))
            }
        }
    }

    return baseMessages.dropLast(1) + last.copy(
        parts = mergedParts,
        isStreaming = isCurrentSessionBusy,
    )
}

internal fun computeAutoFollowAction(info: LazyListLayoutInfo): Int {
    val total = info.totalItemsCount
    if (total <= 1) return 0
    val sentinelIdx = (total - 2).coerceAtLeast(0)
    val contentEnd = info.viewportEndOffset - info.afterContentPadding
    val sv = info.visibleItemsInfo.find { it.index == sentinelIdx }
    if (sv != null) {
        return ((sv.offset + sv.size) - contentEnd).coerceAtLeast(0)
    }
    val lastVis = info.visibleItemsInfo.lastOrNull() ?: return 0
    if (lastVis.index >= sentinelIdx) return 0
    if (lastVis.index != sentinelIdx - 1) return -1
    val rem = (lastVis.offset + lastVis.size) - contentEnd
    val maxSmoothDelta = info.viewportSize.height.coerceAtLeast(1)
    return when {
        rem in 3..maxSmoothDelta -> rem
        rem > maxSmoothDelta -> -1
        else -> 0
    }
}

internal fun lazyListAtContentEnd(info: LazyListLayoutInfo): Boolean {
    val total = info.totalItemsCount
    if (total <= 0) return true
    val last = info.visibleItemsInfo.firstOrNull { it.index == total - 1 } ?: return false
    val contentEnd = info.viewportEndOffset - info.afterContentPadding
    return contentEndReached(last.offset + last.size, contentEnd)
}

internal fun computeEndFollowAction(info: LazyListLayoutInfo): Int {
    val total = info.totalItemsCount
    if (total <= 0) return 0
    val last = info.visibleItemsInfo.firstOrNull { it.index == total - 1 } ?: return -1
    val contentEnd = info.viewportEndOffset - info.afterContentPadding
    return ((last.offset + last.size) - contentEnd).coerceAtLeast(0)
}

// Zero-jitter bottom scroll targeting the 1.dp chat_bottom_anchor (index = total - 2),
// stopping cleanly at the end of real message content (never scrolling into empty canvas space).
internal suspend fun scrollToAbsoluteBottom(
    listState: LazyListState,
    animate: Boolean = false,
) {
    var info = listState.layoutInfo
    if (info.totalItemsCount <= 1) {
        withTimeoutOrNull(250) {
            snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > 1 }
        }
        info = listState.layoutInfo
    }
    val total = info.totalItemsCount
    if (total <= 1) return
    val sentinelIdx = (total - 2).coerceAtLeast(0)
    val contentEnd = info.viewportEndOffset - info.afterContentPadding
    val sentinelVisible = info.visibleItemsInfo.find { it.index == sentinelIdx }
    if (sentinelVisible != null) {
        val remainingPx = (sentinelVisible.offset + sentinelVisible.size) - contentEnd
        if (remainingPx > 2) {
            if (animate) listState.animateScrollBy(remainingPx.toFloat())
            else listState.scrollBy(remainingPx.toFloat())
        }
        return
    }
    if (animate) {
        listState.animateScrollToItem(sentinelIdx, scrollOffset = 0)
    } else {
        listState.scrollToItem(sentinelIdx, scrollOffset = 0)
    }
    withFrameNanos { }
    val after = listState.layoutInfo
    val sv = after.visibleItemsInfo.find { it.index == sentinelIdx }
    if (sv != null) {
        val rem = (sv.offset + sv.size) - (after.viewportEndOffset - after.afterContentPadding)
        if (rem > 2) listState.scrollBy(rem.toFloat())
    }
}

@Composable
internal fun ChatAutoFollowEffects(
    sessionId: String?,
    listState: LazyListState,
    autoFollowEnabled: Boolean,
    hasLiveItem: Boolean,
    isWaitingImeCloseForSend: Boolean,
    isStrictlyAtContentBottom: Boolean,
    onTurnSettled: () -> Unit = {},
) {
    val latestAtBottom by rememberUpdatedState(isStrictlyAtContentBottom)
    val latestOnTurnSettled by rememberUpdatedState(onTurnSettled)

    // Smart ChatGPT/Claude-style reactive auto-scroll: observes layoutInfo directly so EVERY
    // bottom growth (streaming text, thinking steps, tool calls, expanded tool list, multi-row
    // tool refreshes, footer) follows smoothly until the user drags upward to pause.
    LaunchedEffect(sessionId, autoFollowEnabled, isWaitingImeCloseForSend) {
        if (!autoFollowEnabled || isWaitingImeCloseForSend) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo to listState.isScrollInProgress }
            .collect { (_, scrolling) ->
                if (
                    autoFollowEnabled &&
                    !isWaitingImeCloseForSend &&
                    !scrolling
                ) {
                    var attempts = 0
                    while (
                        attempts < 8 &&
                        autoFollowEnabled &&
                        !isWaitingImeCloseForSend &&
                        !listState.isScrollInProgress
                    ) {
                        attempts++
                        val deltaOrAction = computeAutoFollowAction(listState.layoutInfo)
                        if (deltaOrAction == -1) {
                            scrollToAbsoluteBottom(listState, animate = false)
                        } else if (deltaOrAction > 2) {
                            if (listState.scrollBy(deltaOrAction.toFloat()) <= 0f) break
                        } else {
                            break
                        }
                    }
                }
            }
    }

    // Trailing settle when a live turn finishes (hasLiveItem: true -> false) so the final
    // tool output or AssistantFooter arriving on the last refresh is never left cut off.
    var wasLiveForAutoFollow by remember(sessionId) { mutableStateOf(false) }
    LaunchedEffect(hasLiveItem, autoFollowEnabled, isWaitingImeCloseForSend) {
        if (hasLiveItem) {
            wasLiveForAutoFollow = true
        } else if (wasLiveForAutoFollow) {
            wasLiveForAutoFollow = false
            if (autoFollowEnabled && !isWaitingImeCloseForSend) {
                withFrameNanos { }
                delay(60L)
                withFrameNanos { }
                if (autoFollowEnabled && !listState.isScrollInProgress && !latestAtBottom) {
                    scrollToAbsoluteBottom(listState, animate = true)
                }
                delay(240L)
                withFrameNanos { }
                if (autoFollowEnabled && !listState.isScrollInProgress && !latestAtBottom) {
                    scrollToAbsoluteBottom(listState, animate = true)
                }
            }
            latestOnTurnSettled()
        }
    }
}

package com.darkboyjyoti.opencode.ui.screens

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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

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
) {
    val latestAtBottom by rememberUpdatedState(isStrictlyAtContentBottom)

    // Smart ChatGPT/Claude-style reactive auto-scroll: observes layoutInfo directly so EVERY
    // bottom growth (streaming text, thinking steps, tool calls, expanded tool list, multi-row
    // tool refreshes, footer) follows smoothly until the user drags upward to pause.
    LaunchedEffect(autoFollowEnabled, hasLiveItem, isWaitingImeCloseForSend) {
        if (!autoFollowEnabled || !hasLiveItem || isWaitingImeCloseForSend) return@LaunchedEffect
        snapshotFlow { computeAutoFollowAction(listState.layoutInfo) }
            .collect { deltaOrAction ->
                if (
                    autoFollowEnabled &&
                    hasLiveItem &&
                    !isWaitingImeCloseForSend &&
                    !listState.isScrollInProgress
                ) {
                    if (deltaOrAction == -1) {
                        scrollToAbsoluteBottom(listState, animate = false)
                    } else if (deltaOrAction > 2) {
                        listState.scrollBy(deltaOrAction.toFloat())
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
        }
    }
}

package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal data class ChatBookmark(val index: Int, val offset: Int, val key: String?, val bottom: Boolean) {
    fun resolve(keys: List<String>): Pair<Int, Int>? {
        if (bottom || keys.isEmpty()) return null
        val found = keys.indexOf(key)
        return (if (found >= 0) found else index.coerceIn(keys.indices)) to offset.coerceAtLeast(0)
    }
}

internal fun LazyListState.bookmark(): ChatBookmark? {
    val info = layoutInfo
    val first = info.visibleItemsInfo.firstOrNull { it.index == firstVisibleItemIndex } ?: return null
    val anchor = info.visibleItemsInfo.firstOrNull { it.key == "chat_bottom_anchor" }
    val bottom = anchor != null && contentEndReached(
        anchor.offset + anchor.size, info.viewportEndOffset - info.afterContentPadding,
    )
    return ChatBookmark(firstVisibleItemIndex, firstVisibleItemScrollOffset, first.key as? String, bottom)
}

internal fun restoreReady(dock: Int, base: Int, padding: Int, measured: Int, expected: Int) =
    dock > 0 && padding == dock + base && measured == expected && measured >= 2

internal fun outlineFooterVisible(query: String, more: Boolean, loading: Boolean) =
    query.isBlank() && (more || loading)

internal fun outlineListLoadingVisible(query: String, loading: Boolean) =
    query.isBlank() && loading

internal data class SessionRestoreTarget(val serverId: String, val sessionId: String)

internal fun shouldRestoreSavedSession(
    pending: SessionRestoreTarget?,
    activeServerId: String,
    hasCurrentSession: Boolean,
    onChatScreen: Boolean,
): Boolean =
    pending != null &&
        !hasCurrentSession &&
        onChatScreen &&
        pending.serverId == activeServerId &&
        pending.sessionId.isNotBlank()

internal class ChatMenuState {
    var expanded by mutableStateOf(false)
        private set
    private var pending: (() -> Unit)? = null

    fun open() {
        pending = null
        expanded = true
    }

    fun dismiss(action: (() -> Unit)? = null) {
        if (!expanded) return
        pending = action
        expanded = false
    }

    fun exited() {
        val action = pending
        pending = null
        if (!expanded) action?.invoke()
    }
}

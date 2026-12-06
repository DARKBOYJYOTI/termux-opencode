package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.darkboyjyoti.opencode.data.SessionInfo
import com.darkboyjyoti.opencode.ui.AppScreen
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel

@Composable
fun SessionsScreen(
    state: AppUiState,
    vm: MainViewModel,
) {
    val colors = MaterialTheme.colorScheme
    var searchQuery by remember { mutableStateOf("") }
    var menuSessionId by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<SessionInfo?>(null) }

    val pinnedIds = state.settings.pinnedSessionIds
    val filtered = remember(searchQuery, state.sessions) {
        if (searchQuery.isBlank()) state.sessions
        else state.sessions.filter {
            (it.title ?: it.id).contains(searchQuery, ignoreCase = true) ||
                it.id.contains(searchQuery, ignoreCase = true)
        }
    }
    val pinnedList = remember(filtered, pinnedIds) { filtered.filter { it.id in pinnedIds } }
    val recentList = remember(filtered, pinnedIds) { filtered.filter { it.id !in pinnedIds } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CircularChromeButton(onClick = { vm.navigate(AppScreen.CHAT) }) {
                Icon(Icons.Rounded.ArrowBack, "Back", tint = colors.onSurface, modifier = Modifier.size(20.dp))
            }
            Text(
                text = "All Sessions (${state.sessions.size})",
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackground,
            )
            val canNew = !state.isBlankChat
            CircularChromeButton(
                onClick = { if (canNew) vm.startFreshBlankChat() },
                enabled = canNew,
            ) {
                Icon(
                    Icons.Rounded.EditNote,
                    "New Chat",
                    tint = if (canNew) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(21.dp),
                )
            }
        }

        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.height(14.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search sessions...", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.onSurfaceVariant) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = if (searchQuery.isBlank()) {
                        "${state.sessions.size} total · ${pinnedList.size} pinned · Long-press for Pin / Rename / Delete"
                    } else {
                        "Showing ${filtered.size} of ${state.sessions.size} sessions"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (state.sessions.isEmpty()) "No sessions yet" else "No matching sessions",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (pinnedList.isNotEmpty()) {
                            item(key = "all_hdr_pinned") {
                                Text(
                                    text = "Pinned (${pinnedList.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.primary,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp),
                                )
                            }
                            items(pinnedList, key = { "all_pin_${it.id}" }) { session ->
                                Surface(
                                    color = colors.surfaceVariant,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
                                ) {
                                    SessionDrawerRow(
                                        session = session,
                                        selected = session.id == state.currentSession?.id,
                                        active = session.id in state.activeSessionIds,
                                        pinned = true,
                                        menuExpanded = menuSessionId == session.id,
                                        onSelect = { vm.selectSession(session, fromAllSessions = true) },
                                        onLongClick = { menuSessionId = session.id },
                                        onDismissMenu = { menuSessionId = null },
                                        onTogglePin = {
                                            menuSessionId = null
                                            vm.togglePinSession(session.id)
                                        },
                                        onRename = {
                                            menuSessionId = null
                                            renameTarget = session
                                        },
                                        onDelete = {
                                            menuSessionId = null
                                            vm.deleteSession(session.id)
                                        },
                                    )
                                }
                            }
                        }

                        if (recentList.isNotEmpty()) {
                            item(key = "all_hdr_recent") {
                                Text(
                                    text = "All Chats (${recentList.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp, start = 4.dp),
                                )
                            }
                            items(recentList, key = { "all_${it.id}" }) { session ->
                                Surface(
                                    color = colors.surfaceVariant,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
                                ) {
                                    SessionDrawerRow(
                                        session = session,
                                        selected = session.id == state.currentSession?.id,
                                        active = session.id in state.activeSessionIds,
                                        pinned = false,
                                        menuExpanded = menuSessionId == session.id,
                                        onSelect = { vm.selectSession(session, fromAllSessions = true) },
                                        onLongClick = { menuSessionId = session.id },
                                        onDismissMenu = { menuSessionId = null },
                                        onTogglePin = {
                                            menuSessionId = null
                                            vm.togglePinSession(session.id)
                                        },
                                        onRename = {
                                            menuSessionId = null
                                            renameTarget = session
                                        },
                                        onDelete = {
                                            menuSessionId = null
                                            vm.deleteSession(session.id)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        var newTitle by remember(target.id) { mutableStateOf(target.title.orEmpty()) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = colors.surfaceVariant,
            title = { Text("Rename Chat") },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    label = { Text("Chat title") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.renameSession(target.id, newTitle)
                        renameTarget = null
                    },
                    enabled = newTitle.isNotBlank(),
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            },
        )
    }
}

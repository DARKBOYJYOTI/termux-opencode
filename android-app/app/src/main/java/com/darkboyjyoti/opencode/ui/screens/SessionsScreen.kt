package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FolderOpen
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.darkboyjyoti.opencode.data.SessionInfo
import com.darkboyjyoti.opencode.ui.AppScreen
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel

@Composable
fun SessionsScreen(
    state: AppUiState,
    vm: MainViewModel,
    listState: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    expandedFolders: Set<String>? = null,
    onExpandedFoldersChange: ((Set<String>) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    var localSearchQuery by remember { mutableStateOf(searchQuery) }
    val effectiveSearchQuery = if (onExpandedFoldersChange != null) searchQuery else localSearchQuery
    val updateSearch: (String) -> Unit = {
        localSearchQuery = it
        onSearchQueryChange(it)
    }
    var menuSessionId by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<SessionInfo?>(null) }
    val activeDirNorm = state.activeWorkingDir.trim().trimEnd('/', '\\').lowercase()
    var localExpandedFolders by remember(activeDirNorm) {
        mutableStateOf(if (activeDirNorm.isNotBlank()) setOf(activeDirNorm) else emptySet())
    }
    val currentExpandedFolders = expandedFolders ?: localExpandedFolders
    val updateExpandedFolders: (Set<String>) -> Unit = { next ->
        localExpandedFolders = next
        onExpandedFoldersChange?.invoke(next)
    }

    val projectById = remember(state.projects) {
        state.projects.associateBy { it.id }
    }
    fun folderLabelFor(session: SessionInfo): Pair<String, String?> {
        val proj = session.projectID?.let { projectById[it] }
        val dir = session.location?.directory?.takeIf { it.isNotBlank() }
            ?: proj?.canonical?.takeIf { it.isNotBlank() }
            ?: proj?.worktree?.takeIf { it.isNotBlank() }
        val name = proj?.name?.takeIf { it.isNotBlank() }
            ?: dir?.trimEnd('/', '\\')?.substringAfterLast('/')?.substringAfterLast('\\')?.takeIf { it.isNotBlank() }
            ?: "General"
        return name to dir
    }

    val pinnedIds = state.settings.pinnedSessionIds
    val filtered = remember(effectiveSearchQuery, state.sessions, projectById) {
        if (effectiveSearchQuery.isBlank()) state.sessions
        else state.sessions.filter { s ->
            val (fName, fDir) = folderLabelFor(s)
            val raw = s.title ?: s.id
            val parsed = parseForkedSessionTitle(raw)
            raw.contains(effectiveSearchQuery, ignoreCase = true) ||
                (parsed.forkBadge?.contains(effectiveSearchQuery, ignoreCase = true) == true) ||
                s.id.contains(effectiveSearchQuery, ignoreCase = true) ||
                fName.contains(effectiveSearchQuery, ignoreCase = true) ||
                (fDir?.contains(effectiveSearchQuery, ignoreCase = true) == true)
        }
    }
    val pinnedList = remember(filtered, pinnedIds) { buildSessionTree(filtered.filter { it.id in pinnedIds }) }
    val groupedFolders = remember(filtered, pinnedIds, projectById, activeDirNorm) {
        filtered.filter { it.id !in pinnedIds }
            .groupBy { folderLabelFor(it) }
            .toList()
            .sortedWith(
                compareByDescending<Pair<Pair<String, String?>, List<SessionInfo>>> { (key, _) ->
                    val normDir = key.second?.trim()?.trimEnd('/', '\\')?.lowercase().orEmpty()
                    activeDirNorm.isNotBlank() && normDir == activeDirNorm
                }.thenByDescending { (_, list) ->
                    list.maxOfOrNull { it.time.updated } ?: 0.0
                }
            )
    }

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
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = colors.onSurface, modifier = Modifier.size(20.dp))
            }
            Text(
                text = "All Sessions (${state.sessions.size})",
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackground,
            )
            CircularChromeButton(
                onClick = { vm.openFolderPicker() },
            ) {
                Icon(
                    Icons.Rounded.FolderOpen,
                    "Open Workspace",
                    tint = colors.onSurface,
                    modifier = Modifier.size(20.dp),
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
                    value = effectiveSearchQuery,
                    onValueChange = updateSearch,
                    placeholder = { Text("Search sessions or workspaces...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.onSurfaceVariant) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = if (effectiveSearchQuery.isBlank()) {
                        "${state.sessions.size} sessions · ${groupedFolders.size} workspace${if (groupedFolders.size == 1) "" else "s"} · Tap new chat on a workspace"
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
                        state = listState,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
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
                            items(pinnedList, key = { "all_pin_${it.session.id}" }) { node ->
                                val session = node.session
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (node.depth > 0) {
                                        TreeConnectorCanvas(
                                            depth = node.depth,
                                            isLastSibling = node.isLastSibling,
                                            ancestorHasNext = node.ancestorHasNext,
                                            lineColor = colors.onSurfaceVariant.copy(alpha = 0.35f),
                                        )
                                    }
                                    Surface(
                                        color = colors.surfaceVariant,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
                                    ) {
                                        SessionDrawerRow(
                                            session = session,
                                            selected = session.id == state.currentSession?.id,
                                            active = (session.id in state.activeSessionIds) || (session.id == state.currentSession?.id && state.isCurrentSessionBusy),
                                            pinned = true,
                                            showChatIcon = true,
                                            showRelativeTime = true,
                                            showTreeLinesInsideRow = false,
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

                        groupedFolders
                            .sortedByDescending { (pair, _) ->
                                val k = (pair.second ?: pair.first).trim().trimEnd('/', '\\').lowercase()
                                if (activeDirNorm.isNotBlank() && k == activeDirNorm) 1 else 0
                            }
                            .forEach { (folderPair, folderSessions) ->
                            val (folderName, folderDir) = folderPair
                            val folderKey = (folderDir ?: folderName).trim().trimEnd('/', '\\').lowercase()
                            val isCollapsed = effectiveSearchQuery.isBlank() && folderKey !in currentExpandedFolders

                            item(key = "folder_hdr_$folderKey") {
                                Surface(
                                    color = if (activeDirNorm.isNotBlank() && folderKey == activeDirNorm) {
                                        colors.primaryContainer.copy(alpha = 0.65f)
                                    } else {
                                        colors.secondaryContainer.copy(alpha = 0.65f)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            updateExpandedFolders(
                                                if (folderKey in currentExpandedFolders) {
                                                    currentExpandedFolders - folderKey
                                                } else {
                                                    currentExpandedFolders + folderKey
                                                }
                                            )
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        val chevronDeg by androidx.compose.animation.core.animateFloatAsState(
                                            targetValue = if (isCollapsed) 0f else 90f,
                                            animationSpec = androidx.compose.animation.core.tween(200),
                                            label = "folder_chev_$folderKey",
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = null,
                                            tint = colors.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .rotate(chevronDeg),
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.FolderOpen,
                                            contentDescription = null,
                                            tint = colors.primary,
                                            modifier = Modifier.size(17.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "$folderName (${folderSessions.size})",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (!folderDir.isNullOrBlank()) {
                                                Text(
                                                    text = folderDir,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        if (!folderDir.isNullOrBlank()) {
                                            Surface(
                                                color = colors.surfaceVariant,
                                                shape = CircleShape,
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .border(1.dp, colors.outline, CircleShape)
                                                    .clip(CircleShape)
                                                    .clickable { vm.startNewChatInFolder(folderDir) },
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.EditNote,
                                                        contentDescription = "New chat in $folderName",
                                                        tint = colors.onSurface,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item(key = "folder_body_$folderKey") {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = !isCollapsed,
                                    enter = androidx.compose.animation.expandVertically(
                                        animationSpec = androidx.compose.animation.core.tween(220),
                                    ) + androidx.compose.animation.fadeIn(
                                        animationSpec = androidx.compose.animation.core.tween(180),
                                    ),
                                    exit = androidx.compose.animation.shrinkVertically(
                                        animationSpec = androidx.compose.animation.core.tween(180),
                                    ) + androidx.compose.animation.fadeOut(
                                        animationSpec = androidx.compose.animation.core.tween(140),
                                    ),
                                ) {
                                    val folderTree = remember(folderSessions) { buildSessionTree(folderSessions) }
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 8.dp),
                                    ) {
                                        folderTree.forEach { node ->
                                            val session = node.session
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(IntrinsicSize.Min),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                if (node.depth > 0) {
                                                    TreeConnectorCanvas(
                                                        depth = node.depth,
                                                        isLastSibling = node.isLastSibling,
                                                        ancestorHasNext = node.ancestorHasNext,
                                                        lineColor = colors.onSurfaceVariant.copy(alpha = 0.35f),
                                                    )
                                                }
                                                Surface(
                                                    color = colors.surfaceVariant,
                                                    shape = RoundedCornerShape(14.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
                                                ) {
                                                    SessionDrawerRow(
                                                        session = session,
                                                        selected = session.id == state.currentSession?.id,
                                                        active = (session.id in state.activeSessionIds) || (session.id == state.currentSession?.id && state.isCurrentSessionBusy),
                                                        pinned = false,
                                                        showChatIcon = true,
                                                        showRelativeTime = true,
                                                        showTreeLinesInsideRow = false,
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
                }
            }
        }
    }

    renameTarget?.let { target ->
        var newTitle by remember(target.id) { mutableStateOf(target.title.orEmpty()) }
        AlertDialog(
            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(28.dp)),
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
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } },
        )
    }
}

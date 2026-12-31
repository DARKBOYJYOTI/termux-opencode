package com.darkboyjyoti.opencode.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.RadioButton
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DriveFolderUpload
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.darkboyjyoti.opencode.data.PermissionRequest
import com.darkboyjyoti.opencode.data.SessionInfo
import com.darkboyjyoti.opencode.ui.AppScreen
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.PluginEntry
import com.darkboyjyoti.opencode.ui.UploadConflictPolicy
import com.darkboyjyoti.opencode.ui.UploadKind
import com.darkboyjyoti.opencode.ui.isWindowsUploadPath
import com.darkboyjyoti.opencode.ui.joinUploadPath
import com.darkboyjyoti.opencode.ui.uploadFileCountLabel
import com.darkboyjyoti.opencode.ui.uploadFileNamesPreview
import com.darkboyjyoti.opencode.ui.uploadFolderSummary
import com.darkboyjyoti.opencode.ui.theme.AmberWarn
import com.darkboyjyoti.opencode.ui.theme.agentAccentColor
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily
import com.darkboyjyoti.opencode.ui.theme.claudeSwitchColors

internal enum class DrawerListSection { PINNED, FOLDER, RECENT }

internal fun resolveDrawerListSection(
    hasPinned: Boolean,
    activeDirBlank: Boolean,
    hasOtherFolders: Boolean,
    firstVisibleKey: String?,
    otherHeaderPassed: Boolean,
): DrawerListSection {
    val folderOrRecent = if (activeDirBlank) DrawerListSection.RECENT else DrawerListSection.FOLDER
    if (!hasPinned && firstVisibleKey == null) return folderOrRecent
    if (hasPinned && (firstVisibleKey == null || firstVisibleKey.startsWith("pin_"))) {
        return DrawerListSection.PINNED
    }
    if (firstVisibleKey == "folder_section_header" || firstVisibleKey == "pinned_section_divider") return folderOrRecent
    if (hasOtherFolders && (otherHeaderPassed || firstVisibleKey?.startsWith("oth_") == true)) {
        return DrawerListSection.RECENT
    }
    return folderOrRecent
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SessionDrawerContent(
    state: AppUiState,
    vm: MainViewModel,
    onCloseDrawer: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var showSearchPage by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var menuSessionId by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<SessionInfo?>(null) }

    BackHandler(enabled = showSearchPage) {
        showSearchPage = false
        query = ""
    }

    val pinnedIds = state.settings.pinnedSessionIds
    // Only show top-level user chats in the sidebar; child subagent sessions (parentID != null)
    // remain accessible nested inside their parent chat thread.
    val topLevelSessions = remember(state.sessions) {
        state.sessions.filter { it.parentID.isNullOrBlank() }
    }
    val searchFiltered = remember(query, topLevelSessions) {
        if (query.isBlank()) topLevelSessions
        else topLevelSessions.filter { s ->
            val raw = s.title ?: s.id
            val parsed = parseForkedSessionTitle(raw)
            raw.contains(query, ignoreCase = true) ||
                (parsed.forkBadge?.contains(query, ignoreCase = true) == true)
        }
    }
    val searchTree = remember(searchFiltered) { buildSessionTree(searchFiltered) }
    val pinnedSessions = remember(topLevelSessions, pinnedIds) { topLevelSessions.filter { it.id in pinnedIds } }
    val pinnedTree = remember(pinnedSessions) { buildSessionTree(pinnedSessions) }
    val recentSessions = remember(topLevelSessions, pinnedIds) { topLevelSessions.filter { it.id !in pinnedIds } }

    ModalDrawerSheet(
        drawerContainerColor = colors.surface,
        modifier = Modifier.fillMaxSize(),
    ) {
        if (showSearchPage) {
            val searchFocusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(120)
                runCatching { searchFocusRequester.requestFocus() }
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (query.isBlank()) "Recent" else "Results (${searchFiltered.size})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                )

                if (searchFiltered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No matching sessions",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(searchTree, key = { "search_${it.session.id}" }) { node ->
                            val session = node.session
                            SessionDrawerRow(
                                session = session,
                                selected = session.id == state.currentSession?.id && state.screen == AppScreen.CHAT,
                                active = (session.id in state.activeSessionIds) || (session.id == state.currentSession?.id && state.isCurrentSessionBusy),
                                pinned = session.id in pinnedIds,
                                showChatIcon = true,
                                showRelativeTime = true,
                                treeDepth = node.depth,
                                treeIsLastSibling = node.isLastSibling,
                                treeAncestorHasNext = node.ancestorHasNext,
                                menuExpanded = menuSessionId == session.id,
                                onSelect = {
                                    vm.selectSession(session)
                                    showSearchPage = false
                                    query = ""
                                    onCloseDrawer()
                                },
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

                // Gemini-style bottom floating Search pill + circular Close (X) button returning to Sidebar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search", color = colors.onSurfaceVariant, maxLines = 1) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.onSurfaceVariant) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(searchFocusRequester),
                    )
                    Surface(
                        color = colors.surfaceVariant,
                        shape = CircleShape,
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .size(50.dp)
                            .border(1.dp, colors.outline, CircleShape)
                            .clip(CircleShape)
                            .clickable {
                                showSearchPage = false
                                query = ""
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Close, "Close search", tint = colors.onSurface, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Gemini-style Top Bar: OpenCode on left, Search (🔍) + Close (✕) on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "OpenCode",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                        )
                        state.serverInfo?.version?.takeIf { it.isNotBlank() }?.let { ver ->
                            Text(
                                text = "(v$ver)",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 5.dp),
                            )
                        }
                    }
                    val (statusDotColor, statusLabel) = when (state.connection) {
                        com.darkboyjyoti.opencode.ui.ConnectionState.CONNECTED -> EmeraldOk to "Connected"
                        com.darkboyjyoti.opencode.ui.ConnectionState.CONNECTING -> AmberWarn to "Connecting..."
                        com.darkboyjyoti.opencode.ui.ConnectionState.DISCONNECTED -> CoralError to "Disconnected"
                    }
                    Row(
                        modifier = Modifier.padding(start = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(statusDotColor)
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusDotColor,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable { showSearchPage = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Search, "Search chats", tint = colors.onSurface, modifier = Modifier.size(23.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onCloseDrawer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Close, "Close menu", tint = colors.onSurface, modifier = Modifier.size(23.dp))
                    }
                }
            }

            val activeDir = state.activeWorkingDir.ifBlank { state.settings.workingDirectory }
            val folderDisplay = activeDir.trimEnd('/').substringAfterLast('/').ifBlank { activeDir }

            val projectById = remember(state.projects) { state.projects.associateBy { it.id } }
            val normActiveDir = activeDir.trim().trimEnd('/', '\\')
            fun resolveSessionDir(s: SessionInfo): String? {
                val direct = s.location?.directory?.trim()?.trimEnd('/', '\\')
                if (!direct.isNullOrBlank()) return direct
                val proj = s.projectID?.let { projectById[it] }
                val base = (proj?.canonical?.takeIf { it.isNotBlank() } ?: proj?.worktree)
                    ?.trim()?.trimEnd('/', '\\') ?: return null
                val sub = s.subpath?.trim('/', '\\')?.takeIf { it.isNotBlank() }
                return if (sub != null) "$base/$sub" else base
            }
            fun matchesActiveFolder(s: SessionInfo): Boolean {
                if (normActiveDir.isBlank()) return true
                val dir = resolveSessionDir(s) ?: return false
                if (dir.equals(normActiveDir, ignoreCase = true)) return true
                val projBase = s.projectID?.let { projectById[it] }?.let { it.canonical ?: it.worktree }
                    ?.trim()?.trimEnd('/', '\\')
                return projBase != null && projBase.equals(normActiveDir, ignoreCase = true)
            }
            val folderSessions = remember(recentSessions, normActiveDir, projectById) {
                recentSessions.filter { matchesActiveFolder(it) }
            }
            val folderTree = remember(folderSessions) { buildSessionTree(folderSessions) }
            val otherFolderSessions = remember(recentSessions, normActiveDir, projectById) {
                if (normActiveDir.isBlank()) emptyList()
                else recentSessions.filterNot { matchesActiveFolder(it) }
            }
            val otherFolderTree = remember(otherFolderSessions) { buildSessionTree(otherFolderSessions) }

            val drawerListState = rememberLazyListState()
            LaunchedEffect(normActiveDir) {
                drawerListState.scrollToItem(0)
            }
            val drawerSection by remember(
                pinnedTree.size,
                otherFolderSessions.size,
                normActiveDir,
                folderSessions.size,
            ) {
                derivedStateOf {
                    val visible = drawerListState.layoutInfo.visibleItemsInfo
                    val hdr = visible.find { it.key == "other_folders_header" }
                    val otherHeaderPassed = hdr != null && hdr.offset < -(hdr.size / 2)
                    val firstKey = visible.firstOrNull()?.key as? String
                    resolveDrawerListSection(
                        hasPinned = pinnedTree.isNotEmpty(),
                        activeDirBlank = normActiveDir.isBlank(),
                        hasOtherFolders = otherFolderSessions.isNotEmpty(),
                        firstVisibleKey = firstKey,
                        otherHeaderPassed = otherHeaderPassed,
                    )
                }
            }

            // Smart Sticky Section Header: morphs smoothly between Pinned, Active Folder and Recent.
            AnimatedContent(
                targetState = drawerSection,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                label = "drawer_sticky_header",
            ) { section ->
                val (icon, label) = when (section) {
                    DrawerListSection.PINNED -> Icons.Outlined.PushPin to "Pinned (${pinnedTree.size})"
                    DrawerListSection.FOLDER -> Icons.Rounded.FolderOpen to "$folderDisplay (${folderSessions.size})"
                    DrawerListSection.RECENT -> Icons.Rounded.History to "Recent"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 2.dp, start = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            LazyColumn(
                state = drawerListState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(pinnedTree, key = { "pin_${it.session.id}" }) { node ->
                    val session = node.session
                    SessionDrawerRow(
                        session = session,
                        selected = session.id == state.currentSession?.id && state.screen == AppScreen.CHAT,
                        active = (session.id in state.activeSessionIds) || (session.id == state.currentSession?.id && state.isCurrentSessionBusy),
                        pinned = true,
                        showChatIcon = true,
                        treeDepth = node.depth,
                        treeIsLastSibling = node.isLastSibling,
                        treeAncestorHasNext = node.ancestorHasNext,
                        menuExpanded = menuSessionId == session.id,
                        onSelect = {
                            vm.selectSession(session)
                            onCloseDrawer()
                        },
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

                if (pinnedTree.isNotEmpty() && (folderSessions.isNotEmpty() || normActiveDir.isNotBlank() || otherFolderSessions.isNotEmpty())) {
                    item(key = "folder_section_header") {
                        val sectionIsRecent = normActiveDir.isBlank()
                        Column(modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)) {
                            HorizontalDivider(color = colors.outline.copy(alpha = 0.7f))
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.padding(start = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = if (sectionIsRecent) Icons.Rounded.History else Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = if (sectionIsRecent) "Recent" else "$folderDisplay (${folderSessions.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                if (folderSessions.isEmpty() && normActiveDir.isNotBlank()) {
                    item(key = "empty_folder_hint") {
                        Text(
                            text = "No chats in $folderDisplay yet",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        )
                    }
                } else {
                    items(folderTree.take(35), key = { "fld_${it.session.id}" }) { node ->
                        val session = node.session
                        SessionDrawerRow(
                            session = session,
                            selected = session.id == state.currentSession?.id && state.screen == AppScreen.CHAT,
                            active = (session.id in state.activeSessionIds) || (session.id == state.currentSession?.id && state.isCurrentSessionBusy),
                            pinned = false,
                            showChatIcon = true,
                            treeDepth = node.depth,
                            treeIsLastSibling = node.isLastSibling,
                            treeAncestorHasNext = node.ancestorHasNext,
                            menuExpanded = menuSessionId == session.id,
                            onSelect = {
                                vm.selectSession(session)
                                onCloseDrawer()
                            },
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

                if (otherFolderSessions.isNotEmpty()) {
                    item(key = "other_folders_header") {
                        Column(modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)) {
                            HorizontalDivider(color = colors.outline.copy(alpha = 0.7f))
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.padding(start = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "Recent",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.primary,
                                )
                            }
                        }
                    }
                    items(otherFolderTree.take(25), key = { "oth_${it.session.id}" }) { node ->
                        val session = node.session
                        SessionDrawerRow(
                            session = session,
                            selected = session.id == state.currentSession?.id && state.screen == AppScreen.CHAT,
                            active = (session.id in state.activeSessionIds) || (session.id == state.currentSession?.id && state.isCurrentSessionBusy),
                            pinned = false,
                            showChatIcon = true,
                            treeDepth = node.depth,
                            treeIsLastSibling = node.isLastSibling,
                            treeAncestorHasNext = node.ancestorHasNext,
                            menuExpanded = menuSessionId == session.id,
                            onSelect = {
                                vm.selectSession(session)
                                onCloseDrawer()
                            },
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

            // Fixed non-scrolling footer: View all (N) cleanly separated above the bottom bar
            HorizontalDivider(color = colors.outline.copy(alpha = 0.6f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        vm.navigate(AppScreen.SESSIONS)
                        onCloseDrawer()
                    }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "View all (${state.sessions.size})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "All sessions",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

            HorizontalDivider(color = colors.outline)

            // Bottom bar: Settings (left), compact Folder selector pill (center), New Chat pill (right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = colors.surfaceVariant,
                    shape = CircleShape,
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .size(46.dp)
                        .border(1.dp, colors.outline, CircleShape)
                        .clip(CircleShape)
                        .clickable { vm.navigate(AppScreen.SETTINGS); onCloseDrawer() },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Settings, "Settings", tint = colors.onSurface, modifier = Modifier.size(21.dp))
                    }
                }

                Surface(
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .border(1.dp, colors.outline, RoundedCornerShape(24.dp))
                        .clip(RoundedCornerShape(24.dp))
                        .clickable {
                            onCloseDrawer()
                            vm.openFolderPicker()
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = "Active workspace",
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = folderDisplay,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Change workspace",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                val canNewChat = !state.isBlankChat || state.screen != AppScreen.CHAT
                Surface(
                    color = if (canNewChat) colors.primary else colors.secondaryContainer,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .height(46.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(enabled = canNewChat) {
                            vm.startFreshBlankChat()
                            onCloseDrawer()
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Rounded.EditNote,
                            "New chat",
                            tint = if (canNewChat) colors.onPrimary else colors.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(21.dp),
                        )
                        Text(
                            text = "Chat",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (canNewChat) colors.onPrimary else colors.onSurfaceVariant.copy(alpha = 0.55f),
                        )
                    }
                }
            }
        }
        }
    }

    // Rename Dialog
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
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            },
        )
    }
}

private fun formatRelativeSessionTime(updatedSec: Double?): String? {
    val raw = updatedSec ?: return null
    if (raw <= 0.0) return null
    val tsMs = if (raw > 1e12) raw.toLong() else (raw * 1000.0).toLong()
    val diffMs = (System.currentTimeMillis() - tsMs).coerceAtLeast(0L)
    val days = diffMs / (24L * 60L * 60L * 1000L)
    return when {
        days == 0L -> "Today"
        days == 1L -> "Yesterday"
        days < 7L -> "${days}d"
        days < 30L -> "${days / 7L}w"
        else -> "${days / 30L}mo"
    }
}

private val FORK_SUFFIX_REGEX = Regex("(?i)\\s*[\\(\\[]\\s*fork(?:\\s*#?\\s*(\\d+))?\\s*[\\)\\]]\\s*$")

internal data class ParsedSessionTitle(
    val forkBadge: String?,
    val cleanTitle: String,
)

internal fun parseForkedSessionTitle(rawTitle: String): ParsedSessionTitle {
    var working = rawTitle.trim()
    val numbers = mutableListOf<String>()
    var matchedAny = false
    while (true) {
        val match = FORK_SUFFIX_REGEX.find(working) ?: break
        matchedAny = true
        val num = match.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() }
        if (num != null) numbers.add(0, num)
        working = working.substring(0, match.range.first).trimEnd()
        if (numbers.size >= 3) break
    }
    val badge = when {
        numbers.isNotEmpty() -> "Fork ${numbers.joinToString(".")}"
        matchedAny -> "Fork"
        else -> null
    }
    return ParsedSessionTitle(
        forkBadge = badge,
        cleanTitle = working.ifBlank { rawTitle },
    )
}

internal data class SessionTreeNode(
    val session: SessionInfo,
    val depth: Int,
    val isLastSibling: Boolean,
    val ancestorHasNext: List<Boolean>,
    val forkBadge: String?,
    val cleanTitle: String,
)

internal fun buildSessionTree(sessions: List<SessionInfo>): List<SessionTreeNode> {
    if (sessions.isEmpty()) return emptyList()
    val byId = sessions.associateBy { it.id }
    val parsedById = sessions.associate { s ->
        val raw = s.title?.ifBlank { s.id.take(16) } ?: s.id.take(16)
        s.id to parseForkedSessionTitle(raw)
    }

    val parentMap = LinkedHashMap<String, String?>(sessions.size)
    for (s in sessions) {
        val explicitParent = s.fork?.sessionID?.takeIf { it.isNotBlank() && it != s.id && it in byId }
        if (explicitParent != null) {
            parentMap[s.id] = explicitParent
            continue
        }
        val parsed = parsedById[s.id]
        if (parsed?.forkBadge != null) {
            val cleanLower = parsed.cleanTitle.trim().lowercase()
            val sDir = s.location?.directory?.trim()?.trimEnd('/', '\\')?.lowercase()
            val candidates = sessions.filter { cand ->
                cand.id != s.id &&
                    (parsedById[cand.id]?.cleanTitle?.trim()?.lowercase() == cleanLower)
            }
            val bestParent = candidates
                .filter { parsedById[it.id]?.forkBadge == null }
                .sortedWith(
                    compareByDescending<SessionInfo> { cand ->
                        val cDir = cand.location?.directory?.trim()?.trimEnd('/', '\\')?.lowercase()
                        if (!sDir.isNullOrBlank() && cDir == sDir) 1 else 0
                    }.thenByDescending { cand ->
                        if (cand.time.created <= s.time.created || s.time.created <= 0.0) 1 else 0
                    }.thenByDescending { it.time.updated },
                )
                .firstOrNull()
            parentMap[s.id] = bestParent?.id
        } else {
            parentMap[s.id] = null
        }
    }

    val childrenMap = LinkedHashMap<String, MutableList<SessionInfo>>()
    val roots = mutableListOf<SessionInfo>()
    for (s in sessions) {
        val pId = parentMap[s.id]
        if (pId == null || pId !in byId) {
            roots.add(s)
        } else {
            childrenMap.getOrPut(pId) { mutableListOf() }.add(s)
        }
    }

    fun forkSortKey(s: SessionInfo): Int {
        val badge = parsedById[s.id]?.forkBadge ?: return Int.MAX_VALUE
        return badge.removePrefix("Fork").trim().substringBefore('.').toIntOrNull() ?: Int.MAX_VALUE
    }

    childrenMap.values.forEach { list ->
        list.sortWith(compareBy<SessionInfo> { forkSortKey(it) }.thenBy { it.time.created }.thenBy { it.time.updated })
    }

    val result = ArrayList<SessionTreeNode>(sessions.size)
    val visited = HashSet<String>(sessions.size)

    fun walk(
        s: SessionInfo,
        depth: Int,
        isLastSibling: Boolean,
        ancestorHasNext: List<Boolean>,
    ) {
        if (!visited.add(s.id)) return
        val parsed = parsedById[s.id]
        result.add(
            SessionTreeNode(
                session = s,
                depth = depth.coerceAtMost(4),
                isLastSibling = isLastSibling,
                ancestorHasNext = ancestorHasNext,
                forkBadge = parsed?.forkBadge,
                cleanTitle = parsed?.cleanTitle ?: (s.title ?: s.id.take(16)),
            )
        )
        val children = childrenMap[s.id].orEmpty()
        children.forEachIndexed { idx, child ->
            val childIsLast = idx == children.lastIndex
            val nextAncestors = if (depth == 0) emptyList() else ancestorHasNext + (!isLastSibling)
            walk(child, depth + 1, childIsLast, nextAncestors)
        }
    }

    roots.forEach { root -> walk(root, 0, true, emptyList()) }
    // Safety net for any disconnected cycles
    sessions.forEach { s -> if (s.id !in visited) walk(s, 0, true, emptyList()) }
    return result
}

@Composable
internal fun TreeConnectorCanvas(
    depth: Int,
    isLastSibling: Boolean,
    ancestorHasNext: List<Boolean>,
    lineColor: Color,
    modifier: Modifier = Modifier,
) {
    if (depth <= 0) return
    val stepDp = 14.dp
    Canvas(
        modifier = modifier
            .width(stepDp * depth)
            .fillMaxHeight(),
    ) {
        val stepPx = stepDp.toPx()
        val strokePx = 1.3.dp.toPx()
        val cornerPx = 4.dp.toPx()
        val midY = size.height / 2f

        for (lvl in 0 until (depth - 1)) {
            if (ancestorHasNext.getOrElse(lvl) { false }) {
                val x = (lvl + 0.5f) * stepPx
                drawLine(
                    color = lineColor,
                    start = androidx.compose.ui.geometry.Offset(x, 0f),
                    end = androidx.compose.ui.geometry.Offset(x, size.height),
                    strokeWidth = strokePx,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
            }
        }

        val curLvl = depth - 1
        val cx = (curLvl + 0.5f) * stepPx
        val endX = (size.width - 2.dp.toPx()).coerceAtLeast(cx + 2.dp.toPx())
        if (!isLastSibling) {
            drawLine(
                color = lineColor,
                start = androidx.compose.ui.geometry.Offset(cx, 0f),
                end = androidx.compose.ui.geometry.Offset(cx, size.height),
                strokeWidth = strokePx,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
            drawLine(
                color = lineColor,
                start = androidx.compose.ui.geometry.Offset(cx, midY),
                end = androidx.compose.ui.geometry.Offset(endX, midY),
                strokeWidth = strokePx,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
        } else {
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(cx, 0f)
                lineTo(cx, (midY - cornerPx).coerceAtLeast(0f))
                quadraticTo(cx, midY, (cx + cornerPx).coerceAtMost(endX), midY)
                lineTo(endX, midY)
            }
            drawPath(
                path = path,
                color = lineColor,
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = strokePx,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                ),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SessionDrawerRow(
    session: SessionInfo,
    selected: Boolean,
    active: Boolean,
    pinned: Boolean,
    menuExpanded: Boolean,
    showChatIcon: Boolean = false,
    showRelativeTime: Boolean = false,
    treeDepth: Int = 0,
    treeIsLastSibling: Boolean = true,
    treeAncestorHasNext: List<Boolean> = emptyList(),
    showTreeLinesInsideRow: Boolean = true,
    onSelect: () -> Unit,
    onLongClick: () -> Unit,
    onDismissMenu: () -> Unit,
    onTogglePin: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val relTime = remember(session.time.updated, showRelativeTime) {
        if (showRelativeTime) formatRelativeSessionTime(session.time.updated) else null
    }
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .then(
                    if (treeDepth > 0 && showTreeLinesInsideRow) {
                        Modifier.padding(start = 6.dp)
                    } else {
                        Modifier
                    }
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (treeDepth > 0 && showTreeLinesInsideRow) {
                TreeConnectorCanvas(
                    depth = treeDepth,
                    isLastSibling = treeIsLastSibling,
                    ancestorHasNext = treeAncestorHasNext,
                    lineColor = colors.onSurfaceVariant.copy(alpha = 0.35f),
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) colors.secondaryContainer else Color.Transparent)
                    .combinedClickable(
                        onClick = onSelect,
                        onLongClick = onLongClick,
                    )
                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
            if (showChatIcon) {
                Icon(
                    imageVector = Icons.Rounded.ChatBubbleOutline,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant.copy(alpha = 0.85f),
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(12.dp))
            }
            val rawTitle = session.title?.ifBlank { session.id.take(16) } ?: session.id.take(16)
            val parsedTitle = remember(rawTitle) { parseForkedSessionTitle(rawTitle) }
            if (parsedTitle.forkBadge != null) {
                Surface(
                    color = colors.primaryContainer,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.CallSplit,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(11.dp),
                        )
                        Text(
                            text = parsedTitle.forkBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary,
                            maxLines = 1,
                        )
                    }
                }
            }
            Text(
                text = parsedTitle.cleanTitle,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (pinned) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Outlined.PushPin,
                    contentDescription = "Pinned",
                    tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
                    modifier = Modifier.size(13.dp),
                )
            }
            if (active) {
                Spacer(Modifier.width(8.dp))
                ClaudeWaveDots(
                    color = colors.primary,
                    dotSize = 3.8.dp,
                    spacing = 2.2.dp,
                    travelDistance = 2.dp,
                )
            } else if (!relTime.isNullOrBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = relTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(2.dp))
            Box(contentAlignment = Alignment.Center) {
                IconButton(
                    onClick = onLongClick,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Chat options",
                        tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = onDismissMenu,
                    shape = RoundedCornerShape(18.dp),
                    containerColor = colors.surfaceVariant,
                    modifier = Modifier.border(1.dp, colors.outline, RoundedCornerShape(18.dp)),
                ) {
                    DropdownMenuItem(
                        text = { Text(if (pinned) "Unpin" else "Pin", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                        leadingIcon = { Icon(Icons.Outlined.PushPin, null, tint = colors.onSurface, modifier = Modifier.size(20.dp)) },
                        onClick = onTogglePin,
                    )
                    DropdownMenuItem(
                        text = { Text("Rename", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = colors.onSurface, modifier = Modifier.size(20.dp)) },
                        onClick = onRename,
                    )
                    HorizontalDivider(color = colors.outline, modifier = Modifier.padding(vertical = 2.dp))
                    DropdownMenuItem(
                        text = { Text("Delete", style = MaterialTheme.typography.bodyMedium, color = CoralError) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = CoralError, modifier = Modifier.size(20.dp)) },
                        onClick = onDelete,
                    )
                }
            }
            }
        }
    }
}

private fun fuzzyTokenMatch(haystack: String, token: String): Boolean {
    if (token.isEmpty()) return true
    if (haystack.contains(token, ignoreCase = true)) return true
    var ti = 0
    val lowerH = haystack.lowercase()
    val lowerT = token.lowercase()
    for (ch in lowerH) {
        if (ch == lowerT[ti]) {
            ti++
            if (ti == lowerT.length) return true
        }
    }
    return false
}

@Composable
private fun rememberConsumeVerticalScroll(): androidx.compose.ui.input.nestedscroll.NestedScrollConnection = remember {
    object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
        override fun onPostScroll(
            consumed: androidx.compose.ui.geometry.Offset,
            available: androidx.compose.ui.geometry.Offset,
            source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
        ): androidx.compose.ui.geometry.Offset = androidx.compose.ui.geometry.Offset(0f, available.y)

        override suspend fun onPostFling(
            consumed: androidx.compose.ui.unit.Velocity,
            available: androidx.compose.ui.unit.Velocity,
        ): androidx.compose.ui.unit.Velocity = androidx.compose.ui.unit.Velocity(0f, available.y)
    }
}

@Composable
internal fun ConfigureEdgeToEdgeDialogWindow(dimAmount: Float = 0.55f) {
    val view = androidx.compose.ui.platform.LocalView.current
    // Configure window layout/insets synchronously on first composition (before Frame 1 measure/draw)
    // so the Dialog never jumps down after SideEffect mutates MATCH_PARENT / fitInsetsTypes.
    androidx.compose.runtime.remember(view) {
        val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        if (window != null) {
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            window.setLayout(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            )
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(dimAmount.coerceIn(0f, 1f))
            @Suppress("DEPRECATION")
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
                @Suppress("DEPRECATION")
                window.isStatusBarContrastEnforced = false
            }
            val attrs = window.attributes
            attrs.windowAnimations = 0
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                attrs.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                attrs.fitInsetsTypes = 0
            }
            window.attributes = attrs
            val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
        }
        true
    }
    androidx.compose.runtime.SideEffect {
        val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window ?: return@SideEffect
        window.setDimAmount(dimAmount.coerceIn(0f, 1f))
    }
}

@Composable
internal fun PickerModalDialog(
    title: String,
    badge: String? = null,
    dismissOnClickOutside: Boolean = true,
    headerActions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
    onDismiss: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = androidx.compose.animation.core.spring(
                dampingRatio = 0.86f,
                stiffness = 460f,
            ),
        )
    }

    val animatedDismiss: () -> Unit = {
        if (!isClosing) {
            isClosing = true
            scope.launch {
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = androidx.compose.animation.core.tween(
                        durationMillis = 145,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing,
                    ),
                )
                onDismiss()
            }
        }
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = animatedDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = dismissOnClickOutside,
        ),
    ) {
        val p = progress.value.coerceIn(0f, 1.05f)
        ConfigureEdgeToEdgeDialogWindow(dimAmount = 0.55f * p.coerceIn(0f, 1f))
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = { if (dismissOnClickOutside) animatedDismiss() },
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .heightIn(max = 600.dp)
                    .graphicsLayer {
                        val sc = 0.92f + (0.08f * p)
                        scaleX = sc
                        scaleY = sc
                        alpha = p.coerceIn(0f, 1f)
                        translationY = (1f - p.coerceIn(0f, 1f)) * 20.dp.toPx()
                    }
                    .border(1.dp, colors.outline, RoundedCornerShape(24.dp))
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (!badge.isNullOrBlank()) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        headerActions()
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceVariant)
                                .clickable(onClick = animatedDismiss),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    content()
                }
            }
        }
    }
}

@Composable
fun ModelPickerSheet(state: AppUiState, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    var search by remember { mutableStateOf("") }

    val providerNames = remember(state.providers) {
        state.providers.associate { it.id to it.name.ifBlank { it.id } }
    }
    fun friendlyProvider(id: String): String =
        providerNames[id] ?: id.split("-", "_").joinToString(" ") { w ->
            w.replaceFirstChar { it.uppercase() }
        }

    val activeModelUniqueId = state.activeModelInfo?.id
    val activeProviderId = state.activeModelInfo?.providerID

    // Expand ONLY the active model's provider initially so the selected model is immediately visible!
    var expandedProviders by remember(activeProviderId) {
        mutableStateOf(if (!activeProviderId.isNullOrBlank()) setOf(activeProviderId) else emptySet())
    }

    val groupedFiltered = remember(search, state.models, providerNames, activeProviderId) {
        val tokens = search.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val matched = if (tokens.isEmpty()) {
            state.models
        } else {
            state.models.filter { m ->
                val pName = friendlyProvider(m.providerID)
                val combined = "$pName ${m.providerID} ${m.name} ${m.id} ${m.modelID.orEmpty()}"
                tokens.all { tok -> fuzzyTokenMatch(combined, tok) }
            }
        }
        matched.groupBy { it.providerID }
            .toList()
            .sortedWith(
                compareByDescending<Pair<String, List<com.darkboyjyoti.opencode.data.ModelInfo>>> { (pid, _) ->
                    pid == activeProviderId
                }.thenBy { (pid, _) -> friendlyProvider(pid).lowercase() }
            )
    }

    val isSearching = search.isNotBlank()

    PickerModalDialog(
        title = "Select Model",
        badge = "${state.models.size} models",
        onDismiss = { vm.toggleModelPicker(false) },
    ) {
        OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search e.g. openai luna, deepseek...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingIcon = if (search.isNotEmpty()) {
                    {
                        androidx.compose.material3.IconButton(onClick = { search = "" }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            if (groupedFiltered.isEmpty()) {
                Text(
                    text = if (state.models.isEmpty()) {
                        "No models returned yet — connect a provider via /connect or wait a moment for server sync."
                    } else {
                        "No matching models found."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .nestedScroll(rememberConsumeVerticalScroll()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    groupedFiltered.forEach { (pid, providerModels) ->
                        val isExpanded = isSearching || pid in expandedProviders
                        val sortedModels = providerModels.sortedByDescending { m ->
                            m.id == activeModelUniqueId &&
                                (activeProviderId == null || m.providerID == activeProviderId)
                        }
                        item(key = "prov_group_$pid") {
                            val chevronRotation by androidx.compose.animation.core.animateFloatAsState(
                                targetValue = if (isExpanded) 90f else 0f,
                                animationSpec = tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                                label = "provider_chev_$pid",
                            )
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Surface(
                                    onClick = {
                                        expandedProviders = if (pid in expandedProviders) {
                                            expandedProviders - pid
                                        } else {
                                            expandedProviders + pid
                                        }
                                    },
                                    color = if (pid == activeProviderId) colors.primaryContainer.copy(alpha = 0.55f) else colors.surfaceVariant,
                                    shape = RoundedCornerShape(14.dp),
                                    border = androidx.compose.foundation.BorderStroke(
                                        width = 1.dp,
                                        color = if (pid == activeProviderId) colors.primary.copy(alpha = 0.5f) else colors.outline,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(
                                                text = friendlyProvider(pid),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (pid == activeProviderId) colors.primary else colors.onSurface,
                                            )
                                            Text(
                                                text = "(${providerModels.size})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onSurfaceVariant,
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = if (isExpanded) "Collapse" else "Expand",
                                            tint = colors.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .rotate(chevronRotation),
                                        )
                                    }
                                }

                                androidx.compose.animation.AnimatedVisibility(
                                    visible = isExpanded,
                                    enter = fadeIn(tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                                        androidx.compose.animation.expandVertically(
                                            animationSpec = androidx.compose.animation.core.spring(
                                                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                                                stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                                            ),
                                        ),
                                    exit = fadeOut(tween(140, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                                        androidx.compose.animation.shrinkVertically(
                                            animationSpec = androidx.compose.animation.core.spring(
                                                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                                                stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                                            ),
                                        ),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        sortedModels.forEach { m ->
                                            val isActive = m.id == activeModelUniqueId &&
                                                (activeProviderId == null || m.providerID == activeProviderId)
                                            Surface(
                                                onClick = { vm.selectModel(m) },
                                                color = if (isActive) colors.primaryContainer else colors.background,
                                                shape = RoundedCornerShape(14.dp),
                                                border = androidx.compose.foundation.BorderStroke(
                                                    width = if (isActive) 1.5.dp else 1.dp,
                                                    color = if (isActive) colors.primary else colors.outline,
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 8.dp),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = m.name.ifBlank { m.id },
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                                            color = colors.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Text(
                                                            text = m.id,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = colors.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                    if (isActive) {
                                                        Text(
                                                            text = "Active",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = colors.primary,
                                                            modifier = Modifier.padding(start = 8.dp),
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

            // Claude-style Effort selector inside Model Modal (only shown when active model exposes real server variants!)
            if (state.activeModelVariants.isNotEmpty()) {
                var effortExpanded by remember { mutableStateOf(false) }
                val currentVariant = state.currentSession?.model?.variant?.takeIf { it.isNotBlank() } ?: "default"
                val effortOptions = remember(state.activeModelVariants) {
                    buildList {
                        add("default")
                        state.activeModelVariants.forEach { v -> if (v !in this) add(v) }
                    }
                }
                val effortChevDeg by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (effortExpanded) 90f else 0f,
                    animationSpec = tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                    label = "effort_chev_anim",
                )
                HorizontalDivider(color = colors.outline.copy(alpha = 0.7f))
                Surface(
                    onClick = { effortExpanded = !effortExpanded },
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Effort",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = colors.onSurface,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = state.activeVariantLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (state.activeVariantLabel != "Default") colors.primary else colors.onSurfaceVariant,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Select effort",
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .rotate(effortChevDeg),
                                )
                            }
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = effortExpanded,
                            enter = fadeIn(tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                                androidx.compose.animation.expandVertically(
                                    animationSpec = androidx.compose.animation.core.spring(
                                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                                        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                                    ),
                                ),
                            exit = fadeOut(tween(140, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                                androidx.compose.animation.shrinkVertically(
                                    animationSpec = androidx.compose.animation.core.spring(
                                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                                        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                                    ),
                                ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                effortOptions.forEach { variant ->
                                    val isSelected = variant.equals(currentVariant, ignoreCase = true)
                                    Surface(
                                        onClick = {
                                            vm.selectVariant(if (variant == "default") null else variant)
                                            effortExpanded = false
                                        },
                                        color = if (isSelected) colors.primaryContainer else colors.surface,
                                        shape = RoundedCornerShape(12.dp),
                                        border = androidx.compose.foundation.BorderStroke(
                                            1.dp,
                                            if (isSelected) colors.primary else colors.outline,
                                        ),
                                    ) {
                                        Text(
                                            text = variant.replaceFirstChar { it.uppercase() },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isSelected) colors.primary else colors.onSurface,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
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

@Composable
fun VariantPickerSheet(state: AppUiState, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    val currentVariant = state.currentSession?.model?.variant?.takeIf { it.isNotBlank() } ?: "default"
    val variants = remember(state.activeModelVariants) {
        val list = mutableListOf("default")
        state.activeModelVariants.forEach { v -> if (v !in list) list.add(v) }
        list
    }
    PickerModalDialog(
        title = "Reasoning Effort",
        onDismiss = { vm.toggleVariantPicker(false) },
    ) {
        Text(
            text = "Model: ${state.resolvedModelLabel}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        variants.forEach { variant ->
            val isSelected = variant.equals(currentVariant, ignoreCase = true)
            Surface(
                color = if (isSelected) colors.primaryContainer else colors.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, if (isSelected) colors.primary else colors.outline, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { vm.selectVariant(if (variant == "default") null else variant) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = variant.replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) colors.primary else colors.onSurface,
                    )
                    if (isSelected) {
                        Text("Active", style = MaterialTheme.typography.labelSmall, color = colors.primary)
                    }
                }
            }
        }
    }
}

@Composable
fun AgentPickerSheet(state: AppUiState, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    PickerModalDialog(
        title = "Switch Agent",
        badge = "${state.agents.size} agents",
        onDismiss = { vm.toggleAgentPicker(false) },
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(state.agents, key = { it.id }) { agent ->
                val isSelected = agent.id == (state.currentSession?.agent ?: "build")
                val accent = agentAccentColor(agent.id)
                Surface(
                    color = if (isSelected) accent.copy(alpha = 0.14f) else colors.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, if (isSelected) accent else colors.outline, RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { vm.selectAgent(agent) },
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                            )
                            Text(
                                "@${agent.name}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isSelected) accent else colors.onSurface,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        if (!agent.description.isNullOrBlank()) {
                            Text(agent.description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionSheet(req: PermissionRequest, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    var rejectMessage by remember(req.id) { mutableStateOf("") }
    var showRejectReason by remember(req.id) { mutableStateOf(false) }
    PickerModalDialog(
        title = "Permission Required",
        badge = req.action,
        dismissOnClickOutside = false,
        onDismiss = { vm.replyPermission(req, "reject") },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    color = AmberWarn.copy(alpha = 0.16f),
                    shape = CircleShape,
                    modifier = Modifier.size(32.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Shield, null, tint = AmberWarn, modifier = Modifier.size(18.dp))
                    }
                }
                Text(
                    text = "Action: ${req.action}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary,
                )
            }

            if (req.resources.isNotEmpty()) {
                Text(
                    text = req.resources.joinToString("\n"),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = colors.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.background)
                        .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                )
            }

            if (!req.message.isNullOrBlank()) {
                Text(req.message, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }

            if (req.save.isNotEmpty()) {
                Surface(
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, colors.outline, RoundedCornerShape(12.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Allow Always saves rule:",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                        Text(
                            text = req.save.joinToString(", "),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            color = colors.onSurface,
                        )
                    }
                }
            }

            if (showRejectReason) {
                OutlinedTextField(
                    value = rejectMessage,
                    onValueChange = { rejectMessage = it },
                    placeholder = { Text("Tell the agent why (optional)...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = false,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { vm.replyPermission(req, "once") },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.secondary,
                        contentColor = colors.onSecondary,
                    ),
                    shape = RoundedCornerShape(20.dp),
                ) { Text("Allow Once") }

                Button(
                    onClick = { vm.replyPermission(req, "always") },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldOk,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(20.dp),
                ) { Text("Allow Always") }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        if (!showRejectReason) {
                            showRejectReason = true
                        } else {
                            vm.replyPermission(req, "reject", rejectMessage.trim().ifBlank { null })
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
                ) { Text(if (showRejectReason) "Send Rejection" else "Reject with Note") }

                OutlinedButton(
                    onClick = { vm.replyPermission(req, "reject") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
                ) { Text("Reject") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiffViewerSheet(state: AppUiState, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = { vm.toggleDiffSheet(false) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Session File Diffs (${state.sessionDiffs.size})", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            if (state.sessionDiffs.isEmpty()) {
                Text("No file modifications recorded in this turn.", color = colors.onSurfaceVariant)
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.sessionDiffs) { diff ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.background)
                                .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                        ) {
                            Text(diff.file.ifBlank { diff.path }, style = MaterialTheme.typography.labelMedium, color = colors.primary)
                            Text("+${diff.additions} / -${diff.deletions}", style = MaterialTheme.typography.labelSmall, color = EmeraldOk)
                            diff.patch?.take(1500)?.let {
                                Spacer(Modifier.height(6.dp))
                                Text(it, style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily), color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderPickerScreen(
    state: AppUiState,
    vm: MainViewModel,
    isModal: Boolean = false,
    onDismissModal: (() -> Unit)? = null,
    onAttachFileToChat: ((String) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val parentKeyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val clipboard = LocalClipboardManager.current
    var showHidden by remember { mutableStateOf(false) }
    var showPathInput by remember { mutableStateOf(false) }
    var showNewMenu by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var newFileName by remember { mutableStateOf("") }
    var menuExpandedPath by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) } // path, oldName, isDir
    var renameInput by remember { mutableStateOf(TextFieldValue("")) }
    var deleteTarget by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) } // path, name, isDir
    var customPath by remember(state.folderBrowsePath) { mutableStateOf(state.folderBrowsePath) }
    var sortField by remember { mutableStateOf("name") } // "name" | "date" | "size"
    var sortAscending by remember { mutableStateOf(true) }
    var showSortModal by remember { mutableStateOf(false) }
    var sortDropdownExpanded by remember { mutableStateOf(false) }
    var showBrowseSearch by remember { mutableStateOf(false) }
    var browseSearchQuery by remember { mutableStateOf("") }
    val browseSearchFocus = remember { FocusRequester() }
    val uploadFilesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        vm.prepareFileUpload(uris)
    }
    val uploadFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) vm.prepareFolderUpload(uri)
    }

    fun formatFileSize(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
        bytes < 1024L * 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        else -> String.format(java.util.Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }

    fun formatShortDate(epochSec: Long): String {
        if (epochSec <= 0L) return ""
        val cal = java.util.Calendar.getInstance()
        val nowYear = cal.get(java.util.Calendar.YEAR)
        val nowDay = cal.get(java.util.Calendar.DAY_OF_YEAR)
        cal.timeInMillis = epochSec * 1000L
        val fmt = if (cal.get(java.util.Calendar.YEAR) == nowYear && cal.get(java.util.Calendar.DAY_OF_YEAR) == nowDay) {
            java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
        } else if (cal.get(java.util.Calendar.YEAR) == nowYear) {
            java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault())
        } else {
            java.text.SimpleDateFormat("MMM d, yyyy", java.util.Locale.getDefault())
        }
        return fmt.format(cal.time)
    }

    fun cleanEntryLabel(entry: com.darkboyjyoti.opencode.data.FsEntry): String {
        val fromName = entry.name.trim().trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
        if (fromName.isNotBlank()) return fromName
        return entry.path.trim().trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
    }
    fun isDirEntry(entry: com.darkboyjyoti.opencode.data.FsEntry): Boolean =
        entry.type == "directory" || entry.type == "dir"

    fun sortEntries(list: List<com.darkboyjyoti.opencode.data.FsEntry>): List<com.darkboyjyoti.opencode.data.FsEntry> {
        val meta = state.folderEntryMeta
        val cmp = Comparator<com.darkboyjyoti.opencode.data.FsEntry> { a, b ->
            val la = cleanEntryLabel(a)
            val lb = cleanEntryLabel(b)
            val primary = when (sortField) {
                "date" -> (meta[la]?.modifiedEpochSec ?: 0L).compareTo(meta[lb]?.modifiedEpochSec ?: 0L)
                "size" -> (meta[la]?.sizeBytes ?: 0L).compareTo(meta[lb]?.sizeBytes ?: 0L)
                else -> la.lowercase().compareTo(lb.lowercase())
            }
            val ordered = if (sortAscending) primary else -primary
            if (ordered != 0) ordered else la.lowercase().compareTo(lb.lowercase())
        }
        return list.sortedWith(cmp)
    }
    val allSubdirs = remember(state.folderBrowseEntries, state.folderEntryMeta, sortField, sortAscending) {
        sortEntries(
            state.folderBrowseEntries.filter { entry ->
                val lbl = cleanEntryLabel(entry)
                isDirEntry(entry) && lbl.isNotBlank() && lbl != "." && lbl != ".." && lbl != "/" && lbl != "\\"
            }
        )
    }
    val allFiles = remember(state.folderBrowseEntries, state.folderEntryMeta, sortField, sortAscending) {
        sortEntries(
            state.folderBrowseEntries.filter { entry ->
                val lbl = cleanEntryLabel(entry)
                !isDirEntry(entry) && lbl.isNotBlank() && lbl != "." && lbl != ".."
            }
        )
    }
    val hiddenCount = remember(allSubdirs, allFiles) {
        allSubdirs.count { cleanEntryLabel(it).startsWith(".") } +
            allFiles.count { cleanEntryLabel(it).startsWith(".") }
    }
    val trimmedBrowseQuery = browseSearchQuery.trim()
    val includeHiddenForSearch = showHidden || trimmedBrowseQuery.startsWith(".")
    val baseSubdirs = remember(allSubdirs, includeHiddenForSearch) {
        if (includeHiddenForSearch) allSubdirs
        else allSubdirs.filter { !cleanEntryLabel(it).startsWith(".") }
    }
    val baseFiles = remember(allFiles, includeHiddenForSearch) {
        if (includeHiddenForSearch) allFiles
        else allFiles.filter { !cleanEntryLabel(it).startsWith(".") }
    }
    val visibleSubdirs = remember(baseSubdirs, trimmedBrowseQuery) {
        if (trimmedBrowseQuery.isEmpty()) baseSubdirs
        else baseSubdirs.filter { cleanEntryLabel(it).contains(trimmedBrowseQuery, ignoreCase = true) }
    }
    val visibleFiles = remember(baseFiles, trimmedBrowseQuery) {
        if (trimmedBrowseQuery.isEmpty()) baseFiles
        else baseFiles.filter { cleanEntryLabel(it).contains(trimmedBrowseQuery, ignoreCase = true) }
    }
    val hiddenSearchMatchCount = remember(allSubdirs, allFiles, includeHiddenForSearch, trimmedBrowseQuery) {
        if (includeHiddenForSearch || trimmedBrowseQuery.isEmpty()) 0
        else {
            allSubdirs.count { val lbl = cleanEntryLabel(it); lbl.startsWith(".") && lbl.contains(trimmedBrowseQuery, ignoreCase = true) } +
                allFiles.count { val lbl = cleanEntryLabel(it); lbl.startsWith(".") && lbl.contains(trimmedBrowseQuery, ignoreCase = true) }
        }
    }
    val currentPath = state.folderBrowsePath.trim()
    LaunchedEffect(currentPath) {
        if (browseSearchQuery.isNotEmpty()) {
            browseSearchQuery = ""
        }
    }
    LaunchedEffect(showBrowseSearch) {
        if (showBrowseSearch) {
            delay(80)
            runCatching { browseSearchFocus.requestFocus() }
            parentKeyboard?.show()
        } else {
            parentKeyboard?.hide()
            focusManager.clearFocus()
        }
    }
    val currentFolderName = remember(currentPath) {
        currentPath.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifBlank { currentPath.ifBlank { "/" } }
    }
    val parentPath = remember(currentPath) {
        val trimmed = currentPath.trimEnd('/', '\\')
        val idx = maxOf(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'))
        if (idx > 0) trimmed.substring(0, idx) else if (idx == 0 && trimmed.length > 1) "/" else ""
    }
    val breadcrumbs = remember(currentPath) {
        if (currentPath.isBlank()) emptyList()
        else {
            val isWindows = currentPath.contains("\\")
            val sep = if (isWindows) "\\" else "/"
            val parts = currentPath.split('/', '\\').filter { it.isNotBlank() }
            val result = mutableListOf<Pair<String, String>>()
            if (!isWindows && currentPath.startsWith("/")) {
                result.add("/" to "/")
            }
            var acc = ""
            parts.forEach { part ->
                acc = when {
                    acc.isEmpty() && !isWindows && currentPath.startsWith("/") -> "/$part"
                    acc.isEmpty() -> part
                    else -> "$acc$sep$part"
                }
                result.add(part to acc)
            }
            result
        }
    }
    val breadcrumbScroll = rememberScrollState()
    LaunchedEffect(currentPath) {
        breadcrumbScroll.scrollTo(breadcrumbScroll.maxValue)
    }

    fun fileIconFor(name: String): androidx.compose.ui.graphics.vector.ImageVector {
        val ext = name.substringAfterLast('.', "").lowercase()
        val mime = if (ext.isNotBlank()) android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) else null
        return when {
            mime?.startsWith("image/") == true -> Icons.Rounded.Image
            mime?.startsWith("video/") == true -> Icons.Rounded.Movie
            mime?.startsWith("audio/") == true -> Icons.Rounded.AudioFile
            mime == "application/pdf" -> Icons.Rounded.PictureAsPdf
            else -> Icons.Rounded.Description
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isModal) colors.surface else colors.background)
            .then(if (isModal) Modifier else Modifier.statusBarsPadding()),
    ) {
        // Clean Top Header: Workspaces (or Current Directory Modal) + New (File / Folder) + Path/Close
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 14.dp,
                    vertical = if (isModal) 10.dp else 6.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!isModal) {
                CircularChromeButton(onClick = { vm.closeFolderPicker() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = "Workspaces",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentFolderName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = shortenHomePath(currentPath),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box {
                Surface(
                    onClick = { showNewMenu = true },
                    shape = RoundedCornerShape(10.dp),
                    color = colors.primaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "New",
                            tint = colors.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "New",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primary,
                        )
                    }
                }
                DropdownMenu(
                    expanded = showNewMenu,
                    onDismissRequest = { showNewMenu = false },
                    shape = RoundedCornerShape(16.dp),
                    containerColor = colors.surfaceVariant,
                    modifier = Modifier.border(1.dp, colors.outline, RoundedCornerShape(16.dp)),
                ) {
                    DropdownMenuItem(
                        text = { Text("New File", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.NoteAdd, null, tint = colors.primary, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showNewMenu = false
                            newFileName = ""
                            showNewFileDialog = true
                        },
                    )
                    HorizontalDivider(color = colors.outline, modifier = Modifier.padding(vertical = 2.dp))
                    DropdownMenuItem(
                        text = { Text("New Folder", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                        leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null, tint = colors.primary, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showNewMenu = false
                            newFolderName = ""
                            showNewFolderDialog = true
                        },
                    )
                    HorizontalDivider(color = colors.outline, modifier = Modifier.padding(vertical = 2.dp))
                    DropdownMenuItem(
                        text = { Text("Upload Files", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                        leadingIcon = { Icon(Icons.Rounded.UploadFile, null, tint = colors.primary, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showNewMenu = false
                            if (state.uploadProgress == null) {
                                uploadFilesLauncher.launch(arrayOf("*/*"))
                            } else {
                                vm.showToast("Upload already in progress")
                            }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Upload Folder", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                        leadingIcon = { Icon(Icons.Rounded.DriveFolderUpload, null, tint = colors.primary, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showNewMenu = false
                            if (state.uploadProgress == null) {
                                uploadFolderLauncher.launch(null)
                            } else {
                                vm.showToast("Upload already in progress")
                            }
                        },
                    )
                }
            }
            if (!isModal) {
                Surface(
                    onClick = { showPathInput = !showPathInput },
                    shape = RoundedCornerShape(10.dp),
                    color = if (showPathInput) colors.primaryContainer else colors.surfaceVariant,
                ) {
                    Text(
                        text = if (showPathInput) "Hide" else "Path",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (showPathInput) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            } else {
                Surface(
                    onClick = { onDismissModal?.invoke() },
                    shape = CircleShape,
                    color = colors.surfaceVariant,
                ) {
                    Box(
                        modifier = Modifier.size(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close file manager",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        if (showNewFileDialog) {
            val cleanName = newFileName.trim()
            val invalidName = cleanName.isBlank() || cleanName.contains("..") || cleanName.contains("/") || cleanName.contains("\\")
            val newFileFocus = remember { FocusRequester() }
            val dismissNewFile = {
                parentKeyboard?.hide()
                focusManager.clearFocus(force = true)
                showNewFileDialog = false
            }
            val submitNewFile = {
                if (!invalidName) {
                    parentKeyboard?.hide()
                    focusManager.clearFocus(force = true)
                    vm.createFileInBrowser(currentPath, cleanName, openAfter = true)
                    showNewFileDialog = false
                    newFileName = ""
                }
            }
            AlertDialog(
                onDismissRequest = dismissNewFile,
                shape = RoundedCornerShape(22.dp),
                containerColor = colors.surface,
                titleContentColor = colors.onSurface,
                textContentColor = colors.onSurfaceVariant,
                title = { Text("New File") },
                text = {
                    val dialogKeyboard = LocalSoftwareKeyboardController.current
                    LaunchedEffect(Unit) {
                        delay(120)
                        runCatching { newFileFocus.requestFocus() }
                        dialogKeyboard?.show()
                    }
                    DisposableEffect(Unit) { onDispose { dialogKeyboard?.hide() } }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Inside: ${shortenHomePath(currentPath)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        OutlinedTextField(
                            value = newFileName,
                            onValueChange = { newFileName = it },
                            label = { Text("File name") },
                            placeholder = { Text("notes.txt") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                dialogKeyboard?.hide()
                                submitNewFile()
                            }),
                            modifier = Modifier.fillMaxWidth().focusRequester(newFileFocus),
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = submitNewFile,
                        enabled = !invalidName,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Create") }
                },
                dismissButton = { TextButton(onClick = dismissNewFile) { Text("Cancel") } },
            )
        }

        if (showNewFolderDialog) {
            val cleanName = newFolderName.trim()
            val invalidName = cleanName.isBlank() || cleanName.contains("..") || cleanName.startsWith("/") || cleanName.startsWith("\\")
            val newFolderFocus = remember { FocusRequester() }
            val dismissNewFolder = {
                parentKeyboard?.hide()
                focusManager.clearFocus(force = true)
                showNewFolderDialog = false
            }
            val submitNewFolder = {
                if (!invalidName) {
                    parentKeyboard?.hide()
                    focusManager.clearFocus(force = true)
                    vm.createFolderInBrowser(currentPath, cleanName)
                    showNewFolderDialog = false
                    newFolderName = ""
                }
            }
            AlertDialog(
                onDismissRequest = dismissNewFolder,
                shape = RoundedCornerShape(22.dp),
                containerColor = colors.surface,
                titleContentColor = colors.onSurface,
                textContentColor = colors.onSurfaceVariant,
                title = { Text("New Folder") },
                text = {
                    val dialogKeyboard = LocalSoftwareKeyboardController.current
                    LaunchedEffect(Unit) {
                        delay(120)
                        runCatching { newFolderFocus.requestFocus() }
                        dialogKeyboard?.show()
                    }
                    DisposableEffect(Unit) { onDispose { dialogKeyboard?.hide() } }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Inside: ${shortenHomePath(currentPath)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        OutlinedTextField(
                            value = newFolderName,
                            onValueChange = { newFolderName = it },
                            label = { Text("Folder name") },
                            placeholder = { Text("my-project") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                dialogKeyboard?.hide()
                                submitNewFolder()
                            }),
                            modifier = Modifier.fillMaxWidth().focusRequester(newFolderFocus),
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = submitNewFolder,
                        enabled = !invalidName,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Create") }
                },
                dismissButton = { TextButton(onClick = dismissNewFolder) { Text("Cancel") } },
            )
        }

        state.pendingUpload?.let { pending ->
            val isFolderUpload = pending.kind == UploadKind.FOLDER
            val isWindowsDestination = isWindowsUploadPath(pending.destinationPath)
            val resultingFolderPath = joinUploadPath(
                pending.destinationPath,
                listOf(pending.folderName),
                isWindowsDestination,
            )
            var conflictPolicy by remember(pending) { mutableStateOf(UploadConflictPolicy.KEEP_BOTH) }
            AlertDialog(
                onDismissRequest = { vm.dismissPendingUpload() },
                shape = RoundedCornerShape(22.dp),
                containerColor = colors.surface,
                titleContentColor = colors.onSurface,
                textContentColor = colors.onSurfaceVariant,
                title = { Text(if (isFolderUpload) "Upload Folder" else "Upload Files") },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Text(
                            text = "DESTINATION",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurfaceVariant,
                        )
                        Text(
                            text = shortenHomePath(pending.destinationPath).ifBlank { pending.destinationPath.ifBlank { "/" } },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurface,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        HorizontalDivider(color = colors.outline.copy(alpha = 0.7f))
                        if (isFolderUpload) {
                            Text(
                                text = uploadFolderSummary(pending.folderName),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = colors.onSurface,
                            )
                            Text(
                                text = "To: ${shortenHomePath(resultingFolderPath)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Text(
                                text = uploadFileCountLabel(pending.files.size),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = colors.onSurface,
                            )
                            Text(
                                text = uploadFileNamesPreview(pending.files.map { it.name }, maxNames = 5),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "IF FILES ALREADY EXIST",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurfaceVariant,
                        )
                        UploadConflictPolicy.entries.forEach { option ->
                            val selected = conflictPolicy == option
                            val title = when (option) {
                                UploadConflictPolicy.KEEP_BOTH -> "Keep both"
                                UploadConflictPolicy.REPLACE -> "Replace"
                                UploadConflictPolicy.SKIP -> "Skip"
                            }
                            val subtitle = when (option) {
                                UploadConflictPolicy.KEEP_BOTH -> "Upload with a new name"
                                UploadConflictPolicy.REPLACE -> "Overwrite existing files"
                                UploadConflictPolicy.SKIP -> "Leave existing files unchanged"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { conflictPolicy = option }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { conflictPolicy = option },
                                    modifier = Modifier.size(34.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = colors.onSurface,
                                    )
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { vm.startPendingUpload(conflictPolicy) },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Upload") }
                },
                dismissButton = {
                    TextButton(onClick = { vm.dismissPendingUpload() }) { Text("Cancel") }
                },
            )
        }

        renameTarget?.let { (targetPath, oldName, isDir) ->
            val cleanNew = renameInput.text.trim()
            val invalidRename = cleanNew.isBlank() || cleanNew == oldName ||
                cleanNew.contains("..") || cleanNew.contains("/") || cleanNew.contains("\\")
            val renameFocus = remember(targetPath) { FocusRequester() }
            val dismissRename = {
                parentKeyboard?.hide()
                focusManager.clearFocus(force = true)
                renameTarget = null
            }
            val submitRename = {
                if (!invalidRename) {
                    parentKeyboard?.hide()
                    focusManager.clearFocus(force = true)
                    vm.renameEntryInBrowser(currentPath, targetPath, cleanNew, isDir)
                    renameTarget = null
                    renameInput = TextFieldValue("")
                }
            }
            AlertDialog(
                onDismissRequest = dismissRename,
                shape = RoundedCornerShape(22.dp),
                containerColor = colors.surface,
                titleContentColor = colors.onSurface,
                textContentColor = colors.onSurfaceVariant,
                title = { Text(if (isDir) "Rename Folder" else "Rename File") },
                text = {
                    val dialogKeyboard = LocalSoftwareKeyboardController.current
                    LaunchedEffect(targetPath) {
                        delay(120)
                        runCatching { renameFocus.requestFocus() }
                        dialogKeyboard?.show()
                    }
                    DisposableEffect(targetPath) { onDispose { dialogKeyboard?.hide() } }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Current: $oldName",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        OutlinedTextField(
                            value = renameInput,
                            onValueChange = { renameInput = it },
                            label = { Text(if (isDir) "New folder name" else "New file name") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                dialogKeyboard?.hide()
                                submitRename()
                            }),
                            modifier = Modifier.fillMaxWidth().focusRequester(renameFocus),
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = submitRename,
                        enabled = !invalidRename,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Rename") }
                },
                dismissButton = { TextButton(onClick = dismissRename) { Text("Cancel") } },
            )
        }

        deleteTarget?.let { (targetPath, name, isDir) ->
            AlertDialog(
                onDismissRequest = { deleteTarget = null },
                shape = RoundedCornerShape(22.dp),
                containerColor = colors.surface,
                titleContentColor = colors.onSurface,
                textContentColor = colors.onSurfaceVariant,
                title = { Text(if (isDir) "Delete Folder?" else "Delete File?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isDir) {
                                "Permanently delete \"$name\" and all files inside it? This cannot be undone."
                            } else {
                                "Permanently delete \"$name\"? This cannot be undone."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurface,
                        )
                        Text(
                            text = shortenHomePath(targetPath),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            vm.deleteEntryInBrowser(currentPath, targetPath, name, isDir)
                            deleteTarget = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Delete") }
                },
                dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } },
            )
        }

        if (showSortModal) {
            val sortFieldLabel = when (sortField) {
                "date" -> "Date modified"
                "size" -> "Size"
                else -> "Name"
            }
            val ascHint = when (sortField) {
                "date" -> "Oldest first"
                "size" -> "Smallest first"
                else -> "A → Z"
            }
            val descHint = when (sortField) {
                "date" -> "Newest first"
                "size" -> "Largest first"
                else -> "Z → A"
            }
            AlertDialog(
                onDismissRequest = {
                    sortDropdownExpanded = false
                    showSortModal = false
                },
                shape = RoundedCornerShape(22.dp),
                containerColor = colors.surface,
                titleContentColor = colors.onSurface,
                textContentColor = colors.onSurfaceVariant,
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text("Sort By")
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        // Sort By Dropdown
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "SORT FIELD",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurfaceVariant,
                            )
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Surface(
                                    onClick = { sortDropdownExpanded = true },
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.surfaceVariant,
                                    border = BorderStroke(1.dp, colors.outline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = sortFieldLabel,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowDropDown,
                                            contentDescription = "Choose sort field",
                                            tint = colors.onSurfaceVariant,
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = sortDropdownExpanded,
                                    onDismissRequest = { sortDropdownExpanded = false },
                                    shape = RoundedCornerShape(14.dp),
                                    containerColor = colors.surfaceVariant,
                                    modifier = Modifier.border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
                                ) {
                                    listOf(
                                        "name" to "Name",
                                        "date" to "Date modified",
                                        "size" to "Size",
                                    ).forEach { (key, title) ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (sortField == key) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = if (sortField == key) colors.primary else colors.onSurface,
                                                )
                                            },
                                            onClick = {
                                                sortField = key
                                                if (key == "date" || key == "size") {
                                                    sortAscending = false
                                                } else {
                                                    sortAscending = true
                                                }
                                                sortDropdownExpanded = false
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        // Order: Two separate Ascending & Descending radio buttons
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "ORDER",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                // Ascending button
                                Surface(
                                    onClick = { sortAscending = true },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (sortAscending) colors.primaryContainer else colors.surfaceVariant,
                                    border = BorderStroke(
                                        1.dp,
                                        if (sortAscending) colors.primary else colors.outline,
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        RadioButton(
                                            selected = sortAscending,
                                            onClick = { sortAscending = true },
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Column {
                                            Text(
                                                text = "Ascending",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (sortAscending) colors.primary else colors.onSurface,
                                                maxLines = 1,
                                            )
                                            Text(
                                                text = ascHint,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }

                                // Descending button
                                Surface(
                                    onClick = { sortAscending = false },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (!sortAscending) colors.primaryContainer else colors.surfaceVariant,
                                    border = BorderStroke(
                                        1.dp,
                                        if (!sortAscending) colors.primary else colors.outline,
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        RadioButton(
                                            selected = !sortAscending,
                                            onClick = { sortAscending = false },
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Column {
                                            Text(
                                                text = "Descending",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (!sortAscending) colors.primary else colors.onSurface,
                                                maxLines = 1,
                                            )
                                            Text(
                                                text = descHint,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            sortDropdownExpanded = false
                            showSortModal = false
                        },
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Done") }
                },
            )
        }

        // Main Surface with list + sticky bottom Open bar
        if (isModal) {
            HorizontalDivider(color = colors.outline.copy(alpha = 0.6f))
        }
        Surface(
            color = colors.surface,
            shape = if (isModal) RoundedCornerShape(0.dp) else RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (isModal) Modifier else Modifier.imePadding().navigationBarsPadding()),
            ) {
                state.uploadProgress?.let { progress ->
                    val total = progress.totalFiles
                    val progressLabel = when {
                        total > 0 && progress.currentFileName.isNotBlank() ->
                            "Uploading ${progress.currentFileName} (${(progress.completedFiles + 1).coerceAtMost(total)}/$total)"
                        total > 0 -> "Uploading ${progress.completedFiles}/$total files"
                        progress.kind == UploadKind.FOLDER -> "Preparing folder..."
                        else -> "Uploading..."
                    }
                    val progressFraction = progress.fraction
                    val progressBytes = if (progress.currentFileTotalBytes > 0L) {
                        val pct = ((progress.currentFileUploadedBytes * 100L) / progress.currentFileTotalBytes).coerceIn(0L, 100L)
                        "${formatFileSize(progress.currentFileUploadedBytes)} / ${formatFileSize(progress.currentFileTotalBytes)} • $pct%"
                    } else if (progress.currentFileUploadedBytes > 0L) {
                        formatFileSize(progress.currentFileUploadedBytes)
                    } else ""
                    Surface(
                        color = colors.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = progressLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (progressBytes.isNotBlank()) {
                                        Text(
                                            text = progressBytes,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                TextButton(onClick = { vm.cancelUpload() }) {
                                    Text("Cancel", color = colors.error)
                                }
                            }
                            if (progressFraction != null) {
                                LinearProgressIndicator(
                                    progress = { progressFraction },
                                    color = colors.primary,
                                    trackColor = colors.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(99.dp)),
                                )
                            } else {
                                LinearProgressIndicator(
                                    color = colors.primary,
                                    trackColor = colors.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(99.dp)),
                                )
                            }
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(visible = showPathInput) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = customPath,
                            onValueChange = { customPath = it },
                            placeholder = { Text("/path/to/project", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { vm.openFolder(customPath) },
                            enabled = customPath.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                            shape = RoundedCornerShape(14.dp),
                        ) { Text("Open") }
                    }
                }

                // Preserve exact scroll position per directory (even across opening files & returning!)
                val initialScroll = remember { vm.getFolderScrollPosition(currentPath) }
                val listState = rememberLazyListState(
                    initialFirstVisibleItemIndex = initialScroll.first,
                    initialFirstVisibleItemScrollOffset = initialScroll.second,
                )
                var showRecents by remember { mutableStateOf(initialScroll.first == 0 && initialScroll.second < 16) }
                var lastBoundPath by remember { mutableStateOf(currentPath) }

                LaunchedEffect(currentPath) {
                    if (currentPath != lastBoundPath) {
                        lastBoundPath = currentPath
                        val (savedIdx, savedOff) = vm.getFolderScrollPosition(currentPath)
                        listState.scrollToItem(savedIdx, savedOff)
                        showRecents = savedIdx == 0 && savedOff < 16
                    }
                }
                LaunchedEffect(listState, currentPath) {
                    snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                        .collect { (idx, off) ->
                            vm.saveFolderScrollPosition(currentPath, idx, off)
                            if (idx == 0 && off == 0 && !showRecents) {
                                showRecents = true
                            }
                        }
                }

                // Smart scroll-aware RECENT collapse/expand (smooth hysteresis, zero jitter)
                val nestedScrollConnection = remember {
                    object : NestedScrollConnection {
                        private var accumDy = 0f
                        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                            val dy = available.y
                            if ((dy < 0f && accumDy > 0f) || (dy > 0f && accumDy < 0f)) {
                                accumDy = 0f
                            }
                            accumDy += dy
                            if (accumDy < -28f && showRecents) {
                                showRecents = false
                                accumDy = 0f
                            } else if (accumDy > 28f && !showRecents) {
                                showRecents = true
                                accumDy = 0f
                            }
                            return Offset.Zero
                        }
                    }
                }

                // Smartly animated collapsible RECENT section (hides on scroll down, returns on scroll up)
                androidx.compose.animation.AnimatedVisibility(
                    visible = !isModal && showRecents && state.projects.isNotEmpty(),
                    enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(180)),
                    exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(140)),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
                    ) {
                        Text(
                            text = "RECENT",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val uniqueRecents = remember(state.projects) {
                                val raw = state.projects.mapNotNull { proj ->
                                    val dir = (proj.canonical?.takeIf { it.isNotBlank() }
                                        ?: proj.worktree?.takeIf { it.isNotBlank() })?.trim()
                                        ?: return@mapNotNull null
                                    val base = proj.name?.trim()?.takeIf { it.isNotBlank() }
                                        ?: dir.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
                                            .ifBlank { if (dir.startsWith("/")) "/" else dir }
                                    Triple(dir, base, dir.trimEnd('/', '\\').lowercase())
                                }.distinctBy { it.third }.take(6)
                                val baseCounts = raw.groupingBy { it.second.lowercase() }.eachCount()
                                raw.map { (dir, base, _) ->
                                    val display = if ((baseCounts[base.lowercase()] ?: 0) > 1) {
                                        val segs = dir.trimEnd('/', '\\').split('/', '\\').filter { it.isNotBlank() }
                                        if (segs.size >= 2) "${segs[segs.size - 2]}/${segs.last()}" else base
                                    } else base
                                    dir to display
                                }
                            }
                            uniqueRecents.forEach { (dir, pName) ->
                                val isActive = dir.trimEnd('/', '\\').equals(state.activeWorkingDir.trimEnd('/', '\\'), ignoreCase = true)
                                Surface(
                                    onClick = { vm.openFolder(dir) },
                                    color = if (isActive) colors.primaryContainer else colors.surfaceVariant,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isActive) colors.primary else colors.outline,
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.FolderOpen,
                                            contentDescription = null,
                                            tint = if (isActive) colors.primary else colors.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = pName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (isActive) colors.primary else colors.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = colors.outline, modifier = Modifier.padding(top = 2.dp))
                    }
                }

                // Pinned BROWSE header (Refresh + Sort By) & Breadcrumbs (always stays visible!)
                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = if (!isModal && showRecents && state.projects.isNotEmpty()) 4.dp else 8.dp,
                            bottom = 5.dp,
                        ),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "BROWSE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        // Inline Search toggle button (filters current folder by name or .ext)
                        val searchActive = showBrowseSearch || trimmedBrowseQuery.isNotEmpty()
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (searchActive) colors.primaryContainer else colors.surfaceVariant,
                            modifier = Modifier
                                .height(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    if (showBrowseSearch) {
                                        browseSearchQuery = ""
                                        showBrowseSearch = false
                                    } else {
                                        showBrowseSearch = true
                                    }
                                },
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = if (showBrowseSearch) "Close folder search" else "Filter current folder",
                                    tint = if (searchActive) colors.primary else colors.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                        // Refresh directory button (with "Refreshed" toast)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.surfaceVariant,
                            modifier = Modifier
                                .height(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { vm.browseFolder(currentPath, showRefreshedToast = true) },
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (state.isRefreshingFolder) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 1.8.dp,
                                        color = colors.primary,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Refresh directory",
                                        tint = colors.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                        // Sort By button (opens Sort Modal)
                        val shortSortLabel = when (sortField) {
                            "date" -> "Date"
                            "size" -> "Size"
                            else -> "Name"
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (sortField != "name" || !sortAscending) colors.primaryContainer else colors.surfaceVariant,
                            modifier = Modifier
                                .height(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showSortModal = true },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = "Sort by",
                                    tint = if (sortField != "name" || !sortAscending) colors.primary else colors.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = shortSortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (sortField != "name" || !sortAscending) colors.primary else colors.onSurfaceVariant,
                                )
                                Icon(
                                    imageVector = if (sortAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                    contentDescription = if (sortAscending) "Ascending" else "Descending",
                                    tint = if (sortField != "name" || !sortAscending) colors.primary else colors.onSurfaceVariant,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                    AnimatedVisibility(
                        visible = showBrowseSearch,
                        enter = fadeIn(tween(150)) + expandVertically(tween(180)),
                        exit = fadeOut(tween(120)) + shrinkVertically(tween(150)),
                    ) {
                        val totalCandidates = baseSubdirs.size + baseFiles.size
                        val matchedCount = visibleSubdirs.size + visibleFiles.size
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.surfaceVariant,
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(15.dp),
                                )
                                BasicTextField(
                                    value = browseSearchQuery,
                                    onValueChange = { browseSearchQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(color = colors.onSurface),
                                    cursorBrush = SolidColor(colors.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            parentKeyboard?.hide()
                                            focusManager.clearFocus()
                                        },
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(browseSearchFocus),
                                    decorationBox = { innerTextField ->
                                        Box(contentAlignment = Alignment.CenterStart) {
                                            if (browseSearchQuery.isEmpty()) {
                                                Text(
                                                    text = "Filter files, folders, or .ext...",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.onSurfaceVariant.copy(alpha = 0.7f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            innerTextField()
                                        }
                                    },
                                )
                                if (trimmedBrowseQuery.isNotEmpty()) {
                                    Text(
                                        text = "$matchedCount/$totalCandidates",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (matchedCount == 0) colors.error else colors.onSurfaceVariant,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            if (browseSearchQuery.isNotEmpty()) {
                                                browseSearchQuery = ""
                                            } else {
                                                showBrowseSearch = false
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = if (browseSearchQuery.isNotEmpty()) "Clear filter" else "Close filter",
                                        tint = colors.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(breadcrumbScroll),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (breadcrumbs.isEmpty()) {
                                Text(
                                    text = "(server default)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onSurfaceVariant,
                                )
                            } else {
                                breadcrumbs.forEachIndexed { idx, (label, path) ->
                                    val isLast = idx == breadcrumbs.lastIndex
                                    Surface(
                                        onClick = { if (!isLast) vm.browseFolder(path) },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isLast) colors.primaryContainer.copy(alpha = 0.75f) else colors.surfaceVariant.copy(alpha = 0.85f),
                                        border = BorderStroke(
                                            width = 1.dp,
                                            color = if (isLast) colors.primary.copy(alpha = 0.55f) else colors.outline.copy(alpha = 0.55f),
                                        ),
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (isLast) colors.primary else colors.onSurface,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                    if (!isLast && label != "/") {
                                        Text("/", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant.copy(alpha = 0.7f))
                                    }
                                }
                            }
                        }
                        if (hiddenCount > 0) {
                            Surface(
                                onClick = { showHidden = !showHidden },
                                shape = RoundedCornerShape(8.dp),
                                color = if (showHidden) colors.primaryContainer else colors.surfaceVariant,
                            ) {
                                Text(
                                    text = if (showHidden) "Hide .*" else "+$hiddenCount hidden",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (showHidden) colors.primary else colors.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                )
                            }
                        }
                        if (parentPath.isNotBlank()) {
                            Surface(
                                onClick = { vm.browseFolder(parentPath) },
                                shape = RoundedCornerShape(8.dp),
                                color = colors.surfaceVariant,
                            ) {
                                Text(
                                    text = "↑ Up",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.onSurface,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .then(if (isModal) Modifier else Modifier.nestedScroll(nestedScrollConnection)),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (visibleSubdirs.isEmpty() && visibleFiles.isEmpty()) {
                        item(key = "browse_empty") {
                            Surface(
                                color = colors.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = when {
                                            trimmedBrowseQuery.isNotEmpty() && hiddenSearchMatchCount > 0 ->
                                                "No matches for \"$trimmedBrowseQuery\" ($hiddenSearchMatchCount in hidden)"
                                            trimmedBrowseQuery.isNotEmpty() ->
                                                "No matches for \"$trimmedBrowseQuery\""
                                            hiddenCount > 0 && !showHidden ->
                                                "No visible items ($hiddenCount hidden)"
                                            else -> "Empty folder"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (trimmedBrowseQuery.isNotEmpty() && hiddenSearchMatchCount > 0 && !showHidden) {
                                        Surface(
                                            onClick = { showHidden = true },
                                            shape = RoundedCornerShape(8.dp),
                                            color = colors.primaryContainer,
                                        ) {
                                            Text(
                                                text = "Show hidden",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.primary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Folders first
                        items(visibleSubdirs, key = { "dir_${it.path.ifBlank { it.name }}" }) { entry ->
                            val label = cleanEntryLabel(entry)
                            val sep = if (currentPath.contains("\\")) "\\" else "/"
                            val full = when {
                                entry.path.startsWith("/") || (entry.path.length >= 2 && entry.path[1] == ':') -> entry.path.trimEnd('/', '\\')
                                currentPath.isBlank() -> label
                                else -> "${currentPath.trimEnd('/', '\\')}$sep$label"
                            }
                            Surface(
                                color = colors.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = { vm.browseFolder(full) },
                                            onLongClick = { menuExpandedPath = full },
                                        )
                                        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        tint = if (label.startsWith(".")) colors.onSurfaceVariant.copy(alpha = 0.6f) else colors.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (label.startsWith(".")) colors.onSurfaceVariant else colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.onSurfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Box(contentAlignment = Alignment.Center) {
                                        IconButton(
                                            onClick = { menuExpandedPath = full },
                                            modifier = Modifier.size(34.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.MoreVert,
                                                contentDescription = "Folder options",
                                                tint = colors.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = menuExpandedPath == full,
                                            onDismissRequest = { menuExpandedPath = null },
                                            shape = RoundedCornerShape(18.dp),
                                            containerColor = colors.surfaceVariant,
                                            modifier = Modifier.border(1.dp, colors.outline, RoundedCornerShape(18.dp)),
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Rename", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                                                leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = colors.onSurface, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    menuExpandedPath = null
                                                    renameInput = TextFieldValue(label, selection = TextRange(label.length))
                                                    renameTarget = Triple(full, label, true)
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Copy Path", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, tint = colors.onSurface, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    menuExpandedPath = null
                                                    clipboard.setText(AnnotatedString(full))
                                                    vm.showToast("Path copied")
                                                },
                                            )
                                            HorizontalDivider(color = colors.outline, modifier = Modifier.padding(vertical = 2.dp))
                                            DropdownMenuItem(
                                                text = { Text("Delete", style = MaterialTheme.typography.bodyMedium, color = colors.error) },
                                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = colors.error, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    menuExpandedPath = null
                                                    deleteTarget = Triple(full, label, true)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Files below folders
                        items(visibleFiles, key = { "file_${it.path.ifBlank { it.name }}" }) { entry ->
                            val label = cleanEntryLabel(entry)
                            val sep = if (currentPath.contains("\\")) "\\" else "/"
                            val full = when {
                                entry.path.startsWith("/") || (entry.path.length >= 2 && entry.path[1] == ':') -> entry.path
                                currentPath.isBlank() -> label
                                else -> "${currentPath.trimEnd('/', '\\')}$sep$label"
                            }
                            val isOpeningThis = state.openingFilePath == full
                            Surface(
                                color = colors.surfaceVariant.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = {
                                                if (state.openingFilePath == null) {
                                                    vm.openFileInBrowser(full, label, forceExternal = false, share = false)
                                                }
                                            },
                                            onLongClick = { menuExpandedPath = full },
                                        )
                                        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    if (isOpeningThis) {
                                        val frac = state.openingFileFraction
                                        if (frac != null) {
                                            CircularProgressIndicator(
                                                progress = { frac },
                                                modifier = Modifier.size(17.dp),
                                                strokeWidth = 2.dp,
                                                color = colors.primary,
                                            )
                                        } else {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(17.dp),
                                                strokeWidth = 2.dp,
                                                color = colors.primary,
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = fileIconFor(label),
                                            contentDescription = null,
                                            tint = if (label.startsWith(".")) colors.onSurfaceVariant.copy(alpha = 0.55f) else colors.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    val meta = state.folderEntryMeta[label]
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (label.startsWith(".")) colors.onSurfaceVariant else colors.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val progressText = if (isOpeningThis) state.openingFileProgress else null
                                        if (!progressText.isNullOrBlank()) {
                                            Text(
                                                text = progressText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        } else if (meta != null) {
                                            val metaStr = buildString {
                                                append(formatFileSize(meta.sizeBytes))
                                                val d = formatShortDate(meta.modifiedEpochSec)
                                                if (d.isNotBlank()) {
                                                    append(" • ")
                                                    append(d)
                                                }
                                            }
                                            Text(
                                                text = metaStr,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onSurfaceVariant.copy(alpha = 0.8f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Box(contentAlignment = Alignment.Center) {
                                        if (isOpeningThis) {
                                            IconButton(
                                                onClick = { vm.cancelOpenFile() },
                                                modifier = Modifier.size(34.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Cancel",
                                                    tint = colors.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        } else {
                                            IconButton(
                                                onClick = { menuExpandedPath = full },
                                                modifier = Modifier.size(34.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.MoreVert,
                                                    contentDescription = "File options",
                                                    tint = colors.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                        DropdownMenu(
                                            expanded = menuExpandedPath == full,
                                            onDismissRequest = { menuExpandedPath = null },
                                            shape = RoundedCornerShape(18.dp),
                                            containerColor = colors.surfaceVariant,
                                            modifier = Modifier.border(1.dp, colors.outline, RoundedCornerShape(18.dp)),
                                        ) {
                                            if (onAttachFileToChat != null) {
                                                DropdownMenuItem(
                                                    text = { Text("Insert @path in Chat", style = MaterialTheme.typography.bodyMedium, color = colors.primary, fontWeight = FontWeight.Medium) },
                                                    leadingIcon = { Icon(Icons.Rounded.Add, null, tint = colors.primary, modifier = Modifier.size(18.dp)) },
                                                    onClick = {
                                                        menuExpandedPath = null
                                                        val base = state.activeWorkingDir.trim().trimEnd('/', '\\')
                                                        val rel = if (base.isNotBlank() && full.startsWith(base) && full.length > base.length && (full[base.length] == '/' || full[base.length] == '\\')) {
                                                            full.substring(base.length + 1)
                                                        } else {
                                                            full
                                                        }
                                                        onAttachFileToChat(rel)
                                                    },
                                                )
                                                HorizontalDivider(color = colors.outline, modifier = Modifier.padding(vertical = 2.dp))
                                            }
                                            DropdownMenuItem(
                                                text = { Text("Open / Edit", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                                                leadingIcon = { Icon(Icons.Rounded.EditNote, null, tint = colors.primary, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    menuExpandedPath = null
                                                    vm.openFileInBrowser(full, label, forceExternal = false, share = false)
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Open with...", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = colors.onSurface, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    menuExpandedPath = null
                                                    vm.openFileInBrowser(full, label, forceExternal = true, share = false)
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Share", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                                                leadingIcon = { Icon(Icons.Rounded.Share, null, tint = colors.onSurface, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    menuExpandedPath = null
                                                    vm.openFileInBrowser(full, label, forceExternal = true, share = true)
                                                },
                                            )
                                            HorizontalDivider(color = colors.outline, modifier = Modifier.padding(vertical = 2.dp))
                                            DropdownMenuItem(
                                                text = { Text("Rename", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                                                leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = colors.onSurface, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    menuExpandedPath = null
                                                    renameInput = TextFieldValue(label, selection = TextRange(label.length))
                                                    renameTarget = Triple(full, label, false)
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Copy Path", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, tint = colors.onSurface, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    menuExpandedPath = null
                                                    clipboard.setText(AnnotatedString(full))
                                                    vm.showToast("Path copied")
                                                },
                                            )
                                            HorizontalDivider(color = colors.outline, modifier = Modifier.padding(vertical = 2.dp))
                                            DropdownMenuItem(
                                                text = { Text("Delete", style = MaterialTheme.typography.bodyMedium, color = colors.error) },
                                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = colors.error, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    menuExpandedPath = null
                                                    deleteTarget = Triple(full, label, false)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Sticky Bottom Open Bar (full-screen workspace switcher only)
                if (!isModal) {
                    HorizontalDivider(color = colors.outline)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surface)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentFolderName,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = shortenHomePath(currentPath),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Button(
                            onClick = { vm.openFolder(currentPath) },
                            enabled = currentPath.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Open", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UndoPickerSheet(state: AppUiState, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    var revertFiles by remember { mutableStateOf(true) }
    val userMessages = remember(state.messages) {
        state.messages.filter { it.type == "user" }.reversed()
    }

    PickerModalDialog(
        title = "Undo / Revert",
        onDismiss = { vm.closeUndoPicker() },
    ) {
        Text(
            text = "Choose a message to undo back to (reverts that message and everything after it).",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )

            // If a revert is already staged, offer immediate /redo (Restore) or Keep
            if (state.stagedRevertMessageId != null) {
                Surface(
                    color = colors.primaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, colors.primary.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Undo staged",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onPrimaryContainer,
                            )
                            Text(
                                text = "Tap Redo to restore reverted messages & files.",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onPrimaryContainer.copy(alpha = 0.85f),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { vm.redoRevert() },
                                shape = RoundedCornerShape(10.dp),
                            ) { Text("Redo") }
                            Button(
                                onClick = { vm.commitStagedUndo() },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                shape = RoundedCornerShape(10.dp),
                            ) { Text("Keep") }
                        }
                    }
                }
            }

            // Toggle: also revert file changes
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceVariant)
                    .clickable { revertFiles = !revertFiles }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Revert file changes too", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = colors.onSurface)
                    Text("Restores workspace files to before the selected turn", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
                androidx.compose.material3.Switch(
                    checked = revertFiles,
                    onCheckedChange = { revertFiles = it },
                    colors = claudeSwitchColors(),
                )
            }

            if (userMessages.isEmpty()) {
                Text(
                    text = "No user messages to undo in this chat.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .nestedScroll(rememberConsumeVerticalScroll()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(userMessages.size, key = { userMessages[it].id }) { idx ->
                        val msg = userMessages[idx]
                        val turnNumber = userMessages.size - idx
                        val preview = msg.text.trim().ifBlank {
                            msg.parts.filterIsInstance<com.darkboyjyoti.opencode.data.ChatPart.Text>()
                                .joinToString(" ") { it.text }.trim().ifBlank { "(attachment)" }
                        }
                        Surface(
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { vm.undoToMessage(msg.id, preview, revertFiles) },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (idx == 0) "Turn #$turnNumber · Latest" else "Turn #$turnNumber",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (idx == 0) colors.primary else colors.onSurfaceVariant,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = preview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "Undo",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(start = 10.dp),
                                )
                            }
                        }
                    }
                }
            }
    }
}

@Composable
fun PluginsManagerSheet(state: AppUiState, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    var installInput by remember { mutableStateOf("") }
    var removeConfirmId by remember { mutableStateOf<String?>(null) }
    var updateConfirmPlugin by remember { mutableStateOf<PluginEntry?>(null) }
    var showUpdateAllConfirm by remember { mutableStateOf(false) }

    removeConfirmId?.let { pluginId ->
        AlertDialog(
            onDismissRequest = { removeConfirmId = null },
            shape = RoundedCornerShape(22.dp),
            containerColor = colors.surface,
            title = { Text("Remove Plugin?") },
            text = {
                Text(
                    text = "Remove \"$pluginId\" from your OpenCode global configuration?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.removePlugin(pluginId)
                        removeConfirmId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removeConfirmId = null }) { Text("Cancel") } },
        )
    }

    val updatesAvailableCount = remember(state.plugins) {
        state.plugins.count { !it.isLocal && it.hasUpdate }
    }
    updateConfirmPlugin?.let { plugin ->
        AlertDialog(
            onDismissRequest = { updateConfirmPlugin = null },
            shape = RoundedCornerShape(22.dp),
            containerColor = colors.surface,
            title = { Text("Update Plugin?") },
            text = {
                Text(
                    text = "Update \"${plugin.name}\" to the latest available version?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.updatePlugin(plugin.updateTarget)
                        updateConfirmPlugin = null
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Update") }
            },
            dismissButton = { TextButton(onClick = { updateConfirmPlugin = null }) { Text("Cancel") } },
        )
    }

    if (showUpdateAllConfirm) {
        val count = state.plugins.count { !it.isLocal && it.hasUpdate }
        AlertDialog(
            onDismissRequest = { showUpdateAllConfirm = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = colors.surface,
            title = { Text("Update All Plugins?") },
            text = {
                Text(
                    text = "Update all $count plugins with available updates?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.updatePlugin(null)
                        showUpdateAllConfirm = false
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Update All") }
            },
            dismissButton = { TextButton(onClick = { showUpdateAllConfirm = false }) { Text("Cancel") } },
        )
    }

    PickerModalDialog(
        title = "Plugins",
        headerActions = {
            IconButton(
                onClick = { vm.refreshPlugins() },
                enabled = !state.isLoadingPlugins && !state.pluginActionBusy,
                modifier = Modifier.size(32.dp),
            ) {
                if (state.isLoadingPlugins) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 1.8.dp,
                        color = colors.primary,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh plugins",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            IconButton(
                onClick = { vm.checkPluginUpdates() },
                enabled = !state.pluginActionBusy && !state.isLoadingPlugins,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdateAlt,
                    contentDescription = "Check plugin updates",
                    tint = if (updatesAvailableCount > 0) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.size(17.dp),
                )
            }
        },
        onDismiss = { vm.closePluginsManager() },
    ) {
        // Install bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = installInput,
                onValueChange = { installInput = it },
                placeholder = { Text("package or @scope/plugin", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                enabled = !state.pluginActionBusy,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = {
                    val pkg = installInput.trim()
                    if (pkg.isNotBlank()) {
                        vm.installPlugin(pkg)
                        installInput = ""
                    }
                },
                enabled = installInput.isNotBlank() && !state.pluginActionBusy,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Add")
            }
        }

        // Show compact Update All chip only when 2+ updates are available
        if (updatesAvailableCount >= 2) {
            FilledTonalButton(
                onClick = { showUpdateAllConfirm = true },
                enabled = !state.pluginActionBusy,
                shape = RoundedCornerShape(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.height(34.dp),
            ) {
                Icon(Icons.Rounded.SystemUpdateAlt, null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Update all ($updatesAvailableCount)",
                    maxLines = 1,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }

        // Status banner if busy or status message exists
        state.pluginStatusMessage?.takeIf { it.isNotBlank() }?.let { msg ->
            Surface(
                color = colors.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.pluginActionBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = colors.primary)
                    }
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        HorizontalDivider(color = colors.outline)

        // Installed / Configured Plugins List
        val loadFailed = state.pluginStatusMessage?.startsWith("Could not load plugins", ignoreCase = true) == true
        when {
            state.isLoadingPlugins && state.plugins.isEmpty() -> {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = colors.primary)
                    Spacer(Modifier.width(10.dp))
                    Text("Loading plugins...", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
            state.plugins.isEmpty() && loadFailed -> {
                Surface(
                    color = colors.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Couldn't load plugins.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { vm.refreshPlugins() },
                            enabled = !state.isLoadingPlugins && !state.pluginActionBusy,
                        ) {
                            Text("Retry", maxLines = 1)
                        }
                    }
                }
            }
            state.plugins.isEmpty() -> {
                Surface(
                    color = colors.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No plugins installed yet. Add a package name above or place local plugins in ~/.config/opencode/plugins/.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.plugins.forEach { plugin ->
                        Surface(
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Extension,
                                    contentDescription = null,
                                    tint = if (plugin.enabled) colors.primary else colors.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = plugin.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = if (plugin.enabled) colors.onSurface else colors.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val sub = listOf(plugin.version, plugin.source).filter { it.isNotBlank() }.joinToString(" • ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                val canUpdatePlugin = !plugin.isLocal && plugin.hasUpdate
                                IconButton(
                                    onClick = { updateConfirmPlugin = plugin },
                                    enabled = canUpdatePlugin && !state.pluginActionBusy,
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SystemUpdateAlt,
                                        contentDescription = if (canUpdatePlugin) "Update available" else "No update available",
                                        tint = if (canUpdatePlugin) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.28f),
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { removeConfirmId = plugin.id },
                                    enabled = !state.pluginActionBusy,
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = "Remove plugin",
                                        tint = colors.error,
                                        modifier = Modifier.size(17.dp),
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

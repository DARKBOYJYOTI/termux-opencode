package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.darkboyjyoti.opencode.data.FsEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private val drivePath = Regex("^[A-Za-z]:[/\\\\]")

internal fun serverEntryPath(folder: String, entry: FsEntry, searching: Boolean): String {
    val path = entry.path.ifBlank { entry.name }
    if (path.startsWith("/") || drivePath.containsMatchIn(path) || folder.isBlank()) return path
    val relative = if (searching) path else entry.name.ifBlank { path.substringAfterLast('/') }
    return folder.trimEnd('/', '\\') + (if ('\\' in folder) "\\" else "/") + relative
}

private fun FsEntry.directory() = type == "directory" || type == "dir"

private fun serverAttachmentIcon(name: String): ImageVector {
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

@Composable
internal fun ServerAttachmentDialog(
    root: String,
    load: suspend (String, String) -> Pair<String, List<FsEntry>>,
    attach: (List<String>) -> Boolean,
    dismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val searchFocus = remember { FocusRequester() }
    var folder by remember(root) { mutableStateOf(root) }
    var selected by remember(root) { mutableStateOf(listOf<String>()) }
    var query by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var sortDescending by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var entries by remember { mutableStateOf<List<FsEntry>?>(null) }
    var error by remember { mutableStateOf(false) }
    val breadcrumbScroll = rememberScrollState()

    LaunchedEffect(folder, query, retry) {
        entries = null
        error = false
        try {
            if (query.isNotBlank()) delay(250)
            val (resolved, results) = load(folder, query.trim())
            if (folder.isBlank() && resolved.isNotBlank()) {
                folder = resolved
            } else {
                val base = compareBy<FsEntry> { !it.directory() }
                val byLabel: Comparator<FsEntry> = compareBy { it.name.ifBlank { it.path }.lowercase() }
                entries = results.sortedWith(
                    if (sortDescending) base.then(byLabel.reversed()) else base.then(byLabel)
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = true
        }
    }

    LaunchedEffect(folder) {
        if (query.isNotEmpty()) query = ""
    }
    LaunchedEffect(showSearch) {
        if (showSearch) {
            delay(80)
            runCatching { searchFocus.requestFocus() }
            keyboard?.show()
        } else {
            keyboard?.hide()
            focusManager.clearFocus()
        }
    }
    LaunchedEffect(folder, breadcrumbScroll.maxValue) {
        breadcrumbScroll.scrollTo(breadcrumbScroll.maxValue)
    }

    val currentFolderName = remember(folder) {
        folder.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifBlank { folder.ifBlank { "/" } }
    }
    val parentPath = remember(folder) {
        val trimmed = folder.trimEnd('/', '\\')
        val idx = maxOf(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'))
        if (idx > 0) trimmed.substring(0, idx) else if (idx == 0 && trimmed.length > 1) "/" else ""
    }
    val breadcrumbs = remember(folder) {
        if (folder.isBlank()) emptyList()
        else {
            val windows = folder.contains("\\")
            val sep = if (windows) "\\" else "/"
            val parts = folder.split('/', '\\').filter { it.isNotBlank() }
            val result = mutableListOf<Pair<String, String>>()
            if (!windows && folder.startsWith("/")) result.add("/" to "/")
            var acc = ""
            parts.forEach { part ->
                acc = when {
                    acc.isEmpty() && !windows && folder.startsWith("/") -> "/$part"
                    acc.isEmpty() -> part
                    else -> "$acc$sep$part"
                }
                result.add(part to acc)
            }
            result
        }
    }

    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = true,
        ),
    ) {
        ConfigureEdgeToEdgeDialogWindow()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = dismiss,
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = colors.surface,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .fillMaxHeight(0.86f)
                    .border(1.dp, colors.outline, RoundedCornerShape(24.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Attach server files",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "$currentFolderName · ${shortenHomePath(folder)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Surface(
                            onClick = dismiss,
                            shape = CircleShape,
                            color = colors.surfaceVariant,
                        ) {
                            Box(
                                modifier = Modifier.size(32.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close server files",
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 5.dp),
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
                            val searchActive = showSearch || query.isNotBlank()
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (searchActive) colors.primaryContainer else colors.surfaceVariant,
                                modifier = Modifier
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        if (showSearch) {
                                            query = ""
                                            showSearch = false
                                        } else {
                                            showSearch = true
                                        }
                                    },
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = if (showSearch) "Close folder search" else "Filter current folder",
                                        tint = if (searchActive) colors.primary else colors.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = colors.surfaceVariant,
                                modifier = Modifier
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { retry++ },
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (entries == null && !error) {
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
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (sortDescending) colors.primaryContainer else colors.surfaceVariant,
                                    modifier = Modifier
                                        .height(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showSortMenu = true },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                                            contentDescription = "Sort by",
                                            tint = if (sortDescending) colors.primary else colors.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = if (sortDescending) "Z–A" else "A–Z",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = if (sortDescending) colors.primary else colors.onSurfaceVariant,
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false },
                                    shape = RoundedCornerShape(16.dp),
                                    containerColor = colors.surfaceVariant,
                                    modifier = Modifier.border(1.dp, colors.outline, RoundedCornerShape(16.dp)),
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Name A–Z", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                                        onClick = { sortDescending = false; showSortMenu = false },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Name Z–A", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                                        onClick = { sortDescending = true; showSortMenu = false },
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = showSearch,
                            enter = fadeIn(tween(150)) + expandVertically(tween(180)),
                            exit = fadeOut(tween(120)) + shrinkVertically(tween(150)),
                        ) {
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
                                        value = query,
                                        onValueChange = { query = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(color = colors.onSurface),
                                        cursorBrush = SolidColor(colors.primary),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(
                                            onSearch = {
                                                keyboard?.hide()
                                                focusManager.clearFocus()
                                            },
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .focusRequester(searchFocus),
                                        decorationBox = { innerTextField ->
                                            Box(contentAlignment = Alignment.CenterStart) {
                                                if (query.isEmpty()) {
                                                    Text(
                                                        text = "Search files...",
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
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                if (query.isNotEmpty()) query = "" else showSearch = false
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = if (query.isNotEmpty()) "Clear filter" else "Close filter",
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
                                            onClick = { if (!isLast) folder = path },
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
                            if (parentPath.isNotBlank()) {
                                Surface(
                                    onClick = { folder = parentPath },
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

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        when {
                            error -> Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "Unable to load files",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                                TextButton(onClick = { retry++ }) { Text("Retry") }
                            }
                            entries == null -> LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            )
                            entries.isNullOrEmpty() -> Surface(
                                color = colors.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = if (query.isBlank()) "Empty folder" else "No matches for \"${query.trim()}\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                            else -> LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(
                                    items = entries.orEmpty(),
                                    key = { "entry_${it.path.ifBlank { it.name }}_${it.type}" },
                                ) { entry ->
                                    val path = serverEntryPath(folder, entry, query.isNotBlank())
                                    val label = entry.name.trim().trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
                                        .ifBlank { entry.path.trim().trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\') }
                                        .ifBlank { path }
                                    val isDir = entry.directory()
                                    val checked = path in selected
                                    Surface(
                                        color = if (checked) colors.primaryContainer.copy(alpha = 0.65f) else colors.surfaceVariant.copy(alpha = 0.72f),
                                        shape = RoundedCornerShape(12.dp),
                                        border = if (checked) BorderStroke(1.dp, colors.primary.copy(alpha = 0.55f)) else null,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    when {
                                                        isDir -> folder = path
                                                        checked -> selected = selected - path
                                                        else -> selected = selected + path
                                                    }
                                                }
                                                .padding(horizontal = 14.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (isDir) Icons.Rounded.FolderOpen else serverAttachmentIcon(label),
                                                contentDescription = null,
                                                tint = if (isDir) colors.primary else colors.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = colors.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (query.isNotBlank() && entry.path.isNotBlank() && entry.path != label) {
                                                    Text(
                                                        text = entry.path,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.onSurfaceVariant.copy(alpha = 0.8f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            if (isDir) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ChevronRight,
                                                    contentDescription = null,
                                                    tint = colors.onSurfaceVariant.copy(alpha = 0.65f),
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            } else if (checked) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = "Selected",
                                                    tint = colors.primary,
                                                    modifier = Modifier.size(19.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TextButton(
                            onClick = dismiss,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("Cancel", color = colors.onSurfaceVariant)
                        }
                        Button(
                            onClick = { if (attach(selected)) dismiss() },
                            enabled = selected.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary,
                            ),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text(if (selected.isEmpty()) "Attach" else "Attach (${selected.size})")
                        }
                    }
                }
            }
        }
    }
}

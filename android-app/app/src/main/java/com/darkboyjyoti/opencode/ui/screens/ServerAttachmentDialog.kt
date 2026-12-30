package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ServerAttachmentDialog(
    root: String,
    load: suspend (String, String) -> Pair<String, List<FsEntry>>,
    attach: (List<String>) -> Boolean,
    dismiss: () -> Unit,
) {
    var folder by remember(root) { mutableStateOf(root) }
    var selected by remember(root) { mutableStateOf(listOf<String>()) }
    var manual by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var query by remember(folder) { mutableStateOf("") }
    var retry by remember { mutableIntStateOf(0) }
    var entries by remember(folder, query, retry) { mutableStateOf<List<FsEntry>?>(null) }
    var error by remember(folder, query, retry) { mutableStateOf(false) }
    LaunchedEffect(folder, query, retry, manual) {
        if (manual) return@LaunchedEffect
        entries = null
        error = false
        try {
            if (query.isNotBlank()) delay(250)
            val (resolved, results) = load(folder, query.trim())
            if (folder.isBlank() && resolved.isNotBlank()) {
                folder = resolved
            } else {
                entries = results.sortedWith(compareBy<FsEntry> { !it.directory() }.thenBy { it.name.lowercase() })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = true
        }
    }
    val paths = if (manual && input.isNotBlank()) (selected + input.trim()).distinct() else selected
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Attach server files") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !manual, onClick = { manual = false }, label = { Text("Browse") })
                    FilterChip(selected = manual, onClick = { manual = true }, label = { Text("Enter path") })
                }
                if (manual) {
                    OutlinedTextField(
                        value = input, onValueChange = { input = it },
                        label = { Text("Relative or absolute path") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    Text(if (root.isBlank()) "Enter an absolute server path" else "Relative to $root",
                        style = MaterialTheme.typography.labelSmall, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                } else {
                    val windows = drivePath.containsMatchIn(folder)
                    val sep = if ('\\' in folder) "\\" else "/"
                    val crumbs = folder.replace('\\', '/').split('/').filter { it.isNotEmpty() }
                    val scroll = rememberScrollState()
                    LaunchedEffect(folder, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
                    Row(Modifier.fillMaxWidth().horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
                        if (!windows) TextButton(onClick = { folder = "/" }) { Text("/") }
                        crumbs.forEachIndexed { index, name ->
                            if (index > 0) Text("›")
                            TextButton(onClick = {
                                val path = crumbs.take(index + 1).joinToString(sep)
                                folder = if (windows) path + (if (index == 0) sep else "") else "/$path"
                            }) { Text(name, maxLines = 1) }
                        }
                    }
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, label = { Text("Search files") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    when {
                        error -> TextButton(onClick = { retry++ }) { Text("Unable to load files. Retry") }
                        entries == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        entries.isNullOrEmpty() -> Text(if (query.isBlank()) "Empty folder" else "No matches")
                        else -> key(folder, query) {
                            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
                                items(entries.orEmpty()) { entry ->
                                    val path = serverEntryPath(folder, entry, query.isNotBlank())
                                    val checked = path in selected
                                    Row(
                                        Modifier.fillMaxWidth().clickable {
                                            when {
                                                entry.directory() -> folder = path
                                                checked -> selected = selected - path
                                                else -> selected = selected + path
                                            }
                                        }.heightIn(min = 48.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        if (entry.directory()) Icon(Icons.Rounded.FolderOpen, "Folder")
                                        else Checkbox(checked, onCheckedChange = null)
                                        Text(if (query.isBlank()) entry.name.ifBlank { path } else entry.path.ifBlank { path },
                                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = paths.isNotEmpty(),
                onClick = { if (attach(paths)) dismiss() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                ),
                shape = CircleShape,
            ) {
                Text(if (paths.isEmpty()) "Attach" else "Attach (${paths.size})")
            }
        },
        dismissButton = {
            TextButton(
                onClick = dismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.secondary),
            ) { Text("Cancel") }
        },
    )
}

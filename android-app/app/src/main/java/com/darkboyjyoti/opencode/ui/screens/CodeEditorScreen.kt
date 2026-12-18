package com.darkboyjyoti.opencode.ui.screens

import android.graphics.Typeface
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import io.github.rosemoe.sora.event.ContentChangeEvent
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.EditorSearcher
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme

internal fun shortenHomePath(path: String): String {
    val p = path.trim()
    if (p.isBlank()) return "(server default)"
    return when {
        p == "/data/data/com.termux/files/home" -> "~"
        p.startsWith("/data/data/com.termux/files/home/") -> "~" + p.removePrefix("/data/data/com.termux/files/home")
        p == "/root" -> "~"
        p.startsWith("/root/") -> "~" + p.removePrefix("/root")
        else -> {
            val m = Regex("^/home/[^/]+(/.*)?$").find(p)
            if (m != null) "~" + (m.groupValues[1]) else p
        }
    }
}

private val CODING_SYMBOLS = listOf(
    "Tab" to "    ",
    "{" to "{",
    "}" to "}",
    "(" to "(",
    ")" to ")",
    "[" to "[",
    "]" to "]",
    "<" to "<",
    ">" to ">",
    "=" to "=",
    "\"" to "\"",
    "'" to "'",
    ";" to ";",
    ":" to ":",
    "/" to "/",
    "\\" to "\\",
)

@Composable
fun CodeEditorScreen(state: AppUiState, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    val editorState = state.editorFile

    var editorRef by remember { mutableStateOf<CodeEditor?>(null) }
    var isDirty by remember(editorState.path, editorState.version) { mutableStateOf(false) }
    var canUndo by remember { mutableStateOf(false) }
    var canRedo by remember { mutableStateOf(false) }
    var wordWrap by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var matchCount by remember { mutableIntStateOf(0) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var ignoreNextChange by remember { mutableStateOf(false) }

    val applyThemeToEditor: (CodeEditor) -> Unit = { ed ->
        val scheme = EditorColorScheme()
        val bg = colors.background.toArgb()
        val surf = colors.surface.toArgb()
        val surfVar = colors.surfaceVariant.toArgb()
        val onBg = colors.onBackground.toArgb()
        val onSurfVar = colors.onSurfaceVariant.toArgb()
        val primary = colors.primary.toArgb()
        val outline = colors.outline.toArgb()
        val primaryCont = colors.primaryContainer.toArgb()

        scheme.setColor(EditorColorScheme.WHOLE_BACKGROUND, bg)
        scheme.setColor(EditorColorScheme.LINE_NUMBER_BACKGROUND, surf)
        scheme.setColor(EditorColorScheme.LINE_DIVIDER, outline)
        scheme.setColor(EditorColorScheme.LINE_NUMBER, onSurfVar)
        scheme.setColor(EditorColorScheme.LINE_NUMBER_CURRENT, primary)
        scheme.setColor(EditorColorScheme.TEXT_NORMAL, onBg)
        scheme.setColor(EditorColorScheme.CURRENT_LINE, surfVar)
        scheme.setColor(EditorColorScheme.SELECTION_INSERT, primary)
        scheme.setColor(EditorColorScheme.SELECTION_HANDLE, primary)
        scheme.setColor(EditorColorScheme.SELECTED_TEXT_BACKGROUND, primaryCont)
        scheme.setColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND, primaryCont)
        scheme.setColor(EditorColorScheme.SCROLL_BAR_THUMB, onSurfVar)
        scheme.setColor(EditorColorScheme.SCROLL_BAR_THUMB_PRESSED, primary)
        scheme.setColor(EditorColorScheme.SCROLL_BAR_TRACK, surf)
        scheme.setColor(EditorColorScheme.BLOCK_LINE, outline)
        scheme.setColor(EditorColorScheme.BLOCK_LINE_CURRENT, primary)
        scheme.setColor(EditorColorScheme.LINE_NUMBER_PANEL, surfVar)
        scheme.setColor(EditorColorScheme.LINE_NUMBER_PANEL_TEXT, onBg)
        scheme.setColor(EditorColorScheme.TEXT_ACTION_WINDOW_BACKGROUND, surfVar)
        scheme.setColor(EditorColorScheme.TEXT_ACTION_WINDOW_ICON_COLOR, onBg)
        ed.colorScheme = scheme
    }

    fun requestClose() {
        if (isDirty) {
            showUnsavedDialog = true
        } else {
            vm.closeEditor()
        }
    }

    BackHandler(enabled = true) {
        requestClose()
    }

    LaunchedEffect(editorState.path, editorState.version, editorRef) {
        val ed = editorRef ?: return@LaunchedEffect
        if (!editorState.isLoading && editorState.error == null) {
            ignoreNextChange = true
            ed.setText(editorState.content)
            isDirty = false
            canUndo = ed.canUndo()
            canRedo = ed.canRedo()
        }
    }

    LaunchedEffect(wordWrap, editorRef) {
        editorRef?.isWordwrap = wordWrap
    }

    LaunchedEffect(searchQuery, showSearchBar, editorRef) {
        val ed = editorRef ?: return@LaunchedEffect
        if (!showSearchBar || searchQuery.isEmpty()) {
            ed.searcher.stopSearch()
            matchCount = 0
        } else {
            runCatching {
                ed.searcher.search(
                    searchQuery,
                    EditorSearcher.SearchOptions(true, false),
                )
                matchCount = ed.searcher.matchedPositionCount
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { editorRef?.release() }
            editorRef = null
        }
    }

    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = colors.surface,
            title = { Text("Unsaved Changes") },
            text = {
                Text(
                    text = "Save changes to \"${editorState.fileName}\" before closing?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnsavedDialog = false
                        val text = editorRef?.text?.toString() ?: editorState.content
                        vm.saveEditorFile(text, closeAfter = true)
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Save & Exit") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showUnsavedDialog = false }) { Text("Cancel") }
                    TextButton(
                        onClick = {
                            showUnsavedDialog = false
                            isDirty = false
                            vm.closeEditor()
                        },
                    ) { Text("Discard", color = colors.error) }
                }
            },
        )
    }

    val parentPath = remember(editorState.path) {
        val idx = maxOf(editorState.path.lastIndexOf('/'), editorState.path.lastIndexOf('\\'))
        if (idx > 0) shortenHomePath(editorState.path.substring(0, idx)) else ""
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .imePadding()
            .navigationBarsPadding(),
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CircularChromeButton(onClick = { requestClose() }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = editorState.fileName.ifBlank { "Editor" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isDirty) {
                        Text(
                            text = "●",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primary,
                        )
                    }
                }
                if (parentPath.isNotBlank()) {
                    Text(
                        text = parentPath,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            IconButton(
                onClick = {
                    editorRef?.undo()
                    canUndo = editorRef?.canUndo() == true
                    canRedo = editorRef?.canRedo() == true
                },
                enabled = canUndo && !editorState.isLoading,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Undo",
                    tint = if (canUndo) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.size(19.dp),
                )
            }

            IconButton(
                onClick = {
                    editorRef?.redo()
                    canUndo = editorRef?.canUndo() == true
                    canRedo = editorRef?.canRedo() == true
                },
                enabled = canRedo && !editorState.isLoading,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = "Redo",
                    tint = if (canRedo) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.size(19.dp),
                )
            }

            IconButton(
                onClick = { showSearchBar = !showSearchBar },
                enabled = !editorState.isLoading,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Find & Replace",
                    tint = if (showSearchBar) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }

            IconButton(
                onClick = { wordWrap = !wordWrap },
                enabled = !editorState.isLoading,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.WrapText,
                    contentDescription = "Word Wrap",
                    tint = if (wordWrap) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }

            Surface(
                onClick = {
                    if (!editorState.isSaving && !editorState.isLoading) {
                        val text = editorRef?.text?.toString() ?: editorState.content
                        vm.saveEditorFile(text, closeAfter = false)
                        isDirty = false
                    }
                },
                shape = RoundedCornerShape(10.dp),
                color = if (isDirty) colors.primary else colors.surfaceVariant,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (editorState.isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = if (isDirty) colors.onPrimary else colors.primary,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Save,
                            contentDescription = "Save",
                            tint = if (isDirty) colors.onPrimary else colors.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    Text(
                        text = if (editorState.isSaving) "Saving" else "Save",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isDirty) colors.onPrimary else colors.onSurfaceVariant,
                    )
                }
            }
        }

        // Collapsible Find & Replace Bar
        AnimatedVisibility(visible = showSearchBar) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Find...", style = MaterialTheme.typography.bodySmall) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            runCatching { editorRef?.searcher?.gotoNext() }
                        }),
                        modifier = Modifier.weight(1f),
                    )
                    if (searchQuery.isNotEmpty()) {
                        Text(
                            text = "$matchCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = { runCatching { editorRef?.searcher?.gotoPrevious() } },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowUp, "Previous", tint = colors.onSurface)
                    }
                    IconButton(
                        onClick = { runCatching { editorRef?.searcher?.gotoNext() } },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, "Next", tint = colors.onSurface)
                    }
                    IconButton(
                        onClick = {
                            showSearchBar = false
                            searchQuery = ""
                            replaceQuery = ""
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(Icons.Rounded.Close, "Close Search", tint = colors.onSurfaceVariant)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = replaceQuery,
                        onValueChange = { replaceQuery = it },
                        placeholder = { Text("Replace with...", style = MaterialTheme.typography.bodySmall) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            runCatching {
                                editorRef?.searcher?.replaceThis(replaceQuery)
                                isDirty = true
                            }
                        },
                        enabled = searchQuery.isNotEmpty(),
                    ) { Text("Replace") }
                    TextButton(
                        onClick = {
                            runCatching {
                                editorRef?.searcher?.replaceAll(replaceQuery)
                                isDirty = true
                            }
                        },
                        enabled = searchQuery.isNotEmpty(),
                    ) { Text("All") }
                }
            }
        }

        HorizontalDivider(color = colors.outline)

        // Main Editor Body
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when {
                editorState.isLoading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 2.5.dp,
                            color = colors.primary,
                        )
                        Text(
                            text = "Opening ${editorState.fileName}...",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
                editorState.error != null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Could not open file",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.error,
                        )
                        Text(
                            text = editorState.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        Button(onClick = { vm.closeEditor() }) { Text("Back") }
                    }
                }
                else -> {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            CodeEditor(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                typefaceText = Typeface.MONOSPACE
                                typefaceLineNumber = Typeface.MONOSPACE
                                setTextSize(13.5f)
                                isLineNumberEnabled = true
                                isWordwrap = wordWrap
                                applyThemeToEditor(this)
                                subscribeEvent(ContentChangeEvent::class.java) { _, _ ->
                                    if (ignoreNextChange) {
                                        ignoreNextChange = false
                                    } else {
                                        isDirty = true
                                    }
                                    canUndo = this.canUndo()
                                    canRedo = this.canRedo()
                                }
                                ignoreNextChange = true
                                setText(editorState.content)
                                editorRef = this
                            }
                        },
                        update = { ed ->
                            if (ed.isWordwrap != wordWrap) {
                                ed.isWordwrap = wordWrap
                            }
                        },
                    )
                }
            }
        }

        // Slim bottom coding symbol strip
        if (!editorState.isLoading && editorState.error == null) {
            HorizontalDivider(color = colors.outline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CODING_SYMBOLS.forEach { (label, insert) ->
                    Surface(
                        onClick = {
                            editorRef?.let { ed ->
                                ed.insertText(insert, insert.length)
                                isDirty = true
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = colors.surfaceVariant,
                        border = BorderStroke(0.8.dp, colors.outline.copy(alpha = 0.6f)),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                            ),
                            color = colors.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}

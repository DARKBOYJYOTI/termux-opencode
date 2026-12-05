package com.darkboyjyoti.opencode.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkboyjyoti.opencode.data.ChatMessage
import com.darkboyjyoti.opencode.data.ChatPart
import com.darkboyjyoti.opencode.data.TermuxBridge
import com.darkboyjyoti.opencode.ui.AppScreen
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.ConnectionState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.components.MarkdownText
import com.darkboyjyoti.opencode.ui.theme.AmberWarn
import com.darkboyjyoti.opencode.ui.theme.ClaudeAccent
import com.darkboyjyoti.opencode.ui.theme.ClaudeAccentSoft
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily
import com.darkboyjyoti.opencode.ui.theme.TextMuted
import com.darkboyjyoti.opencode.ui.theme.VioletSkill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    state: AppUiState,
    vm: MainViewModel,
    onOpenDrawer: () -> Unit,
    onRequestTermuxPermission: () -> Unit,
) {
    var inputText by remember { mutableStateOf("") }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showUrlDialog by remember { mutableStateOf(false) }
    var showFileDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val colors = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            vm.attachContentUri(uri, "gallery_${System.currentTimeMillis() % 10000}.jpg")
        }
    }

    LaunchedEffect(state.messages.size, state.streamingText.length) {
        val total = state.messages.size + if (state.streamingText.isNotEmpty() || state.streamingReasoning.isNotEmpty()) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .imePadding()
            .navigationBarsPadding(),
    ) {
        // Minimalist Claude-style top bar
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
            navigationIcon = {
                IconButton(onClick = onOpenDrawer) {
                    Icon(Icons.Rounded.Menu, contentDescription = "Sessions", tint = colors.onBackground)
                }
            },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val dotColor = when (state.connection) {
                        ConnectionState.CONNECTED -> EmeraldOk
                        ConnectionState.CONNECTING -> AmberWarn
                        ConnectionState.DISCONNECTED -> CoralError
                    }
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = state.currentSession?.title?.ifBlank { "New chat" } ?: "OpenCode",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            actions = {
                if (state.connection == ConnectionState.CONNECTED && state.currentSession != null) {
                    IconButton(onClick = { vm.openSessionDiff() }) {
                        Icon(Icons.Rounded.Difference, contentDescription = "Diff", tint = colors.onSurfaceVariant)
                    }
                }
                IconButton(onClick = { vm.navigate(AppScreen.SETTINGS) }) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = colors.onSurfaceVariant)
                }
            },
        )

        // Main Chat Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when {
                state.connection != ConnectionState.CONNECTED -> {
                    DisconnectedOnboardingCard(
                        state = state,
                        vm = vm,
                        onRequestTermuxPermission = onRequestTermuxPermission,
                    )
                }
                state.messages.isEmpty() && state.streamingText.isEmpty() && state.streamingReasoning.isEmpty() -> {
                    EmptyChatHero(
                        serverVersion = state.serverInfo?.version.orEmpty(),
                        workDir = state.settings.workingDirectory,
                        onQuickPrompt = { vm.submitInput(it) },
                    )
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(state.messages, key = { it.id }) { msg ->
                            MessageItem(msg = msg, showReasoning = state.settings.showReasoning)
                        }
                        if (state.streamingText.isNotEmpty() || state.streamingReasoning.isNotEmpty()) {
                            item(key = "live_stream") {
                                val liveParts = buildList {
                                    if (state.streamingReasoning.isNotEmpty()) {
                                        add(ChatPart.Reasoning(state.streamingReasoning))
                                    }
                                    if (state.streamingText.isNotEmpty()) {
                                        add(ChatPart.Text(state.streamingText))
                                    }
                                }
                                MessageItem(
                                    msg = ChatMessage(
                                        id = "live_stream",
                                        type = "assistant",
                                        agent = state.currentSession?.agent,
                                        modelId = state.currentSession?.model?.id,
                                        parts = liveParts,
                                        isStreaming = true,
                                    ),
                                    showReasoning = state.settings.showReasoning,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Slash Command Autocomplete Sheet above the pill composer
        val showSlashMenu = inputText.startsWith("/") && !inputText.contains(" ")
        val slashQuery = if (showSlashMenu) inputText.removePrefix("/").lowercase() else ""
        val filteredCommands = remember(slashQuery, state.allSlashCommands) {
            if (!showSlashMenu) emptyList()
            else state.allSlashCommands.filter {
                it.name.lowercase().contains(slashQuery) ||
                    (it.description?.lowercase()?.contains(slashQuery) == true)
            }.take(8)
        }

        AnimatedVisibility(visible = showSlashMenu && filteredCommands.isNotEmpty()) {
            Surface(
                color = colors.surfaceVariant,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .border(1.dp, colors.outline, RoundedCornerShape(18.dp)),
            ) {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 220.dp),
                    contentPadding = PaddingValues(vertical = 6.dp),
                ) {
                    items(filteredCommands, key = { it.name }) { cmd ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (cmd.name in setOf("shell", "skill")) {
                                        inputText = "/${cmd.name} "
                                    } else {
                                        inputText = ""
                                        vm.submitInput("/${cmd.name}")
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "/${cmd.name}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ClaudeAccent,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (!cmd.description.isNullOrBlank()) {
                                    Text(
                                        text = cmd.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (!cmd.isBuiltIn) {
                                Text("server", style = MaterialTheme.typography.labelSmall, color = VioletSkill)
                            }
                        }
                    }
                }
            }
        }

        // Pending Attachment Chips
        AnimatedVisibility(visible = state.pendingAttachments.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.pendingAttachments.forEach { att ->
                    Surface(
                        color = colors.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.border(1.dp, colors.outline, RoundedCornerShape(12.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = when (att.kind) {
                                    "image" -> Icons.Rounded.Image
                                    "url" -> Icons.Rounded.Link
                                    else -> Icons.Rounded.AttachFile
                                },
                                contentDescription = null,
                                tint = ClaudeAccent,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = att.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove",
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { vm.removeAttachment(att.id) },
                            )
                        }
                    }
                }
            }
        }

        // Claude-style Floating Rounded Pill Composer (no boxy full-width square!)
        Surface(
            color = colors.surfaceVariant,
            shape = RoundedCornerShape(26.dp),
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .border(1.dp, colors.outline, RoundedCornerShape(26.dp)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(ClaudeAccent),
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                    decorationBox = { inner ->
                        if (inputText.isEmpty()) {
                            Text(
                                text = "Reply to OpenCode or type / ...",
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextMuted,
                            )
                        }
                        inner()
                    },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // + Attachment Menu (Gallery, Paste URL, File Path)
                    Box {
                        IconButton(
                            onClick = { showAttachMenu = true },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Attach", tint = colors.onSurfaceVariant)
                        }
                        DropdownMenu(
                            expanded = showAttachMenu,
                            onDismissRequest = { showAttachMenu = false },
                            containerColor = colors.surface,
                        ) {
                            DropdownMenuItem(
                                text = { Text("Image from Gallery") },
                                leadingIcon = { Icon(Icons.Rounded.Image, null, tint = ClaudeAccent) },
                                onClick = {
                                    showAttachMenu = false
                                    imagePicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Image URL / Paste Link") },
                                leadingIcon = { Icon(Icons.Rounded.Link, null, tint = ClaudeAccent) },
                                onClick = {
                                    showAttachMenu = false
                                    val clip = clipboard.getText()?.text?.trim().orEmpty()
                                    if (clip.startsWith("http://") || clip.startsWith("https://")) {
                                        vm.attachImageUrl(clip)
                                    } else {
                                        showUrlDialog = true
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Attach File Path") },
                                leadingIcon = { Icon(Icons.Rounded.FolderOpen, null, tint = ClaudeAccent) },
                                onClick = {
                                    showAttachMenu = false
                                    showFileDialog = true
                                },
                            )
                        }
                    }

                    // Agent Pill
                    val agentLabel = state.currentSession?.agent ?: "build"
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { vm.toggleAgentPicker(true) },
                    ) {
                        Text(
                            text = "@$agentLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = ClaudeAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        )
                    }

                    Spacer(Modifier.width(6.dp))

                    // Model Pill
                    val modelLabel = state.currentSession?.model?.id ?: "default"
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { vm.toggleModelPicker(true) },
                    ) {
                        Text(
                            text = modelLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    // Send / Stop Circle Button
                    val canSend = (inputText.isNotBlank() || state.pendingAttachments.isNotEmpty()) &&
                        state.connection == ConnectionState.CONNECTED
                    if (state.isCurrentSessionBusy) {
                        IconButton(
                            onClick = { vm.interruptCurrentSession() },
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(CoralError),
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Stop", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        IconButton(
                            onClick = {
                                val toSend = inputText
                                inputText = ""
                                vm.submitInput(toSend)
                            },
                            enabled = canSend,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (canSend) ClaudeAccent else colors.surface),
                        ) {
                            Icon(
                                Icons.Rounded.ArrowUpward,
                                contentDescription = "Send",
                                tint = if (canSend) Color.White else TextMuted,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showUrlDialog) {
        var urlInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showUrlDialog = false },
            containerColor = colors.surface,
            title = { Text("Attach Image URL") },
            text = {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("https://example.com/image.png") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    vm.attachImageUrl(urlInput)
                    showUrlDialog = false
                }) { Text("Attach") }
            },
            dismissButton = { TextButton(onClick = { showUrlDialog = false }) { Text("Cancel") } },
        )
    }

    if (showFileDialog) {
        var pathInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showFileDialog = false },
            containerColor = colors.surface,
            title = { Text("Attach File Path") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pathInput,
                        onValueChange = {
                            pathInput = it
                            vm.searchProjectFiles(it)
                        },
                        label = { Text("Relative or absolute path") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (state.fileSearchResults.isNotEmpty()) {
                        LazyColumn(modifier = Modifier.heightIn(max = 180.dp)) {
                            items(state.fileSearchResults.take(8)) { entry ->
                                Text(
                                    text = entry.path.ifBlank { entry.name },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ClaudeAccent,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            vm.attachFilePath(entry.path.ifBlank { entry.name })
                                            showFileDialog = false
                                        }
                                        .padding(vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.attachFilePath(pathInput)
                    showFileDialog = false
                }) { Text("Attach") }
            },
            dismissButton = { TextButton(onClick = { showFileDialog = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun MessageItem(msg: ChatMessage, showReasoning: Boolean) {
    val colors = MaterialTheme.colorScheme
    when (msg.type) {
        "user" -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Surface(
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp),
                    modifier = Modifier.fillMaxWidth(0.84f),
                ) {
                    Text(
                        text = msg.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurface,
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp),
                    )
                }
            }
        }
        "shell" -> {
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Terminal, null, tint = EmeraldOk, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "$ ${msg.shellCommand.orEmpty()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldOk,
                        )
                    }
                    if (!msg.shellOutput.isNullOrBlank()) {
                        Text(
                            text = msg.shellOutput.take(1500),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        "skill" -> {
            Surface(
                color = ClaudeAccentSoft,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = ClaudeAccent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Skill: ${msg.skillName ?: "active"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ClaudeAccent,
                    )
                }
            }
        }
        else -> {
            // Claude-style clean, borderless editorial assistant message
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(ClaudeAccent)
                    )
                    Text(
                        text = msg.agent ?: "opencode",
                        style = MaterialTheme.typography.labelSmall,
                        color = ClaudeAccent,
                        fontWeight = FontWeight.SemiBold,
                    )
                    msg.modelId?.let {
                        Text("· $it", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    if (msg.isStreaming) {
                        Spacer(Modifier.width(4.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(11.dp),
                            strokeWidth = 1.6.dp,
                            color = ClaudeAccent,
                        )
                    }
                }

                msg.parts.forEach { part ->
                    when (part) {
                        is ChatPart.Reasoning -> {
                            if (showReasoning && part.text.isNotBlank()) {
                                ReasoningBlock(part.text)
                            }
                        }
                        is ChatPart.ToolCall -> ToolCallCard(part)
                        is ChatPart.Text -> {
                            if (part.text.isNotBlank()) {
                                MarkdownText(markdown = part.text)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReasoningBlock(text: String) {
    var expanded by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
            .clickable { expanded = !expanded }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Psychology, null, tint = ClaudeAccent, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text("Thinking", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Icon(
                if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                null,
                tint = TextMuted,
                modifier = Modifier.size(16.dp),
            )
        }
        AnimatedVisibility(visible = expanded) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun ToolCallCard(tool: ChatPart.ToolCall) {
    var expanded by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val statusColor = when (tool.status) {
        "completed" -> EmeraldOk
        "error" -> CoralError
        else -> AmberWarn
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
            .clickable { expanded = !expanded }
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = when (tool.status) {
                    "completed" -> Icons.Rounded.CheckCircle
                    "error" -> Icons.Rounded.Error
                    else -> Icons.Rounded.Build
                },
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = tool.name,
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(tool.status, style = MaterialTheme.typography.labelSmall, color = statusColor)
            Icon(
                if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                null,
                tint = TextMuted,
                modifier = Modifier.size(16.dp),
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (tool.inputSummary.isNotBlank()) {
                    Text(
                        text = "Input: ${tool.inputSummary}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        color = colors.onSurfaceVariant,
                    )
                }
                if (!tool.error.isNullOrBlank()) {
                    Text(
                        text = "Error: ${tool.error}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        color = CoralError,
                    )
                }
                if (tool.outputSummary.isNotBlank()) {
                    Text(
                        text = tool.outputSummary,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        color = colors.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyChatHero(
    serverVersion: String,
    workDir: String,
    onQuickPrompt: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("What can I help you build?", style = MaterialTheme.typography.headlineMedium, color = colors.onBackground)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "OpenCode v$serverVersion · $workDir",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { onQuickPrompt("/connect") }) { Text("/connect") }
            FilledTonalButton(onClick = { onQuickPrompt("/models") }) { Text("/models") }
            FilledTonalButton(onClick = { onQuickPrompt("/mcp") }) { Text("/mcp") }
        }
    }
}

@Composable
private fun DisconnectedOnboardingCard(
    state: AppUiState,
    vm: MainViewModel,
    onRequestTermuxPermission: () -> Unit,
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            color = colors.surfaceVariant,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, colors.outline, RoundedCornerShape(22.dp)),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.connection == ConnectionState.CONNECTING) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = ClaudeAccent)
                        Spacer(Modifier.width(10.dp))
                        Text("Connecting to OpenCode...", style = MaterialTheme.typography.titleMedium)
                    } else {
                        Text("Connect to OpenCode", style = MaterialTheme.typography.titleMedium)
                    }
                }
                Text(
                    text = state.settings.serverUrl,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )

                if (!state.termuxInstalled) {
                    Text(
                        text = "Termux not detected. Install Termux or enter a remote server URL & password via /connect.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberWarn,
                    )
                } else if (!state.hasTermuxPermission) {
                    Button(
                        onClick = onRequestTermuxPermission,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = ClaudeAccent),
                    ) {
                        Text("1. Grant Termux RUN_COMMAND Permission")
                    }
                } else {
                    Button(
                        onClick = { vm.startTermuxServer() },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = ClaudeAccent),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Auto-Start Server in Termux")
                    }
                    FilledTonalButton(
                        onClick = { vm.installOrUpgradeOpenCode() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Download, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Install / Upgrade OpenCode")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { vm.connectAndLoad(autoStartIfDown = false) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retry")
                    }
                    OutlinedButton(
                        onClick = { vm.toggleConnectSheet(true) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Enter Password")
                    }
                }

                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(TermuxBridge.ALLOW_EXTERNAL_CMD))
                        TermuxBridge.openTermux(ctx)
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text("Copy allow-external-apps=true & Open Termux", color = ClaudeAccent)
                }
            }
        }
    }
}

package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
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
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.ElectricBlue
import com.darkboyjyoti.opencode.ui.theme.ElectricCyan
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.ObsidianBg
import com.darkboyjyoti.opencode.ui.theme.ObsidianBorder
import com.darkboyjyoti.opencode.ui.theme.ObsidianCard
import com.darkboyjyoti.opencode.ui.theme.ObsidianElevated
import com.darkboyjyoti.opencode.ui.theme.ObsidianSurface
import com.darkboyjyoti.opencode.ui.theme.TextMuted
import com.darkboyjyoti.opencode.ui.theme.TextPrimary
import com.darkboyjyoti.opencode.ui.theme.TextSecondary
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
    val listState = rememberLazyListState()

    LaunchedEffect(state.messages.size, state.streamingText.length) {
        val total = state.messages.size + if (state.streamingText.isNotEmpty() || state.streamingReasoning.isNotEmpty()) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .imePadding()
            .navigationBarsPadding(),
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = ObsidianSurface),
            navigationIcon = {
                IconButton(onClick = onOpenDrawer) {
                    Icon(Icons.Rounded.Menu, contentDescription = "Sessions", tint = TextPrimary)
                }
            },
            title = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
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
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = state.currentSession?.title?.ifBlank { "New Session" } ?: "OpenCode",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val agentLabel = state.currentSession?.agent ?: "build"
                        val modelLabel = state.currentSession?.model?.id ?: "default"
                        Text(
                            text = "@$agentLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            modifier = Modifier.clickable { vm.toggleAgentPicker(true) },
                        )
                        Text("·", color = TextMuted, fontSize = 11.sp)
                        Text(
                            text = modelLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { vm.toggleModelPicker(true) },
                        )
                    }
                }
            },
            actions = {
                if (state.connection == ConnectionState.CONNECTED && state.currentSession != null) {
                    IconButton(onClick = { vm.openSessionDiff() }) {
                        Icon(Icons.Rounded.Difference, contentDescription = "Session Diff", tint = TextSecondary)
                    }
                }
                IconButton(onClick = { vm.navigate(AppScreen.SETTINGS) }) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = TextSecondary)
                }
            },
        )

        // Body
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
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(state.messages, key = { it.id }) { msg ->
                            MessageBubble(msg = msg, showReasoning = state.settings.showReasoning)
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
                                MessageBubble(
                                    msg = ChatMessage(
                                        id = "live_stream",
                                        type = "assistant",
                                        agent = state.currentSession?.agent,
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

        // Slash Command Autocomplete Popup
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
                color = ObsidianCard,
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)),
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
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "/${cmd.name}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ElectricCyan,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (!cmd.description.isNullOrBlank()) {
                                    Text(
                                        text = cmd.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (!cmd.isBuiltIn) {
                                Text(
                                    text = "server",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VioletSkill,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Composer bar
        Surface(
            color = ObsidianSurface,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ObsidianBorder),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            text = "Ask OpenCode or type /command...",
                            color = TextMuted,
                            fontSize = 14.sp,
                        )
                    },
                    maxLines = 5,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricBlue,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedContainerColor = ObsidianCard,
                        unfocusedContainerColor = ObsidianCard,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.weight(1f),
                )

                if (state.isCurrentSessionBusy) {
                    IconButton(
                        onClick = { vm.interruptCurrentSession() },
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(CoralError),
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Stop", tint = Color.White)
                    }
                } else {
                    IconButton(
                        onClick = {
                            val toSend = inputText
                            inputText = ""
                            vm.submitInput(toSend)
                        },
                        enabled = inputText.isNotBlank() && state.connection == ConnectionState.CONNECTED,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(
                                if (inputText.isNotBlank() && state.connection == ConnectionState.CONNECTED) ElectricBlue
                                else ObsidianElevated
                            ),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send",
                            tint = if (inputText.isNotBlank()) Color.White else TextMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(msg: ChatMessage, showReasoning: Boolean) {
    when (msg.type) {
        "user" -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Surface(
                    color = Color(0xFF1E325C),
                    shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.88f)
                        .border(1.dp, Color(0xFF2D4B8A), RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp)),
                ) {
                    Text(
                        text = msg.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
        "shell" -> {
            Surface(
                color = ObsidianCard,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp)),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Terminal, null, tint = EmeraldOk, modifier = Modifier.size(16.dp))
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
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = TextSecondary,
                        )
                    }
                }
            }
        }
        "skill" -> {
            Surface(
                color = Color(0xFF1F1B33),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, VioletSkill.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = VioletSkill, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Skill activated: ${msg.skillName ?: "skill"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = VioletSkill,
                    )
                }
            }
        }
        else -> {
            // Assistant message
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianCard)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = msg.agent ?: "assistant",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricBlue,
                        fontWeight = FontWeight.Bold,
                    )
                    msg.modelId?.let {
                        Text("· $it", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    if (msg.isStreaming) {
                        Spacer(Modifier.width(4.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.8.dp,
                            color = ElectricCyan,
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianElevated)
            .clickable { expanded = !expanded }
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Psychology, null, tint = AmberWarn, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text("Thinking", style = MaterialTheme.typography.labelSmall, color = AmberWarn)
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
                color = TextSecondary,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun ToolCallCard(tool: ChatPart.ToolCall) {
    var expanded by remember { mutableStateOf(false) }
    val statusColor = when (tool.status) {
        "completed" -> EmeraldOk
        "error" -> CoralError
        else -> AmberWarn
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianBg)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
            .clickable { expanded = !expanded }
            .padding(horizontal = 10.dp, vertical = 8.dp),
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
            Spacer(Modifier.width(6.dp))
            Text(
                text = tool.name,
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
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
            Column(modifier = Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (tool.inputSummary.isNotBlank()) {
                    Text(
                        text = "Input: ${tool.inputSummary}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = TextSecondary,
                    )
                }
                if (!tool.error.isNullOrBlank()) {
                    Text(
                        text = "Error: ${tool.error}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = CoralError,
                    )
                }
                if (tool.outputSummary.isNotBlank()) {
                    Text(
                        text = tool.outputSummary,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = TextPrimary,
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("OpenCode", style = MaterialTheme.typography.headlineMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "v$serverVersion · $workDir",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { onQuickPrompt("/models") }) { Text("/models") }
            FilledTonalButton(onClick = { onQuickPrompt("/mcp") }) { Text("/mcp") }
            FilledTonalButton(onClick = { onQuickPrompt("/skills") }) { Text("/skills") }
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            color = ObsidianCard,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp)),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.connection == ConnectionState.CONNECTING) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Connecting to OpenCode...", style = MaterialTheme.typography.titleMedium)
                    } else {
                        Text("OpenCode Server Offline", style = MaterialTheme.typography.titleMedium)
                    }
                }
                Text(
                    text = "Target: ${state.settings.serverUrl}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                )

                if (!state.termuxInstalled) {
                    Text(
                        text = "Termux was not detected. Install Termux (F-Droid/GitHub) or configure a remote server in Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberWarn,
                    )
                } else if (!state.hasTermuxPermission) {
                    Button(
                        onClick = onRequestTermuxPermission,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("1. Grant Termux RUN_COMMAND Permission")
                    }
                } else {
                    Button(
                        onClick = { vm.startTermuxServer() },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Start OpenCode Server in Termux")
                    }
                    FilledTonalButton(
                        onClick = { vm.installOrUpgradeOpenCode() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Download, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Install / Upgrade OpenCode in Termux")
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
                        onClick = {
                            clipboard.setText(AnnotatedString(TermuxBridge.ALLOW_EXTERNAL_CMD))
                            TermuxBridge.openTermux(ctx)
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Enable External")
                    }
                }
            }
        }
    }
}

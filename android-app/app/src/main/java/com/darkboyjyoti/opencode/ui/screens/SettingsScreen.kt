package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.darkboyjyoti.opencode.data.TermuxBridge
import com.darkboyjyoti.opencode.ui.AppScreen
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.theme.ClaudeAccent
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily
import com.darkboyjyoti.opencode.ui.theme.TextMuted

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: AppUiState,
    vm: MainViewModel,
    onOpenDrawer: () -> Unit,
    onRequestTermuxPermission: () -> Unit,
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val colors = MaterialTheme.colorScheme

    var url by remember(state.settings.serverUrl) { mutableStateOf(state.settings.serverUrl) }
    var portText by remember(state.settings.serverPort) { mutableStateOf(state.settings.serverPort.toString()) }
    var password by remember(state.settings.serverPassword) { mutableStateOf(state.settings.serverPassword) }
    var workDir by remember(state.settings.workingDirectory) { mutableStateOf(state.settings.workingDirectory) }
    var shellPath by remember { mutableStateOf("/data/data/com.termux/files/usr/bin/bash") }
    var showRawConfig by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                navigationIcon = {
                    IconButton(onClick = { vm.navigate(AppScreen.CHAT) }) {
                        Icon(Icons.Rounded.ArrowBack, "Back", tint = colors.onBackground)
                    }
                },
                title = { Text("Settings & OpenCode") },
                actions = {
                    IconButton(onClick = { vm.reloadServer() }) {
                        Icon(Icons.Rounded.Refresh, "Reload Server", tint = colors.onSurfaceVariant)
                    }
                },
            )
        },
    ) { pad ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. OpenCode Providers & Auth (Live from /api/integration & /api/provider)
            SectionCard("OpenCode Providers & Auth") {
                if (state.integrations.isEmpty()) {
                    Text(
                        "Connect to OpenCode server to view & configure AI providers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                } else {
                    val connectedCount = state.integrations.count { it.connected }
                    Text(
                        "$connectedCount of ${state.integrations.size} providers connected · ${state.models.size} models available",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldOk,
                    )
                    state.integrations.take(6).forEach { integ ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(integ.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(
                                if (integ.connected) "Connected" else "Not connected",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (integ.connected) EmeraldOk else TextMuted,
                            )
                        }
                    }
                }
                FilledTonalButton(
                    onClick = { vm.toggleConnectSheet(true) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Manage Providers / Add API Key (/connect)") }
            }

            // 2. OpenCode Runtime Settings (Shell & Saved Permissions)
            SectionCard("OpenCode Settings") {
                OutlinedTextField(
                    value = shellPath,
                    onValueChange = { shellPath = it },
                    label = { Text("OpenCode Shell Path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = { vm.updateServerShell(shellPath) },
                        modifier = Modifier.weight(1f),
                    ) { Text("Save Shell") }
                    OutlinedButton(
                        onClick = { vm.reloadServer() },
                        modifier = Modifier.weight(1f),
                    ) { Text("Reload Config") }
                }

                if (state.savedPermissions.isNotEmpty()) {
                    Text("Saved Tool Permissions (${state.savedPermissions.size})", style = MaterialTheme.typography.labelMedium, color = ClaudeAccent)
                    state.savedPermissions.take(8).forEach { perm ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(perm.action, style = MaterialTheme.typography.bodySmall)
                                Text(perm.resource, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                            IconButton(
                                onClick = { vm.deleteSavedPermission(perm.id) },
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(Icons.Rounded.Delete, "Remove", tint = CoralError, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showRawConfig = !showRawConfig }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Raw /api/config JSON", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Icon(if (showRawConfig) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = TextMuted)
                }
                AnimatedVisibility(visible = showRawConfig) {
                    Text(
                        text = state.rawConfigJson.ifBlank { "Server offline" }.take(3000),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        color = colors.onSurfaceVariant,
                    )
                }
            }

            // 3. Feedback, Notifications & Theme
            SectionCard("Theme, Sound & Notifications") {
                ToggleRow("Claude Light Theme (Warm Cream)", state.settings.lightTheme) { vm.setLightTheme(it) }
                ToggleRow("Material You Dynamic Color (Android 12+)", state.settings.dynamicColor) { vm.setDynamicColor(it) }
                ToggleRow("Show Thinking / Reasoning blocks", state.settings.showReasoning) { vm.setShowReasoning(it) }
                ToggleRow("Sound feedback on finish & alerts", state.settings.soundFeedback) { vm.setSoundFeedback(it) }
                ToggleRow("Haptic feedback", state.settings.hapticFeedback) { vm.setHapticFeedback(it) }
                ToggleRow("Background notifications", state.settings.notificationsEnabled) { vm.setNotificationsEnabled(it) }
            }

            // 4. Termux Controls
            SectionCard("Termux Bridge") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { vm.startTermuxServer() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = ClaudeAccent),
                    ) { Text("Start Server") }
                    OutlinedButton(
                        onClick = { vm.stopTermuxServer() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
                    ) { Text("Stop Server") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = { vm.installOrUpgradeOpenCode(reinstall = false) },
                        modifier = Modifier.weight(1f),
                    ) { Text("Install / Upgrade") }
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(TermuxBridge.ALLOW_EXTERNAL_CMD))
                            TermuxBridge.openTermux(ctx)
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Enable External") }
                }
                if (!state.hasTermuxPermission) {
                    OutlinedButton(onClick = onRequestTermuxPermission, modifier = Modifier.fillMaxWidth()) {
                        Text("Grant RUN_COMMAND Permission")
                    }
                }
                ToggleRow("Auto-start server on app launch", state.settings.autoStartTermux) { vm.setAutoStart(it) }
            }

            // 5. Server Connection
            SectionCard("Server Connection") {
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Server URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = portText, onValueChange = { portText = it.filter { c -> c.isDigit() } }, label = { Text("Local Port") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Server Password") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = workDir, onValueChange = { workDir = it }, label = { Text("Working Directory") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val p = portText.toIntOrNull() ?: 4096
                            vm.saveSettings(url, p, password, workDir)
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = ClaudeAccent),
                    ) { Text("Save & Connect") }
                    OutlinedButton(onClick = { vm.regeneratePassword() }, modifier = Modifier.weight(1f)) {
                        Text("New Token")
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.outline, RoundedCornerShape(16.dp)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            content()
        }
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

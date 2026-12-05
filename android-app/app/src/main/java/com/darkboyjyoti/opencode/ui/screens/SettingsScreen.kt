package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.darkboyjyoti.opencode.data.TermuxBridge
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.ElectricBlue
import com.darkboyjyoti.opencode.ui.theme.ObsidianBg
import com.darkboyjyoti.opencode.ui.theme.ObsidianBorder
import com.darkboyjyoti.opencode.ui.theme.ObsidianCard
import com.darkboyjyoti.opencode.ui.theme.ObsidianSurface
import com.darkboyjyoti.opencode.ui.theme.TextMuted
import com.darkboyjyoti.opencode.ui.theme.TextPrimary
import com.darkboyjyoti.opencode.ui.theme.TextSecondary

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

    var url by remember(state.settings.serverUrl) { mutableStateOf(state.settings.serverUrl) }
    var portText by remember(state.settings.serverPort) { mutableStateOf(state.settings.serverPort.toString()) }
    var password by remember(state.settings.serverPassword) { mutableStateOf(state.settings.serverPassword) }
    var workDir by remember(state.settings.workingDirectory) { mutableStateOf(state.settings.workingDirectory) }

    Scaffold(
        containerColor = ObsidianBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ObsidianSurface),
                navigationIcon = {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Rounded.Menu, "Menu", tint = TextPrimary)
                    }
                },
                title = { Text("Settings & Termux") },
                actions = {
                    IconButton(onClick = { vm.reloadServer() }) {
                        Icon(Icons.Rounded.Refresh, "Reload Server", tint = TextSecondary)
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
            // Termux Controls Card
            SectionCard("Termux Bridge") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { vm.startTermuxServer() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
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
                    OutlinedButton(
                        onClick = onRequestTermuxPermission,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Grant RUN_COMMAND Permission") }
                }
                ToggleRow(
                    title = "Auto-start server on app launch",
                    checked = state.settings.autoStartTermux,
                    onCheckedChange = { vm.setAutoStart(it) },
                )
            }

            // Server Connection Card
            SectionCard("Server Connection") {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Server URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter { c -> c.isDigit() } },
                    label = { Text("Local Port") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Server Password (Basic Auth)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = workDir,
                    onValueChange = { workDir = it },
                    label = { Text("Working Directory") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val p = portText.toIntOrNull() ?: 4096
                            vm.saveSettings(url, p, password, workDir)
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Save & Connect") }
                    OutlinedButton(
                        onClick = { vm.regeneratePassword() },
                        modifier = Modifier.weight(1f),
                    ) { Text("New Token") }
                }
            }

            // Appearance & Chat Preferences
            SectionCard("Appearance & Chat") {
                ToggleRow(
                    title = "Material You Dynamic Color (Android 12+)",
                    checked = state.settings.dynamicColor,
                    onCheckedChange = { vm.setDynamicColor(it) },
                )
                ToggleRow(
                    title = "Show Thinking / Reasoning blocks",
                    checked = state.settings.showReasoning,
                    onCheckedChange = { vm.setShowReasoning(it) },
                )
            }

            // Live OpenCode Config JSON
            SectionCard("Active OpenCode Config (/api/config)") {
                Text(
                    text = state.rawConfigJson.ifBlank { "Tap refresh or connect to load server config." }.take(3000),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = TextSecondary,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            content()
        }
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

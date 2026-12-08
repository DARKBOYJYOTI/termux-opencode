package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.darkboyjyoti.opencode.data.TermuxBridge
import com.darkboyjyoti.opencode.data.ThemeMode
import com.darkboyjyoti.opencode.ui.AppScreen
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily
import com.darkboyjyoti.opencode.ui.theme.claudeSwitchColors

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
            Text("Settings", style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
            com.darkboyjyoti.opencode.ui.components.RefreshingChromeButton(
                isRefreshing = state.isRefreshingSettings,
                onClick = { vm.refreshOpenCodeSettings() },
            )
        }

        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (state.isRefreshingSettings && state.connection == com.darkboyjyoti.opencode.ui.ConnectionState.CONNECTED) {
                    com.darkboyjyoti.opencode.ui.components.SkeletonCardList(count = 4, modifier = Modifier.weight(1f))
                } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                SectionCard("Appearance & Feedback") {
                    Text("Mode", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    ThemeModeSelector(
                        selected = state.settings.themeMode,
                        onSelect = { vm.setThemeMode(it) },
                    )
                    Text("Color Theme", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    ColorThemeSelector(
                        selected = state.settings.colorTheme,
                        onSelect = { vm.setColorTheme(it) },
                    )
                    ToggleRow("Show Thinking / Reasoning", state.settings.showReasoning) { vm.setShowReasoning(it) }
                    ToggleRow("Sound feedback", state.settings.soundFeedback) { vm.setSoundFeedback(it) }
                    ToggleRow("Haptic feedback", state.settings.hapticFeedback) { vm.setHapticFeedback(it) }
                    ToggleRow("Background notifications", state.settings.notificationsEnabled) { vm.setNotificationsEnabled(it) }
                }

                SectionCard("Server & Password") {
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Server URL") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = portText, onValueChange = { portText = it.filter { c -> c.isDigit() } }, label = { Text("Local Port") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("OPENCODE_PASSWORD") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = workDir, onValueChange = { workDir = it }, label = { Text("Working Directory") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            val p = portText.toIntOrNull() ?: 4096
                            vm.saveSettings(url, p, password, workDir)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
                    ) { Text("Save & Connect") }
                    OutlinedButton(
                        onClick = { vm.openSetupWizard() },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Run Setup Wizard") }
                }

                SectionCard("Termux Server Control") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { vm.startTermuxServer() },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
                        ) { Text("Start Server") }
                        OutlinedButton(
                            onClick = { vm.stopTermuxServer() },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
                        ) { Text("Stop Server") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilledTonalButton(onClick = { vm.installOrUpgradeOpenCode(reinstall = false) }, modifier = Modifier.weight(1f)) {
                            Text("Install / Upgrade")
                        }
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

                SectionCard("OpenCode Providers & Config") {
                    if (state.integrations.isNotEmpty()) {
                        val connected = state.integrations.count { it.connected }
                        Text("$connected / ${state.integrations.size} providers connected · ${state.models.size} models", style = MaterialTheme.typography.bodySmall, color = EmeraldOk)
                    }
                    FilledTonalButton(onClick = { vm.navigate(AppScreen.CONNECT) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Connect Providers (/connect)")
                    }
                    OutlinedTextField(value = shellPath, onValueChange = { shellPath = it }, label = { Text("OpenCode Shell Path") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilledTonalButton(onClick = { vm.updateServerShell(shellPath) }, modifier = Modifier.weight(1f)) { Text("Save Shell") }
                        OutlinedButton(onClick = { vm.reloadServer() }, modifier = Modifier.weight(1f)) { Text("Reload Config") }
                    }
                    if (state.savedPermissions.isNotEmpty()) {
                        Text("Saved Tool Permissions (${state.savedPermissions.size})", style = MaterialTheme.typography.labelMedium, color = colors.primary)
                        state.savedPermissions.take(8).forEach { perm ->
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(perm.action, style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
                                    Text(perm.resource, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                }
                                IconButton(onClick = { vm.deleteSavedPermission(perm.id) }, modifier = Modifier.size(30.dp)) {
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
                        Icon(if (showRawConfig) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = colors.onSurfaceVariant)
                    }
                    AnimatedVisibility(visible = showRawConfig) {
                        Text(
                            text = state.rawConfigJson.ifBlank { "Server offline" }.take(3000),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                }
                }
            }
        }
    }
}

@Composable
private fun ColorThemeSelector(
    selected: com.darkboyjyoti.opencode.data.ColorTheme,
    onSelect: (com.darkboyjyoti.opencode.data.ColorTheme) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    // Brand-free round color theme chips (OpenCode default Indigo first)
    val options = listOf(
        com.darkboyjyoti.opencode.data.ColorTheme.OPENCODE to Color(0xFF6366F1),
        com.darkboyjyoti.opencode.data.ColorTheme.CLAUDE to Color(0xFFD97757),
        com.darkboyjyoti.opencode.data.ColorTheme.GEMINI to Color(0xFF1A73E8),
        com.darkboyjyoti.opencode.data.ColorTheme.CHATGPT to Color(0xFF10A37F),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.background)
            .border(1.dp, colors.outline, RoundedCornerShape(16.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (theme, swatch) ->
            val isSelected = theme == selected
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(if (isSelected) swatch.copy(alpha = 0.16f) else Color.Transparent)
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) swatch else colors.outline.copy(alpha = 0.65f),
                        shape = androidx.compose.foundation.shape.CircleShape,
                    )
                    .clickable { onSelect(theme) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(swatch),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected theme",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeModeSelector(
    selected: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val options = listOf(
        ThemeMode.SYSTEM to "System",
        ThemeMode.DARK to "Dark",
        ThemeMode.LIGHT to "Light",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.background)
            .border(1.dp, colors.outline, RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (mode, label) ->
            val isSelected = mode == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) colors.secondary else Color.Transparent)
                    .clickable { onSelect(mode) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) colors.onSecondary else colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.outline, RoundedCornerShape(18.dp)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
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
        Text(title, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange, colors = claudeSwitchColors())
    }
}

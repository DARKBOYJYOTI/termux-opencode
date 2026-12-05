package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkboyjyoti.opencode.data.PermissionRequest
import com.darkboyjyoti.opencode.ui.AppScreen
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.theme.AmberWarn
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily

@Composable
fun SessionDrawerContent(
    state: AppUiState,
    vm: MainViewModel,
    onCloseDrawer: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, state.sessions) {
        if (query.isBlank()) state.sessions
        else state.sessions.filter { (it.title ?: it.id).contains(query, ignoreCase = true) }
    }

    ModalDrawerSheet(
        drawerContainerColor = colors.surface,
        modifier = Modifier.width(310.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "OpenCode",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search recents...", color = colors.onSurfaceVariant) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = "Recents",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(filtered, key = { it.id }) { session ->
                    val selected = session.id == state.currentSession?.id && state.screen == AppScreen.CHAT
                    val active = session.id in state.activeSessionIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) colors.secondaryContainer else Color.Transparent)
                            .clickable {
                                vm.selectSession(session)
                                onCloseDrawer()
                            }
                            .padding(horizontal = 10.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (active) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldOk)
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = session.title?.ifBlank { session.id.take(14) } ?: session.id.take(14),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { vm.deleteSession(session.id) },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(Icons.Rounded.Delete, "Delete", tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.outline)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.navigate(AppScreen.MCPS); onCloseDrawer() }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Extension, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Text("Connectors & MCP (${state.mcpServers.size})", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
            }

            // Claude-style bottom row: circular Settings on left, circular New Chat on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = colors.surfaceVariant,
                    shape = CircleShape,
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .size(44.dp)
                        .border(1.dp, colors.outline, CircleShape)
                        .clip(CircleShape)
                        .clickable { vm.navigate(AppScreen.SETTINGS); onCloseDrawer() },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Settings, "Settings", tint = colors.onSurface, modifier = Modifier.size(20.dp))
                    }
                }

                Surface(
                    color = colors.secondary,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { vm.createNewSession(); onCloseDrawer() },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.EditNote, "New chat", tint = colors.onSecondary, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelPickerSheet(state: AppUiState, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    var search by remember { mutableStateOf("") }
    val filtered = remember(search, state.models) {
        if (search.isBlank()) state.models
        else state.models.filter {
            it.name.contains(search, true) || it.id.contains(search, true) || it.providerID.contains(search, true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = { vm.toggleModelPicker(false) },
        containerColor = colors.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Select Model", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filter by model or provider...") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            if (filtered.isEmpty()) {
                Text(
                    text = "No models returned yet — connect a provider via /connect or wait a moment for server sync.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filtered, key = { "${it.providerID}/${it.id}" }) { m ->
                        Surface(
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.outline, RoundedCornerShape(14.dp))
                                .clickable { vm.selectModel(m) },
                        ) {
                            Column(modifier = Modifier.padding(13.dp)) {
                                Text(m.name.ifBlank { m.id }, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                                Text("${m.providerID} · ${m.modelID ?: m.id}", style = MaterialTheme.typography.labelSmall, color = colors.primary)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentPickerSheet(state: AppUiState, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = { vm.toggleAgentPicker(false) },
        containerColor = colors.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Switch Agent", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            state.agents.forEach { agent ->
                val isSelected = agent.id == (state.currentSession?.agent ?: "build")
                Surface(
                    color = if (isSelected) colors.primaryContainer else colors.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, if (isSelected) colors.primary else colors.outline, RoundedCornerShape(14.dp))
                        .clickable { vm.selectAgent(agent) },
                ) {
                    Column(modifier = Modifier.padding(13.dp)) {
                        Text(
                            "@${agent.name}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isSelected) colors.primary else colors.onSurface,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (!agent.description.isNullOrBlank()) {
                            Text(agent.description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionSheet(req: PermissionRequest, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = { vm.replyPermission(req, "reject") },
        containerColor = colors.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Shield, null, tint = AmberWarn)
                Spacer(Modifier.width(8.dp))
                Text("Permission Request", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            }
            Text("Action: ${req.action}", style = MaterialTheme.typography.labelMedium, color = colors.primary)
            if (req.resources.isNotEmpty()) {
                Text(
                    text = req.resources.joinToString("\n"),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = colors.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.background)
                        .border(1.dp, colors.outline, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                )
            }
            if (!req.message.isNullOrBlank()) {
                Text(req.message, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { vm.replyPermission(req, "reject") },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
                ) { Text("Reject") }
                FilledTonalButton(
                    onClick = { vm.replyPermission(req, "once") },
                    modifier = Modifier.weight(1f),
                ) { Text("Once") }
                Button(
                    onClick = { vm.replyPermission(req, "always") },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldOk, contentColor = Color.White),
                ) { Text("Always") }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiffViewerSheet(state: AppUiState, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = { vm.toggleDiffSheet(false) },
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectSheet(state: AppUiState, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    var serverUrl by remember(state.settings.serverUrl) { mutableStateOf(state.settings.serverUrl) }
    var serverPass by remember(state.settings.serverPassword) { mutableStateOf(state.settings.serverPassword) }
    var selectedIntegration by remember { mutableStateOf<String?>(null) }
    var apiKeyInput by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = { vm.toggleConnectSheet(false) },
        containerColor = colors.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Connect (/connect)", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)

            OutlinedTextField(
                value = serverUrl,
                onValueChange = { serverUrl = it },
                label = { Text("Server URL") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = serverPass,
                onValueChange = { serverPass = it },
                label = { Text("OPENCODE_PASSWORD") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    val p = serverUrl.substringAfterLast(':').substringBefore('/').toIntOrNull()
                        ?: state.settings.serverPort
                    vm.saveSettings(serverUrl, p, serverPass, state.settings.workingDirectory)
                    vm.toggleConnectSheet(false)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Save & Connect")
            }

            if (state.integrations.isNotEmpty()) {
                HorizontalDivider(color = colors.outline)
                Text("AI Providers & API Keys", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                LazyColumn(
                    modifier = Modifier.heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(state.integrations, key = { it.id }) { integ ->
                        Surface(
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedIntegration = integ.id
                                    apiKeyInput = ""
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(integ.name, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                                    Text(integ.id, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                }
                                Text(
                                    text = if (integ.connected) "Connected" else "Add Key",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (integ.connected) EmeraldOk else colors.primary,
                                )
                            }
                        }
                    }
                }
            }

            if (selectedIntegration != null) {
                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text("API Key for $selectedIntegration") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        vm.connectProviderKey(selectedIntegration!!, apiKeyInput)
                        selectedIntegration = null
                        apiKeyInput = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Save Provider Key") }
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}

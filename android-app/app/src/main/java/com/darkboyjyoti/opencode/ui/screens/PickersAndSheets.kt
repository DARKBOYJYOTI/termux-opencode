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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Delete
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
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.darkboyjyoti.opencode.data.PermissionRequest
import com.darkboyjyoti.opencode.ui.AppScreen
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.theme.AmberWarn
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.ElectricBlue
import com.darkboyjyoti.opencode.ui.theme.ElectricCyan
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.ObsidianBg
import com.darkboyjyoti.opencode.ui.theme.ObsidianBorder
import com.darkboyjyoti.opencode.ui.theme.ObsidianCard
import com.darkboyjyoti.opencode.ui.theme.ObsidianSurface
import com.darkboyjyoti.opencode.ui.theme.TextMuted
import com.darkboyjyoti.opencode.ui.theme.TextPrimary
import com.darkboyjyoti.opencode.ui.theme.TextSecondary

@Composable
fun SessionDrawerContent(
    state: AppUiState,
    vm: MainViewModel,
    onCloseDrawer: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, state.sessions) {
        if (query.isBlank()) state.sessions
        else state.sessions.filter {
            (it.title ?: it.id).contains(query, ignoreCase = true)
        }
    }

    ModalDrawerSheet(
        drawerContainerColor = ObsidianSurface,
        modifier = Modifier.width(310.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("OpenCode", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                FilledTonalButton(
                    onClick = {
                        vm.createNewSession()
                        onCloseDrawer()
                    },
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search sessions...", color = TextMuted) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(filtered, key = { it.id }) { session ->
                    val selected = session.id == state.currentSession?.id && state.screen == AppScreen.CHAT
                    val active = session.id in state.activeSessionIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) ObsidianCard else Color.Transparent)
                            .clickable {
                                vm.selectSession(session)
                                onCloseDrawer()
                            }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = session.title?.ifBlank { session.id.take(12) } ?: session.id.take(12),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (selected) ElectricBlue else TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            session.agent?.let {
                                Text("@$it", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                        }
                        IconButton(
                            onClick = { vm.deleteSession(session.id) },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(Icons.Rounded.Delete, "Delete", tint = TextMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            HorizontalDivider(color = ObsidianBorder)

            NavigationDrawerItem(
                label = { Text("Chat") },
                icon = { Icon(Icons.Rounded.Chat, null) },
                selected = state.screen == AppScreen.CHAT,
                onClick = { vm.navigate(AppScreen.CHAT); onCloseDrawer() },
                colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
            )
            NavigationDrawerItem(
                label = { Text("MCP Servers (${state.mcpServers.size})") },
                icon = { Icon(Icons.Rounded.Extension, null) },
                selected = state.screen == AppScreen.MCPS,
                onClick = { vm.navigate(AppScreen.MCPS); onCloseDrawer() },
                colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
            )
            NavigationDrawerItem(
                label = { Text("Skills & Commands") },
                icon = { Icon(Icons.Rounded.AutoAwesome, null) },
                selected = state.screen == AppScreen.SKILLS,
                onClick = { vm.navigate(AppScreen.SKILLS); onCloseDrawer() },
                colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
            )
            NavigationDrawerItem(
                label = { Text("Settings & Termux") },
                icon = { Icon(Icons.Rounded.Settings, null) },
                selected = state.screen == AppScreen.SETTINGS,
                onClick = { vm.navigate(AppScreen.SETTINGS); onCloseDrawer() },
                colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelPickerSheet(state: AppUiState, vm: MainViewModel) {
    var search by remember { mutableStateOf("") }
    val filtered = remember(search, state.models) {
        if (search.isBlank()) state.models
        else state.models.filter {
            it.name.contains(search, true) || it.id.contains(search, true) || it.providerID.contains(search, true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = { vm.toggleModelPicker(false) },
        containerColor = ObsidianSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Select Model", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filter by model or provider...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(filtered, key = { "${it.providerID}/${it.id}" }) { m ->
                    Surface(
                        color = ObsidianCard,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.selectModel(m) },
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(m.name.ifBlank { m.id }, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Text("${m.providerID} · ${m.modelID ?: m.id}", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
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
fun AgentPickerSheet(state: AppUiState, vm: MainViewModel) {
    ModalBottomSheet(
        onDismissRequest = { vm.toggleAgentPicker(false) },
        containerColor = ObsidianSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Switch Agent", style = MaterialTheme.typography.titleMedium)
            state.agents.forEach { agent ->
                Surface(
                    color = ObsidianCard,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.selectAgent(agent) },
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("@${agent.name}", style = MaterialTheme.typography.bodyMedium, color = ElectricCyan, fontWeight = FontWeight.Bold)
                        if (!agent.description.isNullOrBlank()) {
                            Text(agent.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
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
    ModalBottomSheet(
        onDismissRequest = { vm.replyPermission(req, "reject") },
        containerColor = ObsidianSurface,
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
                Text("Permission Request", style = MaterialTheme.typography.titleMedium)
            }
            Text("Action: ${req.action}", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
            if (req.resources.isNotEmpty()) {
                Text(
                    text = req.resources.joinToString("\n"),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = TextPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(ObsidianBg)
                        .padding(10.dp),
                )
            }
            if (!req.message.isNullOrBlank()) {
                Text(req.message, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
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
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldOk, contentColor = Color.Black),
                ) { Text("Always") }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiffViewerSheet(state: AppUiState, vm: MainViewModel) {
    ModalBottomSheet(
        onDismissRequest = { vm.toggleDiffSheet(false) },
        containerColor = ObsidianSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Session File Diffs (${state.sessionDiffs.size})", style = MaterialTheme.typography.titleMedium)
            if (state.sessionDiffs.isEmpty()) {
                Text("No file modifications recorded in this turn.", color = TextSecondary)
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.sessionDiffs) { diff ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianBg)
                                .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                        ) {
                            Text(
                                text = diff.file.ifBlank { diff.path },
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan,
                            )
                            Text(
                                text = "+${diff.additions} / -${diff.deletions}",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldOk,
                            )
                            diff.patch?.take(1500)?.let {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = TextSecondary,
                                )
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
    var serverUrl by remember(state.settings.serverUrl) { mutableStateOf(state.settings.serverUrl) }
    var serverPass by remember(state.settings.serverPassword) { mutableStateOf(state.settings.serverPassword) }
    var selectedIntegration by remember { mutableStateOf<String?>(null) }
    var apiKeyInput by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = { vm.toggleConnectSheet(false) },
        containerColor = ObsidianSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Connect (/connect)", style = MaterialTheme.typography.titleMedium)

            OutlinedTextField(
                value = serverUrl,
                onValueChange = { serverUrl = it },
                label = { Text("Server URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = serverPass,
                onValueChange = { serverPass = it },
                label = { Text("Server Password") },
                singleLine = true,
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
                Text("Connect Server")
            }

            if (state.integrations.isNotEmpty()) {
                HorizontalDivider(color = ObsidianBorder)
                Text("AI Providers & API Keys", style = MaterialTheme.typography.titleMedium)
                LazyColumn(
                    modifier = Modifier.heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(state.integrations, key = { it.id }) { integ ->
                        Surface(
                            color = ObsidianCard,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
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
                                    Text(integ.name, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                    Text(integ.id, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                }
                                Text(
                                    text = if (integ.connected) "Connected" else "Add Key",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (integ.connected) EmeraldOk else ElectricCyan,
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

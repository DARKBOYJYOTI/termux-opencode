package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.theme.AmberWarn
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.claudeSwitchColors

@Composable
fun McpScreen(
    state: AppUiState,
    vm: MainViewModel,
    onOpenDrawer: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var showAddDialog by remember { mutableStateOf(false) }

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
            CircularChromeButton(onClick = onOpenDrawer) {
                Icon(Icons.Rounded.Menu, "Menu", tint = colors.onSurface, modifier = Modifier.size(20.dp))
            }
            Text("Connectors (${state.mcpServers.size})", style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
            CircularChromeButton(onClick = { vm.refreshMcps() }) {
                Icon(Icons.Rounded.Refresh, "Refresh", tint = colors.onSurface, modifier = Modifier.size(20.dp))
            }
        }

        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (state.mcpServers.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("No MCP servers configured", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                            Text(
                                "Tap + to add a local stdio or remote MCP server.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(state.mcpServers, key = { it.name }) { mcp ->
                                val status = mcp.status.status
                                val statusColor = when (status) {
                                    "connected" -> EmeraldOk
                                    "failed", "needs_auth" -> CoralError
                                    "pending" -> AmberWarn
                                    else -> colors.onSurfaceVariant
                                }
                                Surface(
                                    color = colors.surfaceVariant,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, colors.outline, RoundedCornerShape(16.dp)),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(mcp.title?.ifBlank { mcp.name } ?: mcp.name, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                                            Text(status, style = MaterialTheme.typography.labelSmall, color = statusColor)
                                            if (!mcp.status.error.isNullOrBlank()) {
                                                Text(mcp.status.error, style = MaterialTheme.typography.bodySmall, color = CoralError)
                                            }
                                        }
                                        Switch(
                                            checked = status == "connected",
                                            onCheckedChange = { vm.toggleMcp(mcp) },
                                            colors = claudeSwitchColors(),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        IconButton(onClick = { vm.removeMcp(mcp.name) }) {
                                            Icon(Icons.Rounded.Delete, "Remove", tint = colors.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    FloatingActionButton(
                        onClick = { showAddDialog = true },
                        containerColor = colors.secondary,
                        contentColor = colors.onSecondary,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(18.dp),
                    ) {
                        Icon(Icons.Rounded.Add, "Add MCP")
                    }
                }

                ClaudeBottomNavBar(
                    current = state.screen,
                    mcpCount = state.mcpServers.size,
                    skillsCount = state.skills.size,
                    onNavigate = { vm.navigate(it) },
                )
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var isRemote by remember { mutableStateOf(true) }
        var target by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = colors.surfaceVariant,
            title = { Text("Add MCP Server") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Server Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = isRemote, onClick = { isRemote = true }, label = { Text("Remote URL") })
                        FilterChip(selected = !isRemote, onClick = { isRemote = false }, label = { Text("Local Command") })
                    }
                    OutlinedTextField(
                        value = target,
                        onValueChange = { target = it },
                        label = { Text(if (isRemote) "https://.../mcp" else "npx -y @modelcontextprotocol/...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank() && target.isNotBlank()) {
                        vm.addMcp(name, isRemote, target)
                        showAddDialog = false
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } },
        )
    }
}

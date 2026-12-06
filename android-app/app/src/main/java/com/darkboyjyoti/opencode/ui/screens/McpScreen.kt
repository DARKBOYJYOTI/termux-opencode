package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.components.RefreshingChromeButton
import com.darkboyjyoti.opencode.ui.components.SkeletonCardList
import com.darkboyjyoti.opencode.ui.theme.AmberWarn
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily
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
            RefreshingChromeButton(
                isRefreshing = state.isRefreshingMcps,
                onClick = { vm.refreshMcps() },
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
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (state.isRefreshingMcps) {
                        SkeletonCardList(count = 5)
                    } else if (state.mcpServers.isEmpty()) {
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
                                var expanded by remember(mcp.name) { mutableStateOf(false) }
                                val chevronDeg by animateFloatAsState(
                                    targetValue = if (expanded) 90f else 0f,
                                    animationSpec = tween(180),
                                    label = "mcp_chev",
                                )
                                val status = mcp.status.status
                                val statusColor = when (status) {
                                    "connected" -> EmeraldOk
                                    "failed", "needs_auth" -> CoralError
                                    "pending" -> AmberWarn
                                    else -> colors.onSurfaceVariant
                                }
                                val serverResources = remember(state.mcpResources, mcp.name) {
                                    state.mcpResources.filter { it.server.equals(mcp.name, ignoreCase = true) }
                                }
                                Surface(
                                    color = colors.surfaceVariant,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, colors.outline, RoundedCornerShape(16.dp)),
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(16.dp))
                                                .clickable { expanded = !expanded }
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ChevronRight,
                                                contentDescription = if (expanded) "Collapse" else "Expand",
                                                tint = colors.onSurfaceVariant,
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .rotate(chevronDeg),
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = mcp.title?.ifBlank { mcp.name } ?: mcp.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = colors.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(7.dp)
                                                            .clip(CircleShape)
                                                            .background(statusColor)
                                                    )
                                                    Text(
                                                        text = buildString {
                                                            append(status)
                                                            if (serverResources.isNotEmpty()) {
                                                                append(" · ${serverResources.size} resource${if (serverResources.size == 1) "" else "s"}")
                                                            }
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = statusColor,
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Switch(
                                                checked = status == "connected",
                                                onCheckedChange = { vm.toggleMcp(mcp) },
                                                colors = claudeSwitchColors(),
                                            )
                                        }

                                        AnimatedVisibility(
                                            visible = expanded,
                                            enter = fadeIn(tween(140)) + expandVertically(tween(180)),
                                            exit = fadeOut(tween(100)) + shrinkVertically(tween(140)),
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                HorizontalDivider(color = colors.outline.copy(alpha = 0.6f))

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Text("Server ID", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                                    Text(mcp.name, style = MaterialTheme.typography.labelSmall, color = colors.onSurface)
                                                }

                                                if (!mcp.integrationID.isNullOrBlank()) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                    ) {
                                                        Text("Integration", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                                        Text(mcp.integrationID, style = MaterialTheme.typography.labelSmall, color = colors.primary)
                                                    }
                                                }

                                                if (!mcp.status.error.isNullOrBlank()) {
                                                    Text(
                                                        text = mcp.status.error,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = CoralError,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(CoralError.copy(alpha = 0.1f))
                                                            .padding(10.dp),
                                                    )
                                                }

                                                if (serverResources.isNotEmpty()) {
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        text = "Resources & Templates (${serverResources.size})",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colors.primary,
                                                    )
                                                    serverResources.forEach { res ->
                                                        Column(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clip(RoundedCornerShape(10.dp))
                                                                .background(colors.background)
                                                                .border(1.dp, colors.outline.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                                        ) {
                                                            Text(
                                                                text = res.name,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                fontWeight = FontWeight.Medium,
                                                                color = colors.onSurface,
                                                            )
                                                            if (!res.description.isNullOrBlank()) {
                                                                Text(
                                                                    text = res.description,
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = colors.onSurfaceVariant,
                                                                    maxLines = 2,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                )
                                                            }
                                                            Text(
                                                                text = res.uri,
                                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                                color = colors.onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                    }
                                                } else if (status == "connected") {
                                                    Text(
                                                        text = "Connected — MCP tools are dynamically registered with OpenCode when active in chat.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colors.onSurfaceVariant,
                                                    )
                                                }
                                            }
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

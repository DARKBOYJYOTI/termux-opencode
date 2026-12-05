package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.darkboyjyoti.opencode.ui.AppScreen
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.theme.VioletSkill

@Composable
fun SkillsScreen(
    state: AppUiState,
    vm: MainViewModel,
    onOpenDrawer: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var tab by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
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
            Text("Skills & Commands", style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
            CircularChromeButton(onClick = { vm.refreshSkillsAndCommands() }) {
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
                TabRow(selectedTabIndex = tab, containerColor = colors.surface) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Skills (${state.skills.size})") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("/ Commands (${state.allSlashCommands.size})") })
                }

                if (tab == 0) {
                    if (state.skills.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("No skills loaded", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                            Text(
                                "Add skills under ~/.config/opencode/skills or .opencode/skills.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(state.skills, key = { it.id }) { skill ->
                                Surface(
                                    color = colors.surfaceVariant,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, colors.outline, RoundedCornerShape(16.dp)),
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(skill.name, style = MaterialTheme.typography.titleMedium, color = colors.primary)
                                                if (!skill.description.isNullOrBlank()) {
                                                    Text(skill.description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                            FilledTonalButton(onClick = { vm.activateSkill(skill) }) {
                                                Icon(Icons.Rounded.PlayArrow, null)
                                                Text("Use")
                                            }
                                        }
                                        if (skill.path.isNotBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(skill.path, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(state.allSlashCommands, key = { it.name }) { cmd ->
                            Surface(
                                color = colors.surfaceVariant,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, colors.outline, RoundedCornerShape(14.dp))
                                    .clickable {
                                        vm.navigate(AppScreen.CHAT)
                                        vm.submitInput("/${cmd.name}")
                                    },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("/${cmd.name}", style = MaterialTheme.typography.labelMedium, color = colors.primary, fontWeight = FontWeight.SemiBold)
                                        if (!cmd.description.isNullOrBlank()) {
                                            Text(cmd.description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                        }
                                    }
                                    Text(
                                        if (cmd.isBuiltIn) "built-in" else "server",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (cmd.isBuiltIn) colors.onSurfaceVariant else VioletSkill,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        ClaudeBottomNavBar(current = state.screen, onNavigate = { vm.navigate(it) })
    }
}

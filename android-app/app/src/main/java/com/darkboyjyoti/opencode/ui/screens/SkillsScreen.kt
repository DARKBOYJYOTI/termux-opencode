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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import com.darkboyjyoti.opencode.ui.theme.ElectricCyan
import com.darkboyjyoti.opencode.ui.theme.ObsidianBg
import com.darkboyjyoti.opencode.ui.theme.ObsidianBorder
import com.darkboyjyoti.opencode.ui.theme.ObsidianCard
import com.darkboyjyoti.opencode.ui.theme.ObsidianSurface
import com.darkboyjyoti.opencode.ui.theme.TextMuted
import com.darkboyjyoti.opencode.ui.theme.TextPrimary
import com.darkboyjyoti.opencode.ui.theme.TextSecondary
import com.darkboyjyoti.opencode.ui.theme.VioletSkill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkillsScreen(
    state: AppUiState,
    vm: MainViewModel,
    onOpenDrawer: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }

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
                title = { Text("Skills & Commands") },
                actions = {
                    IconButton(onClick = { vm.refreshSkillsAndCommands() }) {
                        Icon(Icons.Rounded.Refresh, "Refresh", tint = TextSecondary)
                    }
                },
            )
        },
    ) { pad ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad),
        ) {
            TabRow(
                selectedTabIndex = tab,
                containerColor = ObsidianSurface,
            ) {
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
                        Text("No skills loaded", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Add skills under ~/.config/opencode/skills or .opencode/skills.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(state.skills, key = { it.id }) { skill ->
                            Surface(
                                color = ObsidianCard,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp)),
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(skill.name, style = MaterialTheme.typography.titleMedium, color = VioletSkill)
                                            if (!skill.description.isNullOrBlank()) {
                                                Text(
                                                    skill.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        FilledTonalButton(onClick = { vm.activateSkill(skill) }) {
                                            Icon(Icons.Rounded.PlayArrow, null)
                                            Text("Use")
                                        }
                                    }
                                    if (skill.path.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(skill.path, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.allSlashCommands, key = { it.name }) { cmd ->
                        Surface(
                            color = ObsidianCard,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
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
                                    Text("/${cmd.name}", style = MaterialTheme.typography.labelMedium, color = ElectricCyan, fontWeight = FontWeight.Bold)
                                    if (!cmd.description.isNullOrBlank()) {
                                        Text(cmd.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                }
                                Text(
                                    if (cmd.isBuiltIn) "built-in" else "server",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (cmd.isBuiltIn) TextMuted else VioletSkill,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

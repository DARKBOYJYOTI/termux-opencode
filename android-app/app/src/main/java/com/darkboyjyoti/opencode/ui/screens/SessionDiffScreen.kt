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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.darkboyjyoti.opencode.data.FileDiffInfo
import com.darkboyjyoti.opencode.ui.AppScreen
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.components.DiffStatBar
import com.darkboyjyoti.opencode.ui.components.DiffViewMode
import com.darkboyjyoti.opencode.ui.components.OpenCodeDiffView
import com.darkboyjyoti.opencode.ui.components.RefreshingChromeButton
import com.darkboyjyoti.opencode.ui.components.SkeletonCardList
import com.darkboyjyoti.opencode.ui.theme.AmberWarn
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily

@Composable
fun SessionDiffScreen(
    state: AppUiState,
    vm: MainViewModel,
) {
    val colors = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Session Diff, 1 = Git Working Tree
    var viewMode by remember { mutableStateOf(DiffViewMode.UNIFIED) }
    var fullContext by remember { mutableStateOf(false) }
    val expandedMap = remember { mutableStateMapOf<String, Boolean>() }

    val activeList = if (activeTab == 0) state.sessionDiffs else state.vcsDiffs
    val totalAdd = remember(activeList) { activeList.sumOf { it.additions } }
    val totalDel = remember(activeList) { activeList.sumOf { it.deletions } }

    val allExpanded = remember(activeList, activeTab, expandedMap.toMap()) {
        activeList.isNotEmpty() && activeList.indices.all { idx ->
            val key = "${activeTab}_${idx}_${activeList[idx].displayPath}"
            expandedMap[key] ?: (idx < 3)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        // Top Header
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
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Changes", style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
                if (activeList.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${activeList.size} file${if (activeList.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                        Text(
                            text = "+$totalAdd",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldOk,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "-$totalDel",
                            style = MaterialTheme.typography.labelSmall,
                            color = CoralError,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            RefreshingChromeButton(
                isRefreshing = state.isLoadingDiffs,
                onClick = { vm.refreshDiffs(contextLines = if (fullContext) 9999 else 3) },
            )
        }

        // Main Surface
        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
            ) {
                // 2-Tab Switcher: Session Diff vs Git Working Tree
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceVariant)
                        .border(1.dp, colors.outline, RoundedCornerShape(14.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    DiffTabPill(
                        label = "Session (${state.sessionDiffs.size})",
                        selected = activeTab == 0,
                        modifier = Modifier.weight(1f),
                        onClick = { activeTab = 0 },
                    )
                    DiffTabPill(
                        label = "Git Tree (${state.vcsDiffs.size})",
                        selected = activeTab == 1,
                        modifier = Modifier.weight(1f),
                        onClick = { activeTab = 1 },
                    )
                }

                // Compact OpenCode-style review toolbar: Unified/Split + Context + Expand/Collapse all
                if (activeList.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DiffActionChip(
                                label = if (viewMode == DiffViewMode.UNIFIED) "Unified" else "Split",
                                icon = if (viewMode == DiffViewMode.UNIFIED) Icons.Rounded.ViewAgenda else Icons.Rounded.ViewColumn,
                                active = viewMode == DiffViewMode.SPLIT,
                                onClick = {
                                    viewMode = if (viewMode == DiffViewMode.UNIFIED) DiffViewMode.SPLIT else DiffViewMode.UNIFIED
                                },
                            )
                            DiffActionChip(
                                label = if (fullContext) "Full file" else "3 lines",
                                icon = null,
                                active = fullContext,
                                onClick = {
                                    fullContext = !fullContext
                                    vm.refreshDiffs(contextLines = if (fullContext) 9999 else 3)
                                },
                            )
                        }
                        DiffActionChip(
                            label = if (allExpanded) "Collapse all" else "Expand all",
                            icon = if (allExpanded) Icons.Rounded.UnfoldLess else Icons.Rounded.UnfoldMore,
                            active = false,
                            onClick = {
                                val next = !allExpanded
                                activeList.forEachIndexed { idx, d ->
                                    expandedMap["${activeTab}_${idx}_${d.displayPath}"] = next
                                }
                            },
                        )
                    }
                }

                when {
                    state.isLoadingDiffs && activeList.isEmpty() -> {
                        SkeletonCardList(count = 4, modifier = Modifier.weight(1f))
                    }
                    activeList.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(28.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = if (activeTab == 0) "No file changes in this session" else "Working tree is clean",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onSurface,
                                )
                                Text(
                                    text = if (activeTab == 0) {
                                        "Files edited by OpenCode across this chat will appear here."
                                    } else {
                                        "Uncommitted git changes in the active workspace appear here."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            itemsIndexed(activeList, key = { idx, d -> "${activeTab}_${idx}_${d.displayPath}" }) { idx, diff ->
                                val itemKey = "${activeTab}_${idx}_${diff.displayPath}"
                                val expanded = expandedMap[itemKey] ?: (idx < 3)
                                DiffFileCard(
                                    diff = diff,
                                    expanded = expanded,
                                    viewMode = viewMode,
                                    onToggleExpand = { expandedMap[itemKey] = !expanded },
                                    onCopyPatch = { text ->
                                        clipboard.setText(AnnotatedString(text))
                                        vm.showToast("Diff copied")
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiffActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    active: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) colors.primaryContainer else colors.surfaceVariant)
            .border(1.dp, if (active) colors.primary.copy(alpha = 0.45f) else colors.outline, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) colors.primary else colors.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) colors.primary else colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun DiffTabPill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) colors.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) colors.primary else colors.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun DiffFileCard(
    diff: FileDiffInfo,
    expanded: Boolean,
    viewMode: DiffViewMode,
    onToggleExpand: () -> Unit,
    onCopyPatch: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val filePath = diff.displayPath
    val fileName = filePath.substringAfterLast('/').substringAfterLast('\\')
    val dirPath = filePath.substringBeforeLast('/', "").takeIf { it != filePath }
        ?: filePath.substringBeforeLast('\\', "").takeIf { it != filePath }.orEmpty()

    val (badgeText, badgeColor) = when (diff.normalizedStatus) {
        "added" -> "A" to EmeraldOk
        "deleted" -> "D" to CoralError
        else -> "M" to AmberWarn
    }

    val copyableText = diff.patch?.takeIf { it.isNotBlank() } ?: diff.after.orEmpty()

    Surface(
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.outline, RoundedCornerShape(16.dp)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // File header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(if (expanded) 90f else 0f),
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeColor.copy(alpha = 0.16f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = badgeColor,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (dirPath.isNotBlank()) {
                        Text(
                            text = dirPath,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (diff.additions > 0) {
                        Text(
                            "+${diff.additions}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldOk,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (diff.deletions > 0) {
                        Text(
                            "-${diff.deletions}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CoralError,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    DiffStatBar(additions = diff.additions, deletions = diff.deletions)
                }
                if (copyableText.isNotBlank()) {
                    IconButton(
                        onClick = { onCopyPatch(copyableText) },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            Icons.Rounded.ContentCopy,
                            "Copy diff",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }

            // OpenCode-grade syntax-colored diff with line numbers & intraline highlights
            AnimatedVisibility(visible = expanded) {
                OpenCodeDiffView(
                    diff = diff,
                    viewMode = viewMode,
                )
            }
        }
    }
}

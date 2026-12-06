package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.sp
import com.darkboyjyoti.opencode.data.FileDiffInfo
import com.darkboyjyoti.opencode.ui.AppScreen
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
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
    val activeList = if (activeTab == 0) state.sessionDiffs else state.vcsDiffs
    val totalAdd = remember(activeList) { activeList.sumOf { it.additions } }
    val totalDel = remember(activeList) { activeList.sumOf { it.deletions } }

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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                onClick = { vm.refreshDiffs() },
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
                        .padding(horizontal = 16.dp, vertical = 12.dp)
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
                                        "Uncommitted git changes in the active project folder appear here."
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
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            itemsIndexed(activeList, key = { idx, d -> "${activeTab}_${idx}_${d.file.ifBlank { d.path }}" }) { idx, diff ->
                                DiffFileCard(
                                    diff = diff,
                                    initiallyExpanded = idx < 3,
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
    initiallyExpanded: Boolean,
    onCopyPatch: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var expanded by remember(diff.file, diff.path) { mutableStateOf(initiallyExpanded) }
    val filePath = diff.file.ifBlank { diff.path }.ifBlank { "unknown" }
    val fileName = filePath.substringAfterLast('/').substringAfterLast('\\')
    val dirPath = filePath.substringBeforeLast('/', "").takeIf { it != filePath }
        ?: filePath.substringBeforeLast('\\', "").takeIf { it != filePath }.orEmpty()

    val (badgeText, badgeColor) = when (diff.status?.lowercase()) {
        "added" -> "A" to EmeraldOk
        "deleted" -> "D" to CoralError
        else -> "M" to AmberWarn
    }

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
                    .clickable { expanded = !expanded }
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
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (diff.additions > 0) {
                        Text("+${diff.additions}", style = MaterialTheme.typography.labelSmall, color = EmeraldOk, fontWeight = FontWeight.SemiBold)
                    }
                    if (diff.deletions > 0) {
                        Text("-${diff.deletions}", style = MaterialTheme.typography.labelSmall, color = CoralError, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (!diff.patch.isNullOrBlank()) {
                    IconButton(
                        onClick = { onCopyPatch(diff.patch) },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, "Copy patch", tint = colors.onSurfaceVariant, modifier = Modifier.size(15.dp))
                    }
                }
            }

            // Syntax-colored unified diff patch lines
            AnimatedVisibility(visible = expanded) {
                val patch = diff.patch.orEmpty()
                if (patch.isBlank()) {
                    Text(
                        text = "Binary or empty diff",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    )
                } else {
                    val lines = remember(patch) { patch.lines() }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.background)
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = 8.dp),
                    ) {
                        SelectionContainer {
                            Column {
                                lines.forEach { line ->
                                    val (lineBg, lineColor) = when {
                                        line.startsWith("+++") || line.startsWith("---") ->
                                            Color.Transparent to colors.onSurfaceVariant
                                        line.startsWith("@@") ->
                                            colors.primary.copy(alpha = 0.12f) to colors.primary
                                        line.startsWith("+") ->
                                            EmeraldOk.copy(alpha = 0.14f) to EmeraldOk
                                        line.startsWith("-") ->
                                            CoralError.copy(alpha = 0.14f) to CoralError
                                        else ->
                                            Color.Transparent to colors.onSurface
                                    }
                                    Text(
                                        text = line.ifEmpty { " " },
                                        softWrap = false,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontSize = 11.5.sp,
                                            lineHeight = 16.5.sp,
                                        ),
                                        color = lineColor,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(lineBg)
                                            .padding(horizontal = 12.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

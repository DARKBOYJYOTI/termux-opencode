package com.darkboyjyoti.opencode.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import kotlinx.coroutines.delay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.darkboyjyoti.opencode.data.ChatPart
import com.darkboyjyoti.opencode.data.BackgroundShell
import com.darkboyjyoti.opencode.ui.components.DiffViewMode
import com.darkboyjyoti.opencode.ui.components.MarkdownText
import com.darkboyjyoti.opencode.ui.components.OpenCodeDiffView
import com.darkboyjyoti.opencode.ui.theme.AmberWarn
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay

@Composable
internal fun InlineReasoningContent(
    text: String,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val chevronDeg by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "reasoning_chev",
    )
    val previewLine = remember(text) {
        text.trim().lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    }
    val lineCount = remember(text) { text.trim().lineSequence().count() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceVariant)
            .border(1.dp, colors.outline, RoundedCornerShape(12.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onToggle() }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Psychology, null, tint = colors.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (lineCount > 4) "Thinking · $lineCount lines" else "Thinking",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurface,
                    maxLines = 1,
                )
                if (!expanded && previewLine.isNotBlank()) {
                    Text(
                        text = previewLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp).rotate(chevronDeg),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(150)) + expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = androidx.compose.animation.core.spring(
                    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                    stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                ),
            ),
            exit = fadeOut(tween(120)) + shrinkVertically(
                shrinkTowards = Alignment.Top,
                animationSpec = androidx.compose.animation.core.spring(
                    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                    stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                ),
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggle() },
            ) {
                MarkdownText(
                    markdown = text.trim(),
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = if (lineCount > 6) 6.dp else 12.dp),
                )
                if (lineCount > 6) {
                    HorizontalDivider(color = colors.outline.copy(alpha = 0.4f), thickness = 1.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Tap to collapse",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

internal fun extractToolPreview(name: String, inputSummary: String): String? {
    if (inputSummary.isBlank()) return null
    val lower = name.lowercase()
    fun findJsonStr(k: String): String? {
        val m = Regex("\"$k\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(inputSummary) ?: return null
        return m.groupValues[1]
            .replace("\\\"", "\"")
            .replace("\\n", " ")
            .replace("\\\\", "\\")
            .trim()
            .take(120)
            .takeIf { it.isNotBlank() }
    }
    if (lower == "question" || lower == "ask") {
        findJsonStr("question")?.let { return it }
        findJsonStr("header")?.let { return it }
    }
    val keys = when {
        "bash" in lower || "shell" in lower || "exec" in lower -> listOf("command", "cmd", "description")
        "task" in lower || "agent" in lower || "subagent" in lower -> listOf("description", "prompt", "subagent_type")
        "read" in lower || "write" in lower || "edit" in lower -> listOf("filePath", "path", "file")
        "search" in lower || "grep" in lower || "glob" in lower -> listOf("query", "pattern", "path")
        else -> listOf("description", "command", "query", "path")
    }
    for (k in keys) {
        val v = findJsonStr(k)
        if (!v.isNullOrBlank()) return if ("bash" in lower || "shell" in lower) "$ $v" else v
    }
    return null
}

internal fun formatQuestionToolSummary(inputSummary: String): String? {
    val questions = Regex("\"question\"\\s*:\\s*\"([^\"]+)\"").findAll(inputSummary)
        .map { it.groupValues[1].replace("\\n", " ").trim() }
        .toList()
    val labels = Regex("\"label\"\\s*:\\s*\"([^\"]+)\"").findAll(inputSummary)
        .map { it.groupValues[1].replace("\\n", " ").trim() }
        .toList()
    if (questions.isEmpty() && labels.isEmpty()) return null
    return buildString {
        questions.forEachIndexed { i, q ->
            if (i > 0) append("\n")
            append(q)
        }
        if (labels.isNotEmpty()) {
            if (isNotEmpty()) append("\n\n")
            append("Options: ")
            append(labels.joinToString(" · "))
        }
    }
}

// Lightweight client-side elapsed time cache for live tools when the server omits state.time.
// Historical completed tools without server duration stay blank (no fabricated timestamps).
private val toolRunStartMsMap = HashMap<String, Long>()
private val toolObservedDurationMsMap = HashMap<String, Long>()

private fun formatToolDurationCompact(durationMs: Long?): String? {
    if (durationMs == null || durationMs <= 0L) return null
    return if (durationMs < 1000L) "${durationMs}ms"
    else String.format("%.1fs", durationMs / 1000.0)
}

private fun formatLiveElapsedCompact(elapsedMs: Long): String {
    val totalSec = (elapsedMs / 1000L).coerceAtLeast(1L)
    return if (totalSec < 60L) {
        "${totalSec}s"
    } else {
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        if (secs == 0L) "${mins}m" else "${mins}m ${secs}s"
    }
}

@Composable
private fun ToolCopyIconButton(
    textToCopy: String,
    contentDescription: String = "Copy",
) {
    val clipboard = LocalClipboardManager.current
    val colors = MaterialTheme.colorScheme
    var copied by remember(textToCopy) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500L)
            copied = false
        }
    }
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(colors.surfaceVariant.copy(alpha = 0.85f))
            .clickable {
                clipboard.setText(AnnotatedString(textToCopy))
                copied = true
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
            contentDescription = contentDescription,
            tint = if (copied) EmeraldOk else colors.onSurfaceVariant,
            modifier = Modifier.size(13.dp),
        )
    }
}

@Composable
private fun ToolInputDetails(tool: ChatPart.ToolCall) {
    val colors = MaterialTheme.colorScheme
    val lower = tool.name.lowercase()
    val isShell = "bash" in lower || "shell" in lower || "exec" in lower
    val isQuestion = lower == "question" || lower == "ask"
    if (isQuestion) {
        val prettyQ = formatQuestionToolSummary(tool.inputSummary)
        if (prettyQ != null) {
            Text(prettyQ, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            return
        }
    }
    if (tool.inputFields.isEmpty()) {
        if (tool.inputSummary.isNotBlank()) {
            Text(
                text = "Input: ${tool.inputSummary}",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                color = colors.onSurfaceVariant,
            )
        }
        return
    }
    if (isShell) {
        val cmd = tool.inputFields.firstOrNull { it.key == "command" || it.key == "cmd" }?.value
        val desc = tool.inputFields.firstOrNull { it.key == "description" }?.value
        if (!desc.isNullOrBlank()) {
            Text(
                text = desc,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
        }
        if (!cmd.isNullOrBlank()) {
            Surface(
                color = colors.background,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.outline.copy(alpha = 0.65f), RoundedCornerShape(10.dp)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "$ $cmd",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        color = EmeraldOk,
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        softWrap = false,
                    )
                    ToolCopyIconButton(textToCopy = cmd, contentDescription = "Copy command")
                }
            }
            return
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.background.copy(alpha = 0.65f))
            .border(1.dp, colors.outline.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tool.inputFields.forEach { field ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = "${field.key}:",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurfaceVariant.copy(alpha = 0.8f),
                )
                Text(
                    text = field.value,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ToolOutputBox(
    output: String,
    isError: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val borderColor = if (isError) CoralError.copy(alpha = 0.45f) else colors.outline.copy(alpha = 0.6f)
    val bgColor = if (isError) CoralError.copy(alpha = 0.08f) else colors.background
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(10.dp)),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 10.dp, end = 40.dp, top = 8.dp, bottom = 8.dp),
            ) {
                Text(
                    text = output,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = if (isError) CoralError else colors.onSurface,
                    softWrap = false,
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
            ) {
                ToolCopyIconButton(
                    textToCopy = output,
                    contentDescription = if (isError) "Copy error" else "Copy output",
                )
            }
        }
    }
}

@Composable
internal fun ToolCallCard(
    tool: ChatPart.ToolCall,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenSubagentSession: ((String) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val chevronDeg by animateFloatAsState(targetValue = if (expanded) 180f else 0f, animationSpec = tween(200), label = "tool_chev")
    val isRunning = tool.status == "running" || tool.status == "streaming"
    val preview = remember(tool.name, tool.inputSummary) { extractToolPreview(tool.name, tool.inputSummary) }
    val durationLabel = remember(tool.durationMs) { formatToolDurationCompact(tool.durationMs) }
    val statusColor = when (tool.status) {
        "completed" -> EmeraldOk
        "error" -> CoralError
        else -> AmberWarn
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceVariant)
            .border(1.dp, if (isRunning) AmberWarn.copy(alpha = 0.55f) else colors.outline, RoundedCornerShape(12.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onToggle() }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isRunning) {
                ClaudeWaveDots(
                    color = AmberWarn,
                    dotSize = 3.8.dp,
                    spacing = 2.2.dp,
                    travelDistance = 2.dp,
                )
            } else {
                Icon(
                    imageVector = when (tool.status) {
                        "completed" -> Icons.Rounded.CheckCircle
                        "error" -> Icons.Rounded.Error
                        else -> if ("bash" in tool.name.lowercase() || "shell" in tool.name.lowercase()) Icons.Rounded.Terminal else Icons.Rounded.Build
                    },
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(tool.name, style = MaterialTheme.typography.labelMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!preview.isNullOrBlank()) {
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            if (tool.fileDiffs.isNotEmpty()) {
                val totalAdd = remember(tool.fileDiffs) { tool.fileDiffs.sumOf { it.additions } }
                val totalDel = remember(tool.fileDiffs) { tool.fileDiffs.sumOf { it.deletions } }
                if (totalAdd > 0 || totalDel > 0) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (totalAdd > 0) {
                            Text("+$totalAdd", style = MaterialTheme.typography.labelSmall, color = EmeraldOk, fontWeight = FontWeight.SemiBold)
                        }
                        if (totalDel > 0) {
                            Text("-$totalDel", style = MaterialTheme.typography.labelSmall, color = CoralError, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                }
            }
            if (durationLabel != null && !isRunning) {
                Text(
                    text = durationLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant.copy(alpha = 0.78f),
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(tool.status, style = MaterialTheme.typography.labelSmall, color = statusColor)
            Icon(
                Icons.Rounded.ExpandMore,
                null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp).rotate(chevronDeg),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(150)) + expandVertically(tween(200), expandFrom = Alignment.Top),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(160), shrinkTowards = Alignment.Top),
        ) {
            Column(
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (tool.fileDiffs.isNotEmpty()) {
                    tool.fileDiffs.forEach { fileDiff ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, colors.outline.copy(alpha = 0.7f), RoundedCornerShape(10.dp)),
                        ) {
                            if (tool.fileDiffs.size > 1) {
                                Text(
                                    text = fileDiff.displayPath,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(colors.surfaceVariant)
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                            OpenCodeDiffView(
                                diff = fileDiff,
                                viewMode = DiffViewMode.UNIFIED,
                                initialMaxRows = 120,
                            )
                        }
                    }
                } else {
                    ToolInputDetails(tool = tool)
                }
                if (!tool.error.isNullOrBlank()) {
                    ToolOutputBox(output = tool.error, isError = true)
                }
                if (tool.fileDiffs.isEmpty() && tool.outputSummary.isNotBlank()) {
                    ToolOutputBox(output = tool.outputSummary, isError = false)
                }
                val childSid = tool.childSessionId
                if (!childSid.isNullOrBlank() && onOpenSubagentSession != null) {
                    Surface(
                        color = colors.primaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, colors.primary.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .clickable { onOpenSubagentSession(childSid) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = colors.primary, modifier = Modifier.size(14.dp))
                            Text(
                                text = "Open Subagent",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primary,
                            )
                            Icon(Icons.Rounded.ChevronRight, null, tint = colors.primary, modifier = Modifier.size(15.dp))
                        }
                    }
                }
                if (tool.fileDiffs.isNotEmpty() || tool.outputSummary.length > 260) {
                    HorizontalDivider(color = colors.outline.copy(alpha = 0.4f), thickness = 1.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onToggle() }
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Collapse",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

internal fun toolCategoryIcon(toolName: String): androidx.compose.ui.graphics.vector.ImageVector {
    val lower = toolName.lowercase()
    return when {
        "bash" in lower || "shell" in lower || "exec" in lower -> Icons.Rounded.Terminal
        "edit" in lower || "write" in lower || "patch" in lower -> Icons.Rounded.EditNote
        "read" in lower || "view" in lower || "file" in lower -> Icons.Rounded.Description
        "search" in lower || "grep" in lower || "glob" in lower || "find" in lower -> Icons.Rounded.Search
        "task" in lower || "agent" in lower || "subagent" in lower -> Icons.Rounded.AutoAwesome
        else -> Icons.Rounded.Build
    }
}

private fun extractActivityReasoningHeadline(raw: String): String {
    val line = raw.lineSequence()
        .map { it.trim() }
        .map { it.removePrefix("#").removePrefix("#").removePrefix("#").trim() }
        .map { it.trim('*', '_', '`', '>', '-', ' ') }
        .firstOrNull { it.length >= 4 }
        ?: return "Thinking"
    val firstSentence = line.split(Regex("(?<=[.!?])\\s+")).firstOrNull()?.trim().orEmpty().ifBlank { line }
    return if (firstSentence.length > 88) firstSentence.take(85).trimEnd() + "…" else firstSentence
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ClaudeActivityBottomSheet(
    steps: List<ChatPart>,
    isTurnStreaming: Boolean,
    shellDetail: @Composable (BackgroundShell) -> Unit,
    onDismiss: () -> Unit,
    openChildrenDirectly: Boolean = false,
    onOpenSubagentSession: ((String) -> Unit)? = null,
    sectionFor: ((ChatPart) -> String?)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var summaryHeightPx by remember { mutableIntStateOf(0) }
    val tools = remember(steps) { steps.filterIsInstance<ChatPart.ToolCall>() }
    val hasRunningTool = tools.any { it.backgroundShell == null && (it.status == "running" || it.status == "streaming") }
    val isLive = isTurnStreaming || hasRunningTool || tools.any { it.backgroundShell?.status == "running" }
    val showTrailingThinkingNode = isTurnStreaming && !hasRunningTool &&
        steps.lastOrNull() !is ChatPart.Reasoning
    val follow = remember { AutoFollow(true) }
    val summaryListState = rememberLazyListState()
    val order = remember(steps.size, showTrailingThinkingNode) {
        summaryOrder(steps.size, showTrailingThinkingNode)
    }
    val summaryAtEnd by remember {
        derivedStateOf { !summaryListState.canScrollBackward }
    }

    var selectedStepIndex by remember { mutableStateOf<Int?>(null) }
    var selectedStep by remember { mutableStateOf<ChatPart?>(null) }
    var lastSelectedStep by remember { mutableStateOf<ChatPart?>(null) }

    val activeSelectedStep = when (val selected = selectedStep) {
        is ChatPart.ToolCall -> if (selected.shellId == null && selected.id.isBlank()) selected else tools.firstOrNull {
            if (selected.shellId != null) it.shellId == selected.shellId else it.id == selected.id
        }
        is ChatPart.Reasoning -> {
            // Reasoning has no server ID. Only follow a continuation of the selected text.
            val current = selectedStepIndex?.let { steps.getOrNull(it) } as? ChatPart.Reasoning
            current?.takeIf { it.text.startsWith(selected.text) } ?: selected
        }
        else -> null
    }
    LaunchedEffect(activeSelectedStep) {
        if (activeSelectedStep != null) {
            lastSelectedStep = activeSelectedStep
        }
    }
    LaunchedEffect(follow, summaryAtEnd, summaryListState.isScrollInProgress) {
        follow.moved(summaryAtEnd)
        if (!summaryListState.isScrollInProgress) {
            follow.settle(summaryAtEnd)
        }
    }
    LaunchedEffect(order, follow.enabled, activeSelectedStep == null) {
        if (follow.enabled && activeSelectedStep == null && !summaryListState.isScrollInProgress) {
            summaryListState.requestScrollToItem(0)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(
            shouldDismissOnBackPress = activeSelectedStep == null,
        ),
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.onSurfaceVariant.copy(alpha = 0.28f)),
                )
            }
        },
    ) {
        BackHandler(enabled = activeSelectedStep != null) {
            selectedStep = null
            selectedStepIndex = null
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            // Claude-style clean top bar: Close / Back on left, centered title, live indicator on right
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 0.dp),
            ) {
                IconButton(
                    onClick = {
                        if (activeSelectedStep != null) {
                            selectedStep = null
                            selectedStepIndex = null
                        } else {
                            onDismiss()
                        }
                    },
                    modifier = Modifier.align(Alignment.CenterStart),
                ) {
                    AnimatedContent(
                        targetState = activeSelectedStep != null,
                        transitionSpec = {
                            fadeIn(tween(160, easing = FastOutSlowInEasing)) togetherWith
                                fadeOut(tween(110))
                        },
                        label = "sheet_nav_icon",
                    ) { inDetail ->
                        Icon(
                            imageVector = if (inDetail) {
                                Icons.AutoMirrored.Rounded.ArrowBack
                            } else {
                                Icons.Rounded.Close
                            },
                            contentDescription = if (inDetail) "Back to summary" else "Close",
                            tint = colors.onSurface,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                val headerTitle = when (activeSelectedStep) {
                    is ChatPart.ToolCall -> activeSelectedStep.name
                    is ChatPart.Reasoning -> "Thinking"
                    else -> "Summary"
                }
                AnimatedContent(
                    targetState = headerTitle,
                    transitionSpec = {
                        fadeIn(tween(170, easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(110))
                    },
                    label = "sheet_header_title",
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 52.dp),
                ) { titleText ->
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (isLive && activeSelectedStep == null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 12.dp),
                    ) {
                        ClaudeWaveDots(
                            color = colors.primary,
                            dotSize = 4.dp,
                            spacing = 2.5.dp,
                            travelDistance = 2.5.dp,
                        )
                    }
                }
            }

            val preservedHeightDp = with(density) { summaryHeightPx.toDp() }.coerceIn(180.dp, 560.dp)
            val summaryListAlpha by animateFloatAsState(
                targetValue = if (activeSelectedStep == null) 1f else 0f,
                animationSpec = tween(180, easing = FastOutSlowInEasing),
                label = "sheet_summary_alpha",
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(tween(220, easing = FastOutSlowInEasing)),
            ) {
                LazyColumn(
                    state = summaryListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 560.dp)
                        .onSizeChanged { sz ->
                            if (activeSelectedStep == null && sz.height > summaryHeightPx) {
                                summaryHeightPx = sz.height
                            } else if (activeSelectedStep == null && sz.height > 0 && summaryHeightPx == 0) {
                                summaryHeightPx = sz.height
                            }
                        }
                        .alpha(summaryListAlpha)
                        .pointerInput(follow) {
                            awaitEachGesture {
                                awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial,
                                )
                                follow.touch(preserveOnTap = true)
                                try {
                                    do {
                                        val event = awaitPointerEvent(PointerEventPass.Final)
                                    } while (event.changes.any { it.pressed })
                                } finally {
                                    follow.release()
                                }
                            }
                        }
                        .nestedScroll(rememberActivitySheetAutoFollowScroll(follow)),
                    userScrollEnabled = activeSelectedStep == null,
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
                ) {
                    itemsIndexed(
                        items = order,
                        key = { _, idx ->
                            when (val step = steps.getOrNull(idx)) {
                                null -> "live_thinking_tail"
                                is ChatPart.ToolCall -> "tool_${idx}_${step.id}"
                                is ChatPart.Reasoning -> "reason_$idx"
                                else -> "step_$idx"
                            }
                        },
                    ) { position, idx ->
                        val step = steps.getOrNull(idx)
                        val isFirst = position == 0
                        val isLast = position == order.lastIndex
                        val classifier = sectionFor
                        val section = if (step != null) classifier?.invoke(step) else null
                        val prevSection = if (classifier != null && position > 0) {
                            order.getOrNull(position - 1)?.let { steps.getOrNull(it) }?.let(classifier)
                        } else null
                        val nextSection = if (classifier != null && position < order.lastIndex) {
                            order.getOrNull(position + 1)?.let { steps.getOrNull(it) }?.let(classifier)
                        } else null
                        val showTopLine = if (classifier == null) !isFirst else section != null && section == prevSection
                        val showBottomLine = if (classifier == null) !isLast else section != null && section == nextSection
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (!section.isNullOrBlank() && section != prevSection) {
                                Text(
                                    text = section,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(
                                        start = ACTIVITY_TIMELINE_HEADER_START_DP.dp,
                                        top = if (position == 0) 2.dp else 14.dp,
                                        bottom = 2.dp,
                                    ),
                                )
                            }
                            when (step) {
                                is ChatPart.Reasoning -> {
                                    val isLatestLiveThought = isTurnStreaming && !hasRunningTool && idx == steps.lastIndex
                                    ActivityTimelineReasoningRow(
                                        text = step.text,
                                        isLive = isLatestLiveThought,
                                        showTopLine = showTopLine,
                                        showBottomLine = showBottomLine,
                                        onClick = { selectedStep = step; selectedStepIndex = idx },
                                    )
                                }
                                is ChatPart.ToolCall -> {
                                    ActivityTimelineToolRow(
                                        tool = step,
                                        showTopLine = showTopLine,
                                        showBottomLine = showBottomLine,
                                        onClick = {
                                            val child = step.childSessionId
                                            if (openChildrenDirectly && child != null && onOpenSubagentSession != null) {
                                                onDismiss()
                                                onOpenSubagentSession(child)
                                            } else {
                                                selectedStep = step
                                                selectedStepIndex = null
                                            }
                                        },
                                    )
                                }
                                null -> Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ActivityTimelineRail(
                                        showTopLine = false,
                                        showBottomLine = steps.isNotEmpty(),
                                        nodeContent = {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(colors.primary),
                                            )
                                        },
                                    )
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(
                                                start = ACTIVITY_TIMELINE_TEXT_GAP_DP.dp,
                                                top = activityTimelineContentTopPaddingDp().dp,
                                                bottom = activityTimelineContentBottomPaddingDp().dp,
                                            )
                                            .height(22.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = "Thinking",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.onSurfaceVariant,
                                        )
                                        ClaudeWaveDots(
                                            color = colors.primary,
                                            dotSize = 3.5.dp,
                                            spacing = 2.dp,
                                            travelDistance = 2.dp,
                                        )
                                    }
                                }
                                else -> Unit
                            }
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = activeSelectedStep != null,
                    enter = slideInHorizontally(
                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                        initialOffsetX = { it / 5 },
                    ) + fadeIn(tween(180)),
                    exit = slideOutHorizontally(
                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                        targetOffsetX = { it / 5 },
                    ) + fadeOut(tween(140)),
                ) {
                    val detailStep = activeSelectedStep ?: lastSelectedStep
                    if (detailStep != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = preservedHeightDp, max = 560.dp)
                                .background(colors.surface),
                        ) {
                            when (detailStep) {
                                is ChatPart.ToolCall -> if (detailStep.backgroundShell != null) {
                                    androidx.compose.runtime.key(detailStep.backgroundShell.shellId) {
                                        shellDetail(detailStep.backgroundShell)
                                    }
                                } else ActivityToolDetailContent(
                                    tool = detailStep,
                                    onOpenSubagentSession = if (onOpenSubagentSession != null) {
                                        { subId ->
                                            onDismiss()
                                            onOpenSubagentSession(subId)
                                        }
                                    } else null,
                                )
                                is ChatPart.Reasoning -> ActivityReasoningDetailContent(text = detailStep.text)
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityTimelineRail(
    showTopLine: Boolean,
    showBottomLine: Boolean,
    nodeContent: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val lineColor = colors.outline.copy(alpha = 0.45f)
    Box(
        modifier = Modifier
            .width(ACTIVITY_TIMELINE_RAIL_WIDTH_DP.dp)
            .fillMaxHeight(),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val x = size.width / 2f
            val nodeCenterY = activityTimelineNodeCenterY(size.height)
            val stroke = 1.5.dp.toPx()
            if (showTopLine) {
                drawLine(
                    color = lineColor,
                    start = Offset(x, 0f),
                    end = Offset(x, nodeCenterY),
                    strokeWidth = stroke,
                )
            }
            if (showBottomLine) {
                drawLine(
                    color = lineColor,
                    start = Offset(x, nodeCenterY),
                    end = Offset(x, size.height),
                    strokeWidth = stroke,
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(22.dp)
                .clip(CircleShape)
                .background(colors.surface),
            contentAlignment = Alignment.Center,
        ) {
            nodeContent()
        }
    }
}

@Composable
private fun ActivityTimelineReasoningRow(
    text: String,
    isLive: Boolean,
    showTopLine: Boolean,
    showBottomLine: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val headline = remember(text) { extractActivityReasoningHeadline(text) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActivityTimelineRail(
            showTopLine = showTopLine,
            showBottomLine = showBottomLine,
            nodeContent = {
                Icon(
                    imageVector = Icons.Rounded.Psychology,
                    contentDescription = null,
                    tint = if (isLive) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.78f),
                    modifier = Modifier.size(15.dp),
                )
            },
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(
                    start = ACTIVITY_TIMELINE_TEXT_GAP_DP.dp,
                    top = activityTimelineContentTopPaddingDp().dp,
                    bottom = activityTimelineContentBottomPaddingDp().dp,
                )
                .clip(RoundedCornerShape(10.dp))
                .clickable { onClick() }
                .padding(horizontal = ACTIVITY_TIMELINE_INNER_HORIZONTAL_PADDING_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val firstLineHeight = with(LocalDensity.current) { 22.dp.toSp() }
            Text(
                text = headline,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = firstLineHeight),
                color = if (isLive) colors.onSurface else colors.onSurface.copy(alpha = 0.9f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier.size(ACTIVITY_TIMELINE_CHEVRON_SLOT_DP.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Open thinking",
                    tint = colors.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun ActivityReasoningDetailContent(text: String) {
    val colors = MaterialTheme.colorScheme
    val clean = remember(text) { text.trim() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            color = colors.surfaceVariant.copy(alpha = 0.55f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, colors.outline.copy(alpha = 0.65f), RoundedCornerShape(14.dp)),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                MarkdownText(
                    markdown = clean,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 42.dp, top = 12.dp, bottom = 14.dp),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                ) {
                    ToolCopyIconButton(textToCopy = clean, contentDescription = "Copy thought")
                }
            }
        }
    }
}

@Composable
private fun ActivityTimelineToolRow(
    tool: ChatPart.ToolCall,
    showTopLine: Boolean,
    showBottomLine: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isRunning = tool.status == "running" || tool.status == "streaming"
    val isError = tool.status == "error"
    val preview = tool.backgroundShell?.command ?: remember(tool.name, tool.inputSummary) {
        extractToolPreview(tool.name, tool.inputSummary)
    }
    val toolKey = remember(tool.id, tool.name, tool.inputSummary) {
        tool.id.ifBlank { "${tool.name}_${tool.inputSummary.hashCode()}" }
    }
    var liveNowMs by remember(toolKey, isRunning) { mutableLongStateOf(System.currentTimeMillis()) }
    var observedDurationMs by remember(toolKey) { mutableLongStateOf(toolObservedDurationMsMap[toolKey] ?: -1L) }
    LaunchedEffect(isRunning, toolKey) {
        if (isRunning) {
            toolRunStartMsMap.getOrPut(toolKey) { System.currentTimeMillis() }
            while (true) {
                liveNowMs = System.currentTimeMillis()
                delay(1000)
            }
        } else {
            val startedAt = toolRunStartMsMap[toolKey]
            if (startedAt != null && tool.durationMs == null) {
                val cached = toolObservedDurationMsMap.getOrPut(toolKey) {
                    (System.currentTimeMillis() - startedAt).coerceAtLeast(100L)
                }
                observedDurationMs = cached
            }
        }
    }
    val effectiveDurationMs = tool.durationMs ?: if (!isRunning && observedDurationMs > 0L) observedDurationMs else null
    val durationLabel = remember(effectiveDurationMs) { formatToolDurationCompact(effectiveDurationMs) }
    val runningStartMs = if (isRunning) tool.backgroundShell?.started?.takeIf { it > 0 }
        ?: tool.startedMs.takeIf { it > 0 }
        ?: toolRunStartMsMap.getOrPut(toolKey) { liveNowMs } else null
    val runningElapsedLabel = if (isRunning && runningStartMs != null) {
        formatLiveElapsedCompact(liveNowMs - runningStartMs)
    } else null
    val totalAdd = remember(tool.fileDiffs) { tool.fileDiffs.sumOf { it.additions } }
    val totalDel = remember(tool.fileDiffs) { tool.fileDiffs.sumOf { it.deletions } }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActivityTimelineRail(
            showTopLine = showTopLine,
            showBottomLine = showBottomLine,
            nodeContent = {
                when {
                    isRunning -> Box(
                        modifier = Modifier.size(22.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = AmberWarn,
                            trackColor = AmberWarn.copy(alpha = 0.22f),
                            strokeWidth = 1.8.dp,
                        )
                        Icon(
                            imageVector = toolCategoryIcon(tool.name),
                            contentDescription = null,
                            tint = AmberWarn,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    isError -> Icon(
                        imageVector = Icons.Rounded.Error,
                        contentDescription = null,
                        tint = CoralError,
                        modifier = Modifier.size(17.dp),
                    )
                    tool.status == "unknown" -> Icon(
                        imageVector = toolCategoryIcon(tool.name),
                        contentDescription = "Status unavailable",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    else -> Icon(
                        imageVector = toolCategoryIcon(tool.name),
                        contentDescription = null,
                        tint = EmeraldOk.copy(alpha = 0.9f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            },
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(
                    start = ACTIVITY_TIMELINE_TEXT_GAP_DP.dp,
                    top = activityTimelineContentTopPaddingDp().dp,
                    bottom = activityTimelineContentBottomPaddingDp().dp,
                )
                .clip(RoundedCornerShape(10.dp))
                .clickable { onClick() }
                .padding(horizontal = ACTIVITY_TIMELINE_INNER_HORIZONTAL_PADDING_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = tool.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (isError) CoralError else colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (totalAdd > 0 || totalDel > 0) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (totalAdd > 0) {
                                Text("+$totalAdd", style = MaterialTheme.typography.labelSmall, color = EmeraldOk, fontWeight = FontWeight.SemiBold)
                            }
                            if (totalDel > 0) {
                                Text("-$totalDel", style = MaterialTheme.typography.labelSmall, color = CoralError, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (isRunning && runningElapsedLabel != null) {
                        Text(
                            text = runningElapsedLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = AmberWarn.copy(alpha = 0.9f),
                            maxLines = 1,
                        )
                    } else if (!isRunning && durationLabel != null) {
                        Text(
                            text = durationLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant.copy(alpha = 0.72f),
                            maxLines = 1,
                        )
                    }
                }
                if (!preview.isNullOrBlank()) {
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }
            Box(
                modifier = Modifier.size(ACTIVITY_TIMELINE_CHEVRON_SLOT_DP.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Inspect tool",
                    tint = colors.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun ActivityToolDetailContent(
    tool: ChatPart.ToolCall,
    onOpenSubagentSession: ((String) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val durationLabel = remember(tool.durationMs) { formatToolDurationCompact(tool.durationMs) }
    val statusColor = when (tool.status) {
        "completed" -> EmeraldOk
        "error" -> CoralError
        else -> AmberWarn
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 180.dp, max = 560.dp)
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = toolCategoryIcon(tool.name),
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = tool.status.replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.labelMedium,
                color = statusColor,
                fontWeight = FontWeight.SemiBold,
            )
            if (durationLabel != null) {
                Text(
                    text = "· $durationLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
            if (tool.fileDiffs.isNotEmpty()) {
                val totalAdd = remember(tool.fileDiffs) { tool.fileDiffs.sumOf { it.additions } }
                val totalDel = remember(tool.fileDiffs) { tool.fileDiffs.sumOf { it.deletions } }
                Spacer(Modifier.weight(1f))
                if (totalAdd > 0) {
                    Text("+$totalAdd", style = MaterialTheme.typography.labelSmall, color = EmeraldOk, fontWeight = FontWeight.SemiBold)
                }
                if (totalDel > 0) {
                    Text("-$totalDel", style = MaterialTheme.typography.labelSmall, color = CoralError, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (tool.fileDiffs.isNotEmpty()) {
            tool.fileDiffs.forEach { fileDiff ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, colors.outline.copy(alpha = 0.7f), RoundedCornerShape(12.dp)),
                ) {
                    if (tool.fileDiffs.size > 1) {
                        Text(
                            text = fileDiff.displayPath,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceVariant)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    OpenCodeDiffView(
                        diff = fileDiff,
                        viewMode = DiffViewMode.UNIFIED,
                        initialMaxRows = 160,
                    )
                }
            }
        } else {
            ToolInputDetails(tool = tool)
        }

        if (!tool.error.isNullOrBlank()) {
            ToolOutputBox(output = tool.error, isError = true)
        }
        if (tool.fileDiffs.isEmpty() && tool.outputSummary.isNotBlank()) {
            ToolOutputBox(output = tool.outputSummary, isError = false)
        }

        val childSid = tool.childSessionId
        if (!childSid.isNullOrBlank() && onOpenSubagentSession != null) {
            Surface(
                color = colors.primaryContainer.copy(alpha = 0.65f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, colors.primary.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .clickable { onOpenSubagentSession(childSid) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = colors.primary, modifier = Modifier.size(15.dp))
                    Text(
                        text = "Open Subagent",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary,
                    )
                    Icon(Icons.Rounded.ChevronRight, null, tint = colors.primary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun rememberActivitySheetAutoFollowScroll(follow: AutoFollow): NestedScrollConnection = remember(follow) {
    object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput) {
                // Summary follows its top edge; chat follows its bottom edge.
                follow.drag(-available.y)
            }
            return Offset.Zero
        }
    }
}

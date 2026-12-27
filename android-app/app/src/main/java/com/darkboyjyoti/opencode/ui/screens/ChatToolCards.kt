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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.darkboyjyoti.opencode.data.ChatPart
import com.darkboyjyoti.opencode.data.SessionInfo
import com.darkboyjyoti.opencode.ui.components.DiffViewMode
import com.darkboyjyoti.opencode.ui.components.OpenCodeDiffView
import com.darkboyjyoti.opencode.ui.theme.AmberWarn
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily
import com.darkboyjyoti.opencode.ui.theme.VioletSkill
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
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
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

@Composable
internal fun SubagentsStrip(
    subagents: List<SessionInfo>,
    activeIds: Set<String>,
    onOpenSubagent: (SessionInfo) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceVariant)
            .border(1.dp, colors.outline, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = VioletSkill, modifier = Modifier.size(16.dp))
            Text(
                text = "Subagents (${subagents.size})",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurface,
                fontWeight = FontWeight.SemiBold,
            )
        }
        subagents.forEach { sub ->
            val running = sub.id in activeIds
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.background)
                    .clickable { onOpenSubagent(sub) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (running) {
                    ClaudeWaveDots(
                        color = EmeraldOk,
                        dotSize = 3.8.dp,
                        spacing = 2.2.dp,
                        travelDistance = 2.dp,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(EmeraldOk)
                    )
                }
                Text(
                    text = sub.title?.ifBlank { sub.agent ?: "Subagent" } ?: (sub.agent ?: "Subagent"),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (running) "running" else "done",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (running) AmberWarn else EmeraldOk,
                )
            }
        }
    }
}

private fun formatToolDurationCompact(durationMs: Long?): String? {
    if (durationMs == null || durationMs <= 0L) return null
    return if (durationMs < 1000L) "${durationMs}ms"
    else String.format("%.1fs", durationMs / 1000.0)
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

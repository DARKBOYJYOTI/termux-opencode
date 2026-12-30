package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkboyjyoti.opencode.data.BackgroundShell
import com.darkboyjyoti.opencode.data.ChatPart
import com.darkboyjyoti.opencode.data.SessionInfo
import com.darkboyjyoti.opencode.ui.ShellActivity
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily

internal const val SESSION_ACTIVITY = "session_activity"

private fun BackgroundShell.label() = when (status) {
    "running" -> "Running"
    "completed" -> "Completed"
    "cancelled", "killed" -> "Cancelled"
    "unknown" -> "Status unavailable"
    else -> "Failed"
}

internal fun BackgroundShell.asActivityStep() = ChatPart.ToolCall(
    id = "bg_$shellId",
    name = "Shell · ${label()}",
    status = when (status) {
        "running", "completed", "unknown" -> status
        else -> "error"
    },
    durationMs = if (started > 0 && completed >= started) completed - started else null,
    shellId = shellId,
    backgroundShell = this,
)

internal fun runningActivityLabel(shells: Int, subagents: Int): String? =
    buildList {
        if (shells > 0) add("$shells BG running")
        if (subagents > 0) add("$subagents Sub running")
    }.joinToString(" · ").ifEmpty { null }

internal fun completedActivityLabel(shells: Int, subagents: Int): String? =
    buildList {
        if (shells > 0) add(if (shells == 1) "1 background shell" else "$shells background shells")
        if (subagents > 0) add(if (subagents == 1) "1 subagent" else "$subagents subagents")
    }.joinToString(" · ").ifEmpty { null }

internal fun sessionActivitySteps(
    shells: List<BackgroundShell>,
    children: List<SessionInfo>,
    runningChildIds: Set<String> = emptySet(),
): List<ChatPart.ToolCall> {
    val shellSteps = shells.distinctBy { it.shellId }.map { shell ->
        (shell.status == "running") to (shell.started to shell.asActivityStep())
    }
    val childSteps = children.distinctBy { it.id }.map { child ->
        val running = child.id in runningChildIds
        val created = child.time.created.toLong()
        val updated = child.time.updated.toLong()
        val outcome = child.outcome?.lowercase().orEmpty()
        val status = when {
            running -> "running"
            "error" in outcome || "fail" in outcome || "cancel" in outcome -> "error"
            else -> "completed"
        }
        val durationMs = if (!running && created > 0 && updated > created) updated - created else null
        running to (created to ChatPart.ToolCall(
            id = "child_${child.id}",
            name = "Subagent · ${child.title?.takeIf { it.isNotBlank() } ?: child.agent ?: child.id}",
            status = status,
            durationMs = durationMs,
            childSessionId = child.id,
            startedMs = created,
        ))
    }
    val combined = shellSteps + childSteps
    val (active, history) = combined.partition { it.first }
    // Summary reverses the chronological source list for display, so history goes first here.
    return (history.sortedBy { it.second.first } + active.sortedBy { it.second.first })
        .map { it.second.second }
}

internal fun sessionActivitySection(step: ChatPart): String? = when (step) {
    is ChatPart.ToolCall -> if (step.status == "running" || step.status == "streaming") "Running" else "Completed"
    else -> null
}

@Composable
internal fun ActivitySubtitle(label: String, live: Boolean = true) {
    val pulse = rememberInfiniteTransition(label = "activity")
    val opacity by pulse.animateFloat(
        initialValue = 1f, targetValue = 0.45f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "activity dot",
    )
    val color = if (live) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).graphicsLayer { alpha = if (live) opacity else 0.7f }.background(color, CircleShape))
        Text(
            text = label,
            modifier = Modifier.padding(start = 5.dp),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun BackgroundShellDetail(
    shell: BackgroundShell,
    activity: ShellActivity,
    sessionId: String,
    onStop: () -> Unit,
) {
    val running = shell.status == "running"
    var lastOutput by remember(sessionId, shell.shellId) { mutableStateOf("") }
    if (running || (shell.output.isEmpty() && shell.jobId != null)) {
        val stream = remember(sessionId, shell.shellId, running) {
            activity.output(sessionId, shell.shellId, running)
        }
        val text by stream.collectAsStateWithLifecycle(initialValue = "")
        LaunchedEffect(text) { if (text.isNotEmpty()) lastOutput = text }
    }
    val output = if (running) lastOutput.ifEmpty { shell.output } else shell.output.ifEmpty { lastOutput }
    val clipboard = LocalClipboardManager.current
    val scroll = rememberScrollState()
    var follow by remember { mutableStateOf(true) }
    LaunchedEffect(scroll) {
        snapshotFlow { scroll.isScrollInProgress to scroll.canScrollForward }.collect { (moving, more) ->
            if (moving) follow = !more
        }
    }
    LaunchedEffect(scroll.maxValue, follow, running) {
        if (running && follow && !scroll.isScrollInProgress) scroll.scrollTo(scroll.maxValue)
    }
    Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(shell.label(), style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.weight(1f))
            TextButton(
                enabled = output.isNotEmpty(),
                onClick = { clipboard.setText(AnnotatedString(output)) },
            ) { Text("Copy") }
            if (running && shell.jobId != null) {
                TextButton(onClick = onStop) { Text("Stop", color = MaterialTheme.colorScheme.error) }
            }
        }
        Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(scroll).padding(bottom = 24.dp)) {
            Text("$ ${shell.command}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily))
            Text(
                output.ifEmpty { if (running) "Waiting for output…" else "No output" },
                modifier = Modifier.padding(top = 10.dp),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

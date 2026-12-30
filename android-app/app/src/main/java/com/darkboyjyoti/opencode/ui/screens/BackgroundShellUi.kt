package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkboyjyoti.opencode.data.BackgroundShell
import com.darkboyjyoti.opencode.data.ChatPart
import com.darkboyjyoti.opencode.ui.ShellActivity
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BackgroundShellBottomSheet(
    shell: BackgroundShell,
    activity: ShellActivity,
    sessionId: String,
    onStop: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = shell.command.trim().ifBlank { "Shell output" },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.size(22.dp))
                }
            }
            BackgroundShellDetail(shell, activity, sessionId, onStop)
        }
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

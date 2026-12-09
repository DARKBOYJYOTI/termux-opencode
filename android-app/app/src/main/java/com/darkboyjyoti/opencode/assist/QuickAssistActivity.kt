package com.darkboyjyoti.opencode.assist

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.darkboyjyoti.opencode.MainActivity
import com.darkboyjyoti.opencode.data.AppPrefs
import com.darkboyjyoti.opencode.data.ChatMessage
import com.darkboyjyoti.opencode.data.ChatPart
import com.darkboyjyoti.opencode.data.EdgeTtsManager
import com.darkboyjyoti.opencode.data.FeedbackManager
import com.darkboyjyoti.opencode.data.OpenCodeApi
import com.darkboyjyoti.opencode.data.StandaloneEngineService
import com.darkboyjyoti.opencode.data.UserSettings
import com.darkboyjyoti.opencode.data.VoiceInputManager
import com.darkboyjyoti.opencode.data.extractPortFromUrl
import com.darkboyjyoti.opencode.data.isLocalhostUrl
import com.darkboyjyoti.opencode.ui.components.VoiceInputController
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily
import com.darkboyjyoti.opencode.ui.theme.OpenCodeTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lightweight floating bottom-sheet overlay launched by:
 * 1) Home Screen Widget (Text bar OR Mic button)
 * 2) Android Default Digital Assistant (power-button hold / corner swipe / ACTION_ASSIST)
 *
 * Supports BOTH Text typing AND Voice input (Gemini STT + Android fallback), live streaming
 * AI replies, copy/speak actions, and 1-tap handoff to the full OpenCode chat app.
 */
class QuickAssistActivity : ComponentActivity() {

    companion object {
        const val EXTRA_START_VOICE = "extra_start_voice"
        const val EXTRA_FROM_ASSISTANT = "extra_from_assistant"
    }

    private val startVoiceState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startVoiceState.value = intent?.getBooleanExtra(EXTRA_START_VOICE, false) ?: false
        VoiceInputManager.init(applicationContext)
        EdgeTtsManager.init(applicationContext)
        VoiceInputManager.onAppResumed()
        EdgeTtsManager.onAppResumed()

        setContent {
            val prefs = remember { AppPrefs(applicationContext) }
            val settings by prefs.settingsFlow.collectAsState(initial = UserSettings())
            OpenCodeTheme(
                themeMode = settings.themeMode,
                colorTheme = settings.colorTheme,
            ) {
                QuickAssistSheet(
                    settings = settings,
                    autoStartVoice = startVoiceState.value,
                    onConsumeAutoVoice = { startVoiceState.value = false },
                    onDismiss = { finish() },
                    onOpenInFullApp = { sid ->
                        val openIntent = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            if (!sid.isNullOrBlank()) {
                                putExtra(FeedbackManager.EXTRA_OPEN_SESSION_ID, sid)
                            }
                        }
                        startActivity(openIntent)
                        finish()
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_START_VOICE, false)) {
            startVoiceState.value = true
        }
    }

    override fun onStop() {
        super.onStop()
        VoiceInputManager.onAppBackgrounded()
    }
}

@Composable
private fun QuickAssistSheet(
    settings: UserSettings,
    autoStartVoice: Boolean,
    onConsumeAutoVoice: () -> Unit,
    onDismiss: () -> Unit,
    onOpenInFullApp: (String?) -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    val serverUrl = settings.activeServer?.url?.ifBlank { settings.serverUrl } ?: settings.serverUrl
    val serverPassword = settings.activeServer?.password ?: settings.serverPassword
    val workingDir = settings.activeServer?.workingDirectory?.ifBlank { settings.workingDirectory } ?: settings.workingDirectory

    val api = remember(serverUrl, serverPassword) {
        OpenCodeApi(baseUrl = serverUrl, password = serverPassword)
    }

    var isConnected by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Connecting…") }
    var sessionId by remember { mutableStateOf<String?>(null) }
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var inputText by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    var pollJob by remember { mutableStateOf<Job?>(null) }

    val isRecording by VoiceInputManager.isRecording.collectAsState()
    val isTranscribing by VoiceInputManager.isTranscribing.collectAsState()
    val recSec by VoiceInputManager.recordingSeconds.collectAsState()
    val maxReached by VoiceInputManager.maxDurationReached.collectAsState()
    val speakingId by EdgeTtsManager.speakingMessageId.collectAsState()

    var androidListening by remember { mutableStateOf(false) }
    val voiceController = remember(context) {
        VoiceInputController(
            context = context,
            onListeningChanged = { androidListening = it },
            onPartialText = { partial ->
                if (partial.isNotBlank()) inputText = partial
            },
            onSegmentCommitted = { finalText ->
                if (finalText.isNotBlank()) inputText = finalText
            },
            onError = { err ->
                Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
            },
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            pollJob?.cancel()
            voiceController.destroy()
            if (VoiceInputManager.isRecording.value) {
                VoiceInputManager.cancelRecording()
            }
        }
    }

    // Ensure local standalone server is awake & check connectivity
    LaunchedEffect(serverUrl, serverPassword) {
        statusText = "Connecting…"
        isConnected = false
        val firstProbe = api.probeServer(serverUrl, serverPassword)
        if (firstProbe is OpenCodeApi.ProbeResult.Ok) {
            isConnected = true
            statusText = "Ready"
            return@LaunchedEffect
        }
        if (isLocalhostUrl(serverUrl)) {
            statusText = "Starting engine…"
            val port = extractPortFromUrl(serverUrl, settings.serverPort)
            runCatching { StandaloneEngineService.start(context.applicationContext, port, serverPassword) }
            repeat(16) {
                delay(500L)
                if (api.probeServer(serverUrl, serverPassword) is OpenCodeApi.ProbeResult.Ok) {
                    isConnected = true
                    statusText = "Ready"
                    return@LaunchedEffect
                }
            }
        }
        statusText = "Server offline — open app to start"
    }

    fun startPolling(sid: String) {
        pollJob?.cancel()
        pollJob = scope.launch {
            var idleTicks = 0
            while (isActive) {
                val fetched = runCatching { api.getSessionMessages(sid, limit = 30) }.getOrNull()
                if (fetched != null) {
                    messages = fetched
                    val lastAssistant = fetched.lastOrNull { it.type == "assistant" }
                    val stillStreaming = fetched.any { it.isStreaming }
                    if (lastAssistant != null && !stillStreaming) {
                        idleTicks++
                        if (idleTicks >= 2) {
                            isSending = false
                            break
                        }
                    } else {
                        idleTicks = 0
                    }
                }
                delay(450L)
            }
        }
    }

    fun sendTextPrompt(raw: String) {
        val text = raw.trim()
        if (text.isBlank()) return
        if (!isConnected) {
            Toast.makeText(context, "Waiting for OpenCode server…", Toast.LENGTH_SHORT).show()
            return
        }
        inputText = ""
        isSending = true
        scope.launch {
            runCatching {
                val sid = sessionId ?: api.createSession(
                    title = text.take(42),
                    directory = workingDir.ifBlank { null },
                ).id.also { sessionId = it }
                // Optimistically show user message immediately
                messages = messages + ChatMessage(
                    id = "local_${System.currentTimeMillis()}",
                    type = "user",
                    text = text,
                )
                api.sendPrompt(sid, text)
                startPolling(sid)
            }.onFailure { err ->
                isSending = false
                Toast.makeText(context, err.message ?: "Failed to send", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun finishVoiceAndSend(autoSend: Boolean) {
        scope.launch {
            when (val res = VoiceInputManager.stopAndTranscribe(context)) {
                is VoiceInputManager.TranscribeResult.Success -> {
                    val spoken = res.text.trim()
                    if (spoken.isNotBlank()) {
                        if (autoSend && isConnected) {
                            sendTextPrompt(spoken)
                        } else {
                            inputText = if (inputText.isBlank()) spoken else "$inputText $spoken"
                        }
                    } else {
                        Toast.makeText(context, "Didn't catch any speech", Toast.LENGTH_SHORT).show()
                    }
                }
                is VoiceInputManager.TranscribeResult.FallbackToAndroid -> {
                    Toast.makeText(context, res.reason, Toast.LENGTH_SHORT).show()
                    if (voiceController.isAvailable()) voiceController.start()
                }
                is VoiceInputManager.TranscribeResult.Error -> {
                    Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                }
                is VoiceInputManager.TranscribeResult.Cancelled -> Unit
            }
        }
    }

    fun toggleVoiceCapture() {
        if (isTranscribing) {
            VoiceInputManager.cancelTranscription()
            return
        }
        if (isRecording) {
            finishVoiceAndSend(autoSend = true)
            return
        }
        if (androidListening) {
            voiceController.stop()
            return
        }
        if (VoiceInputManager.canUseHoldToRecordNow(context)) {
            if (!VoiceInputManager.startRecording(context) && voiceController.isAvailable()) {
                voiceController.start()
            }
        } else if (voiceController.isAvailable()) {
            voiceController.start()
        } else {
            Toast.makeText(context, "Voice input unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            toggleVoiceCapture()
        } else {
            Toast.makeText(context, "Microphone permission needed for voice", Toast.LENGTH_SHORT).show()
        }
    }

    fun requestOrStartVoice() {
        val hasAudio = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasAudio) {
            toggleVoiceCapture()
        } else {
            audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(maxReached) {
        if (maxReached) {
            VoiceInputManager.consumeMaxDurationReached()
            Toast.makeText(context, "2:00 limit reached — transcribing…", Toast.LENGTH_SHORT).show()
            finishVoiceAndSend(autoSend = true)
        }
    }

    LaunchedEffect(autoStartVoice) {
        if (autoStartVoice) {
            onConsumeAutoVoice()
            delay(150L)
            requestOrStartVoice()
        } else {
            delay(180L)
            runCatching { focusRequester.requestFocus() }
        }
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.parts?.size) {
        if (messages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(messages.lastIndex) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            shadowElevation = 18.dp,
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}, // absorb taps inside sheet
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Drag handle
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 38.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.outline.copy(alpha = 0.35f)),
                )

                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "OpenCode Assistant",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isConnected) EmeraldOk else CoralError),
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (sessionId != null) {
                        IconButton(
                            onClick = {
                                pollJob?.cancel()
                                sessionId = null
                                messages = emptyList()
                                isSending = false
                            },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Rounded.Add, "New quick chat", tint = colors.onSurfaceVariant, modifier = Modifier.size(19.dp))
                        }
                    }
                    IconButton(
                        onClick = { onOpenInFullApp(sessionId) },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open in full app", tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(Icons.Rounded.Close, "Close", tint = colors.onSurfaceVariant, modifier = Modifier.size(19.dp))
                    }
                }

                // Mini conversation area
                if (messages.isNotEmpty()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 80.dp, max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            val contentText = if (msg.type == "user") {
                                msg.text.ifBlank {
                                    msg.parts.filterIsInstance<ChatPart.Text>().joinToString("\n") { it.text }
                                }
                            } else {
                                msg.parts.filterIsInstance<ChatPart.Text>().joinToString("\n\n") { it.text }
                                    .ifBlank { msg.text }
                                    .ifBlank { if (msg.isStreaming) "Thinking…" else "" }
                            }.trim()

                            if (contentText.isNotBlank()) {
                                val isUser = msg.type == "user"
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
                                ) {
                                    Surface(
                                        color = if (isUser) colors.primaryContainer else colors.surfaceContainerHigh,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.fillMaxWidth(if (isUser) 0.85f else 1f),
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                            Text(
                                                text = contentText,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (isUser) colors.onPrimaryContainer else colors.onSurface,
                                            )
                                            if (!isUser && !msg.isStreaming) {
                                                Spacer(Modifier.height(6.dp))
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .clickable {
                                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                                cm.setPrimaryClip(ClipData.newPlainText("OpenCode", contentText))
                                                                Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                                            }
                                                            .padding(horizontal = 6.dp, vertical = 3.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        Icon(Icons.Rounded.ContentCopy, "Copy", tint = colors.onSurfaceVariant, modifier = Modifier.size(13.dp))
                                                        Text("Copy", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                                    }
                                                    val isThisSpeaking = speakingId == msg.id
                                                    Row(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .clickable {
                                                                EdgeTtsManager.toggleSpeakMessage(context, msg.id, contentText)
                                                            }
                                                            .padding(horizontal = 6.dp, vertical = 3.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        Icon(
                                                            if (isThisSpeaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                                            "Speak",
                                                            tint = if (isThisSpeaking) colors.primary else colors.onSurfaceVariant,
                                                            modifier = Modifier.size(14.dp),
                                                        )
                                                        Text(
                                                            if (isThisSpeaking) "Stop" else "Speak",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (isThisSpeaking) colors.primary else colors.onSurfaceVariant,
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
                }

                // Voice Recording / Transcribing Banner
                AnimatedVisibility(visible = isRecording || isTranscribing) {
                    Surface(
                        color = if (isRecording) CoralError.copy(alpha = 0.12f) else colors.primaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (isRecording) CoralError.copy(alpha = 0.4f) else colors.primary.copy(alpha = 0.35f),
                                RoundedCornerShape(14.dp),
                            ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (isTranscribing) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 1.8.dp, color = colors.primary)
                                Text(
                                    text = "Transcribing with Gemini…",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "Cancel",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CoralError,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { VoiceInputManager.cancelTranscription() }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            } else {
                                Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(CoralError))
                                Text(
                                    text = String.format(
                                        "%d:%02d / %d:%02d",
                                        recSec / 60,
                                        recSec % 60,
                                        VoiceInputManager.MAX_RECORDING_SECONDS / 60,
                                        VoiceInputManager.MAX_RECORDING_SECONDS % 60,
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CoralError,
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(CoralError.copy(alpha = 0.16f))
                                        .clickable { VoiceInputManager.cancelRecording() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Close, "Cancel", tint = CoralError, modifier = Modifier.size(16.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(EmeraldOk)
                                        .clickable { finishVoiceAndSend(autoSend = true) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Check, "Send", tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                // Bottom Input Bar: Text + Voice Mic + Send/Stop
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                text = if (androidListening) "Listening…" else "Ask anything…",
                                maxLines = 1,
                            )
                        },
                        maxLines = 4,
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.outline.copy(alpha = 0.35f),
                            focusedContainerColor = colors.surfaceContainerLow,
                            unfocusedContainerColor = colors.surfaceContainerLow,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = { sendTextPrompt(inputText) },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester),
                    )

                    // Voice Mic button
                    val micActive = isRecording || androidListening
                    Surface(
                        color = if (micActive) CoralError else colors.secondaryContainer,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable { requestOrStartVoice() },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (micActive) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = if (micActive) "Stop voice" else "Voice input",
                                tint = if (micActive) Color.White else colors.onSecondaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    // Send or Stop button
                    if (isSending) {
                        Surface(
                            color = CoralError,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable {
                                    pollJob?.cancel()
                                    isSending = false
                                    sessionId?.let { sid ->
                                        scope.launch { runCatching { api.interruptSession(sid) } }
                                    }
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Stop, "Stop", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    } else {
                        val canSend = inputText.isNotBlank() && isConnected
                        Surface(
                            color = if (canSend) colors.primary else colors.surfaceVariant,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable(enabled = canSend) { sendTextPrompt(inputText) },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Send,
                                    "Send",
                                    tint = if (canSend) colors.onPrimary else colors.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.darkboyjyoti.opencode.ui.screens

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.speech.RecognizerIntent
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.darkboyjyoti.opencode.data.ChatMessage
import com.darkboyjyoti.opencode.data.ChatPart
import com.darkboyjyoti.opencode.data.HeroGreeting
import com.darkboyjyoti.opencode.data.HeroGreetingManager
import com.darkboyjyoti.opencode.data.PromptAttachment
import com.darkboyjyoti.opencode.data.TermuxBridge
import com.darkboyjyoti.opencode.ui.AppScreen
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.ConnectionState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.SetupStep
import com.darkboyjyoti.opencode.ui.components.DiffViewMode
import com.darkboyjyoti.opencode.ui.components.MarkdownText
import com.darkboyjyoti.opencode.ui.components.OpenCodeDiffView
import com.darkboyjyoti.opencode.ui.components.VoiceInputController
import com.darkboyjyoti.opencode.ui.theme.AmberWarn
import com.darkboyjyoti.opencode.ui.theme.agentAccentColor
import com.darkboyjyoti.opencode.ui.theme.ClaudeAccent
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily
import com.darkboyjyoti.opencode.ui.theme.VioletSkill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val CHAT_LIST_TOP_PADDING = 16.dp
private val CHAT_LIST_ITEM_SPACING = 20.dp
private val CHAT_LIST_BASE_BOTTOM_PADDING = 14.dp
private val CHAT_BOTTOM_SNAP_THRESHOLD = 56.dp
private val SKILL_MENTION_REGEX = Regex("(?:^|\\s)@([^\\s@]*)$")
private val LINKED_MENTION_REGEX = Regex("(?:^|\\s)@([^\\s@]+)")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    state: AppUiState,
    vm: MainViewModel,
    onOpenDrawer: () -> Unit,
    onRequestTermuxPermission: () -> Unit,
) {
    // Strictly isolate composer state per session (or "__new_chat__") via keyed TextFieldState:
    // - Switching sessions immediately instantiates a clean TextFieldState hydrated on frame 0 with that
    //   session's exact saved draft (zero cross-session bleed, zero rememberSaveable carryover across tabs).
    // - drop(1) skips the initial snapshot emission so hydration/session switches never overwrite disk drafts.
    // - Explicit __new_chat__ -> new session migration is handled atomically inside MainViewModel.ensureActiveSession().
    val draftKey = state.currentSession?.id ?: "__new_chat__"
    val textFieldState = remember(draftKey) {
        TextFieldState(initialText = vm.getDraftText(draftKey))
    }
    val inputText = textFieldState.text.toString()

    // Hydrate once if async disk draft load finishes shortly after cold start while composer is still empty.
    LaunchedEffect(draftKey, state.draftsLoadedVersion) {
        if (state.draftsLoadedVersion > 0 && textFieldState.text.isEmpty()) {
            val saved = vm.getDraftText(draftKey)
            if (saved.isNotEmpty()) {
                textFieldState.setTextAndPlaceCursorAtEnd(saved)
            }
        }
    }
    LaunchedEffect(draftKey, textFieldState) {
        androidx.compose.runtime.snapshotFlow { textFieldState.text.toString() }
            .drop(1)
            .collect { currentText ->
                vm.updateDraftText(draftKey, currentText)
            }
    }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showCameraOnboarding by remember { mutableStateOf(false) }
    var cameraDeniedPermanently by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var showFileDialog by remember { mutableStateOf(false) }
    var showContextInfoDialog by remember { mutableStateOf(false) }
    var isVoiceListening by remember { mutableStateOf(false) }
    var voiceBaseText by remember { mutableStateOf("") }
    var lastVoiceInjectedText by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val composerFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val density = LocalDensity.current
    val imeThresholdPx = with(density) { 28.dp.roundToPx() }
    val imeInsets = WindowInsets.ime
    val isKeyboardOpen by remember(density, imeThresholdPx, imeInsets) {
        derivedStateOf { imeInsets.getBottom(density) > imeThresholdPx }
    }
    val isKeyboardOpenState = androidx.compose.runtime.rememberUpdatedState(isKeyboardOpen)

    // Track composer focus & app lifecycle to prevent zombie-keyboard / lost-focus on minimize->resume.
    // 1) Never clear focus during minimize or within 600ms of resume.
    // 2) On resume, if user was typing before pause, cleanly re-bind BasicTextField InputConnection
    //    so the cursor is active and typing works immediately (fixes Compose TextFieldState resume bug).
    // 3) If user explicitly dismissed the keyboard in foreground, clear focus so later resume stays closed.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val windowInfo = androidx.compose.ui.platform.LocalWindowInfo.current
    val hostView = androidx.compose.ui.platform.LocalView.current
    var isComposerFocused by remember { mutableStateOf(false) }
    val isComposerFocusedState = androidx.compose.runtime.rememberUpdatedState(isComposerFocused)
    var isAppResumed by remember { mutableStateOf(true) }
    var wasTypingBeforePause by remember { mutableStateOf(false) }
    var lastResumeElapsedMs by remember { mutableStateOf(0L) }
    var resumeCounter by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> {
                    isAppResumed = false
                    wasTypingBeforePause = isComposerFocusedState.value || isKeyboardOpenState.value
                }
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    isAppResumed = true
                    lastResumeElapsedMs = android.os.SystemClock.elapsedRealtime()
                    resumeCounter++
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(resumeCounter, windowInfo.isWindowFocused) {
        if (resumeCounter > 0 && windowInfo.isWindowFocused && isAppResumed) {
            if (wasTypingBeforePause) {
                wasTypingBeforePause = false
                // Re-bind InputConnection silently in-place (NO clearFocus -> zero DOWN/UP keyboard bounce!)
                runCatching {
                    if (!isComposerFocusedState.value) {
                        composerFocusRequester.requestFocus()
                        keyboardController?.show()
                    } else {
                        val imm = context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)
                            as? android.view.inputmethod.InputMethodManager
                        imm?.restartInput(hostView)
                    }
                }
            } else if (isKeyboardOpenState.value && !isComposerFocusedState.value) {
                // Guard against OS restoring a stale keyboard without an active text field
                delay(120)
                if (isAppResumed && windowInfo.isWindowFocused && isKeyboardOpenState.value && !isComposerFocusedState.value) {
                    keyboardController?.hide()
                }
            }
        }
    }

    var wasKeyboardOpen by remember { mutableStateOf(false) }
    LaunchedEffect(isKeyboardOpen) {
        if (isKeyboardOpen) {
            wasKeyboardOpen = true
        } else if (wasKeyboardOpen) {
            wasKeyboardOpen = false
            delay(220)
            val sinceResume = android.os.SystemClock.elapsedRealtime() - lastResumeElapsedMs
            val isResumed = isAppResumed && lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
            if (isResumed && windowInfo.isWindowFocused && !isKeyboardOpenState.value && isComposerFocusedState.value && sinceResume > 600L) {
                focusManager.clearFocus()
            }
        }
    }

    // Claude-style keyboard UX: NEVER force keyboard open on cold app start;
    // open keyboard smoothly ONLY when user explicitly triggers New Chat.
    val newChatFocusNonce by vm.newChatFocusNonce.collectAsStateWithLifecycle()
    var lastHandledNewChatFocusNonce by remember { mutableIntStateOf(newChatFocusNonce) }
    LaunchedEffect(newChatFocusNonce) {
        if (newChatFocusNonce > lastHandledNewChatFocusNonce) {
            lastHandledNewChatFocusNonce = newChatFocusNonce
            delay(140)
            runCatching {
                composerFocusRequester.requestFocus()
                keyboardController?.show()
            }
        }
    }

    // Consume @skill inserts triggered from the Skills screen
    LaunchedEffect(state.pendingComposerInsert, textFieldState) {
        val insert = state.pendingComposerInsert ?: return@LaunchedEffect
        val cur = textFieldState.text.toString()
        val sep = if (cur.isNotEmpty() && !cur.endsWith(" ") && !cur.endsWith("\n")) " " else ""
        textFieldState.setTextAndPlaceCursorAtEnd("$cur$sep$insert")
        vm.consumeComposerInsert()
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            vm.attachContentUri(uri, "camera_${System.currentTimeMillis() % 10000}.jpg")
        }
    }

    fun launchCameraCapture() {
        runCatching {
            val dir = java.io.File(context.cacheDir, "camera").apply { mkdirs() }
            val file = java.io.File(dir, "capture_${System.currentTimeMillis()}.jpg")
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }.onFailure {
            vm.showToast("Camera unavailable: ${it.message ?: "error"}")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showCameraOnboarding = false
            cameraDeniedPermanently = false
            launchCameraCapture()
        } else {
            val activity = context as? android.app.Activity
            val canAskAgain = activity?.let {
                androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA)
            } ?: false
            cameraDeniedPermanently = !canAskAgain
            showCameraOnboarding = true
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            vm.attachContentUri(uri, "gallery_${System.currentTimeMillis() % 10000}.jpg")
        }
    }

    val textFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { uri -> vm.attachTextDocumentUri(uri) }
    }

    // Fallback system voice dialog if on-device SpeechRecognizer service isn't available
    val voiceIntentFallback = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
            if (!spoken.isNullOrEmpty()) {
                val cur = textFieldState.text.toString().trimEnd()
                val combined = if (cur.isEmpty()) spoken else "$cur $spoken"
                textFieldState.setTextAndPlaceCursorAtEnd(combined)
            }
        }
    }

    val voiceController = remember(context) {
        VoiceInputController(
            context = context,
            onListeningChanged = { listening ->
                isVoiceListening = listening
                if (!listening) lastVoiceInjectedText = null
            },
            onPartialText = { partial ->
                val base = voiceBaseText.trimEnd()
                val combined = if (base.isEmpty()) partial else "$base $partial"
                lastVoiceInjectedText = combined
                textFieldState.setTextAndPlaceCursorAtEnd(combined)
            },
            onSegmentCommitted = { finalText ->
                val base = voiceBaseText.trimEnd()
                val combined = if (base.isEmpty()) finalText else "$base $finalText"
                voiceBaseText = combined
                lastVoiceInjectedText = combined
                textFieldState.setTextAndPlaceCursorAtEnd(combined)
            },
            onError = { msg -> vm.showToast(msg) },
        )
    }

    // Automatically stop continuous voice typing the moment the user manually types/edits text
    LaunchedEffect(inputText) {
        if (isVoiceListening) {
            val expected = lastVoiceInjectedText
            if (inputText != expected && inputText != voiceBaseText) {
                voiceController.stop()
            }
        }
    }

    DisposableEffect(voiceController) {
        onDispose { voiceController.destroy() }
    }

    LaunchedEffect(Unit) {
        com.darkboyjyoti.opencode.data.EdgeTtsManager.init(context)
        com.darkboyjyoti.opencode.data.VoiceInputManager.init(context)
    }
    val autoSpeakEnabled by com.darkboyjyoti.opencode.data.EdgeTtsManager.autoSpeakEnabled.collectAsStateWithLifecycle()
    val activeSpeakingMsgId by com.darkboyjyoti.opencode.data.EdgeTtsManager.speakingId.collectAsStateWithLifecycle()
    val activeTtsLoading by com.darkboyjyoti.opencode.data.EdgeTtsManager.isLoading.collectAsStateWithLifecycle()
    val groqRecording by com.darkboyjyoti.opencode.data.VoiceInputManager.isRecording.collectAsStateWithLifecycle()
    val groqTranscribing by com.darkboyjyoti.opencode.data.VoiceInputManager.isTranscribing.collectAsStateWithLifecycle()
    val groqRecSec by com.darkboyjyoti.opencode.data.VoiceInputManager.recordingSeconds.collectAsStateWithLifecycle()
    val groqMaxReached by com.darkboyjyoti.opencode.data.VoiceInputManager.maxDurationReached.collectAsStateWithLifecycle()
    var micSlideDragPx by remember { mutableStateOf(0f) }
    var micSlideDragYPx by remember { mutableStateOf(0f) }
    var voiceRecordingLocked by remember { mutableStateOf(false) }
    val micHaptic = LocalHapticFeedback.current
    var transcribeJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var lastAutoSpokenAssistantId by remember(state.currentSession?.id) { mutableStateOf<String?>(null) }
    var voiceHistorySeeded by remember(state.currentSession?.id) { mutableStateOf(false) }

    LaunchedEffect(groqRecording) {
        if (!groqRecording) {
            voiceRecordingLocked = false
            micSlideDragPx = 0f
            micSlideDragYPx = 0f
        }
    }

    // Always disable auto-voice when starting a new/blank chat (user explicitly enables it per chat)
    LaunchedEffect(state.isBlankChat) {
        if (state.isBlankChat) {
            com.darkboyjyoti.opencode.data.EdgeTtsManager.resetAutoSpeakForNewChat()
        }
    }

    // Auto-Voice Reply: speaks new completed AI replies ONLY when user enabled Header Auto-Voice
    // AND the entire agentic/multi-agent turn is finished (idle), never mid-tool-loop!
    LaunchedEffect(state.currentSession?.id, state.isLoadingMessages, state.isCurrentSessionBusy, state.messages) {
        if (state.isLoadingMessages) return@LaunchedEffect
        val latestAssistant = state.messages.lastOrNull { it.type == "assistant" }
        if (!voiceHistorySeeded) {
            voiceHistorySeeded = true
            lastAutoSpokenAssistantId = latestAssistant?.id
            return@LaunchedEffect
        }
        if (state.isCurrentSessionBusy) return@LaunchedEffect
        if (latestAssistant != null && !latestAssistant.isStreaming && latestAssistant.id != lastAutoSpokenAssistantId) {
            val replyText = latestAssistant.parts.filterIsInstance<ChatPart.Text>()
                .joinToString("\n\n") { it.text }.trim()
            if (replyText.isNotBlank()) {
                // Brief debounce so back-to-back agentic tool steps don't fire premature Gemini TTS requests
                kotlinx.coroutines.delay(600L)
                lastAutoSpokenAssistantId = latestAssistant.id
                if (autoSpeakEnabled) {
                    com.darkboyjyoti.opencode.data.EdgeTtsManager.speakMessageIfNotSpeaking(
                        context,
                        latestAssistant.id,
                        replyText,
                    )
                }
            }
        }
    }

    val startVoiceCapture: () -> Unit = {
        val currentText = textFieldState.text.toString()
        voiceBaseText = currentText
        lastVoiceInjectedText = currentText
        if (voiceController.isAvailable()) {
            voiceController.start()
        } else {
            runCatching { voiceIntentFallback.launch(voiceController.buildRecognizerIntent()) }
                .onFailure { vm.showToast("Voice input not available on this device") }
        }
    }

    val finishGroqRecording: (Boolean) -> Unit = { autoSend ->
        transcribeJob?.cancel()
        transcribeJob = scope.launch {
            when (val res = com.darkboyjyoti.opencode.data.VoiceInputManager.stopAndTranscribe(context)) {
                is com.darkboyjyoti.opencode.data.VoiceInputManager.TranscribeResult.Success -> {
                    val spoken = res.text.trim()
                    if (spoken.isNotBlank()) {
                        val existing = textFieldState.text.toString().trim()
                        val merged = if (existing.isBlank()) spoken else "$existing $spoken"
                        if (autoSend && state.connection == ConnectionState.CONNECTED) {
                            textFieldState.setTextAndPlaceCursorAtEnd("")
                            vm.submitInput(merged)
                        } else {
                            textFieldState.setTextAndPlaceCursorAtEnd(merged)
                        }
                    } else {
                        vm.showToast("Didn't catch any speech")
                    }
                }
                is com.darkboyjyoti.opencode.data.VoiceInputManager.TranscribeResult.FallbackToAndroid -> {
                    vm.showToast(res.reason)
                    startVoiceCapture()
                }
                is com.darkboyjyoti.opencode.data.VoiceInputManager.TranscribeResult.Error -> {
                    vm.showToast(res.message)
                }
                is com.darkboyjyoti.opencode.data.VoiceInputManager.TranscribeResult.Cancelled -> Unit
            }
            transcribeJob = null
        }
    }

    LaunchedEffect(groqMaxReached) {
        if (groqMaxReached) {
            com.darkboyjyoti.opencode.data.VoiceInputManager.consumeMaxDurationReached()
            voiceRecordingLocked = false
            micSlideDragPx = 0f
            micSlideDragYPx = 0f
            vm.showToast("2:00 limit reached — transcribing…")
            finishGroqRecording(true)
        }
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (com.darkboyjyoti.opencode.data.VoiceInputManager.canUseGroqNow(context)) {
                com.darkboyjyoti.opencode.data.VoiceInputManager.startRecording(context)
            } else {
                startVoiceCapture()
            }
        } else {
            vm.showToast("Microphone permission is needed for voice typing")
        }
    }

    // Native Android / Gboard clipboard image paste listener
    val receiveContentListener = remember {
        ReceiveContentListener { transferableContent ->
            if (transferableContent.hasMediaType(MediaType.Image)) {
                transferableContent.consume { item ->
                    val uri = item.uri
                    if (uri != null) {
                        vm.attachContentUri(uri, "pasted_${System.currentTimeMillis() % 10000}.png")
                        true
                    } else {
                        false
                    }
                }
            } else {
                transferableContent
            }
        }
    }

    // Pace rapid SSE token updates (~45ms cadence) using collectLatest so clearing liveStream ("" to "")
    // cancels any pending delay immediately in 0ms (zero stale-text flicker on turn completion!).
    var pacedStreamingText by remember(state.currentSession?.id) { mutableStateOf("") }
    var pacedStreamingReasoning by remember(state.currentSession?.id) { mutableStateOf("") }
    LaunchedEffect(state.currentSession?.id) {
        vm.liveStream.collectLatest { (txt, reas) ->
            if (txt.isEmpty() && reas.isEmpty()) {
                pacedStreamingText = ""
                pacedStreamingReasoning = ""
            } else {
                pacedStreamingText = txt
                pacedStreamingReasoning = reas
                delay(45)
            }
        }
    }

    val hasLiveItem = pacedStreamingText.isNotEmpty() || pacedStreamingReasoning.isNotEmpty() || state.isCurrentSessionBusy

    // Claude + OpenCode industry-standard chat scroll:
    // - Sending a prompt smoothly glides that prompt to the TOP of the viewport on a fresh canvas
    // - ZERO auto-scroll during streaming: reader has 100% control at all times
    // - Keyboard-absorbing canvas spacer (maxViewport - activeTurn - ime) -> 0px jump on IME open/close or reply finish
    // - Opening historical sessions starts with 0 canvas spacer and jumps straight to the bottom
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val userSubmitNonce by vm.userSubmitNonce.collectAsStateWithLifecycle()
    var lastHandledSubmitNonce by remember { mutableIntStateOf(userSubmitNonce) }
    var initialHistorySynced by remember(state.currentSession?.id) { mutableStateOf(false) }
    var bottomDockHeightPx by remember { mutableIntStateOf(0) }
    val bottomDockHeightDp = with(density) { bottomDockHeightPx.toDp() }
    var activeTurnSessionId by remember { mutableStateOf(state.currentSession?.id) }
    var activeTurnUserOrdinal by remember { mutableIntStateOf(-1) }
    val activeTurnItemHeights = remember { mutableStateMapOf<String, Int>() }
    var lastKnownActiveTurnHeightPx by remember { mutableIntStateOf(0) }
    var activeTurnTypingHeightPx by remember { mutableIntStateOf(0) }
    var activeExpandedGroupKey by remember(state.currentSession?.id) { mutableStateOf<String?>(null) }
    var activeExpandedStepItemKey by remember(state.currentSession?.id) { mutableStateOf<String?>(null) }
    var imePushedUpPx by remember(state.currentSession?.id) { mutableIntStateOf(0) }
    var isWaitingImeCloseForSend by remember { mutableStateOf(false) }

    // Preserve active turn when a brand-new chat transitions null -> ses_xxx,
    // and only reset when switching to a different existing session or clearing to blank chat.
    val curSidForTurn = state.currentSession?.id
    LaunchedEffect(curSidForTurn, state.isBlankChat) {
        if (state.isBlankChat && curSidForTurn == null) {
            activeTurnSessionId = null
            activeTurnUserOrdinal = -1
            activeTurnItemHeights.clear()
            lastKnownActiveTurnHeightPx = 0
            activeTurnTypingHeightPx = 0
        } else if (curSidForTurn != null && activeTurnSessionId != null && curSidForTurn != activeTurnSessionId) {
            activeTurnSessionId = curSidForTurn
            activeTurnUserOrdinal = -1
            activeTurnItemHeights.clear()
            lastKnownActiveTurnHeightPx = 0
            activeTurnTypingHeightPx = 0
        } else if (curSidForTurn != null && activeTurnSessionId == null) {
            activeTurnSessionId = curSidForTurn
        }
    }

    var heroRefreshNonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(state.settings.onlineHeroQuotes) {
        if (state.settings.onlineHeroQuotes) {
            HeroGreetingManager.refreshOnlineQuotesIfNeeded(context)
        }
    }
    val heroGreeting = remember(
        state.currentSession?.id,
        state.isBlankChat,
        state.settings.displayName,
        state.settings.onlineHeroQuotes,
        heroRefreshNonce,
    ) {
        HeroGreetingManager.pickGreeting(
            context = context,
            settingsDisplayName = state.settings.displayName,
            onlineQuotesEnabled = state.settings.onlineHeroQuotes,
        )
    }

    // Checks whether real message content (up to the 1.dp chat_bottom_anchor at total - 2,
    // excluding the blank chat_canvas_spacer at total - 1) is visible within the viewport.
    val isAtBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            if (total <= 1) return@derivedStateOf true
            val sentinelIdx = (total - 2).coerceAtLeast(0)
            val sentinelVisible = info.visibleItemsInfo.find { it.index == sentinelIdx }
            if (sentinelVisible == null) {
                val lastVisible = info.visibleItemsInfo.lastOrNull() ?: return@derivedStateOf true
                return@derivedStateOf lastVisible.index >= sentinelIdx
            }
            val contentEnd = info.viewportEndOffset - info.afterContentPadding
            val distPx = (sentinelVisible.offset + sentinelVisible.size) - contentEnd
            distPx <= with(density) { CHAT_BOTTOM_SNAP_THRESHOLD.roundToPx() }
        }
    }

    var autoFollowEnabled by remember(state.currentSession?.id) { mutableStateOf(false) }
    var userScrolledTowardBottom by remember(state.currentSession?.id) { mutableStateOf(false) }

    // True when real content reaches the bottom edge (including when Tools/Thinking drawer is expanded).
    val isStrictlyAtContentBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            if (total <= 1) return@derivedStateOf false
            val sentinelIdx = (total - 2).coerceAtLeast(0)
            val sentinelVisible = info.visibleItemsInfo.find { it.index == sentinelIdx } ?: return@derivedStateOf false
            val contentEnd = info.viewportEndOffset - info.afterContentPadding
            val distPx = (sentinelVisible.offset + sentinelVisible.size) - contentEnd
            val tightPx = with(density) { 28.dp.roundToPx() }
            (distPx in -tightPx..tightPx) || (!listState.canScrollForward && distPx >= -tightPx)
        }
    }

    // Pause auto-scroll immediately the instant the user drags upward even slightly;
    // track downward drags so reaching the bottom naturally re-latches smart auto-follow.
    val autoFollowNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    if (available.y > 0f) {
                        autoFollowEnabled = false
                        userScrolledTowardBottom = false
                    } else if (available.y < 0f) {
                        userScrolledTowardBottom = true
                    }
                }
                return Offset.Zero
            }
        }
    }

    // Pause auto-follow when user opens a specific tool/thinking card to read its output;
    // expanding the group list itself still allows smart auto-follow when at the bottom.
    // Closing the card while already at the bottom during a live turn resumes smart auto-follow.
    LaunchedEffect(activeExpandedStepItemKey) {
        if (activeExpandedStepItemKey != null) {
            autoFollowEnabled = false
            userScrolledTowardBottom = false
        } else if (hasLiveItem && isStrictlyAtContentBottom) {
            autoFollowEnabled = true
        }
    }

    // Re-enable smart auto-scroll on new prompt submit, or when user scrolls to the bottom while streaming.
    LaunchedEffect(userSubmitNonce) {
        if (userSubmitNonce > 0) {
            autoFollowEnabled = true
            userScrolledTowardBottom = false
        }
    }
    LaunchedEffect(
        isStrictlyAtContentBottom,
        listState.isScrollInProgress,
        hasLiveItem,
    ) {
        if (
            !listState.isScrollInProgress &&
            userScrolledTowardBottom &&
            isStrictlyAtContentBottom &&
            hasLiveItem
        ) {
            autoFollowEnabled = true
            userScrolledTowardBottom = false
        }
    }

    var scrollArrowVisible by remember { mutableStateOf(false) }
    LaunchedEffect(isAtBottom, listState.isScrollInProgress) {
        if (isAtBottom || listState.isScrollInProgress) {
            scrollArrowVisible = false
        } else {
            delay(180L)
            if (!isAtBottom && !listState.isScrollInProgress) {
                scrollArrowVisible = true
            }
        }
    }
    val showScrollDownArrow = scrollArrowVisible && !isAtBottom

    ChatAutoFollowEffects(
        sessionId = state.currentSession?.id,
        listState = listState,
        autoFollowEnabled = autoFollowEnabled,
        hasLiveItem = hasLiveItem,
        isWaitingImeCloseForSend = isWaitingImeCloseForSend,
        isStrictlyAtContentBottom = isStrictlyAtContentBottom,
    )

    val transitionOffsetX = remember { androidx.compose.animation.core.Animatable(0f) }
    val transitionAlpha = remember { androidx.compose.animation.core.Animatable(1f) }
    var prevSessionNav by remember { mutableStateOf<Pair<String?, Boolean>?>(null) }

    val curSessionIdForNav = state.currentSession?.id
    val curIsSubagentForNav = !state.currentSession?.parentID.isNullOrBlank()
    LaunchedEffect(curSessionIdForNav) {
        val prev = prevSessionNav
        prevSessionNav = curSessionIdForNav to curIsSubagentForNav
        if (prev != null && prev.first != null && curSessionIdForNav != null && prev.first != curSessionIdForNav) {
            if (prev.second != curIsSubagentForNav || curIsSubagentForNav) {
                val shiftPx = with(density) { 36.dp.toPx() }
                val startX = if (curIsSubagentForNav) shiftPx else -shiftPx
                transitionOffsetX.snapTo(startX)
                transitionAlpha.snapTo(0.45f)
                launch {
                    transitionOffsetX.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(210, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                    )
                }
                launch {
                    transitionAlpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(190, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                    )
                }
            }
        }
    }

    // Persist scroll position across tab switches / subagent navigation / config changes
    DisposableEffect(state.currentSession?.id) {
        val sid = state.currentSession?.id
        onDispose {
            if (!sid.isNullOrBlank() && listState.layoutInfo.totalItemsCount > 0) {
                vm.saveSessionScrollPosition(
                    sid,
                    listState.firstVisibleItemIndex,
                    listState.firstVisibleItemScrollOffset,
                )
            }
        }
    }

    // Initial jump to bottom when opening an existing historical session (or restore saved scroll position)
    LaunchedEffect(state.currentSession?.id, state.isLoadingMessages) {
        if (!state.isLoadingMessages) {
            if (!initialHistorySynced) {
                initialHistorySynced = true
                val sid = state.currentSession?.id
                val savedPos = sid?.let { vm.consumeSessionScrollPosition(it) }
                if (savedPos != null && state.messages.isNotEmpty()) {
                    val maxIdx = (listState.layoutInfo.totalItemsCount - 1).takeIf { it > 0 } ?: Int.MAX_VALUE
                    val safeIdx = savedPos.first.coerceIn(0, maxIdx)
                    listState.scrollToItem(safeIdx, savedPos.second.coerceAtLeast(0))
                } else if (activeTurnUserOrdinal < 0 && (state.messages.isNotEmpty() || hasLiveItem)) {
                    if (bottomDockHeightPx == 0) {
                        withTimeoutOrNull(350) {
                            androidx.compose.runtime.snapshotFlow { bottomDockHeightPx }.first { it > 0 }
                        }
                    }
                    withFrameNanos { }
                    scrollToAbsoluteBottom(listState, animate = false)
                    if (hasLiveItem) {
                        autoFollowEnabled = true
                    }
                    if (hasLiveItem) {
                        autoFollowEnabled = true
                    }
                }
            }
        }
    }

    val parentSessionId = state.currentSession?.parentID?.takeIf { it.isNotBlank() }
    val childSubagents = remember(state.currentSession?.id, state.sessions) {
        state.currentSession?.id?.let { curId ->
            state.sessions.filter { it.parentID == curId }
        }.orEmpty()
    }
    val runningSubagents = remember(childSubagents, state.activeSessionIds) {
        childSubagents.filter { it.id in state.activeSessionIds }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .imePadding(),
    ) {
        // Claude-style Top Bar with Menu (or Back when inside a subagent) on left, Title in center, Diff + New Chat on right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (parentSessionId != null) {
                CircularChromeButton(onClick = { vm.returnToParentSession() }) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Main Chat",
                        tint = colors.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                CircularChromeButton(onClick = onOpenDrawer) {
                    Icon(Icons.Rounded.Menu, contentDescription = "Sessions", tint = colors.onSurface, modifier = Modifier.size(21.dp))
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp)
                    .graphicsLayer {
                        translationX = transitionOffsetX.value * 0.45f
                        alpha = transitionAlpha.value
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = state.currentSession?.title?.ifBlank { "New Chat" } ?: "New Chat",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (parentSessionId != null) {
                    Text(
                        text = "Subagent",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularChromeButton(
                    onClick = {
                        val next = !autoSpeakEnabled
                        com.darkboyjyoti.opencode.data.EdgeTtsManager.setAutoSpeakEnabled(context, next)
                        vm.showToast(if (next) "Auto voice replies ON" else "Auto voice replies muted")
                    },
                ) {
                    Icon(
                        imageVector = if (autoSpeakEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = if (autoSpeakEnabled) "Mute auto voice replies" else "Enable auto voice replies",
                        tint = if (autoSpeakEnabled) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
                val canNew = !state.isBlankChat
                CircularChromeButton(
                    onClick = {
                        if (canNew) {
                            com.darkboyjyoti.opencode.data.EdgeTtsManager.resetAutoSpeakForNewChat()
                            vm.startFreshBlankChat()
                        }
                    },
                    enabled = canNew,
                ) {
                    Icon(
                        Icons.Rounded.EditNote,
                        contentDescription = "New Chat",
                        tint = if (canNew) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }

        // Main Claude Rounded-Top Surface Sheet (flows seamlessly all the way to bottom edge)
        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = transitionOffsetX.value
                            alpha = transitionAlpha.value
                        },
                ) {
                    when {
                        state.setupStep != SetupStep.NONE -> {
                            EmptyChatHero(
                                greeting = heroGreeting,
                                serverVersion = state.serverInfo?.version.orEmpty(),
                                bottomClearanceDp = bottomDockHeightDp,
                                isKeyboardOpen = isKeyboardOpen,
                                onRefreshGreeting = { heroRefreshNonce++ },
                            )
                        }
                        state.connection != ConnectionState.CONNECTED -> {
                            DisconnectedOnboardingCard(
                                state = state,
                                vm = vm,
                                onRequestTermuxPermission = onRequestTermuxPermission,
                            )
                        }
                        state.isLoadingMessages -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    CircularProgressIndicator(color = colors.primary, strokeWidth = 2.5.dp)
                                    Text("Loading conversation...", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                }
                            }
                        }
                        state.messages.isEmpty() && !hasLiveItem -> {
                            EmptyChatHero(
                                greeting = heroGreeting,
                                serverVersion = state.serverInfo?.version.orEmpty(),
                                bottomClearanceDp = bottomDockHeightDp,
                                isKeyboardOpen = isKeyboardOpen,
                                onRefreshGreeting = { heroRefreshNonce++ },
                            )
                        }
                        else -> {
                            val revertCutoffIdx = remember(state.messages, state.stagedRevertMessageId) {
                                val rid = state.stagedRevertMessageId ?: return@remember -1
                                state.messages.indexOfFirst { it.id == rid }
                            }
                            val visibleMessages = remember(state.messages, revertCutoffIdx) {
                                if (revertCutoffIdx >= 0) state.messages.subList(0, revertCutoffIdx) else state.messages
                            }
                            val revertedCount = if (revertCutoffIdx >= 0) state.messages.size - revertCutoffIdx else 0
                            val baseMessages = remember(visibleMessages) {
                                mergeConsecutiveAssistantTurns(visibleMessages)
                            }
                            val liveAgent = state.currentSession?.agent?.ifBlank { null } ?: "build"
                            val liveMergedIntoLast = hasLiveItem && baseMessages.lastOrNull()?.type == "assistant"
                            val displayMessages = remember(
                                baseMessages,
                                hasLiveItem,
                                liveMergedIntoLast,
                                pacedStreamingReasoning,
                                pacedStreamingText,
                            ) {
                                if (!liveMergedIntoLast) {
                                    if (!hasLiveItem) {
                                        baseMessages
                                    } else {
                                        val liveParts = buildList {
                                            if (pacedStreamingReasoning.isNotEmpty()) add(ChatPart.Reasoning(pacedStreamingReasoning))
                                            if (pacedStreamingText.isNotEmpty()) add(ChatPart.Text(pacedStreamingText))
                                        }
                                        baseMessages + ChatMessage(
                                            id = "active_assistant_turn",
                                            type = "assistant",
                                            agent = liveAgent,
                                            modelId = state.resolvedModelLabel,
                                            parts = liveParts,
                                            isStreaming = true,
                                        )
                                    }
                                } else {
                                    val last = baseMessages.last()
                                    val persistedReas = last.parts.filterIsInstance<ChatPart.Reasoning>().joinToString("") { it.text }.trim()
                                    val persistedTxt = last.parts.filterIsInstance<ChatPart.Text>().joinToString("") { it.text }.trim()
                                    val mergedParts = last.parts.toMutableList()
                                    val liveReasTrim = pacedStreamingReasoning.trim()
                                    if (
                                        liveReasTrim.isNotEmpty() &&
                                        persistedReas != liveReasTrim &&
                                        !persistedReas.contains(liveReasTrim)
                                    ) {
                                        val lastReasIdx = mergedParts.indexOfLast { it is ChatPart.Reasoning }
                                        val lastToolIdx = mergedParts.indexOfLast { it is ChatPart.ToolCall }
                                        val lastTxtIdxCheck = mergedParts.indexOfLast { it is ChatPart.Text }
                                        val lastReasText = (mergedParts.getOrNull(lastReasIdx) as? ChatPart.Reasoning)?.text?.trim().orEmpty()
                                        if (
                                            lastReasIdx >= 0 &&
                                            lastReasIdx > lastToolIdx &&
                                            lastReasIdx > lastTxtIdxCheck &&
                                            lastReasText.isNotEmpty() &&
                                            liveReasTrim.startsWith(lastReasText)
                                        ) {
                                            mergedParts[lastReasIdx] = ChatPart.Reasoning(pacedStreamingReasoning)
                                        } else {
                                            val unsavedReas = if (persistedReas.isNotEmpty() && liveReasTrim.startsWith(persistedReas)) {
                                                liveReasTrim.removePrefix(persistedReas).trimStart()
                                            } else {
                                                pacedStreamingReasoning
                                            }
                                            if (unsavedReas.isNotBlank()) {
                                                mergedParts.add(ChatPart.Reasoning(unsavedReas))
                                            }
                                        }
                                    }
                                    val liveTxtTrim = pacedStreamingText.trim()
                                    if (
                                        liveTxtTrim.isNotEmpty() &&
                                        persistedTxt != liveTxtTrim &&
                                        !persistedTxt.contains(liveTxtTrim)
                                    ) {
                                        val lastTxtIdx = mergedParts.indexOfLast { it is ChatPart.Text }
                                        val lastToolIdx = mergedParts.indexOfLast { it is ChatPart.ToolCall }
                                        val lastTxtText = (mergedParts.getOrNull(lastTxtIdx) as? ChatPart.Text)?.text?.trim().orEmpty()
                                        if (
                                            lastTxtIdx >= 0 &&
                                            lastTxtIdx > lastToolIdx &&
                                            lastTxtText.isNotEmpty() &&
                                            liveTxtTrim.startsWith(lastTxtText)
                                        ) {
                                            mergedParts[lastTxtIdx] = ChatPart.Text(pacedStreamingText)
                                        } else {
                                            val unsavedTxt = if (persistedTxt.isNotEmpty() && liveTxtTrim.startsWith(persistedTxt)) {
                                                liveTxtTrim.removePrefix(persistedTxt).trimStart()
                                            } else {
                                                pacedStreamingText
                                            }
                                            if (unsavedTxt.isNotBlank()) {
                                                mergedParts.add(ChatPart.Text(unsavedTxt))
                                            }
                                        }
                                    }
                                    baseMessages.dropLast(1) + last.copy(
                                        parts = mergedParts,
                                        isStreaming = state.isCurrentSessionBusy,
                                    )
                                }
                            }
                            val showTypingIndicator = false

                            // Preserve stable LazyColumn item keys across optimistic/synthetic ID transitions:
                            // - local_<ts> user message -> persisted server msg_xxx
                            // - active_assistant_turn -> persisted server assistant msg_xxx
                            val stableKeyAliasMap = remember(state.currentSession?.id) { HashMap<String, String>() }
                            var lastPendingLocalUserKey by remember(state.currentSession?.id) { mutableStateOf<String?>(null) }
                            var lastPendingAsstKey by remember(state.currentSession?.id) { mutableStateOf<String?>(null) }
                            var syntheticAsstNonce by remember(state.currentSession?.id) { mutableIntStateOf(0) }
                            var activeSelectionKey by remember(state.currentSession?.id) { mutableStateOf<String?>(null) }
                            val activeSelectionKeyState = rememberUpdatedState(activeSelectionKey)
                            BackHandler(enabled = activeSelectionKey != null) {
                                focusManager.clearFocus()
                                activeSelectionKey = null
                            }

                            // Group assistant Markdown blocks into selectable chunks so cross-paragraph
                            // text selection works cleanly without wrapping LazyColumn in SelectionContainer
                            // (which crashes Compose 1.7.x SelectionManager on recycled items).
                            val assistantRowCache = remember(state.currentSession?.id, state.settings.showReasoning) {
                                HashMap<String, Pair<List<ChatPart>, List<ChatListRow>>>()
                            }
                            val chatRows = remember(displayMessages, state.settings.showReasoning) {
                                // Bind any optimistic local user ID or synthetic active_assistant_turn to the
                                // real server ID that replaces it so LazyListState NEVER loses its anchor key.
                                val lastUser = displayMessages.lastOrNull { it.type == "user" }
                                if (lastUser != null) {
                                    if (lastUser.id.startsWith("local_")) {
                                        lastPendingLocalUserKey = "user_${lastUser.id}"
                                    } else if (lastPendingLocalUserKey != null && !stableKeyAliasMap.containsKey(lastUser.id)) {
                                        val pendingUser = lastPendingLocalUserKey!!
                                        if (pendingUser !in stableKeyAliasMap.values) {
                                            stableKeyAliasMap[lastUser.id] = pendingUser
                                        }
                                        lastPendingLocalUserKey = null
                                    }
                                }
                                val lastUserStable = lastUser?.let { stableKeyAliasMap[it.id] ?: "user_${it.id}" } ?: "initial"
                                val lastAsst = displayMessages.lastOrNull { it.type == "assistant" }
                                if (lastAsst != null) {
                                    if (lastAsst.id == "active_assistant_turn") {
                                        if (lastPendingAsstKey == null || lastPendingAsstKey in stableKeyAliasMap.values) {
                                            val base = "live_asst_$lastUserStable"
                                            var candidate = base
                                            while (candidate in stableKeyAliasMap.values) {
                                                syntheticAsstNonce++
                                                candidate = "${base}_$syntheticAsstNonce"
                                            }
                                            lastPendingAsstKey = candidate
                                        }
                                    } else if (lastPendingAsstKey != null && !stableKeyAliasMap.containsKey(lastAsst.id)) {
                                        val pendingAsst = lastPendingAsstKey!!
                                        if (pendingAsst !in stableKeyAliasMap.values) {
                                            stableKeyAliasMap[lastAsst.id] = pendingAsst
                                        }
                                        lastPendingAsstKey = null
                                    }
                                }
                                buildChatListRows(
                                    displayMessages = displayMessages,
                                    showReasoning = state.settings.showReasoning,
                                    assistantRowCache = assistantRowCache,
                                    stableKeyAliases = stableKeyAliasMap,
                                    activeSyntheticAsstKey = lastPendingAsstKey,
                                )
                            }
                            val activeTurnUserIndex = remember(chatRows, activeTurnUserOrdinal) {
                                if (activeTurnUserOrdinal >= 0) chatRows.indexOfFirst { it.userOrdinal == activeTurnUserOrdinal } else -1
                            }

                            // Synchronous BoxWithConstraints viewport measurement (zero 1-frame onSizeChanged lag)
                            // + full resting-viewport canvas tail spacer (Claude / ChatGPT architecture):
                            // Computing canvasTailSpacer from the resting (keyboard-closed) viewport height guarantees
                            // that while the keyboard closes on Send, LazyColumn NEVER runs out of tail space and NEVER
                            // clamps backward or pulls previous messages down onto the screen.
                            androidx.compose.foundation.layout.BoxWithConstraints(
                                modifier = Modifier.fillMaxSize(),
                            ) {
                            val currentListViewportPx = constraints.maxHeight
                            val imeBottomNowPx = WindowInsets.ime.getBottom(density)
                            var restingListViewportPx by remember { mutableIntStateOf(0) }
                            if (imeBottomNowPx == 0 && currentListViewportPx > 0 && restingListViewportPx != currentListViewportPx) {
                                restingListViewportPx = currentListViewportPx
                            }
                            val fullListViewportPx = maxOf(currentListViewportPx, restingListViewportPx)
                            val topPaddingPx = with(density) { CHAT_LIST_TOP_PADDING.roundToPx() }
                            val baseBottomPaddingPx = with(density) { CHAT_LIST_BASE_BOTTOM_PADDING.roundToPx() }
                            val anchorHeightPx = with(density) { 1.dp.roundToPx() }
                            val activeTurnRealHeightPx by remember(
                                activeTurnUserIndex,
                                chatRows,
                                showTypingIndicator,
                            ) {
                                derivedStateOf {
                                    if (activeTurnUserIndex < 0 || activeTurnUserIndex >= chatRows.size) return@derivedStateOf 0
                                    val visibleSizesByKey = listState.layoutInfo.visibleItemsInfo.associate { it.key to it.size }
                                    var sum = 0
                                    for (i in activeTurnUserIndex until chatRows.size) {
                                        val key = chatRows[i].key
                                        val h = visibleSizesByKey[key] ?: activeTurnItemHeights[key] ?: 0
                                        if (h > 0) sum += h
                                    }
                                    if (showTypingIndicator) {
                                        val th = visibleSizesByKey["typing_indicator"] ?: activeTurnTypingHeightPx
                                        if (th > 0) sum += th
                                    }
                                    sum
                                }
                            }
                            if (activeTurnUserIndex >= 0 && activeTurnRealHeightPx > 0 && lastKnownActiveTurnHeightPx != activeTurnRealHeightPx) {
                                lastKnownActiveTurnHeightPx = activeTurnRealHeightPx
                            }
                            val effectiveTurnHeightPx = if (activeTurnRealHeightPx > 0) activeTurnRealHeightPx else lastKnownActiveTurnHeightPx
                            val liveInnerViewportPx = (currentListViewportPx - topPaddingPx - baseBottomPaddingPx - bottomDockHeightPx).coerceAtLeast(0)
                            val fullInnerViewportPx = (fullListViewportPx - topPaddingPx - baseBottomPaddingPx - bottomDockHeightPx).coerceAtLeast(0)
                            val canvasTailSpacerPx = if (activeTurnUserIndex >= 0 && fullInnerViewportPx > 0) {
                                (fullInnerViewportPx - effectiveTurnHeightPx - anchorHeightPx).coerceAtLeast(0)
                            } else 0
                            val canvasTailSpacerDp = with(density) { canvasTailSpacerPx.toDp() }

                            // Synchronized single-motion Prompt-to-Top on Send:
                            // Because canvasTailSpacerPx is already sized for the full resting viewport on frame 0,
                            // animateScrollToItem glides the new user prompt to exact top (scrollOffset = 0) in one
                            // continuous motion while the keyboard closes—zero 2-stage freeze, zero downward pull.
                            val imeInsetsForSend = WindowInsets.ime
                            val latestChatRows by androidx.compose.runtime.rememberUpdatedState(chatRows)
                            LaunchedEffect(userSubmitNonce) {
                                if (userSubmitNonce <= lastHandledSubmitNonce) return@LaunchedEffect
                                lastHandledSubmitNonce = userSubmitNonce
                                isWaitingImeCloseForSend = true
                                imePushedUpPx = 0
                                try {
                                    withFrameNanos { }
                                    val rowsNow = latestChatRows
                                    val targetRowIdx = rowsNow.indexOfLast { it.userOrdinal >= 0 }
                                    if (targetRowIdx < 0) return@LaunchedEffect
                                    val targetOrdinal = rowsNow[targetRowIdx].userOrdinal
                                    activeTurnItemHeights.clear()
                                    lastKnownActiveTurnHeightPx = 0
                                    activeTurnTypingHeightPx = 0
                                    activeTurnUserOrdinal = targetOrdinal
                                    withFrameNanos { }
                                    val hadImeOpen = imeInsetsForSend.getBottom(density) > 0
                                    listState.animateScrollToItem(targetRowIdx, scrollOffset = 0)
                                    if (hadImeOpen) {
                                        withTimeoutOrNull(450) {
                                            androidx.compose.runtime.snapshotFlow { imeInsetsForSend.getBottom(density) }
                                                .first { it == 0 }
                                        }
                                        withFrameNanos { }
                                        val settledIdx = latestChatRows.indexOfFirst { it.userOrdinal == targetOrdinal }
                                        if (settledIdx >= 0 && (listState.firstVisibleItemIndex != settledIdx || listState.firstVisibleItemScrollOffset > 2)) {
                                            listState.animateScrollToItem(settledIdx, scrollOffset = 0)
                                        }
                                    }
                                } finally {
                                    isWaitingImeCloseForSend = false
                                }
                            }

                            // Exact LazyColumn viewport-height IME scroll compensation (non-send keyboard open/close):
                            // - On IME open: scrolls down 1:1 so active/bottom messages never hide behind keyboard,
                            //   while clamping so a short active turn already at offset=0 never gets pushed off-top.
                            // - On IME close: pulls back the exact amount pushed up (unless user manually dragged).
                            val imeInsetsForScroll = WindowInsets.ime
                            var isImeCompensating by remember { mutableStateOf(false) }
                            val latestActiveTurnUserIdx by androidx.compose.runtime.rememberUpdatedState(activeTurnUserIndex)
                            val latestActiveTurnRealHeightPx by androidx.compose.runtime.rememberUpdatedState(activeTurnRealHeightPx)
                            val latestLiveInnerViewportPx by androidx.compose.runtime.rememberUpdatedState(liveInnerViewportPx)
                            val latestWaitingImeClose by androidx.compose.runtime.rememberUpdatedState(isWaitingImeCloseForSend)
                            val latestCurrentViewportPx by androidx.compose.runtime.rememberUpdatedState(currentListViewportPx)
                            LaunchedEffect(listState.isScrollInProgress) {
                                if (listState.isScrollInProgress && !isImeCompensating) {
                                    imePushedUpPx = 0
                                }
                            }
                            LaunchedEffect(state.currentSession?.id) {
                                var prevH = latestCurrentViewportPx
                                androidx.compose.runtime.snapshotFlow { latestCurrentViewportPx }
                                    .collect { curH ->
                                        val oldH = prevH
                                        prevH = curH
                                        if (oldH <= 0 || curH <= 0 || curH == oldH) return@collect
                                        if (latestWaitingImeClose) return@collect
                                        val curImePx = imeInsetsForScroll.getBottom(density)
                                        val shrinkPx = oldH - curH
                                        if (shrinkPx > 0) {
                                            if (curImePx > 0) {
                                                var allowedScroll = shrinkPx
                                                val turnIdx = latestActiveTurnUserIdx
                                                if (turnIdx >= 0 && latestActiveTurnRealHeightPx < latestLiveInnerViewportPx) {
                                                    val turnItem = listState.layoutInfo.visibleItemsInfo.find { it.index == turnIdx }
                                                    if (turnItem != null) {
                                                        allowedScroll = minOf(allowedScroll, turnItem.offset.coerceAtLeast(0))
                                                    }
                                                }
                                                if (allowedScroll > 0) {
                                                    isImeCompensating = true
                                                    try {
                                                        val scrolled = listState.scrollBy(allowedScroll.toFloat()).toInt()
                                                        if (scrolled > 0) imePushedUpPx += scrolled
                                                    } finally {
                                                        isImeCompensating = false
                                                    }
                                                }
                                            }
                                        } else {
                                            val growPx = -shrinkPx
                                            if (imePushedUpPx > 0) {
                                                // When LazyColumn is already pinned at the bottom, Compose's measure
                                                // pass has ALREADY clamped/pulled the list back by growPx as the
                                                // viewport expanded. Calling scrollBy(-pullBack) here would double-pull
                                                // and push the latest reply underneath the composer!
                                                val layoutInfo = listState.layoutInfo
                                                val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()
                                                val isAtOrNearBottom = !listState.canScrollForward || (
                                                    lastVisible != null &&
                                                        lastVisible.index >= layoutInfo.totalItemsCount - 1 &&
                                                        (lastVisible.offset + lastVisible.size) <= (layoutInfo.viewportEndOffset + 8)
                                                    )
                                                if (isAtOrNearBottom) {
                                                    imePushedUpPx = (imePushedUpPx - growPx).coerceAtLeast(0)
                                                } else {
                                                    val pullBack = minOf(growPx, imePushedUpPx)
                                                    if (pullBack > 0) {
                                                        isImeCompensating = true
                                                        try {
                                                            listState.scrollBy(-pullBack.toFloat())
                                                            imePushedUpPx = (imePushedUpPx - pullBack).coerceAtLeast(0)
                                                        } finally {
                                                            isImeCompensating = false
                                                        }
                                                    }
                                                }
                                            } else if (curImePx == 0) {
                                                imePushedUpPx = 0
                                            }
                                        }
                                    }
                            }

                            var prevSessionIdForPrepend by remember { mutableStateOf(state.currentSession?.id) }
                            var prevFirstMsgIdForPrepend by remember { mutableStateOf(displayMessages.firstOrNull()?.id) }
                            var prevRowCountForPrepend by remember { mutableIntStateOf(chatRows.size) }
                            var prevUserCountForPrepend by remember { mutableIntStateOf(displayMessages.count { it.type == "user" }) }
                            LaunchedEffect(state.currentSession?.id, displayMessages.firstOrNull()?.id, chatRows.size) {
                                val curSid = state.currentSession?.id
                                val curFirstId = displayMessages.firstOrNull()?.id
                                val curCount = chatRows.size
                                val curUserCount = displayMessages.count { it.type == "user" }
                                if (
                                    curSid != null &&
                                    curSid == prevSessionIdForPrepend &&
                                    prevFirstMsgIdForPrepend != null &&
                                    curFirstId != null &&
                                    curFirstId != prevFirstMsgIdForPrepend &&
                                    curCount > prevRowCountForPrepend
                                ) {
                                    val addedRows = curCount - prevRowCountForPrepend
                                    val addedUsers = (curUserCount - prevUserCountForPrepend).coerceAtLeast(0)
                                    if (activeTurnUserOrdinal >= 0 && addedUsers > 0) {
                                        activeTurnUserOrdinal += addedUsers
                                    }
                                    // With stable item keys and no index-0 spinner item, LazyListState natively
                                    // anchors the first visible item synchronously during measure whenever
                                    // index > 0 || scrollOffset > 0. Only fall back to scrollToItem when the
                                    // user was pinned at literal index 0 / offset 0 (where Compose skips anchoring),
                                    // avoiding double-shifts and preserving smooth fling momentum.
                                    if (listState.firstVisibleItemIndex < addedRows) {
                                        listState.scrollToItem(
                                            (listState.firstVisibleItemIndex + addedRows).coerceAtMost((curCount - 1).coerceAtLeast(0)),
                                            listState.firstVisibleItemScrollOffset,
                                        )
                                    }
                                }
                                prevSessionIdForPrepend = curSid
                                prevFirstMsgIdForPrepend = curFirstId
                                prevRowCountForPrepend = curCount
                                prevUserCountForPrepend = curUserCount
                            }
                            LaunchedEffect(
                                listState,
                                state.currentSession?.id,
                                state.hasMoreMessages,
                                state.isLoadingOlderMessages,
                                state.isLoadingMessages,
                            ) {
                                if (state.hasMoreMessages && !state.isLoadingOlderMessages && !state.isLoadingMessages) {
                                    snapshotFlow { listState.firstVisibleItemIndex }
                                        .distinctUntilChanged()
                                        .collect { firstIdx ->
                                            if (firstIdx <= 12 && displayMessages.isNotEmpty()) {
                                                vm.loadOlderMessages()
                                            }
                                        }
                                }
                            }

                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = CHAT_LIST_TOP_PADDING,
                                    bottom = CHAT_LIST_BASE_BOTTOM_PADDING + bottomDockHeightDp,
                                ),
                                verticalArrangement = Arrangement.Top,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .nestedScroll(autoFollowNestedScroll)
                                    .pointerInput(Unit) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(
                                                requireUnconsumed = false,
                                                pass = PointerEventPass.Final,
                                            )
                                            if (activeSelectionKeyState.value == null) return@awaitEachGesture
                                            val slop = viewConfiguration.touchSlop
                                            val maxTapMs = viewConfiguration.longPressTimeoutMillis
                                            var moved = false
                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Final)
                                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                if ((change.position - down.position).getDistance() > slop) {
                                                    moved = true
                                                }
                                                if (change.changedToUpIgnoreConsumed()) {
                                                    val elapsed = change.uptimeMillis - down.uptimeMillis
                                                    if (!moved && !change.isConsumed && elapsed < maxTapMs) {
                                                        focusManager.clearFocus()
                                                        activeSelectionKey = null
                                                    }
                                                    break
                                                }
                                            }
                                        }
                                    },
                            ) {
                                items(
                                    count = chatRows.size,
                                    key = { chatRows[it].key },
                                    contentType = { chatRows[it].contentType },
                                ) { rowIdx ->
                                    val row = chatRows[rowIdx]
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = row.topSpacingDp)
                                            .onSizeChanged { sz ->
                                                if (activeTurnUserIndex >= 0 && rowIdx >= activeTurnUserIndex) {
                                                    if (activeTurnItemHeights[row.key] != sz.height) {
                                                        activeTurnItemHeights[row.key] = sz.height
                                                    }
                                                }
                                            },
                                    ) {
                                        when (row) {
                                            is ChatListRow.FullMessage -> {
                                                val msg = row.msg
                                                val lastUserPromptForTurn = remember(displayMessages, row.msgIndex) {
                                                    if (msg.type == "error") {
                                                        displayMessages.subList(0, row.msgIndex)
                                                            .lastOrNull { it.type == "user" }
                                                            ?.text
                                                            ?.takeIf { it.isNotBlank() }
                                                    } else null
                                                }
                                                MessageItem(
                                                    msg = msg,
                                                    isThisSpeaking = activeSpeakingMsgId == msg.id,
                                                    ttsLoading = activeTtsLoading && activeSpeakingMsgId == msg.id,
                                                    showReasoning = state.settings.showReasoning,
                                                    contextLimit = state.activeContextLimit,
                                                    models = state.models,
                                                    childSubagents = childSubagents,
                                                    onOpenSubagent = { sub ->
                                                        state.currentSession?.id?.let { curId ->
                                                            vm.saveSessionScrollPosition(
                                                                curId,
                                                                listState.firstVisibleItemIndex,
                                                                listState.firstVisibleItemScrollOffset,
                                                            )
                                                        }
                                                        vm.selectSession(sub)
                                                    },
                                                    onHeaderCollapsed = null,
                                                    expandedGroupKey = activeExpandedGroupKey,
                                                    onToggleGroup = { gKey ->
                                                        activeExpandedGroupKey = if (activeExpandedGroupKey == gKey) null else gKey
                                                        activeExpandedStepItemKey = null
                                                    },
                                                    expandedStepItemKey = activeExpandedStepItemKey,
                                                    onToggleStepItem = { iKey ->
                                                        activeExpandedStepItemKey = if (activeExpandedStepItemKey == iKey) null else iKey
                                                    },
                                                    onRegenerate = null,
                                                    onRetryError = if (
                                                        msg.type == "error" &&
                                                        !state.isCurrentSessionBusy &&
                                                        lastUserPromptForTurn != null
                                                    ) {
                                                        { vm.submitInput(lastUserPromptForTurn) }
                                                    } else null,
                                                    onEditAndResend = if (
                                                        msg.type == "user" &&
                                                        !state.isCurrentSessionBusy &&
                                                        !msg.id.startsWith("local_") &&
                                                        state.currentSession != null
                                                    ) {
                                                        { cleanPrompt ->
                                                            vm.undoToMessage(
                                                                messageId = msg.id,
                                                                messageText = cleanPrompt,
                                                                revertFiles = true,
                                                            )
                                                        }
                                                    } else null,
                                                )
                                            }
                                            is ChatListRow.AssistantHeader -> {
                                                AssistantMessageHeader(
                                                    msg = row.msg,
                                                    showReasoning = state.settings.showReasoning,
                                                    models = state.models,
                                                    isDeepInterleaved = row.isDeepInterleaved,
                                                    allSteps = row.allSteps,
                                                    hasNormalTextReply = row.hasNormalTextReply,
                                                    expandedGroupKey = activeExpandedGroupKey,
                                                    onToggleGroup = { gKey ->
                                                        activeExpandedGroupKey = if (activeExpandedGroupKey == gKey) null else gKey
                                                        activeExpandedStepItemKey = null
                                                    },
                                                    expandedStepItemKey = activeExpandedStepItemKey,
                                                    onToggleStepItem = { iKey ->
                                                        activeExpandedStepItemKey = if (activeExpandedStepItemKey == iKey) null else iKey
                                                    },
                                                )
                                            }
                                            is ChatListRow.AssistantSteps -> {
                                                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)) {
                                                    InlineStepGroupRow(
                                                        steps = row.steps,
                                                        stateKey = row.segKey,
                                                        expanded = activeExpandedGroupKey == row.segKey,
                                                        onToggle = {
                                                            activeExpandedGroupKey = if (activeExpandedGroupKey == row.segKey) null else row.segKey
                                                            activeExpandedStepItemKey = null
                                                        },
                                                        expandedItemKey = activeExpandedStepItemKey,
                                                        onToggleItem = { iKey ->
                                                            activeExpandedStepItemKey = if (activeExpandedStepItemKey == iKey) null else iKey
                                                        },
                                                        isTurnStreaming = row.isTurnStreaming,
                                                        onOpenSubagentSession = { subId ->
                                                            state.currentSession?.id?.let { curId ->
                                                                vm.saveSessionScrollPosition(
                                                                    curId,
                                                                    listState.firstVisibleItemIndex,
                                                                    listState.firstVisibleItemScrollOffset,
                                                                )
                                                            }
                                                            vm.openSessionById(subId)
                                                        },
                                                    )
                                                }
                                            }
                                            is ChatListRow.AssistantMdGroup -> {
                                                DisposableEffect(row.key) {
                                                    onDispose {
                                                        if (activeSelectionKey == row.key) {
                                                            activeSelectionKey = null
                                                        }
                                                    }
                                                }
                                                com.darkboyjyoti.opencode.ui.components.MarkdownBlockGroup(
                                                    blocks = row.blocks,
                                                    modifier = Modifier.padding(horizontal = 4.dp),
                                                    selectable = !row.isStreaming,
                                                    onSelectionFocusChanged = { focused ->
                                                        if (focused) {
                                                            activeSelectionKey = row.key
                                                            autoFollowEnabled = false
                                                            userScrolledTowardBottom = false
                                                        } else if (activeSelectionKey == row.key) {
                                                            activeSelectionKey = null
                                                        }
                                                    },
                                                )
                                            }
                                            is ChatListRow.AssistantFooter -> {
                                                val lastUserPromptForTurn = remember(displayMessages, row.msgIndex, row.isLastMessage) {
                                                    if (row.isLastMessage) {
                                                        displayMessages.subList(0, row.msgIndex)
                                                            .lastOrNull { it.type == "user" }
                                                            ?.text
                                                            ?.takeIf { it.isNotBlank() }
                                                    } else null
                                                }
                                                AssistantMessageFooter(
                                                    msg = row.msg,
                                                    isThisSpeaking = activeSpeakingMsgId == row.msg.id,
                                                    ttsLoading = activeTtsLoading && activeSpeakingMsgId == row.msg.id,
                                                    contextLimit = state.activeContextLimit,
                                                    models = state.models,
                                                    onRegenerate = if (
                                                        row.isLastMessage &&
                                                        !state.isCurrentSessionBusy &&
                                                        lastUserPromptForTurn != null
                                                    ) {
                                                        { vm.submitInput(lastUserPromptForTurn) }
                                                    } else null,
                                                )
                                            }
                                        }
                                    }
                                }
                                if (revertedCount > 0) {
                                    item(key = "reverted_messages_banner", contentType = "reverted_banner") {
                                        Surface(
                                            color = colors.surfaceVariant,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = CHAT_LIST_ITEM_SPACING)
                                                .border(1.dp, colors.outline, RoundedCornerShape(16.dp)),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.History,
                                                    contentDescription = null,
                                                    tint = colors.primary,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "$revertedCount message${if (revertedCount == 1) "" else "s"} reverted",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colors.onSurface,
                                                    )
                                                    Text(
                                                        text = "/redo to restore · send a message to branch here",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.onSurfaceVariant,
                                                    )
                                                }
                                                TextButton(
                                                    onClick = { vm.redoRevert() },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                ) {
                                                    Text("Redo", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                                }
                                                TextButton(
                                                    onClick = { vm.commitStagedUndo() },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                ) {
                                                    Text("Commit", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                                if (showTypingIndicator) {
                                    item(key = "typing_indicator", contentType = "typing_indicator") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = CHAT_LIST_ITEM_SPACING)
                                                .onSizeChanged { sz ->
                                                    if (activeTurnTypingHeightPx != sz.height) {
                                                        activeTurnTypingHeightPx = sz.height
                                                    }
                                                },
                                        ) {
                                            TypingIndicatorRow(agent = liveAgent, modelId = state.resolvedModelLabel)
                                        }
                                    }
                                }
                                item(key = "chat_bottom_anchor", contentType = "bottom_anchor") {
                                    Spacer(Modifier.height(1.dp))
                                }
                                item(key = "chat_canvas_spacer", contentType = "canvas_spacer") {
                                    Spacer(Modifier.height(canvasTailSpacerDp))
                                }
                            }
                            } // end BoxWithConstraints

                            // Floating translucent older-messages loading pill (keeps LazyColumn index 0 untouched)
                            androidx.compose.animation.AnimatedVisibility(
                                visible = state.isLoadingOlderMessages,
                                enter = fadeIn(tween(150)),
                                exit = fadeOut(tween(180)),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = CHAT_LIST_TOP_PADDING + 6.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = colors.surfaceVariant.copy(alpha = 0.92f),
                                    tonalElevation = 2.dp,
                                    shadowElevation = 3.dp,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp,
                                            color = colors.primary,
                                        )
                                        Text(
                                            text = "Loading earlier...",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            // Claude-style Floating Scroll-to-Bottom Button (↓)
                            val showSlashCheck = inputText.startsWith("/") && !inputText.contains(" ")
                            val showSkillCheck = SKILL_MENTION_REGEX.containsMatchIn(inputText)
                            androidx.compose.animation.AnimatedVisibility(
                                visible = showScrollDownArrow && state.messages.isNotEmpty() && !showSlashCheck && !showSkillCheck,
                                enter = fadeIn() + scaleIn(initialScale = 0.85f),
                                exit = fadeOut() + scaleOut(targetScale = 0.85f),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 12.dp + bottomDockHeightDp),
                            ) {
                                Surface(
                                    color = colors.surfaceVariant,
                                    shape = CircleShape,
                                    shadowElevation = 4.dp,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(42.dp)
                                        .border(
                                            width = 1.dp,
                                            color = if (hasLiveItem) colors.primary.copy(alpha = 0.7f) else colors.outline,
                                            shape = CircleShape,
                                        )
                                        .clip(CircleShape)
                                        .clickable {
                                            autoFollowEnabled = true
                                            scope.launch {
                                                scrollToAbsoluteBottom(listState, animate = true)
                                            }
                                        },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowDownward,
                                            contentDescription = "Scroll to latest",
                                            tint = if (hasLiveItem) colors.primary else colors.onSurface,
                                            modifier = Modifier.size(21.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Floating Slash Command Autocomplete Overlay (floats over chat, NEVER pushes messages up!)
                    val showSlashMenu = inputText.startsWith("/") && !inputText.contains(" ")
                    val slashQuery = if (showSlashMenu) inputText.removePrefix("/").lowercase() else ""
                    val filteredCommands = remember(showSlashMenu, slashQuery, state.allSlashCommands) {
                        if (!showSlashMenu) emptyList()
                        else state.allSlashCommands.filter {
                            it.name.lowercase().contains(slashQuery) ||
                                (it.description?.lowercase()?.contains(slashQuery) == true)
                        }
                    }

                    // Floating @ Skill Mention Autocomplete Overlay (just like / commands!)
                    val skillMentionMatch = remember(inputText, showSlashMenu) {
                        if (showSlashMenu) null
                        else SKILL_MENTION_REGEX.find(inputText)
                    }
                    val showSkillMenu = skillMentionMatch != null
                    val skillQuery = skillMentionMatch?.groupValues?.getOrNull(1)?.lowercase().orEmpty()
                    BackHandler(enabled = (showSlashMenu && filteredCommands.isNotEmpty()) || showSkillMenu) {
                        if (showSlashMenu) {
                            textFieldState.setTextAndPlaceCursorAtEnd("")
                        } else if (skillMentionMatch != null) {
                            val start = skillMentionMatch.range.first
                            textFieldState.setTextAndPlaceCursorAtEnd(inputText.substring(0, start))
                        }
                    }

                    LaunchedEffect(showSlashMenu) {
                        if (showSlashMenu && state.connection == ConnectionState.CONNECTED && state.serverCommands.isEmpty()) {
                            vm.refreshSkillsAndCommands(silent = true)
                        }
                    }

                    LaunchedEffect(showSkillMenu) {
                        if (showSkillMenu && state.connection == ConnectionState.CONNECTED) {
                            if (state.skills.isEmpty()) vm.refreshSkillsAndCommands()
                            if (state.mcpServers.isEmpty()) vm.refreshMcps()
                        }
                    }

                    // Extract @mentions already linked earlier in the composer (excluding the active trailing @query)
                    // so linked MCP servers and skills are never suggested twice.
                    val alreadyLinkedMentions = remember(inputText, skillMentionMatch) {
                        if (skillMentionMatch == null) emptySet()
                        else {
                            val prefixBeforeActive = inputText.substring(0, skillMentionMatch.range.first)
                            LINKED_MENTION_REGEX.findAll(prefixBeforeActive)
                                .map { it.groupValues[1].trimEnd(',', '.', ':', ';', '!', '?', ')', ']').lowercase() }
                                .filter { it.isNotEmpty() }
                                .toSet()
                        }
                    }

                    val filteredSkills = remember(showSkillMenu, skillQuery, alreadyLinkedMentions, state.skills) {
                        if (!showSkillMenu) emptyList()
                        else state.skills.filter { skill ->
                            skill.name.lowercase() !in alreadyLinkedMentions && (
                                skill.name.lowercase().contains(skillQuery) ||
                                    (skill.description?.lowercase()?.contains(skillQuery) == true)
                            )
                        }
                    }
                    val filteredConnectedMcps = remember(showSkillMenu, skillQuery, alreadyLinkedMentions, state.mcpServers) {
                        if (!showSkillMenu) emptyList()
                        else state.mcpServers.filter { srv ->
                            val nameLower = srv.name.lowercase()
                            val titleLower = srv.title?.lowercase()
                            srv.status.status.equals("connected", ignoreCase = true) &&
                                nameLower !in alreadyLinkedMentions &&
                                (titleLower == null || titleLower !in alreadyLinkedMentions) && (
                                nameLower.contains(skillQuery) ||
                                    (titleLower?.contains(skillQuery) == true)
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = showSlashMenu && filteredCommands.isNotEmpty(),
                        enter = fadeIn(tween(130)) + expandVertically(tween(160), expandFrom = Alignment.Bottom),
                        exit = fadeOut(tween(100)) + shrinkVertically(tween(130), shrinkTowards = Alignment.Bottom),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 6.dp + bottomDockHeightDp),
                    ) {
                        Surface(
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(18.dp),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.outline, RoundedCornerShape(18.dp)),
                        ) {
                            LazyColumn(
                                modifier = Modifier.heightIn(max = 280.dp),
                                contentPadding = PaddingValues(vertical = 6.dp),
                            ) {
                                items(filteredCommands, key = { it.name }) { cmd ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (cmd.name == "shell" || !cmd.isBuiltIn) {
                                                    textFieldState.setTextAndPlaceCursorAtEnd("/${cmd.name} ")
                                                    composerFocusRequester.requestFocus()
                                                    keyboardController?.show()
                                                } else {
                                                    textFieldState.setTextAndPlaceCursorAtEnd("")
                                                    vm.submitInput("/${cmd.name}")
                                                }
                                            }
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "/${cmd.name}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.primary,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            if (!cmd.description.isNullOrBlank()) {
                                                Text(
                                                    text = cmd.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        if (!cmd.isBuiltIn) {
                                            Text("server", style = MaterialTheme.typography.labelSmall, color = VioletSkill)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    var mentionTab by remember { mutableStateOf(0) } // 0 = All, 1 = Skills, 2 = MCP
                    LaunchedEffect(showSkillMenu) {
                        if (!showSkillMenu) mentionTab = 0
                    }
                    val effectiveMentionTab = when {
                        mentionTab == 1 && filteredSkills.isEmpty() -> 0
                        mentionTab == 2 && filteredConnectedMcps.isEmpty() -> 0
                        else -> mentionTab
                    }
                    val showSkillsSection = filteredSkills.isNotEmpty() && (effectiveMentionTab == 0 || effectiveMentionTab == 1)
                    val showMcpSection = filteredConnectedMcps.isNotEmpty() && (effectiveMentionTab == 0 || effectiveMentionTab == 2)
                    val showMentionTabs = filteredSkills.isNotEmpty() && filteredConnectedMcps.isNotEmpty()

                    androidx.compose.animation.AnimatedVisibility(
                        visible = showSkillMenu && (filteredSkills.isNotEmpty() || filteredConnectedMcps.isNotEmpty()),
                        enter = fadeIn(tween(130)) + expandVertically(tween(160), expandFrom = Alignment.Bottom),
                        exit = fadeOut(tween(100)) + shrinkVertically(tween(130), shrinkTowards = Alignment.Bottom),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 6.dp + bottomDockHeightDp),
                    ) {
                        Surface(
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(18.dp),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.outline, RoundedCornerShape(18.dp)),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                if (showMentionTabs) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        val tabs = listOf(
                                            Triple(0, "All", filteredSkills.size + filteredConnectedMcps.size),
                                            Triple(1, "Skills", filteredSkills.size),
                                            Triple(2, "MCP", filteredConnectedMcps.size),
                                        )
                                        tabs.forEach { (tabIdx, label, count) ->
                                            val selected = effectiveMentionTab == tabIdx
                                            val accent = when (tabIdx) {
                                                1 -> VioletSkill
                                                2 -> EmeraldOk
                                                else -> colors.primary
                                            }
                                            Surface(
                                                color = if (selected) accent.copy(alpha = 0.16f) else colors.surface,
                                                shape = RoundedCornerShape(12.dp),
                                                border = androidx.compose.foundation.BorderStroke(
                                                    width = if (selected) 1.dp else 0.75.dp,
                                                    color = if (selected) accent else colors.outline.copy(alpha = 0.6f),
                                                ),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { mentionTab = tabIdx },
                                            ) {
                                                Text(
                                                    text = "$label ($count)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                    color = if (selected) accent else colors.onSurfaceVariant,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                )
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = colors.outline.copy(alpha = 0.45f))
                                }
                                LazyColumn(
                                    modifier = Modifier.heightIn(max = 260.dp),
                                    contentPadding = PaddingValues(vertical = 6.dp),
                                ) {
                                    if (showSkillsSection) {
                                        item(key = "mention_hdr_skills") {
                                            Text(
                                                text = "SKILLS",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                                            )
                                        }
                                        items(filteredSkills, key = { "skill_${it.id}" }) { skill ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        val match = skillMentionMatch
                                                        if (match != null) {
                                                            val atIdx = inputText.lastIndexOf('@')
                                                            val prefix = if (atIdx >= 0) inputText.substring(0, atIdx) else inputText
                                                            textFieldState.setTextAndPlaceCursorAtEnd("$prefix@${skill.name} ")
                                                        }
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "@${skill.name}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = colors.primary,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                    if (!skill.description.isNullOrBlank()) {
                                                        Text(
                                                            text = skill.description,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = colors.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                                Text("Skill", style = MaterialTheme.typography.labelSmall, color = VioletSkill)
                                            }
                                        }
                                    }
                                    if (showMcpSection) {
                                        if (showSkillsSection) {
                                            item(key = "mention_div_mcp") {
                                                HorizontalDivider(
                                                    color = colors.outline.copy(alpha = 0.6f),
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                        item(key = "mention_hdr_mcp") {
                                            Text(
                                                text = "MCP",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                                            )
                                        }
                                        items(filteredConnectedMcps, key = { "mcp_${it.name}" }) { mcp ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        val match = skillMentionMatch
                                                        if (match != null) {
                                                            val atIdx = inputText.lastIndexOf('@')
                                                            val prefix = if (atIdx >= 0) inputText.substring(0, atIdx) else inputText
                                                            textFieldState.setTextAndPlaceCursorAtEnd("$prefix@${mcp.name} ")
                                                        }
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Row(
                                                    modifier = Modifier.weight(1f),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(7.dp)
                                                            .clip(CircleShape)
                                                            .background(EmeraldOk),
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "@${mcp.name}",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = EmeraldOk,
                                                            fontWeight = FontWeight.SemiBold,
                                                        )
                                                        if (!mcp.title.isNullOrBlank() && !mcp.title.equals(mcp.name, ignoreCase = true)) {
                                                            Text(
                                                                text = mcp.title,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = colors.onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                    }
                                                }
                                                Text("MCP", style = MaterialTheme.typography.labelSmall, color = EmeraldOk)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Solid opaque Bottom Dock (no transparent bleed-through behind agent chips or composer)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { bottomDockHeightPx = it.height }
                        .background(colors.background)
                        .padding(top = 8.dp),
                ) {
                // Interactive Question / Form Modal Dialog with non-blocking Minimize pill
                val activePendingForm = remember(state.pendingForms, state.currentSession?.id) {
                    val curId = state.currentSession?.id
                    if (curId != null) state.pendingForms.firstOrNull { it.sessionID == curId }
                    else state.pendingForms.firstOrNull()
                }
                var minimizedFormId by remember { mutableStateOf<String?>(null) }
                activePendingForm?.let { form ->
                    val isMinimized = minimizedFormId == form.id
                    if (isMinimized) {
                        val visibleCount = form.fields.count { !it.hidden }
                        Surface(
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(18.dp),
                            shadowElevation = 3.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .border(1.dp, colors.primary.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { minimizedFormId = null },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Surface(
                                    color = colors.primaryContainer,
                                    shape = CircleShape,
                                    modifier = Modifier.size(26.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Info,
                                            contentDescription = null,
                                            tint = colors.primary,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = form.title.ifBlank { "Questions" },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "Tap to answer ($visibleCount item${if (visibleCount == 1) "" else "s"})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.primary,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ExpandLess,
                                    contentDescription = "Expand question",
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    } else {
                        androidx.compose.ui.window.Dialog(
                            onDismissRequest = { minimizedFormId = form.id },
                            properties = androidx.compose.ui.window.DialogProperties(
                                usePlatformDefaultWidth = false,
                                decorFitsSystemWindows = false,
                                dismissOnClickOutside = true,
                            ),
                        ) {
                            ConfigureEdgeToEdgeDialogWindow()
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = { minimizedFormId = form.id },
                                    )
                                    .statusBarsPadding()
                                    .navigationBarsPadding()
                                    .imePadding(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.92f)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = {},
                                        ),
                                ) {
                                    QuestionFormCard(
                                        form = form,
                                        onSubmit = { answer ->
                                            minimizedFormId = null
                                            vm.submitFormReply(form, answer)
                                        },
                                        onCancel = {
                                            minimizedFormId = null
                                            vm.cancelForm(form)
                                        },
                                        onMinimize = { minimizedFormId = form.id },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }

                // Slim Horizontal Agent Mode Chip Strip above Composer (1-tap switch, long-press details modal, auto-hides with keyboard)
                var inspectedAgent by remember { mutableStateOf<com.darkboyjyoti.opencode.data.AgentInfo?>(null) }
                val orderedAgents = remember(state.agents) {
                    fun agentRank(id: String): Int = when (id.lowercase()) {
                        "build" -> 0
                        "plan" -> 1
                        "general" -> 2
                        else -> 3
                    }
                    state.agents.sortedBy { agentRank(it.id) }
                }
                AnimatedVisibility(
                    visible = groqRecording || groqTranscribing,
                    enter = fadeIn(tween(140)) + expandVertically(tween(160)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(140)),
                ) {
                    Surface(
                        color = if (groqRecording) CoralError.copy(alpha = 0.14f) else colors.primaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                            .border(
                                1.dp,
                                if (groqRecording) CoralError.copy(alpha = 0.45f) else colors.primary.copy(alpha = 0.35f),
                                RoundedCornerShape(16.dp),
                            ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (groqTranscribing) {
                                ClaudeWaveDots(
                                    color = colors.primary,
                                    dotSize = 4.dp,
                                    spacing = 2.5.dp,
                                    travelDistance = 2.dp,
                                )
                                Text(
                                    text = "Transcribing with Gemini...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Surface(
                                    color = CoralError.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            transcribeJob?.cancel()
                                            transcribeJob = null
                                            com.darkboyjyoti.opencode.data.VoiceInputManager.cancelTranscription()
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Cancel transcription",
                                            tint = CoralError,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = "Cancel",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = CoralError,
                                        )
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(CoralError),
                                )
                                val mins = groqRecSec / 60
                                val secs = groqRecSec % 60
                                val maxMins = com.darkboyjyoti.opencode.data.VoiceInputManager.MAX_RECORDING_SECONDS / 60
                                val maxSecs = com.darkboyjyoti.opencode.data.VoiceInputManager.MAX_RECORDING_SECONDS % 60
                                val nearLimit = groqRecSec >= (com.darkboyjyoti.opencode.data.VoiceInputManager.MAX_RECORDING_SECONDS - 15)
                                val nearCancel = !voiceRecordingLocked && micSlideDragPx < -120f
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = String.format("%d:%02d", mins, secs),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = MonoFontFamily,
                                        color = CoralError,
                                    )
                                    Text(
                                        text = String.format("/ %d:%02d", maxMins, maxSecs),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = MonoFontFamily,
                                        color = if (nearLimit) CoralError else colors.onSurfaceVariant.copy(alpha = 0.72f),
                                    )
                                }
                                if (voiceRecordingLocked) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        Icon(
                                            Icons.Rounded.Lock,
                                            contentDescription = "Recording locked",
                                            tint = colors.primary,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "Locked",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.primary,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(CoralError.copy(alpha = 0.14f))
                                            .clickable {
                                                voiceRecordingLocked = false
                                                micSlideDragPx = 0f
                                                micSlideDragYPx = 0f
                                                com.darkboyjyoti.opencode.data.VoiceInputManager.cancelRecording()
                                                vm.showToast("Recording cancelled")
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Close, "Cancel recording", tint = CoralError, modifier = Modifier.size(16.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(EmeraldOk)
                                            .clickable {
                                                voiceRecordingLocked = false
                                                micSlideDragPx = 0f
                                                micSlideDragYPx = 0f
                                                finishGroqRecording(true)
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Check, "Send recording", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                } else {
                                    // Clipped container prevents slide-left translation from ever overlapping the timer!
                                    val slideProgress = ((-micSlideDragPx) / 260f).coerceIn(0f, 1f)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clipToBounds(),
                                        contentAlignment = Alignment.CenterEnd,
                                    ) {
                                        Text(
                                            text = if (nearCancel) "Release to cancel" else "‹ Slide left to cancel",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            color = if (nearCancel) CoralError else colors.onSurfaceVariant,
                                            modifier = Modifier.graphicsLayer {
                                                translationX = (micSlideDragPx * 0.28f).coerceIn(-44f, 0f)
                                                alpha = (1f - slideProgress * 0.35f).coerceIn(0.65f, 1f)
                                            },
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Lock,
                                            contentDescription = "Slide up to lock",
                                            tint = if (micSlideDragYPx < -60f) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.7f),
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Text(
                                            text = "↑",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (micSlideDragYPx < -60f) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.7f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = runningSubagents.isNotEmpty(),
                    enter = fadeIn(tween(150)) + expandVertically(tween(180)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(150)),
                ) {
                    Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                        SubagentsStrip(
                            subagents = runningSubagents,
                            activeIds = state.activeSessionIds,
                            onOpenSubagent = { sub ->
                                state.currentSession?.id?.let { curId ->
                                    vm.saveSessionScrollPosition(
                                        curId,
                                        listState.firstVisibleItemIndex,
                                        listState.firstVisibleItemScrollOffset,
                                    )
                                }
                                vm.selectSession(sub)
                            },
                        )
                    }
                }

                AnimatedVisibility(
                    visible = state.connection == ConnectionState.CONNECTED,
                    enter = fadeIn(tween(150)) + expandVertically(tween(180)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(150)),
                ) {
                    val activeAgentId = state.currentSession?.agent ?: "build"
                    val isSlashActive = inputText.startsWith("/") && !inputText.contains(" ")
                    val activeMentionMatch = if (isSlashActive) null else SKILL_MENTION_REGEX.find(inputText)
                    val isMentionActive = activeMentionMatch != null
                    val quickPillShape = RoundedCornerShape(16.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, top = 4.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            color = if (isSlashActive) colors.primary.copy(alpha = 0.16f) else colors.surfaceVariant,
                            shape = quickPillShape,
                            border = androidx.compose.foundation.BorderStroke(
                                width = if (isSlashActive) 1.2.dp else 1.dp,
                                color = if (isSlashActive) colors.primary else colors.outline.copy(alpha = 0.7f),
                            ),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clickable {
                                        if (isSlashActive) {
                                            textFieldState.setTextAndPlaceCursorAtEnd("")
                                        } else {
                                            textFieldState.setTextAndPlaceCursorAtEnd("/")
                                            composerFocusRequester.requestFocus()
                                            keyboardController?.show()
                                        }
                                    }
                                    .padding(horizontal = 11.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "/",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSlashActive) colors.primary else colors.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            color = if (isMentionActive) colors.primary.copy(alpha = 0.16f) else colors.surfaceVariant,
                            shape = quickPillShape,
                            border = androidx.compose.foundation.BorderStroke(
                                width = if (isMentionActive) 1.2.dp else 1.dp,
                                color = if (isMentionActive) colors.primary else colors.outline.copy(alpha = 0.7f),
                            ),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clickable {
                                        val mentionMatch = activeMentionMatch
                                        if (mentionMatch != null) {
                                            textFieldState.setTextAndPlaceCursorAtEnd(
                                                inputText.substring(0, mentionMatch.range.first),
                                            )
                                        } else {
                                            val nextText = when {
                                                isSlashActive -> "@"
                                                inputText.isEmpty() || inputText.last().isWhitespace() -> "$inputText@"
                                                else -> "$inputText @"
                                            }
                                            textFieldState.setTextAndPlaceCursorAtEnd(nextText)
                                            composerFocusRequester.requestFocus()
                                            keyboardController?.show()
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "@",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isMentionActive) colors.primary else colors.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (orderedAgents.isNotEmpty() || state.isLoadingAgents) {
                            Spacer(Modifier.width(7.dp))
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(16.dp)
                                    .background(colors.outline.copy(alpha = 0.45f)),
                            )
                            Spacer(Modifier.width(7.dp))
                            if (orderedAgents.isEmpty()) {
                                Surface(
                                    color = colors.surfaceVariant,
                                    shape = quickPillShape,
                                    border = androidx.compose.foundation.BorderStroke(
                                        width = 1.dp,
                                        color = colors.outline.copy(alpha = 0.6f),
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(12.dp),
                                            strokeWidth = 1.8.dp,
                                            color = colors.primary,
                                        )
                                        Text(
                                            text = "Loading agents...",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            } else {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState())
                                    .padding(end = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                orderedAgents.forEach { agent ->
                                    val isSelected = agent.id == activeAgentId
                                    val agentColor = agentAccentColor(agent.id)
                                    val agentPillShape = RoundedCornerShape(16.dp)
                                    val agentHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                                    Surface(
                                        color = if (isSelected) agentColor.copy(alpha = 0.16f) else colors.surfaceVariant,
                                        shape = agentPillShape,
                                        border = androidx.compose.foundation.BorderStroke(
                                            width = if (isSelected) 1.2.dp else 1.dp,
                                            color = if (isSelected) agentColor else colors.outline.copy(alpha = 0.7f),
                                        ),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .combinedClickable(
                                                    onClick = {
                                                        if (!isSelected) vm.selectAgent(agent)
                                                    },
                                                    onLongClick = {
                                                        agentHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        inspectedAgent = agent
                                                    },
                                                )
                                                .padding(horizontal = 11.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) agentColor else agentColor.copy(alpha = 0.65f))
                                            )
                                            Text(
                                                text = "@${agent.name.ifBlank { agent.id }}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (isSelected) agentColor else colors.onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                            }
                        }
                    }
                }

                inspectedAgent?.let { agent ->
                    val isCurrent = agent.id == (state.currentSession?.agent ?: "build")
                    androidx.compose.ui.window.Dialog(
                        onDismissRequest = { inspectedAgent = null },
                        properties = androidx.compose.ui.window.DialogProperties(
                            usePlatformDefaultWidth = false,
                            decorFitsSystemWindows = false,
                        ),
                    ) {
                        ConfigureEdgeToEdgeDialogWindow()
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(
                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                    indication = null,
                                    onClick = { inspectedAgent = null },
                                )
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .imePadding()
                                .padding(horizontal = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                color = colors.surface,
                                shape = RoundedCornerShape(24.dp),
                                shadowElevation = 12.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, colors.outline, RoundedCornerShape(24.dp))
                                    .clickable(
                                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                        indication = null,
                                        onClick = {},
                                    ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = "@${agent.name.ifBlank { agent.id }}",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.primary,
                                            )
                                            Surface(
                                                color = colors.secondaryContainer,
                                                shape = RoundedCornerShape(8.dp),
                                            ) {
                                                Text(
                                                    text = agent.mode.ifBlank { "primary" },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(colors.secondaryContainer)
                                                .clickable { inspectedAgent = null },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Rounded.Close, "Close", tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                        }
                                    }

                                    Text(
                                        text = agent.description?.takeIf { it.isNotBlank() }
                                            ?: "OpenCode agent mode (${agent.id}).",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurface,
                                    )

                                    agent.model?.let { mRef ->
                                        val modelName = state.models.find { it.id == mRef.id }?.name?.ifBlank { mRef.id } ?: mRef.id
                                        Surface(
                                            color = colors.surfaceVariant,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, colors.outline, RoundedCornerShape(12.dp)),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    text = "Default Model",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = colors.onSurfaceVariant,
                                                )
                                                Text(
                                                    text = modelName,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    color = colors.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (isCurrent) {
                                            Text(
                                                text = "Currently active",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.primary,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        } else {
                                            Button(
                                                onClick = {
                                                    vm.selectAgent(agent)
                                                    inspectedAgent = null
                                                },
                                                shape = RoundedCornerShape(14.dp),
                                            ) {
                                                Text("Switch to @${agent.name.ifBlank { agent.id }}")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Claude-Style Unified 2-Row Rounded Composer Card (with inline Image Paste + File Previews!)
                Surface(
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(26.dp),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 14.dp,
                            end = 14.dp,
                            top = 6.dp,
                            bottom = 8.dp,
                        )
                        .border(1.dp, colors.outline, RoundedCornerShape(26.dp)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AnimatedVisibility(
                            visible = state.pendingAttachments.isNotEmpty(),
                            enter = fadeIn(tween(150)) + expandVertically(tween(180)),
                            exit = fadeOut(tween(120)) + shrinkVertically(tween(150)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(top = 2.dp, bottom = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                state.pendingAttachments.forEach { att ->
                                    AttachmentPreviewTile(
                                        attachment = att,
                                        onRemove = { vm.removeAttachment(att.id) },
                                    )
                                }
                            }
                        }

                        BasicTextField(
                            state = textFieldState,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = colors.onSurface,
                                fontFamily = FontFamily.Default,
                            ),
                            cursorBrush = SolidColor(colors.primary),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                                autoCorrectEnabled = true,
                            ),
                            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = 6),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 24.dp)
                                .focusRequester(composerFocusRequester)
                                .onFocusChanged { isComposerFocused = it.isFocused }
                                .contentReceiver(receiveContentListener),
                            decorator = { inner ->
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    if (inputText.isEmpty()) {
                                        Text(
                                            text = if (isVoiceListening) "Listening..." else "Ask anything, type / or @...",
                                            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Default),
                                            color = if (isVoiceListening) colors.primary else colors.onSurfaceVariant,
                                        )
                                    }
                                    inner()
                                }
                            },
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box {
                                Surface(
                                    color = colors.secondaryContainer,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .clickable { showAttachMenu = true },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Attach", tint = colors.onSurface, modifier = Modifier.size(21.dp))
                                    }
                                }
                                DropdownMenu(
                                    expanded = showAttachMenu,
                                    onDismissRequest = { showAttachMenu = false },
                                    shape = RoundedCornerShape(16.dp),
                                    containerColor = colors.surfaceVariant,
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Take Photo") },
                                        leadingIcon = { Icon(Icons.Rounded.PhotoCamera, null, tint = colors.primary) },
                                        onClick = {
                                            showAttachMenu = false
                                            val granted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.CAMERA,
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (granted) {
                                                launchCameraCapture()
                                            } else {
                                                cameraDeniedPermanently = false
                                                showCameraOnboarding = true
                                            }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Image from Gallery") },
                                        leadingIcon = { Icon(Icons.Rounded.Image, null, tint = colors.primary) },
                                        onClick = {
                                            showAttachMenu = false
                                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Text / Code File") },
                                        leadingIcon = { Icon(Icons.Rounded.Description, null, tint = colors.primary) },
                                        onClick = {
                                            showAttachMenu = false
                                            textFilePicker.launch(
                                                arrayOf(
                                                    "text/*",
                                                    "application/json",
                                                    "application/xml",
                                                    "application/javascript",
                                                    "application/x-yaml",
                                                    "application/octet-stream",
                                                )
                                            )
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Server File Path") },
                                        leadingIcon = { Icon(Icons.Rounded.FolderOpen, null, tint = colors.primary) },
                                        onClick = {
                                            showAttachMenu = false
                                            showFileDialog = true
                                        },
                                    )
                                }
                            }

                            if (state.connection == ConnectionState.CONNECTED) {
                                val modelLabel = state.resolvedModelLabel

                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val modelPillText = if (state.activeModelVariants.isNotEmpty() && state.activeVariantLabel != "Default") {
                                        "$modelLabel · ${state.activeVariantLabel}"
                                    } else {
                                        modelLabel
                                    }
                                    Surface(
                                        color = colors.secondaryContainer,
                                        shape = RoundedCornerShape(20.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(20.dp))
                                            .clickable { vm.toggleModelPicker(true) },
                                    ) {
                                        Text(
                                            text = modelPillText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        )
                                    }
                                }
                            } else {
                                Spacer(Modifier.weight(1f))
                            }

                            // WhatsApp-style Voice Input button: Hold to record, slide left to cancel, slide up to lock (max 2:00)
                            val activeMic = isVoiceListening || groqRecording
                            val curVoiceListening by androidx.compose.runtime.rememberUpdatedState(isVoiceListening)
                            val curGroqRecording by androidx.compose.runtime.rememberUpdatedState(groqRecording)
                            val curGroqTranscribing by androidx.compose.runtime.rememberUpdatedState(groqTranscribing)
                            val curVoiceLocked by androidx.compose.runtime.rememberUpdatedState(voiceRecordingLocked)
                            val curFinishRecording by androidx.compose.runtime.rememberUpdatedState(finishGroqRecording)
                            val curStartVoiceCapture by androidx.compose.runtime.rememberUpdatedState(startVoiceCapture)
                            Box(contentAlignment = Alignment.Center) {
                                if (groqRecording && !voiceRecordingLocked) {
                                    val nearLock = micSlideDragYPx < -90f
                                    val liftPx = (micSlideDragYPx * 0.35f).coerceIn(-36f, 0f).toInt()
                                    Popup(
                                        alignment = Alignment.TopCenter,
                                        offset = IntOffset(0, -148 + liftPx),
                                    ) {
                                        Surface(
                                            color = if (nearLock) colors.primary else colors.surfaceContainerHigh,
                                            shape = RoundedCornerShape(20.dp),
                                            shadowElevation = 6.dp,
                                            modifier = Modifier.border(
                                                1.dp,
                                                if (nearLock) colors.primary else colors.outline.copy(alpha = 0.25f),
                                                RoundedCornerShape(20.dp),
                                            ),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Lock,
                                                    contentDescription = "Slide up to lock",
                                                    tint = if (nearLock) colors.onPrimary else colors.onSurface,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Text(
                                                    text = if (nearLock) "Lock" else "↑",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (nearLock) colors.onPrimary else colors.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                                Surface(
                                    color = if (activeMic) CoralError else colors.secondaryContainer,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .pointerInput(Unit) {
                                            val cancelThresholdPx = 110.dp.toPx()
                                            val lockThresholdPx = 65.dp.toPx()
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                if (curGroqTranscribing) return@awaitEachGesture
                                                if (curVoiceListening) {
                                                    do {
                                                        val ev = awaitPointerEvent()
                                                    } while (ev.changes.any { it.pressed })
                                                    voiceController.stop()
                                                    return@awaitEachGesture
                                                }
                                                if (curGroqRecording) {
                                                    do {
                                                        val ev = awaitPointerEvent()
                                                    } while (ev.changes.any { it.pressed })
                                                    voiceRecordingLocked = false
                                                    micSlideDragPx = 0f
                                                    micSlideDragYPx = 0f
                                                    curFinishRecording(true)
                                                    return@awaitEachGesture
                                                }
                                                val hasAudio = ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.RECORD_AUDIO,
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (!hasAudio) {
                                                    do {
                                                        val ev = awaitPointerEvent()
                                                    } while (ev.changes.any { it.pressed })
                                                    audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                    return@awaitEachGesture
                                                }
                                                if (!com.darkboyjyoti.opencode.data.VoiceInputManager.canUseHoldToRecordNow(context)) {
                                                    do {
                                                        val ev = awaitPointerEvent()
                                                    } while (ev.changes.any { it.pressed })
                                                    curStartVoiceCapture()
                                                    return@awaitEachGesture
                                                }

                                                val started = com.darkboyjyoti.opencode.data.VoiceInputManager.startRecording(context)
                                                if (!started) {
                                                    do {
                                                        val ev = awaitPointerEvent()
                                                    } while (ev.changes.any { it.pressed })
                                                    curStartVoiceCapture()
                                                    return@awaitEachGesture
                                                }

                                                val pressMs = System.currentTimeMillis()
                                                val startX = down.position.x
                                                val startY = down.position.y
                                                down.consume()
                                                var cancelledBySlide = false
                                                var lockedBySlide = false
                                                micSlideDragPx = 0f
                                                micSlideDragYPx = 0f

                                                while (true) {
                                                    if (!com.darkboyjyoti.opencode.data.VoiceInputManager.isRecording.value ||
                                                        com.darkboyjyoti.opencode.data.VoiceInputManager.maxDurationReached.value
                                                    ) {
                                                        lockedBySlide = true
                                                        break
                                                    }
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == down.id }
                                                        ?: event.changes.firstOrNull()
                                                    if (change == null || !change.pressed) {
                                                        change?.consume()
                                                        break
                                                    }
                                                    change.consume()
                                                    val dx = change.position.x - startX
                                                    val dy = change.position.y - startY
                                                    micSlideDragPx = dx.coerceAtMost(0f)
                                                    micSlideDragYPx = dy.coerceAtMost(0f)
                                                    if (dx < -cancelThresholdPx) {
                                                        cancelledBySlide = true
                                                        com.darkboyjyoti.opencode.data.VoiceInputManager.cancelRecording()
                                                        micSlideDragPx = 0f
                                                        micSlideDragYPx = 0f
                                                        vm.showToast("Recording cancelled")
                                                        break
                                                    } else if (dy < -lockThresholdPx && dx > -cancelThresholdPx * 0.5f) {
                                                        lockedBySlide = true
                                                        voiceRecordingLocked = true
                                                        micSlideDragPx = 0f
                                                        micSlideDragYPx = 0f
                                                        micHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        break
                                                    }
                                                }

                                                micSlideDragPx = 0f
                                                micSlideDragYPx = 0f
                                                if (!cancelledBySlide && !lockedBySlide && !curVoiceLocked) {
                                                    val heldMs = System.currentTimeMillis() - pressMs
                                                    if (heldMs < 350L) {
                                                        com.darkboyjyoti.opencode.data.VoiceInputManager.cancelRecording()
                                                        vm.showToast("Hold mic to record, slide up to lock, left to cancel")
                                                    } else {
                                                        curFinishRecording(true)
                                                    }
                                                }
                                            }
                                        },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (groqTranscribing) {
                                            ClaudeWaveDots(
                                                color = colors.primary,
                                                dotSize = 3.5.dp,
                                                spacing = 2.dp,
                                                travelDistance = 2.dp,
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (activeMic) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                                contentDescription = if (activeMic) "Stop voice input" else "Hold or tap to speak",
                                                tint = if (activeMic) Color.White else colors.onSurface,
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            val canSend = (inputText.isNotBlank() || state.pendingAttachments.isNotEmpty()) &&
                                state.connection == ConnectionState.CONNECTED
                            val sendHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current

                            if (state.isCurrentSessionBusy) {
                                AnimatedStopButton(onClick = { vm.interruptCurrentSession() })
                            } else {
                                Surface(
                                    onClick = {
                                        if (isVoiceListening) voiceController.stop()
                                        sendHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val toSend = textFieldState.text.toString()
                                        textFieldState.setTextAndPlaceCursorAtEnd("")
                                        voiceBaseText = ""
                                        keyboardController?.hide()
                                        focusManager.clearFocus()
                                        vm.submitInput(toSend)
                                    },
                                    enabled = canSend,
                                    color = if (canSend) colors.secondary else colors.secondaryContainer,
                                    shape = CircleShape,
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.ArrowUpward,
                                            contentDescription = "Send",
                                            tint = if (canSend) colors.onSecondary else colors.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // Compact Session Context & Percentage strip right below the Model row
                        val latestContextMsg = remember(state.messages) {
                            state.messages.lastOrNull { it.type == "assistant" && it.totalTokens > 0 }
                        }
                        val usedContextTokens = latestContextMsg?.totalTokens ?: 0
                        val contextLimit = state.activeContextLimit.coerceAtLeast(1)
                        val contextPctFloat = if (usedContextTokens > 0) {
                            (usedContextTokens.toFloat() / contextLimit.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        val contextPctInt = (contextPctFloat * 100f).toInt()
                        val animatedContextFraction by animateFloatAsState(
                            targetValue = contextPctFloat.coerceAtLeast(0.02f),
                            animationSpec = tween(250),
                            label = "composerContextBar",
                        )
                        val contextBarColor = when {
                            contextPctInt >= 85 -> CoralError
                            contextPctInt >= 70 -> AmberWarn
                            else -> colors.primary
                        }
                        AnimatedVisibility(
                            visible = state.connection == ConnectionState.CONNECTED && usedContextTokens > 0,
                            enter = fadeIn(tween(150)) + expandVertically(tween(180)),
                            exit = fadeOut(tween(120)) + shrinkVertically(tween(150)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showContextInfoDialog = true }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Context",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant.copy(alpha = 0.78f),
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(3.5.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(colors.outline.copy(alpha = 0.28f)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(animatedContextFraction)
                                            .height(3.5.dp)
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(contextBarColor),
                                    )
                                }
                                Text(
                                    text = "${formatTokenCount(usedContextTokens)} / ${formatTokenCount(contextLimit)} · $contextPctInt%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (contextPctInt >= 70) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (contextPctInt >= 70) contextBarColor else colors.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    }

    if (state.showChatFilesModal) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { vm.closeChatFilesModal() },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                dismissOnClickOutside = true,
            ),
        ) {
            ConfigureEdgeToEdgeDialogWindow()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { vm.closeChatFilesModal() },
                    )
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surface,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxWidth(0.95f)
                        .fillMaxHeight(0.86f)
                        .border(1.dp, colors.outline, RoundedCornerShape(24.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    FolderPickerScreen(
                        state = state,
                        vm = vm,
                        isModal = true,
                        onDismissModal = { vm.closeChatFilesModal() },
                        onAttachFileToChat = { relPath ->
                            val token = if (relPath.contains(" ")) "@\"$relPath\" " else "@$relPath "
                            val cur = textFieldState.text.toString()
                            val sep = if (cur.isNotEmpty() && !cur.endsWith(" ") && !cur.endsWith("\n")) " " else ""
                            textFieldState.setTextAndPlaceCursorAtEnd(cur + sep + token)
                            vm.closeChatFilesModal()
                        },
                    )
                }
            }
        }
    }

    if (showContextInfoDialog) {
        val latestContextMsg = state.messages.lastOrNull { it.type == "assistant" && it.totalTokens > 0 }
        val usedTokens = latestContextMsg?.totalTokens ?: 0
        val ctxLimit = state.activeContextLimit.coerceAtLeast(1)
        val pctFloat = if (usedTokens > 0) (usedTokens.toFloat() / ctxLimit.toFloat()).coerceIn(0f, 1f) else 0f
        val pctInt = (pctFloat * 100f).toInt()
        val remainingTokens = (ctxLimit - usedTokens).coerceAtLeast(0)
        val barColor = when {
            pctInt >= 85 -> CoralError
            pctInt >= 70 -> AmberWarn
            else -> colors.primary
        }
        val canCompact = state.currentSession != null && !state.isCurrentSessionBusy
        AlertDialog(
            modifier = Modifier.border(1.dp, colors.outline, RoundedCornerShape(22.dp)),
            onDismissRequest = { showContextInfoDialog = false },
            containerColor = colors.surfaceVariant,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = "Session Context",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    InfoMetricRow("Model", state.resolvedModelLabel)
                    InfoMetricRow("Used", "${formatTokenCount(usedTokens)} tokens")
                    InfoMetricRow("Limit", "${formatTokenCount(ctxLimit)} tokens")
                    InfoMetricRow("Remaining", "${formatTokenCount(remainingTokens)} tokens")
                    Spacer(Modifier.height(2.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Usage", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                            Text(
                                text = "$pctInt%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = barColor,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.background),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(pctFloat.coerceAtLeast(0.02f))
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(barColor),
                            )
                        }
                    }
                    if (pctInt >= 70) {
                        Text(
                            text = "Context is getting full. Compacting summarizes earlier turns to free up space.",
                            style = MaterialTheme.typography.labelSmall,
                            color = barColor,
                        )
                    }
                }
            },
            confirmButton = {
                if (canCompact) {
                    Button(
                        onClick = {
                            showContextInfoDialog = false
                            vm.submitInput("/compact")
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary,
                        ),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Compact")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showContextInfoDialog = false }) {
                    Text("Close")
                }
            },
        )
    }

    // Onboarding wizard is hosted full-screen in MainActivity

    if (showCameraOnboarding) {
        AlertDialog(
            onDismissRequest = { showCameraOnboarding = false },
            containerColor = colors.surfaceVariant,
            icon = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colors.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoCamera,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            },
            title = {
                Text(
                    text = if (cameraDeniedPermanently) "Camera Access Required" else "Allow Camera Access",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                )
            },
            text = {
                Text(
                    text = if (cameraDeniedPermanently) {
                        "Camera permission was disabled in system settings. Enable Camera under App Settings to capture photos directly into chat."
                    } else {
                        "Capture photos of whiteboards, screens, code errors, or notes directly into your OpenCode chat."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (cameraDeniedPermanently) {
                            showCameraOnboarding = false
                            val intent = android.content.Intent(
                                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.fromParts("package", context.packageName, null),
                            )
                            runCatching { context.startActivity(intent) }
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                ) {
                    Text(if (cameraDeniedPermanently) "Open Settings" else "Allow Camera")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCameraOnboarding = false }) {
                    Text("Not Now")
                }
            },
        )
    }

    if (showFileDialog) {
        var pathInput by remember { mutableStateOf("") }
        AlertDialog(
            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(28.dp)),
            onDismissRequest = { showFileDialog = false },
            containerColor = colors.surfaceVariant,
            title = { Text("Attach File Path") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pathInput,
                        onValueChange = {
                            pathInput = it
                            vm.searchProjectFiles(it)
                        },
                        label = { Text("Relative or absolute path") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                    if (state.fileSearchResults.isNotEmpty()) {
                        LazyColumn(modifier = Modifier.heightIn(max = 180.dp)) {
                            items(state.fileSearchResults.take(8)) { entry ->
                                Text(
                                    text = entry.path.ifBlank { entry.name },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.primary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            vm.attachFilePath(entry.path.ifBlank { entry.name })
                                            showFileDialog = false
                                        }
                                        .padding(vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.attachFilePath(pathInput)
                    showFileDialog = false
                }) { Text("Attach") }
            },
            dismissButton = { TextButton(onClick = { showFileDialog = false }) { Text("Cancel") } },
        )
    }

    if (state.btwModal.visible) {
        BtwSideQuestionModal(
            btwState = state.btwModal,
            onAsk = { q -> vm.askBtwQuestion(q) },
            onAskAnother = { vm.resetBtwToInput() },
            onDismiss = { vm.dismissBtwModal() },
        )
    }
}

@Composable
private fun BtwSideQuestionModal(
    btwState: com.darkboyjyoti.opencode.ui.BtwModalState,
    onAsk: (String) -> Unit,
    onAskAnother: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var draftQuestion by remember(btwState.question, btwState.visible) {
        mutableStateOf(if (btwState.question.isBlank()) "" else btwState.question)
    }
    val hasSubmitted = btwState.question.isNotBlank() && (btwState.isLoading || btwState.answer.isNotBlank() || btwState.error != null)

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = !btwState.isLoading,
        ),
    ) {
        ConfigureEdgeToEdgeDialogWindow()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (!btwState.isLoading) onDismiss() },
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(22.dp),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .heightIn(max = 560.dp)
                    .border(1.dp, colors.outline, RoundedCornerShape(22.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Header: /btw badge + Side Question + Close
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.primary.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "/btw",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Column {
                                Text(
                                    text = "Side Question",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Uses current context · not saved to chat",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    if (!hasSubmitted) {
                        val btwFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
                        val btwKeyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                        LaunchedEffect(Unit) {
                            kotlinx.coroutines.delay(80)
                            runCatching { btwFocusRequester.requestFocus() }
                            btwKeyboard?.show()
                        }
                        OutlinedTextField(
                            value = draftQuestion,
                            onValueChange = { draftQuestion = it },
                            placeholder = {
                                Text(
                                    "Ask a quick side question...",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            },
                            singleLine = false,
                            minLines = 2,
                            maxLines = 5,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(btwFocusRequester),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = onDismiss) {
                                Text("Cancel")
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = { onAsk(draftQuestion) },
                                enabled = draftQuestion.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Ask")
                            }
                        }
                    } else {
                        // Submitted question subtitle card
                        Surface(
                            color = colors.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = btwState.question,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurface,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }

                        // Answer / Loading / Error body
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(min = 96.dp, max = 340.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            when {
                                btwState.isLoading -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 24.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        ClaudeWaveDots(
                                            color = colors.primary,
                                            dotSize = 5.dp,
                                            spacing = 3.dp,
                                            travelDistance = 3.dp,
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = "Answering side question...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                }
                                btwState.error != null -> {
                                    Surface(
                                        color = CoralError.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = btwState.error,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CoralError,
                                            modifier = Modifier.padding(12.dp),
                                        )
                                    }
                                }
                                else -> {
                                    MarkdownText(
                                        markdown = btwState.answer,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }

                        // Footer actions
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (btwState.answer.isNotBlank() && !btwState.isLoading) {
                                TextButton(
                                    onClick = {
                                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(btwState.answer))
                                        android.widget.Toast.makeText(context, "Copied /btw answer", android.widget.Toast.LENGTH_SHORT).show()
                                    },
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy")
                                }
                            } else {
                                Spacer(Modifier.width(1.dp))
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (btwState.error != null) {
                                    TextButton(onClick = { onAsk(btwState.question) }) {
                                        Text("Retry")
                                    }
                                } else if (!btwState.isLoading) {
                                    TextButton(onClick = onAskAnother) {
                                        Text("Ask another")
                                    }
                                }
                                Button(
                                    onClick = onDismiss,
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text(if (btwState.isLoading) "Cancel" else "Done")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ClaudeWaveDots(
    color: Color = MaterialTheme.colorScheme.primary,
    dotSize: Dp = 4.5.dp,
    spacing: Dp = 3.dp,
    travelDistance: Dp = 3.dp,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "claude_wave_dots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "claude_wave_phase",
    )
    val travelPx = with(LocalDensity.current) { travelDistance.toPx() }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing),
    ) {
        for (i in 0 until 3) {
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .graphicsLayer {
                        val offset = i * 0.18f
                        var t = phase - offset
                        if (t < 0f) t += 1f
                        // Active wave pulse occupies the first 58% of each cycle for a crisp Claude-like ripple
                        val wave = if (t < 0.58f) {
                            kotlin.math.sin((t / 0.58f) * kotlin.math.PI).toFloat()
                        } else {
                            0f
                        }
                        translationY = -travelPx * wave
                        val s = 0.86f + 0.18f * wave
                        scaleX = s
                        scaleY = s
                        alpha = 0.38f + 0.62f * wave
                    }
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

@Composable
private fun AnimatedStopButton(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        color = colors.secondaryContainer,
        shape = CircleShape,
        modifier = Modifier.size(38.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.Stop,
                contentDescription = "Stop",
                tint = colors.onSurface,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun TypingIndicatorRow(
    agent: String,
    modelId: String?,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(agentAccentColor(agent))
        )
        Text(
            text = agent,
            style = MaterialTheme.typography.labelSmall,
            color = agentAccentColor(agent),
            fontWeight = FontWeight.SemiBold,
        )
        modelId?.let {
            Text(
                text = "· $it",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        Spacer(Modifier.width(4.dp))
        ClaudeWaveDots(
            color = agentAccentColor(agent),
            dotSize = 4.dp,
            spacing = 2.5.dp,
            travelDistance = 2.5.dp,
        )
    }
}

@Composable
fun CircularChromeButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = colors.surfaceVariant,
        shape = CircleShape,
        shadowElevation = 1.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline),
        modifier = Modifier.size(42.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
fun ClaudeBottomNavBar(
    current: AppScreen,
    onNavigate: (AppScreen) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        data class NavTab(val screen: AppScreen, val icon: androidx.compose.ui.graphics.vector.ImageVector, val desc: String)
        val tabs = listOf(
            NavTab(AppScreen.CHAT, Icons.Rounded.ChatBubbleOutline, "Chat"),
            NavTab(AppScreen.MCPS, Icons.Rounded.Extension, "Connectors"),
            NavTab(AppScreen.SKILLS, Icons.Rounded.AutoAwesome, "Skills"),
            NavTab(AppScreen.TERMINAL, Icons.Rounded.Terminal, "Terminal"),
            NavTab(AppScreen.SETTINGS, Icons.Rounded.Settings, "Settings"),
        )
        tabs.forEach { tab ->
            val active = tab.screen == current
            val pillBg by androidx.compose.animation.animateColorAsState(
                targetValue = if (active) colors.secondaryContainer else Color.Transparent,
                animationSpec = tween(150, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                label = "nav_pill_bg",
            )
            val iconTint by androidx.compose.animation.animateColorAsState(
                targetValue = if (active) colors.onSurface else colors.onSurfaceVariant,
                animationSpec = tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                label = "nav_icon_tint",
            )
            val iconScale by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (active) 1.04f else 0.94f,
                animationSpec = androidx.compose.animation.core.spring(
                    dampingRatio = 0.72f,
                    stiffness = 480f,
                ),
                label = "nav_icon_scale",
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(pillBg)
                    .clickable { onNavigate(tab.screen) }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.desc,
                    tint = iconTint,
                    modifier = Modifier
                        .size(23.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                )
            }
        }
    }
}

@Composable
private fun rememberDecodedThumbnail(dataUri: String): ImageBitmap? {
    var bmp by remember(dataUri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(dataUri) {
        if (!dataUri.startsWith("data:image/")) {
            bmp = null
            return@LaunchedEffect
        }
        bmp = withContext(Dispatchers.IO) {
            runCatching {
                val b64 = dataUri.substringAfter("base64,", "")
                if (b64.isEmpty()) return@runCatching null
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, optsBounds)
                var sample = 1
                val maxDim = maxOf(optsBounds.outWidth, optsBounds.outHeight)
                while (maxDim / sample > 400) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
            }.getOrNull()
        }
    }
    return bmp
}

@Composable
private fun AttachmentPreviewTile(
    attachment: PromptAttachment,
    onRemove: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val thumb = rememberDecodedThumbnail(attachment.uri)

    if (thumb != null) {
        Box(modifier = Modifier.size(72.dp)) {
            Image(
                bitmap = thumb,
                contentDescription = attachment.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 4.dp, end = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
            )
            if (onRemove != null) {
                Surface(
                    color = colors.secondary,
                    shape = CircleShape,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onRemove),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove",
                            tint = colors.onSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    } else {
        Surface(
            color = colors.secondaryContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.border(1.dp, colors.outline, RoundedCornerShape(12.dp)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = when (attachment.kind) {
                        "image" -> Icons.Rounded.Image
                        "url" -> Icons.Rounded.Link
                        "text" -> Icons.Rounded.Description
                        else -> Icons.Rounded.AttachFile
                    },
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(15.dp),
                )
                Text(attachment.name, style = MaterialTheme.typography.labelSmall, color = colors.onSurface, maxLines = 1)
                if (onRemove != null) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Remove",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier
                            .size(15.dp)
                            .clickable(onClick = onRemove),
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineErrorBanner(
    text: String,
    onRetry: (() -> Unit)? = null,
) {
    Surface(
        color = CoralError.copy(alpha = 0.13f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CoralError.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.Error, null, tint = CoralError, modifier = Modifier.size(18.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = CoralError,
                modifier = Modifier.weight(1f),
            )
            if (onRetry != null) {
                Surface(
                    color = CoralError.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onRetry),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Retry",
                            tint = CoralError,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Retry",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = CoralError,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineWarningBanner(text: String) {
    Surface(
        color = AmberWarn.copy(alpha = 0.13f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, AmberWarn.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.Warning, null, tint = AmberWarn, modifier = Modifier.size(18.dp).padding(top = 1.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = AmberWarn,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * OpenCode v2 stores each agentic step (tool call / reasoning / text) as a separate
 * "assistant" message in the session history. Merging consecutive assistant messages
 * into a single unified turn lets all back-to-back thoughts & tools collapse cleanly
 * into ONE GroupedStepsAccordion while keeping any middle text visible in exact order!
 */
private fun mergeConsecutiveAssistantTurns(messages: List<ChatMessage>): List<ChatMessage> {
    if (messages.size <= 1) return messages
    val out = ArrayList<ChatMessage>(messages.size)
    var i = 0
    while (i < messages.size) {
        val first = messages[i]
        if (first.type != "assistant") {
            out.add(first)
            i++
            continue
        }
        var j = i + 1
        while (j < messages.size && messages[j].type == "assistant") {
            j++
        }
        if (j == i + 1) {
            out.add(first)
        } else {
            val group = messages.subList(i, j)
            val last = group.last()
            val mergedParts = group.flatMap { it.parts }
            val totalCost = group.sumOf { it.costUsd }
            val lastWithTokens = group.lastOrNull { it.totalTokens > 0 } ?: last
            val lastError = group.lastOrNull { !it.errorText.isNullOrBlank() }?.errorText
            val lastWarn = group.lastOrNull { !it.warningText.isNullOrBlank() }?.warningText
            val minCreated = group.mapNotNull { it.createdMs.takeIf { t -> t > 0L } }.minOrNull() ?: first.createdMs
            val maxCompleted = group.mapNotNull { it.completedMs.takeIf { t -> t > 0L } }.maxOrNull() ?: last.completedMs
            val firstTok = group.mapNotNull { it.firstTokenMs.takeIf { t -> t > 0L } }.minOrNull() ?: first.firstTokenMs
            out.add(
                last.copy(
                    id = first.id,
                    createdMs = minCreated,
                    completedMs = maxCompleted,
                    firstTokenMs = firstTok,
                    agent = last.agent ?: first.agent,
                    modelId = last.modelId ?: first.modelId,
                    parts = mergedParts,
                    errorText = lastError,
                    warningText = lastWarn,
                    isStreaming = group.any { it.isStreaming },
                    inputTokens = lastWithTokens.inputTokens,
                    outputTokens = lastWithTokens.outputTokens,
                    reasoningTokens = lastWithTokens.reasoningTokens,
                    cacheReadTokens = lastWithTokens.cacheReadTokens,
                    cacheWriteTokens = lastWithTokens.cacheWriteTokens,
                    costUsd = totalCost,
                )
            )
        }
        i = j
    }
    return out
}

private sealed interface TurnSegment {
    data class Steps(val steps: List<ChatPart>) : TurnSegment
    data class Text(val text: String) : TurnSegment
}

private fun buildTurnSegments(parts: List<ChatPart>, showReasoning: Boolean): List<TurnSegment> {
    if (parts.isEmpty()) return emptyList()
    val segments = mutableListOf<TurnSegment>()
    val pendingSteps = mutableListOf<ChatPart>()

    fun flushSteps() {
        if (pendingSteps.isNotEmpty()) {
            segments.add(TurnSegment.Steps(pendingSteps.toList()))
            pendingSteps.clear()
        }
    }

    for (part in parts) {
        when (part) {
            is ChatPart.Reasoning -> {
                if (showReasoning && part.text.isNotBlank()) {
                    pendingSteps.add(part)
                }
            }
            is ChatPart.ToolCall -> {
                pendingSteps.add(part)
            }
            is ChatPart.Text -> {
                if (part.text.isNotBlank()) {
                    flushSteps()
                    val prev = segments.lastOrNull()
                    if (prev is TurnSegment.Text) {
                        segments[segments.lastIndex] = TurnSegment.Text("${prev.text}\n\n${part.text}")
                    } else {
                        segments.add(TurnSegment.Text(part.text))
                    }
                }
            }
        }
    }
    flushSteps()
    return segments
}

private fun extractReasoningHeadline(raw: String): String? {
    val line = raw.lineSequence()
        .map { it.trim() }
        .map { it.removePrefix("#").removePrefix("#").removePrefix("#").trim() }
        .map { it.trim('*', '_', '`', '>', '-', ' ') }
        .firstOrNull { it.length >= 4 }
        ?: return null
    val firstSentence = line.split(Regex("(?<=[.!?])\\s+")).firstOrNull()?.trim().orEmpty().ifBlank { line }
    return if (firstSentence.length > 72) firstSentence.take(69).trimEnd() + "…" else firstSentence
}

private fun summarizeStepGroup(steps: List<ChatPart>): Pair<String, String?> {
    val tools = steps.filterIsInstance<ChatPart.ToolCall>()
    val runningTool = tools.lastOrNull { it.status == "running" || it.status == "streaming" }
    if (runningTool != null) {
        val preview = extractToolPreview(runningTool.name, runningTool.inputSummary)
        val title = if (!preview.isNullOrBlank()) "${runningTool.name} · $preview" else runningTool.name
        val stepBadge = if (tools.size > 1) "· step ${tools.size}" else null
        return title to stepBadge
    }
    val failedTools = tools.filter { it.status == "error" }
    if (failedTools.isNotEmpty()) {
        val lastFailed = failedTools.last()
        val preview = extractToolPreview(lastFailed.name, lastFailed.inputSummary)
        val title = if (!preview.isNullOrBlank()) "${lastFailed.name} failed · $preview" else "${lastFailed.name} failed"
        val badge = if (failedTools.size > 1) "· +${failedTools.size - 1} failed" else null
        return title to badge
    }
    val reasoningList = steps.filterIsInstance<ChatPart.Reasoning>()
    val headline = reasoningList.firstNotNullOfOrNull { extractReasoningHeadline(it.text) }
    if (headline != null) {
        val badge = when {
            tools.size == 1 -> "· ${tools.first().name}"
            tools.size > 1 -> "· ${tools.size} tools"
            else -> null
        }
        return headline to badge
    }
    if (tools.size == 1) {
        val t = tools.first()
        val preview = extractToolPreview(t.name, t.inputSummary)
        val title = if (!preview.isNullOrBlank()) "${t.name} · $preview" else t.name
        return title to null
    }
    if (tools.size > 1) {
        val first = tools.first()
        val preview = extractToolPreview(first.name, first.inputSummary)
        val title = if (!preview.isNullOrBlank()) "${first.name} · $preview" else first.name
        return title to "· +${tools.size - 1} more"
    }
    return (if (reasoningList.isNotEmpty()) "Thinking" else "Working") to null
}

@Composable
private fun InlineStepGroupRow(
    steps: List<ChatPart>,
    stateKey: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    expandedItemKey: String?,
    onToggleItem: (String) -> Unit,
    isTurnStreaming: Boolean = false,
    onOpenSubagentSession: ((String) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val tools = remember(steps) { steps.filterIsInstance<ChatPart.ToolCall>() }
    val hasReasoning = remember(steps) { steps.any { it is ChatPart.Reasoning } }
    val hasError = remember(tools) { tools.any { it.status == "error" } }
    val isRunning = remember(tools) { tools.any { it.status == "running" || it.status == "streaming" } }
    val isActiveLive = isRunning || isTurnStreaming
    val (summaryTitle, summaryBadge) = remember(steps) { summarizeStepGroup(steps) }

    val chevDeg by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "inline_step_chev",
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { onToggle() }
                .padding(vertical = 5.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                modifier = Modifier.width(18.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    isActiveLive -> {
                        ClaudeWaveDots(
                            color = colors.primary,
                            dotSize = 4.dp,
                            spacing = 2.5.dp,
                            travelDistance = 2.5.dp,
                        )
                    }
                    hasError -> {
                        Icon(
                            imageVector = Icons.Rounded.Error,
                            contentDescription = null,
                            tint = CoralError,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    !hasReasoning && tools.isNotEmpty() -> {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant.copy(alpha = 0.78f),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant.copy(alpha = 0.75f),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
            Text(
                text = summaryTitle,
                style = MaterialTheme.typography.bodySmall,
                color = when {
                    hasError -> CoralError
                    isActiveLive -> colors.primary
                    else -> colors.onSurfaceVariant.copy(alpha = 0.92f)
                },
                fontWeight = if (isActiveLive) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (!summaryBadge.isNullOrBlank()) {
                Text(
                    text = summaryBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 1,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = if (expanded) "Hide step" else "Show step",
                tint = colors.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier
                    .size(15.dp)
                    .rotate(chevDeg),
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(160, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                expandVertically(
                    expandFrom = Alignment.Top,
                    animationSpec = androidx.compose.animation.core.spring(
                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                    ),
                ),
            exit = fadeOut(tween(130, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                shrinkVertically(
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
                    .padding(top = 4.dp, bottom = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceVariant.copy(alpha = 0.52f))
                    .border(1.dp, colors.outline.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                steps.forEachIndexed { idx, step ->
                    val itemKey = "${stateKey}_item_$idx"
                    when (step) {
                        is ChatPart.Reasoning -> InlineReasoningContent(
                            text = step.text,
                            expanded = expandedItemKey == itemKey,
                            onToggle = { onToggleItem(itemKey) },
                        )
                        is ChatPart.ToolCall -> ToolCallCard(
                            tool = step,
                            expanded = expandedItemKey == itemKey,
                            onToggle = { onToggleItem(itemKey) },
                            onOpenSubagentSession = onOpenSubagentSession,
                        )
                        else -> Unit
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageItem(
    msg: ChatMessage,
    isThisSpeaking: Boolean = false,
    ttsLoading: Boolean = false,
    showReasoning: Boolean,
    contextLimit: Int = 200_000,
    models: List<com.darkboyjyoti.opencode.data.ModelInfo> = emptyList(),
    childSubagents: List<com.darkboyjyoti.opencode.data.SessionInfo> = emptyList(),
    onOpenSubagent: (com.darkboyjyoti.opencode.data.SessionInfo) -> Unit = {},
    expandedGroupKey: String? = null,
    onToggleGroup: (String) -> Unit = {},
    expandedStepItemKey: String? = null,
    onToggleStepItem: (String) -> Unit = {},
    onHeaderCollapsed: (() -> Unit)? = null,
    onRegenerate: (() -> Unit)? = null,
    onRetryError: (() -> Unit)? = null,
    onEditAndResend: ((String) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    when (msg.type) {
        "error" -> {
            InlineErrorBanner(
                text = msg.errorText ?: msg.text.ifBlank { "OpenCode error" },
                onRetry = onRetryError,
            )
        }
        "warning" -> {
            InlineWarningBanner(msg.warningText ?: msg.text.ifBlank { "OpenCode warning" })
        }
        "system" -> {
            Surface(
                color = colors.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Info, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(17.dp).padding(top = 1.dp))
                    Text(
                        text = msg.warningText?.takeIf { it.isNotBlank() } ?: msg.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
        "compaction" -> {
            if (!msg.errorText.isNullOrBlank()) {
                InlineErrorBanner("Compaction failed: ${msg.errorText}")
            } else {
                var expanded by remember(msg.id) { mutableStateOf(false) }
                val summary = msg.warningText.orEmpty()
                val hasSummary = summary.isNotBlank()
                val chevDeg by animateFloatAsState(if (expanded) 90f else 0f, tween(160), label = "compact_chev")
                Surface(
                    color = AmberWarn.copy(alpha = 0.11f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, AmberWarn.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .then(if (hasSummary) Modifier.clickable { expanded = !expanded } else Modifier),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Warning, null, tint = AmberWarn, modifier = Modifier.size(16.dp))
                            Text(
                                text = msg.text.ifBlank { "Context compacted" },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = AmberWarn,
                                modifier = Modifier.weight(1f),
                            )
                            if (hasSummary) {
                                Text(
                                    text = if (expanded) "Hide" else "Summary",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberWarn.copy(alpha = 0.85f),
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = if (expanded) "Collapse" else "Expand",
                                    tint = AmberWarn,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .rotate(chevDeg),
                                )
                            }
                        }
                        AnimatedVisibility(
                            visible = expanded && hasSummary,
                            enter = fadeIn(tween(140)) + expandVertically(tween(180)),
                            exit = fadeOut(tween(100)) + shrinkVertically(tween(150)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                            ) {
                                HorizontalDivider(color = AmberWarn.copy(alpha = 0.25f))
                                Spacer(Modifier.height(8.dp))
                                MarkdownText(markdown = summary)
                            }
                        }
                    }
                }
            }
        }
        "user" -> {
            val trimmedUserText = msg.text.trim()
            val isInternalBgResult = trimmedUserText.startsWith("<background-result")
            val isServerRestartResume = trimmedUserText.startsWith("The server restarted while you were working")
            if (isInternalBgResult || isServerRestartResume) {
                val matchedSubagent = if (isInternalBgResult && childSubagents.isNotEmpty()) {
                    val attrId = Regex("""(?:session_id|sessionId|id)="([^"]+)"""").find(trimmedUserText)?.groupValues?.getOrNull(1)
                    val sesId = Regex("""\bses_[A-Za-z0-9_-]+""").find(trimmedUserText)?.value
                    childSubagents.firstOrNull { sub ->
                        (!attrId.isNullOrBlank() && sub.id == attrId) ||
                            (!sesId.isNullOrBlank() && sub.id == sesId)
                    } ?: childSubagents.firstOrNull { sub ->
                        val t = sub.title?.trim().orEmpty()
                        t.length >= 3 && trimmedUserText.contains(t, ignoreCase = true)
                    } ?: childSubagents.minByOrNull { sub ->
                        val ts = sub.time.updated.takeIf { it > 0L } ?: sub.time.created
                        kotlin.math.abs(ts - msg.createdMs)
                    }
                } else null

                val pillLabel = if (isInternalBgResult) {
                    val kind = Regex("""kind="([^"]+)"""").find(trimmedUserText)?.groupValues?.getOrNull(1)
                        ?.replaceFirstChar { it.uppercase() } ?: "Background task"
                    val stateTag = Regex("""state="([^"]+)"""").find(trimmedUserText)?.groupValues?.getOrNull(1) ?: "completed"
                    val subTitle = matchedSubagent?.title?.trim()?.takeIf { it.isNotBlank() }
                    if (subTitle != null) "$subTitle · $stateTag" else "$kind · $stateTag"
                } else {
                    "Server restarted · resumed"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Surface(
                        color = colors.surfaceVariant.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .border(
                                1.dp,
                                if (matchedSubagent != null) colors.primary.copy(alpha = 0.35f) else colors.outline.copy(alpha = 0.6f),
                                RoundedCornerShape(999.dp),
                            )
                            .clip(RoundedCornerShape(999.dp))
                            .then(
                                if (matchedSubagent != null) {
                                    Modifier.clickable { onOpenSubagent(matchedSubagent) }
                                } else {
                                    Modifier
                                }
                            ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = if (matchedSubagent != null) Icons.Rounded.AutoAwesome else Icons.Rounded.Info,
                                contentDescription = null,
                                tint = if (matchedSubagent != null) VioletSkill else colors.onSurfaceVariant,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = pillLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (matchedSubagent != null) colors.onSurface else colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (matchedSubagent != null) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Open subagent",
                                    tint = colors.primary,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
                return
            }

            val clipboard = LocalClipboardManager.current
            val cleanUserText = msg.text
            val isLong = remember(cleanUserText) {
                cleanUserText.length > 220 || cleanUserText.count { it == '\n' } >= 4
            }
            var expanded by remember(msg.id) { mutableStateOf(false) }
            var showContextMenu by remember(msg.id) { mutableStateOf(false) }
            var showSelectTextDialog by remember(msg.id) { mutableStateOf(false) }
            val formattedTime = remember(msg.createdMs) {
                if (msg.createdMs > 0L) {
                    runCatching {
                        java.text.SimpleDateFormat("d MMM yyyy, h:mm a", java.util.Locale.getDefault())
                            .format(java.util.Date(msg.createdMs))
                    }.getOrNull()
                } else null
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (msg.attachments.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        msg.attachments.forEach { att ->
                            AttachmentPreviewTile(attachment = att, onRemove = null)
                        }
                    }
                }
                Box {
                    val userBubbleShape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp)
                    val bubbleHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                    val bubbleInteraction = remember { MutableInteractionSource() }
                    val bubblePressed by bubbleInteraction.collectIsPressedAsState()
                    val bubbleColor by animateColorAsState(
                        targetValue = if (bubblePressed) colors.secondaryContainer.copy(alpha = 0.72f) else colors.secondaryContainer,
                        animationSpec = tween(90),
                        label = "user_bubble_press_color",
                    )
                    val bubbleArrowDeg by animateFloatAsState(
                        targetValue = if (expanded) 180f else 0f,
                        animationSpec = tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                        label = "user_bubble_expand_chev",
                    )
                    Surface(
                        color = bubbleColor,
                        shape = userBubbleShape,
                        modifier = Modifier.widthIn(max = 310.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .animateContentSize(
                                    animationSpec = androidx.compose.animation.core.spring(
                                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                                        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                                    ),
                                )
                                .combinedClickable(
                                    interactionSource = bubbleInteraction,
                                    indication = null,
                                    onClick = { if (isLong) expanded = !expanded },
                                    onLongClick = {
                                        bubbleHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        showContextMenu = true
                                    },
                                )
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = cleanUserText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onSurface,
                                maxLines = if (isLong && !expanded) 4 else Int.MAX_VALUE,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (isLong) {
                                Row(
                                    modifier = Modifier.align(Alignment.End),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = if (expanded) "Collapse" else "Expand",
                                        tint = colors.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .rotate(bubbleArrowDeg),
                                    )
                                }
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = showContextMenu,
                        onDismissRequest = { showContextMenu = false },
                        shape = RoundedCornerShape(18.dp),
                        containerColor = colors.surfaceVariant,
                        modifier = Modifier.border(1.dp, colors.outline, RoundedCornerShape(18.dp)),
                    ) {
                        if (!formattedTime.isNullOrBlank()) {
                            Text(
                                text = formattedTime,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                            HorizontalDivider(color = colors.outline.copy(alpha = 0.6f))
                        }
                        DropdownMenuItem(
                            text = { Text("Copy message", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, tint = colors.onSurface, modifier = Modifier.size(19.dp)) },
                            onClick = {
                                showContextMenu = false
                                clipboard.setText(AnnotatedString(cleanUserText))
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Select text", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                            leadingIcon = { Icon(Icons.Rounded.SelectAll, null, tint = colors.onSurface, modifier = Modifier.size(19.dp)) },
                            onClick = {
                                showContextMenu = false
                                showSelectTextDialog = true
                            },
                        )
                        if (onEditAndResend != null && cleanUserText.isNotBlank()) {
                            DropdownMenuItem(
                                text = { Text("Edit & resend", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                                leadingIcon = { Icon(Icons.Rounded.EditNote, null, tint = colors.primary, modifier = Modifier.size(19.dp)) },
                                onClick = {
                                    showContextMenu = false
                                    onEditAndResend(cleanUserText)
                                },
                            )
                        }
                    }
                }
            }

            if (showSelectTextDialog) {
                AlertDialog(
                    modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp)),
                    onDismissRequest = { showSelectTextDialog = false },
                    containerColor = colors.surfaceVariant,
                    shape = RoundedCornerShape(22.dp),
                    title = { Text("Select Text", style = MaterialTheme.typography.titleMedium, color = colors.onSurface) },
                    text = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            SelectionContainer {
                                Text(
                                    text = cleanUserText,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.onSurface,
                                )
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                clipboard.setText(AnnotatedString(cleanUserText))
                                showSelectTextDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.secondary,
                                contentColor = colors.onSecondary,
                            ),
                            shape = RoundedCornerShape(18.dp),
                        ) { Text("Copy All") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showSelectTextDialog = false }) { Text("Close") }
                    },
                )
            }
        }
        "shell" -> {
            Surface(
                color = colors.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Terminal, null, tint = EmeraldOk, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("$ ${msg.shellCommand.orEmpty()}", style = MaterialTheme.typography.labelMedium, color = EmeraldOk)
                    }
                    if (!msg.shellOutput.isNullOrBlank()) {
                        Text(
                            text = msg.shellOutput.take(1500),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        "skill" -> {
            Surface(
                color = colors.primaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Skill: ${msg.skillName ?: "active"}", style = MaterialTheme.typography.labelMedium, color = colors.onPrimaryContainer)
                }
            }
        }
        else -> {
            var showTurnInfo by remember(msg.id) { mutableStateOf(false) }
            val matchedModel = remember(msg.modelId, models) {
                val mid = msg.modelId ?: return@remember null
                models.find { it.id == mid || it.modelID == mid }
            }
            val displayModelName = matchedModel?.name?.ifBlank { msg.modelId } ?: msg.modelId
            val effectiveContextLimit = matchedModel?.contextLimit?.takeIf { it > 0 } ?: contextLimit

            // Build chronological segments so multi-step turns dynamically interleave steps & text
            // (Claude-style), while simple single-step turns stay in ONE compact unified header.
            val segments = remember(msg.parts, showReasoning) {
                buildTurnSegments(msg.parts, showReasoning)
            }
            val isDeepInterleaved = remember(segments) {
                var seenText = false
                var stepGroups = 0
                var stepsAfterText = false
                for (seg in segments) {
                    when (seg) {
                        is TurnSegment.Steps -> {
                            stepGroups++
                            if (seenText) stepsAfterText = true
                        }
                        is TurnSegment.Text -> seenText = true
                    }
                }
                stepGroups >= 2 || stepsAfterText
            }
            val allSteps = remember(msg.parts, showReasoning) {
                msg.parts.filter { part ->
                    (part is ChatPart.Reasoning && showReasoning && part.text.isNotBlank()) ||
                        part is ChatPart.ToolCall
                }
            }
            val textParts = remember(msg.parts) {
                msg.parts.filterIsInstance<ChatPart.Text>().filter { it.text.isNotBlank() }
            }
            val hasSteps = allSteps.isNotEmpty()
            val hasHeaderSteps = hasSteps && !isDeepInterleaved
            val hasNormalTextReply = textParts.isNotEmpty()
            val failedTools = remember(allSteps) {
                allSteps.filterIsInstance<ChatPart.ToolCall>().filter { it.status == "error" }
            }
            val failedToolLabel = remember(failedTools) {
                if (failedTools.isEmpty()) null
                else {
                    val last = failedTools.last()
                    if (failedTools.size == 1) "${last.name} failed"
                    else "${last.name} failed (+${failedTools.size - 1})"
                }
            }
            val stepsHasError = failedTools.isNotEmpty()
            val stepsHasRunningTool = allSteps.filterIsInstance<ChatPart.ToolCall>().any { it.status == "running" || it.status == "streaming" }
            val stepsStateKey = msg.id
            // Auto-expand disabled + single-open accordion across the chat
            val headerGroupKey = "${stepsStateKey}_header"
            val headerStepsExpanded = expandedGroupKey == headerGroupKey
            val headerChevDeg by animateFloatAsState(
                targetValue = if (headerStepsExpanded) 90f else 0f,
                animationSpec = tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                label = "header_steps_chev",
            )
            val liveActivityLabel = remember(allSteps, msg.isStreaming, hasNormalTextReply) {
                val toolCalls = allSteps.filterIsInstance<ChatPart.ToolCall>()
                val runningTool = toolCalls.lastOrNull { it.status == "running" || it.status == "streaming" }
                when {
                    runningTool != null -> {
                        val preview = extractToolPreview(runningTool.name, runningTool.inputSummary)
                        if (!preview.isNullOrBlank()) "${runningTool.name} · $preview" else runningTool.name
                    }
                    msg.isStreaming && !hasNormalTextReply && allSteps.any { it is ChatPart.Reasoning } -> "Thinking"
                    else -> null
                }
            }
            val stepsCountLabel = remember(allSteps) {
                if (allSteps.isEmpty()) null
                else {
                    val thoughtCount = allSteps.count { it is ChatPart.Reasoning }
                    val toolCalls = allSteps.filterIsInstance<ChatPart.ToolCall>()
                    buildList {
                        if (thoughtCount > 0) add("$thoughtCount thought${if (thoughtCount == 1) "" else "s"}")
                        if (toolCalls.isNotEmpty()) add("${toolCalls.size} tool${if (toolCalls.size == 1) "" else "s"}")
                    }.joinToString(", ").ifBlank { "Steps" }
                }
            }
            val isWorking = msg.isStreaming || stepsHasRunningTool
            val hasActiveInlineStep = isDeepInterleaved && stepsHasRunningTool
            val showHeaderWave = isWorking && !hasActiveInlineStep
            val rightStatusText = remember(liveActivityLabel, failedToolLabel, stepsCountLabel, isDeepInterleaved, hasActiveInlineStep) {
                when {
                    !hasActiveInlineStep && liveActivityLabel != null -> "($liveActivityLabel)"
                    !isDeepInterleaved && failedToolLabel != null -> "· $failedToolLabel"
                    !isDeepInterleaved && stepsCountLabel != null -> "· $stepsCountLabel"
                    else -> null
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .then(
                            if (hasHeaderSteps) {
                                Modifier.clickable {
                                    val nextExpanded = !headerStepsExpanded
                                    onToggleGroup(headerGroupKey)
                                    if (!nextExpanded) {
                                        onHeaderCollapsed?.invoke()
                                    }
                                }
                            } else {
                                Modifier
                            }
                        )
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(agentAccentColor(msg.agent))
                    )
                    Text(
                        text = msg.agent ?: "opencode",
                        style = MaterialTheme.typography.labelSmall,
                        color = agentAccentColor(msg.agent),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    displayModelName?.let {
                        Text(
                            text = "· $it",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    androidx.compose.animation.AnimatedContent(
                        targetState = rightStatusText,
                        transitionSpec = {
                            (fadeIn(tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                                androidx.compose.animation.slideInVertically(tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { it / 3 }) togetherWith
                                (fadeOut(tween(130, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                                    androidx.compose.animation.slideOutVertically(tween(160, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { -it / 3 })
                        },
                        label = "header_activity_anim",
                    ) { statusTxt ->
                        if (statusTxt != null) {
                            Text(
                                text = statusTxt,
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    stepsHasError -> CoralError
                                    statusTxt.startsWith("(") -> colors.primary
                                    else -> colors.onSurfaceVariant.copy(alpha = 0.9f)
                                },
                                fontWeight = if (statusTxt.startsWith("(")) FontWeight.Medium else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 165.dp),
                            )
                        }
                    }
                    if (showHeaderWave) {
                        Spacer(Modifier.width(3.dp))
                        ClaudeWaveDots(
                            color = colors.primary,
                            dotSize = 4.dp,
                            spacing = 2.5.dp,
                            travelDistance = 2.5.dp,
                        )
                    }
                    if (hasHeaderSteps) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = if (headerStepsExpanded) "Hide steps" else "Show steps",
                            tint = colors.onSurfaceVariant.copy(alpha = 0.85f),
                            modifier = Modifier
                                .size(16.dp)
                                .rotate(headerChevDeg),
                        )
                    }
                }

                if (isDeepInterleaved) {
                    segments.forEachIndexed { segIdx, seg ->
                        Spacer(Modifier.height(if (segIdx == 0) 6.dp else 10.dp))
                        when (seg) {
                            is TurnSegment.Steps -> {
                                val segKey = "${msg.id}_seg_$segIdx"
                                InlineStepGroupRow(
                                    steps = seg.steps,
                                    stateKey = segKey,
                                    expanded = expandedGroupKey == segKey,
                                    onToggle = { onToggleGroup(segKey) },
                                    expandedItemKey = expandedStepItemKey,
                                    onToggleItem = onToggleStepItem,
                                )
                            }
                            is TurnSegment.Text -> MarkdownText(markdown = seg.text)
                        }
                    }
                } else {
                    if (hasHeaderSteps) {
                        AnimatedVisibility(
                            visible = headerStepsExpanded,
                            enter = fadeIn(tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                                expandVertically(
                                    expandFrom = Alignment.Top,
                                    animationSpec = androidx.compose.animation.core.spring(
                                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                                        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                                    ),
                                ),
                            exit = fadeOut(tween(140, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                                shrinkVertically(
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
                                    .padding(top = 6.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.surfaceVariant.copy(alpha = 0.52f))
                                    .border(1.dp, colors.outline.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                allSteps.forEachIndexed { idx, step ->
                                    val itemKey = "${headerGroupKey}_item_$idx"
                                    when (step) {
                                        is ChatPart.Reasoning -> InlineReasoningContent(
                                            text = step.text,
                                            expanded = expandedStepItemKey == itemKey,
                                            onToggle = { onToggleStepItem(itemKey) },
                                        )
                                        is ChatPart.ToolCall -> ToolCallCard(
                                            tool = step,
                                            expanded = expandedStepItemKey == itemKey,
                                            onToggle = { onToggleStepItem(itemKey) },
                                        )
                                        else -> Unit
                                    }
                                }
                            }
                        }
                    }

                    textParts.forEach { part ->
                        Spacer(Modifier.height(8.dp))
                        MarkdownText(markdown = part.text)
                    }
                }

                if (!msg.warningText.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    InlineWarningBanner(msg.warningText)
                }
                if (!msg.errorText.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    InlineErrorBanner(msg.errorText)
                }

                val speakableText = remember(textParts) {
                    textParts.joinToString("\n\n") { it.text }.trim()
                }

                // OpenCode-style compact turn footer with duration, tok/s, context %, 1-tap Copy, Regenerate, Info, and Speak
                if (!msg.isStreaming && (speakableText.isNotBlank() || msg.totalTokens > 0 || msg.durationSec != null || msg.parts.any { it !is ChatPart.Text })) {
                    Spacer(Modifier.height(6.dp))
                    val ctx = LocalContext.current
                    val footerClipboard = LocalClipboardManager.current
                    val footerHaptic = LocalHapticFeedback.current
                    var copiedReply by remember(msg.id) { mutableStateOf(false) }
                    LaunchedEffect(copiedReply) {
                        if (copiedReply) {
                            delay(1500)
                            copiedReply = false
                        }
                    }

                    val statsText = remember(msg) {
                        buildList {
                            msg.durationSec?.let { add(String.format("%.1fs", it)) }
                            msg.tokensPerSec?.let { add(String.format("%.1f tok/s", it)) }
                        }.joinToString(" · ")
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (statsText.isNotBlank()) {
                            Text(
                                text = statsText,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .padding(end = 4.dp),
                            )
                        }
                        if (speakableText.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        footerClipboard.setText(AnnotatedString(speakableText))
                                        footerHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        copiedReply = true
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (copiedReply) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = if (copiedReply) "Copied" else "Copy reply",
                                    tint = if (copiedReply) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.82f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        if (onRegenerate != null) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        footerHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onRegenerate()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Regenerate reply",
                                    tint = colors.onSurfaceVariant.copy(alpha = 0.82f),
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                        if (msg.totalTokens > 0 || msg.durationSec != null || msg.parts.any { it !is ChatPart.Text }) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable { showTurnInfo = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = "Turn & context details",
                                    tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        if (speakableText.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        com.darkboyjyoti.opencode.data.EdgeTtsManager.toggleSpeakMessage(
                                            ctx,
                                            msg.id,
                                            speakableText,
                                        )
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                when {
                                    isThisSpeaking && ttsLoading -> {
                                        ClaudeWaveDots(
                                            color = colors.primary,
                                            dotSize = 3.5.dp,
                                            spacing = 2.dp,
                                            travelDistance = 2.dp,
                                        )
                                    }
                                    isThisSpeaking -> {
                                        Icon(
                                            imageVector = Icons.Rounded.StopCircle,
                                            contentDescription = "Stop speaking",
                                            tint = colors.primary,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                    else -> {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                            contentDescription = "Listen to message",
                                            tint = colors.onSurfaceVariant.copy(alpha = 0.85f),
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showTurnInfo) {
                TurnInfoDialog(
                    msg = msg,
                    modelName = displayModelName ?: "Unknown",
                    contextLimit = effectiveContextLimit,
                    onDismiss = { showTurnInfo = false },
                )
            }
        }
    }
}

private sealed interface ChatListRow {
    val key: String
    val contentType: String
    val topSpacingDp: Dp
    val userOrdinal: Int

    data class FullMessage(
        override val key: String,
        override val contentType: String,
        override val topSpacingDp: Dp,
        override val userOrdinal: Int,
        val msg: ChatMessage,
        val msgIndex: Int,
    ) : ChatListRow

    data class AssistantHeader(
        override val key: String,
        override val topSpacingDp: Dp,
        val msg: ChatMessage,
        val isDeepInterleaved: Boolean,
        val allSteps: List<ChatPart>,
        val hasNormalTextReply: Boolean,
    ) : ChatListRow {
        override val contentType: String = "assistant_header"
        override val userOrdinal: Int = -1
    }

    data class AssistantSteps(
        override val key: String,
        override val topSpacingDp: Dp,
        val segKey: String,
        val steps: List<ChatPart>,
        val isTurnStreaming: Boolean = false,
    ) : ChatListRow {
        override val contentType: String = "assistant_steps"
        override val userOrdinal: Int = -1
    }

    data class AssistantMdGroup(
        override val key: String,
        override val topSpacingDp: Dp,
        val blocks: List<com.darkboyjyoti.opencode.ui.components.MdBlock>,
        val isStreaming: Boolean,
    ) : ChatListRow {
        override val contentType: String = "assistant_md_group"
        override val userOrdinal: Int = -1
    }

    data class AssistantFooter(
        override val key: String,
        override val topSpacingDp: Dp,
        val msg: ChatMessage,
        val isLastMessage: Boolean,
        val msgIndex: Int,
    ) : ChatListRow {
        override val contentType: String = "assistant_footer"
        override val userOrdinal: Int = -1
    }
}

private const val MAX_BLOCKS_PER_SELECTION_GROUP = 16

private fun buildChatListRows(
    displayMessages: List<ChatMessage>,
    showReasoning: Boolean,
    assistantRowCache: MutableMap<String, Pair<List<ChatPart>, List<ChatListRow>>>? = null,
    stableKeyAliases: Map<String, String> = emptyMap(),
    activeSyntheticAsstKey: String? = null,
): List<ChatListRow> {
    val out = ArrayList<ChatListRow>(displayMessages.size * 3)
    val usedStableIds = HashSet<String>(displayMessages.size)
    val usedRowKeys = HashSet<String>(displayMessages.size * 4)
    fun claimRowKey(base: String): String {
        if (usedRowKeys.add(base)) return base
        var n = 2
        while (!usedRowKeys.add("${base}_$n")) n++
        return "${base}_$n"
    }
    var userOrd = 0
    displayMessages.forEachIndexed { msgIdx, msg ->
        val topPad = if (msgIdx == 0) 0.dp else CHAT_LIST_ITEM_SPACING
        if (msg.type != "assistant") {
            val ord = if (msg.type == "user") userOrd++ else -1
            val rawKey = if (msg.type == "user") {
                stableKeyAliases[msg.id] ?: "user_${msg.id}"
            } else {
                msg.id
            }
            out.add(
                ChatListRow.FullMessage(
                    key = claimRowKey(rawKey),
                    contentType = msg.type,
                    topSpacingDp = topPad,
                    userOrdinal = ord,
                    msg = msg,
                    msgIndex = msgIdx,
                )
            )
        } else {
            val rawStableId = when {
                msg.id == "active_assistant_turn" && !activeSyntheticAsstKey.isNullOrBlank() -> activeSyntheticAsstKey
                else -> stableKeyAliases[msg.id] ?: msg.id
            }
            val stableId = if (usedStableIds.add(rawStableId)) rawStableId else "${rawStableId}_dup_$msgIdx"
            val textParts = msg.parts.filterIsInstance<ChatPart.Text>().filter { it.text.isNotBlank() }
            val cached = if (!msg.isStreaming) assistantRowCache?.get(stableId) else null
            val bodyRows: List<ChatListRow> = if (cached != null && cached.first == msg.parts) {
                cached.second
            } else {
                val built = ArrayList<ChatListRow>(8)
                val segments = buildTurnSegments(msg.parts, showReasoning)
                // Unified segment layout: AssistantHeader is ALWAYS fixed-height and steps always
                // render as AssistantSteps rows, eliminating mid-turn layout flips and key swaps
                // whenever tools or shell commands run during a reply.
                val isDeepInterleaved = true
                val allSteps = msg.parts.filter { part ->
                    (part is ChatPart.Reasoning && showReasoning && part.text.isNotBlank()) ||
                        part is ChatPart.ToolCall
                }

                built.add(
                    ChatListRow.AssistantHeader(
                        key = "asst_hdr_$stableId",
                        topSpacingDp = CHAT_LIST_ITEM_SPACING,
                        msg = msg,
                        isDeepInterleaved = isDeepInterleaved,
                        allSteps = allSteps,
                        hasNormalTextReply = textParts.isNotEmpty(),
                    )
                )

                segments.forEachIndexed { segIdx, seg ->
                    val segTop = if (segIdx == 0) 6.dp else 10.dp
                    when (seg) {
                        is TurnSegment.Steps -> {
                            built.add(
                                ChatListRow.AssistantSteps(
                                    key = "asst_step_${stableId}_$segIdx",
                                    topSpacingDp = segTop,
                                    segKey = "${stableId}_seg_$segIdx",
                                    steps = seg.steps,
                                    isTurnStreaming = msg.isStreaming && segIdx == segments.lastIndex,
                                )
                            )
                        }
                        is TurnSegment.Text -> {
                            val blocks = com.darkboyjyoti.opencode.ui.components.parseMarkdownBlocksCached(
                                seg.text,
                                cacheWhole = !msg.isStreaming,
                            )
                            blocks.chunked(MAX_BLOCKS_PER_SELECTION_GROUP).forEachIndexed { gIdx, grp ->
                                built.add(
                                    ChatListRow.AssistantMdGroup(
                                        key = "asst_grp_${stableId}_${segIdx}_$gIdx",
                                        topSpacingDp = if (gIdx == 0) segTop else 10.dp,
                                        blocks = grp,
                                        isStreaming = msg.isStreaming,
                                    )
                                )
                            }
                        }
                    }
                }
                if (!msg.isStreaming && assistantRowCache != null) {
                    assistantRowCache[stableId] = msg.parts to built
                }
                built
            }

            if (msgIdx == 0 && bodyRows.isNotEmpty()) {
                val first = bodyRows[0]
                if (first is ChatListRow.AssistantHeader && first.topSpacingDp != 0.dp) {
                    out.add(first.copy(topSpacingDp = 0.dp))
                    for (i in 1 until bodyRows.size) out.add(bodyRows[i])
                } else {
                    out.addAll(bodyRows)
                }
            } else {
                out.addAll(bodyRows)
            }

            val hasFooter = !msg.warningText.isNullOrBlank() ||
                !msg.errorText.isNullOrBlank() ||
                (!msg.isStreaming && (textParts.isNotEmpty() || msg.totalTokens > 0 || msg.durationSec != null || msg.parts.any { it !is ChatPart.Text }))
            if (hasFooter) {
                out.add(
                    ChatListRow.AssistantFooter(
                        key = claimRowKey("asst_ftr_$stableId"),
                        topSpacingDp = 6.dp,
                        msg = msg,
                        isLastMessage = msgIdx == displayMessages.lastIndex,
                        msgIndex = msgIdx,
                    )
                )
            }
        }
    }
    // Final defensive deduplication pass for cached body rows
    val dedupSeen = HashSet<String>(out.size)
    for (i in out.indices) {
        val r = out[i]
        if (!dedupSeen.add(r.key)) {
            var n = 2
            var k = "${r.key}_$n"
            while (!dedupSeen.add(k)) {
                n++
                k = "${r.key}_$n"
            }
            out[i] = when (r) {
                is ChatListRow.FullMessage -> r.copy(key = k)
                is ChatListRow.AssistantHeader -> r.copy(key = k)
                is ChatListRow.AssistantSteps -> r.copy(key = k)
                is ChatListRow.AssistantMdGroup -> r.copy(key = k)
                is ChatListRow.AssistantFooter -> r.copy(key = k)
            }
        }
    }
    return out
}

@Composable
private fun AssistantMessageHeader(
    msg: ChatMessage,
    showReasoning: Boolean,
    models: List<com.darkboyjyoti.opencode.data.ModelInfo>,
    isDeepInterleaved: Boolean,
    allSteps: List<ChatPart>,
    hasNormalTextReply: Boolean,
    expandedGroupKey: String?,
    onToggleGroup: (String) -> Unit,
    expandedStepItemKey: String?,
    onToggleStepItem: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val matchedModel = remember(msg.modelId, models) {
        val mid = msg.modelId ?: return@remember null
        models.find { it.id == mid || it.modelID == mid }
    }
    val displayModelName = matchedModel?.name?.ifBlank { msg.modelId } ?: msg.modelId
    val hasHeaderSteps = allSteps.isNotEmpty() && !isDeepInterleaved
    val failedTools = remember(allSteps) {
        allSteps.filterIsInstance<ChatPart.ToolCall>().filter { it.status == "error" }
    }
    val failedToolLabel = remember(failedTools) {
        if (failedTools.isEmpty()) null
        else {
            val last = failedTools.last()
            if (failedTools.size == 1) "${last.name} failed"
            else "${last.name} failed (+${failedTools.size - 1})"
        }
    }
    val stepsHasError = failedTools.isNotEmpty()
    val stepsHasRunningTool = allSteps.filterIsInstance<ChatPart.ToolCall>().any { it.status == "running" || it.status == "streaming" }
    val headerGroupKey = "${msg.id}_header"
    val headerStepsExpanded = expandedGroupKey == headerGroupKey
    val headerChevDeg by animateFloatAsState(
        targetValue = if (headerStepsExpanded) 90f else 0f,
        animationSpec = tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "header_steps_chev_flat",
    )
    val liveActivityLabel = remember(allSteps, msg.isStreaming, hasNormalTextReply) {
        val toolCalls = allSteps.filterIsInstance<ChatPart.ToolCall>()
        val runningTool = toolCalls.lastOrNull { it.status == "running" || it.status == "streaming" }
        when {
            runningTool != null -> {
                val preview = extractToolPreview(runningTool.name, runningTool.inputSummary)
                if (!preview.isNullOrBlank()) "${runningTool.name} · $preview" else runningTool.name
            }
            msg.isStreaming && !hasNormalTextReply -> "Thinking"
            else -> null
        }
    }
    val stepsCountLabel = remember(allSteps) {
        if (allSteps.isEmpty()) null
        else {
            val thoughtCount = allSteps.count { it is ChatPart.Reasoning }
            val toolCalls = allSteps.filterIsInstance<ChatPart.ToolCall>()
            buildList {
                if (thoughtCount > 0) add("$thoughtCount thought${if (thoughtCount == 1) "" else "s"}")
                if (toolCalls.isNotEmpty()) add("${toolCalls.size} tool${if (toolCalls.size == 1) "" else "s"}")
            }.joinToString(", ").ifBlank { "Steps" }
        }
    }
    val isWorking = msg.isStreaming || stepsHasRunningTool
    val hasActiveInlineStep = isDeepInterleaved && stepsHasRunningTool
    // When inline steps already exist below the header, keep the header text calm instead of
    // flashing "(Thinking)" on/off in the brief gap between consecutive tools, while still
    // showing the subtle wave indicator if the model is thinking between steps.
    val showHeaderWave = isWorking && !hasActiveInlineStep
    val rightStatusText = remember(liveActivityLabel, failedToolLabel, stepsCountLabel, isDeepInterleaved, hasActiveInlineStep, allSteps.isEmpty()) {
        when {
            !hasActiveInlineStep && (!isDeepInterleaved || allSteps.isEmpty()) && liveActivityLabel != null -> "($liveActivityLabel)"
            !isDeepInterleaved && failedToolLabel != null -> "· $failedToolLabel"
            !isDeepInterleaved && stepsCountLabel != null -> "· $stepsCountLabel"
            else -> null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .then(
                    if (hasHeaderSteps) {
                        Modifier.clickable { onToggleGroup(headerGroupKey) }
                    } else Modifier
                )
                .padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(agentAccentColor(msg.agent))
            )
            Text(
                text = msg.agent ?: "opencode",
                style = MaterialTheme.typography.labelSmall,
                color = agentAccentColor(msg.agent),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            displayModelName?.let {
                Text(
                    text = "· $it",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            androidx.compose.animation.AnimatedContent(
                targetState = rightStatusText,
                transitionSpec = {
                    fadeIn(tween(150, easing = androidx.compose.animation.core.FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(120, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                },
                label = "header_activity_anim_flat",
            ) { statusTxt ->
                if (statusTxt != null) {
                    Text(
                        text = statusTxt,
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            stepsHasError -> CoralError
                            statusTxt.startsWith("(") -> colors.primary
                            else -> colors.onSurfaceVariant.copy(alpha = 0.9f)
                        },
                        fontWeight = if (statusTxt.startsWith("(")) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 165.dp),
                    )
                }
            }
            if (showHeaderWave) {
                Spacer(Modifier.width(3.dp))
                ClaudeWaveDots(
                    color = colors.primary,
                    dotSize = 4.dp,
                    spacing = 2.5.dp,
                    travelDistance = 2.5.dp,
                )
            }
            if (hasHeaderSteps) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = if (headerStepsExpanded) "Hide steps" else "Show steps",
                    tint = colors.onSurfaceVariant.copy(alpha = 0.85f),
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(headerChevDeg),
                )
            }
        }

        if (hasHeaderSteps) {
            AnimatedVisibility(
                visible = headerStepsExpanded,
                enter = fadeIn(tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                    expandVertically(
                        expandFrom = Alignment.Top,
                        animationSpec = androidx.compose.animation.core.spring(
                            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                            stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                        ),
                    ),
                exit = fadeOut(tween(140, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                    shrinkVertically(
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
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceVariant.copy(alpha = 0.52f))
                        .border(1.dp, colors.outline.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    allSteps.forEachIndexed { idx, step ->
                        val itemKey = "${headerGroupKey}_item_$idx"
                        when (step) {
                            is ChatPart.Reasoning -> InlineReasoningContent(
                                text = step.text,
                                expanded = expandedStepItemKey == itemKey,
                                onToggle = { onToggleStepItem(itemKey) },
                            )
                            is ChatPart.ToolCall -> ToolCallCard(
                                tool = step,
                                expanded = expandedStepItemKey == itemKey,
                                onToggle = { onToggleStepItem(itemKey) },
                            )
                            else -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantMessageFooter(
    msg: ChatMessage,
    isThisSpeaking: Boolean = false,
    ttsLoading: Boolean = false,
    contextLimit: Int,
    models: List<com.darkboyjyoti.opencode.data.ModelInfo>,
    onRegenerate: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    var showTurnInfo by remember(msg.id) { mutableStateOf(false) }
    val matchedModel = remember(msg.modelId, models) {
        val mid = msg.modelId ?: return@remember null
        models.find { it.id == mid || it.modelID == mid }
    }
    val displayModelName = matchedModel?.name?.ifBlank { msg.modelId } ?: msg.modelId
    val effectiveContextLimit = matchedModel?.contextLimit?.takeIf { it > 0 } ?: contextLimit
    val speakableText = remember(msg.parts) {
        msg.parts.filterIsInstance<ChatPart.Text>().filter { it.text.isNotBlank() }
            .joinToString("\n\n") { it.text }.trim()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
    ) {
        if (!msg.warningText.isNullOrBlank()) {
            InlineWarningBanner(msg.warningText)
            Spacer(Modifier.height(6.dp))
        }
        if (!msg.errorText.isNullOrBlank()) {
            InlineErrorBanner(msg.errorText)
            Spacer(Modifier.height(6.dp))
        }
        if (!msg.isStreaming && (speakableText.isNotBlank() || msg.totalTokens > 0 || msg.durationSec != null || msg.parts.any { it !is ChatPart.Text })) {
            val ctx = LocalContext.current
            val footerClipboard = LocalClipboardManager.current
            val footerHaptic = LocalHapticFeedback.current
            var copiedReply by remember(msg.id) { mutableStateOf(false) }
            LaunchedEffect(copiedReply) {
                if (copiedReply) {
                    delay(1500)
                    copiedReply = false
                }
            }

            val statsText = remember(msg) {
                buildList {
                    msg.durationSec?.let { add(String.format("%.1fs", it)) }
                    msg.tokensPerSec?.let { add(String.format("%.1f tok/s", it)) }
                }.joinToString(" · ")
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (statsText.isNotBlank()) {
                    Text(
                        text = statsText,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(end = 4.dp),
                    )
                }
                if (speakableText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable {
                                footerClipboard.setText(AnnotatedString(speakableText))
                                footerHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                copiedReply = true
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (copiedReply) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = if (copiedReply) "Copied" else "Copy reply",
                            tint = if (copiedReply) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.82f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                if (onRegenerate != null) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable {
                                footerHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRegenerate()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Regenerate reply",
                            tint = colors.onSurfaceVariant.copy(alpha = 0.82f),
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                if (msg.totalTokens > 0 || msg.durationSec != null || msg.parts.any { it !is ChatPart.Text }) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable { showTurnInfo = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "Turn & context details",
                            tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                if (speakableText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable {
                                com.darkboyjyoti.opencode.data.EdgeTtsManager.toggleSpeakMessage(
                                    ctx,
                                    msg.id,
                                    speakableText,
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            isThisSpeaking && ttsLoading -> {
                                ClaudeWaveDots(
                                    color = colors.primary,
                                    dotSize = 3.5.dp,
                                    spacing = 2.dp,
                                    travelDistance = 2.dp,
                                )
                            }
                            isThisSpeaking -> {
                                Icon(
                                    imageVector = Icons.Rounded.StopCircle,
                                    contentDescription = "Stop speaking",
                                    tint = colors.primary,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                            else -> {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = "Listen to message",
                                    tint = colors.onSurfaceVariant.copy(alpha = 0.85f),
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTurnInfo) {
        TurnInfoDialog(
            msg = msg,
            modelName = displayModelName ?: "Unknown",
            contextLimit = effectiveContextLimit,
            onDismiss = { showTurnInfo = false },
        )
    }
}

private fun formatTokenCount(tokens: Int): String = when {
    tokens >= 1_000_000 -> String.format("%.2fM", tokens / 1_000_000.0)
    tokens >= 1_000 -> String.format("%.1fK", tokens / 1_000.0)
    else -> tokens.toString()
}

@Composable
private fun TurnInfoDialog(
    msg: ChatMessage,
    modelName: String,
    contextLimit: Int,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val thoughtCount = msg.parts.count { it is ChatPart.Reasoning && it.text.isNotBlank() }
    val toolCalls = msg.parts.filterIsInstance<ChatPart.ToolCall>()
    val pctFloat = if (contextLimit > 0 && msg.totalTokens > 0) {
        (msg.totalTokens.toFloat() / contextLimit.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val pctInt = (pctFloat * 100f).toInt()

    AlertDialog(
        modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp)),
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceVariant,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = "Turn & Context Info",
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                InfoMetricRow("Agent", msg.agent ?: "opencode")
                InfoMetricRow("Model", modelName)
                InfoMetricRow("Steps", "$thoughtCount thought${if (thoughtCount == 1) "" else "s"} · ${toolCalls.size} tool${if (toolCalls.size == 1) "" else "s"}")
                msg.durationSec?.let { InfoMetricRow("Duration", String.format("%.2fs", it)) }
                msg.tokensPerSec?.let { InfoMetricRow("Speed", String.format("%.1f tok/s", it)) }

                if (msg.totalTokens > 0) {
                    Spacer(Modifier.height(2.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Context Window", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                            Text(
                                text = "${formatTokenCount(msg.totalTokens)} / ${formatTokenCount(contextLimit)} ($pctInt%)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primary,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.background),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(pctFloat.coerceAtLeast(0.02f))
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (pctInt >= 80) CoralError else colors.primary),
                            )
                        }
                    }

                    InfoMetricRow("Input tokens", formatTokenCount(msg.inputTokens))
                    InfoMetricRow("Output tokens", formatTokenCount(msg.outputTokens))
                    if (msg.reasoningTokens > 0) {
                        InfoMetricRow("Reasoning tokens", formatTokenCount(msg.reasoningTokens))
                    }
                    if (msg.cacheReadTokens > 0 || msg.cacheWriteTokens > 0) {
                        InfoMetricRow("Cache (read / write)", "${formatTokenCount(msg.cacheReadTokens)} / ${formatTokenCount(msg.cacheWriteTokens)}")
                    }
                }
                if (msg.costUsd > 0.0) {
                    InfoMetricRow("Cost", String.format("$%.5f", msg.costUsd))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.secondary,
                    contentColor = colors.onSecondary,
                ),
                shape = RoundedCornerShape(18.dp),
            ) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun InfoMetricRow(label: String, value: String) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun InlineReasoningContent(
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

private fun extractToolPreview(name: String, inputSummary: String): String? {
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

private fun formatQuestionToolSummary(inputSummary: String): String? {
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
private fun SubagentsStrip(
    subagents: List<com.darkboyjyoti.opencode.data.SessionInfo>,
    activeIds: Set<String>,
    onOpenSubagent: (com.darkboyjyoti.opencode.data.SessionInfo) -> Unit,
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
private fun ToolCallCard(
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

@Composable
private fun EmptyChatHero(
    greeting: HeroGreeting,
    serverVersion: String,
    bottomClearanceDp: Dp,
    isKeyboardOpen: Boolean,
    onRefreshGreeting: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val animatedBottomPadding by animateDpAsState(
        targetValue = bottomClearanceDp + if (isKeyboardOpen) 8.dp else 16.dp,
        animationSpec = tween(durationMillis = 200),
        label = "heroBottomClearance",
    )
    val iconSize by animateDpAsState(
        targetValue = if (isKeyboardOpen) 30.dp else 44.dp,
        animationSpec = tween(durationMillis = 200),
        label = "heroIconSize",
    )
    val titleGap by animateDpAsState(
        targetValue = if (isKeyboardOpen) 8.dp else 14.dp,
        animationSpec = tween(durationMillis = 200),
        label = "heroTitleGap",
    )
    val headlineStyle = when {
        greeting.isQuote || greeting.headline.length > 44 ->
            if (isKeyboardOpen) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge
        isKeyboardOpen -> MaterialTheme.typography.titleLarge
        else -> MaterialTheme.typography.headlineMedium
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = 28.dp,
                end = 28.dp,
                top = 12.dp,
                bottom = animatedBottomPadding,
            ),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onRefreshGreeting,
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Rounded.AutoAwesome,
                contentDescription = "New greeting",
                tint = colors.primary,
                modifier = Modifier.size(iconSize),
            )
            Spacer(Modifier.height(titleGap))
            Text(
                text = if (greeting.isQuote) "“${greeting.headline}”" else greeting.headline,
                style = headlineStyle,
                color = colors.onSurface,
                textAlign = TextAlign.Center,
                maxLines = if (isKeyboardOpen) 2 else 3,
                overflow = TextOverflow.Ellipsis,
            )
            val attribution = greeting.attribution
            if (!attribution.isNullOrBlank()) {
                Spacer(Modifier.height(if (isKeyboardOpen) 4.dp else 6.dp))
                Text(
                    text = "— $attribution",
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (serverVersion.isNotBlank()) {
                Spacer(Modifier.height(if (isKeyboardOpen) 4.dp else 8.dp))
                Text(
                    text = "OpenCode v$serverVersion",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant.copy(alpha = 0.78f),
                )
            }
        }
    }
}

@Composable
private fun DisconnectedOnboardingCard(
    state: AppUiState,
    vm: MainViewModel,
    onRequestTermuxPermission: () -> Unit,
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val isLocalTermux = state.settings.activeServer?.isTermuxLocal == true ||
            com.darkboyjyoti.opencode.data.isLocalhostUrl(state.settings.serverUrl)
        Surface(
            color = colors.surfaceVariant,
            shape = RoundedCornerShape(22.dp),
            shadowElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, colors.outline, RoundedCornerShape(22.dp)),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    state.connection == ConnectionState.CONNECTING -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = colors.primary)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = if (state.isStartingServer) "Starting OpenCode Server..." else "Connecting to OpenCode...",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onSurface,
                            )
                        }
                        val activeSrv = state.settings.activeServer
                        val isDefaultSrv = activeSrv != null && activeSrv.id == state.settings.defaultServerId
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = activeSrv?.name?.takeIf { it.isNotBlank() } ?: state.settings.serverUrl,
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (isDefaultSrv) {
                                Surface(
                                    color = colors.primaryContainer,
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Text(
                                        text = "Default",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.primary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        Text(state.settings.serverUrl, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        Text(
                            text = if (state.isStartingServer) {
                                "Launching OpenCode in Termux and waiting for it to respond..."
                            } else {
                                "Checking server connection..."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { vm.navigate(AppScreen.SETTINGS) }) {
                                Text("Settings", color = colors.onSurfaceVariant)
                            }
                        }
                    }

                    isLocalTermux && !state.termuxInstalled -> {
                        Text("Termux Not Installed", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                        Text(
                            text = "Install Termux (F-Droid or GitHub) to run OpenCode locally, or configure a remote server in Settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberWarn,
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { vm.connectAndLoad(autoStartIfDown = false) }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Retry")
                            }
                            Button(
                                onClick = { vm.navigate(AppScreen.SETTINGS) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
                            ) {
                                Text("Settings")
                            }
                        }
                    }

                    isLocalTermux && !state.hasTermuxPermission -> {
                        Text("Termux Permission Needed", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                        Text(
                            text = "Grant Termux RUN_COMMAND permission so OpenCode can start the local server automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        Button(
                            onClick = onRequestTermuxPermission,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
                        ) { Text("Grant Termux Permission") }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { vm.connectAndLoad(autoStartIfDown = false) }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Retry")
                            }
                            OutlinedButton(onClick = { vm.navigate(AppScreen.SETTINGS) }, modifier = Modifier.weight(1f)) {
                                Text("Settings")
                            }
                        }
                    }

                    isLocalTermux && state.termuxExternalAppsDisabled -> {
                        Text("Allow External Apps in Termux", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                        Text(
                            text = "Termux blocked external commands. Paste this command in Termux once, then come back and tap Retry:",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        Surface(
                            color = colors.surface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.outline, RoundedCornerShape(12.dp)),
                        ) {
                            Text(
                                text = TermuxBridge.ALLOW_EXTERNAL_CMD,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = colors.onSurface,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                        Button(
                            onClick = {
                                clipboard.setText(AnnotatedString(TermuxBridge.ALLOW_EXTERNAL_CMD))
                                vm.showToast("Command copied! Paste & run it in Termux")
                                TermuxBridge.openTermux(ctx)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy Command & Open Termux")
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { vm.connectAndLoad(autoStartIfDown = true) }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Retry")
                            }
                            OutlinedButton(onClick = { vm.navigate(AppScreen.SETTINGS) }, modifier = Modifier.weight(1f)) {
                                Text("Settings")
                            }
                        }
                    }

                    isLocalTermux && state.termuxOpenCodeInstalled == false -> {
                        Text("OpenCode Not Installed", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                        Text(
                            text = "OpenCode CLI wasn't detected in Termux yet. Install it in one tap to get started.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        Button(
                            onClick = { vm.installOrUpgradeOpenCode() },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
                        ) {
                            Icon(Icons.Rounded.Download, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Install OpenCode")
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { vm.connectAndLoad(autoStartIfDown = true) }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Retry")
                            }
                            OutlinedButton(onClick = { vm.navigate(AppScreen.SETTINGS) }, modifier = Modifier.weight(1f)) {
                                Text("Settings")
                            }
                        }
                    }

                    else -> {
                        val activeSrv = state.settings.activeServer
                        val isDefaultSrv = activeSrv != null && activeSrv.id == state.settings.defaultServerId
                        Text("OpenCode Server Offline", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = activeSrv?.name?.takeIf { it.isNotBlank() } ?: state.settings.serverUrl,
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (isDefaultSrv) {
                                Surface(
                                    color = colors.primaryContainer,
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Text(
                                        text = "Default",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.primary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        Text(state.settings.serverUrl, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        if (!isLocalTermux) {
                            Text(
                                text = "Remote server unreachable — check host, port, or tunnel.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        if (isLocalTermux) {
                            Button(
                                onClick = { vm.startTermuxServer() },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null)
                                Spacer(Modifier.width(6.dp))
                                Text("Start OpenCode Server")
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { vm.connectAndLoad(autoStartIfDown = false) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Retry")
                                }
                                OutlinedButton(onClick = { vm.navigate(AppScreen.SETTINGS) }, modifier = Modifier.weight(1f)) {
                                    Text("Settings")
                                }
                            }
                        } else {
                            Button(
                                onClick = { vm.connectAndLoad(autoStartIfDown = false) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                            ) {
                                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Retry Connection")
                            }
                            OutlinedButton(
                                onClick = { vm.navigate(AppScreen.SETTINGS) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Server Settings")
                            }
                        }
                        val otherServers = state.settings.servers.filter { it.id != activeSrv?.id }
                        if (otherServers.isNotEmpty()) {
                            HorizontalDivider(color = colors.outline)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                otherServers.forEach { srv ->
                                    Surface(
                                        onClick = { vm.switchServer(srv.id) },
                                        color = colors.surface,
                                        shape = RoundedCornerShape(10.dp),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline),
                                    ) {
                                        Text(
                                            text = "Switch to ${srv.name}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.onSurface,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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

private fun computeAutoFollowAction(info: androidx.compose.foundation.lazy.LazyListLayoutInfo): Int {
    val total = info.totalItemsCount
    if (total <= 1) return 0
    val sentinelIdx = (total - 2).coerceAtLeast(0)
    val contentEnd = info.viewportEndOffset - info.afterContentPadding
    val sv = info.visibleItemsInfo.find { it.index == sentinelIdx }
    if (sv != null) {
        return ((sv.offset + sv.size) - contentEnd).coerceAtLeast(0)
    }
    val lastVis = info.visibleItemsInfo.lastOrNull() ?: return 0
    if (lastVis.index >= sentinelIdx) return 0
    if (lastVis.index != sentinelIdx - 1) return -1
    val rem = (lastVis.offset + lastVis.size) - contentEnd
    val maxSmoothDelta = info.viewportSize.height.coerceAtLeast(1)
    return when {
        rem in 3..maxSmoothDelta -> rem
        rem > maxSmoothDelta -> -1
        else -> 0
    }
}

// Zero-jitter bottom scroll targeting the 1.dp chat_bottom_anchor (index = total - 2),
// stopping cleanly at the end of real message content (never scrolling into empty canvas space).
private suspend fun scrollToAbsoluteBottom(
    listState: androidx.compose.foundation.lazy.LazyListState,
    animate: Boolean = false,
) {
    var info = listState.layoutInfo
    if (info.totalItemsCount <= 1) {
        withTimeoutOrNull(250) {
            snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > 1 }
        }
        info = listState.layoutInfo
    }
    val total = info.totalItemsCount
    if (total <= 1) return
    val sentinelIdx = (total - 2).coerceAtLeast(0)
    val contentEnd = info.viewportEndOffset - info.afterContentPadding
    val sentinelVisible = info.visibleItemsInfo.find { it.index == sentinelIdx }
    if (sentinelVisible != null) {
        val remainingPx = (sentinelVisible.offset + sentinelVisible.size) - contentEnd
        if (remainingPx > 2) {
            if (animate) listState.animateScrollBy(remainingPx.toFloat())
            else listState.scrollBy(remainingPx.toFloat())
        }
        return
    }
    if (animate) {
        listState.animateScrollToItem(sentinelIdx, scrollOffset = 0)
    } else {
        listState.scrollToItem(sentinelIdx, scrollOffset = 0)
    }
    withFrameNanos { }
    val after = listState.layoutInfo
    val sv = after.visibleItemsInfo.find { it.index == sentinelIdx }
    if (sv != null) {
        val rem = (sv.offset + sv.size) - (after.viewportEndOffset - after.afterContentPadding)
        if (rem > 2) listState.scrollBy(rem.toFloat())
    }
}

@Composable
private fun ChatAutoFollowEffects(
    sessionId: String?,
    listState: androidx.compose.foundation.lazy.LazyListState,
    autoFollowEnabled: Boolean,
    hasLiveItem: Boolean,
    isWaitingImeCloseForSend: Boolean,
    isStrictlyAtContentBottom: Boolean,
) {
    val latestAtBottom by rememberUpdatedState(isStrictlyAtContentBottom)

    // Smart ChatGPT/Claude-style reactive auto-scroll: observes layoutInfo directly so EVERY
    // bottom growth (streaming text, thinking steps, tool calls, expanded tool list, multi-row
    // tool refreshes, footer) follows smoothly until the user drags upward to pause.
    LaunchedEffect(autoFollowEnabled, hasLiveItem, isWaitingImeCloseForSend) {
        if (!autoFollowEnabled || !hasLiveItem || isWaitingImeCloseForSend) return@LaunchedEffect
        snapshotFlow { computeAutoFollowAction(listState.layoutInfo) }
            .collect { deltaOrAction ->
                if (
                    autoFollowEnabled &&
                    hasLiveItem &&
                    !isWaitingImeCloseForSend &&
                    !listState.isScrollInProgress
                ) {
                    if (deltaOrAction == -1) {
                        scrollToAbsoluteBottom(listState, animate = false)
                    } else if (deltaOrAction > 2) {
                        listState.scrollBy(deltaOrAction.toFloat())
                    }
                }
            }
    }

    // Trailing settle when a live turn finishes (hasLiveItem: true -> false) so the final
    // tool output or AssistantFooter arriving on the last refresh is never left cut off.
    var wasLiveForAutoFollow by remember(sessionId) { mutableStateOf(false) }
    LaunchedEffect(hasLiveItem, autoFollowEnabled, isWaitingImeCloseForSend) {
        if (hasLiveItem) {
            wasLiveForAutoFollow = true
        } else if (wasLiveForAutoFollow) {
            wasLiveForAutoFollow = false
            if (autoFollowEnabled && !isWaitingImeCloseForSend) {
                withFrameNanos { }
                delay(60L)
                withFrameNanos { }
                if (autoFollowEnabled && !listState.isScrollInProgress && !latestAtBottom) {
                    scrollToAbsoluteBottom(listState, animate = true)
                }
                delay(240L)
                withFrameNanos { }
                if (autoFollowEnabled && !listState.isScrollInProgress && !latestAtBottom) {
                    scrollToAbsoluteBottom(listState, animate = true)
                }
            }
        }
    }
}

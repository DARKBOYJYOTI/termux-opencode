package com.darkboyjyoti.opencode

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.Job
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.darkboyjyoti.opencode.data.FeedbackManager
import com.darkboyjyoti.opencode.data.TermuxBridge
import com.darkboyjyoti.opencode.ui.AppScreen
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.components.LaunchSplashOverlay
import com.darkboyjyoti.opencode.ui.screens.AgentPickerSheet
import com.darkboyjyoti.opencode.ui.screens.ChatScreen
import com.darkboyjyoti.opencode.ui.screens.ClaudeBottomNavBar
import com.darkboyjyoti.opencode.ui.screens.ConnectScreen
import com.darkboyjyoti.opencode.ui.screens.FolderPickerScreen
import com.darkboyjyoti.opencode.ui.screens.McpScreen
import com.darkboyjyoti.opencode.ui.screens.ModelPickerSheet
import com.darkboyjyoti.opencode.ui.screens.PermissionSheet
import com.darkboyjyoti.opencode.ui.screens.SessionDiffScreen
import com.darkboyjyoti.opencode.ui.screens.SessionDrawerContent
import com.darkboyjyoti.opencode.ui.screens.SessionsScreen
import com.darkboyjyoti.opencode.ui.screens.SettingsScreen
import com.darkboyjyoti.opencode.ui.screens.SkillsScreen
import com.darkboyjyoti.opencode.ui.screens.TerminalScreen
import com.darkboyjyoti.opencode.ui.screens.UndoPickerSheet
import android.content.Intent
import androidx.core.content.FileProvider
import com.darkboyjyoti.opencode.ui.screens.CodeEditorScreen
import com.darkboyjyoti.opencode.ui.screens.PluginsManagerSheet
import com.darkboyjyoti.opencode.ui.screens.VariantPickerSheet
import com.darkboyjyoti.opencode.ui.components.DrawerDragController
import com.darkboyjyoti.opencode.ui.components.LocalDrawerDrag
import com.darkboyjyoti.opencode.ui.theme.OpenCodeTheme
import com.darkboyjyoti.opencode.ui.theme.resolveIsDarkTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val pendingNotificationSessionId = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(FeedbackManager.EXTRA_OPEN_SESSION_ID)
            ?.takeIf { it.isNotBlank() }
            ?.let { pendingNotificationSessionId.value = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        intent?.getStringExtra(FeedbackManager.EXTRA_OPEN_SESSION_ID)
            ?.takeIf { it.isNotBlank() }
            ?.let { pendingNotificationSessionId.value = it }
        enableEdgeToEdge()

        setContent {
            val vm: MainViewModel = viewModel()
            val state by vm.state.collectAsStateWithLifecycle()
            val isVoiceRecording by com.darkboyjyoti.opencode.data.VoiceInputManager.isRecording.collectAsStateWithLifecycle()
            val isVoiceTranscribing by com.darkboyjyoti.opencode.data.VoiceInputManager.isTranscribing.collectAsStateWithLifecycle()
            val notifSessionId by pendingNotificationSessionId.collectAsStateWithLifecycle()
            LaunchedEffect(notifSessionId) {
                val sid = notifSessionId
                if (!sid.isNullOrBlank()) {
                    pendingNotificationSessionId.value = null
                    vm.openSessionById(sid)
                }
            }
            val drawerAnim = remember { Animatable(0f) }
            var drawerDragFraction by remember { mutableFloatStateOf(0f) }
            var isDrawerDragging by remember { mutableStateOf(false) }
            var isDrawerTargetOpen by remember { mutableStateOf(false) }
            var drawerAnimJob by remember { mutableStateOf<Job?>(null) }
            val isDrawerOpen by remember { derivedStateOf { isDrawerTargetOpen } }
            val isDrawerVisible by remember {
                derivedStateOf {
                    val p = if (isDrawerDragging) drawerDragFraction else drawerAnim.value
                    p > 0.001f || isDrawerDragging || drawerAnim.isRunning
                }
            }
            val scope = rememberCoroutineScope()
            val snackbarHostState = remember { SnackbarHostState() }
            val lifecycleOwner = LocalLifecycleOwner.current
            val keyboardController = LocalSoftwareKeyboardController.current
            val focusManager = LocalFocusManager.current
            val closeDrawerWithVelocity: (Float) -> Unit = { initVel ->
                val startVal = if (isDrawerDragging) drawerDragFraction else drawerAnim.value
                isDrawerDragging = false
                isDrawerTargetOpen = false
                drawerAnimJob?.cancel()
                drawerAnimJob = scope.launch {
                    drawerAnim.snapTo(startVal)
                    drawerAnim.animateTo(
                        targetValue = 0f,
                        initialVelocity = initVel,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 360f),
                    )
                }
            }
            val openDrawerWithVelocity: (Float) -> Unit = { initVel ->
                val startVal = if (isDrawerDragging) drawerDragFraction else drawerAnim.value
                isDrawerDragging = false
                isDrawerTargetOpen = true
                keyboardController?.hide()
                focusManager.clearFocus()
                drawerAnimJob?.cancel()
                drawerAnimJob = scope.launch {
                    drawerAnim.snapTo(startVal)
                    drawerAnim.animateTo(
                        targetValue = 1f,
                        initialVelocity = initVel,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 340f),
                    )
                    vm.refreshSessionsOnly()
                }
            }
            val closeDrawerAnim: () -> Unit = { closeDrawerWithVelocity(0f) }
            val openDrawerAnim: () -> Unit = { openDrawerWithVelocity(0f) }
            var lastBackMs by remember { mutableLongStateOf(0L) }

            val isDark = resolveIsDarkTheme(state.settings.themeMode)
            val useDarkStatusBar = isDark || state.screen == AppScreen.TERMINAL
            val keepScreenOn = state.settings.keepScreenOnWholeApp ||
                (state.settings.keepScreenOnTerminal && state.screen == AppScreen.TERMINAL)

            DisposableEffect(keepScreenOn) {
                if (keepScreenOn) {
                    window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            // Sync status bar / nav bar icon brightness with theme + dark Terminal screen
            LaunchedEffect(useDarkStatusBar, isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (useDarkStatusBar) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                )
            }

            // Immediately close keyboard and refresh sessions whenever the sidebar opens
            LaunchedEffect(isDrawerOpen) {
                if (isDrawerOpen) {
                    keyboardController?.hide()
                    focusManager.clearFocus()
                }
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                vm.onTermuxPermissionResult(granted)
            }

            val checkNotifGranted: () -> Boolean = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    androidx.core.content.ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                } else {
                    true
                }
            }
            var hasNotifPermission by remember { mutableStateOf(checkNotifGranted()) }

            val notifLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                hasNotifPermission = granted || checkNotifGranted()
            }
            val requestNotifPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    hasNotifPermission = true
                }
            }

            LaunchedEffect(state.settings.onboardingCompleted, state.setupStep) {
                if (state.settings.onboardingCompleted &&
                    state.setupStep == com.darkboyjyoti.opencode.ui.SetupStep.NONE &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !hasNotifPermission
                ) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            DisposableEffect(lifecycleOwner) {
                val obs = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> vm.setForeground(true)
                        Lifecycle.Event.ON_RESUME -> {
                            vm.setForeground(true)
                            hasNotifPermission = checkNotifGranted()
                            vm.onAppResumedDuringOnboarding()
                            com.darkboyjyoti.opencode.data.VoiceInputManager.onAppResumed()
                            com.darkboyjyoti.opencode.data.EdgeTtsManager.onAppResumed()
                        }
                        Lifecycle.Event.ON_STOP -> {
                            vm.setForeground(false)
                            com.darkboyjyoti.opencode.data.VoiceInputManager.onAppBackgrounded()
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(obs)
                onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
            }

            val predictiveBackProgress = remember { Animatable(0f) }
            val canPredictiveBack = isDrawerOpen ||
                (state.screen == AppScreen.CHAT && (!state.currentSession?.parentID.isNullOrBlank() || state.openedChatFromAllSessions)) ||
                (state.screen != AppScreen.CHAT && state.screen != AppScreen.EDITOR)

            PredictiveBackHandler(enabled = canPredictiveBack) { progress ->
                try {
                    progress.collect { event ->
                        if (!isDrawerOpen) {
                            predictiveBackProgress.snapTo(event.progress)
                        }
                    }
                    predictiveBackProgress.snapTo(0f)
                    when {
                        isDrawerOpen -> closeDrawerAnim()
                        state.screen == AppScreen.CHAT && !state.currentSession?.parentID.isNullOrBlank() -> vm.returnToParentSession()
                        state.screen == AppScreen.CHAT && state.openedChatFromAllSessions -> vm.returnToAllSessions()
                        state.screen != AppScreen.CHAT -> vm.navigateBack()
                    }
                } catch (e: CancellationException) {
                    scope.launch {
                        predictiveBackProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.84f, stiffness = 480f),
                        )
                    }
                    throw e
                }
            }

            BackHandler(enabled = !canPredictiveBack) {
                val now = System.currentTimeMillis()
                if (now - lastBackMs < 2000L) {
                    finish()
                } else {
                    lastBackMs = now
                    scope.launch { snackbarHostState.showSnackbar("Press back again to exit") }
                }
            }

            val requestTermuxPermission = {
                permissionLauncher.launch(TermuxBridge.RUN_COMMAND_PERMISSION)
            }

            LaunchedEffect(state.toastMessage) {
                state.toastMessage?.let {
                    android.widget.Toast.makeText(this@MainActivity, it, android.widget.Toast.LENGTH_SHORT).show()
                    vm.dismissToast()
                }
            }

            LaunchedEffect(state.errorMessage) {
                state.errorMessage?.let {
                    snackbarHostState.showSnackbar("Error: $it")
                    vm.dismissError()
                }
            }

            OpenCodeTheme(
                themeMode = state.settings.themeMode,
                colorTheme = state.settings.colorTheme,
            ) {
                var showLaunchSplash by rememberSaveable { mutableStateOf(true) }
                val sessionsListState = androidx.compose.foundation.lazy.rememberLazyListState()
                var sessionsSearchQuery by rememberSaveable { mutableStateOf("") }
                val activeDirNorm = state.activeWorkingDir.trim().trimEnd('/', '\\').lowercase()
                var sessionsExpandedFolders by remember(activeDirNorm) {
                    mutableStateOf(if (activeDirNorm.isNotBlank()) setOf(activeDirNorm) else emptySet())
                }
                val isPrimaryTab = state.screen in setOf(
                    AppScreen.CHAT,
                    AppScreen.MCPS,
                    AppScreen.SKILLS,
                    AppScreen.TERMINAL,
                    AppScreen.SETTINGS,
                )

                Box(modifier = Modifier.fillMaxSize()) {
                    val canOpenDrawer = state.screen == AppScreen.CHAT && !isVoiceRecording && !isVoiceTranscribing
                    val drawerGesturesEnabled = canOpenDrawer || isDrawerOpen
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val drawerDensity = LocalDensity.current
                        val drawerWidthPx = with(drawerDensity) { maxWidth.toPx() }.coerceAtLeast(1f)
                        val flingOpenPx = with(drawerDensity) { 700.dp.toPx() }
                        val flingClosePx = with(drawerDensity) { -700.dp.toPx() }
                        val parallaxPx = with(drawerDensity) { 28.dp.toPx() }
                        val horizSlopPx = with(drawerDensity) { 20.dp.toPx() }
                        val closeSlopPx = with(drawerDensity) { 12.dp.toPx() }
                        val vertCancelPx = with(drawerDensity) { 12.dp.toPx() }
                        val shadowWidthPx = with(drawerDensity) { 16.dp.toPx() }
                        val currentCanOpenDrawer by rememberUpdatedState(canOpenDrawer)
                        val currentIsDrawerOpen by rememberUpdatedState(isDrawerOpen)
                        val currentDrawerGesturesEnabled by rememberUpdatedState(drawerGesturesEnabled)

                        val drawerDragController = remember(drawerWidthPx, flingOpenPx, flingClosePx) {
                            DrawerDragController(
                                getTranslationX = {
                                    val p = if (isDrawerDragging) drawerDragFraction else drawerAnim.value
                                    drawerWidthPx * p
                                },
                                onDragDelta = { dx ->
                                    if (currentCanOpenDrawer || currentIsDrawerOpen || isDrawerDragging) {
                                        if (!isDrawerDragging) {
                                            drawerAnimJob?.cancel()
                                            drawerDragFraction = drawerAnim.value
                                            isDrawerDragging = true
                                        }
                                        drawerDragFraction = (drawerDragFraction + dx / drawerWidthPx).coerceIn(0f, 1f)
                                    }
                                },
                                onDragEnd = { vx ->
                                    val p = if (isDrawerDragging) drawerDragFraction else drawerAnim.value
                                    val velFrac = (vx / drawerWidthPx).coerceIn(-6f, 6f)
                                    val shouldOpen = when {
                                        vx >= flingOpenPx -> true
                                        vx <= flingClosePx -> false
                                        else -> p >= 0.50f
                                    }
                                    if (shouldOpen) openDrawerWithVelocity(velFrac) else closeDrawerWithVelocity(velFrac)
                                },
                            )
                        }

                        // Stationary root gesture watcher (local coordinates == fixed screen coordinates!):
                        // - Stable across drawer open/close flips (no mid-gesture coroutine cancel/restart).
                        // - When closed: yields to horizontal tables/code/chips (PointerEventPass.Main).
                        // - When open: claims swipe-left early (12.dp) on PointerEventPass.Initial and consumes UP to kill phantom ripples.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(drawerWidthPx, horizSlopPx, closeSlopPx, vertCancelPx) {
                                    awaitEachGesture {
                                        if (!currentDrawerGesturesEnabled) {
                                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                                            return@awaitEachGesture
                                        }
                                        val startedOpen = currentIsDrawerOpen
                                        val watchPass = if (startedOpen) PointerEventPass.Initial else PointerEventPass.Main
                                        val down = awaitFirstDown(requireUnconsumed = false, pass = watchPass)
                                        val startX = down.position.x
                                        val startY = down.position.y
                                        var draggingDrawer = false
                                        var lastX = startX
                                        val velocityTracker = VelocityTracker()
                                        velocityTracker.addPosition(down.uptimeMillis, down.position)
                                        try {
                                            while (true) {
                                                val event = awaitPointerEvent(pass = watchPass)
                                                if (event.changes.size > 1) break
                                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                if (!change.pressed) {
                                                    if (draggingDrawer) change.consume()
                                                    break
                                                }
                                                if (!draggingDrawer && !startedOpen && change.isConsumed) break
                                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                                val dx = change.position.x - startX
                                                val dy = change.position.y - startY
                                                if (!draggingDrawer) {
                                                    if (abs(dy) > vertCancelPx && abs(dy) >= abs(dx)) {
                                                        break
                                                    }
                                                    val wantClose = startedOpen && dx < -closeSlopPx && abs(dx) > abs(dy) * 1.6f
                                                    val wantOpen = !startedOpen && currentCanOpenDrawer && dx > horizSlopPx && abs(dx) > abs(dy) * 2.0f
                                                    if (wantClose || wantOpen) {
                                                        draggingDrawer = true
                                                        // Start smoothly from 0px delta (no sudden jump!)
                                                        lastX = change.position.x
                                                        if (wantOpen) {
                                                            keyboardController?.hide()
                                                            focusManager.clearFocus()
                                                        }
                                                        change.consume()
                                                    }
                                                } else {
                                                    val deltaX = change.position.x - lastX
                                                    lastX = change.position.x
                                                    change.consume()
                                                    drawerDragController.onDragDelta(deltaX)
                                                }
                                            }
                                        } finally {
                                            if (draggingDrawer) {
                                                drawerDragController.onDragEnd(velocityTracker.calculateVelocity().x)
                                            }
                                        }
                                    }
                                },
                        ) {

                        // Layer 1 (underneath): Lightweight pre-mounted sidebar when on CHAT (eliminates 80ms frame-1 freeze!)
                        if (state.screen == AppScreen.CHAT || isDrawerVisible) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val p = if (isDrawerDragging) drawerDragFraction else drawerAnim.value
                                        translationX = -parallaxPx * (1f - p)
                                    },
                            ) {
                                SessionDrawerContent(
                                    state = state,
                                    vm = vm,
                                    onCloseDrawer = closeDrawerAnim,
                                )
                            }
                        }

                        // Subtle left-edge drop shadow & crisp 1.dp seam separating sliding chat from sidebar
                        if (isDrawerVisible) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(16.dp)
                                    .graphicsLayer {
                                        val p = if (isDrawerDragging) drawerDragFraction else drawerAnim.value
                                        translationX = drawerWidthPx * p - shadowWidthPx
                                        alpha = (p * 4f).coerceIn(0f, 1f)
                                    }
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                Color.Black.copy(alpha = if (isDark) 0.36f else 0.14f),
                                            ),
                                        ),
                                    ),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(1.dp)
                                    .graphicsLayer {
                                        val p = if (isDrawerDragging) drawerDragFraction else drawerAnim.value
                                        translationX = drawerWidthPx * p - 1f
                                        alpha = (p * 4f).coerceIn(0f, 1f)
                                    }
                                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.65f else 0.85f)),
                            )
                        }

                        // Layer 2 (on top): Main chat screen slides smoothly right with crisp 1.dp seam & soft left-edge shadow
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationX = drawerWidthPx * (if (isDrawerDragging) drawerDragFraction else drawerAnim.value)
                                }
                                .background(MaterialTheme.colorScheme.background),
                        ) {
                            val openDrawer = openDrawerAnim

                            val navDensity = LocalDensity.current
                            var staticNavBarHeightPx by remember { mutableIntStateOf(0) }
                            val consumedNavBottomDp = if (isPrimaryTab) with(navDensity) { staticNavBarHeightPx.toDp() } else 0.dp
                            CompositionLocalProvider(
                                LocalDrawerDrag provides (if (drawerGesturesEnabled) drawerDragController else null),
                            ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .consumeWindowInsets(PaddingValues(bottom = consumedNavBottomDp)),
                                ) {
                                AnimatedContent(
                                    targetState = state.screen,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            val rawP = predictiveBackProgress.value
                                            if (rawP > 0f) {
                                                val p = rawP.coerceIn(0f, 1f)
                                                translationX = p * 44.dp.toPx()
                                                val sc = 1f - (p * 0.045f)
                                                scaleX = sc
                                                scaleY = sc
                                                alpha = 1f - (p * 0.14f)
                                            }
                                        },
                                    transitionSpec = {
                                        fadeIn(tween(110, easing = FastOutSlowInEasing)) togetherWith
                                            fadeOut(tween(80, easing = FastOutSlowInEasing)) using
                                            SizeTransform(clip = false)
                                    },
                                    label = "screen_transition",
                                ) { targetScreen ->
                                    when (targetScreen) {
                                        AppScreen.CHAT -> ChatScreen(
                                            state = state,
                                            vm = vm,
                                            onOpenDrawer = openDrawer,
                                            onRequestTermuxPermission = requestTermuxPermission,
                                        )
                                        AppScreen.MCPS -> McpScreen(
                                            state = state,
                                            vm = vm,
                                            onOpenDrawer = openDrawer,
                                        )
                                        AppScreen.SKILLS -> SkillsScreen(
                                            state = state,
                                            vm = vm,
                                            onOpenDrawer = openDrawer,
                                        )
                                        AppScreen.TERMINAL -> TerminalScreen(
                                            state = state,
                                            vm = vm,
                                            onOpenDrawer = openDrawer,
                                        )
                                        AppScreen.SETTINGS -> SettingsScreen(
                                            state = state,
                                            vm = vm,
                                            onOpenDrawer = openDrawer,
                                            onRequestTermuxPermission = requestTermuxPermission,
                                        )
                                        AppScreen.CONNECT -> ConnectScreen(
                                            state = state,
                                            vm = vm,
                                        )
                                        AppScreen.SESSIONS -> SessionsScreen(
                                            state = state,
                                            vm = vm,
                                            listState = sessionsListState,
                                            searchQuery = sessionsSearchQuery,
                                            onSearchQueryChange = { sessionsSearchQuery = it },
                                            expandedFolders = sessionsExpandedFolders,
                                            onExpandedFoldersChange = { sessionsExpandedFolders = it },
                                        )
                                        AppScreen.FOLDERS -> FolderPickerScreen(
                                            state = state,
                                            vm = vm,
                                        )
                                        AppScreen.DIFF -> SessionDiffScreen(
                                            state = state,
                                            vm = vm,
                                        )
                                        AppScreen.EDITOR -> CodeEditorScreen(
                                            state = state,
                                            vm = vm,
                                        )
                                    }
                                }

                                }

                                // Static BottomNavBar (never hides/unhides or jumps on IME open/close)
                                if (isPrimaryTab) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onSizeChanged { staticNavBarHeightPx = it.height },
                                    ) {
                                        ClaudeBottomNavBar(
                                            current = state.screen,
                                            onNavigate = { vm.navigate(it) },
                                        )
                                    }
                                }
                            }

                            }

                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .statusBarsPadding()
                                    .padding(top = 82.dp, start = 20.dp, end = 20.dp),
                            ) { data ->
                                val colors = androidx.compose.material3.MaterialTheme.colorScheme
                                androidx.compose.material3.Surface(
                                    color = colors.surfaceVariant,
                                    contentColor = colors.onSurface,
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                                    shadowElevation = 6.dp,
                                    modifier = Modifier.border(
                                        1.dp,
                                        colors.outline,
                                        androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                                    ),
                                ) {
                                    androidx.compose.material3.Text(
                                        text = data.visuals.message,
                                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                        color = colors.onSurface,
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                                    )
                                }
                            }
                        }
                    }

                    }

                    if (showLaunchSplash) {
                        LaunchSplashOverlay(onFinished = { showLaunchSplash = false })
                    }
                }

                if (state.showModelPicker) {
                    ModelPickerSheet(state = state, vm = vm)
                }
                if (state.showAgentPicker) {
                    AgentPickerSheet(state = state, vm = vm)
                }
                if (state.showVariantPicker) {
                    VariantPickerSheet(state = state, vm = vm)
                }
                if (state.showUndoPicker) {
                    UndoPickerSheet(state = state, vm = vm)
                }
                if (state.showPluginsSheet) {
                    PluginsManagerSheet(state = state, vm = vm)
                }
                val externalCtx = androidx.compose.ui.platform.LocalContext.current
                LaunchedEffect(Unit) {
                    vm.externalOpenEvents.collect { req ->
                        runCatching {
                            val isApkInstall = !req.share &&
                                req.mimeType.equals("application/vnd.android.package-archive", ignoreCase = true)
                            if (isApkInstall &&
                                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                                !externalCtx.packageManager.canRequestPackageInstalls()
                            ) {
                                vm.showToast("Enable 'Install unknown apps', then tap the APK again")
                                val settingsIntent = Intent(
                                    android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    android.net.Uri.parse("package:${externalCtx.packageName}"),
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                externalCtx.startActivity(settingsIntent)
                                return@collect
                            }
                            val uri = FileProvider.getUriForFile(
                                externalCtx,
                                "${externalCtx.packageName}.fileprovider",
                                req.file,
                            )
                            val intent = if (req.share) {
                                Intent(Intent.ACTION_SEND).apply {
                                    type = req.mimeType
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    clipData = android.content.ClipData.newRawUri(req.file.name, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            } else {
                                Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, req.mimeType)
                                    clipData = android.content.ClipData.newRawUri(req.file.name, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            }
                            val launch = if (req.chooser || req.share) {
                                Intent.createChooser(intent, if (req.share) "Share file" else "Open with")
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            } else {
                                intent
                            }
                            externalCtx.startActivity(launch)
                        }.onFailure {
                            vm.showToast("No app found to open ${req.file.name}")
                        }
                    }
                }
                state.pendingPermissions.firstOrNull()?.let { pending ->
                    PermissionSheet(req = pending, vm = vm)
                }
                state.passwordPromptServer?.let { srv ->
                    var passInput by remember(srv.id) { mutableStateOf("") }
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { vm.dismissServerPasswordPrompt() },
                        title = { androidx.compose.material3.Text("Password Required") },
                        text = {
                            androidx.compose.foundation.layout.Column(
                                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                            ) {
                                androidx.compose.material3.Text(
                                    text = "${srv.name} (${srv.url})",
                                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                state.passwordPromptError?.let { err ->
                                    androidx.compose.material3.Text(
                                        text = err,
                                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                        color = com.darkboyjyoti.opencode.ui.theme.CoralError,
                                    )
                                }
                                androidx.compose.material3.OutlinedTextField(
                                    value = passInput,
                                    onValueChange = { passInput = it },
                                    label = { androidx.compose.material3.Text("Server Password") },
                                    singleLine = true,
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        },
                        confirmButton = {
                            androidx.compose.material3.Button(
                                onClick = { vm.submitServerPasswordPrompt(passInput) },
                                enabled = !srv.isTermuxLocal || passInput.isNotBlank(),
                            ) { androidx.compose.material3.Text("Connect") }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(
                                onClick = { vm.dismissServerPasswordPrompt() },
                            ) { androidx.compose.material3.Text("Cancel") }
                        },
                    )
                }
                state.connectionErrorDialog?.let { (title, message) ->
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { vm.dismissConnectionErrorDialog() },
                        title = { androidx.compose.material3.Text("Connection Failed · $title") },
                        text = {
                            androidx.compose.material3.Text(
                                text = message,
                                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        confirmButton = {
                            androidx.compose.material3.Button(
                                onClick = {
                                    vm.dismissConnectionErrorDialog()
                                    vm.connectAndLoad(autoStartIfDown = false, showErrors = true)
                                },
                            ) { androidx.compose.material3.Text("Retry") }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(
                                onClick = { vm.dismissConnectionErrorDialog() },
                            ) { androidx.compose.material3.Text("Close") }
                        },
                    )
                }
                if (state.setupStep != com.darkboyjyoti.opencode.ui.SetupStep.NONE) {
                    com.darkboyjyoti.opencode.ui.screens.OnboardingWizardModal(
                        state = state,
                        vm = vm,
                        hasNotificationPermission = hasNotifPermission,
                        onRequestNotificationPermission = requestNotifPermission,
                        onRequestTermuxPermission = requestTermuxPermission,
                    )
                }
                if (state.appUpdate.showModal && state.setupStep == com.darkboyjyoti.opencode.ui.SetupStep.NONE) {
                    com.darkboyjyoti.opencode.ui.screens.AppUpdateModal(
                        updateState = state.appUpdate,
                        vm = vm,
                    )
                }
            }
        }
    }
}



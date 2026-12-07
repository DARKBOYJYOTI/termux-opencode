package com.darkboyjyoti.opencode

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.darkboyjyoti.opencode.ui.screens.VariantPickerSheet
import com.darkboyjyoti.opencode.ui.theme.OpenCodeTheme
import com.darkboyjyoti.opencode.ui.theme.resolveIsDarkTheme
import kotlinx.coroutines.launch

private fun AppScreen.tabOrder(): Int = when (this) {
    AppScreen.CHAT -> 0
    AppScreen.MCPS -> 1
    AppScreen.SKILLS -> 2
    AppScreen.TERMINAL -> 3
    AppScreen.SETTINGS -> 4
    AppScreen.SESSIONS -> 5
    AppScreen.CONNECT -> 6
    AppScreen.FOLDERS -> 7
    AppScreen.DIFF -> 8
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val vm: MainViewModel = viewModel()
            val state by vm.state.collectAsStateWithLifecycle()
            val drawerState = rememberDrawerState(DrawerValue.Closed)
            val scope = rememberCoroutineScope()
            val snackbarHostState = remember { SnackbarHostState() }
            val lifecycleOwner = LocalLifecycleOwner.current
            val keyboardController = LocalSoftwareKeyboardController.current
            val focusManager = LocalFocusManager.current
            var lastBackMs by remember { mutableLongStateOf(0L) }

            val isDark = resolveIsDarkTheme(state.settings.themeMode)
            val useDarkStatusBar = isDark || state.screen == AppScreen.TERMINAL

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
            LaunchedEffect(drawerState.targetValue) {
                if (drawerState.targetValue == DrawerValue.Open) {
                    keyboardController?.hide()
                    focusManager.clearFocus()
                    vm.refreshSessionsOnly()
                }
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                vm.onTermuxPermissionResult(granted)
            }

            val notifLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            DisposableEffect(lifecycleOwner) {
                val obs = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> vm.setForeground(true)
                        Lifecycle.Event.ON_PAUSE -> vm.setForeground(false)
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(obs)
                onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
            }

            BackHandler(enabled = true) {
                when {
                    drawerState.isOpen -> scope.launch { drawerState.close() }
                    state.screen == AppScreen.CHAT && state.openedChatFromAllSessions -> vm.returnToAllSessions()
                    state.screen != AppScreen.CHAT -> vm.navigate(AppScreen.CHAT)
                    else -> {
                        val now = System.currentTimeMillis()
                        if (now - lastBackMs < 2000L) {
                            finish()
                        } else {
                            lastBackMs = now
                            scope.launch { snackbarHostState.showSnackbar("Press back again to exit") }
                        }
                    }
                }
            }

            val requestTermuxPermission = {
                permissionLauncher.launch(TermuxBridge.RUN_COMMAND_PERMISSION)
            }

            LaunchedEffect(state.toastMessage) {
                state.toastMessage?.let {
                    snackbarHostState.showSnackbar(it)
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
                    ModalNavigationDrawer(
                        drawerState = drawerState,
                        gesturesEnabled = (state.screen == AppScreen.CHAT) || drawerState.isOpen,
                        drawerContent = {
                            if (drawerState.isOpen || drawerState.targetValue == DrawerValue.Open) {
                                SessionDrawerContent(
                                    state = state,
                                    vm = vm,
                                    onCloseDrawer = { scope.launch { drawerState.close() } },
                                )
                            } else {
                                androidx.compose.material3.ModalDrawerSheet(
                                    drawerContainerColor = androidx.compose.material3.MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxSize(),
                                ) {}
                            }
                        },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                        ) {
                            val openDrawer = {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                                scope.launch { drawerState.open() }
                                Unit
                            }

                            Column(modifier = Modifier.fillMaxSize()) {
                                AnimatedContent(
                                    targetState = state.screen,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    transitionSpec = {
                                        val primaryTabs = setOf(
                                            AppScreen.CHAT,
                                            AppScreen.MCPS,
                                            AppScreen.SKILLS,
                                            AppScreen.TERMINAL,
                                            AppScreen.SETTINGS,
                                        )
                                        val bothPrimary = targetState in primaryTabs && initialState in primaryTabs
                                        val slideSpring = androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntOffset>(
                                            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                                            stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                                        )
                                        if (!bothPrimary) {
                                            fadeIn(tween(150, easing = FastOutSlowInEasing)) togetherWith
                                                fadeOut(tween(100, easing = FastOutSlowInEasing))
                                        } else {
                                            val forward = targetState.tabOrder() > initialState.tabOrder()
                                            if (forward) {
                                                (slideInHorizontally(slideSpring) { it / 16 } + fadeIn(tween(150))) togetherWith
                                                    (slideOutHorizontally(slideSpring) { -it / 16 } + fadeOut(tween(100)))
                                            } else {
                                                (slideInHorizontally(slideSpring) { -it / 16 } + fadeIn(tween(150))) togetherWith
                                                    (slideOutHorizontally(slideSpring) { it / 16 } + fadeOut(tween(100)))
                                            }
                                        }.using(SizeTransform(clip = false))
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
                                    }
                                }

                                // Isolated BottomNavBar slot: reads WindowInsets.ime locally so IME frames NEVER recompose MainActivity/ChatScreen!
                                BottomNavBarSlot(
                                    visible = isPrimaryTab,
                                    current = state.screen,
                                    onNavigate = { vm.navigate(it) },
                                )
                            }

                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .statusBarsPadding()
                                    .padding(top = 62.dp, start = 20.dp, end = 20.dp),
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
                state.pendingPermissions.firstOrNull()?.let { pending ->
                    PermissionSheet(req = pending, vm = vm)
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun BottomNavBarSlot(
    visible: Boolean,
    current: AppScreen,
    onNavigate: (AppScreen) -> Unit,
) {
    val density = LocalDensity.current
    val imeThresholdPx = with(density) { 28.dp.roundToPx() }
    val isKeyboardOpen = WindowInsets.ime.getBottom(density) > imeThresholdPx
    val barSpring = androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntSize>(
        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
    )
    AnimatedVisibility(
        visible = visible && !isKeyboardOpen,
        enter = fadeIn(tween(140)) + androidx.compose.animation.expandVertically(barSpring),
        exit = fadeOut(tween(90)) + androidx.compose.animation.shrinkVertically(barSpring),
    ) {
        ClaudeBottomNavBar(
            current = current,
            onNavigate = onNavigate,
        )
    }
}

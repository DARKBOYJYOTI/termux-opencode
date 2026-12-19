package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.ui.draw.rotate
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.runtime.saveable.rememberSaveable
import com.darkboyjyoti.opencode.data.ServerProfile
import com.darkboyjyoti.opencode.data.TermuxBridge
import com.darkboyjyoti.opencode.data.ThemeMode
import com.darkboyjyoti.opencode.ui.AppScreen
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.ConnectionState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.theme.AmberWarn
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily
import com.darkboyjyoti.opencode.ui.theme.claudeSwitchColors

private enum class SettingsSubPage(val title: String) {
    VOICE("Voice & Speech"),
    DEBIAN("Debian Environment"),
    AI_PERMISSIONS("AI & Android Permissions"),
    MEMORY("Memory & Automation"),
    PROVIDERS("Providers & Advanced"),
    APPEARANCE("Appearance & Feedback"),
    SYSTEM("System & Stability"),
    ABOUT("About & Updates"),
}

@Composable
fun SettingsScreen(
    state: AppUiState,
    vm: MainViewModel,
    onOpenDrawer: () -> Unit,
    onRequestTermuxPermission: () -> Unit,
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val colors = MaterialTheme.colorScheme

    var activeSubPage by rememberSaveable { mutableStateOf<SettingsSubPage?>(null) }
    val hubScrollState = rememberScrollState()
    val subPageScope = rememberCoroutineScope()
    val subPageBackProgress = remember { androidx.compose.animation.core.Animatable(0f) }
    PredictiveBackHandler(enabled = activeSubPage != null) { progress ->
        try {
            progress.collect { event ->
                subPageBackProgress.snapTo(event.progress)
            }
            subPageBackProgress.snapTo(0f)
            activeSubPage = null
        } catch (e: CancellationException) {
            subPageScope.launch {
                subPageBackProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.84f, stiffness = 480f),
                )
            }
            throw e
        }
    }

    var showAdvanced by remember { mutableStateOf(false) }
    var editingServer by remember { mutableStateOf<ServerProfile?>(null) }
    var deletingServer by remember { mutableStateOf<ServerProfile?>(null) }
    var showLanWarningDialog by remember { mutableStateOf(false) }
    var addingServer by remember { mutableStateOf(false) }
    var showLocalEnvModal by remember { mutableStateOf(false) }
    var confirmRemoveEnv by remember { mutableStateOf(false) }
    var showAiPermissions by remember { mutableStateOf(false) }
    var showAiPromptEditor by remember { mutableStateOf(false) }
    var phantomInfo by remember { mutableStateOf(com.darkboyjyoti.opencode.data.PhantomProcessHelper.inspect(ctx)) }
    var showPhantomGuide by remember { mutableStateOf(false) }
    val aiPolicies by com.darkboyjyoti.opencode.data.AiPermissionManager.policies.collectAsStateWithLifecycle()
    var selectedBundleIds by remember {
        mutableStateOf(
            com.darkboyjyoti.opencode.data.StandaloneRuntime.DEFAULT_PACKAGE_BUNDLES
                .filter { it.defaultSelected }
                .map { it.id }
                .toSet()
        )
    }

    LaunchedEffect(Unit) {
        com.darkboyjyoti.opencode.data.VoiceInputManager.init(ctx)
        com.darkboyjyoti.opencode.data.EdgeTtsManager.init(ctx)
        com.darkboyjyoti.opencode.data.MemoryManager.init(ctx)
        com.darkboyjyoti.opencode.data.SchedulerManager.init(ctx)
        vm.probeAllServers()
        vm.refreshStandaloneStatus()
    }

    val hubVoiceProvider by com.darkboyjyoti.opencode.data.VoiceInputManager.provider.collectAsStateWithLifecycle()
    val hubGeminiModel by com.darkboyjyoti.opencode.data.VoiceInputManager.geminiModel.collectAsStateWithLifecycle()
    val hubTtsEngine by com.darkboyjyoti.opencode.data.EdgeTtsManager.engine.collectAsStateWithLifecycle()
    val memGlobalEnabled by com.darkboyjyoti.opencode.data.MemoryManager.globalEnabled.collectAsStateWithLifecycle()
    val memRequireApproval by com.darkboyjyoti.opencode.data.MemoryManager.requireApproval.collectAsStateWithLifecycle()
    val memUserProfile by com.darkboyjyoti.opencode.data.MemoryManager.userProfile.collectAsStateWithLifecycle()
    val memAgentNotes by com.darkboyjyoti.opencode.data.MemoryManager.agentMemory.collectAsStateWithLifecycle()
    val memTopics by com.darkboyjyoti.opencode.data.MemoryManager.topics.collectAsStateWithLifecycle()
    val memPendingWrites by com.darkboyjyoti.opencode.data.MemoryManager.pendingWrites.collectAsStateWithLifecycle()
    val scheduledTasks by com.darkboyjyoti.opencode.data.SchedulerManager.tasks.collectAsStateWithLifecycle()
    val heartbeatConfig by com.darkboyjyoti.opencode.data.SchedulerManager.heartbeat.collectAsStateWithLifecycle()

    var editingCoreTarget by remember { mutableStateOf<String?>(null) } // "user" or "memory"
    var editingCoreDraft by remember { mutableStateOf("") }
    var editingTopicOriginalName by remember { mutableStateOf<String?>(null) } // null = closed, "" = new, non-empty = edit
    var editingTopicNameDraft by remember { mutableStateOf("") }
    var editingTopicContentDraft by remember { mutableStateOf("") }
    var deletingTopicName by remember { mutableStateOf<String?>(null) }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var editingTaskId by remember { mutableStateOf<String?>(null) }
    var taskNameDraft by remember { mutableStateOf("") }
    var taskKindDraft by remember { mutableStateOf("daily") } // "once" | "daily" | "interval"
    var taskModeDraft by remember { mutableStateOf("reminder") } // "reminder" | "agent"
    var taskTimeOrMinsDraft by remember { mutableStateOf("") }
    var taskPromptDraft by remember { mutableStateOf("") }
    var showHeartbeatEditor by remember { mutableStateOf(false) }
    var heartbeatChecklistDraft by remember { mutableStateOf("") }

    val density = LocalDensity.current
    val sortedServers = remember(state.settings.servers) {
        state.settings.servers.sortedByDescending { it.isPinned }
    }
    val activeServer = state.settings.activeServer

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        AnimatedContent(
            targetState = activeSubPage,
            transitionSpec = {
                fadeIn(tween(durationMillis = 110))
                    .togetherWith(fadeOut(tween(durationMillis = 80)))
                    .using(SizeTransform(clip = false))
            },
            label = "settings_header_shared_axis",
        ) { headerPage ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = if (headerPage != null) 8.dp else 20.dp, end = 14.dp, top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    if (headerPage != null) {
                        IconButton(onClick = { activeSubPage = null }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to Settings",
                                tint = colors.onBackground,
                            )
                        }
                    }
                    Text(
                        text = headerPage?.title ?: "Settings",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (headerPage == null) {
                    com.darkboyjyoti.opencode.ui.components.RefreshingChromeButton(
                        isRefreshing = state.isRefreshingSettings,
                        onClick = {
                            vm.refreshOpenCodeSettings()
                            vm.probeAllServers()
                        },
                    )
                }
            }
        }

        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                AnimatedContent(
                    targetState = activeSubPage,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .graphicsLayer {
                            val rawP = subPageBackProgress.value
                            if (rawP > 0f && activeSubPage != null) {
                                val p = rawP.coerceIn(0f, 1f)
                                translationX = p * 48.dp.toPx()
                                val sc = 1f - (p * 0.04f)
                                scaleX = sc
                                scaleY = sc
                                alpha = 1f - (p * 0.14f)
                            }
                        },
                        transitionSpec = {
                            fadeIn(tween(durationMillis = 110))
                                .togetherWith(fadeOut(tween(durationMillis = 80)))
                                .using(SizeTransform(clip = false))
                        },
                        label = "settings_subpage",
                    ) { page ->
                    val pageScrollState = if (page == null) hubScrollState else rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(pageScrollState)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // ── Multi-Server Manager (stays outside on Main Settings Hub) ──
                        if (page == null) {
                        Surface(
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.outline, RoundedCornerShape(18.dp)),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("Servers", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                                    Surface(
                                        color = colors.primaryContainer,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { addingServer = true },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(Icons.Rounded.Add, null, tint = colors.primary, modifier = Modifier.size(15.dp))
                                            Text("Add", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = colors.primary)
                                        }
                                    }
                                }

                                sortedServers.forEach { srv ->
                                    val isActive = srv.id == state.settings.activeServerId
                                    val isDefault = srv.id == state.settings.defaultServerId
                                    val liveStatus = if (isActive) {
                                        state.connection
                                    } else {
                                        state.serverStatuses[srv.id] ?: ConnectionState.DISCONNECTED
                                    }
                                    val dotColor = when (liveStatus) {
                                        ConnectionState.CONNECTED -> EmeraldOk
                                        ConnectionState.CONNECTING -> AmberWarn
                                        ConnectionState.DISCONNECTED -> CoralError
                                    }
                                    var menuExpanded by remember(srv.id) { mutableStateOf(false) }
                                    Surface(
                                        color = if (isActive) colors.primaryContainer.copy(alpha = 0.55f) else colors.background,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(
                                                width = if (isActive) 1.4.dp else 1.dp,
                                                color = if (isActive) colors.primary else colors.outline,
                                                shape = RoundedCornerShape(14.dp),
                                            )
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                if (!isActive || state.connection != ConnectionState.CONNECTED) {
                                                    vm.switchServer(srv.id)
                                                }
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 14.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(9.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor)
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Text(
                                                        text = srv.name,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                                        color = colors.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false),
                                                    )
                                                    if (srv.isPinned) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.PushPin,
                                                            contentDescription = "Pinned",
                                                            tint = colors.primary,
                                                            modifier = Modifier.size(13.dp),
                                                        )
                                                    }
                                                    if (isDefault) {
                                                        Surface(
                                                            color = colors.secondaryContainer,
                                                            shape = RoundedCornerShape(6.dp),
                                                        ) {
                                                            Text(
                                                                text = "Default",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = colors.primary,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                                Text(
                                                    text = srv.url,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                    color = colors.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Box {
                                                IconButton(
                                                    onClick = { menuExpanded = true },
                                                    modifier = Modifier.size(34.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.MoreVert,
                                                        contentDescription = "Server options",
                                                        tint = colors.onSurfaceVariant,
                                                        modifier = Modifier.size(19.dp),
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = menuExpanded,
                                                    onDismissRequest = { menuExpanded = false },
                                                    shape = RoundedCornerShape(16.dp),
                                                    containerColor = colors.surface,
                                                    tonalElevation = 0.dp,
                                                    shadowElevation = 6.dp,
                                                    border = BorderStroke(1.dp, colors.outline),
                                                ) {
                                                    DropdownMenuItem(
                                                        text = { Text(if (srv.isPinned) "Unpin" else "Pin to top") },
                                                        leadingIcon = {
                                                            Icon(
                                                                imageVector = Icons.Rounded.PushPin,
                                                                contentDescription = null,
                                                                tint = if (srv.isPinned) colors.primary else colors.onSurfaceVariant,
                                                                modifier = Modifier.size(18.dp),
                                                            )
                                                        },
                                                        onClick = {
                                                            menuExpanded = false
                                                            vm.togglePinServer(srv.id)
                                                        },
                                                    )
                                                    if (!isDefault) {
                                                        DropdownMenuItem(
                                                            text = { Text("Set as default") },
                                                            leadingIcon = {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.StarOutline,
                                                                    contentDescription = null,
                                                                    tint = AmberWarn,
                                                                    modifier = Modifier.size(18.dp),
                                                                )
                                                            },
                                                            onClick = {
                                                                menuExpanded = false
                                                                vm.setDefaultServer(srv.id)
                                                            },
                                                        )
                                                    }
                                                    DropdownMenuItem(
                                                        text = { Text("Edit") },
                                                        leadingIcon = {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Edit,
                                                                contentDescription = null,
                                                                tint = colors.onSurfaceVariant,
                                                                modifier = Modifier.size(18.dp),
                                                            )
                                                        },
                                                        onClick = {
                                                            menuExpanded = false
                                                            editingServer = srv
                                                        },
                                                    )
                                                    if (state.settings.servers.size > 1) {
                                                        DropdownMenuItem(
                                                            text = { Text("Delete", color = CoralError) },
                                                            leadingIcon = {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.Delete,
                                                                    contentDescription = null,
                                                                    tint = CoralError,
                                                                    modifier = Modifier.size(18.dp),
                                                                )
                                                            },
                                                            onClick = {
                                                                menuExpanded = false
                                                                deletingServer = srv
                                                            },
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Dynamic Local Engine Controls (Start / Restart / Stop reflect live state)
                                if (activeServer?.isTermuxLocal == true) {
                                    val isEngineConnected = state.connection == ConnectionState.CONNECTED
                                    val isEngineStarting = state.connection == ConnectionState.CONNECTING
                                    HorizontalDivider(color = colors.outline.copy(alpha = 0.6f))
                                    Text("Built-in Local Engine (:4097)", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        Button(
                                            onClick = { vm.startTermuxServer() },
                                            enabled = !isEngineStarting,
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (colors.background.luminance() < 0.5f) Color.White else Color.Black,
                                                contentColor = if (colors.background.luminance() < 0.5f) Color.Black else Color.White,
                                            ),
                                        ) {
                                            if (isEngineStarting) {
                                                ClaudeWaveDots(
                                                    color = colors.onSurfaceVariant,
                                                    dotSize = 4.dp,
                                                    spacing = 2.5.dp,
                                                    travelDistance = 2.dp,
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text("Starting")
                                            } else {
                                                Text(if (isEngineConnected) "Restart" else "Start")
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { vm.stopTermuxServer() },
                                            enabled = isEngineConnected || isEngineStarting,
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = CoralError,
                                                disabledContentColor = colors.onSurfaceVariant.copy(alpha = 0.38f),
                                            ),
                                        ) { Text("Stop") }
                                    }
                                    ToggleRow("Auto-start local server on launch", state.settings.autoStartTermux) { vm.setAutoStart(it) }
                                    ToggleRow("Allow LAN access (0.0.0.0)", state.settings.allowLanAccess) { wantEnable ->
                                        if (wantEnable) showLanWarningDialog = true
                                        else vm.setAllowLanAccess(false)
                                    }
                                    if (state.settings.allowLanAccess) {
                                        val localPort = state.settings.servers.find { it.isTermuxLocal }
                                            ?.let { com.darkboyjyoti.opencode.data.extractPortFromUrl(it.url) }
                                            ?: state.settings.serverPort
                                        val lanIp = remember { detectLocalLanIpv4() }
                                        val lanUrl = "http://${lanIp ?: "0.0.0.0"}:$localPort"
                                        var copiedLan by remember { mutableStateOf(false) }
                                        val warnAmber = Color(0xFFF59E0B)
                                        Surface(
                                            color = warnAmber.copy(alpha = 0.10f),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, warnAmber.copy(alpha = 0.40f), RoundedCornerShape(12.dp)),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    text = "Security risk: Bound to 0.0.0.0 (all network interfaces). Use a strong password and avoid public Wi-Fi.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = warnAmber,
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Text(
                                                        text = "LAN URL: $lanUrl",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = colors.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    Surface(
                                                        color = colors.surface.copy(alpha = 0.7f),
                                                        shape = RoundedCornerShape(8.dp),
                                                        modifier = Modifier
                                                            .border(1.dp, colors.outline, RoundedCornerShape(8.dp))
                                                            .clickable {
                                                                clipboard.setText(AnnotatedString(lanUrl))
                                                                copiedLan = true
                                                            },
                                                    ) {
                                                        Text(
                                                            text = if (copiedLan) "Copied" else "Copy",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = colors.onSurface,
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // ── Organized Settings Hub Navigation List ─────────────
                        Surface(
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.outline, RoundedCornerShape(18.dp)),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                val voiceSub = buildString {
                                    if (hubVoiceProvider == com.darkboyjyoti.opencode.data.VoiceInputManager.PROVIDER_GEMINI) {
                                        append("Gemini STT")
                                        if (hubGeminiModel.isNotBlank()) append(" · $hubGeminiModel")
                                    } else {
                                        append("Android STT")
                                    }
                                    append(" · ")
                                    append(
                                        when (hubTtsEngine) {
                                            com.darkboyjyoti.opencode.data.EdgeTtsManager.ENGINE_GEMINI -> "Gemini TTS"
                                            com.darkboyjyoti.opencode.data.EdgeTtsManager.ENGINE_ANDROID -> "Android TTS"
                                            else -> "Edge TTS"
                                        }
                                    )
                                }
                                SettingsHubRow(
                                    title = "Appearance & Feedback",
                                    subtitle = "Theme mode, color palette, haptics & alerts",
                                    onClick = { activeSubPage = SettingsSubPage.APPEARANCE },
                                )
                                HorizontalDivider(color = colors.outline.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 16.dp))
                                SettingsHubRow(
                                    title = "Voice & Speech",
                                    subtitle = voiceSub,
                                    onClick = { activeSubPage = SettingsSubPage.VOICE },
                                )
                                HorizontalDivider(color = colors.outline.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 16.dp))
                                SettingsHubRow(
                                    title = "AI & Android Permissions",
                                    subtitle = "Android Bridge access & custom prompt",
                                    onClick = { activeSubPage = SettingsSubPage.AI_PERMISSIONS },
                                )
                                HorizontalDivider(color = colors.outline.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 16.dp))
                                val memHubSub = buildString {
                                    append(if (memGlobalEnabled) "Memory ON" else "Memory OFF")
                                    append(" · ${memTopics.size} topic${if (memTopics.size == 1) "" else "s"}")
                                    if (memPendingWrites.isNotEmpty()) {
                                        append(" · ${memPendingWrites.size} pending")
                                    }
                                }
                                SettingsHubRow(
                                    title = "Memory & Automation",
                                    subtitle = memHubSub,
                                    onClick = { activeSubPage = SettingsSubPage.MEMORY },
                                )
                                HorizontalDivider(color = colors.outline.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 16.dp))
                                val provSub = if (state.integrations.isNotEmpty()) {
                                    "${state.integrations.count { it.connected }}/${state.integrations.size} connected · ${state.models.size} models"
                                } else {
                                    "Connect providers & advanced server options"
                                }
                                SettingsHubRow(
                                    title = "Providers & Advanced",
                                    subtitle = provSub,
                                    onClick = { activeSubPage = SettingsSubPage.PROVIDERS },
                                )
                                HorizontalDivider(color = colors.outline.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 16.dp))
                                val envReadyHub = state.standaloneEnv.isBootstrapped && state.standaloneEnv.isOpenCodeInstalled
                                SettingsHubRow(
                                    title = "Debian Environment",
                                    subtitle = if (envReadyHub) "Ready · Proot Linux & OpenCode" else "Setup required",
                                    onClick = { activeSubPage = SettingsSubPage.DEBIAN },
                                )
                                HorizontalDivider(color = colors.outline.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 16.dp))
                                val ppkHubOk = phantomInfo.status != com.darkboyjyoti.opencode.data.PhantomProcessStatus.ACTIVE
                                SettingsHubRow(
                                    title = "System & Stability",
                                    subtitle = if (ppkHubOk) "Keep Alive · Screen On · PPK OK" else "Keep Alive · Screen On · PPK Action needed",
                                    onClick = { activeSubPage = SettingsSubPage.SYSTEM },
                                )
                                HorizontalDivider(color = colors.outline.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 16.dp))
                                val aboutSub = when {
                                    state.appUpdate.updateInfo != null -> "Update available: ${state.appUpdate.updateInfo.versionTag} · Tap to view"
                                    else -> "${com.darkboyjyoti.opencode.data.AppUpdateManager.fullVersionLabel} · Help, ToS & Updates"
                                }
                                SettingsHubRow(
                                    title = "About & Updates",
                                    subtitle = aboutSub,
                                    onClick = { activeSubPage = SettingsSubPage.ABOUT },
                                )
                            }
                        }
                        } // end activeSubPage == null

                        // ── Memory & Automation Sub-Page ──
                        if (page == SettingsSubPage.MEMORY) {
                        SectionCard("Persistent Memory") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "Enable Persistent Memory",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.onSurface,
                                    )
                                    Text(
                                        "Injects compact memory ONCE on Turn 1 (zero extra tokens on follow-up turns). Toggle per chat anytime with the brain icon in Chat.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Switch(
                                    checked = memGlobalEnabled,
                                    onCheckedChange = { com.darkboyjyoti.opencode.data.MemoryManager.setGlobalEnabled(ctx, it) },
                                    colors = claudeSwitchColors(),
                                )
                            }
                            HorizontalDivider(color = colors.outline.copy(alpha = 0.35f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "Approve Before AI Saves",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.onSurface,
                                    )
                                    Text(
                                        "Stage AI memory edits here for your review before writing to disk.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Switch(
                                    checked = memRequireApproval,
                                    onCheckedChange = { com.darkboyjyoti.opencode.data.MemoryManager.setRequireApproval(ctx, it) },
                                    colors = claudeSwitchColors(),
                                )
                            }
                        }

                        if (memPendingWrites.isNotEmpty()) {
                            SectionCard("Pending AI Memory Edits (${memPendingWrites.size})") {
                                memPendingWrites.forEach { item ->
                                    Surface(
                                        color = colors.background,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, AmberWarn.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            val actionBadge = when {
                                                item.isDelete -> "DELETE"
                                                item.append -> "APPEND"
                                                else -> "REPLACE"
                                            }
                                            Text(
                                                text = "$actionBadge · ${item.target}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (item.isDelete) CoralError else AmberWarn,
                                            )
                                            if (!item.isDelete && item.content.isNotBlank()) {
                                                Text(
                                                    text = item.content,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.onSurface,
                                                    maxLines = 5,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                            ) {
                                                OutlinedButton(
                                                    onClick = { com.darkboyjyoti.opencode.data.MemoryManager.rejectPending(ctx, item.id) },
                                                    shape = RoundedCornerShape(12.dp),
                                                ) { Text("Reject") }
                                                Button(
                                                    onClick = {
                                                        val res = com.darkboyjyoti.opencode.data.MemoryManager.approvePending(ctx, item.id)
                                                        vm.showToast(res)
                                                    },
                                                    shape = RoundedCornerShape(12.dp),
                                                ) { Text("Approve") }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SectionCard("Core Memory (Turn-1 Context)") {
                            // USER.md
                            Surface(
                                color = colors.background,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("USER.md (Profile & Preferences)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                                            Text(
                                                "${memUserProfile.length} / ${com.darkboyjyoti.opencode.data.MemoryManager.USER_MAX_CHARS} chars",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onSurfaceVariant,
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            IconButton(onClick = {
                                                editingCoreTarget = "user"
                                                editingCoreDraft = memUserProfile
                                            }) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Edit USER.md", tint = colors.primary, modifier = Modifier.size(19.dp))
                                            }
                                            if (memUserProfile.isNotBlank()) {
                                                IconButton(onClick = {
                                                    com.darkboyjyoti.opencode.data.MemoryManager.delete(ctx, "user", fromAi = false)
                                                    vm.showToast("Cleared USER.md")
                                                }) {
                                                    Icon(Icons.Rounded.Delete, contentDescription = "Clear USER.md", tint = CoralError, modifier = Modifier.size(19.dp))
                                                }
                                            }
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { (memUserProfile.length.toFloat() / com.darkboyjyoti.opencode.data.MemoryManager.USER_MAX_CHARS).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)),
                                    )
                                    Text(
                                        text = memUserProfile.ifBlank { "Empty — tap Edit to add your name, language, or style preferences." },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (memUserProfile.isBlank()) colors.onSurfaceVariant else colors.onSurface,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            // MEMORY.md
                            Surface(
                                color = colors.background,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("MEMORY.md (Project & Workflow Facts)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                                            Text(
                                                "${memAgentNotes.length} / ${com.darkboyjyoti.opencode.data.MemoryManager.MEMORY_MAX_CHARS} chars",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onSurfaceVariant,
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            IconButton(onClick = {
                                                editingCoreTarget = "memory"
                                                editingCoreDraft = memAgentNotes
                                            }) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Edit MEMORY.md", tint = colors.primary, modifier = Modifier.size(19.dp))
                                            }
                                            if (memAgentNotes.isNotBlank()) {
                                                IconButton(onClick = {
                                                    com.darkboyjyoti.opencode.data.MemoryManager.delete(ctx, "memory", fromAi = false)
                                                    vm.showToast("Cleared MEMORY.md")
                                                }) {
                                                    Icon(Icons.Rounded.Delete, contentDescription = "Clear MEMORY.md", tint = CoralError, modifier = Modifier.size(19.dp))
                                                }
                                            }
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { (memAgentNotes.length.toFloat() / com.darkboyjyoti.opencode.data.MemoryManager.MEMORY_MAX_CHARS).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)),
                                    )
                                    Text(
                                        text = memAgentNotes.ifBlank { "Empty — durable project notes or recurring facts saved here." },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (memAgentNotes.isBlank()) colors.onSurfaceVariant else colors.onSurface,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        SectionCard("Topic Notes (On-Demand · Zero Token Cost)") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Deep notes loaded only when requested via `opencode-memory`.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                FilledTonalButton(
                                    onClick = {
                                        editingTopicOriginalName = ""
                                        editingTopicNameDraft = ""
                                        editingTopicContentDraft = ""
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add")
                                }
                            }
                            if (memTopics.isEmpty()) {
                                Text(
                                    "No topic notes yet. Tap Add to create one.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            } else {
                                memTopics.forEach { topic ->
                                    Surface(
                                        color = colors.background,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = "${topic.name}.md",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.onSurface,
                                                )
                                                Text(
                                                    text = topic.content.ifBlank { "(empty)" },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "${topic.content.length} / ${com.darkboyjyoti.opencode.data.MemoryManager.TOPIC_MAX_CHARS} chars",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.onSurfaceVariant.copy(alpha = 0.75f),
                                                )
                                            }
                                            IconButton(onClick = {
                                                editingTopicOriginalName = topic.name
                                                editingTopicNameDraft = topic.name
                                                editingTopicContentDraft = topic.content
                                            }) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Edit topic", tint = colors.primary, modifier = Modifier.size(19.dp))
                                            }
                                            IconButton(onClick = { deletingTopicName = topic.name }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Delete topic", tint = CoralError, modifier = Modifier.size(19.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SectionCard("Scheduled Tasks (${scheduledTasks.size})") {
                            val tzLabel = remember {
                                val fmt = if (com.darkboyjyoti.opencode.data.DeviceTimeHelper.is24Hour(ctx)) "24-hour" else "12-hour"
                                "${com.darkboyjyoti.opencode.data.DeviceTimeHelper.ianaZoneId()} (${com.darkboyjyoti.opencode.data.DeviceTimeHelper.utcOffsetLabel()}) · $fmt"
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Timezone: $tzLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.primary,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = "Reminders use 0 AI tokens; Agent tasks run prompts automatically.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                FilledTonalButton(
                                    onClick = {
                                        editingTaskId = null
                                        taskNameDraft = ""
                                        taskKindDraft = "daily"
                                        taskModeDraft = "reminder"
                                        taskTimeOrMinsDraft = com.darkboyjyoti.opencode.data.DeviceTimeHelper.formatTime(ctx, 9, 0)
                                        taskPromptDraft = ""
                                        showAddTaskDialog = true
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add")
                                }
                            }
                            if (scheduledTasks.isEmpty()) {
                                Text(
                                    "No scheduled tasks yet. Tap Add to create one.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            } else {
                                scheduledTasks.forEach { task ->
                                    Surface(
                                        color = colors.background,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = task.name,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colors.onSurface,
                                                    )
                                                    val nextText = if (task.enabled && task.nextRunAtMs > 0L) {
                                                        "Next: ${com.darkboyjyoti.opencode.data.DeviceTimeHelper.formatDateTime(ctx, task.nextRunAtMs)}"
                                                    } else "Paused / completed"
                                                    Text(
                                                        text = "${task.kind.uppercase()} · ${if (task.mode == "agent") "AI Agent" else "Reminder (0 tokens)"} · $nextText",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.onSurfaceVariant,
                                                    )
                                                }
                                                Switch(
                                                    checked = task.enabled,
                                                    onCheckedChange = { com.darkboyjyoti.opencode.data.SchedulerManager.toggleTask(ctx, task.id, it) },
                                                    colors = claudeSwitchColors(),
                                                )
                                            }
                                            Text(
                                                text = task.prompt,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End,
                                            ) {
                                                IconButton(onClick = {
                                                    editingTaskId = task.id
                                                    taskNameDraft = task.name
                                                    taskKindDraft = task.kind
                                                    taskModeDraft = task.mode
                                                    taskTimeOrMinsDraft = when (task.kind) {
                                                        "interval" -> task.intervalMinutes.toString()
                                                        else -> com.darkboyjyoti.opencode.data.DeviceTimeHelper.formatTime(ctx, task.hourOfDay, task.minute)
                                                    }
                                                    taskPromptDraft = task.prompt
                                                    showAddTaskDialog = true
                                                }) {
                                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit task", tint = colors.primary, modifier = Modifier.size(18.dp))
                                                }
                                                IconButton(onClick = {
                                                    com.darkboyjyoti.opencode.data.SchedulerManager.deleteTask(ctx, task.id)
                                                    vm.showToast("Deleted '${task.name}'")
                                                }) {
                                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete task", tint = CoralError, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SectionCard("Heartbeat (Periodic Check-In)") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "Enable Heartbeat",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.onSurface,
                                    )
                                    Text(
                                        "Periodically checks HEARTBEAT.md. Replies [SILENT] when nothing needs attention.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Switch(
                                    checked = heartbeatConfig.enabled,
                                    onCheckedChange = { com.darkboyjyoti.opencode.data.SchedulerManager.updateHeartbeat(ctx, enabled = it) },
                                    colors = claudeSwitchColors(),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                listOf(15, 30, 60, 120).forEach { mins ->
                                    val selected = heartbeatConfig.intervalMinutes == mins
                                    Surface(
                                        color = if (selected) colors.primaryContainer else colors.background,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, if (selected) colors.primary else colors.outline),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                com.darkboyjyoti.opencode.data.SchedulerManager.updateHeartbeat(ctx, intervalMinutes = mins)
                                            },
                                    ) {
                                        Text(
                                            text = if (mins >= 60) "${mins / 60}h" else "${mins}m",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                            Surface(
                                color = colors.background,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("HEARTBEAT.md", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                                        Text(
                                            text = heartbeatConfig.checklist.ifBlank { "Empty — tap Edit to add periodic checks." },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (heartbeatConfig.lastStatus.isNotBlank()) {
                                            Text(
                                                text = "Last: ${heartbeatConfig.lastStatus}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.primary,
                                            )
                                        }
                                    }
                                    IconButton(onClick = {
                                        heartbeatChecklistDraft = heartbeatConfig.checklist
                                        showHeartbeatEditor = true
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit HEARTBEAT.md", tint = colors.primary, modifier = Modifier.size(19.dp))
                                    }
                                }
                            }
                        }
                            Surface(
                                onClick = { showAiPromptEditor = true },
                                color = colors.surfaceVariant,
                                shape = RoundedCornerShape(16.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = "AI Instructions (AGENTS.md)",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.onSurface,
                                        )
                                        Text(
                                            text = "Edit global custom prompt loaded in every chat session",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                    Surface(
                                        color = colors.secondaryContainer,
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Text(
                                            text = "Edit",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        } // end MEMORY

                        // ── Inline Debian Environment Controls (clean single-option layout) ──
                        if (page == SettingsSubPage.DEBIAN) {
                            LaunchedEffect(Unit) {
                                vm.checkStandaloneOpenCodeUpdate(force = false)
                            }
                            val env = state.standaloneEnv
                            val envReady = env.isBootstrapped && env.isOpenCodeInstalled
                            val isDarkTheme = colors.background.luminance() < 0.5f
                            val primaryActionEnabled = !envReady || (!state.isCheckingStandaloneUpdate && state.hasStandaloneOpenCodeUpgrade)
                            val primaryActionLabel = when {
                                !envReady -> "Install"
                                state.isCheckingStandaloneUpdate -> "Checking for updates..."
                                state.hasStandaloneOpenCodeUpgrade -> if (state.latestStandaloneOpenCodeVersion.isNotBlank()) {
                                    "Upgrade to v${state.latestStandaloneOpenCodeVersion}"
                                } else "Upgrade"
                                else -> "Up to date"
                            }

                            Surface(
                                color = colors.surfaceVariant,
                                shape = RoundedCornerShape(18.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        state.standaloneBusy -> AmberWarn
                                                        envReady -> EmeraldOk
                                                        else -> colors.onSurfaceVariant.copy(alpha = 0.45f)
                                                    }
                                                )
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = if (envReady) "Debian Linux • OpenCode ${env.openCodeVersion.ifBlank { "Ready" }}" else "Debian Linux (arm64)",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = when {
                                                    state.standaloneBusy -> state.standaloneStepText.ifBlank { "Setting up..." }
                                                    envReady && state.hasStandaloneOpenCodeUpgrade && state.latestStandaloneOpenCodeVersion.isNotBlank() ->
                                                        "Update available: v${state.latestStandaloneOpenCodeVersion} • ${env.diskUsageMb} MB"
                                                    envReady -> "${env.diskUsageMb} MB • /root accessible via Files app"
                                                    else -> "Not installed — tap Install to set up Debian + OpenCode"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }

                                    if (state.standaloneBusy) {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    text = "${state.standaloneStepText} (${(state.standaloneProgress * 100).toInt()}%)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                TextButton(onClick = { vm.cancelStandaloneOperation() }) {
                                                    Text("Cancel", color = CoralError, style = MaterialTheme.typography.labelMedium)
                                                }
                                            }
                                            LinearProgressIndicator(
                                                progress = { state.standaloneProgress.coerceIn(0f, 1f) },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(5.dp)
                                                    .clip(RoundedCornerShape(6.dp)),
                                            )
                                        }
                                    } else {
                                        // 1. Primary Install / Upgrade / Up-to-date action (high-contrast white/black, grayed out when up to date)
                                        Button(
                                            onClick = {
                                                if (!envReady) showLocalEnvModal = true
                                                else vm.updateStandaloneOpenCode()
                                            },
                                            enabled = primaryActionEnabled,
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isDarkTheme) Color.White else Color.Black,
                                                contentColor = if (isDarkTheme) Color.Black else Color.White,
                                                disabledContainerColor = colors.onSurface.copy(alpha = 0.12f),
                                                disabledContentColor = colors.onSurface.copy(alpha = 0.42f),
                                            ),
                                        ) {
                                            Text(
                                                text = primaryActionLabel,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }

                                        if (envReady) {
                                            // Single-option management actions (one clear full-width item per row)
                                            OutlinedButton(
                                                onClick = { vm.checkStandaloneOpenCodeUpdate(force = true) },
                                                enabled = !state.isCheckingStandaloneUpdate,
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(12.dp),
                                            ) {
                                                Text(
                                                    if (state.isCheckingStandaloneUpdate) "Checking for Updates..." else "Check for Updates",
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R && !android.os.Environment.isExternalStorageManager()) {
                                                        runCatching {
                                                            val intent = android.content.Intent(
                                                                android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                                                android.net.Uri.parse("package:${ctx.packageName}"),
                                                            )
                                                            ctx.startActivity(intent)
                                                        }
                                                    }
                                                    vm.setupStandaloneStorage()
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(12.dp),
                                            ) {
                                                Text(
                                                    if (env.hasAllFilesAccess && env.isStorageLinked) "Storage Linked (/sdcard)" else "Link Storage (/sdcard)",
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = { vm.installStandalonePackages(listOf("python3", "python3-pip", "nodejs", "npm")) },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(12.dp),
                                            ) {
                                                Text("Install Python & Node.js", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            OutlinedButton(
                                                onClick = { confirmRemoveEnv = true },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
                                            ) {
                                                Text("Remove Debian Environment", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Text(
                                                text = "Debian home (/root) is directly accessible from Android's Files app under OpenCode.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.onSurfaceVariant,
                                            )
                                        }
                                        if (state.standaloneLogs.isNotEmpty()) {
                                            Surface(
                                                color = colors.background,
                                                shape = RoundedCornerShape(12.dp),
                                                border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text(
                                                    text = state.standaloneLogs.takeLast(12).joinToString("\n"),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontFamily = MonoFontFamily,
                                                    color = colors.onSurface,
                                                    modifier = Modifier.padding(12.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } // end DEBIAN

                        // ── AI Permissions & Global Instructions (flat M3 list, no duplicate title card) ──
                        if (page == SettingsSubPage.AI_PERMISSIONS) {
                            AiPermissionsInlineContent(
                                onRestartEngine = { vm.startTermuxServer() },
                            )
                        } // end AI_PERMISSIONS

                        // ── Voice & Speech (Gemini STT + Gemini/Edge TTS) ──
                        if (page == SettingsSubPage.VOICE) {
                            var geminiRefreshSource by remember { mutableStateOf<String?>(null) }
                            val globalFetchingGemini by com.darkboyjyoti.opencode.data.VoiceInputManager.isFetchingGeminiModels.collectAsStateWithLifecycle()
                            LaunchedEffect(globalFetchingGemini) {
                                if (!globalFetchingGemini) geminiRefreshSource = null
                            }
                            val fetchingStt = globalFetchingGemini && geminiRefreshSource != "tts"
                            val fetchingTts = globalFetchingGemini && geminiRefreshSource != "stt"
                        SectionCard("Gemini Voice Input (STT)") {
                            LaunchedEffect(Unit) {
                                com.darkboyjyoti.opencode.data.VoiceInputManager.init(ctx)
                                com.darkboyjyoti.opencode.data.EdgeTtsManager.init(ctx)
                                com.darkboyjyoti.opencode.data.VoiceInputManager.autoFetchIfNeeded(ctx)
                            }
                            val activeProvider by com.darkboyjyoti.opencode.data.VoiceInputManager.provider.collectAsStateWithLifecycle()
                            val savedGeminiKey by com.darkboyjyoti.opencode.data.VoiceInputManager.geminiApiKey.collectAsStateWithLifecycle()
                            val savedGeminiModel by com.darkboyjyoti.opencode.data.VoiceInputManager.geminiModel.collectAsStateWithLifecycle()
                            val geminiModels by com.darkboyjyoti.opencode.data.VoiceInputManager.geminiModels.collectAsStateWithLifecycle()
                            val geminiErr by com.darkboyjyoti.opencode.data.VoiceInputManager.geminiFetchError.collectAsStateWithLifecycle()
                            val savedLang by com.darkboyjyoti.opencode.data.VoiceInputManager.language.collectAsStateWithLifecycle()

                            var geminiKeyDraft by remember(savedGeminiKey) { mutableStateOf(savedGeminiKey) }
                            var showGeminiKey by remember { mutableStateOf(false) }
                            var geminiMenuOpen by remember { mutableStateOf(false) }

                            val hasKey = savedGeminiKey.isNotBlank()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = when {
                                        activeProvider == com.darkboyjyoti.opencode.data.VoiceInputManager.PROVIDER_ANDROID ->
                                            "Using Android built-in voice"
                                        hasKey -> "Gemini Audio active (auto-fallback Android)"
                                        else -> "Add Gemini key (fallback: Android voice)"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasKey && activeProvider != com.darkboyjyoti.opencode.data.VoiceInputManager.PROVIDER_ANDROID) EmeraldOk else colors.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Surface(
                                    color = if (hasKey && activeProvider != com.darkboyjyoti.opencode.data.VoiceInputManager.PROVIDER_ANDROID) EmeraldOk.copy(alpha = 0.16f) else colors.secondaryContainer,
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        text = when {
                                            activeProvider == com.darkboyjyoti.opencode.data.VoiceInputManager.PROVIDER_ANDROID -> "Android"
                                            hasKey -> "Gemini"
                                            else -> "Fallback"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (hasKey && activeProvider != com.darkboyjyoti.opencode.data.VoiceInputManager.PROVIDER_ANDROID) EmeraldOk else colors.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }

                            Text(
                                text = "Primary Voice Engine",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(
                                    com.darkboyjyoti.opencode.data.VoiceInputManager.PROVIDER_GEMINI to "Gemini",
                                    com.darkboyjyoti.opencode.data.VoiceInputManager.PROVIDER_ANDROID to "Android",
                                ).forEach { (provId, label) ->
                                    val sel = activeProvider == provId
                                    Surface(
                                        color = if (sel) colors.primaryContainer else colors.background,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(1.dp, if (sel) colors.primary else colors.outline, RoundedCornerShape(10.dp))
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { com.darkboyjyoti.opencode.data.VoiceInputManager.setProvider(ctx, provId) },
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (sel) colors.primary else colors.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = colors.outline.copy(alpha = 0.4f))

                            Text(
                                text = "Gemini API",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedTextField(
                                    value = geminiKeyDraft,
                                    onValueChange = { geminiKeyDraft = it },
                                    placeholder = { Text("Gemini API Key", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    singleLine = true,
                                    visualTransformation = if (showGeminiKey) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                    trailingIcon = {
                                        TextButton(onClick = { showGeminiKey = !showGeminiKey }) {
                                            Text(if (showGeminiKey) "Hide" else "Show", style = MaterialTheme.typography.labelSmall)
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f),
                                )
                                Button(
                                    onClick = {
                                        com.darkboyjyoti.opencode.data.VoiceInputManager.setGeminiApiKey(ctx, geminiKeyDraft)
                                        android.widget.Toast.makeText(
                                            ctx,
                                            if (geminiKeyDraft.isBlank()) "Cleared Gemini API key" else "Saved Gemini key & fetching models…",
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.height(56.dp),
                                ) { Text("Save") }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    Surface(
                                        color = colors.background,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { geminiMenuOpen = true },
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Gemini STT Model",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.onSurfaceVariant,
                                                )
                                                Text(
                                                    text = when {
                                                        fetchingStt -> "Fetching live models…"
                                                        savedGeminiModel.isNotBlank() -> savedGeminiModel
                                                        savedGeminiKey.isBlank() -> "Add Gemini key to fetch models"
                                                        else -> "Tap refresh to fetch live models"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontFamily = if (savedGeminiModel.isNotBlank()) MonoFontFamily else MaterialTheme.typography.bodySmall.fontFamily,
                                                    color = if (savedGeminiModel.isNotBlank()) colors.onSurface else colors.onSurfaceVariant,
                                                    maxLines = 1,
                                                )
                                            }
                                            if (fetchingStt) {
                                                ClaudeWaveDots(color = colors.primary, dotSize = 4.dp)
                                            } else {
                                                Icon(
                                                    imageVector = if (geminiMenuOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                    contentDescription = "Select Gemini STT model",
                                                    tint = colors.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = geminiMenuOpen,
                                        onDismissRequest = { geminiMenuOpen = false },
                                    ) {
                                        geminiModels.forEach { m ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = m,
                                                        fontFamily = MonoFontFamily,
                                                        fontWeight = if (m == savedGeminiModel) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = if (m == savedGeminiModel) colors.primary else colors.onSurface,
                                                    )
                                                },
                                                onClick = {
                                                    com.darkboyjyoti.opencode.data.VoiceInputManager.setGeminiModel(ctx, m)
                                                    geminiMenuOpen = false
                                                },
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        geminiRefreshSource = "stt"
                                        val k = geminiKeyDraft.trim().ifBlank { savedGeminiKey }
                                        if (k.isNotBlank() && k != savedGeminiKey) {
                                            com.darkboyjyoti.opencode.data.VoiceInputManager.setGeminiApiKey(ctx, k)
                                        } else {
                                            com.darkboyjyoti.opencode.data.VoiceInputManager.fetchGeminiModels(ctx, k)
                                        }
                                    },
                                    enabled = !fetchingStt,
                                ) {
                                    if (fetchingStt) {
                                        ClaudeWaveDots(color = colors.primary, dotSize = 4.dp)
                                    } else {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Fetch Gemini models")
                                    }
                                }
                            }
                            if (!geminiErr.isNullOrBlank()) {
                                Text(
                                    text = geminiErr ?: "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CoralError,
                                )
                            }

                            HorizontalDivider(color = colors.outline.copy(alpha = 0.4f))

                            Text(
                                text = "Language Hint",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf("en" to "English", "bn" to "Bengali", "hi" to "Hindi", "" to "Auto").forEach { (code, label) ->
                                    val sel = savedLang == code
                                    Surface(
                                        color = if (sel) colors.primaryContainer else colors.background,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(1.dp, if (sel) colors.primary else colors.outline, RoundedCornerShape(10.dp))
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { com.darkboyjyoti.opencode.data.VoiceInputManager.setLanguage(ctx, code) },
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 7.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (sel) colors.primary else colors.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // ── Voice Output (TTS: Gemini 3.8 TTS + Edge Neural + Android) ──
                        SectionCard("Voice Output (TTS)") {
                            val ttsEngine by com.darkboyjyoti.opencode.data.EdgeTtsManager.engine.collectAsStateWithLifecycle()
                            val edgeVoice by com.darkboyjyoti.opencode.data.EdgeTtsManager.preferredVoice.collectAsStateWithLifecycle()
                            val savedGeminiKey by com.darkboyjyoti.opencode.data.VoiceInputManager.geminiApiKey.collectAsStateWithLifecycle()
                            val savedTtsModel by com.darkboyjyoti.opencode.data.VoiceInputManager.geminiTtsModel.collectAsStateWithLifecycle()
                            val geminiTtsModels by com.darkboyjyoti.opencode.data.VoiceInputManager.geminiTtsModels.collectAsStateWithLifecycle()
                            val savedTtsVoice by com.darkboyjyoti.opencode.data.VoiceInputManager.geminiTtsVoice.collectAsStateWithLifecycle()

                            var ttsModelMenuOpen by remember { mutableStateOf(false) }
                            var ttsVoiceMenuOpen by remember { mutableStateOf(false) }

                            Text(
                                text = when (ttsEngine) {
                                    com.darkboyjyoti.opencode.data.EdgeTtsManager.ENGINE_GEMINI ->
                                        if (savedGeminiKey.isNotBlank()) "Gemini TTS active (auto-fallback Edge → Android)"
                                        else "Add Gemini API key above to use Gemini TTS"
                                    com.darkboyjyoti.opencode.data.EdgeTtsManager.ENGINE_ANDROID ->
                                        "Using Android built-in offline TTS"
                                    else -> "Edge Neural TTS active (free & unlimited, 21 emotions)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ttsEngine != com.darkboyjyoti.opencode.data.EdgeTtsManager.ENGINE_ANDROID) EmeraldOk else colors.onSurfaceVariant,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(
                                    com.darkboyjyoti.opencode.data.EdgeTtsManager.ENGINE_GEMINI to "Gemini TTS",
                                    com.darkboyjyoti.opencode.data.EdgeTtsManager.ENGINE_EDGE to "Edge TTS",
                                    com.darkboyjyoti.opencode.data.EdgeTtsManager.ENGINE_ANDROID to "Android",
                                ).forEach { (engId, label) ->
                                    val sel = ttsEngine == engId
                                    Surface(
                                        color = if (sel) colors.primaryContainer else colors.background,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(1.dp, if (sel) colors.primary else colors.outline, RoundedCornerShape(10.dp))
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { com.darkboyjyoti.opencode.data.EdgeTtsManager.setEngine(ctx, engId) },
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (sel) colors.primary else colors.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }

                            if (ttsEngine == com.darkboyjyoti.opencode.data.EdgeTtsManager.ENGINE_GEMINI) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        Surface(
                                            color = colors.background,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { ttsModelMenuOpen = true },
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Gemini TTS Model",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.onSurfaceVariant,
                                                    )
                                                    Text(
                                                        text = when {
                                                            fetchingTts -> "Fetching live TTS models…"
                                                            savedTtsModel.isNotBlank() -> savedTtsModel
                                                            savedGeminiKey.isBlank() -> "Add Gemini key above to fetch"
                                                            else -> "Tap refresh to fetch TTS models"
                                                        },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontFamily = if (savedTtsModel.isNotBlank()) MonoFontFamily else MaterialTheme.typography.bodySmall.fontFamily,
                                                        color = if (savedTtsModel.isNotBlank()) colors.onSurface else colors.onSurfaceVariant,
                                                        maxLines = 1,
                                                    )
                                                }
                                                if (fetchingTts) {
                                                    ClaudeWaveDots(
                                                        color = colors.primary,
                                                        dotSize = 3.8.dp,
                                                        spacing = 2.dp,
                                                        travelDistance = 2.dp,
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = if (ttsModelMenuOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                        contentDescription = "Select Gemini TTS model",
                                                        tint = colors.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                        }
                                        DropdownMenu(
                                            expanded = ttsModelMenuOpen,
                                            onDismissRequest = { ttsModelMenuOpen = false },
                                        ) {
                                            geminiTtsModels.forEach { m ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = m,
                                                            fontFamily = MonoFontFamily,
                                                            fontWeight = if (m == savedTtsModel) FontWeight.SemiBold else FontWeight.Normal,
                                                            color = if (m == savedTtsModel) colors.primary else colors.onSurface,
                                                        )
                                                    },
                                                    onClick = {
                                                        com.darkboyjyoti.opencode.data.VoiceInputManager.setGeminiTtsModel(ctx, m)
                                                        ttsModelMenuOpen = false
                                                    },
                                                )
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            geminiRefreshSource = "tts"
                                            com.darkboyjyoti.opencode.data.VoiceInputManager.fetchGeminiModels(ctx)
                                        },
                                        enabled = !globalFetchingGemini,
                                    ) {
                                        if (fetchingTts) {
                                            ClaudeWaveDots(
                                                color = colors.primary,
                                                dotSize = 3.8.dp,
                                                spacing = 2.dp,
                                                travelDistance = 2.dp,
                                            )
                                        } else {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Fetch Gemini TTS models")
                                        }
                                    }
                                }

                                Box(modifier = Modifier.fillMaxWidth()) {
                                    Surface(
                                        color = colors.background,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { ttsVoiceMenuOpen = true },
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Gemini Voice",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.onSurfaceVariant,
                                                )
                                                val vDesc = com.darkboyjyoti.opencode.data.VoiceInputManager.PREBUILT_GEMINI_VOICES
                                                    .firstOrNull { it.first == savedTtsVoice }?.second
                                                Text(
                                                    text = if (vDesc != null) "$savedTtsVoice · $vDesc" else savedTtsVoice,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.onSurface,
                                                    maxLines = 1,
                                                )
                                            }
                                            Icon(
                                                imageVector = if (ttsVoiceMenuOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                contentDescription = "Select Gemini voice",
                                                tint = colors.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = ttsVoiceMenuOpen,
                                        onDismissRequest = { ttsVoiceMenuOpen = false },
                                    ) {
                                        com.darkboyjyoti.opencode.data.VoiceInputManager.PREBUILT_GEMINI_VOICES.forEach { (vName, vTone) ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = "$vName · $vTone",
                                                        fontWeight = if (vName == savedTtsVoice) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = if (vName == savedTtsVoice) colors.primary else colors.onSurface,
                                                    )
                                                },
                                                onClick = {
                                                    com.darkboyjyoti.opencode.data.VoiceInputManager.setGeminiTtsVoice(ctx, vName)
                                                    ttsVoiceMenuOpen = false
                                                },
                                            )
                                        }
                                    }
                                }
                            } else if (ttsEngine == com.darkboyjyoti.opencode.data.EdgeTtsManager.ENGINE_EDGE) {
                                Text(
                                    text = "Edge Voice Preset",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    com.darkboyjyoti.opencode.data.EdgeTtsManager.QUICK_VOICE_PRESETS.take(3).forEach { preset ->
                                        val sel = edgeVoice == preset.id
                                        Surface(
                                            color = if (sel) colors.primaryContainer else colors.background,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .border(1.dp, if (sel) colors.primary else colors.outline, RoundedCornerShape(10.dp))
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { com.darkboyjyoti.opencode.data.EdgeTtsManager.setPreferredVoice(ctx, preset.id) },
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(vertical = 7.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = preset.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = if (sel) colors.primary else colors.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    com.darkboyjyoti.opencode.data.EdgeTtsManager.QUICK_VOICE_PRESETS.drop(3).forEach { preset ->
                                        val sel = edgeVoice == preset.id
                                        Surface(
                                            color = if (sel) colors.primaryContainer else colors.background,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .border(1.dp, if (sel) colors.primary else colors.outline, RoundedCornerShape(10.dp))
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { com.darkboyjyoti.opencode.data.EdgeTtsManager.setPreferredVoice(ctx, preset.id) },
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(vertical = 7.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = preset.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = if (sel) colors.primary else colors.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        } // end VOICE

                        // ── System & Stability (Background & Keep Alive, Keep Screen On, Phantom Process Killer) ──
                        if (page == SettingsSubPage.SYSTEM) {
                        SectionCard("Background & Keep Alive") {
                            val kaCtx = androidx.compose.ui.platform.LocalContext.current
                            val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                            val wakeHeld by com.darkboyjyoti.opencode.data.StandaloneEngineService.wakeLockHeld
                                .collectAsStateWithLifecycle()
                            var isBatteryUnrestricted by remember {
                                mutableStateOf(
                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                                        val pm = kaCtx.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
                                        pm?.isIgnoringBatteryOptimizations(kaCtx.packageName) == true
                                    } else true
                                )
                            }
                            DisposableEffect(lifecycleOwner) {
                                val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
                                    if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME &&
                                        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M
                                    ) {
                                        val pm = kaCtx.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
                                        isBatteryUnrestricted = pm?.isIgnoringBatteryOptimizations(kaCtx.packageName) == true
                                    }
                                }
                                lifecycleOwner.lifecycle.addObserver(obs)
                                onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = "CPU & Wi-Fi WakeLock",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurface,
                                    )
                                    Text(
                                        text = if (wakeHeld) "Active — prevents sleep when minimized" else "Keep server & chat stream awake on screen-off",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (wakeHeld) EmeraldOk else colors.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = state.settings.wakeLockEnabled,
                                    onCheckedChange = { vm.setWakeLockEnabled(it) },
                                    colors = claudeSwitchColors(),
                                )
                            }
                            HorizontalDivider(color = colors.outline.copy(alpha = 0.4f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = "Unrestricted Battery",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurface,
                                    )
                                    Text(
                                        text = if (isBatteryUnrestricted) "Allowed — Android won't kill on minimize" else "Recommended to stop OS from closing the app",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isBatteryUnrestricted) EmeraldOk else colors.onSurfaceVariant,
                                    )
                                }
                                if (isBatteryUnrestricted) {
                                    Text(
                                        text = "Allowed",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = EmeraldOk,
                                    )
                                } else {
                                    FilledTonalButton(
                                        onClick = {
                                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                                                runCatching {
                                                    val intent = android.content.Intent(
                                                        android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                                        android.net.Uri.parse("package:${kaCtx.packageName}"),
                                                    ).apply { addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK) }
                                                    kaCtx.startActivity(intent)
                                                }.onFailure {
                                                    runCatching {
                                                        val fallback = android.content.Intent(
                                                            android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
                                                        ).apply { addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK) }
                                                        kaCtx.startActivity(fallback)
                                                    }.onFailure {
                                                        vm.showToast("Open App Info → Battery → Unrestricted")
                                                    }
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                    ) { Text("Allow") }
                                }
                            }
                        }

                        SectionCard("Keep Screen On") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                val termOnlyEnabled = !state.settings.keepScreenOnWholeApp
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = "Terminal Only",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (termOnlyEnabled) colors.onSurface else colors.onSurface.copy(alpha = 0.45f),
                                    )
                                    Text(
                                        text = "Prevent screen sleep while the Terminal tab is open",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (termOnlyEnabled) colors.onSurfaceVariant else colors.onSurfaceVariant.copy(alpha = 0.45f),
                                    )
                                }
                                Switch(
                                    checked = state.settings.keepScreenOnTerminal || state.settings.keepScreenOnWholeApp,
                                    enabled = !state.settings.keepScreenOnWholeApp,
                                    onCheckedChange = { vm.setKeepScreenOnTerminal(it) },
                                    colors = claudeSwitchColors(),
                                )
                            }
                            HorizontalDivider(color = colors.outline.copy(alpha = 0.4f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = "Whole App",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurface,
                                    )
                                    Text(
                                        text = "Keep screen awake across all tabs while the app is open",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = state.settings.keepScreenOnWholeApp,
                                    onCheckedChange = { vm.setKeepScreenOnWholeApp(it) },
                                    colors = claudeSwitchColors(),
                                )
                            }
                        }
                            val ppkOk = phantomInfo.status != com.darkboyjyoti.opencode.data.PhantomProcessStatus.ACTIVE
                            Surface(
                                color = colors.surfaceVariant,
                                shape = RoundedCornerShape(18.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(if (ppkOk) EmeraldOk else AmberWarn)
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = "Phantom Process Killer",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.onSurface,
                                            )
                                            Text(
                                                text = "${phantomInfo.androidVersionLabel} • ${
                                                    when (phantomInfo.status) {
                                                        com.darkboyjyoti.opencode.data.PhantomProcessStatus.DISABLED -> "Disabled (Optimal)"
                                                        com.darkboyjyoti.opencode.data.PhantomProcessStatus.NOT_AFFECTED -> "Not affected"
                                                        com.darkboyjyoti.opencode.data.PhantomProcessStatus.ACTIVE -> "Active (May kill background engine)"
                                                    }
                                                }",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (ppkOk) colors.onSurfaceVariant else AmberWarn,
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                phantomInfo = com.darkboyjyoti.opencode.data.PhantomProcessHelper.inspect(ctx)
                                                vm.showToast("Status refreshed")
                                            },
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Recheck", tint = colors.onSurfaceVariant)
                                        }
                                    }
                                    if (phantomInfo.steps.isNotEmpty()) {
                                        HorizontalDivider(color = colors.outline.copy(alpha = 0.5f))
                                        Text(
                                            text = if (ppkOk) "Verification & ADB Commands" else "How to Disable (ADB Commands)",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.onSurface,
                                        )
                                        phantomInfo.steps.forEachIndexed { i, step ->
                                            val cleanedStep = step.trim().replaceFirst(Regex("^\\d+\\.\\s*"), "")
                                            Text(
                                                text = "${i + 1}. $cleanedStep",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    if (phantomInfo.adbCommands.isNotBlank()) {
                                        Surface(
                                            color = colors.background,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, colors.outline, RoundedCornerShape(12.dp)),
                                        ) {
                                            Text(
                                                text = phantomInfo.adbCommands,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = MonoFontFamily,
                                                color = colors.onSurface,
                                                modifier = Modifier.padding(12.dp),
                                            )
                                        }
                                        FilledTonalButton(
                                            onClick = {
                                                val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                                cm?.setPrimaryClip(android.content.ClipData.newPlainText("ADB Commands", phantomInfo.adbCommands))
                                                vm.showToast("ADB commands copied")
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text("Copy ADB Commands")
                                        }
                                    }
                                }
                            }
                        SectionCard("Smart Preview Cache") {
                            var previewCacheBytes by remember { mutableStateOf<Long?>(null) }
                            LaunchedEffect(page) {
                                previewCacheBytes = vm.getPreviewCacheSizeBytes()
                            }
                            val cacheSizeLabel = previewCacheBytes?.let { bytes ->
                                when {
                                    bytes < 1024L -> "$bytes B"
                                    bytes < 1024L * 1024L -> String.format("%.1f KB", bytes / 1024.0)
                                    bytes < 1024L * 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
                                    else -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
                                }
                            } ?: "Calculating..."

                            Text(
                                text = "Temporary files opened via File Manager are cached here. Cleanup runs in the background after launch without slowing startup.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                            ToggleRow(
                                title = "Clean on app startup",
                                checked = state.settings.cleanPreviewCacheOnStartup,
                                onCheckedChange = { vm.setCleanPreviewCacheOnStartup(it) },
                            )
                            Text(
                                text = "Auto-clean files older than",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant,
                            )
                            val ageOptions = listOf(
                                15 to "15m",
                                30 to "30m",
                                60 to "1h",
                                120 to "2h",
                                1440 to "24h",
                                0 to "Never",
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ageOptions.forEach { (mins, label) ->
                                    val selected = state.settings.previewCacheMaxAgeMinutes == mins
                                    Surface(
                                        onClick = { vm.setPreviewCacheMaxAgeMinutes(mins) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) colors.primaryContainer else colors.surfaceVariant,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) colors.primary else colors.outline,
                                        ),
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (selected) colors.primary else colors.onSurface,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Current cache: $cacheSizeLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                                OutlinedButton(
                                    onClick = {
                                        vm.clearPreviewCacheNow {
                                            previewCacheBytes = 0L
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text("Clear Now")
                                }
                            }
                        }

                        } // end SYSTEM

                        // ── About, Help, ToS & In-App Updates ──────────────────
                        if (page == SettingsSubPage.ABOUT) {
                            AboutSubPage(state = state, vm = vm)
                        } // end ABOUT

                        // ── Appearance & Feedback ──────────────────────────────
                        if (page == SettingsSubPage.APPEARANCE) {
                        SectionCard("Appearance & Feedback") {
                            Text("Mode", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            ThemeModeSelector(
                                selected = state.settings.themeMode,
                                onSelect = { vm.setThemeMode(it) },
                            )
                            Text("Color Theme", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            ColorThemeSelector(
                                selected = state.settings.colorTheme,
                                onSelect = { vm.setColorTheme(it) },
                            )
                            ToggleRow("Show Thinking / Reasoning", state.settings.showReasoning) { vm.setShowReasoning(it) }
                            ToggleRow("Sound feedback", state.settings.soundFeedback) { vm.setSoundFeedback(it) }
                            ToggleRow("Haptic feedback", state.settings.hapticFeedback) { vm.setHapticFeedback(it) }
                            ToggleRow("Background notifications", state.settings.notificationsEnabled) { vm.setNotificationsEnabled(it) }
                            ToggleRow("Online hero quotes", state.settings.onlineHeroQuotes) { vm.setOnlineHeroQuotes(it) }
                            Spacer(Modifier.height(4.dp))
                            val nameCtx = androidx.compose.ui.platform.LocalContext.current
                            var displayNameDraft by remember(state.settings.displayName) {
                                mutableStateOf(state.settings.displayName)
                            }
                            val autoDetectedName = remember(state.settings.displayName) {
                                com.darkboyjyoti.opencode.data.HeroGreetingManager.detectUserName(nameCtx, "")
                            }
                            Text(
                                text = if (state.settings.displayName.isBlank() && autoDetectedName != null) {
                                    "Display Name (Auto-detected: $autoDetectedName)"
                                } else {
                                    "Display Name (Optional)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedTextField(
                                    value = displayNameDraft,
                                    onValueChange = { displayNameDraft = it.take(24) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    placeholder = {
                                        Text(
                                            text = autoDetectedName ?: "Your name (auto)",
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                FilledTonalButton(
                                    onClick = {
                                        vm.setDisplayName(displayNameDraft)
                                        vm.showToast(
                                            if (displayNameDraft.isBlank()) "Using auto-detected name"
                                            else "Display name saved",
                                        )
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Text("Save")
                                }
                            }
                        }
                        SectionCard("Engine Notification") {
                            val notifCtx = androidx.compose.ui.platform.LocalContext.current
                            var isChannelHidden by remember {
                                mutableStateOf(
                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                        val nm = notifCtx.getSystemService(android.app.NotificationManager::class.java)
                                        nm?.getNotificationChannel(com.darkboyjyoti.opencode.data.StandaloneEngineService.ENGINE_CHANNEL_ID)
                                            ?.importance == android.app.NotificationManager.IMPORTANCE_NONE
                                    } else false
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = "Hide Engine Notification",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurface,
                                    )
                                    Text(
                                        text = "Keeps local server alive in background",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = isChannelHidden,
                                    onCheckedChange = {
                                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                            runCatching {
                                                val intent = android.content.Intent(
                                                    android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS,
                                                ).apply {
                                                    putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, notifCtx.packageName)
                                                    putExtra(
                                                        android.provider.Settings.EXTRA_CHANNEL_ID,
                                                        com.darkboyjyoti.opencode.data.StandaloneEngineService.ENGINE_CHANNEL_ID,
                                                    )
                                                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                                notifCtx.startActivity(intent)
                                            }.onFailure {
                                                vm.showToast("Open App Info → Notifications → OpenCode Local Server")
                                            }
                                        }
                                    },
                                    colors = claudeSwitchColors(),
                                )
                            }
                        }
                        } // end APPEARANCE

                        // ── Providers & Collapsible Advanced ───────────────────
                        if (page == SettingsSubPage.PROVIDERS) {
                        SectionCard("Providers & Connectors") {
                            val connectedProviders = remember(state.integrations) {
                                state.integrations.filter { it.connected }
                            }
                            if (state.integrations.isNotEmpty()) {
                                Text(
                                    text = "${connectedProviders.size} / ${state.integrations.size} providers connected · ${state.models.size} models",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmeraldOk,
                                )
                            }
                            if (connectedProviders.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    connectedProviders.take(6).forEach { integ ->
                                        Surface(
                                            onClick = { vm.navigate(AppScreen.CONNECT) },
                                            color = colors.background,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(EmeraldOk),
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = integ.name,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Medium,
                                                        color = colors.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = "Connected",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = EmeraldOk,
                                                    )
                                                }
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                    contentDescription = null,
                                                    tint = colors.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            FilledTonalButton(
                                onClick = { vm.navigate(AppScreen.CONNECT) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (connectedProviders.isNotEmpty()) "Manage All Providers" else "Connect Providers (/connect)")
                            }
                            val advChevDeg by androidx.compose.animation.core.animateFloatAsState(
                                targetValue = if (showAdvanced) 180f else 0f,
                                animationSpec = androidx.compose.animation.core.tween(200),
                                label = "adv_chev",
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showAdvanced = !showAdvanced }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Advanced Server Options", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                                Icon(
                                    imageVector = Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.rotate(advChevDeg),
                                )
                            }
                            AnimatedVisibility(visible = showAdvanced) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                            Text(
                                                text = "Reload Server Config",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.onSurface,
                                            )
                                            Text(
                                                text = "Refresh models, providers & MCPs without restarting",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onSurfaceVariant,
                                            )
                                        }
                                        FilledTonalButton(
                                            onClick = { vm.reloadServer() },
                                            shape = RoundedCornerShape(12.dp),
                                        ) {
                                            Text("Reload", maxLines = 1, softWrap = false)
                                        }
                                    }
                                    HorizontalDivider(color = colors.outline.copy(alpha = 0.4f))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                            Text(
                                                text = "Setup Wizard",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.onSurface,
                                            )
                                            Text(
                                                text = "Re-run initial server & connection setup",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onSurfaceVariant,
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { vm.openSetupWizard() },
                                            shape = RoundedCornerShape(12.dp),
                                        ) {
                                            Text("Run", maxLines = 1, softWrap = false)
                                        }
                                    }
                                    if (state.savedPermissions.isNotEmpty()) {
                                        HorizontalDivider(color = colors.outline.copy(alpha = 0.4f))
                                        Text("Saved Tool Permissions (${state.savedPermissions.size})", style = MaterialTheme.typography.labelMedium, color = colors.primary)
                                        state.savedPermissions.take(8).forEach { perm ->
                                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(perm.action, style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
                                                    Text(perm.resource, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                                }
                                                IconButton(onClick = { vm.deleteSavedPermission(perm.id) }, modifier = Modifier.size(30.dp)) {
                                                    Icon(Icons.Rounded.Delete, "Remove", tint = CoralError, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        } // end PROVIDERS
                        Spacer(Modifier.height(12.dp))
                    }
                    }
            }
        }
    }

    if (addingServer || editingServer != null) {
        val target = editingServer
        val hasTermuxServer = state.settings.servers.any {
            it.isTermuxLocal || it.id == com.darkboyjyoti.opencode.data.LOCAL_TERMUX_SERVER_ID
        }
        ServerEditModal(
            initial = target,
            isCurrentlyDefault = target?.id == state.settings.defaultServerId,
            showTermuxPreset = target == null && !hasTermuxServer,
            onDismiss = {
                addingServer = false
                editingServer = null
            },
            onSave = { profile, connectNow, makeDefault ->
                vm.addOrUpdateServer(profile, connectNow = connectNow, makeDefault = makeDefault)
                addingServer = false
                editingServer = null
            },
        )
    }

    deletingServer?.let { srv ->
        AlertDialog(
            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp)),
            onDismissRequest = { deletingServer = null },
            shape = RoundedCornerShape(22.dp),
            containerColor = colors.surface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurfaceVariant,
            title = { Text("Delete ${srv.name}?") },
            text = {
                Text(
                    text = "Remove ${srv.url} from your saved servers? You can add it back anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.deleteServer(srv.id)
                        deletingServer = null
                    },
                ) {
                    Text("Delete", color = CoralError, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingServer = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showLanWarningDialog) {
        val warnAmber = Color(0xFFF59E0B)
        AlertDialog(
            modifier = Modifier.border(1.dp, warnAmber.copy(alpha = 0.5f), RoundedCornerShape(22.dp)),
            onDismissRequest = { showLanWarningDialog = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = colors.surface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurfaceVariant,
            title = { Text("Enable LAN Access (0.0.0.0)?") },
            text = {
                Text(
                    text = "Security risk: Binding to 0.0.0.0 exposes your local OpenCode server to all devices on the same Wi-Fi/LAN over unencrypted HTTP.\n\n• Keep a strong server password set.\n• Avoid public or untrusted Wi-Fi networks.\n• The local server will restart to apply this change.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLanWarningDialog = false
                        vm.setAllowLanAccess(true)
                    },
                ) {
                    Text("Enable & Restart", color = warnAmber, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLanWarningDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showLocalEnvModal) {
        LocalEnvironmentModal(
            state = state,
            selectedBundleIds = selectedBundleIds,
            onToggleBundle = { id ->
                selectedBundleIds = if (id in selectedBundleIds) selectedBundleIds - id else selectedBundleIds + id
            },
            onInstallEnv = { pkgs -> vm.setupStandaloneEnvironment(pkgs) },
            onUpdateOpenCode = { vm.updateStandaloneOpenCode() },
            onInstallExtraPackages = { pkgs -> vm.installStandalonePackages(pkgs) },
            onSetupStorage = {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R && !android.os.Environment.isExternalStorageManager()) {
                    runCatching {
                        val intent = android.content.Intent(
                            android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            android.net.Uri.parse("package:${ctx.packageName}"),
                        )
                        ctx.startActivity(intent)
                    }
                }
                vm.setupStandaloneStorage()
            },
            onCancelOperation = { vm.cancelStandaloneOperation() },
            onRequestRemoveEnv = { confirmRemoveEnv = true },
            onDebianClick = { vm.showToast("Debian (proot) backend coming soon") },
            onDismiss = { showLocalEnvModal = false },
        )
    }

    if (confirmRemoveEnv) {
        AlertDialog(
            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp)),
            onDismissRequest = { confirmRemoveEnv = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = colors.surface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurfaceVariant,
            title = { Text("Remove local environment?") },
            text = {
                Text(
                    text = "This stops the built-in OpenCode server and deletes the internal Termux rootfs and home files. You can reinstall anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRemoveEnv = false
                        vm.removeStandaloneEnvironment()
                    },
                ) {
                    Text("Remove", color = CoralError, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveEnv = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showAiPermissions) {
        AiPermissionsModal(
            onDismiss = { showAiPermissions = false },
            onRestartEngine = { vm.startTermuxServer() },
        )
    }

    if (showAiPromptEditor) {
        AiPromptEditorModal(
            onDismiss = { showAiPromptEditor = false },
            onSaved = { msg ->
                android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
            },
        )
    }

    editingCoreTarget?.let { target ->
        val isUser = target == "user"
        val maxLen = if (isUser) {
            com.darkboyjyoti.opencode.data.MemoryManager.USER_MAX_CHARS
        } else {
            com.darkboyjyoti.opencode.data.MemoryManager.MEMORY_MAX_CHARS
        }
        val title = if (isUser) "Edit USER.md" else "Edit MEMORY.md"
        AlertDialog(
            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp)),
            onDismissRequest = { editingCoreTarget = null },
            shape = RoundedCornerShape(22.dp),
            containerColor = colors.surface,
            title = { Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editingCoreDraft,
                        onValueChange = { if (it.length <= maxLen) editingCoreDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 5,
                        maxLines = 10,
                        placeholder = {
                            Text(
                                if (isUser) "e.g., Name, language, preferred tone, coding style..."
                                else "e.g., Active repos, build commands, device/project facts..."
                            )
                        },
                        supportingText = { Text("${editingCoreDraft.length} / $maxLen chars") },
                        shape = RoundedCornerShape(14.dp),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val res = com.darkboyjyoti.opencode.data.MemoryManager.save(
                            context = ctx,
                            targetRaw = target,
                            content = editingCoreDraft,
                            append = false,
                            fromAi = false,
                        )
                        vm.showToast(res)
                        editingCoreTarget = null
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingCoreTarget = null }) { Text("Cancel") }
            },
        )
    }

    editingTopicOriginalName?.let { origName ->
        val isNew = origName.isEmpty()
        AlertDialog(
            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp)),
            onDismissRequest = { editingTopicOriginalName = null },
            shape = RoundedCornerShape(22.dp),
            containerColor = colors.surface,
            title = { Text(if (isNew) "Add Topic Note" else "Edit Topic: $origName", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isNew) {
                        OutlinedTextField(
                            value = editingTopicNameDraft,
                            onValueChange = { editingTopicNameDraft = it.take(48) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Topic name") },
                            placeholder = { Text("e.g., android_build, server_urls") },
                            shape = RoundedCornerShape(14.dp),
                        )
                    }
                    OutlinedTextField(
                        value = editingTopicContentDraft,
                        onValueChange = {
                            if (it.length <= com.darkboyjyoti.opencode.data.MemoryManager.TOPIC_MAX_CHARS) {
                                editingTopicContentDraft = it
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 5,
                        maxLines = 10,
                        label = { Text("Notes (Markdown)") },
                        supportingText = {
                            Text("${editingTopicContentDraft.length} / ${com.darkboyjyoti.opencode.data.MemoryManager.TOPIC_MAX_CHARS} chars")
                        },
                        shape = RoundedCornerShape(14.dp),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = (if (isNew) editingTopicNameDraft.isNotBlank() else true) && editingTopicContentDraft.isNotBlank(),
                    onClick = {
                        val slug = com.darkboyjyoti.opencode.data.MemoryManager.sanitizeSlug(
                            if (isNew) editingTopicNameDraft else origName
                        )
                        val res = com.darkboyjyoti.opencode.data.MemoryManager.save(
                            context = ctx,
                            targetRaw = "topic:$slug",
                            content = editingTopicContentDraft,
                            append = false,
                            fromAi = false,
                        )
                        vm.showToast(res)
                        editingTopicOriginalName = null
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingTopicOriginalName = null }) { Text("Cancel") }
            },
        )
    }

    deletingTopicName?.let { topicToDelete ->
        AlertDialog(
            onDismissRequest = { deletingTopicName = null },
            modifier = Modifier.border(1.dp, colors.outline, RoundedCornerShape(22.dp)),
            shape = RoundedCornerShape(22.dp),
            containerColor = colors.surface,
            title = { Text("Delete Topic?") },
            text = { Text("Delete '$topicToDelete.md' from persistent memory?") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = CoralError, contentColor = Color.White),
                    onClick = {
                        val res = com.darkboyjyoti.opencode.data.MemoryManager.delete(ctx, "topic:$topicToDelete", fromAi = false)
                        vm.showToast(res)
                        deletingTopicName = null
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletingTopicName = null }) { Text("Cancel") }
            },
        )
    }

    if (showAddTaskDialog) {
        val is24h = com.darkboyjyoti.opencode.data.DeviceTimeHelper.is24Hour(ctx)
        val timePlaceholder = if (is24h) "e.g. 09:00 or 13:00" else "e.g. 09:00 AM or 01:00 PM"
        AlertDialog(
            onDismissRequest = { showAddTaskDialog = false },
            modifier = Modifier.border(1.dp, colors.outline, RoundedCornerShape(22.dp)),
            shape = RoundedCornerShape(22.dp),
            containerColor = colors.surface,
            title = {
                Text(
                    if (editingTaskId == null) "Add Scheduled Task" else "Edit Scheduled Task",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = taskNameDraft,
                        onValueChange = { taskNameDraft = it.take(48) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Task name (optional)") },
                        placeholder = { Text("e.g. Morning Brief") },
                        shape = RoundedCornerShape(14.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("daily" to "Daily", "once" to "Once", "interval" to "Every N min").forEach { (k, lbl) ->
                            val sel = taskKindDraft == k
                            Surface(
                                color = if (sel) colors.primaryContainer else colors.background,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (sel) colors.primary else colors.outline),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        taskKindDraft = k
                                        if (k == "interval" && taskTimeOrMinsDraft.contains(":")) {
                                            taskTimeOrMinsDraft = "30"
                                        } else if (k != "interval" && !taskTimeOrMinsDraft.contains(":")) {
                                            taskTimeOrMinsDraft = com.darkboyjyoti.opencode.data.DeviceTimeHelper.formatTime(ctx, 9, 0)
                                        }
                                    },
                            ) {
                                Text(
                                    lbl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (sel) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("reminder" to "Reminder (0 tokens)", "agent" to "AI Agent Prompt").forEach { (m, lbl) ->
                            val sel = taskModeDraft == m
                            Surface(
                                color = if (sel) colors.primaryContainer else colors.background,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (sel) colors.primary else colors.outline),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { taskModeDraft = m },
                            ) {
                                Text(
                                    lbl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (sel) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = taskTimeOrMinsDraft,
                        onValueChange = { taskTimeOrMinsDraft = it.take(16) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(if (taskKindDraft == "interval") "Interval (minutes)" else "Local time") },
                        placeholder = { Text(if (taskKindDraft == "interval") "e.g. 30" else timePlaceholder) },
                        shape = RoundedCornerShape(14.dp),
                    )
                    OutlinedTextField(
                        value = taskPromptDraft,
                        onValueChange = { taskPromptDraft = it.take(500) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        maxLines = 6,
                        label = { Text(if (taskModeDraft == "agent") "AI Prompt" else "Reminder message") },
                        placeholder = { Text(if (taskModeDraft == "agent") "Check server status and notify if errors..." else "e.g. Time to drink water!") },
                        shape = RoundedCornerShape(14.dp),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = taskPromptDraft.isNotBlank() && taskTimeOrMinsDraft.isNotBlank(),
                    onClick = {
                        val existingId = editingTaskId
                        if (existingId != null) {
                            com.darkboyjyoti.opencode.data.SchedulerManager.deleteTask(ctx, existingId)
                        }
                        when (taskKindDraft) {
                            "interval" -> {
                                val mins = taskTimeOrMinsDraft.trim().toIntOrNull()
                                if (mins == null || mins < 1) {
                                    vm.showToast("Enter valid minutes (e.g. 15)")
                                    return@Button
                                }
                                com.darkboyjyoti.opencode.data.SchedulerManager.addInterval(
                                    ctx, mins, taskPromptDraft, name = taskNameDraft.ifBlank { null }, mode = taskModeDraft
                                )
                            }
                            else -> {
                                val parsed = com.darkboyjyoti.opencode.data.DeviceTimeHelper.parseHumanTime(taskTimeOrMinsDraft)
                                if (parsed == null) {
                                    vm.showToast("Invalid time. Use $timePlaceholder")
                                    return@Button
                                }
                                com.darkboyjyoti.opencode.data.SchedulerManager.addAtLocalTime(
                                    ctx, parsed.first, parsed.second, taskPromptDraft,
                                    daily = taskKindDraft == "daily",
                                    name = taskNameDraft.ifBlank { null },
                                    mode = taskModeDraft,
                                )
                            }
                        }
                        vm.showToast("Scheduled task saved")
                        showAddTaskDialog = false
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddTaskDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showHeartbeatEditor) {
        AlertDialog(
            onDismissRequest = { showHeartbeatEditor = false },
            modifier = Modifier.border(1.dp, colors.outline, RoundedCornerShape(22.dp)),
            shape = RoundedCornerShape(22.dp),
            containerColor = colors.surface,
            title = { Text("Edit HEARTBEAT.md", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = heartbeatChecklistDraft,
                    onValueChange = { heartbeatChecklistDraft = it.take(2000) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 5,
                    maxLines = 10,
                    placeholder = { Text("- Check if any background job failed\n- Check pending urgent notifications") },
                    supportingText = { Text("${heartbeatChecklistDraft.length} / 2000 chars") },
                    shape = RoundedCornerShape(14.dp),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        com.darkboyjyoti.opencode.data.SchedulerManager.updateHeartbeat(ctx, checklist = heartbeatChecklistDraft)
                        vm.showToast("Saved HEARTBEAT.md")
                        showHeartbeatEditor = false
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showHeartbeatEditor = false }) { Text("Cancel") }
            },
        )
    }

    if (showPhantomGuide) {
        AlertDialog(
            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp)),
            onDismissRequest = { showPhantomGuide = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = colors.surface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurfaceVariant,
            title = { Text("Phantom Process Killer (${phantomInfo.androidVersionLabel})") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(phantomInfo.summary, style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
                    phantomInfo.steps.forEach { step ->
                        Text(step, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    if (phantomInfo.adbCommands.isNotBlank()) {
                        Surface(
                            color = colors.background,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.outline, RoundedCornerShape(12.dp)),
                        ) {
                            Text(
                                text = phantomInfo.adbCommands,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = colors.onSurface,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            FilledTonalButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(phantomInfo.adbCommands))
                                    vm.showToast("ADB command copied")
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                            ) { Text("Copy ADB") }
                            if (phantomInfo.hasDeveloperToggle) {
                                Button(
                                    onClick = { com.darkboyjyoti.opencode.data.PhantomProcessHelper.openDeveloperOptions(ctx) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
                                ) { Text("Dev Options") }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        phantomInfo = com.darkboyjyoti.opencode.data.PhantomProcessHelper.inspect(ctx)
                        showPhantomGuide = false
                    },
                ) { Text("Done", fontWeight = FontWeight.SemiBold) }
            },
        )
    }
}

@Composable
private fun LocalEnvironmentModal(
    state: AppUiState,
    selectedBundleIds: Set<String>,
    onToggleBundle: (String) -> Unit,
    onInstallEnv: (List<String>) -> Unit,
    onUpdateOpenCode: () -> Unit,
    onInstallExtraPackages: (List<String>) -> Unit,
    onSetupStorage: () -> Unit,
    onCancelOperation: () -> Unit,
    onRequestRemoveEnv: () -> Unit,
    onDebianClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val env = state.standaloneEnv
    val envReady = env.isBootstrapped && env.isOpenCodeInstalled

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        ConfigureEdgeToEdgeDialogWindow()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 14.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.outline, RoundedCornerShape(24.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Debian Linux Environment",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                            )
                            Text(
                                text = if (envReady) "OpenCode ${env.openCodeVersion.ifBlank { "installed" }} • ${env.diskUsageMb} MB" else "Self-contained Debian arm64 (proot)",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(colors.secondaryContainer)
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Close, "Close", tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        }
                    }

                    HorizontalDivider(color = colors.outline.copy(alpha = 0.6f))

                    // Scrollable Content
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (!envReady) {
                            Text(
                                text = "Downloads minimal Debian arm64 rootfs, upgrades base packages, and installs official OpenCode Linux arm64 + selected dev tools.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                            com.darkboyjyoti.opencode.data.StandaloneRuntime.DEFAULT_PACKAGE_BUNDLES.forEach { bundle ->
                                val checked = bundle.id in selectedBundleIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.background)
                                        .border(1.dp, if (checked) colors.primary.copy(alpha = 0.55f) else colors.outline, RoundedCornerShape(12.dp))
                                        .clickable(enabled = !state.standaloneBusy) { onToggleBundle(bundle.id) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        enabled = !state.standaloneBusy,
                                        onCheckedChange = { onToggleBundle(bundle.id) },
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bundle.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = colors.onSurface)
                                        Text(bundle.subtitle, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    val pkgs = com.darkboyjyoti.opencode.data.StandaloneRuntime.DEFAULT_PACKAGE_BUNDLES
                                        .filter { it.id in selectedBundleIds }
                                        .flatMap { it.packages }
                                    onInstallEnv(pkgs)
                                },
                                enabled = !state.standaloneBusy,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
                            ) {
                                Text(if (state.standaloneBusy) "Installing..." else "Install Debian + Official OpenCode")
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                FilledTonalButton(
                                    onClick = onUpdateOpenCode,
                                    enabled = !state.standaloneBusy,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                ) { Text("Update OpenCode") }
                                OutlinedButton(
                                    onClick = onSetupStorage,
                                    enabled = !state.standaloneBusy,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                ) { Text(if (env.hasAllFilesAccess && env.isStorageLinked) "Storage Linked" else "Setup Storage") }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { onInstallExtraPackages(listOf("python3", "python3-pip", "nodejs", "npm")) },
                                    enabled = !state.standaloneBusy,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                ) { Text("Install Py / Node") }
                                OutlinedButton(
                                    onClick = onRequestRemoveEnv,
                                    enabled = !state.standaloneBusy,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
                                ) { Text("Remove Env") }
                            }
                            Text(
                                text = "Debian home (/root) is directly accessible from Android's Files app under OpenCode.",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                            if (state.standaloneEngineLog.isNotBlank()) {
                                Surface(
                                    color = Color(0xFF0B0D10),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, Color(0xFF282E38), RoundedCornerShape(10.dp)),
                                ) {
                                    Text(
                                        text = "root@debian:~# ${state.standaloneEngineLog}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = Color(0xFFE6EDF3),
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Terminal-Style Live Console + Progress Bar + Cancel Area
                    if (state.standaloneBusy || state.standaloneLogs.isNotEmpty()) {
                        val termLogScroll = rememberScrollState()
                        LaunchedEffect(state.standaloneLogs.size) {
                            termLogScroll.animateScrollTo(termLogScroll.maxValue)
                        }
                        HorizontalDivider(color = colors.outline.copy(alpha = 0.6f))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.background.copy(alpha = 0.65f))
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (state.standaloneLogs.isNotEmpty()) {
                                Surface(
                                    color = Color(0xFF0B0D10),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, Color(0xFF282E38), RoundedCornerShape(12.dp)),
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Color(0xFF141820))
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = "debian@opencode:~#",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                color = Color(0xFF3FB950),
                                            )
                                            if (state.standaloneBusy) {
                                                Text(
                                                    text = "${(state.standaloneProgress * 100).toInt()}%",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                    color = Color(0xFF58A6FF),
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(130.dp)
                                                .verticalScroll(termLogScroll)
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                        ) {
                                            Text(
                                                text = state.standaloneLogs.takeLast(50).joinToString("\n"),
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                color = Color(0xFFE6EDF3),
                                            )
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (state.standaloneBusy) {
                                        "${state.standaloneStepText} • ${(state.standaloneProgress * 100).toInt()}%"
                                    } else {
                                        state.standaloneStepText.ifBlank { "Finished" }
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = if (state.standaloneBusy) colors.primary else colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (state.standaloneBusy) {
                                    TextButton(onClick = onCancelOperation) {
                                        Text("Cancel", color = CoralError, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            if (state.standaloneBusy) {
                                LinearProgressIndicator(
                                    progress = { state.standaloneProgress.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(6.dp)),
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
private fun ServerEditModal(
    initial: ServerProfile?,
    isCurrentlyDefault: Boolean,
    showTermuxPreset: Boolean,
    onDismiss: () -> Unit,
    onSave: (ServerProfile, Boolean, Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var isTermux by remember(initial) { mutableStateOf(initial?.isTermuxLocal == true) }
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var url by remember(initial) { mutableStateOf(initial?.url ?: "") }
    var password by remember(initial) { mutableStateOf(initial?.password ?: "") }
    var makeDefault by remember(initial, isCurrentlyDefault) { mutableStateOf(isCurrentlyDefault) }
    var connectNow by remember(initial) { mutableStateOf(initial == null) }
    val passwordValid = !isTermux || password.trim().isNotEmpty()
    val canSave = url.trim().isNotEmpty() && passwordValid

    val enterProgress = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        enterProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 120, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val p = enterProgress.value.coerceIn(0f, 1f)
        ConfigureEdgeToEdgeDialogWindow(dimAmount = 0.55f * p)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val sc = 0.96f + (0.04f * p)
                        scaleX = sc
                        scaleY = sc
                        alpha = p
                    }
                    .border(1.dp, colors.outline, RoundedCornerShape(24.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (initial == null) "Add Server" else "Edit Server",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(colors.secondaryContainer)
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Close, "Close", tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        }
                    }

                    if (showTermuxPreset) {
                        Surface(
                            color = if (isTermux) colors.primaryContainer else colors.secondaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (!isTermux) {
                                        isTermux = true
                                        if (name.isBlank()) name = "OpenCode (Built-in)"
                                        url = "http://127.0.0.1:4097"
                                    } else {
                                        isTermux = false
                                    }
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = if (isTermux) Icons.Rounded.Check else Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = if (isTermux) "Using Termux (Local) preset" else "Add Termux (Local) preset",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.primary,
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Server Name") },
                        placeholder = { Text(if (isTermux) "Termux (Local)" else "Home PC / Cloud VPS") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("Server URL") },
                        placeholder = { Text("http://192.168.1.10:4096") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(if (isTermux) "Password (required for Termux)" else "Password (optional)") },
                        singleLine = true,
                        isError = isTermux && password.trim().isEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ToggleRow("Default server on app launch", makeDefault) { makeDefault = it }
                    if (initial == null) {
                        ToggleRow("Connect immediately", connectNow) { connectNow = it }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        ) { Text("Cancel", maxLines = 1, softWrap = false) }
                        Button(
                            onClick = {
                                val resolvedName = name.trim().ifBlank {
                                    if (isTermux) "Termux (Local)"
                                    else runCatching { java.net.URI(com.darkboyjyoti.opencode.data.normalizeServerUrl(url)).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: "OpenCode Server"
                                }
                                val profile = ServerProfile(
                                    id = initial?.id ?: if (isTermux) com.darkboyjyoti.opencode.data.LOCAL_TERMUX_SERVER_ID else "srv_${System.currentTimeMillis()}",
                                    name = resolvedName,
                                    url = url.trim(),
                                    password = password.trim(),
                                    workingDirectory = initial?.workingDirectory.orEmpty(),
                                    isTermuxLocal = isTermux,
                                    isPinned = initial?.isPinned ?: false,
                                )
                                onSave(profile, connectNow, makeDefault)
                            },
                            enabled = canSave,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
                        ) {
                            Text(
                                text = if (initial == null && connectNow) "Save & Connect" else "Save",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorThemeSelector(
    selected: com.darkboyjyoti.opencode.data.ColorTheme,
    onSelect: (com.darkboyjyoti.opencode.data.ColorTheme) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    // Brand-free round color theme chips matching exact Theme.kt light/dark primaries
    val options = listOf(
        com.darkboyjyoti.opencode.data.ColorTheme.OPENCODE to if (isDark) Color(0xFF5C9CF5) else Color(0xFF2563EB),
        com.darkboyjyoti.opencode.data.ColorTheme.CLAUDE to if (isDark) Color(0xFFD97757) else Color(0xFFC96442),
        com.darkboyjyoti.opencode.data.ColorTheme.GEMINI to if (isDark) Color(0xFFA8C7FA) else Color(0xFF1A73E8),
        com.darkboyjyoti.opencode.data.ColorTheme.CHATGPT to Color(0xFF10A37F),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.background)
            .border(1.dp, colors.outline, RoundedCornerShape(16.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (theme, swatch) ->
            val isSelected = theme == selected
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(if (isSelected) swatch.copy(alpha = 0.16f) else Color.Transparent)
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) swatch else colors.outline.copy(alpha = 0.65f),
                        shape = androidx.compose.foundation.shape.CircleShape,
                    )
                    .clickable { onSelect(theme) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(swatch),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected theme",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeModeSelector(
    selected: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val options = listOf(
        ThemeMode.SYSTEM to "System",
        ThemeMode.DARK to "Dark",
        ThemeMode.LIGHT to "Light",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.background)
            .border(1.dp, colors.outline, RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (mode, label) ->
            val isSelected = mode == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) colors.secondary else Color.Transparent)
                    .clickable { onSelect(mode) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) colors.onSecondary else colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SettingsHubRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.outline, RoundedCornerShape(18.dp)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            content()
        }
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange, colors = claudeSwitchColors())
    }
}

private fun detectLocalLanIpv4(): String? = runCatching {
    val ifaces = java.net.NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
    val candidates = mutableListOf<Pair<Int, String>>()
    for (iface in ifaces) {
        if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
        val name = iface.name.orEmpty().lowercase()
        val priority = when {
            name.startsWith("wlan") || name.startsWith("wifi") -> 0
            name.startsWith("eth") || name.startsWith("en") -> 1
            name.startsWith("ap") || name.startsWith("swlan") -> 2
            else -> 3
        }
        val addrs = iface.inetAddresses?.toList().orEmpty()
        for (addr in addrs) {
            if (addr is java.net.Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                val ip = addr.hostAddress?.takeIf { it.isNotBlank() } ?: continue
                candidates.add(priority to ip)
            }
        }
    }
    candidates.minByOrNull { it.first }?.second
}.getOrNull()

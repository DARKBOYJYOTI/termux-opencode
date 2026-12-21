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
import androidx.compose.ui.draw.rotate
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
    var phantomInfo by remember { mutableStateOf(com.darkboyjyoti.opencode.data.PhantomProcessHelper.inspect(ctx)) }
    var showPhantomGuide by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        com.darkboyjyoti.opencode.data.VoiceInputManager.init(ctx)
        com.darkboyjyoti.opencode.data.EdgeTtsManager.init(ctx)
        vm.probeAllServers()
    }

    val hubVoiceProvider by com.darkboyjyoti.opencode.data.VoiceInputManager.provider.collectAsStateWithLifecycle()
    val hubGeminiModel by com.darkboyjyoti.opencode.data.VoiceInputManager.geminiModel.collectAsStateWithLifecycle()
    val hubTtsEngine by com.darkboyjyoti.opencode.data.EdgeTtsManager.engine.collectAsStateWithLifecycle()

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

                                // Compact Termux Local Server Controls (shown only when Termux local server is active)
                                if (activeServer?.isTermuxLocal == true) {
                                    LaunchedEffect(activeServer?.id, state.connection, state.hasTermuxPermission) {
                                        vm.checkTermuxOpenCodeUpdate()
                                    }
                                    HorizontalDivider(color = colors.outline.copy(alpha = 0.6f))
                                    val isEngineConnected = state.connection == ConnectionState.CONNECTED
                                    val isEngineStarting = state.connection == ConnectionState.CONNECTING
                                    Text("Termux Local Engine", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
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
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        val isDarkTheme = colors.background.luminance() < 0.5f
                                        val isInstalled = state.termuxOpenCodeInstalled == true || isEngineConnected
                                        val notInstalled = state.termuxOpenCodeInstalled == false && !isEngineConnected
                                        val canInstallOrUpgrade = notInstalled ||
                                            (isInstalled && state.hasOpenCodeUpgrade) ||
                                            (!isInstalled && state.termuxOpenCodeInstalled == null && !state.isCheckingOpenCodeUpdate)
                                        val installBtnLabel = when {
                                            state.isCheckingOpenCodeUpdate && state.termuxOpenCodeInstalled == null -> "Checking..."
                                            notInstalled -> "Install"
                                            isInstalled && state.hasOpenCodeUpgrade -> "Upgrade"
                                            isInstalled -> if (state.isCheckingOpenCodeUpdate) "Checking..." else "Up to date"
                                            else -> "Install / Upgrade"
                                        }
                                        Button(
                                            onClick = { vm.installOrUpgradeOpenCode(reinstall = false) },
                                            enabled = canInstallOrUpgrade,
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isDarkTheme) Color.White else Color.Black,
                                                contentColor = if (isDarkTheme) Color.Black else Color.White,
                                                disabledContainerColor = colors.onSurface.copy(alpha = 0.12f),
                                                disabledContentColor = colors.onSurface.copy(alpha = 0.38f),
                                            ),
                                        ) {
                                            Text(installBtnLabel)
                                        }
                                        if (state.termuxExternalAppsDisabled && !isEngineConnected) {
                                            OutlinedButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(TermuxBridge.ALLOW_EXTERNAL_CMD))
                                                    vm.showToast("Command copied! Paste & press Enter in Termux")
                                                    TermuxBridge.openTermux(ctx)
                                                },
                                                modifier = Modifier.weight(1f),
                                            ) { Text("Enable External") }
                                        }
                                    }
                                    if (!state.hasTermuxPermission) {
                                        OutlinedButton(onClick = onRequestTermuxPermission, modifier = Modifier.fillMaxWidth()) {
                                            Text("Grant RUN_COMMAND Permission")
                                        }
                                    }
                                    ToggleRow("Auto-start Termux server on launch", state.settings.autoStartTermux) { vm.setAutoStart(it) }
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
                                                    ClaudeWaveDots(color = colors.primary, dotSize = 4.dp)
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
                                        enabled = !fetchingTts,
                                    ) {
                                        if (fetchingTts) {
                                            ClaudeWaveDots(color = colors.primary, dotSize = 4.dp)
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
                            val wakeHeld by com.darkboyjyoti.opencode.data.TermuxKeepAliveService.wakeLockHeld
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
                                        text = "Keep Alive in Background",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurface,
                                    )
                                    Text(
                                        text = "Runs a lightweight foreground service so Android doesn't close the app when minimized",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = state.settings.keepAliveEnabled,
                                    onCheckedChange = { vm.setKeepAliveEnabled(it) },
                                    colors = claudeSwitchColors(),
                                )
                            }
                            HorizontalDivider(color = colors.outline.copy(alpha = 0.4f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                val wakeRowEnabled = state.settings.keepAliveEnabled
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = "CPU & Wi-Fi WakeLock",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (wakeRowEnabled) colors.onSurface else colors.onSurface.copy(alpha = 0.45f),
                                    )
                                    Text(
                                        text = if (wakeHeld) "Active — prevents sleep when minimized" else "Keep chat streams, bridge & scheduler awake",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when {
                                            !wakeRowEnabled -> colors.onSurfaceVariant.copy(alpha = 0.45f)
                                            wakeHeld -> EmeraldOk
                                            else -> colors.onSurfaceVariant
                                        },
                                    )
                                }
                                Switch(
                                    checked = state.settings.wakeLockEnabled,
                                    enabled = state.settings.keepAliveEnabled,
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

                        SectionCard("Phantom Process Killer") {
                            val ppkOk = phantomInfo.status != com.darkboyjyoti.opencode.data.PhantomProcessStatus.ACTIVE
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
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = when (phantomInfo.status) {
                                            com.darkboyjyoti.opencode.data.PhantomProcessStatus.DISABLED -> "Disabled (Optimal)"
                                            com.darkboyjyoti.opencode.data.PhantomProcessStatus.NOT_AFFECTED -> "Not affected"
                                            com.darkboyjyoti.opencode.data.PhantomProcessStatus.ACTIVE -> "Active (Action recommended)"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = if (ppkOk) colors.onSurface else AmberWarn,
                                    )
                                    Text(
                                        text = phantomInfo.androidVersionLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        phantomInfo = com.darkboyjyoti.opencode.data.PhantomProcessHelper.inspect(ctx)
                                        vm.showToast("Refreshed system status")
                                    },
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh status")
                                }
                            }
                            if (phantomInfo.steps.isNotEmpty()) {
                                HorizontalDivider(color = colors.outline.copy(alpha = 0.4f))
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    phantomInfo.steps.forEachIndexed { idx, step ->
                                        val cleanedStep = step.trim().replaceFirst(Regex("^\\d+\\.\\s*"), "")
                                        Text(
                                            text = "${idx + 1}. $cleanedStep",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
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
                                            autoDetectedName ?: "Auto-detected",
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
                                ) {
                                    Text("Save")
                                }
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
                    text = "Security risk: Binding to 0.0.0.0 exposes your local OpenCode server to all devices on the same Wi-Fi/LAN over unencrypted HTTP.\n\n• Keep a strong server password set.\n• Avoid public or untrusted Wi-Fi networks.\n• The Termux server will restart to apply this change.",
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
                                        if (name.isBlank()) name = "Termux (Local)"
                                        url = "http://127.0.0.1:4096"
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

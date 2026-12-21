package com.darkboyjyoti.opencode.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkboyjyoti.opencode.data.TermuxBridge
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.SetupStep
import com.darkboyjyoti.opencode.ui.theme.AmberWarn
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily

@Composable
fun OnboardingWizardModal(
    state: AppUiState,
    vm: MainViewModel,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onRequestTermuxPermission: () -> Unit,
) {
    if (state.setupStep == SetupStep.NONE) return

    val colors = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    val stepProgress = when (state.setupStep) {
        SetupStep.CHOOSE_MODE -> 0.2f
        SetupStep.REMOTE_SETUP -> 0.85f
        SetupStep.TERMUX_PERMISSION -> 0.45f
        SetupStep.TERMUX_CHECKING -> 0.65f
        SetupStep.TERMUX_EXTERNAL_APPS -> 0.65f
        SetupStep.TERMUX_INSTALL -> 0.8f
        SetupStep.TERMUX_PASSWORD -> 1.0f
        SetupStep.NONE -> 1.0f
    }
    val stepLabel = when (state.setupStep) {
        SetupStep.CHOOSE_MODE -> "Step 1 of 4 · Mode"
        SetupStep.REMOTE_SETUP -> "Remote Server"
        SetupStep.TERMUX_PERMISSION -> "Step 2 of 4 · Permissions"
        SetupStep.TERMUX_CHECKING -> "Step 3 of 4 · Checking"
        SetupStep.TERMUX_EXTERNAL_APPS -> "Step 3 of 4 · Termux Access"
        SetupStep.TERMUX_INSTALL -> "Step 3 of 4 · Install OpenCode"
        SetupStep.TERMUX_PASSWORD -> "Step 4 of 4 · Connect"
        SetupStep.NONE -> ""
    }
    val animatedProgress by animateFloatAsState(
        targetValue = stepProgress,
        animationSpec = tween(260),
        label = "onboarding_progress",
    )

    val canGoBack = state.setupStep != SetupStep.CHOOSE_MODE && state.setupStep != SetupStep.TERMUX_CHECKING
    val canDismissCompletely = state.settings.onboardingCompleted

    Surface(
        color = colors.background,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            // Top bar with symmetric Back / Close slots + centered animated step progress
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (canGoBack) {
                        IconButton(
                            onClick = {
                                keyboard?.hide()
                                vm.setSetupStep(SetupStep.CHOOSE_MODE)
                            },
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = colors.onSurface,
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stepLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary,
                        textAlign = TextAlign.Center,
                    )
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        color = colors.primary,
                        trackColor = colors.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(99.dp)),
                    )
                }
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (canDismissCompletely) {
                        IconButton(
                            onClick = {
                                keyboard?.hide()
                                vm.setSetupStep(SetupStep.NONE)
                            },
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = state.setupStep,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                modifier = Modifier.weight(1f),
                label = "onboarding_step_content",
            ) { step ->
                when (step) {
                    SetupStep.NONE -> Unit

                    SetupStep.CHOOSE_MODE -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Spacer(Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(colors.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Terminal,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                            Text(
                                text = "Welcome to OpenCode",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.onBackground,
                            )
                            Text(
                                text = "Choose how you want to run OpenCode. Local Termux mode sets up permissions, checks external access, and installs OpenCode automatically.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))

                            Surface(
                                onClick = { vm.startTermuxWizard(hasNotificationPermission = hasNotificationPermission) },
                                color = colors.surfaceVariant,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.2.dp, colors.primary.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(colors.primaryContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Terminal, null, tint = colors.primary, modifier = Modifier.size(24.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            "Termux (This Device)",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.onSurface,
                                        )
                                        Text(
                                            "Auto-check permissions, enable Termux external apps if needed, install OpenCode & connect.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            Surface(
                                onClick = { vm.setSetupStep(SetupStep.REMOTE_SETUP) },
                                color = colors.surfaceVariant,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, colors.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(colors.surface),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Cloud, null, tint = colors.primary, modifier = Modifier.size(24.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            "Remote / PC Server",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.onSurface,
                                        )
                                        Text(
                                            "Connect to an OpenCode server running on your PC, Mac, or Linux VPS via URL & password.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SetupStep.REMOTE_SETUP -> {
                        var name by remember { mutableStateOf("") }
                        var url by remember { mutableStateOf("") }
                        var pass by remember { mutableStateOf("") }
                        Column(
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = "Connect Remote Server",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.onBackground,
                                )
                                Text(
                                    text = "Enter your OpenCode server URL and password (if enabled).",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                )
                                OutlinedTextField(
                                    value = name,
                                    onValueChange = { name = it },
                                    label = { Text("Server Name") },
                                    placeholder = { Text("Home PC / Linux VPS") },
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
                                    value = pass,
                                    onValueChange = { pass = it },
                                    label = { Text("Server Password (optional)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = {
                                        if (url.isNotBlank()) {
                                            keyboard?.hide()
                                            vm.completeRemoteWizard(name, url, pass)
                                        }
                                    }),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                            ) {
                                Button(
                                    onClick = {
                                        keyboard?.hide()
                                        vm.completeRemoteWizard(name, url, pass)
                                    },
                                    enabled = url.isNotBlank(),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp),
                                ) {
                                    Text("Connect", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    SetupStep.TERMUX_PERMISSION -> {
                        val readyToContinue = state.termuxInstalled && state.hasTermuxPermission
                        Column(modifier = Modifier.fillMaxSize()) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = "Grant Permissions",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.onBackground,
                                )
                                Text(
                                    text = "Allow notifications and Termux shell access so OpenCode can stay alive in the background and manage your local server automatically.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(2.dp))

                                OnboardingPermissionCard(
                                    icon = Icons.Rounded.Terminal,
                                    title = "Termux App",
                                    subtitle = if (state.termuxInstalled) {
                                        "Termux is installed on this device."
                                    } else {
                                        "Install Termux from GitHub Releases or F-Droid (avoid Play Store build)."
                                    },
                                    granted = state.termuxInstalled,
                                    grantedLabel = "Installed",
                                    actionLabel = "Get Termux",
                                    onAction = {
                                        runCatching {
                                            val intent = Intent(
                                                Intent.ACTION_VIEW,
                                                Uri.parse("https://github.com/termux/termux-app/releases/latest"),
                                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            ctx.startActivity(intent)
                                        }
                                    },
                                )

                                OnboardingPermissionCard(
                                    icon = Icons.Rounded.Notifications,
                                    title = "Notification Permission",
                                    subtitle = "Required for background keep-alive status, WakeLock toggle, and agent reminders.",
                                    granted = hasNotificationPermission,
                                    grantedLabel = "Allowed",
                                    actionLabel = "Allow",
                                    onAction = onRequestNotificationPermission,
                                )

                                OnboardingPermissionCard(
                                    icon = Icons.Rounded.Security,
                                    title = "Termux External Command",
                                    subtitle = "Allows this app to check, install, and start OpenCode in Termux (RUN_COMMAND).",
                                    granted = state.hasTermuxPermission,
                                    grantedLabel = "Allowed",
                                    actionLabel = if (state.termuxInstalled) "Allow" else "Install Termux First",
                                    actionEnabled = state.termuxInstalled,
                                    onAction = onRequestTermuxPermission,
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (!state.termuxInstalled) {
                                    OutlinedButton(
                                        onClick = { vm.refreshTermuxStatus() },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp),
                                    ) {
                                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Re-check Termux")
                                    }
                                }
                                Button(
                                    onClick = { vm.checkTermuxOpenCodeInstalled() },
                                    enabled = readyToContinue,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp),
                                ) {
                                    Text("Continue", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    SetupStep.TERMUX_CHECKING -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                color = colors.surfaceVariant,
                                shape = RoundedCornerShape(22.dp),
                                border = BorderStroke(1.dp, colors.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    CircularProgressIndicator(
                                        color = colors.primary,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(34.dp),
                                    )
                                    Text(
                                        text = "Checking Termux Setup",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.onSurface,
                                    )
                                    Text(
                                        text = "Checking external app access and verifying if OpenCode is installed in Termux...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    SetupStep.TERMUX_EXTERNAL_APPS -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(AmberWarn.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Terminal, null, tint = AmberWarn, modifier = Modifier.size(28.dp))
                                }
                                Text(
                                    text = "Enable External Apps in Termux",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.onBackground,
                                )
                                Text(
                                    text = "Termux has allow-external-apps disabled right now. Copy & paste this one safe command in Termux — it updates ~/.termux/termux.properties, reloads Termux, returns here, and automatically checks if OpenCode is installed.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Surface(
                                        color = AmberWarn.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.4f)),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = "1. Enable External",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = AmberWarn,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        )
                                    }
                                    Surface(
                                        color = colors.surfaceVariant,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, colors.outline),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = "2. Check / Install OpenCode",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        )
                                    }
                                }

                                Surface(
                                    color = colors.surfaceVariant,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, colors.outline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = "HOW IT WORKS",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.primary,
                                        )
                                        Text(
                                            text = "1. Tap \"Copy Command & Open Termux\" below.\n2. Long-press inside Termux → Paste → press Enter.\n3. Termux reloads settings and brings you right back here automatically.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurface,
                                            lineHeight = 20.sp,
                                        )
                                    }
                                }

                                Surface(
                                    color = colors.surface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, colors.outline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = "SAFE IN-PLACE COMMAND",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onSurfaceVariant,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            IconButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(TermuxBridge.ALLOW_EXTERNAL_CMD))
                                                    vm.showToast("Command copied")
                                                },
                                                modifier = Modifier.size(30.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ContentCopy,
                                                    contentDescription = "Copy command",
                                                    tint = colors.primary,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                        Text(
                                            text = TermuxBridge.ALLOW_EXTERNAL_CMD,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = MonoFontFamily,
                                                fontSize = 11.sp,
                                                lineHeight = 16.sp,
                                            ),
                                            color = colors.onSurface,
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(TermuxBridge.ALLOW_EXTERNAL_CMD))
                                        vm.markAwaitingTermuxReturn(SetupStep.TERMUX_EXTERNAL_APPS)
                                        vm.showToast("Command copied! Paste & press Enter in Termux")
                                        TermuxBridge.openTermux(ctx)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp),
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Copy Command & Open Termux", fontWeight = FontWeight.SemiBold)
                                }
                                FilledTonalButton(
                                    onClick = { vm.checkTermuxOpenCodeInstalled() },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp),
                                ) {
                                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Re-check Now")
                                }
                            }
                        }
                    }

                    SetupStep.TERMUX_INSTALL -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(colors.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Download, null, tint = colors.primary, modifier = Modifier.size(28.dp))
                                }
                                Text(
                                    text = "Install OpenCode in Termux",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.onBackground,
                                )
                                Text(
                                    text = "OpenCode CLI was not detected in Termux yet. Tap Install below to open Termux directly with live percentage progress and auto-return once finished.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                )

                                Surface(
                                    color = colors.surfaceVariant,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, colors.outline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = "WHAT WILL RUN IN TERMUX",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.primary,
                                        )
                                        Text(
                                            text = "• 10%  Update Termux package lists (pkg update)\n• 35%  Install curl if missing\n• 60%  Download & install OpenCode CLI\n• 100% Verify installation & return to app",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurface,
                                            lineHeight = 20.sp,
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = { vm.launchTermuxInstallFromWizard() },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp),
                                ) {
                                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Install OpenCode in Termux", fontWeight = FontWeight.SemiBold)
                                }
                                FilledTonalButton(
                                    onClick = { vm.checkTermuxOpenCodeInstalled() },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp),
                                ) {
                                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Verify Installation")
                                }
                            }
                        }
                    }

                    SetupStep.TERMUX_PASSWORD -> {
                        var pass by remember {
                            mutableStateOf(
                                state.settings.servers
                                    .find { it.isTermuxLocal }
                                    ?.password
                                    .orEmpty()
                            )
                        }
                        val verText = state.onboardingTermuxVersion.trim()
                        Column(modifier = Modifier.fillMaxSize()) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Surface(
                                    color = EmeraldOk.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(99.dp),
                                    border = BorderStroke(1.dp, EmeraldOk.copy(alpha = 0.4f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, null, tint = EmeraldOk, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = if (verText.isNotBlank()) "OpenCode v$verText ready in Termux" else "OpenCode ready in Termux",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = EmeraldOk,
                                        )
                                    }
                                }
                                Text(
                                    text = "Set Local Server Password",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.onBackground,
                                )
                                Text(
                                    text = "Choose a password for OPENCODE_PASSWORD to secure your local Termux server and connect automatically.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                )
                                val passFocusRequester = remember { FocusRequester() }
                                androidx.compose.runtime.LaunchedEffect(Unit) {
                                    kotlinx.coroutines.delay(120)
                                    runCatching { passFocusRequester.requestFocus() }
                                    keyboard?.show()
                                }
                                OutlinedTextField(
                                    value = pass,
                                    onValueChange = { pass = it },
                                    label = { Text("Server Password (e.g. mycode)") },
                                    leadingIcon = { Icon(Icons.Rounded.Key, null, modifier = Modifier.size(18.dp)) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = {
                                        if (pass.isNotBlank()) {
                                            keyboard?.hide()
                                            vm.completeTermuxWizard(pass)
                                        }
                                    }),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(passFocusRequester),
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                            ) {
                                Button(
                                    onClick = {
                                        keyboard?.hide()
                                        vm.completeTermuxWizard(pass)
                                    },
                                    enabled = pass.isNotBlank(),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp),
                                ) {
                                    Text("Start Server & Connect", fontWeight = FontWeight.SemiBold)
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
private fun OnboardingPermissionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    grantedLabel: String,
    actionLabel: String,
    actionEnabled: Boolean = true,
    onAction: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (granted) EmeraldOk.copy(alpha = 0.45f) else colors.outline,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (granted) EmeraldOk.copy(alpha = 0.15f) else colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (granted) EmeraldOk else colors.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            if (granted) {
                Surface(
                    color = EmeraldOk.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(99.dp),
                ) {
                    Text(
                        text = grantedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = EmeraldOk,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            } else {
                FilledTonalButton(
                    onClick = onAction,
                    enabled = actionEnabled,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colors.primaryContainer,
                        contentColor = colors.primary,
                    ),
                ) {
                    Text(actionLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

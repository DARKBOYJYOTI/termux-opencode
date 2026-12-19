package com.darkboyjyoti.opencode.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.darkboyjyoti.opencode.BuildConfig
import com.darkboyjyoti.opencode.data.AppUpdateManager
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.AppUpdatePhase
import com.darkboyjyoti.opencode.ui.AppUpdateUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily
import com.darkboyjyoti.opencode.ui.theme.claudeSwitchColors

@Composable
fun AboutSubPage(
    state: AppUiState,
    vm: MainViewModel,
) {
    val ctx = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val isStandalone = AppUpdateManager.isStandalone
    val upd = state.appUpdate

    fun openUrl(url: String) {
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    // ── 1. App Identity Hero Card ──────────────────────────────────────────────
    Surface(
        color = colors.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.outline.copy(alpha = 0.55f), RoundedCornerShape(22.dp)),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.primary.copy(alpha = 0.14f))
                        .border(1.dp, colors.primary.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = AppUpdateManager.appDisplayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface,
                    )
                    Text(
                        text = AppUpdateManager.editionLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                Surface(
                    color = colors.primary.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = AppUpdateManager.fullVersionLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Text(
                text = if (isStandalone) {
                    "All-in-one Android AI coding workspace powered by a self-contained Debian/proot OpenCode engine — no external Termux installation required."
                } else {
                    "Native Android client for OpenCode running directly inside Termux or on any remote LAN/cloud OpenCode server with live streaming, files, diff, and terminal."
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AboutMetaChip(label = "Package", value = BuildConfig.APPLICATION_ID, modifier = Modifier.weight(1f))
                AboutMetaChip(label = "Build", value = "${BuildConfig.VERSION_CODE} (${BuildConfig.BUILD_TYPE})")
            }
        }
    }

    // ── 2. App Updates (GitHub Releases) ───────────────────────────────────────
    AboutSectionCard(
        title = "App Updates",
        icon = Icons.Rounded.SystemUpdate,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = "Check for updates on startup",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                )
                Text(
                    text = "Automatically check GitHub Releases when opening the app",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Switch(
                checked = state.settings.autoCheckAppUpdates,
                onCheckedChange = { vm.setAutoCheckAppUpdates(it) },
                colors = claudeSwitchColors(),
            )
        }

        HorizontalDivider(color = colors.outline.copy(alpha = 0.35f))

        val statusText = when (upd.phase) {
            AppUpdatePhase.CHECKING -> "Checking GitHub Releases..."
            AppUpdatePhase.UPDATE_AVAILABLE -> "Update available: ${upd.updateInfo?.versionTag ?: ""}"
            AppUpdatePhase.DOWNLOADING -> "Downloading update (${if (upd.downloadPercent >= 0) "${upd.downloadPercent}%" else "..."})"
            AppUpdatePhase.READY_TO_INSTALL -> "Update downloaded — ready to install"
            AppUpdatePhase.UP_TO_DATE -> "You're up to date (${AppUpdateManager.fullVersionLabel})"
            AppUpdatePhase.ERROR -> upd.errorMessage ?: "Could not check for updates"
            AppUpdatePhase.IDLE -> "Source: GitHub Releases (${AppUpdateManager.REPO_OWNER}/${AppUpdateManager.REPO_NAME})"
        }
        val statusColor = when (upd.phase) {
            AppUpdatePhase.UPDATE_AVAILABLE, AppUpdatePhase.READY_TO_INSTALL -> colors.primary
            AppUpdatePhase.ERROR -> colors.error
            else -> colors.onSurfaceVariant
        }

        Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall,
            color = statusColor,
            fontWeight = if (upd.phase == AppUpdatePhase.UPDATE_AVAILABLE || upd.phase == AppUpdatePhase.READY_TO_INSTALL) {
                FontWeight.SemiBold
            } else FontWeight.Normal,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    if (upd.updateInfo != null && (upd.phase == AppUpdatePhase.UPDATE_AVAILABLE || upd.phase == AppUpdatePhase.READY_TO_INSTALL || upd.phase == AppUpdatePhase.DOWNLOADING)) {
                        vm.showAppUpdateModal()
                    } else {
                        vm.checkForAppUpdate(manual = true)
                    }
                },
                enabled = upd.phase != AppUpdatePhase.CHECKING,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f),
            ) {
                if (upd.phase == AppUpdatePhase.CHECKING) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colors.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Checking...")
                } else if (upd.updateInfo != null && (upd.phase == AppUpdatePhase.UPDATE_AVAILABLE || upd.phase == AppUpdatePhase.READY_TO_INSTALL)) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (upd.phase == AppUpdatePhase.READY_TO_INSTALL) "Install Update" else "View Update")
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Check for Updates")
                }
            }

            OutlinedButton(
                onClick = { openUrl(AppUpdateManager.RELEASES_URL) },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text("Releases")
                Spacer(Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
            }
        }
    }

    // ── 3. Help & Quick Guide ──────────────────────────────────────────────────
    AboutSectionCard(
        title = if (isStandalone) "Help · OpenCode Standalone" else "Help · OpenCode Termux",
        icon = Icons.AutoMirrored.Rounded.HelpOutline,
    ) {
        if (isStandalone) {
            ExpandableInfoRow(
                title = "How OpenCode Standalone Works",
                body = "OpenCode Standalone bundles its own self-contained Debian/proot environment and OpenCode server inside the app. Once initialized, it starts automatically in the background with no external Termux app needed.",
            )
            HorizontalDivider(color = colors.outline.copy(alpha = 0.3f))
            ExpandableInfoRow(
                title = "Quick Chat Commands & File Browser",
                body = "• Type /files (or /fm) in the chat box to open the current folder File Manager modal with instant search, sort, new file/folder, and quick @path insertion.\n• Type @ to reference files or switch agents (@Build, @Plan, @General).\n• Tap the Context bar below the model pill to inspect token usage or compact the session.",
            )
            HorizontalDivider(color = colors.outline.copy(alpha = 0.3f))
            ExpandableInfoRow(
                title = "Permissions, Shizuku & Automation",
                body = "Use Settings → AI & Android Permissions to manage storage, notifications, and optional Shizuku access. Use Memory & Automation to configure persistent cross-session memory and scheduled prompts.",
            )
            HorizontalDivider(color = colors.outline.copy(alpha = 0.3f))
            ExpandableInfoRow(
                title = "Keeping Background Engine Alive",
                body = "If Android stops long-running tasks in the background, disable battery optimization for OpenCode Standalone in Settings → System & Stability and keep Wake Lock enabled.",
            )
        } else {
            ExpandableInfoRow(
                title = "How OpenCode Termux Works",
                body = "OpenCode Termux connects to the OpenCode server running in your local Termux environment (via RUN_COMMAND bridge) or any remote OpenCode server on your LAN/cloud.",
            )
            HorizontalDivider(color = colors.outline.copy(alpha = 0.3f))
            ExpandableInfoRow(
                title = "Termux Setup Requirements",
                body = "1. Install Termux from F-Droid or GitHub (not Play Store).\n2. Grant 'Run commands in Termux environment' permission.\n3. Enable allow-external-apps=true in ~/.termux/termux.properties.\n4. Use Settings → OpenCode Engine to install or upgrade the OpenCode CLI.",
            )
            HorizontalDivider(color = colors.outline.copy(alpha = 0.3f))
            ExpandableInfoRow(
                title = "Quick Chat Commands & File Browser",
                body = "• Type /files (or /fm) in the chat box to browse, search, sort, create, or edit files in the current directory right from chat.\n• Type @ to attach file paths or pick an agent.\n• Tap the Context bar under the composer to view token details or run /compact.",
            )
            HorizontalDivider(color = colors.outline.copy(alpha = 0.3f))
            ExpandableInfoRow(
                title = "Phantom Process Killer (Android 12+)",
                body = "Android 12+ may terminate background Termux child processes (signal 9). Check Settings → System & Stability for the built-in Phantom Process Killer status and fix guide.",
            )
        }
    }

    // ── 4. Terms of Service, Privacy & Credits ─────────────────────────────────
    AboutSectionCard(
        title = "Terms of Service & Privacy",
        icon = Icons.Rounded.Gavel,
    ) {
        ExpandableInfoRow(
            title = "Terms of Service (ToS)",
            body = "1. Open-Source AS-IS Software: ${AppUpdateManager.appDisplayName} is provided \"as is\" without warranties of any kind. You use the software at your own discretion and risk.\n\n" +
                "2. AI & Shell Execution Responsibility: OpenCode can execute terminal commands, modify files, and interact with external APIs or MCP servers. Always review destructive commands, file edits, and permissions before approving.\n\n" +
                "3. Third-Party Providers & Billing: Connecting external AI model providers (OpenAI, Anthropic, Google Gemini, Groq, OpenRouter, etc.) is subject to each provider's own terms and billing policies. You are solely responsible for your API keys and usage costs.\n\n" +
                "4. Acceptable Use: Do not use this app for unauthorized access, malware creation, or violating applicable laws.",
        )
        HorizontalDivider(color = colors.outline.copy(alpha = 0.3f))
        ExpandableInfoRow(
            title = "Privacy & Local-First Data",
            body = "• Local Storage Only: Your chat history, server profiles, drafts, and API keys stay locally on your device (or your own configured OpenCode server). This app collects zero analytics, ads, or telemetry.\n\n" +
                "• Network Requests: Network traffic only goes to (a) your configured OpenCode server, (b) AI/STT/TTS providers you explicitly enable, and (c) GitHub Releases API when checking for or downloading app updates.",
        )
        HorizontalDivider(color = colors.outline.copy(alpha = 0.3f))
        ExpandableInfoRow(
            title = "Open Source & Credits",
            body = "Built with Kotlin, Jetpack Compose, Material 3, OkHttp, and Termux terminal emulator components. Powered by the OpenCode ecosystem.\n\nMaintained by DARKBOYJYOTI · GitHub: ${AppUpdateManager.REPO_OWNER}/${AppUpdateManager.REPO_NAME}",
        )

        HorizontalDivider(color = colors.outline.copy(alpha = 0.35f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = { openUrl(AppUpdateManager.REPO_URL) },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("GitHub Repo", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = { openUrl(AppUpdateManager.ISSUES_URL) },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Report Issue", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun AboutMetaChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, colors.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = MonoFontFamily,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AboutSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceVariant.copy(alpha = 0.42f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.outline.copy(alpha = 0.45f), RoundedCornerShape(20.dp)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
            }
            content()
        }
    }
}

@Composable
private fun ExpandableInfoRow(
    title: String,
    body: String,
    initiallyExpanded: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colors.onSurface,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
            )
        }
    }
}

@Composable
fun AppUpdateModal(
    updateState: AppUpdateUiState,
    vm: MainViewModel,
) {
    val ctx = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val info = updateState.updateInfo ?: return
    val isDownloading = updateState.phase == AppUpdatePhase.DOWNLOADING

    Dialog(
        onDismissRequest = {
            if (!isDownloading) vm.dismissAppUpdateModal()
        },
        properties = DialogProperties(
            dismissOnBackPress = !isDownloading,
            dismissOnClickOutside = !isDownloading,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .border(1.dp, colors.outline.copy(alpha = 0.5f), RoundedCornerShape(28.dp)),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = when (updateState.phase) {
                                    AppUpdatePhase.READY_TO_INSTALL -> Icons.Rounded.InstallMobile
                                    AppUpdatePhase.ERROR -> Icons.Rounded.ErrorOutline
                                    else -> Icons.Rounded.NewReleases
                                },
                                contentDescription = null,
                                tint = if (updateState.phase == AppUpdatePhase.ERROR) colors.error else colors.primary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Column {
                            Text(
                                text = when (updateState.phase) {
                                    AppUpdatePhase.DOWNLOADING -> "Downloading Update"
                                    AppUpdatePhase.READY_TO_INSTALL -> "Ready to Install"
                                    AppUpdatePhase.ERROR -> "Update Error"
                                    else -> "Update Available"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.onSurface,
                            )
                            Text(
                                text = AppUpdateManager.appDisplayName,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                    if (!isDownloading) {
                        IconButton(
                            onClick = { vm.dismissAppUpdateModal() },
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
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        color = colors.primary.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = "v${AppUpdateManager.currentVersion}  →  v${info.normalizedVersion}",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                    val sizeLabel = AppUpdateManager.formatFileSize(info.apkSizeBytes)
                    if (sizeLabel.isNotBlank()) {
                        Surface(
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = sizeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                when (updateState.phase) {
                    AppUpdatePhase.DOWNLOADING -> {
                        val pct = updateState.downloadPercent
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                Text(
                                    text = if (pct >= 0) "$pct%" else "Downloading...",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primary,
                                )
                                val dlStr = AppUpdateManager.formatFileSize(updateState.downloadedBytes)
                                val totStr = AppUpdateManager.formatFileSize(updateState.totalBytes)
                                val spdStr = if (updateState.speedBytesPerSec > 0L) {
                                    "${AppUpdateManager.formatFileSize(updateState.speedBytesPerSec)}/s"
                                } else ""
                                Text(
                                    text = buildString {
                                        if (dlStr.isNotBlank()) append(dlStr)
                                        if (totStr.isNotBlank()) append(" / $totStr")
                                        if (spdStr.isNotBlank()) append(" · $spdStr")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    color = colors.onSurfaceVariant,
                                )
                            }

                            if (pct >= 0) {
                                LinearProgressIndicator(
                                    progress = { (pct / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    strokeCap = StrokeCap.Round,
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    strokeCap = StrokeCap.Round,
                                )
                            }

                            Text(
                                text = info.apkName,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    AppUpdatePhase.READY_TO_INSTALL -> {
                        Surface(
                            color = colors.primary.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.primary.copy(alpha = 0.28f), RoundedCornerShape(16.dp)),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "APK downloaded (100%)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.onSurface,
                                    )
                                }
                                Text(
                                    text = if (updateState.needsInstallPermission) {
                                        "Allow 'Install unknown apps' for ${AppUpdateManager.appDisplayName} in Android Settings, then tap Install Now."
                                    } else {
                                        "Tap Install Now to launch the Android package installer and upgrade in place."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    AppUpdatePhase.ERROR -> {
                        Surface(
                            color = colors.errorContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = updateState.errorMessage ?: "Download failed. Please try again.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onErrorContainer,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }

                    else -> {
                        Surface(
                            color = colors.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.outline.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 210.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "What's New",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurface,
                                )
                                Text(
                                    text = info.changelog,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when (updateState.phase) {
                        AppUpdatePhase.DOWNLOADING -> {
                            OutlinedButton(
                                onClick = { vm.cancelAppUpdateDownload() },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Cancel Download")
                            }
                        }

                        AppUpdatePhase.READY_TO_INSTALL -> {
                            if (updateState.needsInstallPermission) {
                                OutlinedButton(
                                    onClick = { AppUpdateManager.openInstallPermissionSettings(ctx) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Allow Permission", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else {
                                TextButton(
                                    onClick = { vm.dismissAppUpdateModal() },
                                    modifier = Modifier.weight(0.75f),
                                ) {
                                    Text("Later")
                                }
                            }
                            Button(
                                onClick = { vm.installDownloadedAppUpdate(ctx) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1.25f),
                            ) {
                                Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Install Now")
                            }
                        }

                        AppUpdatePhase.ERROR -> {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        ctx.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(info.releasePageUrl))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("GitHub")
                            }
                            Button(
                                onClick = { vm.startAppUpdateDownload() },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Retry")
                            }
                        }

                        else -> {
                            OutlinedButton(
                                onClick = { vm.ignoreCurrentAppUpdate() },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Ignore")
                            }
                            Button(
                                onClick = { vm.startAppUpdateDownload() },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primary,
                                    contentColor = colors.onPrimary,
                                ),
                                modifier = Modifier.weight(1.2f),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Update")
                            }
                        }
                    }
                }
            }
        }
    }
}

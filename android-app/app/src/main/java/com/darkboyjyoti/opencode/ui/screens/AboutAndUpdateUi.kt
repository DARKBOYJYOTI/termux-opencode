package com.darkboyjyoti.opencode.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.darkboyjyoti.opencode.BuildConfig
import com.darkboyjyoti.opencode.R
import com.darkboyjyoti.opencode.data.AppUpdateManager
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.AppUpdatePhase
import com.darkboyjyoti.opencode.ui.AppUpdateUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily
import com.darkboyjyoti.opencode.ui.theme.claudeSwitchColors

private enum class AboutDocDialog {
    HELP,
    TOS,
    PRIVACY,
    CREDITS,
}

private data class AboutDocSection(
    val heading: String,
    val body: String,
)

@Composable
fun AboutSubPage(
    state: AppUiState,
    vm: MainViewModel,
) {
    val ctx = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val isStandalone = AppUpdateManager.isStandalone
    val upd = state.appUpdate
    var openDialog by remember { mutableStateOf<AboutDocDialog?>(null) }

    fun openUrl(url: String) {
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    val shortEdition = if (isStandalone) "Standalone" else "Termux Edition"

    // ── 1. Minimal App Header ──────────────────────────────────────────────────
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, colors.outline.copy(alpha = 0.45f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_background),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                contentDescription = AppUpdateManager.appDisplayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Text(
            text = AppUpdateManager.appDisplayName,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = colors.onSurface,
        )
        Text(
            text = "${AppUpdateManager.fullVersionLabel} · $shortEdition",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        val heartTransition = rememberInfiniteTransition(label = "made_with_heart")
        val heartAlpha by heartTransition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "heart_alpha",
        )
        val heartScale by heartTransition.animateFloat(
            initialValue = 0.90f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "heart_scale",
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "Made with ",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant.copy(alpha = 0.85f),
            )
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = "love",
                tint = Color(0xFFFF5A6E),
                modifier = Modifier
                    .size(14.dp)
                    .graphicsLayer {
                        alpha = heartAlpha
                        scaleX = heartScale
                        scaleY = heartScale
                    },
            )
            Text(
                text = " by Jyoti Karmakar",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = colors.onSurfaceVariant.copy(alpha = 0.92f),
            )
        }
    }

    // ── 2. App Updates (GitHub Releases) ───────────────────────────────────────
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
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "App Updates",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
            }

            val statusText = when (upd.phase) {
                AppUpdatePhase.CHECKING -> "Checking GitHub Releases..."
                AppUpdatePhase.UPDATE_AVAILABLE -> "Update available: ${upd.updateInfo?.versionTag ?: ""}"
                AppUpdatePhase.DOWNLOADING -> "Downloading (${if (upd.downloadPercent >= 0) "${upd.downloadPercent}%" else "..."})"
                AppUpdatePhase.READY_TO_INSTALL -> "Update ready to install"
                AppUpdatePhase.UP_TO_DATE -> "Up to date · ${AppUpdateManager.fullVersionLabel}"
                AppUpdatePhase.ERROR -> upd.errorMessage ?: "Could not check for updates"
                AppUpdatePhase.IDLE -> "GitHub Releases · ${AppUpdateManager.fullVersionLabel}"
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
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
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
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp),
                    modifier = Modifier.wrapContentWidth(),
                ) {
                    if (upd.phase == AppUpdatePhase.CHECKING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = colors.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Checking...")
                    } else if (upd.updateInfo != null && (upd.phase == AppUpdatePhase.UPDATE_AVAILABLE || upd.phase == AppUpdatePhase.READY_TO_INSTALL)) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (upd.phase == AppUpdatePhase.READY_TO_INSTALL) "Install Update" else "View Update")
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Check for Updates")
                    }
                }
            }
        }
    }

    // ── 3. Clean List Group: Help, Legal & Links ───────────────────────────────
    Surface(
        color = colors.surfaceVariant.copy(alpha = 0.42f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.outline.copy(alpha = 0.45f), RoundedCornerShape(20.dp)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            AboutActionRow(
                icon = Icons.AutoMirrored.Rounded.HelpOutline,
                title = "Help & Quick Guide",
                onClick = { openDialog = AboutDocDialog.HELP },
            )
            HorizontalDivider(
                color = colors.outline.copy(alpha = 0.25f),
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            AboutActionRow(
                icon = Icons.Rounded.Gavel,
                title = "Terms of Service",
                onClick = { openDialog = AboutDocDialog.TOS },
            )
            HorizontalDivider(
                color = colors.outline.copy(alpha = 0.25f),
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            AboutActionRow(
                icon = Icons.Rounded.Security,
                title = "Privacy Policy",
                onClick = { openDialog = AboutDocDialog.PRIVACY },
            )
            HorizontalDivider(
                color = colors.outline.copy(alpha = 0.25f),
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            AboutActionRow(
                icon = Icons.Rounded.Code,
                title = "Open Source & Credits",
                onClick = { openDialog = AboutDocDialog.CREDITS },
            )
            HorizontalDivider(
                color = colors.outline.copy(alpha = 0.25f),
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            AboutActionRow(
                icon = Icons.AutoMirrored.Rounded.OpenInNew,
                title = "GitHub Repository",
                external = true,
                onClick = { openUrl(AppUpdateManager.REPO_URL) },
            )
            HorizontalDivider(
                color = colors.outline.copy(alpha = 0.25f),
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            AboutActionRow(
                icon = Icons.Rounded.BugReport,
                title = "Report an Issue",
                external = true,
                onClick = { openUrl(AppUpdateManager.ISSUES_URL) },
            )
        }
    }



    // ── Detail Modal Dialog for Help / ToS / Privacy / Credits ─────────────────
    val activeDialog = openDialog
    if (activeDialog != null) {
        val (title, icon, sections) = when (activeDialog) {
            AboutDocDialog.HELP -> Triple(
                if (isStandalone) "Help · Standalone" else "Help · Termux",
                Icons.AutoMirrored.Rounded.HelpOutline,
                if (isStandalone) {
                    listOf(
                        AboutDocSection(
                            "How Standalone Works",
                            "Bundles a self-contained Debian/proot environment and OpenCode server inside the app. Once initialized, it starts automatically with no external Termux app needed.",
                        ),
                        AboutDocSection(
                            "Chat Shortcuts & File Browser",
                            "• /files (or /fm) — browse, search, sort, create, or edit files in the current directory directly from chat.\n• @ — attach file paths or switch agents (@Build, @Plan, @General).\n• Tap the Context bar below the model pill to inspect token usage or run /compact.",
                        ),
                        AboutDocSection(
                            "Permissions & Automation",
                            "Use Settings → AI & Android Permissions for storage, notifications, and optional Shizuku access. Configure cross-session memory and scheduled prompts in Memory & Automation.",
                        ),
                        AboutDocSection(
                            "Background Stability",
                            "Disable battery optimization in Settings → System & Stability and keep Wake Lock enabled for long-running tasks.",
                        ),
                    )
                } else {
                    listOf(
                        AboutDocSection(
                            "How OpenCode Termux Works",
                            "Connects to the OpenCode server running in your local Termux environment (via RUN_COMMAND bridge) or any remote OpenCode server on your LAN/cloud.",
                        ),
                        AboutDocSection(
                            "Termux Setup",
                            "1. Install Termux from F-Droid or GitHub (not Play Store).\n2. Grant \'Run commands in Termux environment\' permission.\n3. Enable allow-external-apps=true in ~/.termux/termux.properties.\n4. Use Settings → OpenCode Engine to install or upgrade OpenCode.",
                        ),
                        AboutDocSection(
                            "Chat Shortcuts & File Browser",
                            "• /files (or /fm) — browse, search, sort, create, or edit files in the current directory directly from chat.\n• @ — attach file paths or pick an agent.\n• Tap the Context bar under the composer for token details or /compact.",
                        ),
                        AboutDocSection(
                            "Phantom Process Killer (Android 12+)",
                            "Android 12+ may terminate background Termux child processes (signal 9). See Settings → System & Stability for status and fix instructions.",
                        ),
                    )
                },
            )
            AboutDocDialog.TOS -> Triple(
                "Terms of Service",
                Icons.Rounded.Gavel,
                listOf(
                    AboutDocSection(
                        "1. Open-Source AS-IS Software",
                        "${AppUpdateManager.appDisplayName} is provided \"as is\" without warranties of any kind. You use the software at your own discretion and risk.",
                    ),
                    AboutDocSection(
                        "2. AI & Shell Execution",
                        "OpenCode can execute terminal commands, modify files, and interact with external APIs or MCP servers. Always review destructive commands, file edits, and permissions before approving.",
                    ),
                    AboutDocSection(
                        "3. Third-Party Providers & Billing",
                        "Connecting external AI providers (OpenAI, Anthropic, Google Gemini, Groq, OpenRouter, etc.) is governed by each provider's own terms and billing policies. You are solely responsible for your API keys and usage costs.",
                    ),
                    AboutDocSection(
                        "4. Acceptable Use",
                        "Do not use this app for unauthorized access, malware creation, or violating applicable laws.",
                    ),
                ),
            )
            AboutDocDialog.PRIVACY -> Triple(
                "Privacy Policy",
                Icons.Rounded.Security,
                listOf(
                    AboutDocSection(
                        "Local-First Storage",
                        "Your chat history, server profiles, drafts, and API keys stay locally on your device (or your own configured OpenCode server). This app collects zero analytics, ads, or telemetry.",
                    ),
                    AboutDocSection(
                        "Network Requests",
                        "Network traffic only goes to: (1) your configured OpenCode server, (2) AI/STT/TTS providers you explicitly enable, and (3) GitHub Releases API when checking for or downloading app updates.",
                    ),
                ),
            )
            AboutDocDialog.CREDITS -> Triple(
                "Open Source & Credits",
                Icons.Rounded.Code,
                listOf(
                    AboutDocSection(
                        "Built With",
                        "Kotlin, Jetpack Compose, Material 3, OkHttp, and Termux terminal emulator components. Powered by the OpenCode ecosystem.",
                    ),
                    AboutDocSection(
                        "Maintainer",
                        "Maintained by DARKBOYJYOTI\nGitHub: ${AppUpdateManager.REPO_OWNER}/${AppUpdateManager.REPO_NAME}",
                    ),
                ),
            )
        }

        AboutInfoDialog(
            title = title,
            icon = icon,
            sections = sections,
            onDismiss = { openDialog = null },
        )
    }
}

@Composable
private fun AboutActionRow(
    icon: ImageVector,
    title: String,
    external: Boolean = false,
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
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = if (external) Icons.AutoMirrored.Rounded.OpenInNew else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(if (external) 16.dp else 20.dp),
        )
    }
}

@Composable
private fun AboutInfoDialog(
    title: String,
    icon: ImageVector,
    sections: List<AboutDocSection>,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .border(1.dp, colors.outline.copy(alpha = 0.5f), RoundedCornerShape(24.dp)),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f),
                    )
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

                HorizontalDivider(color = colors.outline.copy(alpha = 0.3f))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    sections.forEach { sec ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = sec.heading,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                            )
                            Text(
                                text = sec.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Close")
                    }
                }
            }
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

package com.darkboyjyoti.opencode.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkboyjyoti.opencode.data.AiCapability
import com.darkboyjyoti.opencode.data.AiPermissionManager
import com.darkboyjyoti.opencode.data.AndroidPermKind
import com.darkboyjyoti.opencode.data.ApprovalDecision
import com.darkboyjyoti.opencode.data.BridgeApprovalRequest
import com.darkboyjyoti.opencode.data.PermissionPolicy
import com.darkboyjyoti.opencode.data.PermissionRisk
import com.darkboyjyoti.opencode.data.StandaloneRuntime
import com.darkboyjyoti.opencode.ui.theme.AmberWarn
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily
import com.darkboyjyoti.opencode.ui.theme.claudeSwitchColors

private fun riskColor(risk: PermissionRisk): Color = when (risk) {
    PermissionRisk.SAFE -> EmeraldOk
    PermissionRisk.MEDIUM -> AmberWarn
    PermissionRisk.HIGH -> CoralError
}

/**
 * OpenCode-style live approval modal shown whenever AI calls an Android Bridge capability
 * configured with [PermissionPolicy.ASK].
 */
@Composable
fun BridgeApprovalModal(
    req: BridgeApprovalRequest,
    onDecide: (ApprovalDecision) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val accent = riskColor(req.capability.risk)

    PickerModalDialog(
        title = "Permission Required",
        badge = req.capability.risk.label,
        dismissOnClickOutside = false,
        onDismiss = { onDecide(ApprovalDecision.DENY) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    color = accent.copy(alpha = 0.16f),
                    shape = CircleShape,
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Shield, null, tint = accent, modifier = Modifier.size(18.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = req.actionTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                    )
                    Text(
                        text = "${req.capability.title} (${req.capability.cliHint})",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primary,
                    )
                }
            }

            if (req.targetDetail.isNotBlank()) {
                Text(
                    text = req.targetDetail,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = colors.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.background)
                        .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                )
            }

            Surface(
                color = colors.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.outline, RoundedCornerShape(12.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Allow Always saves rule:",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                    Text(
                        text = "${req.capability.title} → Always (editable in Settings > AI Permissions)",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurface,
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { onDecide(ApprovalDecision.ALLOW_ONCE) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.secondary,
                        contentColor = colors.onSecondary,
                    ),
                    shape = RoundedCornerShape(20.dp),
                ) { Text("Allow Once") }

                Button(
                    onClick = { onDecide(ApprovalDecision.ALLOW_ALWAYS) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldOk,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(20.dp),
                ) { Text("Allow Always") }
            }

            OutlinedButton(
                onClick = { onDecide(ApprovalDecision.DENY) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
            ) { Text("Deny") }
        }
    }
}

/**
 * Camera-style permission onboarding modal shown before launching an Android OS
 * runtime permission dialog or special Settings screen.
 */
@Composable
fun AndroidPermissionOnboardingDialog(
    capability: AiCapability,
    permanentlyDenied: Boolean,
    onAllow: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val accent = riskColor(capability.risk)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceVariant,
        icon = {
            Surface(
                color = accent.copy(alpha = 0.16f),
                shape = CircleShape,
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (capability.risk == PermissionRisk.HIGH) Icons.Rounded.Warning else Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        },
        title = {
            Text(
                text = capability.onboardingTitle.ifBlank { "Allow ${capability.title}?" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (permanentlyDenied) {
                        "This Android permission was previously disabled in system settings. Open App Settings to enable it for ${capability.title}."
                    } else {
                        capability.onboardingMessage.ifBlank { capability.description }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                if (capability.risk == PermissionRisk.HIGH) {
                    Surface(
                        color = CoralError.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "High Risk: Keep the AI policy on 'Ask' so you approve every individual request.",
                            style = MaterialTheme.typography.labelSmall,
                            color = CoralError,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onAllow) {
                val label = when {
                    permanentlyDenied -> "Open Settings"
                    capability.androidPermKind == AndroidPermKind.MANAGE_STORAGE ||
                        capability.androidPermKind == AndroidPermKind.WRITE_SETTINGS ||
                        capability.androidPermKind == AndroidPermKind.NOTIFICATION_POLICY ||
                        capability.androidPermKind == AndroidPermKind.NOTIFICATION_LISTENER -> "Open Settings"
                    else -> "Allow Permission"
                }
                Text(label)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Not Now")
            }
        },
    )
}

/**
 * Full categorized AI Permissions management modal (Safe / Medium Risk / High Risk).
 */
@Composable
fun AiPermissionsModal(
    onDismiss: () -> Unit,
    onRestartEngine: () -> Unit,
) {
    val ctx = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) { AiPermissionManager.init(ctx) }
    val policies by AiPermissionManager.policies.collectAsStateWithLifecycle()
    val defaultTtsLang by AiPermissionManager.defaultTtsLang.collectAsStateWithLifecycle()
    var ttsLangDraft by remember(defaultTtsLang) { mutableStateOf(defaultTtsLang) }

    var osPermTick by remember { mutableIntStateOf(0) }
    var sdcardChanged by remember { mutableStateOf(false) }
    var onboardingTarget by remember { mutableStateOf<Pair<AiCapability, PermissionPolicy>?>(null) }
    var permanentlyDenied by remember { mutableStateOf(false) }
    var confirmResetDefaults by remember { mutableStateOf(false) }

    // Re-check OS permissions when returning from Android Settings
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                osPermTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val runtimePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val pending = onboardingTarget
        osPermTick++
        if (granted && pending != null) {
            AiPermissionManager.setPolicy(ctx, pending.first, pending.second)
            onboardingTarget = null
            permanentlyDenied = false
        } else if (pending != null) {
            val act = ctx as? Activity
            val perm = pending.first.androidPermName
            val canAskAgain = act != null && perm != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(act, perm)
            permanentlyDenied = !canAskAgain
            if (!permanentlyDenied) {
                onboardingTarget = null
            }
        }
    }

    fun requestPolicyChange(cap: AiCapability, newPolicy: PermissionPolicy) {
        if (newPolicy == PermissionPolicy.DENY) {
            AiPermissionManager.setPolicy(ctx, cap, PermissionPolicy.DENY)
            if (cap == AiCapability.STORAGE_SDCARD) sdcardChanged = true
            return
        }
        val hasOsPerm = AiPermissionManager.hasSystemPermission(ctx, cap)
        if (!hasOsPerm && cap.androidPermKind != AndroidPermKind.NONE) {
            permanentlyDenied = false
            onboardingTarget = cap to newPolicy
        } else {
            AiPermissionManager.setPolicy(ctx, cap, newPolicy)
            if (cap == AiCapability.STORAGE_SDCARD) sdcardChanged = true
        }
    }

    PickerModalDialog(
        title = "AI & Android Permissions",
        badge = "${policies.values.count { it != PermissionPolicy.DENY }} active",
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Enforced natively by the Android app bridge — AI cannot bypass these rules. Set sensitive tools to Ask to approve each call.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )

            if (sdcardChanged) {
                Surface(
                    color = AmberWarn.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, AmberWarn.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Restart Debian Engine Required",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                            )
                            Text(
                                text = "/sdcard mount changes apply after restarting the standalone engine.",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        Button(
                            onClick = {
                                sdcardChanged = false
                                onRestartEngine()
                            },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Restart")
                        }
                    }
                }
            }

            listOf(PermissionRisk.SAFE, PermissionRisk.MEDIUM, PermissionRisk.HIGH).forEach { risk ->
                val accent = riskColor(risk)
                val caps = AiCapability.entries.filter {
                    it.risk == risk && AiPermissionManager.isCapabilityAvailable(ctx, it)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(accent),
                    )
                    Text(
                        text = risk.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                    )
                }

                caps.forEach { cap ->
                    val current = policies[cap] ?: cap.defaultPolicy
                    val hasOs = remember(osPermTick, cap) { AiPermissionManager.hasSystemPermission(ctx, cap) }

                    Surface(
                        color = colors.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cap.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.onSurface,
                                    )
                                    Text(
                                        text = cap.cliHint,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = colors.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (cap.isToggleOnly) {
                                    Switch(
                                        checked = current == PermissionPolicy.ALLOW_ALWAYS,
                                        onCheckedChange = { checked ->
                                            requestPolicyChange(
                                                cap,
                                                if (checked) PermissionPolicy.ALLOW_ALWAYS else PermissionPolicy.DENY,
                                            )
                                        },
                                        colors = claudeSwitchColors(),
                                    )
                                }
                            }

                            Text(
                                text = cap.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )

                            if (!hasOs && cap.androidPermKind != AndroidPermKind.NONE && current != PermissionPolicy.DENY) {
                                Surface(
                                    color = AmberWarn.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            permanentlyDenied = false
                                            onboardingTarget = cap to current
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(Icons.Rounded.Lock, null, tint = AmberWarn, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = "Android OS permission not granted — Tap to grant",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = AmberWarn,
                                        )
                                    }
                                }
                            }

                            if (!cap.isToggleOnly) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.background)
                                        .border(1.dp, colors.outline, RoundedCornerShape(10.dp))
                                        .padding(3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    listOf(
                                        PermissionPolicy.DENY,
                                        PermissionPolicy.ASK,
                                        PermissionPolicy.ALLOW_ALWAYS,
                                    ).forEach { policy ->
                                        val selected = current == policy
                                        val pillBg = when {
                                            !selected -> Color.Transparent
                                            policy == PermissionPolicy.DENY -> CoralError.copy(alpha = 0.20f)
                                            policy == PermissionPolicy.ASK -> AmberWarn.copy(alpha = 0.22f)
                                            else -> EmeraldOk.copy(alpha = 0.22f)
                                        }
                                        val pillFg = when {
                                            !selected -> colors.onSurfaceVariant
                                            policy == PermissionPolicy.DENY -> CoralError
                                            policy == PermissionPolicy.ASK -> AmberWarn
                                            else -> EmeraldOk
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(pillBg)
                                                .clickable { requestPolicyChange(cap, policy) }
                                                .padding(vertical = 7.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = policy.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = pillFg,
                                            )
                                        }
                                    }
                                }
                            }

                            if (cap == AiCapability.TTS && current != PermissionPolicy.DENY) {
                                LaunchedEffect(Unit) { com.darkboyjyoti.opencode.data.EdgeTtsManager.init(ctx) }
                                val ttsEngine by com.darkboyjyoti.opencode.data.EdgeTtsManager.engine.collectAsStateWithLifecycle()
                                val prefVoice by com.darkboyjyoti.opencode.data.EdgeTtsManager.preferredVoice.collectAsStateWithLifecycle()
                                var voiceDraft by remember(prefVoice) { mutableStateOf(prefVoice) }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Voice Engine (auto-falls back to Android offline when offline)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        listOf(
                                            com.darkboyjyoti.opencode.data.EdgeTtsManager.ENGINE_EDGE to "Microsoft Neural (Free)",
                                            com.darkboyjyoti.opencode.data.EdgeTtsManager.ENGINE_ANDROID to "Android Offline",
                                        ).forEach { (engId, label) ->
                                            val sel = ttsEngine == engId
                                            Surface(
                                                color = if (sel) colors.primaryContainer else colors.background,
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .border(
                                                        1.dp,
                                                        if (sel) colors.primary else colors.outline,
                                                        RoundedCornerShape(8.dp),
                                                    )
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        com.darkboyjyoti.opencode.data.EdgeTtsManager.setEngine(ctx, engId)
                                                    },
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(vertical = 6.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = if (sel) colors.primary else colors.onSurfaceVariant,
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Text(
                                        text = "Default Voice (Auto detects English / Bengali / Hindi)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        com.darkboyjyoti.opencode.data.EdgeTtsManager.QUICK_VOICE_PRESETS.forEach { preset ->
                                            val isPicked = prefVoice.equals(preset.id, ignoreCase = true)
                                            Surface(
                                                color = if (isPicked) colors.primaryContainer else colors.background,
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .border(
                                                        1.dp,
                                                        if (isPicked) colors.primary else colors.outline,
                                                        RoundedCornerShape(8.dp),
                                                    )
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        voiceDraft = preset.id
                                                        com.darkboyjyoti.opencode.data.EdgeTtsManager.setPreferredVoice(ctx, preset.id)
                                                    },
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(vertical = 5.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = preset.label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = if (isPicked) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = if (isPicked) colors.primary else colors.onSurfaceVariant,
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        OutlinedTextField(
                                            value = voiceDraft,
                                            onValueChange = { voiceDraft = it },
                                            placeholder = { Text("Custom voice e.g. bn-BD-PradeepNeural", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f),
                                        )
                                        Button(
                                            onClick = {
                                                com.darkboyjyoti.opencode.data.EdgeTtsManager.setPreferredVoice(ctx, voiceDraft)
                                                android.widget.Toast.makeText(
                                                    ctx,
                                                    if (voiceDraft.isBlank()) "Voice set to Auto-Detect" else "Voice saved: ${voiceDraft.trim()}",
                                                    android.widget.Toast.LENGTH_SHORT,
                                                ).show()
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                        ) { Text("Set") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = { confirmResetDefaults = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
        ) {
            Text("Reset All Permissions to Default")
        }
    }

    if (confirmResetDefaults) {
        AlertDialog(
            onDismissRequest = { confirmResetDefaults = false },
            containerColor = colors.surfaceVariant,
            title = { Text("Reset AI Permissions?") },
            text = {
                Text(
                    text = "This resets all AI bridge permissions to safe defaults (Medium Risk → Ask, High Risk → Deny, /sdcard → Off) and updates AGENTS.md.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val wasSdcard = AiPermissionManager.isSdcardEnabled(ctx)
                        AiPermissionManager.resetAllToDefaults(ctx)
                        if (wasSdcard) sdcardChanged = true
                        confirmResetDefaults = false
                        android.widget.Toast.makeText(ctx, "AI permissions reset to defaults", android.widget.Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralError, contentColor = Color.White),
                ) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetDefaults = false }) { Text("Cancel") }
            },
        )
    }

    onboardingTarget?.let { (cap, desiredPolicy) ->
        AndroidPermissionOnboardingDialog(
            capability = cap,
            permanentlyDenied = permanentlyDenied,
            onAllow = {
                when {
                    permanentlyDenied -> {
                        onboardingTarget = null
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", ctx.packageName, null),
                        )
                        runCatching { ctx.startActivity(intent) }
                    }
                    cap.androidPermKind == AndroidPermKind.RUNTIME && cap.androidPermName != null -> {
                        runtimePermLauncher.launch(cap.androidPermName)
                    }
                    else -> {
                        // Special OS settings (MANAGE_STORAGE / WRITE_SETTINGS)
                        AiPermissionManager.setPolicy(ctx, cap, desiredPolicy)
                        if (cap == AiCapability.STORAGE_SDCARD) sdcardChanged = true
                        onboardingTarget = null
                        val intent = AiPermissionManager.buildSpecialSettingsIntent(ctx, cap)
                        runCatching { ctx.startActivity(intent) }
                    }
                }
            },
            onDismiss = { onboardingTarget = null },
        )
    }
}

/**
 * Editable modal for the user's custom AI instructions in /root/.config/opencode/AGENTS.md,
 * plus a collapsible read-only preview of the auto-synced environment & permissions block.
 */
@Composable
fun AiPromptEditorModal(
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val runtime = remember { StandaloneRuntime(ctx.applicationContext) }

    var customPrompt by remember { mutableStateOf(runtime.readUserCustomInstructions()) }
    val managedPreview = remember { runtime.getManagedAgentsBlock() }
    var showManagedPreview by remember { mutableStateOf(false) }

    PickerModalDialog(
        title = "AI Instructions (AGENTS.md)",
        badge = "Global Prompt",
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Loaded automatically by OpenCode at the start of every chat session. Your custom instructions stay preserved across app updates.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )

            OutlinedTextField(
                value = customPrompt,
                onValueChange = { customPrompt = it },
                label = { Text("Custom Instructions") },
                placeholder = { Text("e.g., Always reply in Banglish, prefer concise explanations, ask before running destructive commands...") },
                minLines = 6,
                maxLines = 12,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Surface(
                color = colors.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showManagedPreview = !showManagedPreview },
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Auto-Synced Environment & Permissions",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                        Icon(
                            imageVector = if (showManagedPreview) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    if (showManagedPreview) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = managedPreview,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            color = colors.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .verticalScroll(rememberScrollState())
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.background)
                                .padding(10.dp),
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = { customPrompt = "" },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(18.dp),
            ) { Text("Reset Custom") }

            Button(
                onClick = {
                    runtime.writeUserCustomInstructions(customPrompt)
                    onSaved("Saved AGENTS.md instructions")
                    onDismiss()
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(18.dp),
            ) { Text("Save") }
        }
    }
}

package com.darkboyjyoti.opencode.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.darkboyjyoti.opencode.data.IntegrationInfo
import com.darkboyjyoti.opencode.data.IntegrationMethodInfo
import com.darkboyjyoti.opencode.data.OAuthAttemptState
import com.darkboyjyoti.opencode.ui.AppScreen
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily

@Composable
fun ConnectScreen(
    state: AppUiState,
    vm: MainViewModel,
) {
    val colors = MaterialTheme.colorScheme
    var searchQuery by remember { mutableStateOf("") }
    var methodPickerIntegration by remember { mutableStateOf<IntegrationInfo?>(null) }
    var apiKeyTarget by remember { mutableStateOf<IntegrationInfo?>(null) }

    val filtered = remember(searchQuery, state.integrations) {
        val base = if (searchQuery.isBlank()) {
            state.integrations
        } else {
            state.integrations.filter {
                it.name.contains(searchQuery, ignoreCase = true) ||
                    it.id.contains(searchQuery, ignoreCase = true)
            }
        }
        base.sortedWith(compareByDescending<IntegrationInfo> { it.connected }.thenBy { it.name.lowercase() })
    }

    val connectedList = remember(filtered) { filtered.filter { it.connected } }
    val availableList = remember(filtered) { filtered.filter { !it.connected } }

    fun launchMethod(integration: IntegrationInfo, method: IntegrationMethodInfo) {
        when (method.type) {
            "key" -> apiKeyTarget = integration
            "oauth" -> vm.startProviderOAuth(integration, method)
            "external" -> vm.connectProviderExternal(integration, method)
            "command" -> vm.startProviderCommand(integration, method)
            else -> apiKeyTarget = integration
        }
    }

    fun onProviderClick(integration: IntegrationInfo) {
        val usableMethods = integration.methods.filter { it.type != "env" }
        when {
            usableMethods.isEmpty() -> apiKeyTarget = integration
            usableMethods.size == 1 -> launchMethod(integration, usableMethods.first())
            else -> methodPickerIntegration = integration
        }
    }

    androidx.activity.compose.BackHandler {
        vm.navigateBack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CircularChromeButton(onClick = { vm.navigateBack() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = colors.onSurface, modifier = Modifier.size(20.dp))
            }
            Text("Connect Providers", style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
            com.darkboyjyoti.opencode.ui.components.RefreshingChromeButton(
                isRefreshing = state.isRefreshingSettings,
                onClick = { vm.refreshOpenCodeSettings() },
            )
        }

        // Main Surface
        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.height(14.dp))

                // Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search providers...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.onSurfaceVariant) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(12.dp))

                if (state.isRefreshingSettings) {
                    com.darkboyjyoti.opencode.ui.components.SkeletonCardList(
                        count = 5,
                        modifier = Modifier.weight(1f),
                    )
                } else if (state.integrations.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No providers loaded yet. Make sure OpenCode server is connected and tap Refresh.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (connectedList.isNotEmpty()) {
                            item(key = "hdr_connected") {
                                Text(
                                    text = "Connected (${connectedList.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldOk,
                                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                                )
                            }
                            items(connectedList, key = { "conn_${it.id}" }) { integ ->
                                ProviderCard(integ = integ, onClick = { onProviderClick(integ) })
                            }
                        }

                        if (availableList.isNotEmpty()) {
                            item(key = "hdr_available") {
                                Text(
                                    text = "Available Providers (${availableList.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                                )
                            }
                            items(availableList, key = { "avail_${it.id}" }) { integ ->
                                ProviderCard(integ = integ, onClick = { onProviderClick(integ) })
                            }
                        }
                    }
                }
            }
        }
    }

    // Method Chooser Modal (when provider supports both OAuth & API Key, etc.)
    methodPickerIntegration?.let { integ ->
        AlertDialog(
            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(28.dp)),
            onDismissRequest = { methodPickerIntegration = null },
            containerColor = colors.surfaceVariant,
            title = { Text("Connect ${integ.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Choose how you want to authenticate with ${integ.name}:",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    integ.methods.filter { it.type != "env" }.forEach { method ->
                        Surface(
                            color = colors.surface,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.outline, RoundedCornerShape(14.dp))
                                .clickable {
                                    methodPickerIntegration = null
                                    launchMethod(integ, method)
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = when (method.type) {
                                        "oauth" -> Icons.Rounded.OpenInBrowser
                                        "command" -> Icons.Rounded.Terminal
                                        else -> Icons.Rounded.Key
                                    },
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(method.label, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface, fontWeight = FontWeight.Medium)
                                    Text(method.type.uppercase(), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { methodPickerIntegration = null }) { Text("Cancel") }
            },
        )
    }

    // API Key Modal Dialog
    apiKeyTarget?.let { integ ->
        var keyText by remember(integ.id) { mutableStateOf("") }
        var revealKey by remember { mutableStateOf(false) }
        AlertDialog(
            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(28.dp)),
            onDismissRequest = { apiKeyTarget = null },
            containerColor = colors.surfaceVariant,
            icon = { Icon(Icons.Rounded.VpnKey, null, tint = colors.primary) },
            title = { Text("API Key · ${integ.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Paste your ${integ.name} API key below. It is saved directly to your local OpenCode server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = keyText,
                        onValueChange = { keyText = it },
                        label = { Text("API Key") },
                        singleLine = true,
                        visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(onClick = { revealKey = !revealKey }) {
                        Text(if (revealKey) "Hide key" else "Show key")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.connectProviderKey(integ.id, keyText)
                        apiKeyTarget = null
                    },
                    enabled = keyText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
                ) { Text("Connect") }
            },
            dismissButton = {
                TextButton(onClick = { apiKeyTarget = null }) { Text("Cancel") }
            },
        )
    }

    // Smart OAuth / Browser / URL-Copy / Code-or-Token-Paste Modal Dialog
    state.oauthAttempt?.let { attempt ->
        OAuthModalDialog(
            attempt = attempt,
            onComplete = { code -> vm.completeProviderOAuth(code) },
            onDismiss = { vm.dismissOAuthAttempt() },
        )
    }
}

@Composable
private fun ProviderCard(
    integ: IntegrationInfo,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val methodSummary = remember(integ.methods) {
        val types = integ.methods.map { it.type }.filter { it != "env" }.distinct()
        if (types.isEmpty()) "API Key"
        else types.joinToString(" · ") {
            when (it) {
                "oauth" -> "Browser / OAuth"
                "key" -> "API Key"
                "command" -> "CLI"
                "external" -> "External"
                else -> it
            }
        }
    }

    Surface(
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, if (integ.connected) EmeraldOk.copy(alpha = 0.5f) else colors.outline, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (integ.connected) EmeraldOk.copy(alpha = 0.16f) else colors.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (integ.connected) Icons.Rounded.CheckCircle else Icons.Rounded.Key,
                    contentDescription = null,
                    tint = if (integ.connected) EmeraldOk else colors.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = integ.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${integ.id} · $methodSummary",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                color = if (integ.connected) EmeraldOk.copy(alpha = 0.14f) else colors.primaryContainer,
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    text = if (integ.connected) "Connected" else "Connect",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (integ.connected) EmeraldOk else colors.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun OAuthModalDialog(
    attempt: OAuthAttemptState,
    onComplete: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var codeOrUrl by remember(attempt.attemptId) { mutableStateOf("") }
    var copiedLabel by remember { mutableStateOf<String?>(null) }

    // Extract short device code if instructions contain one (e.g. ABCD-1234)
    val detectedCode = remember(attempt.instructions) {
        Regex("\\b[A-Z0-9]{4}-[A-Z0-9]{4}\\b").find(attempt.instructions)?.value
    }

    AlertDialog(
        modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(28.dp)),
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceVariant,
        title = { Text("Sign in · ${attempt.integrationName}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (attempt.instructions.isNotBlank()) {
                    Text(
                        text = attempt.instructions,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurface,
                    )
                }

                if (detectedCode != null) {
                    Surface(
                        color = colors.background,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                            .clickable {
                                clipboard.setText(AnnotatedString(detectedCode))
                                copiedLabel = "Code copied!"
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = detectedCode,
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                                color = colors.primary,
                            )
                            Icon(Icons.Rounded.ContentCopy, "Copy code", tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                if (attempt.url.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                runCatching {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(attempt.url)))
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Browser")
                        }
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(attempt.url))
                                copiedLabel = "URL copied!"
                            },
                        ) {
                            Icon(Icons.Rounded.ContentCopy, "Copy URL", modifier = Modifier.size(18.dp))
                        }
                    }
                }

                if (copiedLabel != null) {
                    Text(copiedLabel!!, style = MaterialTheme.typography.labelSmall, color = EmeraldOk)
                }

                if (attempt.mode == "auto" && attempt.status == "pending") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.primary)
                        Text(
                            text = "Waiting for browser authorization...",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }

                // Always allow pasting token / code / callback URL (mandatory when mode == "code" or paste == true)
                val needsManualInput = attempt.mode == "code" || attempt.paste
                OutlinedTextField(
                    value = codeOrUrl,
                    onValueChange = { codeOrUrl = it },
                    label = {
                        Text(
                            if (needsManualInput) "Paste code, token, or callback URL"
                            else "Optional: paste code / callback URL"
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (!attempt.error.isNullOrBlank()) {
                    Text(attempt.error, style = MaterialTheme.typography.bodySmall, color = CoralError)
                }
            }
        },
        confirmButton = {
            FilledTonalButton(
                onClick = { onComplete(codeOrUrl.ifBlank { null }) },
                enabled = attempt.mode != "code" || codeOrUrl.isNotBlank(),
            ) {
                Text("Verify & Complete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

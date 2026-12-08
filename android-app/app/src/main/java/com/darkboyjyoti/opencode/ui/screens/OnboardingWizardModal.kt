package com.darkboyjyoti.opencode.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.darkboyjyoti.opencode.data.TermuxBridge
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.SetupStep
import com.darkboyjyoti.opencode.ui.theme.AmberWarn
import com.darkboyjyoti.opencode.ui.theme.ClaudeAccent

@Composable
fun OnboardingWizardModal(
    state: AppUiState,
    vm: MainViewModel,
    onRequestTermuxPermission: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val primaryBtnColors = ButtonDefaults.buttonColors(
        containerColor = colors.secondary,
        contentColor = colors.onSecondary,
        disabledContainerColor = colors.secondaryContainer,
        disabledContentColor = colors.onSurfaceVariant,
    )

    when (state.setupStep) {
        SetupStep.NONE -> Unit

        SetupStep.CHOOSE_MODE -> {
            AlertDialog(
                onDismissRequest = { /* Choose a mode to continue */ },
                containerColor = colors.surfaceVariant,
                title = { Text("Setup OpenCode") },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "How do you want to run OpenCode?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                        Surface(
                            color = colors.surface,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.outline, RoundedCornerShape(16.dp))
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { vm.startTermuxWizard() },
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Rounded.Terminal, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Built-in Termux (This Device)", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                                    Text(
                                        "Self-contained Termux + latest OpenCode on :4097 (no external Termux app required).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        Surface(
                            color = colors.surface,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.outline, RoundedCornerShape(16.dp))
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { vm.setSetupStep(SetupStep.REMOTE_SETUP) },
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Rounded.Cloud, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Other / Remote Server", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                                    Text(
                                        "Connect to an OpenCode server using URL, port, and password.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {},
            )
        }

        SetupStep.REMOTE_SETUP -> {
            var name by remember { mutableStateOf("") }
            var url by remember { mutableStateOf("") }
            var pass by remember { mutableStateOf("") }

            AlertDialog(
                onDismissRequest = { vm.setSetupStep(SetupStep.CHOOSE_MODE) },
                containerColor = colors.surfaceVariant,
                icon = { Icon(Icons.Rounded.Cloud, null, tint = MaterialTheme.colorScheme.primary) },
                title = { Text("Connect Remote Server") },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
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
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            vm.completeRemoteWizard(name, url, pass)
                        },
                        enabled = url.isNotBlank(),
                        colors = primaryBtnColors,
                    ) { Text("Connect") }
                },
                dismissButton = {
                    TextButton(onClick = { vm.setSetupStep(SetupStep.CHOOSE_MODE) }) { Text("Back") }
                },
            )
        }

        SetupStep.TERMUX_PERMISSION,
        SetupStep.TERMUX_CHECKING,
        SetupStep.TERMUX_EXTERNAL_APPS,
        SetupStep.TERMUX_INSTALL -> {
            var selectedBundleIds by remember {
                mutableStateOf(
                    com.darkboyjyoti.opencode.data.StandaloneRuntime.DEFAULT_PACKAGE_BUNDLES
                        .filter { it.defaultSelected }
                        .map { it.id }
                        .toSet()
                )
            }
            val envReady = state.standaloneEnv.isBootstrapped && state.standaloneEnv.isOpenCodeInstalled

            AlertDialog(
                onDismissRequest = { if (!state.standaloneBusy) vm.setSetupStep(SetupStep.CHOOSE_MODE) },
                shape = RoundedCornerShape(22.dp),
                containerColor = colors.surface,
                icon = { Icon(Icons.Rounded.Terminal, null, tint = colors.primary) },
                title = { Text("Set Up Built-in Environment") },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Runtime selector (Termux active, Debian Coming Soon)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.background)
                                .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(colors.secondary)
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Termux", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = colors.onSecondary)
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { vm.showToast("Debian (proot) backend coming soon") }
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Debian", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                Spacer(Modifier.width(4.dp))
                                Surface(color = colors.secondaryContainer, shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = "Soon",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.primary,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }

                        if (!envReady) {
                            Text(
                                text = "Downloads official Termux bootstrap (Cloudflare CDN), upgrades base packages, and installs latest OpenCode + selected dev tools.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                            com.darkboyjyoti.opencode.data.StandaloneRuntime.DEFAULT_PACKAGE_BUNDLES.forEach { bundle ->
                                val checked = bundle.id in selectedBundleIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.background)
                                        .border(1.dp, colors.outline, RoundedCornerShape(10.dp))
                                        .clickable(enabled = !state.standaloneBusy) {
                                            selectedBundleIds = if (checked) selectedBundleIds - bundle.id else selectedBundleIds + bundle.id
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        enabled = !state.standaloneBusy,
                                        onCheckedChange = { c ->
                                            selectedBundleIds = if (c) selectedBundleIds + bundle.id else selectedBundleIds - bundle.id
                                        },
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bundle.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = colors.onSurface)
                                        Text(bundle.subtitle, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Built-in Termux + OpenCode ${state.standaloneEnv.openCodeVersion} is ready! Tap Continue to set a password and start the local server on :4097.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurface,
                            )
                        }

                        if (state.standaloneBusy || state.standaloneLogs.isNotEmpty()) {
                            if (state.standaloneStepText.isNotBlank()) {
                                Text(
                                    text = if (state.standaloneBusy) {
                                        "${state.standaloneStepText} • ${(state.standaloneProgress * 100).toInt()}%"
                                    } else {
                                        state.standaloneStepText
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.primary,
                                )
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
                            if (state.standaloneLogs.isNotEmpty()) {
                                Surface(
                                    color = colors.background,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, colors.outline, RoundedCornerShape(10.dp)),
                                ) {
                                    Text(
                                        text = state.standaloneLogs.takeLast(4).joinToString("\n"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onSurfaceVariant,
                                        modifier = Modifier.padding(8.dp),
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    if (envReady) {
                        Button(
                            onClick = { vm.setSetupStep(SetupStep.TERMUX_PASSWORD) },
                            colors = primaryBtnColors,
                        ) { Text("Continue") }
                    } else if (!state.standaloneBusy) {
                        Button(
                            onClick = {
                                val pkgs = com.darkboyjyoti.opencode.data.StandaloneRuntime.DEFAULT_PACKAGE_BUNDLES
                                    .filter { it.id in selectedBundleIds }
                                    .flatMap { it.packages }
                                vm.setupStandaloneEnvironment(pkgs)
                            },
                            colors = primaryBtnColors,
                        ) { Text("Install") }
                    }
                },
                dismissButton = {
                    if (state.standaloneBusy) {
                        TextButton(onClick = { vm.cancelStandaloneOperation() }) {
                            Text("Cancel", color = com.darkboyjyoti.opencode.ui.theme.CoralError, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        TextButton(onClick = { vm.setSetupStep(SetupStep.CHOOSE_MODE) }) { Text("Back") }
                    }
                },
            )
        }

        SetupStep.TERMUX_PASSWORD -> {
            var pass by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { vm.setSetupStep(SetupStep.CHOOSE_MODE) },
                shape = RoundedCornerShape(22.dp),
                containerColor = colors.surface,
                icon = { Icon(Icons.Rounded.Key, null, tint = MaterialTheme.colorScheme.primary) },
                title = { Text("Set Local Server Password") },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Built-in OpenCode is ready! Choose a password to start your local server on 127.0.0.1:4097.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = pass,
                            onValueChange = { pass = it },
                            label = { Text("Password (e.g. mycode)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { vm.completeTermuxWizard(pass) },
                        enabled = pass.isNotBlank(),
                        colors = primaryBtnColors,
                    ) { Text("Start & Connect") }
                },
                dismissButton = {
                    TextButton(onClick = { vm.setSetupStep(SetupStep.CHOOSE_MODE) }) { Text("Back") }
                },
            )
        }
    }
}

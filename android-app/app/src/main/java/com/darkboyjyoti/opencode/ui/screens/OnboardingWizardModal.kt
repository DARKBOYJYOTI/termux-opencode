package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
                modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(28.dp)),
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
                                    Text("Termux (This Device)", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                                    Text(
                                        "Auto-check permission, install OpenCode if needed & start server locally.",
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
                modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(28.dp)),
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

        SetupStep.TERMUX_PERMISSION -> {
            AlertDialog(
                modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(28.dp)),
                onDismissRequest = { vm.setSetupStep(SetupStep.CHOOSE_MODE) },
                containerColor = colors.surfaceVariant,
                icon = { Icon(Icons.Rounded.Security, null, tint = MaterialTheme.colorScheme.primary) },
                title = { Text("Termux Shell Permission") },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (!state.termuxInstalled) {
                            Text(
                                text = "Termux is not installed on this device. Install Termux (from GitHub / F-Droid) first, then tap Check Again.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberWarn,
                            )
                        } else {
                            Text(
                                text = "To check, install, and start OpenCode automatically in Termux, please grant the Termux RUN_COMMAND shell permission.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                },
                confirmButton = {
                    if (!state.termuxInstalled) {
                        Button(
                            onClick = { vm.startTermuxWizard() },
                            colors = primaryBtnColors,
                        ) { Text("Check Again") }
                    } else {
                        Button(
                            onClick = onRequestTermuxPermission,
                            colors = primaryBtnColors,
                        ) { Text("Grant Permission") }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { vm.setSetupStep(SetupStep.CHOOSE_MODE) }) { Text("Back") }
                },
            )
        }

        SetupStep.TERMUX_CHECKING -> {
            AlertDialog(
                modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(28.dp)),
                onDismissRequest = {},
                containerColor = colors.surfaceVariant,
                title = { Text("Checking Termux") },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(vertical = 8.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp, color = colors.primary)
                        Text(
                            text = "Checking if OpenCode is installed in Termux...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurface,
                        )
                    }
                },
                confirmButton = {},
            )
        }

        SetupStep.TERMUX_EXTERNAL_APPS -> {
            AlertDialog(
                modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(28.dp)),
                onDismissRequest = { vm.setSetupStep(SetupStep.CHOOSE_MODE) },
                containerColor = colors.surfaceVariant,
                icon = { Icon(Icons.Rounded.Terminal, null, tint = AmberWarn) },
                title = { Text("Enable External Apps in Termux") },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Termux needs allow-external-apps=true so this app can run commands. Tap below to copy the command, paste it in Termux, then come back and tap Re-check.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        FilledTonalButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(TermuxBridge.ALLOW_EXTERNAL_CMD))
                                TermuxBridge.openTermux(ctx)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Copy Command & Open Termux") }
                        OutlinedButton(
                            onClick = { vm.setSetupStep(SetupStep.TERMUX_PASSWORD) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Already Set Up · Continue") }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { vm.checkTermuxOpenCodeInstalled() },
                        colors = primaryBtnColors,
                    ) { Text("Re-check") }
                },
                dismissButton = {
                    TextButton(onClick = { vm.setSetupStep(SetupStep.CHOOSE_MODE) }) { Text("Back") }
                },
            )
        }

        SetupStep.TERMUX_INSTALL -> {
            AlertDialog(
                modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(28.dp)),
                onDismissRequest = { vm.setSetupStep(SetupStep.CHOOSE_MODE) },
                containerColor = colors.surfaceVariant,
                icon = { Icon(Icons.Rounded.Download, null, tint = MaterialTheme.colorScheme.primary) },
                title = { Text("Install OpenCode in Termux") },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "OpenCode was not found in Termux. Tap Install below to automatically run pkg update, install curl, and install OpenCode in Termux.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        Button(
                            onClick = { vm.launchTermuxInstallFromWizard() },
                            modifier = Modifier.fillMaxWidth(),
                            colors = primaryBtnColors,
                        ) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Install OpenCode")
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Once installation finishes in Termux, switch back here and tap Verify Installation.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = {
                    FilledTonalButton(onClick = { vm.checkTermuxOpenCodeInstalled() }) {
                        Text("Verify Installation")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { vm.setSetupStep(SetupStep.CHOOSE_MODE) }) { Text("Back") }
                },
            )
        }

        SetupStep.TERMUX_PASSWORD -> {
            var pass by remember { mutableStateOf("") }
            AlertDialog(
                modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(28.dp)),
                onDismissRequest = { vm.setSetupStep(SetupStep.CHOOSE_MODE) },
                containerColor = colors.surfaceVariant,
                icon = { Icon(Icons.Rounded.Key, null, tint = MaterialTheme.colorScheme.primary) },
                title = { Text("Set Server Password") },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "OpenCode is ready in Termux! Choose a password for OPENCODE_PASSWORD to start the local server and connect.",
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

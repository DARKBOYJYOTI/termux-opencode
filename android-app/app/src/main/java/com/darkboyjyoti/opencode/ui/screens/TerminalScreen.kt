package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.theme.AmberWarn
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily

private val TermBg = Color(0xFF0B0D10)
private val TermBarBg = Color(0xFF12151A)
private val TermKeyBg = Color(0xFF1A1E26)
private val TermTextDefault = Color(0xFFE6EDF3)

private val ANSI_SGR_REGEX = Regex("\u001B\\[([0-9;]*)m")
private val ANSI_OTHER_CSI_REGEX = Regex("\u001B\\[[0-9;?]*[A-Za-z]")
private val ANSI_OSC_REGEX = Regex("\u001B\\][^\u0007\u001B]*(\u0007|\u001B\\\\)")

private fun parseAnsiText(raw: String): AnnotatedString {
    // Strip OSC window titles and non-SGR CSI cursor sequences cleanly
    val cleaned = raw
        .replace("\r\n", "\n")
        .replace(ANSI_OSC_REGEX, "")
        .replace(Regex("\u001B\\[[0-9;?]*[A-LN-Za-ln-z]"), "")
        .replace("\u0007", "")

    return buildAnnotatedString {
        var curFg: Color = TermTextDefault
        var curBold = false
        var lastIdx = 0

        for (match in ANSI_SGR_REGEX.findAll(cleaned)) {
            if (match.range.first > lastIdx) {
                val chunk = cleaned.substring(lastIdx, match.range.first)
                withStyle(SpanStyle(color = curFg, fontWeight = if (curBold) FontWeight.Bold else FontWeight.Normal)) {
                    append(chunk)
                }
            }
            val codes = match.groupValues[1]
                .split(";")
                .mapNotNull { it.toIntOrNull() }
                .ifEmpty { listOf(0) }
            for (c in codes) {
                when (c) {
                    0 -> {
                        curFg = TermTextDefault
                        curBold = false
                    }
                    1 -> curBold = true
                    22 -> curBold = false
                    30 -> curFg = Color(0xFF6E7681)
                    31 -> curFg = Color(0xFFFF7B72)
                    32 -> curFg = Color(0xFF3FB950)
                    33 -> curFg = Color(0xFFD29922)
                    34 -> curFg = Color(0xFF58A6FF)
                    35 -> curFg = Color(0xFFBC8CFF)
                    36 -> curFg = Color(0xFF39C5CF)
                    37 -> curFg = Color(0xFFE6EDF3)
                    39 -> curFg = TermTextDefault
                    90 -> curFg = Color(0xFF8B949E)
                    91 -> curFg = Color(0xFFFFA198)
                    92 -> curFg = Color(0xFF56D364)
                    93 -> curFg = Color(0xFFE3B341)
                    94 -> curFg = Color(0xFF79C0FF)
                    95 -> curFg = Color(0xFFD2A8FF)
                    96 -> curFg = Color(0xFF56D4DD)
                    97 -> curFg = Color(0xFFFFFFFF)
                }
            }
            lastIdx = match.range.last + 1
        }
        if (lastIdx < cleaned.length) {
            withStyle(SpanStyle(color = curFg, fontWeight = if (curBold) FontWeight.Bold else FontWeight.Normal)) {
                append(cleaned.substring(lastIdx))
            }
        }
    }
}

@Composable
fun TerminalScreen(
    state: AppUiState,
    vm: MainViewModel,
    onOpenDrawer: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    var commandInput by remember { mutableStateOf("") }
    var ctrlSticky by remember { mutableStateOf(false) }
    var altSticky by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    val activePtyId = state.activePtyId
    val rawOutput = activePtyId?.let { state.ptyOutputs[it] }.orEmpty()
    val styledOutput = remember(rawOutput) { parseAnsiText(rawOutput) }

    LaunchedEffect(Unit) {
        vm.ensureTerminalReady()
    }

    LaunchedEffect(rawOutput.length, activePtyId) {
        scrollState.scrollTo(scrollState.maxValue)
    }

    fun sendKey(seq: String) {
        val out = when {
            ctrlSticky && seq.length == 1 -> {
                ctrlSticky = false
                val ch = seq[0].lowercaseChar()
                if (ch in 'a'..'z') ((ch.code - 'a'.code) + 1).toChar().toString() else seq
            }
            altSticky -> {
                altSticky = false
                "\u001B$seq"
            }
            else -> seq
        }
        vm.sendPtyInput(out)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TermBg)
            .statusBarsPadding()
            .imePadding(),
    ) {
        // Top Header + Multi-Session Termux Tabs ([1], [2], +)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TermBarBg)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(TermKeyBg)
                    .clickable(onClick = onOpenDrawer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Menu, "Menu", tint = TermTextDefault, modifier = Modifier.size(19.dp))
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                state.ptySessions.forEachIndexed { idx, pty ->
                    val isActive = pty.id == activePtyId
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isActive) colors.primary.copy(alpha = 0.24f) else TermKeyBg)
                            .border(
                                width = 1.dp,
                                color = if (isActive) colors.primary else Color(0xFF282E38),
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable { vm.selectPtySession(pty.id) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (pty.status == "running") EmeraldOk else AmberWarn)
                        )
                        Text(
                            text = "[${idx + 1}] ${pty.title.ifBlank { "shell" }}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = if (isActive) Color.White else Color(0xFFB1BAC4),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close session",
                            tint = Color(0xFF8B949E),
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { vm.closePtySession(pty.id) },
                        )
                    }
                }

                // + New Terminal Session button
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(TermKeyBg)
                        .border(1.dp, Color(0xFF282E38), RoundedCornerShape(10.dp))
                        .clickable { vm.createPtySession() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Add, "New Terminal Session", tint = TermTextDefault, modifier = Modifier.size(18.dp))
                }
            }

            // Paste & Clear quick icons
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(TermKeyBg)
                    .clickable {
                        val pasted = clipboard.getText()?.text
                        if (!pasted.isNullOrEmpty()) {
                            vm.sendPtyInput(pasted)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.ContentPaste, "Paste", tint = Color(0xFFB1BAC4), modifier = Modifier.size(16.dp))
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(TermKeyBg)
                    .clickable { vm.clearActivePtyOutput() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.DeleteSweep, "Clear", tint = Color(0xFFB1BAC4), modifier = Modifier.size(17.dp))
            }
        }

        // Terminal Output Viewport
        if (state.ptySessions.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "No active terminal session",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF8B949E),
                    )
                    Button(
                        onClick = { vm.createPtySession() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("New Terminal Session")
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(TermBg)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                SelectionContainer {
                    Text(
                        text = if (styledOutput.isEmpty()) AnnotatedString("Connecting to shell...") else styledOutput,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = MonoFontFamily,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        ),
                        color = TermTextDefault,
                    )
                }
            }
        }

        // Direct interactive command/key input row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TermBarBg)
                .border(1.dp, Color(0xFF21262D))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (ctrlSticky) "CTRL+" else if (altSticky) "ALT+" else "$",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                color = if (ctrlSticky || altSticky) AmberWarn else EmeraldOk,
                fontWeight = FontWeight.Bold,
            )
            BasicTextField(
                value = commandInput,
                onValueChange = { next ->
                    if ((ctrlSticky || altSticky) && next.length == 1) {
                        sendKey(next)
                        commandInput = ""
                    } else {
                        commandInput = next
                    }
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 14.sp,
                    color = TermTextDefault,
                ),
                cursorBrush = SolidColor(EmeraldOk),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        vm.sendPtyInput("$commandInput\r")
                        commandInput = ""
                    },
                ),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (commandInput.isEmpty()) {
                        Text(
                            text = if (ctrlSticky) "Press key (c, d, l, z)..." else "Type command & press Enter...",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            color = Color(0xFF6E7681),
                        )
                    }
                    inner()
                },
            )
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(colors.primary)
                    .clickable {
                        vm.sendPtyInput("$commandInput\r")
                        commandInput = ""
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Send, "Run", tint = Color.White, modifier = Modifier.size(16.dp))
            }
        }

        // Authentic 2-Row Termux Extra Keys Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF07090C))
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TermExtraKey("ESC", Modifier.weight(1f)) { sendKey("\u001B") }
                TermExtraKey("/", Modifier.weight(1f)) { sendKey("/") }
                TermExtraKey("-", Modifier.weight(1f)) { sendKey("-") }
                TermExtraKey("HOME", Modifier.weight(1f)) { sendKey("\u001B[H") }
                TermExtraKey("↑", Modifier.weight(1f)) { sendKey("\u001B[A") }
                TermExtraKey("END", Modifier.weight(1f)) { sendKey("\u001B[F") }
                TermExtraKey("PGUP", Modifier.weight(1f)) { sendKey("\u001B[5~") }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TermExtraKey("⇥", Modifier.weight(1f)) { sendKey("\t") }
                TermExtraKey("CTRL", Modifier.weight(1f), active = ctrlSticky) {
                    ctrlSticky = !ctrlSticky
                    if (ctrlSticky) altSticky = false
                }
                TermExtraKey("ALT", Modifier.weight(1f), active = altSticky) {
                    altSticky = !altSticky
                    if (altSticky) ctrlSticky = false
                }
                TermExtraKey("←", Modifier.weight(1f)) { sendKey("\u001B[D") }
                TermExtraKey("↓", Modifier.weight(1f)) { sendKey("\u001B[B") }
                TermExtraKey("→", Modifier.weight(1f)) { sendKey("\u001B[C") }
                TermExtraKey("PGDN", Modifier.weight(1f)) { sendKey("\u001B[6~") }
            }
        }
    }
}

@Composable
private fun TermExtraKey(
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        color = if (active) Color(0xFF2F6FED) else TermKeyBg,
        shape = RoundedCornerShape(6.dp),
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (active) Color.White else TermTextDefault,
                maxLines = 1,
            )
        }
    }
}

package com.darkboyjyoti.opencode.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
private val ANSI_OSC_REGEX = Regex("\u001B\\][^\u0007\u001B]*(\u0007|\u001B\\\\)")

private enum class ModKeyState { OFF, LATCHED, LOCKED }

private fun parseAnsiText(raw: String): AnnotatedString {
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
    var ctrlState by remember { mutableStateOf(ModKeyState.OFF) }
    var altState by remember { mutableStateOf(ModKeyState.OFF) }
    var shiftState by remember { mutableStateOf(ModKeyState.OFF) }
    val scrollState = rememberScrollState()

    val activePtyId = state.activePtyId
    val isShellMode = activePtyId?.startsWith("shell_") == true
    val rawOutput = activePtyId?.let { state.ptyOutputs[it] }.orEmpty()
    val styledOutput = remember(rawOutput) { parseAnsiText(rawOutput) }

    LaunchedEffect(Unit) {
        vm.ensureTerminalReady()
    }

    LaunchedEffect(rawOutput.length, activePtyId) {
        scrollState.scrollTo(scrollState.maxValue)
    }

    fun consumeLatchedModifiers() {
        if (ctrlState == ModKeyState.LATCHED) ctrlState = ModKeyState.OFF
        if (altState == ModKeyState.LATCHED) altState = ModKeyState.OFF
        if (shiftState == ModKeyState.LATCHED) shiftState = ModKeyState.OFF
    }

    fun xtermModCode(): Int {
        var mod = 1
        if (shiftState != ModKeyState.OFF) mod += 1
        if (altState != ModKeyState.OFF) mod += 2
        if (ctrlState != ModKeyState.OFF) mod += 4
        return mod
    }

    fun sendArrow(code: Char) {
        if (isShellMode && (code == 'A' || code == 'B') && ctrlState == ModKeyState.OFF && altState == ModKeyState.OFF) {
            val recalled = vm.navigateShellHistory(up = (code == 'A'))
            if (recalled != null) commandInput = recalled
            consumeLatchedModifiers()
            return
        }
        val mod = xtermModCode()
        val seq = if (mod > 1) "\u001B[1;${mod}$code" else "\u001B[$code"
        consumeLatchedModifiers()
        vm.sendPtyInput(seq)
    }

    fun sendKey(seq: String) {
        val ctrlOn = ctrlState != ModKeyState.OFF
        val altOn = altState != ModKeyState.OFF
        val shiftOn = shiftState != ModKeyState.OFF

        val out = when {
            seq == "\t" && shiftOn -> "\u001B[Z"
            ctrlOn && seq.length == 1 -> {
                val ch = seq[0].lowercaseChar()
                if (ch in 'a'..'z') ((ch.code - 'a'.code) + 1).toChar().toString() else seq
            }
            altOn -> "\u001B$seq"
            shiftOn && seq.length == 1 -> seq.uppercase()
            else -> seq
        }
        consumeLatchedModifiers()
        vm.sendPtyInput(out)
    }

    val activeModLabel = buildString {
        if (ctrlState != ModKeyState.OFF) append(if (ctrlState == ModKeyState.LOCKED) "CTRL●+" else "CTRL+")
        if (altState != ModKeyState.OFF) append(if (altState == ModKeyState.LOCKED) "ALT●+" else "ALT+")
        if (shiftState != ModKeyState.OFF) append(if (shiftState == ModKeyState.LOCKED) "SHIFT●+" else "SHIFT+")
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
                            if (isShellMode) commandInput += pasted else vm.sendPtyInput(pasted)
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
                text = activeModLabel.ifEmpty { "$" },
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                color = if (activeModLabel.isNotEmpty()) AmberWarn else EmeraldOk,
                fontWeight = FontWeight.Bold,
            )
            BasicTextField(
                value = commandInput,
                onValueChange = { next ->
                    val ctrlOrAlt = ctrlState != ModKeyState.OFF || altState != ModKeyState.OFF
                    if (ctrlOrAlt && next.length == 1) {
                        sendKey(next)
                        commandInput = ""
                    } else if (shiftState != ModKeyState.OFF && next.length > commandInput.length) {
                        val added = next.substring(commandInput.length)
                        commandInput += added.uppercase()
                        if (shiftState == ModKeyState.LATCHED) shiftState = ModKeyState.OFF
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
                            text = if (ctrlState != ModKeyState.OFF) "Tap key (c, d, l, z) · Long-press locks" else "Type command & press Enter...",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            color = Color(0xFF6E7681),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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

        // Authentic 2-Row Termux Extra Keys Bar (with SHIFT + Tap=Latch / LongPress=Lock)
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
                TermExtraKey("/", Modifier.weight(1f)) {
                    if (isShellMode) commandInput += "/" else sendKey("/")
                }
                TermExtraKey("-", Modifier.weight(1f)) {
                    if (isShellMode) commandInput += "-" else sendKey("-")
                }
                TermExtraKey("HOME", Modifier.weight(1f)) { sendKey("\u001B[H") }
                TermExtraKey("↑", Modifier.weight(1f)) { sendArrow('A') }
                TermExtraKey("END", Modifier.weight(1f)) { sendKey("\u001B[F") }
                TermExtraKey("PGUP", Modifier.weight(1f)) { sendKey("\u001B[5~") }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TermExtraKey("⇥", Modifier.weight(1f)) { sendKey("\t") }
                TermExtraKey(
                    label = if (ctrlState == ModKeyState.LOCKED) "CTRL●" else "CTRL",
                    modifier = Modifier.weight(1.1f),
                    modState = ctrlState,
                    onClick = {
                        ctrlState = if (ctrlState == ModKeyState.OFF) ModKeyState.LATCHED else ModKeyState.OFF
                    },
                    onLongClick = {
                        ctrlState = if (ctrlState == ModKeyState.LOCKED) ModKeyState.OFF else ModKeyState.LOCKED
                    },
                )
                TermExtraKey(
                    label = if (altState == ModKeyState.LOCKED) "ALT●" else "ALT",
                    modifier = Modifier.weight(1f),
                    modState = altState,
                    onClick = {
                        altState = if (altState == ModKeyState.OFF) ModKeyState.LATCHED else ModKeyState.OFF
                    },
                    onLongClick = {
                        altState = if (altState == ModKeyState.LOCKED) ModKeyState.OFF else ModKeyState.LOCKED
                    },
                )
                TermExtraKey(
                    label = if (shiftState == ModKeyState.LOCKED) "SHFT●" else "SHIFT",
                    modifier = Modifier.weight(1.1f),
                    modState = shiftState,
                    onClick = {
                        shiftState = if (shiftState == ModKeyState.OFF) ModKeyState.LATCHED else ModKeyState.OFF
                    },
                    onLongClick = {
                        shiftState = if (shiftState == ModKeyState.LOCKED) ModKeyState.OFF else ModKeyState.LOCKED
                    },
                )
                TermExtraKey("←", Modifier.weight(0.9f)) { sendArrow('D') }
                TermExtraKey("↓", Modifier.weight(0.9f)) { sendArrow('B') }
                TermExtraKey("→", Modifier.weight(0.9f)) { sendArrow('C') }
                TermExtraKey("PGDN", Modifier.weight(1f)) { sendKey("\u001B[6~") }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TermExtraKey(
    label: String,
    modifier: Modifier = Modifier,
    modState: ModKeyState = ModKeyState.OFF,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val bg = when (modState) {
        ModKeyState.LOCKED -> Color(0xFF1D4ED8)
        ModKeyState.LATCHED -> Color(0xFF2F6FED)
        ModKeyState.OFF -> TermKeyBg
    }
    val borderColor = when (modState) {
        ModKeyState.LOCKED -> Color(0xFF93C5FD)
        ModKeyState.LATCHED -> Color(0xFF60A5FA)
        ModKeyState.OFF -> Color.Transparent
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(6.dp),
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(6.dp))
            .then(if (borderColor != Color.Transparent) Modifier.border(1.2.dp, borderColor, RoundedCornerShape(6.dp)) else Modifier)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = if (modState != ModKeyState.OFF) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (modState != ModKeyState.OFF) Color.White else TermTextDefault,
                maxLines = 1,
            )
        }
    }
}

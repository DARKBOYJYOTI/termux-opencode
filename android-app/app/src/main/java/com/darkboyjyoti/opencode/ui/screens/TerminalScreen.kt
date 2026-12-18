package com.darkboyjyoti.opencode.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import com.darkboyjyoti.opencode.R
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.theme.AmberWarn
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import java.nio.charset.StandardCharsets

private val TermBg = Color(0xFF0B0D10)
private val TermBarBg = Color(0xFF12151A)
private val TermKeyBg = Color(0xFF1A1E26)
private val TermTextDefault = Color(0xFFE6EDF3)

private enum class ModKeyState { OFF, LATCHED, LOCKED }

@Composable
fun TerminalScreen(
    state: AppUiState,
    vm: MainViewModel,
    onOpenDrawer: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val hostView = LocalView.current

    var ctrlState by remember { mutableStateOf(ModKeyState.OFF) }
    var altState by remember { mutableStateOf(ModKeyState.OFF) }
    var shiftState by remember { mutableStateOf(ModKeyState.OFF) }
    val defaultTextSizePx = remember(context) {
        (12f * context.resources.displayMetrics.density).toInt().coerceIn(24, 38)
    }
    val persistedTextSize = state.settings.terminalFontSizePx.takeIf { it in 20..60 }
    var textSizePx by remember { mutableIntStateOf(persistedTextSize ?: defaultTextSizePx) }
    var lastAppliedTextSizePx by remember { mutableIntStateOf(textSizePx) }
    LaunchedEffect(persistedTextSize) {
        if (persistedTextSize != null && persistedTextSize != textSizePx) {
            textSizePx = persistedTextSize
        }
    }
    var scaleFactor by remember { mutableFloatStateOf(1f) }

    var terminalViewRef by remember { mutableStateOf<TerminalView?>(null) }

    val activePtyId = state.activePtyId

    val sessionClient = remember(context) {
        object : TerminalSessionClient {
            override fun onTextChanged(changedSession: TerminalSession) {
                terminalViewRef?.onScreenUpdated()
            }

            override fun onTitleChanged(changedSession: TerminalSession) = Unit
            override fun onSessionFinished(finishedSession: TerminalSession) = Unit

            override fun onCopyTextToClipboard(session: TerminalSession, text: String?) {
                if (!text.isNullOrEmpty()) {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("terminal", text))
                    vm.showToast("Copied")
                }
            }

            override fun onPasteTextFromClipboard(session: TerminalSession?) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                if (!clip.isNullOrEmpty()) {
                    vm.sendPtyInput(clip)
                }
            }

            override fun onBell(session: TerminalSession) = Unit
            override fun onColorsChanged(session: TerminalSession) {
                terminalViewRef?.onScreenUpdated()
            }

            override fun onTerminalCursorStateChange(state: Boolean) {
                terminalViewRef?.setTerminalCursorBlinkerState(state, true)
            }

            override fun setTerminalShellPid(session: TerminalSession, pid: Int) = Unit
            override fun getTerminalCursorStyle(): Int = 0
            override fun logError(tag: String?, message: String?) = Unit
            override fun logWarn(tag: String?, message: String?) = Unit
            override fun logInfo(tag: String?, message: String?) = Unit
            override fun logDebug(tag: String?, message: String?) = Unit
            override fun logVerbose(tag: String?, message: String?) = Unit
            override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) = Unit
            override fun logStackTrace(tag: String?, e: Exception?) = Unit
        }
    }

    // Per-PTY TerminalSession cache so TUI apps (opencode CLI, vim, htop) NEVER get reset mid-session
    val sessionsMap = remember { mutableMapOf<String, TerminalSession>() }
    val lastAppliedSeq = remember { mutableMapOf<String, Long>() }

    fun getOrCreateSession(ptyId: String): TerminalSession {
        sessionsMap[ptyId]?.let { return it }
        val session = TerminalSession("", "", emptyArray(), emptyArray(), 4000, sessionClient).apply {
            setRemoteBridge(object : TerminalSession.RemoteBridge {
                override fun onWrite(data: ByteArray, offset: Int, count: Int) {
                    val text = String(data, offset, count, StandardCharsets.UTF_8)
                    vm.sendPtyInput(text)
                }

                override fun onResize(cols: Int, rows: Int) {
                    vm.resizeActivePty(cols, rows)
                }
            })
        }
        val seq = vm.getPtyChunkSeq(ptyId)
        val initialText = vm.state.value.ptyOutputs[ptyId].orEmpty()
        if (initialText.isNotEmpty()) {
            session.appendRemoteText(initialText)
        }
        lastAppliedSeq[ptyId] = seq
        sessionsMap[ptyId] = session
        return session
    }

    val activeSession = remember(activePtyId) { activePtyId?.let { getOrCreateSession(it) } }

    DisposableEffect(Unit) {
        onDispose {
            sessionsMap.values.forEach { it.finishIfRunning() }
            sessionsMap.clear()
            lastAppliedSeq.clear()
        }
    }

    // Dispose cached TerminalSessions for closed tabs
    LaunchedEffect(state.ptySessions) {
        val aliveIds = state.ptySessions.map { it.id }.toSet()
        val stale = sessionsMap.keys.filter { it !in aliveIds }
        stale.forEach { id ->
            sessionsMap.remove(id)?.finishIfRunning()
            lastAppliedSeq.remove(id)
        }
    }

    // Stream live PTY chunks directly to each tab's TerminalEmulator without ever slicing or resetting
    LaunchedEffect(vm) {
        vm.ptyLiveChunks.collect { (ptyId, seq, chunk) ->
            val session = sessionsMap[ptyId] ?: return@collect
            val prev = lastAppliedSeq[ptyId] ?: 0L
            if (seq <= prev) return@collect
            lastAppliedSeq[ptyId] = seq
            session.appendRemoteText(chunk)
        }
    }

    // Handle explicit Clear button resets
    LaunchedEffect(vm) {
        vm.ptyClearEvents.collect { ptyId ->
            sessionsMap[ptyId]?.reset()
        }
    }

    LaunchedEffect(state.connection) {
        if (state.connection == com.darkboyjyoti.opencode.ui.ConnectionState.CONNECTED) {
            vm.ensureTerminalReady()
        }
    }

    // Automatically focus TerminalView & open soft keyboard when opening Terminal, creating a session, or switching tabs
    LaunchedEffect(activePtyId, terminalViewRef) {
        val tv = terminalViewRef ?: return@LaunchedEffect
        if (activePtyId == null) return@LaunchedEffect
        kotlinx.coroutines.delay(120)
        tv.requestFocus()
        val imm = tv.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(tv, InputMethodManager.SHOW_IMPLICIT)
    }

    // Automatically hide soft keyboard whenever all terminal sessions are closed (e.g. after typing `exit`)
    LaunchedEffect(state.ptySessions.isEmpty()) {
        if (state.ptySessions.isEmpty()) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow((terminalViewRef ?: hostView).windowToken, 0)
        }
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
        val mod = xtermModCode()
        val seq = if (mod > 1) "\u001B[1;${mod}$code" else "\u001B[$code"
        consumeLatchedModifiers()
        vm.sendPtyInput(seq)
    }

    fun sendFnKey(n: Int) {
        val mod = xtermModCode()
        val seq = when (n) {
            1 -> if (mod > 1) "\u001B[1;${mod}P" else "\u001BOP"
            2 -> if (mod > 1) "\u001B[1;${mod}Q" else "\u001BOQ"
            3 -> if (mod > 1) "\u001B[1;${mod}R" else "\u001BOR"
            4 -> if (mod > 1) "\u001B[1;${mod}S" else "\u001BOS"
            5 -> if (mod > 1) "\u001B[15;${mod}~" else "\u001B[15~"
            6 -> if (mod > 1) "\u001B[17;${mod}~" else "\u001B[17~"
            7 -> if (mod > 1) "\u001B[18;${mod}~" else "\u001B[18~"
            8 -> if (mod > 1) "\u001B[19;${mod}~" else "\u001B[19~"
            9 -> if (mod > 1) "\u001B[20;${mod}~" else "\u001B[20~"
            10 -> if (mod > 1) "\u001B[21;${mod}~" else "\u001B[21~"
            11 -> if (mod > 1) "\u001B[23;${mod}~" else "\u001B[23~"
            12 -> if (mod > 1) "\u001B[24;${mod}~" else "\u001B[24~"
            else -> ""
        }
        consumeLatchedModifiers()
        if (seq.isNotEmpty()) vm.sendPtyInput(seq)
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

    val viewClient = remember {
        object : TerminalViewClient {
            override fun onScale(scale: Float): Float {
                if (scale < 0.9f || scale > 1.1f) {
                    val step = if (scale > 1f) 2 else -2
                    val next = (textSizePx + step).coerceIn(20, 60)
                    if (next != textSizePx) {
                        textSizePx = next
                        lastAppliedTextSizePx = next
                        terminalViewRef?.setTextSize(next)
                        vm.setTerminalFontSize(next)
                    }
                    scaleFactor = 1f
                    return 1f
                }
                scaleFactor = scale
                return scale
            }

            override fun onSingleTapUp(e: MotionEvent?) {
                val tv = terminalViewRef ?: return
                tv.requestFocus()
                val imm = tv.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(tv, InputMethodManager.SHOW_IMPLICIT)
            }

            override fun shouldBackButtonBeMappedToEscape(): Boolean = false
            override fun shouldEnforceCharBasedInput(): Boolean = true
            override fun shouldUseCtrlSpaceWorkaround(): Boolean = false
            override fun isTerminalViewSelected(): Boolean = true
            override fun copyModeChanged(copyMode: Boolean) = Unit
            override fun onKeyDown(keyCode: Int, e: KeyEvent?, session: TerminalSession?): Boolean = false
            override fun onKeyUp(keyCode: Int, e: KeyEvent?): Boolean = false
            override fun onLongPress(event: MotionEvent?): Boolean = false

            override fun readControlKey(): Boolean {
                val active = ctrlState != ModKeyState.OFF
                if (ctrlState == ModKeyState.LATCHED) ctrlState = ModKeyState.OFF
                return active
            }

            override fun readAltKey(): Boolean {
                val active = altState != ModKeyState.OFF
                if (altState == ModKeyState.LATCHED) altState = ModKeyState.OFF
                return active
            }

            override fun readShiftKey(): Boolean {
                val active = shiftState != ModKeyState.OFF
                if (shiftState == ModKeyState.LATCHED) shiftState = ModKeyState.OFF
                return active
            }

            override fun readFnKey(): Boolean = false
            override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession?): Boolean = false
            override fun onEmulatorSet() {
                terminalViewRef?.setTerminalCursorBlinkerRate(500)
                terminalViewRef?.setTerminalCursorBlinkerState(true, true)
            }

            override fun logError(tag: String?, message: String?) = Unit
            override fun logWarn(tag: String?, message: String?) = Unit
            override fun logInfo(tag: String?, message: String?) = Unit
            override fun logDebug(tag: String?, message: String?) = Unit
            override fun logVerbose(tag: String?, message: String?) = Unit
            override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) = Unit
            override fun logStackTrace(tag: String?, e: Exception?) = Unit
        }
    }

    var showSessionsSidebar by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TermBg)
            .statusBarsPadding()
            .imePadding(),
    ) {
    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        val activePtyIdx = state.ptySessions.indexOfFirst { it.id == activePtyId }.coerceAtLeast(0)
        val activePty = state.ptySessions.find { it.id == activePtyId }
        val isRealPty = activePty != null && !activePty.id.startsWith("shell_")
        val displayCwd = remember(activePty?.cwd, state.settings.workingDirectory) {
            val raw = (activePty?.cwd?.ifBlank { null } ?: state.settings.workingDirectory).trim().trimEnd('/', '\\')
            val termuxHome = "/data/data/com.termux/files/home"
            when {
                raw.isBlank() -> "~"
                raw == termuxHome -> "~"
                raw.startsWith("$termuxHome/") -> "~/" + raw.removePrefix("$termuxHome/")
                else -> {
                    val m = Regex("^/(?:home|Users)/[^/]+(/.*)?$").matchEntire(raw)
                    if (m != null) {
                        val rest = m.groupValues[1]
                        if (rest.isEmpty()) "~" else "~$rest"
                    } else {
                        raw
                    }
                }
            }
        }

        // Ultra-Clean Minimal Terminal Header (sidebar is toggled from ≡ in the Extra Keys bar)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TermBarBg)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Back button returning to the previous screen (Chat, Settings, etc.)
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(TermKeyBg)
                    .clickable {
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                        imm?.hideSoftInputFromWindow((terminalViewRef ?: hostView).windowToken, 0)
                        vm.navigateBackFromTerminal()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color(0xFFB1BAC4), modifier = Modifier.size(16.dp))
            }

            // Sessions count badge ([1/1])
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(TermKeyBg)
                    .border(1.dp, Color(0xFF282E38), RoundedCornerShape(10.dp))
                    .clickable { showSessionsSidebar = true }
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isRealPty) EmeraldOk else AmberWarn)
                )
                Text(
                    text = if (state.ptySessions.isEmpty()) "[0]" else "[${activePtyIdx + 1}/${state.ptySessions.size}]",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                )
            }

            Text(
                text = displayCwd,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 11.5.sp),
                color = Color(0xFFB1BAC4),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            Box(
                modifier = Modifier
                    .size(32.dp)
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
                Icon(Icons.Rounded.ContentPaste, "Paste", tint = Color(0xFFB1BAC4), modifier = Modifier.size(15.dp))
            }

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(TermKeyBg)
                    .clickable {
                        vm.clearActivePtyOutput()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.DeleteSweep, "Clear", tint = Color(0xFFB1BAC4), modifier = Modifier.size(16.dp))
            }
        }

        // Authentic Native Termux TerminalView (Canvas + JetBrains Mono + Blue Drag-Handle Selection + Pinch Zoom)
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
            AndroidView(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(TermBg),
                factory = { ctx ->
                    TerminalView(ctx, null).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        setBackgroundColor(android.graphics.Color.parseColor("#0B0D10"))
                        setTerminalViewClient(viewClient)
                        setTextSize(textSizePx)
                        val jbTypeface = runCatching {
                            ResourcesCompat.getFont(ctx, R.font.jetbrains_mono_regular)
                        }.getOrNull() ?: Typeface.MONOSPACE
                        setTypeface(jbTypeface)
                        keepScreenOn = true
                        isFocusable = true
                        isFocusableInTouchMode = true
                        activeSession?.let { attachSession(it) }
                        terminalViewRef = this
                    }
                },
                update = { tv ->
                    terminalViewRef = tv
                    if (activeSession != null && tv.currentSession !== activeSession) {
                        tv.attachSession(activeSession)
                        tv.onScreenUpdated()
                    }
                    if (lastAppliedTextSizePx != textSizePx) {
                        tv.setTextSize(textSizePx)
                        lastAppliedTextSizePx = textSizePx
                    }
                },
            )
        }

        // Authentic Swipeable 2-Page Termux Extra Keys Bar (Page 0: Primary + ≡ drawer toggle, Page 1: F1–F12 + INS/DEL/|/~)
        val extraKeysPagerState = rememberPagerState(pageCount = { 2 })
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF07090C))
                .padding(top = 4.dp, bottom = 3.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            HorizontalPager(
                state = extraKeysPagerState,
                modifier = Modifier.fillMaxWidth(),
            ) { page ->
                if (page == 0) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            TermExtraKey("ESC", Modifier.weight(1f)) { sendKey("\u001B") }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (showSessionsSidebar) colors.primary.copy(alpha = 0.25f) else TermKeyBg)
                                    .border(
                                        1.dp,
                                        if (showSessionsSidebar) colors.primary else Color(0xFF282E38),
                                        RoundedCornerShape(7.dp),
                                    )
                                    .clickable { showSessionsSidebar = !showSessionsSidebar },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Menu,
                                    contentDescription = "Toggle Terminal Sidebar",
                                    tint = if (showSessionsSidebar) colors.primary else TermTextDefault,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            TermExtraKey("/", Modifier.weight(0.85f)) { sendKey("/") }
                            TermExtraKey("-", Modifier.weight(0.85f)) { sendKey("-") }
                            TermExtraKey("HOME", Modifier.weight(1.05f)) { sendKey("\u001B[H") }
                            TermExtraKey("↑", Modifier.weight(0.9f)) { sendArrow('A') }
                            TermExtraKey("END", Modifier.weight(1f)) { sendKey("\u001B[F") }
                            TermExtraKey("PGUP", Modifier.weight(1.05f)) { sendKey("\u001B[5~") }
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
                                modifier = Modifier.weight(0.95f),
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
                            TermExtraKey("←", Modifier.weight(0.85f)) { sendArrow('D') }
                            TermExtraKey("↓", Modifier.weight(0.85f)) { sendArrow('B') }
                            TermExtraKey("→", Modifier.weight(0.85f)) { sendArrow('C') }
                            TermExtraKey("PGDN", Modifier.weight(1.05f)) { sendKey("\u001B[6~") }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            TermExtraKey("F1", Modifier.weight(1f)) { sendFnKey(1) }
                            TermExtraKey("F2", Modifier.weight(1f)) { sendFnKey(2) }
                            TermExtraKey("F3", Modifier.weight(1f)) { sendFnKey(3) }
                            TermExtraKey("F4", Modifier.weight(1f)) { sendFnKey(4) }
                            TermExtraKey("F5", Modifier.weight(1f)) { sendFnKey(5) }
                            TermExtraKey("F6", Modifier.weight(1f)) { sendFnKey(6) }
                            TermExtraKey("INS", Modifier.weight(1f)) { sendKey("\u001B[2~") }
                            TermExtraKey("DEL", Modifier.weight(1f)) { sendKey("\u001B[3~") }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            TermExtraKey("F7", Modifier.weight(1f)) { sendFnKey(7) }
                            TermExtraKey("F8", Modifier.weight(1f)) { sendFnKey(8) }
                            TermExtraKey("F9", Modifier.weight(1f)) { sendFnKey(9) }
                            TermExtraKey("F10", Modifier.weight(1f)) { sendFnKey(10) }
                            TermExtraKey("F11", Modifier.weight(1f)) { sendFnKey(11) }
                            TermExtraKey("F12", Modifier.weight(1f)) { sendFnKey(12) }
                            TermExtraKey("|", Modifier.weight(1f)) { sendKey("|") }
                            TermExtraKey("~", Modifier.weight(1f)) { sendKey("~") }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(2) { idx ->
                    val selected = extraKeysPagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .width(if (selected) 14.dp else 5.dp)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(if (selected) Color(0xFF8B949E) else Color(0xFF30363D)),
                    )
                }
            }
        }
    }

    // Termux-style Slide-Out Terminal Sessions Sidebar
    AnimatedVisibility(
        visible = showSessionsSidebar,
        enter = fadeIn(tween(160)),
        exit = fadeOut(tween(140)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.54f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { showSessionsSidebar = false },
                ),
        )
    }

    AnimatedVisibility(
        visible = showSessionsSidebar,
        enter = slideInHorizontally(tween(200)) { -it },
        exit = slideOutHorizontally(tween(180)) { -it },
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(256.dp)
                .background(Color(0xFF11141A))
                .border(1.dp, Color(0xFF232833))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Terminal Sessions",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                    fontWeight = FontWeight.SemiBold,
                    color = TermTextDefault,
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(TermKeyBg)
                        .clickable { showSessionsSidebar = false },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, "Close", tint = Color(0xFFB1BAC4), modifier = Modifier.size(15.dp))
                }
            }

            HorizontalDivider(color = Color(0xFF222731))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
            ) {
                if (state.ptySessions.isEmpty()) {
                    Text(
                        text = "No open sessions",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        color = Color(0xFF8B949E),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                } else {
                    state.ptySessions.forEachIndexed { idx, pty ->
                        val isActive = pty.id == activePtyId
                        val ptyIsReal = !pty.id.startsWith("shell_")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isActive) colors.primary.copy(alpha = 0.2f) else Color.Transparent)
                                .clickable {
                                    vm.selectPtySession(pty.id)
                                    showSessionsSidebar = false
                                }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (ptyIsReal) EmeraldOk else AmberWarn)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "[${idx + 1}] ${pty.title.ifBlank { "shell" }}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isActive) Color.White else Color(0xFFC9D1D9),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (pty.cwd.isNotBlank()) {
                                    Text(
                                        text = pty.cwd,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                                        color = Color(0xFF8B949E),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .clickable { vm.closePtySession(pty.id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close session",
                                    tint = Color(0xFF8B949E),
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = Color(0xFF222731))

            // Termux-style Bottom Action Row: KEYBOARD | NEW SESSION
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0D1016))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    color = TermKeyBg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            showSessionsSidebar = false
                            val tv = terminalViewRef
                            if (tv != null) {
                                tv.requestFocus()
                                val imm = tv.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                                imm?.showSoftInput(tv, InputMethodManager.SHOW_IMPLICIT)
                            }
                        },
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "KEYBOARD",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
                            color = TermTextDefault,
                            maxLines = 1,
                        )
                    }
                }
                Surface(
                    color = colors.primary.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, colors.primary.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            vm.createPtySession()
                            showSessionsSidebar = false
                        },
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "NEW SESSION",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }
            }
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

package com.darkboyjyoti.opencode.ui

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.darkboyjyoti.opencode.data.AgentInfo
import com.darkboyjyoti.opencode.data.AppPrefs
import com.darkboyjyoti.opencode.data.ChatMessage
import com.darkboyjyoti.opencode.data.ChatPart
import com.darkboyjyoti.opencode.data.CommandInfo
import com.darkboyjyoti.opencode.data.FileDiffInfo
import com.darkboyjyoti.opencode.data.McpServerInfo
import com.darkboyjyoti.opencode.data.ModelInfo
import com.darkboyjyoti.opencode.data.ModelRef
import com.darkboyjyoti.opencode.data.OpenCodeApi
import com.darkboyjyoti.opencode.data.PermissionRequest
import com.darkboyjyoti.opencode.data.ProviderInfo
import com.darkboyjyoti.opencode.data.ServerEvent
import com.darkboyjyoti.opencode.data.ServerInfo
import com.darkboyjyoti.opencode.data.SessionInfo
import com.darkboyjyoti.opencode.data.SkillInfo
import com.darkboyjyoti.opencode.data.TermuxBridge
import com.darkboyjyoti.opencode.data.UserSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

enum class AppScreen { CHAT, MCPS, SKILLS, SETTINGS }
enum class ConnectionState { DISCONNECTED, CONNECTING, CONNECTED }

@Immutable
data class AppUiState(
    val screen: AppScreen = AppScreen.CHAT,
    val connection: ConnectionState = ConnectionState.DISCONNECTED,
    val serverInfo: ServerInfo? = null,
    val settings: UserSettings = UserSettings(),
    val termuxInstalled: Boolean = false,
    val hasTermuxPermission: Boolean = false,
    val sessions: List<SessionInfo> = emptyList(),
    val activeSessionIds: Set<String> = emptySet(),
    val currentSession: SessionInfo? = null,
    val messages: List<ChatMessage> = emptyList(),
    val streamingText: String = "",
    val streamingReasoning: String = "",
    val isSending: Boolean = false,
    val agents: List<AgentInfo> = emptyList(),
    val models: List<ModelInfo> = emptyList(),
    val providers: List<ProviderInfo> = emptyList(),
    val mcpServers: List<McpServerInfo> = emptyList(),
    val serverCommands: List<CommandInfo> = emptyList(),
    val skills: List<SkillInfo> = emptyList(),
    val pendingPermissions: List<PermissionRequest> = emptyList(),
    val sessionDiffs: List<FileDiffInfo> = emptyList(),
    val showDiffSheet: Boolean = false,
    val showModelPicker: Boolean = false,
    val showAgentPicker: Boolean = false,
    val rawConfigJson: String = "",
    val toastMessage: String? = null,
    val errorMessage: String? = null,
) {
    val isCurrentSessionBusy: Boolean
        get() = currentSession != null && (currentSession.id in activeSessionIds || streamingText.isNotEmpty() || streamingReasoning.isNotEmpty())

    val allSlashCommands: List<CommandInfo>
        get() {
            val builtIns = listOf(
                CommandInfo("new", "Start a brand new session", true),
                CommandInfo("compact", "Summarize & compact session context", true),
                CommandInfo("abort", "Stop the running agent immediately", true),
                CommandInfo("fork", "Fork current session into a child branch", true),
                CommandInfo("diff", "View file diffs changed in this session", true),
                CommandInfo("shell", "Run a shell command: /shell <cmd>", true),
                CommandInfo("skill", "Activate a skill: /skill <name>", true),
                CommandInfo("models", "Open the model picker", true),
                CommandInfo("agents", "Switch active agent (build/plan/...)", true),
                CommandInfo("mcp", "Open MCP servers manager", true),
                CommandInfo("skills", "Open Skills & Commands browser", true),
                CommandInfo("settings", "Open Settings & Termux controls", true),
                CommandInfo("reload", "Reload OpenCode server configuration", true),
                CommandInfo("help", "Show all available / commands", true),
            )
            val existing = builtIns.map { it.name }.toSet()
            return builtIns + serverCommands.filter { it.name !in existing }
        }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = AppPrefs(application)
    private val api = OpenCodeApi()

    private val _state = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    private var sseJob: Job? = null
    private var refreshJob: Job? = null

    init {
        viewModelScope.launch {
            val pass = prefs.ensurePassword()
            val s = prefs.settingsFlow.first().copy(serverPassword = pass)
            api.baseUrl = s.serverUrl
            api.password = s.serverPassword
            _state.update { it.copy(settings = s) }
            refreshTermuxStatus()

            // Observe future pref changes
            launch {
                prefs.settingsFlow.collect { updated ->
                    api.baseUrl = updated.serverUrl
                    api.password = updated.serverPassword
                    _state.update { it.copy(settings = updated) }
                }
            }

            connectAndLoad(autoStartIfDown = s.autoStartTermux)
        }
    }

    fun refreshTermuxStatus() {
        val ctx = getApplication<Application>()
        _state.update {
            it.copy(
                termuxInstalled = TermuxBridge.isTermuxInstalled(ctx),
                hasTermuxPermission = TermuxBridge.hasRunCommandPermission(ctx),
            )
        }
    }

    fun navigate(screen: AppScreen) {
        _state.update { it.copy(screen = screen) }
        when (screen) {
            AppScreen.MCPS -> refreshMcps()
            AppScreen.SKILLS -> refreshSkillsAndCommands()
            AppScreen.SETTINGS -> refreshConfig()
            AppScreen.CHAT -> Unit
        }
    }

    fun dismissToast() = _state.update { it.copy(toastMessage = null) }
    fun dismissError() = _state.update { it.copy(errorMessage = null) }
    fun toggleModelPicker(show: Boolean) = _state.update { it.copy(showModelPicker = show) }
    fun toggleAgentPicker(show: Boolean) = _state.update { it.copy(showAgentPicker = show) }
    fun toggleDiffSheet(show: Boolean) = _state.update { it.copy(showDiffSheet = show) }

    // ── Connection & Termux Server Control ───────────────────────────────────

    fun connectAndLoad(autoStartIfDown: Boolean = false) {
        viewModelScope.launch {
            _state.update { it.copy(connection = ConnectionState.CONNECTING, errorMessage = null) }
            val info = runCatching { api.getServerInfo() }.getOrNull()
            if (info != null) {
                onServerConnected(info)
                return@launch
            }

            if (autoStartIfDown && _state.value.termuxInstalled && _state.value.hasTermuxPermission) {
                val s = _state.value.settings
                if (s.serverUrl.contains("127.0.0.1") || s.serverUrl.contains("localhost")) {
                    TermuxBridge.startOpenCodeServer(
                        getApplication(),
                        s.serverPort,
                        s.serverPassword,
                        s.workingDirectory
                    )
                    // Poll up to 12 seconds for server startup
                    repeat(15) {
                        delay(800)
                        val started = runCatching { api.getServerInfo() }.getOrNull()
                        if (started != null) {
                            onServerConnected(started)
                            return@launch
                        }
                    }
                }
            }

            _state.update {
                it.copy(
                    connection = ConnectionState.DISCONNECTED,
                    serverInfo = null,
                )
            }
        }
    }

    fun startTermuxServer() {
        val ctx = getApplication<Application>()
        refreshTermuxStatus()
        if (!_state.value.termuxInstalled) {
            _state.update { it.copy(errorMessage = "Termux is not installed.") }
            return
        }
        if (!_state.value.hasTermuxPermission) {
            _state.update { it.copy(errorMessage = "Grant Termux RUN_COMMAND permission first.") }
            return
        }
        val s = _state.value.settings
        TermuxBridge.startOpenCodeServer(ctx, s.serverPort, s.serverPassword, s.workingDirectory)
            .onSuccess {
                _state.update { it.copy(toastMessage = "Starting OpenCode server on :${s.serverPort}...") }
                connectAndLoad(autoStartIfDown = true)
            }
            .onFailure { e ->
                _state.update { it.copy(errorMessage = "Failed to start server: ${e.message}") }
            }
    }

    fun stopTermuxServer() {
        val ctx = getApplication<Application>()
        TermuxBridge.stopOpenCodeServer(ctx, _state.value.settings.serverPort)
        sseJob?.cancel()
        _state.update {
            it.copy(
                connection = ConnectionState.DISCONNECTED,
                serverInfo = null,
                toastMessage = "OpenCode server stopped.",
            )
        }
    }

    fun installOrUpgradeOpenCode(reinstall: Boolean = false) {
        val ctx = getApplication<Application>()
        TermuxBridge.installOrUpgradeOpenCode(ctx, reinstall)
            .onSuccess { _state.update { it.copy(toastMessage = "Opened Termux installer...") } }
            .onFailure { e -> _state.update { it.copy(errorMessage = "Termux launch failed: ${e.message}") } }
    }

    private suspend fun onServerConnected(info: ServerInfo) {
        _state.update { it.copy(connection = ConnectionState.CONNECTED, serverInfo = info, errorMessage = null) }
        refreshAllMetadata()
        startSseLoop()
    }

    private suspend fun refreshAllMetadata() {
        val dir = _state.value.settings.workingDirectory
        val sessions = runCatching { api.listSessions() }.getOrDefault(emptyList())
        val active = runCatching { api.getActiveSessionIds() }.getOrDefault(emptySet())
        val agents = runCatching { api.listAgents(dir) }.getOrDefault(emptyList())
        val models = runCatching { api.listModels(dir) }.getOrDefault(emptyList())
        val providers = runCatching { api.listProviders(dir) }.getOrDefault(emptyList())
        val mcps = runCatching { api.listMcpServers(dir) }.getOrDefault(emptyList())
        val cmds = runCatching { api.listCommands(dir) }.getOrDefault(emptyList())
        val skills = runCatching { api.listSkills(dir) }.getOrDefault(emptyList())
        val perms = runCatching { api.listPermissions(dir) }.getOrDefault(emptyList())

        val current = _state.value.currentSession?.let { cur ->
            sessions.find { it.id == cur.id }
        } ?: sessions.firstOrNull()

        _state.update {
            it.copy(
                sessions = sessions,
                activeSessionIds = active,
                currentSession = current,
                agents = agents.filter { a -> !a.hidden },
                models = models.filter { m -> m.enabled },
                providers = providers,
                mcpServers = mcps,
                serverCommands = cmds,
                skills = skills,
                pendingPermissions = perms,
            )
        }

        if (current != null) {
            loadMessages(current.id)
        }
    }

    // ── SSE Event Loop ───────────────────────────────────────────────────────

    private fun startSseLoop() {
        sseJob?.cancel()
        sseJob = viewModelScope.launch {
            while (isActive) {
                try {
                    api.subscribeEvents().collect { ev -> handleEvent(ev) }
                } catch (_: Exception) {
                    // Reconnect cleanly after brief backoff
                }
                delay(2000)
                val alive = runCatching { api.getServerInfo() }.getOrNull()
                if (alive == null) {
                    _state.update { it.copy(connection = ConnectionState.DISCONNECTED) }
                    return@launch
                }
            }
        }
    }

    private fun handleEvent(ev: ServerEvent) {
        val currentId = _state.value.currentSession?.id
        val evSessionId = ev.data["sessionID"]?.jsonPrimitive?.contentOrNull

        when (ev.type) {
            "session.text.delta" -> {
                if (evSessionId == currentId) {
                    val delta = ev.data["delta"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (delta.isNotEmpty()) {
                        _state.update { it.copy(streamingText = it.streamingText + delta) }
                    }
                }
            }
            "session.reasoning.delta" -> {
                if (evSessionId == currentId) {
                    val delta = ev.data["delta"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (delta.isNotEmpty()) {
                        _state.update { it.copy(streamingReasoning = it.streamingReasoning + delta) }
                    }
                }
            }
            "session.execution.started" -> {
                if (evSessionId != null) {
                    _state.update { it.copy(activeSessionIds = it.activeSessionIds + evSessionId) }
                }
            }
            "session.execution.succeeded",
            "session.execution.failed",
            "session.execution.interrupted" -> {
                if (evSessionId != null) {
                    _state.update {
                        it.copy(
                            activeSessionIds = it.activeSessionIds - evSessionId,
                            streamingText = if (evSessionId == currentId) "" else it.streamingText,
                            streamingReasoning = if (evSessionId == currentId) "" else it.streamingReasoning,
                        )
                    }
                }
                if (currentId != null && evSessionId == currentId) scheduleMessageRefresh(currentId)
                refreshSessionsOnly()
            }
            "session.tool.called", "session.tool.success", "session.tool.failed",
            "session.step.ended", "session.shell.ended", "session.skill.activated" -> {
                if (currentId != null && evSessionId == currentId) {
                    _state.update { it.copy(streamingText = "", streamingReasoning = "") }
                    scheduleMessageRefresh(currentId)
                }
            }
            "session.created", "session.deleted", "session.renamed",
            "session.agent.selected", "session.model.selected" -> {
                refreshSessionsOnly()
            }
            "permission.asked" -> {
                val id = ev.data["id"]?.jsonPrimitive?.contentOrNull ?: return
                val sid = evSessionId ?: return
                val action = ev.data["action"]?.jsonPrimitive?.contentOrNull ?: "permission"
                val resources = ev.data["resources"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                val msg = ev.data["message"]?.jsonPrimitive?.contentOrNull
                val req = PermissionRequest(id = id, sessionID = sid, action = action, resources = resources, message = msg)
                _state.update { st ->
                    if (st.pendingPermissions.any { it.id == id }) st
                    else st.copy(pendingPermissions = st.pendingPermissions + req)
                }
            }
            "permission.replied" -> {
                val id = ev.data["id"]?.jsonPrimitive?.contentOrNull
                if (id != null) {
                    _state.update { st ->
                        st.copy(pendingPermissions = st.pendingPermissions.filterNot { it.id == id })
                    }
                }
            }
            "mcp.status.changed" -> refreshMcps()
            "skill.updated", "command.updated" -> refreshSkillsAndCommands()
        }
    }

    private fun scheduleMessageRefresh(sessionId: String) {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            delay(180)
            loadMessages(sessionId)
        }
    }

    private fun refreshSessionsOnly() {
        viewModelScope.launch {
            val sessions = runCatching { api.listSessions() }.getOrNull() ?: return@launch
            _state.update { st ->
                val cur = st.currentSession?.let { c -> sessions.find { it.id == c.id } } ?: st.currentSession
                st.copy(sessions = sessions, currentSession = cur)
            }
        }
    }

    // ── Session Operations ───────────────────────────────────────────────────

    fun selectSession(session: SessionInfo) {
        _state.update {
            it.copy(
                currentSession = session,
                screen = AppScreen.CHAT,
                streamingText = "",
                streamingReasoning = "",
            )
        }
        viewModelScope.launch { loadMessages(session.id) }
    }

    fun createNewSession(title: String? = null) {
        viewModelScope.launch {
            runCatching {
                api.createSession(
                    title = title,
                    directory = _state.value.settings.workingDirectory,
                )
            }.onSuccess { created ->
                _state.update {
                    it.copy(
                        sessions = listOf(created) + it.sessions,
                        currentSession = created,
                        messages = emptyList(),
                        streamingText = "",
                        streamingReasoning = "",
                        screen = AppScreen.CHAT,
                    )
                }
            }.onFailure { e ->
                _state.update { it.copy(errorMessage = "Create session failed: ${e.message}") }
            }
        }
    }

    fun renameSession(sessionId: String, newTitle: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch {
            runCatching { api.renameSession(sessionId, newTitle.trim()) }
                .onSuccess { refreshSessionsOnly() }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            runCatching { api.deleteSession(sessionId) }
                .onSuccess {
                    _state.update { st ->
                        val next = st.sessions.filterNot { it.id == sessionId }
                        val cur = if (st.currentSession?.id == sessionId) next.firstOrNull() else st.currentSession
                        st.copy(sessions = next, currentSession = cur, messages = if (cur == null) emptyList() else st.messages)
                    }
                    _state.value.currentSession?.let { loadMessages(it.id) }
                }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
        }
    }

    fun forkCurrentSession() {
        val sid = _state.value.currentSession?.id ?: return
        viewModelScope.launch {
            runCatching { api.forkSession(sid) }
                .onSuccess { forked ->
                    _state.update {
                        it.copy(
                            sessions = listOf(forked) + it.sessions,
                            currentSession = forked,
                            toastMessage = "Session forked",
                        )
                    }
                    loadMessages(forked.id)
                }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
        }
    }

    fun interruptCurrentSession() {
        val sid = _state.value.currentSession?.id ?: return
        viewModelScope.launch {
            runCatching { api.interruptSession(sid) }
                .onSuccess { _state.update { it.copy(toastMessage = "Interrupted") } }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
        }
    }

    fun openSessionDiff() {
        val sid = _state.value.currentSession?.id ?: return
        viewModelScope.launch {
            val diffs = runCatching { api.getSessionDiff(sid) }.getOrDefault(emptyList())
            _state.update { it.copy(sessionDiffs = diffs, showDiffSheet = true) }
        }
    }

    private suspend fun loadMessages(sessionId: String) {
        val msgs = runCatching { api.getSessionMessages(sessionId) }.getOrDefault(emptyList())
        if (_state.value.currentSession?.id == sessionId) {
            _state.update { it.copy(messages = msgs) }
        }
    }

    // ── Sending Prompts & / Slash Commands ───────────────────────────────────

    fun submitInput(rawInput: String) {
        val text = rawInput.trim()
        if (text.isEmpty()) return

        if (text.startsWith("/")) {
            handleSlashCommand(text)
            return
        }

        viewModelScope.launch {
            val session = ensureActiveSession() ?: return@launch
            _state.update { it.copy(isSending = true) }
            // Optimistic user bubble
            val optimistic = ChatMessage(
                id = "local_${System.currentTimeMillis()}",
                type = "user",
                createdMs = System.currentTimeMillis(),
                text = text,
            )
            _state.update { it.copy(messages = it.messages + optimistic) }
            runCatching { api.sendPrompt(session.id, text) }
                .onSuccess {
                    _state.update { it.copy(isSending = false, activeSessionIds = it.activeSessionIds + session.id) }
                }
                .onFailure { e ->
                    _state.update { it.copy(isSending = false, errorMessage = "Send failed: ${e.message}") }
                }
        }
    }

    private fun handleSlashCommand(input: String) {
        val parts = input.removePrefix("/").trim().split(Regex("\\s+"), limit = 2)
        val cmd = parts[0].lowercase()
        val arg = parts.getOrNull(1)?.trim().orEmpty()

        when (cmd) {
            "new" -> createNewSession(arg.ifBlank { null })
            "models", "model" -> toggleModelPicker(true)
            "agents", "agent" -> toggleAgentPicker(true)
            "mcp", "mcps" -> navigate(AppScreen.MCPS)
            "skills" -> navigate(AppScreen.SKILLS)
            "settings", "config" -> navigate(AppScreen.SETTINGS)
            "diff" -> openSessionDiff()
            "abort", "stop" -> interruptCurrentSession()
            "fork" -> forkCurrentSession()
            "compact" -> {
                val sid = _state.value.currentSession?.id ?: return
                viewModelScope.launch {
                    runCatching { api.compactSession(sid) }
                        .onSuccess { _state.update { it.copy(toastMessage = "Compacting session...") } }
                        .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
                }
            }
            "reload" -> reloadServer()
            "shell", "sh" -> {
                if (arg.isBlank()) {
                    _state.update { it.copy(toastMessage = "Usage: /shell <command>") }
                    return
                }
                viewModelScope.launch {
                    val session = ensureActiveSession() ?: return@launch
                    runCatching { api.runShell(session.id, arg) }
                        .onSuccess { _state.update { it.copy(toastMessage = "Running: $arg") } }
                        .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
                }
            }
            "skill" -> {
                if (arg.isBlank()) {
                    navigate(AppScreen.SKILLS)
                    return
                }
                val match = _state.value.skills.find {
                    it.name.equals(arg, ignoreCase = true) || it.id.equals(arg, ignoreCase = true)
                }
                if (match != null) {
                    activateSkill(match)
                } else {
                    _state.update { it.copy(errorMessage = "Skill not found: $arg") }
                }
            }
            "help" -> {
                val helpText = _state.value.allSlashCommands.joinToString("\n") {
                    "/${it.name} — ${it.description ?: "Server command"}"
                }
                val sysMsg = ChatMessage(
                    id = "help_${System.currentTimeMillis()}",
                    type = "assistant",
                    parts = listOf(ChatPart.Text("**Available Commands**\n\n```\n$helpText\n```")),
                )
                _state.update { it.copy(messages = it.messages + sysMsg) }
            }
            else -> {
                // Dispatch directly to OpenCode v2 POST /api/session/{id}/command
                viewModelScope.launch {
                    val session = ensureActiveSession() ?: return@launch
                    runCatching { api.runCommand(session.id, cmd, arg) }
                        .onSuccess {
                            _state.update {
                                it.copy(
                                    toastMessage = "Executed /$cmd",
                                    activeSessionIds = it.activeSessionIds + session.id,
                                )
                            }
                        }
                        .onFailure { e ->
                            _state.update { it.copy(errorMessage = "Command /$cmd failed: ${e.message}") }
                        }
                }
            }
        }
    }

    private suspend fun ensureActiveSession(): SessionInfo? {
        _state.value.currentSession?.let { return it }
        return runCatching {
            api.createSession(directory = _state.value.settings.workingDirectory)
        }.onSuccess { created ->
            _state.update { it.copy(sessions = listOf(created) + it.sessions, currentSession = created) }
        }.onFailure { e ->
            _state.update { it.copy(errorMessage = "Could not create session: ${e.message}") }
        }.getOrNull()
    }

    // ── Agents, Models, Skills, MCPs, Permissions, Settings ──────────────────

    fun selectAgent(agent: AgentInfo) {
        toggleAgentPicker(false)
        viewModelScope.launch {
            val session = ensureActiveSession() ?: return@launch
            runCatching { api.switchAgent(session.id, agent.id) }
                .onSuccess {
                    _state.update { it.copy(toastMessage = "Agent -> ${agent.name}") }
                    refreshSessionsOnly()
                }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
        }
    }

    fun selectModel(model: ModelInfo) {
        toggleModelPicker(false)
        viewModelScope.launch {
            val session = ensureActiveSession() ?: return@launch
            val ref = ModelRef(id = model.modelID ?: model.id, providerID = model.providerID)
            runCatching { api.switchModel(session.id, ref) }
                .onSuccess {
                    _state.update { it.copy(toastMessage = "Model -> ${model.name.ifBlank { model.id }}") }
                    refreshSessionsOnly()
                }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
        }
    }

    fun activateSkill(skill: SkillInfo) {
        viewModelScope.launch {
            val session = ensureActiveSession() ?: return@launch
            runCatching { api.activateSkill(session.id, skill.id) }
                .onSuccess {
                    _state.update {
                        it.copy(
                            screen = AppScreen.CHAT,
                            toastMessage = "Activated skill: ${skill.name}",
                        )
                    }
                    loadMessages(session.id)
                }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
        }
    }

    fun replyPermission(req: PermissionRequest, decision: String) {
        viewModelScope.launch {
            runCatching { api.replyPermission(req.sessionID, req.id, decision) }
                .onSuccess {
                    _state.update { st ->
                        st.copy(pendingPermissions = st.pendingPermissions.filterNot { it.id == req.id })
                    }
                }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
        }
    }

    fun refreshMcps() {
        viewModelScope.launch {
            val dir = _state.value.settings.workingDirectory
            val list = runCatching { api.listMcpServers(dir) }.getOrDefault(emptyList())
            _state.update { it.copy(mcpServers = list) }
        }
    }

    fun toggleMcp(server: McpServerInfo) {
        viewModelScope.launch {
            val dir = _state.value.settings.workingDirectory
            val isConnected = server.status.status == "connected"
            runCatching {
                if (isConnected) api.disconnectMcp(server.name, dir)
                else api.connectMcp(server.name, dir)
            }.onSuccess {
                _state.update { it.copy(toastMessage = if (isConnected) "Disconnected ${server.name}" else "Connecting ${server.name}...") }
                delay(400)
                refreshMcps()
            }.onFailure { e ->
                _state.update { it.copy(errorMessage = "MCP error: ${e.message}") }
            }
        }
    }

    fun addMcp(name: String, isRemote: Boolean, target: String) {
        viewModelScope.launch {
            val dir = _state.value.settings.workingDirectory
            runCatching {
                if (isRemote) {
                    api.addRemoteMcp(name.trim(), target.trim(), dir)
                } else {
                    val cmd = target.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                    api.addLocalMcp(name.trim(), cmd, dir)
                }
            }.onSuccess {
                _state.update { it.copy(toastMessage = "Added MCP: $name") }
                refreshMcps()
            }.onFailure { e ->
                _state.update { it.copy(errorMessage = "Add MCP failed: ${e.message}") }
            }
        }
    }

    fun removeMcp(name: String) {
        viewModelScope.launch {
            val dir = _state.value.settings.workingDirectory
            runCatching { api.removeMcp(name, dir) }
                .onSuccess {
                    _state.update { it.copy(toastMessage = "Removed MCP: $name") }
                    refreshMcps()
                }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
        }
    }

    fun refreshSkillsAndCommands() {
        viewModelScope.launch {
            val dir = _state.value.settings.workingDirectory
            val skills = runCatching { api.listSkills(dir) }.getOrDefault(emptyList())
            val cmds = runCatching { api.listCommands(dir) }.getOrDefault(emptyList())
            _state.update { it.copy(skills = skills, serverCommands = cmds) }
        }
    }

    fun refreshConfig() {
        viewModelScope.launch {
            val raw = runCatching { api.getConfigRaw(_state.value.settings.workingDirectory) }
                .getOrDefault("Unable to load config (server offline)")
            _state.update { it.copy(rawConfigJson = raw) }
        }
    }

    fun reloadServer() {
        viewModelScope.launch {
            runCatching { api.reloadServer() }
                .onSuccess {
                    _state.update { it.copy(toastMessage = "Server configuration reloaded") }
                    refreshAllMetadata()
                }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
        }
    }

    fun saveSettings(url: String, port: Int, password: String, workDir: String) {
        viewModelScope.launch {
            prefs.updateServer(url, port, password, workDir)
            api.baseUrl = url.trim().trimEnd('/')
            api.password = password.trim()
            _state.update { it.copy(toastMessage = "Settings saved") }
            connectAndLoad(autoStartIfDown = false)
        }
    }

    fun setAutoStart(enabled: Boolean) = viewModelScope.launch { prefs.setAutoStart(enabled) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { prefs.setDynamicColor(enabled) }
    fun setShowReasoning(enabled: Boolean) = viewModelScope.launch { prefs.setShowReasoning(enabled) }
    fun regeneratePassword() = viewModelScope.launch {
        prefs.regeneratePassword()
        _state.update { it.copy(toastMessage = "New password generated — restart server to apply") }
    }
}

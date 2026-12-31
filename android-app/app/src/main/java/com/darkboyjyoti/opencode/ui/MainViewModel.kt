package com.darkboyjyoti.opencode.ui

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Base64
import com.darkboyjyoti.opencode.ui.screens.ChatBookmark
import com.darkboyjyoti.opencode.ui.screens.SessionRestoreTarget
import com.darkboyjyoti.opencode.ui.screens.shouldRestoreSavedSession
import com.darkboyjyoti.opencode.data.stageAttachment
import com.darkboyjyoti.opencode.data.selectedFiles
import android.webkit.MimeTypeMap
import android.os.StatFs
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.FileOutputStream
import java.io.FileInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.darkboyjyoti.opencode.data.AgentInfo
import com.darkboyjyoti.opencode.data.AppPrefs
import com.darkboyjyoti.opencode.data.ChatMessage
import com.darkboyjyoti.opencode.data.ChatPart
import com.darkboyjyoti.opencode.data.ColorTheme
import com.darkboyjyoti.opencode.data.CommandInfo
import com.darkboyjyoti.opencode.data.FeedbackManager
import com.darkboyjyoti.opencode.data.FileDiffInfo
import com.darkboyjyoti.opencode.data.FsEntry
import com.darkboyjyoti.opencode.data.IntegrationInfo
import com.darkboyjyoti.opencode.data.IntegrationMethodInfo
import com.darkboyjyoti.opencode.data.McpResourceInfo
import com.darkboyjyoti.opencode.data.McpServerInfo
import com.darkboyjyoti.opencode.data.ModelInfo
import com.darkboyjyoti.opencode.data.ModelRef
import com.darkboyjyoti.opencode.data.OAuthAttemptState
import com.darkboyjyoti.opencode.data.OpenCodeApi
import com.darkboyjyoti.opencode.data.PendingForm
import com.darkboyjyoti.opencode.data.PermissionRequest
import com.darkboyjyoti.opencode.data.PromptAttachment
import com.darkboyjyoti.opencode.data.ProviderInfo
import com.darkboyjyoti.opencode.data.ProjectInfo
import com.darkboyjyoti.opencode.data.PtyInfo
import com.darkboyjyoti.opencode.data.SavedPermissionInfo
import com.darkboyjyoti.opencode.data.ServerEvent
import com.darkboyjyoti.opencode.data.ServerInfo
import com.darkboyjyoti.opencode.data.SessionInfo
import com.darkboyjyoti.opencode.data.SkillInfo
import com.darkboyjyoti.opencode.data.TermuxBridge
import com.darkboyjyoti.opencode.data.TermuxCheckResult
import com.darkboyjyoti.opencode.data.ThemeMode
import com.darkboyjyoti.opencode.data.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

enum class AppScreen { CHAT, MCPS, SKILLS, TERMINAL, SETTINGS, CONNECT, SESSIONS, FOLDERS, DIFF, EDITOR }
enum class ConnectionState { DISCONNECTED, CONNECTING, CONNECTED }

enum class AppUpdatePhase {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    ERROR,
}

@Immutable
data class AppUpdateUiState(
    val phase: AppUpdatePhase = AppUpdatePhase.IDLE,
    val showModal: Boolean = false,
    val updateInfo: com.darkboyjyoti.opencode.data.AppUpdateInfo? = null,
    val downloadPercent: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val downloadedApkPath: String? = null,
    val errorMessage: String? = null,
    val needsInstallPermission: Boolean = false,
    val lastCheckedAtMs: Long = 0L,
)
enum class SetupStep {
    NONE,
    CHOOSE_MODE,
    REMOTE_SETUP,
    TERMUX_PERMISSION,
    TERMUX_CHECKING,
    TERMUX_EXTERNAL_APPS,
    TERMUX_INSTALL,
    TERMUX_PASSWORD,
}

@Immutable
data class BtwModalState(
    val visible: Boolean = false,
    val question: String = "",
    val answer: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
)

@Immutable
data class EditorFileState(
    val path: String = "",
    val fileName: String = "",
    val content: String = "",
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val error: String? = null,
    val version: Int = 0,
)

data class ExternalFileIntent(
    val file: File,
    val mimeType: String,
    val chooser: Boolean = false,
    val share: Boolean = false,
)

@Immutable
data class PluginEntry(
    val id: String,
    val name: String,
    val version: String = "",
    val source: String = "",
    val enabled: Boolean = true,
    val isBuiltin: Boolean = false,
    val hasUpdate: Boolean = false,
    val latestVersion: String = "",
) {
    val isLocal: Boolean
        get() = source.trimStart().startsWith("local", ignoreCase = true) ||
            source.contains("/.config/opencode/", ignoreCase = true) ||
            source.contains("file://", ignoreCase = true)

    val updateTarget: String
        get() = source.trim().takeIf {
            it.isNotBlank() && !isLocal && it != "config" && it != "disabled in config"
        } ?: id
}

@Immutable
data class FsEntryMeta(
    val sizeBytes: Long = 0L,
    val modifiedEpochSec: Long = 0L,
)

data class AppUiState(
    val screen: AppScreen = AppScreen.CHAT,
    val previousScreen: AppScreen = AppScreen.CHAT,
    val screenBackStack: List<AppScreen> = emptyList(),
    val connection: ConnectionState = ConnectionState.CONNECTING,
    val serverInfo: ServerInfo? = null,
    val settings: UserSettings = UserSettings(),
    val termuxInstalled: Boolean = false,
    val hasTermuxPermission: Boolean = false,
    val isStartingServer: Boolean = false,
    val isLoadingAgents: Boolean = false,
    val appUpdate: AppUpdateUiState = AppUpdateUiState(),
    val sessions: List<SessionInfo> = emptyList(),
    val activeSessionIds: Set<String> = emptySet(),
    val currentSession: SessionInfo? = null,
    val messages: List<ChatMessage> = emptyList(),
    val isLoadingMessages: Boolean = false,
    val hasMoreMessages: Boolean = false,
    val isLoadingOlderMessages: Boolean = false,
    val olderPageFailed: Boolean = false,
    val isLoadingFullHistory: Boolean = false,
    val fullHistoryLoadFailed: Boolean = false,
    val streamingText: String = "",
    val streamingReasoning: String = "",
    val pendingAttachments: List<PromptAttachment> = emptyList(),
    val attachmentProgress: String? = null,
    val isSending: Boolean = false,
    val agents: List<AgentInfo> = emptyList(),
    val models: List<ModelInfo> = emptyList(),
    val defaultModel: ModelInfo? = null,
    val defaultModelId: String? = null,
    val providers: List<ProviderInfo> = emptyList(),
    val integrations: List<IntegrationInfo> = emptyList(),
    val oauthAttempt: OAuthAttemptState? = null,
    val savedPermissions: List<SavedPermissionInfo> = emptyList(),
    val mcpServers: List<McpServerInfo> = emptyList(),
    val mcpResources: List<McpResourceInfo> = emptyList(),
    val serverCommands: List<CommandInfo> = emptyList(),
    val skills: List<SkillInfo> = emptyList(),
    val pendingPermissions: List<PermissionRequest> = emptyList(),
    val pendingForms: List<PendingForm> = emptyList(),
    val sessionDiffs: List<FileDiffInfo> = emptyList(),
    val vcsDiffs: List<FileDiffInfo> = emptyList(),
    val isLoadingDiffs: Boolean = false,
    val showDiffSheet: Boolean = false,
    val showModelPicker: Boolean = false,
    val showAgentPicker: Boolean = false,
    val showVariantPicker: Boolean = false,
    val showFolderPicker: Boolean = false,
    val showChatFilesModal: Boolean = false,
    val openingFilePath: String? = null,
    val openingFileProgress: String? = null,
    val openingFileFraction: Float? = null,
    val folderEntryMeta: Map<String, FsEntryMeta> = emptyMap(),
    val isRefreshingFolder: Boolean = false,
    val editorFile: EditorFileState = EditorFileState(),
    val showPluginsSheet: Boolean = false,
    val plugins: List<PluginEntry> = emptyList(),
    val isLoadingPlugins: Boolean = false,
    val pluginActionBusy: Boolean = false,
    val pluginStatusMessage: String? = null,
    val showUndoPicker: Boolean = false,
    val stagedRevertMessageId: String? = null,
    val projects: List<ProjectInfo> = emptyList(),
    val activeWorkingDir: String = "",
    val folderBrowsePath: String = "",
    val folderBrowseEntries: List<FsEntry> = emptyList(),
    val pendingUpload: PendingUpload? = null,
    val uploadProgress: UploadProgress? = null,
    val isRefreshingMcps: Boolean = false,
    val isRefreshingSkills: Boolean = false,
    val isRefreshingSettings: Boolean = false,
    val ptySessions: List<PtyInfo> = emptyList(),
    val activePtyId: String? = null,
    val ptyOutputs: Map<String, String> = emptyMap(),
    val setupStep: SetupStep = SetupStep.NONE,
    val openedChatFromAllSessions: Boolean = false,
    val pendingComposerInsert: String? = null,
    val btwModal: BtwModalState = BtwModalState(),
    val draftsLoadedVersion: Int = 0,
    val rawConfigJson: String = "",
    val serverStatuses: Map<String, ConnectionState> = emptyMap(),
    val passwordPromptServer: com.darkboyjyoti.opencode.data.ServerProfile? = null,
    val passwordPromptError: String? = null,
    val connectionErrorDialog: Pair<String, String>? = null,
    val standaloneEnv: com.darkboyjyoti.opencode.data.StandaloneEnvStatus = com.darkboyjyoti.opencode.data.StandaloneEnvStatus(),
    val standaloneEngineRunning: Boolean = false,
    val standaloneEngineLog: String = "",
    val standaloneBusy: Boolean = false,
    val standaloneStepText: String = "",
    val standaloneProgress: Float = 0f,
    val standaloneLogs: List<String> = emptyList(),
    val latestStandaloneOpenCodeVersion: String = "",
    val hasStandaloneOpenCodeUpgrade: Boolean = false,
    val isCheckingStandaloneUpdate: Boolean = false,
    val toastMessage: String? = null,
    val errorMessage: String? = null,
) {
    val isCurrentSessionBusy: Boolean
        get() = isSending || (currentSession != null && (currentSession.id in activeSessionIds || streamingText.isNotEmpty() || streamingReasoning.isNotEmpty()))

    val isBlankChat: Boolean
        get() = currentSession == null || (messages.isEmpty() && streamingText.isEmpty() && streamingReasoning.isEmpty() && !isSending)

    val activeModelInfo: ModelInfo?
        get() {
            fun findInModels(rawId: String?, rawProvider: String? = null): ModelInfo? {
                val id = rawId?.takeIf { it.isNotBlank() && !it.equals("default", true) } ?: return null
                val provider = rawProvider?.takeIf { it.isNotBlank() }
                return models.find { it.id == id && (provider == null || it.providerID == provider) }
                    ?: models.find { it.id == id }
                    ?: models.find { it.modelID == id && (provider == null || it.providerID == provider) }
                    ?: models.find { it.modelID == id }
            }
            findInModels(currentSession?.model?.id, currentSession?.model?.providerID)?.let { return it }
            val fromLastMsg = messages.lastOrNull { it.type == "assistant" && !it.modelId.isNullOrBlank() }?.modelId
            findInModels(fromLastMsg)?.let { return it }
            if (defaultModel != null) {
                findInModels(defaultModel.id, defaultModel.providerID)?.let { return it }
                return defaultModel
            }
            findInModels(defaultModelId)?.let { return it }
            val activeAgentId = currentSession?.agent ?: "build"
            val fromAgent = agents.find { it.id == activeAgentId }?.model
            findInModels(fromAgent?.id, fromAgent?.providerID)?.let { return it }
            return models.firstOrNull()
        }

    val resolvedModelLabel: String
        get() {
            activeModelInfo?.let { return it.name.ifBlank { it.id } }
            currentSession?.model?.id?.takeIf { it.isNotBlank() && !it.equals("default", true) }?.let { return it }
            defaultModelId?.takeIf { it.isNotBlank() }?.let { return it }
            return "Model"
        }

    val activeContextLimit: Int
        get() = activeModelInfo?.contextLimit?.takeIf { it > 0 } ?: 200_000

    val activeModelVariants: List<String>
        get() = activeModelInfo?.variants.orEmpty()

    val activeVariantLabel: String
        get() = currentSession?.model?.variant
            ?.takeIf { it.isNotBlank() && !it.equals("default", true) }
            ?.replaceFirstChar { it.uppercase() }
            ?: "Default"

    val allSlashCommands: List<CommandInfo>
        get() {
            val builtIns = listOf(
                CommandInfo("new", "Start a brand new session", true),
                CommandInfo("btw", "Ask a quick side question in a modal (no chat history)", true),
                CommandInfo("undo", "Choose a message to undo & revert file changes", true),
                CommandInfo("redo", "Restore the last undone / staged revert", true),
                CommandInfo("connect", "Connect AI providers (OAuth / API key)", true),
                CommandInfo("models", "Open the model picker", true),
                CommandInfo("agents", "Switch active agent (build/plan/...)", true),
                CommandInfo("compact", "Summarize & compact session context", true),
                CommandInfo("abort", "Stop the running agent immediately", true),
                CommandInfo("fork", "Fork current session into a child branch", true),
                CommandInfo("diff", "View file diffs changed in this session", true),
                CommandInfo("files", "Browse & manage files in current directory", true),
                CommandInfo("shell", "Run a shell command: /shell <cmd>", true),
                CommandInfo("mcp", "Open MCP servers manager", true),
                CommandInfo("skills", "Open Skills browser", true),
                CommandInfo("plugin", "Manage OpenCode plugins", true),
                CommandInfo("settings", "Open Settings & OpenCode config", true),
                CommandInfo("reload", "Reload OpenCode server configuration", true),
                CommandInfo("help", "Show all available / commands", true),
            )
            val existing = builtIns.map { it.name }.toSet()
            return builtIns + serverCommands.filter { it.name !in existing }
        }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = AppPrefs(application)
    private val attachmentDir = File(application.noBackupFilesDir, "prompt-files")
    private val api = OpenCodeApi(attachmentDir)
    val feedback = FeedbackManager(application)

    private val _state = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = _state.asStateFlow()
    internal val shellActivity = ShellActivity(api, { _state.value }) { scheduleMessageRefresh(it) }

    internal fun stopBackgroundShell(sessionId: String, shell: com.darkboyjyoti.opencode.data.BackgroundShell) {
        viewModelScope.launch {
            try {
                shellActivity.stop(sessionId, shell)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (_state.value.currentSession?.id == sessionId) showToast("Could not stop background task")
            }
        }
    }

    private val _externalOpenEvents = MutableSharedFlow<ExternalFileIntent>(extraBufferCapacity = 4)
    val externalOpenEvents: SharedFlow<ExternalFileIntent> = _externalOpenEvents.asSharedFlow()

    // Dedicated high-frequency SSE token flow (collected locally inside ChatScreen so MainActivity/Drawer NEVER recompose per token!)
    private val _liveStream = MutableStateFlow("" to "")
    val liveStream: StateFlow<Pair<String, String>> = _liveStream.asStateFlow()

    // Dedicated live PTY chunk & clear event streams (prevents mid-ANSI slicing & emulator resets during TUI sessions like opencode CLI)
    private val _ptyLiveChunks = MutableSharedFlow<Triple<String, Long, String>>(replay = 0, extraBufferCapacity = 512)
    val ptyLiveChunks: SharedFlow<Triple<String, Long, String>> = _ptyLiveChunks.asSharedFlow()

    private val _ptyClearEvents = MutableSharedFlow<String>(replay = 0, extraBufferCapacity = 16)
    val ptyClearEvents: SharedFlow<String> = _ptyClearEvents.asSharedFlow()

    private val ptyChunkSeq = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicLong>()
    fun getPtyChunkSeq(ptyId: String): Long = ptyChunkSeq[ptyId]?.get() ?: 0L

    private var sseJob: Job? = null
    private var connectJob: Job? = null
    private var refreshJob: Job? = null
    private var coldStartMetadataRetryJob: Job? = null
    private var loadMessagesJob: Job? = null
    private var loadOlderMessagesJob: Job? = null
    private var fallbackPollJob: Job? = null
    @Volatile private var currentMessagesNextCursor: String? = null
    private val sessionMessagesCache = object : LinkedHashMap<String, Pair<List<ChatMessage>, String?>>(12, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<List<ChatMessage>, String?>>?): Boolean = size > 10
    }
    private var oauthPollJob: Job? = null
    private var btwJob: Job? = null
    private val ptySockets = mutableMapOf<String, okhttp3.WebSocket>()
    @Volatile private var prefsLoaded: Boolean = false
    private val prefsReady = kotlinx.coroutines.CompletableDeferred<Unit>()
    @Volatile private var lastSseEventMs: Long = 0L
    @Volatile private var lastBackgroundMs: Long = 0L
    @Volatile private var lastResumeSyncMs: Long = 0L

    // Per-session prompt & attachment draft persistence (Gemini/OpenCode Workbench style)
    private val draftJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
    private val draftsFile = java.io.File(application.filesDir, "prompt_drafts.json")
    private val draftsLock = Any()
    private val promptDrafts = LinkedHashMap<String, com.darkboyjyoti.opencode.data.PromptDraft>()
    private var saveDraftsJob: Job? = null

    private val scrollPositionsLock = Any()
    private val savedScrollPositions = LinkedHashMap<String, ChatBookmark>()

    private val _userSubmitNonce = MutableStateFlow(0)
    val userSubmitNonce: StateFlow<Int> = _userSubmitNonce.asStateFlow()

    private val _newChatFocusNonce = MutableStateFlow(0)
    val newChatFocusNonce: StateFlow<Int> = _newChatFocusNonce.asStateFlow()

    internal fun saveSessionScrollPosition(sessionId: String, position: ChatBookmark) {
        if (sessionId.isBlank()) return
        synchronized(scrollPositionsLock) {
            savedScrollPositions.remove(sessionId)
            savedScrollPositions[sessionId] = position
            while (savedScrollPositions.size > 40) {
                val oldest = savedScrollPositions.keys.firstOrNull() ?: break
                savedScrollPositions.remove(oldest)
            }
        }
    }

    internal fun sessionScrollPosition(sessionId: String): ChatBookmark? =
        synchronized(scrollPositionsLock) { savedScrollPositions[sessionId] }

    fun activeDraftKey(sessionId: String? = _state.value.currentSession?.id): String =
        draftOwner(_state.value.settings.activeServerId, sessionId)

    fun draftOwner(server: String, sessionId: String?): String =
        "$server:${sessionId ?: "__new_chat__"}"

    fun getDraftText(key: String): String =
        synchronized(draftsLock) { promptDrafts[key]?.text.orEmpty() }

    private fun getDraftAttachments(key: String): List<PromptAttachment> =
        synchronized(draftsLock) { promptDrafts[key]?.attachments.orEmpty() }

    fun updateDraftText(key: String, text: String) {
        val changed = synchronized(draftsLock) {
            val prev = promptDrafts[key]
            if ((prev?.text.orEmpty()) == text) return@synchronized false
            val nextAtts = prev?.attachments.orEmpty()
            if (text.isEmpty() && nextAtts.isEmpty()) {
                promptDrafts.remove(key)
            } else {
                promptDrafts.remove(key)
                promptDrafts[key] = com.darkboyjyoti.opencode.data.PromptDraft(text = text, attachments = nextAtts)
                while (promptDrafts.size > 30) {
                    val oldest = promptDrafts.keys.firstOrNull() ?: break
                    promptDrafts.remove(oldest)
                }
            }
            true
        }
        if (changed) schedulePersistDrafts()
    }

    private fun updateDraftAttachments(key: String, attachments: List<PromptAttachment>) {
        synchronized(draftsLock) {
            val prevText = promptDrafts[key]?.text.orEmpty()
            if (prevText.isEmpty() && attachments.isEmpty()) {
                promptDrafts.remove(key)
            } else {
                promptDrafts.remove(key)
                promptDrafts[key] = com.darkboyjyoti.opencode.data.PromptDraft(text = prevText, attachments = attachments)
                while (promptDrafts.size > 30) {
                    val oldest = promptDrafts.keys.firstOrNull() ?: break
                    promptDrafts.remove(oldest)
                }
            }
        }
        schedulePersistDrafts()
    }

    private fun migrateDraft(fromKey: String, toKey: String) {
        if (fromKey == toKey) return
        val moved = synchronized(draftsLock) {
            val src = promptDrafts.remove(fromKey) ?: return@synchronized false
            if (!promptDrafts.containsKey(toKey) && (src.text.isNotEmpty() || src.attachments.isNotEmpty())) {
                promptDrafts[toKey] = src
            }
            true
        }
        if (moved) schedulePersistDrafts()
    }

    private fun schedulePersistDrafts() {
        saveDraftsJob?.cancel()
        saveDraftsJob = viewModelScope.launch(Dispatchers.IO) {
            delay(220)
            runCatching {
                val snapshot = synchronized(draftsLock) { promptDrafts.toMap() }
                val encoded = draftJson.encodeToString(
                    kotlinx.serialization.builtins.MapSerializer(
                        kotlinx.serialization.serializer<String>(),
                        com.darkboyjyoti.opencode.data.PromptDraft.serializer(),
                    ),
                    snapshot,
                )
                synchronized(draftsFile) {
                    coroutineContext.ensureActive()
                    val atomic = android.util.AtomicFile(draftsFile)
                    val stream = atomic.startWrite()
                    try {
                        stream.write(encoded.toByteArray())
                        atomic.finishWrite(stream)
                    } catch (e: Exception) {
                        atomic.failWrite(stream)
                        throw e
                    }
                }
            }
        }
    }

    // Only collect on startup, before imports or sends can hold references.
    private fun cleanupAttachments(retained: Set<String>) {
        attachmentDir.listFiles()?.forEach { file ->
            if (file.name !in retained && file.isFile) file.delete()
        }
    }

    private suspend fun loadDraftsFromDisk(singleServer: String?) {
        withContext(Dispatchers.IO) {
            runCatching {
                if (!draftsFile.exists() && !File(draftsFile.path + ".bak").exists()) {
                    cleanupAttachments(emptySet())
                    return@runCatching
                }
                val raw = android.util.AtomicFile(draftsFile).openRead().bufferedReader().use { it.readText() }
                if (raw.isBlank()) return@runCatching
                val decoded = draftJson.decodeFromString(
                    kotlinx.serialization.builtins.MapSerializer(
                        kotlinx.serialization.serializer<String>(),
                        com.darkboyjyoti.opencode.data.PromptDraft.serializer(),
                    ),
                    raw,
                )
                synchronized(draftsLock) {
                    decoded.forEach { (k, v) ->
                        // Never assign unscoped legacy drafts to an arbitrary server.
                        val key = when {
                            ':' in k -> k
                            singleServer != null -> draftOwner(singleServer, k)
                            else -> "unassigned:$k"
                        }
                        if (!promptDrafts.containsKey(key)) {
                            promptDrafts[key] = v
                        }
                    }
                }
                cleanupAttachments(decoded.values.flatMap { it.attachments }.mapNotNull { it.blobKey }.toSet())
            }
        }
    }

    private fun effectiveDir(): String =
        _state.value.activeWorkingDir.ifBlank { _state.value.settings.workingDirectory }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            // Delayed low-priority cleanup so cold startup and first-frame render stay 100% instant
            delay(3_000L)
            runCatching {
                val cfg = prefs.settingsFlow.first()
                if (cfg.cleanPreviewCacheOnStartup && cfg.previewCacheMaxAgeMinutes > 0) {
                    cleanStalePreviewCache(cfg.previewCacheMaxAgeMinutes)
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            delay(2_200L)
            runCatching {
                com.darkboyjyoti.opencode.data.AppUpdateManager.cleanOldUpdateApks(getApplication())
                checkForAppUpdate(manual = false)
            }
        }
        viewModelScope.launch {
            var s = prefs.settingsFlow.first()
            // Preserve the saved server when restoring after background process death; otherwise use Default Server.
            val restoreServerId = pendingSessionRestore?.serverId
            val targetServerId = if (restoreServerId != null && s.servers.any { it.id == restoreServerId }) {
                restoreServerId
            } else {
                s.defaultServerId
            }
            if (targetServerId != s.activeServerId && s.servers.any { it.id == targetServerId }) {
                prefs.setActiveServer(targetServerId)
                s = prefs.settingsFlow.first()
            }
            if (restoreServerId != null && restoreServerId != s.activeServerId) {
                pendingSessionRestore = null
            }
            loadDraftsFromDisk(s.servers.singleOrNull()?.id)
            api.baseUrl = s.serverUrl
            api.password = s.serverPassword
            val needsSetup = !s.onboardingCompleted
            _state.update {
                it.copy(
                    settings = s,
                    setupStep = if (needsSetup) SetupStep.CHOOSE_MODE else SetupStep.NONE,
                    currentSession = null,
                    messages = emptyList(),
                    pendingAttachments = getDraftAttachments(draftOwner(s.activeServerId, null)),
                    draftsLoadedVersion = it.draftsLoadedVersion + 1,
                )
            }
            prefsLoaded = true
            prefsReady.complete(Unit)
            refreshTermuxStatus()
            refreshStandaloneStatus()

            launch {
                com.darkboyjyoti.opencode.data.StandaloneEngineService.isRunning.collect { running ->
                    _state.update { it.copy(standaloneEngineRunning = running) }
                }
            }

            launch {
                com.darkboyjyoti.opencode.data.MemoryManager.init(getApplication())
                com.darkboyjyoti.opencode.data.SchedulerManager.init(getApplication())
                _state.map { st ->
                    st.currentSession?.let { s -> s.parentID?.takeIf { it.isNotBlank() } ?: s.id }
                }.distinctUntilChanged().collect { rootSid ->
                    com.darkboyjyoti.opencode.data.AiPermissionManager.setActiveSessionId(rootSid)
                    com.darkboyjyoti.opencode.data.MemoryManager.setActiveSessionId(rootSid)
                }
            }
            launch {
                while (true) {
                    runCatching {
                        val activeApi = if (_state.value.connection == ConnectionState.CONNECTED) api else null
                        com.darkboyjyoti.opencode.data.SchedulerManager.tick(getApplication(), activeApi)
                    }
                    delay(15_000L)
                }
            }
            launch {
                com.darkboyjyoti.opencode.data.StandaloneEngineService.lastLog.collect { line ->
                    if (line.isNotBlank()) {
                        _state.update { it.copy(standaloneEngineLog = line) }
                    }
                }
            }

            launch {
                prefs.settingsFlow.collect { updated ->
                    api.baseUrl = updated.serverUrl
                    api.password = updated.serverPassword
                    _state.update { st ->
                        if (st.settings.activeServerId == updated.activeServerId) st.copy(settings = updated)
                        else st.copy(settings = updated, pendingAttachments = getDraftAttachments(draftOwner(updated.activeServerId, null)))
                    }
                }
            }

            if (!needsSetup) {
                val isTermux = s.activeServer?.isTermuxLocal == true
                if (isTermux) {
                    val env = withContext(Dispatchers.IO) { standaloneRuntime.inspectStatus() }
                    _state.update { it.copy(standaloneEnv = env) }
                    if (env.isBootstrapped && env.isOpenCodeInstalled) {
                        connectAndLoad(autoStartIfDown = s.autoStartTermux, showErrors = false)
                    } else {
                        _state.update { it.copy(connection = ConnectionState.DISCONNECTED) }
                    }
                } else {
                    connectAndLoad(autoStartIfDown = false, showErrors = false)
                }
            } else {
                _state.update { it.copy(connection = ConnectionState.DISCONNECTED) }
            }
        }
    }

    fun setSetupStep(step: SetupStep) {
        _state.update { it.copy(setupStep = step) }
    }

    fun openSetupWizard() {
        refreshTermuxStatus()
        _state.update { it.copy(setupStep = SetupStep.CHOOSE_MODE, screen = AppScreen.CHAT) }
    }

    fun startTermuxWizard() {
        viewModelScope.launch {
            val env = withContext(Dispatchers.IO) { standaloneRuntime.inspectStatus() }
            val ready = env.isBootstrapped && env.isOpenCodeInstalled
            _state.update {
                it.copy(
                    standaloneEnv = env,
                    setupStep = if (ready) SetupStep.TERMUX_PASSWORD else SetupStep.TERMUX_INSTALL,
                )
            }
        }
    }

    fun onTermuxPermissionResult(granted: Boolean) {
        refreshTermuxStatus()
        if (_state.value.setupStep == SetupStep.TERMUX_PERMISSION) {
            if (granted) {
                checkTermuxOpenCodeInstalled()
            } else {
                _state.update { it.copy(errorMessage = "Termux RUN_COMMAND permission is required for local mode.") }
            }
        } else if (granted) {
            startTermuxServer()
        }
    }

    fun checkTermuxOpenCodeInstalled() {
        viewModelScope.launch {
            _state.update { it.copy(setupStep = SetupStep.TERMUX_CHECKING) }
            val result = TermuxBridge.checkOpenCodeInstalled(getApplication())
            when (result) {
                TermuxCheckResult.INSTALLED -> _state.update { it.copy(setupStep = SetupStep.TERMUX_PASSWORD) }
                TermuxCheckResult.NOT_INSTALLED -> _state.update { it.copy(setupStep = SetupStep.TERMUX_INSTALL) }
                TermuxCheckResult.EXTERNAL_APPS_DISABLED -> _state.update { it.copy(setupStep = SetupStep.TERMUX_EXTERNAL_APPS) }
            }
        }
    }

    fun launchTermuxInstallFromWizard() {
        val ctx = getApplication<Application>()
        TermuxBridge.installOrUpgradeOpenCode(ctx, reinstall = false)
            .onSuccess { _state.update { it.copy(toastMessage = "Installing OpenCode in Termux...") } }
            .onFailure { e -> _state.update { it.copy(errorMessage = "Termux launch failed: ${e.message}") } }
    }

    fun completeTermuxWizard(password: String) {
        val clean = password.trim()
        if (clean.isEmpty()) {
            _state.update { it.copy(errorMessage = "Password is required to run OpenCode in Termux.") }
            return
        }
        viewModelScope.launch {
            val existingLocal = _state.value.settings.servers.find { it.id == com.darkboyjyoti.opencode.data.LOCAL_TERMUX_SERVER_ID }
            val profile = (existingLocal ?: com.darkboyjyoti.opencode.data.ServerProfile(
                id = com.darkboyjyoti.opencode.data.LOCAL_TERMUX_SERVER_ID,
                name = "OpenCode (Built-in)",
                url = "http://127.0.0.1:4097",
                isTermuxLocal = true,
                isPinned = true,
            )).copy(password = clean)
            prefs.upsertServer(profile, makeActive = true, makeDefault = true)
            prefs.setAutoStart(true)
            api.baseUrl = profile.url
            api.password = clean
            _state.update { it.copy(setupStep = SetupStep.NONE) }
            startTermuxServer()
        }
    }

    fun completeRemoteWizard(rawName: String, rawUrl: String, password: String) {
        val cleanRaw = rawUrl.trim().trimEnd('/')
        if (cleanRaw.isEmpty()) {
            _state.update { it.copy(errorMessage = "Please enter a server URL") }
            return
        }
        val fullUrl = com.darkboyjyoti.opencode.data.normalizeServerUrl(cleanRaw)
        val cleanName = rawName.trim().ifBlank {
            runCatching { java.net.URI(fullUrl).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Remote Server"
        }
        val cleanPass = password.trim()
        viewModelScope.launch {
            val profile = com.darkboyjyoti.opencode.data.ServerProfile(
                id = "srv_${System.currentTimeMillis()}",
                name = cleanName,
                url = fullUrl,
                password = cleanPass,
                isTermuxLocal = false,
                isPinned = false,
            )
            prefs.upsertServer(profile, makeActive = true, makeDefault = true)
            api.baseUrl = fullUrl
            api.password = cleanPass
            _state.update { it.copy(setupStep = SetupStep.NONE) }
            connectAndLoad(autoStartIfDown = false, showErrors = true)
        }
    }

    fun setForeground(inForeground: Boolean) {
        feedback.isAppInForeground = inForeground
        if (!inForeground) {
            lastBackgroundMs = System.currentTimeMillis()
            return
        }
        if (prefsLoaded && _state.value.setupStep == SetupStep.NONE) {
            val now = System.currentTimeMillis()
            if (now - lastResumeSyncMs < 400L) return
            lastResumeSyncMs = now
            ensureStreamingAlive()
        }
    }

    private fun ensureStreamingAlive() {
        viewModelScope.launch {
            if (!prefsLoaded) return@launch
            val now = System.currentTimeMillis()
            val bgDuration = if (lastBackgroundMs > 0L) now - lastBackgroundMs else 0L
            lastBackgroundMs = 0L

            if (_state.value.connection == ConnectionState.CONNECTED) {
                val sseStale = sseJob?.isActive != true ||
                    bgDuration > 3000L ||
                    (lastSseEventMs > 0L && now - lastSseEventMs > 20_000L)
                if (sseStale) {
                    startSseLoop()
                }

                val active = runCatching { api.getActiveSessionIds() }.getOrNull()
                if (active != null) {
                    _state.update { it.copy(activeSessionIds = active) }
                } else {
                    val alive = runCatching { api.getServerInfo() }.getOrNull()
                    if (alive == null) {
                        handleServerDisconnected()
                        return@launch
                    }
                }
                refreshSessionsOnly()

                val sid = _state.value.currentSession?.id
                if (sid != null) {
                    loadMessages(sid)
                    val isRunningOnServer = active?.contains(sid) == true || sid in _state.value.activeSessionIds
                    if (isRunningOnServer) {
                        startActivePollingFallback(sid, initialDelayMs = 1000L)
                    } else {
                        _liveStream.value = "" to ""
                        _state.update { it.copy(streamingText = "", streamingReasoning = "") }
                        val hasStaleRunningTool = _state.value.messages.lastOrNull()?.parts
                            ?.filterIsInstance<ChatPart.ToolCall>()
                            ?.any { it.status == "running" || it.status == "streaming" } == true
                        if (hasStaleRunningTool) {
                            delay(600)
                            if (_state.value.currentSession?.id == sid) {
                                loadMessages(sid)
                            }
                        }
                    }
                }
            } else if (_state.value.connection == ConnectionState.DISCONNECTED && _state.value.passwordPromptServer == null && _state.value.settings.serverUrl.isNotBlank()) {
                connectAndLoad(autoStartIfDown = false)
            }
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

    private val primaryTabScreens = setOf(
        AppScreen.CHAT,
        AppScreen.MCPS,
        AppScreen.SKILLS,
        AppScreen.TERMINAL,
        AppScreen.SETTINGS,
    )

    fun navigateBack() {
        val cur = _state.value
        val stack = cur.screenBackStack
        val target = stack.lastOrNull() ?: AppScreen.CHAT
        val remaining = if (stack.isNotEmpty()) stack.dropLast(1) else emptyList()
        _state.update {
            it.copy(
                screen = target,
                screenBackStack = if (target == AppScreen.CHAT) emptyList() else remaining,
                previousScreen = remaining.lastOrNull() ?: AppScreen.CHAT,
            )
        }
        onScreenEntered(target)
    }

    fun navigate(screen: AppScreen) {
        _state.update { cur ->
            if (cur.screen == screen) return@update cur
            val nextStack = when {
                screen == AppScreen.CHAT -> emptyList()
                screen in primaryTabScreens -> listOf(AppScreen.CHAT)
                else -> cur.screenBackStack.filterNot { it == screen } + cur.screen
            }
            cur.copy(
                previousScreen = nextStack.lastOrNull() ?: AppScreen.CHAT,
                screenBackStack = nextStack,
                screen = screen,
            )
        }
        onScreenEntered(screen)
    }

    private fun onScreenEntered(screen: AppScreen) {
        val st = _state.value
        when (screen) {
            AppScreen.MCPS -> if (st.mcpServers.isEmpty()) refreshMcps()
            AppScreen.SKILLS -> if (st.skills.isEmpty()) refreshSkillsAndCommands()
            AppScreen.TERMINAL -> ensureTerminalReady()
            AppScreen.SETTINGS -> if (st.connection == ConnectionState.CONNECTED && st.rawConfigJson.isBlank()) refreshOpenCodeSettings()
            AppScreen.CONNECT -> if (st.connection == ConnectionState.CONNECTED && st.integrations.isEmpty()) refreshOpenCodeSettings()
            AppScreen.SESSIONS -> if (st.sessions.isEmpty()) refreshSessionsOnly()
            AppScreen.FOLDERS -> Unit
            AppScreen.DIFF -> Unit
            AppScreen.EDITOR -> Unit
            AppScreen.CHAT -> Unit
        }
    }

    fun navigateBackFromTerminal() {
        navigateBack()
    }

    fun dismissToast() = _state.update { it.copy(toastMessage = null) }
    fun dismissError() = _state.update { it.copy(errorMessage = null) }
    fun showToast(message: String) = _state.update { it.copy(toastMessage = message) }
    fun consumeComposerInsert() = _state.update { it.copy(pendingComposerInsert = null) }

    fun insertSkillIntoComposer(skill: SkillInfo) {
        feedback.hapticTick(_state.value.settings.hapticFeedback)
        _state.update {
            it.copy(
                screen = AppScreen.CHAT,
                pendingComposerInsert = "@${skill.name} ",
            )
        }
    }
    fun toggleModelPicker(show: Boolean) {
        _state.update { it.copy(showModelPicker = show) }
        if (show) refreshAgentsAndModels()
    }
    fun toggleAgentPicker(show: Boolean) {
        _state.update { it.copy(showAgentPicker = show) }
        if (show) refreshAgentsAndModels()
    }
    fun toggleVariantPicker(show: Boolean) {
        _state.update { it.copy(showVariantPicker = show) }
        if (show) refreshAgentsAndModels()
    }
    fun toggleDiffSheet(show: Boolean) = _state.update { it.copy(showDiffSheet = show) }

    private fun refreshAgentsAndModels() {
        viewModelScope.launch {
            val dir = _state.value.settings.workingDirectory
            val fetchedAgents = runCatching { api.listAgents(dir) }.getOrDefault(emptyList())
                .filter { !it.hidden }
            val fallbackAgents = listOf(
                AgentInfo(id = "build", name = "build", description = "Default coding agent — edits files & runs tools"),
                AgentInfo(id = "plan", name = "plan", description = "Read-only planning & architecture mode"),
            )
            val agents = if (fetchedAgents.isNotEmpty()) fetchedAgents else fallbackAgents
            val models = runCatching { api.listModels(dir) }.getOrDefault(emptyList()).filter { it.enabled }
            _state.update { it.copy(agents = agents, models = models) }
        }
    }

    // ── Attachments (Gallery Image, Image URL, Local File) ───────────────────

    fun attachContentUri(uri: Uri, displayName: String = "image.png") =
        attachPickedFiles(listOf(uri), images = true, fallback = displayName)

    private suspend fun readPickedFile(uri: Uri, images: Boolean, fallback: String): PromptAttachment {
        val cr = getApplication<Application>().contentResolver
        val name = runCatching {
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallback
        val job = kotlinx.coroutines.currentCoroutineContext()
        return cr.openInputStream(uri)?.use { stream ->
            stageAttachment(attachmentDir, stream, name, images) { job.ensureActive() }
        } ?: error("Could not read $name")
    }

    fun attachPickedFiles(uris: List<Uri>, images: Boolean, fallback: String? = null) {
        if (uris.isEmpty()) return
        val owner = activeDraftKey()
        val server = _state.value.settings.activeServerId
        fun current() = owner == activeDraftKey() && server == _state.value.settings.activeServerId
        val files = selectedFiles(uris)
        viewModelScope.launch {
            if (!current()) return@launch
            if (_state.value.attachmentProgress != null) {
                showToast("Please wait for attachments to finish")
                return@launch
            }
            val added = mutableListOf<PromptAttachment>()
            var reason: String? = null
            try {
                for ((index, uri) in files.withIndex()) {
                    if (!current()) return@launch
                    coroutineContext.ensureActive()
                    _state.update { it.copy(attachmentProgress = "Attaching ${index + 1}/${files.size}") }
                    try {
                        val att = withContext(Dispatchers.IO) {
                            readPickedFile(uri, images, fallback ?: if (images) "photo_${index + 1}.jpg" else "file_${index + 1}.txt")
                        }
                        if (!current()) return@launch
                        require((_state.value.pendingAttachments + added).none { it.uri == att.uri && it.name == att.name }) {
                            "Duplicate file"
                        }
                        added.add(att)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        reason = e.message ?: "Unreadable file"
                    }
                }
                if (!current()) return@launch
                if (added.isNotEmpty()) appendAttachments(added)
                val skipped = uris.size - added.size
                if (skipped > 0) showToast("Attached ${added.size}, skipped $skipped: ${reason ?: "duplicate"}")
            } finally {
                _state.update { it.copy(attachmentProgress = null) }
            }
        }
    }

    private fun appendAttachments(items: List<PromptAttachment>) {
        val next = _state.value.pendingAttachments + items
        feedback.hapticTick(_state.value.settings.hapticFeedback)
        updateDraftAttachments(activeDraftKey(), next)
        _state.update { it.copy(pendingAttachments = next, toastMessage = "Attached ${items.size}") }
    }

    fun attachImageUrl(url: String) {
        if (url.isBlank()) return
        viewModelScope.launch {
            val owner = activeDraftKey()
            _state.update { it.copy(toastMessage = "Fetching image...") }
            try {
                val att = api.fetchImageAttachment(url)
                if (owner != activeDraftKey()) return@launch
                if (_state.value.pendingAttachments.any { it.uri == att.uri && it.name == att.name }) showToast("Duplicate file")
                else appendAttachments(listOf(att))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (owner == activeDraftKey()) showToast(e.message ?: "Cannot attach image")
            }
        }
    }

    fun attachmentDirectory(): String =
        _state.value.currentSession?.location?.directory?.takeIf { it.isNotBlank() } ?: effectiveDir()

    suspend fun attachmentEntries(path: String, query: String): Pair<String, List<FsEntry>> {
        if (query.isNotBlank()) return path to api.findFiles(query, path.ifBlank { null })
        val (resolved, entries) = api.listDirectoryResolved(path.ifBlank { null }, path.ifBlank { null })
        return path.ifBlank { resolved.orEmpty() } to entries
    }

    fun attachFilePaths(paths: List<String>): Boolean {
        val existing = _state.value.pendingAttachments.mapTo(mutableSetOf()) { it.uri }
        val items = try {
            paths.mapNotNull { path ->
                val uri = serverFileUri(attachmentDirectory(), path)
                if (!existing.add(uri)) null else PromptAttachment(UUID.randomUUID().toString(), uri,
                    path.substringAfterLast('/').substringAfterLast('\\').ifBlank { path }, "file")
            }
        } catch (e: Exception) {
            showToast(e.message ?: "Invalid server path")
            return false
        }
        if (items.isEmpty()) {
            showToast("Already attached")
            return false
        }
        appendAttachments(items)
        return true
    }

    fun removeAttachment(id: String) {
        val next = _state.value.pendingAttachments.filterNot { a -> a.id == id }
        updateDraftAttachments(activeDraftKey(), next)
        _state.update { it.copy(pendingAttachments = next) }
    }

    // ── Connection & Termux Server Control ───────────────────────────────────

    fun connectAndLoad(autoStartIfDown: Boolean = false, showErrors: Boolean = false) {
        connectJob?.cancel()
        connectJob = viewModelScope.launch {
            prefsReady.await()
            val latestSettings = prefs.settingsFlow.first()
            val activeSrv = latestSettings.activeServer
            val activeId = activeSrv?.id ?: latestSettings.activeServerId
            val targetUrl = activeSrv?.url?.takeIf { it.isNotBlank() } ?: latestSettings.serverUrl
            val targetPass = activeSrv?.password?.ifBlank { latestSettings.serverPassword } ?: latestSettings.serverPassword
            api.baseUrl = targetUrl
            api.password = targetPass
            _state.update {
                it.copy(
                    settings = latestSettings,
                    pendingAttachments = if (it.settings.activeServerId == activeId) it.pendingAttachments
                        else getDraftAttachments(draftOwner(activeId, null)),
                    connection = ConnectionState.CONNECTING,
                    isStartingServer = false,
                    errorMessage = null,
                    serverStatuses = it.serverStatuses + (activeId to ConnectionState.CONNECTING),
                )
            }
            when (val probe = api.probeServer(targetUrl, targetPass)) {
                is OpenCodeApi.ProbeResult.Ok -> {
                    _state.update { it.copy(serverStatuses = it.serverStatuses + (activeId to ConnectionState.CONNECTED)) }
                    onServerConnected(probe.info)
                    return@launch
                }
                is OpenCodeApi.ProbeResult.Unauthorized -> {
                    _state.update {
                        it.copy(
                            connection = ConnectionState.DISCONNECTED,
                            isStartingServer = false,
                            serverInfo = null,
                            serverStatuses = it.serverStatuses + (activeId to ConnectionState.DISCONNECTED),
                            passwordPromptServer = activeSrv,
                            passwordPromptError = probe.message,
                        )
                    }
                    return@launch
                }
                is OpenCodeApi.ProbeResult.Error -> {
                    val s = _state.value.settings
                    val isTermuxLocal = activeSrv?.isTermuxLocal == true ||
                        com.darkboyjyoti.opencode.data.isLocalhostUrl(s.serverUrl)
                    val builtInReady = standaloneRuntime.isBootstrapped() && standaloneRuntime.isOpenCodeInstalled()
                    if (autoStartIfDown && isTermuxLocal && builtInReady && s.serverPassword.isNotBlank()) {
                        _state.update { it.copy(isStartingServer = true) }
                        com.darkboyjyoti.opencode.data.StandaloneEngineService.start(
                            getApplication(),
                            s.serverPort,
                            s.serverPassword,
                            s.bindHost,
                            wakeLock = s.wakeLockEnabled,
                        )
                        var lastErr: String = probe.message
                        repeat(15) {
                            delay(800)
                            when (val retryProbe = api.probeServer(api.baseUrl, api.password)) {
                                is OpenCodeApi.ProbeResult.Ok -> {
                                    _state.update { it.copy(serverStatuses = it.serverStatuses + (activeId to ConnectionState.CONNECTED)) }
                                    onServerConnected(retryProbe.info)
                                    return@launch
                                }
                                is OpenCodeApi.ProbeResult.Unauthorized -> {
                                    _state.update {
                                        it.copy(
                                            connection = ConnectionState.DISCONNECTED,
                                            isStartingServer = false,
                                            serverInfo = null,
                                            serverStatuses = it.serverStatuses + (activeId to ConnectionState.DISCONNECTED),
                                            passwordPromptServer = activeSrv,
                                            passwordPromptError = retryProbe.message,
                                        )
                                    }
                                    return@launch
                                }
                                is OpenCodeApi.ProbeResult.Error -> {
                                    lastErr = retryProbe.message
                                }
                            }
                        }
                        _state.update {
                            it.copy(
                                connection = ConnectionState.DISCONNECTED,
                                isStartingServer = false,
                                serverInfo = null,
                                serverStatuses = it.serverStatuses + (activeId to ConnectionState.DISCONNECTED),
                                connectionErrorDialog = if (showErrors) {
                                    (activeSrv?.name ?: "Server") to lastErr
                                } else it.connectionErrorDialog,
                            )
                        }
                        return@launch
                    }

                    _state.update {
                        it.copy(
                            connection = ConnectionState.DISCONNECTED,
                            isStartingServer = false,
                            serverInfo = null,
                            serverStatuses = it.serverStatuses + (activeId to ConnectionState.DISCONNECTED),
                            connectionErrorDialog = if (showErrors) {
                                (activeSrv?.name ?: "Server") to probe.message
                            } else it.connectionErrorDialog,
                        )
                    }
                }
            }
        }
    }

    private val standaloneRuntime = com.darkboyjyoti.opencode.data.StandaloneRuntime(getApplication())
    private var standaloneSetupJob: Job? = null

    fun cancelStandaloneOperation() {
        standaloneRuntime.cancelActiveOperation()
        standaloneSetupJob?.cancel()
        standaloneSetupJob = null
        viewModelScope.launch(Dispatchers.IO) {
            val env = standaloneRuntime.inspectStatus()
            _state.update {
                it.copy(
                    standaloneEnv = env,
                    standaloneBusy = false,
                    standaloneStepText = "Cancelled",
                    standaloneProgress = 0f,
                    standaloneLogs = (it.standaloneLogs + "Cancelled by user.").takeLast(60),
                    toastMessage = "Operation cancelled",
                )
            }
        }
    }

    fun refreshStandaloneStatus() {
        viewModelScope.launch(Dispatchers.IO) {
            val st = standaloneRuntime.inspectStatus()
            _state.update {
                it.copy(
                    standaloneEnv = st,
                    standaloneEngineRunning = com.darkboyjyoti.opencode.data.StandaloneEngineService.isRunning.value,
                )
            }
        }
    }

    fun checkStandaloneOpenCodeUpdate(force: Boolean = false) {
        val cur = _state.value
        if (cur.isCheckingStandaloneUpdate || cur.standaloneBusy) return
        if (!force && cur.latestStandaloneOpenCodeVersion.isNotBlank() && cur.standaloneEnv.isBootstrapped) return
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isCheckingStandaloneUpdate = true) }
            val env = runCatching { standaloneRuntime.inspectStatus() }.getOrElse { cur.standaloneEnv }
            val envReady = env.isBootstrapped && env.isOpenCodeInstalled
            var latestVer = _state.value.latestStandaloneOpenCodeVersion
            if (envReady) {
                runCatching {
                    val client = okhttp3.OkHttpClient.Builder()
                        .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                        .readTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                        .build()
                    val req = okhttp3.Request.Builder()
                        .url("https://api.github.com/repos/anomalyco/opencode/releases/latest")
                        .header("Accept", "application/vnd.github+json")
                        .header("User-Agent", "OpenCode-Android")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val obj = org.json.JSONObject(resp.body?.string().orEmpty())
                            val tag = obj.optString("tag_name", "").trim().removePrefix("v")
                            if (tag.isNotBlank()) latestVer = tag
                        }
                    }
                }
            }
            val installedVer = env.openCodeVersion.trim().removePrefix("v")
            val upgradeAvailable = envReady &&
                latestVer.isNotBlank() &&
                installedVer.isNotBlank() &&
                isStandaloneSemverNewer(latestVer, installedVer)
            _state.update {
                it.copy(
                    standaloneEnv = env,
                    standaloneEngineRunning = com.darkboyjyoti.opencode.data.StandaloneEngineService.isRunning.value,
                    latestStandaloneOpenCodeVersion = latestVer,
                    hasStandaloneOpenCodeUpgrade = upgradeAvailable,
                    isCheckingStandaloneUpdate = false,
                )
            }
        }
    }

    private fun isStandaloneSemverNewer(candidate: String, current: String): Boolean {
        val cParts = candidate.removePrefix("v").substringBefore("-").split(".").mapNotNull { it.toIntOrNull() }
        val curParts = current.removePrefix("v").substringBefore("-").split(".").mapNotNull { it.toIntOrNull() }
        if (cParts.isEmpty() || curParts.isEmpty()) return false
        val len = maxOf(cParts.size, curParts.size)
        for (i in 0 until len) {
            val a = cParts.getOrElse(i) { 0 }
            val b = curParts.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    fun setupStandaloneEnvironment(selectedPackages: List<String>) {
        if (_state.value.standaloneBusy) return
        standaloneSetupJob?.cancel()
        standaloneSetupJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    standaloneBusy = true,
                    standaloneStepText = "Preparing Debian Linux environment...",
                    standaloneProgress = 0.02f,
                    standaloneLogs = listOf("$ Initializing Debian arm64 (proot) environment..."),
                )
            }
            val result = standaloneRuntime.bootstrapAndSetup(selectedPackages) { step, pct, log ->
                _state.update { st ->
                    val nextLogs = if (log.isNotBlank()) (st.standaloneLogs + log).takeLast(60) else st.standaloneLogs
                    st.copy(
                        standaloneStepText = step,
                        standaloneProgress = pct,
                        standaloneLogs = nextLogs,
                    )
                }
            }
            val env = withContext(Dispatchers.IO) { standaloneRuntime.inspectStatus() }
            result.onSuccess {
                feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                _state.update {
                    it.copy(
                        standaloneEnv = env,
                        standaloneBusy = false,
                        standaloneStepText = "Ready (OpenCode ${env.openCodeVersion})",
                        standaloneProgress = 1f,
                        toastMessage = "Debian Linux + OpenCode ready!",
                    )
                }
            }.onFailure { e ->
                if (e is kotlinx.coroutines.CancellationException || e is java.util.concurrent.CancellationException) return@onFailure
                _state.update {
                    it.copy(
                        standaloneEnv = env,
                        standaloneBusy = false,
                        standaloneStepText = "Setup failed",
                        connectionErrorDialog = "Environment Setup Failed" to (e.message ?: "Bootstrap failed"),
                    )
                }
            }
        }
    }

    fun updateStandaloneOpenCode() {
        if (_state.value.standaloneBusy) return
        standaloneSetupJob?.cancel()
        standaloneSetupJob = viewModelScope.launch {
            val wasRunning = com.darkboyjyoti.opencode.data.StandaloneEngineService.isRunning.value
            if (wasRunning) {
                com.darkboyjyoti.opencode.data.StandaloneEngineService.stop(getApplication())
            }
            _state.update {
                it.copy(
                    standaloneBusy = true,
                    standaloneStepText = "Updating OpenCode to latest release...",
                    standaloneProgress = 0.25f,
                    standaloneLogs = listOf("Checking latest DARKBOYJYOTI/termux-opencode release..."),
                )
            }
            val res = standaloneRuntime.installLatestOpenCode { line ->
                _state.update { st ->
                    st.copy(
                        standaloneProgress = (st.standaloneProgress + 0.08f).coerceAtMost(0.92f),
                        standaloneLogs = (st.standaloneLogs + line).takeLast(60),
                    )
                }
            }
            val env = withContext(Dispatchers.IO) { standaloneRuntime.inspectStatus() }
            res.onSuccess { ver ->
                feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                _state.update {
                    it.copy(
                        standaloneEnv = env,
                        standaloneBusy = false,
                        standaloneProgress = 1f,
                        standaloneStepText = "Updated to OpenCode $ver",
                        latestStandaloneOpenCodeVersion = env.openCodeVersion.ifBlank { ver }.removePrefix("v"),
                        hasStandaloneOpenCodeUpgrade = false,
                        toastMessage = "OpenCode updated to $ver",
                    )
                }
                if (wasRunning) startTermuxServer()
            }.onFailure { e ->
                if (e is kotlinx.coroutines.CancellationException || e is java.util.concurrent.CancellationException) return@onFailure
                _state.update {
                    it.copy(
                        standaloneEnv = env,
                        standaloneBusy = false,
                        connectionErrorDialog = "OpenCode Update Failed" to (e.message ?: "Update failed"),
                    )
                }
            }
        }
    }

    fun installStandalonePackages(packages: List<String>) {
        if (_state.value.standaloneBusy || packages.isEmpty()) return
        standaloneSetupJob?.cancel()
        standaloneSetupJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    standaloneBusy = true,
                    standaloneStepText = "Installing ${packages.joinToString(", ")}...",
                    standaloneProgress = 0.2f,
                    standaloneLogs = listOf("apt-get install ${packages.joinToString(" ")}"),
                )
            }
            val res = standaloneRuntime.installPackages(packages) { line ->
                _state.update { st ->
                    st.copy(
                        standaloneProgress = (st.standaloneProgress + 0.04f).coerceAtMost(0.95f),
                        standaloneLogs = (st.standaloneLogs + line).takeLast(60),
                    )
                }
            }
            val env = withContext(Dispatchers.IO) { standaloneRuntime.inspectStatus() }
            res.onSuccess {
                feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                _state.update {
                    it.copy(
                        standaloneEnv = env,
                        standaloneBusy = false,
                        standaloneProgress = 1f,
                        standaloneStepText = "Packages installed",
                        toastMessage = "Installed: ${packages.joinToString(", ")}",
                    )
                }
            }.onFailure { e ->
                if (e is kotlinx.coroutines.CancellationException || e is java.util.concurrent.CancellationException) return@onFailure
                _state.update {
                    it.copy(
                        standaloneEnv = env,
                        standaloneBusy = false,
                        connectionErrorDialog = "Package Install Failed" to (e.message ?: "Install failed"),
                    )
                }
            }
        }
    }

    fun setupStandaloneStorage() {
        viewModelScope.launch(Dispatchers.IO) {
            standaloneRuntime.setupStorageSymlinks()
            val env = standaloneRuntime.inspectStatus()
            _state.update {
                it.copy(
                    standaloneEnv = env,
                    toastMessage = "~/storage linked to /sdcard",
                )
            }
        }
    }

    fun removeStandaloneEnvironment() {
        if (_state.value.standaloneBusy) return
        viewModelScope.launch {
            com.darkboyjyoti.opencode.data.StandaloneEngineService.stop(getApplication())
            sseJob?.cancel()
            fallbackPollJob?.cancel()
            _state.update {
                it.copy(
                    standaloneBusy = true,
                    standaloneStepText = "Removing standalone environment...",
                    standaloneProgress = 0.5f,
                    connection = ConnectionState.DISCONNECTED,
                    serverInfo = null,
                )
            }
            standaloneRuntime.removeEnvironment()
            val env = withContext(Dispatchers.IO) { standaloneRuntime.inspectStatus() }
            feedback.hapticTick(_state.value.settings.hapticFeedback)
            _state.update {
                it.copy(
                    standaloneEnv = env,
                    standaloneEngineRunning = false,
                    standaloneBusy = false,
                    standaloneStepText = "",
                    standaloneProgress = 0f,
                    standaloneLogs = emptyList(),
                    toastMessage = "Standalone environment removed",
                )
            }
        }
    }

    fun startTermuxServer() = startTermuxServerWithHost(null)

    private fun startTermuxServerWithHost(overrideBindHost: String?) {
        val ctx = getApplication<Application>()
        val s = _state.value.settings
        val localSrv = s.servers.find { it.isTermuxLocal } ?: s.activeServer
        val pass = localSrv?.password?.trim().orEmpty().ifBlank { s.serverPassword.trim() }
        if (pass.isBlank()) {
            _state.update {
                it.copy(
                    passwordPromptServer = localSrv,
                    passwordPromptError = "Password is required to start the local OpenCode server.",
                )
            }
            return
        }
        val port = localSrv?.let { com.darkboyjyoti.opencode.data.extractPortFromUrl(it.url) } ?: s.serverPort
        val bindHost = overrideBindHost ?: s.bindHost

        // Standalone app ONLY manages its own built-in Termux runtime (never touches external Termux)
        if (!standaloneRuntime.isBootstrapped() || !standaloneRuntime.isOpenCodeInstalled()) {
            _state.update {
                it.copy(
                    connectionErrorDialog = "Debian Environment Not Set Up" to
                        "Set up the built-in Debian Linux environment in Settings → Debian Environment first."
                )
            }
            return
        }

        sseJob?.cancel()
        fallbackPollJob?.cancel()
        com.darkboyjyoti.opencode.data.StandaloneEngineService.start(
            ctx,
            port,
            pass,
            bindHost,
            wakeLock = s.wakeLockEnabled,
        )
        feedback.hapticConfirm(s.hapticFeedback)
        _state.update {
            it.copy(
                connection = ConnectionState.CONNECTING,
                standaloneEngineRunning = true,
                toastMessage = "Restarting built-in OpenCode server on $bindHost:$port...",
            )
        }
        viewModelScope.launch {
            delay(1000L)
            repeat(16) {
                val listening = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    runCatching { java.net.Socket("127.0.0.1", port).use { true } }.getOrDefault(false)
                }
                if (listening) return@repeat
                delay(400L)
            }
            delay(300L)
            connectAndLoad(autoStartIfDown = false, showErrors = true)
        }
    }

    fun stopTermuxServer() {
        val ctx = getApplication<Application>()
        com.darkboyjyoti.opencode.data.StandaloneEngineService.stop(ctx)
        sseJob?.cancel()
        fallbackPollJob?.cancel()
        feedback.hapticTick(_state.value.settings.hapticFeedback)
        _state.update {
            it.copy(
                standaloneEngineRunning = false,
                connection = ConnectionState.DISCONNECTED,
                serverInfo = null,
                toastMessage = "Built-in OpenCode server stopped.",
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
        ptyFallbackUntilMs = 0L
        _state.update {
            it.copy(
                connection = ConnectionState.CONNECTED,
                serverInfo = info,
                errorMessage = null,
                passwordPromptServer = null,
                passwordPromptError = null,
                isStartingServer = false,
                isLoadingAgents = it.agents.isEmpty(),
                connectionErrorDialog = null,
            )
        }
        // Start SSE FIRST so live streaming is immediately active before any prompt!
        startSseLoop()
        refreshAllMetadata()
    }

    private suspend fun refreshAllMetadata() = coroutineScope {
        val dir = effectiveDir()
        val sessionsDef = async { runCatching { api.listSessions() }.getOrDefault(emptyList()) }
        val activeDef = async { runCatching { api.getActiveSessionIds() }.getOrDefault(emptySet()) }
        val agentsDef = async { runCatching { api.listAgents(dir) }.getOrDefault(emptyList()) }
        val modelsDef = async { runCatching { api.listModels(dir) }.getOrDefault(emptyList()) }
        val providersDef = async { runCatching { api.listProviders(dir) }.getOrDefault(emptyList()) }
        val integrationsDef = async { runCatching { api.listIntegrations(dir) }.getOrDefault(emptyList()) }
        val savedPermsDef = async { runCatching { api.listSavedPermissions() }.getOrDefault(emptyList()) }
        val mcpsDef = async { runCatching { api.listMcpServers(dir) }.getOrDefault(emptyList()) }
        val mcpResDef = async { runCatching { api.listMcpResources(dir) }.getOrDefault(emptyList()) }
        val cmdsDef = async { runCatching { api.listCommands(dir) }.getOrDefault(emptyList()) }
        val skillsDef = async { runCatching { api.listSkills(dir) }.getOrDefault(emptyList()) }
        val permsDef = async { runCatching { api.listPermissions(dir) }.getOrDefault(emptyList()) }
        val formsDef = async { runCatching { api.listPendingForms() }.getOrDefault(emptyList()) }
        val projectsDef = async { runCatching { api.listProjects() }.getOrDefault(emptyList()) }
        val defaultModelObjDef = async { runCatching { api.getDefaultModel(dir) }.getOrNull() }
        val defaultModelDef = async { runCatching { api.getDefaultModelId(dir) }.getOrNull() }

        val sessions = sessionsDef.await()
        val active = activeDef.await()
        val fetchedAgents = agentsDef.await().filter { !it.hidden }
        val agents = if (fetchedAgents.isNotEmpty()) fetchedAgents else listOf(
            AgentInfo(id = "build", name = "build", description = "Default coding agent — edits files & runs tools"),
            AgentInfo(id = "plan", name = "plan", description = "Read-only planning & architecture mode"),
        )
        val models = modelsDef.await().filter { it.enabled }
        val defaultModelObj = defaultModelObjDef.await()
        val defaultModel = defaultModelDef.await()

        // Keep currentSession if already selected; on cold start keep null (fresh New Chat!)
        val current = _state.value.currentSession?.let { cur ->
            sessions.find { it.id == cur.id } ?: cur
        }

        _state.update {
            it.copy(
                sessions = sessions,
                activeSessionIds = active,
                currentSession = current,
                agents = agents,
                isLoadingAgents = false,
                models = models,
                defaultModel = defaultModelObj ?: it.defaultModel,
                defaultModelId = defaultModelObj?.id ?: defaultModel ?: it.defaultModelId,
                providers = providersDef.await(),
                integrations = integrationsDef.await(),
                savedPermissions = savedPermsDef.await(),
                mcpServers = mcpsDef.await(),
                mcpResources = mcpResDef.await(),
                serverCommands = cmdsDef.await(),
                skills = skillsDef.await(),
                pendingPermissions = permsDef.await(),
                pendingForms = formsDef.await(),
                projects = projectsDef.await().also { /* resolved below */ },
                activeWorkingDir = run {
                    val projs = projectsDef.await()
                    val urlLower = it.settings.serverUrl.lowercase()
                    val isLocal = "127.0.0.1" in urlLower || "localhost" in urlLower
                    val candidate = it.activeWorkingDir.ifBlank { it.settings.workingDirectory }
                    if (!isLocal && candidate.startsWith("/data/data/com.termux")) {
                        projs.firstOrNull()?.let { p -> p.canonical ?: p.worktree }.orEmpty()
                    } else {
                        candidate
                    }
                },
            )
        }

        if (_state.value.serverCommands.isEmpty() && _state.value.connection == ConnectionState.CONNECTED) {
            viewModelScope.launch {
                delay(1600L)
                if (_state.value.connection == ConnectionState.CONNECTED && _state.value.serverCommands.isEmpty()) {
                    val retryCmds = runCatching { api.listCommands(effectiveDir()) }.getOrDefault(emptyList())
                    if (retryCmds.isNotEmpty()) {
                        _state.update { it.copy(serverCommands = retryCmds) }
                    }
                }
            }
        }
        val restored = tryRestorePendingSession(sessions)
        if (current != null && !restored) {
            loadMessages(current.id)
            if (current.id in active) {
                startActivePollingFallback(current.id, initialDelayMs = 1000L)
            }
        }
        if (sessions.isEmpty()) {
            viewModelScope.launch {
                delay(1500)
                refreshSessionsOnly()
            }
        }
        val needsColdStartRetry = fetchedAgents.size <= 2 || _state.value.skills.isEmpty() || _state.value.mcpServers.isEmpty()
        if (needsColdStartRetry) {
            coldStartMetadataRetryJob?.cancel()
            coldStartMetadataRetryJob = viewModelScope.launch {
                for (waitMs in listOf(1_500L, 3_000L)) {
                    delay(waitMs)
                    if (_state.value.connection != ConnectionState.CONNECTED) break
                    val retryDir = effectiveDir()
                    val retryAgents = runCatching { api.listAgents(retryDir) }.getOrDefault(emptyList())
                        .filter { !it.hidden }
                    val retrySkills = if (_state.value.skills.isEmpty()) {
                        runCatching { api.listSkills(retryDir) }.getOrDefault(emptyList())
                    } else emptyList()
                    val retryCmds = if (_state.value.serverCommands.isEmpty()) {
                        runCatching { api.listCommands(retryDir) }.getOrDefault(emptyList())
                    } else emptyList()
                    val retryMcps = if (_state.value.mcpServers.isEmpty()) {
                        runCatching { api.listMcpServers(retryDir) }.getOrDefault(emptyList())
                    } else emptyList()
                    val retryMcpRes = if (retryMcps.isNotEmpty() && _state.value.mcpResources.isEmpty()) {
                        runCatching { api.listMcpResources(retryDir) }.getOrDefault(emptyList())
                    } else emptyList()
                    _state.update { st ->
                        st.copy(
                            agents = if (retryAgents.size > st.agents.size || (st.agents.size <= 2 && retryAgents.isNotEmpty())) retryAgents else st.agents,
                            skills = if (st.skills.isEmpty() && retrySkills.isNotEmpty()) retrySkills else st.skills,
                            serverCommands = if (st.serverCommands.isEmpty() && retryCmds.isNotEmpty()) retryCmds else st.serverCommands,
                            mcpServers = if (st.mcpServers.isEmpty() && retryMcps.isNotEmpty()) retryMcps else st.mcpServers,
                            mcpResources = if (st.mcpResources.isEmpty() && retryMcpRes.isNotEmpty()) retryMcpRes else st.mcpResources,
                        )
                    }
                    if (_state.value.agents.size > 2 && _state.value.skills.isNotEmpty() && _state.value.mcpServers.isNotEmpty()) {
                        break
                    }
                }
            }
        }
    }

    // ── SSE Event Loop + Live Fallback Poller ────────────────────────────────

    private fun handleServerDisconnected() {
        fallbackPollJob?.cancel()
        sseJob?.cancel()
        _liveStream.value = "" to ""
        _state.update { st ->
            val cleanedMessages = st.messages.map { msg ->
                val hasLiveParts = msg.parts.any { p ->
                    p is ChatPart.ToolCall && (p.status == "running" || p.status == "streaming")
                }
                if (!msg.isStreaming && !hasLiveParts) {
                    msg
                } else {
                    val fixedParts = if (hasLiveParts) {
                        msg.parts.map { p ->
                            if (p is ChatPart.ToolCall && (p.status == "running" || p.status == "streaming")) {
                                p.copy(
                                    status = "error",
                                    error = p.error?.ifBlank { null } ?: "Server disconnected (Termux stopped)",
                                )
                            } else p
                        }
                    } else msg.parts
                    msg.copy(
                        isStreaming = false,
                        parts = fixedParts,
                        errorText = msg.errorText?.ifBlank { null } ?: "Connection lost — Termux / OpenCode server stopped.",
                    )
                }
            }
            st.copy(
                connection = ConnectionState.DISCONNECTED,
                isSending = false,
                activeSessionIds = emptySet(),
                streamingText = "",
                streamingReasoning = "",
                messages = cleanedMessages,
                serverStatuses = st.settings.activeServer?.id?.let { id ->
                    st.serverStatuses + (id to ConnectionState.DISCONNECTED)
                } ?: st.serverStatuses,
            )
        }
    }

    private fun startSseLoop() {
        sseJob?.cancel()
        sseJob = viewModelScope.launch {
            while (isActive) {
                try {
                    api.subscribeEvents().collect { ev ->
                        lastSseEventMs = System.currentTimeMillis()
                        handleEvent(ev)
                    }
                } catch (_: Exception) {
                    // Reconnect after brief backoff
                }
                delay(1200)
                val alive = runCatching { api.getServerInfo() }.getOrNull()
                if (alive == null) {
                    handleServerDisconnected()
                    return@launch
                }
            }
        }
    }

    private fun startActivePollingFallback(sessionId: String, initialDelayMs: Long = 3000L) {
        fallbackPollJob?.cancel()
        fallbackPollJob = viewModelScope.launch {
            // Give SSE plenty of room to stream cleanly without mid-stream list replacements
            delay(initialDelayMs)
            var idleChecks = 0
            while (isActive && _state.value.currentSession?.id == sessionId) {
                val active = runCatching { api.getActiveSessionIds() }.getOrNull()
                if (active == null) {
                    val alive = runCatching { api.getServerInfo() }.getOrNull()
                    if (alive == null) {
                        handleServerDisconnected()
                        break
                    }
                    delay(1500)
                    continue
                }
                val isStillActive = sessionId in active
                if (isStillActive && sessionId !in _state.value.activeSessionIds) {
                    _state.update { it.copy(activeSessionIds = it.activeSessionIds + sessionId) }
                }
                val sseQuiet = System.currentTimeMillis() - lastSseEventMs > 2500L

                if (!isStillActive || sseQuiet) {
                    loadMessages(sessionId)
                }

                if (!isStillActive) {
                    idleChecks++
                    if (idleChecks >= 2) {
                        val wasActive = sessionId in _state.value.activeSessionIds
                        val s = _state.value.settings
                        _liveStream.value = "" to ""
                        _state.update {
                            it.copy(
                                activeSessionIds = it.activeSessionIds - sessionId,
                                streamingText = "",
                                streamingReasoning = "",
                            )
                        }
                        if (wasActive) {
                            feedback.playTone(s.soundFeedback, success = true)
                            feedback.hapticConfirm(s.hapticFeedback)
                            feedback.notifyIfBackground(
                                enabled = s.notificationsEnabled,
                                title = "OpenCode finished",
                                body = _state.value.currentSession?.title?.ifBlank { "Session ready" } ?: "Response ready",
                                notificationId = 1001,
                                sessionId = _state.value.currentSession?.id,
                            )
                        }
                        refreshSessionsOnly()
                        break
                    }
                } else {
                    idleChecks = 0
                }
                delay(1500)
            }
        }
    }

    private fun handleEvent(ev: ServerEvent) {
        val currentId = _state.value.currentSession?.id
        val evSessionId = ev.data["sessionID"]?.jsonPrimitive?.contentOrNull
        val s = _state.value.settings

        when (ev.type) {
            "session.text.delta" -> {
                if (evSessionId == currentId) {
                    if (evSessionId != null && evSessionId !in _state.value.activeSessionIds) {
                        _state.update { it.copy(activeSessionIds = it.activeSessionIds + evSessionId) }
                    }
                    val delta = ev.data["delta"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (delta.isNotEmpty()) {
                        _liveStream.update { (txt, reas) -> (txt + delta) to reas }
                    }
                }
            }
            "session.text.ended" -> {
                // Do not trigger a premature mid-turn reload here; session.execution.succeeded /
                // session.idle arrives right after with final token/duration stats for ONE atomic swap.
            }
            "session.reasoning.delta" -> {
                if (evSessionId == currentId) {
                    if (evSessionId != null && evSessionId !in _state.value.activeSessionIds) {
                        _state.update { it.copy(activeSessionIds = it.activeSessionIds + evSessionId) }
                    }
                    val delta = ev.data["delta"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (delta.isNotEmpty()) {
                        _liveStream.update { (txt, reas) -> txt to (reas + delta) }
                    }
                }
            }
            "session.reasoning.ended" -> {
                if (evSessionId == currentId && currentId != null) {
                    scheduleMessageRefresh(currentId, clearStreamAfterLoad = false)
                }
            }
            "session.message.content.updated" -> {
                if (evSessionId == currentId && currentId != null) {
                    scheduleMessageRefresh(currentId, clearStreamAfterLoad = false)
                }
            }
            "session.execution.started" -> {
                if (evSessionId != null) {
                    _state.update { it.copy(activeSessionIds = it.activeSessionIds + evSessionId) }
                }
            }
            "session.execution.succeeded",
            "session.execution.failed",
            "session.execution.interrupted",
            "session.idle" -> {
                val ok = ev.type == "session.execution.succeeded" || ev.type == "session.idle"
                val failErr = if (ev.type == "session.execution.failed") {
                    extractEventError(ev.data["error"])
                } else null
                val isCurrent = currentId != null && evSessionId == currentId
                if (evSessionId != null) {
                    val wasActive = evSessionId in _state.value.activeSessionIds
                    val alreadyCompleting = pendingMarkIdleSessionId == evSessionId
                    _state.update {
                        val nextMsgs = if (failErr != null && isCurrent) {
                            it.messages + ChatMessage(
                                id = "err_${System.currentTimeMillis()}",
                                type = "error",
                                createdMs = System.currentTimeMillis(),
                                errorText = failErr,
                            )
                        } else it.messages
                        // For the active visible session, defer removing from activeSessionIds until
                        // loadMessages() completes so the streaming -> persisted swap happens in ONE
                        // atomic frame with zero flicker or double-reload jump.
                        val nextActive = if (isCurrent) it.activeSessionIds else it.activeSessionIds - evSessionId
                        it.copy(
                            activeSessionIds = nextActive,
                            messages = nextMsgs,
                        )
                    }
                    if (!alreadyCompleting && ev.type != "session.execution.interrupted" && (ev.type != "session.idle" || wasActive)) {
                        val targetSid = evSessionId ?: currentId
                        val targetTitle = targetSid?.let { sid ->
                            _state.value.sessions.firstOrNull { it.id == sid }?.title
                        } ?: _state.value.currentSession?.title
                        feedback.playTone(s.soundFeedback, success = ok)
                        feedback.hapticConfirm(s.hapticFeedback)
                        feedback.notifyIfBackground(
                            enabled = s.notificationsEnabled,
                            title = if (ok) "OpenCode finished" else "OpenCode error",
                            body = failErr ?: targetTitle?.ifBlank { "Session ready" } ?: "Response ready",
                            notificationId = 1001,
                            sessionId = targetSid,
                        )
                    }
                }
                if (isCurrent) {
                    fallbackPollJob?.cancel()
                    scheduleMessageRefresh(currentId, clearStreamAfterLoad = true, markIdleAfterLoad = true)
                }
                refreshSessionsOnly()
            }
            "session.step.failed" -> {
                if (evSessionId == currentId && currentId != null) {
                    val err = extractEventError(ev.data["error"]) ?: "Step failed"
                    _state.update {
                        it.copy(
                            messages = it.messages + ChatMessage(
                                id = "step_err_${System.currentTimeMillis()}",
                                type = "error",
                                createdMs = System.currentTimeMillis(),
                                errorText = err,
                            )
                        )
                    }
                }
            }
            "session.retry.scheduled" -> {
                if (evSessionId == currentId && currentId != null) {
                    val attempt = ev.data["attempt"]?.jsonPrimitive?.contentOrNull ?: "?"
                    val err = extractEventError(ev.data["error"]) ?: "Rate limited or transient error"
                    _state.update {
                        it.copy(
                            messages = it.messages + ChatMessage(
                                id = "retry_${System.currentTimeMillis()}",
                                type = "warning",
                                createdMs = System.currentTimeMillis(),
                                warningText = "Retrying (attempt #$attempt): $err",
                            )
                        )
                    }
                }
            }
            "experimental.job.updated" -> {
                (ev.data["info"] as? kotlinx.serialization.json.JsonObject)?.let(shellActivity::onEvent)
            }
            "session.synthetic", "session.shell.started", "session.shell.ended" -> {
                if (currentId != null && evSessionId == currentId) {
                    shellActivity.invalidate()
                    scheduleMessageRefresh(currentId)
                }
            }
            "session.tool.called", "session.tool.success", "session.tool.failed",
            "session.step.ended", "session.skill.activated" -> {
                if (ev.type == "session.tool.success") {
                    feedback.hapticTick(s.hapticFeedback)
                }
                if (currentId != null && evSessionId == currentId) {
                    scheduleMessageRefresh(currentId, clearStreamAfterLoad = true)
                }
            }
            "session.revert.committed", "session.revert.cleared" -> {
                if (currentId != null && evSessionId == currentId) {
                    _state.update { it.copy(stagedRevertMessageId = null) }
                    scheduleMessageRefresh(currentId, clearStreamAfterLoad = true)
                }
                refreshSessionsOnly()
            }
            "session.revert.staged" -> {
                val revMsgId = ev.data["messageID"]?.jsonPrimitive?.contentOrNull
                    ?: (ev.data["revert"] as? kotlinx.serialization.json.JsonObject)?.get("messageID")?.jsonPrimitive?.contentOrNull
                if (currentId != null && evSessionId == currentId) {
                    if (!revMsgId.isNullOrBlank()) {
                        _state.update { it.copy(stagedRevertMessageId = revMsgId) }
                    }
                    scheduleMessageRefresh(currentId, clearStreamAfterLoad = true)
                }
                refreshSessionsOnly()
            }
            "session.created", "session.deleted", "session.renamed", "session.updated",
            "session.agent.selected", "session.model.selected" -> {
                refreshSessionsOnly()
            }
            "pty.exited", "pty.deleted" -> {
                val ptyId = ev.data["id"]?.jsonPrimitive?.contentOrNull
                    ?: (ev.data["info"] as? kotlinx.serialization.json.JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull
                if (!ptyId.isNullOrBlank()) {
                    handleRemotePtyExited(ptyId, deleteOnServer = ev.type == "pty.exited")
                }
            }
            "permission.asked" -> {
                val id = ev.data["id"]?.jsonPrimitive?.contentOrNull ?: return
                val sid = evSessionId ?: return
                val action = ev.data["action"]?.jsonPrimitive?.contentOrNull ?: "permission"
                val resources = ev.data["resources"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                val save = ev.data["save"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                val msg = ev.data["message"]?.jsonPrimitive?.contentOrNull
                val req = PermissionRequest(id = id, sessionID = sid, action = action, resources = resources, save = save, message = msg)
                feedback.playTone(s.soundFeedback, success = false)
                feedback.hapticConfirm(s.hapticFeedback)
                feedback.notifyIfBackground(
                    enabled = s.notificationsEnabled,
                    title = "Permission needed: $action",
                    body = resources.firstOrNull() ?: msg ?: "Tap to approve or reject",
                    notificationId = 1002,
                    sessionId = sid.ifBlank { currentId },
                )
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
            "form.created" -> {
                val formObj = ev.data["form"] as? kotlinx.serialization.json.JsonObject
                val parsed = formObj?.let { api.parseFormInfo(it) }
                if (parsed != null) {
                    feedback.hapticConfirm(s.hapticFeedback)
                    feedback.notifyIfBackground(
                        enabled = s.notificationsEnabled,
                        title = "Question: ${parsed.title}",
                        body = parsed.fields.firstOrNull()?.title ?: "Tap to select an option",
                        notificationId = 1003,
                        sessionId = parsed.sessionID.ifBlank { currentId },
                    )
                    _state.update { st ->
                        if (st.pendingForms.any { it.id == parsed.id }) st
                        else st.copy(pendingForms = st.pendingForms + parsed)
                    }
                }
            }
            "form.replied", "form.cancelled" -> {
                val id = ev.data["id"]?.jsonPrimitive?.contentOrNull
                if (id != null) {
                    _state.update { st ->
                        st.copy(pendingForms = st.pendingForms.filterNot { it.id == id })
                    }
                }
                if (currentId != null && evSessionId == currentId) {
                    scheduleMessageRefresh(currentId)
                }
            }
            "mcp.status.changed" -> refreshMcps()
            "skill.updated", "command.updated" -> refreshSkillsAndCommands()
            "agent.updated", "model.updated", "provider.updated" -> refreshAgentsAndModels()
            "integration.updated", "credential.updated" -> refreshOpenCodeSettings()
        }
    }

    private fun extractEventError(el: kotlinx.serialization.json.JsonElement?): String? {
        if (el == null) return null
        return when (el) {
            is kotlinx.serialization.json.JsonPrimitive -> el.contentOrNull?.takeIf { it.isNotBlank() }
            is kotlinx.serialization.json.JsonObject -> {
                val dataObj = el["data"] as? kotlinx.serialization.json.JsonObject
                val dataMsg = dataObj?.get("message")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val directMsg = el["message"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val name = el["name"]?.jsonPrimitive?.contentOrNull ?: el["_tag"]?.jsonPrimitive?.contentOrNull
                when {
                    dataMsg != null && name != null -> "$name: $dataMsg"
                    dataMsg != null -> dataMsg
                    directMsg != null -> directMsg
                    name != null -> name
                    else -> el.toString().take(260)
                }
            }
            else -> el.toString().take(260)
        }
    }

    private var pendingStreamClear = false
    private var pendingMarkIdleSessionId: String? = null

    private fun scheduleMessageRefresh(
        sessionId: String,
        clearStreamAfterLoad: Boolean = false,
        markIdleAfterLoad: Boolean = false,
    ) {
        if (clearStreamAfterLoad) pendingStreamClear = true
        if (markIdleAfterLoad) pendingMarkIdleSessionId = sessionId
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            // Coalesce bursty end-of-turn SSE events into ONE single fetch + ONE atomic state swap
            // so the UI never flickers across 2-3 intermediate frames!
            delay(220)
            // Fetch only the latest page (limit = 25) and merge with any already-loaded older
            // messages so completing a turn NEVER dumps 175+ older messages into the top of the
            // LazyColumn (which caused a 1-frame jump/blink to older messages before snap-back).
            // Snapshot liveStream BEFORE the HTTP fetch so mid-fetch tokens from a new step
            // are preserved instead of wiped when clearStreamAfterLoad = true.
            val streamBeforeLoad = _liveStream.value
            val page = runCatching { api.getSessionMessagesPage(sessionId, limit = 25, cursor = null) }.getOrNull()
            val msgs = page?.messages
            val sessionForms = runCatching { api.listPendingForms(sessionId) }.getOrNull()
            val isSameSession = _state.value.currentSession?.id == sessionId
            val shouldMarkIdle = pendingMarkIdleSessionId == sessionId
            if (shouldMarkIdle) pendingMarkIdleSessionId = null
            val hasPersistedAssistant = (msgs ?: _state.value.messages)
                .lastOrNull { it.backgroundShell == null && !it.isBackgroundShell }?.type == "assistant"
            val shouldClearStream = pendingStreamClear && isSameSession && (
                shouldMarkIdle || hasPersistedAssistant || sessionId !in _state.value.activeSessionIds
            )
            if (shouldClearStream) {
                pendingStreamClear = false
            }
            if (isSameSession && (page != null || shouldClearStream || shouldMarkIdle)) {
                var cachedPair: Pair<List<ChatMessage>, String?>? = null
                _state.update { st ->
                    val updatedForms = if (sessionForms != null) {
                        st.pendingForms.filterNot { it.sessionID == sessionId } + sessionForms
                    } else {
                        st.pendingForms
                    }
                    val nextActive = if (shouldMarkIdle) st.activeSessionIds - sessionId else st.activeSessionIds
                    val nextMsgs = if (page != null) {
                        val latestIds = page.messages.map { it.id }.toSet()
                        val firstLatestIdx = st.messages.indexOfFirst { it.id in latestIds }
                        val olderKept = if (firstLatestIdx > 0) {
                            st.messages.subList(0, firstLatestIdx)
                                .filter { !it.id.startsWith("local_") && it.id !in latestIds }
                        } else {
                            emptyList()
                        }
                        val mergedBase = if (olderKept.isEmpty()) {
                            currentMessagesNextCursor = page.nextCursor
                            page.messages
                        } else {
                            olderKept + page.messages
                        }
                        mergeOptimisticUserMessage(mergedBase, st.messages, sessionId in nextActive)
                    } else {
                        st.messages
                    }
                    val hasMore = currentMessagesNextCursor != null && nextMsgs.isNotEmpty()
                    if (page != null) {
                        cachedPair = nextMsgs to currentMessagesNextCursor
                    }
                    val nextStreamText = if (shouldClearStream) "" else st.streamingText
                    val nextStreamReas = if (shouldClearStream) "" else st.streamingReasoning
                    if (
                        st.messages == nextMsgs &&
                        st.pendingForms == updatedForms &&
                        st.activeSessionIds == nextActive &&
                        st.hasMoreMessages == hasMore &&
                        st.streamingText == nextStreamText &&
                        st.streamingReasoning == nextStreamReas
                    ) {
                        st
                    } else {
                        st.copy(
                            messages = nextMsgs,
                            pendingForms = updatedForms,
                            activeSessionIds = nextActive,
                            hasMoreMessages = hasMore,
                            streamingText = nextStreamText,
                            streamingReasoning = nextStreamReas,
                        )
                    }
                }
                // Clear liveStream AFTER _state already contains the persisted assistant message
                // so Compose never renders a 1-frame gap with empty text. On mid-turn refreshes,
                // preserve any new deltas that arrived while the HTTP fetch was in flight.
                if (shouldClearStream) {
                    if (shouldMarkIdle) {
                        _liveStream.value = "" to ""
                    } else {
                        _liveStream.update { cur ->
                            val remTxt = when {
                                cur.first == streamBeforeLoad.first -> ""
                                streamBeforeLoad.first.isNotEmpty() && cur.first.startsWith(streamBeforeLoad.first) ->
                                    cur.first.removePrefix(streamBeforeLoad.first)
                                else -> cur.first
                            }
                            val remReas = when {
                                cur.second == streamBeforeLoad.second -> ""
                                streamBeforeLoad.second.isNotEmpty() && cur.second.startsWith(streamBeforeLoad.second) ->
                                    cur.second.removePrefix(streamBeforeLoad.second)
                                else -> cur.second
                            }
                            remTxt to remReas
                        }
                    }
                }
                cachedPair?.let { pair ->
                    synchronized(sessionMessagesCache) {
                        sessionMessagesCache[sessionId] = pair
                    }
                }
            }
        }
    }

    private var pendingOpenSessionId: String? = null
    @Volatile
    private var pendingSessionRestore: SessionRestoreTarget? = null

    fun hasPendingSessionRestore(): Boolean = pendingSessionRestore != null

    fun queueSessionRestore(serverId: String?, sessionId: String?) {
        val srv = serverId?.trim().orEmpty()
        val sid = sessionId?.trim().orEmpty()
        if (srv.isBlank() || sid.isBlank()) return
        // Ignore on configuration changes where the ViewModel and active session already survived.
        if (_state.value.currentSession != null) return
        pendingSessionRestore = SessionRestoreTarget(srv, sid)
    }

    private fun tryRestorePendingSession(sessions: List<SessionInfo>): Boolean {
        val pending = pendingSessionRestore ?: return false
        if (!shouldRestoreSavedSession(
                pending = pending,
                activeServerId = _state.value.settings.activeServerId,
                hasCurrentSession = _state.value.currentSession != null,
                onChatScreen = _state.value.screen == AppScreen.CHAT,
            )
        ) {
            return false
        }
        val target = sessions.firstOrNull { it.id == pending.sessionId }
        if (target != null) {
            pendingSessionRestore = null
            selectSession(target)
            return true
        }
        // Keep waiting while server hasn't returned sessions yet; clear once a non-empty list confirms it's gone.
        if (sessions.isNotEmpty()) {
            pendingSessionRestore = null
        }
        return false
    }

    fun returnToParentSession() {
        val parentId = _state.value.currentSession?.parentID?.trim().orEmpty()
        if (parentId.isBlank()) return
        openSessionById(parentId)
    }

    fun openSessionById(sessionId: String) {
        val clean = sessionId.trim()
        if (clean.isBlank()) return
        pendingSessionRestore = null
        val existing = _state.value.sessions.firstOrNull { it.id == clean }
        if (existing != null) {
            pendingOpenSessionId = null
            if (_state.value.currentSession?.id == existing.id) {
                navigate(AppScreen.CHAT)
            } else {
                selectSession(existing)
            }
            return
        }
        pendingOpenSessionId = clean
        navigate(AppScreen.CHAT)
        viewModelScope.launch {
            val fetched = runCatching { api.listSessions() }.getOrNull() ?: return@launch
            val target = fetched.firstOrNull { it.id == clean } ?: return@launch
            _state.update { it.copy(sessions = fetched) }
            if (pendingOpenSessionId == clean) {
                pendingOpenSessionId = null
                selectSession(target)
            }
        }
    }

    fun refreshSessionsOnly() {
        viewModelScope.launch {
            val sessions = runCatching { api.listSessions() }.getOrNull() ?: return@launch
            _state.update { st ->
                val cur = st.currentSession?.let { c -> sessions.find { it.id == c.id } ?: c }
                st.copy(sessions = sessions, currentSession = cur)
            }
            val pending = pendingOpenSessionId
            if (!pending.isNullOrBlank()) {
                sessions.firstOrNull { it.id == pending }?.let { target ->
                    pendingOpenSessionId = null
                    selectSession(target)
                }
            } else {
                tryRestorePendingSession(sessions)
            }
        }
    }

    // ── Session Operations ───────────────────────────────────────────────────

    fun selectSession(session: SessionInfo, fromAllSessions: Boolean = false) {
        pendingSessionRestore = null
        fallbackPollJob?.cancel()
        refreshJob?.cancel()
        loadMessagesJob?.cancel()
        loadOlderMessagesJob?.cancel()
        pendingStreamClear = false
        pendingMarkIdleSessionId = null
        _liveStream.value = "" to ""
        val sessionDir = session.location?.directory?.trim()?.takeIf { it.isNotBlank() }
            ?: _state.value.projects.firstOrNull { it.id == session.projectID }?.let { p ->
                p.canonical?.trim()?.takeIf { it.isNotBlank() } ?: p.worktree?.trim()?.takeIf { it.isNotBlank() }
            }.orEmpty()
        val prevDir = effectiveDir().trim()
        val cachedEntry = synchronized(sessionMessagesCache) { sessionMessagesCache[session.id] }
        currentMessagesNextCursor = cachedEntry?.second
        _state.update {
            it.copy(
                currentSession = session,
                screen = AppScreen.CHAT,
                openedChatFromAllSessions = fromAllSessions,
                activeWorkingDir = if (sessionDir.isNotBlank()) sessionDir else it.activeWorkingDir,
                folderBrowsePath = if (sessionDir.isNotBlank()) sessionDir else it.folderBrowsePath,
                messages = cachedEntry?.first ?: emptyList(),
                stagedRevertMessageId = session.revert?.messageID,
                isLoadingMessages = cachedEntry == null,
                hasMoreMessages = cachedEntry?.second != null,
                isLoadingOlderMessages = false,
                olderPageFailed = false,
                isLoadingFullHistory = false,
                fullHistoryLoadFailed = false,
                streamingText = "",
                streamingReasoning = "",
                pendingAttachments = getDraftAttachments(activeDraftKey(session.id)),
            )
        }
        if (sessionDir.isNotBlank() && !sessionDir.trimEnd('/', '\\').equals(prevDir.trimEnd('/', '\\'), ignoreCase = false)) {
            viewModelScope.launch { prefs.setWorkingDirectory(sessionDir) }
            syncTerminalToWorkingDir(sessionDir)
            refreshSkillsAndCommands(silent = true)
        }
        loadMessagesJob = viewModelScope.launch {
            try {
                val activeDef = async { runCatching { api.getActiveSessionIds() }.getOrNull() }
                loadMessages(session.id, resetPagination = (cachedEntry == null))
                val active = activeDef.await()
                if (active != null) {
                    _state.update { it.copy(activeSessionIds = active) }
                }
                if (_state.value.currentSession?.id == session.id) {
                    val isRunning = active?.contains(session.id) == true || session.id in _state.value.activeSessionIds
                    if (isRunning) {
                        startActivePollingFallback(session.id, initialDelayMs = 1000L)
                    } else {
                        val hasStaleRunningTool = _state.value.messages.lastOrNull()?.parts
                            ?.filterIsInstance<ChatPart.ToolCall>()
                            ?.any { it.status == "running" || it.status == "streaming" } == true
                        if (hasStaleRunningTool) {
                            delay(600)
                            if (_state.value.currentSession?.id == session.id) {
                                loadMessages(session.id)
                            }
                        }
                    }
                    if (session.title.isNullOrBlank()) {
                        refreshSessionsOnly()
                    }
                }
            } finally {
                if (_state.value.currentSession?.id == session.id) {
                    _state.update { it.copy(isLoadingMessages = false) }
                }
            }
        }
    }

    fun returnToAllSessions() {
        _state.update { it.copy(screen = AppScreen.SESSIONS, openedChatFromAllSessions = false) }
        refreshSessionsOnly()
    }

    fun startFreshBlankChat() {
        pendingSessionRestore = null
        if (_state.value.isBlankChat && _state.value.screen == AppScreen.CHAT) {
            return
        }
        fallbackPollJob?.cancel()
        refreshJob?.cancel()
        loadMessagesJob?.cancel()
        loadOlderMessagesJob?.cancel()
        currentMessagesNextCursor = null
        _liveStream.value = "" to ""
        _newChatFocusNonce.value = _newChatFocusNonce.value + 1
        feedback.hapticTick(_state.value.settings.hapticFeedback)
        _state.update {
            it.copy(
                currentSession = null,
                openedChatFromAllSessions = false,
                messages = emptyList(),
                stagedRevertMessageId = null,
                isLoadingMessages = false,
                hasMoreMessages = false,
                isLoadingOlderMessages = false,
                olderPageFailed = false,
                isLoadingFullHistory = false,
                fullHistoryLoadFailed = false,
                streamingText = "",
                streamingReasoning = "",
                pendingAttachments = getDraftAttachments(activeDraftKey(null)),
                screen = AppScreen.CHAT,
            )
        }
    }

    fun createNewSession(title: String? = null) {
        if (title.isNullOrBlank()) {
            startFreshBlankChat()
            return
        }
        viewModelScope.launch {
            runCatching {
                api.createSession(title = title, directory = _state.value.settings.workingDirectory)
            }.onSuccess { created ->
                pendingSessionRestore = null
                feedback.hapticTick(_state.value.settings.hapticFeedback)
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
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            runCatching { api.renameSession(sessionId, clean) }
                .onSuccess {
                    feedback.hapticTick(_state.value.settings.hapticFeedback)
                    _state.update { st ->
                        st.copy(
                            sessions = st.sessions.map { if (it.id == sessionId) it.copy(title = clean) else it },
                            currentSession = if (st.currentSession?.id == sessionId) st.currentSession.copy(title = clean) else st.currentSession,
                            toastMessage = "Renamed chat",
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(errorMessage = "Rename failed: ${e.message}") } }
        }
    }

    fun togglePinSession(sessionId: String) {
        viewModelScope.launch {
            val wasPinned = sessionId in _state.value.settings.pinnedSessionIds
            prefs.togglePinSession(sessionId)
            feedback.hapticTick(_state.value.settings.hapticFeedback)
            _state.update { it.copy(toastMessage = if (wasPinned) "Unpinned chat" else "Pinned to top") }
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            runCatching { api.deleteSession(sessionId) }
                .onSuccess {
                    prefs.removePinnedSession(sessionId)
                    if (pendingSessionRestore?.sessionId == sessionId) pendingSessionRestore = null
                    _state.update { st ->
                        val next = st.sessions.filterNot { it.id == sessionId }
                        val deletedCurrent = st.currentSession?.id == sessionId
                        st.copy(
                            sessions = next,
                            currentSession = if (deletedCurrent) null else st.currentSession,
                            messages = if (deletedCurrent) emptyList() else st.messages,
                            toastMessage = "Chat deleted",
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
        }
    }

    fun openUndoPicker() {
        val sid = _state.value.currentSession?.id
        if (sid == null) {
            _state.update { it.copy(toastMessage = "Nothing to undo in this chat") }
            return
        }
        viewModelScope.launch {
            loadMessages(sid)
            _state.update { it.copy(showUndoPicker = true) }
        }
    }

    fun closeUndoPicker() {
        _state.update { it.copy(showUndoPicker = false) }
    }

    fun undoToMessage(messageId: String, messageText: String = "", revertFiles: Boolean = true) {
        val sid = _state.value.currentSession?.id ?: return
        viewModelScope.launch {
            runCatching {
                api.stageRevert(sid, messageId, files = revertFiles)
            }.onSuccess {
                feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                loadMessages(sid, resetPagination = true)
                _state.update {
                    it.copy(
                        showUndoPicker = false,
                        stagedRevertMessageId = messageId,
                        pendingComposerInsert = messageText.takeIf { t -> t.isNotBlank() && t != "(attachment)" },
                        toastMessage = "Undo staged · Type /redo to restore",
                    )
                }
            }.onFailure { e ->
                _state.update { it.copy(errorMessage = "Undo failed: ${e.message}") }
            }
        }
    }

    fun redoRevert() {
        val sid = _state.value.currentSession?.id ?: run {
            _state.update { it.copy(toastMessage = "Nothing to redo in this chat") }
            return
        }
        val currentRevertId = _state.value.stagedRevertMessageId
        val userMessages = _state.value.messages.filter { it.type == "user" }
        val nextUserAfterRevert = if (currentRevertId != null) {
            val idx = userMessages.indexOfFirst { it.id == currentRevertId }
            if (idx >= 0) userMessages.getOrNull(idx + 1) else null
        } else null

        viewModelScope.launch {
            if (nextUserAfterRevert != null) {
                runCatching {
                    api.stageRevert(sid, nextUserAfterRevert.id, files = true)
                }.onSuccess {
                    feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                    loadMessages(sid, resetPagination = true)
                    _state.update {
                        it.copy(
                            showUndoPicker = false,
                            stagedRevertMessageId = nextUserAfterRevert.id,
                            pendingComposerInsert = nextUserAfterRevert.text.takeIf { t -> t.isNotBlank() && t != "(attachment)" },
                            toastMessage = "Redid 1 step · Type /redo again to restore more",
                        )
                    }
                }.onFailure { e ->
                    _state.update { it.copy(errorMessage = "Redo failed: ${e.message}") }
                }
            } else {
                runCatching {
                    api.clearRevert(sid)
                }.onSuccess {
                    feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                    loadMessages(sid, resetPagination = true)
                    _state.update {
                        it.copy(
                            showUndoPicker = false,
                            stagedRevertMessageId = null,
                            toastMessage = "Restored (redo complete)",
                        )
                    }
                }.onFailure { e ->
                    _state.update { it.copy(errorMessage = "Redo failed: ${e.message}") }
                }
            }
        }
    }

    fun commitStagedUndo() {
        val sid = _state.value.currentSession?.id ?: return
        viewModelScope.launch {
            runCatching {
                api.commitRevert(sid)
            }.onSuccess {
                feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                loadMessages(sid, resetPagination = true)
                _state.update {
                    it.copy(
                        showUndoPicker = false,
                        stagedRevertMessageId = null,
                        toastMessage = "Undo committed",
                    )
                }
            }.onFailure { e ->
                _state.update { it.copy(errorMessage = "Commit failed: ${e.message}") }
            }
        }
    }

    fun undoLastMessage() {
        val sid = _state.value.currentSession?.id
        if (sid == null) {
            _state.update { it.copy(toastMessage = "Nothing to undo in this chat") }
            return
        }
        val userMessages = _state.value.messages.filter { it.type == "user" }
        if (userMessages.isEmpty()) {
            _state.update { it.copy(toastMessage = "Nothing to undo in this chat") }
            return
        }
        val currentRevertId = _state.value.stagedRevertMessageId
        val target = if (currentRevertId == null) {
            userMessages.lastOrNull()
        } else {
            val idx = userMessages.indexOfFirst { it.id == currentRevertId }
            if (idx > 0) userMessages[idx - 1] else null
        }
        if (target == null) {
            _state.update { it.copy(toastMessage = "Already at the first message") }
            return
        }
        undoToMessage(target.id, target.text, revertFiles = true)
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
            feedback.hapticTick(_state.value.settings.hapticFeedback)
            runCatching { api.interruptSession(sid) }
                .onSuccess { _state.update { it.copy(toastMessage = "Stopped") } }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
        }
    }

    fun openSessionDiff() {
        _state.update { it.copy(screen = AppScreen.DIFF, showDiffSheet = false) }
        refreshDiffs()
    }

    fun refreshDiffs(contextLines: Int = 3) {
        viewModelScope.launch {
            _state.update { it.copy(isLoadingDiffs = true) }
            try {
                val sid = _state.value.currentSession?.id
                val dir = effectiveDir()
                val sessionDiffDef = async {
                    if (sid == null) return@async emptyList()
                    val userMsgs = _state.value.messages.filter { it.type == "user" && !it.id.startsWith("local_") }
                    val firstId = userMsgs.firstOrNull()?.id
                    val lastId = userMsgs.lastOrNull()?.id
                    // Fetch full session diff across turns when >= 2 user turns exist; otherwise fetch default session diff
                    val full = if (firstId != null && lastId != null && firstId != lastId) {
                        runCatching {
                            api.getSessionDiff(
                                sessionId = sid,
                                directory = dir,
                                fromMessageId = firstId,
                                toMessageId = lastId,
                                contextLines = contextLines,
                            )
                        }.getOrDefault(emptyList())
                    } else {
                        emptyList()
                    }
                    full.ifEmpty {
                        runCatching {
                            api.getSessionDiff(
                                sessionId = sid,
                                directory = dir,
                                contextLines = contextLines,
                            )
                        }.getOrDefault(emptyList())
                    }
                }
                val vcsDiffDef = async {
                    runCatching {
                        api.getVcsDiff(
                            directory = dir,
                            mode = "git",
                            contextLines = contextLines,
                        )
                    }.getOrDefault(emptyList())
                }
                _state.update {
                    it.copy(
                        sessionDiffs = sessionDiffDef.await(),
                        vcsDiffs = vcsDiffDef.await(),
                    )
                }
            } finally {
                _state.update { it.copy(isLoadingDiffs = false) }
            }
        }
    }


    /**
     * Merges a pending optimistic `local_...` user message into a fresh server snapshot.
     * - Drops `local_...` as soon as the server snapshot includes the matching user message.
     * - If the server hasn't persisted the user turn yet, inserts it BEFORE any trailing
     *   assistant message created after the prompt (never appending a user bubble after the AI reply).
     */
    private fun mergeOptimisticUserMessage(
        serverMsgs: List<ChatMessage>,
        currentMsgs: List<ChatMessage>,
        isSessionActive: Boolean,
    ): List<ChatMessage> {
        val localUser = currentMsgs.lastOrNull { it.type == "user" && it.id.startsWith("local_") }
            ?: return serverMsgs
        if (!isSessionActive) return serverMsgs

        val localNorm = com.darkboyjyoti.opencode.data.MemoryManager.stripMemoryBlock(localUser.text).trim()
        val serverUserCount = serverMsgs.count { it.type == "user" }
        val currentUserCount = currentMsgs.count { it.type == "user" }
        if (serverUserCount >= currentUserCount) return serverMsgs

        val alreadyPersisted = serverMsgs.takeLast(6).any { m ->
            if (m.type != "user") return@any false
            val norm = com.darkboyjyoti.opencode.data.MemoryManager.stripMemoryBlock(m.text).trim()
            norm == localNorm || (localNorm.isNotEmpty() && norm.endsWith(localNorm))
        }
        if (alreadyPersisted) return serverMsgs

        // Insert before any trailing assistant reply that started after this prompt
        val insertIdx = serverMsgs.indexOfLast { it.type == "user" }.let { lastUserIdx ->
            val afterLastUser = if (lastUserIdx >= 0) lastUserIdx + 1 else 0
            val trailingIdx = (afterLastUser until serverMsgs.size).firstOrNull { idx ->
                val m = serverMsgs[idx]
                m.type == "assistant" && (m.createdMs <= 0L || m.createdMs >= localUser.createdMs - 10_000L)
            }
            trailingIdx ?: serverMsgs.size
        }
        return serverMsgs.toMutableList().apply { add(insertIdx, localUser) }
    }

    private suspend fun loadMessages(sessionId: String, resetPagination: Boolean = false) {
        val page = runCatching { api.getSessionMessagesPage(sessionId, limit = 25, cursor = null) }.getOrNull() ?: return
        val sessionForms = runCatching { api.listPendingForms(sessionId) }.getOrNull()
        if (_state.value.currentSession?.id == sessionId) {
            var cachedPair: Pair<List<ChatMessage>, String?>? = null
            _state.update { st ->
                val updatedForms = if (sessionForms != null) {
                    st.pendingForms.filterNot { it.sessionID == sessionId } + sessionForms
                } else {
                    st.pendingForms
                }
                val latestIds = page.messages.map { it.id }.toSet()
                val mergedBase = if (resetPagination || st.messages.isEmpty()) {
                    currentMessagesNextCursor = page.nextCursor
                    page.messages
                } else {
                    // Keep only older paginated messages strictly preceding the latest page so
                    // transient local error/system rows at the tail are never hoisted to the top.
                    val firstLatestIdx = st.messages.indexOfFirst { it.id in latestIds }
                    val olderKept = if (firstLatestIdx > 0) {
                        st.messages.subList(0, firstLatestIdx)
                            .filter { !it.id.startsWith("local_") && it.id !in latestIds }
                    } else {
                        emptyList()
                    }
                    if (olderKept.isEmpty()) {
                        currentMessagesNextCursor = page.nextCursor
                        page.messages
                    } else {
                        olderKept + page.messages
                    }
                }
                // Preserve optimistic "local_..." user prompt in its proper position (NEVER after an AI reply)
                val nextMsgs = mergeOptimisticUserMessage(mergedBase, st.messages, sessionId in st.activeSessionIds)
                val hasMore = currentMessagesNextCursor != null && nextMsgs.isNotEmpty()
                cachedPair = nextMsgs to currentMessagesNextCursor
                if (st.messages == nextMsgs && st.pendingForms == updatedForms && st.hasMoreMessages == hasMore) {
                    st
                } else {
                    val prevRestartIds = st.messages
                        .filter { it.type == "user" && it.text.trimStart().startsWith("The server restarted while you were working") }
                        .map { it.id }
                        .toSet()
                    val hasNewServerRestart = !resetPagination &&
                        st.currentSession?.id == sessionId &&
                        st.messages.isNotEmpty() &&
                        nextMsgs.any { m ->
                            m.type == "user" &&
                                m.id !in prevRestartIds &&
                                m.text.trimStart().startsWith("The server restarted while you were working")
                        }
                    val prevBgIds = st.messages
                        .filter { it.type == "user" && it.text.trimStart().startsWith("<background-result") }
                        .map { it.id }
                        .toSet()
                    val childSubs = st.sessions.filter { it.parentID == sessionId }
                    val newUnmatchedBgToast = if (!resetPagination && st.currentSession?.id == sessionId && st.messages.isNotEmpty()) {
                        nextMsgs.lastOrNull { m ->
                            if (m.type != "user" || m.id in prevBgIds) return@lastOrNull false
                            val t = m.text.trimStart()
                            if (!t.startsWith("<background-result")) return@lastOrNull false
                            val attrId = Regex("""(?:session_id|sessionId|id)="([^"]+)"""").find(t)?.groupValues?.getOrNull(1)
                            val sesId = Regex("""\bses_[A-Za-z0-9_-]+""").find(t)?.value
                            val matchedSub = childSubs.any { sub ->
                                (!attrId.isNullOrBlank() && sub.id == attrId) ||
                                    (!sesId.isNullOrBlank() && sub.id == sesId) ||
                                    (sub.title?.trim().orEmpty().let { title -> title.length >= 3 && t.contains(title, ignoreCase = true) })
                            }
                            !matchedSub
                        }?.let { m ->
                            val t = m.text.trimStart()
                            val kind = Regex("""kind="([^"]+)"""").find(t)?.groupValues?.getOrNull(1)
                                ?.replaceFirstChar { it.uppercase() } ?: "Background task"
                            val stateTag = Regex("""state="([^"]+)"""").find(t)?.groupValues?.getOrNull(1) ?: "completed"
                            "$kind · $stateTag"
                        }
                    } else null
                    val nextToast = when {
                        hasNewServerRestart -> "Server restarted · resumed"
                        newUnmatchedBgToast != null -> newUnmatchedBgToast
                        else -> st.toastMessage
                    }
                    st.copy(
                        messages = nextMsgs,
                        pendingForms = updatedForms,
                        hasMoreMessages = hasMore,
                        toastMessage = nextToast,
                    )
                }
            }
            cachedPair?.let { pair ->
                synchronized(sessionMessagesCache) {
                    sessionMessagesCache[sessionId] = pair
                }
            }
        }
    }

    fun loadOlderMessages() {
        val stNow = _state.value
        val sid = stNow.currentSession?.id ?: return
        val cursor = currentMessagesNextCursor ?: return
        if (stNow.isLoadingOlderMessages || stNow.isLoadingFullHistory || stNow.isLoadingMessages) return
        if (loadOlderMessagesJob?.isActive == true || !stNow.hasMoreMessages) return
        val owner = activeDraftKey()
        _state.update { it.copy(isLoadingOlderMessages = true, olderPageFailed = false) }
        loadOlderMessagesJob = viewModelScope.launch {
            try {
                val page = api.getSessionMessagesPage(sid, limit = 30, cursor = cursor)
                coroutineContext.ensureActive()
                if (activeDraftKey() != owner) return@launch
                if (page.nextCursor == cursor) {
                    _state.update { it.copy(isLoadingOlderMessages = false, olderPageFailed = true) }
                    return@launch
                }
                var cachedPair: Pair<List<ChatMessage>, String?>? = null
                _state.update { st ->
                    val existingIds = st.messages.map { it.id }.toSet()
                    val older = page.messages.filter { it.id !in existingIds }
                    if (older.isEmpty() && page.nextCursor == null) {
                        currentMessagesNextCursor = null
                        cachedPair = st.messages to null
                        st.copy(hasMoreMessages = false, isLoadingOlderMessages = false)
                    } else {
                        val combined = older + st.messages
                        currentMessagesNextCursor = page.nextCursor
                        cachedPair = combined to page.nextCursor
                        st.copy(
                            messages = combined,
                            hasMoreMessages = page.nextCursor != null,
                            isLoadingOlderMessages = false,
                        )
                    }
                }
                cachedPair?.let { pair ->
                    synchronized(sessionMessagesCache) {
                        sessionMessagesCache[sid] = pair
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (activeDraftKey() == owner) {
                    _state.update { it.copy(isLoadingOlderMessages = false, olderPageFailed = true) }
                }
            }
        }
    }

    fun loadAllOlderMessages() {
        val stNow = _state.value
        val sid = stNow.currentSession?.id ?: return
        val initialCursor = currentMessagesNextCursor
        if (initialCursor == null) {
            if (stNow.hasMoreMessages) {
                _state.update { it.copy(hasMoreMessages = false, fullHistoryLoadFailed = false) }
            }
            return
        }
        if (stNow.isLoadingOlderMessages || stNow.isLoadingFullHistory || stNow.isLoadingMessages) return
        loadOlderMessagesJob?.cancel()
        loadOlderMessagesJob = viewModelScope.launch {
            _state.update { it.copy(isLoadingFullHistory = true, fullHistoryLoadFailed = false, olderPageFailed = false) }
            var cursor: String? = initialCursor
            val seenCursors = HashSet<String>()
            var failed = false
            try {
                while (cursor != null) {
                    if (_state.value.currentSession?.id != sid) return@launch
                    if (!seenCursors.add(cursor)) {
                        failed = true
                        break
                    }
                    val page = runCatching {
                        api.getSessionMessagesPage(sid, limit = 200, cursor = cursor)
                    }.getOrNull()
                    coroutineContext.ensureActive()
                    if (page == null) {
                        failed = true
                        break
                    }
                    var cachedPair: Pair<List<ChatMessage>, String?>? = null
                    var sessionChanged = false
                    _state.update { st ->
                        if (st.currentSession?.id != sid) {
                            sessionChanged = true
                            return@update st
                        }
                        val existingIds = st.messages.map { it.id }.toSet()
                        val older = page.messages.filter { it.id !in existingIds }
                        val nextCursor = page.nextCursor
                        currentMessagesNextCursor = nextCursor
                        if (older.isEmpty()) {
                            cachedPair = st.messages to nextCursor
                            st.copy(hasMoreMessages = nextCursor != null)
                        } else {
                            val combined = older + st.messages
                            cachedPair = combined to nextCursor
                            st.copy(
                                messages = combined,
                                hasMoreMessages = nextCursor != null,
                            )
                        }
                    }
                    if (sessionChanged) return@launch
                    cachedPair?.let { pair ->
                        synchronized(sessionMessagesCache) { sessionMessagesCache[sid] = pair }
                    }
                    cursor = page.nextCursor
                }
                if (_state.value.currentSession?.id == sid) {
                    if (failed) {
                        _state.update { it.copy(fullHistoryLoadFailed = true) }
                    } else {
                        currentMessagesNextCursor = null
                        _state.update { st ->
                            if (st.currentSession?.id == sid) st.copy(hasMoreMessages = false) else st
                        }
                    }
                }
            } catch (_: Exception) {
                if (_state.value.currentSession?.id == sid) {
                    _state.update { it.copy(fullHistoryLoadFailed = true) }
                }
            } finally {
                if (_state.value.currentSession?.id == sid) {
                    _state.update { it.copy(isLoadingFullHistory = false) }
                }
            }
        }
    }

    // ── Sending Prompts & / Slash Commands ───────────────────────────────────

    fun openBtwModal(initialQuestion: String = "") {
        val session = _state.value.currentSession
        if (session == null) {
            _state.update { it.copy(toastMessage = "Open a session first to use /btw") }
            return
        }
        val clean = initialQuestion.trim()
        if (clean.isNotEmpty()) {
            askBtwQuestion(clean)
        } else {
            btwJob?.cancel()
            _state.update {
                it.copy(
                    btwModal = BtwModalState(
                        visible = true,
                        question = "",
                        answer = "",
                        isLoading = false,
                        error = null,
                    )
                )
            }
        }
    }

    fun askBtwQuestion(rawQuestion: String) {
        val question = rawQuestion.trim()
        if (question.isEmpty()) return
        val session = _state.value.currentSession
        if (session == null) {
            _state.update { it.copy(toastMessage = "Open a session first to use /btw") }
            return
        }
        btwJob?.cancel()
        _state.update {
            it.copy(
                btwModal = BtwModalState(
                    visible = true,
                    question = question,
                    answer = "",
                    isLoading = true,
                    error = null,
                )
            )
        }
        btwJob = viewModelScope.launch {
            runCatching {
                api.generateSideQuestion(
                    sessionId = session.id,
                    question = question,
                    directory = session.location?.directory,
                )
            }.onSuccess { answer ->
                _state.update {
                    it.copy(
                        btwModal = it.btwModal.copy(
                            visible = true,
                            question = question,
                            answer = answer.ifBlank { "_(Empty response)_" },
                            isLoading = false,
                            error = null,
                        )
                    )
                }
            }.onFailure { e ->
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update {
                    it.copy(
                        btwModal = it.btwModal.copy(
                            visible = true,
                            question = question,
                            isLoading = false,
                            error = e.message ?: "Failed to answer /btw question",
                        )
                    )
                }
            }
        }
    }

    fun resetBtwToInput() {
        btwJob?.cancel()
        _state.update {
            it.copy(
                btwModal = BtwModalState(
                    visible = true,
                    question = "",
                    answer = "",
                    isLoading = false,
                    error = null,
                )
            )
        }
    }

    fun dismissBtwModal() {
        btwJob?.cancel()
        btwJob = null
        _state.update { it.copy(btwModal = BtwModalState(visible = false)) }
    }

    fun submitInput(rawInput: String) {
        val text = rawInput.trim()
        val attachments = _state.value.pendingAttachments
        if (text.isEmpty() && attachments.isEmpty()) return

        if (isKnownSlashCommand(text)) {
            handleSlashCommand(text)
            return
        }
        if (_state.value.isSending || _state.value.attachmentProgress != null) return
        if (_state.value.stagedRevertMessageId != null) {
            _state.update { it.copy(stagedRevertMessageId = null) }
        }

        val draftKeyBefore = activeDraftKey()
        val sendServer = _state.value.settings.activeServerId
        val sendUrl = api.baseUrl
        _state.update { it.copy(isSending = true) }
        viewModelScope.launch {
            if (sseJob?.isActive != true) {
                startSseLoop()
            }
            val hadSessionBefore = _state.value.currentSession != null
            val session = ensureActiveSession() ?: run {
                _state.update { it.copy(isSending = false,
                    pendingComposerInsert = if (draftKeyBefore == activeDraftKey()) text else it.pendingComposerInsert) }
                return@launch
            }
            val rootSessionId = session.parentID?.takeIf { it.isNotBlank() } ?: session.id
            if (!hadSessionBefore) {
                com.darkboyjyoti.opencode.data.MemoryManager.bindNewChatPreferenceToSession(getApplication(), rootSessionId)
            }
            com.darkboyjyoti.opencode.data.MemoryManager.setActiveSessionId(rootSessionId)
            val memoryPrefix = com.darkboyjyoti.opencode.data.MemoryManager.buildTurnOneInjection(getApplication(), rootSessionId)
            if (_state.value.settings.activeServerId != sendServer || api.baseUrl != sendUrl ||
                _state.value.currentSession?.id != session.id) {
                _state.update { it.copy(isSending = false) }
                return@launch
            }
            pendingStreamClear = false
            pendingMarkIdleSessionId = null
            val sendKey = activeDraftKey(session.id)
            val submitted = attachments.mapTo(hashSetOf()) { it.id }
            val remaining = _state.value.pendingAttachments.filterNot { it.id in submitted }
            updateDraftAttachments(sendKey, remaining)
            if (getDraftText(sendKey) == rawInput) updateDraftText(sendKey, "")
            _liveStream.value = "" to ""
            feedback.hapticTick(_state.value.settings.hapticFeedback)
            feedback.playSendPop(_state.value.settings.soundFeedback)
            val promptText = text.ifBlank { "Please inspect the attached file(s)." }
            val payloadText = if (memoryPrefix != null) memoryPrefix + promptText else promptText
            val optimistic = ChatMessage(
                id = "local_${System.currentTimeMillis()}",
                type = "user",
                createdMs = System.currentTimeMillis(),
                text = promptText,
                attachments = attachments,
            )
            _state.update {
                it.copy(
                    isSending = true,
                    streamingText = "",
                    streamingReasoning = "",
                    pendingAttachments = remaining,
                    messages = it.messages + optimistic,
                )
            }
            _userSubmitNonce.value = _userSubmitNonce.value + 1
            runCatching { api.sendPrompt(session.id, payloadText, attachments) }
                .onSuccess {
                    if (memoryPrefix != null) {
                        com.darkboyjyoti.opencode.data.MemoryManager.markInjected(getApplication(), rootSessionId)
                    }
                    if (sendKey != activeDraftKey()) {
                        _state.update { it.copy(isSending = false) }
                        return@onSuccess
                    }
                    _state.update { it.copy(isSending = false, activeSessionIds = it.activeSessionIds + session.id) }
                    startActivePollingFallback(session.id)
                }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    val retry = (attachments + getDraftAttachments(sendKey)).distinctBy { it.id }
                    updateDraftAttachments(sendKey, retry)
                    val currentText = getDraftText(sendKey)
                    if (currentText.isBlank()) updateDraftText(sendKey, text)
                    if (sendKey != activeDraftKey()) {
                        _state.update { it.copy(isSending = false) }
                        return@onFailure
                    }
                    _state.update { it.copy(
                        isSending = false,
                        messages = it.messages.filterNot { m -> m.id == optimistic.id },
                        errorMessage = "Send failed: ${e.message}",
                        draftsLoadedVersion = it.draftsLoadedVersion + 1,
                        pendingAttachments = retry,
                    ) }
                }
        }
    }

    private fun isKnownSlashCommand(text: String): Boolean {
        if (!text.startsWith("/")) return false
        val firstToken = text.removePrefix("/").trimStart().split(Regex("\\s+"), limit = 2).firstOrNull().orEmpty()
        // Treat file paths (e.g. /storage/..., /sdcard/..., /data/...) as regular chat messages.
        if (firstToken.isBlank() || '/' in firstToken) return false
        val cmd = firstToken.lowercase()
        val builtin = setOf(
            "new", "btw", "undo", "revert", "redo", "connect", "auth", "login",
            "models", "model", "agents", "agent", "mcp", "mcps", "skills",
            "plugin", "plugins", "settings", "config", "diff", "files", "file", "fm",
            "abort", "stop", "fork", "compact", "reload", "shell", "sh", "help",
        )
        if (cmd in builtin) return true
        return _state.value.allSlashCommands.any { it.name.equals(cmd, ignoreCase = true) }
    }

    private fun handleSlashCommand(input: String) {
        val parts = input.removePrefix("/").trim().split(Regex("\\s+"), limit = 2)
        val cmd = parts[0].lowercase()
        val arg = parts.getOrNull(1)?.trim().orEmpty()

        when (cmd) {
            "new" -> createNewSession(arg.ifBlank { null })
            "btw" -> openBtwModal(arg)
            "undo", "revert" -> openUndoPicker()
            "redo" -> redoRevert()
            "connect", "auth", "login" -> navigate(AppScreen.CONNECT)
            "models", "model" -> toggleModelPicker(true)
            "agents", "agent" -> toggleAgentPicker(true)
            "mcp", "mcps" -> navigate(AppScreen.MCPS)
            "skills" -> navigate(AppScreen.SKILLS)
            "plugin", "plugins" -> openPluginsManager(arg)
            "settings", "config" -> navigate(AppScreen.SETTINGS)
            "diff" -> openSessionDiff()
            "files", "file", "fm" -> openChatFilesModal(arg)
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
                        .onSuccess {
                            _state.update { it.copy(toastMessage = "Running: $arg") }
                            startActivePollingFallback(session.id)
                        }
                        .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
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
                            startActivePollingFallback(session.id)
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
        // If reopening after background kill and user hits Send before metadata sync finishes, restore first.
        val pending = pendingSessionRestore
        if (pending != null && pending.serverId == _state.value.settings.activeServerId) {
            val resolved = _state.value.sessions.firstOrNull { it.id == pending.sessionId }
                ?: runCatching { api.listSessions() }.getOrNull()?.firstOrNull { it.id == pending.sessionId }
            if (resolved != null) {
                pendingSessionRestore = null
                selectSession(resolved)
                return resolved
            }
            pendingSessionRestore = null
        }
        val owner = activeDraftKey()
        val chosenModel = _state.value.activeModelInfo?.let {
            ModelRef(id = it.id, providerID = it.providerID)
        }
        return runCatching {
            api.createSession(directory = effectiveDir(), model = chosenModel)
        }.onSuccess { created ->
            if (owner != activeDraftKey()) return null
            val synced = if (created.model == null && chosenModel != null) {
                created.copy(model = chosenModel)
            } else {
                created
            }
            migrateDraft(activeDraftKey(null), activeDraftKey(synced.id))
            _state.update { it.copy(sessions = listOf(synced) + it.sessions, currentSession = synced) }
        }.onFailure { e ->
            _state.update { it.copy(errorMessage = "Could not create session: ${e.message}") }
        }.getOrNull()
    }

    // ── Providers / Connect (API Key, OAuth, Command, External) ──────────────

    fun connectProviderKey(integrationId: String, apiKey: String) {
        if (apiKey.isBlank()) return
        viewModelScope.launch {
            runCatching {
                api.connectIntegrationKey(integrationId, apiKey, _state.value.settings.workingDirectory)
            }.onSuccess {
                feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                _state.update { it.copy(toastMessage = "Connected $integrationId") }
                refreshAllMetadata()
            }.onFailure { e ->
                _state.update { it.copy(errorMessage = "Connect failed: ${e.message}") }
            }
        }
    }

    fun startProviderOAuth(integration: IntegrationInfo, method: IntegrationMethodInfo) {
        viewModelScope.launch {
            val dir = _state.value.settings.workingDirectory
            runCatching {
                api.startIntegrationOAuth(integration.id, integration.name, method.id, dir)
            }.onSuccess { attempt ->
                _state.update { it.copy(oauthAttempt = attempt) }
                if (attempt.mode == "auto") {
                    startOAuthPolling(attempt)
                }
            }.onFailure { e ->
                _state.update { it.copy(errorMessage = "OAuth start failed: ${e.message}") }
            }
        }
    }

    private fun startOAuthPolling(attempt: OAuthAttemptState) {
        oauthPollJob?.cancel()
        oauthPollJob = viewModelScope.launch {
            val dir = _state.value.settings.workingDirectory
            repeat(90) {
                delay(2000)
                val cur = _state.value.oauthAttempt ?: return@launch
                if (cur.attemptId != attempt.attemptId) return@launch
                val (status, err) = runCatching {
                    api.getIntegrationOAuthStatus(attempt.integrationId, attempt.attemptId, dir)
                }.getOrDefault("pending" to null)

                if (status == "complete") {
                    feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                    _state.update {
                        it.copy(
                            oauthAttempt = null,
                            toastMessage = "Connected ${attempt.integrationName}!",
                        )
                    }
                    refreshAllMetadata()
                    return@launch
                } else if (status == "failed" || status == "error") {
                    _state.update {
                        it.copy(oauthAttempt = cur.copy(status = "failed", error = err ?: "Authorization failed"))
                    }
                    return@launch
                }
            }
        }
    }

    fun completeProviderOAuth(codeOrUrl: String?) {
        val attempt = _state.value.oauthAttempt ?: return
        viewModelScope.launch {
            val dir = _state.value.settings.workingDirectory
            runCatching {
                api.completeIntegrationOAuth(attempt.integrationId, attempt.attemptId, codeOrUrl, dir)
            }.onSuccess {
                oauthPollJob?.cancel()
                feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                _state.update {
                    it.copy(
                        oauthAttempt = null,
                        toastMessage = "Connected ${attempt.integrationName}!",
                    )
                }
                refreshAllMetadata()
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        oauthAttempt = attempt.copy(error = e.message ?: "Verification failed"),
                        errorMessage = "Auth complete failed: ${e.message}",
                    )
                }
            }
        }
    }

    fun dismissOAuthAttempt() {
        val attempt = _state.value.oauthAttempt
        oauthPollJob?.cancel()
        _state.update { it.copy(oauthAttempt = null) }
        if (attempt != null && attempt.status == "pending") {
            viewModelScope.launch {
                api.cancelIntegrationOAuth(attempt.integrationId, attempt.attemptId, _state.value.settings.workingDirectory)
            }
        }
    }

    fun connectProviderExternal(integration: IntegrationInfo, method: IntegrationMethodInfo) {
        viewModelScope.launch {
            runCatching {
                api.connectIntegrationExternal(integration.id, method.id, _state.value.settings.workingDirectory)
            }.onSuccess {
                feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                _state.update { it.copy(toastMessage = "Connected ${integration.name}") }
                refreshAllMetadata()
            }.onFailure { e ->
                _state.update { it.copy(errorMessage = "Connect failed: ${e.message}") }
            }
        }
    }

    fun startProviderCommand(integration: IntegrationInfo, method: IntegrationMethodInfo) {
        viewModelScope.launch {
            runCatching {
                api.startIntegrationCommand(integration.id, method.id, _state.value.settings.workingDirectory)
            }.onSuccess {
                _state.update { it.copy(toastMessage = "Started CLI auth for ${integration.name}") }
                delay(2000)
                refreshAllMetadata()
            }.onFailure { e ->
                _state.update { it.copy(errorMessage = "CLI auth failed: ${e.message}") }
            }
        }
    }

    // ── Agents, Models, Skills, MCPs, Permissions, Settings ──────────────────

    fun selectAgent(agent: AgentInfo) {
        toggleAgentPicker(false)
        viewModelScope.launch {
            val session = ensureActiveSession() ?: return@launch
            runCatching {
                api.switchAgent(session.id, agent.id)
                // If this agent has a configured default model in OpenCode, sync it immediately
                agent.model?.let { agentModel ->
                    runCatching { api.switchModel(session.id, agentModel) }
                }
            }
                .onSuccess {
                    feedback.hapticTick(_state.value.settings.hapticFeedback)
                    _state.update { st ->
                        val updatedSession = st.currentSession?.let { cur ->
                            if (cur.id == session.id) cur.copy(
                                agent = agent.id,
                                model = agent.model ?: cur.model,
                            ) else cur
                        }
                        st.copy(
                            currentSession = updatedSession,
                            toastMessage = "Agent -> ${agent.name}",
                        )
                    }
                    refreshSessionsOnly()
                }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
        }
    }

    fun selectModel(model: ModelInfo) {
        toggleModelPicker(false)
        viewModelScope.launch {
            val session = ensureActiveSession() ?: return@launch
            val currentVariant = _state.value.currentSession?.model?.variant
            val keepVariant = if (currentVariant != null && currentVariant in model.variants) currentVariant else null
            val ref = ModelRef(id = model.id, providerID = model.providerID, variant = keepVariant)
            runCatching { api.switchModel(session.id, ref) }
                .onSuccess {
                    feedback.hapticTick(_state.value.settings.hapticFeedback)
                    _state.update { it.copy(toastMessage = "Model -> ${model.name.ifBlank { model.id }}") }
                    refreshSessionsOnly()
                }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
        }
    }

    fun selectVariant(variant: String?) {
        toggleVariantPicker(false)
        viewModelScope.launch {
            val session = ensureActiveSession() ?: return@launch
            val st = _state.value
            val curModel = st.currentSession?.model
            val activeInfo = st.activeModelInfo
            val modelId = curModel?.id ?: activeInfo?.modelID ?: activeInfo?.id ?: st.resolvedModelLabel
            val providerId = curModel?.providerID ?: activeInfo?.providerID ?: "opencode"
            val ref = ModelRef(id = modelId, providerID = providerId, variant = variant)
            runCatching { api.switchModel(session.id, ref) }
                .onSuccess {
                    feedback.hapticTick(st.settings.hapticFeedback)
                    val label = variant?.replaceFirstChar { it.uppercase() } ?: "Default"
                    _state.update { it.copy(toastMessage = "Effort -> $label") }
                    refreshSessionsOnly()
                }
                .onFailure { e -> _state.update { it.copy(errorMessage = "Effort switch failed: ${e.message}") } }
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

    fun replyPermission(req: PermissionRequest, decision: String, message: String? = null) {
        viewModelScope.launch {
            feedback.hapticTick(_state.value.settings.hapticFeedback)
            runCatching { api.replyPermission(req.sessionID, req.id, decision, message) }
                .onSuccess {
                    _state.update { st ->
                        st.copy(pendingPermissions = st.pendingPermissions.filterNot { it.id == req.id })
                    }
                }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
        }
    }

    fun submitFormReply(form: PendingForm, answer: kotlinx.serialization.json.JsonObject) {
        viewModelScope.launch {
            feedback.hapticConfirm(_state.value.settings.hapticFeedback)
            runCatching { api.replyToForm(form.sessionID, form.id, answer) }
                .onSuccess {
                    _state.update { st ->
                        st.copy(
                            pendingForms = st.pendingForms.filterNot { it.id == form.id },
                            activeSessionIds = st.activeSessionIds + form.sessionID,
                            toastMessage = "Answer submitted",
                        )
                    }
                    startActivePollingFallback(form.sessionID)
                    scheduleMessageRefresh(form.sessionID)
                }
                .onFailure { e ->
                    _state.update { it.copy(errorMessage = "Submit failed: ${e.message}") }
                }
        }
    }

    fun cancelForm(form: PendingForm) {
        viewModelScope.launch {
            feedback.hapticTick(_state.value.settings.hapticFeedback)
            runCatching { api.cancelForm(form.sessionID, form.id, "Skipped by user") }
                .onSuccess {
                    _state.update { st ->
                        st.copy(
                            pendingForms = st.pendingForms.filterNot { it.id == form.id },
                            toastMessage = "Question skipped",
                        )
                    }
                    scheduleMessageRefresh(form.sessionID)
                }
                .onFailure { e ->
                    _state.update { it.copy(errorMessage = "Skip failed: ${e.message}") }
                }
        }
    }

    fun deleteSavedPermission(id: String) {
        viewModelScope.launch {
            runCatching { api.deleteSavedPermission(id) }
                .onSuccess {
                    _state.update { st ->
                        st.copy(savedPermissions = st.savedPermissions.filterNot { it.id == id })
                    }
                }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
        }
    }

    fun updateServerShell(shellPath: String) {
        viewModelScope.launch {
            runCatching { api.patchConfigShell(shellPath) }
                .onSuccess {
                    _state.update { it.copy(toastMessage = "Updated OpenCode shell config") }
                    refreshOpenCodeSettings()
                }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.message) } }
        }
    }

    fun refreshMcps() {
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            _state.update { it.copy(isRefreshingMcps = true) }
            try {
                val dir = effectiveDir()
                val list = runCatching { api.listMcpServers(dir) }.getOrDefault(emptyList())
                val res = runCatching { api.listMcpResources(dir) }.getOrDefault(emptyList())
                val remaining = 1_000L - (System.currentTimeMillis() - startedAt)
                if (remaining > 0L) delay(remaining)
                _state.update { it.copy(mcpServers = list, mcpResources = res) }
            } finally {
                _state.update { it.copy(isRefreshingMcps = false) }
            }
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
                feedback.hapticTick(_state.value.settings.hapticFeedback)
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
                if (isRemote) api.addRemoteMcp(name.trim(), target.trim(), dir)
                else api.addLocalMcp(name.trim(), target.trim().split(Regex("\\s+")).filter { it.isNotBlank() }, dir)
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

    fun refreshSkillsAndCommands(silent: Boolean = false) {
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            if (!silent) _state.update { it.copy(isRefreshingSkills = true) }
            try {
                val dir = effectiveDir()
                val skills = runCatching { api.listSkills(dir) }.getOrDefault(emptyList())
                var cmds = runCatching { api.listCommands(dir) }.getOrDefault(emptyList())
                if (!silent) {
                    val remaining = 1_000L - (System.currentTimeMillis() - startedAt)
                    if (remaining > 0L) delay(remaining)
                }
                _state.update { it.copy(skills = skills, serverCommands = cmds) }
                if (cmds.isEmpty() && _state.value.connection == ConnectionState.CONNECTED) {
                    delay(1500L)
                    cmds = runCatching { api.listCommands(dir) }.getOrDefault(emptyList())
                    if (cmds.isNotEmpty()) {
                        _state.update { it.copy(serverCommands = cmds) }
                    }
                }
            } finally {
                _state.update { it.copy(isRefreshingSkills = false) }
            }
        }
    }

    fun refreshOpenCodeSettings() {
        viewModelScope.launch {
            _state.update { it.copy(isRefreshingSettings = true) }
            try {
                val dir = effectiveDir()
                val raw = runCatching { api.getConfigRaw(dir) }.getOrDefault("Server offline")
                val integrations = runCatching { api.listIntegrations(dir) }.getOrDefault(emptyList())
                val savedPerms = runCatching { api.listSavedPermissions() }.getOrDefault(emptyList())
                _state.update {
                    it.copy(
                        rawConfigJson = raw,
                        integrations = integrations,
                        savedPermissions = savedPerms,
                    )
                }
            } finally {
                _state.update { it.copy(isRefreshingSettings = false) }
            }
        }
    }

    // ── Folder-Wise Sessions & Project Browser ───────────────────────────────

    fun openFolderPicker() {
        val startPath = effectiveDir()
        _state.update { it.copy(screen = AppScreen.FOLDERS, showFolderPicker = false, folderBrowsePath = startPath) }
        browseFolder(startPath)
        viewModelScope.launch {
            val projs = runCatching { api.listProjects() }.getOrDefault(emptyList())
            if (projs.isNotEmpty()) _state.update { it.copy(projects = projs) }
        }
    }

    fun closeFolderPicker() {
        _state.update { it.copy(showFolderPicker = false, screen = AppScreen.CHAT) }
    }

    fun openChatFilesModal(subPath: String = "") {
        val baseDir = effectiveDir().trim()
        val cleanSub = subPath.trim()
        val targetDir = when {
            cleanSub.isBlank() -> baseDir
            cleanSub.startsWith("/") || (cleanSub.length >= 2 && cleanSub[1] == ':') -> cleanSub
            baseDir.isBlank() -> cleanSub
            else -> {
                val sep = if (baseDir.contains("\\")) "\\" else "/"
                "${baseDir.trimEnd('/', '\\')}$sep${cleanSub.trimStart('/', '\\')}"
            }
        }
        _state.update { it.copy(showChatFilesModal = true) }
        browseFolder(targetDir)
    }

    fun closeChatFilesModal() {
        _state.update { it.copy(showChatFilesModal = false) }
    }

    private val folderScrollPositions = HashMap<String, Pair<Int, Int>>()

    fun saveFolderScrollPosition(path: String, firstVisibleIndex: Int, firstVisibleOffset: Int) {
        val key = path.trim()
        if (key.isNotBlank()) {
            folderScrollPositions[key] = firstVisibleIndex to firstVisibleOffset
        }
    }

    fun getFolderScrollPosition(path: String): Pair<Int, Int> {
        return folderScrollPositions[path.trim()] ?: (0 to 0)
    }

    fun browseFolder(path: String, showRefreshedToast: Boolean = false) {
        val clean = path.trim().ifBlank { effectiveDir() }
        val switchingDir = _state.value.folderBrowsePath.trim() != clean
        _state.update {
            it.copy(
                folderBrowsePath = clean,
                isRefreshingFolder = true,
                folderEntryMeta = if (switchingDir) emptyMap() else it.folderEntryMeta,
            )
        }
        viewModelScope.launch {
            val (resolvedDir, entries) = runCatching {
                api.listDirectoryResolved(path = clean, directory = clean)
            }.getOrDefault(null to emptyList())
            var resolvedTarget = clean
            _state.update { st ->
                val nextPath = st.folderBrowsePath.ifBlank { resolvedDir.orEmpty() }
                resolvedTarget = nextPath
                st.copy(
                    folderBrowsePath = nextPath,
                    folderBrowseEntries = entries,
                    isRefreshingFolder = false,
                    toastMessage = if (showRefreshedToast) "Refreshed" else st.toastMessage,
                )
            }
            if (resolvedTarget.isNotBlank() && entries.isNotEmpty()) {
                fetchFolderEntryMeta(resolvedTarget)
            }
        }
    }

    private fun fetchFolderEntryMeta(targetPath: String) {
        viewModelScope.launch {
            val isWindows = targetPath.contains("\\")
            val cmd = if (isWindows) {
                "powershell -NoProfile -Command \"Get-ChildItem -Force | ForEach-Object { '{0}|{1}|{2}' -f ([DateTimeOffset]\$_.LastWriteTimeUtc).ToUnixTimeSeconds(), \$(if(\$_.PSIsContainer){0}else{\$_.Length}), \$_.Name }\""
            } else {
                "stat -c '%Y|%s|%n' -- * .* 2>/dev/null || stat -f '%m|%z|%N' -- * .* 2>/dev/null || true"
            }
            val (_, out, _) = runCatching {
                runShellWithOutput(targetPath, cmd, timeoutMs = 12_000L)
            }.getOrDefault(Triple(false, "", null))
            if (out.isBlank()) return@launch
            val map = HashMap<String, FsEntryMeta>()
            out.lineSequence().forEach { rawLine ->
                val line = rawLine.trim()
                if (line.isEmpty()) return@forEach
                val p1 = line.indexOf('|')
                val p2 = if (p1 > 0) line.indexOf('|', p1 + 1) else -1
                if (p1 > 0 && p2 > p1) {
                    val mtime = line.substring(0, p1).toLongOrNull() ?: 0L
                    val size = line.substring(p1 + 1, p2).toLongOrNull() ?: 0L
                    val name = line.substring(p2 + 1).trim().trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
                    if (name.isNotBlank() && name != "." && name != "..") {
                        map[name] = FsEntryMeta(sizeBytes = size, modifiedEpochSec = mtime)
                    }
                }
            }
            if (map.isNotEmpty()) {
                _state.update { st ->
                    if (st.folderBrowsePath.trim() == targetPath.trim()) {
                        st.copy(folderEntryMeta = map)
                    } else st
                }
            }
        }
    }

    private suspend fun runFolderShellCommand(
        effectiveParent: String,
        command: String,
        timeoutMs: Long = 20_000L,
    ): Pair<Boolean, String?> {
        val dirArg = effectiveParent.takeIf { it.isNotBlank() }
        var usedDir = dirArg
        val run = try {
            api.createShellCommand(
                command = command,
                cwd = dirArg,
                directory = dirArg,
                timeoutMs = timeoutMs,
            )
        } catch (firstErr: Exception) {
            if (dirArg != null) {
                usedDir = null
                api.createShellCommand(
                    command = command,
                    cwd = null,
                    directory = null,
                    timeoutMs = timeoutMs,
                )
            } else {
                throw firstErr
            }
        }
        val terminalStatuses = setOf("exited", "completed", "failed", "killed", "error", "timed_out")
        var info: OpenCodeApi.ShellRunInfo? = run
        val maxPolls = ((timeoutMs / 150L).toInt()).coerceIn(30, 120)
        repeat(maxPolls) {
            val st = info?.status?.lowercase().orEmpty()
            if (st in terminalStatuses) return@repeat
            delay(150)
            info = api.getShellInfo(run.id, directory = usedDir) ?: info
        }
        val finalStatus = info?.status?.lowercase().orEmpty()
        val code = info?.exitCode
        if (finalStatus in setOf("exited", "completed") && (code == null || code == 0)) {
            return true to null
        }
        val out = api.getShellOutput(run.id, 0L, directory = usedDir)?.output?.trim().orEmpty()
        val reason = out.lineSequence().firstOrNull { it.isNotBlank() }
            ?: if (code != null) "exit $code" else if (finalStatus.isNotBlank()) finalStatus else "timeout"
        return false to reason
    }

    fun createFolderInBrowser(parentPath: String, folderName: String) {
        val cleanName = folderName.trim().trimEnd('/', '\\')
        if (cleanName.isBlank() || cleanName.contains("..") || cleanName.startsWith("/") || cleanName.startsWith("\\")) {
            _state.update { it.copy(toastMessage = "Invalid folder name") }
            return
        }
        val effectiveParent = parentPath.trim().ifBlank { _state.value.folderBrowsePath.trim().ifBlank { effectiveDir() } }
        val isWindows = effectiveParent.contains("\\")
        val sep = if (isWindows) "\\" else "/"
        val targetPath = when {
            effectiveParent.isBlank() -> cleanName
            effectiveParent.endsWith("/") || effectiveParent.endsWith("\\") -> "$effectiveParent$cleanName"
            else -> "$effectiveParent$sep$cleanName"
        }
        val mkdirCmd = if (isWindows) {
            val safeWin = targetPath.replace("\"", "")
            "mkdir \"$safeWin\""
        } else {
            val safePosix = targetPath.replace("'", "'\\''")
            "mkdir -p -- '$safePosix' && [ -d '$safePosix' ]"
        }
        viewModelScope.launch {
            try {
                val (ok, reason) = runFolderShellCommand(effectiveParent, mkdirCmd, timeoutMs = 15_000L)
                if (ok) {
                    feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                    _state.update { it.copy(toastMessage = "Created folder: $cleanName") }
                    browseFolder(effectiveParent)
                } else {
                    _state.update { it.copy(toastMessage = "Could not create folder: ${reason ?: "error"}") }
                }
            } catch (e: Exception) {
                _state.update { it.copy(toastMessage = "Create folder failed: ${e.message ?: "error"}") }
            }
        }
    }

    fun renameFolderInBrowser(parentPath: String, oldFolderPath: String, newFolderName: String) {
        val cleanName = newFolderName.trim().trimEnd('/', '\\')
        if (cleanName.isBlank() || cleanName.contains("..") || cleanName.contains("/") || cleanName.contains("\\")) {
            _state.update { it.copy(toastMessage = "Invalid folder name") }
            return
        }
        val effectiveParent = parentPath.trim().ifBlank { _state.value.folderBrowsePath.trim().ifBlank { effectiveDir() } }
        val rawOld = oldFolderPath.trim().trimEnd('/', '\\')
        val isWindows = rawOld.contains("\\") || effectiveParent.contains("\\")
        val sep = if (isWindows) "\\" else "/"
        val oldClean = when {
            rawOld.isBlank() -> ""
            rawOld.startsWith("/") || (rawOld.length >= 2 && rawOld[1] == ':') -> rawOld
            effectiveParent.isBlank() -> rawOld
            else -> "${effectiveParent.trimEnd('/', '\\')}$sep$rawOld"
        }
        if (oldClean.isBlank()) {
            _state.update { it.copy(toastMessage = "Invalid folder path") }
            return
        }
        val oldName = oldClean.substringAfterLast('/').substringAfterLast('\\')
        if (cleanName == oldName) return
        val parentOfOld = run {
            val idx = maxOf(oldClean.lastIndexOf('/'), oldClean.lastIndexOf('\\'))
            if (idx > 0) oldClean.substring(0, idx) else if (idx == 0) "/" else effectiveParent
        }
        val newTargetPath = when {
            parentOfOld.isBlank() -> cleanName
            parentOfOld.endsWith("/") || parentOfOld.endsWith("\\") -> "$parentOfOld$cleanName"
            else -> "$parentOfOld$sep$cleanName"
        }
        val mvCmd = if (isWindows) {
            val safeOld = oldClean.replace("\"", "")
            val safeNew = cleanName.replace("\"", "")
            "ren \"$safeOld\" \"$safeNew\""
        } else {
            val safeOld = oldClean.replace("'", "'\\''")
            val safeNew = newTargetPath.replace("'", "'\\''")
            "mv -- '$safeOld' '$safeNew' && [ -d '$safeNew' ]"
        }
        viewModelScope.launch {
            try {
                val (ok, reason) = runFolderShellCommand(effectiveParent, mvCmd, timeoutMs = 15_000L)
                if (ok) {
                    feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                    if (_state.value.activeWorkingDir.trim().trimEnd('/', '\\').equals(oldClean, ignoreCase = isWindows)) {
                        prefs.setWorkingDirectory(newTargetPath)
                        _state.update { it.copy(activeWorkingDir = newTargetPath) }
                    }
                    _state.update { it.copy(toastMessage = "Renamed folder to $cleanName") }
                    browseFolder(effectiveParent)
                } else {
                    _state.update { it.copy(toastMessage = "Could not rename folder: ${reason ?: "error"}") }
                }
            } catch (e: Exception) {
                _state.update { it.copy(toastMessage = "Rename folder failed: ${e.message ?: "error"}") }
            }
        }
    }

    fun deleteFolderInBrowser(parentPath: String, folderPath: String, folderName: String) {
        val effectiveParent = parentPath.trim().ifBlank { _state.value.folderBrowsePath.trim().ifBlank { effectiveDir() } }
        val rawTarget = folderPath.trim().trimEnd('/', '\\')
        val isWindows = rawTarget.contains("\\") || effectiveParent.contains("\\")
        val sep = if (isWindows) "\\" else "/"
        val targetClean = when {
            rawTarget.isBlank() -> ""
            rawTarget.startsWith("/") || (rawTarget.length >= 2 && rawTarget[1] == ':') -> rawTarget
            effectiveParent.isBlank() -> rawTarget
            else -> "${effectiveParent.trimEnd('/', '\\')}$sep$rawTarget"
        }
        val isDriveRoot = targetClean.length == 2 && targetClean[1] == ':'
        if (targetClean.isBlank() || targetClean == "/" || targetClean == "\\" || isDriveRoot) {
            _state.update { it.copy(toastMessage = "Cannot delete root directory") }
            return
        }
        val displayName = folderName.trim().trimEnd('/', '\\')
            .ifBlank { targetClean.substringAfterLast('/').substringAfterLast('\\') }
        val rmCmd = if (isWindows) {
            val safeWin = targetClean.replace("\"", "")
            "rmdir /s /q \"$safeWin\""
        } else {
            val safePosix = targetClean.replace("'", "'\\''")
            "chmod -R u+w -- '$safePosix' 2>/dev/null; rm -rf -- '$safePosix' && [ ! -e '$safePosix' ]"
        }
        viewModelScope.launch {
            try {
                val (ok, reason) = runFolderShellCommand(effectiveParent, rmCmd, timeoutMs = 30_000L)
                if (ok) {
                    feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                    val wasActive = _state.value.activeWorkingDir.trim().trimEnd('/', '\\')
                        .equals(targetClean, ignoreCase = isWindows)
                    if (wasActive && effectiveParent.isNotBlank()) {
                        prefs.setWorkingDirectory(effectiveParent)
                    }
                    _state.update { st ->
                        st.copy(
                            activeWorkingDir = if (wasActive && effectiveParent.isNotBlank()) effectiveParent else st.activeWorkingDir,
                            folderBrowseEntries = st.folderBrowseEntries.filterNot { entry ->
                                val eName = entry.name.trim().trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
                                val ePath = entry.path.trim().trimEnd('/', '\\')
                                eName.equals(displayName, ignoreCase = isWindows) ||
                                    ePath.equals(targetClean, ignoreCase = isWindows)
                            },
                            toastMessage = "Deleted folder: $displayName",
                        )
                    }
                    browseFolder(effectiveParent)
                } else {
                    _state.update { it.copy(toastMessage = "Could not delete folder: ${reason ?: "error"}") }
                }
            } catch (e: Exception) {
                _state.update { it.copy(toastMessage = "Delete folder failed: ${e.message ?: "error"}") }
            }
        }
    }

    // ── File Manager Uploads ─────────────────────────────────────────────────

    private data class UploadPlanFile(
        val uri: Uri,
        val relativePath: List<String>,
        val sizeBytes: Long?,
    )

    private data class UploadPlan(
        val dirs: List<List<String>>,
        val files: List<UploadPlanFile>,
    )

    private var uploadJob: Job? = null

    private fun uploadDestinationPath(): String =
        _state.value.folderBrowsePath.trim().ifBlank { effectiveDir().trim() }

    private fun uploadShellParent(destination: String): String =
        destination.takeIf { it.startsWith("/") || (it.length >= 2 && it[1] == ':') } ?: ""

    private fun uploadPathsEqual(a: String, b: String): Boolean {
        val left = a.trim().trimEnd('/', '\\')
        val right = b.trim().trimEnd('/', '\\')
        return left.equals(right, ignoreCase = isWindowsUploadPath(a) || isWindowsUploadPath(b))
    }

    private fun queryOpenableMeta(resolver: ContentResolver, uri: Uri): Pair<String?, Long?> {
        val result: Pair<String?, Long?>? = runCatching {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { c ->
                if (!c.moveToFirst()) return@use null
                val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                val name = if (nameIdx >= 0 && !c.isNull(nameIdx)) c.getString(nameIdx) else null
                val size = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx).takeIf { it >= 0L } else null
                name to size
            }
        }.getOrNull()
        return result ?: (null to null)
    }

    private fun treeRootDocumentUri(treeUri: Uri): Uri? = runCatching {
        DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
    }.getOrNull()

    fun prepareFileUpload(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (uploadJob?.isActive == true || _state.value.uploadProgress != null) {
            showToast("Upload already in progress")
            return
        }
        val destination = uploadDestinationPath()
        viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            val files = withContext(Dispatchers.IO) {
                uris.mapIndexed { index, uri ->
                    val meta = queryOpenableMeta(resolver, uri)
                    val rawName = meta.first?.takeIf { it.isNotBlank() }
                        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                        ?: "file"
                    val fallback = if (uris.size > 1) "file_${index + 1}" else "file"
                    PickedUploadFile(
                        uri = uri.toString(),
                        name = safeUploadName(rawName, fallback = fallback),
                        sizeBytes = meta.second,
                    )
                }
            }
            _state.update {
                it.copy(
                    pendingUpload = PendingUpload(
                        kind = UploadKind.FILES,
                        destinationPath = destination,
                        files = files,
                    ),
                )
            }
        }
    }

    fun prepareFolderUpload(treeUri: Uri) {
        if (uploadJob?.isActive == true || _state.value.uploadProgress != null) {
            showToast("Upload already in progress")
            return
        }
        val destination = uploadDestinationPath()
        viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            val folderName = withContext(Dispatchers.IO) {
                val documentUri = treeRootDocumentUri(treeUri) ?: treeUri
                val meta = queryOpenableMeta(resolver, documentUri)
                val fallback = treeUri.lastPathSegment
                    ?.substringAfterLast(':')
                    ?.substringAfterLast('/')
                    ?.takeIf { it.isNotBlank() }
                safeUploadName(meta.first ?: fallback ?: "folder", fallback = "folder")
            }
            _state.update {
                it.copy(
                    pendingUpload = PendingUpload(
                        kind = UploadKind.FOLDER,
                        destinationPath = destination,
                        folderTreeUri = treeUri.toString(),
                        folderName = folderName,
                    ),
                )
            }
        }
    }

    fun dismissPendingUpload() {
        _state.update { it.copy(pendingUpload = null) }
    }

    fun cancelUpload() {
        uploadJob?.cancel()
    }

    fun startPendingUpload(policy: UploadConflictPolicy) {
        val pending = _state.value.pendingUpload ?: return
        if (uploadJob?.isActive == true || _state.value.uploadProgress != null) {
            _state.update { it.copy(pendingUpload = null, toastMessage = "Upload already in progress") }
            return
        }
        _state.update { it.copy(pendingUpload = null) }
        uploadJob = viewModelScope.launch {
            var succeeded = 0
            var skipped = 0
            var failed = 0
            var cancelled = false
            var fatalError: String? = null
            var displayFolderName = pending.folderName
            val destination = pending.destinationPath
            val isWindows = isWindowsUploadPath(destination)
            val shellParent = uploadShellParent(destination)
            val resolver = getApplication<Application>().contentResolver
            val exists: suspend (String) -> Boolean = { path ->
                remoteUploadPathExists(shellParent, path, isWindows)
            }
            _state.update {
                it.copy(
                    uploadProgress = UploadProgress(
                        kind = pending.kind,
                        destinationPath = destination,
                        folderName = pending.folderName,
                        totalFiles = if (pending.kind == UploadKind.FILES) pending.files.size else 0,
                        fraction = if (pending.kind == UploadKind.FILES && pending.files.isNotEmpty()) 0f else null,
                    ),
                )
            }
            try {
                if (pending.kind == UploadKind.FILES) {
                    val total = pending.files.size
                    pending.files.forEachIndexed { index, file ->
                        currentCoroutineContext().ensureActive()
                        val target = resolveUploadTargetPath(
                            parentPath = destination,
                            fileName = file.name,
                            policy = policy,
                            isWindows = isWindows,
                            isDir = false,
                            exists = exists,
                        )
                        if (target == null) {
                            skipped++
                            publishUploadProgress(
                                pending.kind, destination, displayFolderName, "",
                                index + 1, total, 0L, file.sizeBytes,
                            )
                            return@forEachIndexed
                        }
                        publishUploadProgress(
                            pending.kind, destination, displayFolderName, file.name,
                            index, total, 0L, file.sizeBytes,
                        )
                        val error = uploadContentUriToPath(
                            resolver = resolver,
                            uri = Uri.parse(file.uri),
                            targetPath = target,
                            isWindows = isWindows,
                            shellParent = shellParent,
                            declaredSize = file.sizeBytes,
                        ) { uploaded, totalBytes ->
                            publishUploadProgress(
                                pending.kind, destination, displayFolderName, file.name,
                                index, total, uploaded, totalBytes,
                            )
                        }
                        if (error == null) succeeded++ else failed++
                        publishUploadProgress(
                            pending.kind, destination, displayFolderName, "",
                            index + 1, total, 0L, null,
                        )
                    }
                } else {
                    val treeUriString = pending.folderTreeUri
                    if (treeUriString.isNullOrBlank()) throw IOException("No folder selected")
                    val treeUri = Uri.parse(treeUriString)
                    val plan = withContext(Dispatchers.IO) { buildFolderUploadPlan(resolver, treeUri) }
                    val total = plan.files.size
                    publishUploadProgress(
                        pending.kind, destination, displayFolderName, "",
                        0, total, 0L, null,
                    )
                    val rootResolution = resolveUploadRootDir(
                        parentPath = destination,
                        folderName = pending.folderName,
                        policy = policy,
                        isWindows = isWindows,
                        exists = exists,
                    )
                    val rootPath = rootResolution.path
                    displayFolderName = rootPath.trimEnd('/', '\\')
                        .substringAfterLast('/')
                        .substringAfterLast('\\')
                        .ifBlank { pending.folderName }
                    publishUploadProgress(
                        pending.kind, destination, displayFolderName, "",
                        0, total, 0L, null,
                    )
                    createUploadDirectory(shellParent, rootPath, isWindows)
                    for (dirRel in plan.dirs) {
                        currentCoroutineContext().ensureActive()
                        val dirPath = joinUploadPath(rootPath, dirRel, isWindows)
                        createUploadDirectory(shellParent, dirPath, isWindows)
                    }
                    plan.files.forEachIndexed { index, file ->
                        currentCoroutineContext().ensureActive()
                        val parentRel = file.relativePath.dropLast(1)
                        val fileName = file.relativePath.last()
                        val parentPath = joinUploadPath(rootPath, parentRel, isWindows)
                        val target = resolveUploadTargetPath(
                            parentPath = parentPath,
                            fileName = fileName,
                            policy = policy,
                            isWindows = isWindows,
                            isDir = false,
                            exists = exists,
                        )
                        if (target == null) {
                            skipped++
                            publishUploadProgress(
                                pending.kind, destination, displayFolderName, "",
                                index + 1, total, 0L, file.sizeBytes,
                            )
                            return@forEachIndexed
                        }
                        publishUploadProgress(
                            pending.kind, destination, displayFolderName, fileName,
                            index, total, 0L, file.sizeBytes,
                        )
                        val error = uploadContentUriToPath(
                            resolver = resolver,
                            uri = file.uri,
                            targetPath = target,
                            isWindows = isWindows,
                            shellParent = shellParent,
                            declaredSize = file.sizeBytes,
                        ) { uploaded, totalBytes ->
                            publishUploadProgress(
                                pending.kind, destination, displayFolderName, fileName,
                                index, total, uploaded, totalBytes,
                            )
                        }
                        if (error == null) succeeded++ else failed++
                        publishUploadProgress(
                            pending.kind, destination, displayFolderName, "",
                            index + 1, total, 0L, null,
                        )
                    }
                }
            } catch (_: CancellationException) {
                cancelled = true
            } catch (e: Exception) {
                fatalError = e.message ?: "error"
            } finally {
                if (succeeded > 0) feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                val message = uploadResultMessage(
                    kind = pending.kind,
                    folderName = displayFolderName.takeIf { it.isNotBlank() },
                    succeeded = succeeded,
                    skipped = skipped,
                    failed = failed,
                    cancelled = cancelled,
                    error = fatalError,
                )
                _state.update { it.copy(uploadProgress = null, toastMessage = message) }
                val current = _state.value.folderBrowsePath.trim()
                if (uploadPathsEqual(current, destination)) {
                    browseFolder(destination)
                }
                uploadJob = null
            }
        }
    }

    private fun publishUploadProgress(
        kind: UploadKind,
        destinationPath: String,
        folderName: String,
        currentFileName: String,
        completedFiles: Int,
        totalFiles: Int,
        uploadedBytes: Long,
        fileTotalBytes: Long?,
    ) {
        val fileFraction = fileTotalBytes?.takeIf { it > 0L }?.let {
            (uploadedBytes.toFloat() / it.toFloat()).coerceIn(0f, 1f)
        }
        val fraction = if (totalFiles > 0) {
            val completed = completedFiles.coerceIn(0, totalFiles).toFloat()
            ((completed + (fileFraction ?: 0f)) / totalFiles.toFloat()).coerceIn(0f, 1f)
        } else null
        _state.update { st ->
            if (st.uploadProgress == null) {
                st
            } else {
                st.copy(
                    uploadProgress = UploadProgress(
                        kind = kind,
                        destinationPath = destinationPath,
                        folderName = folderName,
                        currentFileName = currentFileName,
                        completedFiles = completedFiles.coerceIn(0, maxOf(totalFiles, 0)),
                        totalFiles = totalFiles,
                        currentFileUploadedBytes = uploadedBytes,
                        currentFileTotalBytes = fileTotalBytes ?: 0L,
                        fraction = fraction,
                    ),
                )
            }
        }
    }

    private suspend fun remoteUploadPathExists(shellParent: String, path: String, isWindows: Boolean): Boolean {
        val cmd = if (isWindows) windowsExistsCommand(path) else posixExistsCommand(path)
        val (ok, out, _) = runShellWithOutput(shellParent, cmd, timeoutMs = 15_000L, pollDelayMs = 40L)
        return ok && out.contains("${UPLOAD_EXISTS_MARKER}1")
    }

    private suspend fun createUploadDirectory(shellParent: String, path: String, isWindows: Boolean) {
        val cmd = if (isWindows) windowsMkdirCommand(path) else posixMkdirCommand(path)
        val (ok, _, err) = runShellWithOutput(shellParent, cmd, timeoutMs = 20_000L, pollDelayMs = 40L)
        if (!ok) throw IOException("Cannot create folder: ${err ?: "error"}")
    }

    private fun buildFolderUploadPlan(resolver: ContentResolver, treeUri: Uri): UploadPlan {
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        val dirs = mutableListOf<List<String>>()
        val files = mutableListOf<UploadPlanFile>()
        val visited = mutableSetOf<String>()
        val stack = java.util.ArrayDeque<Pair<String, List<String>>>()
        stack.addLast(rootId to emptyList())
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        while (stack.isNotEmpty()) {
            val (docId, relDir) = stack.removeLast()
            if (!visited.add(docId)) continue
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val cursor = resolver.query(childrenUri, projection, null, null, null)
                ?: throw IOException("Cannot read selected folder")
            cursor.use { c ->
                val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                if (idIdx < 0) throw IOException("Invalid folder listing")
                while (c.moveToNext()) {
                    val childId = if (c.isNull(idIdx)) null else c.getString(idIdx)
                    if (childId.isNullOrBlank()) continue
                    val rawName = if (nameIdx >= 0 && !c.isNull(nameIdx)) c.getString(nameIdx) else null
                    val cleanName = safeUploadName(rawName ?: "file")
                    val mime = if (mimeIdx >= 0 && !c.isNull(mimeIdx)) c.getString(mimeIdx) else null
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    val childRel = relDir + cleanName
                    if (isDir) {
                        dirs += childRel
                        stack.addLast(childId to childRel)
                    } else {
                        val size = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) {
                            c.getLong(sizeIdx).takeIf { it >= 0L }
                        } else null
                        val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                        files += UploadPlanFile(childUri, childRel, size)
                    }
                }
            }
        }
        return UploadPlan(dirs, files)
    }

    private suspend fun uploadContentUriToPath(
        resolver: ContentResolver,
        uri: Uri,
        targetPath: String,
        isWindows: Boolean,
        shellParent: String,
        declaredSize: Long?,
        onProgress: (Long, Long?) -> Unit,
    ): String? {
        val tempPath = uploadTempPath(
            targetPath,
            isWindows,
            UUID.randomUUID().toString().replace("-", ""),
        )
        val chunkLimit = uploadChunkLimitBytes(isWindows)
        val buffer = ByteArray(chunkLimit)
        var stream: InputStream? = null
        try {
            val opened = withContext(Dispatchers.IO) { resolver.openInputStream(uri) }
                ?: return "Cannot open selected file"
            stream = opened
            var append = false
            var wroteAny = false
            var uploaded = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = withContext(Dispatchers.IO) {
                    var total = 0
                    while (total < buffer.size) {
                        val n = opened.read(buffer, total, buffer.size - total)
                        if (n < 0) break
                        total += n
                    }
                    total
                }
                if (read <= 0) break
                val base64Chunk = Base64.encodeToString(buffer, 0, read, Base64.NO_WRAP)
                val cmd = uploadChunkCommand(tempPath, base64Chunk, append, isWindows)
                val (ok, _, err) = runShellWithOutput(
                    shellParent,
                    cmd,
                    timeoutMs = 45_000L,
                    pollDelayMs = 40L,
                )
                if (!ok) return err ?: "chunk write failed"
                append = true
                wroteAny = true
                uploaded += read.toLong()
                onProgress(uploaded, declaredSize)
            }
            if (!wroteAny) {
                val emptyCmd = if (isWindows) {
                    windowsCreateEmptyUploadCommand(tempPath)
                } else {
                    posixCreateEmptyUploadCommand(tempPath)
                }
                val (ok, _, err) = runShellWithOutput(
                    shellParent,
                    emptyCmd,
                    timeoutMs = 20_000L,
                    pollDelayMs = 40L,
                )
                if (!ok) return err ?: "empty file create failed"
            }
            currentCoroutineContext().ensureActive()
            val finalizeCmd = if (isWindows) {
                windowsFinalizeUploadCommand(tempPath, targetPath)
            } else {
                posixFinalizeUploadCommand(tempPath, targetPath)
            }
            val (ok, _, err) = runShellWithOutput(
                shellParent,
                finalizeCmd,
                timeoutMs = 30_000L,
                pollDelayMs = 40L,
            )
            if (!ok) return err ?: "finalize failed"
            return null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return e.message ?: "error"
        } finally {
            withContext(NonCancellable) {
                runCatching {
                    withContext(Dispatchers.IO) {
                        runCatching { stream?.close() }
                    }
                }
                runCatching {
                    val cleanupCmd = if (isWindows) {
                        windowsCleanupUploadCommand(tempPath)
                    } else {
                        posixCleanupUploadCommand(tempPath)
                    }
                    runShellWithOutput(
                        shellParent,
                        cleanupCmd,
                        timeoutMs = 15_000L,
                        pollDelayMs = 40L,
                    )
                }
            }
        }
    }

    private suspend fun runShellWithOutput(
        effectiveParent: String,
        command: String,
        timeoutMs: Long = 30_000L,
        pollDelayMs: Long = 150L,
    ): Triple<Boolean, String, String?> {
        val dirArg = effectiveParent.takeIf { it.isNotBlank() }
        var usedDir = dirArg
        val run = try {
            api.createShellCommand(
                command = command,
                cwd = dirArg,
                directory = dirArg,
                timeoutMs = timeoutMs,
            )
        } catch (firstErr: Exception) {
            if (dirArg != null) {
                usedDir = null
                api.createShellCommand(
                    command = command,
                    cwd = null,
                    directory = null,
                    timeoutMs = timeoutMs,
                )
            } else {
                throw firstErr
            }
        }
        val terminalStatuses = setOf("exited", "completed", "failed", "killed", "error", "timed_out")
        var info: OpenCodeApi.ShellRunInfo? = run
        val pollWaitMs = pollDelayMs.coerceAtLeast(1L)
        val maxPolls = ((timeoutMs / pollWaitMs).toInt()).coerceIn(30, 6000)
        repeat(maxPolls) {
            val st = info?.status?.lowercase().orEmpty()
            if (st in terminalStatuses) return@repeat
            delay(pollWaitMs)
            info = api.getShellInfo(run.id, directory = usedDir) ?: info
        }
        val sb = StringBuilder()
        var cursor = 0L
        repeat(64) {
            val chunk = api.getShellOutput(run.id, cursor, directory = usedDir) ?: return@repeat
            if (chunk.output.isNotEmpty()) sb.append(chunk.output)
            if (chunk.cursor <= cursor || chunk.output.isEmpty()) return@repeat
            cursor = chunk.cursor
        }
        val fullOut = sb.toString()
        val finalStatus = info?.status?.lowercase().orEmpty()
        val code = info?.exitCode
        if (finalStatus in setOf("exited", "completed") && (code == null || code == 0)) {
            return Triple(true, fullOut, null)
        }
        val reason = fullOut.lineSequence().firstOrNull { it.isNotBlank() }
            ?: if (code != null) "exit $code" else if (finalStatus.isNotBlank()) finalStatus else "timeout"
        return Triple(false, fullOut, reason)
    }

    private fun isLikelyTextBytes(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return true
        val sampleLen = minOf(bytes.size, 8192)
        var controlCount = 0
        for (i in 0 until sampleLen) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) return false
            if (b < 0x08 || (b in 0x0E..0x1F && b != 0x1B)) controlCount++
        }
        if (controlCount > sampleLen * 0.10) return false
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes, 0, sampleLen))
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun guessMimeType(fileName: String, fallbackBinary: Boolean = true): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val knownWebMime = when (ext) {
            "html", "htm" -> "text/html"
            "xhtml", "xht" -> "application/xhtml+xml"
            "mht", "mhtml" -> "multipart/related"
            "css" -> "text/css"
            "js", "mjs", "cjs" -> "application/javascript"
            "json" -> "application/json"
            "svg" -> "image/svg+xml"
            "webp" -> "image/webp"
            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            "ttf" -> "font/ttf"
            "otf" -> "font/otf"
            else -> null
        }
        if (knownWebMime != null) return knownWebMime
        val detected = if (ext.isNotBlank()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        } else null
        return detected ?: if (fallbackBinary) "*/*" else "text/plain"
    }

    private fun isExplicitExternalMediaMime(mime: String): Boolean {
        val m = mime.lowercase()
        return m.startsWith("image/") ||
            m.startsWith("video/") ||
            m.startsWith("audio/") ||
            m == "application/pdf" ||
            m == "application/vnd.android.package-archive"
    }

    private var openFileJob: Job? = null

    fun cancelOpenFile() {
        openFileJob?.cancel()
        openFileJob = null
        _state.update {
            it.copy(
                openingFilePath = null,
                openingFileProgress = null,
                openingFileFraction = null,
                toastMessage = "Cancelled",
            )
        }
    }

    private fun formatTransferBytes(bytes: Long): String {
        return when {
            bytes < 1024L -> "${bytes} B"
            bytes < 1024L * 1024L -> String.format("%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    private fun tryResolveDirectLocalFile(fullPath: String): File? {
        if (!api.isLocalServer()) return null
        val app = getApplication<Application>()
        val candidates = mutableListOf<File>()
        candidates += File(fullPath)
        if (fullPath.startsWith("/sdcard/")) {
            candidates += File("/storage/emulated/0/" + fullPath.removePrefix("/sdcard/"))
        } else if (fullPath.startsWith("/storage/self/primary/")) {
            candidates += File("/storage/emulated/0/" + fullPath.removePrefix("/storage/self/primary/"))
        }

        if (fullPath.startsWith("/")) {
            candidates += File(standaloneRuntime.rootfsDir, fullPath.trimStart('/'))
        }
        val authority = "${app.packageName}.fileprovider"
        for (cand in candidates) {
            val resolved = runCatching { cand.canonicalFile }.getOrElse { cand }
            if (resolved.exists() && resolved.isFile && resolved.canRead()) {
                val shareable = runCatching {
                    FileProvider.getUriForFile(app, authority, resolved)
                }.isSuccess
                if (shareable) return resolved
            }
        }
        return null
    }

    private fun isFileLikelyText(file: File): Boolean {
        val buf = ByteArray(8192)
        val n = FileInputStream(file).use { it.read(buf) }
        if (n <= 0) return true
        return isLikelyTextBytes(if (n == buf.size) buf else buf.copyOf(n))
    }

    private fun preparePreviewDirAndCheckSpace(requiredBytes: Long): Pair<File?, String?> {
        val dir = File(getApplication<Application>().cacheDir, "preview")
        if (!dir.exists()) dir.mkdirs()
        val maxAgeMins = _state.value.settings.previewCacheMaxAgeMinutes
        if (maxAgeMins > 0) {
            val cutoff = System.currentTimeMillis() - maxAgeMins.toLong() * 60_000L
            dir.listFiles()?.forEach { f ->
                if (f.lastModified() < cutoff) f.deleteRecursively()
            }
        }
        if (requiredBytes > 0L) {
            var avail = runCatching { StatFs(dir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
            if (avail < requiredBytes + 64L * 1024L * 1024L) {
                // Free all cached previews first before giving up
                dir.listFiles()?.forEach { it.deleteRecursively() }
                avail = runCatching { StatFs(dir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
            }
            if (avail < requiredBytes + 32L * 1024L * 1024L) {
                return null to "Not enough storage (${formatTransferBytes(requiredBytes)} needed, ${formatTransferBytes(avail)} free)"
            }
        }
        return dir to null
    }

    private fun updateOpenFileProgress(fullPath: String, downloaded: Long, total: Long) {
        val fraction = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
        val label = if (total > 0L) {
            val pct = ((downloaded * 100L) / total).coerceIn(0L, 100L)
            "Loading $pct% • ${formatTransferBytes(downloaded)} / ${formatTransferBytes(total)}"
        } else {
            "Loading ${formatTransferBytes(downloaded)}..."
        }
        _state.update { st ->
            if (st.openingFilePath == fullPath) {
                st.copy(openingFileProgress = label, openingFileFraction = fraction)
            } else st
        }
    }

    private suspend fun tryStreamViaLoopbackHttp(
        parentDir: String,
        fullPath: String,
        fileSize: Long,
        tmpFile: File,
    ): Boolean {
        if (!api.isLocalServer()) return false
        val token = UUID.randomUUID().toString().replace("-", "")
        val safePosix = fullPath.replace("'", "'\\''")
        val pyCode =
            "import http.server,os,sys;" +
            "p,t=sys.argv[1],sys.argv[2];" +
            "\nclass H(http.server.BaseHTTPRequestHandler):" +
            "\n def log_message(s,*a):pass" +
            "\n def do_GET(s):" +
            "\n  if s.path!='/'+t:s.send_response(403);s.end_headers();return" +
            "\n  st=os.stat(p);s.send_response(200);" +
            "s.send_header('Content-Type','application/octet-stream');" +
            "s.send_header('Content-Length',str(st.st_size));s.end_headers()" +
            "\n  with open(p,'rb') as f:" +
            "\n   while True:" +
            "\n    b=f.read(65536)" +
            "\n    if not b:break" +
            "\n    s.wfile.write(b)" +
            "\nsrv=http.server.HTTPServer(('127.0.0.1',0),H);srv.timeout=25;" +
            "print('OPENCODE_STREAM_PORT='+str(srv.server_address[1]),flush=True);" +
            "srv.handle_request();srv.server_close()"
        val nodeCode =
            "const http=require('http'),fs=require('fs');" +
            "const p=process.argv[1],t=process.argv[2];" +
            "const st=fs.statSync(p);" +
            "const s=http.createServer((req,res)=>{if(req.url!=='/'+t){res.writeHead(403);res.end();return;}" +
            "res.writeHead(200,{'Content-Type':'application/octet-stream','Content-Length':st.size});" +
            "fs.createReadStream(p,{highWaterMark:65536}).pipe(res);" +
            "res.on('finish',()=>{s.close();process.exit(0);});});" +
            "s.listen(0,'127.0.0.1',()=>console.log('OPENCODE_STREAM_PORT='+s.address().port));" +
            "setTimeout(()=>process.exit(0),30000).unref();"
        val pyQuoted = pyCode.replace("'", "'\\''")
        val nodeQuoted = nodeCode.replace("'", "'\\''")
        val cmd = "if command -v python3 >/dev/null 2>&1; then python3 -u -c '$pyQuoted' '$safePosix' '$token'; " +
            "elif command -v node >/dev/null 2>&1; then node -e '$nodeQuoted' '$safePosix' '$token'; " +
            "else echo OPENCODE_STREAM_UNAVAILABLE; fi"
        val dirArg = parentDir.takeIf { it.isNotBlank() }
        var shellId: String? = null
        return try {
            val run = api.createShellCommand(command = cmd, cwd = dirArg, directory = dirArg, timeoutMs = 600_000L)
            shellId = run.id
            val terminalStatuses = setOf("exited", "completed", "failed", "killed", "error", "timed_out")
            val portRegex = Regex("OPENCODE_STREAM_PORT=(\\d+)")
            var port: Int? = null
            var cursor = 0L
            val outBuf = StringBuilder()
            repeat(35) {
                currentCoroutineContext().ensureActive()
                val chunk = api.getShellOutput(run.id, cursor, directory = dirArg)
                if (chunk != null && chunk.output.isNotEmpty()) {
                    outBuf.append(chunk.output)
                    if (chunk.cursor > cursor) cursor = chunk.cursor
                }
                val text = outBuf.toString()
                val match = portRegex.find(text)
                if (match != null) {
                    port = match.groupValues[1].toIntOrNull()
                    return@repeat
                }
                if (text.contains("OPENCODE_STREAM_UNAVAILABLE")) return@repeat
                val info = api.getShellInfo(run.id, directory = dirArg)
                if (info != null && info.status.lowercase() in terminalStatuses) return@repeat
                delay(120)
            }
            val resolvedPort = port ?: return false
            api.streamDownloadToFile(
                url = "http://127.0.0.1:$resolvedPort/$token",
                destFile = tmpFile,
                expectedBytes = fileSize,
            ) { done, total ->
                updateOpenFileProgress(fullPath, done, total)
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        } finally {
            shellId?.let { id -> runCatching { api.killShell(id, directory = dirArg) } }
        }
    }

    private suspend fun streamViaShellChunks(
        parentDir: String,
        fullPath: String,
        isWindows: Boolean,
        fileSize: Long,
        tmpFile: File,
    ): String? {
        val safePosix = fullPath.replace("'", "'\\''")
        val safeWin = fullPath.replace("'", "''")
        val chunkBytes = 1024L * 1024L // 1 MB raw -> ~1.33 MB base64 per chunk, constant low RAM
        val totalChunks = if (fileSize <= 0L) 1L else ((fileSize + chunkBytes - 1L) / chunkBytes)
        var downloaded = 0L
        return withContext(Dispatchers.IO) {
            FileOutputStream(tmpFile).use { out ->
                for (chunkIdx in 0L until totalChunks) {
                    currentCoroutineContext().ensureActive()
                    val offset = chunkIdx * chunkBytes
                    val cmd = if (isWindows) {
                        "powershell -NoProfile -Command \"" +
                            "\$fs=[IO.File]::OpenRead('$safeWin'); " +
                            "try { \$fs.Seek($offset,[IO.SeekOrigin]::Begin)|Out-Null; " +
                            "\$b=New-Object byte[] $chunkBytes; " +
                            "\$n=\$fs.Read(\$b,0,$chunkBytes); " +
                            "if(\$n -gt 0){[Convert]::ToBase64String(\$b,0,\$n)} } finally { \$fs.Dispose() }\""
                    } else {
                        "dd if='$safePosix' bs=1048576 skip=$chunkIdx count=1 2>/dev/null | base64 | tr -d '\n\r '"
                    }
                    val (ok, b64Out, err) = runShellWithOutput(parentDir, cmd, timeoutMs = 45_000L)
                    if (!ok) {
                        return@withContext err ?: "chunk $chunkIdx failed"
                    }
                    val cleanB64 = b64Out.replace(Regex("\\s+"), "")
                    if (cleanB64.isNotEmpty()) {
                        val decoded = Base64.decode(cleanB64, Base64.DEFAULT)
                        out.write(decoded)
                        downloaded += decoded.size
                    }
                    updateOpenFileProgress(fullPath, downloaded, fileSize)
                }
                out.flush()
            }
            null
        }
    }


    suspend fun readLocalAssetBytes(filePath: String): Pair<ByteArray, String>? = withContext(Dispatchers.IO) {
        val clean = filePath.trim()
        if (clean.isBlank()) return@withContext null
        val displayName = clean.substringAfterLast('/').substringAfterLast('\\')
        val mime = guessMimeType(displayName, fallbackBinary = true)
        val maxAssetBytes = 8L * 1024L * 1024L
        try {
            val direct = tryResolveDirectLocalFile(clean)
            if (direct != null && direct.exists() && direct.isFile && direct.canRead() && direct.length() <= maxAssetBytes) {
                return@withContext direct.readBytes() to mime
            }
            val isWindows = clean.contains("\\")
            val parentDir = if (isWindows) clean.substringBeforeLast('\\', "") else clean.substringBeforeLast('/', "")
            val safePosix = clean.replace("'", "'\\''")
            val sizeCmd = if (isWindows) {
                "powershell -NoProfile -Command \"(Get-Item -LiteralPath '${clean.replace("'", "''")}').Length\""
            } else {
                "wc -c < '$safePosix' | tr -d ' \n\r'"
            }
            val (sizeOk, sizeOut, _) = runShellWithOutput(parentDir, sizeCmd, timeoutMs = 10_000L)
            if (!sizeOk) return@withContext null
            val sz = sizeOut.trim().toLongOrNull() ?: return@withContext null
            if (sz <= 0L || sz > maxAssetBytes) return@withContext null
            val b64Cmd = if (isWindows) {
                "powershell -NoProfile -Command \"[Convert]::ToBase64String([IO.File]::ReadAllBytes('${clean.replace("'", "''")}'))\""
            } else {
                "base64 < '$safePosix' | tr -d '\n\r '"
            }
            val (ok, out, _) = runShellWithOutput(parentDir, b64Cmd, timeoutMs = 20_000L)
            if (!ok) return@withContext null
            val cleanB64 = out.replace(Regex("\\s+"), "")
            if (cleanB64.isEmpty()) return@withContext null
            Base64.decode(cleanB64, Base64.DEFAULT) to mime
        } catch (_: Exception) {
            null
        }
    }

    fun openFileInBrowser(
        filePath: String,
        fileName: String,
        forceExternal: Boolean = false,
        share: Boolean = false,
    ) {
        val cleanPath = filePath.trim()
        if (cleanPath.isBlank()) return
        val parentDir = _state.value.folderBrowsePath.trim().ifBlank { effectiveDir() }
        val isWindows = cleanPath.contains("\\") || parentDir.contains("\\")
        val sep = if (isWindows) "\\" else "/"
        val fullPath = when {
            cleanPath.startsWith("/") || (cleanPath.length >= 2 && cleanPath[1] == ':') -> cleanPath
            parentDir.isBlank() -> cleanPath
            else -> "${parentDir.trimEnd('/', '\\')}$sep$cleanPath"
        }
        val displayName = fileName.ifBlank { fullPath.substringAfterLast('/').substringAfterLast('\\') }

        openFileJob?.cancel()
        _state.update {
            it.copy(
                openingFilePath = fullPath,
                openingFileProgress = "Opening...",
                openingFileFraction = null,
            )
        }
        openFileJob = viewModelScope.launch {
            var tmpFile: File? = null
            try {
                val mime = guessMimeType(displayName, fallbackBinary = true)
                val maxEditorBytes = 5L * 1024L * 1024L

                // Tier 1: Direct zero-copy local file (instant, zero RAM, unlimited size!)
                val directFile = withContext(Dispatchers.IO) { tryResolveDirectLocalFile(fullPath) }
                if (directFile != null) {
                    val directSize = directFile.length()
                    val wantExternal = forceExternal || share || isExplicitExternalMediaMime(mime) || directSize > maxEditorBytes
                    val openInEditor = !wantExternal && withContext(Dispatchers.IO) { isFileLikelyText(directFile) }
                    if (openInEditor) {
                        val text = withContext(Dispatchers.IO) { directFile.readText(Charsets.UTF_8) }
                        _state.update { st ->
                            st.copy(
                                openingFilePath = null,
                                openingFileProgress = null,
                                openingFileFraction = null,
                                screen = AppScreen.EDITOR,
                                previousScreen = st.screen,
                                editorFile = EditorFileState(
                                    path = fullPath,
                                    fileName = displayName,
                                    content = text,
                                    isLoading = false,
                                    isSaving = false,
                                    error = null,
                                    version = st.editorFile.version + 1,
                                ),
                            )
                        }
                    } else {
                        _state.update {
                            it.copy(
                                openingFilePath = null,
                                openingFileProgress = null,
                                openingFileFraction = null,
                            )
                        }
                        _externalOpenEvents.tryEmit(
                            ExternalFileIntent(
                                file = directFile,
                                mimeType = mime,
                                chooser = forceExternal || share,
                                share = share,
                            )
                        )
                    }
                    return@launch
                }

                // Remote or sandboxed file: inspect size first (zero hardcoded size cap!)
                val safePosix = fullPath.replace("'", "'\\''")
                val sizeCmd = if (isWindows) {
                    "powershell -NoProfile -Command \"(Get-Item -LiteralPath '${fullPath.replace("'", "''")}').Length\""
                } else {
                    "wc -c < '$safePosix' | tr -d ' \n\r'"
                }
                val (sizeOk, sizeOut, sizeErr) = runShellWithOutput(parentDir, sizeCmd, timeoutMs = 15_000L)
                if (!sizeOk) {
                    _state.update {
                        it.copy(
                            openingFilePath = null,
                            openingFileProgress = null,
                            openingFileFraction = null,
                            toastMessage = "Cannot read file: ${sizeErr ?: "error"}",
                        )
                    }
                    return@launch
                }
                val fileSize = sizeOut.trim().toLongOrNull() ?: 0L
                val wantExternal = forceExternal || share || isExplicitExternalMediaMime(mime) || fileSize > maxEditorBytes

                // Fast path for empty files
                if (fileSize == 0L && !wantExternal) {
                    _state.update { st ->
                        st.copy(
                            openingFilePath = null,
                            openingFileProgress = null,
                            openingFileFraction = null,
                            screen = AppScreen.EDITOR,
                            previousScreen = st.screen,
                            editorFile = EditorFileState(
                                path = fullPath,
                                fileName = displayName,
                                content = "",
                                isLoading = false,
                                isSaving = false,
                                error = null,
                                version = st.editorFile.version + 1,
                            ),
                        )
                    }
                    return@launch
                }

                // Fast single-shot path for small files (<= 1 MB)
                if (fileSize <= 1024L * 1024L) {
                    val b64Cmd = if (isWindows) {
                        "powershell -NoProfile -Command \"[Convert]::ToBase64String([IO.File]::ReadAllBytes('${fullPath.replace("'", "''")}'))\""
                    } else {
                        "base64 < '$safePosix' | tr -d '\n\r '"
                    }
                    val (readOk, b64Out, readErr) = runShellWithOutput(parentDir, b64Cmd, timeoutMs = 30_000L)
                    if (!readOk) {
                        _state.update {
                            it.copy(
                                openingFilePath = null,
                                openingFileProgress = null,
                                openingFileFraction = null,
                                toastMessage = "Could not load file: ${readErr ?: "error"}",
                            )
                        }
                        return@launch
                    }
                    val rawBytes = withContext(Dispatchers.IO) {
                        val cleanB64 = b64Out.replace(Regex("\\s+"), "")
                        if (cleanB64.isEmpty()) ByteArray(0) else Base64.decode(cleanB64, Base64.DEFAULT)
                    }
                    val openInEditor = !wantExternal && isLikelyTextBytes(rawBytes)
                    if (openInEditor) {
                        val text = rawBytes.toString(Charsets.UTF_8)
                        _state.update { st ->
                            st.copy(
                                openingFilePath = null,
                                openingFileProgress = null,
                                openingFileFraction = null,
                                screen = AppScreen.EDITOR,
                                previousScreen = st.screen,
                                editorFile = EditorFileState(
                                    path = fullPath,
                                    fileName = displayName,
                                    content = text,
                                    isLoading = false,
                                    isSaving = false,
                                    error = null,
                                    version = st.editorFile.version + 1,
                                ),
                            )
                        }
                    } else {
                        val (previewDir, spaceErr) = withContext(Dispatchers.IO) { preparePreviewDirAndCheckSpace(fileSize) }
                        if (previewDir == null) {
                            _state.update {
                                it.copy(
                                    openingFilePath = null,
                                    openingFileProgress = null,
                                    openingFileFraction = null,
                                    toastMessage = spaceErr ?: "Not enough storage",
                                )
                            }
                            return@launch
                        }
                        val previewFile = withContext(Dispatchers.IO) {
                            val safeLocalName = displayName.replace(Regex("[/\\:*?\"<>|]"), "_").ifBlank { "file" }
                            val subDir = File(previewDir, Integer.toHexString(fullPath.hashCode()))
                            if (!subDir.exists()) subDir.mkdirs()
                            val outFile = File(subDir, safeLocalName)
                            outFile.writeBytes(rawBytes)
                            outFile
                        }
                        _state.update {
                            it.copy(
                                openingFilePath = null,
                                openingFileProgress = null,
                                openingFileFraction = null,
                            )
                        }
                        _externalOpenEvents.tryEmit(
                            ExternalFileIntent(
                                file = previewFile,
                                mimeType = mime,
                                chooser = forceExternal || share,
                                share = share,
                            )
                        )
                    }
                    return@launch
                }

                // Tier 2 & 3: Streaming transfer for ANY file size > 1 MB (zero hardcoded limit, constant low RAM!)
                val (previewDir, spaceErr) = withContext(Dispatchers.IO) { preparePreviewDirAndCheckSpace(fileSize) }
                if (previewDir == null) {
                    _state.update {
                        it.copy(
                            openingFilePath = null,
                            openingFileProgress = null,
                            openingFileFraction = null,
                            toastMessage = spaceErr ?: "Not enough storage",
                        )
                    }
                    return@launch
                }
                val safeLocalName = displayName.replace(Regex("[/\\:*?\"<>|]"), "_").ifBlank { "file" }
                val subDir = File(previewDir, Integer.toHexString(fullPath.hashCode()))
                withContext(Dispatchers.IO) { if (!subDir.exists()) subDir.mkdirs() }
                val outFile = File(subDir, safeLocalName)
                val staging = File(subDir, "$safeLocalName.part")
                tmpFile = staging

                updateOpenFileProgress(fullPath, 0L, fileSize)

                // Tier 2: Fast loopback binary HTTP stream (localhost Termux / Linux)
                var streamed = if (!isWindows) {
                    tryStreamViaLoopbackHttp(parentDir, fullPath, fileSize, staging)
                } else false

                // Tier 3: Universal chunked stream over /api/shell (any remote Linux/macOS/Windows server)
                if (!streamed) {
                    val chunkErr = streamViaShellChunks(parentDir, fullPath, isWindows, fileSize, staging)
                    if (chunkErr != null) {
                        _state.update {
                            it.copy(
                                openingFilePath = null,
                                openingFileProgress = null,
                                openingFileFraction = null,
                                toastMessage = "Could not stream file: $chunkErr",
                            )
                        }
                        return@launch
                    }
                    streamed = true
                }

                currentCoroutineContext().ensureActive()
                val openInEditor = !wantExternal && withContext(Dispatchers.IO) { isFileLikelyText(staging) }
                if (openInEditor) {
                    val text = withContext(Dispatchers.IO) {
                        val content = staging.readText(Charsets.UTF_8)
                        staging.delete()
                        content
                    }
                    tmpFile = null
                    _state.update { st ->
                        st.copy(
                            openingFilePath = null,
                            openingFileProgress = null,
                            openingFileFraction = null,
                            screen = AppScreen.EDITOR,
                            previousScreen = st.screen,
                            editorFile = EditorFileState(
                                path = fullPath,
                                fileName = displayName,
                                content = text,
                                isLoading = false,
                                isSaving = false,
                                error = null,
                                version = st.editorFile.version + 1,
                            ),
                        )
                    }
                } else {
                    withContext(Dispatchers.IO) {
                        if (outFile.exists()) outFile.delete()
                        if (!staging.renameTo(outFile)) {
                            staging.copyTo(outFile, overwrite = true)
                            staging.delete()
                        }
                    }
                    tmpFile = null
                    _state.update {
                        it.copy(
                            openingFilePath = null,
                            openingFileProgress = null,
                            openingFileFraction = null,
                        )
                    }
                    _externalOpenEvents.tryEmit(
                        ExternalFileIntent(
                            file = outFile,
                            mimeType = mime,
                            chooser = forceExternal || share,
                            share = share,
                        )
                    )
                }
            } catch (_: CancellationException) {
                // User cancelled cleanly
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        openingFilePath = null,
                        openingFileProgress = null,
                        openingFileFraction = null,
                        toastMessage = "Open failed: ${e.message ?: "error"}",
                    )
                }
            } finally {
                tmpFile?.let { f -> runCatching { if (f.exists()) f.delete() } }
            }
        }
    }

    fun saveEditorFile(newContent: String, closeAfter: Boolean = false) {
        val current = _state.value.editorFile
        if (current.path.isBlank()) return
        val parentDir = _state.value.folderBrowsePath.trim().ifBlank { effectiveDir() }
        val isWindows = current.path.contains("\\")
        _state.update { it.copy(editorFile = it.editorFile.copy(isSaving = true)) }
        viewModelScope.launch {
            try {
                val b64 = withContext(Dispatchers.IO) {
                    Base64.encodeToString(newContent.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                }
                val writeCmd = if (isWindows) {
                    val safeWin = current.path.replace("'", "''")
                    "powershell -NoProfile -Command \"[IO.File]::WriteAllBytes('$safeWin', [Convert]::FromBase64String('$b64'))\""
                } else {
                    val safePosix = current.path.replace("'", "'\\''")
                    val tmpPosix = "${current.path}.opencode.tmp".replace("'", "'\\''")
                    "printf '%s' '$b64' | base64 -d > '$tmpPosix' && mv -f -- '$tmpPosix' '$safePosix'"
                }
                val (ok, _, err) = runShellWithOutput(parentDir, writeCmd, timeoutMs = 30_000L)
                if (ok) {
                    feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                    _state.update { st ->
                        st.copy(
                            editorFile = st.editorFile.copy(content = newContent, isSaving = false),
                            screen = if (closeAfter) AppScreen.FOLDERS else st.screen,
                            toastMessage = "Saved ${current.fileName}",
                        )
                    }
                } else {
                    _state.update { st ->
                        st.copy(
                            editorFile = st.editorFile.copy(isSaving = false),
                            toastMessage = "Save failed: ${err ?: "error"}",
                        )
                    }
                }
            } catch (e: Exception) {
                _state.update { st ->
                    st.copy(
                        editorFile = st.editorFile.copy(isSaving = false),
                        toastMessage = "Save failed: ${e.message ?: "error"}",
                    )
                }
            }
        }
    }

    fun closeEditor() {
        _state.update { st ->
            val targetScreen = when {
                st.showChatFilesModal -> AppScreen.CHAT
                st.previousScreen != AppScreen.EDITOR -> st.previousScreen
                else -> AppScreen.FOLDERS
            }
            st.copy(
                screen = targetScreen,
                editorFile = EditorFileState(),
            )
        }
    }

    fun createFileInBrowser(parentPath: String, fileName: String, openAfter: Boolean = true) {
        val cleanName = fileName.trim().trimEnd('/', '\\')
        if (cleanName.isBlank() || cleanName.contains("..") || cleanName.contains("/") || cleanName.contains("\\")) {
            _state.update { it.copy(toastMessage = "Invalid file name") }
            return
        }
        val effectiveParent = parentPath.trim().ifBlank { _state.value.folderBrowsePath.trim().ifBlank { effectiveDir() } }
        val isWindows = effectiveParent.contains("\\")
        val sep = if (isWindows) "\\" else "/"
        val targetPath = when {
            effectiveParent.isBlank() -> cleanName
            effectiveParent.endsWith("/") || effectiveParent.endsWith("\\") -> "$effectiveParent$cleanName"
            else -> "$effectiveParent$sep$cleanName"
        }
        val createCmd = if (isWindows) {
            "type nul > \"${targetPath.replace("\"", "")}\""
        } else {
            val safePosix = targetPath.replace("'", "'\\''")
            "touch -- '$safePosix' && [ -f '$safePosix' ]"
        }
        viewModelScope.launch {
            try {
                val (ok, reason) = runFolderShellCommand(effectiveParent, createCmd, timeoutMs = 15_000L)
                if (ok) {
                    feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                    _state.update { it.copy(toastMessage = "Created file: $cleanName") }
                    browseFolder(effectiveParent)
                    if (openAfter) {
                        _state.update { st ->
                            st.copy(
                                screen = AppScreen.EDITOR,
                                previousScreen = st.screen,
                                editorFile = EditorFileState(
                                    path = targetPath,
                                    fileName = cleanName,
                                    content = "",
                                    isLoading = false,
                                    isSaving = false,
                                    error = null,
                                    version = st.editorFile.version + 1,
                                ),
                            )
                        }
                    }
                } else {
                    _state.update { it.copy(toastMessage = "Could not create file: ${reason ?: "error"}") }
                }
            } catch (e: Exception) {
                _state.update { it.copy(toastMessage = "Create file failed: ${e.message ?: "error"}") }
            }
        }
    }

    fun renameEntryInBrowser(parentPath: String, oldPath: String, newName: String, isDir: Boolean) {
        if (isDir) {
            renameFolderInBrowser(parentPath, oldPath, newName)
            return
        }
        val cleanName = newName.trim().trimEnd('/', '\\')
        if (cleanName.isBlank() || cleanName.contains("..") || cleanName.contains("/") || cleanName.contains("\\")) {
            _state.update { it.copy(toastMessage = "Invalid file name") }
            return
        }
        val effectiveParent = parentPath.trim().ifBlank { _state.value.folderBrowsePath.trim().ifBlank { effectiveDir() } }
        val rawOld = oldPath.trim().trimEnd('/', '\\')
        val isWindows = rawOld.contains("\\") || effectiveParent.contains("\\")
        val sep = if (isWindows) "\\" else "/"
        val oldClean = when {
            rawOld.isBlank() -> ""
            rawOld.startsWith("/") || (rawOld.length >= 2 && rawOld[1] == ':') -> rawOld
            effectiveParent.isBlank() -> rawOld
            else -> "${effectiveParent.trimEnd('/', '\\')}$sep$rawOld"
        }
        if (oldClean.isBlank()) return
        val parentOfOld = run {
            val idx = maxOf(oldClean.lastIndexOf('/'), oldClean.lastIndexOf('\\'))
            if (idx > 0) oldClean.substring(0, idx) else if (idx == 0) "/" else effectiveParent
        }
        val newTargetPath = when {
            parentOfOld.isBlank() -> cleanName
            parentOfOld.endsWith("/") || parentOfOld.endsWith("\\") -> "$parentOfOld$cleanName"
            else -> "$parentOfOld$sep$cleanName"
        }
        val mvCmd = if (isWindows) {
            "ren \"${oldClean.replace("\"", "")}\" \"${cleanName.replace("\"", "")}\""
        } else {
            val safeOld = oldClean.replace("'", "'\\''")
            val safeNew = newTargetPath.replace("'", "'\\''")
            "mv -- '$safeOld' '$safeNew' && [ -e '$safeNew' ]"
        }
        viewModelScope.launch {
            try {
                val (ok, reason) = runFolderShellCommand(effectiveParent, mvCmd, timeoutMs = 15_000L)
                if (ok) {
                    feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                    _state.update { it.copy(toastMessage = "Renamed to $cleanName") }
                    browseFolder(effectiveParent)
                } else {
                    _state.update { it.copy(toastMessage = "Could not rename: ${reason ?: "error"}") }
                }
            } catch (e: Exception) {
                _state.update { it.copy(toastMessage = "Rename failed: ${e.message ?: "error"}") }
            }
        }
    }

    fun deleteEntryInBrowser(parentPath: String, targetPath: String, name: String, isDir: Boolean) {
        if (isDir) {
            deleteFolderInBrowser(parentPath, targetPath, name)
            return
        }
        val effectiveParent = parentPath.trim().ifBlank { _state.value.folderBrowsePath.trim().ifBlank { effectiveDir() } }
        val rawTarget = targetPath.trim().trimEnd('/', '\\')
        val isWindows = rawTarget.contains("\\") || effectiveParent.contains("\\")
        val sep = if (isWindows) "\\" else "/"
        val targetClean = when {
            rawTarget.isBlank() -> ""
            rawTarget.startsWith("/") || (rawTarget.length >= 2 && rawTarget[1] == ':') -> rawTarget
            effectiveParent.isBlank() -> rawTarget
            else -> "${effectiveParent.trimEnd('/', '\\')}$sep$rawTarget"
        }
        if (targetClean.isBlank()) return
        val rmCmd = if (isWindows) {
            "del /f /q \"${targetClean.replace("\"", "")}\""
        } else {
            val safePosix = targetClean.replace("'", "'\\''")
            "rm -f -- '$safePosix' && [ ! -e '$safePosix' ]"
        }
        viewModelScope.launch {
            try {
                val (ok, reason) = runFolderShellCommand(effectiveParent, rmCmd, timeoutMs = 15_000L)
                if (ok) {
                    feedback.hapticConfirm(_state.value.settings.hapticFeedback)
                    _state.update { st ->
                        st.copy(
                            folderBrowseEntries = st.folderBrowseEntries.filterNot { entry ->
                                entry.path.trim().equals(targetClean, ignoreCase = isWindows) ||
                                    entry.name.trim().equals(name.trim(), ignoreCase = isWindows)
                            },
                            toastMessage = "Deleted file: $name",
                        )
                    }
                    browseFolder(effectiveParent)
                } else {
                    _state.update { it.copy(toastMessage = "Could not delete file: ${reason ?: "error"}") }
                }
            } catch (e: Exception) {
                _state.update { it.copy(toastMessage = "Delete failed: ${e.message ?: "error"}") }
            }
        }
    }

    // ── OpenCode Plugins Manager (/plugin, /plugins) ───────────────────────

    fun openPluginsManager(arg: String = "") {
        _state.update { it.copy(showPluginsSheet = true, pluginStatusMessage = null) }
        val cleanArg = arg.trim()
        if (cleanArg.startsWith("add ", ignoreCase = true)) {
            val pkg = cleanArg.removePrefix("add ").trim()
            if (pkg.isNotBlank()) {
                installPlugin(pkg)
                return
            }
        }
        refreshPlugins()
    }

    fun closePluginsManager() {
        _state.update { it.copy(showPluginsSheet = false, pluginStatusMessage = null) }
    }

    fun refreshPlugins() {
        viewModelScope.launch {
            val prevById = _state.value.plugins.associateBy { it.id }
            _state.update { it.copy(isLoadingPlugins = true) }
            try {
                val parsed = linkedMapOf<String, PluginEntry>()

                // 1. Live CLI query on connected OpenCode server (up to 2 retries on cold start / Termux restart)
                val stripAnsi = Regex("\u001B\\[[;\\d]*[ -/]*[@-~]")
                fun looksLikeCliError(ok: Boolean, out: String): Boolean {
                    if (!ok || out.isBlank()) return true
                    val lower = stripAnsi.replace(out, "").lowercase()
                    return lower.contains("econnrefused") ||
                        lower.contains("connection refused") ||
                        lower.contains("failed to connect") ||
                        lower.contains("cannot connect") ||
                        lower.contains("server is not running") ||
                        lower.trimStart().startsWith("error:")
                }
                var (cliOk, listOut, cliErr) = runShellWithOutput(effectiveDir(), "opencode plugin list 2>&1", timeoutMs = 20_000L)
                val retryDelays = longArrayOf(1500L, 2500L)
                for (waitMs in retryDelays) {
                    if (!looksLikeCliError(cliOk, listOut)) break
                    delay(waitMs)
                    val retry = runShellWithOutput(effectiveDir(), "opencode plugin list 2>&1", timeoutMs = 20_000L)
                    cliOk = retry.first
                    listOut = retry.second
                    cliErr = retry.third
                }
                val cliHadError = looksLikeCliError(cliOk, listOut)
                if (!cliHadError) listOut.lineSequence()
                    .map { stripAnsi.replace(it, "").trim() }
                    .filter { line ->
                        if (line.isBlank()) return@filter false
                        val upper = line.uppercase()
                        val isTableHeader = (upper.startsWith("ID ") || upper.startsWith("NAME ")) &&
                            ("VERSION" in upper || "SOURCE" in upper)
                        val isSeparator = line.all { it == '-' || it == '─' || it == '=' || it == ' ' || it == '|' }
                        !isTableHeader &&
                            !isSeparator &&
                            !upper.startsWith("ERROR:") &&
                            !line.equals("No plugins found", ignoreCase = true) &&
                            !line.startsWith("Plugins", ignoreCase = true)
                    }
                    .forEach { line ->
                        val cleaned = line.removePrefix("•").removePrefix("-").removePrefix("*").trim()
                        if (cleaned.isNotBlank()) {
                            val tokens = cleaned.split(Regex("\\s+"))
                            val id = tokens.first()
                            if (id.equals("ID", ignoreCase = true) || id.equals("NAME", ignoreCase = true)) return@forEach
                            val version = tokens.drop(1).firstOrNull { it.startsWith("v") || it.firstOrNull()?.isDigit() == true }.orEmpty()
                            val rest = tokens.drop(1).filterNot { it == version }.joinToString(" ")
                            val prev = prevById[id]
                            parsed[id] = PluginEntry(
                                id = id,
                                name = id,
                                version = version,
                                source = rest,
                                enabled = true,
                                hasUpdate = prev?.hasUpdate ?: false,
                                latestVersion = prev?.latestVersion.orEmpty(),
                            )
                        }
                    }

                // 2. Also inspect opencode.json(c) config "plugins" / "plugin" array
                val rawCfg = runCatching { api.getConfigRaw(effectiveDir()) }.getOrNull().orEmpty()
                if (rawCfg.isNotBlank()) {
                    val jsonEl = runCatching {
                        draftJson.parseToJsonElement(rawCfg)
                    }.getOrNull()
                    val obj = (jsonEl as? kotlinx.serialization.json.JsonObject)?.let { root ->
                        (root["data"] as? kotlinx.serialization.json.JsonObject) ?: root
                    }
                    val arr = (obj?.get("plugins") as? kotlinx.serialization.json.JsonArray)
                        ?: (obj?.get("plugin") as? kotlinx.serialization.json.JsonArray)
                    arr?.forEach { item ->
                        val spec = when (item) {
                            is kotlinx.serialization.json.JsonPrimitive -> item.contentOrNull.orEmpty().trim()
                            is kotlinx.serialization.json.JsonObject -> item["package"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                            else -> ""
                        }
                        if (spec.isNotBlank() && spec != "*") {
                            val disabled = spec.startsWith("-")
                            val id = spec.removePrefix("-")
                            val prev = prevById[id]
                            if (id !in parsed) {
                                parsed[id] = PluginEntry(
                                    id = id,
                                    name = id,
                                    source = if (disabled) "disabled in config" else "config",
                                    enabled = !disabled,
                                    hasUpdate = prev?.hasUpdate ?: false,
                                    latestVersion = prev?.latestVersion.orEmpty(),
                                )
                            } else if (disabled) {
                                parsed[id] = parsed[id]!!.copy(enabled = false)
                            }
                        }
                    }
                }

                val failedWithoutData = cliHadError && parsed.isEmpty() && rawCfg.isBlank()
                _state.update { st ->
                    if (failedWithoutData) {
                        st.copy(
                            isLoadingPlugins = false,
                            pluginStatusMessage = "Could not load plugins${cliErr?.takeIf { e -> e.isNotBlank() }?.let { e -> ": $e" } ?: " — tap Refresh to retry."}",
                        )
                    } else {
                        st.copy(
                            plugins = parsed.values.toList(),
                            isLoadingPlugins = false,
                            pluginStatusMessage = st.pluginStatusMessage?.takeUnless { m -> m.startsWith("Could not load plugins") },
                        )
                    }
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isLoadingPlugins = false,
                        pluginStatusMessage = "Could not load plugins: ${e.message ?: "error"}",
                    )
                }
            }
        }
    }

    fun installPlugin(pkgSpec: String) {
        val clean = pkgSpec.trim()
        if (clean.isBlank()) return
        val safe = clean.replace("'", "'\\''")
        viewModelScope.launch {
            _state.update { it.copy(pluginActionBusy = true, pluginStatusMessage = "Installing $clean...") }
            try {
                val (ok, out, err) = runShellWithOutput(effectiveDir(), "opencode plugin add '$safe' 2>&1", timeoutMs = 90_000L)
                val summary = out.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.lastOrNull()
                _state.update {
                    it.copy(
                        pluginActionBusy = false,
                        pluginStatusMessage = if (ok) (summary ?: "Installed $clean") else "Install failed: ${err ?: summary ?: "error"}",
                        toastMessage = if (ok) "Plugin installed: $clean" else "Plugin install failed",
                    )
                }
                refreshPlugins()
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        pluginActionBusy = false,
                        pluginStatusMessage = "Install error: ${e.message ?: "error"}",
                    )
                }
            }
        }
    }

    fun checkPluginUpdates() {
        viewModelScope.launch {
            _state.update { it.copy(pluginActionBusy = true, pluginStatusMessage = "Checking for plugin updates...") }
            try {
                val (ok, out, err) = runShellWithOutput(effectiveDir(), "opencode plugin check 2>&1", timeoutMs = 45_000L)
                val stripAnsi = Regex("\u001B\\[[;\\d]*[ -/]*[@-~]")
                val cleanLines = out.lineSequence().map { stripAnsi.replace(it, "").trim() }.filter { it.isNotBlank() }.toList()
                val updateMarkers = listOf("update", "outdated", "available", "behind", "->", "→")
                var foundCount = 0
                val updatedPlugins = _state.value.plugins.map { p ->
                    if (p.isLocal) return@map p.copy(hasUpdate = false, latestVersion = "")
                    val matchLine = cleanLines.firstOrNull { line ->
                        val lower = line.lowercase()
                        p.id.lowercase() in lower &&
                            updateMarkers.any { m -> m in lower } &&
                            "up to date" !in lower &&
                            "up-to-date" !in lower &&
                            "no update" !in lower
                    }
                    if (matchLine != null) {
                        foundCount++
                        val arrowMatch = Regex("(?:->|→)\\s*([vV]?[0-9a-zA-Z._-]+)").find(matchLine)
                        p.copy(hasUpdate = true, latestVersion = arrowMatch?.groupValues?.getOrNull(1).orEmpty())
                    } else {
                        p.copy(hasUpdate = false, latestVersion = "")
                    }
                }
                val summaryMsg = when {
                    !ok && out.isBlank() -> err?.ifBlank { null } ?: "Check failed"
                    foundCount > 0 -> "$foundCount plugin update${if (foundCount == 1) "" else "s"} available."
                    out.isNotBlank() -> out.trim().take(240)
                    else -> "All plugins are up to date."
                }
                _state.update {
                    it.copy(
                        plugins = updatedPlugins,
                        pluginActionBusy = false,
                        pluginStatusMessage = summaryMsg,
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(pluginActionBusy = false, pluginStatusMessage = "Check failed: ${e.message ?: "error"}") }
            }
        }
    }

    fun updatePlugin(pkgSpec: String? = null) {
        val clean = pkgSpec?.trim().orEmpty()
        val cmd = if (clean.isBlank()) "opencode plugin update 2>&1" else "opencode plugin update '${clean.replace("'", "'\\''")}' 2>&1"
        viewModelScope.launch {
            _state.update {
                it.copy(
                    pluginActionBusy = true,
                    pluginStatusMessage = if (clean.isBlank()) "Updating all plugins..." else "Updating $clean...",
                )
            }
            try {
                val (ok, out, err) = runShellWithOutput(effectiveDir(), cmd, timeoutMs = 90_000L)
                val msg = out.trim().ifBlank { if (ok) "Plugins updated." else (err ?: "Update failed") }
                _state.update {
                    it.copy(
                        pluginActionBusy = false,
                        pluginStatusMessage = msg.take(300),
                        toastMessage = if (ok) "Plugin update complete" else "Plugin update failed",
                    )
                }
                refreshPlugins()
            } catch (e: Exception) {
                _state.update { it.copy(pluginActionBusy = false, pluginStatusMessage = "Update failed: ${e.message ?: "error"}") }
            }
        }
    }

    fun removePlugin(pkgSpec: String) {
        val clean = pkgSpec.trim()
        if (clean.isBlank()) return
        val safe = clean.replace("'", "'\\''")
        viewModelScope.launch {
            _state.update { it.copy(pluginActionBusy = true, pluginStatusMessage = "Removing $clean...") }
            try {
                val (ok, out, err) = runShellWithOutput(effectiveDir(), "opencode plugin remove '$safe' 2>&1", timeoutMs = 45_000L)
                val msg = out.trim().ifBlank { if (ok) "Removed $clean" else (err ?: "Remove failed") }
                _state.update {
                    it.copy(
                        pluginActionBusy = false,
                        pluginStatusMessage = msg.take(300),
                        toastMessage = if (ok) "Removed plugin: $clean" else "Remove failed",
                    )
                }
                refreshPlugins()
            } catch (e: Exception) {
                _state.update { it.copy(pluginActionBusy = false, pluginStatusMessage = "Remove failed: ${e.message ?: "error"}") }
            }
        }
    }

    fun openFolder(folderPath: String) {
        val clean = folderPath.trim()
        if (clean.isBlank()) return
        val normClean = clean.trimEnd('/', '\\')
        val folderName = normClean.substringAfterLast('/').substringAfterLast('\\').ifBlank { clean }
        val st = _state.value
        val projectById = st.projects.associateBy { it.id }
        fun matchesWorkspace(s: SessionInfo): Boolean {
            val direct = s.location?.directory?.trim()?.trimEnd('/', '\\')
            if (!direct.isNullOrBlank() && direct.equals(normClean, ignoreCase = true)) return true
            val proj = s.projectID?.let { projectById[it] }
            val base = (proj?.canonical?.takeIf { it.isNotBlank() } ?: proj?.worktree)
                ?.trim()?.trimEnd('/', '\\')
            if (!base.isNullOrBlank()) {
                val sub = s.subpath?.trim('/', '\\')?.takeIf { it.isNotBlank() }
                val resolved = if (sub != null) "$base/$sub" else base
                if (resolved.equals(normClean, ignoreCase = true) || base.equals(normClean, ignoreCase = true)) {
                    return true
                }
            }
            return false
        }
        val matching = st.sessions.filter { matchesWorkspace(it) }
        val latest = matching.filter { it.parentID.isNullOrBlank() }.maxByOrNull { it.time.updated }
            ?: matching.maxByOrNull { it.time.updated }
        if (latest != null) {
            feedback.hapticTick(st.settings.hapticFeedback)
            viewModelScope.launch { prefs.setWorkingDirectory(clean) }
            selectSession(latest)
            _state.update {
                it.copy(
                    activeWorkingDir = clean,
                    folderBrowsePath = clean,
                    showFolderPicker = false,
                    toastMessage = "Workspace -> $folderName",
                )
            }
            syncTerminalToWorkingDir(clean)
        } else {
            startNewChatInFolder(clean)
        }
    }

    fun startNewChatInFolder(folderPath: String) {
        val clean = folderPath.trim()
        if (clean.isBlank()) return
        val folderName = clean.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifBlank { clean }
        fallbackPollJob?.cancel()
        refreshJob?.cancel()
        loadMessagesJob?.cancel()
        loadOlderMessagesJob?.cancel()
        currentMessagesNextCursor = null
        _liveStream.value = "" to ""
        feedback.hapticTick(_state.value.settings.hapticFeedback)
        viewModelScope.launch { prefs.setWorkingDirectory(clean) }
        _state.update {
            it.copy(
                activeWorkingDir = clean,
                folderBrowsePath = clean,
                showFolderPicker = false,
                currentSession = null,
                openedChatFromAllSessions = false,
                messages = emptyList(),
                isLoadingMessages = false,
                hasMoreMessages = false,
                isLoadingOlderMessages = false,
                olderPageFailed = false,
                isLoadingFullHistory = false,
                fullHistoryLoadFailed = false,
                streamingText = "",
                streamingReasoning = "",
                pendingAttachments = emptyList(),
                screen = AppScreen.CHAT,
                toastMessage = "Workspace -> $folderName",
            )
        }
        syncTerminalToWorkingDir(clean)
    }

    private fun syncTerminalToWorkingDir(targetDir: String) {
        val clean = targetDir.trim()
        if (clean.isBlank()) return
        val activeId = _state.value.activePtyId ?: _state.value.ptySessions.firstOrNull()?.id ?: return
        val folderTitle = clean.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifBlank { clean }
        if (activeId.startsWith("shell_")) {
            val curDir = shellTabCwds[activeId]?.trimEnd('/', '\\').orEmpty()
            if (curDir == clean.trimEnd('/', '\\')) return
            shellTabCwds[activeId] = clean
            _state.update { st ->
                st.copy(
                    ptySessions = st.ptySessions.map { p ->
                        if (p.id == activeId) p.copy(cwd = clean, title = folderTitle) else p
                    },
                )
            }
            if (activeShellRunIds[activeId] == null) {
                appendPtyChunk(activeId, "\r\n${shellPromptFor(activeId)}")
            }
        } else {
            val activePty = _state.value.ptySessions.firstOrNull { it.id == activeId }
            val curDir = activePty?.cwd?.trimEnd('/', '\\').orEmpty()
            if (curDir == clean.trimEnd('/', '\\')) return
            val escaped = clean.replace("'", "'\\''")
            val sent = ptySockets[activeId]?.send("cd '$escaped'\n") == true
            if (sent) {
                _state.update { st ->
                    st.copy(
                        ptySessions = st.ptySessions.map { p ->
                            if (p.id == activeId) p.copy(cwd = clean, title = folderTitle) else p
                        },
                    )
                }
            }
        }
    }

    // ── Interactive Multi-Session PTY Terminal (with automatic /api/shell fallback for Termux) ──

    private val shellTabCwds = mutableMapOf<String, String>()
    private val shellTabHistory = mutableMapOf<String, MutableList<String>>()
    private val shellTabHistIdx = mutableMapOf<String, Int>()
    private val shellTabInputBuf = mutableMapOf<String, StringBuilder>()
    private val shellTabCursorPos = mutableMapOf<String, Int>()
    private val activeShellRunIds = mutableMapOf<String, String>()
    private var ptyFallbackUntilMs = 0L
    private fun isPtyInFallbackCooldown(): Boolean = System.currentTimeMillis() < ptyFallbackUntilMs
    private var terminalInitJob: Job? = null
    private var isCreatingPty = false
    private val ptyCursorControlRegex = Regex("""^\u0000?\s*\{\s*"cursor"\s*:\s*\d+\s*\}\s*$""")
    private val ptyLeadingCursorRegex = Regex("""^\u0000?\{\s*"cursor"\s*:\s*\d+\s*\}""")
    private var terminalCols = 64
    private var terminalRows = 28
    private var hasMeasuredTerminalSize = false
    private var ptyResizeJob: Job? = null
    private val lastSentPtySize = mutableMapOf<String, Pair<Int, Int>>()

    fun setTerminalFontSize(sizePx: Int) {
        viewModelScope.launch { prefs.setTerminalFontSize(sizePx) }
    }

    private fun formatPromptDir(rawDir: String): String {
        val d = rawDir.trim().trimEnd('/', '\\')
        if (d.isBlank()) return "~"
        // Abbreviate home prefix cleanly across Termux, Linux, macOS, and Windows without hardcoding a single OS
        val termuxHome = "/data/data/com.termux/files/home"
        if (d == termuxHome) return "~"
        if (d.startsWith("$termuxHome/")) return "~/" + d.removePrefix("$termuxHome/")
        val posixHome = Regex("^/(?:home|Users)/[^/]+(/.*)?$").matchEntire(d)
        if (posixHome != null) {
            val rest = posixHome.groupValues[1]
            return if (rest.isEmpty()) "~" else "~$rest"
        }
        return d
    }

    private fun shellPromptFor(tabId: String): String {
        val dir = shellTabCwds[tabId].orEmpty().ifBlank { effectiveDir() }
        val pretty = formatPromptDir(dir)
        return "\u001B[1;32m$pretty\u001B[0m \u001B[1;34m$\u001B[0m "
    }

    private fun redrawShellInputLine(tabId: String) {
        val buf = shellTabInputBuf[tabId]?.toString().orEmpty()
        val cur = (shellTabCursorPos[tabId] ?: buf.length).coerceIn(0, buf.length)
        shellTabCursorPos[tabId] = cur
        val back = buf.length - cur
        val backSeq = if (back > 0) "\u001B[${back}D" else ""
        appendPtyChunk(tabId, "\r\u001B[K${shellPromptFor(tabId)}$buf$backSeq")
    }

    fun ensureTerminalReady() {
        if (_state.value.connection != ConnectionState.CONNECTED) return
        if (_state.value.ptySessions.isNotEmpty()) {
            val active = _state.value.activePtyId ?: _state.value.ptySessions.first().id
            if (!active.startsWith("shell_")) connectPtyIfNeeded(active)
            return
        }
        if (terminalInitJob?.isActive == true) return
        terminalInitJob = viewModelScope.launch {
            val existing = if (isPtyInFallbackCooldown()) emptyList()
            else runCatching {
                kotlinx.coroutines.withTimeoutOrNull(8_000L) { api.listPtys(effectiveDir()) } ?: emptyList()
            }.getOrDefault(emptyList())
            if (existing.isNotEmpty()) {
                val targetId = _state.value.activePtyId?.takeIf { id -> existing.any { it.id == id } }
                    ?: existing.first().id
                _state.update { it.copy(ptySessions = existing, activePtyId = targetId) }
                connectPtyIfNeeded(targetId)
            } else if (_state.value.ptySessions.isEmpty()) {
                createPtySession()
            }
        }
    }

    private fun createVirtualShellTab(dir: String): PtyInfo {
        val idx = _state.value.ptySessions.size + 1
        val tabId = "shell_${System.currentTimeMillis()}_$idx"
        val resolvedDir = dir.trim()
        shellTabCwds[tabId] = resolvedDir
        shellTabHistory[tabId] = mutableListOf()
        shellTabHistIdx[tabId] = -1
        shellTabInputBuf[tabId] = StringBuilder()
        shellTabCursorPos[tabId] = 0
        val welcome = shellPromptFor(tabId)
        val initialTitle = resolvedDir.trimEnd('/', '\\')
            .substringAfterLast('/').substringAfterLast('\\')
            .ifBlank { "sh-$idx" }
        val session = PtyInfo(
            id = tabId,
            title = initialTitle,
            command = "shell",
            cwd = resolvedDir,
            status = "running",
            pid = 0,
        )
        _state.update { st ->
            st.copy(
                ptySessions = st.ptySessions + session,
                activePtyId = tabId,
                ptyOutputs = st.ptyOutputs + (tabId to welcome),
            )
        }
        // If no explicit working directory was configured, resolve the server's real `pwd` immediately
        if (resolvedDir.isBlank()) {
            viewModelScope.launch {
                val realPwd = runCatching {
                    val runInfo = api.createShellCommand(command = "pwd", cwd = null, directory = null)
                    var out = ""
                    var cur = 0L
                    repeat(15) {
                        delay(80)
                        val chunk = api.getShellOutput(runInfo.id, cur, null)
                        if (chunk != null && chunk.output.isNotEmpty()) {
                            cur = chunk.cursor
                            out += chunk.output
                        }
                        val info = api.getShellInfo(runInfo.id, null)
                        if (info == null || info.status != "running") return@repeat
                    }
                    out.lines().firstOrNull { it.trim().startsWith("/") }?.trim()
                }.getOrNull()
                if (!realPwd.isNullOrBlank() && shellTabCwds[tabId].isNullOrBlank()) {
                    shellTabCwds[tabId] = realPwd
                    val folderTag = realPwd.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifBlank { "sh-$idx" }
                    _state.update { st ->
                        val updatedTabs = st.ptySessions.map {
                            if (it.id == tabId) it.copy(cwd = realPwd, title = folderTag) else it
                        }
                        val curOut = st.ptyOutputs[tabId].orEmpty()
                        val updatedOut = if (curOut == welcome && shellTabInputBuf[tabId].isNullOrEmpty()) {
                            st.ptyOutputs + (tabId to shellPromptFor(tabId))
                        } else {
                            st.ptyOutputs
                        }
                        st.copy(ptySessions = updatedTabs, ptyOutputs = updatedOut)
                    }
                }
            }
        }
        return session
    }

    fun resizeActivePty(cols: Int, rows: Int) {
        if (cols >= 20) terminalCols = cols
        if (rows >= 8) terminalRows = rows
        if (cols >= 20 && rows >= 8) hasMeasuredTerminalSize = true
        val ptyId = _state.value.activePtyId ?: return
        if (ptyId.startsWith("shell_")) return
        val targetCols = terminalCols.coerceAtLeast(20)
        val targetRows = terminalRows.coerceAtLeast(8)
        if (lastSentPtySize[ptyId] == (targetCols to targetRows)) return
        ptyResizeJob?.cancel()
        ptyResizeJob = viewModelScope.launch {
            delay(200L)
            if (_state.value.activePtyId != ptyId) return@launch
            if (lastSentPtySize[ptyId] == (targetCols to targetRows)) return@launch
            lastSentPtySize[ptyId] = targetCols to targetRows
            api.resizePty(ptyId, cols = targetCols, rows = targetRows, directory = effectiveDir())
        }
    }

    fun createPtySession() {
        if (isCreatingPty) return
        isCreatingPty = true
        viewModelScope.launch {
            try {
                val dir = effectiveDir()
                val idx = _state.value.ptySessions.size + 1
                if (isPtyInFallbackCooldown()) {
                    feedback.hapticTick(_state.value.settings.hapticFeedback)
                    createVirtualShellTab(dir)
                    return@launch
                }
                runCatching {
                    kotlinx.coroutines.withTimeout(8_000L) {
                        api.createPty(cwd = dir, title = "term-$idx", directory = dir)
                    }
                }
                    .onSuccess { created ->
                        ptyFallbackUntilMs = 0L
                        feedback.hapticTick(_state.value.settings.hapticFeedback)
                        _state.update { st ->
                            st.copy(
                                ptySessions = st.ptySessions + created,
                                activePtyId = created.id,
                                ptyOutputs = st.ptyOutputs + (created.id to ""),
                            )
                        }
                        connectPtyIfNeeded(created.id)
                    }
                    .onFailure {
                        // Briefly cool down real-PTY attempts and fall back to /api/shell;
                        // cooldown expires automatically (and resets on reconnect) so upgrading/restarting opencode restores real PTY.
                        ptyFallbackUntilMs = System.currentTimeMillis() + 15_000L
                        feedback.hapticTick(_state.value.settings.hapticFeedback)
                        createVirtualShellTab(dir)
                    }
            } finally {
                isCreatingPty = false
            }
        }
    }

    fun selectPtySession(ptyId: String) {
        _state.update { it.copy(activePtyId = ptyId) }
        if (!ptyId.startsWith("shell_")) {
            connectPtyIfNeeded(ptyId)
        }
    }

    fun closePtySession(ptyId: String) {
        ptySockets.remove(ptyId)?.close(1000, "closed")
        lastSentPtySize.remove(ptyId)
        val runningShell = activeShellRunIds.remove(ptyId)
        shellTabCwds.remove(ptyId)
        shellTabHistory.remove(ptyId)
        shellTabHistIdx.remove(ptyId)
        shellTabInputBuf.remove(ptyId)
        shellTabCursorPos.remove(ptyId)
        viewModelScope.launch {
            if (ptyId.startsWith("shell_")) {
                if (runningShell != null) api.killShell(runningShell, effectiveDir())
            } else {
                api.deletePty(ptyId, effectiveDir())
            }
            _state.update { st ->
                val remaining = st.ptySessions.filterNot { it.id == ptyId }
                val nextActive = if (st.activePtyId == ptyId) remaining.lastOrNull()?.id else st.activePtyId
                st.copy(
                    ptySessions = remaining,
                    activePtyId = nextActive,
                    ptyOutputs = st.ptyOutputs - ptyId,
                )
            }
        }
    }

    fun navigateShellHistory(up: Boolean): String? {
        val tabId = _state.value.activePtyId ?: return null
        val hist = shellTabHistory[tabId] ?: return null
        if (hist.isEmpty()) return null
        val cur = shellTabHistIdx[tabId] ?: -1
        val next = if (up) {
            if (cur == -1) hist.lastIndex else (cur - 1).coerceAtLeast(0)
        } else {
            if (cur == -1) -1 else if (cur + 1 >= hist.size) -1 else cur + 1
        }
        shellTabHistIdx[tabId] = next
        return if (next == -1) "" else hist[next]
    }

    fun sendPtyInput(data: String) {
        val ptyId = _state.value.activePtyId ?: return
        if (ptyId.startsWith("shell_")) {
            handleShellTabInput(ptyId, data)
            return
        }
        val ws = ptySockets[ptyId]
        if (ws != null) {
            if (!ws.send(data)) {
                ptySockets.remove(ptyId)
                runCatching { ws.cancel() }
                connectPtyIfNeeded(ptyId)
            }
        } else {
            connectPtyIfNeeded(ptyId)
        }
    }

    private fun handleShellTabInput(tabId: String, data: String) {
        val buf = shellTabInputBuf.getOrPut(tabId) { StringBuilder() }
        var cur = (shellTabCursorPos[tabId] ?: buf.length).coerceIn(0, buf.length)

        // CTRL+C (\u0003) -> kill running process or cancel current typed line
        if (data == "\u0003") {
            val runningId = activeShellRunIds.remove(tabId)
            buf.clear()
            shellTabCursorPos[tabId] = 0
            if (runningId != null) {
                appendPtyChunk(tabId, "^C\r\n")
                viewModelScope.launch { api.killShell(runningId, effectiveDir()) }
            } else {
                appendPtyChunk(tabId, "^C\r\n${shellPromptFor(tabId)}")
            }
            return
        }
        // CTRL+L (\u000C) -> clear screen and show prompt
        if (data == "\u000C") {
            val curTyped = buf.toString()
            val back = (curTyped.length - cur).coerceAtLeast(0)
            val backSeq = if (back > 0) "\u001B[${back}D" else ""
            clearAndResetPtyOutput(tabId, "${shellPromptFor(tabId)}$curTyped$backSeq")
            return
        }
        // CTRL+U (\u0015) -> erase current line
        if (data == "\u0015") {
            buf.clear()
            shellTabCursorPos[tabId] = 0
            redrawShellInputLine(tabId)
            return
        }
        // CTRL+A (\u0001) or Home -> jump to start of line
        if (data == "\u0001" || data == "\u001B[H" || data == "\u001B[1~" || data == "\u001BOH") {
            shellTabCursorPos[tabId] = 0
            redrawShellInputLine(tabId)
            return
        }
        // CTRL+E (\u0005) or End -> jump to end of line
        if (data == "\u0005" || data == "\u001B[F" || data == "\u001B[4~" || data == "\u001BOF") {
            shellTabCursorPos[tabId] = buf.length
            redrawShellInputLine(tabId)
            return
        }
        // CTRL+K (\u000B) -> kill from cursor to end of line
        if (data == "\u000B") {
            if (cur < buf.length) {
                buf.delete(cur, buf.length)
                shellTabCursorPos[tabId] = cur
                redrawShellInputLine(tabId)
            }
            return
        }
        // CTRL+W (\u0017) -> delete previous word
        if (data == "\u0017") {
            if (cur > 0) {
                var i = cur
                while (i > 0 && buf[i - 1] == ' ') i--
                while (i > 0 && buf[i - 1] != ' ') i--
                buf.delete(i, cur)
                shellTabCursorPos[tabId] = i
                redrawShellInputLine(tabId)
            }
            return
        }
        // CTRL+D (\u0004) -> close tab if line empty, else forward-delete char
        if (data == "\u0004") {
            if (buf.isEmpty()) {
                closePtySession(tabId)
            } else if (cur < buf.length) {
                buf.deleteCharAt(cur)
                shellTabCursorPos[tabId] = cur
                redrawShellInputLine(tabId)
            }
            return
        }
        // Up / Down arrow -> recall command history right on the prompt line
        if (data == "\u001B[A" || data == "\u001B[B") {
            val recalled = navigateShellHistory(up = (data == "\u001B[A")) ?: return
            buf.clear()
            buf.append(recalled)
            shellTabCursorPos[tabId] = buf.length
            redrawShellInputLine(tabId)
            return
        }
        // Left / Right arrow -> real cursor movement inside the line!
        if (data == "\u001B[D") {
            if (cur > 0) {
                shellTabCursorPos[tabId] = cur - 1
                appendPtyChunk(tabId, "\u001B[1D")
            }
            return
        }
        if (data == "\u001B[C") {
            if (cur < buf.length) {
                shellTabCursorPos[tabId] = cur + 1
                appendPtyChunk(tabId, "\u001B[1C")
            }
            return
        }
        // Forward Delete (\u001B[3~)
        if (data == "\u001B[3~") {
            if (cur < buf.length) {
                buf.deleteCharAt(cur)
                shellTabCursorPos[tabId] = cur
                redrawShellInputLine(tabId)
            }
            return
        }
        // Ignore other unhandled escape sequences
        if (data.startsWith("\u001B")) return

        // Real Tab autocomplete for files/folders in current directory
        if (data == "\t") {
            val prefixBeforeCursor = buf.substring(0, cur)
            val tokenStart = prefixBeforeCursor.lastIndexOf(' ') + 1
            val token = prefixBeforeCursor.substring(tokenStart)
            val curDir = shellTabCwds[tabId].orEmpty().ifBlank { effectiveDir() }.ifBlank { null }
            viewModelScope.launch {
                val safeTok = token.replace("'", "'\"'\"'")
                val compCmd = "bash -c 'compgen -f -- \"$safeTok\" | head -n 30'"
                val matches = runCatching {
                    val runInfo = api.createShellCommand(command = compCmd, cwd = curDir, directory = curDir)
                    var out = ""
                    var c = 0L
                    repeat(15) {
                        delay(60)
                        val chunk = api.getShellOutput(runInfo.id, c, curDir)
                        if (chunk != null && chunk.output.isNotEmpty()) {
                            c = chunk.cursor
                            out += chunk.output
                        }
                        val info = api.getShellInfo(runInfo.id, curDir)
                        if (info == null || info.status != "running") return@repeat
                    }
                    out.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                }.getOrDefault(emptyList())

                if (matches.isEmpty()) return@launch
                if (matches.size == 1) {
                    val completion = matches.first()
                    val suffix = completion.removePrefix(token)
                    if (suffix.isNotEmpty()) {
                        val b = shellTabInputBuf.getOrPut(tabId) { StringBuilder() }
                        val pos = (shellTabCursorPos[tabId] ?: b.length).coerceIn(0, b.length)
                        b.insert(pos, suffix)
                        shellTabCursorPos[tabId] = pos + suffix.length
                        redrawShellInputLine(tabId)
                    }
                } else {
                    // Find longest common prefix
                    var lcp = matches.first()
                    for (m in matches.drop(1)) {
                        lcp = lcp.commonPrefixWith(m)
                        if (lcp.isEmpty()) break
                    }
                    val suffix = lcp.removePrefix(token)
                    if (suffix.isNotEmpty()) {
                        val b = shellTabInputBuf.getOrPut(tabId) { StringBuilder() }
                        val pos = (shellTabCursorPos[tabId] ?: b.length).coerceIn(0, b.length)
                        b.insert(pos, suffix)
                        shellTabCursorPos[tabId] = pos + suffix.length
                        redrawShellInputLine(tabId)
                    } else {
                        val listLine = matches.joinToString("  ")
                        appendPtyChunk(tabId, "\r\n\u001B[36m$listLine\u001B[0m\r\n")
                        redrawShellInputLine(tabId)
                    }
                }
            }
            return
        }

        // Process character-by-character so direct keyboard typing, mid-line edit, Backspace, Enter, and Paste all work smoothly!
        val echoOut = StringBuilder()
        var needsFullRedraw = false
        var pendingCommand: String? = null
        for (ch in data) {
            when (ch) {
                '\u007F', '\b' -> {
                    if (cur > 0 && buf.isNotEmpty()) {
                        buf.deleteCharAt(cur - 1)
                        cur--
                        if (cur == buf.length && !needsFullRedraw) {
                            echoOut.append("\b \b")
                        } else {
                            needsFullRedraw = true
                        }
                    }
                }
                '\r', '\n' -> {
                    echoOut.append("\r\n")
                    pendingCommand = buf.toString().trim()
                    buf.clear()
                    cur = 0
                    needsFullRedraw = false
                }
                else -> {
                    if (ch >= ' ') {
                        if (cur == buf.length) {
                            buf.append(ch)
                            cur++
                            if (!needsFullRedraw) echoOut.append(ch)
                        } else {
                            buf.insert(cur, ch)
                            cur++
                            needsFullRedraw = true
                        }
                    }
                }
            }
        }
        shellTabCursorPos[tabId] = cur
        if (needsFullRedraw) {
            redrawShellInputLine(tabId)
        } else if (echoOut.isNotEmpty()) {
            appendPtyChunk(tabId, echoOut.toString())
        }
        val cmd = pendingCommand ?: return
        if (cmd.isEmpty()) {
            appendPtyChunk(tabId, shellPromptFor(tabId))
            return
        }
        if (cmd == "clear" || cmd == "cls") {
            clearAndResetPtyOutput(tabId, shellPromptFor(tabId))
            return
        }
        if (cmd == "exit") {
            closePtySession(tabId)
            return
        }

        val hist = shellTabHistory.getOrPut(tabId) { mutableListOf() }
        if (hist.lastOrNull() != cmd) hist.add(cmd)
        shellTabHistIdx[tabId] = -1

        val curDir = shellTabCwds[tabId].orEmpty().ifBlank { effectiveDir() }

        viewModelScope.launch {
            val startMarker = "__OC_START_MARKER__"
            val pwdMarker = "__OC_PWD_MARKER__"
            val isWindowsDir = curDir.contains("\\") || (curDir.length >= 2 && curDir[1] == ':')
            val useStartMarker = !isWindowsDir
            val wrapped = if (isWindowsDir) {
                cmd
            } else {
                // Global POSIX real-PTY command runner via standard `script` (util-linux / BSD / Termux):
                // - Runs interactive bash (-i) inside a genuine pseudo-TTY so ~/.bashrc loads completely
                //   (aliases like `la`, functions like `z`/zoxide, dircolors, and 256-color/truecolor)
                // - Strips any startup clear/MOTD emitted before startMarker
                // - Never prints "exit" (lets bash finish naturally without an explicit exit command)
                val cols = terminalCols.coerceAtLeast(20)
                val rows = terminalRows.coerceAtLeast(8)
                val innerScript = buildString {
                    append("stty cols ").append(cols).append(" rows ").append(rows).append(" 2>/dev/null || true\n")
                    append("printf '%s\\n' '").append(startMarker).append("'\n")
                    append(cmd).append('\n')
                    append("printf '\\n%s%s\\n' '").append(pwdMarker).append("' \"\$PWD\"\n")
                }
                val escapedInner = innerScript.replace("'", "'\"'\"'")
                val envPrefix = "TERM=xterm-256color COLORTERM=truecolor COLUMNS=$cols LINES=$rows CLICOLOR=1 CLICOLOR_FORCE=1 FORCE_COLOR=1 _ZO_DOCTOR=0"
                val bashCall = "bash -ic '$escapedInner'"
                val escapedBashCall = bashCall.replace("'", "'\"'\"'")
                "if command -v script >/dev/null 2>&1 && command -v bash >/dev/null 2>&1; then " +
                    "$envPrefix script -q -c '$escapedBashCall' /dev/null </dev/null 2>&1; " +
                    "elif command -v bash >/dev/null 2>&1; then " +
                    "$envPrefix bash -ic '$escapedInner' </dev/null; " +
                    "else $envPrefix sh -c '$escapedInner' </dev/null; fi"
            }
            val dirParam = curDir.ifBlank { null }
            runCatching {
                api.createShellCommand(command = wrapped, cwd = dirParam, directory = dirParam)
            }.onSuccess { runInfo ->
                activeShellRunIds[tabId] = runInfo.id
                var cursor = 0L
                val rawBuf = StringBuilder()
                val preStartBuf = StringBuilder()
                var started = !useStartMarker
                var pollCount = 0

                fun emitCleanBody(raw: String) {
                    val cleaned = raw
                        .replace("\r\n", "\n")
                        .split("\n")
                        .filterNot { line ->
                            line.startsWith(pwdMarker) ||
                                line.contains(startMarker) ||
                                line.contains("cannot set terminal process group") ||
                                line.contains("no job control in this shell") ||
                                line.trim() == "exit"
                        }
                        .joinToString("\r\n")
                    if (cleaned.isNotEmpty()) {
                        appendPtyChunk(tabId, cleaned)
                    }
                }

                fun processChunk(text: String) {
                    rawBuf.append(text)
                    if (started) {
                        emitCleanBody(text)
                    } else {
                        preStartBuf.append(text)
                        val idx = preStartBuf.indexOf(startMarker)
                        if (idx >= 0) {
                            started = true
                            var afterIdx = idx + startMarker.length
                            if (afterIdx < preStartBuf.length && preStartBuf[afterIdx] == '\r') afterIdx++
                            if (afterIdx < preStartBuf.length && preStartBuf[afterIdx] == '\n') afterIdx++
                            val tail = preStartBuf.substring(afterIdx)
                            preStartBuf.clear()
                            if (tail.isNotEmpty()) emitCleanBody(tail)
                        }
                    }
                }

                while (pollCount < 600) {
                    pollCount++
                    val chunk = runCatching { api.getShellOutput(runInfo.id, cursor, dirParam) }.getOrNull()
                    if (chunk != null && chunk.output.isNotEmpty()) {
                        cursor = chunk.cursor
                        processChunk(chunk.output)
                    }
                    val statusInfo = runCatching { api.getShellInfo(runInfo.id, dirParam) }.getOrNull()
                    if (statusInfo == null || statusInfo.status != "running") {
                        // Drain any final bytes after completion
                        val finalChunk = runCatching { api.getShellOutput(runInfo.id, cursor, dirParam) }.getOrNull()
                        if (finalChunk != null && finalChunk.output.isNotEmpty()) {
                            processChunk(finalChunk.output)
                        }
                        // If startMarker was never emitted (e.g. syntax error before marker), still show output
                        if (!started && preStartBuf.isNotEmpty()) {
                            emitCleanBody(preStartBuf.toString())
                            preStartBuf.clear()
                        }
                        if (rawBuf.isNotEmpty() && !rawBuf.endsWith("\n")) {
                            appendPtyChunk(tabId, "\r\n")
                        }
                        break
                    }
                    delay(180)
                }
                activeShellRunIds.remove(tabId)
                // Persist updated working directory if user ran `cd ...`
                val newPwd = rawBuf.toString()
                    .lines()
                    .lastOrNull { it.startsWith(pwdMarker) }
                    ?.removePrefix(pwdMarker)
                    ?.trim()
                if (!newPwd.isNullOrBlank()) {
                    shellTabCwds[tabId] = newPwd
                    val folderTag = newPwd.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifBlank { "sh" }
                    _state.update { st ->
                        st.copy(ptySessions = st.ptySessions.map {
                            if (it.id == tabId) it.copy(cwd = newPwd, title = folderTag) else it
                        })
                    }
                }
                appendPtyChunk(tabId, shellPromptFor(tabId))
            }.onFailure { e ->
                appendPtyChunk(tabId, "\u001B[31mError: ${e.message}\u001B[0m\r\n${shellPromptFor(tabId)}")
            }
        }
    }

    fun clearActivePtyOutput() {
        val ptyId = _state.value.activePtyId ?: return
        val resetContent = if (ptyId.startsWith("shell_")) {
            shellTabInputBuf[ptyId]?.clear()
            shellTabCursorPos[ptyId] = 0
            shellPromptFor(ptyId)
        } else {
            ""
        }
        clearAndResetPtyOutput(ptyId, resetContent)
    }

    private fun clearAndResetPtyOutput(ptyId: String, initialText: String) {
        val seq = ptyChunkSeq.computeIfAbsent(ptyId) { java.util.concurrent.atomic.AtomicLong(0L) }.incrementAndGet()
        // RIS (\u001Bc) atomically clears scrollback + viewport + homes cursor inside the exact same
        // ordered chunk stream as initialText, avoiding any clear/prompt race between separate flows.
        _ptyLiveChunks.tryEmit(Triple(ptyId, seq, "\u001Bc$initialText"))
        _state.update { st -> st.copy(ptyOutputs = st.ptyOutputs + (ptyId to initialText)) }
    }

    private fun handleRemotePtyExited(ptyId: String, deleteOnServer: Boolean = false) {
        ptySockets.remove(ptyId)?.close(1000, "closed")
        lastSentPtySize.remove(ptyId)
        ptyChunkSeq.remove(ptyId)
        val existed = _state.value.ptySessions.any { it.id == ptyId }
        if (!existed) return
        _state.update { st ->
            val remaining = st.ptySessions.filterNot { it.id == ptyId }
            val nextActive = if (st.activePtyId == ptyId) remaining.lastOrNull()?.id else st.activePtyId
            st.copy(
                ptySessions = remaining,
                activePtyId = nextActive,
                ptyOutputs = st.ptyOutputs - ptyId,
            )
        }
        if (deleteOnServer && !ptyId.startsWith("shell_")) {
            viewModelScope.launch { api.deletePty(ptyId, effectiveDir()) }
        }
    }

    private fun connectPtyIfNeeded(ptyId: String) {
        if (ptySockets.containsKey(ptyId)) return
        val dir = effectiveDir()
        val ws = api.connectPtyWebSocket(
            ptyId = ptyId,
            directory = dir,
            listener = object : okhttp3.WebSocketListener() {
                override fun onOpen(webSocket: okhttp3.WebSocket, response: okhttp3.Response) {
                    // Only send an initial resize once TerminalView has measured its actual cols/rows.
                    // Sending a premature 64x28 resize before measurement causes a double-resize on ConPTY.
                    if (!hasMeasuredTerminalSize) return
                    val cols = terminalCols.coerceAtLeast(20)
                    val rows = terminalRows.coerceAtLeast(8)
                    if (lastSentPtySize[ptyId] != (cols to rows)) {
                        lastSentPtySize[ptyId] = cols to rows
                        viewModelScope.launch { api.resizePty(ptyId, cols = cols, rows = rows, directory = dir) }
                    }
                }

                override fun onMessage(webSocket: okhttp3.WebSocket, text: String) {
                    if (ptyCursorControlRegex.matches(text)) return
                    val clean = ptyLeadingCursorRegex.replaceFirst(text, "")
                    if (clean.isNotEmpty()) appendPtyChunk(ptyId, clean)
                }

                override fun onMessage(webSocket: okhttp3.WebSocket, bytes: okio.ByteString) {
                    // OpenCode v2 sends 0x00-prefixed JSON cursor metadata frames (e.g. \0{"cursor":11})
                    if (bytes.size > 0 && bytes[0] == 0.toByte()) return
                    val text = bytes.utf8()
                    if (ptyCursorControlRegex.matches(text)) return
                    val clean = ptyLeadingCursorRegex.replaceFirst(text, "")
                    if (clean.isNotEmpty()) appendPtyChunk(ptyId, clean)
                }

                override fun onClosing(webSocket: okhttp3.WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                    if (ptySockets[ptyId] === webSocket) {
                        handleRemotePtyExited(ptyId, deleteOnServer = true)
                    }
                }

                override fun onClosed(webSocket: okhttp3.WebSocket, code: Int, reason: String) {
                    if (ptySockets[ptyId] === webSocket) {
                        handleRemotePtyExited(ptyId, deleteOnServer = true)
                    }
                }

                override fun onFailure(webSocket: okhttp3.WebSocket, t: Throwable, response: okhttp3.Response?) {
                    if (ptySockets[ptyId] === webSocket) {
                        ptySockets.remove(ptyId)
                        appendPtyChunk(ptyId, "\n[disconnected: ${t.message ?: "closed"}]\n")
                    }
                }
            },
        )
        ptySockets[ptyId] = ws
    }

    private fun appendPtyChunk(ptyId: String, chunk: String) {
        if (chunk.isEmpty()) return
        val seq = ptyChunkSeq.computeIfAbsent(ptyId) { java.util.concurrent.atomic.AtomicLong(0L) }.incrementAndGet()
        _ptyLiveChunks.tryEmit(Triple(ptyId, seq, chunk))
        _state.update { st ->
            val cur = st.ptyOutputs[ptyId].orEmpty()
            // Keep a bounded replay snapshot trimmed on a newline boundary so reopening Terminal never slices mid-ANSI escape.
            val combined = cur + chunk
            val trimmed = if (combined.length > 60_000) {
                val cutIdx = combined.indexOf('\n', combined.length - 48_000)
                if (cutIdx in 0 until combined.length - 1) combined.substring(cutIdx + 1) else combined.takeLast(48_000)
            } else {
                combined
            }
            st.copy(ptyOutputs = st.ptyOutputs + (ptyId to trimmed))
        }
    }

    override fun onCleared() {
        super.onCleared()
        ptySockets.values.forEach { runCatching { it.close(1000, "cleared") } }
        ptySockets.clear()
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

    private fun resetServerStateForSwitch(targetDir: String, toast: String? = null) {
        sseJob?.cancel()
        fallbackPollJob?.cancel()
        refreshJob?.cancel()
        loadMessagesJob?.cancel()
        loadOlderMessagesJob?.cancel()
        terminalInitJob?.cancel()
        ptyResizeJob?.cancel()
        lastSentPtySize.clear()
        pendingStreamClear = false
        pendingMarkIdleSessionId = null
        _liveStream.value = "" to ""
        ptySockets.values.forEach { runCatching { it.close(1000, "server_changed") } }
        ptySockets.clear()
        shellTabCwds.clear()
        shellTabHistory.clear()
        shellTabHistIdx.clear()
        shellTabInputBuf.clear()
        shellTabCursorPos.clear()
        activeShellRunIds.clear()
        ptyFallbackUntilMs = 0L

        _state.update {
            it.copy(
                connection = ConnectionState.CONNECTING,
                serverInfo = null,
                sessions = emptyList(),
                pendingAttachments = getDraftAttachments(activeDraftKey(null)),
                currentSession = null,
                messages = emptyList(),
                hasMoreMessages = false,
                isLoadingOlderMessages = false,
                olderPageFailed = false,
                isLoadingFullHistory = false,
                fullHistoryLoadFailed = false,
                streamingText = "",
                streamingReasoning = "",
                activeSessionIds = emptySet(),
                models = emptyList(),
                defaultModel = null,
                defaultModelId = null,
                agents = emptyList(),
                providers = emptyList(),
                integrations = emptyList(),
                savedPermissions = emptyList(),
                mcpServers = emptyList(),
                mcpResources = emptyList(),
                serverCommands = emptyList(),
                skills = emptyList(),
                pendingPermissions = emptyList(),
                pendingForms = emptyList(),
                projects = emptyList(),
                activeWorkingDir = targetDir,
                folderBrowsePath = targetDir,
                folderBrowseEntries = emptyList(),
                ptySessions = emptyList(),
                activePtyId = null,
                ptyOutputs = emptyMap(),
                rawConfigJson = "",
                toastMessage = toast,
            )
        }
    }

    fun probeAllServers() {
        val servers = _state.value.settings.servers
        if (servers.isEmpty()) return
        viewModelScope.launch {
            servers.forEach { srv ->
                launch {
                    val activeId = _state.value.settings.activeServerId
                    if (srv.id == activeId && _state.value.connection == ConnectionState.CONNECTED) {
                        _state.update { it.copy(serverStatuses = it.serverStatuses + (srv.id to ConnectionState.CONNECTED)) }
                        return@launch
                    }
                    _state.update { it.copy(serverStatuses = it.serverStatuses + (srv.id to ConnectionState.CONNECTING)) }
                    val res = api.probeServer(srv.url, srv.password, timeoutSec = 3L)
                    val st = when (res) {
                        is OpenCodeApi.ProbeResult.Ok -> ConnectionState.CONNECTED
                        is OpenCodeApi.ProbeResult.Unauthorized,
                        is OpenCodeApi.ProbeResult.Error -> ConnectionState.DISCONNECTED
                    }
                    _state.update { it.copy(serverStatuses = it.serverStatuses + (srv.id to st)) }
                }
            }
        }
    }

    fun switchServer(serverId: String) {
        val target = _state.value.settings.servers.find { it.id == serverId } ?: return
        pendingSessionRestore = null
        viewModelScope.launch {
            feedback.hapticTick(_state.value.settings.hapticFeedback)
            prefs.setActiveServer(target.id)
            api.baseUrl = target.url
            api.password = target.password
            resetServerStateForSwitch(
                targetDir = target.workingDirectory,
                toast = "Switching to ${target.name}...",
            )
            connectAndLoad(
                autoStartIfDown = target.isTermuxLocal && _state.value.settings.autoStartTermux,
                showErrors = true,
            )
        }
    }

    fun addOrUpdateServer(
        profile: com.darkboyjyoti.opencode.data.ServerProfile,
        connectNow: Boolean = false,
        makeDefault: Boolean = false,
    ) {
        if (profile.isTermuxLocal && profile.password.trim().isEmpty()) {
            _state.update {
                it.copy(connectionErrorDialog = "Password Required" to "Password is required to run OpenCode in Termux.")
            }
            return
        }
        viewModelScope.launch {
            val isEditingActive = profile.id == _state.value.settings.activeServerId
            prefs.upsertServer(
                profile = profile,
                makeActive = connectNow,
                makeDefault = makeDefault,
            )
            feedback.hapticTick(_state.value.settings.hapticFeedback)
            if (connectNow || isEditingActive) {
                val normalizedUrl = com.darkboyjyoti.opencode.data.normalizeServerUrl(profile.url)
                val cleanPass = profile.password.trim()
                api.baseUrl = normalizedUrl
                api.password = cleanPass
                resetServerStateForSwitch(
                    targetDir = profile.workingDirectory.trim(),
                    toast = "Connecting to ${profile.name.ifBlank { normalizedUrl }}...",
                )
                connectAndLoad(
                    autoStartIfDown = profile.isTermuxLocal && _state.value.settings.autoStartTermux,
                    showErrors = true,
                )
            } else {
                _state.update { it.copy(toastMessage = "Saved ${profile.name}") }
                probeAllServers()
            }
        }
    }

    fun deleteServer(serverId: String) {
        if (_state.value.settings.servers.size <= 1) {
            _state.update { it.copy(toastMessage = "At least one server is required") }
            return
        }
        viewModelScope.launch {
            val wasActive = serverId == _state.value.settings.activeServerId
            prefs.deleteServer(serverId)
            feedback.hapticTick(_state.value.settings.hapticFeedback)
            if (wasActive) {
                val next = prefs.settingsFlow.first().activeServer
                if (next != null) {
                    api.baseUrl = next.url
                    api.password = next.password
                    resetServerStateForSwitch(next.workingDirectory, "Switched to ${next.name}")
                    connectAndLoad(autoStartIfDown = next.isTermuxLocal && _state.value.settings.autoStartTermux, showErrors = false)
                }
            } else {
                _state.update { it.copy(toastMessage = "Server removed") }
            }
        }
    }

    fun togglePinServer(serverId: String) {
        viewModelScope.launch {
            prefs.togglePinServer(serverId)
            feedback.hapticTick(_state.value.settings.hapticFeedback)
        }
    }

    fun setDefaultServer(serverId: String) {
        val srv = _state.value.settings.servers.find { it.id == serverId } ?: return
        viewModelScope.launch {
            prefs.setDefaultServer(serverId)
            feedback.hapticTick(_state.value.settings.hapticFeedback)
            _state.update { it.copy(toastMessage = "Default startup server -> ${srv.name}") }
        }
    }

    fun submitServerPasswordPrompt(newPassword: String) {
        val srv = _state.value.passwordPromptServer ?: return
        val clean = newPassword.trim()
        if (srv.isTermuxLocal && clean.isEmpty()) {
            _state.update { it.copy(passwordPromptError = "Password is required for Termux local server.") }
            return
        }
        viewModelScope.launch {
            prefs.updateServerPassword(srv.id, clean)
            if (srv.id == _state.value.settings.activeServerId) {
                api.password = clean
            }
            _state.update { it.copy(passwordPromptServer = null, passwordPromptError = null) }
            connectAndLoad(
                autoStartIfDown = srv.isTermuxLocal && _state.value.settings.autoStartTermux,
                showErrors = true,
            )
        }
    }

    fun dismissServerPasswordPrompt() {
        _state.update { it.copy(passwordPromptServer = null, passwordPromptError = null) }
    }

    fun dismissConnectionErrorDialog() {
        _state.update { it.copy(connectionErrorDialog = null) }
    }

    fun saveSettings(url: String, port: Int, password: String, workDir: String) {
        viewModelScope.launch {
            val cleanUrl = com.darkboyjyoti.opencode.data.normalizeServerUrl(url)
            val cleanPass = password.trim()
            val cleanDir = workDir.trim()
            prefs.updateServer(cleanUrl, port, cleanPass, cleanDir)
            api.baseUrl = cleanUrl
            api.password = cleanPass
            resetServerStateForSwitch(cleanDir, "Reconnecting to new server...")
            connectAndLoad(autoStartIfDown = false, showErrors = true)
        }
    }

    fun setAutoStart(enabled: Boolean) = viewModelScope.launch { prefs.setAutoStart(enabled) }

    fun setAllowLanAccess(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setAllowLanAccess(enabled)
            val nextHost = if (enabled) "0.0.0.0" else "127.0.0.1"
            val s = _state.value.settings
            val localSrv = s.servers.find { it.isTermuxLocal } ?: s.activeServer
            val pass = localSrv?.password?.trim().orEmpty().ifBlank { s.serverPassword.trim() }
            val isLocalRunning = _state.value.standaloneEngineRunning ||
                (_state.value.connection == ConnectionState.CONNECTED &&
                    (s.activeServer?.isTermuxLocal == true || com.darkboyjyoti.opencode.data.isLocalhostUrl(s.serverUrl)))
            val builtInReady = standaloneRuntime.isBootstrapped() && standaloneRuntime.isOpenCodeInstalled()
            if (isLocalRunning && builtInReady && pass.isNotBlank()) {
                startTermuxServerWithHost(nextHost)
            } else {
                _state.update {
                    it.copy(
                        toastMessage = if (enabled) {
                            "LAN access enabled (0.0.0.0). Start server to apply."
                        } else {
                            "LAN access disabled (127.0.0.1 only)."
                        }
                    )
                }
            }
        }
    }
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefs.setThemeMode(mode) }
    fun setColorTheme(theme: ColorTheme) = viewModelScope.launch { prefs.setColorTheme(theme) }
    fun setShowReasoning(enabled: Boolean) = viewModelScope.launch { prefs.setShowReasoning(enabled) }
    fun setSoundFeedback(enabled: Boolean) = viewModelScope.launch { prefs.setSoundFeedback(enabled) }
    fun setHapticFeedback(enabled: Boolean) = viewModelScope.launch { prefs.setHapticFeedback(enabled) }
    fun setNotificationsEnabled(enabled: Boolean) = viewModelScope.launch { prefs.setNotificationsEnabled(enabled) }
    fun setKeepAliveEnabled(enabled: Boolean) = viewModelScope.launch { prefs.setKeepAliveEnabled(enabled) }
    fun setKeepScreenOnTerminal(enabled: Boolean) = viewModelScope.launch { prefs.setKeepScreenOnTerminal(enabled) }
    fun setKeepScreenOnWholeApp(enabled: Boolean) = viewModelScope.launch { prefs.setKeepScreenOnWholeApp(enabled) }
    fun setWakeLockEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setWakeLockEnabled(enabled) }
        com.darkboyjyoti.opencode.data.StandaloneEngineService.setWakeLock(getApplication(), enabled)
    }
    fun setDisplayName(name: String) = viewModelScope.launch { prefs.setDisplayName(name) }
    fun setOnlineHeroQuotes(enabled: Boolean) = viewModelScope.launch { prefs.setOnlineHeroQuotes(enabled) }

    fun setCleanPreviewCacheOnStartup(enabled: Boolean) =
        viewModelScope.launch { prefs.setCleanPreviewCacheOnStartup(enabled) }

    fun setPreviewCacheMaxAgeMinutes(minutes: Int) =
        viewModelScope.launch { prefs.setPreviewCacheMaxAgeMinutes(minutes) }

    private fun dirSizeRecursive(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        var total = 0L
        dir.listFiles()?.forEach { child ->
            total += if (child.isDirectory) dirSizeRecursive(child) else child.length()
        }
        return total
    }

    private fun cleanStalePreviewCache(maxAgeMinutes: Int): Long {
        val dir = File(getApplication<Application>().cacheDir, "preview")
        if (!dir.exists()) return 0L
        val cutoff = System.currentTimeMillis() - maxAgeMinutes.toLong() * 60_000L
        var freed = 0L
        dir.listFiles()?.forEach { f ->
            val newestMtime = if (f.isDirectory) {
                f.listFiles()?.maxOfOrNull { it.lastModified() } ?: f.lastModified()
            } else f.lastModified()
            if (newestMtime < cutoff) {
                freed += dirSizeRecursive(f)
                f.deleteRecursively()
            }
        }
        return freed
    }

    suspend fun getPreviewCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        val dir = File(getApplication<Application>().cacheDir, "preview")
        dirSizeRecursive(dir)
    }

    fun clearPreviewCacheNow(onDone: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val freed = withContext(Dispatchers.IO) {
                val dir = File(getApplication<Application>().cacheDir, "preview")
                val sz = dirSizeRecursive(dir)
                dir.listFiles()?.forEach { it.deleteRecursively() }
                sz
            }
            _state.update {
                it.copy(
                    toastMessage = if (freed > 0L) "Cleared preview cache (${formatTransferBytes(freed)})"
                    else "Preview cache is already empty"
                )
            }
            onDone(freed)
        }
    }

    // ── In-App GitHub Releases APK Updater ────────────────────────────────────
    private var appUpdateDownloadJob: Job? = null
    private var appUpdateActiveCall: okhttp3.Call? = null

    fun setAutoCheckAppUpdates(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setAutoCheckAppUpdates(enabled)
        }
    }

    fun checkForAppUpdate(manual: Boolean = false) {
        val cur = _state.value.appUpdate
        if (cur.phase == AppUpdatePhase.CHECKING || cur.phase == AppUpdatePhase.DOWNLOADING) return

        viewModelScope.launch {
            _state.update {
                it.copy(
                    appUpdate = it.appUpdate.copy(
                        phase = AppUpdatePhase.CHECKING,
                        errorMessage = null,
                    )
                )
            }
            val cfg = runCatching { prefs.settingsFlow.first() }.getOrDefault(_state.value.settings)
            when (val res = com.darkboyjyoti.opencode.data.AppUpdateManager.checkForUpdate()) {
                is com.darkboyjyoti.opencode.data.AppUpdateCheckResult.Available -> {
                    val isIgnored = !manual &&
                        cfg.ignoredAppUpdateVersion.isNotBlank() &&
                        cfg.ignoredAppUpdateVersion == res.info.normalizedVersion
                    _state.update {
                        it.copy(
                            appUpdate = AppUpdateUiState(
                                phase = AppUpdatePhase.UPDATE_AVAILABLE,
                                showModal = !manual && !isIgnored,
                                updateInfo = res.info,
                                lastCheckedAtMs = System.currentTimeMillis(),
                            ),
                            toastMessage = if (manual) "Update available" else it.toastMessage,
                        )
                    }
                }
                is com.darkboyjyoti.opencode.data.AppUpdateCheckResult.UpToDate -> {
                    _state.update {
                        it.copy(
                            appUpdate = it.appUpdate.copy(
                                phase = AppUpdatePhase.UP_TO_DATE,
                                showModal = false,
                                updateInfo = null,
                                errorMessage = null,
                                lastCheckedAtMs = System.currentTimeMillis(),
                            ),
                            toastMessage = if (manual) "You're up to date" else it.toastMessage,
                        )
                    }
                }
                is com.darkboyjyoti.opencode.data.AppUpdateCheckResult.Error -> {
                    _state.update {
                        it.copy(
                            appUpdate = it.appUpdate.copy(
                                phase = if (manual) AppUpdatePhase.ERROR else AppUpdatePhase.IDLE,
                                errorMessage = if (manual) res.message else null,
                                lastCheckedAtMs = System.currentTimeMillis(),
                            ),
                            toastMessage = if (manual) res.message else it.toastMessage,
                        )
                    }
                }
            }
        }
    }

    fun showAppUpdateModal() {
        val cur = _state.value.appUpdate
        if (cur.updateInfo != null) {
            _state.update { it.copy(appUpdate = it.appUpdate.copy(showModal = true)) }
        }
    }

    fun ignoreCurrentAppUpdate() {
        val ver = _state.value.appUpdate.updateInfo?.normalizedVersion.orEmpty()
        _state.update { it.copy(appUpdate = it.appUpdate.copy(showModal = false)) }
        if (ver.isNotBlank()) {
            viewModelScope.launch {
                prefs.setIgnoredAppUpdateVersion(ver)
            }
        }
    }

    fun dismissAppUpdateModal() {
        if (_state.value.appUpdate.phase == AppUpdatePhase.DOWNLOADING) return
        _state.update { it.copy(appUpdate = it.appUpdate.copy(showModal = false)) }
    }

    fun startAppUpdateDownload() {
        val info = _state.value.appUpdate.updateInfo ?: return
        if (_state.value.appUpdate.phase == AppUpdatePhase.DOWNLOADING) return

        appUpdateDownloadJob?.cancel()
        appUpdateDownloadJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    appUpdate = it.appUpdate.copy(
                        phase = AppUpdatePhase.DOWNLOADING,
                        showModal = true,
                        downloadPercent = 0,
                        downloadedBytes = 0L,
                        totalBytes = info.apkSizeBytes,
                        speedBytesPerSec = 0L,
                        errorMessage = null,
                        needsInstallPermission = false,
                    )
                )
            }
            try {
                val appCtx = getApplication<Application>()
                val apkFile = com.darkboyjyoti.opencode.data.AppUpdateManager.downloadApk(
                    context = appCtx,
                    url = info.apkUrl,
                    expectedSizeBytes = info.apkSizeBytes,
                    onCallCreated = { call -> appUpdateActiveCall = call },
                    onProgress = { pct, dl, total, spd ->
                        _state.update { st ->
                            st.copy(
                                appUpdate = st.appUpdate.copy(
                                    downloadPercent = pct,
                                    downloadedBytes = dl,
                                    totalBytes = total,
                                    speedBytesPerSec = spd,
                                )
                            )
                        }
                    },
                )
                appUpdateActiveCall = null
                val canInstall = com.darkboyjyoti.opencode.data.AppUpdateManager.canRequestPackageInstalls(appCtx)
                _state.update {
                    it.copy(
                        appUpdate = it.appUpdate.copy(
                            phase = AppUpdatePhase.READY_TO_INSTALL,
                            downloadPercent = 100,
                            downloadedApkPath = apkFile.absolutePath,
                            needsInstallPermission = !canInstall,
                            errorMessage = null,
                        )
                    )
                }
                if (canInstall) {
                    com.darkboyjyoti.opencode.data.AppUpdateManager.installApk(appCtx, apkFile)
                }
            } catch (e: CancellationException) {
                appUpdateActiveCall = null
                _state.update {
                    it.copy(
                        appUpdate = it.appUpdate.copy(
                            phase = AppUpdatePhase.UPDATE_AVAILABLE,
                            downloadPercent = 0,
                            downloadedBytes = 0L,
                            speedBytesPerSec = 0L,
                        )
                    )
                }
            } catch (e: Exception) {
                appUpdateActiveCall = null
                _state.update {
                    it.copy(
                        appUpdate = it.appUpdate.copy(
                            phase = AppUpdatePhase.ERROR,
                            errorMessage = e.message?.take(160) ?: "APK download failed",
                        )
                    )
                }
            }
        }
    }

    fun cancelAppUpdateDownload() {
        runCatching { appUpdateActiveCall?.cancel() }
        appUpdateActiveCall = null
        appUpdateDownloadJob?.cancel()
        appUpdateDownloadJob = null
        _state.update {
            it.copy(
                appUpdate = it.appUpdate.copy(
                    phase = AppUpdatePhase.UPDATE_AVAILABLE,
                    downloadPercent = 0,
                    downloadedBytes = 0L,
                    speedBytesPerSec = 0L,
                )
            )
        }
    }

    fun installDownloadedAppUpdate(context: android.content.Context) {
        val path = _state.value.appUpdate.downloadedApkPath ?: return
        val file = java.io.File(path)
        if (!file.exists()) {
            _state.update {
                it.copy(
                    appUpdate = it.appUpdate.copy(
                        phase = AppUpdatePhase.UPDATE_AVAILABLE,
                        downloadedApkPath = null,
                        errorMessage = "Cached APK not found. Please download again.",
                    )
                )
            }
            return
        }
        val canInstall = com.darkboyjyoti.opencode.data.AppUpdateManager.canRequestPackageInstalls(context)
        if (!canInstall) {
            _state.update { it.copy(appUpdate = it.appUpdate.copy(needsInstallPermission = true)) }
            com.darkboyjyoti.opencode.data.AppUpdateManager.openInstallPermissionSettings(context)
            return
        }
        _state.update { it.copy(appUpdate = it.appUpdate.copy(needsInstallPermission = false)) }
        val launched = com.darkboyjyoti.opencode.data.AppUpdateManager.installApk(context, file)
        if (!launched) {
            _state.update { it.copy(toastMessage = "Could not launch package installer") }
        }
    }

}

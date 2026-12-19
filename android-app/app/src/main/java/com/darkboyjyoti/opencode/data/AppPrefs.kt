package com.darkboyjyoti.opencode.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URI

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "opencode_prefs")

private val prefsJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

const val LOCAL_TERMUX_SERVER_ID = "local_termux"

enum class ThemeMode { SYSTEM, DARK, LIGHT }
enum class ColorTheme { CLAUDE, GEMINI, CHATGPT, OPENCODE }

@Serializable
data class ServerProfile(
    val id: String,
    val name: String,
    val url: String,
    val password: String = "",
    val workingDirectory: String = "",
    val isTermuxLocal: Boolean = false,
    val isPinned: Boolean = false,
)

fun normalizeServerUrl(raw: String): String {
    val trimmed = raw.trim().trimEnd('/')
    if (trimmed.isEmpty()) return "http://127.0.0.1:4097"
    return if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
        trimmed
    } else {
        "http://$trimmed"
    }
}

fun extractPortFromUrl(url: String, fallback: Int = 4097): Int {
    return runCatching {
        val uri = URI(normalizeServerUrl(url))
        if (uri.port > 0) uri.port
        else if (uri.scheme.equals("https", ignoreCase = true)) 443
        else fallback
    }.getOrDefault(fallback)
}

fun isLocalhostUrl(url: String): Boolean {
    val lower = url.lowercase()
    return lower.contains("127.0.0.1") || lower.contains("localhost") || lower.contains("[::1]")
}

data class UserSettings(
    val serverUrl: String = "http://127.0.0.1:4097",
    val serverPort: Int = 4097,
    val serverPassword: String = "",
    val workingDirectory: String = "",
    val servers: List<ServerProfile> = listOf(
        ServerProfile(
            id = LOCAL_TERMUX_SERVER_ID,
            name = "OpenCode (Built-in)",
            url = "http://127.0.0.1:4097",
            isTermuxLocal = true,
            isPinned = true,
        )
    ),
    val activeServerId: String = LOCAL_TERMUX_SERVER_ID,
    val defaultServerId: String = LOCAL_TERMUX_SERVER_ID,
    val autoStartTermux: Boolean = true,
    val allowLanAccess: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorTheme: ColorTheme = ColorTheme.OPENCODE,
    val showReasoning: Boolean = true,
    val soundFeedback: Boolean = true,
    val hapticFeedback: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val keepAliveEnabled: Boolean = true,
    val wakeLockEnabled: Boolean = true,
    val keepScreenOnTerminal: Boolean = true,
    val keepScreenOnWholeApp: Boolean = false,
    val pinnedSessionIds: Set<String> = emptySet(),
    val onboardingCompleted: Boolean = false,
    val terminalFontSizePx: Int = 0,
    val displayName: String = "",
    val onlineHeroQuotes: Boolean = true,
    val cleanPreviewCacheOnStartup: Boolean = true,
    val previewCacheMaxAgeMinutes: Int = 30,
    val autoCheckAppUpdates: Boolean = true,
    val ignoredAppUpdateVersion: String = "",
) {
    val activeServer: ServerProfile?
        get() = servers.find { it.id == activeServerId } ?: servers.firstOrNull()

    val bindHost: String
        get() = if (allowLanAccess) "0.0.0.0" else "127.0.0.1"
}

class AppPrefs(private val context: Context) {
    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val SERVER_PORT = intPreferencesKey("server_port")
        val SERVER_PASSWORD = stringPreferencesKey("server_password")
        val WORKING_DIR = stringPreferencesKey("working_dir")
        val SERVERS_JSON = stringPreferencesKey("servers_json")
        val ACTIVE_SERVER_ID = stringPreferencesKey("active_server_id")
        val DEFAULT_SERVER_ID = stringPreferencesKey("default_server_id")
        val AUTO_START = booleanPreferencesKey("auto_start_termux")
        val ALLOW_LAN_ACCESS = booleanPreferencesKey("allow_lan_access")
        val LIGHT_THEME = booleanPreferencesKey("light_theme")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COLOR_THEME = stringPreferencesKey("color_theme")
        val SHOW_REASONING = booleanPreferencesKey("show_reasoning")
        val SOUND_FEEDBACK = booleanPreferencesKey("sound_feedback")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        val KEEP_ALIVE = booleanPreferencesKey("keep_alive_enabled")
        val WAKE_LOCK = booleanPreferencesKey("wake_lock_enabled")
        val KEEP_SCREEN_ON_TERMINAL = booleanPreferencesKey("keep_screen_on_terminal")
        val KEEP_SCREEN_ON_WHOLE_APP = booleanPreferencesKey("keep_screen_on_whole_app")
        val PINNED_SESSIONS = stringSetPreferencesKey("pinned_sessions")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val TERMINAL_FONT_SIZE = intPreferencesKey("terminal_font_size_px")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val ONLINE_HERO_QUOTES = booleanPreferencesKey("online_hero_quotes")
        val CLEAN_PREVIEW_CACHE_ON_STARTUP = booleanPreferencesKey("clean_preview_cache_on_startup")
        val PREVIEW_CACHE_MAX_AGE_MINUTES = intPreferencesKey("preview_cache_max_age_minutes")
        val AUTO_CHECK_APP_UPDATES = booleanPreferencesKey("auto_check_app_updates")
        val IGNORED_APP_UPDATE_VERSION = stringPreferencesKey("ignored_app_update_version")
    }

    private fun resolveServers(p: Preferences): Triple<List<ServerProfile>, String, String> {
        val legacyPort = p[Keys.SERVER_PORT] ?: 4097
        val legacyUrl = normalizeServerUrl(p[Keys.SERVER_URL] ?: "http://127.0.0.1:$legacyPort")
        val legacyPass = p[Keys.SERVER_PASSWORD] ?: ""
        val legacyDir = p[Keys.WORKING_DIR] ?: ""

        val parsed = p[Keys.SERVERS_JSON]?.let { raw ->
            runCatching { prefsJson.decodeFromString<List<ServerProfile>>(raw) }.getOrNull()
        }?.takeIf { it.isNotEmpty() }

        val servers = if (parsed != null) {
            parsed
        } else {
            if (isLocalhostUrl(legacyUrl)) {
                listOf(
                    ServerProfile(
                        id = LOCAL_TERMUX_SERVER_ID,
                        name = "OpenCode (Built-in)",
                        url = legacyUrl,
                        password = legacyPass,
                        workingDirectory = legacyDir,
                        isTermuxLocal = true,
                        isPinned = true,
                    )
                )
            } else {
                listOf(
                    ServerProfile(
                        id = LOCAL_TERMUX_SERVER_ID,
                        name = "OpenCode (Built-in)",
                        url = "http://127.0.0.1:4097",
                        isTermuxLocal = true,
                        isPinned = true,
                    ),
                    ServerProfile(
                        id = "remote_migrated",
                        name = "Remote Server",
                        url = legacyUrl,
                        password = legacyPass,
                        workingDirectory = legacyDir,
                        isTermuxLocal = false,
                        isPinned = false,
                    ),
                )
            }
        }

        val fallbackId = if (parsed == null && !isLocalhostUrl(legacyUrl)) "remote_migrated" else LOCAL_TERMUX_SERVER_ID
        val activeId = p[Keys.ACTIVE_SERVER_ID]?.takeIf { id -> servers.any { it.id == id } } ?: fallbackId
        val defaultId = p[Keys.DEFAULT_SERVER_ID]?.takeIf { id -> servers.any { it.id == id } } ?: activeId
        return Triple(servers, activeId, defaultId)
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { p ->
        val (servers, activeId, defaultId) = resolveServers(p)
        val active = servers.find { it.id == activeId } ?: servers.first()
        val resolvedTheme = p[Keys.THEME_MODE]?.let { raw ->
            runCatching { ThemeMode.valueOf(raw) }.getOrNull()
        } ?: when (p[Keys.LIGHT_THEME]) {
            true -> ThemeMode.LIGHT
            false -> ThemeMode.DARK
            null -> ThemeMode.SYSTEM
        }
        val resolvedColor = p[Keys.COLOR_THEME]?.let { raw ->
            runCatching { ColorTheme.valueOf(raw) }.getOrNull()
        } ?: ColorTheme.OPENCODE
        UserSettings(
            serverUrl = active.url,
            serverPort = extractPortFromUrl(active.url),
            serverPassword = active.password,
            workingDirectory = active.workingDirectory,
            servers = servers,
            activeServerId = active.id,
            defaultServerId = defaultId,
            autoStartTermux = p[Keys.AUTO_START] ?: true,
            allowLanAccess = p[Keys.ALLOW_LAN_ACCESS] ?: false,
            themeMode = resolvedTheme,
            colorTheme = resolvedColor,
            showReasoning = p[Keys.SHOW_REASONING] ?: true,
            soundFeedback = p[Keys.SOUND_FEEDBACK] ?: true,
            hapticFeedback = p[Keys.HAPTIC_FEEDBACK] ?: true,
            notificationsEnabled = p[Keys.NOTIFICATIONS] ?: true,
            keepAliveEnabled = p[Keys.KEEP_ALIVE] ?: true,
            wakeLockEnabled = p[Keys.WAKE_LOCK] ?: true,
            keepScreenOnTerminal = p[Keys.KEEP_SCREEN_ON_TERMINAL] ?: true,
            keepScreenOnWholeApp = p[Keys.KEEP_SCREEN_ON_WHOLE_APP] ?: false,
            pinnedSessionIds = p[Keys.PINNED_SESSIONS] ?: emptySet(),
            onboardingCompleted = p[Keys.ONBOARDING_DONE] ?: active.password.isNotBlank(),
            terminalFontSizePx = p[Keys.TERMINAL_FONT_SIZE] ?: 0,
            displayName = p[Keys.DISPLAY_NAME] ?: "",
            onlineHeroQuotes = p[Keys.ONLINE_HERO_QUOTES] ?: true,
            cleanPreviewCacheOnStartup = p[Keys.CLEAN_PREVIEW_CACHE_ON_STARTUP] ?: true,
            previewCacheMaxAgeMinutes = p[Keys.PREVIEW_CACHE_MAX_AGE_MINUTES] ?: 30,
            autoCheckAppUpdates = p[Keys.AUTO_CHECK_APP_UPDATES] ?: true,
            ignoredAppUpdateVersion = p[Keys.IGNORED_APP_UPDATE_VERSION] ?: "",
        )
    }

    suspend fun upsertServer(
        profile: ServerProfile,
        makeActive: Boolean = false,
        makeDefault: Boolean = false,
    ) {
        context.dataStore.edit { p ->
            val (current, curActive, curDefault) = resolveServers(p)
            val normalized = profile.copy(
                name = profile.name.trim().ifBlank { if (profile.isTermuxLocal) "Termux (Local)" else "OpenCode Server" },
                url = normalizeServerUrl(profile.url),
                password = profile.password.trim(),
                workingDirectory = profile.workingDirectory.trim(),
            )
            val updated = if (current.any { it.id == normalized.id }) {
                current.map { if (it.id == normalized.id) normalized else it }
            } else {
                current + normalized
            }
            val nextActive = if (makeActive) normalized.id else curActive
            val nextDefault = if (makeDefault) normalized.id else curDefault
            val activeSrv = updated.find { it.id == nextActive } ?: normalized
            p[Keys.SERVERS_JSON] = prefsJson.encodeToString(updated)
            p[Keys.ACTIVE_SERVER_ID] = nextActive
            p[Keys.DEFAULT_SERVER_ID] = nextDefault
            p[Keys.SERVER_URL] = activeSrv.url
            p[Keys.SERVER_PORT] = extractPortFromUrl(activeSrv.url)
            p[Keys.SERVER_PASSWORD] = activeSrv.password
            p[Keys.WORKING_DIR] = activeSrv.workingDirectory
            p[Keys.ONBOARDING_DONE] = true
        }
    }

    suspend fun setActiveServer(serverId: String) {
        context.dataStore.edit { p ->
            val (current, _, curDefault) = resolveServers(p)
            val target = current.find { it.id == serverId } ?: return@edit
            p[Keys.SERVERS_JSON] = prefsJson.encodeToString(current)
            p[Keys.ACTIVE_SERVER_ID] = target.id
            p[Keys.DEFAULT_SERVER_ID] = curDefault
            p[Keys.SERVER_URL] = target.url
            p[Keys.SERVER_PORT] = extractPortFromUrl(target.url)
            p[Keys.SERVER_PASSWORD] = target.password
            p[Keys.WORKING_DIR] = target.workingDirectory
        }
    }

    suspend fun setDefaultServer(serverId: String) {
        context.dataStore.edit { p ->
            val (current, curActive, _) = resolveServers(p)
            if (current.none { it.id == serverId }) return@edit
            p[Keys.SERVERS_JSON] = prefsJson.encodeToString(current)
            p[Keys.ACTIVE_SERVER_ID] = curActive
            p[Keys.DEFAULT_SERVER_ID] = serverId
        }
    }

    suspend fun setTerminalFontSize(sizePx: Int) {
        context.dataStore.edit { p ->
            p[Keys.TERMINAL_FONT_SIZE] = sizePx.coerceIn(20, 60)
        }
    }

    suspend fun togglePinServer(serverId: String) {
        context.dataStore.edit { p ->
            val (current, curActive, curDefault) = resolveServers(p)
            val updated = current.map { if (it.id == serverId) it.copy(isPinned = !it.isPinned) else it }
            p[Keys.SERVERS_JSON] = prefsJson.encodeToString(updated)
            p[Keys.ACTIVE_SERVER_ID] = curActive
            p[Keys.DEFAULT_SERVER_ID] = curDefault
        }
    }

    suspend fun deleteServer(serverId: String) {
        context.dataStore.edit { p ->
            val (current, curActive, curDefault) = resolveServers(p)
            val updated = current.filterNot { it.id == serverId }
            if (updated.isEmpty()) return@edit
            val nextActive = if (curActive == serverId) updated.first().id else curActive
            val nextDefault = if (curDefault == serverId) updated.first().id else curDefault
            val activeSrv = updated.find { it.id == nextActive } ?: updated.first()
            p[Keys.SERVERS_JSON] = prefsJson.encodeToString(updated)
            p[Keys.ACTIVE_SERVER_ID] = nextActive
            p[Keys.DEFAULT_SERVER_ID] = nextDefault
            p[Keys.SERVER_URL] = activeSrv.url
            p[Keys.SERVER_PORT] = extractPortFromUrl(activeSrv.url)
            p[Keys.SERVER_PASSWORD] = activeSrv.password
            p[Keys.WORKING_DIR] = activeSrv.workingDirectory
        }
    }

    suspend fun updateServerPassword(serverId: String, password: String) {
        context.dataStore.edit { p ->
            val (current, curActive, curDefault) = resolveServers(p)
            val clean = password.trim()
            val updated = current.map { if (it.id == serverId) it.copy(password = clean) else it }
            p[Keys.SERVERS_JSON] = prefsJson.encodeToString(updated)
            p[Keys.ACTIVE_SERVER_ID] = curActive
            p[Keys.DEFAULT_SERVER_ID] = curDefault
            if (curActive == serverId) {
                p[Keys.SERVER_PASSWORD] = clean
            }
            p[Keys.ONBOARDING_DONE] = true
        }
    }

    suspend fun savePassword(password: String) {
        context.dataStore.edit { p ->
            val (current, curActive, curDefault) = resolveServers(p)
            val clean = password.trim()
            val updated = current.map { if (it.id == curActive) it.copy(password = clean) else it }
            p[Keys.SERVERS_JSON] = prefsJson.encodeToString(updated)
            p[Keys.ACTIVE_SERVER_ID] = curActive
            p[Keys.DEFAULT_SERVER_ID] = curDefault
            p[Keys.SERVER_PASSWORD] = clean
            p[Keys.ONBOARDING_DONE] = true
        }
    }

    suspend fun updateServer(url: String, port: Int, password: String, workDir: String) {
        context.dataStore.edit { p ->
            val (current, curActive, curDefault) = resolveServers(p)
            val cleanUrl = normalizeServerUrl(url)
            val cleanPass = password.trim()
            val cleanDir = workDir.trim()
            val updated = current.map {
                if (it.id == curActive) it.copy(url = cleanUrl, password = cleanPass, workingDirectory = cleanDir) else it
            }
            p[Keys.SERVERS_JSON] = prefsJson.encodeToString(updated)
            p[Keys.ACTIVE_SERVER_ID] = curActive
            p[Keys.DEFAULT_SERVER_ID] = curDefault
            p[Keys.SERVER_URL] = cleanUrl
            p[Keys.SERVER_PORT] = extractPortFromUrl(cleanUrl, port)
            p[Keys.SERVER_PASSWORD] = cleanPass
            p[Keys.WORKING_DIR] = cleanDir
            p[Keys.ONBOARDING_DONE] = true
        }
    }

    suspend fun setWorkingDirectory(dir: String) {
        val clean = dir.trim()
        if (clean.isNotBlank()) {
            context.dataStore.edit { p ->
                val (current, curActive, curDefault) = resolveServers(p)
                val updated = current.map { if (it.id == curActive) it.copy(workingDirectory = clean) else it }
                p[Keys.SERVERS_JSON] = prefsJson.encodeToString(updated)
                p[Keys.ACTIVE_SERVER_ID] = curActive
                p[Keys.DEFAULT_SERVER_ID] = curDefault
                p[Keys.WORKING_DIR] = clean
            }
        }
    }

    suspend fun setAutoStart(enabled: Boolean) = context.dataStore.edit { it[Keys.AUTO_START] = enabled }
    suspend fun setAllowLanAccess(enabled: Boolean) = context.dataStore.edit { it[Keys.ALLOW_LAN_ACCESS] = enabled }
    suspend fun setThemeMode(mode: ThemeMode) = context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun setColorTheme(theme: ColorTheme) = context.dataStore.edit { it[Keys.COLOR_THEME] = theme.name }
    suspend fun setShowReasoning(enabled: Boolean) = context.dataStore.edit { it[Keys.SHOW_REASONING] = enabled }
    suspend fun setSoundFeedback(enabled: Boolean) = context.dataStore.edit { it[Keys.SOUND_FEEDBACK] = enabled }
    suspend fun setHapticFeedback(enabled: Boolean) = context.dataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    suspend fun setNotificationsEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.NOTIFICATIONS] = enabled }
    suspend fun setKeepAliveEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.KEEP_ALIVE] = enabled }
    suspend fun setWakeLockEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.WAKE_LOCK] = enabled }
    suspend fun setKeepScreenOnTerminal(enabled: Boolean) = context.dataStore.edit { it[Keys.KEEP_SCREEN_ON_TERMINAL] = enabled }
    suspend fun setKeepScreenOnWholeApp(enabled: Boolean) = context.dataStore.edit { it[Keys.KEEP_SCREEN_ON_WHOLE_APP] = enabled }
    suspend fun setDisplayName(name: String) = context.dataStore.edit { it[Keys.DISPLAY_NAME] = name.trim().take(24) }
    suspend fun setOnlineHeroQuotes(enabled: Boolean) = context.dataStore.edit { it[Keys.ONLINE_HERO_QUOTES] = enabled }
    suspend fun setCleanPreviewCacheOnStartup(enabled: Boolean) = context.dataStore.edit { it[Keys.CLEAN_PREVIEW_CACHE_ON_STARTUP] = enabled }
    suspend fun setPreviewCacheMaxAgeMinutes(minutes: Int) = context.dataStore.edit { it[Keys.PREVIEW_CACHE_MAX_AGE_MINUTES] = minutes.coerceAtLeast(0) }
    suspend fun setAutoCheckAppUpdates(enabled: Boolean) = context.dataStore.edit { it[Keys.AUTO_CHECK_APP_UPDATES] = enabled }
    suspend fun setIgnoredAppUpdateVersion(version: String) = context.dataStore.edit { it[Keys.IGNORED_APP_UPDATE_VERSION] = version.trim() }

    suspend fun togglePinSession(sessionId: String) {
        context.dataStore.edit { p ->
            val current = p[Keys.PINNED_SESSIONS] ?: emptySet()
            p[Keys.PINNED_SESSIONS] = if (sessionId in current) current - sessionId else current + sessionId
        }
    }

    suspend fun removePinnedSession(sessionId: String) {
        context.dataStore.edit { p ->
            val current = p[Keys.PINNED_SESSIONS] ?: emptySet()
            if (sessionId in current) p[Keys.PINNED_SESSIONS] = current - sessionId
        }
    }
}

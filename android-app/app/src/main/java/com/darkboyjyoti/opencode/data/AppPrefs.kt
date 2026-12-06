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

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "opencode_prefs")

enum class ThemeMode { SYSTEM, DARK, LIGHT }
enum class ColorTheme { CLAUDE, GEMINI, CHATGPT, OPENCODE }

data class UserSettings(
    val serverUrl: String = "http://127.0.0.1:4096",
    val serverPort: Int = 4096,
    val serverPassword: String = "",
    val workingDirectory: String = "/data/data/com.termux/files/home",
    val autoStartTermux: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorTheme: ColorTheme = ColorTheme.CLAUDE,
    val showReasoning: Boolean = true,
    val soundFeedback: Boolean = true,
    val hapticFeedback: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val pinnedSessionIds: Set<String> = emptySet(),
    val onboardingCompleted: Boolean = false,
)

class AppPrefs(private val context: Context) {
    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val SERVER_PORT = intPreferencesKey("server_port")
        val SERVER_PASSWORD = stringPreferencesKey("server_password")
        val WORKING_DIR = stringPreferencesKey("working_dir")
        val AUTO_START = booleanPreferencesKey("auto_start_termux")
        val LIGHT_THEME = booleanPreferencesKey("light_theme")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COLOR_THEME = stringPreferencesKey("color_theme")
        val SHOW_REASONING = booleanPreferencesKey("show_reasoning")
        val SOUND_FEEDBACK = booleanPreferencesKey("sound_feedback")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        val PINNED_SESSIONS = stringSetPreferencesKey("pinned_sessions")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { p ->
        val port = p[Keys.SERVER_PORT] ?: 4096
        val pass = p[Keys.SERVER_PASSWORD] ?: ""
        val resolvedTheme = p[Keys.THEME_MODE]?.let { raw ->
            runCatching { ThemeMode.valueOf(raw) }.getOrNull()
        } ?: when (p[Keys.LIGHT_THEME]) {
            true -> ThemeMode.LIGHT
            false -> ThemeMode.DARK
            null -> ThemeMode.SYSTEM
        }
        val resolvedColor = p[Keys.COLOR_THEME]?.let { raw ->
            runCatching { ColorTheme.valueOf(raw) }.getOrNull()
        } ?: ColorTheme.CLAUDE
        UserSettings(
            serverUrl = p[Keys.SERVER_URL] ?: "http://127.0.0.1:$port",
            serverPort = port,
            serverPassword = pass,
            workingDirectory = p[Keys.WORKING_DIR] ?: "/data/data/com.termux/files/home",
            autoStartTermux = p[Keys.AUTO_START] ?: true,
            themeMode = resolvedTheme,
            colorTheme = resolvedColor,
            showReasoning = p[Keys.SHOW_REASONING] ?: true,
            soundFeedback = p[Keys.SOUND_FEEDBACK] ?: true,
            hapticFeedback = p[Keys.HAPTIC_FEEDBACK] ?: true,
            notificationsEnabled = p[Keys.NOTIFICATIONS] ?: true,
            pinnedSessionIds = p[Keys.PINNED_SESSIONS] ?: emptySet(),
            onboardingCompleted = p[Keys.ONBOARDING_DONE] ?: pass.isNotBlank(),
        )
    }

    suspend fun savePassword(password: String) {
        context.dataStore.edit {
            it[Keys.SERVER_PASSWORD] = password.trim()
            it[Keys.ONBOARDING_DONE] = true
        }
    }

    suspend fun updateServer(url: String, port: Int, password: String, workDir: String) {
        context.dataStore.edit {
            it[Keys.SERVER_URL] = url.trim().trimEnd('/')
            it[Keys.SERVER_PORT] = port
            it[Keys.SERVER_PASSWORD] = password.trim()
            it[Keys.WORKING_DIR] = workDir.trim().ifBlank { "/data/data/com.termux/files/home" }
            it[Keys.ONBOARDING_DONE] = true
        }
    }

    suspend fun setWorkingDirectory(dir: String) {
        val clean = dir.trim()
        if (clean.isNotBlank()) {
            context.dataStore.edit { it[Keys.WORKING_DIR] = clean }
        }
    }

    suspend fun setAutoStart(enabled: Boolean) = context.dataStore.edit { it[Keys.AUTO_START] = enabled }
    suspend fun setThemeMode(mode: ThemeMode) = context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun setColorTheme(theme: ColorTheme) = context.dataStore.edit { it[Keys.COLOR_THEME] = theme.name }
    suspend fun setShowReasoning(enabled: Boolean) = context.dataStore.edit { it[Keys.SHOW_REASONING] = enabled }
    suspend fun setSoundFeedback(enabled: Boolean) = context.dataStore.edit { it[Keys.SOUND_FEEDBACK] = enabled }
    suspend fun setHapticFeedback(enabled: Boolean) = context.dataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    suspend fun setNotificationsEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.NOTIFICATIONS] = enabled }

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

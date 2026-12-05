package com.darkboyjyoti.opencode.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.SecureRandom

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "opencode_prefs")

data class UserSettings(
    val serverUrl: String = "http://127.0.0.1:4096",
    val serverPort: Int = 4096,
    val serverPassword: String = "",
    val workingDirectory: String = "/data/data/com.termux/files/home",
    val autoStartTermux: Boolean = true,
    val dynamicColor: Boolean = false,
    val lightTheme: Boolean = false,
    val showReasoning: Boolean = true,
    val soundFeedback: Boolean = true,
    val hapticFeedback: Boolean = true,
    val notificationsEnabled: Boolean = true,
)

class AppPrefs(private val context: Context) {
    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val SERVER_PORT = intPreferencesKey("server_port")
        val SERVER_PASSWORD = stringPreferencesKey("server_password")
        val WORKING_DIR = stringPreferencesKey("working_dir")
        val AUTO_START = booleanPreferencesKey("auto_start_termux")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val LIGHT_THEME = booleanPreferencesKey("light_theme")
        val SHOW_REASONING = booleanPreferencesKey("show_reasoning")
        val SOUND_FEEDBACK = booleanPreferencesKey("sound_feedback")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { p ->
        val port = p[Keys.SERVER_PORT] ?: 4096
        UserSettings(
            serverUrl = p[Keys.SERVER_URL] ?: "http://127.0.0.1:$port",
            serverPort = port,
            serverPassword = p[Keys.SERVER_PASSWORD] ?: "",
            workingDirectory = p[Keys.WORKING_DIR] ?: "/data/data/com.termux/files/home",
            autoStartTermux = p[Keys.AUTO_START] ?: true,
            dynamicColor = p[Keys.DYNAMIC_COLOR] ?: false,
            lightTheme = p[Keys.LIGHT_THEME] ?: false,
            showReasoning = p[Keys.SHOW_REASONING] ?: true,
            soundFeedback = p[Keys.SOUND_FEEDBACK] ?: true,
            hapticFeedback = p[Keys.HAPTIC_FEEDBACK] ?: true,
            notificationsEnabled = p[Keys.NOTIFICATIONS] ?: true,
        )
    }

    suspend fun ensurePassword(): String {
        val current = settingsFlow.first().serverPassword
        if (current.isNotBlank()) return current
        val generated = generateToken()
        context.dataStore.edit { it[Keys.SERVER_PASSWORD] = generated }
        return generated
    }

    suspend fun updateServer(url: String, port: Int, password: String, workDir: String) {
        context.dataStore.edit {
            it[Keys.SERVER_URL] = url.trim().trimEnd('/')
            it[Keys.SERVER_PORT] = port
            it[Keys.SERVER_PASSWORD] = password.trim()
            it[Keys.WORKING_DIR] = workDir.trim().ifBlank { "/data/data/com.termux/files/home" }
        }
    }

    suspend fun setAutoStart(enabled: Boolean) = context.dataStore.edit { it[Keys.AUTO_START] = enabled }
    suspend fun setDynamicColor(enabled: Boolean) = context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    suspend fun setLightTheme(enabled: Boolean) = context.dataStore.edit { it[Keys.LIGHT_THEME] = enabled }
    suspend fun setShowReasoning(enabled: Boolean) = context.dataStore.edit { it[Keys.SHOW_REASONING] = enabled }
    suspend fun setSoundFeedback(enabled: Boolean) = context.dataStore.edit { it[Keys.SOUND_FEEDBACK] = enabled }
    suspend fun setHapticFeedback(enabled: Boolean) = context.dataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    suspend fun setNotificationsEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.NOTIFICATIONS] = enabled }

    suspend fun regeneratePassword(): String {
        val token = generateToken()
        context.dataStore.edit { it[Keys.SERVER_PASSWORD] = token }
        return token
    }

    private fun generateToken(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

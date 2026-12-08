package com.darkboyjyoti.opencode.data

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings

enum class PhantomProcessStatus {
    NOT_AFFECTED, // Android 11 or lower (API <= 30)
    DISABLED,     // Explicitly disabled via Developer Options or ADB
    ACTIVE,       // Android 12+ default — may kill background shells / MCPs
}

data class PhantomProcessInfo(
    val status: PhantomProcessStatus,
    val androidVersionLabel: String,
    val summary: String,
    val steps: List<String>,
    val adbCommands: String,
    val hasDeveloperToggle: Boolean,
)

object PhantomProcessHelper {

    fun inspect(context: Context): PhantomProcessInfo {
        val sdk = Build.VERSION.SDK_INT
        val release = Build.VERSION.RELEASE ?: sdk.toString()

        if (sdk < Build.VERSION_CODES.S) {
            return PhantomProcessInfo(
                status = PhantomProcessStatus.NOT_AFFECTED,
                androidVersionLabel = "Android $release (API $sdk)",
                summary = "Not affected on Android 11 or lower.",
                steps = emptyList(),
                adbCommands = "",
                hasDeveloperToggle = false,
            )
        }

        // Readable on non-root Android 12+ via Settings.Global:
        // "false" or "0" means Developer Options -> "Disable child process restrictions" (or ADB) disabled it.
        val raw = runCatching {
            Settings.Global.getString(context.contentResolver, "settings_enable_monitor_phantom_procs")
        }.getOrNull()?.trim()?.lowercase()

        val isDisabled = raw == "false" || raw == "0"
        val status = if (isDisabled) PhantomProcessStatus.DISABLED else PhantomProcessStatus.ACTIVE

        return if (sdk == Build.VERSION_CODES.S) {
            // Android 12 (API 31): no Developer Options toggle; requires Wireless ADB commands
            val adbCmds = listOf(
                "adb shell \"/system/bin/device_config set_sync_disabled_for_tests persistent\"",
                "adb shell \"/system/bin/device_config put activity_manager max_phantom_processes 2147483647\"",
                "adb shell settings put global settings_enable_monitor_phantom_procs false",
            ).joinToString("\n")
            PhantomProcessInfo(
                status = status,
                androidVersionLabel = "Android 12 (API 31)",
                summary = if (isDisabled) {
                    "Disabled — background shells & servers won't be killed."
                } else {
                    "Active — Android 12 limits child processes to 32. Disable via Wireless ADB."
                },
                steps = listOf(
                    "1. Enable Developer Options (Settings → About Phone → tap Build Number 7 times).",
                    "2. Open Developer Options → enable Wireless Debugging.",
                    "3. Pair & connect via ADB (from PC or Termux) and run the 3 commands below.",
                    "4. Reboot once or tap Refresh to confirm Disabled status.",
                ),
                adbCommands = adbCmds,
                hasDeveloperToggle = false,
            )
        } else {
            // Android 12L / 13 / 14 / 15+ (API 32+): has built-in Developer Options toggle!
            val adbCmds = "adb shell settings put global settings_enable_monitor_phantom_procs false"
            PhantomProcessInfo(
                status = status,
                androidVersionLabel = "Android $release (API $sdk)",
                summary = if (isDisabled) {
                    "Disabled — child process restrictions are turned off."
                } else {
                    "Active — may kill background servers or shells. Turn off in Developer Options."
                },
                steps = listOf(
                    "1. Enable Developer Options (Settings → About Phone → tap Build Number 7 times).",
                    "2. Tap 'Open Developer Options' below.",
                    "3. Scroll to 'Disable child process restrictions' (under Apps / Feature Flags) and turn it ON.",
                    "4. Alternatively, run the ADB command below via Wireless Debugging.",
                ),
                adbCommands = adbCmds,
                hasDeveloperToggle = true,
            )
        }
    }

    fun openDeveloperOptions(context: Context): Boolean {
        return runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrElse {
            runCatching {
                val fallback = Intent(Settings.ACTION_DEVICE_INFO_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
                true
            }.getOrDefault(false)
        }
    }
}

package com.darkboyjyoti.opencode.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

object TermuxBridge {
    const val TERMUX_PACKAGE = "com.termux"
    const val RUN_COMMAND_PERMISSION = "com.termux.permission.RUN_COMMAND"
    private const val ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND"
    private const val SERVICE_CLASS = "com.termux.app.RunCommandService"

    private const val EXTRA_COMMAND_PATH = "com.termux.RUN_COMMAND_PATH"
    private const val EXTRA_ARGUMENTS = "com.termux.RUN_COMMAND_ARGUMENTS"
    private const val EXTRA_WORKDIR = "com.termux.RUN_COMMAND_WORKDIR"
    private const val EXTRA_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND"
    private const val EXTRA_SESSION_ACTION = "com.termux.RUN_COMMAND_SESSION_ACTION"
    private const val EXTRA_COMMAND_LABEL = "com.termux.RUN_COMMAND_COMMAND_LABEL"

    private const val BASH_PATH = "/data/data/com.termux/files/usr/bin/bash"
    const val ALLOW_EXTERNAL_CMD =
        "mkdir -p ~/.termux && grep -q '^allow-external-apps=true' ~/.termux/termux.properties 2>/dev/null || echo 'allow-external-apps=true' >> ~/.termux/termux.properties && termux-reload-settings"

    fun isTermuxInstalled(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    TERMUX_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(TERMUX_PACKAGE, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun hasRunCommandPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            RUN_COMMAND_PERMISSION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun openTermux(context: Context): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(TERMUX_PACKAGE) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return true
    }

    /**
     * Starts `opencode serve` directly inside Termux's background AppShell task
     * using `exec` so Termux keeps the server alive cleanly. Kills only any prior
     * `lib/opencode2/runtime/opencode` process so the launcher shell never kills itself.
     */
    fun startOpenCodeServer(
        context: Context,
        port: Int,
        password: String,
        workDir: String,
    ): Result<Unit> {
        val safeDir = workDir.replace("'", "'\\''")
        val safePass = password.replace("'", "'\\''")
        val script = buildString {
            append("export HOME=/data/data/com.termux/files/home; ")
            append("export PREFIX=/data/data/com.termux/files/usr; ")
            append("export PATH=\"\$PREFIX/bin:\$PATH\"; ")
            append("export TERMUX_OPENCODE_UPDATE_CHECK=0; ")
            append("pkill -f '[l]ib/opencode2/runtime/opencode serve' 2>/dev/null || true; ")
            append("sleep 0.2; ")
            append("mkdir -p \"\$HOME/.cache/opencode\"; ")
            append("cd '$safeDir' 2>/dev/null || cd \"\$HOME\"; ")
            if (password.isNotBlank()) {
                append("export OPENCODE_PASSWORD='$safePass'; ")
            }
            append("exec \"\$PREFIX/bin/opencode\" serve --hostname 127.0.0.1 --port $port >\"\$HOME/.cache/opencode/serve.log\" 2>&1")
        }
        return runCommand(
            context = context,
            script = script,
            workDir = workDir,
            background = true,
            label = "OpenCode Server (:$port)"
        )
    }

    fun stopOpenCodeServer(context: Context): Result<Unit> {
        val script = "export PATH=/data/data/com.termux/files/usr/bin:\$PATH; pkill -f '[l]ib/opencode2/runtime/opencode serve' 2>/dev/null || true"
        return runCommand(
            context = context,
            script = script,
            workDir = "/data/data/com.termux/files/home",
            background = true,
            label = "Stop OpenCode Server"
        )
    }

    fun installOrUpgradeOpenCode(context: Context, reinstall: Boolean = false): Result<Unit> {
        val flag = if (reinstall) " -s -- --reinstall" else ""
        val script = "curl -fsSL https://raw.githubusercontent.com/DARKBOYJYOTI/termux-opencode/main/install.sh | bash$flag; echo ''; read -rp 'Press Enter to return...' _"
        return runCommand(
            context = context,
            script = script,
            workDir = "/data/data/com.termux/files/home",
            background = false,
            label = "Install / Upgrade OpenCode"
        )
    }

    fun runCommand(
        context: Context,
        script: String,
        workDir: String,
        background: Boolean,
        label: String,
    ): Result<Unit> {
        return runCatching {
            val intent = Intent(ACTION_RUN_COMMAND).apply {
                setClassName(TERMUX_PACKAGE, SERVICE_CLASS)
                putExtra(EXTRA_COMMAND_PATH, BASH_PATH)
                putExtra(EXTRA_ARGUMENTS, arrayOf("-lc", script))
                putExtra(EXTRA_WORKDIR, workDir)
                putExtra(EXTRA_BACKGROUND, background)
                putExtra(EXTRA_COMMAND_LABEL, label)
                if (!background) {
                    putExtra(EXTRA_SESSION_ACTION, "0")
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}

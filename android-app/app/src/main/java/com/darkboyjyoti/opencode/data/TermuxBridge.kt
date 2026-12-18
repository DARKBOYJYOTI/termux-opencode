package com.darkboyjyoti.opencode.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

enum class TermuxCheckResult { INSTALLED, NOT_INSTALLED, EXTERNAL_APPS_DISABLED }

data class TermuxCheckInfo(
    val status: TermuxCheckResult,
    val installedVersion: String = "",
)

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
    private const val EXTRA_PENDING_INTENT = "com.termux.RUN_COMMAND_PENDING_INTENT"

    private const val BASH_PATH = "/data/data/com.termux/files/usr/bin/bash"
    const val ALLOW_EXTERNAL_CMD =
        "mkdir -p ~/.termux && touch ~/.termux/termux.properties && (grep -qE '^[[:space:]]*allow-external-apps[[:space:]]*=[[:space:]]*true([[:space:]]*#.*)?$' ~/.termux/termux.properties || (grep -qE '^[[:space:]]*#?[[:space:]]*allow-external-apps[[:space:]]*=' ~/.termux/termux.properties && sed -i -E 's/^[[:space:]]*#?[[:space:]]*allow-external-apps[[:space:]]*=.*/allow-external-apps = true/' ~/.termux/termux.properties || printf '\\nallow-external-apps = true\\n' >> ~/.termux/termux.properties)) && termux-reload-settings && am start --user 0 -n com.darkboyjyoti.opencode/.MainActivity >/dev/null 2>&1"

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
     * Checks inside Termux whether `opencode` is installed using Termux's PendingIntent result callback.
     */
    suspend fun checkOpenCodeInstalled(context: Context): TermuxCheckResult =
        checkOpenCodeStatus(context).status

    suspend fun checkOpenCodeStatus(context: Context): TermuxCheckInfo {
        val action = "com.darkboyjyoti.opencode.TERMUX_CHECK_${System.currentTimeMillis()}"
        val appCtx = context.applicationContext
        val result = withTimeoutOrNull(4500L) {
            suspendCancellableCoroutine<TermuxCheckInfo> { cont ->
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(c: Context?, intent: Intent?) {
                        runCatching { appCtx.unregisterReceiver(this) }
                        val bundle = intent?.getBundleExtra("result")
                        val stdout = bundle?.getString("stdout").orEmpty()
                        val exitCode = bundle?.getInt("exitCode", -1) ?: -1
                        val ver = Regex("OPENCODE_OK:([^\\s\\r\\n]*)").find(stdout)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                        val info = if (stdout.contains("OPENCODE_OK") || exitCode == 0) {
                            TermuxCheckInfo(TermuxCheckResult.INSTALLED, ver)
                        } else {
                            TermuxCheckInfo(TermuxCheckResult.NOT_INSTALLED)
                        }
                        if (cont.isActive) cont.resume(info)
                    }
                }
                val filter = IntentFilter(action)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    appCtx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    @Suppress("UnspecifiedRegisterReceiverFlag")
                    appCtx.registerReceiver(receiver, filter)
                }
                cont.invokeOnCancellation {
                    runCatching { appCtx.unregisterReceiver(receiver) }
                }

                val callbackIntent = Intent(action).setPackage(appCtx.packageName)
                val flags = PendingIntent.FLAG_ONE_SHOT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val pendingIntent = PendingIntent.getBroadcast(appCtx, (System.currentTimeMillis() % 100000).toInt(), callbackIntent, flags)

                val script = "export PATH=/data/data/com.termux/files/usr/bin:\$PATH; if command -v opencode >/dev/null 2>&1 || [ -x /data/data/com.termux/files/usr/bin/opencode ]; then VER=\$(opencode --version 2>/dev/null | head -n 1 | grep -oE '[0-9]+(\\.[0-9]+)+' | head -n 1); echo \"OPENCODE_OK:\${VER}\"; exit 0; else echo OPENCODE_MISSING; exit 1; fi"
                val launched = runCommand(
                    context = appCtx,
                    script = script,
                    workDir = "/data/data/com.termux/files/home",
                    background = true,
                    label = "Check OpenCode",
                    pendingIntent = pendingIntent,
                )
                if (launched.isFailure) {
                    runCatching { appCtx.unregisterReceiver(receiver) }
                    if (cont.isActive) cont.resume(TermuxCheckInfo(TermuxCheckResult.EXTERNAL_APPS_DISABLED))
                }
            }
        }
        return result ?: TermuxCheckInfo(TermuxCheckResult.EXTERNAL_APPS_DISABLED)
    }

    /**
     * Installs/refreshes `$PREFIX/bin/opencode-memory`, `opencode-cron`, and `opencode-heartbeat`
     * plus `~/.cache/opencode/bridge.env` in Termux so OpenCode (whether launched by the app
     * or manually in Termux) can talk to the app's localhost bridge server.
     */
    fun syncBridgeTools(
        context: Context,
        bridgeUrl: String,
        bridgeToken: String,
    ): Result<Unit> {
        if (bridgeUrl.isBlank() || bridgeToken.isBlank()) return Result.success(Unit)
        val safeUrl = bridgeUrl.replace("'", "'\\''")
        val safeTok = bridgeToken.replace("'", "'\\''")
        val script = """
            export HOME=/data/data/com.termux/files/home
            export PREFIX=/data/data/com.termux/files/usr
            mkdir -p "${'$'}HOME/.cache/opencode" "${'$'}PREFIX/bin"
            cat > "${'$'}HOME/.cache/opencode/bridge.env" <<'EOF_ENV'
            export OPENCODE_ANDROID_BRIDGE_URL='$safeUrl'
            export OPENCODE_ANDROID_BRIDGE_TOKEN='$safeTok'
            EOF_ENV
            chmod 600 "${'$'}HOME/.cache/opencode/bridge.env"

            cat > "${'$'}PREFIX/bin/opencode-memory" <<'EOF_MEM'
            #!/data/data/com.termux/files/usr/bin/bash
            set -euo pipefail
            [ -f "${'$'}HOME/.cache/opencode/bridge.env" ] && . "${'$'}HOME/.cache/opencode/bridge.env"
            URL="${'$'}{OPENCODE_ANDROID_BRIDGE_URL:-}"
            TOK="${'$'}{OPENCODE_ANDROID_BRIDGE_TOKEN:-}"
            if [ -z "${'$'}URL" ] || [ -z "${'$'}TOK" ]; then
              echo "Error: OpenCode Android bridge is not configured. Open the OpenCode app first." >&2
              exit 1
            fi
            CMD="${'$'}{1:-view}"
            shift || true
            case "${'$'}CMD" in
              view)
                TARGET="${'$'}{1:-}"
                if [ -n "${'$'}TARGET" ]; then
                  curl -fsS -G -H "X-Bridge-Token: ${'$'}TOK" --data-urlencode "target=${'$'}TARGET" "${'$'}URL/memory/view"
                else
                  curl -fsS -H "X-Bridge-Token: ${'$'}TOK" "${'$'}URL/memory/view"
                fi
                ;;
              save)
                APPEND="false"
                if [ "${'$'}{1:-}" = "--append" ] || [ "${'$'}{1:-}" = "-a" ]; then
                  APPEND="true"
                  shift
                fi
                TARGET="${'$'}{1:-memory}"
                shift || true
                TEXT="${'$'}*"
                if [ -z "${'$'}TEXT" ] && [ ! -t 0 ]; then
                  TEXT="$(cat)"
                fi
                curl -fsS -X POST -H "X-Bridge-Token: ${'$'}TOK" \
                  --url-query "target=${'$'}TARGET" \
                  --url-query "append=${'$'}APPEND" \
                  --data-binary "${'$'}TEXT" \
                  "${'$'}URL/memory/save"
                ;;
              patch)
                TARGET="${'$'}{1:-memory}"
                OLD="${'$'}{2:-}"
                NEW="${'$'}{3:-}"
                curl -fsS -X POST -H "X-Bridge-Token: ${'$'}TOK" \
                  --url-query "target=${'$'}TARGET" \
                  --url-query "old=${'$'}OLD" \
                  --url-query "new=${'$'}NEW" \
                  "${'$'}URL/memory/patch"
                ;;
              remove)
                TARGET="${'$'}{1:-memory}"
                shift || true
                MATCH="${'$'}*"
                curl -fsS -X POST -H "X-Bridge-Token: ${'$'}TOK" \
                  --url-query "target=${'$'}TARGET" \
                  --data-binary "${'$'}MATCH" \
                  "${'$'}URL/memory/remove"
                ;;
              search)
                QUERY="${'$'}*"
                curl -fsS -G -H "X-Bridge-Token: ${'$'}TOK" \
                  --data-urlencode "q=${'$'}QUERY" \
                  "${'$'}URL/memory/search"
                ;;
              delete)
                TARGET="${'$'}{1:-}"
                curl -fsS -X POST -H "X-Bridge-Token: ${'$'}TOK" \
                  --url-query "target=${'$'}TARGET" \
                  "${'$'}URL/memory/delete"
                ;;
              *)
                echo "Usage: opencode-memory {view|save|patch|remove|search|delete} ..." >&2
                exit 2
                ;;
            esac
            echo ""
            EOF_MEM
            chmod 755 "${'$'}PREFIX/bin/opencode-memory"

            cat > "${'$'}PREFIX/bin/opencode-cron" <<'EOF_CRON'
            #!/data/data/com.termux/files/usr/bin/bash
            set -euo pipefail
            [ -f "${'$'}HOME/.cache/opencode/bridge.env" ] && . "${'$'}HOME/.cache/opencode/bridge.env"
            URL="${'$'}{OPENCODE_ANDROID_BRIDGE_URL:-}"
            TOK="${'$'}{OPENCODE_ANDROID_BRIDGE_TOKEN:-}"
            if [ -z "${'$'}URL" ] || [ -z "${'$'}TOK" ]; then
              echo "Error: OpenCode Android bridge is not configured. Open the OpenCode app first." >&2
              exit 1
            fi
            CMD="${'$'}{1:-list}"
            shift || true
            case "${'$'}CMD" in
              list)
                curl -fsS -H "X-Bridge-Token: ${'$'}TOK" "${'$'}URL/cron/list"
                ;;
              add)
                MODE="reminder"
                if [ "${'$'}{1:-}" = "--agent" ]; then
                  MODE="agent"
                  shift
                elif [ "${'$'}{1:-}" = "--reminder" ]; then
                  MODE="reminder"
                  shift
                fi
                KIND="${'$'}{1:-}"
                VAL="${'$'}{2:-}"
                shift 2 || true
                MSG="${'$'}*"
                if [ -z "${'$'}MSG" ] && [ ! -t 0 ]; then
                  MSG="$(cat)"
                fi
                curl -fsS -X POST -H "X-Bridge-Token: ${'$'}TOK" \
                  --url-query "kind=${'$'}KIND" \
                  --url-query "val=${'$'}VAL" \
                  --url-query "mode=${'$'}MODE" \
                  --data-binary "${'$'}MSG" \
                  "${'$'}URL/cron/add"
                ;;
              delete|rm|remove)
                ID="${'$'}{1:-}"
                curl -fsS -X POST -H "X-Bridge-Token: ${'$'}TOK" \
                  --url-query "id=${'$'}ID" \
                  "${'$'}URL/cron/delete"
                ;;
              *)
                echo "Usage: opencode-cron {list|add [--agent] <in|interval|at|daily> <val> <msg>|delete <id>}" >&2
                exit 2
                ;;
            esac
            echo ""
            EOF_CRON
            chmod 755 "${'$'}PREFIX/bin/opencode-cron"

            cat > "${'$'}PREFIX/bin/opencode-heartbeat" <<'EOF_HB'
            #!/data/data/com.termux/files/usr/bin/bash
            set -euo pipefail
            [ -f "${'$'}HOME/.cache/opencode/bridge.env" ] && . "${'$'}HOME/.cache/opencode/bridge.env"
            URL="${'$'}{OPENCODE_ANDROID_BRIDGE_URL:-}"
            TOK="${'$'}{OPENCODE_ANDROID_BRIDGE_TOKEN:-}"
            if [ -z "${'$'}URL" ] || [ -z "${'$'}TOK" ]; then
              echo "Error: OpenCode Android bridge is not configured. Open the OpenCode app first." >&2
              exit 1
            fi
            CMD="${'$'}{1:-view}"
            shift || true
            case "${'$'}CMD" in
              view)
                curl -fsS -H "X-Bridge-Token: ${'$'}TOK" "${'$'}URL/heartbeat/view"
                ;;
              save)
                TEXT="${'$'}*"
                if [ -z "${'$'}TEXT" ] && [ ! -t 0 ]; then
                  TEXT="$(cat)"
                fi
                curl -fsS -X POST -H "X-Bridge-Token: ${'$'}TOK" \
                  --data-binary "${'$'}TEXT" \
                  "${'$'}URL/heartbeat/save"
                ;;
              *)
                echo "Usage: opencode-heartbeat {view|save <markdown>}" >&2
                exit 2
                ;;
            esac
            echo ""
            EOF_HB
            chmod 755 "${'$'}PREFIX/bin/opencode-heartbeat"
        """.trimIndent()
        return runCommand(
            context = context,
            script = script,
            workDir = "/data/data/com.termux/files/home",
            background = true,
            label = "Sync OpenCode Bridge CLI"
        )
    }

    /**
     * Starts `opencode serve` directly inside Termux's background AppShell task
     * using `exec` so Termux keeps the server alive cleanly.
     */
    fun startOpenCodeServer(
        context: Context,
        port: Int,
        password: String,
        workDir: String,
        bindHost: String = "127.0.0.1",
        bridgeUrl: String = "",
        bridgeToken: String = "",
    ): Result<Unit> {
        val safeDir = workDir.replace("'", "'\\''")
        val safePass = password.replace("'", "'\\''")
        val safeHost = if (bindHost == "0.0.0.0") "0.0.0.0" else "127.0.0.1"
        val safeBridgeUrl = bridgeUrl.replace("'", "'\\''")
        val safeBridgeToken = bridgeToken.replace("'", "'\\''")
        val script = buildString {
            append("export HOME=/data/data/com.termux/files/home; ")
            append("export PREFIX=/data/data/com.termux/files/usr; ")
            append("export PATH=\"\$PREFIX/bin:\$PATH\"; ")
            append("export TERMUX_OPENCODE_UPDATE_CHECK=0; ")
            append("pkill -f '[l]ib/opencode2/runtime/opencode serve' 2>/dev/null || true; ")
            append("sleep 0.2; ")
            append("mkdir -p \"\$HOME/.cache/opencode\"; ")
            if (bridgeUrl.isNotBlank() && bridgeToken.isNotBlank()) {
                append("export OPENCODE_ANDROID_BRIDGE_URL='$safeBridgeUrl'; ")
                append("export OPENCODE_ANDROID_BRIDGE_TOKEN='$safeBridgeToken'; ")
                append("printf \"export OPENCODE_ANDROID_BRIDGE_URL='%s'\\nexport OPENCODE_ANDROID_BRIDGE_TOKEN='%s'\\n\" '$safeBridgeUrl' '$safeBridgeToken' >\"\$HOME/.cache/opencode/bridge.env\" && chmod 600 \"\$HOME/.cache/opencode/bridge.env\"; ")
            }
            append("cd '$safeDir' 2>/dev/null || cd \"\$HOME\"; ")
            if (password.isNotBlank()) {
                append("export OPENCODE_PASSWORD='$safePass'; ")
                append("export OPENCODE_SERVER_PASSWORD='$safePass'; ")
            }
            append("exec \"\$PREFIX/bin/opencode\" serve --hostname $safeHost --port $port >\"\$HOME/.cache/opencode/serve.log\" 2>&1")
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
        val script = """
            clear
            _oc_bar() {
              local pct="${'$'}1" msg="${'$'}2"
              local fill=${'$'}(( pct / 5 ))
              local empty=${'$'}(( 20 - fill ))
              local b1 b2
              b1=${'$'}(printf '%*s' "${'$'}fill" '' | tr ' ' '#')
              b2=${'$'}(printf '%*s' "${'$'}empty" '' | tr ' ' '-')
              printf '\n\033[1;36m[%s%s] %3d%%\033[0m  \033[1m%s\033[0m\n\n' "${'$'}b1" "${'$'}b2" "${'$'}pct" "${'$'}msg"
            }
            printf '\033[1;36m=== OpenCode Termux Installer ===\033[0m\n'
            _oc_bar 10 "Updating Termux package lists..."
            pkg update -y
            _oc_bar 35 "Installing required tools (curl)..."
            pkg install -y curl
            _oc_bar 60 "Downloading & installing OpenCode..."
            if curl -fsSL https://raw.githubusercontent.com/DARKBOYJYOTI/termux-opencode/main/install.sh | bash$flag; then
              _oc_bar 95 "Verifying OpenCode installation..."
              if command -v opencode >/dev/null 2>&1 || [ -x /data/data/com.termux/files/usr/bin/opencode ]; then
                VER=${'$'}(opencode --version 2>/dev/null | head -n 1)
                _oc_bar 100 "OpenCode ready (${'$'}VER)! Returning to app..."
                sleep 1.2
                am start --user 0 -n com.darkboyjyoti.opencode/.MainActivity >/dev/null 2>&1 || true
              else
                printf '\n\033[1;31mOpenCode binary not found after install.\033[0m\n'
                read -rp 'Press Enter to close...' _
              fi
            else
              printf '\n\033[1;31mInstallation failed. Review the log above.\033[0m\n'
              read -rp 'Press Enter to close...' _
            fi
        """.trimIndent()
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
        pendingIntent: PendingIntent? = null,
    ): Result<Unit> {
        return runCatching {
            val intent = Intent(ACTION_RUN_COMMAND).apply {
                setClassName(TERMUX_PACKAGE, SERVICE_CLASS)
                putExtra(EXTRA_COMMAND_PATH, BASH_PATH)
                putExtra(EXTRA_ARGUMENTS, arrayOf("-lc", script))
                putExtra(EXTRA_WORKDIR, workDir)
                putExtra(EXTRA_BACKGROUND, background)
                putExtra(EXTRA_COMMAND_LABEL, label)
                if (pendingIntent != null) {
                    putExtra(EXTRA_PENDING_INTENT, pendingIntent)
                }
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

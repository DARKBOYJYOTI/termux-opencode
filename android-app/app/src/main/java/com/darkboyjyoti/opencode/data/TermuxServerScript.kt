package com.darkboyjyoti.opencode.data

internal fun buildStartServerScript(
    port: Int,
    password: String,
    workDir: String,
    bindHost: String,
): String {
    val safeDir = workDir.replace("'", "'\\''")
    val safePass = password.replace("'", "'\\''")
    val safeHost = if (bindHost == "0.0.0.0") "0.0.0.0" else "127.0.0.1"
    return buildString {
        append("export HOME=/data/data/com.termux/files/home; ")
        append("export PREFIX=/data/data/com.termux/files/usr; ")
        append("export PATH=\"\$PREFIX/bin:\$PATH\"; ")
        append("export TERMUX_OPENCODE_UPDATE_CHECK=0; ")
        append("pkill -f '[l]ib/opencode2/runtime/opencode serve' 2>/dev/null || true; ")
        // Wait for the previous server to actually exit so the new one never hits EADDRINUSE.
        append("i=0; while pgrep -f '[l]ib/opencode2/runtime/opencode serve' >/dev/null 2>&1 && [ \$i -lt 30 ]; do sleep 0.1; i=\$((i+1)); done; ")
        append("mkdir -p \"\$HOME/.cache/opencode\"; ")
        append("cd '$safeDir' 2>/dev/null || cd \"\$HOME\"; ")
        if (password.isNotBlank()) {
            append("export OPENCODE_PASSWORD='$safePass'; ")
            append("export OPENCODE_SERVER_PASSWORD='$safePass'; ")
        }
        append("exec \"\$PREFIX/bin/opencode\" serve --hostname $safeHost --port $port >\"\$HOME/.cache/opencode/serve.log\" 2>&1")
    }
}

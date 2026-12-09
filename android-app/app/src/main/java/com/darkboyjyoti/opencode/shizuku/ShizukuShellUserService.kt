package com.darkboyjyoti.opencode.shizuku

import android.os.Process
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Shizuku UserService running in a privileged process (uid 2000 ADB shell or uid 0 root).
 * Replaces deprecated Shizuku.newProcess() (removed in Shizuku API v14).
 */
class ShizukuShellUserService : IShizukuShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun getUid(): Int = Process.myUid()

    override fun exec(command: String?, timeoutSec: Int, maxOutputBytes: Int): String {
        val cmd = command?.trim().orEmpty()
        if (cmd.isEmpty()) return "EXIT:1\nEmpty command"
        val safeTimeout = timeoutSec.coerceIn(1, 60).toLong()
        val safeMaxBytes = maxOutputBytes.coerceIn(4096, 262_144)

        return try {
            val proc = ProcessBuilder("sh", "-c", cmd)
                .redirectErrorStream(true)
                .start()

            val outBuf = ByteArrayOutputStream()
            var truncated = false
            val readerThread = Thread {
                runCatching {
                    val buf = ByteArray(4096)
                    val inp = proc.inputStream
                    while (true) {
                        val n = inp.read(buf)
                        if (n <= 0) break
                        val remaining = safeMaxBytes - outBuf.size()
                        if (remaining > 0) {
                            outBuf.write(buf, 0, minOf(n, remaining))
                        } else {
                            truncated = true
                        }
                    }
                }
            }.apply {
                isDaemon = true
                start()
            }

            val finished = proc.waitFor(safeTimeout, TimeUnit.SECONDS)
            if (!finished) {
                runCatching { proc.destroyForcibly() }
                runCatching { readerThread.join(500) }
                val partial = outBuf.toString(Charsets.UTF_8.name()).trimEnd()
                return buildString {
                    appendLine("EXIT:124")
                    if (partial.isNotBlank()) appendLine(partial)
                    append("[Command timed out after ${safeTimeout}s]")
                }
            }

            runCatching { readerThread.join(1000) }
            val exitCode = proc.exitValue()
            val output = outBuf.toString(Charsets.UTF_8.name()).trimEnd()
            buildString {
                appendLine("EXIT:$exitCode")
                if (output.isNotBlank()) append(output)
                if (truncated) append("\n[Output truncated at ${safeMaxBytes / 1024} KB]")
            }
        } catch (t: Throwable) {
            "EXIT:1\nShizuku exec error: ${t.message ?: t.javaClass.simpleName}"
        }
    }
}

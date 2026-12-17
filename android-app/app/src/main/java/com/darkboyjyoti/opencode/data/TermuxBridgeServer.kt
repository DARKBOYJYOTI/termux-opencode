package com.darkboyjyoti.opencode.data

import android.content.Context
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight localhost-only HTTP bridge inside OpenCode Termux so that
 * `opencode-memory`, `opencode-cron`, and `opencode-heartbeat` CLI commands
 * running in Termux can read/write persistent memory, scheduled tasks, and
 * heartbeat checklists managed by MemoryManager and SchedulerManager.
 */
class TermuxBridgeServer(private val context: Context) {

    companion object {
        private const val PREFERRED_PORT = 4196
        private const val PREFS_NAME = "opencode_termux_bridge"
        private const val KEY_TOKEN = "bridge_token"
    }

    val token: String = loadOrCreateToken(context.applicationContext)

    @Volatile
    var port: Int = 0
        private set

    val baseUrl: String
        get() = if (port > 0) "http://127.0.0.1:$port" else ""

    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var pool: ExecutorService? = null
    private val running = AtomicBoolean(false)

    private fun loadOrCreateToken(appCtx: Context): String {
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_TOKEN, null)?.trim().orEmpty()
        if (existing.length >= 24) return existing
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        val generated = bytes.joinToString("") { "%02x".format(it) }
        prefs.edit().putString(KEY_TOKEN, generated).apply()
        return generated
    }

    fun start() {
        if (!running.compareAndSet(false, true)) return
        val loopback = InetAddress.getByName("127.0.0.1")
        val sock = runCatching {
            ServerSocket(PREFERRED_PORT, 16, loopback)
        }.getOrElse {
            ServerSocket(0, 16, loopback)
        }
        serverSocket = sock
        port = sock.localPort
        val exec = Executors.newCachedThreadPool()
        pool = exec
        acceptThread = Thread({
            while (running.get()) {
                val client = try {
                    sock.accept()
                } catch (_: Exception) {
                    break
                }
                exec.execute { handleClient(client) }
            }
        }, "opencode-termux-bridge").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { pool?.shutdownNow() }
        pool = null
        port = 0
    }

    private fun handleClient(s: Socket) {
        s.use { sock ->
            runCatching {
                sock.soTimeout = 10_000
                val inp = BufferedInputStream(sock.getInputStream())
                val headerBytes = ByteArrayOutputStream()
                var prev3 = 0
                var prev2 = 0
                var prev1 = 0
                while (headerBytes.size() < 65_536) {
                    val b = inp.read()
                    if (b == -1) return
                    headerBytes.write(b)
                    if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) break
                    prev3 = prev2
                    prev2 = prev1
                    prev1 = b
                }
                val headerStr = headerBytes.toString(Charsets.UTF_8.name())
                val lines = headerStr.split("\r\n")
                val reqLine = lines.firstOrNull().orEmpty().split(" ")
                if (reqLine.size < 2) {
                    writeResponse(sock, 400, "Bad request")
                    return
                }
                val fullPath = reqLine[1]
                val headers = mutableMapOf<String, String>()
                for (i in 1 until lines.size) {
                    val ln = lines[i]
                    val idx = ln.indexOf(':')
                    if (idx > 0) {
                        headers[ln.substring(0, idx).trim().lowercase()] = ln.substring(idx + 1).trim()
                    }
                }
                val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 512_000) ?: 0
                val bodyBuf = ByteArray(contentLength)
                var readTotal = 0
                while (readTotal < contentLength) {
                    val n = inp.read(bodyBuf, readTotal, contentLength - readTotal)
                    if (n <= 0) break
                    readTotal += n
                }
                val bodyText = if (readTotal > 0) String(bodyBuf, 0, readTotal, Charsets.UTF_8) else ""

                val qIdx = fullPath.indexOf('?')
                val pathOnly = if (qIdx >= 0) fullPath.substring(0, qIdx) else fullPath
                val queryStr = if (qIdx >= 0) fullPath.substring(qIdx + 1) else ""
                val q = parseQuery(queryStr)

                if (pathOnly == "/health") {
                    writeResponse(sock, 200, "ok")
                    return
                }

                val suppliedToken = headers["x-bridge-token"].orEmpty()
                if (suppliedToken != token) {
                    writeResponse(sock, 401, "Unauthorized")
                    return
                }

                when (pathOnly) {
                    "/memory/view" -> handleMemoryView(sock, q)
                    "/memory/save" -> handleMemorySave(sock, q, bodyText)
                    "/memory/patch" -> handleMemoryPatch(sock, q, bodyText)
                    "/memory/remove" -> handleMemoryRemove(sock, q, bodyText)
                    "/memory/search" -> handleMemorySearch(sock, q)
                    "/memory/delete" -> handleMemoryDelete(sock, q)
                    "/cron/list" -> handleCronList(sock)
                    "/cron/add" -> handleCronAdd(sock, q, bodyText)
                    "/cron/delete" -> handleCronDelete(sock, q)
                    "/heartbeat/view" -> handleHeartbeatView(sock)
                    "/heartbeat/save" -> handleHeartbeatSave(sock, bodyText)
                    else -> writeResponse(sock, 404, "Not found: $pathOnly")
                }
            }.onFailure { err ->
                runCatching { writeResponse(sock, 500, "Bridge error: ${err.message ?: "unknown"}") }
            }
        }
    }

    private fun checkMemoryEnabled(s: Socket): Boolean {
        if (!MemoryManager.isEnabledForActiveSession(context)) {
            writeResponse(s, 403, "Persistent memory is disabled for this session.")
            return false
        }
        return true
    }

    private fun handleMemoryView(s: Socket, q: Map<String, String>) {
        if (!checkMemoryEnabled(s)) return
        val target = q["target"]?.takeIf { it.isNotBlank() }
        writeResponse(s, 200, MemoryManager.view(context, target))
    }

    private fun handleMemorySave(s: Socket, q: Map<String, String>, bodyText: String) {
        if (!checkMemoryEnabled(s)) return
        val target = q["target"]?.takeIf { it.isNotBlank() } ?: "memory"
        val append = q["append"]?.equals("true", ignoreCase = true) == true || q["append"] == "1"
        val content = bodyText.ifBlank { q["text"].orEmpty() }.trim()
        if (content.isBlank()) {
            writeResponse(s, 400, "Missing memory content")
            return
        }
        val result = MemoryManager.save(context, target, content, append = append, fromAi = true)
        writeResponse(s, 200, result)
    }

    private fun handleMemorySearch(s: Socket, q: Map<String, String>) {
        if (!checkMemoryEnabled(s)) return
        val query = q["q"].orEmpty().trim()
        if (query.isBlank()) {
            writeResponse(s, 400, "Missing search query 'q'")
            return
        }
        writeResponse(s, 200, MemoryManager.search(context, query))
    }

    private fun handleMemoryDelete(s: Socket, q: Map<String, String>) {
        if (!checkMemoryEnabled(s)) return
        val target = q["target"].orEmpty().trim()
        if (target.isBlank()) {
            writeResponse(s, 400, "Missing target to delete")
            return
        }
        val result = MemoryManager.delete(context, target, fromAi = true)
        writeResponse(s, 200, result)
    }

    private fun handleMemoryPatch(s: Socket, q: Map<String, String>, bodyText: String) {
        if (!checkMemoryEnabled(s)) return
        val target = q["target"].orEmpty().trim().ifBlank { "memory" }
        var oldText = q["old"].orEmpty()
        var newText = q["new"].orEmpty()
        if (oldText.isBlank() && bodyText.isNotBlank()) {
            runCatching {
                val obj = org.json.JSONObject(bodyText)
                oldText = obj.optString("old", "")
                newText = obj.optString("new", "")
            }
        }
        if (oldText.isBlank()) {
            writeResponse(s, 400, "Missing 'old' text to patch")
            return
        }
        val result = MemoryManager.patch(context, target, oldText, newText, fromAi = true)
        writeResponse(s, 200, result)
    }

    private fun handleMemoryRemove(s: Socket, q: Map<String, String>, bodyText: String) {
        if (!checkMemoryEnabled(s)) return
        val target = q["target"].orEmpty().trim().ifBlank { "memory" }
        val matchText = bodyText.ifBlank { q["match"].orEmpty() }.trim()
        if (matchText.isBlank()) {
            writeResponse(s, 400, "Missing match text to remove")
            return
        }
        val result = MemoryManager.removeLine(context, target, matchText, fromAi = true)
        writeResponse(s, 200, result)
    }

    private fun handleCronList(s: Socket) {
        writeResponse(s, 200, SchedulerManager.formatListForCli(context))
    }

    private fun handleCronAdd(s: Socket, q: Map<String, String>, bodyText: String) {
        val kind = q["kind"].orEmpty().lowercase()
        val valStr = q["val"].orEmpty().trim()
        val mode = q["mode"]?.lowercase()?.takeIf { it == "agent" } ?: "reminder"
        val prompt = bodyText.ifBlank { q["text"].orEmpty() }.trim()
        if (prompt.isBlank()) {
            writeResponse(s, 400, "Missing reminder/prompt message")
            return
        }
        val task = when (kind) {
            "in" -> {
                val mins = valStr.toIntOrNull()
                if (mins == null || mins < 1) {
                    writeResponse(s, 400, "Invalid minutes: $valStr")
                    return
                }
                SchedulerManager.addOneOffInMinutes(context, mins, prompt, mode = mode)
            }
            "interval" -> {
                val mins = valStr.toIntOrNull()
                if (mins == null || mins < 1) {
                    writeResponse(s, 400, "Invalid interval minutes: $valStr")
                    return
                }
                SchedulerManager.addInterval(context, mins, prompt, mode = mode)
            }
            "at", "daily" -> {
                val parsed = DeviceTimeHelper.parseHumanTime(valStr)
                if (parsed == null) {
                    writeResponse(s, 400, "Invalid time '$valStr'. Use e.g. 01:00PM, 09:00AM, or 13:00")
                    return
                }
                SchedulerManager.addAtLocalTime(
                    context = context,
                    hour24 = parsed.first,
                    minute = parsed.second,
                    prompt = prompt,
                    daily = kind == "daily",
                    mode = mode,
                )
            }
            else -> {
                writeResponse(s, 400, "Unknown schedule kind: $kind")
                return
            }
        }
        val nextLocal = DeviceTimeHelper.formatDateTime(context, task.nextRunAtMs)
        val zone = DeviceTimeHelper.shortZoneName()
        writeResponse(s, 200, "OK: Scheduled [${task.id}] (${task.kind}/${task.mode}) for $nextLocal $zone")
    }

    private fun handleCronDelete(s: Socket, q: Map<String, String>) {
        val id = q["id"].orEmpty().trim()
        if (id.isBlank()) {
            writeResponse(s, 400, "Missing task id")
            return
        }
        val deleted = SchedulerManager.deleteTask(context, id)
        writeResponse(s, if (deleted) 200 else 404, if (deleted) "OK: Deleted task $id" else "Task $id not found")
    }

    private fun handleHeartbeatView(s: Socket) {
        SchedulerManager.init(context)
        val hb = SchedulerManager.heartbeat.value
        val summary = buildString {
            appendLine("Heartbeat: ${if (hb.enabled) "ON (every ${hb.intervalMinutes}m)" else "OFF"}")
            if (hb.lastStatus.isNotBlank()) appendLine("Last: ${hb.lastStatus}")
            appendLine("=== HEARTBEAT.md ===")
            append(hb.checklist.ifBlank { "(empty)" })
        }
        writeResponse(s, 200, summary)
    }

    private fun handleHeartbeatSave(s: Socket, bodyText: String) {
        val content = bodyText.trim()
        SchedulerManager.updateHeartbeat(context, checklist = content)
        writeResponse(s, 200, "OK: Saved HEARTBEAT.md (${content.length} chars)")
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split('&').mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else runCatching {
                URLDecoder.decode(pair.substring(0, idx), "UTF-8") to
                    URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
            }.getOrNull()
        }.toMap()
    }

    private fun writeResponse(s: Socket, code: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val statusText = when (code) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            else -> "Error"
        }
        val header = "HTTP/1.1 $code $statusText\r\n" +
            "Content-Type: text/plain; charset=utf-8\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        val out = s.getOutputStream()
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }
}

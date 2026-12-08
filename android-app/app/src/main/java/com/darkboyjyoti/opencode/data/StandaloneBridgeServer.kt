package com.darkboyjyoti.opencode.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Loopback-only (127.0.0.1) HTTP bridge allowing Debian proot CLI tools (xdg-open, open-edit,
 * android-clip, OpenCode OAuth login) to interact natively with Android's browser, text editors,
 * FileProvider, and clipboard without calling /system/bin/am.
 */
class StandaloneBridgeServer(private val context: Context) {

    val token: String = buildString {
        val rng = SecureRandom()
        val chars = "abcdef0123456789"
        repeat(32) { append(chars[rng.nextInt(chars.length)]) }
    }

    @Volatile
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var running = false
    private var acceptThread: Thread? = null

    val port: Int get() = serverSocket?.localPort ?: 0
    val baseUrl: String get() = "http://127.0.0.1:$port"

    fun start() {
        if (running) return
        val ss = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        serverSocket = ss
        running = true
        acceptThread = Thread {
            while (running && !ss.isClosed) {
                val client = runCatching { ss.accept() }.getOrNull() ?: break
                Thread { handleClient(client) }.apply { isDaemon = true }.start()
            }
        }.apply {
            name = "OpenCodeAndroidBridge"
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptThread = null
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            runCatching {
                s.soTimeout = 5000
                val inp = BufferedInputStream(s.getInputStream())
                val headerBytes = ByteArrayOutputStream()
                var prev = 0
                var match = 0
                while (true) {
                    val b = inp.read()
                    if (b == -1) break
                    headerBytes.write(b)
                    if (headerBytes.size() > 16 * 1024) break
                    match = when {
                        match == 0 && b == '\r'.code -> 1
                        match == 1 && b == '\n'.code -> 2
                        match == 2 && b == '\r'.code -> 3
                        match == 3 && b == '\n'.code -> 4
                        else -> 0
                    }
                    prev = b
                    if (match == 4) break
                }
                val headerText = headerBytes.toString("UTF-8")
                val lines = headerText.split("\r\n")
                val requestLine = lines.firstOrNull().orEmpty().split(" ")
                if (requestLine.size < 2) {
                    writeResponse(s, 400, "Bad Request")
                    return
                }
                val method = requestLine[0].uppercase()
                val fullPath = requestLine[1]
                val headers = mutableMapOf<String, String>()
                lines.drop(1).forEach { line ->
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                    }
                }
                if (headers["x-bridge-token"] != token) {
                    writeResponse(s, 401, "Unauthorized")
                    return
                }
                val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 2 * 1024 * 1024) ?: 0
                val bodyBytes = if (contentLength > 0) {
                    val buf = ByteArray(contentLength)
                    var readTotal = 0
                    while (readTotal < contentLength) {
                        val n = inp.read(buf, readTotal, contentLength - readTotal)
                        if (n <= 0) break
                        readTotal += n
                    }
                    buf.copyOf(readTotal)
                } else ByteArray(0)

                val pathOnly = fullPath.substringBefore('?')
                val queryMap = parseQuery(fullPath.substringAfter('?', ""))

                when {
                    pathOnly == "/open" -> {
                        val target = queryMap["target"]?.takeIf { it.isNotBlank() }
                            ?: String(bodyBytes, Charsets.UTF_8).trim()
                        val mode = queryMap["mode"]?.lowercase() ?: "view"
                        if (target.isBlank()) {
                            writeResponse(s, 400, "Missing target")
                        } else {
                            val ok = openTarget(target, editMode = mode == "edit")
                            writeResponse(s, if (ok) 200 else 500, if (ok) "OK" else "Failed to open target")
                        }
                    }
                    pathOnly == "/clipboard" && method == "GET" -> {
                        writeResponse(s, 200, readClipboard())
                    }
                    pathOnly == "/clipboard" && method == "POST" -> {
                        writeClipboard(String(bodyBytes, Charsets.UTF_8))
                        writeResponse(s, 200, "OK")
                    }
                    else -> writeResponse(s, 404, "Not Found")
                }
            }
        }
    }

    private fun openTarget(target: String, editMode: Boolean): Boolean {
        val trimmed = target.trim()
        val isUriScheme = trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("mailto:", ignoreCase = true) ||
            trimmed.startsWith("tel:", ignoreCase = true) ||
            trimmed.startsWith("geo:", ignoreCase = true)

        return runCatching {
            val intent = if (isUriScheme) {
                Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                val resolved = resolveDebianPathToAndroidFile(trimmed)
                if (!resolved.exists()) return false
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    resolved,
                )
                val ext = resolved.extension.lowercase()
                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                    ?: if (editMode) "text/plain" else "*/*"
                val action = if (editMode) Intent.ACTION_EDIT else Intent.ACTION_VIEW
                Intent(action).apply {
                    setDataAndType(uri, mime)
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                }
            }
            Handler(Looper.getMainLooper()).post {
                runCatching { context.startActivity(intent) }
            }
            true
        }.getOrDefault(false)
    }

    private fun resolveDebianPathToAndroidFile(virtualPath: String): File {
        val clean = virtualPath.removePrefix("file://").trim()
        return when {
            clean == "/sdcard" || clean.startsWith("/sdcard/") -> File(clean)
            clean == "/storage" || clean.startsWith("/storage/") -> File(clean)
            clean == "/root" || clean.startsWith("/root/") -> {
                val rel = clean.removePrefix("/root").trimStart('/')
                if (rel.startsWith("storage/shared/")) {
                    File("/sdcard", rel.removePrefix("storage/shared/"))
                } else {
                    File(File(context.filesDir, "debian-rootfs/root"), rel)
                }
            }
            clean.startsWith("~/") -> {
                val rel = clean.removePrefix("~/")
                File(File(context.filesDir, "debian-rootfs/root"), rel)
            }
            clean.startsWith("/") -> File(File(context.filesDir, "debian-rootfs"), clean.trimStart('/'))
            else -> File(File(context.filesDir, "debian-rootfs/root"), clean)
        }
    }

    private fun readClipboard(): String {
        val result = AtomicReference("")
        val latch = CountDownLatch(1)
        Handler(Looper.getMainLooper()).post {
            runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                result.set(cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty())
            }
            latch.countDown()
        }
        latch.await(2, TimeUnit.SECONDS)
        return result.get()
    }

    private fun writeClipboard(text: String) {
        Handler(Looper.getMainLooper()).post {
            runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("opencode", text))
            }
        }
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split('&').mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else URLDecoder.decode(pair.substring(0, idx), "UTF-8") to
                URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
        }.toMap()
    }

    private fun writeResponse(socket: Socket, code: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val statusText = when (code) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            404 -> "Not Found"
            else -> "Internal Server Error"
        }
        val resp = "HTTP/1.1 $code $statusText\r\n" +
            "Content-Type: text/plain; charset=utf-8\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        val out = socket.getOutputStream()
        out.write(resp.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }
}

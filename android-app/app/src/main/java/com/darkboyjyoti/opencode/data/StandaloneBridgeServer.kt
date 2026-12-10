package com.darkboyjyoti.opencode.data

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.telephony.SmsManager
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.darkboyjyoti.opencode.R
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Loopback-only (127.0.0.1) HTTP bridge allowing Debian proot CLI tools to interact natively
 * with Android capabilities, strictly gated by [AiPermissionManager] (Deny / Ask / Allow Always).
 */
class StandaloneBridgeServer(private val context: Context) {

    companion object {
        private val URI_SCHEME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:.*")
        private const val AI_NOTIF_CHANNEL_ID = "opencode_ai_bridge_alerts_v2"
        private const val LEGACY_AI_NOTIF_CHANNEL_ID = "opencode_ai_bridge_alerts"
        private val notifCounter = AtomicInteger(8000)
    }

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
    @Volatile
    private var ttsEngine: TextToSpeech? = null

    val port: Int get() = serverSocket?.localPort ?: 0
    val baseUrl: String get() = "http://127.0.0.1:$port"

    fun start() {
        if (running) return
        AiPermissionManager.init(context)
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
        runCatching { ttsEngine?.shutdown() }
        ttsEngine = null
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            runCatching {
                s.soTimeout = 70_000
                val inp = BufferedInputStream(s.getInputStream())
                val headerBytes = ByteArrayOutputStream()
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
                val bodyText = String(bodyBytes, Charsets.UTF_8).trim()

                val pathOnly = fullPath.substringBefore('?')
                val q = parseQuery(fullPath.substringAfter('?', ""))

                when {
                    pathOnly == "/open" -> handleOpen(s, q, bodyText)
                    pathOnly == "/apps" -> handleListApps(s)
                    pathOnly == "/launch" -> handleLaunchApp(s, q, bodyText)
                    pathOnly == "/clipboard" && method == "GET" -> handleClipboardRead(s)
                    pathOnly == "/clipboard" && method == "POST" -> handleClipboardWrite(s, bodyText)
                    pathOnly == "/notify" -> handleNotify(s, q, bodyText)
                    pathOnly == "/toast" -> handleToast(s, q, bodyText)
                    pathOnly == "/vibrate" -> handleVibrate(s, q)
                    pathOnly == "/tts" -> handleTts(s, q, bodyText)
                    pathOnly == "/torch" -> handleTorch(s, q)
                    pathOnly == "/share" -> handleShare(s, q, bodyText)
                    pathOnly == "/info" -> handleInfo(s)
                    pathOnly == "/alarm" -> handleAlarm(s, q)
                    pathOnly == "/timer" -> handleTimer(s, q)
                    pathOnly == "/settings" -> handleOpenSettings(s, q)
                    pathOnly == "/wifi" -> handleWifi(s, q)
                    pathOnly == "/bluetooth" -> handleBluetooth(s, q)
                    pathOnly == "/sys-settings" -> handleSysSettings(s, q)
                    pathOnly == "/contacts" -> handleContacts(s, q)
                    pathOnly == "/location" -> handleLocation(s)
                    pathOnly == "/sms" && method == "GET" -> handleSmsRead(s, q)
                    pathOnly == "/sms" && method == "POST" -> handleSmsSend(s, q, bodyText)
                    pathOnly == "/call" -> handleCall(s, q, bodyText)
                    pathOnly == "/media" -> handleMedia(s, q)
                    pathOnly == "/calendar" && method == "GET" -> handleCalendarRead(s, q)
                    pathOnly == "/calendar" && method == "POST" -> handleCalendarAdd(s, q, bodyText)
                    pathOnly == "/dnd" -> handleDnd(s, q)
                    pathOnly == "/termux" -> handleTermuxRun(s, q, bodyText)
                    pathOnly == "/shizuku" -> handleShizukuRun(s, q, bodyText)
                    pathOnly == "/notifs" -> handleNotifsRead(s, q)
                    pathOnly == "/notif-reply" -> handleNotifReply(s, q, bodyText)
                    pathOnly == "/notif-action" -> handleNotifAction(s, q, bodyText)
                    pathOnly == "/notif-dismiss" -> handleNotifDismiss(s, q)
                    pathOnly == "/memory/view" -> handleMemoryView(s, q)
                    pathOnly == "/memory/save" -> handleMemorySave(s, q, bodyText)
                    pathOnly == "/memory/patch" -> handleMemoryPatch(s, q, bodyText)
                    pathOnly == "/memory/remove" -> handleMemoryRemove(s, q, bodyText)
                    pathOnly == "/memory/search" -> handleMemorySearch(s, q)
                    pathOnly == "/memory/delete" -> handleMemoryDelete(s, q)
                    pathOnly == "/cron/list" -> handleCronList(s)
                    pathOnly == "/cron/add" -> handleCronAdd(s, q, bodyText)
                    pathOnly == "/cron/delete" -> handleCronDelete(s, q)
                    pathOnly == "/heartbeat/view" -> handleHeartbeatView(s)
                    pathOnly == "/heartbeat/save" -> handleHeartbeatSave(s, bodyText)
                    else -> writeResponse(s, 404, "Not Found")
                }
            }
        }
    }

    private fun checkGate(
        s: Socket,
        capability: AiCapability,
        actionTitle: String,
        targetDetail: String,
        requireSystemPerm: Boolean = false,
    ): Boolean {
        val allowed = AiPermissionManager.requestAccess(context, capability, actionTitle, targetDetail)
        if (!allowed) {
            writeResponse(s, 403, "Permission denied by user for '${capability.title}'. Enable it in OpenCode Settings > AI Permissions.")
            return false
        }
        if (requireSystemPerm && !AiPermissionManager.hasSystemPermission(context, capability)) {
            writeResponse(s, 412, "Android OS permission for '${capability.title}' is not granted yet. Open OpenCode Settings > AI Permissions to grant it.")
            return false
        }
        return true
    }

    private fun handleOpen(s: Socket, q: Map<String, String>, bodyText: String) {
        val target = q["target"]?.takeIf { it.isNotBlank() } ?: bodyText
        val mode = q["mode"]?.lowercase() ?: "view"
        if (target.isBlank()) {
            writeResponse(s, 400, "Missing target")
            return
        }
        val trimmed = target.trim()
        val isUri = URI_SCHEME_REGEX.matches(trimmed) && !trimmed.startsWith("file://", ignoreCase = true)
        val cap = if (isUri) AiCapability.OPEN_URLS else AiCapability.OPEN_FILES
        val actionTitle = if (isUri) "Open URL / Deep Link" else if (mode == "edit") "Edit File in Android App" else "Open File in Android App"
        if (!checkGate(s, cap, actionTitle, trimmed)) return

        val ok = openTarget(trimmed, isUri = isUri, editMode = mode == "edit")
        writeResponse(s, if (ok) 200 else 500, if (ok) "OK" else "Failed to open target: $trimmed")
    }

    private fun openTarget(trimmed: String, isUri: Boolean, editMode: Boolean): Boolean {
        return runCatching {
            val intent = if (isUri) {
                if (trimmed.startsWith("intent:", ignoreCase = true)) {
                    Intent.parseUri(trimmed, Intent.URI_INTENT_SCHEME)
                } else {
                    Intent(Intent.ACTION_VIEW, Uri.parse(trimmed))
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
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                }
            }
            AiPermissionManager.startActivitySafely(context, intent)
        }.getOrDefault(false)
    }

    private fun handleListApps(s: Socket) {
        if (!checkGate(s, AiCapability.APP_LIST, "List Installed Apps", "Query launcher apps on this device")) return
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        val lines = resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
                "$label\t$pkg"
            }
            .distinct()
            .sortedBy { it.lowercase() }
        writeResponse(s, 200, lines.joinToString("\n"))
    }

    private fun handleLaunchApp(s: Socket, q: Map<String, String>, bodyText: String) {
        val query = (q["target"]?.takeIf { it.isNotBlank() } ?: bodyText).trim()
        if (query.isBlank()) {
            writeResponse(s, 400, "Missing app name or package")
            return
        }
        if (!checkGate(s, AiCapability.LAUNCH_APPS, "Launch Android App", query)) return

        val pm = context.packageManager
        var launchIntent = pm.getLaunchIntentForPackage(query)
        var resolvedPkg = query
        if (launchIntent == null) {
            val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
            val lower = query.lowercase()
            val match = apps.firstOrNull { it.activityInfo.packageName.equals(query, ignoreCase = true) }
                ?: apps.firstOrNull { it.loadLabel(pm).toString().equals(query, ignoreCase = true) }
                ?: apps.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(lower) }
                ?: apps.firstOrNull { it.activityInfo.packageName.lowercase().contains(lower) }
            if (match != null) {
                resolvedPkg = match.activityInfo.packageName
                launchIntent = pm.getLaunchIntentForPackage(resolvedPkg)
            }
        }
        if (launchIntent == null) {
            writeResponse(s, 404, "App not found: $query")
            return
        }
        val ok = AiPermissionManager.startActivitySafely(context, launchIntent)
        writeResponse(s, if (ok) 200 else 500, if (ok) "Launched $resolvedPkg" else "Failed to launch $resolvedPkg")
    }

    private fun handleClipboardRead(s: Socket) {
        if (!checkGate(s, AiCapability.CLIPBOARD_READ, "Read Android Clipboard", "Read current clipboard text")) return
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
        writeResponse(s, 200, result.get())
    }

    private fun handleClipboardWrite(s: Socket, bodyText: String) {
        val preview = bodyText.take(120) + if (bodyText.length > 120) "..." else ""
        if (!checkGate(s, AiCapability.CLIPBOARD_WRITE, "Copy to Clipboard", preview.ifBlank { "(empty)" })) return
        Handler(Looper.getMainLooper()).post {
            runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("opencode", bodyText))
            }
        }
        writeResponse(s, 200, "OK")
    }

    private fun handleNotify(s: Socket, q: Map<String, String>, bodyText: String) {
        val title = q["title"]?.takeIf { it.isNotBlank() } ?: "OpenCode"
        val message = q["body"]?.takeIf { it.isNotBlank() } ?: bodyText.ifBlank { "Task update" }
        if (!checkGate(s, AiCapability.NOTIFICATIONS, "Send Notification", "$title: $message", requireSystemPerm = true)) return

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val soundUri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { nm.deleteNotificationChannel(LEGACY_AI_NOTIF_CHANNEL_ID) }
            val ch = NotificationChannel(
                AI_NOTIF_CHANNEL_ID,
                "AI Bridge Notifications",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Heads-up notifications sent by OpenCode AI"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 180, 90, 180)
                setSound(
                    soundUri,
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(ch)
        }
        val tapIntent = Intent(context, com.darkboyjyoti.opencode.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val notifId = notifCounter.incrementAndGet()
        val pi = android.app.PendingIntent.getActivity(
            context,
            notifId,
            tapIntent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, AI_NOTIF_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_opencode)
            .setColor(0xFFD97757.toInt())
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSound(soundUri)
            .setVibrate(longArrayOf(0, 180, 90, 180))
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(notifId, notif)
        writeResponse(s, 200, "OK")
    }

    private fun handleToast(s: Socket, q: Map<String, String>, bodyText: String) {
        val msg = (q["msg"]?.takeIf { it.isNotBlank() } ?: bodyText).trim()
        if (msg.isBlank()) {
            writeResponse(s, 400, "Missing toast message")
            return
        }
        if (!checkGate(s, AiCapability.TOAST_VIBRATE, "Show Toast", msg)) return
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context.applicationContext, msg, Toast.LENGTH_SHORT).show()
        }
        writeResponse(s, 200, "OK")
    }

    private fun handleVibrate(s: Socket, q: Map<String, String>) {
        val ms = q["ms"]?.toLongOrNull()?.coerceIn(20L, 2000L) ?: 200L
        if (!checkGate(s, AiCapability.TOAST_VIBRATE, "Vibrate Device", "${ms}ms")) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(ms)
                }
            }
        }
        writeResponse(s, 200, "OK")
    }

    private fun handleTts(s: Socket, q: Map<String, String>, bodyText: String) {
        if (q["list"] == "1" || q["list"] == "true") {
            val filter = q["q"]?.trim().orEmpty()
            if (!checkGate(s, AiCapability.TTS, "List TTS Voices", if (filter.isBlank()) "Query available Microsoft Neural TTS voices" else "Filter voices: $filter")) return
            val res = EdgeTtsManager.fetchVoicesList(filter)
            if (res.isSuccess) {
                writeResponse(s, 200, res.getOrThrow())
            } else {
                writeResponse(s, 500, res.exceptionOrNull()?.message ?: "Failed to fetch voices")
            }
            return
        }

        val text = (q["text"]?.takeIf { it.isNotBlank() } ?: bodyText).trim()
        if (text.isBlank()) {
            writeResponse(s, 400, "Missing text")
            return
        }
        val voiceOrLang = q["voice"]?.trim().orEmpty().ifBlank { q["lang"]?.trim().orEmpty() }
        val isJson = q["json"] == "1" || q["json"] == "true"
        val emotion = q["emotion"]?.trim().orEmpty()
        val intensity = q["intensity"]?.toFloatOrNull()?.coerceIn(0f, 1f)
        val rate = q["rate"]?.toFloatOrNull()?.coerceIn(0.4f, 2.5f) ?: 1.0f
        val pitch = q["pitch"]?.toFloatOrNull()?.coerceIn(0.5f, 2.0f) ?: 1.0f
        val detail = buildString {
            if (voiceOrLang.isNotBlank()) append("[$voiceOrLang] ")
            if (emotion.isNotBlank()) append("($emotion) ")
            if (isJson) append("[JSON] ")
            append(text.take(140))
        }
        if (!checkGate(s, AiCapability.TTS, "Speak Text (TTS)", detail)) return

        val res = if (isJson) {
            EdgeTtsManager.speakJsonSegmentsBlocking(
                context = context,
                jsonStr = text,
                voiceOrLocaleOverride = voiceOrLang,
            )
        } else {
            EdgeTtsManager.speakBlocking(
                context = context,
                text = text,
                voiceOrLocaleOverride = voiceOrLang,
                rate = rate,
                pitch = pitch,
                emotion = emotion,
                intensity = intensity,
            )
        }
        if (res.isSuccess) {
            writeResponse(s, 200, res.getOrThrow())
        } else {
            writeResponse(s, 500, res.exceptionOrNull()?.message ?: "TTS error")
        }
    }

    private fun handleTorch(s: Socket, q: Map<String, String>) {
        val state = q["state"]?.lowercase() ?: "on"
        val turnOn = state == "on" || state == "1" || state == "true"
        if (!checkGate(s, AiCapability.TORCH, "Flashlight / Torch", if (turnOn) "Turn flashlight ON" else "Turn flashlight OFF")) return
        val ok = runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val camId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facingBack = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                hasFlash && facingBack
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return@runCatching false
            cm.setTorchMode(camId, turnOn)
            true
        }.getOrDefault(false)
        writeResponse(s, if (ok) 200 else 500, if (ok) "Torch ${if (turnOn) "ON" else "OFF"}" else "Failed to toggle torch")
    }

    private fun handleShare(s: Socket, q: Map<String, String>, bodyText: String) {
        val fileParam = q["file"]?.trim().orEmpty()
        val textParam = (q["text"]?.takeIf { it.isNotBlank() } ?: bodyText).trim()
        val detail = if (fileParam.isNotBlank()) "File: $fileParam" else textParam.take(140)
        if (detail.isBlank()) {
            writeResponse(s, 400, "Missing text or file")
            return
        }
        if (!checkGate(s, AiCapability.SHARE_SHEET, "Share via Android", detail)) return
        val ok = runCatching {
            val sendIntent = if (fileParam.isNotBlank()) {
                val f = resolveDebianPathToAndroidFile(fileParam)
                if (!f.exists()) return@runCatching false
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"
                Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    if (textParam.isNotBlank()) putExtra(Intent.EXTRA_TEXT, textParam)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, textParam)
                }
            }
            val chooser = Intent.createChooser(sendIntent, "Share via")
            AiPermissionManager.startActivitySafely(context, chooser)
        }.getOrDefault(false)
        writeResponse(s, if (ok) 200 else 500, if (ok) "OK" else "Failed to open share sheet")
    }

    private fun handleInfo(s: Socket) {
        if (!checkGate(s, AiCapability.DEVICE_INFO, "Read Device Status", "Battery, network, Android version, free storage")) return
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val pct = if (level >= 0) (level * 100) / scale else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val netType = when {
            caps == null -> "offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            else -> "other"
        }

        val stat = StatFs(context.filesDir.absolutePath)
        val freeMb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L)
        val totalMb = (stat.blockCountLong * stat.blockSizeLong) / (1024L * 1024L)

        val out = buildString {
            appendLine("model=${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("android=${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("battery=${pct}% (charging=$charging)")
            appendLine("network=$netType")
            appendLine("storage_free_mb=$freeMb")
            appendLine("storage_total_mb=$totalMb")
            appendLine("sdcard_mounted=${AiPermissionManager.isSdcardEnabled(context)}")
        }
        writeResponse(s, 200, out)
    }

    private fun handleAlarm(s: Socket, q: Map<String, String>) {
        val hour = q["hour"]?.toIntOrNull()?.coerceIn(0, 23)
        val minute = q["minute"]?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val message = q["message"]?.takeIf { it.isNotBlank() } ?: "OpenCode Alarm"
        if (hour == null) {
            writeResponse(s, 400, "Missing hour (0-23)")
            return
        }
        val detail = String.format(Locale.US, "%02d:%02d — %s", hour, minute, message)
        if (!checkGate(s, AiCapability.ALARMS_TIMERS, "Set Alarm", detail)) return
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, message)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        }
        val ok = AiPermissionManager.startActivitySafely(context, intent)
        writeResponse(s, if (ok) 200 else 500, if (ok) "Alarm set for $detail" else "Failed to set alarm")
    }

    private fun handleTimer(s: Socket, q: Map<String, String>) {
        val seconds = q["seconds"]?.toIntOrNull()?.coerceIn(1, 86400)
        val message = q["message"]?.takeIf { it.isNotBlank() } ?: "OpenCode Timer"
        if (seconds == null) {
            writeResponse(s, 400, "Missing seconds")
            return
        }
        val detail = "${seconds}s — $message"
        if (!checkGate(s, AiCapability.ALARMS_TIMERS, "Set Timer", detail)) return
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, message)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        }
        val ok = AiPermissionManager.startActivitySafely(context, intent)
        writeResponse(s, if (ok) 200 else 500, if (ok) "Timer set for $detail" else "Failed to set timer")
    }

    private fun handleOpenSettings(s: Socket, q: Map<String, String>) {
        val page = q["page"]?.lowercase() ?: "main"
        if (!checkGate(s, AiCapability.OPEN_SETTINGS, "Open Android Settings", "Page: $page")) return
        val action = when (page) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth", "bt" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            "dev", "developer" -> Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val ok = AiPermissionManager.startActivitySafely(context, Intent(action))
        writeResponse(s, if (ok) 200 else 500, if (ok) "Opened $page settings" else "Failed to open settings")
    }

    private fun handleWifi(s: Socket, q: Map<String, String>) {
        val state = q["state"]?.lowercase() ?: "panel"
        if (!checkGate(s, AiCapability.WIFI_BLUETOOTH, "Wi-Fi Control", "Action: $state")) return
        val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            AiPermissionManager.startActivitySafely(context, Intent(Settings.Panel.ACTION_WIFI))
        } else {
            runCatching {
                @Suppress("DEPRECATION")
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                @Suppress("DEPRECATION")
                wm.isWifiEnabled = (state != "off")
                true
            }.getOrDefault(false)
        }
        writeResponse(s, if (ok) 200 else 500, if (ok) "Opened Wi-Fi toggle panel" else "Failed to open Wi-Fi control")
    }

    @SuppressLint("MissingPermission")
    private fun handleBluetooth(s: Socket, q: Map<String, String>) {
        val state = q["state"]?.lowercase() ?: "on"
        val needBtPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && state == "on"
        if (!checkGate(s, AiCapability.WIFI_BLUETOOTH, "Bluetooth Control", "Action: $state", requireSystemPerm = needBtPerm)) return
        val intent = if (state == "on") {
            Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
        } else {
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        }
        val ok = AiPermissionManager.startActivitySafely(context, intent)
        writeResponse(s, if (ok) 200 else 500, if (ok) "Opened Bluetooth control ($state)" else "Failed to open Bluetooth control")
    }

    private fun handleSysSettings(s: Socket, q: Map<String, String>) {
        val action = q["action"]?.lowercase().orEmpty()
        val value = q["value"]?.trim().orEmpty()
        if (action.isBlank()) {
            writeResponse(s, 400, "Missing action (volume_media|volume_ring|volume_alarm|ringer|brightness|auto_brightness|timeout|auto_rotate)")
            return
        }
        val needsWriteSettings = action in setOf("brightness", "auto_brightness", "timeout", "auto_rotate")
        if (!checkGate(s, AiCapability.MODIFY_SYSTEM_SETTINGS, "Modify System Setting", "$action = $value", requireSystemPerm = needsWriteSettings)) return

        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val msg = runCatching {
            when (action) {
                "volume_media", "volume_ring", "volume_alarm" -> {
                    val stream = when (action) {
                        "volume_ring" -> AudioManager.STREAM_RING
                        "volume_alarm" -> AudioManager.STREAM_ALARM
                        else -> AudioManager.STREAM_MUSIC
                    }
                    val pct = value.toIntOrNull()?.coerceIn(0, 100) ?: error("Invalid percent")
                    val max = am.getStreamMaxVolume(stream)
                    val target = (max * pct) / 100
                    am.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI)
                    "$action set to $pct%"
                }
                "ringer" -> {
                    val mode = when (value.lowercase()) {
                        "silent" -> AudioManager.RINGER_MODE_SILENT
                        "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
                        else -> AudioManager.RINGER_MODE_NORMAL
                    }
                    am.ringerMode = mode
                    "Ringer mode set to $value"
                }
                "brightness" -> {
                    val pct = value.toIntOrNull()?.coerceIn(1, 100) ?: error("Invalid brightness 1-100")
                    val raw = (pct * 255) / 100
                    Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                    Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, raw)
                    "Brightness set to $pct%"
                }
                "auto_brightness" -> {
                    val on = value.lowercase() in setOf("on", "1", "true")
                    Settings.System.putInt(
                        context.contentResolver,
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        if (on) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
                    )
                    "Auto brightness ${if (on) "ON" else "OFF"}"
                }
                "timeout" -> {
                    val sec = value.toIntOrNull()?.coerceIn(15, 1800) ?: error("Invalid timeout seconds")
                    Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, sec * 1000)
                    "Screen timeout set to ${sec}s"
                }
                "auto_rotate" -> {
                    val on = value.lowercase() in setOf("on", "1", "true")
                    Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (on) 1 else 0)
                    "Auto-rotate ${if (on) "ON" else "OFF"}"
                }
                else -> error("Unknown action: $action")
            }
        }
        if (msg.isSuccess) {
            writeResponse(s, 200, msg.getOrThrow())
        } else {
            writeResponse(s, 400, msg.exceptionOrNull()?.message ?: "Failed")
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleContacts(s: Socket, q: Map<String, String>) {
        val query = q["q"]?.trim().orEmpty()
        if (!checkGate(s, AiCapability.CONTACTS_READ, "Read Contacts", if (query.isBlank()) "List contacts (top 30)" else "Search: $query", requireSystemPerm = true)) return
        val results = mutableListOf<String>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        val selection = if (query.isNotBlank()) {
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ? OR ${ContactsContract.CommonDataKinds.Phone.NUMBER} LIKE ?"
        } else null
        val selectionArgs = if (query.isNotBlank()) arrayOf("%$query%", "%$query%") else null
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
        )?.use { cursor ->
            while (cursor.moveToNext() && results.size < 30) {
                val name = cursor.getString(0).orEmpty().trim()
                val num = cursor.getString(1).orEmpty().trim()
                if (name.isNotBlank() || num.isNotBlank()) {
                    results.add("$name\t$num")
                }
            }
        }
        writeResponse(s, 200, results.distinct().joinToString("\n"))
    }

    @SuppressLint("MissingPermission")
    private fun handleLocation(s: Socket) {
        if (!checkGate(s, AiCapability.LOCATION, "Read GPS Location", "Get last known device coordinates", requireSystemPerm = true)) return
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        val best = providers.mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
            .maxByOrNull { it.time }
        if (best == null) {
            writeResponse(s, 404, "No recent location fix available")
        } else {
            val out = "lat=${best.latitude}\nlon=${best.longitude}\naccuracy_m=${best.accuracy}\nprovider=${best.provider}\ntime_ms=${best.time}"
            writeResponse(s, 200, out)
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleSmsRead(s: Socket, q: Map<String, String>) {
        val limit = q["limit"]?.toIntOrNull()?.coerceIn(1, 50) ?: 15
        val filter = q["q"]?.trim().orEmpty()
        val detail = if (filter.isBlank()) "Read last $limit inbox SMS messages" else "Search SMS ($limit): $filter"
        if (!checkGate(s, AiCapability.SMS_READ, "Read SMS Inbox", detail, requireSystemPerm = true)) return
        val lines = mutableListOf<String>()
        val uri = Uri.parse("content://sms/inbox")
        context.contentResolver.query(uri, arrayOf("address", "date", "body"), null, null, "date DESC")?.use { cursor ->
            while (cursor.moveToNext() && lines.size < limit) {
                val from = cursor.getString(0).orEmpty()
                val dateMs = cursor.getLong(1)
                val body = cursor.getString(2).orEmpty().replace("\n", " ")
                if (filter.isBlank() || from.contains(filter, ignoreCase = true) || body.contains(filter, ignoreCase = true)) {
                    lines.add("[$dateMs] $from: $body")
                }
            }
        }
        writeResponse(s, 200, lines.joinToString("\n"))
    }

    @SuppressLint("MissingPermission")
    private fun handleSmsSend(s: Socket, q: Map<String, String>, bodyText: String) {
        val to = q["to"]?.trim().orEmpty()
        val msg = (q["msg"]?.takeIf { it.isNotBlank() } ?: bodyText).trim()
        if (to.isBlank() || msg.isBlank()) {
            writeResponse(s, 400, "Missing 'to' number or message")
            return
        }
        if (!checkGate(s, AiCapability.SMS_SEND, "Send SMS via SIM", "To: $to\nMessage: $msg", requireSystemPerm = true)) return
        val ok = runCatching {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            val parts = smsManager.divideMessage(msg)
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(to, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(to, null, msg, null, null)
            }
            true
        }.getOrDefault(false)
        writeResponse(s, if (ok) 200 else 500, if (ok) "SMS sent to $to" else "Failed to send SMS")
    }

    @SuppressLint("MissingPermission")
    private fun handleCall(s: Socket, q: Map<String, String>, bodyText: String) {
        val number = (q["number"]?.takeIf { it.isNotBlank() } ?: bodyText).trim()
        if (number.isBlank()) {
            writeResponse(s, 400, "Missing phone number")
            return
        }
        if (!checkGate(s, AiCapability.DIRECT_CALL, "Direct Phone Call", "Call: $number", requireSystemPerm = true)) return
        val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(number)}"))
        val ok = AiPermissionManager.startActivitySafely(context, intent)
        writeResponse(s, if (ok) 200 else 500, if (ok) "Calling $number" else "Failed to place call")
    }

    private fun handleMedia(s: Socket, q: Map<String, String>) {
        val action = q["action"]?.lowercase() ?: "toggle"
        val keyCode = when (action) {
            "play" -> android.view.KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> android.view.KeyEvent.KEYCODE_MEDIA_PAUSE
            "next" -> android.view.KeyEvent.KEYCODE_MEDIA_NEXT
            "prev", "previous" -> android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> android.view.KeyEvent.KEYCODE_MEDIA_STOP
            else -> android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        if (!checkGate(s, AiCapability.MEDIA_CONTROL, "Media Playback Control", "Action: $action")) return
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, keyCode))
        writeResponse(s, 200, "Media $action sent")
    }

    @SuppressLint("MissingPermission")
    private fun handleCalendarRead(s: Socket, q: Map<String, String>) {
        val days = q["days"]?.toLongOrNull()?.coerceIn(1L, 90L) ?: 7L
        if (!checkGate(s, AiCapability.CALENDAR_EVENTS, "Read Calendar Events", "Upcoming $days day(s)", requireSystemPerm = true)) return
        val now = System.currentTimeMillis()
        val end = now + days * 24L * 3600L * 1000L
        val uri = android.provider.CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(now.toString())
            .appendPath(end.toString())
            .build()
        val lines = mutableListOf<String>()
        context.contentResolver.query(
            uri,
            arrayOf(
                android.provider.CalendarContract.Instances.TITLE,
                android.provider.CalendarContract.Instances.BEGIN,
                android.provider.CalendarContract.Instances.END,
                android.provider.CalendarContract.Instances.EVENT_LOCATION,
            ),
            null,
            null,
            "${android.provider.CalendarContract.Instances.BEGIN} ASC",
        )?.use { c ->
            while (c.moveToNext() && lines.size < 30) {
                val title = c.getString(0).orEmpty()
                val begin = c.getLong(1)
                val endMs = c.getLong(2)
                val loc = c.getString(3).orEmpty()
                lines.add("$begin-$endMs\t$title" + if (loc.isNotBlank()) " @ $loc" else "")
            }
        }
        writeResponse(s, 200, lines.joinToString("\n"))
    }

    private fun handleCalendarAdd(s: Socket, q: Map<String, String>, bodyText: String) {
        val title = (q["title"]?.takeIf { it.isNotBlank() } ?: bodyText).trim()
        if (title.isBlank()) {
            writeResponse(s, 400, "Missing event title")
            return
        }
        val startMs = q["start_ms"]?.toLongOrNull() ?: (System.currentTimeMillis() + 3600_000L)
        val endMs = q["end_ms"]?.toLongOrNull() ?: (startMs + 3600_000L)
        val desc = q["desc"]?.trim().orEmpty()
        if (!checkGate(s, AiCapability.CALENDAR_EVENTS, "Add Calendar Event", title)) return
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = android.provider.CalendarContract.Events.CONTENT_URI
            putExtra(android.provider.CalendarContract.Events.TITLE, title)
            putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMs)
            putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, endMs)
            if (desc.isNotBlank()) putExtra(android.provider.CalendarContract.Events.DESCRIPTION, desc)
        }
        val ok = AiPermissionManager.startActivitySafely(context, intent)
        writeResponse(s, if (ok) 200 else 500, if (ok) "Opened calendar event editor" else "Failed to open calendar")
    }

    private fun handleDnd(s: Socket, q: Map<String, String>) {
        val state = q["state"]?.lowercase() ?: "on"
        val turnOn = state in setOf("on", "1", "true", "priority", "silent")
        if (!checkGate(s, AiCapability.DND_CONTROL, "Do Not Disturb", if (turnOn) "Turn DND ON" else "Turn DND OFF", requireSystemPerm = true)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ok = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                nm.setInterruptionFilter(
                    if (turnOn) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                    else NotificationManager.INTERRUPTION_FILTER_ALL
                )
                true
            } else false
        }.getOrDefault(false)
        writeResponse(s, if (ok) 200 else 500, if (ok) "DND ${if (turnOn) "ON" else "OFF"}" else "Failed to set DND")
    }

    private fun handleTermuxRun(s: Socket, q: Map<String, String>, bodyText: String) {
        if (!TermuxBridge.isTermuxInstalled(context)) {
            writeResponse(s, 404, "Termux is not installed on this device.")
            return
        }
        val script = (q["cmd"]?.takeIf { it.isNotBlank() } ?: bodyText).trim()
        if (script.isBlank()) {
            writeResponse(s, 400, "Missing Termux command")
            return
        }
        if (!checkGate(s, AiCapability.TERMUX_RUN, "Run Command in Termux", script, requireSystemPerm = true)) return

        val action = "com.darkboyjyoti.opencode.TERMUX_BRIDGE_${System.currentTimeMillis()}"
        val appCtx = context.applicationContext
        val latch = CountDownLatch(1)
        val outRef = AtomicReference("")
        val errRef = AtomicReference("")
        val codeRef = AtomicInteger(-1)

        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                runCatching { appCtx.unregisterReceiver(this) }
                val bundle = intent?.getBundleExtra("result")
                outRef.set(bundle?.getString("stdout").orEmpty())
                errRef.set(bundle?.getString("stderr").orEmpty())
                codeRef.set(bundle?.getInt("exitCode", -1) ?: -1)
                latch.countDown()
            }
        }
        val filter = IntentFilter(action)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appCtx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            appCtx.registerReceiver(receiver, filter)
        }
        val callbackIntent = Intent(action).setPackage(appCtx.packageName)
        val flags = android.app.PendingIntent.FLAG_ONE_SHOT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) android.app.PendingIntent.FLAG_MUTABLE else 0
        val pi = android.app.PendingIntent.getBroadcast(appCtx, (System.currentTimeMillis() % 100000).toInt(), callbackIntent, flags)

        val launched = TermuxBridge.runCommand(
            context = appCtx,
            script = script,
            workDir = "/data/data/com.termux/files/home",
            background = true,
            label = "OpenCode AI",
            pendingIntent = pi,
        )
        if (launched.isFailure) {
            runCatching { appCtx.unregisterReceiver(receiver) }
            writeResponse(s, 500, "Failed to invoke Termux: ${launched.exceptionOrNull()?.message}. Ensure allow-external-apps=true in ~/.termux/termux.properties.")
            return
        }
        val completed = latch.await(45, TimeUnit.SECONDS)
        if (!completed) {
            runCatching { appCtx.unregisterReceiver(receiver) }
            writeResponse(s, 504, "Termux command timed out (or allow-external-apps=true is not enabled in ~/.termux/termux.properties).")
            return
        }
        val combined = buildString {
            val o = outRef.get().trimEnd()
            val e = errRef.get().trimEnd()
            if (o.isNotBlank()) appendLine(o)
            if (e.isNotBlank()) appendLine("stderr: $e")
        }.trim()
        val exitCode = codeRef.get()
        writeResponse(s, if (exitCode == 0) 200 else 500, combined.ifBlank { "Exit code: $exitCode" })
    }

    private fun handleShizukuRun(s: Socket, q: Map<String, String>, bodyText: String) {
        val cmd = (q["cmd"]?.takeIf { it.isNotBlank() } ?: bodyText).trim()
        if (cmd.isBlank()) {
            writeResponse(s, 400, "Missing shell command")
            return
        }
        val timeoutSec = q["timeout"]?.toIntOrNull()?.coerceIn(1, 60) ?: 30
        if (!com.darkboyjyoti.opencode.shizuku.ShizukuBridge.isInstalledOrRunning(context)) {
            writeResponse(s, 412, "Shizuku / Shizuku+ is not installed on this device.")
            return
        }
        if (!checkGate(s, AiCapability.SHIZUKU_SHELL, "Run Shizuku Privileged Command", cmd, requireSystemPerm = true)) return
        val res = com.darkboyjyoti.opencode.shizuku.ShizukuBridge.runShellCommand(
            context = context,
            command = cmd,
            timeoutSec = timeoutSec,
        )
        if (res.isFailure) {
            writeResponse(s, 500, res.exceptionOrNull()?.message ?: "Shizuku command failed")
            return
        }
        val (exitCode, output) = res.getOrThrow()
        writeResponse(s, if (exitCode == 0) 200 else 500, output.ifBlank { "Exit code: $exitCode" })
    }

    private fun handleNotifsRead(s: Socket, q: Map<String, String>) {
        val filter = q["q"]?.trim().orEmpty()
        val limit = q["limit"]?.toIntOrNull()?.coerceIn(1, 50) ?: 25
        val detail = if (filter.isBlank()) "Read active status-bar notifications (top $limit)" else "Filter notifications: $filter"
        if (!checkGate(s, AiCapability.NOTIFICATIONS_READ, "Read Active Notifications", detail, requireSystemPerm = true)) return
        val res = StandaloneNotificationListener.listActive(context, filter = filter, limit = limit)
        if (res.isSuccess) {
            writeResponse(s, 200, res.getOrThrow())
        } else {
            writeResponse(s, 500, res.exceptionOrNull()?.message ?: "Failed to read notifications")
        }
    }

    private fun handleNotifReply(s: Socket, q: Map<String, String>, bodyText: String) {
        val id = q["id"]?.trim().orEmpty()
        val msg = (q["msg"]?.takeIf { it.isNotBlank() } ?: bodyText).trim()
        if (id.isBlank() || msg.isBlank()) {
            writeResponse(s, 400, "Missing notification id or reply message")
            return
        }
        val targetLabel = StandaloneNotificationListener.describeTarget(id)
        if (!checkGate(s, AiCapability.NOTIFICATIONS_ACTION, "Direct Notification Reply", "Target: $targetLabel\nReply: $msg", requireSystemPerm = true)) return
        val res = StandaloneNotificationListener.replyTo(context, id, msg)
        if (res.isSuccess) {
            writeResponse(s, 200, res.getOrThrow())
        } else {
            writeResponse(s, 400, res.exceptionOrNull()?.message ?: "Failed to send reply")
        }
    }

    private fun handleNotifAction(s: Socket, q: Map<String, String>, bodyText: String) {
        val id = q["id"]?.trim().orEmpty()
        val action = (q["action"]?.takeIf { it.isNotBlank() } ?: bodyText).trim()
        if (id.isBlank() || action.isBlank()) {
            writeResponse(s, 400, "Missing notification id or action index/label")
            return
        }
        val targetLabel = StandaloneNotificationListener.describeTarget(id)
        if (!checkGate(s, AiCapability.NOTIFICATIONS_ACTION, "Trigger Notification Action", "Target: $targetLabel\nAction: $action", requireSystemPerm = true)) return
        val res = StandaloneNotificationListener.triggerAction(id, action)
        if (res.isSuccess) {
            writeResponse(s, 200, res.getOrThrow())
        } else {
            writeResponse(s, 400, res.exceptionOrNull()?.message ?: "Failed to trigger action")
        }
    }

    private fun handleNotifDismiss(s: Socket, q: Map<String, String>) {
        val id = q["id"]?.trim().orEmpty()
        if (id.isBlank()) {
            writeResponse(s, 400, "Missing notification id")
            return
        }
        val targetLabel = StandaloneNotificationListener.describeTarget(id)
        if (!checkGate(s, AiCapability.NOTIFICATIONS_ACTION, "Dismiss Notification", "Target: $targetLabel", requireSystemPerm = true)) return
        val res = StandaloneNotificationListener.dismiss(id)
        if (res.isSuccess) {
            writeResponse(s, 200, res.getOrThrow())
        } else {
            writeResponse(s, 400, res.exceptionOrNull()?.message ?: "Failed to dismiss notification")
        }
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

    private fun checkMemoryEnabled(s: Socket): Boolean {
        MemoryManager.init(context)
        if (!MemoryManager.isEnabledForActiveSession()) {
            writeResponse(s, 403, "Persistent memory is disabled globally or for this chat session.")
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

    private fun writeResponse(socket: Socket, code: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val statusText = when (code) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            412 -> "Precondition Failed"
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

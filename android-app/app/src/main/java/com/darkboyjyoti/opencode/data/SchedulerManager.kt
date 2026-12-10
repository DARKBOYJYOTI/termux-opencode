package com.darkboyjyoti.opencode.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.darkboyjyoti.opencode.MainActivity
import com.darkboyjyoti.opencode.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class ScheduledTask(
    val id: String,
    val name: String,
    val kind: String, // "once" | "daily" | "interval"
    val mode: String, // "reminder" (0 LLM tokens) | "agent" (AI prompt)
    val prompt: String,
    val hourOfDay: Int = 9,
    val minute: Int = 0,
    val intervalMinutes: Int = 60,
    val nextRunAtMs: Long = 0L,
    val enabled: Boolean = true,
    val lastRunAtMs: Long = 0L,
    val lastResult: String = "",
)

data class HeartbeatConfig(
    val enabled: Boolean = false,
    val intervalMinutes: Int = 60,
    val checklist: String = "",
    val lastRunAtMs: Long = 0L,
    val lastStatus: String = "",
    val quietHoursEnabled: Boolean = true,
    val quietStartHour: Int = 23,
    val quietEndHour: Int = 7,
)

/**
 * Global, timezone-aware Scheduled Tasks & Heartbeat manager.
 *  - Mode "reminder": 0 LLM tokens — fires a direct Android notification at exact local time.
 *  - Mode "agent": sends prompt to OpenCode server, polls for completion, suppresses notification
 *    if reply contains [SILENT], and posts the concise AI reply with deep-link to that session.
 *  - Heartbeat: periodic check-in using HEARTBEAT.md on a single reusable session, respecting
 *    Quiet Hours (23:00-07:00 default) to prevent overnight token burn & wakeups.
 */
object SchedulerManager {

    private const val CHANNEL_ID = "opencode_automation_v1"
    private const val PREFS_NAME = "opencode_scheduler_prefs"
    private const val KEY_HB_ENABLED = "hb_enabled"
    private const val KEY_HB_INTERVAL = "hb_interval_min"
    private const val KEY_HB_LAST_RUN = "hb_last_run_ms"
    private const val KEY_HB_LAST_STATUS = "hb_last_status"
    private const val KEY_HB_SESSION_ID = "hb_session_id"
    private const val KEY_HB_QUIET_ENABLED = "hb_quiet_enabled"
    private const val KEY_HB_QUIET_START = "hb_quiet_start_hour"
    private const val KEY_HB_QUIET_END = "hb_quiet_end_hour"
    private const val MAX_REPLY_POLL_ATTEMPTS = 45
    private const val REPLY_POLL_INTERVAL_MS = 2_000L

    private data class TaskExecResult(
        val summary: String,
        val retryLater: Boolean = false,
    )

    private val lock = Any()
    private val isTicking = AtomicBoolean(false)
    @Volatile private var initialized = false

    private val _tasks = MutableStateFlow<List<ScheduledTask>>(emptyList())
    val tasks: StateFlow<List<ScheduledTask>> = _tasks.asStateFlow()

    private val _heartbeat = MutableStateFlow(HeartbeatConfig())
    val heartbeat: StateFlow<HeartbeatConfig> = _heartbeat.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            val appCtx = context.applicationContext
            loadTasksLocked(appCtx)
            loadHeartbeatLocked(appCtx)
            mirrorHeartbeatToDebianLocked(appCtx)
            initialized = true
        }
    }

    fun addOneOffInMinutes(
        context: Context,
        minutes: Int,
        prompt: String,
        name: String? = null,
        mode: String = "reminder",
    ): ScheduledTask {
        init(context)
        val safeMin = minutes.coerceIn(1, 10_080)
        val runAt = System.currentTimeMillis() + safeMin * 60_000L
        val task = ScheduledTask(
            id = UUID.randomUUID().toString().take(8),
            name = name?.takeIf { it.isNotBlank() } ?: "In ${safeMin}m",
            kind = "once",
            mode = if (mode == "agent") "agent" else "reminder",
            prompt = prompt.trim(),
            nextRunAtMs = runAt,
            enabled = true,
        )
        upsertTask(context, task)
        return task
    }

    fun addAtLocalTime(
        context: Context,
        hour24: Int,
        minute: Int,
        prompt: String,
        daily: Boolean,
        name: String? = null,
        mode: String = "reminder",
    ): ScheduledTask {
        init(context)
        val h = hour24.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        val runAt = DeviceTimeHelper.computeNextDailyRunMs(h, m)
        val label = DeviceTimeHelper.formatTime(context, h, m)
        val task = ScheduledTask(
            id = UUID.randomUUID().toString().take(8),
            name = name?.takeIf { it.isNotBlank() } ?: (if (daily) "Daily $label" else "At $label"),
            kind = if (daily) "daily" else "once",
            mode = if (mode == "agent") "agent" else "reminder",
            prompt = prompt.trim(),
            hourOfDay = h,
            minute = m,
            nextRunAtMs = runAt,
            enabled = true,
        )
        upsertTask(context, task)
        return task
    }

    fun addInterval(
        context: Context,
        intervalMinutes: Int,
        prompt: String,
        name: String? = null,
        mode: String = "reminder",
    ): ScheduledTask {
        init(context)
        val safeMin = intervalMinutes.coerceIn(1, 1440)
        val task = ScheduledTask(
            id = UUID.randomUUID().toString().take(8),
            name = name?.takeIf { it.isNotBlank() } ?: "Every ${safeMin}m",
            kind = "interval",
            mode = if (mode == "agent") "agent" else "reminder",
            prompt = prompt.trim(),
            intervalMinutes = safeMin,
            nextRunAtMs = System.currentTimeMillis() + safeMin * 60_000L,
            enabled = true,
        )
        upsertTask(context, task)
        return task
    }

    fun upsertTask(context: Context, task: ScheduledTask) {
        init(context)
        synchronized(lock) {
            val list = _tasks.value.toMutableList()
            val idx = list.indexOfFirst { it.id == task.id }
            if (idx >= 0) list[idx] = task else list.add(0, task)
            _tasks.value = list.toList()
            saveTasksLocked(context.applicationContext, list)
        }
    }

    fun toggleTask(context: Context, id: String, enabled: Boolean) {
        init(context)
        synchronized(lock) {
            val updated = _tasks.value.map { t ->
                if (t.id != id) t
                else {
                    val refreshedNext = if (enabled && t.nextRunAtMs <= System.currentTimeMillis()) {
                        when (t.kind) {
                            "daily" -> DeviceTimeHelper.computeNextDailyRunMs(t.hourOfDay, t.minute)
                            "interval" -> System.currentTimeMillis() + t.intervalMinutes.coerceAtLeast(1) * 60_000L
                            else -> System.currentTimeMillis() + 60_000L
                        }
                    } else t.nextRunAtMs
                    t.copy(enabled = enabled, nextRunAtMs = refreshedNext)
                }
            }
            _tasks.value = updated
            saveTasksLocked(context.applicationContext, updated)
        }
    }

    fun deleteTask(context: Context, id: String): Boolean {
        init(context)
        synchronized(lock) {
            val before = _tasks.value.size
            val updated = _tasks.value.filterNot { it.id == id }
            _tasks.value = updated
            saveTasksLocked(context.applicationContext, updated)
            return updated.size < before
        }
    }

    fun updateHeartbeat(
        context: Context,
        enabled: Boolean? = null,
        intervalMinutes: Int? = null,
        checklist: String? = null,
        quietHoursEnabled: Boolean? = null,
        quietStartHour: Int? = null,
        quietEndHour: Int? = null,
    ) {
        init(context)
        synchronized(lock) {
            val appCtx = context.applicationContext
            val cur = _heartbeat.value
            val next = cur.copy(
                enabled = enabled ?: cur.enabled,
                intervalMinutes = (intervalMinutes ?: cur.intervalMinutes).coerceIn(5, 1440),
                checklist = checklist?.trim() ?: cur.checklist,
                quietHoursEnabled = quietHoursEnabled ?: cur.quietHoursEnabled,
                quietStartHour = (quietStartHour ?: cur.quietStartHour).coerceIn(0, 23),
                quietEndHour = (quietEndHour ?: cur.quietEndHour).coerceIn(0, 23),
            )
            _heartbeat.value = next
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_HB_ENABLED, next.enabled)
                .putInt(KEY_HB_INTERVAL, next.intervalMinutes)
                .putBoolean(KEY_HB_QUIET_ENABLED, next.quietHoursEnabled)
                .putInt(KEY_HB_QUIET_START, next.quietStartHour)
                .putInt(KEY_HB_QUIET_END, next.quietEndHour)
                .apply()
            if (checklist != null) {
                writeAtomic(File(schedulerDir(appCtx), "HEARTBEAT.md"), next.checklist)
                mirrorHeartbeatToDebianLocked(appCtx)
            }
        }
    }

    private fun isWithinQuietHours(startHour: Int, endHour: Int): Boolean {
        if (startHour == endHour) return false
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return if (startHour < endHour) {
            hour in startHour until endHour
        } else {
            hour >= startHour || hour < endHour
        }
    }

    fun formatListForCli(context: Context): String {
        init(context)
        val list = _tasks.value
        if (list.isEmpty()) return "No scheduled tasks."
        return list.joinToString("\n") { t ->
            val st = if (t.enabled) "ON" else "PAUSED"
            val next = if (t.enabled && t.nextRunAtMs > 0L) DeviceTimeHelper.formatDateTime(context, t.nextRunAtMs) else "-"
            "[${t.id}] ($st, ${t.kind}/${t.mode}) ${t.name} | next=$next | ${t.prompt.take(80)}"
        }
    }

    /**
     * Checks due scheduled tasks and Heartbeat. Safe to call every 15s from service or ViewModel.
     */
    suspend fun tick(context: Context, api: OpenCodeApi? = null) {
        init(context)
        if (!isTicking.compareAndSet(false, true)) return
        try {
            val appCtx = context.applicationContext
            val now = System.currentTimeMillis()
            val due = _tasks.value.filter { it.enabled && it.nextRunAtMs > 0L && it.nextRunAtMs <= now }
            for (task in due) {
                val exec = executeTask(appCtx, task, api)
                val finishedAt = System.currentTimeMillis()
                synchronized(lock) {
                    val list = _tasks.value.toMutableList()
                    val idx = list.indexOfFirst { it.id == task.id }
                    // Guard against race condition: do not resurrect tasks deleted while running
                    if (idx >= 0) {
                        val latest = list[idx]
                        val nextRun = when {
                            latest.kind == "once" && exec.retryLater -> finishedAt + 2 * 60_000L
                            latest.kind == "daily" -> DeviceTimeHelper.computeNextDailyRunMs(latest.hourOfDay, latest.minute, finishedAt + 1_000L)
                            latest.kind == "interval" -> finishedAt + latest.intervalMinutes.coerceAtLeast(1) * 60_000L
                            else -> 0L
                        }
                        val stillEnabled = when {
                            !latest.enabled -> false // preserve user pause
                            latest.kind == "once" -> exec.retryLater
                            else -> true
                        }
                        list[idx] = latest.copy(
                            enabled = stillEnabled,
                            nextRunAtMs = nextRun,
                            lastRunAtMs = finishedAt,
                            lastResult = exec.summary.take(240),
                        )
                        _tasks.value = list.toList()
                        saveTasksLocked(appCtx, list)
                    }
                }
            }

            // Heartbeat check
            val hb = _heartbeat.value
            val intervalMs = hb.intervalMinutes.coerceAtLeast(5) * 60_000L
            if (hb.enabled && hb.checklist.isNotBlank() && (hb.lastRunAtMs == 0L || now - hb.lastRunAtMs >= intervalMs)) {
                if (hb.quietHoursEnabled && isWithinQuietHours(hb.quietStartHour, hb.quietEndHour)) {
                    val endLabel = DeviceTimeHelper.formatTime(appCtx, hb.quietEndHour, 0)
                    val quietMsg = "Quiet hours (paused until $endLabel)"
                    if (hb.lastStatus != quietMsg) {
                        synchronized(lock) {
                            val updated = _heartbeat.value.copy(lastStatus = quietMsg)
                            _heartbeat.value = updated
                            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                                .putString(KEY_HB_LAST_STATUS, quietMsg)
                                .apply()
                        }
                    }
                } else {
                    val status = executeHeartbeat(appCtx, hb.checklist, api)
                    val ranAt = System.currentTimeMillis()
                    synchronized(lock) {
                        val updated = _heartbeat.value.copy(lastRunAtMs = ranAt, lastStatus = status.take(200))
                        _heartbeat.value = updated
                        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                            .putLong(KEY_HB_LAST_RUN, ranAt)
                            .putString(KEY_HB_LAST_STATUS, updated.lastStatus)
                            .apply()
                    }
                }
            }
        } finally {
            isTicking.set(false)
        }
    }

    private suspend fun executeTask(appCtx: Context, task: ScheduledTask, api: OpenCodeApi?): TaskExecResult {
        if (task.mode != "agent") {
            postAutomationNotification(
                context = appCtx,
                notifId = task.id.hashCode(),
                title = task.name.ifBlank { "Scheduled Reminder" },
                body = task.prompt.ifBlank { "Scheduled task triggered" },
            )
            return TaskExecResult("Delivered reminder at ${DeviceTimeHelper.formatDateTime(appCtx, System.currentTimeMillis())}")
        }
        if (api == null || api.baseUrl.isBlank()) {
            return TaskExecResult("Server offline — will retry in 2m", retryLater = true)
        }
        return runCatching {
            val session = api.createSession("Scheduled: ${task.name}")
            val dispatchMs = System.currentTimeMillis()
            val promptWithClock = DeviceTimeHelper.buildTurnOneClockTag(appCtx) +
                "[Scheduled Task: ${task.name}]\n${task.prompt}\n(If everything is fine and no user notification is needed, reply with ONLY `[SILENT]`.)"
            api.sendPrompt(session.id, promptWithClock, emptyList())
            val reply = pollAssistantReply(api, session.id, dispatchMs)
            when {
                reply == null -> {
                    postAutomationNotification(
                        context = appCtx,
                        notifId = task.id.hashCode(),
                        title = task.name.ifBlank { "Scheduled AI Task" },
                        body = "Running in background — tap to open session.",
                        sessionId = session.id,
                    )
                    TaskExecResult("Dispatched to session ${session.id.take(8)} (still running)")
                }
                reply.contains("[SILENT]", ignoreCase = true) -> {
                    TaskExecResult("Silent (all clear) at ${DeviceTimeHelper.formatDateTime(appCtx, System.currentTimeMillis())}")
                }
                else -> {
                    postAutomationNotification(
                        context = appCtx,
                        notifId = task.id.hashCode(),
                        title = task.name.ifBlank { "Scheduled AI Task" },
                        body = reply.take(400),
                        sessionId = session.id,
                    )
                    TaskExecResult("Alerted: ${reply.take(120)}")
                }
            }
        }.getOrElse { e ->
            TaskExecResult("Failed: ${e.message ?: "unknown"}", retryLater = task.kind == "once")
        }
    }

    private suspend fun executeHeartbeat(appCtx: Context, checklist: String, api: OpenCodeApi?): String {
        if (api == null || api.baseUrl.isBlank()) return "Skipped (server offline)"
        return runCatching {
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            var sessionId = prefs.getString(KEY_HB_SESSION_ID, "").orEmpty().trim()
            val prompt = DeviceTimeHelper.buildTurnOneClockTag(appCtx) +
                "Run this periodic Heartbeat checklist. If everything is normal and nothing needs user attention, reply with ONLY `[SILENT]`.\n\n$checklist"
            val dispatchMs = System.currentTimeMillis()
            if (sessionId.isBlank()) {
                val created = api.createSession("Heartbeat")
                sessionId = created.id
                prefs.edit().putString(KEY_HB_SESSION_ID, sessionId).apply()
            }
            val sent = runCatching { api.sendPrompt(sessionId, prompt, emptyList()) }
            if (sent.isFailure) {
                // Reusable session may have been deleted on server — recreate cleanly once
                val recreated = api.createSession("Heartbeat")
                sessionId = recreated.id
                prefs.edit().putString(KEY_HB_SESSION_ID, sessionId).apply()
                api.sendPrompt(sessionId, prompt, emptyList())
            }
            val reply = pollAssistantReply(api, sessionId, dispatchMs)
            val stamp = DeviceTimeHelper.formatDateTime(appCtx, System.currentTimeMillis())
            when {
                reply == null -> "Ran at $stamp (still processing)"
                reply.contains("[SILENT]", ignoreCase = true) -> "All clear (silent) at $stamp"
                else -> {
                    postAutomationNotification(
                        context = appCtx,
                        notifId = "heartbeat_alert".hashCode(),
                        title = "Heartbeat Alert",
                        body = reply.take(400),
                        sessionId = sessionId,
                    )
                    "Alerted at $stamp: ${reply.take(100)}"
                }
            }
        }.getOrElse { e ->
            "Error: ${e.message ?: "unknown"}"
        }
    }

    /**
     * Polls OpenCode server until the assistant finishes replying (bounded timeout)
     * so [SILENT] suppression and real reply notifications work accurately.
     */
    private suspend fun pollAssistantReply(
        api: OpenCodeApi,
        sessionId: String,
        dispatchedAfterMs: Long,
    ): String? {
        delay(1_500L)
        repeat(MAX_REPLY_POLL_ATTEMPTS) {
            val activeIds = runCatching { api.getActiveSessionIds() }.getOrDefault(emptySet())
            val msgs = runCatching { api.getSessionMessages(sessionId, limit = 10) }.getOrDefault(emptyList())
            val assistantMsg = msgs.lastOrNull { msg ->
                msg.type == "assistant" &&
                    (msg.createdMs == 0L || msg.createdMs >= dispatchedAfterMs - 5_000L)
            }
            val replyText = assistantMsg?.let { extractReplyText(it) }.orEmpty()
            val isFinished = assistantMsg != null &&
                !assistantMsg.isStreaming &&
                (assistantMsg.completedMs > 0L || sessionId !in activeIds)
            if (isFinished && replyText.isNotBlank()) {
                return replyText
            }
            if (sessionId !in activeIds && replyText.isNotBlank()) {
                return replyText
            }
            delay(REPLY_POLL_INTERVAL_MS)
        }
        // Final check
        val finalMsgs = runCatching { api.getSessionMessages(sessionId, limit = 10) }.getOrDefault(emptyList())
        val finalReply = finalMsgs.lastOrNull { it.type == "assistant" }?.let { extractReplyText(it) }.orEmpty()
        return finalReply.takeIf { it.isNotBlank() }
    }

    private fun extractReplyText(msg: ChatMessage): String {
        val direct = msg.text.trim()
        if (direct.isNotEmpty()) return direct
        return msg.parts
            .filterIsInstance<ChatPart.Text>()
            .filter { it.text.isNotBlank() }
            .joinToString("\n") { it.text.trim() }
            .trim()
    }

    fun postAutomationNotification(
        context: Context,
        notifId: Int,
        title: String,
        body: String,
        sessionId: String? = null,
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Reminders & Automations",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Scheduled tasks, reminders, and heartbeat alerts"
                }
                nm.createNotificationChannel(ch)
            }
        }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!sessionId.isNullOrBlank()) {
                putExtra(FeedbackManager.EXTRA_OPEN_SESSION_ID, sessionId)
            }
        }
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_opencode)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi)
            .build()
        runCatching { nm.notify(notifId, notif) }
    }

    private fun schedulerDir(appCtx: Context): File =
        File(appCtx.filesDir, "opencode_scheduler").apply { mkdirs() }

    private fun loadTasksLocked(appCtx: Context) {
        val file = File(schedulerDir(appCtx), "tasks.json")
        if (!file.exists()) {
            _tasks.value = emptyList()
            return
        }
        val parsed = runCatching {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ScheduledTask(
                    id = o.optString("id", UUID.randomUUID().toString().take(8)),
                    name = o.optString("name", "Task"),
                    kind = o.optString("kind", "once"),
                    mode = o.optString("mode", "reminder"),
                    prompt = o.optString("prompt", ""),
                    hourOfDay = o.optInt("hourOfDay", 9),
                    minute = o.optInt("minute", 0),
                    intervalMinutes = o.optInt("intervalMinutes", 60),
                    nextRunAtMs = o.optLong("nextRunAtMs", 0L),
                    enabled = o.optBoolean("enabled", true),
                    lastRunAtMs = o.optLong("lastRunAtMs", 0L),
                    lastResult = o.optString("lastResult", ""),
                )
            }
        }.getOrDefault(emptyList())
        _tasks.value = parsed
    }

    private fun saveTasksLocked(appCtx: Context, list: List<ScheduledTask>) {
        val arr = JSONArray()
        list.forEach { t ->
            arr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("name", t.name)
                    .put("kind", t.kind)
                    .put("mode", t.mode)
                    .put("prompt", t.prompt)
                    .put("hourOfDay", t.hourOfDay)
                    .put("minute", t.minute)
                    .put("intervalMinutes", t.intervalMinutes)
                    .put("nextRunAtMs", t.nextRunAtMs)
                    .put("enabled", t.enabled)
                    .put("lastRunAtMs", t.lastRunAtMs)
                    .put("lastResult", t.lastResult)
            )
        }
        writeAtomic(File(schedulerDir(appCtx), "tasks.json"), arr.toString())
    }

    private fun loadHeartbeatLocked(appCtx: Context) {
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hbFile = File(schedulerDir(appCtx), "HEARTBEAT.md")
        val text = if (hbFile.exists()) runCatching { hbFile.readText().trim() }.getOrDefault("") else ""
        _heartbeat.value = HeartbeatConfig(
            enabled = prefs.getBoolean(KEY_HB_ENABLED, false),
            intervalMinutes = prefs.getInt(KEY_HB_INTERVAL, 60),
            checklist = text,
            lastRunAtMs = prefs.getLong(KEY_HB_LAST_RUN, 0L),
            lastStatus = prefs.getString(KEY_HB_LAST_STATUS, "").orEmpty(),
            quietHoursEnabled = prefs.getBoolean(KEY_HB_QUIET_ENABLED, true),
            quietStartHour = prefs.getInt(KEY_HB_QUIET_START, 23),
            quietEndHour = prefs.getInt(KEY_HB_QUIET_END, 7),
        )
    }

    private fun mirrorHeartbeatToDebianLocked(appCtx: Context) {
        val debianRoot = File(appCtx.filesDir, "debian-rootfs/root")
        if (!debianRoot.exists() || !debianRoot.isDirectory) return
        runCatching {
            val mirrorDir = File(debianRoot, ".config/opencode/memory").apply { mkdirs() }
            writeAtomic(File(mirrorDir, "HEARTBEAT.md"), _heartbeat.value.checklist)
        }
    }

    private fun writeAtomic(target: File, content: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(target)) {
            target.writeText(content)
            tmp.delete()
        }
    }
}

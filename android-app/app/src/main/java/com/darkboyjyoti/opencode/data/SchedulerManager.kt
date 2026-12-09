package com.darkboyjyoti.opencode.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.darkboyjyoti.opencode.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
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
)

/**
 * Global, timezone-aware Scheduled Tasks & Heartbeat manager.
 *  - Mode "reminder": 0 LLM tokens — fires a direct Android notification at exact local time.
 *  - Mode "agent": sends prompt to OpenCode server; suppresses notification if reply contains [SILENT].
 *  - Heartbeat: periodic check-in using HEARTBEAT.md (disabled by default for zero surprise token burn).
 */
object SchedulerManager {

    private const val CHANNEL_ID = "opencode_automation_v1"
    private const val PREFS_NAME = "opencode_scheduler_prefs"
    private const val KEY_HB_ENABLED = "hb_enabled"
    private const val KEY_HB_INTERVAL = "hb_interval_min"
    private const val KEY_HB_LAST_RUN = "hb_last_run_ms"
    private const val KEY_HB_LAST_STATUS = "hb_last_status"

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
    ) {
        init(context)
        synchronized(lock) {
            val appCtx = context.applicationContext
            val cur = _heartbeat.value
            val next = cur.copy(
                enabled = enabled ?: cur.enabled,
                intervalMinutes = (intervalMinutes ?: cur.intervalMinutes).coerceIn(5, 1440),
                checklist = checklist?.trim() ?: cur.checklist,
            )
            _heartbeat.value = next
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_HB_ENABLED, next.enabled)
                .putInt(KEY_HB_INTERVAL, next.intervalMinutes)
                .apply()
            if (checklist != null) {
                writeAtomic(File(schedulerDir(appCtx), "HEARTBEAT.md"), next.checklist)
                mirrorHeartbeatToDebianLocked(appCtx)
            }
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
                val resultText = executeTask(appCtx, task, api)
                val nextRun = when (task.kind) {
                    "daily" -> DeviceTimeHelper.computeNextDailyRunMs(task.hourOfDay, task.minute, now + 1_000L)
                    "interval" -> now + task.intervalMinutes.coerceAtLeast(1) * 60_000L
                    else -> 0L
                }
                val stillEnabled = task.kind != "once"
                upsertTask(
                    appCtx,
                    task.copy(
                        enabled = stillEnabled,
                        nextRunAtMs = nextRun,
                        lastRunAtMs = now,
                        lastResult = resultText.take(240),
                    ),
                )
            }

            // Heartbeat check
            val hb = _heartbeat.value
            val intervalMs = hb.intervalMinutes.coerceAtLeast(5) * 60_000L
            if (hb.enabled && hb.checklist.isNotBlank() && (hb.lastRunAtMs == 0L || now - hb.lastRunAtMs >= intervalMs)) {
                val status = executeHeartbeat(appCtx, hb.checklist, api)
                synchronized(lock) {
                    val updated = _heartbeat.value.copy(lastRunAtMs = now, lastStatus = status.take(200))
                    _heartbeat.value = updated
                    appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                        .putLong(KEY_HB_LAST_RUN, now)
                        .putString(KEY_HB_LAST_STATUS, updated.lastStatus)
                        .apply()
                }
            }
        } finally {
            isTicking.set(false)
        }
    }

    private suspend fun executeTask(appCtx: Context, task: ScheduledTask, api: OpenCodeApi?): String {
        if (task.mode != "agent") {
            postAutomationNotification(
                context = appCtx,
                notifId = task.id.hashCode(),
                title = task.name.ifBlank { "Scheduled Reminder" },
                body = task.prompt.ifBlank { "Scheduled task triggered" },
            )
            return "Delivered reminder at ${DeviceTimeHelper.formatDateTime(appCtx, System.currentTimeMillis())}"
        }
        if (api == null || api.baseUrl.isBlank()) {
            postAutomationNotification(
                context = appCtx,
                notifId = task.id.hashCode(),
                title = "${task.name} (Server offline)",
                body = task.prompt,
            )
            return "Server offline — posted fallback reminder"
        }
        return runCatching {
            val session = api.createSession("Scheduled: ${task.name}")
            val promptWithClock = DeviceTimeHelper.buildTurnOneClockTag(appCtx) +
                "[Scheduled Task: ${task.name}]\n${task.prompt}\n(If no user alert is needed, include [SILENT] in your reply.)"
            api.sendPrompt(session.id, promptWithClock, emptyList())
            postAutomationNotification(
                context = appCtx,
                notifId = task.id.hashCode(),
                title = "Scheduled AI Task Started",
                body = "${task.name}: ${task.prompt.take(120)}",
            )
            "Dispatched to OpenCode session ${session.id.take(8)}"
        }.getOrElse { e ->
            "Failed: ${e.message ?: "unknown"}"
        }
    }

    private suspend fun executeHeartbeat(appCtx: Context, checklist: String, api: OpenCodeApi?): String {
        if (api == null || api.baseUrl.isBlank()) return "Skipped (server offline)"
        return runCatching {
            val session = api.createSession("Heartbeat Check")
            val prompt = DeviceTimeHelper.buildTurnOneClockTag(appCtx) +
                "Run this periodic Heartbeat checklist. If everything is normal and nothing needs user attention, reply with ONLY `[SILENT]`.\n\n$checklist"
            api.sendPrompt(session.id, prompt, emptyList())
            "Ran at ${DeviceTimeHelper.formatDateTime(appCtx, System.currentTimeMillis())}"
        }.getOrElse { e ->
            "Error: ${e.message ?: "unknown"}"
        }
    }

    fun postAutomationNotification(context: Context, notifId: Int, title: String, body: String) {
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
        }
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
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

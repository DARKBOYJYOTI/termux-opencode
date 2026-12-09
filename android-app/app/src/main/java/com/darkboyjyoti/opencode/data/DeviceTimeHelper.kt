package com.darkboyjyoti.opencode.data

import android.content.Context
import android.text.format.DateFormat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * Global, zero-hardcoding device timezone & 12-hour/24-hour clock helper.
 * Always reads live from Android OS TimeZone.getDefault() and DateFormat.is24HourFormat(context).
 */
object DeviceTimeHelper {

    private val TIME_12H_REGEX = Regex("""^\s*(\d{1,2})(?::(\d{2}))?\s*([aApP][mM])\s*$""")
    private val TIME_24H_REGEX = Regex("""^\s*(\d{1,2}):(\d{2})\s*$""")

    fun is24Hour(context: Context): Boolean = runCatching {
        DateFormat.is24HourFormat(context)
    }.getOrDefault(false)

    fun ianaZoneId(): String = TimeZone.getDefault().id

    fun shortZoneName(nowMs: Long = System.currentTimeMillis()): String {
        val tz = TimeZone.getDefault()
        return tz.getDisplayName(tz.inDaylightTime(Date(nowMs)), TimeZone.SHORT, Locale.US)
            ?.takeIf { it.isNotBlank() }
            ?: tz.id
    }

    fun utcOffsetLabel(nowMs: Long = System.currentTimeMillis()): String {
        val offsetMin = TimeZone.getDefault().getOffset(nowMs) / 60_000
        val sign = if (offsetMin >= 0) "+" else "-"
        val absMin = abs(offsetMin)
        val h = absMin / 60
        val m = absMin % 60
        return String.format(Locale.US, "UTC%s%02d:%02d", sign, h, m)
    }

    /**
     * Returns an env-safe TZ value for Debian proot:
     *  - Uses the exact IANA ID (e.g. Asia/Kolkata, America/New_York) when tzdata zoneinfo exists.
     *  - Falls back to a dynamically computed POSIX TZ string (inverted sign, e.g. IST-5:30)
     *    when minimal rootfs has no tzdata package, so `date` never silently falls back to UTC.
     */
    fun prootTzValue(rootfsDir: File?): String {
        val tz = TimeZone.getDefault()
        val id = tz.id
        if (rootfsDir != null && File(rootfsDir, "usr/share/zoneinfo/$id").exists()) {
            return id
        }
        val nowMs = System.currentTimeMillis()
        val offsetMin = tz.getOffset(nowMs) / 60_000
        // POSIX TZ sign is inverted relative to ISO-8601 (UTC+5:30 -> -5:30)
        val posixSign = if (offsetMin >= 0) "-" else "+"
        val absMin = abs(offsetMin)
        val h = absMin / 60
        val m = absMin % 60
        val abbr = tz.getDisplayName(tz.inDaylightTime(Date(nowMs)), TimeZone.SHORT, Locale.US)
            .filter { it in 'A'..'Z' || it in 'a'..'z' }
            .take(5)
            .ifBlank { "LOC" }
        return if (m == 0) "$abbr$posixSign$h" else String.format(Locale.US, "%s%s%d:%02d", abbr, posixSign, h, m)
    }

    fun formatTime(context: Context, hour24: Int, minute: Int): String {
        val h = hour24.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        if (is24Hour(context)) {
            return String.format(Locale.US, "%02d:%02d", h, m)
        }
        val amPm = if (h < 12) "AM" else "PM"
        val h12 = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        return String.format(Locale.US, "%02d:%02d %s", h12, m, amPm)
    }

    fun formatDateTime(context: Context, epochMs: Long): String {
        if (epochMs <= 0L) return "Not scheduled"
        val pattern = if (is24Hour(context)) "d MMM, HH:mm" else "d MMM, hh:mm a"
        return runCatching {
            SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getDefault()
            }.format(Date(epochMs))
        }.getOrDefault("")
    }

    fun formatClockNow(context: Context, nowMs: Long = System.currentTimeMillis()): String {
        val pattern = if (is24Hour(context)) "yyyy-MM-dd HH:mm" else "yyyy-MM-dd hh:mm a"
        return runCatching {
            SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getDefault()
            }.format(Date(nowMs))
        }.getOrDefault("")
    }

    /**
     * Parses both 12-hour ("01:00 PM", "9:30 am", "1pm") and 24-hour ("13:00", "09:00") strings.
     */
    fun parseHumanTime(raw: String): Pair<Int, Int>? {
        val trimmed = raw.trim()
        TIME_12H_REGEX.matchEntire(trimmed)?.let { m ->
            val hRaw = m.groupValues[1].toIntOrNull() ?: return null
            val min = m.groupValues[2].ifEmpty { "0" }.toIntOrNull() ?: return null
            val mer = m.groupValues[3].uppercase(Locale.US)
            if (hRaw !in 1..12 || min !in 0..59) return null
            val h24 = when {
                mer == "AM" && hRaw == 12 -> 0
                mer == "PM" && hRaw != 12 -> hRaw + 12
                else -> hRaw
            }
            return h24 to min
        }
        TIME_24H_REGEX.matchEntire(trimmed)?.let { m ->
            val h = m.groupValues[1].toIntOrNull() ?: return null
            val min = m.groupValues[2].toIntOrNull() ?: return null
            if (h !in 0..23 || min !in 0..59) return null
            return h to min
        }
        return null
    }

    fun computeNextDailyRunMs(hour24: Int, minute: Int, nowMs: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, hour24.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMs + 1_000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    /**
     * Compact Turn-1 clock context (~30 tokens once per session, 0 tokens on Turns 2..N).
     */
    fun buildTurnOneClockTag(context: Context): String {
        val nowMs = System.currentTimeMillis()
        val nowStr = formatClockNow(context, nowMs)
        val zoneShort = shortZoneName(nowMs)
        val zoneId = ianaZoneId()
        val offset = utcOffsetLabel(nowMs)
        val clockDesc = if (is24Hour(context)) {
            "24-hour (e.g. 09:00, 13:00)"
        } else {
            "12-hour (e.g. 09:00 AM, 01:00 PM)"
        }
        return "<device_clock>\nLocal time: $nowStr $zoneShort ($zoneId, $offset). User clock format: $clockDesc. Always report times in the user's local timezone and clock format.\n</device_clock>\n\n"
    }
}

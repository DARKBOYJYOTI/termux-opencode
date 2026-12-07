package com.darkboyjyoti.opencode.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.darkboyjyoti.opencode.MainActivity
import com.darkboyjyoti.opencode.R
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class FeedbackManager(private val context: Context) {
    companion object {
        private const val CHANNEL_ID = "opencode_events_v2"
        private const val CHANNEL_NAME = "OpenCode Alerts"
        private const val SAMPLE_RATE = 44100
    }

    @Volatile
    var isAppInForeground: Boolean = true

    private val audioExecutor = Executors.newSingleThreadExecutor()

    init {
        ensureNotificationChannel()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            // Remove legacy v1 channel so Android Settings never shows duplicate "OpenCode Alerts"
            runCatching { nm.deleteNotificationChannel("opencode_events") }
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Alerts when OpenCode finishes a task or requests permission"
                setSound(soundUri, audioAttrs)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 180, 90, 180)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun hapticTick(enabled: Boolean) {
        if (!enabled) return
        vibrate(14L, 70)
    }

    fun hapticConfirm(enabled: Boolean) {
        if (!enabled) return
        vibrate(24L, 120)
    }

    /** Crisp, silky rising pop when sending a prompt (routes via USAGE_MEDIA -> earphones when connected). */
    fun playSendPop(enabled: Boolean) {
        if (!enabled) return
        audioExecutor.execute {
            runCatching {
                val pcm = synthesizeSendPop()
                playPcmMedia(pcm)
            }
        }
    }

    /**
     * Smooth, dopamine-release harmonic chime on AI completion (or soft muted double-drop on error).
     * Uses AudioAttributes.USAGE_MEDIA so it plays strictly in earphones/Bluetooth headphones when connected!
     */
    fun playTone(enabled: Boolean, success: Boolean = true) {
        if (!enabled) return
        audioExecutor.execute {
            runCatching {
                val pcm = if (success) synthesizeSuccessChime() else synthesizeSoftError()
                playPcmMedia(pcm)
            }
        }
    }

    private fun synthesizeSendPop(): ShortArray {
        val durationMs = 62
        val total = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(total)
        var phase = 0.0
        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE
            val progress = i.toDouble() / total
            // Gentle upward pitch glide (420 Hz -> 680 Hz) for a tactile water-drop pop
            val freq = 420.0 + 260.0 * (1.0 - exp(-progress * 5.0))
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val attack = (t / 0.005).coerceIn(0.0, 1.0)
            val decay = exp(-t * 48.0)
            val sample = (sin(phase) * 0.78 + sin(phase * 2.0) * 0.14) * attack * decay
            out[i] = (sample * 11500.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun synthesizeSuccessChime(): ShortArray {
        // Ascending sparkling major-triad glass chime (C6 -> E6 -> G6) with soft bell harmonics
        val durationMs = 270
        val total = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(total)
        val notes = listOf(
            Triple(0.000, 1046.50, 0.50), // C6
            Triple(0.052, 1318.51, 0.56), // E6
            Triple(0.104, 1567.98, 0.62), // G6
        )
        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE
            var acc = 0.0
            for ((startSec, freq, gain) in notes) {
                val dt = t - startSec
                if (dt >= 0.0) {
                    val attack = (dt / 0.006).coerceIn(0.0, 1.0)
                    val decay = exp(-dt * 18.0)
                    val fundamental = sin(2.0 * PI * freq * dt)
                    val overtone = sin(2.0 * PI * freq * 2.0 * dt) * 0.16 * exp(-dt * 28.0)
                    acc += (fundamental + overtone) * attack * decay * gain
                }
            }
            out[i] = (acc * 10500.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun synthesizeSoftError(): ShortArray {
        val durationMs = 175
        val total = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(total)
        val notes = listOf(
            Triple(0.000, 392.00, 0.55), // G4
            Triple(0.072, 293.66, 0.55), // D4
        )
        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE
            var acc = 0.0
            for ((startSec, freq, gain) in notes) {
                val dt = t - startSec
                if (dt >= 0.0) {
                    val attack = (dt / 0.008).coerceIn(0.0, 1.0)
                    val decay = exp(-dt * 24.0)
                    acc += sin(2.0 * PI * freq * dt) * attack * decay * gain
                }
            }
            out[i] = (acc * 10500.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun playPcmMedia(pcm: ShortArray) {
        val byteLen = pcm.size * 2
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val track = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(byteLen)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            track.write(pcm, 0, pcm.size)
            track.play()
            val sleepMs = (pcm.size * 1000L / SAMPLE_RATE) + 45L
            Thread.sleep(sleepMs)
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    private fun loadAppLargeIcon(): Bitmap? = runCatching {
        val drawable = ContextCompat.getDrawable(context, R.mipmap.ic_launcher) ?: return@runCatching null
        val sizePx = (48 * context.resources.displayMetrics.density).toInt().coerceAtLeast(96)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        bmp
    }.getOrNull()

    fun notifyIfBackground(
        enabled: Boolean,
        title: String,
        body: String,
        notificationId: Int = 1001,
    ) {
        if (!enabled || isAppInForeground) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            notificationId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_opencode)
            .setLargeIcon(loadAppLargeIcon())
            .setColor(0xFFD97757.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSound(soundUri)
            .setVibrate(longArrayOf(0, 180, 90, 180))
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        nm.notify(notificationId, notif)
    }

    private fun vibrate(ms: Long, amplitude: Int) {
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(ms, amplitude))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(ms)
            }
        }
    }
}

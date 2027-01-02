package com.darkboyjyoti.opencode.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight persistent Foreground Service (`specialUse`) for OpenCode Termux.
 * Keeps the app process and live SSE chat streams
 * alive when minimized, with an optional CPU PARTIAL_WAKE_LOCK + WifiLock toggle.
 */
class TermuxKeepAliveService : Service() {

    companion object {
        const val ACTION_START = "com.dbj.oc.termux.KEEPALIVE_START"
        const val ACTION_STOP = "com.dbj.oc.termux.KEEPALIVE_STOP"
        const val ACTION_SET_WAKELOCK = "com.dbj.oc.termux.KEEPALIVE_SET_WAKELOCK"
        const val ACTION_TOGGLE_WAKELOCK = "com.dbj.oc.termux.KEEPALIVE_TOGGLE_WAKELOCK"
        const val EXTRA_WAKELOCK = "wake_lock"

        const val CHANNEL_ID = "opencode_termux_keepalive_v1"
        private const val NOTIF_ID = 4098

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _wakeLockHeld = MutableStateFlow(false)
        val wakeLockHeld: StateFlow<Boolean> = _wakeLockHeld.asStateFlow()

        fun start(context: Context, wakeLock: Boolean = true) {
            runCatching {
                val intent = Intent(context, TermuxKeepAliveService::class.java).apply {
                    action = ACTION_START
                    putExtra(EXTRA_WAKELOCK, wakeLock)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun setWakeLock(context: Context, enabled: Boolean) {
            if (!_isRunning.value) return
            runCatching {
                val intent = Intent(context, TermuxKeepAliveService::class.java).apply {
                    action = ACTION_SET_WAKELOCK
                    putExtra(EXTRA_WAKELOCK, enabled)
                }
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context, TermuxKeepAliveService::class.java).apply {
                    action = ACTION_STOP
                }
                context.startService(intent)
            }
        }
    }

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                releaseLocks()
                _isRunning.value = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_WAKELOCK -> {
                val next = !_wakeLockHeld.value
                applyWakeLock(next)
                updateNotification()
                return START_STICKY
            }
            ACTION_SET_WAKELOCK -> {
                val want = intent.getBooleanExtra(EXTRA_WAKELOCK, false)
                applyWakeLock(want)
                updateNotification()
                return START_STICKY
            }
            else -> {
                val wantLock = intent?.getBooleanExtra(EXTRA_WAKELOCK, true) ?: _wakeLockHeld.value
                applyWakeLock(wantLock)
                _isRunning.value = true
                startForegroundCompat(buildNotification())
                return START_STICKY
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun applyWakeLock(enable: Boolean) {
        if (enable) {
            acquireLocks()
        } else {
            releaseLocks()
        }
    }

    private fun acquireLocks() {
        runCatching {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "OpenCodeTermux::KeepAliveWakeLock",
                )?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire()
            }
        }
        runCatching {
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm?.createWifiLock(mode, "OpenCodeTermux::KeepAliveWifiLock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wifiLock?.isHeld == false) {
                wifiLock?.acquire()
            }
        }
        _wakeLockHeld.value = wakeLock?.isHeld == true
    }

    private fun releaseLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
        _wakeLockHeld.value = false
    }

    private fun updateNotification() {
        if (!_isRunning.value) return
        runCatching {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(NOTIF_ID, buildNotification())
        }
    }

    private fun buildNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val ch = NotificationChannel(
                CHANNEL_ID,
                "OpenCode Background Keep-Alive",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Keeps OpenCode Termux chat streams, bridge, and scheduler alive when minimized"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            nm.createNotificationChannel(ch)
        }

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            openMainActivityIntent(this),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val toggleLockIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, TermuxKeepAliveService::class.java).apply { action = ACTION_TOGGLE_WAKELOCK },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, TermuxKeepAliveService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val held = _wakeLockHeld.value
        val lockActionLabel = if (held) "Release WakeLock" else "Acquire WakeLock"
        val statusText = if (held) "Active in background · WakeLock held" else "Active in background"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("OpenCode Termux")
            .setContentText(statusText)
            .setSmallIcon(com.darkboyjyoti.opencode.R.drawable.ic_stat_opencode)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .addAction(0, lockActionLabel, toggleLockIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep the foreground service and its notification alive when the task is swiped away.
        if (_isRunning.value) {
            runCatching { startForegroundCompat(buildNotification()) }
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        releaseLocks()
        _isRunning.value = false
        super.onDestroy()
    }
}

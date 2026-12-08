package com.darkboyjyoti.opencode.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.darkboyjyoti.opencode.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader

class StandaloneEngineService : Service() {

    companion object {
        const val ACTION_START = "com.darkboyjyoti.opencode.standalone.START"
        const val ACTION_STOP = "com.darkboyjyoti.opencode.standalone.STOP"
        const val EXTRA_PORT = "port"
        const val EXTRA_PASSWORD = "password"

        private const val CHANNEL_ID = "opencode_standalone_engine"
        private const val NOTIF_ID = 4096

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _lastLog = MutableStateFlow("")
        val lastLog: StateFlow<String> = _lastLog.asStateFlow()

        fun start(context: Context, port: Int, password: String) {
            val intent = Intent(context, StandaloneEngineService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PORT, port)
                putExtra(EXTRA_PASSWORD, password)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, StandaloneEngineService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverProcess: Process? = null
    private var readerJob: Job? = null
    private var bridgeServer: StandaloneBridgeServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopEngine()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val port = intent?.getIntExtra(EXTRA_PORT, 4097) ?: 4097
                val password = intent?.getStringExtra(EXTRA_PASSWORD).orEmpty()
                startForegroundCompat(buildNotification(port))
                startEngine(port, password)
                return START_STICKY
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun startEngine(port: Int, password: String) {
        stopEngine()
        val runtime = StandaloneRuntime(applicationContext)
        if (!runtime.isBootstrapped() || !runtime.isOpenCodeInstalled()) {
            _lastLog.value = "Standalone environment is not installed yet."
            _isRunning.value = false
            return
        }

        readerJob = scope.launch {
            runCatching {
                runtime.ensureBridgeAndAgentsConfig()
                val bridge = StandaloneBridgeServer(applicationContext).also { it.start() }
                bridgeServer = bridge
                val extraEnv = mutableMapOf(
                    "OPENCODE_ANDROID_BRIDGE_URL" to bridge.baseUrl,
                    "OPENCODE_ANDROID_BRIDGE_TOKEN" to bridge.token,
                    "BROWSER" to "/usr/local/bin/xdg-open",
                )
                if (password.isNotBlank()) {
                    extraEnv["OPENCODE_PASSWORD"] = password
                    extraEnv["OPENCODE_SERVER_PASSWORD"] = password
                }
                val pb = runtime.buildProotProcess(
                    command = listOf(
                        "/bin/bash",
                        "-lc",
                        "opencode serve --hostname 127.0.0.1 --port $port",
                    ),
                    extraEnv = extraEnv,
                )
                val proc = pb.start()
                serverProcess = proc
                _isRunning.value = true
                _lastLog.value = "OpenCode server started on 127.0.0.1:$port"

                BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val txt = line?.trim().orEmpty()
                        if (txt.isNotEmpty()) {
                            _lastLog.value = txt.takeLast(240)
                        }
                    }
                }
                val code = proc.waitFor()
                _lastLog.value = "OpenCode server exited (code $code)"
            }.onFailure { e ->
                _lastLog.value = "Server error: ${e.message ?: "unknown"}"
            }
            _isRunning.value = false
        }
    }

    private fun stopEngine() {
        readerJob?.cancel()
        readerJob = null
        runCatching { bridgeServer?.stop() }
        bridgeServer = null
        runCatching { serverProcess?.destroy() }
        runCatching { serverProcess?.destroyForcibly() }
        serverProcess = null
        _isRunning.value = false
    }

    private fun buildNotification(port: Int): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val ch = NotificationChannel(
                CHANNEL_ID,
                "OpenCode Local Server",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Keeps the built-in OpenCode server running in the background"
            }
            nm.createNotificationChannel(ch)
        }

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, StandaloneEngineService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("OpenCode Local Engine")
            .setContentText("Running on 127.0.0.1:$port")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    override fun onDestroy() {
        stopEngine()
        scope.cancel()
        super.onDestroy()
    }
}

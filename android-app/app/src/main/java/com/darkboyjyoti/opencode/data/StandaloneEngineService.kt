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
        const val EXTRA_BIND_HOST = "bind_host"

        const val ENGINE_CHANNEL_ID = "opencode_standalone_engine_v2"
        private const val LEGACY_CHANNEL_ID = "opencode_standalone_engine"
        private const val NOTIF_ID = 4096

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _lastLog = MutableStateFlow("")
        val lastLog: StateFlow<String> = _lastLog.asStateFlow()

        fun start(context: Context, port: Int, password: String, bindHost: String = "127.0.0.1") {
            val safeHost = if (bindHost == "0.0.0.0") "0.0.0.0" else "127.0.0.1"
            val intent = Intent(context, StandaloneEngineService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PORT, port)
                putExtra(EXTRA_PASSWORD, password)
                putExtra(EXTRA_BIND_HOST, safeHost)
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
    private var schedulerJob: Job? = null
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
                val bindHost = intent?.getStringExtra(EXTRA_BIND_HOST)
                    ?.takeIf { it == "0.0.0.0" || it == "127.0.0.1" }
                    ?: "127.0.0.1"
                startForegroundCompat(buildNotification(port, bindHost))
                StandaloneNotificationListener.ensureBound(this)
                startEngine(port, password, bindHost)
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

    private fun startEngine(port: Int, password: String, bindHost: String = "127.0.0.1") {
        val safeHost = if (bindHost == "0.0.0.0") "0.0.0.0" else "127.0.0.1"
        stopEngine()
        val runtime = StandaloneRuntime(applicationContext)
        if (!runtime.isBootstrapped() || !runtime.isOpenCodeInstalled()) {
            _lastLog.value = "Standalone environment is not installed yet."
            _isRunning.value = false
            return
        }

        schedulerJob = scope.launch {
            SchedulerManager.init(applicationContext)
            val localApi = OpenCodeApi().apply {
                baseUrl = "http://127.0.0.1:$port"
                this.password = password
            }
            while (true) {
                runCatching {
                    SchedulerManager.tick(applicationContext, if (_isRunning.value) localApi else null)
                }
                kotlinx.coroutines.delay(15_000L)
            }
        }

        readerJob = scope.launch {
            var proc: Process? = null
            runCatching {
                // Ensure any orphaned proot/opencode child from a prior run is fully terminated
                // and TCP port is released before starting the fresh bridge & proot mount.
                killOwnProotAndOpenCodeProcesses()
                waitForPortFree(port, timeoutMs = 3500L)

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
                        "exec opencode serve --hostname $safeHost --port $port",
                    ),
                    extraEnv = extraEnv,
                )
                proc = pb.start()
                serverProcess = proc
                _isRunning.value = true
                _lastLog.value = "OpenCode server started on $safeHost:$port"

                BufferedReader(InputStreamReader(proc!!.inputStream)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val txt = line?.trim().orEmpty()
                        if (txt.isNotEmpty()) {
                            _lastLog.value = txt.takeLast(240)
                        }
                    }
                }
                val code = proc!!.waitFor()
                if (serverProcess === proc) {
                    _lastLog.value = "OpenCode server exited (code $code)"
                }
            }.onFailure { e ->
                if (serverProcess === proc) {
                    _lastLog.value = "Server error: ${e.message ?: "unknown"}"
                }
            }
            if (serverProcess === proc) {
                _isRunning.value = false
            }
        }
    }

    private fun stopEngine() {
        schedulerJob?.cancel()
        schedulerJob = null
        readerJob?.cancel()
        readerJob = null
        runCatching { bridgeServer?.stop() }
        bridgeServer = null
        runCatching { serverProcess?.destroy() }
        runCatching { serverProcess?.destroyForcibly() }
        serverProcess = null
        killOwnProotAndOpenCodeProcesses()
        _isRunning.value = false
    }

    private fun killOwnProotAndOpenCodeProcesses() {
        val myPid = android.os.Process.myPid()
        val procDir = java.io.File("/proc")
        val targetPids = mutableListOf<Int>()
        procDir.listFiles()?.forEach { entry ->
            val pid = entry.name.toIntOrNull() ?: return@forEach
            if (pid == myPid) return@forEach
            val cmdline = runCatching {
                java.io.File(entry, "cmdline").readBytes()
                    .toString(Charsets.UTF_8)
                    .replace('\u0000', ' ')
            }.getOrNull() ?: return@forEach
            if (cmdline.contains("libproot.so") || cmdline.contains("opencode serve") || cmdline.contains("/usr/local/bin/opencode")) {
                targetPids.add(pid)
            }
        }
        if (targetPids.isEmpty()) return
        targetPids.forEach { pid ->
            runCatching { android.system.Os.kill(pid, android.system.OsConstants.SIGTERM) }
        }
        runCatching { Thread.sleep(250L) }
        targetPids.forEach { pid ->
            runCatching { android.system.Os.kill(pid, android.system.OsConstants.SIGKILL) }
        }
    }

    private fun waitForPortFree(port: Int, timeoutMs: Long) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val inUse = runCatching {
                java.net.Socket("127.0.0.1", port).use { true }
            }.getOrDefault(false)
            if (!inUse) return
            runCatching { Thread.sleep(150L) }
        }
    }

    private fun buildNotification(port: Int, bindHost: String = "127.0.0.1"): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_ID) }
            val ch = NotificationChannel(
                ENGINE_CHANNEL_ID,
                "OpenCode Local Server",
                NotificationManager.IMPORTANCE_MIN,
            ).apply {
                description = "Keeps the built-in OpenCode server alive in the background (safe to mute/hide)"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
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

        return NotificationCompat.Builder(this, ENGINE_CHANNEL_ID)
            .setContentTitle("OpenCode Local Engine")
            .setContentText(
                if (bindHost == "0.0.0.0") "Running on 0.0.0.0:$port (LAN enabled)"
                else "Running on 127.0.0.1:$port"
            )
            .setSmallIcon(com.darkboyjyoti.opencode.R.drawable.ic_stat_opencode)
            .setOngoing(false)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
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

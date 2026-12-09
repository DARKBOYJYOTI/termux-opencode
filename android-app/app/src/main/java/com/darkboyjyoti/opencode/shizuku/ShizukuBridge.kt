package com.darkboyjyoti.opencode.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.darkboyjyoti.opencode.BuildConfig
import rikka.shizuku.Shizuku
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Helper for stock Shizuku (moe.shizuku.privileged.api), Shizuku+ (af.shizuku.plus.api),
 * and Sui. Uses Shizuku AIDL UserService (future-proof for Shizuku API v14+).
 */
object ShizukuBridge {

    const val STOCK_PACKAGE = "moe.shizuku.privileged.api"
    const val PLUS_PACKAGE = "af.shizuku.plus.api"

    private val reqCodeGen = AtomicInteger(4200)
    private val execLock = Any()

    fun isPackageInstalled(context: Context, pkg: String): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
    }

    fun isBinderAlive(): Boolean {
        return runCatching { Shizuku.pingBinder() }.getOrDefault(false)
    }

    /**
     * Returns true if stock Shizuku, Shizuku+, Drop-In/Compat-Hub, or Sui is installed or running.
     */
    fun isInstalledOrRunning(context: Context): Boolean {
        return isBinderAlive() ||
            isPackageInstalled(context, PLUS_PACKAGE) ||
            isPackageInstalled(context, STOCK_PACKAGE)
    }

    fun hasPermission(): Boolean {
        if (!isBinderAlive()) return false
        return runCatching {
            !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    fun getUid(): Int {
        if (!isBinderAlive()) return -1
        return runCatching { Shizuku.getUid() }.getOrDefault(-1)
    }

    fun statusLabel(context: Context): String {
        if (isBinderAlive()) {
            val uid = getUid()
            val mode = when (uid) {
                0 -> "Root (uid 0)"
                2000 -> "ADB Shell (uid 2000)"
                else -> if (uid >= 0) "uid $uid" else "Running"
            }
            return if (hasPermission()) {
                "Connected • $mode"
            } else {
                "Running as $mode • Permission not granted"
            }
        }
        val installedName = when {
            isPackageInstalled(context, PLUS_PACKAGE) -> "Shizuku+"
            isPackageInstalled(context, STOCK_PACKAGE) -> "Shizuku"
            else -> return "Not installed"
        }
        return "$installedName installed • Service not running"
    }

    fun openManagerApp(context: Context): Boolean {
        val pm = context.packageManager
        val intent = pm.getLaunchIntentForPackage(PLUS_PACKAGE)
            ?: pm.getLaunchIntentForPackage(STOCK_PACKAGE)
            ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun requestPermission(onResult: (Boolean) -> Unit) {
        if (!isBinderAlive()) {
            onResult(false)
            return
        }
        if (hasPermission()) {
            onResult(true)
            return
        }
        val code = reqCodeGen.incrementAndGet()
        val mainHandler = Handler(Looper.getMainLooper())
        lateinit var listener: Shizuku.OnRequestPermissionResultListener
        listener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == code) {
                runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
                mainHandler.post {
                    onResult(grantResult == PackageManager.PERMISSION_GRANTED)
                }
            }
        }
        runCatching {
            Shizuku.addRequestPermissionResultListener(listener)
            Shizuku.requestPermission(code)
        }.onFailure {
            runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
            mainHandler.post { onResult(false) }
        }
    }

    /**
     * Executes a shell command via a bound Shizuku UserService (uid 2000 ADB or uid 0 root).
     * Returns Pair(exitCode, combinedOutput).
     */
    fun runShellCommand(
        context: Context,
        command: String,
        timeoutSec: Int = 30,
        maxOutputBytes: Int = 65_536,
    ): Result<Pair<Int, String>> {
        if (!isBinderAlive()) {
            return Result.failure(IllegalStateException("Shizuku service is not running. Start Shizuku or Shizuku+ first."))
        }
        if (!hasPermission()) {
            return Result.failure(SecurityException("Shizuku permission is not granted for OpenCode. Grant it in Settings > AI Permissions."))
        }

        synchronized(execLock) {
            val serviceArgs = Shizuku.UserServiceArgs(
                ComponentName(context.packageName, ShizukuShellUserService::class.java.name)
            )
                .daemon(false)
                .processNameSuffix("shizuku_shell")
                .debuggable(BuildConfig.DEBUG)
                .version(BuildConfig.VERSION_CODE)

            val latch = CountDownLatch(1)
            val serviceRef = AtomicReference<IShizukuShellService?>(null)

            val conn = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                    if (binder != null && binder.pingBinder()) {
                        serviceRef.set(IShizukuShellService.Stub.asInterface(binder))
                    }
                    latch.countDown()
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    serviceRef.set(null)
                }
            }

            return try {
                Shizuku.bindUserService(serviceArgs, conn)
                val bound = latch.await(10, TimeUnit.SECONDS)
                val svc = serviceRef.get()
                if (!bound || svc == null) {
                    Result.failure(IllegalStateException("Timed out binding Shizuku UserService. Check that Shizuku/Shizuku+ is running."))
                } else {
                    val raw = svc.exec(command, timeoutSec.coerceIn(1, 60), maxOutputBytes)
                    val firstNewline = raw.indexOf('\n')
                    val header = if (firstNewline >= 0) raw.substring(0, firstNewline) else raw
                    val body = if (firstNewline >= 0) raw.substring(firstNewline + 1) else ""
                    val exitCode = header.removePrefix("EXIT:").trim().toIntOrNull() ?: 1
                    Result.success(exitCode to body.trimEnd())
                }
            } catch (t: Throwable) {
                Result.failure(t)
            } finally {
                runCatching { Shizuku.unbindUserService(serviceArgs, conn, true) }
            }
        }
    }
}

package com.darkboyjyoti.opencode.data

import android.app.Notification
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Native Android NotificationListenerService powering the OpenCode Android Bridge
 * (`android-notifs`, `android-notif-reply`, `android-notif-action`, `android-notif-dismiss`).
 * All access is strictly gated by [AiPermissionManager] (default Deny).
 */
class StandaloneNotificationListener : NotificationListenerService() {

    companion object {
        @Volatile
        private var instance: StandaloneNotificationListener? = null

        private val connectLatchRef = AtomicReference<CountDownLatch?>(null)
        private val idToKey = ConcurrentHashMap<String, String>()

        fun isPermissionGranted(context: Context): Boolean {
            return runCatching {
                NotificationManagerCompat.getEnabledListenerPackages(context)
                    .contains(context.packageName)
            }.getOrDefault(false)
        }

        fun isServiceConnected(): Boolean = instance != null

        /**
         * Requests Android's NotificationManagerService to immediately rebind this listener
         * after an app force-close/swipe-away on MIUI/HyperOS/AOSP (API 24+).
         */
        fun ensureBound(context: Context) {
            if (instance != null) return
            if (!isPermissionGranted(context)) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching {
                    val cn = ComponentName(context.applicationContext, StandaloneNotificationListener::class.java)
                    requestRebind(cn)
                }
            }
        }

        private fun awaitConnectedInstance(context: Context, timeoutMs: Long = 3000L): StandaloneNotificationListener? {
            instance?.let { return it }
            if (!isPermissionGranted(context)) return null
            val latch = CountDownLatch(1)
            connectLatchRef.set(latch)
            ensureBound(context)
            instance?.let { return it }
            runCatching { latch.await(timeoutMs, TimeUnit.MILLISECONDS) }
            connectLatchRef.compareAndSet(latch, null)
            return instance
        }

        fun listActive(context: Context, filter: String = "", limit: Int = 25): Result<String> {
            val svc = awaitConnectedInstance(context)
                ?: return Result.failure(IllegalStateException("Notification Listener service is not connected yet. Toggle Notification Access off/on in Android Settings if needed."))
            val pm = context.packageManager
            val q = filter.trim().lowercase()
            val all = runCatching { svc.activeNotifications?.toList().orEmpty() }
                .getOrElse { return Result.failure(it) }
                .filter { it.packageName != context.packageName }
                .sortedByDescending { it.postTime }

            idToKey.clear()
            val lines = mutableListOf<String>()
            var idx = 1
            for (sbn in all) {
                val extras = sbn.notification?.extras ?: Bundle.EMPTY
                val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
                val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
                val text = bigText.ifBlank {
                    extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
                }
                val appName = runCatching {
                    val ai = pm.getApplicationInfo(sbn.packageName, 0)
                    pm.getApplicationLabel(ai).toString()
                }.getOrDefault(sbn.packageName)

                if (q.isNotBlank()) {
                    val hay = "$appName ${sbn.packageName} $title $text".lowercase()
                    if (!hay.contains(q)) continue
                }

                val shortId = idx.toString()
                idToKey[shortId] = sbn.key
                idx++

                val actionsDesc = sbn.notification?.actions?.mapIndexedNotNull { aIdx, act ->
                    val label = act.title?.toString()?.trim().orEmpty().ifBlank { "Action $aIdx" }
                    val hasReply = act.remoteInputs?.isNotEmpty() == true
                    if (hasReply) "[$aIdx: $label (reply)]" else "[$aIdx: $label]"
                }.orEmpty().joinToString(" ")

                val bodyOneLine = text.replace("\n", " ").take(240)
                val line = buildString {
                    append("#$shortId | $appName (${sbn.packageName})")
                    if (title.isNotBlank()) append(" | $title")
                    if (bodyOneLine.isNotBlank()) append(": $bodyOneLine")
                    if (actionsDesc.isNotBlank()) append(" | Actions: $actionsDesc")
                }
                lines.add(line)
                if (lines.size >= limit) break
            }
            return Result.success(
                if (lines.isEmpty()) "(no matching active notifications)"
                else lines.joinToString("\n")
            )
        }

        private fun resolveSbn(idOrKey: String): StatusBarNotification? {
            val svc = instance ?: return null
            val clean = idOrKey.trim().removePrefix("#")
            val key = idToKey[clean] ?: clean
            return runCatching { svc.activeNotifications?.firstOrNull { it.key == key } }.getOrNull()
        }

        fun describeTarget(idOrKey: String): String {
            val sbn = resolveSbn(idOrKey) ?: return "Notification #$idOrKey"
            val extras = sbn.notification?.extras ?: Bundle.EMPTY
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            return if (title.isNotBlank()) "${sbn.packageName} ($title)" else sbn.packageName
        }

        fun replyTo(context: Context, idOrKey: String, message: String): Result<String> {
            val sbn = resolveSbn(idOrKey)
                ?: return Result.failure(IllegalArgumentException("Notification '$idOrKey' not found. Run 'android-notifs' first."))
            val actions = sbn.notification?.actions.orEmpty()
            val replyAction = actions.firstOrNull { !it.remoteInputs.isNullOrEmpty() }
                ?: return Result.failure(IllegalStateException("This notification does not support inline direct reply."))
            val remoteInputs = replyAction.remoteInputs
                ?: return Result.failure(IllegalStateException("Missing RemoteInput on reply action."))
            val pi = replyAction.actionIntent
                ?: return Result.failure(IllegalStateException("Reply action has no PendingIntent."))

            return runCatching {
                val fillIntent = Intent()
                val bundle = Bundle()
                for (ri in remoteInputs) {
                    bundle.putCharSequence(ri.resultKey, message)
                }
                RemoteInput.addResultsToIntent(remoteInputs, fillIntent, bundle)
                pi.send(context.applicationContext, 0, fillIntent)
                "Reply sent to ${describeTarget(idOrKey)}"
            }
        }

        fun triggerAction(idOrKey: String, actionQuery: String): Result<String> {
            val sbn = resolveSbn(idOrKey)
                ?: return Result.failure(IllegalArgumentException("Notification '$idOrKey' not found. Run 'android-notifs' first."))
            val actions = sbn.notification?.actions.orEmpty()
            if (actions.isEmpty()) {
                return Result.failure(IllegalStateException("This notification has no action buttons."))
            }
            val clean = actionQuery.trim()
            val action = clean.toIntOrNull()?.let { idx -> actions.getOrNull(idx) }
                ?: actions.firstOrNull { it.title?.toString()?.equals(clean, ignoreCase = true) == true }
                ?: actions.firstOrNull { it.title?.toString()?.contains(clean, ignoreCase = true) == true }
                ?: return Result.failure(IllegalArgumentException("Action '$actionQuery' not found on notification '$idOrKey'."))
            val pi = action.actionIntent
                ?: return Result.failure(IllegalStateException("Action has no PendingIntent."))

            return runCatching {
                pi.send()
                "Triggered '${action.title ?: actionQuery}' on ${describeTarget(idOrKey)}"
            }
        }

        fun dismiss(idOrKey: String): Result<String> {
            val svc = instance
                ?: return Result.failure(IllegalStateException("Notification Listener service is not connected."))
            val sbn = resolveSbn(idOrKey)
                ?: return Result.failure(IllegalArgumentException("Notification '$idOrKey' not found."))
            return runCatching {
                svc.cancelNotification(sbn.key)
                "Dismissed notification #$idOrKey"
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        connectLatchRef.getAndSet(null)?.countDown()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        connectLatchRef.getAndSet(null)?.countDown()
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }
}

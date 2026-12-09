package com.darkboyjyoti.opencode.data

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

enum class PermissionRisk(val label: String) {
    SAFE("Safe"),
    MEDIUM("Medium Risk"),
    HIGH("High Risk"),
}

enum class PermissionPolicy(val key: String, val label: String) {
    DENY("deny", "Deny"),
    ASK("ask", "Ask"),
    ALLOW_ALWAYS("always", "Always");

    companion object {
        fun fromKey(key: String?, fallback: PermissionPolicy): PermissionPolicy =
            entries.firstOrNull { it.key == key } ?: fallback
    }
}

enum class AndroidPermKind {
    NONE,
    RUNTIME,
    MANAGE_STORAGE,
    WRITE_SETTINGS,
    NOTIFICATION_POLICY,
    NOTIFICATION_LISTENER,
    SHIZUKU,
}

enum class AiCapability(
    val id: String,
    val title: String,
    val description: String,
    val cliHint: String,
    val risk: PermissionRisk,
    val defaultPolicy: PermissionPolicy,
    val isToggleOnly: Boolean = false,
    val androidPermKind: AndroidPermKind = AndroidPermKind.NONE,
    val androidPermName: String? = null,
    val onboardingTitle: String = "",
    val onboardingMessage: String = "",
) {
    // ── Safe (Low Risk) ───────────────────────────────────────────
    DEVICE_INFO(
        id = "device_info",
        title = "Device Status",
        description = "Read battery level, charging state, network status, free storage, and Android version.",
        cliHint = "android-info",
        risk = PermissionRisk.SAFE,
        defaultPolicy = PermissionPolicy.ALLOW_ALWAYS,
    ),
    NOTIFICATIONS(
        id = "notifications",
        title = "Send Notifications",
        description = "Post local Android notifications when long tasks or scripts finish.",
        cliHint = "android-notify",
        risk = PermissionRisk.SAFE,
        defaultPolicy = PermissionPolicy.ALLOW_ALWAYS,
        androidPermKind = AndroidPermKind.RUNTIME,
        androidPermName = Manifest.permission.POST_NOTIFICATIONS,
        onboardingTitle = "Allow Notifications?",
        onboardingMessage = "Allow OpenCode to show local notifications when AI tasks finish or need your attention.",
    ),
    TOAST_VIBRATE(
        id = "toast_vibrate",
        title = "Toast & Vibrate",
        description = "Show brief on-screen toast alerts or trigger short haptic vibration.",
        cliHint = "android-toast, android-vibrate",
        risk = PermissionRisk.SAFE,
        defaultPolicy = PermissionPolicy.ALLOW_ALWAYS,
    ),
    TTS(
        id = "tts",
        title = "Text-to-Speech",
        description = "Speak short alerts or summaries using Android's built-in speech engine.",
        cliHint = "android-tts",
        risk = PermissionRisk.SAFE,
        defaultPolicy = PermissionPolicy.ASK,
    ),
    TORCH(
        id = "torch",
        title = "Flashlight / Torch",
        description = "Turn the phone's rear LED flashlight on or off.",
        cliHint = "android-torch",
        risk = PermissionRisk.SAFE,
        defaultPolicy = PermissionPolicy.ASK,
    ),
    ALARMS_TIMERS(
        id = "alarms_timers",
        title = "Alarms & Timers",
        description = "Set alarms and countdown timers in your Android Clock app.",
        cliHint = "android-alarm, android-timer",
        risk = PermissionRisk.SAFE,
        defaultPolicy = PermissionPolicy.ASK,
    ),
    OPEN_SETTINGS(
        id = "open_settings",
        title = "Open Settings Pages",
        description = "Open specific Android Settings screens (Wi-Fi, Battery, Storage, Developer Options).",
        cliHint = "android-settings",
        risk = PermissionRisk.SAFE,
        defaultPolicy = PermissionPolicy.ASK,
    ),
    MEDIA_CONTROL(
        id = "media_control",
        title = "Media Playback Control",
        description = "Play, pause, resume, or skip tracks in your active Android music/media player.",
        cliHint = "android-media play|pause|next|prev",
        risk = PermissionRisk.SAFE,
        defaultPolicy = PermissionPolicy.ASK,
    ),

    // ── Medium Risk ───────────────────────────────────────────────
    OPEN_URLS(
        id = "open_urls",
        title = "Open URLs & Deep Links",
        description = "Open web links, OAuth logins, wa.me, t.me, tg://, whatsapp://, tel:, sms:, mailto:, upi://, and intent:// links.",
        cliHint = "xdg-open <url>",
        risk = PermissionRisk.MEDIUM,
        defaultPolicy = PermissionPolicy.ASK,
    ),
    OPEN_FILES(
        id = "open_files",
        title = "Open & Edit Files",
        description = "Open Debian or storage files in Android viewer or text editor apps via FileProvider.",
        cliHint = "xdg-open <file>, open-edit <file>",
        risk = PermissionRisk.MEDIUM,
        defaultPolicy = PermissionPolicy.ASK,
    ),
    APP_LIST(
        id = "app_list",
        title = "Installed Apps List",
        description = "View the list of launcher apps installed on your device (name and package ID).",
        cliHint = "android-apps",
        risk = PermissionRisk.MEDIUM,
        defaultPolicy = PermissionPolicy.ASK,
    ),
    LAUNCH_APPS(
        id = "launch_apps",
        title = "Launch Android Apps",
        description = "Open installed Android apps (WhatsApp, Telegram, Chrome, YouTube, etc.) by name or package.",
        cliHint = "android-launch <app>",
        risk = PermissionRisk.MEDIUM,
        defaultPolicy = PermissionPolicy.ASK,
    ),
    SHARE_SHEET(
        id = "share_sheet",
        title = "Android Share Sheet",
        description = "Open Android's Share dialog to send text or files to other apps.",
        cliHint = "android-share",
        risk = PermissionRisk.MEDIUM,
        defaultPolicy = PermissionPolicy.ASK,
    ),
    CLIPBOARD_WRITE(
        id = "clipboard_write",
        title = "Clipboard Write",
        description = "Copy AI-generated code, links, or text onto your Android clipboard.",
        cliHint = "android-clip --set",
        risk = PermissionRisk.MEDIUM,
        defaultPolicy = PermissionPolicy.ASK,
    ),
    WIFI_BLUETOOTH(
        id = "wifi_bluetooth",
        title = "Wi-Fi & Bluetooth Control",
        description = "Open Android's 1-tap Wi-Fi toggle panel or Bluetooth enable dialog.",
        cliHint = "android-wifi, android-bluetooth",
        risk = PermissionRisk.MEDIUM,
        defaultPolicy = PermissionPolicy.ASK,
        androidPermKind = AndroidPermKind.RUNTIME,
        androidPermName = Manifest.permission.BLUETOOTH_CONNECT,
        onboardingTitle = "Allow Bluetooth Control?",
        onboardingMessage = "Android 12+ requires Nearby Devices (Bluetooth) permission before OpenCode can request enabling Bluetooth.",
    ),
    MODIFY_SYSTEM_SETTINGS(
        id = "modify_system_settings",
        title = "Modify System Settings",
        description = "Adjust media/ring/alarm volume, ringer mode, screen brightness, screen timeout, and auto-rotate.",
        cliHint = "android-sys-settings",
        risk = PermissionRisk.MEDIUM,
        defaultPolicy = PermissionPolicy.ASK,
        androidPermKind = AndroidPermKind.WRITE_SETTINGS,
        onboardingTitle = "Modify System Settings?",
        onboardingMessage = "Grant 'Modify system settings' in Android Settings so AI can change screen brightness, timeout, or auto-rotate when approved.",
    ),
    CALENDAR_EVENTS(
        id = "calendar_events",
        title = "Calendar Events",
        description = "Read upcoming calendar events or open Android Calendar to create a new event.",
        cliHint = "android-calendar-read, android-calendar-add",
        risk = PermissionRisk.MEDIUM,
        defaultPolicy = PermissionPolicy.ASK,
        androidPermKind = AndroidPermKind.RUNTIME,
        androidPermName = Manifest.permission.READ_CALENDAR,
        onboardingTitle = "Allow Calendar Access?",
        onboardingMessage = "Allow OpenCode to read upcoming calendar events when you approve a calendar request.",
    ),
    DND_CONTROL(
        id = "dnd_control",
        title = "Do Not Disturb (DND)",
        description = "Toggle Android's Do Not Disturb mode on or off.",
        cliHint = "android-dnd on|off",
        risk = PermissionRisk.MEDIUM,
        defaultPolicy = PermissionPolicy.ASK,
        androidPermKind = AndroidPermKind.NOTIFICATION_POLICY,
        onboardingTitle = "Allow Do Not Disturb Access?",
        onboardingMessage = "Grant Do Not Disturb access in Android Settings so AI can silence or restore notifications when approved.",
    ),

    // ── High Risk ─────────────────────────────────────────────────
    STORAGE_SDCARD(
        id = "storage_sdcard",
        title = "Storage Access (/sdcard)",
        description = "Bind-mount your phone's /sdcard inside Debian Linux. Disabled by default; requires engine restart to apply.",
        cliHint = "/sdcard (proot mount)",
        risk = PermissionRisk.HIGH,
        defaultPolicy = PermissionPolicy.DENY,
        isToggleOnly = true,
        androidPermKind = AndroidPermKind.MANAGE_STORAGE,
        onboardingTitle = "Allow Storage Access?",
        onboardingMessage = "Grant All Files Access so Debian Linux can read and write files in your phone's /sdcard when you enable this toggle.",
    ),
    CLIPBOARD_READ(
        id = "clipboard_read",
        title = "Clipboard Read",
        description = "Read text currently copied on your clipboard. Keep on Deny or Ask to protect OTPs and passwords.",
        cliHint = "android-clip --get",
        risk = PermissionRisk.HIGH,
        defaultPolicy = PermissionPolicy.DENY,
    ),
    CONTACTS_READ(
        id = "contacts_read",
        title = "Read Contacts",
        description = "Search contact names and phone numbers (e.g., to open a WhatsApp chat or dial a contact).",
        cliHint = "android-contacts <query>",
        risk = PermissionRisk.HIGH,
        defaultPolicy = PermissionPolicy.DENY,
        androidPermKind = AndroidPermKind.RUNTIME,
        androidPermName = Manifest.permission.READ_CONTACTS,
        onboardingTitle = "Allow Contacts Access?",
        onboardingMessage = "Allow OpenCode to look up contact names and phone numbers when you approve a contacts request.",
    ),
    LOCATION(
        id = "location",
        title = "GPS Location",
        description = "Read your device's approximate or GPS coordinates.",
        cliHint = "android-location",
        risk = PermissionRisk.HIGH,
        defaultPolicy = PermissionPolicy.DENY,
        androidPermKind = AndroidPermKind.RUNTIME,
        androidPermName = Manifest.permission.ACCESS_FINE_LOCATION,
        onboardingTitle = "Allow Location Access?",
        onboardingMessage = "Allow OpenCode to read your device's GPS/network location when you approve a location request.",
    ),
    SMS_READ(
        id = "sms_read",
        title = "Read SMS Inbox",
        description = "Read recent SMS messages. Sensitive: may include bank alerts and OTPs.",
        cliHint = "android-sms-read",
        risk = PermissionRisk.HIGH,
        defaultPolicy = PermissionPolicy.DENY,
        androidPermKind = AndroidPermKind.RUNTIME,
        androidPermName = Manifest.permission.READ_SMS,
        onboardingTitle = "Allow SMS Read Access?",
        onboardingMessage = "Allow OpenCode to read recent SMS messages when approved. Keep policy on 'Ask' to review every request.",
    ),
    SMS_SEND(
        id = "sms_send",
        title = "Send SMS Messages",
        description = "Send text messages directly via your SIM card. Carrier charges may apply; keep on Ask.",
        cliHint = "android-sms-send <num> <msg>",
        risk = PermissionRisk.HIGH,
        defaultPolicy = PermissionPolicy.DENY,
        androidPermKind = AndroidPermKind.RUNTIME,
        androidPermName = Manifest.permission.SEND_SMS,
        onboardingTitle = "Allow Sending SMS?",
        onboardingMessage = "Allow OpenCode to send SMS messages via your SIM when you approve each request. Carrier charges may apply.",
    ),
    DIRECT_CALL(
        id = "direct_call",
        title = "Direct Phone Calls",
        description = "Place outgoing phone calls directly without opening the dialer first.",
        cliHint = "android-call <number>",
        risk = PermissionRisk.HIGH,
        defaultPolicy = PermissionPolicy.DENY,
        androidPermKind = AndroidPermKind.RUNTIME,
        androidPermName = Manifest.permission.CALL_PHONE,
        onboardingTitle = "Allow Phone Calls?",
        onboardingMessage = "Allow OpenCode to place outgoing calls directly when you approve a call request.",
    ),
    TERMUX_RUN(
        id = "termux_run",
        title = "Run Commands in Termux",
        description = "Execute shell commands inside your installed Termux app via RUN_COMMAND and return stdout/stderr.",
        cliHint = "android-termux <command>",
        risk = PermissionRisk.HIGH,
        defaultPolicy = PermissionPolicy.DENY,
        androidPermKind = AndroidPermKind.RUNTIME,
        androidPermName = TermuxBridge.RUN_COMMAND_PERMISSION,
        onboardingTitle = "Allow Running Termux Commands?",
        onboardingMessage = "Allow OpenCode to execute commands inside Termux when approved. Make sure 'allow-external-apps=true' is enabled in ~/.termux/termux.properties.",
    ),
    NOTIFICATIONS_READ(
        id = "notifications_read",
        title = "Read Notifications",
        description = "Read active Android status-bar notifications (WhatsApp, Telegram, SMS, apps) and their available action buttons.",
        cliHint = "android-notifs [filter]",
        risk = PermissionRisk.HIGH,
        defaultPolicy = PermissionPolicy.DENY,
        androidPermKind = AndroidPermKind.NOTIFICATION_LISTENER,
        onboardingTitle = "Allow Notification Access?",
        onboardingMessage = "Enable OpenCode in Android's Notification Access settings so AI can read active notifications when approved. (On Android 13+, if greyed out as 'Restricted setting', open App Info → ⋮ → Allow restricted settings first.)",
    ),
    NOTIFICATIONS_ACTION(
        id = "notifications_action",
        title = "Notification Replies & Actions",
        description = "Send inline direct replies (WhatsApp/Telegram/SMS), tap notification action buttons (Mark as read, Archive), or dismiss notifications.",
        cliHint = "android-notif-reply, android-notif-action, android-notif-dismiss",
        risk = PermissionRisk.HIGH,
        defaultPolicy = PermissionPolicy.DENY,
        androidPermKind = AndroidPermKind.NOTIFICATION_LISTENER,
        onboardingTitle = "Allow Notification Replies & Actions?",
        onboardingMessage = "Enable OpenCode in Android's Notification Access settings so AI can send inline replies or trigger notification buttons when you approve each request.",
    ),
    SHIZUKU_SHELL(
        id = "shizuku_shell",
        title = "Shizuku Privileged Shell",
        description = "Execute privileged Android shell commands via Shizuku or Shizuku+ (ADB uid 2000 / Root uid 0). Extremely powerful — keep on Deny or Ask to review every command.",
        cliHint = "android-shizuku <command>",
        risk = PermissionRisk.HIGH,
        defaultPolicy = PermissionPolicy.DENY,
        androidPermKind = AndroidPermKind.SHIZUKU,
        onboardingTitle = "Allow Shizuku Privileged Shell?",
        onboardingMessage = "Grant Shizuku permission so AI can run privileged ADB/Root shell commands via Shizuku or Shizuku+ when you approve them. Keep policy on 'Ask' so every command requires your confirmation.",
    ),
}

enum class ApprovalDecision {
    PENDING,
    ALLOW_ONCE,
    ALLOW_SESSION,
    ALLOW_ALWAYS,
    DENY,
}

data class BridgeApprovalRequest(
    val id: String = UUID.randomUUID().toString(),
    val capability: AiCapability,
    val actionTitle: String,
    val targetDetail: String,
    val latch: CountDownLatch = CountDownLatch(1),
    val decision: AtomicReference<ApprovalDecision> = AtomicReference(ApprovalDecision.PENDING),
)

object AiPermissionManager {
    private const val PREFS_NAME = "opencode_ai_permissions"
    private const val KEY_DEFAULT_TTS_LANG = "__default_tts_lang__"

    private val approvalLock = Any()
    private val _pendingRequest = MutableStateFlow<BridgeApprovalRequest?>(null)
    val pendingRequest: StateFlow<BridgeApprovalRequest?> = _pendingRequest.asStateFlow()

    private val _policies = MutableStateFlow<Map<AiCapability, PermissionPolicy>>(
        AiCapability.entries.associateWith { it.defaultPolicy }
    )
    val policies: StateFlow<Map<AiCapability, PermissionPolicy>> = _policies.asStateFlow()

    private val _defaultTtsLang = MutableStateFlow("")
    val defaultTtsLang: StateFlow<String> = _defaultTtsLang.asStateFlow()

    // In-memory session-scoped grants (keyed by active root session ID; cleared on new chat / restart)
    @Volatile
    private var activeSessionId: String? = null
    private val sessionGrants = java.util.concurrent.ConcurrentHashMap<String, MutableSet<AiCapability>>()

    fun setActiveSessionId(sessionId: String?) {
        val clean = sessionId?.trim()?.takeIf { it.isNotBlank() }
        if (activeSessionId != clean) {
            activeSessionId = clean
        }
    }

    fun isGrantedForActiveSession(capability: AiCapability): Boolean {
        val sid = activeSessionId ?: return false
        return sessionGrants[sid]?.contains(capability) == true
    }

    fun grantForActiveSession(capability: AiCapability) {
        val sid = activeSessionId ?: "__ephemeral__"
        val set = sessionGrants.getOrPut(sid) {
            java.util.Collections.synchronizedSet(mutableSetOf())
        }
        set.add(capability)
    }

    fun clearSessionGrants(sessionId: String? = null) {
        if (sessionId.isNullOrBlank()) {
            sessionGrants.clear()
        } else {
            sessionGrants.remove(sessionId)
        }
    }

    /**
     * Reconciles stored AI policies with real Android OS permission state.
     * If a user revoked a system permission (Contacts, SMS, Location, Storage, Notification Access, Shizuku, etc.),
     * its effective AI policy is synced to DENY so the UI and AGENTS.md always reflect the true OS state.
     */
    fun syncWithSystemPermissions(context: Context, syncAgents: Boolean = true) {
        init(context)
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentMap = _policies.value.toMutableMap()
        var changed = false
        val editor = prefs.edit()
        for (cap in AiCapability.entries) {
            if (cap.androidPermKind == AndroidPermKind.NONE) continue
            val policy = currentMap[cap] ?: cap.defaultPolicy
            if (policy != PermissionPolicy.DENY && !hasSystemPermission(appCtx, cap)) {
                currentMap[cap] = PermissionPolicy.DENY
                editor.putString(cap.id, PermissionPolicy.DENY.key)
                sessionGrants.values.forEach { it.remove(cap) }
                changed = true
            }
        }
        if (changed) {
            editor.apply()
            _policies.value = currentMap
            if (syncAgents) {
                runCatching { StandaloneRuntime(appCtx).syncManagedAgentsSection() }
            }
        }
    }

    @Volatile
    private var foregroundActivityRef: WeakReference<Activity>? = null

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _policies.value = AiCapability.entries.associateWith { cap ->
                PermissionPolicy.fromKey(prefs.getString(cap.id, null), cap.defaultPolicy)
            }
            _defaultTtsLang.value = prefs.getString(KEY_DEFAULT_TTS_LANG, "").orEmpty()
            initialized = true
        }
    }

    fun getDefaultTtsLang(context: Context): String {
        init(context)
        return _defaultTtsLang.value
    }

    fun setDefaultTtsLang(context: Context, langTag: String) {
        init(context)
        val clean = langTag.trim()
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_DEFAULT_TTS_LANG, clean).apply()
        _defaultTtsLang.value = clean
    }

    fun getPolicy(context: Context, capability: AiCapability): PermissionPolicy {
        init(context)
        return _policies.value[capability] ?: capability.defaultPolicy
    }

    fun setPolicy(context: Context, capability: AiCapability, policy: PermissionPolicy) {
        init(context)
        val effective = if (capability.isToggleOnly && policy == PermissionPolicy.ASK) {
            PermissionPolicy.ALLOW_ALWAYS
        } else {
            policy
        }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(capability.id, effective.key).apply()
        _policies.value = _policies.value.toMutableMap().apply { put(capability, effective) }
        // Keep AGENTS.md managed section synced on disk
        runCatching { StandaloneRuntime(context.applicationContext).syncManagedAgentsSection() }
    }

    fun isSdcardEnabled(context: Context): Boolean {
        return getPolicy(context, AiCapability.STORAGE_SDCARD) == PermissionPolicy.ALLOW_ALWAYS
    }

    fun isCapabilityAvailable(context: Context, capability: AiCapability): Boolean {
        return when (capability) {
            AiCapability.TERMUX_RUN -> TermuxBridge.isTermuxInstalled(context)
            else -> true
        }
    }

    fun resetAllToDefaults(context: Context) {
        init(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        val defaults = AiCapability.entries.associateWith { cap ->
            editor.putString(cap.id, cap.defaultPolicy.key)
            cap.defaultPolicy
        }
        editor.apply()
        _policies.value = defaults
        runCatching { StandaloneRuntime(context.applicationContext).syncManagedAgentsSection() }
    }

    fun setForegroundActivity(activity: Activity?) {
        foregroundActivityRef = activity?.let { WeakReference(it) }
    }

    fun getForegroundActivity(): Activity? {
        val act = foregroundActivityRef?.get() ?: return null
        return if (!act.isFinishing && !act.isDestroyed) act else null
    }

    fun startActivitySafely(context: Context, intent: Intent): Boolean {
        val latch = CountDownLatch(1)
        val ok = AtomicReference(false)
        Handler(Looper.getMainLooper()).post {
            val fg = getForegroundActivity()
            val launched = if (fg != null) {
                runCatching {
                    fg.startActivity(intent)
                    true
                }.getOrDefault(false)
            } else {
                false
            }
            if (launched) {
                ok.set(true)
            } else {
                val fallback = Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ok.set(
                    runCatching {
                        context.applicationContext.startActivity(fallback)
                        true
                    }.getOrDefault(false)
                )
            }
            latch.countDown()
        }
        latch.await(3, TimeUnit.SECONDS)
        return ok.get()
    }

    fun hasSystemPermission(context: Context, capability: AiCapability): Boolean {
        return when (capability.androidPermKind) {
            AndroidPermKind.NONE -> true
            AndroidPermKind.MANAGE_STORAGE -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Environment.isExternalStorageManager()
                } else {
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                    ) == PackageManager.PERMISSION_GRANTED
                }
            }
            AndroidPermKind.WRITE_SETTINGS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    Settings.System.canWrite(context)
                } else true
            }
            AndroidPermKind.NOTIFICATION_POLICY -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
                    nm?.isNotificationPolicyAccessGranted == true
                } else true
            }
            AndroidPermKind.NOTIFICATION_LISTENER -> {
                StandaloneNotificationListener.isPermissionGranted(context)
            }
            AndroidPermKind.SHIZUKU -> {
                com.darkboyjyoti.opencode.shizuku.ShizukuBridge.hasPermission()
            }
            AndroidPermKind.RUNTIME -> {
                val perm = capability.androidPermName ?: return true
                if (perm == Manifest.permission.POST_NOTIFICATIONS && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    return true
                }
                if (perm == Manifest.permission.BLUETOOTH_CONNECT && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    return true
                }
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
            }
        }
    }

    fun buildSpecialSettingsIntent(context: Context, capability: AiCapability): Intent {
        return when (capability.androidPermKind) {
            AndroidPermKind.MANAGE_STORAGE -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:${context.packageName}"),
                    )
                } else {
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    )
                }
            }
            AndroidPermKind.WRITE_SETTINGS -> {
                Intent(
                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:${context.packageName}"),
                )
            }
            AndroidPermKind.NOTIFICATION_POLICY -> {
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            }
            AndroidPermKind.NOTIFICATION_LISTENER -> {
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            }
            else -> {
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                )
            }
        }
    }

    /**
     * Synchronously gates an incoming Android Bridge request.
     * - Missing required Android OS permission -> syncs to DENY and returns false
     * - DENY -> returns false immediately
     * - ALLOW_ALWAYS -> returns true immediately
     * - ASK -> returns true if already granted for active session; otherwise shows approval modal
     */
    fun requestAccess(
        context: Context,
        capability: AiCapability,
        actionTitle: String,
        targetDetail: String,
    ): Boolean {
        init(context)
        if (capability.androidPermKind != AndroidPermKind.NONE && !hasSystemPermission(context, capability)) {
            syncWithSystemPermissions(context)
            return false
        }
        when (getPolicy(context, capability)) {
            PermissionPolicy.DENY -> return false
            PermissionPolicy.ALLOW_ALWAYS -> return true
            PermissionPolicy.ASK -> {
                if (isGrantedForActiveSession(capability)) return true
            }
        }
        synchronized(approvalLock) {
            if (capability.androidPermKind != AndroidPermKind.NONE && !hasSystemPermission(context, capability)) {
                syncWithSystemPermissions(context)
                return false
            }
            // Re-check policy & session grant in case an earlier queued request chose "Allow Always" or "Allow This Session"
            when (getPolicy(context, capability)) {
                PermissionPolicy.DENY -> return false
                PermissionPolicy.ALLOW_ALWAYS -> return true
                PermissionPolicy.ASK -> {
                    if (isGrantedForActiveSession(capability)) return true
                }
            }
            val req = BridgeApprovalRequest(
                capability = capability,
                actionTitle = actionTitle,
                targetDetail = targetDetail,
            )
            _pendingRequest.value = req
            try {
                val responded = req.latch.await(60, TimeUnit.SECONDS)
                if (!responded) return false
                return when (req.decision.get()) {
                    ApprovalDecision.ALLOW_ONCE -> true
                    ApprovalDecision.ALLOW_SESSION -> {
                        grantForActiveSession(capability)
                        true
                    }
                    ApprovalDecision.ALLOW_ALWAYS -> {
                        setPolicy(context, capability, PermissionPolicy.ALLOW_ALWAYS)
                        true
                    }
                    else -> false
                }
            } finally {
                if (_pendingRequest.value?.id == req.id) {
                    _pendingRequest.value = null
                }
            }
        }
    }

    fun resolvePendingRequest(requestId: String, decision: ApprovalDecision) {
        val current = _pendingRequest.value ?: return
        if (current.id != requestId) return
        current.decision.set(decision)
        current.latch.countDown()
    }
}

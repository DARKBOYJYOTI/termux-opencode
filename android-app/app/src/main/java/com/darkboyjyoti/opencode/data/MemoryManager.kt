package com.darkboyjyoti.opencode.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class MemoryTopic(
    val name: String,
    val content: String,
    val updatedMs: Long,
)

data class PendingMemoryWrite(
    val id: String,
    val target: String, // "user", "memory", or "topic:<slug>"
    val content: String,
    val append: Boolean,
    val isDelete: Boolean = false,
    val createdMs: Long = System.currentTimeMillis(),
)

/**
 * Unified, zero-bloat persistent memory store (Hermes Agent-inspired):
 *  - USER.md (<= 800 chars): user identity, preferences, style
 *  - MEMORY.md (<= 1,200 chars): durable project/environment/workflow facts
 *  - topics/<slug>.md (<= 3,000 chars each): on-demand deep notes (loaded only via CLI search/view)
 *
 * Token-burn optimization:
 *  - Compact <user_memory> block is injected ONLY ONCE on Turn 1 of a memory-enabled session.
 *  - Turns 2..N add 0 extra tokens. Empty memory adds 0 tokens. Zero background LLM calls.
 *  - Per-session toggle lets any chat run incognito/no-memory without touching global AGENTS.md.
 */
object MemoryManager {

    const val USER_MAX_CHARS = 800
    const val MEMORY_MAX_CHARS = 1200
    const val TOPIC_MAX_CHARS = 3000

    private const val PREFS_NAME = "opencode_memory_prefs"
    private const val KEY_GLOBAL_ENABLED = "global_enabled"
    private const val KEY_REQUIRE_APPROVAL = "require_approval"
    private const val KEY_DISABLED_SESSIONS = "disabled_session_ids"
    private const val KEY_INJECTED_SESSIONS = "injected_session_ids"
    private const val KEY_INJECTED_SESSIONS_JSON = "injected_session_ids_json"
    private const val MAX_TRACKED_SESSIONS = 200

    private val INTERNAL_PREFIX_REGEX = Regex(
        pattern = """^(?:\s*(?:<device_clock>.*?</device_clock>|<android_tools>.*?</android_tools>|<user_memory>.*?</user_memory>)\s*)+""",
        options = setOf(RegexOption.DOT_MATCHES_ALL),
    )

    private val lock = Any()
    @Volatile private var initialized = false
    @Volatile private var activeSessionId: String? = null

    private val _globalEnabled = MutableStateFlow(true)
    val globalEnabled: StateFlow<Boolean> = _globalEnabled.asStateFlow()

    private val _requireApproval = MutableStateFlow(false)
    val requireApproval: StateFlow<Boolean> = _requireApproval.asStateFlow()

    private val _userProfile = MutableStateFlow("")
    val userProfile: StateFlow<String> = _userProfile.asStateFlow()

    private val _agentMemory = MutableStateFlow("")
    val agentMemory: StateFlow<String> = _agentMemory.asStateFlow()

    private val _topics = MutableStateFlow<List<MemoryTopic>>(emptyList())
    val topics: StateFlow<List<MemoryTopic>> = _topics.asStateFlow()

    private val _pendingWrites = MutableStateFlow<List<PendingMemoryWrite>>(emptyList())
    val pendingWrites: StateFlow<List<PendingMemoryWrite>> = _pendingWrites.asStateFlow()

    private val _disabledSessionIds = MutableStateFlow<Set<String>>(emptySet())
    val disabledSessionIds: StateFlow<Set<String>> = _disabledSessionIds.asStateFlow()

    private val _newChatMemoryEnabled = MutableStateFlow(true)
    val newChatMemoryEnabled: StateFlow<Boolean> = _newChatMemoryEnabled.asStateFlow()

    private val injectedSessionIds = LinkedHashSet<String>()

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            val appCtx = context.applicationContext
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _globalEnabled.value = prefs.getBoolean(KEY_GLOBAL_ENABLED, true)
            _requireApproval.value = prefs.getBoolean(KEY_REQUIRE_APPROVAL, false)
            _disabledSessionIds.value = prefs.getStringSet(KEY_DISABLED_SESSIONS, emptySet())?.toSet().orEmpty()
            injectedSessionIds.clear()
            val savedJson = prefs.getString(KEY_INJECTED_SESSIONS_JSON, null)
            if (!savedJson.isNullOrBlank()) {
                runCatching {
                    val arr = JSONArray(savedJson)
                    for (i in 0 until arr.length()) {
                        val id = arr.optString(i, "")
                        if (id.isNotBlank()) injectedSessionIds.add(id)
                    }
                }
            } else {
                prefs.getStringSet(KEY_INJECTED_SESSIONS, emptySet())?.let { injectedSessionIds.addAll(it) }
            }
            reloadFromDiskLocked(appCtx)
            mirrorToDebianLocked(appCtx)
            initialized = true
        }
    }

    fun reload(context: Context) {
        synchronized(lock) {
            val appCtx = context.applicationContext
            if (!initialized) {
                init(appCtx)
                return
            }
            reloadFromDiskLocked(appCtx)
        }
    }

    fun setActiveSessionId(sessionId: String?) {
        activeSessionId = sessionId?.takeIf { it.isNotBlank() }
    }

    fun setGlobalEnabled(context: Context, enabled: Boolean) {
        init(context)
        synchronized(lock) {
            _globalEnabled.value = enabled
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_GLOBAL_ENABLED, enabled).apply()
        }
    }

    fun setRequireApproval(context: Context, require: Boolean) {
        init(context)
        synchronized(lock) {
            _requireApproval.value = require
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_REQUIRE_APPROVAL, require).apply()
        }
    }

    fun isEnabledForSession(sessionId: String?): Boolean {
        if (!_globalEnabled.value) return false
        if (sessionId.isNullOrBlank()) return _newChatMemoryEnabled.value
        return sessionId !in _disabledSessionIds.value
    }

    fun isEnabledForActiveSession(): Boolean = isEnabledForSession(activeSessionId)

    fun toggleSessionMemory(context: Context, sessionId: String?): Boolean {
        init(context)
        synchronized(lock) {
            if (sessionId.isNullOrBlank()) {
                val next = !_newChatMemoryEnabled.value
                _newChatMemoryEnabled.value = next
                return next
            }
            val current = _disabledSessionIds.value.toMutableSet()
            val nowEnabled = if (sessionId in current) {
                current.remove(sessionId)
                true
            } else {
                current.add(sessionId)
                false
            }
            while (current.size > MAX_TRACKED_SESSIONS) {
                current.iterator().let { if (it.hasNext()) { it.next(); it.remove() } }
            }
            _disabledSessionIds.value = current.toSet()
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putStringSet(KEY_DISABLED_SESSIONS, current).apply()
            return nowEnabled
        }
    }

    /**
     * When a brand-new chat creates its first server session, apply the user's
     * pre-send memory toggle (if they turned it OFF before sending) and reset
     * the new-chat toggle back to ON for future chats.
     */
    fun bindNewChatPreferenceToSession(context: Context, sessionId: String) {
        init(context)
        synchronized(lock) {
            if (!_newChatMemoryEnabled.value) {
                val current = _disabledSessionIds.value.toMutableSet()
                current.add(sessionId)
                _disabledSessionIds.value = current.toSet()
                context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putStringSet(KEY_DISABLED_SESSIONS, current).apply()
                _newChatMemoryEnabled.value = true
            }
        }
    }

    fun resetNewChatMemoryToggle() {
        _newChatMemoryEnabled.value = true
    }

    fun buildTurnOneInjection(context: Context, sessionId: String): String? {
        init(context)
        synchronized(lock) {
            if (sessionId in injectedSessionIds) return null
            val clockBlock = DeviceTimeHelper.buildTurnOneClockTag(context)
            val memEnabled = isEnabledForSession(sessionId)

            val toolsBlock = buildString {
                appendLine("<android_tools>")
                appendLine("You are running inside OpenCode Termux on Android with built-in CLI tools available in PATH:")
                if (memEnabled) {
                    appendLine("- Persistent memory (`opencode-memory`):")
                    appendLine("  - `opencode-memory view [user|memory|topic:<slug>]` — view saved user profile, notes, or a topic")
                    appendLine("  - `opencode-memory save [--append] <user|memory|topic:<slug>> <text>` — save (or append) a fact/note")
                    appendLine("  - `opencode-memory patch <user|memory|topic:<slug>> <old> <new>` — update an existing line")
                    appendLine("  - `opencode-memory remove <user|memory|topic:<slug>> <substring>` — remove matching lines")
                    appendLine("  - `opencode-memory search <query>` — search across all memories")
                    appendLine("  - `opencode-memory delete <user|memory|topic:<slug>>` — clear/delete a target")
                }
                appendLine("- Scheduled tasks / reminders (`opencode-cron`):")
                appendLine("  - `opencode-cron list` — list scheduled tasks")
                appendLine("  - `opencode-cron add [--agent] <in|interval|at|daily> <minutes_or_time> <message>` — schedule a reminder (or autonomous agent run with `--agent`); e.g. `opencode-cron add in 30 \"Take a break\"`, `opencode-cron add daily 09:00AM \"Morning brief\"`, `opencode-cron add interval 60 \"Check server\"`")
                appendLine("  - `opencode-cron delete <id>` — delete a scheduled task")
                appendLine("- Heartbeat checklist (`opencode-heartbeat`):")
                appendLine("  - `opencode-heartbeat view` — view the periodic heartbeat checklist")
                appendLine("  - `opencode-heartbeat save <markdown>` — replace the heartbeat checklist")
                appendLine("Use these commands via your bash tool whenever the user asks you to remember/recall something, manage reminders/scheduled tasks, or update heartbeat checks.")
                append("</android_tools>\n\n")
            }

            if (!memEnabled) return clockBlock + toolsBlock

            val userTxt = _userProfile.value.trim()
            val memTxt = _agentMemory.value.trim()
            val topicNames = _topics.value.map { it.name }
            if (userTxt.isEmpty() && memTxt.isEmpty() && topicNames.isEmpty()) return clockBlock + toolsBlock

            return buildString {
                append(clockBlock)
                append(toolsBlock)
                appendLine("<user_memory>")
                if (userTxt.isNotEmpty()) {
                    val uPct = (userTxt.length * 100) / USER_MAX_CHARS
                    appendLine("# User Profile (${userTxt.length}/$USER_MAX_CHARS chars, ${uPct}%)")
                    appendLine(userTxt)
                }
                if (memTxt.isNotEmpty()) {
                    if (userTxt.isNotEmpty()) appendLine()
                    val mPct = (memTxt.length * 100) / MEMORY_MAX_CHARS
                    appendLine("# Persistent Notes (${memTxt.length}/$MEMORY_MAX_CHARS chars, ${mPct}%)")
                    appendLine(memTxt)
                }
                if (topicNames.isNotEmpty()) {
                    if (userTxt.isNotEmpty() || memTxt.isNotEmpty()) appendLine()
                    appendLine("Topic notes available via `opencode-memory view topic:<name>`: ${topicNames.joinToString(", ")}")
                }
                append("</user_memory>\n\n")
            }
        }
    }

    fun markInjected(context: Context, sessionId: String) {
        init(context)
        synchronized(lock) {
            injectedSessionIds.remove(sessionId)
            injectedSessionIds.add(sessionId)
            while (injectedSessionIds.size > MAX_TRACKED_SESSIONS) {
                val it = injectedSessionIds.iterator()
                if (it.hasNext()) { it.next(); it.remove() }
            }
            persistInjectedSessionsLocked(context.applicationContext)
        }
    }

    fun unmarkInjected(context: Context, sessionId: String) {
        init(context)
        synchronized(lock) {
            if (injectedSessionIds.remove(sessionId)) {
                persistInjectedSessionsLocked(context.applicationContext)
            }
        }
    }

    private fun persistInjectedSessionsLocked(appCtx: Context) {
        val arr = JSONArray()
        injectedSessionIds.forEach { arr.put(it) }
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_INJECTED_SESSIONS_JSON, arr.toString()).apply()
    }

    fun stripMemoryBlock(text: String): String {
        if (!text.contains("<user_memory>") && !text.contains("<device_clock>") && !text.contains("<android_tools>")) return text
        return INTERNAL_PREFIX_REGEX.replaceFirst(text, "")
    }

    fun normalizeTarget(raw: String): String {
        val t = raw.trim().lowercase()
        return when {
            t == "user" || t == "user.md" || t == "profile" -> "user"
            t == "memory" || t == "memory.md" || t == "notes" -> "memory"
            t.startsWith("topic:") -> "topic:${sanitizeSlug(t.removePrefix("topic:"))}"
            else -> "topic:${sanitizeSlug(t)}"
        }
    }

    fun sanitizeSlug(raw: String): String {
        val cleaned = raw.trim().lowercase()
            .removeSuffix(".md")
            .replace(Regex("[^a-z0-9_-]+"), "_")
            .trim('_', '-')
            .take(48)
        return cleaned.ifBlank { "general" }
    }

    fun view(context: Context, targetRaw: String? = null): String {
        init(context)
        synchronized(lock) {
            val t = targetRaw?.trim()?.lowercase().orEmpty()
            return when {
                t.isEmpty() || t == "all" -> buildString {
                    appendLine("=== USER.md (${_userProfile.value.length}/$USER_MAX_CHARS chars) ===")
                    appendLine(_userProfile.value.ifBlank { "(empty)" })
                    appendLine()
                    appendLine("=== MEMORY.md (${_agentMemory.value.length}/$MEMORY_MAX_CHARS chars) ===")
                    appendLine(_agentMemory.value.ifBlank { "(empty)" })
                    appendLine()
                    val tList = _topics.value
                    appendLine("=== Topics (${tList.size}) ===")
                    if (tList.isEmpty()) {
                        append("(none)")
                    } else {
                        tList.forEach { appendLine("- ${it.name} (${it.content.length} chars)") }
                    }
                }.trimEnd()
                t == "user" || t == "user.md" -> _userProfile.value.ifBlank { "(USER.md is empty)" }
                t == "memory" || t == "memory.md" -> _agentMemory.value.ifBlank { "(MEMORY.md is empty)" }
                t == "topics" -> {
                    val tList = _topics.value
                    if (tList.isEmpty()) "(no topics saved)"
                    else tList.joinToString("\n") { "- ${it.name} (${it.content.length}/$TOPIC_MAX_CHARS chars)" }
                }
                else -> {
                    val slug = sanitizeSlug(t.removePrefix("topic:"))
                    val found = _topics.value.firstOrNull { it.name == slug }
                    found?.content ?: "Topic '$slug' not found."
                }
            }
        }
    }

    fun search(context: Context, query: String): String {
        init(context)
        val q = query.trim()
        if (q.isEmpty()) return "Provide a non-empty search query."
        val qLower = q.lowercase()
        val tokens = qLower.split(Regex("\\s+")).filter { it.length >= 2 }.distinct()
            .ifEmpty { listOf(qLower) }
        synchronized(lock) {
            val scoredHits = mutableListOf<Pair<Int, String>>()
            fun scan(label: String, body: String, topicSlug: String? = null) {
                val slugLower = topicSlug?.lowercase().orEmpty()
                val slugBonus = if (slugLower.isNotEmpty() && tokens.any { slugLower.contains(it) }) 2 else 0
                body.lineSequence().forEachIndexed { idx, line ->
                    val trimmed = line.trim()
                    if (trimmed.isEmpty()) return@forEachIndexed
                    val lower = trimmed.lowercase()
                    var score = 0
                    if (lower.contains(qLower)) score += 10
                    val matchedTokens = tokens.count { lower.contains(it) }
                    score += matchedTokens * 3
                    if (score > 0) {
                        scoredHits.add((score + slugBonus) to "[$label:${idx + 1}] $trimmed")
                    }
                }
            }
            scan("USER.md", _userProfile.value)
            scan("MEMORY.md", _agentMemory.value)
            _topics.value.forEach { scan("topic:${it.name}", it.content, it.name) }
            return if (scoredHits.isEmpty()) "No memory entries matched '$q'."
            else scoredHits
                .sortedByDescending { it.first }
                .take(40)
                .joinToString("\n") { it.second }
        }
    }

    fun patch(
        context: Context,
        targetRaw: String,
        oldText: String,
        newText: String,
        fromAi: Boolean = false,
    ): String {
        init(context)
        val target = normalizeTarget(targetRaw)
        val needle = oldText.trim()
        if (needle.isEmpty()) return "Error: old_text cannot be empty."
        synchronized(lock) {
            val appCtx = context.applicationContext
            val (existing, maxChars) = readTargetLocked(appCtx, target)
                ?: return "Invalid memory target: $target"
            val idx = existing.indexOf(needle, ignoreCase = false)
                .takeIf { it >= 0 }
                ?: existing.indexOf(needle, ignoreCase = true)
            if (idx < 0) return "Not found: '$needle' not present in $target."
            val replaced = (existing.substring(0, idx) + newText.trim() + existing.substring(idx + needle.length))
                .lines()
                .filter { it.isNotBlank() }
                .joinToString("\n")
                .trim()
            if (replaced.length > maxChars) {
                return "OVERFLOW: Patched $target would be ${replaced.length}/$maxChars chars. Shorten new_text or remove stale lines first."
            }
            if (fromAi && _requireApproval.value) {
                val pending = PendingMemoryWrite(
                    id = UUID.randomUUID().toString().take(8),
                    target = target,
                    content = replaced,
                    append = false,
                    isDelete = false,
                )
                val updated = _pendingWrites.value + pending
                _pendingWrites.value = updated
                savePendingLocked(appCtx, updated)
                return "STAGED (${pending.id}): Patch waiting for user approval in Settings > Memory & Automation."
            }
            return applyWriteLocked(appCtx, target, replaced, append = false, strictBudget = true)
        }
    }

    fun removeLine(
        context: Context,
        targetRaw: String,
        matchText: String,
        fromAi: Boolean = false,
    ): String {
        init(context)
        val target = normalizeTarget(targetRaw)
        val needle = matchText.trim()
        if (needle.isEmpty()) return "Error: match text cannot be empty."
        synchronized(lock) {
            val appCtx = context.applicationContext
            val (existing, _) = readTargetLocked(appCtx, target)
                ?: return "Invalid memory target: $target"
            val lines = existing.lines()
            val kept = lines.filterNot { it.contains(needle, ignoreCase = true) }
            val removedCount = lines.size - kept.size
            if (removedCount == 0) return "Not found: No line matching '$needle' in $target."
            val updatedText = kept.joinToString("\n").trim()
            if (fromAi && _requireApproval.value) {
                val pending = PendingMemoryWrite(
                    id = UUID.randomUUID().toString().take(8),
                    target = target,
                    content = updatedText,
                    append = false,
                    isDelete = false,
                )
                val updated = _pendingWrites.value + pending
                _pendingWrites.value = updated
                savePendingLocked(appCtx, updated)
                return "STAGED (${pending.id}): Removal of $removedCount line(s) waiting for user approval."
            }
            val res = applyWriteLocked(appCtx, target, updatedText, append = false, strictBudget = false)
            return "$res (removed $removedCount line(s))"
        }
    }

    private fun readTargetLocked(appCtx: Context, target: String): Pair<String, Int>? = when {
        target == "user" -> _userProfile.value to USER_MAX_CHARS
        target == "memory" -> _agentMemory.value to MEMORY_MAX_CHARS
        target.startsWith("topic:") -> {
            val slug = sanitizeSlug(target.removePrefix("topic:"))
            val file = File(File(memoryDir(appCtx), "topics"), "$slug.md")
            val text = if (file.exists()) runCatching { file.readText().trim() }.getOrDefault("") else ""
            text to TOPIC_MAX_CHARS
        }
        else -> null
    }

    fun save(
        context: Context,
        targetRaw: String,
        content: String,
        append: Boolean = false,
        fromAi: Boolean = false,
    ): String {
        init(context)
        val target = normalizeTarget(targetRaw)
        val cleanContent = content.trim()
        synchronized(lock) {
            val appCtx = context.applicationContext
            if (fromAi && _requireApproval.value) {
                val pending = PendingMemoryWrite(
                    id = UUID.randomUUID().toString().take(8),
                    target = target,
                    content = cleanContent,
                    append = append,
                    isDelete = false,
                )
                val updated = _pendingWrites.value + pending
                _pendingWrites.value = updated
                savePendingLocked(appCtx, updated)
                return "STAGED (${pending.id}): Waiting for user approval in Settings > Memory & Automation."
            }
            return applyWriteLocked(appCtx, target, cleanContent, append, strictBudget = fromAi || append)
        }
    }

    fun delete(context: Context, targetRaw: String, fromAi: Boolean = false): String {
        init(context)
        val target = normalizeTarget(targetRaw)
        synchronized(lock) {
            val appCtx = context.applicationContext
            if (fromAi && _requireApproval.value) {
                val pending = PendingMemoryWrite(
                    id = UUID.randomUUID().toString().take(8),
                    target = target,
                    content = "",
                    append = false,
                    isDelete = true,
                )
                val updated = _pendingWrites.value + pending
                _pendingWrites.value = updated
                savePendingLocked(appCtx, updated)
                return "STAGED (${pending.id}): Delete request waiting for user approval in Settings > Memory & Automation."
            }
            return applyDeleteLocked(appCtx, target)
        }
    }

    fun approvePending(context: Context, id: String): String {
        init(context)
        synchronized(lock) {
            val appCtx = context.applicationContext
            val item = _pendingWrites.value.firstOrNull { it.id == id } ?: return "Pending item not found."
            val result = if (item.isDelete) {
                applyDeleteLocked(appCtx, item.target)
            } else {
                applyWriteLocked(appCtx, item.target, item.content, item.append)
            }
            val remaining = _pendingWrites.value.filterNot { it.id == id }
            _pendingWrites.value = remaining
            savePendingLocked(appCtx, remaining)
            return result
        }
    }

    fun rejectPending(context: Context, id: String) {
        init(context)
        synchronized(lock) {
            val remaining = _pendingWrites.value.filterNot { it.id == id }
            _pendingWrites.value = remaining
            savePendingLocked(context.applicationContext, remaining)
        }
    }

    private fun applyWriteLocked(
        appCtx: Context,
        target: String,
        content: String,
        append: Boolean,
        strictBudget: Boolean = append,
    ): String {
        val dir = memoryDir(appCtx)
        when {
            target == "user" -> {
                val merged = mergeText(_userProfile.value, content, append, USER_MAX_CHARS, strictBudget, "USER.md")
                    .getOrElse { return it.message ?: "OVERFLOW" }
                if (append && merged == _userProfile.value.trim()) {
                    return "OK: Already remembered in USER.md (${merged.length}/$USER_MAX_CHARS chars)."
                }
                writeAtomic(File(dir, "USER.md"), merged)
                _userProfile.value = merged
                mirrorToDebianLocked(appCtx)
                return "OK: Saved USER.md (${merged.length}/$USER_MAX_CHARS chars)."
            }
            target == "memory" -> {
                val merged = mergeText(_agentMemory.value, content, append, MEMORY_MAX_CHARS, strictBudget, "MEMORY.md")
                    .getOrElse { return it.message ?: "OVERFLOW" }
                if (append && merged == _agentMemory.value.trim()) {
                    return "OK: Already remembered in MEMORY.md (${merged.length}/$MEMORY_MAX_CHARS chars)."
                }
                writeAtomic(File(dir, "MEMORY.md"), merged)
                _agentMemory.value = merged
                mirrorToDebianLocked(appCtx)
                return "OK: Saved MEMORY.md (${merged.length}/$MEMORY_MAX_CHARS chars)."
            }
            target.startsWith("topic:") -> {
                val slug = sanitizeSlug(target.removePrefix("topic:"))
                val tDir = File(dir, "topics").apply { mkdirs() }
                val file = File(tDir, "$slug.md")
                val existing = if (file.exists()) runCatching { file.readText() }.getOrDefault("") else ""
                val merged = mergeText(existing, content, append, TOPIC_MAX_CHARS, strictBudget, "topic:$slug")
                    .getOrElse { return it.message ?: "OVERFLOW" }
                if (append && merged == existing.trim()) {
                    return "OK: Already remembered in topic:$slug (${merged.length}/$TOPIC_MAX_CHARS chars)."
                }
                writeAtomic(file, merged)
                reloadTopicsLocked(dir)
                mirrorToDebianLocked(appCtx)
                return "OK: Saved topic:$slug (${merged.length}/$TOPIC_MAX_CHARS chars)."
            }
            else -> return "Invalid memory target: $target"
        }
    }

    private fun applyDeleteLocked(appCtx: Context, target: String): String {
        val dir = memoryDir(appCtx)
        when {
            target == "user" -> {
                writeAtomic(File(dir, "USER.md"), "")
                _userProfile.value = ""
                mirrorToDebianLocked(appCtx)
                return "OK: Cleared USER.md."
            }
            target == "memory" -> {
                writeAtomic(File(dir, "MEMORY.md"), "")
                _agentMemory.value = ""
                mirrorToDebianLocked(appCtx)
                return "OK: Cleared MEMORY.md."
            }
            target.startsWith("topic:") -> {
                val slug = sanitizeSlug(target.removePrefix("topic:"))
                val file = File(File(dir, "topics"), "$slug.md")
                if (file.exists()) file.delete()
                reloadTopicsLocked(dir)
                mirrorToDebianLocked(appCtx)
                return "OK: Deleted topic:$slug."
            }
            else -> return "Invalid memory target: $target"
        }
    }

    private fun normalizeLine(line: String): String =
        line.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun mergeText(
        existing: String,
        incoming: String,
        append: Boolean,
        maxChars: Int,
        strictBudget: Boolean,
        label: String,
    ): Result<String> {
        val trimmedExisting = existing.trim()
        val combined = if (append && trimmedExisting.isNotBlank()) {
            if (incoming.isBlank()) {
                trimmedExisting
            } else {
                val existingNorm = trimmedExisting.lineSequence().map { normalizeLine(it) }.toSet()
                val freshLines = incoming.lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && normalizeLine(it) !in existingNorm }
                    .toList()
                if (freshLines.isEmpty()) trimmedExisting
                else "$trimmedExisting\n${freshLines.joinToString("\n")}"
            }
        } else {
            incoming.trim()
        }.trim()
        if (combined.length > maxChars) {
            if (strictBudget) {
                val remaining = (maxChars - trimmedExisting.length).coerceAtLeast(0)
                return Result.failure(
                    IllegalStateException(
                        "OVERFLOW: $label would be ${combined.length}/$maxChars chars (only $remaining chars free). " +
                            "Use `opencode-memory patch`, `opencode-memory remove`, or `opencode-memory save` to compact existing notes, or save deep notes to `topic:<name>`."
                    )
                )
            }
            return Result.success(combined.take(maxChars).trimEnd())
        }
        return Result.success(combined)
    }

    private fun memoryDir(appCtx: Context): File =
        File(appCtx.filesDir, "opencode_memory").apply { mkdirs() }

    private fun reloadFromDiskLocked(appCtx: Context) {
        val dir = memoryDir(appCtx)
        val userFile = File(dir, "USER.md")
        val memFile = File(dir, "MEMORY.md")
        _userProfile.value = if (userFile.exists()) runCatching { userFile.readText().trim() }.getOrDefault("") else ""
        _agentMemory.value = if (memFile.exists()) runCatching { memFile.readText().trim() }.getOrDefault("") else ""
        reloadTopicsLocked(dir)
        loadPendingLocked(appCtx)
    }

    private fun reloadTopicsLocked(dir: File) {
        val tDir = File(dir, "topics")
        if (!tDir.exists()) {
            _topics.value = emptyList()
            return
        }
        val list = tDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".md") }
            ?.sortedByDescending { it.lastModified() }
            ?.map { f ->
                MemoryTopic(
                    name = f.name.removeSuffix(".md"),
                    content = runCatching { f.readText().trim() }.getOrDefault(""),
                    updatedMs = f.lastModified(),
                )
            }
            .orEmpty()
        _topics.value = list
    }

    private fun loadPendingLocked(appCtx: Context) {
        val file = File(memoryDir(appCtx), "pending_writes.json")
        if (!file.exists()) {
            _pendingWrites.value = emptyList()
            return
        }
        val parsed = runCatching {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                PendingMemoryWrite(
                    id = obj.optString("id", UUID.randomUUID().toString().take(8)),
                    target = obj.optString("target", "memory"),
                    content = obj.optString("content", ""),
                    append = obj.optBoolean("append", false),
                    isDelete = obj.optBoolean("isDelete", false),
                    createdMs = obj.optLong("createdMs", System.currentTimeMillis()),
                )
            }
        }.getOrDefault(emptyList())
        _pendingWrites.value = parsed
    }

    private fun savePendingLocked(appCtx: Context, items: List<PendingMemoryWrite>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("target", item.target)
                    .put("content", item.content)
                    .put("append", item.append)
                    .put("isDelete", item.isDelete)
                    .put("createdMs", item.createdMs)
            )
        }
        writeAtomic(File(memoryDir(appCtx), "pending_writes.json"), arr.toString())
    }

    private fun mirrorToDebianLocked(appCtx: Context) {
        val debianRoot = File(appCtx.filesDir, "debian-rootfs/root")
        if (!debianRoot.exists() || !debianRoot.isDirectory) return
        runCatching {
            val mirrorDir = File(debianRoot, ".config/opencode/memory").apply { mkdirs() }
            writeAtomic(File(mirrorDir, "USER.md"), _userProfile.value)
            writeAtomic(File(mirrorDir, "MEMORY.md"), _agentMemory.value)
            val mirrorTopics = File(mirrorDir, "topics").apply { mkdirs() }
            val activeNames = _topics.value.map { "${it.name}.md" }.toSet()
            mirrorTopics.listFiles()?.forEach { f ->
                if (f.isFile && f.name !in activeNames) f.delete()
            }
            _topics.value.forEach { t ->
                writeAtomic(File(mirrorTopics, "${t.name}.md"), t.content)
            }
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

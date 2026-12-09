package com.darkboyjyoti.opencode.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

data class HeroGreeting(
    val headline: String,
    val attribution: String? = null,
    val isQuote: Boolean = false,
)

/**
 * Dynamic, offline-first hero greeting & quote engine for the New Chat screen:
 *  - 50 curated, concise built-in lines (time-of-day aware + builder/dev/witty)
 *  - Privacy-safe automatic user name detection (Settings override -> USER.md -> Debian .gitconfig)
 *  - Optional background online quote fetch (DummyJSON free API, 24h local cache, <=72 char filter)
 *  - Zero UI thread blocking, zero token cost, no immediate repeats.
 */
object HeroGreetingManager {

    private const val PREFS_NAME = "opencode_hero_quotes_cache"
    private const val KEY_QUOTES_JSON = "cached_quotes_json"
    private const val KEY_LAST_FETCH_MS = "last_fetch_ms"
    private const val CACHE_TTL_MS = 24L * 60L * 60L * 1000L // 24 hours
    private const val QUOTE_API_URL = "https://dummyjson.com/quotes/random/10"
    private const val MIN_QUOTE_LEN = 16
    private const val MAX_QUOTE_LEN = 72
    private const val MAX_RECENT_HISTORY = 10

    private val isFetching = AtomicBoolean(false)
    private val recentHeadlines = ArrayDeque<String>()
    private val historyLock = Any()

    // ── 50 Curated Built-In Lines (20 General + 8 Morning + 7 Afternoon + 8 Evening + 7 Late-Night) ──

    private val generalLines = listOf(
        "What shall we build?",
        "Got a wild idea to ship?",
        "Let's turn a thought into code.",
        "What's on the workbench today?",
        "Ready to break and fix things?",
        "One prompt away from liftoff.",
        "Clean slate. Big plans.",
        "What problem are we cracking?",
        "Small steps, sharp software.",
        "Let's build something worth keeping.",
        "Code, debug, repeat — let's roll.",
        "What are we automating today?",
        "Your workspace is warmed up.",
        "Ideas are cheap. Let's prototype.",
        "Drop a thought, let's shape it.",
        "Ready for the next commit?",
        "Let's make something surprisingly good.",
        "Blank canvas. Full toolkit.",
        "What's the mission right now?",
        "Let's ship something clean.",
    )

    private val morningLines = listOf(
        "Fresh morning, clean slate.",
        "Coffee first, or code first?",
        "Good morning — what's first on the list?",
        "Early start, sharp focus.",
        "New day, zero bugs (for now).",
        "Morning momentum starts right here.",
        "What are we kicking off today?",
        "Warm coffee, fresh terminal.",
    )

    private val afternoonLines = listOf(
        "Afternoon sprint — what's next?",
        "Midday check-in: what are we shipping?",
        "Keep the flow going.",
        "Good afternoon — ready to dive in?",
        "Halfway through the day, plenty to build.",
        "Quick fix or deep dive?",
        "Let's knock out the next milestone.",
    )

    private val eveningLines = listOf(
        "Evening build session unlocked.",
        "Good evening — what's on your mind?",
        "Golden hour for clean refactors.",
        "Winding down or ramping up?",
        "Evening focus hits different.",
        "One more feature before calling it?",
        "Quiet evening, fast shipping.",
        "What's tonight's side quest?",
    )

    private val lateNightLines = listOf(
        "Midnight debugging club is open.",
        "Late-night shipping hits different.",
        "Still up? Let's build something cool.",
        "Night owl mode: activated.",
        "Quiet hours, peak focus.",
        "One last fix before sleep?",
        "The best ideas show up after midnight.",
    )

    // ── Personalized Name Templates (used automatically when a user name is detected) ──

    private val generalNameTemplates = listOf(
        "What's on the workbench, %s?",
        "Ready to build something cool, %s?",
        "What are we shipping today, %s?",
        "Your move, %s.",
        "Alright %s, what's the mission?",
        "Coffee first or code first, %s?",
        "Ready to break and fix things, %s?",
        "Big ideas today, %s?",
        "What's cooking, %s?",
        "Let's make something sharp, %s.",
    )

    private val morningNameTemplates = listOf(
        "Good morning, %s. What's first?",
        "Morning, %s — clean slate today.",
    )

    private val afternoonNameTemplates = listOf(
        "Afternoon, %s — what's next?",
        "Midday sprint, %s. Ready?",
    )

    private val eveningNameTemplates = listOf(
        "Evening, %s — what's on the workbench?",
        "Good evening, %s. Side quest time?",
    )

    private val lateNightNameTemplates = listOf(
        "Late-night shipping, %s?",
        "Still awake, %s? Let's build.",
    )

    private val nameStopWords = setOf(
        "a", "an", "the", "my", "me", "i", "im", "am", "is", "are", "was", "be",
        "not", "just", "very", "here", "there", "this", "that", "from", "with",
        "in", "on", "at", "to", "for", "of", "and", "or", "but", "user", "root",
        "admin", "opencode", "termux", "android", "developer", "engineer",
        "student", "builder", "coder", "programmer", "working", "building",
        "using", "trying", "looking", "based", "living",
    )

    private val userMdExplicitNameRegex = Regex(
        pattern = """(?im)^\s*[-*•]?\s*(?:full\s+|display\s+|preferred\s+)?(?:name|nickname|call\s+me)\s*[:=-]\s*([^\n,;(|]+)""",
    )

    private val userMdIntroNameRegex = Regex(
        pattern = """(?i)\b(?:my\s+name\s+is|call\s+me|i['’]?m|i\s+am)\s+([A-Za-z][A-Za-z0-9._'-]{1,22})\b""",
    )

    /**
     * Privacy-safe automatic user name detection (zero hardcoding, zero Android permissions):
     * 1. Explicit Settings Display Name override
     * 2. Auto-parsed from MemoryManager USER.md
     * 3. Silent fallback from Debian rootfs /root/.gitconfig [user] name
     */
    fun detectUserName(context: Context, settingsDisplayName: String = ""): String? {
        sanitizeName(settingsDisplayName)?.let { return it }

        val userProfile = MemoryManager.userProfile.value
        if (userProfile.isNotBlank()) {
            extractNameFromUserMd(userProfile)?.let { return it }
        }

        extractNameFromGitConfig(context)?.let { return it }
        return null
    }

    private fun extractNameFromUserMd(content: String): String? {
        userMdExplicitNameRegex.find(content)?.groupValues?.getOrNull(1)?.let { raw ->
            sanitizeName(raw)?.let { return it }
        }
        userMdIntroNameRegex.find(content)?.groupValues?.getOrNull(1)?.let { raw ->
            sanitizeName(raw)?.let { return it }
        }
        return null
    }

    private fun extractNameFromGitConfig(context: Context): String? {
        return runCatching {
            val gitConfig = File(context.filesDir, "debian-rootfs/root/.gitconfig")
            if (!gitConfig.isFile || !gitConfig.canRead()) return@runCatching null
            var inUserSection = false
            for (line in gitConfig.readLines()) {
                val trimmed = line.trim()
                if (trimmed.startsWith("[")) {
                    inUserSection = trimmed.equals("[user]", ignoreCase = true)
                } else if (inUserSection && trimmed.startsWith("name", ignoreCase = true)) {
                    val eqIdx = trimmed.indexOf('=')
                    if (eqIdx > 0) {
                        val candidate = trimmed.substring(eqIdx + 1)
                        val clean = sanitizeName(candidate)
                        if (clean != null) return@runCatching clean
                    }
                }
            }
            null
        }.getOrNull()
    }

    private fun sanitizeName(raw: String): String? {
        val cleaned = raw
            .replace(Regex("""[*_`"'<>#\[\]()]"""), " ")
            .trim()
        if (cleaned.isBlank()) return null
        val firstToken = cleaned.split(Regex("""\s+""")).firstOrNull()?.trim() ?: return null
        if (firstToken.length !in 2..18) return null
        if (!firstToken.any { it.isLetter() }) return null
        if (firstToken.lowercase() in nameStopWords) return null
        return firstToken.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }

    /**
     * Picks a fresh greeting instantaneously (0ms, safe on main thread).
     */
    fun pickGreeting(
        context: Context,
        settingsDisplayName: String = "",
        onlineQuotesEnabled: Boolean = true,
    ): HeroGreeting {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val detectedName = detectUserName(context, settingsDisplayName)
        val cachedQuotes = if (onlineQuotesEnabled) loadCachedQuotes(context) else emptyList()

        val candidates = mutableListOf<HeroGreeting>()

        // 1. Online cached quotes (~25-30% chance when available)
        if (cachedQuotes.isNotEmpty() && Random.nextInt(100) < 28) {
            val chosen = pickNonRepeating(cachedQuotes)
            if (chosen != null) return chosen
        }

        // 2. Personalized name lines (~45% chance when a user name is detected)
        if (detectedName != null && Random.nextInt(100) < 48) {
            val timeNamePool = when (hour) {
                in 5..11 -> morningNameTemplates
                in 12..16 -> afternoonNameTemplates
                in 17..21 -> eveningNameTemplates
                else -> lateNightNameTemplates
            }
            val personalized = (generalNameTemplates + timeNamePool + timeNamePool).map { tpl ->
                HeroGreeting(headline = tpl.replace("%s", detectedName))
            }
            pickNonRepeating(personalized)?.let { return it }
        }

        // 3. Curated 50 built-in lines (time-of-day weighted + general pool)
        val timePool = when (hour) {
            in 5..11 -> morningLines
            in 12..16 -> afternoonLines
            in 17..21 -> eveningLines
            else -> lateNightLines
        }
        // Weight time-of-day lines slightly higher so greetings feel alive
        (generalLines + timePool + timePool).forEach { line ->
            candidates.add(HeroGreeting(headline = line))
        }

        return pickNonRepeating(candidates) ?: HeroGreeting(headline = "What shall we build?")
    }

    private fun pickNonRepeating(pool: List<HeroGreeting>): HeroGreeting? {
        if (pool.isEmpty()) return null
        synchronized(historyLock) {
            val fresh = pool.filterNot { it.headline in recentHeadlines }
            val chosen = (if (fresh.isNotEmpty()) fresh else pool).random()
            recentHeadlines.addLast(chosen.headline)
            while (recentHeadlines.size > MAX_RECENT_HISTORY) {
                recentHeadlines.removeFirst()
            }
            return chosen
        }
    }

    private fun loadCachedQuotes(context: Context): List<HeroGreeting> {
        return runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_QUOTES_JSON, null) ?: return emptyList()
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val q = obj.optString("q").trim()
                    val a = obj.optString("a").trim().ifBlank { null }
                    if (q.length in MIN_QUOTE_LEN..MAX_QUOTE_LEN) {
                        add(HeroGreeting(headline = q, attribution = a, isQuote = true))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Background refresh of short online quotes from DummyJSON (free, no API key).
     * Refreshes at most once every 24h (unless force = true). Fails silently when offline.
     */
    suspend fun refreshOnlineQuotesIfNeeded(context: Context, force: Boolean = false) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastFetch = prefs.getLong(KEY_LAST_FETCH_MS, 0L)
        val hasCache = !prefs.getString(KEY_QUOTES_JSON, null).isNullOrBlank()
        if (!force && hasCache && (System.currentTimeMillis() - lastFetch) < CACHE_TTL_MS) {
            return
        }
        if (!isFetching.compareAndSet(false, true)) return
        try {
            withContext(Dispatchers.IO) {
                val conn = (URL(QUOTE_API_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 4500
                    readTimeout = 4500
                    setRequestProperty("Accept", "application/json")
                }
                try {
                    if (conn.responseCode !in 200..299) return@withContext
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val parsed = JSONArray(body)
                    val filtered = JSONArray()
                    for (i in 0 until parsed.length()) {
                        val item = parsed.optJSONObject(i) ?: continue
                        val quote = item.optString("quote").trim()
                        val author = item.optString("author").trim()
                        if (quote.length in MIN_QUOTE_LEN..MAX_QUOTE_LEN) {
                            filtered.put(
                                JSONObject().apply {
                                    put("q", quote)
                                    put("a", author)
                                },
                            )
                        }
                    }
                    if (filtered.length() > 0) {
                        prefs.edit()
                            .putString(KEY_QUOTES_JSON, filtered.toString())
                            .putLong(KEY_LAST_FETCH_MS, System.currentTimeMillis())
                            .apply()
                    }
                } finally {
                    conn.disconnect()
                }
            }
        } catch (_: Throwable) {
            // Offline or unreachable — silently fall back to local 50 lines
        } finally {
            isFetching.set(false)
        }
    }
}

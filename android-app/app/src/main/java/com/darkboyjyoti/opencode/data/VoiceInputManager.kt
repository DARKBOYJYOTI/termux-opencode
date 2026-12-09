package com.darkboyjyoti.opencode.data

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Multi-Provider Voice Input (Speech-to-Text) manager with Smart Fallback:
 * 1) Gemini Audio API (Google AI Studio — best for mixed Bengali/Banglish/Hindi/English/code)
 * 2) Groq Whisper API (fast Whisper models with automatic alternate model retry on HTTP 429)
 * 3) Android Built-in Google SpeechRecognizer (free, no key, offline-capable fallback)
 *
 * Records clean 16kHz mono 16-bit PCM WAV locally while holding the mic button so
 * cancelling (slide left) sends 0 bytes over the network, and a single WAV recording
 * seamlessly falls back between Gemini <-> Groq without re-recording.
 */
object VoiceInputManager {

    private const val PREFS_NAME = "opencode_voice_input"
    private const val KEY_PROVIDER = "stt_provider"
    private const val KEY_API_KEY = "groq_api_key"
    private const val KEY_MODEL = "groq_whisper_model"
    private const val KEY_GROQ_MODELS_CACHE = "groq_models_cache"
    private const val KEY_GEMINI_API_KEY = "gemini_api_key"
    private const val KEY_GEMINI_MODEL = "gemini_audio_model"
    private const val KEY_GEMINI_MODELS_CACHE = "gemini_models_cache"
    private const val KEY_LANG = "groq_whisper_lang"
    private const val KEY_ENDPOINT = "groq_whisper_endpoint"

    const val PROVIDER_GEMINI = "gemini"
    const val PROVIDER_GROQ = "groq"
    const val PROVIDER_ANDROID = "android"

    const val MODEL_TURBO = "whisper-large-v3-turbo"
    const val MODEL_LARGE = "whisper-large-v3"
    const val FALLBACK_GEMINI_MODEL = "gemini-3.8-flash"
    const val DEFAULT_ENDPOINT = "https://api.groq.com/openai/v1/audio/transcriptions"

    private const val SAMPLE_RATE = 16000
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    // Active provider
    private val _provider = MutableStateFlow(PROVIDER_GEMINI)
    val provider: StateFlow<String> = _provider.asStateFlow()

    // Groq state (models fetched live from API — no stale hardcoded dropdown list)
    private val _apiKey = MutableStateFlow("")
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    private val _model = MutableStateFlow("")
    val model: StateFlow<String> = _model.asStateFlow()

    private val _groqModels = MutableStateFlow<List<String>>(emptyList())
    val groqModels: StateFlow<List<String>> = _groqModels.asStateFlow()

    private val _isFetchingGroqModels = MutableStateFlow(false)
    val isFetchingGroqModels: StateFlow<Boolean> = _isFetchingGroqModels.asStateFlow()

    private val _groqFetchError = MutableStateFlow<String?>(null)
    val groqFetchError: StateFlow<String?> = _groqFetchError.asStateFlow()

    // Gemini state (models fetched live from API — no stale hardcoded dropdown list)
    private val _geminiApiKey = MutableStateFlow("")
    val geminiApiKey: StateFlow<String> = _geminiApiKey.asStateFlow()

    private val _geminiModel = MutableStateFlow("")
    val geminiModel: StateFlow<String> = _geminiModel.asStateFlow()

    private val _geminiModels = MutableStateFlow<List<String>>(emptyList())
    val geminiModels: StateFlow<List<String>> = _geminiModels.asStateFlow()

    private val _isFetchingGeminiModels = MutableStateFlow(false)
    val isFetchingGeminiModels: StateFlow<Boolean> = _isFetchingGeminiModels.asStateFlow()

    private val _geminiFetchError = MutableStateFlow<String?>(null)
    val geminiFetchError: StateFlow<String?> = _geminiFetchError.asStateFlow()

    // Shared STT settings
    private val _language = MutableStateFlow("")
    val language: StateFlow<String> = _language.asStateFlow()

    private val _endpoint = MutableStateFlow(DEFAULT_ENDPOINT)
    val endpoint: StateFlow<String> = _endpoint.asStateFlow()

    // Live recording state
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _isTranscribing = MutableStateFlow(false)
    val isTranscribing: StateFlow<Boolean> = _isTranscribing.asStateFlow()

    private val _recordingSeconds = MutableStateFlow(0)
    val recordingSeconds: StateFlow<Int> = _recordingSeconds.asStateFlow()

    @Volatile
    private var initialized = false
    private val recordingActive = AtomicBoolean(false)
    @Volatile
    private var audioRecord: AudioRecord? = null
    @Volatile
    private var recordJob: Job? = null
    @Volatile
    private var timerJob: Job? = null
    @Volatile
    private var currentFile: File? = null
    @Volatile
    private var recordStartMs = 0L

    sealed class TranscribeResult {
        data class Success(val text: String, val usedModel: String) : TranscribeResult()
        data class FallbackToAndroid(val reason: String) : TranscribeResult()
        data class Error(val message: String) : TranscribeResult()
    }

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _apiKey.value = p.getString(KEY_API_KEY, "").orEmpty()
            _model.value = p.getString(KEY_MODEL, "").orEmpty()
            _geminiApiKey.value = p.getString(KEY_GEMINI_API_KEY, "").orEmpty()
            _geminiModel.value = p.getString(KEY_GEMINI_MODEL, "").orEmpty()
            _language.value = p.getString(KEY_LANG, "").orEmpty()
            _endpoint.value = p.getString(KEY_ENDPOINT, DEFAULT_ENDPOINT)?.ifBlank { DEFAULT_ENDPOINT } ?: DEFAULT_ENDPOINT

            val cachedGroq = p.getString(KEY_GROQ_MODELS_CACHE, "").orEmpty()
                .split('\n').map { it.trim() }.filter { it.isNotBlank() }
            _groqModels.value = cachedGroq

            val cachedGemini = p.getString(KEY_GEMINI_MODELS_CACHE, "").orEmpty()
                .split('\n').map { it.trim() }.filter { it.isNotBlank() }
            _geminiModels.value = cachedGemini

            val defaultProv = when {
                _geminiApiKey.value.isNotBlank() -> PROVIDER_GEMINI
                _apiKey.value.isNotBlank() -> PROVIDER_GROQ
                else -> PROVIDER_GEMINI
            }
            _provider.value = p.getString(KEY_PROVIDER, defaultProv) ?: defaultProv
            initialized = true
        }
    }

    fun setProvider(context: Context, provider: String) {
        init(context)
        val clean = when (provider) {
            PROVIDER_GROQ -> PROVIDER_GROQ
            PROVIDER_ANDROID -> PROVIDER_ANDROID
            else -> PROVIDER_GEMINI
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_PROVIDER, clean).apply()
        _provider.value = clean
    }

    fun setApiKey(context: Context, key: String) {
        init(context)
        val clean = key.trim()
        val ed = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_API_KEY, clean)
        if (clean.isBlank()) {
            ed.remove(KEY_GROQ_MODELS_CACHE).remove(KEY_MODEL)
            _groqModels.value = emptyList()
            _model.value = ""
            _groqFetchError.value = null
        }
        ed.apply()
        _apiKey.value = clean
        if (clean.isNotBlank()) {
            fetchGroqModels(context, clean)
        }
    }

    fun setModel(context: Context, model: String) {
        init(context)
        val clean = model.trim()
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_MODEL, clean).apply()
        _model.value = clean
    }

    fun setGeminiApiKey(context: Context, key: String) {
        init(context)
        val clean = key.trim()
        val ed = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_GEMINI_API_KEY, clean)
        if (clean.isBlank()) {
            ed.remove(KEY_GEMINI_MODELS_CACHE).remove(KEY_GEMINI_MODEL)
            _geminiModels.value = emptyList()
            _geminiModel.value = ""
            _geminiFetchError.value = null
        }
        ed.apply()
        _geminiApiKey.value = clean
        if (clean.isNotBlank()) {
            fetchGeminiModels(context, clean)
        }
    }

    fun setGeminiModel(context: Context, model: String) {
        init(context)
        val clean = model.trim()
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_GEMINI_MODEL, clean).apply()
        _geminiModel.value = clean
    }

    fun setLanguage(context: Context, lang: String) {
        init(context)
        val clean = lang.trim().lowercase()
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_LANG, clean).apply()
        _language.value = clean
    }

    fun setEndpoint(context: Context, url: String) {
        init(context)
        val clean = url.trim().ifBlank { DEFAULT_ENDPOINT }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_ENDPOINT, clean).apply()
        _endpoint.value = clean
    }

    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun hasAnyCloudKey(context: Context): Boolean {
        init(context)
        return _geminiApiKey.value.isNotBlank() || _apiKey.value.isNotBlank()
    }

    /**
     * Returns true when WhatsApp-style hold-to-record WAV capture should be used
     * (i.e. not explicitly set to Android-only, online, and at least one API key is configured).
     */
    fun canUseHoldToRecordNow(context: Context): Boolean {
        init(context)
        if (_provider.value == PROVIDER_ANDROID) return false
        return isOnline(context) && hasAnyCloudKey(context)
    }

    // Backwards-compatible alias
    fun canUseGroqNow(context: Context): Boolean = canUseHoldToRecordNow(context)

    // ── Online Model Auto-Fetch (Gemini & Groq) ──────────────────────────────

    fun fetchGeminiModels(context: Context, keyOverride: String? = null) {
        init(context)
        val key = (keyOverride ?: _geminiApiKey.value).trim()
        if (key.isBlank()) {
            _geminiFetchError.value = "Enter Gemini API key first"
            return
        }
        val appCtx = context.applicationContext
        scope.launch {
            _isFetchingGeminiModels.value = true
            _geminiFetchError.value = null
            try {
                val url = "https://generativelanguage.googleapis.com/v1beta/models?key=$key&pageSize=100"
                val req = Request.Builder().url(url).get().build()
                http.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        _geminiFetchError.value = "HTTP ${resp.code} fetching Gemini models"
                        return@use
                    }
                    val root = json.parseToJsonElement(body).jsonObject
                    val arr = root["models"]?.jsonArray.orEmpty()
                    val fetched = arr.mapNotNull { el ->
                        val obj = el.jsonObject
                        val rawName = obj["name"]?.jsonPrimitive?.content.orEmpty()
                        val methods = obj["supportedGenerationMethods"]?.jsonArray
                            ?.mapNotNull { it.jsonPrimitive.content }
                            .orEmpty()
                        if (!methods.contains("generateContent")) return@mapNotNull null
                        val id = rawName.removePrefix("models/")
                        val lower = id.lowercase()
                        if (!lower.contains("gemini")) return@mapNotNull null
                        if (lower.contains("embedding") || lower.contains("aqa") || lower.contains("imagen") ||
                            lower.contains("veo") || lower.contains("robotics") || lower.contains("tts")
                        ) return@mapNotNull null
                        id
                    }.distinct().sortedWith(
                        compareByDescending<String> { it.contains("transcribe", ignoreCase = true) }
                            .thenByDescending { it.contains("flash", ignoreCase = true) }
                            .thenByDescending { it.contains("4-") || it.contains("3.8") || it.contains("3.5") || it.contains("3.") }
                            .thenBy { it }
                    )
                    if (fetched.isNotEmpty()) {
                        _geminiModels.value = fetched
                        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                            .edit().putString(KEY_GEMINI_MODELS_CACHE, fetched.joinToString("\n")).apply()
                        if (_geminiModel.value !in fetched) {
                            setGeminiModel(appCtx, fetched.first())
                        }
                    } else {
                        _geminiFetchError.value = "No generateContent Gemini models found"
                    }
                }
            } catch (e: Throwable) {
                _geminiFetchError.value = e.message?.take(60) ?: "Network error"
            } finally {
                _isFetchingGeminiModels.value = false
            }
        }
    }

    fun fetchGroqModels(context: Context, keyOverride: String? = null) {
        init(context)
        val key = (keyOverride ?: _apiKey.value).trim()
        if (key.isBlank()) {
            _groqFetchError.value = "Enter Groq API key first"
            return
        }
        val appCtx = context.applicationContext
        scope.launch {
            _isFetchingGroqModels.value = true
            _groqFetchError.value = null
            try {
                val base = _endpoint.value.trim().ifBlank { DEFAULT_ENDPOINT }
                val modelsUrl = if (base.contains("/audio/transcriptions")) {
                    base.substringBefore("/audio/transcriptions") + "/models"
                } else {
                    "https://api.groq.com/openai/v1/models"
                }
                val req = Request.Builder()
                    .url(modelsUrl)
                    .header("Authorization", "Bearer $key")
                    .get()
                    .build()
                http.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        _groqFetchError.value = "HTTP ${resp.code} fetching Groq models"
                        return@use
                    }
                    val root = json.parseToJsonElement(body).jsonObject
                    val arr = root["data"]?.jsonArray.orEmpty()
                    val allIds = arr.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.content?.trim() }
                        .filter { it.isNotBlank() }
                        .distinct()
                    val audioIds = allIds.filter {
                        val l = it.lowercase()
                        l.contains("whisper") || l.contains("stt") || l.contains("audio") || l.contains("transcrib")
                    }.sortedWith(
                        compareByDescending<String> { it == MODEL_TURBO }
                            .thenByDescending { it == MODEL_LARGE }
                            .thenBy { it }
                    )
                    val finalModels = audioIds.ifEmpty { allIds.sorted() }
                    if (finalModels.isNotEmpty()) {
                        _groqModels.value = finalModels
                        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                            .edit().putString(KEY_GROQ_MODELS_CACHE, finalModels.joinToString("\n")).apply()
                        if (_model.value !in finalModels) {
                            setModel(appCtx, finalModels.first())
                        }
                    } else {
                        _groqFetchError.value = "No Groq models returned"
                    }
                }
            } catch (e: Throwable) {
                _groqFetchError.value = e.message?.take(60) ?: "Network error"
            } finally {
                _isFetchingGroqModels.value = false
            }
        }
    }

    // ── Local 16kHz Mono PCM WAV Recording (Zero network until valid release) ─

    @SuppressLint("MissingPermission")
    fun startRecording(context: Context): Boolean {
        init(context)
        cancelRecording()
        val outFile = File(context.cacheDir, "voice_rec_${System.currentTimeMillis()}.wav")
        return runCatching {
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(4096)
            val ar = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2,
            )
            if (ar.state != AudioRecord.STATE_INITIALIZED) {
                ar.release()
                return false
            }

            audioRecord = ar
            currentFile = outFile
            recordStartMs = System.currentTimeMillis()
            recordingActive.set(true)
            _recordingSeconds.value = 0
            _isRecording.value = true

            ar.startRecording()

            recordJob = scope.launch {
                var totalPcmBytes = 0L
                val buf = ByteArray(minBuf)
                try {
                    FileOutputStream(outFile).use { fos ->
                        // Write placeholder 44-byte WAV header
                        fos.write(ByteArray(44))
                        while (recordingActive.get() && isActive) {
                            val n = ar.read(buf, 0, buf.size)
                            if (n > 0) {
                                fos.write(buf, 0, n)
                                totalPcmBytes += n
                            }
                        }
                    }
                    if (outFile.exists() && totalPcmBytes > 0L) {
                        writeWavHeader(outFile, totalPcmBytes, SAMPLE_RATE, 1, 16)
                    }
                } catch (_: Throwable) {
                    // Interrupted or cancelled
                }
            }

            timerJob = scope.launch {
                while (isActive && _isRecording.value) {
                    delay(400L)
                    _recordingSeconds.value = ((System.currentTimeMillis() - recordStartMs) / 1000L).toInt()
                }
            }
            true
        }.getOrElse {
            cancelRecording()
            false
        }
    }

    fun cancelRecording() {
        recordingActive.set(false)
        timerJob?.cancel()
        timerJob = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        recordJob?.cancel()
        recordJob = null
        runCatching { currentFile?.delete() }
        currentFile = null
        _isRecording.value = false
        _recordingSeconds.value = 0
    }

    suspend fun stopAndTranscribe(context: Context): TranscribeResult {
        init(context)
        recordingActive.set(false)
        timerJob?.cancel()
        timerJob = null
        val elapsedMs = System.currentTimeMillis() - recordStartMs
        val audioFile = currentFile
        val ar = audioRecord
        val writerJob = recordJob
        audioRecord = null
        recordJob = null
        currentFile = null
        _isRecording.value = false
        _recordingSeconds.value = 0

        runCatching { ar?.stop() }
        runCatching { ar?.release() }
        runCatching { writerJob?.join() }

        if (audioFile == null || !audioFile.exists() || audioFile.length() < 4096L || elapsedMs < 350L) {
            runCatching { audioFile?.delete() }
            return TranscribeResult.Error("Hold mic longer to record")
        }

        if (!isOnline(context)) {
            runCatching { audioFile.delete() }
            return TranscribeResult.FallbackToAndroid("Offline — switched to Android voice")
        }

        val gemKey = _geminiApiKey.value.trim()
        val grqKey = _apiKey.value.trim()
        if (gemKey.isBlank() && grqKey.isBlank()) {
            runCatching { audioFile.delete() }
            return TranscribeResult.FallbackToAndroid("No Gemini or Groq API key set")
        }

        _isTranscribing.value = true
        return try {
            withContext(Dispatchers.IO) {
                val lang = _language.value
                val order = if (_provider.value == PROVIDER_GROQ) {
                    listOf(PROVIDER_GROQ, PROVIDER_GEMINI)
                } else {
                    listOf(PROVIDER_GEMINI, PROVIDER_GROQ)
                }

                var lastErr = "Voice API unavailable"
                for (prov in order) {
                    when (prov) {
                        PROVIDER_GEMINI -> {
                            if (gemKey.isBlank()) continue
                            val gemModel = _geminiModel.value.ifBlank {
                                _geminiModels.value.firstOrNull() ?: FALLBACK_GEMINI_MODEL
                            }
                            val r = transcribeWithGemini(gemKey, gemModel, audioFile, lang)
                            if (r.code in 200..299 && r.text != null) {
                                return@withContext TranscribeResult.Success(r.text, "Gemini ($gemModel)")
                            }
                            lastErr = "Gemini ${r.error ?: "HTTP ${r.code}"}"
                        }
                        PROVIDER_GROQ -> {
                            if (grqKey.isBlank()) continue
                            val primary = _model.value.ifBlank { MODEL_TURBO }
                            val secondary = if (primary == MODEL_TURBO) MODEL_LARGE else MODEL_TURBO
                            val url = _endpoint.value.ifBlank { DEFAULT_ENDPOINT }
                            val first = uploadToWhisper(url, grqKey, audioFile, primary, lang)
                            if (first.code in 200..299 && first.text != null) {
                                return@withContext TranscribeResult.Success(first.text, "Groq ($primary)")
                            }
                            if (first.code == 429) {
                                val second = uploadToWhisper(url, grqKey, audioFile, secondary, lang)
                                if (second.code in 200..299 && second.text != null) {
                                    return@withContext TranscribeResult.Success(second.text, "Groq ($secondary)")
                                }
                                lastErr = "Groq rate limit (429)"
                            } else {
                                lastErr = "Groq ${first.error ?: "HTTP ${first.code}"}"
                            }
                        }
                    }
                }
                TranscribeResult.FallbackToAndroid("$lastErr — switched to Android voice")
            }
        } finally {
            _isTranscribing.value = false
            runCatching { audioFile.delete() }
        }
    }

    private data class SttHttpResp(val code: Int, val text: String?, val error: String?)

    private fun transcribeWithGemini(
        apiKey: String,
        modelName: String,
        wavFile: File,
        languageHint: String,
    ): SttHttpResp {
        return runCatching {
            val bytes = wavFile.readBytes()
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val langInstruction = when (languageHint.lowercase()) {
                "bn" -> "The speaker is speaking Bengali (or mixed Bengali + English/Banglish)."
                "hi" -> "The speaker is speaking Hindi (or mixed Hindi + English/Hinglish)."
                "en" -> "The speaker is speaking English."
                else -> "The speaker may speak Bengali, Banglish, Hindi, Hinglish, or English (often code-mixed)."
            }
            val prompt = "Transcribe the spoken audio verbatim. $langInstruction " +
                "Keep technical/coding words in English. Output ONLY the exact spoken transcript " +
                "with no quotes, markdown, labels, or commentary. If no speech is audible, output an empty string."

            val payload = buildJsonObject {
                put("contents", buildJsonArray {
                    add(buildJsonObject {
                        put("parts", buildJsonArray {
                            add(buildJsonObject { put("text", JsonPrimitive(prompt)) })
                            add(buildJsonObject {
                                put("inline_data", buildJsonObject {
                                    put("mime_type", JsonPrimitive("audio/wav"))
                                    put("data", JsonPrimitive(b64))
                                })
                            })
                        })
                    })
                })
                put("generationConfig", buildJsonObject {
                    put("temperature", JsonPrimitive(0.0))
                })
            }.toString()

            val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent?key=$apiKey"
            val req = Request.Builder()
                .url(url)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            http.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    val text = runCatching {
                        val root = json.parseToJsonElement(bodyStr).jsonObject
                        val candidates = root["candidates"]?.jsonArray
                        val firstCand = candidates?.firstOrNull()?.jsonObject
                        val parts = firstCand?.get("content")?.jsonObject?.get("parts")?.jsonArray
                        parts?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.content }
                            ?.joinToString(" ")
                            ?.trim()
                    }.getOrNull()
                    SttHttpResp(resp.code, text.orEmpty(), null)
                } else {
                    SttHttpResp(resp.code, null, "HTTP ${resp.code}")
                }
            }
        }.getOrElse { e ->
            SttHttpResp(0, null, e.message ?: "network error")
        }
    }

    private fun uploadToWhisper(
        url: String,
        apiKey: String,
        file: File,
        modelName: String,
        language: String,
    ): SttHttpResp {
        return runCatching {
            val mpBuilder = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", file.name, file.asRequestBody("audio/wav".toMediaType()))
                .addFormDataPart("model", modelName)
                .addFormDataPart("response_format", "json")
            if (language.isNotBlank()) {
                mpBuilder.addFormDataPart("language", language)
            }
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $apiKey")
                .post(mpBuilder.build())
                .build()
            http.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    val parsed = runCatching {
                        json.parseToJsonElement(bodyStr).jsonObject["text"]?.jsonPrimitive?.content?.trim()
                    }.getOrNull()
                    SttHttpResp(resp.code, parsed.orEmpty(), null)
                } else {
                    SttHttpResp(resp.code, null, "HTTP ${resp.code}")
                }
            }
        }.getOrElse { e ->
            SttHttpResp(0, null, e.message ?: "network error")
        }
    }

    private fun writeWavHeader(
        file: File,
        totalAudioLen: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
    ) {
        val totalDataLen = totalAudioLen + 36
        val byteRate = sampleRate * channels * bitsPerSample / 8L
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val header = ByteArray(44)

        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xff).toByte()
        header[5] = ((totalDataLen shr 8) and 0xff).toByte()
        header[6] = ((totalDataLen shr 16) and 0xff).toByte()
        header[7] = ((totalDataLen shr 24) and 0xff).toByte()
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16; header[17] = 0; header[18] = 0; header[19] = 0
        header[20] = 1; header[21] = 0 // PCM
        header[22] = channels.toByte(); header[23] = 0
        header[24] = (sampleRate and 0xff).toByte()
        header[25] = ((sampleRate shr 8) and 0xff).toByte()
        header[26] = ((sampleRate shr 16) and 0xff).toByte()
        header[27] = ((sampleRate shr 24) and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte()
        header[29] = ((byteRate shr 8) and 0xff).toByte()
        header[30] = ((byteRate shr 16) and 0xff).toByte()
        header[31] = ((byteRate shr 24) and 0xff).toByte()
        header[32] = (blockAlign.toInt() and 0xff).toByte()
        header[33] = ((blockAlign.toInt() shr 8) and 0xff).toByte()
        header[34] = bitsPerSample.toByte(); header[35] = 0
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (totalAudioLen and 0xff).toByte()
        header[41] = ((totalAudioLen shr 8) and 0xff).toByte()
        header[42] = ((totalAudioLen shr 16) and 0xff).toByte()
        header[43] = ((totalAudioLen shr 24) and 0xff).toByte()

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(header)
        }
    }
}

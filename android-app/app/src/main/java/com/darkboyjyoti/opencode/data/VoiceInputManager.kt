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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Gemini-only Voice Input (Speech-to-Text) + Gemini TTS Model/Voice manager:
 * 1) Gemini Audio API (Google AI Studio — best for mixed Bengali/Banglish/Hindi/English/code)
 * 2) Android Built-in Google SpeechRecognizer (free, no key, offline-capable fallback)
 *
 * Also auto-fetches live Gemini STT models, Gemini TTS models, and Gemini Voices from
 * Google's v1beta API using the same Gemini API key, with cancellable in-flight STT calls.
 */
object VoiceInputManager {

    private const val PREFS_NAME = "opencode_voice_input"
    private const val KEY_PROVIDER = "stt_provider"
    private const val KEY_GEMINI_API_KEY = "gemini_api_key"
    private const val KEY_GEMINI_MODEL = "gemini_audio_model"
    private const val KEY_GEMINI_MODELS_CACHE = "gemini_models_cache"
    private const val KEY_GEMINI_TTS_MODEL = "gemini_tts_model"
    private const val KEY_GEMINI_TTS_MODELS_CACHE = "gemini_tts_models_cache"
    private const val KEY_GEMINI_TTS_VOICE = "gemini_tts_voice"
    private const val KEY_LANG = "groq_whisper_lang"

    const val PROVIDER_GEMINI = "gemini"
    const val PROVIDER_ANDROID = "android"

    // Live Dec 2026 fallbacks (used only if user transcribes/speaks before fetching models)
    const val FALLBACK_GEMINI_MODEL = "gemini-3.5-flash-lite"
    const val FALLBACK_GEMINI_TTS_MODEL = "gemini-3.8-flash-lite-tts"
    const val DEFAULT_GEMINI_TTS_VOICE = "Sulafat"

    val PREBUILT_GEMINI_VOICES = listOf(
        "Sulafat" to "Warm",
        "Kore" to "Firm",
        "Aoede" to "Breezy",
        "Zephyr" to "Bright",
        "Puck" to "Upbeat",
        "Achird" to "Friendly",
        "Leda" to "Youthful",
        "Fenrir" to "Excitable",
        "Charon" to "Informative",
        "Enceladus" to "Breathy",
    )

    const val MAX_RECORDING_SECONDS = 120
    private const val SAMPLE_RATE = 16000
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    // Active STT provider (Gemini or Android)
    private val _provider = MutableStateFlow(PROVIDER_GEMINI)
    val provider: StateFlow<String> = _provider.asStateFlow()

    // Gemini API key & live-fetched STT + TTS models
    private val _geminiApiKey = MutableStateFlow("")
    val geminiApiKey: StateFlow<String> = _geminiApiKey.asStateFlow()

    private val _geminiModel = MutableStateFlow("")
    val geminiModel: StateFlow<String> = _geminiModel.asStateFlow()

    private val _geminiModels = MutableStateFlow<List<String>>(emptyList())
    val geminiModels: StateFlow<List<String>> = _geminiModels.asStateFlow()

    private val _geminiTtsModel = MutableStateFlow("")
    val geminiTtsModel: StateFlow<String> = _geminiTtsModel.asStateFlow()

    private val _geminiTtsModels = MutableStateFlow<List<String>>(emptyList())
    val geminiTtsModels: StateFlow<List<String>> = _geminiTtsModels.asStateFlow()

    private val _geminiTtsVoice = MutableStateFlow(DEFAULT_GEMINI_TTS_VOICE)
    val geminiTtsVoice: StateFlow<String> = _geminiTtsVoice.asStateFlow()

    private val _isFetchingGeminiModels = MutableStateFlow(false)
    val isFetchingGeminiModels: StateFlow<Boolean> = _isFetchingGeminiModels.asStateFlow()

    private val _geminiFetchError = MutableStateFlow<String?>(null)
    val geminiFetchError: StateFlow<String?> = _geminiFetchError.asStateFlow()

    // Shared STT language hint
    private val _language = MutableStateFlow("")
    val language: StateFlow<String> = _language.asStateFlow()

    // Live recording & transcription state
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _isTranscribing = MutableStateFlow(false)
    val isTranscribing: StateFlow<Boolean> = _isTranscribing.asStateFlow()

    private val _recordingSeconds = MutableStateFlow(0)
    val recordingSeconds: StateFlow<Int> = _recordingSeconds.asStateFlow()

    private val _maxDurationReached = MutableStateFlow(false)
    val maxDurationReached: StateFlow<Boolean> = _maxDurationReached.asStateFlow()

    fun consumeMaxDurationReached() {
        _maxDurationReached.value = false
    }

    @Volatile
    private var initialized = false
    @Volatile
    private var autoFetchedThisSession = false
    private val recordingActive = AtomicBoolean(false)
    private val transcribeInFlight = AtomicBoolean(false)
    private val transcribeCancelled = AtomicBoolean(false)
    @Volatile
    private var activeTranscribeCall: Call? = null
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
        data object Cancelled : TranscribeResult()
    }

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _geminiApiKey.value = p.getString(KEY_GEMINI_API_KEY, "").orEmpty()
            _geminiModel.value = p.getString(KEY_GEMINI_MODEL, "").orEmpty()
            _geminiTtsModel.value = p.getString(KEY_GEMINI_TTS_MODEL, "").orEmpty()
            _geminiTtsVoice.value = p.getString(KEY_GEMINI_TTS_VOICE, DEFAULT_GEMINI_TTS_VOICE)
                ?.ifBlank { DEFAULT_GEMINI_TTS_VOICE } ?: DEFAULT_GEMINI_TTS_VOICE
            _language.value = p.getString(KEY_LANG, "").orEmpty()

            _geminiModels.value = p.getString(KEY_GEMINI_MODELS_CACHE, "").orEmpty()
                .split('\n').map { it.trim() }.filter { it.isNotBlank() }

            _geminiTtsModels.value = p.getString(KEY_GEMINI_TTS_MODELS_CACHE, "").orEmpty()
                .split('\n').map { it.trim() }.filter { it.isNotBlank() }

            val storedProv = p.getString(KEY_PROVIDER, PROVIDER_GEMINI) ?: PROVIDER_GEMINI
            _provider.value = if (storedProv == PROVIDER_ANDROID) PROVIDER_ANDROID else PROVIDER_GEMINI
            initialized = true
        }
    }

    fun setProvider(context: Context, provider: String) {
        init(context)
        val clean = if (provider == PROVIDER_ANDROID) PROVIDER_ANDROID else PROVIDER_GEMINI
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_PROVIDER, clean).apply()
        _provider.value = clean
    }

    fun setGeminiApiKey(context: Context, key: String) {
        init(context)
        val clean = key.trim()
        val ed = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_GEMINI_API_KEY, clean)
        if (clean.isBlank()) {
            ed.remove(KEY_GEMINI_MODELS_CACHE)
                .remove(KEY_GEMINI_MODEL)
                .remove(KEY_GEMINI_TTS_MODELS_CACHE)
                .remove(KEY_GEMINI_TTS_MODEL)
            _geminiModels.value = emptyList()
            _geminiModel.value = ""
            _geminiTtsModels.value = emptyList()
            _geminiTtsModel.value = ""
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

    fun setGeminiTtsModel(context: Context, model: String) {
        init(context)
        val clean = model.trim()
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_GEMINI_TTS_MODEL, clean).apply()
        _geminiTtsModel.value = clean
    }

    fun setGeminiTtsVoice(context: Context, voice: String) {
        init(context)
        val clean = voice.trim().ifBlank { DEFAULT_GEMINI_TTS_VOICE }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_GEMINI_TTS_VOICE, clean).apply()
        _geminiTtsVoice.value = clean
    }

    fun setLanguage(context: Context, lang: String) {
        init(context)
        val clean = lang.trim().lowercase()
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_LANG, clean).apply()
        _language.value = clean
    }

    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun hasGeminiKey(context: Context): Boolean {
        init(context)
        return _geminiApiKey.value.isNotBlank()
    }

    /**
     * Returns true when WhatsApp-style hold-to-record WAV capture should be used
     * (Gemini selected, online, and Gemini API key configured).
     */
    fun canUseHoldToRecordNow(context: Context): Boolean {
        init(context)
        if (_provider.value == PROVIDER_ANDROID) return false
        return isOnline(context) && _geminiApiKey.value.isNotBlank()
    }

    // Backwards-compatible alias
    fun canUseGroqNow(context: Context): Boolean = canUseHoldToRecordNow(context)

    fun onAppResumed() {
        runCatching { http.connectionPool.evictAll() }
    }

    fun onAppBackgrounded() {
        if (_isRecording.value || _isTranscribing.value || transcribeInFlight.get()) {
            cancelTranscription()
        }
    }

    fun autoFetchIfNeeded(context: Context) {
        init(context)
        if (autoFetchedThisSession) return
        if (_geminiApiKey.value.isNotBlank() && (_geminiModels.value.isEmpty() || _geminiTtsModels.value.isEmpty())) {
            autoFetchedThisSession = true
            fetchGeminiModels(context)
        }
    }

    // ── Online Model Auto-Fetch (Gemini STT + Gemini TTS) ────────────────────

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
                val url = "https://generativelanguage.googleapis.com/v1beta/models?key=$key&pageSize=200"
                val req = Request.Builder().url(url).get().build()
                http.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        _geminiFetchError.value = "HTTP ${resp.code} fetching Gemini models"
                        return@use
                    }
                    val root = json.parseToJsonElement(body).jsonObject
                    val arr = root["models"]?.jsonArray.orEmpty()

                    val sttList = mutableListOf<String>()
                    val ttsList = mutableListOf<String>()

                    for (el in arr) {
                        val obj = el.jsonObject
                        val rawName = obj["name"]?.jsonPrimitive?.content.orEmpty()
                        val id = rawName.removePrefix("models/").trim()
                        val lower = id.lowercase()
                        if (!lower.contains("gemini")) continue

                        if (lower.contains("tts")) {
                            ttsList.add(id)
                            continue
                        }

                        val methods = obj["supportedGenerationMethods"]?.jsonArray
                            ?.mapNotNull { it.jsonPrimitive.content }
                            .orEmpty()
                        if (!methods.contains("generateContent")) continue
                        if (lower.contains("embedding") || lower.contains("aqa") || lower.contains("imagen") ||
                            lower.contains("veo") || lower.contains("robotics") || lower.contains("image") ||
                            lower.contains("nano-banana") || lower.contains("live")
                        ) continue
                        sttList.add(id)
                    }

                    // Sort STT models: gemini-3.5-flash-lite first (high free-tier quota & reliable inlineData WAV)
                    val sortedStt = sttList.distinct().sortedWith(
                        compareByDescending<String> { it.equals("gemini-3.5-flash-lite", ignoreCase = true) }
                            .thenByDescending { it.contains("flash-lite", ignoreCase = true) }
                            .thenByDescending { it.equals("gemini-3.8-flash", ignoreCase = true) }
                            .thenByDescending { it.contains("flash", ignoreCase = true) }
                            .thenByDescending { it.contains("transcribe", ignoreCase = true) }
                            .thenByDescending { it.contains("4-") || it.contains("3.8") || it.contains("3.6") || it.contains("3.5") || it.contains("3.") }
                            .thenBy { it }
                    )

                    // Sort TTS models: gemini-3.8-flash-lite-tts first, then gemini-3.8-flash-tts
                    val sortedTts = ttsList.distinct().sortedWith(
                        compareByDescending<String> { it.equals("gemini-3.8-flash-lite-tts", ignoreCase = true) }
                            .thenByDescending { it.equals("gemini-3.8-flash-tts", ignoreCase = true) }
                            .thenByDescending { it.contains("3.8", ignoreCase = true) }
                            .thenByDescending { it.contains("3.1", ignoreCase = true) }
                            .thenByDescending { it.contains("flash", ignoreCase = true) }
                            .thenBy { it }
                    )

                    val ed = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    if (sortedStt.isNotEmpty()) {
                        _geminiModels.value = sortedStt
                        ed.putString(KEY_GEMINI_MODELS_CACHE, sortedStt.joinToString("\n"))
                        if (_geminiModel.value !in sortedStt) {
                            _geminiModel.value = sortedStt.first()
                            ed.putString(KEY_GEMINI_MODEL, sortedStt.first())
                        }
                    }
                    if (sortedTts.isNotEmpty()) {
                        _geminiTtsModels.value = sortedTts
                        ed.putString(KEY_GEMINI_TTS_MODELS_CACHE, sortedTts.joinToString("\n"))
                        if (_geminiTtsModel.value !in sortedTts) {
                            _geminiTtsModel.value = sortedTts.first()
                            ed.putString(KEY_GEMINI_TTS_MODEL, sortedTts.first())
                        }
                    }
                    ed.apply()

                    if (sortedStt.isEmpty() && sortedTts.isEmpty()) {
                        _geminiFetchError.value = "No Gemini audio models found"
                    }
                }
            } catch (e: Throwable) {
                _geminiFetchError.value = e.message?.take(60) ?: "Network error"
            } finally {
                _isFetchingGeminiModels.value = false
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

            var ar = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2,
            )
            if (ar.state != AudioRecord.STATE_INITIALIZED) {
                ar.release()
                // Brief retry for AudioFlinger mic focus after app resume from background
                runCatching { Thread.sleep(120L) }
                ar = AudioRecord(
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
            }

            audioRecord = ar
            currentFile = outFile
            recordStartMs = System.currentTimeMillis()
            recordingActive.set(true)
            _maxDurationReached.value = false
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
                    delay(250L)
                    val elapsedSec = ((System.currentTimeMillis() - recordStartMs) / 1000L).toInt()
                    if (elapsedSec >= MAX_RECORDING_SECONDS) {
                        _recordingSeconds.value = MAX_RECORDING_SECONDS
                        recordingActive.set(false)
                        _maxDurationReached.value = true
                        break
                    } else {
                        _recordingSeconds.value = elapsedSec
                    }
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
        _maxDurationReached.value = false
    }

    /**
     * Immediately aborts any in-flight Gemini transcription HTTP call or active recording.
     */
    fun cancelTranscription() {
        transcribeCancelled.set(true)
        runCatching { activeTranscribeCall?.cancel() }
        activeTranscribeCall = null
        _isTranscribing.value = false
        cancelRecording()
    }

    suspend fun stopAndTranscribe(context: Context): TranscribeResult {
        init(context)
        if (!transcribeInFlight.compareAndSet(false, true)) {
            return TranscribeResult.Cancelled
        }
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
            transcribeInFlight.set(false)
            return TranscribeResult.Error("Hold mic longer to record")
        }

        if (!isOnline(context)) {
            runCatching { audioFile.delete() }
            transcribeInFlight.set(false)
            return TranscribeResult.FallbackToAndroid("Offline — switched to Android voice")
        }

        val gemKey = _geminiApiKey.value.trim()
        if (gemKey.isBlank()) {
            runCatching { audioFile.delete() }
            transcribeInFlight.set(false)
            return TranscribeResult.FallbackToAndroid("No Gemini API key set")
        }

        transcribeCancelled.set(false)
        _isTranscribing.value = true
        return try {
            withContext(Dispatchers.IO) {
                val lang = _language.value
                val gemModel = _geminiModel.value.ifBlank {
                    _geminiModels.value.firstOrNull() ?: FALLBACK_GEMINI_MODEL
                }
                var r = transcribeWithGemini(gemKey, gemModel, audioFile, lang)
                // If backgrounded socket died (code == 0 transport error) and not cancelled, evict pool & retry once
                if (r.code == 0 && !transcribeCancelled.get()) {
                    runCatching { http.connectionPool.evictAll() }
                    r = transcribeWithGemini(gemKey, gemModel, audioFile, lang)
                }
                if (transcribeCancelled.get()) {
                    return@withContext TranscribeResult.Cancelled
                }
                if (r.code in 200..299 && r.text != null) {
                    return@withContext TranscribeResult.Success(r.text, "Gemini ($gemModel)")
                }
                val errMsg = "Gemini ${r.error ?: "HTTP ${r.code}"}"
                TranscribeResult.FallbackToAndroid("$errMsg — switched to Android voice")
            }
        } finally {
            activeTranscribeCall = null
            _isTranscribing.value = false
            transcribeInFlight.set(false)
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
                else -> "The speaker may speak English, Bengali, Banglish, Hindi, or Hinglish (often code-mixed)."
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

            val call = http.newCall(req)
            activeTranscribeCall = call
            call.execute().use { resp ->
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

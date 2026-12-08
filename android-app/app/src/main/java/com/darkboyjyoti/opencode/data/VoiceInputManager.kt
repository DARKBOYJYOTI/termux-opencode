package com.darkboyjyoti.opencode.data

import android.content.Context
import android.media.MediaRecorder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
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
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Groq Whisper Speech-to-Text manager with Smart 3-Stage Fallback:
 * 1) Primary Groq Whisper model (whisper-large-v3-turbo or whisper-large-v3)
 * 2) Automatic alternate Groq model retry on HTTP 429 rate-limit
 * 3) Clean fallback signal to Android's built-in SpeechRecognizer when offline,
 *    no API key is set, or both Groq models fail/rate-limit.
 */
object VoiceInputManager {

    private const val PREFS_NAME = "opencode_voice_input"
    private const val KEY_API_KEY = "groq_api_key"
    private const val KEY_MODEL = "groq_whisper_model"
    private const val KEY_LANG = "groq_whisper_lang"
    private const val KEY_ENDPOINT = "groq_whisper_endpoint"

    const val MODEL_TURBO = "whisper-large-v3-turbo"
    const val MODEL_LARGE = "whisper-large-v3"
    const val DEFAULT_ENDPOINT = "https://api.groq.com/openai/v1/audio/transcriptions"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val _apiKey = MutableStateFlow("")
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    private val _model = MutableStateFlow(MODEL_TURBO)
    val model: StateFlow<String> = _model.asStateFlow()

    private val _language = MutableStateFlow("")
    val language: StateFlow<String> = _language.asStateFlow()

    private val _endpoint = MutableStateFlow(DEFAULT_ENDPOINT)
    val endpoint: StateFlow<String> = _endpoint.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _isTranscribing = MutableStateFlow(false)
    val isTranscribing: StateFlow<Boolean> = _isTranscribing.asStateFlow()

    private val _recordingSeconds = MutableStateFlow(0)
    val recordingSeconds: StateFlow<Int> = _recordingSeconds.asStateFlow()

    @Volatile
    private var initialized = false
    @Volatile
    private var recorder: MediaRecorder? = null
    @Volatile
    private var currentFile: File? = null
    @Volatile
    private var recordStartMs = 0L
    @Volatile
    private var timerJob: Job? = null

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
            _model.value = p.getString(KEY_MODEL, MODEL_TURBO) ?: MODEL_TURBO
            _language.value = p.getString(KEY_LANG, "").orEmpty()
            _endpoint.value = p.getString(KEY_ENDPOINT, DEFAULT_ENDPOINT)?.ifBlank { DEFAULT_ENDPOINT } ?: DEFAULT_ENDPOINT
            initialized = true
        }
    }

    fun setApiKey(context: Context, key: String) {
        init(context)
        val clean = key.trim()
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_API_KEY, clean).apply()
        _apiKey.value = clean
    }

    fun setModel(context: Context, model: String) {
        init(context)
        val clean = if (model == MODEL_LARGE) MODEL_LARGE else MODEL_TURBO
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_MODEL, clean).apply()
        _model.value = clean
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

    fun hasGroqKey(context: Context): Boolean {
        init(context)
        return _apiKey.value.isNotBlank()
    }

    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun canUseGroqNow(context: Context): Boolean {
        init(context)
        return _apiKey.value.isNotBlank() && isOnline(context)
    }

    fun startRecording(context: Context): Boolean {
        init(context)
        cancelRecording()
        val outFile = File(context.cacheDir, "groq_voice_${System.currentTimeMillis()}.m4a")
        return runCatching {
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context.applicationContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(16000)
            mr.setAudioChannels(1)
            mr.setAudioEncodingBitRate(32000)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()

            recorder = mr
            currentFile = outFile
            recordStartMs = System.currentTimeMillis()
            _recordingSeconds.value = 0
            _isRecording.value = true
            timerJob = scope.launch {
                while (isActive && _isRecording.value) {
                    delay(500L)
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
        timerJob?.cancel()
        timerJob = null
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        runCatching { currentFile?.delete() }
        currentFile = null
        _isRecording.value = false
        _recordingSeconds.value = 0
    }

    suspend fun stopAndTranscribe(context: Context): TranscribeResult {
        init(context)
        timerJob?.cancel()
        timerJob = null
        val elapsedMs = System.currentTimeMillis() - recordStartMs
        val audioFile = currentFile
        val mr = recorder
        recorder = null
        currentFile = null
        _isRecording.value = false
        _recordingSeconds.value = 0

        val stopOk = runCatching {
            mr?.stop()
            mr?.release()
            true
        }.getOrElse {
            runCatching { mr?.release() }
            false
        }

        if (!stopOk || audioFile == null || !audioFile.exists() || audioFile.length() < 512L || elapsedMs < 350L) {
            runCatching { audioFile?.delete() }
            return TranscribeResult.Error("Recording too short")
        }

        val key = _apiKey.value
        if (key.isBlank()) {
            runCatching { audioFile.delete() }
            return TranscribeResult.FallbackToAndroid("No Groq API key set")
        }
        if (!isOnline(context)) {
            runCatching { audioFile.delete() }
            return TranscribeResult.FallbackToAndroid("Offline — switched to Android voice")
        }

        _isTranscribing.value = true
        return try {
            withContext(Dispatchers.IO) {
                val primary = _model.value
                val secondary = if (primary == MODEL_TURBO) MODEL_LARGE else MODEL_TURBO
                val lang = _language.value
                val url = _endpoint.value

                val first = uploadToWhisper(url, key, audioFile, primary, lang)
                if (first.code in 200..299 && first.text != null) {
                    return@withContext TranscribeResult.Success(first.text, primary)
                }

                // Stage 2: Automatic alternate Groq Whisper model fallback on HTTP 429 rate-limit
                if (first.code == 429) {
                    val second = uploadToWhisper(url, key, audioFile, secondary, lang)
                    if (second.code in 200..299 && second.text != null) {
                        return@withContext TranscribeResult.Success(second.text, secondary)
                    }
                    return@withContext TranscribeResult.FallbackToAndroid("Groq rate limit reached — switched to Android voice")
                }

                if (first.code == 401 || first.code == 403) {
                    return@withContext TranscribeResult.FallbackToAndroid("Invalid Groq API key — switched to Android voice")
                }

                TranscribeResult.FallbackToAndroid("Groq unavailable (${first.error ?: "HTTP ${first.code}"}) — switched to Android voice")
            }
        } finally {
            _isTranscribing.value = false
            runCatching { audioFile.delete() }
        }
    }

    private data class WhisperHttpResp(val code: Int, val text: String?, val error: String?)

    private fun uploadToWhisper(
        url: String,
        apiKey: String,
        file: File,
        modelName: String,
        language: String,
    ): WhisperHttpResp {
        return runCatching {
            val mpBuilder = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", file.name, file.asRequestBody("audio/mp4".toMediaType()))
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
                    WhisperHttpResp(resp.code, parsed.orEmpty(), null)
                } else {
                    WhisperHttpResp(resp.code, null, "HTTP ${resp.code}")
                }
            }
        }.getOrElse { e ->
            WhisperHttpResp(0, null, e.message ?: "network error")
        }
    }
}

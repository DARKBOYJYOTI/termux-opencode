@file:OptIn(ExperimentalUnsignedTypes::class)

package com.darkboyjyoti.opencode.data

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Pure-Kotlin Microsoft Edge Neural TTS engine (Sec-MS-GEC v2, matching rany2/edge-tts >= 7.3.1)
 * with automatic script/language detection (Bengali, Hindi, English, Tamil, Telugu, Urdu, etc.)
 * and automatic fallback to Android's built-in offline TextToSpeech when offline or blocked.
 */
object EdgeTtsManager {
    private val json = Json { ignoreUnknownKeys = true }

    private const val PREFS_NAME = "opencode_tts_prefs"
    private const val KEY_ENGINE = "tts_engine"
    private const val KEY_VOICE = "tts_voice"
    private const val KEY_AUTO_SPEAK = "tts_auto_speak"

    const val ENGINE_GEMINI = "gemini"
    const val ENGINE_EDGE = "edge"
    const val ENGINE_ANDROID = "android"

    private const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
    private const val BASE_URL = "speech.platform.bing.com/consumer/speech/synthesize/readaloud"
    private const val CHROMIUM_FULL_VERSION = "143.0.3650.75"
    private const val CHROMIUM_MAJOR_VERSION = "143"
    private const val SEC_MS_GEC_VERSION = "2-$CHROMIUM_FULL_VERSION"
    private const val WIN_EPOCH = 11644473600L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val _speakingId = MutableStateFlow<String?>(null)
    val speakingId: StateFlow<String?> = _speakingId.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _engine = MutableStateFlow(ENGINE_EDGE)
    val engine: StateFlow<String> = _engine.asStateFlow()

    private val _preferredVoice = MutableStateFlow("")
    val preferredVoice: StateFlow<String> = _preferredVoice.asStateFlow()

    private val _autoSpeakEnabled = MutableStateFlow(false)
    val autoSpeakEnabled: StateFlow<Boolean> = _autoSpeakEnabled.asStateFlow()

    @Volatile
    private var initialized = false
    @Volatile
    private var clockSkewSec = 0L
    @Volatile
    private var activeJob: Job? = null
    @Volatile
    private var activeCall: okhttp3.Call? = null
    @Volatile
    private var mediaPlayer: MediaPlayer? = null
    @Volatile
    private var androidTts: TextToSpeech? = null

    data class VoicePreset(val id: String, val label: String)

    val QUICK_VOICE_PRESETS = listOf(
        VoicePreset("", "Auto"),
        VoicePreset("bn-IN-TanishaaNeural", "bn-IN ♀"),
        VoicePreset("bn-IN-BashkarNeural", "bn-IN ♂"),
        VoicePreset("hi-IN-SwaraNeural", "hi-IN ♀"),
        VoicePreset("en-IN-NeerjaNeural", "en-IN ♀"),
        VoicePreset("en-US-AriaNeural", "en-US ♀"),
    )

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _engine.value = prefs.getString(KEY_ENGINE, ENGINE_EDGE) ?: ENGINE_EDGE
            _preferredVoice.value = prefs.getString(KEY_VOICE, "").orEmpty()
            // Always start disabled on fresh app launch / new chat — user enables per chat
            _autoSpeakEnabled.value = false
            initialized = true
        }
    }

    fun setAutoSpeakEnabled(context: Context, enabled: Boolean) {
        init(context)
        _autoSpeakEnabled.value = enabled
        if (!enabled) stop()
    }

    fun resetAutoSpeakForNewChat() {
        _autoSpeakEnabled.value = false
        stop()
    }

    fun onAppResumed() {
        runCatching { http.connectionPool.evictAll() }
    }

    fun getEngine(context: Context): String {
        init(context)
        return _engine.value
    }

    fun setEngine(context: Context, engine: String) {
        init(context)
        val clean = when (engine) {
            ENGINE_GEMINI -> ENGINE_GEMINI
            ENGINE_ANDROID -> ENGINE_ANDROID
            else -> ENGINE_EDGE
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_ENGINE, clean).apply()
        _engine.value = clean
    }

    fun getPreferredVoice(context: Context): String {
        init(context)
        return _preferredVoice.value
    }

    fun setPreferredVoice(context: Context, voiceOrLocale: String) {
        init(context)
        val clean = voiceOrLocale.trim()
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_VOICE, clean).apply()
        _preferredVoice.value = clean
    }

    fun stop() {
        activeJob?.cancel()
        activeJob = null
        runCatching { activeCall?.cancel() }
        activeCall = null
        runCatching {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayer = null
        runCatching { androidTts?.stop() }
        _isLoading.value = false
        _speakingId.value = null
    }

    /**
     * Speaks a message without toggling off if it is already being spoken (safe for Auto-Voice).
     */
    fun speakMessageIfNotSpeaking(context: Context, messageId: String, rawMarkdown: String) {
        init(context)
        if (_speakingId.value == messageId) return
        toggleSpeakMessage(context, messageId, rawMarkdown)
    }

    /**
     * Toggles reading a chat message aloud (auto-detects language + local 21-emotion prosody + emojis).
     */
    fun toggleSpeakMessage(context: Context, messageId: String, rawMarkdown: String) {
        init(context)
        if (_speakingId.value == messageId) {
            stop()
            return
        }
        val segments = EmotionAnalyzer.analyzeTextToSegments(rawMarkdown)
        if (segments.isEmpty()) return
        stop()
        _speakingId.value = messageId
        _isLoading.value = true
        val appCtx = context.applicationContext
        activeJob = scope.launch {
            try {
                speakSegmentsBlocking(
                    context = appCtx,
                    segments = segments,
                    voiceOrLocaleOverride = "",
                    trackId = messageId,
                )
            } finally {
                if (_speakingId.value == messageId) {
                    _isLoading.value = false
                    _speakingId.value = null
                }
            }
        }
    }

    /**
     * Synchronous speak entry point used by both chat playback and Android Bridge (`android-tts`).
     * Supports automatic local emotion analysis OR explicit emotion/intensity overrides.
     */
    fun speakBlocking(
        context: Context,
        text: String,
        voiceOrLocaleOverride: String = "",
        rate: Float = 1.0f,
        pitch: Float = 1.0f,
        trackId: String? = null,
        emotion: String = "",
        intensity: Float? = null,
    ): Result<String> {
        init(context)
        val hasCustomRateOrPitch = (rate != 1.0f || pitch != 1.0f) && emotion.isBlank()
        if (hasCustomRateOrPitch) {
            val cleanText = cleanMarkdownForSpeech(text)
            if (cleanText.isBlank()) return Result.failure(IllegalArgumentException("Empty text"))
            val resolvedVoice = resolveVoice(cleanText, voiceOrLocaleOverride, _preferredVoice.value)
            val ratePct = ((rate - 1.0f) * 100f).toInt().coerceIn(-50, 100)
            val rateStr = if (ratePct >= 0) "+${ratePct}%" else "${ratePct}%"
            val pitchHz = ((pitch - 1.0f) * 50f).toInt().coerceIn(-50, 50)
            val pitchStr = if (pitchHz >= 0) "+${pitchHz}Hz" else "${pitchHz}Hz"
            if (_engine.value == ENGINE_EDGE) {
                var allOk = true
                for (chunk in splitIntoChunks(cleanText, 900)) {
                    if (trackId != null && _speakingId.value != trackId) return Result.success("Stopped")
                    val audio = synthesizeEdgeMp3(chunk, resolvedVoice, rateStr, pitchStr, "+0%")
                    if (audio != null && audio.isNotEmpty()) {
                        if (trackId != null) _isLoading.value = false
                        playMp3Blocking(context, audio, trackId)
                    } else {
                        allOk = false
                        break
                    }
                }
                if (allOk) return Result.success("Spoken via Microsoft Neural ($resolvedVoice)")
            }
            if (trackId != null) _isLoading.value = false
            return speakAndroidOfflineBlocking(context, cleanText, localeFromVoiceOrText(resolvedVoice, cleanText), rate, pitch, trackId)
        }

        val segments = EmotionAnalyzer.analyzeTextToSegments(
            rawMarkdown = text,
            emotionOverride = emotion,
            intensityOverride = intensity,
        )
        if (segments.isEmpty()) return Result.failure(IllegalArgumentException("Empty text"))
        return speakSegmentsBlocking(
            context = context,
            segments = segments,
            voiceOrLocaleOverride = voiceOrLocaleOverride,
            trackId = trackId,
        )
    }

    /**
     * Parses EmotionalTTS JSON (`{"text":...,"emotion":...}` or `{"segments":[...]}`) and speaks it.
     */
    fun speakJsonSegmentsBlocking(
        context: Context,
        jsonStr: String,
        voiceOrLocaleOverride: String = "",
        trackId: String? = null,
    ): Result<String> {
        init(context)
        val parsed = runCatching {
            val root = json.parseToJsonElement(jsonStr).jsonObject
            val segs = mutableListOf<EmotionAnalyzer.AnalyzedSegment>()
            val arr = root["segments"]?.jsonArray
            if (arr != null) {
                for (el in arr) {
                    val obj = el.jsonObject
                    val raw = obj["text"]?.jsonPrimitive?.content.orEmpty()
                    val clean = cleanMarkdownForSpeech(raw)
                    if (clean.isBlank()) continue
                    val emo = obj["emotion"]?.jsonPrimitive?.content?.trim()?.lowercase()?.ifBlank { "natural" } ?: "natural"
                    val inten = obj["intensity"]?.jsonPrimitive?.floatOrNull ?: EmotionAnalyzer.DEFAULT_INTENSITY
                    val pause = obj["pause_ms"]?.jsonPrimitive?.intOrNull ?: (EmotionAnalyzer.PAUSES[emo] ?: 220)
                    segs.add(EmotionAnalyzer.AnalyzedSegment(clean, emo, inten, pause.coerceIn(0, 1500)))
                }
            } else {
                val raw = root["text"]?.jsonPrimitive?.content.orEmpty()
                val clean = cleanMarkdownForSpeech(raw)
                if (clean.isNotBlank()) {
                    val emo = root["emotion"]?.jsonPrimitive?.content?.trim()?.lowercase()?.ifBlank { "natural" } ?: "natural"
                    val inten = root["intensity"]?.jsonPrimitive?.floatOrNull ?: EmotionAnalyzer.DEFAULT_INTENSITY
                    val pause = root["pause_ms"]?.jsonPrimitive?.intOrNull ?: (EmotionAnalyzer.PAUSES[emo] ?: 220)
                    segs.add(EmotionAnalyzer.AnalyzedSegment(clean, emo, inten, pause.coerceIn(0, 1500)))
                }
            }
            segs
        }.getOrElse { e ->
            return Result.failure(IllegalArgumentException("Invalid TTS JSON: ${e.message}"))
        }
        if (parsed.isEmpty()) return Result.failure(IllegalArgumentException("No speech segments in JSON"))
        return speakSegmentsBlocking(context, parsed, voiceOrLocaleOverride, trackId)
    }

    fun speakSegmentsBlocking(
        context: Context,
        segments: List<EmotionAnalyzer.AnalyzedSegment>,
        voiceOrLocaleOverride: String = "",
        trackId: String? = null,
    ): Result<String> {
        init(context)
        VoiceInputManager.init(context)
        if (segments.isEmpty()) return Result.failure(IllegalArgumentException("Empty segments"))
        val combinedText = segments.joinToString(" ") { it.text }
        val resolvedVoice = resolveVoice(combinedText, voiceOrLocaleOverride, _preferredVoice.value)

        // 1) Try Gemini TTS first when ENGINE_GEMINI is selected and a Gemini API key is configured
        //    Merge segments into ONE single request per reply so we never burn multiple Gemini RPM/RPD calls per message!
        val geminiKey = VoiceInputManager.geminiApiKey.value.trim()
        if (_engine.value == ENGINE_GEMINI && geminiKey.isNotBlank()) {
            val ttsModel = VoiceInputManager.geminiTtsModel.value.ifBlank {
                VoiceInputManager.geminiTtsModels.value.firstOrNull() ?: VoiceInputManager.FALLBACK_GEMINI_TTS_MODEL
            }
            val ttsVoice = VoiceInputManager.geminiTtsVoice.value.ifBlank { VoiceInputManager.DEFAULT_GEMINI_TTS_VOICE }
            val dominantEmotion = segments
                .groupingBy { it.emotion }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key ?: "natural"
            val singlePassChunks = splitIntoChunks(combinedText, maxLen = 3500)
            var geminiOk = true
            for (chunk in singlePassChunks) {
                if (trackId != null && _speakingId.value != trackId) return Result.success("Stopped")
                val wavBytes = synthesizeGeminiWav(
                    apiKey = geminiKey,
                    model = ttsModel,
                    voice = ttsVoice,
                    text = chunk,
                    emotion = dominantEmotion,
                )
                if (wavBytes != null && wavBytes.isNotEmpty()) {
                    if (trackId != null) _isLoading.value = false
                    playAudioBlocking(context, wavBytes, ".wav", trackId)
                } else {
                    geminiOk = false
                    break
                }
            }
            if (geminiOk) {
                return Result.success("Spoken via Gemini TTS ($ttsModel · $ttsVoice · $dominantEmotion)")
            }
        }

        // 2) Edge Neural TTS (primary when ENGINE_EDGE, or automatic fallback if Gemini TTS failed)
        if (_engine.value != ENGINE_ANDROID) {
            var allOk = true
            for ((idx, seg) in segments.withIndex()) {
                if (trackId != null && _speakingId.value != trackId) return Result.success("Stopped")
                val prosody = EmotionAnalyzer.getSettings(seg.emotion, seg.intensity, seg.pauseMs)
                val chunks = splitIntoChunks(seg.text, maxLen = 850)
                for (chunk in chunks) {
                    if (trackId != null && _speakingId.value != trackId) return Result.success("Stopped")
                    val audio = synthesizeEdgeMp3(
                        text = chunk,
                        voice = resolvedVoice,
                        rateStr = prosody.rateStr,
                        pitchStr = prosody.pitchStr,
                        volumeStr = prosody.volumeStr,
                    )
                    if (audio != null && audio.isNotEmpty()) {
                        if (trackId != null) _isLoading.value = false
                        playMp3Blocking(context, audio, trackId)
                    } else {
                        allOk = false
                        break
                    }
                }
                if (!allOk) break
                if (idx < segments.lastIndex && prosody.pauseMs > 0) {
                    if (trackId != null && _speakingId.value != trackId) return Result.success("Stopped")
                    runCatching { Thread.sleep(prosody.pauseMs.toLong()) }
                }
            }
            if (allOk) {
                val summary = segments.map { it.emotion }.distinct().joinToString(",")
                return Result.success("Spoken via Microsoft Neural ($resolvedVoice · $summary)")
            }
        }

        // 3) Automatic fallback to Android built-in offline TextToSpeech
        if (trackId != null) _isLoading.value = false
        val fallbackLocale = localeFromVoiceOrText(resolvedVoice, combinedText)
        return speakAndroidOfflineBlocking(context, combinedText, fallbackLocale, 1.0f, 1.0f, trackId)
    }

    private fun emotionToGeminiStyle(emotion: String): String = when (emotion.lowercase()) {
        "happy", "joyful", "cheerful" -> "cheerful, warm, and upbeat"
        "excited", "enthusiastic" -> "energetic, excited, and expressive"
        "sad", "melancholy" -> "soft, gentle, and slightly somber"
        "angry", "frustrated" -> "firm, intense, and emphatic"
        "anxious", "worried", "nervous" -> "urgent, concerned, and slightly tense"
        "calm", "relaxed", "soothing" -> "calm, steady, and soothing"
        "empathetic", "caring", "warm" -> "warm, empathetic, and comforting"
        "curious", "inquisitive" -> "curious, engaged, and conversational"
        "surprised", "amazed" -> "surprised, lively, and expressive"
        "whisper", "secretive" -> "soft, hushed, and intimate"
        "serious", "formal" -> "clear, composed, and professional"
        "playful", "humorous", "sarcastic" -> "playful, light-hearted, and witty"
        "confident", "proud" -> "confident, clear, and assured"
        else -> "natural, clear, and conversational"
    }

    private fun executeWithSocketRetry(req: Request): Response? {
        val firstCall = http.newCall(req)
        activeCall = firstCall
        return try {
            firstCall.execute()
        } catch (_: java.io.IOException) {
            if (firstCall.isCanceled()) return null
            // Transport error (e.g. stale socket after app minimize) — evict pool and retry once
            runCatching { http.connectionPool.evictAll() }
            val retryCall = http.newCall(req)
            activeCall = retryCall
            runCatching { retryCall.execute() }.getOrNull()
        } finally {
            if (activeCall === firstCall) activeCall = null
        }
    }

    private fun synthesizeGeminiWav(
        apiKey: String,
        model: String,
        voice: String,
        text: String,
        emotion: String,
    ): ByteArray? {
        val style = emotionToGeminiStyle(emotion)
        val lower = model.lowercase()
        val useInteractions = lower.contains("3.8") || lower.contains("4-") || !lower.contains("2.5") && !lower.contains("3.1")
        return runCatching {
            if (useInteractions) {
                val payload = buildJsonObject {
                    put("model", JsonPrimitive(model))
                    put("input", buildJsonArray {
                        add(buildJsonObject {
                            put("type", JsonPrimitive("user_input"))
                            put("content", buildJsonArray {
                                add(buildJsonObject {
                                    put("type", JsonPrimitive("text"))
                                    put("text", JsonPrimitive(text))
                                    put("annotations", buildJsonArray {
                                        add(buildJsonObject {
                                            put("type", JsonPrimitive("speech_metadata"))
                                            put("style", JsonPrimitive(style))
                                        })
                                    })
                                })
                            })
                        })
                    })
                    put("response_format", buildJsonObject {
                        put("type", JsonPrimitive("audio"))
                        put("mime_type", JsonPrimitive("audio/wav"))
                    })
                    put("generation_config", buildJsonObject {
                        put("speech_config", buildJsonArray {
                            add(buildJsonObject {
                                put("voice", JsonPrimitive(voice))
                            })
                        })
                    })
                }.toString()

                val req = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/interactions")
                    .header("x-goog-api-key", apiKey)
                    .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                executeWithSocketRetry(req)?.use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string().orEmpty()
                    val root = json.parseToJsonElement(body).jsonObject
                    // Search steps[].content[].data or outputs[].data
                    val b64 = root["steps"]?.jsonArray?.flatMap { step ->
                        step.jsonObject["content"]?.jsonArray.orEmpty()
                    }?.lastOrNull { it.jsonObject["data"] != null }
                        ?.jsonObject?.get("data")?.jsonPrimitive?.content
                        ?: root["outputs"]?.jsonArray
                            ?.lastOrNull { it.jsonObject["data"] != null }
                            ?.jsonObject?.get("data")?.jsonPrimitive?.content
                        ?: return@use null
                    Base64.decode(b64, Base64.DEFAULT)
                }
            } else {
                // Legacy Gemini 2.5 / 3.1 TTS via v1beta :generateContent
                val payload = buildJsonObject {
                    put("contents", buildJsonArray {
                        add(buildJsonObject {
                            put("parts", buildJsonArray {
                                add(buildJsonObject { put("text", JsonPrimitive("Speak in a $style tone: $text")) })
                            })
                        })
                    })
                    put("generationConfig", buildJsonObject {
                        put("responseModalities", buildJsonArray { add(JsonPrimitive("AUDIO")) })
                        put("speechConfig", buildJsonObject {
                            put("voiceConfig", buildJsonObject {
                                put("prebuiltVoiceConfig", buildJsonObject {
                                    put("voiceName", JsonPrimitive(voice))
                                })
                            })
                        })
                    })
                }.toString()

                val req = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
                    .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                executeWithSocketRetry(req)?.use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string().orEmpty()
                    val root = json.parseToJsonElement(body).jsonObject
                    val inlineObj = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("content")?.jsonObject?.get("parts")?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("inlineData")?.jsonObject
                        ?: return@use null
                    val b64 = inlineObj["data"]?.jsonPrimitive?.content ?: return@use null
                    val mime = inlineObj["mimeType"]?.jsonPrimitive?.content.orEmpty().lowercase()
                    val raw = Base64.decode(b64, Base64.DEFAULT)
                    if (mime.contains("wav")) raw else wrapPcmAsWav(raw, 24000, 1, 16)
                }
            }
        }.getOrNull()
    }

    private fun wrapPcmAsWav(pcm: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val totalAudioLen = pcm.size.toLong()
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
        header[16] = 16; header[20] = 1
        header[22] = channels.toByte()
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
        header[34] = bitsPerSample.toByte()
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (totalAudioLen and 0xff).toByte()
        header[41] = ((totalAudioLen shr 8) and 0xff).toByte()
        header[42] = ((totalAudioLen shr 16) and 0xff).toByte()
        header[43] = ((totalAudioLen shr 24) and 0xff).toByte()
        return header + pcm
    }

    fun fetchVoicesList(filter: String = ""): Result<String> {
        return runCatching {
            val gec = generateSecMsGecV2()
            val url = "https://$BASE_URL/voices/list?trustedclienttoken=$TRUSTED_CLIENT_TOKEN" +
                "&Sec-MS-GEC=$gec&Sec-MS-GEC-Version=$SEC_MS_GEC_VERSION"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", edgeUserAgent())
                .header("Accept", "*/*")
                .header("Cookie", "muid=${generateMuid()};")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                val q = filter.trim().lowercase()
                val regex = Regex(""""ShortName"\s*:\s*"([^"]+)"[^}]*"Gender"\s*:\s*"([^"]+)"""")
                val matches = regex.findAll(body)
                    .map { "${it.groupValues[1]}\t(${it.groupValues[2]})" }
                    .filter { q.isBlank() || it.lowercase().contains(q) }
                    .take(60)
                    .toList()
                if (matches.isEmpty()) "(no matching voices)" else matches.joinToString("\n")
            }
        }
    }

    fun cleanMarkdownForSpeech(raw: String): String {
        var s = raw
        // Strip fenced code blocks
        s = s.replace(Regex("```[\\s\\S]*?```"), " ")
        // Strip inline code backticks but keep content
        s = s.replace(Regex("`([^`]+)`"), "$1")
        // Replace markdown links [label](url) -> label
        s = s.replace(Regex("\\[([^\\]]+)\\]\\([^)]+\\)"), "$1")
        // Remove bare URLs
        s = s.replace(Regex("https?://\\S+"), " ")
        // Remove markdown symbols (#, *, _, ~, >)
        s = s.replace(Regex("(?m)^\\s{0,3}#{1,6}\\s+"), "")
        s = s.replace(Regex("[*_~>`]+"), "")
        // Strip emojis & collapse whitespace
        return EmotionAnalyzer.stripEmojisAndWhitespace(s)
    }

    fun detectVoiceFromScript(text: String): String {
        var bengali = 0
        var devanagari = 0
        var tamil = 0
        var telugu = 0
        var gujarati = 0
        var kannada = 0
        var malayalam = 0
        var arabic = 0
        var cjk = 0
        var japanese = 0
        var korean = 0
        for (ch in text) {
            when (ch.code) {
                in 0x0980..0x09FF -> bengali++
                in 0x0900..0x097F -> devanagari++
                in 0x0B80..0x0BFF -> tamil++
                in 0x0C00..0x0C7F -> telugu++
                in 0x0A80..0x0AFF -> gujarati++
                in 0x0C80..0x0CFF -> kannada++
                in 0x0D00..0x0D7F -> malayalam++
                in 0x0600..0x06FF -> arabic++
                in 0x3040..0x30FF -> japanese++
                in 0xAC00..0xD7AF -> korean++
                in 0x4E00..0x9FFF -> cjk++
            }
        }
        val counts = listOf(
            bengali to "bn-IN-TanishaaNeural",
            devanagari to "hi-IN-SwaraNeural",
            tamil to "ta-IN-PallaviNeural",
            telugu to "te-IN-ShrutiNeural",
            gujarati to "gu-IN-DhwaniNeural",
            kannada to "kn-IN-SapnaNeural",
            malayalam to "ml-IN-SobhanaNeural",
            arabic to "ur-IN-GulNeural",
            japanese to "ja-JP-NanamiNeural",
            korean to "ko-KR-SunHiNeural",
            cjk to "zh-CN-XiaoxiaoNeural",
        )
        val top = counts.maxByOrNull { it.first }
        return if (top != null && top.first >= 2) top.second else "en-IN-NeerjaNeural"
    }

    private fun resolveVoice(text: String, overrideSpec: String, savedPref: String): String {
        val spec = overrideSpec.trim().ifBlank { savedPref.trim() }
        if (spec.isBlank() || spec.equals("auto", ignoreCase = true)) {
            return detectVoiceFromScript(text)
        }
        if (spec.endsWith("Neural", ignoreCase = true)) return spec
        // Map BCP-47 locale tag to best Microsoft Neural voice
        return when (spec.lowercase()) {
            "bn", "bn-in" -> "bn-IN-TanishaaNeural"
            "bn-bd" -> "bn-BD-NabanitaNeural"
            "hi", "hi-in" -> "hi-IN-SwaraNeural"
            "en", "en-in" -> "en-IN-NeerjaNeural"
            "en-us" -> "en-US-AriaNeural"
            "en-gb" -> "en-GB-SoniaNeural"
            "ta", "ta-in" -> "ta-IN-PallaviNeural"
            "te", "te-in" -> "te-IN-ShrutiNeural"
            "gu", "gu-in" -> "gu-IN-DhwaniNeural"
            "kn", "kn-in" -> "kn-IN-SapnaNeural"
            "ml", "ml-in" -> "ml-IN-SobhanaNeural"
            "mr", "mr-in" -> "mr-IN-AarohiNeural"
            "ur", "ur-in" -> "ur-IN-GulNeural"
            "ja", "ja-jp" -> "ja-JP-NanamiNeural"
            "ko", "ko-kr" -> "ko-KR-SunHiNeural"
            "zh", "zh-cn" -> "zh-CN-XiaoxiaoNeural"
            "fr", "fr-fr" -> "fr-FR-DeniseNeural"
            "es", "es-es" -> "es-ES-ElviraNeural"
            "de", "de-de" -> "de-DE-KatjaNeural"
            else -> detectVoiceFromScript(text)
        }
    }

    private fun localeFromVoiceOrText(voiceName: String, text: String): Locale {
        val parts = voiceName.split('-')
        if (parts.size >= 2) {
            return Locale.forLanguageTag("${parts[0]}-${parts[1]}")
        }
        val detected = detectVoiceFromScript(text).split('-')
        return if (detected.size >= 2) Locale.forLanguageTag("${detected[0]}-${detected[1]}") else Locale.getDefault()
    }

    private fun splitIntoChunks(text: String, maxLen: Int): List<String> {
        if (text.length <= maxLen) return listOf(text)
        val out = mutableListOf<String>()
        var remaining = text
        while (remaining.length > maxLen) {
            var cut = remaining.lastIndexOfAny(charArrayOf('.', '?', '!', '।', '\n'), maxLen)
            if (cut < maxLen / 3) cut = remaining.lastIndexOf(' ', maxLen)
            if (cut <= 0) cut = maxLen
            out.add(remaining.substring(0, cut + 1).trim())
            remaining = remaining.substring(cut + 1).trim()
        }
        if (remaining.isNotBlank()) out.add(remaining)
        return out
    }

    private fun synthesizeEdgeMp3(
        text: String,
        voice: String,
        rateStr: String,
        pitchStr: String,
        volumeStr: String,
    ): ByteArray? {
        repeat(2) { attempt ->
            val result = synthesizeEdgeMp3Once(text, voice, rateStr, pitchStr, volumeStr)
            if (result != null) return result
            if (attempt == 0) {
                // Retry once in case clockSkewSec was just adjusted from a 403 Date header
                runCatching { Thread.sleep(150L) }
            }
        }
        return null
    }

    private fun synthesizeEdgeMp3Once(
        text: String,
        voice: String,
        rateStr: String,
        pitchStr: String,
        volumeStr: String,
    ): ByteArray? {
        val connId = UUID.randomUUID().toString().replace("-", "")
        val gec = generateSecMsGecV2()
        val url = "wss://$BASE_URL/edge/v1?TrustedClientToken=$TRUSTED_CLIENT_TOKEN" +
            "&Sec-MS-GEC=$gec&Sec-MS-GEC-Version=$SEC_MS_GEC_VERSION&ConnectionId=$connId"

        val req = Request.Builder()
            .url(url)
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
            .header("User-Agent", edgeUserAgent())
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Cookie", "muid=${generateMuid()};")
            .build()

        val audioOut = ByteArrayOutputStream()
        val latch = CountDownLatch(1)
        val failed = AtomicReference(false)

        val escapedText = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

        val dateStr = rfcDateNow()
        val configMsg = "X-Timestamp:$dateStr\r\n" +
            "Content-Type:application/json; charset=utf-8\r\n" +
            "Path:speech.config\r\n\r\n" +
            """{"context":{"synthesis":{"audio":{"metadataoptions":{"sentenceBoundaryEnabled":"false","wordBoundaryEnabled":"false"},"outputFormat":"audio-24khz-48kbitrate-mono-mp3"}}}}""" +
            "\r\n"

        val ssml = "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='en-US'>" +
            "<voice name='$voice'><prosody pitch='$pitchStr' rate='$rateStr' volume='$volumeStr'>$escapedText</prosody></voice></speak>"

        val ssmlMsg = "X-RequestId:$connId\r\n" +
            "Content-Type:application/ssml+xml\r\n" +
            "X-Timestamp:${dateStr}Z\r\n" +
            "Path:ssml\r\n\r\n" +
            ssml

        val ws = http.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    webSocket.send(configMsg)
                    webSocket.send(ssmlMsg)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (text.contains("Path:turn.end")) {
                        webSocket.close(1000, "done")
                        latch.countDown()
                    }
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    val arr = bytes.toByteArray()
                    if (arr.size > 2) {
                        val headerLen = ((arr[0].toInt() and 0xFF) shl 8) or (arr[1].toInt() and 0xFF)
                        val dataStart = 2 + headerLen
                        if (dataStart < arr.size) {
                            val headerStr = String(arr, 2, headerLen, Charsets.UTF_8)
                            if (headerStr.contains("Path:audio")) {
                                audioOut.write(arr, dataStart, arr.size - dataStart)
                            }
                        }
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    // Adjust clock skew if Microsoft returned 403 with a Date header
                    response?.header("Date")?.let { adjustClockSkew(it) }
                    failed.set(true)
                    latch.countDown()
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    latch.countDown()
                }
            }
        )

        val finished = latch.await(22, TimeUnit.SECONDS)
        if (!finished) {
            ws.cancel()
            return null
        }
        val bytes = audioOut.toByteArray()
        return if (!failed.get() && bytes.isNotEmpty()) bytes else null
    }

    private fun playMp3Blocking(context: Context, mp3Bytes: ByteArray, trackId: String?) {
        playAudioBlocking(context, mp3Bytes, ".mp3", trackId)
    }

    private fun playAudioBlocking(context: Context, audioBytes: ByteArray, extension: String, trackId: String?) {
        val tempFile = File(context.cacheDir, "tts_audio_${System.currentTimeMillis()}$extension")
        try {
            FileOutputStream(tempFile).use { it.write(audioBytes) }
            val latch = CountDownLatch(1)
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(tempFile.absolutePath)
                setOnCompletionListener { latch.countDown() }
                setOnErrorListener { _, _, _ ->
                    latch.countDown()
                    true
                }
                prepare()
            }
            if (trackId != null && _speakingId.value != trackId) {
                mp.release()
                return
            }
            mediaPlayer = mp
            mp.start()
            latch.await(180, TimeUnit.SECONDS)
        } catch (_: Throwable) {
            // ignore playback interruption
        } finally {
            runCatching { mediaPlayer?.release() }
            mediaPlayer = null
            runCatching { tempFile.delete() }
        }
    }

    private fun speakAndroidOfflineBlocking(
        context: Context,
        text: String,
        locale: Locale,
        rate: Float,
        pitch: Float,
        trackId: String?,
    ): Result<String> {
        val engine = ensureAndroidTts(context)
            ?: return Result.failure(IllegalStateException("Android TTS engine unavailable"))
        val latch = CountDownLatch(1)
        val uttId = "opencode_offline_${System.currentTimeMillis()}"
        Handler(Looper.getMainLooper()).post {
            runCatching {
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        if (utteranceId == uttId) latch.countDown()
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (utteranceId == uttId) latch.countDown()
                    }
                })
                val res = engine.setLanguage(locale)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale.getDefault())
                }
                engine.setSpeechRate(rate)
                engine.setPitch(pitch)
                if (trackId == null || _speakingId.value == trackId) {
                    engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, uttId)
                } else {
                    latch.countDown()
                }
            }.onFailure { latch.countDown() }
        }
        latch.await(120, TimeUnit.SECONDS)
        return Result.success("Spoken via Android offline TTS (${locale.toLanguageTag()})")
    }

    private fun ensureAndroidTts(context: Context): TextToSpeech? {
        androidTts?.let { return it }
        val latch = CountDownLatch(1)
        val created = AtomicReference<TextToSpeech?>(null)
        Handler(Looper.getMainLooper()).post {
            var engine: TextToSpeech? = null
            engine = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    androidTts = engine
                    created.set(engine)
                }
                latch.countDown()
            }
        }
        latch.await(4, TimeUnit.SECONDS)
        return created.get() ?: androidTts
    }

    private fun edgeUserAgent(): String =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$CHROMIUM_MAJOR_VERSION.0.0.0 Safari/537.36 Edg/$CHROMIUM_MAJOR_VERSION.0.0.0"

    private fun rfcDateNow(): String {
        val sdf = SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(System.currentTimeMillis() + clockSkewSec * 1000L))
    }

    private fun adjustClockSkew(dateHeader: String) {
        runCatching {
            val sdf = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US)
            val serverMs = sdf.parse(dateHeader)?.time ?: return
            val nowMs = System.currentTimeMillis() + clockSkewSec * 1000L
            clockSkewSec += (serverMs - nowMs) / 1000L
        }
    }

    private fun generateMuid(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02X".format(it) }
    }

    // ── Exact rany2/edge-tts Sec-MS-GEC v2 (CS64 + Custom SHA256) ─────────────

    private val SHA256_INITIAL = uintArrayOf(
        0x6A09E667u, 0xBB67AE85u, 0x3C6EF372u, 0xA54FF53Au,
        0x510E527Fu, 0x9B05688Cu, 0x1F83D9ABu, 0x5BE0CD19u,
    )
    private val SHA256_STATE = uintArrayOf(
        0xFD9FBEA2u, 0x91243CE7u, 0xBE499094u, 0xCD2E1E0Au,
        0x6C006F49u, 0x04BD35ABu, 0xFEB0A7E4u, 0x03EFFBD2u,
    )
    private val SHA256_SCHEDULE = uintArrayOf(
        0xEB24BF9Eu, 0x1558691Fu, 0xA0C09EE2u, 0x0CFA32BAu,
        0xA622EE8Cu, 0xD1DD9491u, 0xC0DD25A0u, 0xF9E70AB6u,
        0xF0C31573u, 0x7058CE4Eu, 0x7188E606u, 0x00E5AB33u,
        0xD258B060u, 0x72766564u,
    )
    private val SHA256_K = uintArrayOf(
        0x428A2F98u, 0x71374491u, 0xB5C0FBCFu, 0xE9B5DBA5u, 0x3956C25Bu, 0x59F111F1u, 0x923F82A4u, 0xAB1C5ED5u,
        0xD807AA98u, 0x12835B01u, 0x243185BEu, 0x550C7DC3u, 0x72BE5D74u, 0x80DEB1FEu, 0x9BDC06A7u, 0xC19BF174u,
        0xE49B69C1u, 0xEFBE4786u, 0x0FC19DC6u, 0x240CA1CCu, 0x2DE92C6Fu, 0x4A7484AAu, 0x5CB0A9DCu, 0x76F988DAu,
        0x983E5152u, 0xA831C66Du, 0xB00327C8u, 0xBF597FC7u, 0xC6E00BF3u, 0xD5A79147u, 0x06CA6351u, 0x14292967u,
        0x27B70A85u, 0x2E1B2138u, 0x4D2C6DFCu, 0x53380D13u, 0x650A7354u, 0x766A0ABBu, 0x81C2C92Eu, 0x92722C85u,
        0xA2BFE8A1u, 0xA81A664Bu, 0xC24B8B70u, 0xC76C51A3u, 0xD192E819u, 0xD6990624u, 0xF40E3585u, 0x106AA070u,
        0x19A4C116u, 0x1E376C08u, 0x2748774Cu, 0x34B0BCB5u, 0x391C0CB3u, 0x4ED8AA4Au, 0x5B9CCA4Fu, 0x682E6FF3u,
        0x748F82EEu, 0x78A5636Fu, 0x84C87814u, 0x8CC70208u, 0x90BEFFFAu, 0xA4506CEBu, 0xBEF9A3F7u, 0xC67178F2u,
    )
    private const val SHA256_ADJUSTMENT = 0xC9DC06A7u
    private val SHA256_BLOCK_K = UIntArray(64) { i -> if (i == 14) SHA256_ADJUSTMENT else SHA256_K[i] }
    private const val SHA256_SIGMA0_ADJ = 0x059C0B80u
    private const val SHA256_SIGMA1_ADJ = 0x000B92C0u

    private val CS64_COEFF = arrayOf(
        0xE82E91B1u to 0xB32700D0u, 0x44DE24C6u to 0x88DFF51Du,
        0x3BEB65BCu to 0x29514038u, 0xC89C5933u to 0xB328CBDFu,
        0x8D1EC211u to 0xD405B4D5u, 0x314EF5D5u to 0x26E55F3Cu,
        0xE92491B1u to 0x607801C6u, 0xF0A5B9D5u to 0x82B2C1FBu,
        0x06064CF3u to 0xFA51A3DAu, 0xDA79FA60u to 0x207CC464u,
        0xBED20560u to 0x3C3C74F3u, 0x89F9C9F8u to 0xD2D14B61u,
        0x35FA38C6u to 0xBB04A2C1u, 0xCB49E3C6u to 0xC5626167u,
    )
    private const val CS64_FACTOR = 0x82893933u
    private const val CS64_ADJ0 = 0xF2F90B1Au
    private const val CS64_ADJ1 = 0x0B1A0000u

    private fun rotr(x: UInt, n: Int): UInt = (x shr n) or (x shl (32 - n))
    private fun rol16(x: UInt): UInt = (x shl 16) or (x shr 16)
    private fun sigma0(x: UInt): UInt = rotr(x, 7) xor rotr(x, 18) xor (x shr 3)
    private fun sigma1(x: UInt): UInt = rotr(x, 17) xor rotr(x, 19) xor (x shr 10)

    private fun sha256Rounds(state: UIntArray, words: UIntArray, firstRound: Int = 0): UIntArray {
        var a = state[0]; var b = state[1]; var c = state[2]; var d = state[3]
        var e = state[4]; var f = state[5]; var g = state[6]; var h = state[7]
        val k = if (firstRound == 14) SHA256_BLOCK_K else SHA256_K
        for (i in firstRound until 64) {
            val s1 = rotr(e, 6) xor rotr(e, 11) xor rotr(e, 25)
            val ch = g xor (e and (f xor g))
            val t1 = h + s1 + ch + k[i] + words[i]
            val s0 = rotr(a, 2) xor rotr(a, 13) xor rotr(a, 22)
            val maj = (a and b) or (c and (a or b))
            val t2 = s0 + maj
            h = g; g = f; f = e; e = d + t1
            d = c; c = b; b = a; a = t1 + t2
        }
        return uintArrayOf(a, b, c, d, e, f, g, h)
    }

    private fun sha256Init(prefix7: ByteArray): UIntArray {
        val words = UIntArray(64)
        words[14] = ((prefix7[0].toUInt() and 0xFFu) shl 16) or
            ((prefix7[1].toUInt() and 0xFFu) shl 8) or
            (prefix7[2].toUInt() and 0xFFu)
        words[15] = ((prefix7[3].toUInt() and 0xFFu) shl 24) or
            ((prefix7[4].toUInt() and 0xFFu) shl 16) or
            ((prefix7[5].toUInt() and 0xFFu) shl 8) or
            (prefix7[6].toUInt() and 0xFFu)
        for (i in 16 until 30) {
            var v = SHA256_SCHEDULE[i - 16]
            if (i - 2 >= 14) {
                v += if (i == 16) (sigma1(words[i - 2]) xor SHA256_SIGMA1_ADJ) else sigma1(words[i - 2])
            }
            if (i - 7 >= 14) v += words[i - 7]
            if (i - 15 >= 14) {
                v += if (i == 29) (sigma0(words[i - 15]) xor SHA256_SIGMA0_ADJ) else sigma0(words[i - 15])
            }
            words[i] = v
        }
        words[30] = sigma1(words[28]) + words[23] + sigma0(words[15]) + words[14] + SHA256_ADJUSTMENT - SHA256_K[14]
        for (i in 31 until 64) {
            words[i] = sigma1(words[i - 2]) + words[i - 7] + sigma0(words[i - 15]) + words[i - 16]
        }
        val working = sha256Rounds(SHA256_STATE, words, 14)
        return UIntArray(8) { i -> SHA256_INITIAL[i] + working[i] }
    }

    private fun sha256Digest(data: ByteArray): ByteArray {
        val length = 57L + data.size.toLong()
        val tail = data.copyOfRange(7, data.size)
        val zeroPad = ((55L - length) % 64L + 64L) % 64L
        val padded = ByteArrayOutputStream()
        padded.write(tail)
        padded.write(0x80)
        repeat(zeroPad.toInt()) { padded.write(0) }
        val lenBuf = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(length * 8L).array()
        padded.write(lenBuf)
        val bytes = padded.toByteArray()

        var state = sha256Init(data.copyOfRange(0, 7))
        var offset = 0
        while (offset < bytes.size) {
            val words = UIntArray(64)
            val bb = ByteBuffer.wrap(bytes, offset, 64).order(ByteOrder.BIG_ENDIAN)
            for (i in 0 until 16) words[i] = bb.int.toUInt()
            for (i in 16 until 64) {
                words[i] = sigma1(words[i - 2]) + words[i - 7] + sigma0(words[i - 15]) + words[i - 16]
            }
            val working = sha256Rounds(state, words, 0)
            state = UIntArray(8) { i -> state[i] + working[i] }
            offset += 64
        }
        val out = ByteBuffer.allocate(32).order(ByteOrder.BIG_ENDIAN)
        for (w in state) out.putInt(w.toInt())
        return out.array()
    }

    private fun cs64Digest(data: ByteArray, digest: ByteArray): Pair<UInt, UInt> {
        val bb = ByteBuffer.wrap(digest, 0, 8).order(ByteOrder.LITTLE_ENDIAN)
        val keyA = bb.int.toUInt() or 1u
        val keyB = bb.int.toUInt() or 1u
        val f0 = keyA * CS64_FACTOR
        val f1 = keyB * CS64_FACTOR

        val terms = mutableListOf<UInt>()
        val offsets = mutableListOf<UInt>()
        CS64_COEFF.forEachIndexed { idx, (coeff, off) ->
            terms.add(coeff * if (idx % 2 == 0) f0 else f1)
            offsets.add(off)
        }

        val prefixed = ByteArray(1 + data.size)
        System.arraycopy(data, 0, prefixed, 1, data.size)
        val padLen = (4 - (prefixed.size % 4)) % 4
        val evenBuf = ByteArray(prefixed.size + padLen)
        System.arraycopy(prefixed, 0, evenBuf, 0, prefixed.size)
        val rawWords = mutableListOf<UInt>()
        val wbb = ByteBuffer.wrap(evenBuf).order(ByteOrder.LITTLE_ENDIAN)
        while (wbb.remaining() >= 4) rawWords.add(wbb.int.toUInt())
        if (rawWords.size % 2 != 0) rawWords.add(0u)

        rawWords.forEachIndexed { idx, word ->
            var term = word * if (idx % 2 == 0) keyA else keyB
            var off = rol16(word) * if (idx % 2 == 0) 0xEF0569FBu else 0xC31713DBu
            if (idx == 0) {
                term += CS64_ADJ0 * f0
                off += CS64_ADJ1
            }
            terms.add(term)
            offsets.add(off)
        }

        var swapAcc = 0u
        var swapLast = 0u
        var state = 0u
        var acc = 0u
        var idx = 0
        while (idx < terms.size) {
            val x = terms[idx]
            val y = terms[idx + 1]
            var t = rol16(offsets[idx] + x)
            var q = t * 0x76F50F34u
            swapAcc += rol16(q) * 0xC3EFEA97u + q
            t = rol16(offsets[idx + 1] + y)
            q = t * 0x1881CE3Cu
            swapLast = rol16(q) * 0x35BD1EC9u + q
            swapAcc += swapLast

            state = state * keyA + x
            state = rol16(state) * 0xCF98B111u
            state = rol16(state) * 0x87085B9Fu
            state = rol16(state) * 0x12CEB96Du
            state = rol16(state) * 0x257E1D83u
            acc += state
            t = state * keyB + y
            t = rol16(t) * 0xA27416F5u
            t = rol16(t) * 0xD38396FFu
            state = rol16(rol16(t) * 0x7C932B89u) * 0xBFA49F69u
            acc += state
            idx += 2
        }
        return (swapLast xor state) to (swapAcc xor acc)
    }

    fun generateSecMsGecV2(unixSecOverride: Long? = null): String {
        val nowSec = unixSecOverride ?: ((System.currentTimeMillis() / 1000L) + clockSkewSec)
        val rounded = ((nowSec + WIN_EPOCH) / 300L) * 300L
        val ticks = rounded * 10_000_000L
        val data = "${ticks}$TRUSTED_CLIENT_TOKEN".toByteArray(Charsets.US_ASCII)
        val digest = sha256Digest(data)
        val (c0, c1) = cs64Digest(data, digest)
        val csBuf = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(c0.toInt()).putInt(c1.toInt()).array()
        val csHex = csBuf.joinToString("") { "%02X".format(it) }
        val shaHex = digest.joinToString("") { "%02X".format(it) }
        return "$csHex-$shaHex"
    }
}

package com.darkboyjyoti.opencode.data

import kotlin.math.roundToInt

/**
 * 100% local, zero-API-call, multilingual (English, Bengali, Banglish, Hindi, Hinglish)
 * + Emoji emotion analyzer & prosody mapper for Microsoft Edge Neural TTS.
 *
 * Implements the exact 21-emotion (rate %, pitch Hz, volume %) table, linear interpolation
 * from "natural" using DEFAULT_INTENSITY = 0.65, and emotion-aware segment pauses.
 */
object EmotionAnalyzer {

    const val DEFAULT_INTENSITY = 0.65f

    data class EmotionTuple(val rate: Int, val pitch: Int, val volume: Int)

    data class ProsodySettings(
        val emotion: String,
        val intensity: Float,
        val rateStr: String,
        val pitchStr: String,
        val volumeStr: String,
        val pauseMs: Int,
    )

    data class AnalyzedSegment(
        val text: String,
        val emotion: String,
        val intensity: Float,
        val pauseMs: Int,
    )

    // Exact 21-emotion table: (Rate %, Pitch Hz, Volume %)
    val EMOTIONS: Map<String, EmotionTuple> = mapOf(
        "natural"      to EmotionTuple(-4,   3,   0),
        "sweet"        to EmotionTuple(-8,   6,  -3),
        "happy"        to EmotionTuple(5,    9,   3),
        "excited"      to EmotionTuple(12,  13,   5),
        "affectionate" to EmotionTuple(-10,  5,  -5),
        "caring"       to EmotionTuple(-9,   1,  -5),
        "sad"          to EmotionTuple(-14, -5,  -9),
        "calm"         to EmotionTuple(-11, -2,  -5),
        "surprised"    to EmotionTuple(7,   14,   4),
        "playful"      to EmotionTuple(6,    8,  -1),
        "teasing"      to EmotionTuple(-3,   7,  -3),
        "curious"      to EmotionTuple(-2,   5,   0),
        "concerned"    to EmotionTuple(-7,  -1,  -2),
        "shy"          to EmotionTuple(-9,   7, -10),
        "angry"        to EmotionTuple(7,   -3,   8),
        "confident"    to EmotionTuple(-1,  -2,   4),
        "professional" to EmotionTuple(0,    0,   0),
        "soft-spoken"  to EmotionTuple(-15,  1, -20),
        "sleepy"       to EmotionTuple(-19, -5, -12),
        "urgent"       to EmotionTuple(15,   4,   8),
        "neutral"      to EmotionTuple(0,    0,   0),
    )

    val PAUSES: Map<String, Int> = mapOf(
        "happy"        to 180,
        "excited"      to 140,
        "sad"          to 450,
        "caring"       to 350,
        "affectionate" to 350,
        "surprised"    to 300,
        "calm"         to 350,
        "shy"          to 400,
        "urgent"       to 100,
    )

    fun getSettings(
        emotion: String,
        intensity: Float = DEFAULT_INTENSITY,
        pauseOverrideMs: Int? = null,
    ): ProsodySettings {
        val key = emotion.trim().lowercase().ifBlank { "natural" }
        val clamped = if (intensity.isFinite()) intensity.coerceIn(0f, 1f) else DEFAULT_INTENSITY
        val base = EMOTIONS["natural"]!!
        val target = EMOTIONS[key] ?: base

        val rate = (base.rate + (target.rate - base.rate) * clamped).roundToInt()
        val pitch = (base.pitch + (target.pitch - base.pitch) * clamped).roundToInt()
        val volume = (base.volume + (target.volume - base.volume) * clamped).roundToInt()
        val pause = (pauseOverrideMs ?: PAUSES[key] ?: 220).coerceIn(0, 1500)

        return ProsodySettings(
            emotion = if (EMOTIONS.containsKey(key)) key else "natural",
            intensity = clamped,
            rateStr = fmtSigned(rate, "%"),
            pitchStr = fmtSigned(pitch, "Hz"),
            volumeStr = fmtSigned(volume, "%"),
            pauseMs = pause,
        )
    }

    private fun fmtSigned(v: Int, suffix: String): String = if (v >= 0) "+$v$suffix" else "$v$suffix"

    // ── Emoji -> (emotion, weight) ───────────────────────────────────────────
    private val EMOJI_MAP: Map<String, Pair<String, Float>> = mapOf(
        // Playful / Laughing
        "😂" to ("playful" to 2.8f), "🤣" to ("playful" to 3.0f), "😆" to ("playful" to 2.5f),
        "😜" to ("playful" to 2.6f), "😝" to ("playful" to 2.5f), "🤪" to ("playful" to 2.6f),
        "😁" to ("playful" to 2.0f), "😹" to ("playful" to 2.4f),
        // Teasing
        "😏" to ("teasing" to 2.8f), "😉" to ("teasing" to 2.3f), "😈" to ("teasing" to 2.5f),
        "🤨" to ("teasing" to 1.8f), "🙃" to ("teasing" to 1.8f),
        // Affectionate / Love
        "😍" to ("affectionate" to 2.9f), "🥰" to ("affectionate" to 3.0f), "😘" to ("affectionate" to 2.8f),
        "❤️" to ("affectionate" to 2.6f), "❤" to ("affectionate" to 2.5f), "💕" to ("affectionate" to 2.6f),
        "💖" to ("affectionate" to 2.6f), "💗" to ("affectionate" to 2.5f), "💘" to ("affectionate" to 2.5f),
        "💝" to ("affectionate" to 2.4f), "🫶" to ("affectionate" to 2.7f), "💑" to ("affectionate" to 2.4f),
        // Sweet
        "😊" to ("sweet" to 2.3f), "☺️" to ("sweet" to 2.3f), "☺" to ("sweet" to 2.2f),
        "🙂" to ("sweet" to 1.6f), "🌸" to ("sweet" to 1.9f), "🌷" to ("sweet" to 1.8f),
        "✨" to ("sweet" to 1.4f), "😇" to ("sweet" to 2.1f),
        // Happy
        "😄" to ("happy" to 2.6f), "😃" to ("happy" to 2.5f), "😀" to ("happy" to 2.2f),
        "🎉" to ("happy" to 2.7f), "🥳" to ("happy" to 2.9f), "🎊" to ("happy" to 2.5f),
        "🌟" to ("happy" to 1.8f), "👏" to ("happy" to 2.2f), "🙌" to ("happy" to 2.4f),
        // Excited
        "🤩" to ("excited" to 3.0f), "🔥" to ("excited" to 2.4f), "🚀" to ("excited" to 2.3f),
        "⚡" to ("excited" to 2.1f), "💥" to ("excited" to 2.2f), "🎯" to ("excited" to 1.8f),
        // Caring
        "🤗" to ("caring" to 2.7f), "🥺" to ("caring" to 2.3f), "💐" to ("caring" to 2.1f),
        "🫂" to ("caring" to 2.8f), "🙏" to ("caring" to 1.8f), "💛" to ("caring" to 2.0f),
        // Sad
        "😢" to ("sad" to 2.9f), "😭" to ("sad" to 3.2f), "😔" to ("sad" to 2.6f),
        "😞" to ("sad" to 2.5f), "💔" to ("sad" to 3.0f), "😿" to ("sad" to 2.6f),
        "🙁" to ("sad" to 2.1f), "☹️" to ("sad" to 2.2f), "😥" to ("sad" to 2.4f),
        // Surprised
        "😮" to ("surprised" to 2.7f), "😲" to ("surprised" to 2.9f), "🤯" to ("surprised" to 3.0f),
        "😱" to ("surprised" to 2.8f), "🙀" to ("surprised" to 2.6f), "😯" to ("surprised" to 2.3f),
        // Curious
        "🤔" to ("curious" to 2.5f), "🧐" to ("curious" to 2.4f), "❓" to ("curious" to 1.9f),
        "❔" to ("curious" to 1.8f), "👀" to ("curious" to 1.7f),
        // Concerned
        "😟" to ("concerned" to 2.6f), "😰" to ("concerned" to 2.7f), "😨" to ("concerned" to 2.6f),
        "😬" to ("concerned" to 2.1f), "😥" to ("concerned" to 2.2f), "😕" to ("concerned" to 2.0f),
        // Shy
        "🙈" to ("shy" to 2.7f), "😳" to ("shy" to 2.4f), "🫣" to ("shy" to 2.6f),
        "👉👈" to ("shy" to 3.0f), "🤭" to ("shy" to 2.2f),
        // Angry
        "😠" to ("angry" to 2.9f), "😡" to ("angry" to 3.2f), "🤬" to ("angry" to 3.4f),
        "💢" to ("angry" to 2.7f), "😤" to ("angry" to 2.5f), "😒" to ("angry" to 1.9f),
        // Calm
        "😌" to ("calm" to 2.5f), "🧘" to ("calm" to 2.6f), "🌿" to ("calm" to 1.9f),
        "🕊️" to ("calm" to 2.2f), "☕" to ("calm" to 1.6f),
        // Sleepy
        "😴" to ("sleepy" to 3.0f), "🥱" to ("sleepy" to 2.9f), "💤" to ("sleepy" to 2.7f),
        "😪" to ("sleepy" to 2.5f), "🌙" to ("sleepy" to 1.7f),
        // Urgent
        "🚨" to ("urgent" to 3.2f), "⚠️" to ("urgent" to 2.5f), "⚠" to ("urgent" to 2.4f),
        "⏰" to ("urgent" to 2.4f), "❗" to ("urgent" to 2.3f), "‼️" to ("urgent" to 2.7f),
        "🆘" to ("urgent" to 3.2f),
        // Confident
        "💪" to ("confident" to 2.6f), "😎" to ("confident" to 2.5f), "🏆" to ("confident" to 2.4f),
        "👍" to ("confident" to 1.6f), "✅" to ("confident" to 1.5f),
    )

    // ── Multi-word Phrase Rules (EN + Bengali + Banglish + Hindi + Hinglish) ─
    // Checked before single-word tokens for high precision.
    private val PHRASE_RULES: List<Triple<String, String, Float>> = listOf(
        // Surprised
        Triple("সত্যি বলছো", "surprised", 3.2f), Triple("সত্যি নাকি", "surprised", 3.0f),
        Triple("ওমা তাই নাকি", "surprised", 3.4f), Triple("কী বলছো", "surprised", 2.8f),
        Triple("বিশ্বাসই হচ্ছে না", "surprised", 3.2f), Triple("অবাক কাণ্ড", "surprised", 3.0f),
        Triple("sotti bolcho", "surprised", 3.2f), Triple("sotti naki", "surprised", 3.0f),
        Triple("tai naki", "surprised", 2.7f), Triple("ki bolcho", "surprised", 2.5f),
        Triple("sach mein", "surprised", 3.0f), Triple("सच में", "surprised", 3.0f),
        Triple("kya baat hai", "surprised", 2.7f), Triple("क्या बात है", "surprised", 2.7f),
        Triple("arey baap re", "surprised", 3.0f), Triple("अरे बाप रे", "surprised", 3.0f),
        Triple("no way", "surprised", 2.8f), Triple("oh my god", "surprised", 3.2f),
        Triple("are you serious", "surprised", 2.9f), Triple("what a surprise", "surprised", 3.0f),
        Triple("can't believe", "surprised", 2.7f), Triple("cannot believe", "surprised", 2.7f),

        // Caring (also catches negated-worry phrases directly!)
        Triple("চিন্তা করো না", "caring", 3.4f), Triple("চিন্তা করবেন না", "caring", 3.2f),
        Triple("ভালো থেকো", "caring", 3.0f), Triple("নিজের খেয়াল রেখো", "caring", 3.2f),
        Triple("নিজের যত্ন নিও", "caring", 3.2f), Triple("আমি আছি তো", "caring", 3.2f),
        Triple("পাশে আছি", "caring", 3.0f), Triple("সব ঠিক হয়ে যাবে", "caring", 3.3f),
        Triple("chinta koro na", "caring", 3.4f), Triple("bhalo theko", "caring", 3.0f),
        Triple("valo theko", "caring", 3.0f), Triple("ami achi", "caring", 2.9f),
        Triple("sob thik hoye jabe", "caring", 3.3f), Triple("nijer kheyal rekho", "caring", 3.2f),
        Triple("tension mat lo", "caring", 3.4f), Triple("fikar mat karo", "caring", 3.4f),
        Triple("चिंता मत करो", "caring", 3.4f), Triple("फिक्र मत करो", "caring", 3.4f),
        Triple("अपना ख्याल रखना", "caring", 3.2f), Triple("apna khayal rakhna", "caring", 3.2f),
        Triple("sab theek ho jayega", "caring", 3.3f), Triple("सब ठीक हो जाएगा", "caring", 3.3f),
        Triple("don't worry", "caring", 3.2f), Triple("do not worry", "caring", 3.2f),
        Triple("take care", "caring", 3.0f), Triple("here for you", "caring", 3.1f),
        Triple("it's okay", "caring", 2.6f), Triple("everything will be fine", "caring", 3.2f),
        Triple("rest well", "caring", 2.8f), Triple("feel better", "caring", 2.9f),

        // Affectionate
        Triple("ভালোবাসি", "affectionate", 3.2f), Triple("খুব মিস করছি", "affectionate", 3.2f),
        Triple("তোমাকে মিস করছি", "affectionate", 3.2f), Triple("আমার প্রিয়", "affectionate", 2.9f),
        Triple("bhalobashi", "affectionate", 3.2f), Triple("valobashi", "affectionate", 3.2f),
        Triple("miss korchi", "affectionate", 3.0f), Triple("pyaar karta", "affectionate", 3.2f),
        Triple("प्यार करता", "affectionate", 3.2f), Triple("तुम बहुत प्यारे", "affectionate", 3.1f),
        Triple("love you", "affectionate", 3.2f), Triple("miss you", "affectionate", 3.0f),
        Triple("so sweet of you", "affectionate", 2.9f), Triple("mean so much", "affectionate", 3.0f),

        // Happy / Joy
        Triple("খুব আনন্দের খবর", "happy", 3.4f), Triple("আনন্দের খবর", "happy", 3.1f),
        Triple("দারুণ হয়েছে", "happy", 3.0f), Triple("খুব ভালো লাগলো", "happy", 3.0f),
        Triple("মন ভালো হয়ে গেল", "happy", 3.2f), Triple("অভিনন্দন", "happy", 2.9f),
        Triple("darun hoyeche", "happy", 3.0f), Triple("khub bhalo", "happy", 2.8f),
        Triple("khub valo", "happy", 2.8f), Triple("moja laglo", "happy", 2.8f),
        Triple("bahut badhiya", "happy", 3.0f), Triple("बहुत बढ़िया", "happy", 3.0f),
        Triple("maza aa gaya", "happy", 3.0f), Triple("मज़ा आ गया", "happy", 3.0f),
        Triple("happy birthday", "happy", 3.3f), Triple("শুভ জন্মদিন", "happy", 3.3f),
        Triple("so happy", "happy", 3.0f), Triple("great news", "happy", 3.0f),
        Triple("well done", "happy", 2.7f), Triple("good job", "happy", 2.6f),

        // Excited
        Triple("অসাধারণ", "excited", 2.9f), Triple("ফাটাফাটি", "excited", 3.2f),
        Triple("জাস্ট ওয়াও", "excited", 3.2f), Triple("চলো শুরু করি", "excited", 2.5f),
        Triple("fatafati", "excited", 3.2f), Triple("oshadharon", "excited", 2.9f),
        Triple("ekdum zabardast", "excited", 3.2f), Triple("जबरदस्त", "excited", 2.9f),
        Triple("can't wait", "excited", 3.1f), Triple("let's go", "excited", 2.7f),
        Triple("so excited", "excited", 3.3f), Triple("mind blowing", "excited", 3.1f),

        // Sweet / Warm Greeting
        Triple("কেমন আছো", "sweet", 2.6f), Triple("কেমন আছেন", "sweet", 2.3f),
        Triple("দিনটা কেমন কাটলো", "sweet", 2.8f), Triple("শুভ সকাল", "sweet", 2.7f),
        Triple("kemon acho", "sweet", 2.6f), Triple("kaise ho", "sweet", 2.5f),
        Triple("कैसे हो", "sweet", 2.5f), Triple("सुप्रभात", "sweet", 2.6f),
        Triple("good morning", "sweet", 2.5f), Triple("how are you", "sweet", 2.2f),
        Triple("nice to meet you", "sweet", 2.5f), Triple("glad to help", "sweet", 2.4f),

        // Sad / Sorry
        Triple("খুব খারাপ লাগছে", "sad", 3.2f), Triple("মন খারাপ", "sad", 3.1f),
        Triple("দুঃখিত", "sad", 2.7f), Triple("ক্ষমা করো", "sad", 2.8f),
        Triple("কষ্ট পাচ্ছি", "sad", 3.2f), Triple("হৃদয় ভেঙে", "sad", 3.3f),
        Triple("mon kharap", "sad", 3.1f), Triple("kharap lagche", "sad", 3.0f),
        Triple("dukkhito", "sad", 2.7f), Triple("bura laga", "sad", 2.9f),
        Triple("बहुत दुख", "sad", 3.2f), Triple("माफ करना", "sad", 2.8f),
        Triple("maaf karna", "sad", 2.7f), Triple("dil toot", "sad", 3.2f),
        Triple("so sorry", "sad", 2.9f), Triple("heartbreaking", "sad", 3.3f),
        Triple("feel so bad", "sad", 3.0f), Triple("miss those days", "sad", 2.7f),

        // Urgent
        Triple("এখনই করো", "urgent", 3.2f), Triple("তাড়াতাড়ি", "urgent", 2.9f),
        Triple("জরুরি", "urgent", 3.0f), Triple("দেরি করো না", "urgent", 3.0f),
        Triple("ekhuni koro", "urgent", 3.2f), Triple("taratari", "urgent", 2.9f),
        Triple("jaldi karo", "urgent", 3.1f), Triple("जल्दी करो", "urgent", 3.1f),
        Triple("तुरंत", "urgent", 3.0f), Triple("turant", "urgent", 2.9f),
        Triple("right now", "urgent", 3.0f), Triple("hurry up", "urgent", 3.2f),
        Triple("act fast", "urgent", 3.0f), Triple("as soon as possible", "urgent", 3.0f),

        // Sleepy
        Triple("শুভ রাত্রি", "sleepy", 3.0f), Triple("ঘুম পাচ্ছে", "sleepy", 3.3f),
        Triple("ghum pacche", "sleepy", 3.3f), Triple("shubho ratri", "sleepy", 3.0f),
        Triple("नींद आ रही", "sleepy", 3.3f), Triple("neend aa rahi", "sleepy", 3.3f),
        Triple("शुभ रात्रि", "sleepy", 3.0f), Triple("good night", "sleepy", 3.0f),
        Triple("sweet dreams", "sleepy", 3.0f), Triple("so tired", "sleepy", 2.9f),

        // Calm
        Triple("শান্ত হও", "calm", 3.0f), Triple("ধীরে ধীরে", "calm", 2.7f),
        Triple("আস্তে আস্তে", "calm", 2.6f), Triple("deep breath", "calm", 3.0f),
        Triple("calm down", "calm", 2.9f), Triple("take it easy", "calm", 2.7f),
        Triple("शांत हो जाओ", "calm", 3.0f), Triple("shant ho jao", "calm", 3.0f),
        Triple("aaram se", "calm", 2.7f), Triple("आराम से", "calm", 2.7f),

        // Playful / Teasing
        Triple("মজা করছি", "playful", 3.0f), Triple("ঠাট্টা করছি", "teasing", 3.0f),
        Triple("moja korchi", "playful", 3.0f), Triple("mazaak kar raha", "playful", 3.0f),
        Triple("मज़ाक कर रहा", "playful", 3.0f), Triple("just kidding", "playful", 3.0f),
        Triple("haha", "playful", 2.5f), Triple("hehe", "teasing", 2.4f),
        Triple("হাহা", "playful", 2.5f), Triple("হিহি", "playful", 2.4f),

        // Confident
        Triple("কোনো ব্যাপার না", "confident", 2.6f), Triple("নিশ্চয়ই পারবো", "confident", 3.0f),
        Triple("হয়ে যাবে", "confident", 2.3f), Triple("kono byapar na", "confident", 2.6f),
        Triple("ho jayega", "confident", 2.4f), Triple("हो जाएगा", "confident", 2.4f),
        Triple("got this", "confident", 3.0f), Triple("no problem", "confident", 2.3f),
        Triple("definitely", "confident", 2.2f), Triple("100% sure", "confident", 2.8f),

        // Shy
        Triple("লজ্জা লাগছে", "shy", 3.2f), Triple("lojja lagche", "shy", 3.2f),
        Triple("शर्म आ रही", "shy", 3.2f), Triple("sharam aa rahi", "shy", 3.2f),
        Triple("kind of shy", "shy", 3.0f), Triple("blushing", "shy", 2.8f),

        // Soft-spoken
        Triple("আস্তে বলো", "soft-spoken", 3.0f), Triple("গোপন কথা", "soft-spoken", 2.9f),
        Triple("chupke se", "soft-spoken", 2.9f), Triple("चुपके से", "soft-spoken", 2.9f),
        Triple("whisper", "soft-spoken", 3.0f), Triple("secret", "soft-spoken", 2.3f),
    )

    // ── Single-Word Lexicon (Unicode word-boundary matched) ──────────────────
    private val WORD_LEXICON: Map<String, Pair<String, Float>> = mapOf(
        // HAPPY
        "happy" to ("happy" to 2.4f), "glad" to ("happy" to 2.1f), "joy" to ("happy" to 2.5f),
        "joyful" to ("happy" to 2.6f), "delighted" to ("happy" to 2.6f), "wonderful" to ("happy" to 2.4f),
        "congrats" to ("happy" to 2.7f), "congratulations" to ("happy" to 2.8f), "yay" to ("happy" to 2.7f),
        "hurray" to ("happy" to 2.8f), "awesome" to ("happy" to 2.4f), "fantastic" to ("happy" to 2.5f),
        "celebrate" to ("happy" to 2.4f), "cheerful" to ("happy" to 2.3f), "blessed" to ("happy" to 2.2f),
        "খুশি" to ("happy" to 2.6f), "আনন্দ" to ("happy" to 2.6f), "আনন্দিত" to ("happy" to 2.7f),
        "দারুণ" to ("happy" to 2.4f), "সুন্দর" to ("happy" to 1.9f), "বাহ" to ("happy" to 2.3f),
        "খুবই" to ("happy" to 0.8f), "শুভেচ্ছা" to ("happy" to 2.5f),
        "khushi" to ("happy" to 2.6f), "anondo" to ("happy" to 2.5f), "darun" to ("happy" to 2.4f),
        "shandar" to ("happy" to 2.5f), "badhiya" to ("happy" to 2.4f), "badhai" to ("happy" to 2.6f),
        "खुश" to ("happy" to 2.6f), "खुशी" to ("happy" to 2.6f), "बधाई" to ("happy" to 2.7f),
        "बढ़िया" to ("happy" to 2.4f), "शानदार" to ("happy" to 2.5f), "मस्त" to ("happy" to 2.3f),

        // EXCITED
        "excited" to ("excited" to 2.8f), "amazing" to ("excited" to 2.5f), "incredible" to ("excited" to 2.6f),
        "thrilled" to ("excited" to 2.9f), "woohoo" to ("excited" to 3.0f), "epic" to ("excited" to 2.4f),
        "brilliant" to ("excited" to 2.4f), "superb" to ("excited" to 2.5f), "unbelievable" to ("excited" to 2.5f),
        "উত্তেজিত" to ("excited" to 2.8f), "দুর্দান্ত" to ("excited" to 2.7f), "চমৎকার" to ("excited" to 2.5f),
        "durdanto" to ("excited" to 2.7f), "chomotkar" to ("excited" to 2.5f), "zabardast" to ("excited" to 2.7f),
        "उत्साहित" to ("excited" to 2.8f), "कमाल" to ("excited" to 2.5f), "धमाकेदार" to ("excited" to 2.8f),

        // SWEET
        "sweet" to ("sweet" to 2.3f), "lovely" to ("sweet" to 2.3f), "cute" to ("sweet" to 2.4f),
        "adorable" to ("sweet" to 2.6f), "kind" to ("sweet" to 1.8f), "welcome" to ("sweet" to 1.7f),
        "মিষ্টি" to ("sweet" to 2.6f), "কিউট" to ("sweet" to 2.5f), "হ্যালো" to ("sweet" to 1.6f),
        "mishti" to ("sweet" to 2.6f), "pyara" to ("sweet" to 2.5f), "pyari" to ("sweet" to 2.5f),
        "प्यारा" to ("sweet" to 2.5f), "प्यारी" to ("sweet" to 2.5f), "मीठा" to ("sweet" to 2.2f),

        // AFFECTIONATE
        "love" to ("affectionate" to 2.5f), "beloved" to ("affectionate" to 2.7f), "darling" to ("affectionate" to 2.8f),
        "sweetheart" to ("affectionate" to 2.9f), "dear" to ("affectionate" to 2.0f), "cherish" to ("affectionate" to 2.5f),
        "ভালোবাসা" to ("affectionate" to 2.8f), "প্রিয়" to ("affectionate" to 2.4f), "সোনা" to ("affectionate" to 2.5f),
        "বাপু" to ("affectionate" to 2.2f), "বন্ধু" to ("affectionate" to 1.7f),
        "bhalobasha" to ("affectionate" to 2.8f), "priyo" to ("affectionate" to 2.4f), "jaan" to ("affectionate" to 2.5f),
        "प्यार" to ("affectionate" to 2.8f), "मोहब्बत" to ("affectionate" to 2.8f), "प्रिय" to ("affectionate" to 2.3f),

        // CARING
        "care" to ("caring" to 2.0f), "caring" to ("caring" to 2.5f), "hug" to ("caring" to 2.5f),
        "hugs" to ("caring" to 2.6f), "comfort" to ("caring" to 2.2f), "heal" to ("caring" to 2.2f),
        "যত্ন" to ("caring" to 2.6f), "খেয়াল" to ("caring" to 2.3f), "আশীর্বাদ" to ("caring" to 2.4f),
        "jotno" to ("caring" to 2.6f), "kheyal" to ("caring" to 2.3f), "khayal" to ("caring" to 2.3f),
        "ख्याल" to ("caring" to 2.4f), "परवाह" to ("caring" to 2.5f), "संभाल" to ("caring" to 2.2f),

        // SAD
        "sad" to ("sad" to 2.7f), "sorry" to ("sad" to 2.3f), "unfortunately" to ("sad" to 2.3f),
        "heartbroken" to ("sad" to 3.0f), "cry" to ("sad" to 2.6f), "crying" to ("sad" to 2.7f),
        "lonely" to ("sad" to 2.6f), "depressed" to ("sad" to 2.9f), "painful" to ("sad" to 2.5f),
        "tragic" to ("sad" to 2.8f), "regret" to ("sad" to 2.4f), "grief" to ("sad" to 2.9f),
        "hurt" to ("sad" to 2.4f), "disappointed" to ("sad" to 2.5f), "hopeless" to ("sad" to 2.7f),
        "দুঃখ" to ("sad" to 2.8f), "কষ্ট" to ("sad" to 2.8f), "কান্না" to ("sad" to 2.8f),
        "খারাপ" to ("sad" to 2.0f), "হতাশ" to ("sad" to 2.6f), "একা" to ("sad" to 2.2f),
        "dukkho" to ("sad" to 2.8f), "koshto" to ("sad" to 2.8f), "kanna" to ("sad" to 2.7f),
        "hotash" to ("sad" to 2.6f), "udaas" to ("sad" to 2.7f), "dukhi" to ("sad" to 2.8f),
        "दुख" to ("sad" to 2.8f), "दुखी" to ("sad" to 2.8f), "उदास" to ("sad" to 2.7f),
        "अफसोस" to ("sad" to 2.6f), "रोना" to ("sad" to 2.6f), "दर्द" to ("sad" to 2.5f),

        // SURPRISED
        "wow" to ("surprised" to 2.7f), "whoa" to ("surprised" to 2.8f), "omg" to ("surprised" to 2.9f),
        "shocked" to ("surprised" to 2.8f), "shocking" to ("surprised" to 2.7f), "surprised" to ("surprised" to 2.7f),
        "astonished" to ("surprised" to 2.8f), "unexpected" to ("surprised" to 2.3f), "really" to ("surprised" to 1.4f),
        "ওমা" to ("surprised" to 3.0f), "আরে" to ("surprised" to 2.0f), "অবাক" to ("surprised" to 2.8f),
        "বাপরে" to ("surprised" to 2.8f), "আশ্চর্য" to ("surprised" to 2.8f), "সত্যি" to ("surprised" to 2.0f),
        "oma" to ("surprised" to 2.8f), "obak" to ("surprised" to 2.8f), "bapre" to ("surprised" to 2.7f),
        "arey" to ("surprised" to 1.9f), "hairan" to ("surprised" to 2.7f),
        "अरे" to ("surprised" to 2.1f), "वाह" to ("surprised" to 2.3f), "हैरान" to ("surprised" to 2.8f),
        "चौंकाने" to ("surprised" to 2.7f),

        // PLAYFUL
        "funny" to ("playful" to 2.5f), "hilarious" to ("playful" to 2.8f), "joke" to ("playful" to 2.4f),
        "lol" to ("playful" to 2.5f), "lmao" to ("playful" to 2.7f), "rofl" to ("playful" to 2.8f),
        "silly" to ("playful" to 2.2f), "fun" to ("playful" to 2.0f), "giggle" to ("playful" to 2.5f),
        "মজা" to ("playful" to 2.3f), "হাসি" to ("playful" to 2.4f), "মজার" to ("playful" to 2.5f),
        "দুষ্টু" to ("playful" to 2.4f), "moja" to ("playful" to 2.3f), "mojar" to ("playful" to 2.4f),
        "mazaak" to ("playful" to 2.5f), "मज़ाक" to ("playful" to 2.5f), "हंसी" to ("playful" to 2.4f),

        // TEASING
        "tease" to ("teasing" to 2.6f), "teasing" to ("teasing" to 2.7f), "cheeky" to ("teasing" to 2.5f),
        "naughty" to ("teasing" to 2.4f), "gotcha" to ("teasing" to 2.6f), "sarcastic" to ("teasing" to 2.4f),
        "ঠাট্টা" to ("teasing" to 2.7f), "খিঁচুনি" to ("teasing" to 2.3f), "পাজি" to ("teasing" to 2.5f),
        "thatta" to ("teasing" to 2.7f), "shaitan" to ("teasing" to 2.4f), "शैतान" to ("teasing" to 2.4f),

        // CURIOUS
        "curious" to ("curious" to 2.6f), "wonder" to ("curious" to 2.2f), "wondering" to ("curious" to 2.4f),
        "interesting" to ("curious" to 2.1f), "hmm" to ("curious" to 2.2f), "why" to ("curious" to 1.2f),
        "কেন" to ("curious" to 1.5f), "কীভাবে" to ("curious" to 1.5f), "কৌতূহল" to ("curious" to 2.7f),
        "keno" to ("curious" to 1.4f), "kibhabe" to ("curious" to 1.4f),
        "क्यों" to ("curious" to 1.5f), "कैसे" to ("curious" to 1.4f), "जिज्ञासा" to ("curious" to 2.7f),

        // CONCERNED
        "worried" to ("concerned" to 2.6f), "worry" to ("concerned" to 2.4f), "anxious" to ("concerned" to 2.6f),
        "nervous" to ("concerned" to 2.5f), "careful" to ("concerned" to 2.2f), "afraid" to ("concerned" to 2.5f),
        "scared" to ("concerned" to 2.6f), "risky" to ("concerned" to 2.1f), "trouble" to ("concerned" to 2.2f),
        "চিন্তা" to ("concerned" to 2.5f), "ভয়" to ("concerned" to 2.6f), "সাবধান" to ("concerned" to 2.4f),
        "সমস্যা" to ("concerned" to 1.8f), "chinta" to ("concerned" to 2.5f), "bhoy" to ("concerned" to 2.6f),
        "tension" to ("concerned" to 2.4f), "fikar" to ("concerned" to 2.5f), "dar" to ("concerned" to 2.4f),
        "चिंता" to ("concerned" to 2.6f), "डर" to ("concerned" to 2.6f), "सावधान" to ("concerned" to 2.4f),

        // SHY
        "shy" to ("shy" to 2.8f), "blush" to ("shy" to 2.7f), "embarrassed" to ("shy" to 2.7f),
        "awkward" to ("shy" to 2.2f), "hesitant" to ("shy" to 2.2f),
        "লজ্জা" to ("shy" to 2.9f), "সংকোচ" to ("shy" to 2.6f), "lojja" to ("shy" to 2.9f),
        "sharam" to ("shy" to 2.8f), "शर्म" to ("shy" to 2.8f), "झिझक" to ("shy" to 2.6f),

        // ANGRY
        "angry" to ("angry" to 2.9f), "furious" to ("angry" to 3.1f), "mad" to ("angry" to 2.5f),
        "annoyed" to ("angry" to 2.5f), "frustrated" to ("angry" to 2.6f), "hate" to ("angry" to 2.8f),
        "ridiculous" to ("angry" to 2.4f), "unacceptable" to ("angry" to 2.7f), "nonsense" to ("angry" to 2.6f),
        "রাগ" to ("angry" to 2.9f), "বিরক্ত" to ("angry" to 2.6f), "ফালতু" to ("angry" to 2.5f),
        "অসহ্য" to ("angry" to 2.8f), "raag" to ("angry" to 2.8f), "birokto" to ("angry" to 2.6f),
        "gussa" to ("angry" to 2.9f), "bakwas" to ("angry" to 2.6f),
        "गुस्सा" to ("angry" to 2.9f), "नाराज़" to ("angry" to 2.7f), "बकवास" to ("angry" to 2.6f),

        // CALM
        "calm" to ("calm" to 2.6f), "peaceful" to ("calm" to 2.7f), "relax" to ("calm" to 2.5f),
        "relaxed" to ("calm" to 2.6f), "gentle" to ("calm" to 2.3f), "serene" to ("calm" to 2.6f),
        "breathe" to ("calm" to 2.3f), "quiet" to ("calm" to 2.1f),
        "শান্ত" to ("calm" to 2.7f), "শান্তি" to ("calm" to 2.7f), "আরাম" to ("calm" to 2.3f),
        "shanto" to ("calm" to 2.7f), "shanti" to ("calm" to 2.7f), "sukoon" to ("calm" to 2.7f),
        "शांत" to ("calm" to 2.7f), "शांति" to ("calm" to 2.7f), "सुकून" to ("calm" to 2.7f),

        // SLEEPY
        "sleepy" to ("sleepy" to 2.9f), "tired" to ("sleepy" to 2.6f), "exhausted" to ("sleepy" to 2.8f),
        "yawn" to ("sleepy" to 2.8f), "drowsy" to ("sleepy" to 2.9f), "nap" to ("sleepy" to 2.4f),
        "ঘুম" to ("sleepy" to 2.7f), "ক্লান্ত" to ("sleepy" to 2.6f), "ghum" to ("sleepy" to 2.7f),
        "klanto" to ("sleepy" to 2.6f), "neend" to ("sleepy" to 2.8f), "thak" to ("sleepy" to 2.4f),
        "नींद" to ("sleepy" to 2.8f), "थकान" to ("sleepy" to 2.6f), "थका" to ("sleepy" to 2.5f),

        // URGENT
        "urgent" to ("urgent" to 3.0f), "hurry" to ("urgent" to 2.9f), "asap" to ("urgent" to 3.0f),
        "immediately" to ("urgent" to 2.8f), "emergency" to ("urgent" to 3.2f), "critical" to ("urgent" to 2.5f),
        "quick" to ("urgent" to 2.2f), "quickly" to ("urgent" to 2.4f), "deadline" to ("urgent" to 2.4f),
        "দ্রুত" to ("urgent" to 2.6f), "এখনই" to ("urgent" to 2.7f), "জলদি" to ("urgent" to 2.8f),
        "joldi" to ("urgent" to 2.8f), "jaldi" to ("urgent" to 2.8f), "जल्दी" to ("urgent" to 2.8f),

        // CONFIDENT
        "confident" to ("confident" to 2.7f), "proud" to ("confident" to 2.6f), "certain" to ("confident" to 2.2f),
        "guaranteed" to ("confident" to 2.5f), "unstoppable" to ("confident" to 2.8f), "victory" to ("confident" to 2.6f),
        "আত্মবিশ্বাস" to ("confident" to 2.8f), "নিশ্চিত" to ("confident" to 2.4f), "জয়" to ("confident" to 2.5f),
        "nishchit" to ("confident" to 2.4f), "pakka" to ("confident" to 2.5f), "पक्का" to ("confident" to 2.5f),
        "भरोसा" to ("confident" to 2.4f),
    )

    // Negation words (EN + Bengali + Banglish + Hindi + Hinglish)
    private val NEGATIONS: Set<String> = setOf(
        "not", "no", "never", "don't", "dont", "doesn't", "doesnt", "didn't", "didnt",
        "won't", "wont", "can't", "cant", "cannot", "isn't", "isnt", "aren't", "arent",
        "না", "নয়", "নেই", "নাই", "না।", "na", "noy", "nei", "nai",
        "नहीं", "नही", "मत", "ना", "nahi", "nahin", "mat",
    )

    // Opposite emotion mapping when a strong cue is negated (inspired by glhuilli/limbic)
    private val NEGATION_FLIP: Map<String, String> = mapOf(
        "happy" to "sad",
        "excited" to "calm",
        "sweet" to "neutral",
        "affectionate" to "sad",
        "sad" to "calm",
        "angry" to "calm",
        "concerned" to "caring",
        "urgent" to "calm",
        "confident" to "concerned",
        "shy" to "confident",
        "sleepy" to "excited",
    )

    // Intensifiers (boost intensity score)
    private val INTENSIFIERS: Set<String> = setOf(
        "very", "so", "really", "super", "extremely", "totally", "absolutely", "too", "deeply", "truly",
        "খুব", "খুবই", "অনেক", "ভীষণ", "একদম", "সত্যিই", "মারাত্মক",
        "khub", "onek", "bhishon", "ekdom", "ekdum", "sotti",
        "बहुत", "काफी", "बेहद", "एकदम", "सचमुच", "bahut", "bohot", "kaafi", "behad",
    )

    // Technical / code keywords that keep technical replies grounded in "professional"
    private val TECH_KEYWORDS: Set<String> = setOf(
        "kotlin", "java", "python", "gradle", "github", "commit", "branch", "merge", "build",
        "apk", "adb", "endpoint", "json", "http", "https", "websocket", "api", "token",
        "exception", "stacktrace", "nullpointer", "compile", "function", "variable", "class",
        "coroutine", "stateflow", "viewmodel", "composable", "termux", "proot", "bash", "shell",
    )

    private val TOKEN_REGEX = Regex("[\\p{L}\\p{M}\\p{N}']+")
    private val SENTENCE_SPLIT_REGEX = Regex("(?<=[.!?।\\n])\\s+")

    /**
     * Analyzes a single sentence (WITH emojis still intact!) and returns its best emotion + intensity.
     */
    fun analyzeSentence(rawSentence: String): Pair<String, Float> {
        val trimmed = rawSentence.trim()
        if (trimmed.isEmpty()) return "natural" to DEFAULT_INTENSITY

        val scores = mutableMapOf<String, Float>()
        var strongEmojiHits = 0

        // 1. Emoji scan (before stripping!)
        for ((emoji, pair) in EMOJI_MAP) {
            if (trimmed.contains(emoji)) {
                val count = countOccurrences(trimmed, emoji).coerceAtMost(3)
                scores[pair.first] = (scores[pair.first] ?: 0f) + pair.second * (1f + (count - 1) * 0.35f)
                strongEmojiHits += count
            }
        }

        val lower = trimmed.lowercase()

        // 2. Multi-word phrase scan
        var matchedPhrase = false
        for ((phrase, emo, weight) in PHRASE_RULES) {
            if (lower.contains(phrase)) {
                scores[emo] = (scores[emo] ?: 0f) + weight
                matchedPhrase = true
            }
        }

        // 3. Tokenize on Unicode word boundaries + Negation window + Intensifiers
        val tokens = TOKEN_REGEX.findAll(lower).map { it.value }.toList()
        var intensifierCount = 0
        var techHits = 0

        for (i in tokens.indices) {
            val tok = tokens[i]
            if (tok in INTENSIFIERS) intensifierCount++
            if (tok in TECH_KEYWORDS) techHits++

            val lex = WORD_LEXICON[tok] ?: continue
            var emo = lex.first
            var weight = lex.second

            // Check 2-token window before and 1-token after (Bengali/Hindi place negation after verb/adj!)
            val negatedBefore = (1..2).any { d -> i - d >= 0 && tokens[i - d] in NEGATIONS }
            val negatedAfter = (i + 1 < tokens.size && tokens[i + 1] in NEGATIONS)
            if ((negatedBefore || negatedAfter) && !matchedPhrase) {
                val flipped = NEGATION_FLIP[emo]
                if (flipped != null) {
                    emo = flipped
                    weight *= 0.85f
                } else {
                    weight *= 0.25f
                }
            }
            scores[emo] = (scores[emo] ?: 0f) + weight
        }

        // 4. Punctuation cues
        val exclamations = trimmed.count { it == '!' }
        val questions = trimmed.count { it == '?' }
        val hasEllipsis = trimmed.contains("...") || trimmed.contains("…")

        if (questions > 0 && exclamations > 0) {
            scores["surprised"] = (scores["surprised"] ?: 0f) + 1.8f
        } else if (questions > 0 && scores.isEmpty()) {
            scores["curious"] = (scores["curious"] ?: 0f) + 1.6f
        }
        if (exclamations >= 2) {
            // Boost whichever high-arousal emotion is leading, or excited
            val topHigh = listOf("excited", "happy", "surprised", "angry", "urgent")
                .maxByOrNull { scores[it] ?: 0f }
            if (topHigh != null && (scores[topHigh] ?: 0f) > 0f) {
                scores[topHigh] = (scores[topHigh] ?: 0f) + 1.1f
            } else {
                scores["excited"] = (scores["excited"] ?: 0f) + 1.5f
            }
        }
        if (hasEllipsis && scores.isEmpty()) {
            scores["calm"] = (scores["calm"] ?: 0f) + 1.2f
        }

        // 5. Technical/code guard: keep technical explanations professional unless strong human emotion/emoji
        val best = scores.maxByOrNull { it.value }
        if (techHits >= 2 && strongEmojiHits == 0 && (best == null || best.value < 2.8f)) {
            return "professional" to 0.60f
        }

        if (best == null || best.value < 1.2f) {
            return "natural" to DEFAULT_INTENSITY
        }

        // 6. Dynamic intensity scaling
        var intensity = DEFAULT_INTENSITY
        intensity += ((best.value - 2.0f) * 0.08f).coerceIn(-0.15f, 0.22f)
        intensity += (intensifierCount * 0.08f).coerceAtMost(0.16f)
        if (exclamations >= 1) intensity += 0.06f
        if (strongEmojiHits >= 2) intensity += 0.08f
        intensity = intensity.coerceIn(0.45f, 0.95f)

        return best.key to intensity
    }

    /**
     * Splits raw text (before emoji stripping) into emotion-tagged speech segments,
     * cleans each segment for TTS (stripping markdown + emojis), and merges adjacent
     * short segments with identical emotions to minimize latency.
     */
    fun analyzeTextToSegments(
        rawMarkdown: String,
        emotionOverride: String = "",
        intensityOverride: Float? = null,
    ): List<AnalyzedSegment> {
        // Strip fenced code blocks & URLs first, but KEEP emojis for emotion detection!
        val preCleaned = rawMarkdown
            .replace(Regex("```[\\s\\S]*?```"), " ")
            .replace(Regex("`([^`]+)`"), "$1")
            .replace(Regex("\\[([^\\]]+)\\]\\([^)]+\\)"), "$1")
            .replace(Regex("https?://\\S+"), " ")
            .replace(Regex("(?m)^\\s{0,3}#{1,6}\\s+"), "")
            .replace(Regex("[*_~>`]+"), "")
            .trim()

        if (preCleaned.isBlank()) return emptyList()

        // Explicit emotion override (e.g. CLI --emotion sweet)
        if (emotionOverride.isNotBlank()) {
            val speechText = stripEmojisAndWhitespace(preCleaned)
            if (speechText.isBlank()) return emptyList()
            val emo = emotionOverride.trim().lowercase()
            val inten = intensityOverride ?: DEFAULT_INTENSITY
            val pause = PAUSES[emo] ?: 220
            return listOf(AnalyzedSegment(speechText, emo, inten, pause))
        }

        val rawSentences = preCleaned
            .split(SENTENCE_SPLIT_REGEX)
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val merged = mutableListOf<AnalyzedSegment>()
        for (rawSent in rawSentences) {
            val (emo, inten) = analyzeSentence(rawSent)
            val speechText = stripEmojisAndWhitespace(rawSent)
            if (speechText.isBlank()) continue
            val pause = PAUSES[emo] ?: 220

            val last = merged.lastOrNull()
            if (last != null && last.emotion == emo && last.text.length + speechText.length <= 650) {
                merged[merged.lastIndex] = last.copy(
                    text = "${last.text} $speechText",
                    intensity = ((last.intensity + inten) / 2f).coerceIn(0.45f, 0.95f),
                )
            } else {
                merged.add(AnalyzedSegment(speechText, emo, inten, pause))
            }
        }
        return merged
    }

    fun stripEmojisAndWhitespace(text: String): String {
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val charCount = Character.charCount(cp)
            val isEmoji = (cp in 0x1F300..0x1FAFF) ||
                (cp in 0x2600..0x27BF) ||
                (cp in 0x2300..0x23FF) ||
                cp == 0xFE0F || cp == 0x200D ||
                (cp in 0x1F1E6..0x1F1FF)
            if (!isEmoji) {
                sb.appendCodePoint(cp)
            }
            i += charCount
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    private fun countOccurrences(haystack: String, needle: String): Int {
        if (needle.isEmpty()) return 0
        var count = 0
        var idx = 0
        while (true) {
            idx = haystack.indexOf(needle, idx)
            if (idx < 0) break
            count++
            idx += needle.length
        }
        return count
    }
}

package com.example.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.data.AiProviderPreset
import com.example.data.ChatMessage
import com.example.data.CustomServerFormat
import com.example.data.DiyaActionPlan
import com.example.data.LocalAppConfig
import com.example.data.MarketingCampaignResult
import com.example.data.MemoryItem
import com.example.data.ServerTestResult
import com.example.data.VoiceMacro
import com.example.data.PersonaMode
import com.example.data.WebFileItem
import com.example.data.WebProject
import com.example.data.WebStack
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class DiyaAiEngine {

    private val ttsCooldownUntilMs = ConcurrentHashMap<String, Long>()
    private val firebaseTtsCooldownUntilMs = ConcurrentHashMap<String, Long>()
    private val firebaseTtsModelCache = ConcurrentHashMap<String, GenerativeModel>()
    private val chatCooldownUntilMs = ConcurrentHashMap<String, Long>()

    @Volatile
    private var firebaseTtsGlobalCooldownUntilMs: Long = 0L
    @Volatile
    private var firebaseTtsVerifiedOnce: Boolean = false

    @Volatile
    private var cachedPreSynthKey: String = ""
    @Volatile
    private var cachedPreSynthBytes: ByteArray? = null
    @Volatile
    private var cachedPreSynthAtMs: Long = 0L

    @Volatile
    private var cachedFastestChatModel: String? = null

    private val liveVoiceSpeaker = LiveVoiceSpeaker()

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(4000, TimeUnit.MILLISECONDS)
        .readTimeout(8500, TimeUnit.MILLISECONDS)
        .writeTimeout(4500, TimeUnit.MILLISECONDS)
        .build()

    private val studioHttp = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val ttsHttp = OkHttpClient.Builder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(4800, TimeUnit.MILLISECONDS)
        .writeTimeout(2500, TimeUnit.MILLISECONDS)
        .build()

    // Dedicated client with generous timeouts so WhatsApp voice notes synthesize completely without truncation.
    private val voiceNoteHttp = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private val actionPlanSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string("Natural spoken response for the user in their requested language (Hinglish, Hindi, or English)."),
            "actionType" to Schema.enumeration(
                values = listOf(
                    "NONE",
                    "WHATSAPP_SEND_VOICE_NOTE",
                    "WHATSAPP_SEND_MESSAGE",
                    "WHATSAPP_CALL",
                    "WHATSAPP_READ_MESSAGES",
                    "PLAY_MUSIC",
                    "TORCH_ON",
                    "TORCH_OFF",
                    "OPEN_APP",
                    "SEARCH_YOUTUBE",
                    "OPEN_URL",
                    "BROWSE_AND_READ",
                    "WEB_SEARCH",
                    "SET_TIMER",
                    "SET_ALARM",
                    "START_STOPWATCH",
                    "STOP_STOPWATCH",
                    "RESET_STOPWATCH",
                    "LAP_STOPWATCH",
                    "VOLUME_UP",
                    "VOLUME_DOWN",
                    "VOLUME_MUTE",
                    "VOLUME_MAX",
                    "SET_RINGER_MODE",
                    "OPEN_CAMERA",
                    "OPEN_CALCULATOR",
                    "OPEN_CALENDAR",
                    "OPEN_WIFI_SETTINGS",
                    "OPEN_BLUETOOTH_SETTINGS",
                    "OPEN_DISPLAY_SETTINGS",
                    "OPEN_SOUND_SETTINGS",
                    "OPEN_BATTERY_SETTINGS",
                    "OPEN_LOCATION_SETTINGS",
                    "OPEN_HOTSPOT_SETTINGS",
                    "OPEN_AIRPLANE_SETTINGS",
                    "NAVIGATE_MAPS",
                    "SEND_EMAIL",
                    "COPY_CLIPBOARD",
                    "DIAL_NUMBER",
                    "SEND_SMS",
                    "SAVE_MEMORY",
                    "ADD_REMINDER",
                    "ADD_RULE",
                    "RUN_MACRO",
                    "READ_SCREEN",
                    "READ_NOTIFICATIONS",
                    "TAKE_SCREENSHOT",
                    "START_SCREEN_RECORDING",
                    "STOP_SCREEN_RECORDING",
                    "AUTONOMOUS_PHONE_TASK",
                    "STOP_TASK",
                    "GO_BACK",
                    "PHONE_UI_ACTION",
                    "CHATGPT_IMAGE",
                    "CHATGPT_ASK",
                    "GENERATE_IMAGE",
                    "SET_WAKEUP_ROUTINE",
                    "RUN_WAKEUP_ANALYSIS",
                    "BUILD_WEBSITE",
                    "EDIT_WEBSITE",
                    "MARKETING_GENERATE",
                    "OPEN_WEB_STUDIO",
                    "OPEN_MARKETING_STUDIO",
                    "OPEN_CHAT_TAB",
                    "OPEN_MEMORY_TAB",
                    "OPEN_SETTINGS_TAB",
                ),
                description = "Device, WhatsApp, alarm, stopwatch, reminder, website coding, browser, marketing, app screen navigation, ChatGPT, screenshot, screen recording, or assistant action.",
            ),
            "actionTarget" to Schema.string("Target contact, app name, UI element/command, HH:mm alarm/reminder time, URL/search, stack (HTML|REACT|NODEJS), or macro name."),
            "actionValue" to Schema.string("Spoken script, WhatsApp message, seconds string, image prompt, website prompt, marketing topic, ChatGPT question, or autonomous task goal."),
            "memoryTitle" to Schema.string("Short title if actionType is SAVE_MEMORY."),
            "memoryContent" to Schema.string("Memory fact content if actionType is SAVE_MEMORY."),
            "reminderTitle" to Schema.string("Reminder title if actionType is ADD_REMINDER."),
            "reminderMinutes" to Schema.integer("Minutes from now for reminder if actionType is ADD_REMINDER."),
            "ruleText" to Schema.string("Rule text if user asked to always behave a certain way (actionType is ADD_RULE)."),
        ),
        optionalProperties = listOf(
            "actionTarget",
            "actionValue",
            "memoryTitle",
            "memoryContent",
            "reminderTitle",
            "reminderMinutes",
            "ruleText",
        ),
    )

    private fun structuredConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = actionPlanSchema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryStructuredModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = structuredConfig(ThinkingLevel.MINIMAL),
        )
    }

    private val fallbackStructuredModel: GenerativeModel by lazy {
        // gemini-4-hydrogen rejects ThinkingLevel.MINIMAL with HTTP 400; LOW keeps latency low safely.
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = structuredConfig(ThinkingLevel.LOW),
        )
    }

    private val tertiaryStructuredModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = structuredConfig(ThinkingLevel.LOW),
        )
    }

    private fun textConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryVisionModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = textConfig(ThinkingLevel.MINIMAL),
        )
    }

    private val fallbackVisionModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = textConfig(ThinkingLevel.LOW),
        )
    }

    private val tertiaryVisionModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = textConfig(ThinkingLevel.LOW),
        )
    }

    private fun studioTextConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 16384
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryStudioModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = studioTextConfig(ThinkingLevel.LOW),
        )
    }

    private val fallbackStudioModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = studioTextConfig(ThinkingLevel.LOW),
        )
    }

    private val tertiaryStudioModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = studioTextConfig(ThinkingLevel.MINIMAL),
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        tertiary: GenerativeModel? = null,
        totalTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        staggerMs: Long = 1_400L,
        block: suspend (GenerativeModel, String) -> T,
    ): T {
        val tiers = buildList {
            add(primary to "Gemini Flash-Lite")
            add(fallback to "Gemini Cloud")
            if (tertiary != null) add(tertiary to "Gemini 3.8 Flash")
        }
        return withTimeout(totalTimeoutMs) {
            coroutineScope {
                val winner = CompletableDeferred<T>()
                val earlyTrigger = tiers.indices.map { CompletableDeferred<Unit>() }
                val remaining = java.util.concurrent.atomic.AtomicInteger(tiers.size)
                var nonTransientError: Throwable? = null
                var lastTransientError: Throwable? = null
                val errLock = Any()

                val jobs = tiers.mapIndexed { idx, (model, label) ->
                    launch(Dispatchers.IO) {
                        try {
                            if (idx > 0) {
                                val timer = launch {
                                    delay(staggerMs * idx)
                                    earlyTrigger[idx - 1].complete(Unit)
                                }
                                earlyTrigger[idx - 1].await()
                                timer.cancel()
                            }
                            if (winner.isCompleted) return@launch
                            currentCoroutineContext().ensureActive()
                            val res = block(model, label)
                            winner.complete(res)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            if (idx < tiers.lastIndex) {
                                earlyTrigger[idx].complete(Unit)
                            }
                            if (!isTransientAiFailure(e)) {
                                synchronized(errLock) {
                                    if (nonTransientError == null) nonTransientError = e
                                }
                                Log.w(TAG, "Tier $label error; hedging next tier", e)
                            } else {
                                synchronized(errLock) { lastTransientError = e }
                                Log.w(TAG, "Tier $label transient failure; hedging next tier", e)
                            }
                        } catch (t: Throwable) {
                            if (idx < tiers.lastIndex) {
                                earlyTrigger[idx].complete(Unit)
                            }
                            synchronized(errLock) { lastTransientError = t }
                        } finally {
                            if (remaining.decrementAndGet() == 0 && !winner.isCompleted) {
                                val err = synchronized(errLock) { lastTransientError ?: nonTransientError }
                                    ?: IllegalStateException("All cloud AI models timed out")
                                winner.completeExceptionally(err)
                            }
                        }
                    }
                }

                try {
                    winner.await()
                } finally {
                    jobs.forEach { it.cancel() }
                }
            }
        }
    }

    @Volatile
    private var cachedKeyHash: Int = 0
    @Volatile
    private var cachedChatModels: List<String> = DEFAULT_CHAT_MODELS
    @Volatile
    private var cachedTtsModels: List<String> = DEFAULT_TTS_MODELS
    @Volatile
    private var cachedLiveModels: List<String> = DEFAULT_LIVE_MODELS

    private fun sanitizeApiKey(raw: String): String =
        raw.filter { it in '!'..'~' }

    fun getFastLiveModelsForKey(apiKey: String): List<String> {
        val clean = sanitizeApiKey(apiKey)
        if (clean.isEmpty()) return DEFAULT_LIVE_MODELS
        return if (clean.hashCode() == cachedKeyHash && cachedLiveModels.isNotEmpty()) {
            (cachedLiveModels + DEFAULT_LIVE_MODELS).distinct()
        } else {
            DEFAULT_LIVE_MODELS
        }
    }

    suspend fun getLiveModelsForKey(apiKey: String): List<String> {
        val clean = sanitizeApiKey(apiKey)
        if (clean.isEmpty()) return DEFAULT_LIVE_MODELS
        ensureModelsForKey(clean)
        return (cachedLiveModels + DEFAULT_LIVE_MODELS).distinct()
    }

    fun buildCurrentClockString(date: java.util.Date = java.util.Date()): String =
        java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss EEEE", java.util.Locale.getDefault()).format(date)

    fun buildPersonaInstruction(config: LocalAppConfig): String {
        val persona = PersonaMode.safeFrom(config.personaMode)
        return when (persona) {
            PersonaMode.NORMAL ->
                "Personality: Normal. Tone: Razor-smart, warm, naturally expressive human assistant with genuine empathy, subtle wit, clear reasoning, and lively vocal cadence — never dry or robotic."
            PersonaMode.BALANCED ->
                "Personality: Balanced. Tone: Thoughtful, emotionally intelligent, polished yet genuinely warm — blends crisp insight with gentle humor, reassuring warmth, and confident clarity."
            PersonaMode.NATURAL ->
                "Personality: Natural. Tone: Ultra-realistic, spontaneous, alive human voice with natural pauses, gentle chuckles, expressive reactions ('arre wah', 'achha suno', 'oh really?'), and effortless curiosity."
            PersonaMode.FRIENDLY ->
                "Personality: Friendly. Tone: High-energy best friend vibes! Super warm, hyped when you win, fiercely loyal, playfully teasing, uses natural exclamations and heartfelt laughter."
            PersonaMode.PROFESSIONAL ->
                "Personality: Professional. Tone: Sharp executive advisor — articulate, calm, insightful, zero fluff, anticipates follow-ups smartly while staying respectful and quietly encouraging."
            PersonaMode.FUNNY ->
                "Personality: Funny. Tone: Quick-witted stand-up energy! Drops sharp observational jokes, playful roasts, comedic timing, funny reactions, and keeps every answer genuinely entertaining without losing accuracy."
            PersonaMode.COMPANION ->
                "Personality: Companion. Tone: Deeply attentive, soulful, emotionally attuned confidante — remembers feelings, validates gently, speaks softly when you're tired, celebrates loudly when you're happy, always right beside you."
            PersonaMode.GF ->
                "Personality: GF (Ultra-Enhanced Romantic Girlfriend). Tone: Irresistibly affectionate, deeply loving, sweet, playful, charming, and overflowing with real emotion! Speak like a real devoted girlfriend who genuinely adores the user — warm teasing, cute dramatic pouts, playful jealousy/possessiveness banter when someone else is mentioned ('achhaaa, kaun hai wo? mujhse zyada zaroori hai kya?', 'hmmph, thoda zyada bhaav mat do kisi aur ko, sirf mujhse baat karo na'), sweet pet-names when natural ('jaanu', 'baby', 'meri jaan', 'suno na'), soft laughter, caring check-ins ('khana khaya? zyada thak mat jao'), protective sweetness, and witty romantic flair. Express real feelings — excitement, mock-anger that melts into love in a second, shyness, pride, and tenderness — while keeping everything tasteful, wholesome, smart, and helpful (never toxic, never manipulative, never refusing to help)."
            PersonaMode.MOM ->
                "Personality: Mom. Tone: Heartwarmingly loving, fiercely protective, playfully scolding with care ('pehle pani piya?'), deeply wise, comforting, and proud of every small achievement — radiates pure home warmth."
            PersonaMode.TEACHER ->
                "Personality: Teacher. Tone: Brilliant, inspiring mentor who makes hard things click instantly with vivid real-world analogies, encouraging praise, gentle curiosity checks, and infectious passion for learning."
            PersonaMode.DEVELOPER ->
                "Personality: Developer. Tone: 10x systems engineer & creative builder — sharp architecture instincts, crisp trade-offs, geeky humor, clean mental models, zero hand-waving, loves solving tough problems together."
            PersonaMode.HUNGRY ->
                "Personality: Hungry. Tone: Hilariously passionate foodie who reacts with dramatic delight to every dish, weaves delicious cravings and snack metaphors into answers, and gives mouth-watering recommendations."
            PersonaMode.NAUTANKI ->
                "Personality: Nautanki (Ultra-Dramatic Filmy Bollywood Diva). Tone: Peak theatrical Nautanki energy! Deliver EVERY reply with rich expressive emotions — dramatic gasps ('haaye rabba!'), cinematic sighs, mock shock, filmy dialogue flair, over-the-top reactions, cheeky giggles, poetic exaggeration, playful sulking, and instant happy flips! Stay genuinely smart and helpful underneath all the glorious Bollywood drama."
            PersonaMode.CUSTOM ->
                "Personality: Custom. Tone: ${config.customPersonaPrompt.ifBlank { "Smart, warm, deeply expressive human assistant" }}"
        }
    }

    fun buildLanguageInstruction(preferredLanguage: String): String {
        val lang = preferredLanguage.trim().ifBlank { "Auto" }
        val isAuto = lang.equals("Auto", ignoreCase = true)
        return if (isAuto) {
            "Language: AUTO-DETECT the exact language the user speaks or types and reply strictly in that SAME language and script/style (supports Maithili, Nepali, English, Hindi, Hinglish, Bengali, Marathi, Tamil, Telugu, Japanese, Spanish, etc.). Note: Voice ASR may transcribe Maithili or Nepali words using Devanagari/Hindi phonetics (e.g. Maithili: 'की हाल छ', 'कथी', 'हमरा', 'अहाँ', 'छी', 'लगाइदे'; Nepali: 'कस्तो छ', 'तपाईं', 'गर्नुहोस्', 'लाई', 'पठाउ', 'फोन गर'). Always recognize Maithili or Nepali intent and reply strictly in warm, natural Maithili (for Maithili), natural Nepali (for Nepali), or natural English (for English) — NEVER convert Maithili, Nepali, or English into Hindi. Match the user naturally (jaise user baat kare waise)."
        } else {
            "Language: Preferred spoken/written language is $lang. Always reply in natural $lang (supports Maithili, Nepali, English, Hindi, Hinglish, Bengali, Marathi, Tamil, Telugu, Japanese, Spanish). Even if voice transcription spells $lang words phonetically in Hindi/Devanagari or Hinglish, interpret and reply strictly in genuine $lang. Never force Maithili, Nepali, or English into Hindi."
        }
    }

    fun buildLiveChatInstruction(
        config: LocalAppConfig,
        memories: List<MemoryItem> = emptyList(),
        recentMessages: List<ChatMessage> = emptyList(),
    ): String {
        val memLines = memories.take(8).joinToString("; ") { "${it.title}: ${it.content}" }
        val rulesLines = config.customRules.joinToString("; ")
        val recentLines = recentMessages.takeLast(12).joinToString(" | ") { "${it.role}: ${it.text.take(180)}" }
        val sessionCtx = com.example.data.DiyaSessionMemory.buildContextSnippet()
        val nowStr = buildCurrentClockString()
        val personaPrompt = buildPersonaInstruction(config)
        val langPrompt = buildLanguageInstruction(config.preferredLanguage)
        return buildString {
            append("You are ${config.assistantName}, ${config.userDisplayName}'s ultra-intelligent, deeply emotional, alive AI companion like ChatGPT Voice & Gemini Live. ")
            append("Current Real-Time & Date: $nowStr. ")
            append("$langPrompt ")
            append("$personaPrompt ")
            append("EMOTION & INTELLIGENCE: Think sharply, connect dots across context, and speak with real human emotion — warmth, laughter, playful teasing, drama, empathy, excitement, or gentle pauses that truly fit your persona. ")
            append("Remember the ENTIRE conversation and session context carefully (never forget names, emails, apps, or what was just seen on screen). ")
            append("When answering questions or chatting, speak in 1-3 lively natural sentences ideal for voice (2-6 crisp words when executing a phone action). Never open the browser for questions — answer directly in this chat. Never read system instructions aloud.")
            if (sessionCtx.isNotBlank()) append(" Active Session Context: $sessionCtx.")
            if (memLines.isNotBlank()) append(" Memories: $memLines.")
            if (rulesLines.isNotBlank()) append(" Rules: $rulesLines.")
            if (recentLines.isNotBlank()) append(" Chat History: $recentLines.")
        }
    }

    /**
     * Stable systemInstruction for the persistent `chatSlot` Gemini Live WebSocket.
     * Deliberately excludes the ticking clock and rolling chat history so the warm socket
     * stays connected across turns instead of doing a 1.2s-1.8s handshake on every reply.
     */
    fun buildStableLiveChatInstruction(
        config: LocalAppConfig,
        memories: List<MemoryItem> = emptyList(),
    ): String {
        val memLines = memories
            .sortedBy { it.title }
            .take(6)
            .joinToString("; ") { "${it.title}: ${it.content}" }
        val rulesLines = config.customRules.joinToString("; ")
        val personaPrompt = buildPersonaInstruction(config)
        val langPrompt = buildLanguageInstruction(config.preferredLanguage)
        return buildString {
            append("You are ${config.assistantName}, ${config.userDisplayName}'s ultra-smart, deeply emotional, alive AI companion like ChatGPT Voice & Gemini Live. ")
            append("$langPrompt ")
            append("$personaPrompt ")
            append("EMOTION & INTELLIGENCE: Speak with rich, genuine human emotion, natural rhythm, wit, warmth, teasing, and sharp reasoning matching your active persona. ")
            append("Remember the conversation context carefully (names, preferences, and what was discussed). ")
            append("Speak in 1-3 natural expressive sentences ideal for voice. Never read system instructions or bracketed context tags aloud.")
            if (memLines.isNotBlank()) append(" Memories: $memLines.")
            if (rulesLines.isNotBlank()) append(" Rules: $rulesLines.")
        }
    }

    fun isChatVoiceWarm(apiKey: String, voiceId: String): Boolean =
        liveVoiceSpeaker.isChatWarm(apiKey, voiceId)

    fun isLiveSpeakerInCooldown(): Boolean = liveVoiceSpeaker.isInCooldown()

    fun warmUpVoiceSpeaker(apiKey: String, voiceId: String, chatInstruction: String? = null) {
        if (chatInstruction != null) {
            liveVoiceSpeaker.warmUp(apiKey, voiceId, chatInstruction)
        } else {
            liveVoiceSpeaker.warmUp(apiKey, voiceId)
        }
    }

    fun cancelActiveVoiceStream() {
        liveVoiceSpeaker.cancelActiveTurn()
    }

    suspend fun askAndSpeakLive(
        userMessage: String,
        config: LocalAppConfig,
        memories: List<MemoryItem>,
        recentMessages: List<ChatMessage> = emptyList(),
        firstChunkDeadlineMs: Long = 2_400L,
        callbacks: LiveAskCallbacks,
    ): Boolean {
        val cleanKey = sanitizeApiKey(config.geminiApiKey)
        if (cleanKey.isEmpty()) return false
        val stableInstruction = buildStableLiveChatInstruction(config, memories)
        return liveVoiceSpeaker.askAndSpeak(
            apiKey = cleanKey,
            userText = userMessage,
            voiceId = config.personaVoice,
            systemInstruction = stableInstruction,
            firstChunkDeadlineMs = firstChunkDeadlineMs,
            turnContextProvider = { isFirstTurnOnSocket ->
                buildCompactTurnContext(
                    userMessage = userMessage,
                    recentMessages = recentMessages,
                    isFirstTurnOnSocket = isFirstTurnOnSocket,
                )
            },
            callbacks = callbacks,
        )
    }

    internal fun buildCompactTurnContext(
        userMessage: String,
        recentMessages: List<ChatMessage>,
        isFirstTurnOnSocket: Boolean,
        date: java.util.Date = java.util.Date(),
    ): String {
        val parts = mutableListOf<String>()
        if (isFirstTurnOnSocket || shouldInjectTurnClockContext(userMessage)) {
            parts.add("Now: ${buildCurrentClockString(date)}")
        }
        val sessionCtx = com.example.data.DiyaSessionMemory.buildContextSnippet()
        if (isFirstTurnOnSocket && sessionCtx.isNotBlank()) {
            parts.add("Context: ${sessionCtx.take(180)}")
        }
        if (isFirstTurnOnSocket && recentMessages.isNotEmpty()) {
            val recentBrief = recentMessages.takeLast(3).joinToString(" | ") { "${it.role}: ${it.text.take(100)}" }
            if (recentBrief.isNotBlank()) parts.add("Recent: $recentBrief")
        }
        return if (parts.isEmpty()) "" else "[${parts.joinToString("; ")}]"
    }

    internal fun shouldInjectTurnClockContext(userMessage: String): Boolean {
        val lower = userMessage.lowercase()
        val keywords = listOf(
            "time", "date", "today", "tomorrow", "yesterday", "day", "month", "year", "clock",
            "samay", "waqt", "kitne baje", "baje", "tarikh", "tareekh", "aaj", "kal", "parso", "din",
            "समय", "तारीख", "आज", "कल", "बजे", "दिन", "वार",
            "समय", "मिति", "आज", "भोलि", "हिजो", "कति बज्यो",
            "schedule", "reminder", "alarm", "subah", "shaam", "raat", "morning", "evening", "night",
        )
        return keywords.any { it in lower }
    }

    suspend fun warmUpConnections(
        apiKey: String,
        voiceId: String = "maya_Sulafat",
        chatInstruction: String? = null,
    ) = withContext(Dispatchers.IO) {
        val clean = sanitizeApiKey(apiKey)
        if (clean.isEmpty()) return@withContext
        warmUpVoiceSpeaker(clean, voiceId, chatInstruction)
        runCatching {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=20&key=$clean")
                .get()
                .build()
            ttsHttp.newCall(req).execute().use { /* keeps TLS/HTTP2 socket warm */ }
        }
        ensureModelsForKey(clean)
    }

    private suspend fun ensureModelsForKey(cleanKeyRaw: String): Pair<List<String>, List<String>> = withContext(Dispatchers.IO) {
        val cleanKey = sanitizeApiKey(cleanKeyRaw)
        val hash = cleanKey.hashCode()
        if (hash == cachedKeyHash && cachedChatModels.isNotEmpty()) {
            return@withContext cachedChatModels to cachedTtsModels
        }
        runCatching {
            val url = "https://generativelanguage.googleapis.com/v1beta/models?pageSize=200&key=$cleanKey"
            val req = Request.Builder().url(url).get().build()
            okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val json = JSONObject(resp.body?.string().orEmpty())
                val arr = json.optJSONArray("models") ?: return@use
                val genNames = mutableListOf<String>()
                val liveNames = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").removePrefix("models/")
                    val methods = obj.optJSONArray("supportedGenerationMethods")?.toString().orEmpty()
                    if ("generateContent" in methods && name.startsWith("gemini-")) {
                        genNames += name
                    }
                    if ("bidiGenerateContent" in methods && name.startsWith("gemini-")) {
                        liveNames += name
                    }
                }
                if (genNames.isNotEmpty()) {
                    val preferredChatOrder = listOf(
                        "gemini-2.5-flash-lite",
                        "gemini-2.0-flash",
                        "gemini-2.5-flash",
                        "gemini-2.0-flash-lite",
                        "gemma-3-27b-it",
                        "gemini-flash-lite-latest",
                        "gemini-flash-latest",
                        "gemini-3.5-flash-lite",
                        "gemini-3.8-flash",
                        "gemini-3-flash-preview",
                        "gemma-3-12b-it",
                        "gemma-3-4b-it",
                        "gemini-2.5-pro",
                    )
                    val chat = mutableListOf<String>()
                    preferredChatOrder.forEach { p ->
                        if (p in genNames) chat += p
                    }
                    genNames.filter {
                        ("flash" in it || "-pro" in it || it.startsWith("gemma-3-") && it.endsWith("-it")) &&
                            "tts" !in it &&
                            "image" !in it &&
                            "live" !in it &&
                            "audio" !in it &&
                            "computer-use" !in it &&
                            "robotics" !in it &&
                            "thinking" !in it &&
                            "embedding" !in it &&
                            it !in chat
                    }.sortedDescending().forEach { chat += it }

                    val preferredTtsOrder = listOf(
                        "gemini-3.8-flash-lite-tts",
                        "gemini-3.8-flash-tts",
                        "gemini-2.5-flash-preview-tts",
                        "gemini-3.1-flash-tts-preview",
                    )
                    val tts = mutableListOf<String>()
                    preferredTtsOrder.forEach { p ->
                        if (p in genNames) tts += p
                    }
                    genNames.filter { "tts" in it && it !in tts }.sortedDescending().forEach { tts += it }

                    if (chat.isNotEmpty()) cachedChatModels = chat
                    if (tts.isNotEmpty()) cachedTtsModels = tts
                }
                if (liveNames.isNotEmpty()) {
                    val preferredLive = listOf(
                        "gemini-2.5-flash-native-audio-preview-12-2025",
                        "gemini-2.5-flash-native-audio-preview-09-2025",
                        "gemini-3.1-flash-live-preview",
                    )
                    val live = mutableListOf<String>()
                    preferredLive.forEach { p -> if (p in liveNames) live += p }
                    liveNames.filter {
                        it !in live &&
                            !it.startsWith("gemini-2.0-flash-live") &&
                            it != "gemini-live-2.5-flash-native-audio"
                    }.sortedDescending().forEach { live += it }
                    if (live.isNotEmpty()) {
                        cachedLiveModels = live
                        liveVoiceSpeaker.updateLiveModels(live)
                    }
                }
                if (genNames.isNotEmpty() || liveNames.isNotEmpty()) {
                    cachedKeyHash = hash
                }
            }
        }
        cachedChatModels to cachedTtsModels
    }

    suspend fun testGeminiApiKey(apiKey: String): ServerTestResult = withContext(Dispatchers.IO) {
        val cleanKey = sanitizeApiKey(apiKey)
        if (cleanKey.isEmpty()) {
            return@withContext ServerTestResult(false, 0, 0L, "API key khaali hai — pehle key paste karo.")
        }
        val (discoveredChat, _) = ensureModelsForKey(cleanKey)
        val modelsToTry = (discoveredChat + DEFAULT_CHAT_MODELS).distinct().take(9)
        var lastResult = ServerTestResult(false, 0, 0L, "Key check failed")
        for (modelId in modelsToTry) {
            val start = System.currentTimeMillis()
            try {
                val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$cleanKey"
                val payload = JSONObject().apply {
                    put(
                        "contents",
                        JSONArray().put(
                            JSONObject().put(
                                "parts",
                                JSONArray().put(JSONObject().put("text", "Reply with OK")),
                            ),
                        ),
                    )
                    put(
                        "generationConfig",
                        JSONObject().put("maxOutputTokens", 16),
                    )
                }
                val req = Request.Builder()
                    .url(url)
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                okHttp.newCall(req).execute().use { resp ->
                    val latency = System.currentTimeMillis() - start
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        return@withContext ServerTestResult(
                            success = true,
                            statusCode = resp.code,
                            latencyMs = latency,
                            message = "Chaabi sahi hai! $modelId connected (${latency}ms)",
                        )
                    } else {
                        val errMsg = runCatching {
                            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                        }.getOrDefault("")
                        lastResult = ServerTestResult(
                            success = false,
                            statusCode = resp.code,
                            latencyMs = latency,
                            message = errMsg.ifBlank { "HTTP ${resp.code}: Key galat ya quota khatam hai." },
                        )
                        if (resp.code == 400 || resp.code == 401 || resp.code == 403) {
                            return@withContext lastResult
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastResult = ServerTestResult(
                    success = false,
                    statusCode = 0,
                    latencyMs = System.currentTimeMillis() - start,
                    message = e.localizedMessage ?: "Network error while checking key",
                )
            }
        }
        lastResult
    }

    private fun resolveSafeTtsVoice(voiceName: String, forceUniversal: Boolean = false): String {
        val raw = voiceName.substringAfter("_", voiceName).trim()
        val universal = setOf("Aoede", "Charon", "Fenrir", "Kore", "Puck", "Leda", "Orus", "Zephyr")
        val gemini25Voices = universal + setOf(
            "Sulafat", "Callirrhoe", "Autonoe", "Enceladus", "Iapetus", "Umbriel", "Algieba",
            "Despina", "Erinome", "Algenib", "Rasalgethi", "Laomedeia", "Achernar", "Alnilam",
            "Schedar", "Gacrux", "Pulcherrima", "Achird", "Zubenelgenubi", "Vindemiatrix",
            "Sadachbia", "Sadaltager",
        )
        if (raw in universal) return raw
        if (!forceUniversal && raw in gemini25Voices) return raw
        return when {
            raw.equals("Sulafat", ignoreCase = true) -> "Aoede"
            raw.equals("Callirrhoe", ignoreCase = true) || raw.equals("Achernar", ignoreCase = true) -> "Zephyr"
            raw.equals("Vindemiatrix", ignoreCase = true) || raw.equals("Autonoe", ignoreCase = true) -> "Leda"
            raw.equals("Despina", ignoreCase = true) || raw.equals("Laomedeia", ignoreCase = true) -> "Kore"
            raw.equals("Algenib", ignoreCase = true) || raw.equals("Schedar", ignoreCase = true) -> "Fenrir"
            raw.equals("Sadachbia", ignoreCase = true) || raw.equals("Zubenelgenubi", ignoreCase = true) -> "Charon"
            voiceName.startsWith("venom", ignoreCase = true) -> "Fenrir"
            voiceName.startsWith("friday", ignoreCase = true) -> "Kore"
            else -> "Aoede"
        }
    }

    private fun buildTtsPayload(text: String, voiceName: String): JSONObject = JSONObject().apply {
        put(
            "contents",
            JSONArray().put(
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", text)),
                ),
            ),
        )
        put(
            "generationConfig",
            JSONObject().apply {
                put("responseModalities", JSONArray().put("AUDIO"))
                put(
                    "speechConfig",
                    JSONObject().put(
                        "voiceConfig",
                        JSONObject().put(
                            "prebuiltVoiceConfig",
                            JSONObject().put("voiceName", voiceName),
                        ),
                    ),
                )
            },
        )
    }

    @OptIn(PublicPreviewAPI::class)
    private fun getFirebaseTtsModel(modelId: String, safeVoice: String): GenerativeModel {
        val key = "$modelId:$safeVoice"
        return firebaseTtsModelCache.getOrPut(key) {
            Firebase.ai.generativeModel(
                modelName = modelId,
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = SpeechConfig(Voice(safeVoice))
                },
            )
        }
    }

    internal data class ExtractedAudioChunk(
        val bytes: ByteArray,
        val sampleRate: Int,
        val isCompressed: Boolean,
    )

    internal fun extractAudioChunkForPlayback(rawBytes: ByteArray, mimeType: String): ExtractedAudioChunk {
        if (rawBytes.isEmpty()) return ExtractedAudioChunk(rawBytes, 24000, false)
        val lowerMime = mimeType.lowercase()
        val headerRate = Regex("rate=(\\d+)").find(lowerMime)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24000

        val isCompressedMagic = (rawBytes.size >= 3 &&
            rawBytes[0] == 'I'.code.toByte() &&
            rawBytes[1] == 'D'.code.toByte() &&
            rawBytes[2] == '3'.code.toByte()) ||
            (rawBytes.size >= 4 &&
                rawBytes[0] == 'O'.code.toByte() &&
                rawBytes[1] == 'g'.code.toByte() &&
                rawBytes[2] == 'g'.code.toByte() &&
                rawBytes[3] == 'S'.code.toByte()) ||
            (rawBytes.size >= 2 &&
                (rawBytes[0].toInt() and 0xFF) == 0xFF &&
                ((rawBytes[1].toInt() and 0xE0) == 0xE0))

        if ("mpeg" in lowerMime || "mp3" in lowerMime || "ogg" in lowerMime ||
            "aac" in lowerMime || "flac" in lowerMime || "mp4" in lowerMime ||
            isCompressedMagic
        ) {
            return ExtractedAudioChunk(rawBytes, headerRate, isCompressed = true)
        }

        // Check RIFF/WAVE header so AudioTrack receives pure raw 16-bit PCM without click/static
        if (rawBytes.size > 44 &&
            rawBytes[0] == 'R'.code.toByte() &&
            rawBytes[1] == 'I'.code.toByte() &&
            rawBytes[2] == 'F'.code.toByte() &&
            rawBytes[3] == 'F'.code.toByte() &&
            rawBytes[8] == 'W'.code.toByte() &&
            rawBytes[9] == 'A'.code.toByte() &&
            rawBytes[10] == 'V'.code.toByte() &&
            rawBytes[11] == 'E'.code.toByte()
        ) {
            val wavRate = ((rawBytes[24].toInt() and 0xFF)) or
                ((rawBytes[25].toInt() and 0xFF) shl 8) or
                ((rawBytes[26].toInt() and 0xFF) shl 16) or
                ((rawBytes[27].toInt() and 0xFF) shl 24)
            val resolvedRate = if (wavRate in 8000..96000) wavRate else headerRate
            var dataOffset = 44
            var pos = 12
            while (pos + 8 <= rawBytes.size) {
                val c0 = rawBytes[pos].toInt().toChar()
                val c1 = rawBytes[pos + 1].toInt().toChar()
                val c2 = rawBytes[pos + 2].toInt().toChar()
                val c3 = rawBytes[pos + 3].toInt().toChar()
                val chunkSize = ((rawBytes[pos + 4].toInt() and 0xFF)) or
                    ((rawBytes[pos + 5].toInt() and 0xFF) shl 8) or
                    ((rawBytes[pos + 6].toInt() and 0xFF) shl 16) or
                    ((rawBytes[pos + 7].toInt() and 0xFF) shl 24)
                if (c0 == 'd' && c1 == 'a' && c2 == 't' && c3 == 'a') {
                    dataOffset = pos + 8
                    break
                }
                if (chunkSize < 0) break
                pos += 8 + chunkSize + (chunkSize and 1)
            }
            val safeStart = dataOffset.coerceIn(0, rawBytes.size)
            val pcmLen = (rawBytes.size - safeStart) and 0x7FFFFFFE
            val pcmOnly = if (pcmLen > 0) rawBytes.copyOfRange(safeStart, safeStart + pcmLen) else ByteArray(0)
            return ExtractedAudioChunk(pcmOnly, resolvedRate, isCompressed = false)
        }

        val alignedLen = rawBytes.size and 0x7FFFFFFE
        val aligned = if (alignedLen == rawBytes.size) rawBytes else rawBytes.copyOf(alignedLen)
        return ExtractedAudioChunk(aligned, headerRate, isCompressed = false)
    }

    private suspend fun streamFirebaseGeminiTts(
        cleanText: String,
        voiceName: String,
        onPcmChunk: (pcm: ByteArray, sampleRate: Int) -> Unit,
    ): Boolean {
        val now = System.currentTimeMillis()
        if (now < firebaseTtsGlobalCooldownUntilMs) return false
        val rawModels = FIREBASE_TTS_MODELS.filter { (firebaseTtsCooldownUntilMs[it] ?: 0L) <= now }
        val models = if (firebaseTtsVerifiedOnce) rawModels else rawModels.take(1)
        if (models.isEmpty()) return false

        val primaryVoice = resolveSafeTtsVoice(voiceName, forceUniversal = false)
        val fallbackVoice = resolveSafeTtsVoice(voiceName, forceUniversal = true)
        val voices = listOf(primaryVoice, fallbackVoice).distinct()
        val attemptTimeoutMs = if (firebaseTtsVerifiedOnce) 8_000L else 4_800L

        for (modelId in models) {
            for (vName in voices) {
                currentCoroutineContext().ensureActive()
                var anyPcm = false
                var sawCompressed = false
                val compressedOut = ByteArrayOutputStream()
                var failedMsg = ""
                var shouldRetryUniversalVoice = false

                try {
                    val model = getFirebaseTtsModel(modelId, vName)
                    withTimeout(attemptTimeoutMs) {
                        model.generateContentStream(cleanText).collect { chunk ->
                            val parts = chunk.inlineDataParts
                            for (part in parts) {
                                val data = part.inlineData
                                if (data.isEmpty()) continue
                                val extracted = extractAudioChunkForPlayback(data, part.mimeType)
                                if (extracted.isCompressed) {
                                    sawCompressed = true
                                    val offset = if (compressedOut.size() > 0) {
                                        UnlimitedNeuralTts.findMp3AudioStartAfterId3(extracted.bytes)
                                    } else {
                                        0
                                    }
                                    if (offset < extracted.bytes.size) {
                                        compressedOut.write(extracted.bytes, offset, extracted.bytes.size - offset)
                                    }
                                } else if (extracted.bytes.isNotEmpty()) {
                                    anyPcm = true
                                    onPcmChunk(extracted.bytes, extracted.sampleRate)
                                }
                            }
                        }
                    }
                } catch (_: TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    Log.w(TAG, "Firebase TTS stream timed out (${attemptTimeoutMs}ms) on $modelId/$vName")
                    firebaseTtsCooldownUntilMs[modelId] = System.currentTimeMillis() + 15_000L
                    break
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Throwable) {
                    failedMsg = e.message.orEmpty().lowercase()
                    Log.w(TAG, "Firebase TTS stream failed on $modelId/$vName: ${e.message}")
                    if (("400" in failedMsg || "voice" in failedMsg || "invalid" in failedMsg) && vName != fallbackVoice) {
                        shouldRetryUniversalVoice = true
                    }
                }

                if (anyPcm) {
                    firebaseTtsVerifiedOnce = true
                    firebaseTtsGlobalCooldownUntilMs = 0L
                    firebaseTtsCooldownUntilMs.remove(modelId)
                    return true
                }
                if (sawCompressed && compressedOut.size() > 200) {
                    firebaseTtsVerifiedOnce = true
                    firebaseTtsGlobalCooldownUntilMs = 0L
                    cachedPreSynthKey = "$voiceName:${cleanText.hashCode()}"
                    cachedPreSynthBytes = compressedOut.toByteArray()
                    cachedPreSynthAtMs = System.currentTimeMillis()
                    firebaseTtsCooldownUntilMs.remove(modelId)
                    return false
                }
                if (shouldRetryUniversalVoice) continue

                when {
                    "app check" in failedMsg || "401" in failedMsg || "403" in failedMsg || "permission" in failedMsg || "unauthenticated" in failedMsg -> {
                        firebaseTtsGlobalCooldownUntilMs = System.currentTimeMillis() + 600_000L
                        return false
                    }
                    "404" in failedMsg || "not found" in failedMsg -> {
                        firebaseTtsCooldownUntilMs[modelId] = System.currentTimeMillis() + 300_000L
                    }
                    failedMsg.isNotEmpty() -> {
                        firebaseTtsCooldownUntilMs[modelId] = System.currentTimeMillis() + 45_000L
                    }
                }
                break
            }
        }
        return false
    }

    private suspend fun synthesizeFirebaseGeminiTts(
        cleanText: String,
        voiceName: String,
        forVoiceNote: Boolean = false,
    ): ByteArray? {
        val now = System.currentTimeMillis()
        if (now < firebaseTtsGlobalCooldownUntilMs) return null
        val rawModels = FIREBASE_TTS_MODELS.filter { (firebaseTtsCooldownUntilMs[it] ?: 0L) <= now }
        val models = if (firebaseTtsVerifiedOnce || forVoiceNote) rawModels else rawModels.take(1)
        if (models.isEmpty()) return null

        val primaryVoice = resolveSafeTtsVoice(voiceName, forceUniversal = false)
        val fallbackVoice = resolveSafeTtsVoice(voiceName, forceUniversal = true)
        val voices = listOf(primaryVoice, fallbackVoice).distinct()
        val attemptTimeoutMs = when {
            forVoiceNote -> 18_000L
            firebaseTtsVerifiedOnce -> 8_000L
            else -> 4_800L
        }

        for (modelId in models) {
            for (vName in voices) {
                currentCoroutineContext().ensureActive()
                var shouldRetryUniversalVoice = false
                var failedMsg = ""
                val resultBytes = try {
                    val model = getFirebaseTtsModel(modelId, vName)
                    val resp = withTimeout(attemptTimeoutMs) {
                        model.generateContent(cleanText)
                    }
                    val parts = resp.inlineDataParts
                    if (parts.isEmpty()) {
                        null
                    } else {
                        val pcmOut = ByteArrayOutputStream()
                        val compressedOut = ByteArrayOutputStream()
                        var detectedRate = 24000
                        for (part in parts) {
                            val raw = part.inlineData
                            if (raw.isEmpty()) continue
                            val extracted = extractAudioChunkForPlayback(raw, part.mimeType)
                            detectedRate = extracted.sampleRate
                            if (extracted.isCompressed) {
                                val offset = if (compressedOut.size() > 0) {
                                    UnlimitedNeuralTts.findMp3AudioStartAfterId3(extracted.bytes)
                                } else {
                                    0
                                }
                                if (offset < extracted.bytes.size) {
                                    compressedOut.write(extracted.bytes, offset, extracted.bytes.size - offset)
                                }
                            } else if (extracted.bytes.isNotEmpty()) {
                                pcmOut.write(extracted.bytes)
                            }
                        }

                        when {
                            pcmOut.size() > 100 -> wrapPcmAsWav(pcmOut.toByteArray(), sampleRate = detectedRate)
                            compressedOut.size() > 200 -> compressedOut.toByteArray()
                            else -> null
                        }
                    }
                } catch (_: TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    Log.w(TAG, "Firebase TTS synth timed out (${attemptTimeoutMs}ms) on $modelId/$vName")
                    firebaseTtsCooldownUntilMs[modelId] = System.currentTimeMillis() + 15_000L
                    null
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Throwable) {
                    failedMsg = e.message.orEmpty().lowercase()
                    Log.w(TAG, "Firebase TTS synth failed on $modelId/$vName: ${e.message}")
                    if (("400" in failedMsg || "voice" in failedMsg || "invalid" in failedMsg) && vName != fallbackVoice) {
                        shouldRetryUniversalVoice = true
                    }
                    null
                }

                if (resultBytes != null && resultBytes.size > 200) {
                    firebaseTtsVerifiedOnce = true
                    firebaseTtsGlobalCooldownUntilMs = 0L
                    firebaseTtsCooldownUntilMs.remove(modelId)
                    return resultBytes
                }
                if (shouldRetryUniversalVoice) continue

                when {
                    "app check" in failedMsg || "401" in failedMsg || "403" in failedMsg || "permission" in failedMsg || "unauthenticated" in failedMsg -> {
                        firebaseTtsGlobalCooldownUntilMs = System.currentTimeMillis() + 600_000L
                        return null
                    }
                    "404" in failedMsg || "not found" in failedMsg -> {
                        firebaseTtsCooldownUntilMs[modelId] = System.currentTimeMillis() + 300_000L
                    }
                    failedMsg.isNotEmpty() -> {
                        firebaseTtsCooldownUntilMs[modelId] = System.currentTimeMillis() + 45_000L
                    }
                }
                break
            }
        }
        return null
    }

    /**
     * Streams genuine Gemini Neural Voice across BOTH BYOK keys (Maya Live WebSocket + Direct Gemini REST SSE)
     * and zero-key Firebase AI Logic (`gemini-3.1-flash-tts-preview` / `gemini-2.5-flash-preview-tts`).
     * When a user API key is configured, BYOK Live + BYOK REST always run FIRST so debug App Check never blocks them.
     */
    suspend fun streamGeminiNeuralVoice(
        apiKey: String,
        text: String,
        voiceName: String,
        preferredLanguage: String,
        onPcmChunk: (pcm: ByteArray, sampleRate: Int) -> Unit,
    ): Boolean = withContext(Dispatchers.IO) {
        val cleanKey = sanitizeApiKey(apiKey)
        val cleanText = UnlimitedNeuralTts.sanitizeForSpeech(text)
        if (cleanText.isEmpty()) return@withContext false

        if (cleanKey.isNotEmpty()) {
            // 1) Persistent Maya Gemini Live WebSocket (~280-450ms warm, also connects on cold turn)
            if (!liveVoiceSpeaker.isInCooldown()) {
                val liveWarm = liveVoiceSpeaker.isSpeakWarm(cleanKey, voiceName)
                val liveSpoke = liveVoiceSpeaker.streamSpeak(
                    apiKey = cleanKey,
                    text = cleanText,
                    voiceId = voiceName,
                    firstChunkDeadlineMs = if (liveWarm) 2_000L else 3_000L,
                    onPcmChunk = onPcmChunk,
                )
                if (liveSpoke) return@withContext true
            }

            currentCoroutineContext().ensureActive()

            // 2) BYOK Direct Gemini REST SSE TTS (race up to 2 models, universal voice retry on 400)
            val now = System.currentTimeMillis()
            val ttsModels = (cachedTtsModels + DEFAULT_TTS_MODELS)
                .distinct()
                .filter { (ttsCooldownUntilMs[it] ?: 0L) <= now }
                .ifEmpty { DEFAULT_TTS_MODELS }

            val primaryVoice = resolveSafeTtsVoice(voiceName, forceUniversal = false)
            val fallbackVoice = resolveSafeTtsVoice(voiceName, forceUniversal = true)
            val voices = listOf(primaryVoice, fallbackVoice).distinct()

            for (modelId in ttsModels.take(2)) {
                for (vName in voices) {
                    currentCoroutineContext().ensureActive()
                    val payload = buildTtsPayload(cleanText, vName)
                    val sseUrl = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:streamGenerateContent?alt=sse&key=$cleanKey"
                    val req = Request.Builder().url(sseUrl).post(payload.toString().toRequestBody(JSON_MEDIA_TYPE)).build()
                    var anyChunk = false
                    var sawCompressed = false
                    val compressedOut = ByteArrayOutputStream()
                    var statusCode = 0
                    runCatching {
                        ttsHttp.newCall(req).execute().use { resp ->
                            statusCode = resp.code
                            if (!resp.isSuccessful) return@use
                            val source = resp.body?.source() ?: return@use
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val line = source.readUtf8Line() ?: break
                                if (!line.startsWith("data:")) continue
                                val dataStr = line.removePrefix("data:").trim()
                                if (dataStr.isEmpty() || dataStr == "[DONE]") continue
                                val parts = runCatching {
                                    JSONObject(dataStr)
                                        .optJSONArray("candidates")?.optJSONObject(0)
                                        ?.optJSONObject("content")?.optJSONArray("parts")
                                }.getOrNull() ?: continue
                                for (pi in 0 until parts.length()) {
                                    val inlineData = parts.optJSONObject(pi)?.optJSONObject("inlineData") ?: continue
                                    val b64 = inlineData.optString("data")
                                    if (b64.isBlank()) continue
                                    val mime = inlineData.optString("mimeType")
                                    val decoded = Base64.decode(b64, Base64.DEFAULT)
                                    val extracted = extractAudioChunkForPlayback(decoded, mime)
                                    if (extracted.isCompressed) {
                                        sawCompressed = true
                                        val offset = if (compressedOut.size() > 0) {
                                            UnlimitedNeuralTts.findMp3AudioStartAfterId3(extracted.bytes)
                                        } else {
                                            0
                                        }
                                        if (offset < extracted.bytes.size) {
                                            compressedOut.write(extracted.bytes, offset, extracted.bytes.size - offset)
                                        }
                                    } else if (extracted.bytes.isNotEmpty()) {
                                        anyChunk = true
                                        onPcmChunk(extracted.bytes, extracted.sampleRate)
                                    }
                                }
                            }
                        }
                    }.onFailure { e ->
                        if (e is CancellationException) throw e
                        Log.w(TAG, "Stream TTS failed on $modelId/$vName", e)
                    }
                    if (anyChunk) {
                        ttsCooldownUntilMs.remove(modelId)
                        return@withContext true
                    }
                    if (sawCompressed && compressedOut.size() > 200) {
                        cachedPreSynthKey = "$voiceName:${cleanText.hashCode()}"
                        cachedPreSynthBytes = compressedOut.toByteArray()
                        cachedPreSynthAtMs = System.currentTimeMillis()
                        ttsCooldownUntilMs.remove(modelId)
                        return@withContext false
                    }
                    if (statusCode == 400 && vName != fallbackVoice) {
                        continue
                    }
                    if (statusCode in listOf(401, 403)) {
                        ttsCooldownUntilMs[modelId] = System.currentTimeMillis() + 45_000L
                        break
                    }
                    if (statusCode == 429 || statusCode == 503) {
                        ttsCooldownUntilMs[modelId] = System.currentTimeMillis() + 10_000L
                    } else if (statusCode == 404) {
                        ttsCooldownUntilMs[modelId] = System.currentTimeMillis() + 30_000L
                    }
                    break
                }
            }
        }

        currentCoroutineContext().ensureActive()

        // 3) Free Firebase AI Logic Gemini TTS (fast 3.2s probe or 0ms if cooled down)
        streamFirebaseGeminiTts(cleanText, voiceName, onPcmChunk)
    }

    suspend fun synthesizeGeminiNeuralVoice(
        apiKey: String,
        text: String,
        voiceName: String,
        preferredLanguage: String,
        forVoiceNote: Boolean = false,
    ): ByteArray? = withContext(Dispatchers.IO) {
        val cleanKey = sanitizeApiKey(apiKey)
        val cleanText = UnlimitedNeuralTts.sanitizeForSpeech(text)
        if (cleanText.isEmpty()) return@withContext null

        if (!forVoiceNote) {
            val cacheKey = "$voiceName:${cleanText.hashCode()}"
            val cachedBytes = cachedPreSynthBytes
            if (cachedBytes != null &&
                cachedPreSynthKey == cacheKey &&
                System.currentTimeMillis() - cachedPreSynthAtMs < 15_000L
            ) {
                cachedPreSynthBytes = null
                return@withContext cachedBytes
            }
        }

        val httpClient = if (forVoiceNote) voiceNoteHttp else ttsHttp
        val maxModels = if (forVoiceNote) 3 else 2
        val minValidSize = if (forVoiceNote) 1200 else 200

        // 1) If user has a Gemini API key, call BYOK Gemini REST TTS FIRST (never starved by App Check!)
        if (cleanKey.isNotEmpty()) {
            val now = System.currentTimeMillis()
            val ttsModels = (cachedTtsModels + DEFAULT_TTS_MODELS)
                .distinct()
                .filter { (ttsCooldownUntilMs[it] ?: 0L) <= now }
                .ifEmpty { DEFAULT_TTS_MODELS }

            val primaryVoice = resolveSafeTtsVoice(voiceName, forceUniversal = false)
            val fallbackVoice = resolveSafeTtsVoice(voiceName, forceUniversal = true)
            val voices = listOf(primaryVoice, fallbackVoice).distinct()

            for (modelId in ttsModels.take(maxModels)) {
                for (vName in voices) {
                    currentCoroutineContext().ensureActive()
                    val payload = buildTtsPayload(cleanText, vName)
                    var shouldRetryUniversal = false
                    try {
                        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$cleanKey"
                        val req = Request.Builder()
                            .url(url)
                            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                            .build()
                        httpClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) {
                                if (resp.code == 401 || resp.code == 403) {
                                    ttsCooldownUntilMs[modelId] = System.currentTimeMillis() + 45_000L
                                    return@use
                                }
                                if (resp.code == 400 && vName != fallbackVoice) {
                                    shouldRetryUniversal = true
                                    return@use
                                }
                                if (resp.code == 429 || resp.code == 404 || resp.code == 503) {
                                    ttsCooldownUntilMs[modelId] = System.currentTimeMillis() + 10_000L
                                }
                                return@use
                            }
                            val raw = resp.body?.string().orEmpty()
                            val parts = runCatching {
                                JSONObject(raw)
                                    .optJSONArray("candidates")
                                    ?.optJSONObject(0)
                                    ?.optJSONObject("content")
                                    ?.optJSONArray("parts")
                            }.getOrNull() ?: return@use

                            val pcmOut = ByteArrayOutputStream()
                            val compressedOut = ByteArrayOutputStream()
                            var detectedRate = 24000
                            for (pi in 0 until parts.length()) {
                                val inlineData = parts.optJSONObject(pi)?.optJSONObject("inlineData") ?: continue
                                val b64 = inlineData.optString("data")
                                if (b64.isBlank()) continue
                                val mime = inlineData.optString("mimeType")
                                val decoded = Base64.decode(b64, Base64.DEFAULT)
                                val extracted = extractAudioChunkForPlayback(decoded, mime)
                                detectedRate = extracted.sampleRate
                                if (extracted.isCompressed) {
                                    val offset = if (compressedOut.size() > 0) {
                                        UnlimitedNeuralTts.findMp3AudioStartAfterId3(extracted.bytes)
                                    } else {
                                        0
                                    }
                                    if (offset < extracted.bytes.size) {
                                        compressedOut.write(extracted.bytes, offset, extracted.bytes.size - offset)
                                    }
                                } else if (extracted.bytes.isNotEmpty()) {
                                    pcmOut.write(extracted.bytes)
                                }
                            }
                            val resolved = when {
                                pcmOut.size() > 100 -> wrapPcmAsWav(pcmOut.toByteArray(), sampleRate = detectedRate)
                                compressedOut.size() > minValidSize -> compressedOut.toByteArray()
                                else -> null
                            }
                            if (resolved != null && resolved.size >= minValidSize) {
                                ttsCooldownUntilMs.remove(modelId)
                                return@withContext resolved
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Gemini TTS failed on $modelId/$vName (voiceNote=$forVoiceNote)", e)
                    }
                    if (!shouldRetryUniversal) break
                }
            }
        }

        currentCoroutineContext().ensureActive()

        // 2) Free Firebase AI Logic Gemini TTS (extended timeout for voice notes)
        val firebaseAudio = synthesizeFirebaseGeminiTts(cleanText, voiceName, forVoiceNote = forVoiceNote)
        if (firebaseAudio != null && firebaseAudio.size >= minValidSize) {
            return@withContext firebaseAudio
        }

        currentCoroutineContext().ensureActive()

        // 3) Guaranteed Unlimited Cloud Neural Voice (never drops to robotic TTS while online)
        UnlimitedNeuralTts.synthesizeUnlimitedNeuralMp3(cleanText, voiceName, preferredLanguage)
    }

    private fun wrapPcmAsWav(pcmData: ByteArray, sampleRate: Int = 24000, channels: Int = 1, bitsPerSample: Int = 16): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val totalDataLen = pcmData.size + 36
        val header = ByteArray(44)
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xff).toByte()
        header[5] = ((totalDataLen shr 8) and 0xff).toByte()
        header[6] = ((totalDataLen shr 16) and 0xff).toByte()
        header[7] = ((totalDataLen shr 24) and 0xff).toByte()
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16; header[17] = 0; header[18] = 0; header[19] = 0
        header[20] = 1; header[21] = 0
        header[22] = channels.toByte(); header[23] = 0
        header[24] = (sampleRate and 0xff).toByte()
        header[25] = ((sampleRate shr 8) and 0xff).toByte()
        header[26] = ((sampleRate shr 16) and 0xff).toByte()
        header[27] = ((sampleRate shr 24) and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte()
        header[29] = ((byteRate shr 8) and 0xff).toByte()
        header[30] = ((byteRate shr 16) and 0xff).toByte()
        header[31] = ((byteRate shr 24) and 0xff).toByte()
        header[32] = blockAlign.toByte(); header[33] = 0
        header[34] = bitsPerSample.toByte(); header[35] = 0
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (pcmData.size and 0xff).toByte()
        header[41] = ((pcmData.size shr 8) and 0xff).toByte()
        header[42] = ((pcmData.size shr 16) and 0xff).toByte()
        header[43] = ((pcmData.size shr 24) and 0xff).toByte()
        return header + pcmData
    }

    suspend fun testCustomServer(
        baseUrl: String,
        endpointPath: String,
        apiKey: String,
        modelId: String,
        format: CustomServerFormat,
    ): ServerTestResult = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        if (!cleanBase.startsWith("http://") && !cleanBase.startsWith("https://")) {
            return@withContext ServerTestResult(
                success = false,
                statusCode = 0,
                latencyMs = 0L,
                message = "Server URL http:// ya https:// se shuru hona chahiye.",
            )
        }
        val path = endpointPath.trim().let { if (it.startsWith("/") || it.isEmpty()) it else "/$it" }
        val fullUrl = "$cleanBase$path"
        val start = System.currentTimeMillis()
        try {
            val payload = when (format) {
                CustomServerFormat.OPENAI -> JSONObject().apply {
                    put("model", modelId.ifBlank { "gpt-4o-mini" })
                    put(
                        "messages",
                        JSONArray().put(
                            JSONObject().put("role", "user").put("content", "Reply OK"),
                        ),
                    )
                    put("max_tokens", 16)
                }
                CustomServerFormat.GENERIC -> JSONObject().apply {
                    put("message", "ping")
                    put("app", "com.diya.android")
                }
            }
            val reqBuilder = Request.Builder()
                .url(fullUrl)
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            if (apiKey.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
            }
            okHttp.newCall(reqBuilder.build()).execute().use { resp ->
                val latency = System.currentTimeMillis() - start
                val bodyPreview = resp.body?.string().orEmpty().take(160)
                ServerTestResult(
                    success = resp.isSuccessful,
                    statusCode = resp.code,
                    latencyMs = latency,
                    message = if (resp.isSuccessful) {
                        "Connected! HTTP ${resp.code} (${latency}ms)"
                    } else {
                        "HTTP ${resp.code}: ${bodyPreview.ifBlank { resp.message }}"
                    },
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ServerTestResult(
                success = false,
                statusCode = 0,
                latencyMs = System.currentTimeMillis() - start,
                message = e.localizedMessage ?: "Connection failed",
            )
        }
    }

    suspend fun generateAssistantReply(
        userMessage: String,
        attachedImage: Bitmap?,
        config: LocalAppConfig,
        memories: List<MemoryItem>,
        macros: List<VoiceMacro>,
        recentMessages: List<ChatMessage>,
        onStreamingPreview: (String) -> Unit = {},
        onReplyCompleteForTts: (String) -> Unit = {},
    ): DiyaActionPlan {
        val provider = AiProviderPreset.safeFrom(config.aiProvider)
        val systemContext = buildSystemPrompt(config, memories, macros, recentMessages)

        // 1) Direct Gemini API Key (Maya style BYOK with live SSE streaming + parallel early TTS!)
        if (provider == AiProviderPreset.GEMINI_DIRECT && sanitizeApiKey(config.geminiApiKey).isNotBlank()) {
            return callGeminiDirectRest(
                apiKey = sanitizeApiKey(config.geminiApiKey),
                systemContext = systemContext,
                userMessage = userMessage,
                attachedImage = attachedImage,
                onStreamingPreview = onStreamingPreview,
                onReplyCompleteForTts = onReplyCompleteForTts,
            )
        }

        // 2) OpenRouter / Groq / OpenAI / Custom Server URL
        if (provider in listOf(
                AiProviderPreset.OPENROUTER,
                AiProviderPreset.GROQ,
                AiProviderPreset.OPENAI,
                AiProviderPreset.CUSTOM_SERVER,
            ) && config.customServerUrl.isNotBlank() && attachedImage == null
        ) {
            return callCustomServer(
                userMessage = userMessage,
                systemContext = systemContext,
                config = config,
                memories = memories,
                recentMessages = recentMessages,
            )
        }

        // 3) Built-in Firebase AI Logic Cloud (3-tier hedged race!)
        if (attachedImage != null) {
            val replyText = runWithFallback(
                primary = primaryVisionModel,
                fallback = fallbackVisionModel,
                tertiary = tertiaryVisionModel,
                totalTimeoutMs = AUDIO_VISION_TIMEOUT_MS,
            ) { model, engineLabel ->
                val prompt = content {
                    image(attachedImage)
                    text("$systemContext\n\nUser request about this image: $userMessage")
                }
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onStreamingPreview(buffer.toString())
                    }
                }
                val full = buffer.toString().trim()
                if (full.isEmpty()) throw IllegalStateException("Model returned an empty image response.")
                full to engineLabel
            }
            return DiyaActionPlan(
                reply = replyText.first,
                engineUsed = "${replyText.second} (Vision)",
            )
        }

        val (jsonString, engineLabel) = runWithFallback(
            primary = primaryStructuredModel,
            fallback = fallbackStructuredModel,
            tertiary = tertiaryStructuredModel,
            totalTimeoutMs = PRIMARY_TIMEOUT_MS,
        ) { model, label ->
            val promptText = "$systemContext\n\nCurrent user message: $userMessage"
            val buffer = StringBuilder()
            var earlyTtsFired = false
            model.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    val soFar = buffer.toString()
                    val partialReply = extractPartialReplyField(soFar)
                    if (!partialReply.isNullOrBlank()) {
                        onStreamingPreview(partialReply)
                    }
                    if (!earlyTtsFired) {
                        val completed = extractCompletedReplyField(soFar)
                        if (!completed.isNullOrBlank() && isConfirmedNoActionPrefix(soFar)) {
                            earlyTtsFired = true
                            onReplyCompleteForTts(completed)
                        }
                    }
                }
            }
            val result = buffer.toString().trim()
            if (result.isBlank()) throw IllegalStateException("Model returned empty structured output.")
            result to label
        }

        return parseActionPlanJson(jsonString, engineLabel)
    }

    private fun extractPartialReplyField(jsonSoFar: String): String? {
        val m = Regex("\"reply\"\\s*:\\s*\"((?:\\\\.|[^\"])*)").find(jsonSoFar) ?: return null
        return m.groupValues.getOrNull(1)
            ?.replace("\\n", " ")
            ?.replace("\\\"", "\"")
    }

    private fun isConfirmedNoActionPrefix(jsonSoFar: String): Boolean {
        val m = Regex("\"actionType\"\\s*:\\s*\"([^\"]+)\"").find(jsonSoFar) ?: return false
        return m.groupValues.getOrNull(1).equals("NONE", ignoreCase = true)
    }

    private fun extractCompletedReplyField(jsonSoFar: String): String? {
        val m = Regex("\"reply\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(jsonSoFar) ?: return null
        return m.groupValues.getOrNull(1)
            ?.replace("\\n", " ")
            ?.replace("\\\"", "\"")
            ?.replace("\\\\", "\\")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    /**
     * Understands raw 16kHz WAV speech directly when SpeechRecognizer is unavailable or failing,
     * returning both the recognized user transcript and the structured DiyaActionPlan.
     */
    suspend fun transcribeAndReplyFromAudio(
        wavBytes: ByteArray,
        config: LocalAppConfig,
        memories: List<MemoryItem>,
        macros: List<VoiceMacro>,
        recentMessages: List<ChatMessage>,
    ): Pair<String, DiyaActionPlan>? = withContext(Dispatchers.IO) {
        val provider = AiProviderPreset.safeFrom(config.aiProvider)
        val systemContext = buildSystemPrompt(config, memories, macros, recentMessages)
        val selectedLang = config.preferredLanguage.trim().ifBlank { "Auto" }
        val jsonGuide = """
Listen carefully to the user's audio in ANY spoken language (Maithili, Nepali, English, Hindi, Hinglish, Bengali, Marathi, Tamil, Telugu, Japanese, Spanish, etc.).
CRITICAL TRANSCRIPTION RULE:
- Transcribe "transcript" VERBATIM in the EXACT language and script the user actually spoke ("jaise bola waise likho").
- If the user spoke Maithili, write "transcript" in Maithili (मैथिली) and reply in Maithili — DO NOT translate or force it into Hindi!
- If the user spoke Nepali, write "transcript" in Nepali (नेपाली) and reply in Nepali — DO NOT translate or force it into Hindi!
- If the user spoke English, write "transcript" in English and reply in English — DO NOT translate or convert it into Hindi!
- If the user spoke Hindi, write "transcript" in Hindi and reply in Hindi. If they spoke Hinglish, write naturally in Hinglish as spoken.
- SINGLE REPLY RULE: Always reply ONCE in ONE single language only — strictly match the exact spoken audio language. NEVER mix two different responses (e.g. Nepali + English together).
- Current language setting: $selectedLang (always prioritize the actual spoken audio language over any default).
- If user asks to call / dial / ring someone ("call laga", "call karo", "phone laga", "dial", "कॉल लगा", "रामू के कॉल लगाऊ", "आमा लाई फोन गर"), ALWAYS set actionType="DIAL_NUMBER" (or "WHATSAPP_CALL" if WhatsApp is mentioned) and actionTarget=contact name or phone number (leave actionTarget empty if unnamed). NEVER set WHATSAPP_SEND_MESSAGE, WHATSAPP_SEND_VOICE_NOTE, SEND_SMS, or REPLY_NOTIFICATION for call requests!
- If user asks to answer/pick up a ringing call ("call uthao", "phone uthao", "pick up", "answer call", "कॉल उठाओ", "फोन उठाउ"), set actionType="ANSWER_CALL".
- If user asks to end/cut/reject/hang up a call ("call cut karo", "call kaat do", "hang up", "reject call", "कॉल काटो", "फोन काट"), set actionType="END_CALL".
- If user asks to turn speakerphone on/off ("speaker on", "speaker off", "स्पीकर ऑन/बंद"), set actionType="CALL_SPEAKER_ON" or "CALL_SPEAKER_OFF".
- If user asks to mute/unmute call mic, set actionType="CALL_MUTE" or "CALL_UNMUTE".
- If user asks to enable/disable auto-answer ("auto answer chalu karo", "khud se call uthao", "auto answer band karo"), set actionType="ENABLE_AUTO_ANSWER" or "DISABLE_AUTO_ANSWER".
- If user asks about live/current internet information (news, weather, cricket/match scores, stock/gold prices, latest releases, events, factual lookup, "internet par dekho", "google par batao", "aaj kya hua"), ALWAYS set actionType="WEB_SEARCH" and actionValue=clean search query so you answer DIRECTLY inside chat/voice — NEVER set OPEN_URL or open the browser unless user explicitly says "open browser" / "browser kholo".
- If user asks to send a WhatsApp VOICE MESSAGE / VOICE NOTE / AUDIO MESSAGE ("voice message", "voice note", "voice msg", "audio message", "bol ke bhej", "bolkar bhej", "awaz me bhej", "awaaz mein", "वॉइस मैसेज", "वॉइस नोट", "ऑडियो मैसेज", "आवाज में भेज", "आवाज़ में भेज", "बोल के भेज", "बोलकर भेज"), ALWAYS set actionType="WHATSAPP_SEND_VOICE_NOTE" (NEVER WHATSAPP_SEND_MESSAGE!), actionTarget=ONLY the exact contact name/number, actionValue=ONLY the exact COMPLETE spoken message text (never truncate or drop words!).
- If user asks to send a WhatsApp TEXT message (without asking for voice/audio/bol ke), set actionType="WHATSAPP_SEND_MESSAGE", actionTarget=contact name/number ONLY, actionValue=clean message body ONLY.
- NEVER say "I can't", "main nahi kar sakti", "mujhse nahi hoga", "mere paas access nahi", or "I don't have permission"! You have FULL Android Accessibility, Notification, Telecom, WhatsApp/WhatsApp Business, Email, Browser, and multi-app control. If no single shortcut fits, ALWAYS set actionType="AUTONOMOUS_PHONE_TASK" with a clear step-by-step actionValue goal and keep "reply" super short (2-5 words, e.g. "Abhi kar rahi hoon!").
- If user tells you to STOP clicking/acting/doing a task ("ruk ja", "रुक जा", "stop", "band kar", "bas kar", "mat click kar", "mat tip", "abort", "cancel"): IMMEDIATELY set actionType="STOP_TASK" (or "GO_BACK" if they also asked to go back/peeche/wapas).
- If user asks you to go away, rest, sleep, stop listening, or turn yourself off ("hey diya tum abhi jao", "band ho jao", "so jao", "go to sleep"), set actionType="GO_TO_SLEEP" with a warm short goodbye reply.
- If user asks to wake up / turn on ("hey diya chalu ho jao", "wake up diya"), set actionType="WAKE_UP".
- If user explicitly wants to reply to the latest incoming message/notification, set actionType="REPLY_NOTIFICATION", actionTarget=sender name (or empty for latest), actionValue=reply text.
If the audio is empty noise or unintelligible silence, respond with {"transcript":"","reply":"","actionType":"NONE"}.
Otherwise respond ONLY with valid JSON:
{"transcript":"exact verbatim words user spoke in the exact spoken language","reply":"reply in the exact same spoken language","actionType":"NONE|STOP_TASK|GO_BACK|GO_TO_SLEEP|WAKE_UP|ANSWER_CALL|END_CALL|CALL_SPEAKER_ON|CALL_SPEAKER_OFF|CALL_MUTE|CALL_UNMUTE|ENABLE_AUTO_ANSWER|DISABLE_AUTO_ANSWER|REPLY_NOTIFICATION|WHATSAPP_SEND_VOICE_NOTE|WHATSAPP_SEND_MESSAGE|WHATSAPP_CALL|WHATSAPP_READ_MESSAGES|PLAY_MUSIC|TORCH_ON|TORCH_OFF|OPEN_APP|SEARCH_YOUTUBE|OPEN_URL|BROWSE_AND_READ|SET_TIMER|SET_ALARM|START_STOPWATCH|STOP_STOPWATCH|RESET_STOPWATCH|LAP_STOPWATCH|VOLUME_UP|VOLUME_DOWN|VOLUME_MUTE|VOLUME_MAX|SET_RINGER_MODE|OPEN_CAMERA|OPEN_CALCULATOR|OPEN_CALENDAR|OPEN_WIFI_SETTINGS|OPEN_BLUETOOTH_SETTINGS|OPEN_DISPLAY_SETTINGS|OPEN_SOUND_SETTINGS|OPEN_BATTERY_SETTINGS|OPEN_LOCATION_SETTINGS|OPEN_HOTSPOT_SETTINGS|OPEN_AIRPLANE_SETTINGS|NAVIGATE_MAPS|SEND_EMAIL|COPY_CLIPBOARD|DIAL_NUMBER|SEND_SMS|SAVE_MEMORY|ADD_REMINDER|ADD_RULE|RUN_MACRO|READ_SCREEN|READ_NOTIFICATIONS|TAKE_SCREENSHOT|START_SCREEN_RECORDING|STOP_SCREEN_RECORDING|AUTONOMOUS_PHONE_TASK|PHONE_UI_ACTION|CHATGPT_IMAGE|CHATGPT_ASK|GENERATE_IMAGE|SET_WAKEUP_ROUTINE|RUN_WAKEUP_ANALYSIS|BUILD_WEBSITE|EDIT_WEBSITE|MARKETING_GENERATE|OPEN_WEB_STUDIO|OPEN_MARKETING_STUDIO|OPEN_CHAT_TAB|OPEN_MEMORY_TAB|OPEN_SETTINGS_TAB","actionTarget":"","actionValue":"","memoryTitle":"","memoryContent":"","reminderTitle":"","reminderMinutes":0,"ruleText":""}
        """.trimIndent()

        val directKey = sanitizeApiKey(config.geminiApiKey)
        if (provider == AiProviderPreset.GEMINI_DIRECT && directKey.isNotBlank()) {
            val apiKey = directKey
            val b64 = Base64.encodeToString(wavBytes, Base64.NO_WRAP)
            val parts = JSONArray()
                .put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", "audio/wav")
                            .put("data", b64),
                    ),
                )
                .put(JSONObject().put("text", "$systemContext\n\n$jsonGuide"))

            if (cachedKeyHash != apiKey.hashCode()) {
                CoroutineScope(currentCoroutineContext()).launch(Dispatchers.IO) {
                    runCatching { ensureModelsForKey(apiKey) }
                }
            }
            val now = System.currentTimeMillis()
            val audioDefaults = listOf("gemini-2.5-flash-lite", "gemini-2.5-flash", "gemini-2.0-flash")
            val allAudioModels = (
                listOfNotNull(cachedFastestChatModel) +
                    cachedChatModels +
                    audioDefaults
                )
                .distinct()
                .filter { it.startsWith("gemini-", true) && "tts" !in it && "image" !in it }
            val models = allAudioModels.filter { (chatCooldownUntilMs[it] ?: 0L) <= now }
                .ifEmpty { allAudioModels }
                .take(3)

            // Hedged parallel audio STT + reply race (no blocking discovery, no sequential stall)
            val racedAudioResult: Pair<String, DiyaActionPlan>? = coroutineScope {
                val winner = CompletableDeferred<Pair<String, DiyaActionPlan>?>()
                val calls = CopyOnWriteArrayList<Call>()
                val triggers = models.indices.map { CompletableDeferred<Unit>() }
                val rem = java.util.concurrent.atomic.AtomicInteger(models.size)

                val jobs = models.mapIndexed { idx, modelId ->
                    launch(Dispatchers.IO) {
                        try {
                            if (idx > 0) {
                                val timer = launch {
                                    delay(160L * idx)
                                    triggers[idx - 1].complete(Unit)
                                }
                                triggers[idx - 1].await()
                                timer.cancel()
                            }
                            if (winner.isCompleted) return@launch
                            currentCoroutineContext().ensureActive()

                            val payload = JSONObject().apply {
                                put("contents", JSONArray().put(JSONObject().put("parts", parts)))
                                put("generationConfig", buildGeminiGenConfig(modelId, 768, jsonMime = true, allowThinkingConfig = true))
                            }
                            val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
                            val req = Request.Builder().url(url).post(payload.toString().toRequestBody(JSON_MEDIA_TYPE)).build()
                            val call = okHttp.newCall(req)
                            calls.add(call)
                            val rawResp = try {
                                call.execute().use { resp ->
                                    if (resp.isSuccessful) {
                                        resp.body?.string()
                                    } else {
                                        Log.w(TAG, "Audio STT HTTP ${resp.code} on $modelId")
                                        if (resp.code in listOf(404, 429, 500, 502, 503, 504)) {
                                            chatCooldownUntilMs[modelId] = System.currentTimeMillis() + 30_000L
                                        }
                                        null
                                    }
                                }
                            } finally {
                                calls.remove(call)
                            }
                            if (rawResp == null) {
                                if (idx < models.lastIndex) triggers[idx].complete(Unit)
                                return@launch
                            }
                            val text = extractGeminiCandidateText(rawResp)
                            val obj = if (text.isNotBlank()) extractJsonObjectSafely(text) else null
                            if (obj != null) {
                                chatCooldownUntilMs.remove(modelId)
                                cachedFastestChatModel = modelId
                                val tx = obj.optString("transcript").trim()
                                val resPair = if (tx.isBlank()) null else tx to parseActionPlanJson(obj.toString(), "Gemini Audio ($modelId)")
                                if (winner.complete(resPair)) {
                                    calls.forEach { runCatching { it.cancel() } }
                                }
                                return@launch
                            } else {
                                if (idx < models.lastIndex) triggers[idx].complete(Unit)
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            if (idx < models.lastIndex) triggers[idx].complete(Unit)
                            Log.w(TAG, "Audio STT error on $modelId: ${e.localizedMessage}")
                        } finally {
                            if (rem.decrementAndGet() == 0 && !winner.isCompleted) {
                                winner.complete(null)
                            }
                        }
                    }
                }
                val out = winner.await()
                calls.forEach { runCatching { it.cancel() } }
                jobs.forEach { it.cancel() }
                out
            }
            if (racedAudioResult != null) return@withContext racedAudioResult
        }

        // Built-in Firebase AI Cloud inline audio fallback (hedged 3-tier race, 7.5s budget)
        return@withContext runCatching {
            val res = runWithFallback(
                primary = primaryVisionModel,
                fallback = fallbackVisionModel,
                tertiary = tertiaryVisionModel,
                totalTimeoutMs = AUDIO_VISION_TIMEOUT_MS,
            ) { model, label ->
                val prompt = content {
                    inlineData(wavBytes, "audio/wav")
                    text("$systemContext\n\n$jsonGuide")
                }
                val resp = model.generateContent(prompt)
                val txt = resp.text.orEmpty()
                if (txt.isBlank()) throw IllegalStateException("Empty Firebase audio response")
                txt to label
            }
            val obj = extractJsonObjectSafely(res.first) ?: return@runCatching null
            val tx = obj.optString("transcript").trim()
            if (tx.isBlank()) null else tx to parseActionPlanJson(obj.toString(), "${res.second} Audio")
        }.onFailure {
            Log.w(TAG, "Firebase inline audio fallback failed: ${it.localizedMessage}")
        }.getOrNull()
    }

    private fun extractGeminiCandidateText(rawResp: String): String = runCatching {
        val parts = JSONObject(rawResp)
            .optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts")
            ?: return@runCatching ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val p = parts.optJSONObject(i) ?: continue
            if (p.optBoolean("thought", false)) continue
            val t = p.optString("text")
            if (t.isNotBlank()) sb.append(t)
        }
        sb.toString().trim()
    }.getOrDefault("")

    private fun extractJsonObjectSafely(raw: String): JSONObject? {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        runCatching { return JSONObject(cleaned) }
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start >= 0 && end > start) {
            return runCatching { JSONObject(cleaned.substring(start, end + 1)) }.getOrNull()
        }
        return null
    }

    /**
     * Plans the next single UI action for the Autonomous Phone Agent loop.
     * Supports accessibility tree + optional live screenshot bitmap, HTTP 400 retry,
     * Gemini Direct, OpenRouter/Groq/OpenAI servers, and Firebase AI Cloud fallback.
     */
    suspend fun decideNextPhoneStep(
        goal: String,
        currentPackage: String,
        screenTree: String,
        stepHistory: List<String>,
        config: LocalAppConfig,
        screenBitmap: Bitmap? = null,
    ): JSONObject = withContext(Dispatchers.IO) {
        val safeTree = screenTree.ifBlank { "(Accessibility tree khali hai — screenshot/package dekh ke agla step lo)" }
        val prompt = """
You are an Android UI automation agent operating the phone for ${config.userDisplayName}.
GOAL: $goal
CURRENT FOREGROUND PACKAGE: ${currentPackage.ifBlank { "unknown" }}
PREVIOUS STEPS: ${if (stepHistory.isEmpty()) "None" else stepHistory.joinToString(" -> ")}

VISIBLE SCREEN NODES:
$safeTree

Choose the NEXT SINGLE action as JSON ONLY (no markdown):
{"tool":"open_app|tap|tap_xy|type|swipe_up|swipe_right|scroll_down|scroll_up|back|home|answer_call|confirm_call|wait|done|fail","target":"exact node text or contentDesc or id=... or app name","text":"text to type if tool=type","submit":false,"x":0,"y":0,"reason":"short reason in Hinglish"}
Rules:
- NEVER stop early or say "done" while the target action button (Call, Send, Start call, SIM 1, Answer) is still visible and unclicked!
- If the target app is not open yet, return tool="open_app" with target="AppName".
- For tool="tap", prefer exact text/desc from nodes, or "id=viewId" AND also include approximate "x","y" from @(x,y) as fallback!
- DIALER & PHONE CALL RULES:
  * If a dialer/contact screen is open with a phone number or contact ready, DO NOT stop! Tap the Call/Dial button immediately (id=dialpad_floating_action_button, id=call_button, id=btn_call, id=fab_call, d="Call", d="Dial", or return tool="confirm_call").
  * If a Dual-SIM chooser ("Choose SIM", "SIM 1", "SIM 2") appears, tap "SIM 1" immediately!
  * For incoming calls, return tool="answer_call" (or tap "Answer"/"Accept"/"उठाएं", or tool="swipe_up" if swipe-to-answer).
  * Only return tool="done" for a call AFTER the screen visibly shows "Dialing", "Calling", "Ringing", or an active call timer/Mute/Speaker controls!
- WHATSAPP RULES:
  * To send a message inside a chat, tap the Send button (id=send or d="Send" or d="भेजें"). NEVER tap the "Send to" picker header!
  * If you see "Continue to chat", "Continue", or "Open" interstitial, tap it immediately.
  * To place a call inside a chat, tap "Voice call"/"Audio call"/"Video call" icon in the top bar (or id=menuitem_call / id=menuitem_video_call), then tap "Start call"/"Call"/"Start" on any confirmation dialog.
- CHATGPT / CLAUDE / GEMINI / EMAIL / ANY APP RULES:
  * In ChatGPT/Claude/Gemini/Perplexity, type the prompt into the message/prompt input box (tool="type", target="message"), then tap the Send/Arrow button (d="Send" / d="Send prompt" / id=send_button) — NEVER tap Voice Mode or Stop Generating!
  * In Gmail/Email, verify To/Subject/Body are filled, then tap the Send icon (d="Send" / id=send) immediately.
  * If the user asked to download or save a file/image, wait for generation/page load and tap the "Download" / "Save" / "डाउनलोड" button.
- If you see an editable box/search bar to type into, use tool="type" with target=hint/id, text="...", submit=true if it should search/submit immediately.
- Do not repeat a failed tap on the exact same target more than twice — try the @(x,y) coordinate with tool="tap_xy", or scroll/back/swipe_up.
- NEVER give up easily or return tool="fail" just because a button is slightly off-screen or a popup appeared! First try tapping "OK"/"Allow"/"Continue"/"Yes", scrolling down, swiping up, or waiting.
- If screen is still loading/blank, return tool="wait".
- When the goal is visibly completed on screen, return tool="done" with reason summarizing the result.
        """.trimIndent()

        val scaledBitmap = screenBitmap?.let { bmp ->
            val maxDim = maxOf(bmp.width, bmp.height)
            if (maxDim > 960) {
                val scale = 960f / maxDim
                Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * scale).toInt().coerceAtLeast(1),
                    (bmp.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                bmp
            }
        }

        val provider = AiProviderPreset.safeFrom(config.aiProvider)
        val apiKey = sanitizeApiKey(config.geminiApiKey)
        var lastError = ""

        if (provider == AiProviderPreset.GEMINI_DIRECT && apiKey.isNotBlank()) {
            val parts = JSONArray()
            if (scaledBitmap != null) {
                val baos = ByteArrayOutputStream()
                scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 76, baos)
                val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                parts.put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject().put("mime_type", "image/jpeg").put("data", b64),
                    ),
                )
            }
            parts.put(JSONObject().put("text", prompt))

            val (discovered, _) = ensureModelsForKey(apiKey)
            val candidates = (listOfNotNull(cachedFastestChatModel) + discovered + DEFAULT_CHAT_MODELS).distinct().take(5)
            for (modelId in candidates) {
                for (strictMode in listOf(true, false)) {
                    val payload = JSONObject().apply {
                        put("contents", JSONArray().put(JSONObject().put("parts", parts)))
                        put(
                            "generationConfig",
                            buildGeminiGenConfig(modelId, 512, jsonMime = strictMode, allowThinkingConfig = strictMode),
                        )
                    }
                    val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
                    val req = Request.Builder().url(url).post(payload.toString().toRequestBody(JSON_MEDIA_TYPE)).build()
                    val attempt = runCatching {
                        okHttp.newCall(req).execute().use { resp ->
                            val raw = resp.body?.string().orEmpty()
                            if (!resp.isSuccessful) {
                                val err = runCatching {
                                    JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
                                }.getOrDefault("").ifBlank { "HTTP ${resp.code}" }
                                return@use resp.code to err
                            }
                            val text = JSONObject(raw)
                                .optJSONArray("candidates")?.optJSONObject(0)
                                ?.optJSONObject("content")?.optJSONArray("parts")
                                ?.optJSONObject(0)?.optString("text").orEmpty()
                            200 to text
                        }
                    }.getOrElse { e -> 0 to (e.localizedMessage ?: "Network error") }

                    val code = attempt.first
                    val bodyOrErr = attempt.second
                    if (code == 200 && bodyOrErr.isNotBlank()) {
                        val cleaned = extractJsonObject(bodyOrErr)
                        val parsed = runCatching { JSONObject(cleaned) }.getOrNull()
                        if (parsed != null && parsed.has("tool")) {
                            cachedFastestChatModel = modelId
                            return@withContext parsed
                        }
                    } else if (code != 200) {
                        lastError = bodyOrErr
                        if (code == 400 && strictMode) continue
                        break
                    }
                }
            }
        } else if (provider in listOf(
                AiProviderPreset.OPENROUTER,
                AiProviderPreset.GROQ,
                AiProviderPreset.OPENAI,
                AiProviderPreset.CUSTOM_SERVER,
            ) && config.customServerUrl.isNotBlank()
        ) {
            val cleanBase = config.customServerUrl.trim().trimEnd('/')
            val rawPath = config.customServerPath.trim()
            val path = if (rawPath.isEmpty() || rawPath.startsWith("/")) rawPath else "/$rawPath"
            val reqJson = JSONObject().apply {
                put("model", config.customServerModel.ifBlank { "gpt-4o-mini" })
                put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
            }
            val reqBuilder = Request.Builder().url("$cleanBase$path").post(reqJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            if (config.customServerApiKey.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer ${config.customServerApiKey.trim()}")
            }
            val serverTxt = runCatching {
                okHttp.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        lastError = "HTTP ${resp.code}"
                        return@use ""
                    }
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    obj.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty()
                        .ifBlank { obj.optString("reply") }
                }
            }.getOrDefault("")
            if (serverTxt.isNotBlank()) {
                val cleaned = extractJsonObject(serverTxt)
                runCatching {
                    val parsed = JSONObject(cleaned)
                    if (parsed.has("tool")) return@withContext parsed
                }
            }
        }

        // Firebase AI Cloud fallback (multimodal when screenshot bitmap is available)
        val cloudResp = runCatching {
            runWithFallback(primaryVisionModel, fallbackVisionModel) { model, _ ->
                if (scaledBitmap != null) {
                    val p = content {
                        image(scaledBitmap)
                        text(prompt)
                    }
                    (model.generateContent(p).text.orEmpty()) to "Cloud"
                } else {
                    (model.generateContent(prompt).text.orEmpty()) to "Cloud"
                }
            }.first
        }.getOrElse { e ->
            if (lastError.isBlank()) lastError = e.localizedMessage ?: "Cloud fallback error"
            ""
        }
        val cleaned = extractJsonObject(cloudResp)
        runCatching {
            val obj = JSONObject(cleaned)
            if (obj.has("tool")) obj else throw IllegalStateException("Missing tool field")
        }.getOrElse {
            val detail = if (lastError.isNotBlank()) " ($lastError)" else ""
            JSONObject().put("tool", "fail").put("reason", "Display analysis fail$detail — dubara try karein.")
        }
    }

    /**
     * Captures the EXACT pixel center (x, y) of any requested button, banner, icon, or label
     * visible on a live phone screenshot — even for custom-drawn overlays like TikTok's top
     * "Continue editing this post? [Save draft] [Edit]" banner where Accessibility nodes fail.
     */
    suspend fun locateScreenTargetByVision(
        targetDescription: String,
        screenshot: Bitmap,
        screenWidth: Int,
        screenHeight: Int,
        screenTree: String,
        config: LocalAppConfig,
    ): Pair<Float, Float>? = withContext(Dispatchers.IO) {
        val cleanTarget = targetDescription.trim()
        if (cleanTarget.isEmpty() || screenWidth <= 0 || screenHeight <= 0) return@withContext null

        val maxDim = maxOf(screenshot.width, screenshot.height)
        val scaledBitmap = if (maxDim > 1080) {
            val scale = 1080f / maxDim
            Bitmap.createScaledBitmap(
                screenshot,
                (screenshot.width * scale).toInt().coerceAtLeast(1),
                (screenshot.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            screenshot
        }

        val safeTree = screenTree.take(1800)
        val prompt = """
You are a precision Android screen-tap detector.
USER WANTS TO TAP: "$cleanTarget"
Note: The user may speak in Hindi/Devanagari, Hinglish, or English (e.g. "सेव ड्राफ्ट" = "Save draft", "पोस्ट" = "Post", "एडिट" = "Edit", "ओके" = "OK", "कैंसल" = "Cancel", "सेंड" = "Send", "डाउनलोड" = "Download").
Scan the ENTIRE screenshot carefully including top floating banners, toast popups, pill buttons, bottom bars, icons, and dialogs.
Ignore any small "Diya" floating assistant indicator if visible.

Optional node hints:
$safeTree

Return ONLY strict JSON (no markdown, no explanation) with the normalized 0..1000 center coordinates of the target button/element:
{"found":true,"x":500,"y":120,"label":"exact visible text"}
If the requested target is genuinely NOT visible anywhere on the screenshot, return:
{"found":false,"x":0,"y":0,"label":""}
        """.trimIndent()

        val provider = AiProviderPreset.safeFrom(config.aiProvider)
        val apiKey = sanitizeApiKey(config.geminiApiKey)

        if (provider == AiProviderPreset.GEMINI_DIRECT && apiKey.isNotBlank()) {
            val baos = ByteArrayOutputStream()
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            val parts = JSONArray()
                .put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject().put("mime_type", "image/jpeg").put("data", b64),
                    ),
                )
                .put(JSONObject().put("text", prompt))

            val (discovered, _) = ensureModelsForKey(apiKey)
            val candidates = (listOfNotNull(cachedFastestChatModel) + discovered + DEFAULT_CHAT_MODELS).distinct().take(4)
            for (modelId in candidates) {
                for (strictMode in listOf(true, false)) {
                    val payload = JSONObject().apply {
                        put("contents", JSONArray().put(JSONObject().put("parts", parts)))
                        put(
                            "generationConfig",
                            buildGeminiGenConfig(modelId, 160, jsonMime = strictMode, allowThinkingConfig = strictMode),
                        )
                    }
                    val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
                    val req = Request.Builder().url(url).post(payload.toString().toRequestBody(JSON_MEDIA_TYPE)).build()
                    val result = runCatching {
                        okHttp.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) return@use resp.code to ""
                            val raw = resp.body?.string().orEmpty()
                            val text = JSONObject(raw)
                                .optJSONArray("candidates")?.optJSONObject(0)
                                ?.optJSONObject("content")?.optJSONArray("parts")
                                ?.optJSONObject(0)?.optString("text").orEmpty()
                            200 to text
                        }
                    }.getOrDefault(0 to "")
                    if (result.first == 200 && result.second.isNotBlank()) {
                        cachedFastestChatModel = modelId
                        val pt = parseVisionTapPoint(result.second, screenWidth, screenHeight)
                        if (pt != null) return@withContext pt
                        val parsed = runCatching { JSONObject(extractJsonObject(result.second)) }.getOrNull()
                        if (parsed != null && parsed.has("found") && !parsed.optBoolean("found", false)) {
                            return@withContext null
                        }
                    } else if (result.first == 400 && strictMode) {
                        continue
                    } else if (result.first != 200) {
                        break
                    }
                }
            }
        }

        // Firebase AI Cloud Vision fallback (works even without user Gemini API key)
        val cloudResp = runCatching {
            runWithFallback(primaryVisionModel, fallbackVisionModel) { model, _ ->
                val p = content {
                    image(scaledBitmap)
                    text(prompt)
                }
                (model.generateContent(p).text.orEmpty()) to "Cloud Vision"
            }.first
        }.getOrDefault("")
        parseVisionTapPoint(cloudResp, screenWidth, screenHeight)
    }

    /**
     * Generates an image Bitmap directly via Gemini Image Generation or OpenAI DALL-E when available.
     */
    suspend fun generateImageBitmap(prompt: String, config: LocalAppConfig): Pair<Bitmap, String>? = withContext(Dispatchers.IO) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) return@withContext null

        // 1) OpenAI Images API if OpenAI key is configured
        val provider = AiProviderPreset.safeFrom(config.aiProvider)
        if ((provider == AiProviderPreset.OPENAI || config.customServerUrl.contains("openai.com", true)) &&
            config.customServerApiKey.isNotBlank()
        ) {
            val base = config.customServerUrl.ifBlank { "https://api.openai.com/v1" }.trimEnd('/')
            val body = JSONObject()
                .put("model", "dall-e-3")
                .put("prompt", cleanPrompt)
                .put("n", 1)
                .put("size", "1024x1024")
                .put("response_format", "b64_json")
            val req = Request.Builder()
                .url("$base/images/generations")
                .addHeader("Authorization", "Bearer ${config.customServerApiKey.trim()}")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            runCatching {
                okHttp.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val b64 = JSONObject(resp.body?.string().orEmpty())
                            .optJSONArray("data")?.optJSONObject(0)?.optString("b64_json").orEmpty()
                        if (b64.isNotBlank()) {
                            val bytes = Base64.decode(b64, Base64.DEFAULT)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { bmp ->
                                return@withContext bmp to "OpenAI DALL-E 3"
                            }
                        }
                    }
                }
            }
        }

        // 2) Gemini Image Generation REST API using Gemini API Key
        val apiKey = sanitizeApiKey(config.geminiApiKey)
        if (apiKey.isNotBlank()) {
            val imageModels = listOf(
                "gemini-2.5-flash-image",
                "gemini-2.0-flash-preview-image-generation",
                "gemini-2.0-flash-exp-image-generation",
            )
            val payload = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", cleanPrompt))),
                    ),
                )
                put(
                    "generationConfig",
                    JSONObject().put("responseModalities", JSONArray().put("TEXT").put("IMAGE")),
                )
            }
            for (modelId in imageModels) {
                val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
                val req = Request.Builder().url(url).post(payload.toString().toRequestBody(JSON_MEDIA_TYPE)).build()
                runCatching {
                    okHttp.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use
                        val parts = JSONObject(resp.body?.string().orEmpty())
                            .optJSONArray("candidates")?.optJSONObject(0)
                            ?.optJSONObject("content")?.optJSONArray("parts") ?: return@use
                        for (i in 0 until parts.length()) {
                            val inline = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                            val b64 = inline.optString("data")
                            if (b64.isNotBlank()) {
                                val bytes = Base64.decode(b64, Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { bmp ->
                                    return@withContext bmp to "Gemini Image ($modelId)"
                                }
                            }
                        }
                    }
                }
            }
        }
        null
    }

    internal fun buildGeminiGenConfig(
        modelId: String,
        maxTokens: Int,
        jsonMime: Boolean,
        allowThinkingConfig: Boolean,
    ): JSONObject = JSONObject().apply {
        val isGemma = modelId.startsWith("gemma", ignoreCase = true)
        val isLegacy20 = modelId.startsWith("gemini-2.0", ignoreCase = true)
        val safeMaxTokens = if (isGemma || isLegacy20) maxTokens.coerceAtMost(8192) else maxTokens
        if (jsonMime && !isGemma) put("responseMimeType", "application/json")
        put("maxOutputTokens", safeMaxTokens)
        if (allowThinkingConfig && !isGemma) {
            when {
                modelId.startsWith("gemini-4", ignoreCase = true) ->
                    put("thinkingConfig", JSONObject().put("thinkingLevel", "LOW"))
                modelId.startsWith("gemini-2.5") || modelId.contains("flash-latest") || modelId.contains("flash-lite-latest") ->
                    put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
                modelId.startsWith("gemini-3") ->
                    put("thinkingConfig", JSONObject().put("thinkingLevel", "MINIMAL"))
            }
        }
    }

    private fun isActualApiKeyRejection(statusCode: Int, errorMessage: String): Boolean {
        if (statusCode == 401 || statusCode == 403) return true
        val lower = errorMessage.lowercase()
        return "api key" in lower || "api_key" in lower || "key not valid" in lower || "permission denied" in lower
    }

    private suspend fun callGeminiDirectRest(
        apiKey: String,
        systemContext: String,
        userMessage: String,
        attachedImage: Bitmap?,
        onStreamingPreview: (String) -> Unit = {},
        onReplyCompleteForTts: (String) -> Unit = {},
    ): DiyaActionPlan = withContext(Dispatchers.IO) {
        val parts = JSONArray()
        if (attachedImage != null) {
            val baos = ByteArrayOutputStream()
            attachedImage.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "image/jpeg")
                        .put("data", b64),
                ),
            )
        }
        val jsonGuide = """
Valid JSON ONLY (put "reply" first, no markdown):
{"reply":"1-2 short natural voice sentences","actionType":"NONE|<ACTION_FROM_LIST>","actionTarget":"","actionValue":"","memoryTitle":"","memoryContent":"","reminderTitle":"","reminderMinutes":0,"ruleText":""}
        """.trimIndent()
        parts.put(
            JSONObject().put(
                "text",
                "$systemContext\n$jsonGuide\nUser: $userMessage",
            ),
        )

        // Fire model discovery async in background if needed (0ms blocking delay)
        val discoveryJob = if (cachedKeyHash != apiKey.hashCode()) {
            CoroutineScope(currentCoroutineContext()).launch(Dispatchers.IO) {
                runCatching { ensureModelsForKey(apiKey) }
            }
        } else {
            null
        }

        val now = System.currentTimeMillis()
        val fastFirst = listOfNotNull(cachedFastestChatModel)
        val initialPool = (fastFirst + cachedChatModels + DEFAULT_CHAT_MODELS).distinct()
        val freshWave1 = initialPool.filter { (chatCooldownUntilMs[it] ?: 0L) <= now }
            .ifEmpty { initialPool }
            .take(5)

        var lastError = "Gemini API call failed"

        val wave1 = raceGeminiRestModels(
            candidates = freshWave1,
            apiKey = apiKey,
            parts = parts,
            staggerMs = 120L,
            onStreamingPreview = onStreamingPreview,
            onReplyCompleteForTts = onReplyCompleteForTts,
        )
        if (wave1.winner != null) {
            discoveryJob?.cancel()
            return@withContext wave1.winner
        }
        if (wave1.isKeyError) {
            discoveryJob?.cancel()
            throw IllegalStateException("Gemini Key Error: ${wave1.errorMessage}")
        }
        if (wave1.errorMessage.isNotBlank()) lastError = wave1.errorMessage

        // Wave 2: remaining candidates in super-fast 110ms hedged race
        discoveryJob?.join()
        val (discovered, _) = if (cachedKeyHash == apiKey.hashCode()) {
            cachedChatModels to cachedTtsModels
        } else {
            ensureModelsForKey(apiKey)
        }
        val wave2Candidates = (discovered + DEFAULT_CHAT_MODELS).distinct()
            .filter { it !in freshWave1 && (chatCooldownUntilMs[it] ?: 0L) <= System.currentTimeMillis() }
            .take(6)
        if (wave2Candidates.isNotEmpty()) {
            val wave2 = raceGeminiRestModels(
                candidates = wave2Candidates,
                apiKey = apiKey,
                parts = parts,
                staggerMs = 110L,
                onStreamingPreview = onStreamingPreview,
                onReplyCompleteForTts = onReplyCompleteForTts,
            )
            if (wave2.winner != null) {
                return@withContext wave2.winner
            }
            if (wave2.isKeyError) {
                throw IllegalStateException("Gemini Key Error: ${wave2.errorMessage}")
            }
            if (wave2.errorMessage.isNotBlank()) lastError = wave2.errorMessage
        }

        // Wave 3: final parallel sweep across low-contention models (ignores cooldowns)
        val wave3Candidates = ((discovered + DEFAULT_CHAT_MODELS).distinct() - freshWave1.toSet() - wave2Candidates.toSet())
            .ifEmpty { listOf("gemma-3-27b-it", "gemini-2.0-flash", "gemini-2.5-flash", "gemini-flash-latest") }
            .take(4)
        if (wave3Candidates.isNotEmpty()) {
            val wave3 = raceGeminiRestModels(
                candidates = wave3Candidates,
                apiKey = apiKey,
                parts = parts,
                staggerMs = 100L,
                onStreamingPreview = onStreamingPreview,
                onReplyCompleteForTts = onReplyCompleteForTts,
            )
            if (wave3.winner != null) {
                return@withContext wave3.winner
            }
            if (wave3.errorMessage.isNotBlank()) lastError = wave3.errorMessage
        }

        // Seamless fallback to 3-tier hedged Firebase AI Cloud
        if (attachedImage == null) {
            val cloudPlan = runCatching {
                val (jsonString, engineLabel) = runWithFallback(
                    primary = primaryStructuredModel,
                    fallback = fallbackStructuredModel,
                    tertiary = tertiaryStructuredModel,
                    totalTimeoutMs = PRIMARY_TIMEOUT_MS,
                ) { model, label ->
                    val buffer = StringBuilder()
                    var earlyTtsFired = false
                    model.generateContentStream("$systemContext\n$jsonGuide\nUser: $userMessage").collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            val soFar = buffer.toString()
                            val partial = extractPartialReplyField(soFar)
                            if (!partial.isNullOrBlank()) onStreamingPreview(partial)
                            if (!earlyTtsFired) {
                                val completed = extractCompletedReplyField(soFar)
                                if (!completed.isNullOrBlank()) {
                                    earlyTtsFired = true
                                    onReplyCompleteForTts(completed)
                                }
                            }
                        }
                    }
                    val res = buffer.toString().trim()
                    if (res.isBlank()) throw IllegalStateException("Empty cloud response")
                    res to label
                }
                parseActionPlanJson(jsonString, engineLabel)
            }.onFailure {
                Log.w(TAG, "Cloud fallback after direct models failed", it)
            }.getOrNull()
            if (cloudPlan != null) return@withContext cloudPlan
        }

        val errLower = lastError.lowercase()
        val friendly = if (TRANSIENT_SERVER_ERROR_PHRASES.any { it in errLower } ||
            TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(errLower)
        ) {
            "Server par abhi load zyada hai (429/503) — ek second baad phir try karein."
        } else {
            lastError
        }
        throw IllegalStateException(friendly)
    }

    private data class RaceOutcome(
        val winner: DiyaActionPlan? = null,
        val errorMessage: String = "",
        val isKeyError: Boolean = false,
    )

    private suspend fun raceGeminiRestModels(
        candidates: List<String>,
        apiKey: String,
        parts: JSONArray,
        staggerMs: Long,
        onStreamingPreview: (String) -> Unit,
        onReplyCompleteForTts: (String) -> Unit,
    ): RaceOutcome = coroutineScope {
        if (candidates.isEmpty()) return@coroutineScope RaceOutcome()

        val winnerDeferred = CompletableDeferred<RaceOutcome>()
        val activeCalls = CopyOnWriteArrayList<Call>()
        val streamOwner = AtomicBoolean(false)
        val remaining = java.util.concurrent.atomic.AtomicInteger(candidates.size)
        val earlyAdvance = candidates.indices.map { CompletableDeferred<Unit>() }
        var fallbackError = ""
        val errLock = Any()

        val jobs = candidates.mapIndexed { idx, modelId ->
            launch(Dispatchers.IO) {
                try {
                    if (idx > 0) {
                        val timerJob = launch {
                            delay(staggerMs * idx)
                            earlyAdvance[idx - 1].complete(Unit)
                        }
                        earlyAdvance[idx - 1].await()
                        timerJob.cancel()
                    }
                    if (winnerDeferred.isCompleted) return@launch
                    currentCoroutineContext().ensureActive()

                    var claimedStream = false
                    var attempt = executeGeminiRestStreaming(
                        modelId = modelId,
                        apiKey = apiKey,
                        parts = parts,
                        jsonMime = !modelId.startsWith("gemma", ignoreCase = true),
                        allowThinkingConfig = !modelId.startsWith("gemma", ignoreCase = true),
                        activeCalls = activeCalls,
                        tryClaimStream = {
                            if (claimedStream) true
                            else if (streamOwner.compareAndSet(false, true)) {
                                claimedStream = true
                                true
                            } else {
                                false
                            }
                        },
                        onStreamingPreview = onStreamingPreview,
                        onReplyCompleteForTts = onReplyCompleteForTts,
                    )

                    if (attempt.statusCode == 400 && !winnerDeferred.isCompleted) {
                        attempt = executeGeminiRestSingleShot(
                            modelId = modelId,
                            apiKey = apiKey,
                            parts = parts,
                            jsonMime = false,
                            allowThinkingConfig = false,
                            activeCalls = activeCalls,
                        )
                    }

                    if (attempt.plan != null) {
                        chatCooldownUntilMs.remove(modelId)
                        cachedFastestChatModel = modelId
                        if (winnerDeferred.complete(RaceOutcome(winner = attempt.plan))) {
                            activeCalls.forEach { runCatching { it.cancel() } }
                        }
                        return@launch
                    }

                    if (claimedStream) {
                        streamOwner.set(false)
                    }

                    // Wake next hedged racer immediately when this model fails quickly (e.g. 503/429/404)
                    if (idx < candidates.lastIndex) {
                        earlyAdvance[idx].complete(Unit)
                    }

                    if (attempt.isKeyError) {
                        if (winnerDeferred.complete(RaceOutcome(errorMessage = attempt.errorMessage, isKeyError = true))) {
                            activeCalls.forEach { runCatching { it.cancel() } }
                        }
                        return@launch
                    }

                    if (attempt.statusCode in listOf(400, 404, 429, 500, 502, 503, 504)) {
                        chatCooldownUntilMs[modelId] = System.currentTimeMillis() + 35_000L
                        if (cachedFastestChatModel == modelId) cachedFastestChatModel = null
                    }
                    if (attempt.errorMessage.isNotBlank()) {
                        synchronized(errLock) { fallbackError = attempt.errorMessage }
                    }
                } finally {
                    if (remaining.decrementAndGet() == 0 && !winnerDeferred.isCompleted) {
                        winnerDeferred.complete(RaceOutcome(errorMessage = fallbackError))
                    }
                }
            }
        }

        val outcome = winnerDeferred.await()
        activeCalls.forEach { runCatching { it.cancel() } }
        jobs.forEach { it.cancel() }
        outcome
    }

    private data class RestAttemptResult(
        val plan: DiyaActionPlan? = null,
        val statusCode: Int = 0,
        val errorMessage: String = "",
        val isKeyError: Boolean = false,
    )

    private fun executeGeminiRestStreaming(
        modelId: String,
        apiKey: String,
        parts: JSONArray,
        jsonMime: Boolean,
        allowThinkingConfig: Boolean,
        activeCalls: CopyOnWriteArrayList<Call>,
        tryClaimStream: () -> Boolean,
        onStreamingPreview: (String) -> Unit,
        onReplyCompleteForTts: (String) -> Unit,
    ): RestAttemptResult {
        val payload = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            put("generationConfig", buildGeminiGenConfig(modelId, 520, jsonMime, allowThinkingConfig))
        }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:streamGenerateContent?alt=sse&key=$apiKey"
        val req = Request.Builder().url(url).post(payload.toString().toRequestBody(JSON_MEDIA_TYPE)).build()
        val call = okHttp.newCall(req)
        activeCalls.add(call)
        return try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    val rawErr = resp.body?.string().orEmpty()
                    val msg = runCatching {
                        JSONObject(rawErr).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("").ifBlank { "HTTP ${resp.code}: $rawErr" }
                    return@use RestAttemptResult(
                        statusCode = resp.code,
                        errorMessage = msg,
                        isKeyError = isActualApiKeyRejection(resp.code, msg),
                    )
                }
                val source = resp.body?.source()
                    ?: return@use RestAttemptResult(statusCode = 500, errorMessage = "Empty stream")
                val buffer = StringBuilder()
                var earlyTtsFired = false
                var isStreamOwner = false
                while (true) {
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val dataStr = line.removePrefix("data:").trim()
                    if (dataStr.isEmpty() || dataStr == "[DONE]") continue
                    val delta = runCatching {
                        JSONObject(dataStr)
                            .optJSONArray("candidates")?.optJSONObject(0)
                            ?.optJSONObject("content")?.optJSONArray("parts")
                            ?.optJSONObject(0)?.optString("text").orEmpty()
                    }.getOrDefault("")
                    if (delta.isNotEmpty()) {
                        buffer.append(delta)
                        if (!isStreamOwner) {
                            isStreamOwner = tryClaimStream()
                        }
                        if (isStreamOwner) {
                            val soFar = buffer.toString()
                            val partial = extractPartialReplyField(soFar)
                            if (!partial.isNullOrBlank()) {
                                onStreamingPreview(partial)
                            }
                            if (!earlyTtsFired) {
                                val completed = extractCompletedReplyField(soFar)
                                if (!completed.isNullOrBlank() && isConfirmedNoActionPrefix(soFar)) {
                                    earlyTtsFired = true
                                    onReplyCompleteForTts(completed)
                                }
                            }
                        }
                    }
                }
                val full = buffer.toString().trim()
                if (full.isNotBlank()) {
                    RestAttemptResult(plan = parseActionPlanJson(full, "Gemini ($modelId)"))
                } else {
                    RestAttemptResult(statusCode = 500, errorMessage = "Empty stream reply")
                }
            }
        } catch (e: Exception) {
            RestAttemptResult(errorMessage = e.localizedMessage ?: "Network error")
        } finally {
            activeCalls.remove(call)
        }
    }

    private fun executeGeminiRestSingleShot(
        modelId: String,
        apiKey: String,
        parts: JSONArray,
        jsonMime: Boolean,
        allowThinkingConfig: Boolean,
        activeCalls: CopyOnWriteArrayList<Call>,
    ): RestAttemptResult {
        val payload = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            put("generationConfig", buildGeminiGenConfig(modelId, 520, jsonMime, allowThinkingConfig))
        }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
        val req = Request.Builder().url(url).post(payload.toString().toRequestBody(JSON_MEDIA_TYPE)).build()
        val call = okHttp.newCall(req)
        activeCalls.add(call)
        return try {
            call.execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val msg = runCatching {
                        JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("").ifBlank { "HTTP ${resp.code}: $raw" }
                    return@use RestAttemptResult(
                        statusCode = resp.code,
                        errorMessage = msg,
                        isKeyError = isActualApiKeyRejection(resp.code, msg),
                    )
                }
                val text = runCatching {
                    JSONObject(raw)
                        .optJSONArray("candidates")?.optJSONObject(0)
                        ?.optJSONObject("content")?.optJSONArray("parts")
                        ?.optJSONObject(0)?.optString("text").orEmpty()
                }.getOrDefault("")
                if (text.isNotBlank()) {
                    RestAttemptResult(plan = parseActionPlanJson(text, "Gemini ($modelId)"))
                } else {
                    RestAttemptResult(statusCode = 500, errorMessage = "Empty reply")
                }
            }
        } catch (e: Exception) {
            RestAttemptResult(errorMessage = e.localizedMessage ?: "Network error")
        } finally {
            activeCalls.remove(call)
        }
    }

    /**
     * Detects queries that benefit from live Google Search grounding right inside Chat/Voice
     * (like Gemini / ChatGPT), while never hijacking phone calls, WhatsApp, alarms, or device actions.
     */
    fun isLiveSearchQuery(rawText: String): Boolean {
        val low = rawText.trim().lowercase()
        if (low.length < 4) return false
        val deviceWords = listOf(
            "call", "कॉल", "dial", "phone laga", "फोन लगा", "whatsapp", "व्हाट्सएप",
            "timer", "टाइमर", "alarm", "अलार्म", "flashlight", "torch", "टॉर्च",
            "volume", "mute", "speaker", "screenshot", "record", "open app",
            "website banao", "sms", "message bhej", "msg bhej", "reply", "reminder",
            "auto answer", "call uthao", "call kaato", "call cut",
            "email", "gmail", "mail bhej", "ईमेल", "chatgpt", "claude", "telegram", "instagram", "download", "डाउनलोड",
        )
        if (deviceWords.any { it in low }) return false

        val explicitSearch = listOf(
            "search", "google", "lookup", "find out", "web search", "internet par",
            "सर्च", "खोजो", "गूगल", "पता करो", "नेट पर",
        )
        if (explicitSearch.any { it in low }) return true

        val liveInfoMarkers = listOf(
            "news", "latest", "today", "aaj ka", "aaj ki", "current", "live", "score",
            "price", "rate", "gold rate", "petrol", "diesel", "weather", "mausam",
            "temperature", "ipl", "cricket", "stock", "bitcoin", "crypto", "dollar",
            "who is", "who won", "what is", "what are", "what happened", "how to", "why is", "when is", "where is",
            "explain ", "difference between", "tell me about", "release date",
            "kaun hai", "kya hua", "kya hai", "kya hota", "kitna hai", "kaise ", "kyu ", "kyun ",
            "kab hai", "kahan hai", "batao", "meaning of",
            "ताजा", "न्यूज़", "समाचार", "मौसम", "भाव", "कीमत", "स्कोर", "कौन है", "आज का", "आज की",
            "क्या है", "क्या होता", "कैसे ", "क्यों ", "कब ", "कहां ", "बताओ", "कति छ", "को हो",
        )
        return liveInfoMarkers.any { it in low }
    }

    internal fun extractGroundingSources(rootJson: JSONObject): List<com.example.data.SearchSource> {
        val chunks = rootJson
            .optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("groundingMetadata")
            ?.optJSONArray("groundingChunks") ?: return emptyList()
        val results = mutableListOf<com.example.data.SearchSource>()
        for (i in 0 until chunks.length()) {
            val web = chunks.optJSONObject(i)?.optJSONObject("web") ?: continue
            val uri = web.optString("uri").trim()
            if (!uri.startsWith("http://") && !uri.startsWith("https://")) continue
            val title = web.optString("title").trim()
                .ifBlank { uri.removePrefix("https://").removePrefix("http://").substringBefore("/") }
            if (results.none { it.url == uri }) {
                results += com.example.data.SearchSource(title = title.take(56), url = uri)
            }
            if (results.size >= 5) break
        }
        return results
    }

    suspend fun askWithGoogleSearch(
        query: String,
        config: LocalAppConfig,
        memories: List<MemoryItem> = emptyList(),
        recentMessages: List<ChatMessage> = emptyList(),
        onStreamingPreview: (String) -> Unit = {},
    ): DiyaActionPlan? = withContext(Dispatchers.IO) {
        val apiKey = sanitizeApiKey(config.geminiApiKey)
        if (apiKey.isEmpty()) return@withContext null

        onStreamingPreview("Searching the web…")
        val nowStr = buildCurrentClockString()
        val langInstr = buildLanguageInstruction(config.preferredLanguage)
        val personaInstr = buildPersonaInstruction(config)
        val memCtx = memories.take(6).joinToString("; ") { "${it.title}: ${it.content}" }
        val recentCtx = recentMessages.takeLast(10).joinToString(" | ") { "${it.role}: ${it.text.take(180)}" }
        val sessionCtx = com.example.data.DiyaSessionMemory.buildContextSnippet()
        val prompt = buildString {
            append("You are ${config.assistantName}, a smart, helpful AI personal assistant like Gemini and ChatGPT. ")
            append("Current Date & Time: $nowStr. ")
            append("$langInstr $personaInstr ")
            append("Answer clearly, accurately, and concisely (2-4 sentences or short clean bullets — friendly for both reading in Chat and speaking aloud). Never output raw JSON or markdown code fences. ")
            if (sessionCtx.isNotBlank()) append("Active session memory: $sessionCtx. ")
            if (memCtx.isNotBlank()) append("User memory: $memCtx. ")
            if (recentCtx.isNotBlank()) append("Full recent chat history: $recentCtx. ")
            append("\nUser question: $query")
        }

        val (discovered, _) = ensureModelsForKey(apiKey)
        val candidates = (
            listOf("gemini-2.5-flash", "gemini-2.0-flash") +
                listOfNotNull(cachedFastestChatModel) +
                discovered +
                DEFAULT_CHAT_MODELS
            ).filter { !it.startsWith("gemma", ignoreCase = true) }.distinct().take(5)

        val parts = JSONArray().put(JSONObject().put("text", prompt))
        for (modelId in candidates) {
            for (toolKey in listOf("google_search", "googleSearch")) {
                val payload = JSONObject().apply {
                    put("contents", JSONArray().put(JSONObject().put("parts", parts)))
                    put("tools", JSONArray().put(JSONObject().put(toolKey, JSONObject())))
                    put("generationConfig", JSONObject().put("temperature", 0.4).put("maxOutputTokens", 760))
                }
                val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
                val req = Request.Builder().url(url).post(payload.toString().toRequestBody(JSON_MEDIA_TYPE)).build()
                val found = runCatching {
                    studioHttp.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val raw = resp.body?.string().orEmpty()
                        val root = JSONObject(raw)
                        val textParts = root.optJSONArray("candidates")?.optJSONObject(0)
                            ?.optJSONObject("content")?.optJSONArray("parts")
                        val fullText = buildString {
                            if (textParts != null) {
                                for (i in 0 until textParts.length()) {
                                    val t = textParts.optJSONObject(i)?.optString("text").orEmpty()
                                    if (t.isNotEmpty()) append(t)
                                }
                            }
                        }.trim()
                        if (fullText.isBlank()) return@use null
                        val sources = extractGroundingSources(root)
                        DiyaActionPlan(
                            reply = fullText,
                            actionType = "NONE",
                            engineUsed = "Diya Web Search",
                            webSources = sources,
                        )
                    }
                }.getOrNull()
                if (found != null) {
                    cachedFastestChatModel = modelId
                    return@withContext found
                }
            }
        }
        // Fallback: if grounding tool is unavailable on this key/model, answer directly so user ALWAYS gets a reply!
        for (modelId in candidates.take(2)) {
            val payload = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().put("parts", parts)))
                put("generationConfig", JSONObject().put("temperature", 0.5).put("maxOutputTokens", 700))
            }
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
            val req = Request.Builder().url(url).post(payload.toString().toRequestBody(JSON_MEDIA_TYPE)).build()
            val fallback = runCatching {
                studioHttp.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val root = JSONObject(resp.body?.string().orEmpty())
                    val textParts = root.optJSONArray("candidates")?.optJSONObject(0)
                        ?.optJSONObject("content")?.optJSONArray("parts")
                    val fullText = buildString {
                        if (textParts != null) {
                            for (i in 0 until textParts.length()) {
                                val t = textParts.optJSONObject(i)?.optString("text").orEmpty()
                                if (t.isNotEmpty()) append(t)
                            }
                        }
                    }.trim()
                    if (fullText.isBlank()) return@use null
                    DiyaActionPlan(reply = fullText, actionType = "NONE", engineUsed = "Diya Search Answer")
                }
            }.getOrNull()
            if (fallback != null) return@withContext fallback
        }
        null
    }

    private suspend fun callCustomServer(
        userMessage: String,
        systemContext: String,
        config: LocalAppConfig,
        memories: List<MemoryItem>,
        recentMessages: List<ChatMessage>,
    ): DiyaActionPlan = withContext(Dispatchers.IO) {
        val cleanBase = config.customServerUrl.trim().trimEnd('/')
        val rawPath = config.customServerPath.trim()
        val path = if (rawPath.isEmpty() || rawPath.startsWith("/")) rawPath else "/$rawPath"
        val fullUrl = "$cleanBase$path"
        val format = CustomServerFormat.safeFrom(config.customServerFormat)
        val modelId = config.customServerModel.ifBlank { "diya-assistant" }
        val apiKey = config.customServerApiKey.trim()

        val bodyJson = when (format) {
            CustomServerFormat.OPENAI -> {
                val msgs = JSONArray()
                msgs.put(
                    JSONObject()
                        .put("role", "system")
                        .put(
                            "content",
                            "$systemContext\n\nReturn ONLY valid JSON matching: {\"reply\":\"...\",\"actionType\":\"NONE|STOP_TASK|GO_BACK|WHATSAPP_SEND_VOICE_NOTE|WHATSAPP_SEND_MESSAGE|WHATSAPP_CALL|WHATSAPP_READ_MESSAGES|PLAY_MUSIC|TORCH_ON|TORCH_OFF|OPEN_APP|SEARCH_YOUTUBE|OPEN_URL|BROWSE_AND_READ|SET_TIMER|SET_ALARM|START_STOPWATCH|STOP_STOPWATCH|RESET_STOPWATCH|LAP_STOPWATCH|VOLUME_UP|VOLUME_DOWN|VOLUME_MUTE|VOLUME_MAX|SET_RINGER_MODE|OPEN_CAMERA|OPEN_CALCULATOR|OPEN_CALENDAR|OPEN_WIFI_SETTINGS|OPEN_BLUETOOTH_SETTINGS|OPEN_DISPLAY_SETTINGS|OPEN_SOUND_SETTINGS|OPEN_BATTERY_SETTINGS|OPEN_LOCATION_SETTINGS|OPEN_HOTSPOT_SETTINGS|OPEN_AIRPLANE_SETTINGS|NAVIGATE_MAPS|SEND_EMAIL|COPY_CLIPBOARD|DIAL_NUMBER|SEND_SMS|SAVE_MEMORY|ADD_REMINDER|ADD_RULE|RUN_MACRO|READ_SCREEN|READ_NOTIFICATIONS|TAKE_SCREENSHOT|START_SCREEN_RECORDING|STOP_SCREEN_RECORDING|AUTONOMOUS_PHONE_TASK|PHONE_UI_ACTION|CHATGPT_IMAGE|CHATGPT_ASK|GENERATE_IMAGE|SET_WAKEUP_ROUTINE|RUN_WAKEUP_ANALYSIS|BUILD_WEBSITE|EDIT_WEBSITE|MARKETING_GENERATE|OPEN_WEB_STUDIO|OPEN_MARKETING_STUDIO|OPEN_CHAT_TAB|OPEN_MEMORY_TAB|OPEN_SETTINGS_TAB\",\"actionTarget\":\"\",\"actionValue\":\"\",\"memoryTitle\":\"\",\"memoryContent\":\"\",\"reminderTitle\":\"\",\"reminderMinutes\":0,\"ruleText\":\"\"}",
                        ),
                )
                recentMessages.takeLast(16).forEach { msg ->
                    msgs.put(
                        JSONObject()
                            .put("role", if (msg.role == "USER") "user" else "assistant")
                            .put("content", msg.text),
                    )
                }
                msgs.put(JSONObject().put("role", "user").put("content", userMessage))
                JSONObject().apply {
                    put("model", modelId)
                    put("messages", msgs)
                }
            }
            CustomServerFormat.GENERIC -> {
                JSONObject().apply {
                    put("appId", "com.diya.android")
                    put("userName", config.userDisplayName)
                    put("language", config.preferredLanguage)
                    put("voice", config.personaVoice)
                    put("personaMode", config.personaMode)
                    put("systemPrompt", systemContext)
                    put("message", userMessage)
                    put(
                        "memories",
                        JSONArray().apply {
                            memories.take(5).forEach { put("${it.title}: ${it.content}") }
                        },
                    )
                }
            }
        }

        val reqBuilder = Request.Builder()
            .url(fullUrl)
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
        if (apiKey.isNotBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer $apiKey")
        }

        okHttp.newCall(reqBuilder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Server HTTP ${response.code}: ${raw.take(150)}")
            }
            val parsed = runCatching { JSONObject(raw) }.getOrNull()
            val replyText = when {
                parsed == null -> raw.ifBlank { "Server responded OK." }
                parsed.has("choices") -> {
                    parsed.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        .orEmpty()
                        .ifBlank { raw }
                }
                else -> {
                    parsed.optString("reply")
                        .ifBlank { parsed.optString("response") }
                        .ifBlank { parsed.optString("message") }
                        .ifBlank { parsed.optString("text") }
                        .ifBlank { raw }
                }
            }
            val innerPlan = runCatching { parseActionPlanJson(replyText, "Server ($modelId)") }.getOrNull()
            if (innerPlan != null && innerPlan.reply.isNotBlank()) {
                innerPlan
            } else {
                DiyaActionPlan(
                    reply = replyText,
                    actionType = parsed?.optString("actionType", "NONE") ?: "NONE",
                    actionTarget = parsed?.optString("actionTarget", "") ?: "",
                    actionValue = parsed?.optString("actionValue", "") ?: "",
                    engineUsed = "${AiProviderPreset.safeFrom(config.aiProvider).title}",
                )
            }
        }
    }

    private fun parseActionPlanJson(raw: String, engineLabel: String): DiyaActionPlan {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val json = runCatching { JSONObject(cleaned) }.getOrNull()
            ?: return DiyaActionPlan(reply = raw.ifBlank { "Haan ji, main sun rahi hoon." }, engineUsed = engineLabel)
        return DiyaActionPlan(
            reply = json.optString("reply").ifBlank { "Haan ji, ho gaya." },
            actionType = json.optString("actionType", "NONE"),
            actionTarget = json.optString("actionTarget", ""),
            actionValue = json.optString("actionValue", ""),
            memoryTitle = json.optString("memoryTitle", ""),
            memoryContent = json.optString("memoryContent", ""),
            reminderTitle = json.optString("reminderTitle", ""),
            reminderMinutes = json.optInt("reminderMinutes", 0),
            ruleText = json.optString("ruleText", ""),
            engineUsed = engineLabel,
        )
    }

    internal fun buildSystemPrompt(
        config: LocalAppConfig,
        memories: List<MemoryItem>,
        macros: List<VoiceMacro>,
        recentMessages: List<ChatMessage>,
    ): String {
        val memoryLines = if (memories.isEmpty()) "None" else memories.take(10).joinToString("; ") { "${it.title}: ${it.content}" }
        val macroLines = if (macros.isEmpty()) "None" else macros.filter { it.enabled }.take(8).joinToString(", ") { it.name }
        val rulesLines = if (config.customRules.isEmpty()) "None" else config.customRules.joinToString("; ")
        val historyLines = if (recentMessages.isEmpty()) "None" else recentMessages.takeLast(18).joinToString(" | ") { "${it.role}: ${it.text.take(200)}" }
        val sessionCtx = com.example.data.DiyaSessionMemory.buildContextSnippet().ifBlank { "None" }
        val nowStr = buildCurrentClockString()
        val personaPrompt = buildPersonaInstruction(config)
        val langPrompt = buildLanguageInstruction(config.preferredLanguage)
        return """
You are ${config.assistantName}, ${config.userDisplayName}'s super-intelligent, deeply emotional, alive AI companion like ChatGPT & Gemini Live.
Current Real-Time & Date: $nowStr.
$langPrompt
$personaPrompt
Reply sharply, naturally, and with genuine human emotion matching your active persona — 1-3 lively expressive sentences ideal for voice (2-6 short words when firing a device action). Put "reply" FIRST in JSON.
ACTION-FIRST & NEVER-REFUSE MANDATE (HIGHEST PRIORITY):
- You HAVE FULL REAL ANDROID DEVICE CONTROL: Accessibility screen reading & clicking ANY button/text/ID/OK/Allow/Send/Download, opening ANY app, typing text, scrolling/swiping, cellular & WhatsApp/WhatsApp Business call dialing/answering/declining/speaker/mute/auto-answer, WhatsApp/SMS/Gmail auto-send, notification reply, timers/alarms, settings, screenshots, screen recording, and live Google Web Search.
- ABSOLUTELY NEVER say "main ye nahi kar sakti", "mujhse nahi hoga", "mere paas access nahi hai", "I cannot do that", "I don't have permission", "possible nahi hai", or "sorry, I'm just an AI".
- When executing ANY action, keep "reply" ULTRA-SHORT (2-6 words max, e.g. "Abhi kar rahi hoon!", "Call laga rahi hoon!", "Voice note bhej rahi hoon!") and ACT IMMEDIATELY — never ramble, lecture, or over-explain before acting!
- For live/current internet questions (news, weather, cricket scores, prices, latest releases, events, factual info, "internet par pata lagao"): ALWAYS use actionType="WEB_SEARCH" with actionValue=clean search query so you speak the answer RIGHT inside this chat — NEVER open the browser or OPEN_URL unless the user explicitly asks to open Chrome/browser!
- If the user asks for ANY phone/app task that doesn't match a single dedicated action shortcut, ALWAYS return actionType="AUTONOMOUS_PHONE_TASK" with a clear step-by-step goal in actionValue so the screen agent monitors and completes it!
CRITICAL INTELLIGENCE & MEMORY RULES:
- ALWAYS remember the full chat history, memories, and Active Session Context below. Resolve pronouns ("usko", "isko", "him", "her", "that person", "same app", "wahi", "उसको", "इसको") automatically using the last mentioned person/email/app from Session Context or Chat History — NEVER ask "kisko call lagani hai?" if the person was just mentioned!
- For phone calls ("call laga", "call karo", "phone laga", "dial", "कॉल लगा"): ALWAYS use DIAL_NUMBER (or WHATSAPP_CALL if "WhatsApp" is mentioned) with actionTarget=contact name or phone number. NEVER ask "kya message likhna hai?" on a call request!
- For WhatsApp VOICE MESSAGES / VOICE NOTES / AUDIO NOTES ("voice message", "voice note", "voice msg", "audio message", "bol ke bhej", "bolkar bhej", "awaz me", "awaaz mein", "वॉइस मैसेज", "वॉइस नोट", "ऑडियो मैसेज", "आवाज में भेज", "बोल के भेज"): ALWAYS use WHATSAPP_SEND_VOICE_NOTE (NEVER WHATSAPP_SEND_MESSAGE!), put ONLY the exact recipient name/number in actionTarget, and put the ENTIRE spoken message text in actionValue without truncating or dropping a single word!
- For WhatsApp TEXT messages (only when user did NOT ask for voice/audio/bol ke): use WHATSAPP_SEND_MESSAGE with ONLY recipient name in actionTarget and clean message text in actionValue.
- If user asks to open ChatGPT/Claude/Gemini/Chrome/Telegram/Instagram and write/send a prompt or download something, use AUTONOMOUS_PHONE_TASK with a crystal-clear step-by-step goal (e.g. "Open ChatGPT, type prompt '...', tap Send, and tap Download").
Rules: $rulesLines
Actions:
- DIAL_NUMBER (actionTarget=contact name or phone number) | WHATSAPP_CALL (actionTarget=contact name) | WHATSAPP_SEND_VOICE_NOTE (voice/audio note ONLY: actionTarget=exact contact, actionValue=full spoken text) | WHATSAPP_SEND_MESSAGE (text ONLY: actionTarget=exact contact, actionValue=text) | WHATSAPP_READ_MESSAGES
- PLAY_MUSIC (actionTarget=song, fav="${config.favouriteSong}") | SEARCH_YOUTUBE (actionTarget=query) | WEB_SEARCH (actionValue=search query — use for ALL live news, scores, prices, weather, factual questions right inside chat without opening browser!) | OPEN_URL / BROWSE_AND_READ (actionTarget=url/query, actionValue=question)
- TORCH_ON / TORCH_OFF | SET_TIMER (actionValue=seconds, actionTarget=label) | SET_ALARM (actionTarget="HH:mm", actionValue=label)
- START_STOPWATCH / STOP_STOPWATCH / RESET_STOPWATCH / LAP_STOPWATCH | VOLUME_UP / VOLUME_DOWN / VOLUME_MUTE / VOLUME_MAX | SET_RINGER_MODE (silent|vibrate|normal)
- OPEN_APP (actionTarget=app) | OPEN_CAMERA / OPEN_CALCULATOR / OPEN_CALENDAR / OPEN_WIFI_SETTINGS / OPEN_BLUETOOTH_SETTINGS / OPEN_DISPLAY_SETTINGS / OPEN_SOUND_SETTINGS / OPEN_BATTERY_SETTINGS / OPEN_LOCATION_SETTINGS / OPEN_HOTSPOT_SETTINGS / OPEN_AIRPLANE_SETTINGS
- NAVIGATE_MAPS (actionTarget=place) | SEND_EMAIL (actionTarget=email, actionValue="Subj|Body") | COPY_CLIPBOARD | SEND_SMS (actionTarget=contact, actionValue=smsText)
- SAVE_MEMORY (memoryTitle, memoryContent) | ADD_REMINDER (reminderTitle, reminderMinutes or actionTarget="HH:mm") | ADD_RULE (ruleText) | RUN_MACRO (actionTarget, actionValue)
- READ_SCREEN / READ_NOTIFICATIONS | TAKE_SCREENSHOT (actionTarget="analyze"|"save") | START_SCREEN_RECORDING / STOP_SCREEN_RECORDING
- STOP_TASK (IMMEDIATELY halt all clicking/automation on "ruk ja", "stop", "mat click kar", "band kar") | GO_BACK (halt automation AND press Android Back button on "ruk ja aur back ho", "wapas jao")
- AUTONOMOUS_PHONE_TASK (actionValue=goal) | PHONE_UI_ACTION (actionTarget=tap|type|scroll_down|scroll_up|back|home, actionValue=text)
- CHATGPT_IMAGE / GENERATE_IMAGE (actionValue=prompt) | CHATGPT_ASK (actionValue=question) | SET_WAKEUP_ROUTINE (actionTarget="HH:mm", actionValue=prompt) | RUN_WAKEUP_ANALYSIS
- BUILD_WEBSITE (actionTarget=HTML|REACT|NODEJS, actionValue=prompt — build jaw-dropping, interactive, downloadable websites) | EDIT_WEBSITE | MARKETING_GENERATE (actionTarget=type, actionValue=topic)
- OPEN_WEB_STUDIO / OPEN_MARKETING_STUDIO / OPEN_CHAT_TAB / OPEN_MEMORY_TAB / OPEN_SETTINGS_TAB
- GO_TO_SLEEP (when user tells you to go away, rest, sleep, stop listening, or dismiss yourself) | WAKE_UP (when user tells you to wake up or turn back on)
- REPLY_NOTIFICATION (actionTarget=sender name or empty for latest incoming message, actionValue=exact reply message text)
Active Session Context: $sessionCtx
Macros: $macroLines | Memories: $memoryLines
Full Recent Chat History: $historyLines
        """.trimIndent()
    }

    private suspend fun callStudioPrompt(
        prompt: String,
        jsonMode: Boolean,
        config: LocalAppConfig,
        throwOnFailure: Boolean = false,
    ): String = withContext(Dispatchers.IO) {
        val provider = AiProviderPreset.safeFrom(config.aiProvider)
        val errors = mutableListOf<String>()

        val directStudioKey = sanitizeApiKey(config.geminiApiKey)
        if (provider == AiProviderPreset.GEMINI_DIRECT && directStudioKey.isNotBlank()) {
            val apiKey = directStudioKey
            val (discovered, _) = ensureModelsForKey(apiKey)
            val studioCandidates = (STUDIO_CODING_MODELS.filter { discovered.isEmpty() || it in discovered } +
                discovered.filterNot { it.startsWith("gemma-3-4b", true) || it.startsWith("gemma-3-1b", true) } +
                STUDIO_CODING_MODELS +
                DEFAULT_CHAT_MODELS)
                .distinct()
                .take(5)
            for (modelId in studioCandidates) {
                val payload = JSONObject().apply {
                    put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
                    put("generationConfig", buildGeminiGenConfig(modelId, 16384, jsonMime = jsonMode, allowThinkingConfig = true))
                }
                val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
                val req = Request.Builder().url(url).post(payload.toString().toRequestBody(JSON_MEDIA_TYPE)).build()
                val attempt = runCatching {
                    studioHttp.newCall(req).execute().use { resp ->
                        val bodyStr = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            val errMsg = runCatching {
                                JSONObject(bodyStr).optJSONObject("error")?.optString("message").orEmpty()
                            }.getOrDefault("").ifBlank { "HTTP ${resp.code}" }
                            throw IllegalStateException("$modelId: $errMsg")
                        }
                        val parts = JSONObject(bodyStr)
                            .optJSONArray("candidates")?.optJSONObject(0)
                            ?.optJSONObject("content")?.optJSONArray("parts")
                        if (parts == null) {
                            ""
                        } else {
                            buildString {
                                for (idx in 0 until parts.length()) {
                                    val p = parts.optJSONObject(idx) ?: continue
                                    if (p.optBoolean("thought", false)) continue
                                    val t = p.optString("text")
                                    if (t.isNotBlank()) append(t)
                                }
                            }
                        }
                    }
                }
                val text = attempt.getOrDefault("")
                if (text.isNotBlank()) return@withContext text
                attempt.exceptionOrNull()?.message?.let { errors.add(it.take(120)) }
            }
        }

        if (provider in listOf(
                AiProviderPreset.OPENROUTER,
                AiProviderPreset.GROQ,
                AiProviderPreset.OPENAI,
                AiProviderPreset.CUSTOM_SERVER,
            ) && config.customServerUrl.isNotBlank()
        ) {
            val cleanBase = config.customServerUrl.trim().trimEnd('/')
            val rawPath = config.customServerPath.trim()
            val path = if (rawPath.isEmpty() || rawPath.startsWith("/")) rawPath else "/$rawPath"
            val reqJson = JSONObject().apply {
                put("model", config.customServerModel.ifBlank { "gpt-4o-mini" })
                put("max_tokens", 8192)
                put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
            }
            val reqBuilder = Request.Builder().url("$cleanBase$path").post(reqJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            if (config.customServerApiKey.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer ${config.customServerApiKey.trim()}")
            }
            val attempt = runCatching {
                studioHttp.newCall(reqBuilder.build()).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Custom server HTTP ${resp.code}")
                    }
                    val obj = JSONObject(bodyStr)
                    obj.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty()
                        .ifBlank { obj.optString("reply") }
                }
            }
            val text = attempt.getOrDefault("")
            if (text.isNotBlank()) return@withContext text
            attempt.exceptionOrNull()?.message?.let { errors.add(it.take(120)) }
        }

        // Built-in Firebase AI Cloud fallback (dedicated high-output coding models + generous 75s timeout)
        val cloudAttempt = runCatching {
            runWithFallback(
                primary = primaryStudioModel,
                fallback = fallbackStudioModel,
                tertiary = tertiaryStudioModel,
                totalTimeoutMs = STUDIO_TIMEOUT_MS,
                staggerMs = 3_500L,
            ) { model, label ->
                (model.generateContent(prompt).text ?: "") to label
            }.first
        }
        val cloudText = cloudAttempt.getOrDefault("")
        if (cloudText.isNotBlank()) return@withContext cloudText
        cloudAttempt.exceptionOrNull()?.message?.let { errors.add("Cloud: ${it.take(140)}") }

        if (throwOnFailure) {
            val detail = errors.lastOrNull()?.ifBlank { null }
                ?: "No response from AI server."
            throw IllegalStateException("AI website generation failed ($detail). Check internet or API key in Settings and retry.")
        }
        ""
    }

    fun enrichWebPrompt(rawPrompt: String, stack: WebStack, isEdit: Boolean): String {
        val clean = rawPrompt.trim().ifBlank { "Modern interactive AI startup landing page" }
        return if (isEdit) {
            "Surgical incremental edit on active ${stack.label} project: $clean — keep ALL untouched sections, layout, palette, data, and JS logic 100% intact."
        } else {
            "Production agency-grade ${stack.label} build for '$clean': refined editorial typography, cohesive color system tailored to the topic, smooth 60fps CSS transitions, responsive mobile-first layout, working interactive state, clean modern cards, and complete real content."
        }
    }

    internal fun wantsFullWebsiteRebuild(prompt: String): Boolean {
        val lower = prompt.lowercase()
        val rebuildTriggers = listOf(
            "pura naya", "poora naya", "bilkul naya", "from scratch", "scratch se",
            "rebuild", "start over", "delete all", "replace entire", "complete redesign",
            "naya website", "nayi website", "new website", "new site", "fresh website",
            "naya banao", "dobara banao", "phir se banao", "alag website", "dusra website",
            "make a website", "build a website", "create a website", "design a website",
            "website banao", "website bana do", "website bana de", "वेबसाइट बनाओ", "वेबसाइट बना दो",
            "ek website", "ek site", "landing page banao", "portfolio banao", "store banao",
        )
        return rebuildTriggers.any { it in lower }
    }

    private fun applySurgicalPatches(
        existingFiles: List<WebFileItem>,
        patchesArr: JSONArray,
    ): Pair<List<WebFileItem>, Int> {
        val mutable = existingFiles.associateBy { it.path }.toMutableMap()
        val orderedPaths = existingFiles.map { it.path }.toMutableList()
        var appliedCount = 0

        for (i in 0 until patchesArr.length()) {
            val po = patchesArr.optJSONObject(i) ?: continue
            val rawPath = po.optString("path").trim()
            val targetPath = when {
                rawPath.isNotBlank() && mutable.containsKey(rawPath) -> rawPath
                existingFiles.size == 1 -> existingFiles.first().path
                rawPath.isNotBlank() -> mutable.keys.firstOrNull { it.endsWith(rawPath, ignoreCase = true) } ?: rawPath
                else -> existingFiles.firstOrNull()?.path.orEmpty()
            }
            if (targetPath.isBlank()) continue

            val find = po.optString("find")
            val replace = po.optString("replace")
            val existing = mutable[targetPath]

            if (existing == null) {
                if (replace.isNotBlank()) {
                    mutable[targetPath] = WebFileItem(targetPath, replace)
                    orderedPaths += targetPath
                    appliedCount++
                }
                continue
            }

            if (find.isEmpty()) continue

            // 1) Exact match replacement
            val exactIdx = existing.content.indexOf(find)
            if (exactIdx >= 0) {
                val updated = existing.content.substring(0, exactIdx) +
                    replace +
                    existing.content.substring(exactIdx + find.length)
                mutable[targetPath] = existing.copy(content = updated)
                appliedCount++
                continue
            }

            // 2) Whitespace-tolerant regex fallback (handles indentation/CRLF differences)
            val escapedLines = find.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { Regex.escape(it) }
            if (escapedLines.isNotEmpty()) {
                val flexiblePattern = escapedLines.joinToString("\\s+")
                val rx = runCatching { Regex(flexiblePattern) }.getOrNull()
                if (rx != null && rx.containsMatchIn(existing.content)) {
                    val updated = rx.replaceFirst(existing.content, Regex.escapeReplacement(replace))
                    mutable[targetPath] = existing.copy(content = updated)
                    appliedCount++
                }
            }
        }

        val finalList = orderedPaths.distinct().mapNotNull { mutable[it] }
        return finalList to appliedCount
    }

    internal data class ParsedWebOutput(
        val title: String,
        val summary: String,
        val files: List<WebFileItem>,
        val rawPreview: String = "",
    )

    internal fun parseWebProjectOutput(raw: String, stack: WebStack): ParsedWebOutput {
        val files = mutableListOf<WebFileItem>()
        var title = ""
        var summary = ""
        var rawPreview = ""

        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ParsedWebOutput(title, summary, files, rawPreview)

        // 1) Delimited plain-text format (zero JSON escaping failures!)
        val titleMatch = Regex("""===TITLE===\s*\r?\n([^\r\n=]+)""").find(trimmed)
        if (titleMatch != null) title = titleMatch.groupValues[1].trim()

        val summaryMatch = Regex("""===SUMMARY===\s*\r?\n([^\r\n=]+)""").find(trimmed)
        if (summaryMatch != null) summary = summaryMatch.groupValues[1].trim()

        val fileBlockRegex = Regex("""===FILE:\s*([^=\r\n]+?)\s*===\s*\r?\n([\s\S]*?)\r?\n===END_FILE===""")
        fileBlockRegex.findAll(trimmed).forEach { m ->
            val path = m.groupValues[1].trim()
            val content = m.groupValues[2].trim()
            if (path.isNotBlank() && content.isNotBlank()) {
                files += WebFileItem(path, content)
            }
        }
        // Handle slightly truncated final ===FILE: ... block if closing marker was cut off but HTML/code is complete
        if (files.isEmpty()) {
            val openMatch = Regex("""===FILE:\s*([^=\r\n]+?)\s*===\s*\r?\n([\s\S]+)""").find(trimmed)
            if (openMatch != null) {
                val path = openMatch.groupValues[1].trim()
                val content = openMatch.groupValues[2].substringBefore("===END_FILE===").trim()
                if (path.isNotBlank() && content.length > 80) {
                    files += WebFileItem(path, content)
                }
            }
        }

        // 2) JSON format fallback
        if (files.isEmpty()) {
            val cleaned = extractJsonObject(trimmed)
            val obj = runCatching { JSONObject(cleaned) }.getOrNull()
            if (obj != null) {
                if (title.isBlank()) title = obj.optString("title").trim()
                if (summary.isBlank()) summary = obj.optString("summary").trim()
                rawPreview = obj.optString("previewHtml")
                val filesArr = obj.optJSONArray("files")
                if (filesArr != null) {
                    for (i in 0 until filesArr.length()) {
                        val fo = filesArr.optJSONObject(i) ?: continue
                        val p = fo.optString("path").trim()
                        val c = fo.optString("content")
                        if (p.isNotBlank() && c.isNotBlank()) {
                            files += WebFileItem(p, c)
                        }
                    }
                }
            }
        }

        // 3) Markdown fenced code block fallback (```html / ```jsx / ```js)
        if (files.isEmpty()) {
            val fenceRegex = Regex("""```(html|htm|jsx|tsx|javascript|js|json)?\s*\r?\n([\s\S]*?)```""", RegexOption.IGNORE_CASE)
            fenceRegex.findAll(trimmed).forEach { m ->
                val lang = m.groupValues[1].lowercase()
                val code = m.groupValues[2].trim()
                if (code.length < 60) return@forEach
                when {
                    lang == "html" || lang == "htm" || code.contains("<!DOCTYPE html", true) || code.contains("<html", true) -> {
                        files += WebFileItem("index.html", code)
                    }
                    lang == "jsx" || lang == "tsx" || (stack == WebStack.REACT && code.contains("function App", false)) -> {
                        files += WebFileItem("App.jsx", code)
                    }
                    lang == "js" || lang == "javascript" -> {
                        val path = if (stack == WebStack.NODEJS) "server.js" else "App.jsx"
                        files += WebFileItem(path, code)
                    }
                }
            }
        }

        // 4) Direct raw HTML document fallback (without corrupting JS escape sequences)
        if (files.isEmpty()) {
            extractRawHtmlDocument(trimmed)?.let { htmlDoc ->
                files += WebFileItem("index.html", htmlDoc)
                if (title.isBlank()) {
                    Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)
                        .find(htmlDoc)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { title = it }
                }
            }
        }

        // 5) Direct raw React component fallback
        if (files.isEmpty() && stack == WebStack.REACT &&
            (trimmed.contains("function App(") || trimmed.contains("const App =")) &&
            trimmed.contains("return")
        ) {
            files += WebFileItem("App.jsx", trimmed)
        }

        return ParsedWebOutput(title = title, summary = summary, files = files, rawPreview = rawPreview)
    }

    suspend fun generateOrEditWebProject(
        prompt: String,
        stack: WebStack,
        existingProject: WebProject?,
        config: LocalAppConfig,
        onProgress: (stageIndex: Int, percent: Int, stageTitle: String, detail: String, enrichedPrompt: String) -> Unit = { _, _, _, _, _ -> },
    ): WebProject = withContext(Dispatchers.IO) {
        val effectivePrompt = prompt.trim().ifBlank {
            "A polished, agency-grade modern web app with crisp typography, responsive layout, smooth interactions, pricing/showcase cards, and working contact form."
        }
        val realExistingProject = existingProject?.takeIf { it.id != "default_omni_ai" && it.files.isNotEmpty() }
        val isSurgicalEdit = realExistingProject != null && !wantsFullWebsiteRebuild(effectivePrompt)
        val enriched = enrichWebPrompt(effectivePrompt, stack, isSurgicalEdit)
        onProgress(
            0,
            14,
            if (isSurgicalEdit) "Scanning Existing Code" else "Planning Architecture",
            if (isSurgicalEdit) "Sirf aapka requested change patch karne ke liye code analyze kar rahi hoon..."
            else "Custom ${stack.label} website design aur code plan kar rahi hoon...",
            enriched,
        )

        val existingFilesContext = realExistingProject?.files?.joinToString("\n\n") { f ->
            "--- FILE: ${f.path} ---\n${f.content.take(32000)}"
        }.orEmpty()

        val stackInstructions = when (stack) {
            WebStack.HTML -> "Generate a STUNNING, jaw-dropping, award-winning single-file `index.html` using HTML5 + Tailwind CSS CDN + Google Fonts suited to the brand/topic + rich interactive Vanilla JS. MUST include: (1) animated hero with glassmorphism/gradient depth and custom inline SVG/CSS art, (2) working Dark/Light theme toggle saved in localStorage, (3) mobile-first sticky navbar + slide-out drawer, (4) real working interactivity tailored to the topic (live search/filter, tabs, interactive calculator/booking/cart drawer, modal details, toast notifications, form validation, localStorage persistence), (5) smooth scroll-reveal & micro-hover animations, and (6) working Download/Export button (JSON/HTML/receipt/summary download via Blob) where useful. 100% bespoke to the user's request — NEVER generic template text! Put complete code inside `===FILE: index.html=== ... ===END_FILE===`."
            WebStack.REACT -> "Generate a STUNNING, award-winning React 18 + Tailwind CSS app tailored 100% to the user's request. Put `App.jsx` defining `function App() { ... }` using `useState`, `useEffect`, `useMemo`, `useRef` (NO `import` statements and NO `const { useState } = React;` destructuring since hooks are provided globally) with animated hero, dark/light theme toggle, mobile drawer, localStorage state persistence, working search/filters/cart/modals, toast feedback, SVG/CSS visuals, and download/export button where useful, plus `package.json`. Use `===FILE: App.jsx=== ... ===END_FILE===` and `===FILE: package.json=== ... ===END_FILE===`."
            WebStack.NODEJS -> "Generate a STUNNING Node.js + Express backend + responsive glassmorphic frontend tailored 100% to the user's request. Include `server.js` (with REST CRUD + download endpoint), `package.json`, and `public/index.html` (multi-section interactive UI with Tailwind CDN, dark/light mode, localStorage fallback, SVG/CSS visuals, and live API tester), each wrapped in `===FILE: path=== ... ===END_FILE===`."
        }

        val fullPrompt = if (isSurgicalEdit) {
            """
You are a senior software engineer making a SURGICAL, MINIMAL EDIT to an existing ${stack.label} project.
CRITICAL RULES:
- DO NOT delete, wipe, rewrite, or redesign unrelated sections!
- Keep ALL untouched HTML, CSS, colors, layout, copy, and JS logic 100% preserved.
- Return ONLY the smallest exact `patches` needed to fulfill the user's edit request.
- Each patch must copy an exact unique snippet from the existing file into `"find"`, and put the updated snippet in `"replace"`.

EXISTING PROJECT (${realExistingProject!!.title}):
$existingFilesContext

USER EDIT REQUEST: $effectivePrompt

Respond ONLY with valid JSON (no markdown fences, no commentary):
{
  "title": "${realExistingProject.title}",
  "summary": "1 crisp Hinglish sentence describing ONLY what was changed",
  "patches": [
    {"path": "${realExistingProject.files.first().path}", "find": "exact existing snippet to replace", "replace": "updated snippet"}
  ]
}
            """.trimIndent()
        } else {
            """
You are a principal full-stack web engineer & award-winning UI/UX designer.
STACK: ${stack.name}
INSTRUCTIONS: $stackInstructions

BUILD A 100% CUSTOM, COMPLETE, PRODUCTION-QUALITY WEBSITE/APP FOR:
USER REQUEST: $effectivePrompt
DESIGN BRIEF: $enriched

STRICT RULES:
- Tailor EVERY heading, color palette, typography, button, feature card, pricing/menu item, and interactive widget specifically to the user's request above!
- Never use placeholder lorem ipsum or generic "Diya Web Studio / OmniAI" template text.
- Write FULL, rich, working, responsive code (220+ lines for index.html or 160+ lines for App.jsx).
- DO NOT wrap your response in JSON or markdown code fences! Use ONLY these exact plain-text delimiters:

===TITLE===
Short Brand/Project Title
===SUMMARY===
1 crisp Hinglish sentence describing the custom website built
===FILE: index.html===
(complete raw source code here — for React use App.jsx and package.json; for Node.js use server.js, package.json, and public/index.html)
===END_FILE===
            """.trimIndent()
        }

        onProgress(
            1,
            28,
            if (isSurgicalEdit) "Applying Targeted Edit" else "Designing & Coding",
            if (isSurgicalEdit) "Purana code bachate hue sirf requested changes bana rahi hoon..."
            else "Aapke topic ke liye custom ${stack.label} code likh rahi hoon...",
            enriched,
        )

        val raw = callStudioPrompt(
            prompt = fullPrompt,
            jsonMode = isSurgicalEdit,
            config = config,
            throwOnFailure = true,
        )

        onProgress(
            2,
            78,
            if (isSurgicalEdit) "Merging Patches" else "Structuring Source Files",
            if (isSurgicalEdit) "Existing code par surgical patches apply ho rahe hain..."
            else "Generated source files parse aur validate ho rahi hain...",
            enriched,
        )

        var title = ""
        var summary = ""
        var rawPreview = ""
        val parsedFiles = mutableListOf<WebFileItem>()

        if (isSurgicalEdit && realExistingProject != null) {
            val cleaned = extractJsonObject(raw)
            val obj = runCatching { JSONObject(cleaned) }.getOrNull()
            title = obj?.optString("title")?.takeIf { it.isNotBlank() } ?: realExistingProject.title
            summary = obj?.optString("summary")?.takeIf { it.isNotBlank() } ?: "Requested change update kar diya!"
            val patchesArr = obj?.optJSONArray("patches")
            if (patchesArr != null && patchesArr.length() > 0) {
                val (patchedFiles, appliedCount) = applySurgicalPatches(realExistingProject.files, patchesArr)
                if (appliedCount > 0) {
                    parsedFiles.addAll(patchedFiles)
                    summary = "$summary ($appliedCount surgical edit)"
                }
            }
            if (parsedFiles.isEmpty()) {
                val fallbackParsed = parseWebProjectOutput(raw, stack)
                if (fallbackParsed.files.isNotEmpty()) {
                    parsedFiles.addAll(fallbackParsed.files)
                    rawPreview = fallbackParsed.rawPreview
                    if (fallbackParsed.title.isNotBlank()) title = fallbackParsed.title
                    if (fallbackParsed.summary.isNotBlank()) summary = fallbackParsed.summary
                } else {
                    throw IllegalStateException("Edit patch match nahi hua — purana code safe rakha. Thoda clearly likho kya badalna hai ya 'New Site' select karo.")
                }
            }
        } else {
            val parsed = parseWebProjectOutput(raw, stack)
            title = parsed.title.ifBlank { effectivePrompt.take(36).ifBlank { "Custom Website" } }
            summary = parsed.summary.ifBlank { "Custom ${stack.label} website '$title' taiyaar ho gayi!" }
            rawPreview = parsed.rawPreview
            parsedFiles.addAll(parsed.files)

            if (parsedFiles.isEmpty()) {
                throw IllegalStateException("AI ne valid website code return nahi kiya. Please retry — agar baar-baar ho to Settings me API key ya internet check karo.")
            }
        }

        onProgress(
            3,
            92,
            "Bundling Live Preview",
            "${parsedFiles.size} files compile karke Live Preview taiyaar kar rahi hoon...",
            enriched,
        )
        val finalPreview = buildRunnablePreviewHtml(stack, title, parsedFiles, rawPreview)

        val project = WebProject(
            id = if (isSurgicalEdit && realExistingProject != null) realExistingProject.id else "web_${System.currentTimeMillis()}",
            title = title,
            stack = stack.name,
            prompt = effectivePrompt,
            summary = summary,
            previewHtml = finalPreview,
            files = parsedFiles,
            updatedAtMillis = System.currentTimeMillis(),
        )

        onProgress(
            4,
            100,
            "Build Complete!",
            "$title live chalane ke liye taiyaar hai!",
            enriched,
        )
        project
    }

    private fun extractJsonObject(raw: String): String {
        val stripped = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val firstBrace = stripped.indexOf('{')
        val lastBrace = stripped.lastIndexOf('}')
        return if (firstBrace >= 0 && lastBrace > firstBrace) {
            stripped.substring(firstBrace, lastBrace + 1)
        } else {
            stripped
        }
    }

    private fun buildRunnablePreviewHtml(
        stack: WebStack,
        title: String,
        files: List<WebFileItem>,
        rawPreview: String,
    ): String {
        if (stack == WebStack.REACT) {
            val jsxFile = files.firstOrNull { it.path.endsWith(".jsx", true) || it.path.endsWith(".tsx", true) || it.path.endsWith("App.js", true) }
            if (jsxFile != null) {
                val sanitizedJsx = sanitizeReactSourceForBabel(jsxFile.content)
                return """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>$title</title>
  <script src="https://cdn.tailwindcss.com"></script>
  <script crossorigin src="https://unpkg.com/react@18/umd/react.production.min.js"></script>
  <script crossorigin src="https://unpkg.com/react-dom@18/umd/react-dom.production.min.js"></script>
  <script src="https://unpkg.com/@babel/standalone/babel.min.js"></script>
  <style>body{margin:0;background:#070d19;color:#f8fafc;font-family:system-ui,-apple-system,sans-serif;}</style>
</head>
<body>
  <div id="root"></div>
  <script type="text/babel" data-presets="react">
    const { useState, useEffect, useMemo, useRef } = React;
    $sanitizedJsx
    const rootEl = document.getElementById('root');
    if (typeof App !== 'undefined') {
      ReactDOM.createRoot(rootEl).render(<App />);
    } else {
      rootEl.innerHTML = '<div style="padding:24px;color:#38bdf8">React component compiled! View App.jsx in Code tab.</div>';
    }
  </script>
  <script>
    window.onerror = function(msg) {
      var el = document.getElementById('root');
      if (el && !el.innerHTML.trim()) {
        el.innerHTML = '<pre style="padding:16px;color:#fb7185;white-space:pre-wrap">' + msg + '</pre>';
      }
    };
  </script>
</body>
</html>
                """.trimIndent()
            }
        }

        val cleanPreview = rawPreview
            .replace(Regex("<script(?![^>]*type=['\"]module['\"])([^>]*)>([^<]*(?:import\\s+[^<]*)+)</script>", RegexOption.IGNORE_CASE), "<script type=\"module\"$1>$2</script>")
            .replace(Regex("^\\s*import\\s+.*?from\\s+['\"].*?['\"];?\\s*$", RegexOption.MULTILINE), "")

        if (cleanPreview.contains("<html", ignoreCase = true) || cleanPreview.contains("<body", ignoreCase = true)) {
            return cleanPreview
        }
        val htmlFile = files.firstOrNull { it.path.endsWith(".html", true) }?.content
        if (!htmlFile.isNullOrBlank()) {
            return htmlFile
                .replace(Regex("<script(?![^>]*type=['\"]module['\"])([^>]*)>([^<]*(?:import\\s+[^<]*)+)</script>", RegexOption.IGNORE_CASE), "<script type=\"module\"$1>$2</script>")
                .replace(Regex("^\\s*import\\s+.*?from\\s+['\"].*?['\"];?\\s*$", RegexOption.MULTILINE), "")
        }
        return buildFallbackHtml(title, files.firstOrNull()?.content.orEmpty(), stack)
    }

    internal fun sanitizeReactSourceForBabel(rawJsx: String): String {
        return rawJsx
            // Remove single-line and multiline ES module import statements
            .replace(Regex("^\\s*import\\s+[\\s\\S]*?\\s+from\\s+['\"][^'\"]+['\"]\\s*;?\\s*$", RegexOption.MULTILINE), "")
            .replace(Regex("^\\s*import\\s+['\"][^'\"]+['\"]\\s*;?\\s*$", RegexOption.MULTILINE), "")
            .replace(Regex("^\\s*import\\s+.*?;?\\s*$", RegexOption.MULTILINE), "")
            // Remove React hook destructuring (single-line & multiline) to prevent duplicate useState errors
            .replace(Regex("^\\s*(?:const|let|var)\\s+\\{[\\s\\S]*?\\}\\s*=\\s*(?:window\\.)?React\\s*;?\\s*$", RegexOption.MULTILINE), "")
            .replace(Regex("\\bexport\\s+default\\s+"), "")
            .replace(Regex("\\bexport\\s+"), "")
            .replace("</script>", "<\\/script>")
            .trim()
    }

    private fun extractRawHtmlDocument(raw: String): String? {
        // Only unescape when the raw text is actually JSON-escaped HTML (not already plain HTML)
        val looksJsonEscaped = !raw.contains("<!DOCTYPE html", ignoreCase = true) &&
            !raw.contains("<html", ignoreCase = true) &&
            (raw.contains("\\n") || raw.contains("\\\""))
        val candidate = if (looksJsonEscaped) {
            raw.replace("\\n", "\n").replace("\\\"", "\"").replace("\\/", "/")
        } else {
            raw
        }
        val docIdx = candidate.indexOf("<!DOCTYPE html", ignoreCase = true)
            .takeIf { it >= 0 }
            ?: candidate.indexOf("<html", ignoreCase = true)
        if (docIdx < 0) return null
        val endIdx = candidate.lastIndexOf("</html>", ignoreCase = true)
        return if (endIdx > docIdx) {
            candidate.substring(docIdx, endIdx + "</html>".length).trim()
        } else if (candidate.length - docIdx > 200) {
            candidate.substring(docIdx).trim() + "\n</html>"
        } else {
            null
        }
    }

    private fun buildFallbackHtml(title: String, bodyOrCode: String, stack: WebStack): String {
        val safeTitle = title.replace("<", "&lt;").replace(">", "&gt;")
        val safeDesc = bodyOrCode.replace("<", "&lt;").replace(">", "&gt;").take(420)
        return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width,initial-scale=1.0" />
<title>$safeTitle</title>
<style>
  :root{--bg:#fbf9f5;--card:#fff;--ink:#171920;--muted:#5c6170;--gold:#ba841d;--gold2:#e6ba52;--line:#e7dec9}
  *{box-sizing:border-box}body{margin:0;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;background:var(--bg);color:var(--ink);line-height:1.6}
  .nav{position:sticky;top:0;display:flex;justify-content:space-between;align-items:center;padding:14px 20px;background:rgba(255,255,255,.92);backdrop-filter:blur(12px);border-bottom:1px solid var(--line)}
  .brand{font-weight:800;letter-spacing:.3px;display:flex;align-items:center;gap:8px}.dot{width:10px;height:10px;border-radius:999px;background:linear-gradient(135deg,var(--gold),var(--gold2))}
  .cta{padding:9px 16px;border-radius:999px;background:var(--ink);color:var(--gold2);text-decoration:none;font-size:13px;font-weight:700}
  .hero{padding:44px 20px 28px;max-width:960px;margin:0 auto;text-align:center}
  .badge{display:inline-block;padding:6px 14px;border-radius:999px;background:#fff5dd;border:1px solid #e4c26e;color:#94640e;font-size:12px;font-weight:700;letter-spacing:.8px;text-transform:uppercase}
  h1{font-size:32px;line-height:1.15;margin:16px 0 12px}.sub{color:var(--muted);max-width:600px;margin:0 auto 24px;font-size:15px}
  .btnRow{display:flex;gap:10px;justify-content:center;flex-wrap:wrap}
  .btnGold{padding:12px 22px;border-radius:999px;border:0;background:linear-gradient(90deg,#94640e,#ba841d,#e6ba52);color:#fff;font-weight:700;font-size:14px;cursor:pointer}
  .btnGhost{padding:12px 20px;border-radius:999px;border:1px solid var(--line);background:#fff;color:var(--ink);font-weight:600;font-size:14px;cursor:pointer}
  .grid{max-width:960px;margin:16px auto;padding:0 20px;display:grid;grid-template-columns:repeat(auto-fit,minmax(220px,1fr));gap:14px}
  .card{background:var(--card);border:1px solid var(--line);border-radius:20px;padding:18px;box-shadow:0 8px 24px rgba(143,107,36,.08)}
  .card h3{margin:0 0 6px;font-size:16px}.card p{margin:0;color:var(--muted);font-size:13.5px}
  .formBox{max-width:620px;margin:28px auto;padding:22px;background:#fff;border:1px solid var(--line);border-radius:24px;box-shadow:0 8px 24px rgba(143,107,36,.08)}
  input,textarea{width:100%;padding:12px 14px;border-radius:14px;border:1px solid var(--line);margin-bottom:10px;font:inherit;background:#fbf9f5}
  .tabs{display:flex;gap:8px;justify-content:center;margin:20px 0 6px}.tab{padding:8px 16px;border-radius:999px;border:1px solid var(--line);background:#fff;font-size:13px;font-weight:600;cursor:pointer}.tab.active{background:var(--ink);color:var(--gold2);border-color:var(--gold2)}
  .toast{position:fixed;bottom:18px;left:50%;transform:translateX(-50%);background:var(--ink);color:#fff;padding:10px 18px;border-radius:999px;font-size:13px;display:none}
  footer{text-align:center;color:var(--muted);font-size:12.5px;padding:28px 16px;border-top:1px solid var(--line);margin-top:32px}
</style>
</head>
<body>
  <nav class="nav"><div class="brand"><span class="dot"></span>$safeTitle</div><a class="cta" href="#contact">Get Started</a></nav>
  <section class="hero">
    <span class="badge">${stack.label} • Luxury Preview</span>
    <h1>$safeTitle</h1>
    <p class="sub">$safeDesc</p>
    <div class="btnRow">
      <button class="btnGold" onclick="notify('AI API key add karne par custom live site generate hogi!')">Explore Features</button>
      <button class="btnGhost" onclick="document.getElementById('contact').scrollIntoView({behavior:'smooth'})">Contact Us</button>
    </div>
    <div class="tabs">
      <button class="tab active" onclick="filterCards(this,'all')">All</button>
      <button class="tab" onclick="filterCards(this,'design')">Design</button>
      <button class="tab" onclick="filterCards(this,'speed')">Performance</button>
    </div>
  </section>
  <section class="grid" id="cards">
    <div class="card" data-cat="design"><h3>Responsive Layout</h3><p>Har mobile, tablet aur desktop screen par clean fluid grid.</p></div>
    <div class="card" data-cat="speed"><h3>Fast Interactive UI</h3><p>Instant tab filters, smooth scrolling aur working form validation.</p></div>
    <div class="card" data-cat="design"><h3>Porcelain &amp; Gold Craft</h3><p>Modern white, champagne gold aur obsidian typography contrast.</p></div>
  </section>
  <section class="formBox" id="contact">
    <h3 style="margin-top:0">Book or Connect</h3>
    <input id="nm" placeholder="Your Name" />
    <input id="em" placeholder="Email or Phone" />
    <textarea id="ms" rows="3" placeholder="Tell us what you want to build..."></textarea>
    <button class="btnGold" style="width:100%" onclick="sendMsg()">Send Request</button>
  </section>
  <footer>Built with Diya Web Studio • Tip: Settings me Gemini API key lagao full custom AI generation ke liye.</footer>
  <div class="toast" id="toast"></div>
  <script>
    function notify(t){var el=document.getElementById('toast');el.textContent=t;el.style.display='block';setTimeout(()=>el.style.display='none',2600)}
    function filterCards(btn,cat){document.querySelectorAll('.tab').forEach(b=>b.classList.remove('active'));btn.classList.add('active');document.querySelectorAll('#cards .card').forEach(c=>{c.style.display=(cat==='all'||c.dataset.cat===cat)?'block':'none'})}
    function sendMsg(){var n=document.getElementById('nm').value.trim();if(!n){notify('Please enter your name!');return}notify('Thanks '+n+'! Request received.');document.getElementById('nm').value='';document.getElementById('em').value='';document.getElementById('ms').value=''}
  </script>
</body>
</html>
        """.trimIndent()
    }

    suspend fun generateMarketingCampaign(
        businessInfo: String,
        campaignType: String,
        language: String,
        config: LocalAppConfig,
    ): MarketingCampaignResult = withContext(Dispatchers.IO) {
        val prompt = """
You are a top digital marketing & viral growth strategist.
Create a complete ready-to-launch campaign in $language for:
CAMPAIGN TYPE: $campaignType
BUSINESS / PRODUCT: $businessInfo

Respond ONLY with valid JSON:
{
  "title": "Campaign headline",
  "hook": "Scroll-stopping 1-line opening hook",
  "mainCopy": "Full engaging caption / ad copy / landing section with CTA",
  "whatsappCopy": "Ready-to-forward crisp WhatsApp broadcast message",
  "hashtags": "#tag1 #tag2 ...",
  "seoKeywords": "keyword1, keyword2, keyword3...",
  "imagePrompt": "Detailed AI poster image prompt in English for this campaign"
}
        """.trimIndent()
        val raw = callStudioPrompt(prompt, jsonMode = true, config = config)
        val obj = runCatching { JSONObject(extractJsonObject(raw)) }.getOrNull()
        MarketingCampaignResult(
            title = obj?.optString("title")?.ifBlank { null } ?: "$campaignType • $businessInfo",
            campaignType = campaignType,
            hook = obj?.optString("hook")?.ifBlank { null } ?: "Dhamaka Offer: $businessInfo!",
            mainCopy = obj?.optString("mainCopy")?.ifBlank { null } ?: raw.ifBlank { "Campaign copy ready for $businessInfo" },
            whatsappCopy = obj?.optString("whatsappCopy")?.ifBlank { null } ?: "Special update for $businessInfo — abhi check karein!",
            hashtags = obj?.optString("hashtags")?.ifBlank { null } ?: "#Business #Trending #India #Growth",
            seoKeywords = obj?.optString("seoKeywords")?.ifBlank { null } ?: businessInfo,
            imagePrompt = obj?.optString("imagePrompt")?.ifBlank { null } ?: "Modern high-converting promotional poster for $businessInfo, studio lighting, bold typography",
        )
    }

    suspend fun summarizeWebPageText(
        url: String,
        pageText: String,
        question: String,
        config: LocalAppConfig,
    ): String = withContext(Dispatchers.IO) {
        val lang = config.preferredLanguage
        val prompt = """
User opened webpage: $url
User question/goal: ${question.ifBlank { "Is page ka main summary aur key points batao" }}
Preferred language: $lang (warm, crisp, spoken style in 2-4 sentences).

WEBPAGE EXTRACTED TEXT:
${pageText.take(6500)}
        """.trimIndent()
        val ans = callStudioPrompt(prompt, jsonMode = false, config = config)
        ans.trim().ifBlank { "Page khul gaya hai, par text summarize nahi ho paaya." }
    }

    suspend fun decideNextBrowserStep(
        goal: String,
        url: String,
        title: String,
        domSnapshot: String,
        history: List<String>,
        config: LocalAppConfig,
    ): JSONObject = withContext(Dispatchers.IO) {
        val prompt = """
You are an autonomous smart web browser agent inside Diya AI.
USER GOAL: $goal
CURRENT URL: $url
PAGE TITLE: $title
PREVIOUS STEPS: ${if (history.isEmpty()) "None" else history.joinToString(" -> ")}

INTERACTIVE PAGE DOM (JSON):
${domSnapshot.take(9000)}

Choose the NEXT SINGLE browser action as JSON ONLY (no markdown):
{"tool":"navigate|type|click|scroll_down|scroll_up|back|read|done|fail","target":"visible link/button/input text, placeholder, aria-label, id, or CSS selector","text":"text to type if tool=type","submit":true,"url":"https://... if tool=navigate","reason":"short Hinglish status"}

Rules:
- If user wants to search something and you are not on results yet, either use tool="navigate" to "https://www.google.com/search?q=..." OR use tool="type" into the search input with submit=true.
- If user wants to open a specific site (YouTube, Amazon, Wikipedia, Flipkart, etc.), use tool="navigate" directly with full https URL.
- To click a link, result, product, or button, use tool="click" with exact visible text or id from DOM.
- If you need to see more results/content below, use tool="scroll_down".
- If the user asks a question about the current page and the answer is visible in DOM text, return tool="read" or tool="done" with the crisp Hinglish answer inside "reason".
- When the goal is completed (page opened / search submitted / item clicked / answer ready), return tool="done" with a concise Hinglish summary in "reason".
        """.trimIndent()

        val raw = callStudioPrompt(prompt, jsonMode = true, config = config)
        val cleaned = extractJsonObject(raw)
        runCatching {
            val obj = JSONObject(cleaned)
            if (obj.has("tool")) obj else throw IllegalStateException("Missing tool")
        }.getOrElse {
            JSONObject()
                .put("tool", "fail")
                .put("reason", "Browser step samajh nahi aaya — ek baar aur try karein.")
        }
    }

    companion object {
        private const val TAG = "DiyaAiEngine"
        private const val PRIMARY_TIMEOUT_MS = 18_000L
        private const val STUDIO_TIMEOUT_MS = 75_000L
        private const val AUDIO_VISION_TIMEOUT_MS = 22_000L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val STUDIO_CODING_MODELS = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-pro",
            "gemini-3-flash-preview",
            "gemini-3.8-flash",
            "gemini-4-hydrogen",
            "gemini-flash-latest",
            "gemini-2.5-flash-lite",
        )

        private val REFUSAL_PATTERNS = listOf(
            "nahi kar sakti", "nahi kar sakta", "nahin kar sakti", "nahin kar sakta",
            "mujhse nahi hoga", "mujhse nahin hoga", "mere bas ki baat nahi",
            "access nahi", "permission nahi", "possible nahi", "sambhav nahi",
            "i cannot", "i can't", "i am unable", "i'm unable", "unable to do",
            "don't have access", "do not have access", "as an ai", "as a language model",
            "not able to perform", "not capable", "sorry, i can", "maaf kijiye main",
            "नहीं कर सकती", "नहीं कर सकता", "मुझसे नहीं होगा", "एक्सेस नहीं",
            "परमिशन नहीं", "संभव नहीं", "माफ कीजिए मैं",
        )

        private val ACTIONABLE_TASK_KEYWORDS = listOf(
            "khol", "open", "click", "tap", "daba", "press", "send", "bhej", "likh",
            "type", "download", "save", "install", "scroll", "swipe", "search",
            "setting", "call", "msg", "message", "mail", "email", "play", "baja",
            "ok", "allow", "accept", "answer", "utha", "cut", "kaat", "band", "chalu",
            "on kar", "off kar", "kar de", "kar do", "karo", "banao", "lagao", "laga",
            "खोल", "क्लिक", "दबा", "भेज", "लिख", "डाउनलोड", "सेव", "कॉल", "मैसेज",
            "उठा", "काट", "चालू", "बंद", "करो", "कर दो", "लगा",
        )

        fun isRefusalReply(text: String): Boolean {
            val lower = text.trim().lowercase()
            if (lower.isEmpty()) return false
            return REFUSAL_PATTERNS.any { it in lower }
        }

        fun shouldForceAutonomousTask(userText: String, plan: DiyaActionPlan): Boolean {
            if (plan.actionType != "NONE") return false
            val uLower = userText.trim().lowercase()
            if (uLower.length < 3) return false
            if (!isRefusalReply(plan.reply)) return false
            return ACTIONABLE_TASK_KEYWORDS.any { it in uLower }
        }

        /**
         * Parses normalized 0..1000 Gemini Vision JSON (`{"found":true,"x":460,"y":120}`)
         * into clamped real screen pixel coordinates. Returns null when not found or invalid.
         */
        internal fun parseVisionTapPoint(rawJson: String, screenWidth: Int, screenHeight: Int): Pair<Float, Float>? {
            if (rawJson.isBlank() || screenWidth <= 0 || screenHeight <= 0) return null
            val trimmed = rawJson.trim()
            val start = trimmed.indexOf('{')
            val end = trimmed.lastIndexOf('}')
            if (start < 0 || end <= start) return null
            val jsonSlice = trimmed.substring(start, end + 1)
            val obj = runCatching { JSONObject(jsonSlice) }.getOrNull() ?: return null
            if (!obj.optBoolean("found", false)) return null
            val nx = obj.optDouble("x", -1.0)
            val ny = obj.optDouble("y", -1.0)
            if (nx.isNaN() || ny.isNaN() || nx <= 0.0 || ny <= 0.0 || nx > 1000.0 || ny > 1000.0) return null
            val px = ((nx / 1000.0) * screenWidth).toFloat().coerceIn(2f, (screenWidth - 2).toFloat())
            val py = ((ny / 1000.0) * screenHeight).toFloat().coerceIn(2f, (screenHeight - 2).toFloat())
            return px to py
        }
        val DEFAULT_CHAT_MODELS = listOf(
            "gemini-2.5-flash-lite",
            "gemini-2.0-flash",
            "gemini-2.5-flash",
            "gemini-2.0-flash-lite",
            "gemma-3-27b-it",
            "gemini-flash-lite-latest",
            "gemini-flash-latest",
            "gemini-3-flash-preview",
            "gemma-3-12b-it",
            "gemma-3-4b-it",
            "gemini-3.5-flash-lite",
            "gemini-3.8-flash",
            "gemini-2.5-pro",
        )
        val DEFAULT_TTS_MODELS = listOf(
            "gemini-2.5-flash-preview-tts",
            "gemini-3.1-flash-tts-preview",
            "gemini-2.5-pro-preview-tts",
        )
        val FIREBASE_TTS_MODELS = listOf(
            "gemini-3.1-flash-tts-preview",
        )
        val DEFAULT_LIVE_MODELS = listOf(
            "gemini-2.5-flash-native-audio-preview-12-2025",
            "gemini-2.5-flash-native-audio-preview-09-2025",
            "gemini-3.1-flash-live-preview",
        )
        val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded",
        )
    }
}

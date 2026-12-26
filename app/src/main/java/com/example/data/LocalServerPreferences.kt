package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.diyaDataStore: DataStore<Preferences> by preferencesDataStore(name = "diya_local_prefs")

class LocalServerPreferences(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        val USER_DISPLAY_NAME = stringPreferencesKey("user_display_name")
        val PREFERRED_LANGUAGE = stringPreferencesKey("preferred_language")
        val VOICE_LANG_AUTO_V28 = booleanPreferencesKey("voice_lang_auto_v28")
        val PERSONA_VOICE = stringPreferencesKey("persona_voice")
        val ORB_STYLE = stringPreferencesKey("orb_style")
        val ORB_THEME = stringPreferencesKey("orb_theme")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val CUSTOM_SERVER_URL = stringPreferencesKey("custom_server_url")
        val CUSTOM_SERVER_PATH = stringPreferencesKey("custom_server_path")
        val CUSTOM_SERVER_MODEL = stringPreferencesKey("custom_server_model")
        val SERVER_API_KEY = stringPreferencesKey("custom_server_api_key")
        val CUSTOM_SERVER_FORMAT = stringPreferencesKey("custom_server_format")
        val DEEPGRAM_API_KEY = stringPreferencesKey("deepgram_api_key")
        val YOUTUBE_API_KEY = stringPreferencesKey("youtube_api_key")
        val FAVOURITE_SONG = stringPreferencesKey("favourite_song")
        val AUTO_READ_NOTIFS = booleanPreferencesKey("auto_read_notifications")
        val WAKE_WORD = booleanPreferencesKey("wake_word_enabled")
        val BARGE_IN = booleanPreferencesKey("barge_in_enabled")
        val TURN_DETECTION = booleanPreferencesKey("turn_detection_enabled")
        val TTS_ENGINE = stringPreferencesKey("tts_engine")
        val VOICE_NEURAL_DEFAULT_V29 = booleanPreferencesKey("voice_neural_default_v29")
        val VAD_SENSITIVITY = floatPreferencesKey("vad_sensitivity")
        val GUARDIAN_MODEL = stringPreferencesKey("guardian_model_id")
        val CUSTOM_RULES_JSON = stringPreferencesKey("custom_rules_json")
        val WAKEUP_ENABLED = booleanPreferencesKey("wakeup_enabled")
        val WAKEUP_HOUR = intPreferencesKey("wakeup_hour")
        val WAKEUP_MINUTE = intPreferencesKey("wakeup_minute")
        val WAKEUP_CUSTOM_PROMPT = stringPreferencesKey("wakeup_custom_prompt")
        val AUTO_LISTEN_ENABLED = booleanPreferencesKey("auto_listen_enabled")
        val MAYA_FULL_DUPLEX_LIVE = booleanPreferencesKey("maya_full_duplex_live")
        val PERSONA_MODE = stringPreferencesKey("persona_mode")
        val CUSTOM_PERSONA_PROMPT = stringPreferencesKey("custom_persona_prompt")
        val ANNOUNCE_INCOMING_CALLS = booleanPreferencesKey("announce_incoming_calls")
        val AUTO_ANSWER_CALLS = booleanPreferencesKey("auto_answer_calls_enabled")
        val AUTO_ANSWER_DELAY_SEC = intPreferencesKey("auto_answer_delay_sec")
        val AUTO_ANSWER_GREETING = stringPreferencesKey("auto_answer_greeting")
        val AUTO_ANSWER_TALKBACK = booleanPreferencesKey("auto_answer_talkback_enabled")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val UPDATE_SOURCE_INPUT = stringPreferencesKey("update_source_input")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        val LAST_PROMPTED_UPDATE_CODE = intPreferencesKey("last_prompted_update_code")
        val MACROS_ASSET_VERSION = intPreferencesKey("macros_asset_version")

        val LOCAL_MEMORIES_JSON = stringPreferencesKey("local_memories_json")
        val LOCAL_MACROS_JSON = stringPreferencesKey("local_macros_json")
        val LOCAL_REMINDERS_JSON = stringPreferencesKey("local_reminders_json")
        val LOCAL_MESSAGES_JSON = stringPreferencesKey("local_messages_json")
        val LOCAL_WEB_PROJECTS_JSON = stringPreferencesKey("local_web_projects_json")
        val LOCAL_DOWNLOADED_MEDIA_JSON = stringPreferencesKey("local_downloaded_media_json")
    }

    val configFlow: Flow<LocalAppConfig> = appContext.diyaDataStore.data.map { p ->
        LocalAppConfig(
            onboardingCompleted = p[Keys.ONBOARDING_COMPLETED] ?: false,
            assistantName = p[Keys.ASSISTANT_NAME] ?: "Diya",
            userDisplayName = p[Keys.USER_DISPLAY_NAME] ?: "Boss",
            preferredLanguage = run {
                val saved = p[Keys.PREFERRED_LANGUAGE]
                val migrated = p[Keys.VOICE_LANG_AUTO_V28] == true
                if (!migrated && (saved == null || saved.equals("Hinglish", ignoreCase = true))) {
                    "Auto"
                } else {
                    saved ?: "Auto"
                }
            },
            personaVoice = p[Keys.PERSONA_VOICE] ?: "maya_Sulafat",
            orbStyle = p[Keys.ORB_STYLE] ?: OrbStyle.MAYA_2047.name,
            orbTheme = p[Keys.ORB_THEME] ?: OrbTheme.NEON.name,
            aiProvider = p[Keys.AI_PROVIDER] ?: AiProviderPreset.GEMINI_DIRECT.name,
            geminiApiKey = p[Keys.GEMINI_API_KEY] ?: "",
            customServerUrl = p[Keys.CUSTOM_SERVER_URL] ?: "",
            customServerPath = p[Keys.CUSTOM_SERVER_PATH] ?: "/chat/completions",
            customServerModel = p[Keys.CUSTOM_SERVER_MODEL] ?: "openrouter/auto",
            customServerApiKey = p[Keys.SERVER_API_KEY] ?: "",
            customServerFormat = p[Keys.CUSTOM_SERVER_FORMAT] ?: CustomServerFormat.OPENAI.name,
            deepgramApiKey = p[Keys.DEEPGRAM_API_KEY] ?: "",
            youtubeApiKey = p[Keys.YOUTUBE_API_KEY] ?: "",
            favouriteSong = p[Keys.FAVOURITE_SONG] ?: "Kesariya",
            autoReadNotifications = p[Keys.AUTO_READ_NOTIFS] ?: true,
            wakeWordEnabled = p[Keys.WAKE_WORD] ?: false,
            bargeInEnabled = p[Keys.BARGE_IN] ?: true,
            turnDetectionEnabled = p[Keys.TURN_DETECTION] ?: true,
            ttsEngine = run {
                val saved = p[Keys.TTS_ENGINE]
                val migrated = p[Keys.VOICE_NEURAL_DEFAULT_V29] == true
                if (!migrated) {
                    TtsEngineMode.POCKET_TTS.name
                } else {
                    saved ?: TtsEngineMode.POCKET_TTS.name
                }
            },
            vadSensitivity = p[Keys.VAD_SENSITIVITY] ?: 0.55f,
            guardianModelId = p[Keys.GUARDIAN_MODEL] ?: "rdn2b6s",
            customRules = decodeStringList(p[Keys.CUSTOM_RULES_JSON]),
            wakeupEnabled = p[Keys.WAKEUP_ENABLED] ?: true,
            wakeupHour = p[Keys.WAKEUP_HOUR] ?: 6,
            wakeupMinute = p[Keys.WAKEUP_MINUTE] ?: 0,
            wakeupCustomPrompt = p[Keys.WAKEUP_CUSTOM_PROMPT]
                ?: "Good morning! Analyze my pending reminders, saved memories, unread WhatsApp messages, and notifications, and give me a smart morning briefing.",
            autoListenEnabled = p[Keys.AUTO_LISTEN_ENABLED] ?: true,
            mayaFullDuplexLive = p[Keys.MAYA_FULL_DUPLEX_LIVE] ?: false,
            personaMode = p[Keys.PERSONA_MODE] ?: PersonaMode.BALANCED.name,
            customPersonaPrompt = p[Keys.CUSTOM_PERSONA_PROMPT] ?: "",
            announceIncomingCalls = p[Keys.ANNOUNCE_INCOMING_CALLS] ?: true,
            autoAnswerCallsEnabled = p[Keys.AUTO_ANSWER_CALLS] ?: false,
            autoAnswerDelaySec = (p[Keys.AUTO_ANSWER_DELAY_SEC] ?: 5).coerceIn(2, 20),
            autoAnswerGreeting = p[Keys.AUTO_ANSWER_GREETING]
                ?: "Hello! They are busy right now — this is Diya speaking. How can I help you?",
            autoAnswerTalkBackEnabled = p[Keys.AUTO_ANSWER_TALKBACK] ?: true,
            autoCheckUpdates = p[Keys.AUTO_CHECK_UPDATES] ?: true,
            updateSourceInput = p[Keys.UPDATE_SOURCE_INPUT] ?: "",
            lastUpdateCheckMs = p[Keys.LAST_UPDATE_CHECK_MS] ?: 0L,
            lastPromptedUpdateVersionCode = p[Keys.LAST_PROMPTED_UPDATE_CODE] ?: 0,
        )
    }

    val serverApiKeyFlow: Flow<String> = appContext.diyaDataStore.data.map { it[Keys.SERVER_API_KEY] ?: "" }
    val vadSensitivityFlow: Flow<Float> = appContext.diyaDataStore.data.map { it[Keys.VAD_SENSITIVITY] ?: 0.55f }
    val guardianModelFlow: Flow<String> = appContext.diyaDataStore.data.map { it[Keys.GUARDIAN_MODEL] ?: "rdn2b6s" }

    val localMemoriesFlow: Flow<List<MemoryItem>> = appContext.diyaDataStore.data.map { p ->
        decodeMemories(p[Keys.LOCAL_MEMORIES_JSON])
    }

    val localRemindersFlow: Flow<List<ReminderItem>> = appContext.diyaDataStore.data.map { p ->
        decodeReminders(p[Keys.LOCAL_REMINDERS_JSON])
    }

    val localMacrosFlow: Flow<List<VoiceMacro>> = appContext.diyaDataStore.data.map { p ->
        decodeMacros(p[Keys.LOCAL_MACROS_JSON])
    }

    val localMessagesFlow: Flow<List<ChatMessage>> = appContext.diyaDataStore.data.map { p ->
        decodeMessages(p[Keys.LOCAL_MESSAGES_JSON])
    }

    val localWebProjectsFlow: Flow<List<WebProject>> = appContext.diyaDataStore.data.map { p ->
        decodeWebProjects(p[Keys.LOCAL_WEB_PROJECTS_JSON])
    }

    val downloadedMediaFlow: Flow<List<DownloadedMediaItem>> = appContext.diyaDataStore.data.map { p ->
        decodeDownloadedMedia(p[Keys.LOCAL_DOWNLOADED_MEDIA_JSON])
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        appContext.diyaDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = done }
    }

    suspend fun saveGeminiApiKey(key: String) {
        val clean = key.trim()
        appContext.diyaDataStore.edit {
            it[Keys.GEMINI_API_KEY] = clean
            if (clean.isNotEmpty()) {
                it[Keys.AI_PROVIDER] = AiProviderPreset.GEMINI_DIRECT.name
            }
        }
    }

    suspend fun saveProviderConfig(
        provider: AiProviderPreset,
        geminiKey: String,
        serverUrl: String,
        serverPath: String,
        serverModel: String,
        serverKey: String,
        serverFormat: CustomServerFormat,
    ) {
        appContext.diyaDataStore.edit {
            it[Keys.AI_PROVIDER] = provider.name
            it[Keys.GEMINI_API_KEY] = geminiKey.trim()
            it[Keys.CUSTOM_SERVER_URL] = serverUrl.trim()
            it[Keys.CUSTOM_SERVER_PATH] = serverPath.trim()
            it[Keys.CUSTOM_SERVER_MODEL] = serverModel.trim()
            it[Keys.SERVER_API_KEY] = serverKey.trim()
            it[Keys.CUSTOM_SERVER_FORMAT] = serverFormat.name
        }
    }

    suspend fun saveOptionalKeys(deepgramKey: String, youtubeKey: String) {
        appContext.diyaDataStore.edit {
            it[Keys.DEEPGRAM_API_KEY] = deepgramKey.trim()
            it[Keys.YOUTUBE_API_KEY] = youtubeKey.trim()
        }
    }

    suspend fun saveIdentityAndVoice(
        assistantName: String? = null,
        userDisplayName: String? = null,
        preferredLanguage: String? = null,
        personaVoice: String? = null,
        orbStyle: OrbStyle? = null,
        orbTheme: OrbTheme? = null,
        favouriteSong: String? = null,
    ) {
        appContext.diyaDataStore.edit { p ->
            assistantName?.trim()?.takeIf { it.isNotEmpty() }?.let { p[Keys.ASSISTANT_NAME] = it.take(30) }
            userDisplayName?.trim()?.takeIf { it.isNotEmpty() }?.let { p[Keys.USER_DISPLAY_NAME] = it.take(40) }
            preferredLanguage?.let {
                p[Keys.PREFERRED_LANGUAGE] = it
                p[Keys.VOICE_LANG_AUTO_V28] = true
            }
            personaVoice?.let { p[Keys.PERSONA_VOICE] = it }
            orbStyle?.let { p[Keys.ORB_STYLE] = it.name }
            orbTheme?.let { p[Keys.ORB_THEME] = it.name }
            favouriteSong?.let { p[Keys.FAVOURITE_SONG] = it.trim().take(80) }
        }
    }

    suspend fun savePersonaSettings(personaMode: String?, customPersonaPrompt: String?) {
        appContext.diyaDataStore.edit { p ->
            personaMode?.let { p[Keys.PERSONA_MODE] = it }
            customPersonaPrompt?.let { p[Keys.CUSTOM_PERSONA_PROMPT] = it.trim().take(2000) }
        }
    }

    suspend fun saveAutomationToggles(
        autoReadNotifications: Boolean? = null,
        wakeWordEnabled: Boolean? = null,
        bargeInEnabled: Boolean? = null,
        turnDetectionEnabled: Boolean? = null,
        ttsEngine: TtsEngineMode? = null,
    ) {
        appContext.diyaDataStore.edit { p ->
            autoReadNotifications?.let { p[Keys.AUTO_READ_NOTIFS] = it }
            wakeWordEnabled?.let { p[Keys.WAKE_WORD] = it }
            bargeInEnabled?.let { p[Keys.BARGE_IN] = it }
            turnDetectionEnabled?.let { p[Keys.TURN_DETECTION] = it }
            ttsEngine?.let {
                p[Keys.TTS_ENGINE] = it.name
                p[Keys.VOICE_NEURAL_DEFAULT_V29] = true
            }
        }
    }

    suspend fun saveCallControlSettings(
        announceIncomingCalls: Boolean? = null,
        autoAnswerCallsEnabled: Boolean? = null,
        autoAnswerDelaySec: Int? = null,
        autoAnswerGreeting: String? = null,
        autoAnswerTalkBackEnabled: Boolean? = null,
    ) {
        appContext.diyaDataStore.edit { p ->
            announceIncomingCalls?.let { p[Keys.ANNOUNCE_INCOMING_CALLS] = it }
            autoAnswerCallsEnabled?.let { p[Keys.AUTO_ANSWER_CALLS] = it }
            autoAnswerDelaySec?.let { p[Keys.AUTO_ANSWER_DELAY_SEC] = it.coerceIn(2, 20) }
            autoAnswerGreeting?.let { p[Keys.AUTO_ANSWER_GREETING] = it.trim().take(280) }
            autoAnswerTalkBackEnabled?.let { p[Keys.AUTO_ANSWER_TALKBACK] = it }
        }
    }

    suspend fun addCustomRule(rule: String) {
        val clean = rule.trim().take(200)
        if (clean.isEmpty()) return
        appContext.diyaDataStore.edit { p ->
            val current = decodeStringList(p[Keys.CUSTOM_RULES_JSON]).toMutableList()
            if (current.none { it.equals(clean, ignoreCase = true) }) {
                current.add(0, clean)
            }
            p[Keys.CUSTOM_RULES_JSON] = encodeStringList(current.take(20))
        }
    }

    suspend fun removeCustomRule(rule: String) {
        appContext.diyaDataStore.edit { p ->
            val current = decodeStringList(p[Keys.CUSTOM_RULES_JSON]).filterNot { it == rule }
            p[Keys.CUSTOM_RULES_JSON] = encodeStringList(current)
        }
    }

    suspend fun saveServerApiKey(apiKey: String) {
        appContext.diyaDataStore.edit { it[Keys.SERVER_API_KEY] = apiKey.trim() }
    }

    suspend fun saveVadSensitivity(value: Float) {
        appContext.diyaDataStore.edit { it[Keys.VAD_SENSITIVITY] = value.coerceIn(0.1f, 0.95f) }
    }

    suspend fun saveGuardianModel(modelId: String) {
        appContext.diyaDataStore.edit { it[Keys.GUARDIAN_MODEL] = modelId }
    }

    suspend fun saveWakeupRoutine(
        enabled: Boolean? = null,
        hour: Int? = null,
        minute: Int? = null,
        customPrompt: String? = null,
    ) {
        appContext.diyaDataStore.edit { p ->
            enabled?.let { p[Keys.WAKEUP_ENABLED] = it }
            hour?.let { p[Keys.WAKEUP_HOUR] = it.coerceIn(0, 23) }
            minute?.let { p[Keys.WAKEUP_MINUTE] = it.coerceIn(0, 59) }
            customPrompt?.trim()?.takeIf { it.isNotEmpty() }?.let {
                p[Keys.WAKEUP_CUSTOM_PROMPT] = it.take(1500)
            }
        }
    }

    suspend fun saveAutoListenEnabled(enabled: Boolean) {
        appContext.diyaDataStore.edit { it[Keys.AUTO_LISTEN_ENABLED] = enabled }
    }

    suspend fun saveMayaFullDuplexLive(enabled: Boolean) {
        appContext.diyaDataStore.edit { it[Keys.MAYA_FULL_DUPLEX_LIVE] = enabled }
    }

    suspend fun saveUpdateSettings(
        autoCheckUpdates: Boolean? = null,
        updateSourceInput: String? = null,
        lastUpdateCheckMs: Long? = null,
        lastPromptedUpdateVersionCode: Int? = null,
    ) {
        appContext.diyaDataStore.edit { p ->
            autoCheckUpdates?.let { p[Keys.AUTO_CHECK_UPDATES] = it }
            updateSourceInput?.let { p[Keys.UPDATE_SOURCE_INPUT] = it.trim().take(1000) }
            lastUpdateCheckMs?.let { p[Keys.LAST_UPDATE_CHECK_MS] = it }
            lastPromptedUpdateVersionCode?.let { p[Keys.LAST_PROMPTED_UPDATE_CODE] = it }
        }
    }

    // Local persistence for instant offline/direct-key usage before optional Google Sign-In
    suspend fun ensureLocalMacrosSeeded() {
        appContext.diyaDataStore.edit { p ->
            val currentVersion = p[Keys.MACROS_ASSET_VERSION] ?: 0
            val existing = decodeMacros(p[Keys.LOCAL_MACROS_JSON])
            if (existing.isNotEmpty() && currentVersion >= 4) return@edit

            val raw = runCatching {
                appContext.assets.open("macros/builtin_macros.json").bufferedReader().use { it.readText() }
            }.getOrNull() ?: return@edit
            val rootObj = runCatching { JSONObject(raw) }.getOrNull() ?: return@edit
            val assetVersion = rootObj.optInt("version", 4)
            val arr = rootObj.optJSONArray("macros") ?: return@edit
            val seeded = mutableListOf<VoiceMacro>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim().take(80)
                val intent = obj.optString("intent").trim().take(300)
                val steps = obj.optJSONArray("steps")?.toString() ?: "[]"
                val params = obj.optJSONArray("params")?.let { pa ->
                    (0 until pa.length()).joinToString(",") { pa.optString(it) }
                }
                if (name.isBlank()) continue
                seeded += VoiceMacro(
                    id = "local_builtin_$i",
                    userId = "local",
                    name = name,
                    intent = intent,
                    triggerPhrase = name,
                    stepsJson = steps,
                    paramsCsv = params,
                    builtin = true,
                    enabled = true,
                )
            }
            val userCustom = existing.filter { !it.builtin }
            p[Keys.LOCAL_MACROS_JSON] = encodeMacros(seeded + userCustom)
            p[Keys.MACROS_ASSET_VERSION] = assetVersion
        }
    }

    suspend fun ensureDefaultWebProjectSeeded() {
        appContext.diyaDataStore.edit { p ->
            val list = decodeWebProjects(p[Keys.LOCAL_WEB_PROJECTS_JSON])
            if (list.isNotEmpty()) return@edit

            val defaultHtml = """
<!DOCTYPE html>
<html lang="en" class="dark">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>OmniAI // Next-Gen Neural Intelligence Hub</title>
    <link href="https://fonts.googleapis.com/css2?family=Plus+Jakarta+Sans:wght@300;400;500;600;700;800&family=Space+Grotesk:wght@400;500;600;700&display=swap" rel="stylesheet">
    <script src="https://cdn.tailwindcss.com"></script>
    <style>
        @keyframes aurora { 0% { background-position: 0% 50%; } 50% { background-position: 100% 50%; } 100% { background-position: 0% 50%; } }
        .aurora-bg { background: linear-gradient(135deg, #030712 0%, #0f172a 35%, #1e1b4b 70%, #030712 100%); background-size: 300% 300%; animation: aurora 15s ease infinite; }
        .glass-card { background: rgba(17, 24, 39, 0.7); backdrop-filter: blur(16px); border: 1px solid rgba(255, 255, 255, 0.08); }
        .gradient-text { background: linear-gradient(135deg, #ffffff 20%, #a5b4fc 60%, #818cf8 100%); -webkit-background-clip: text; -webkit-text-fill-color: transparent; }
    </style>
</head>
<body class="aurora-bg text-slate-100 font-sans min-h-screen p-6 sm:p-12">
    <div class="max-w-4xl mx-auto space-y-8">
        <header class="glass-card p-8 rounded-3xl border border-indigo-500/30 text-center relative overflow-hidden">
            <div class="absolute top-0 left-0 right-0 h-1 bg-gradient-to-r from-indigo-500 via-violet-500 to-cyan-400"></div>
            <span class="px-3 py-1 rounded-full bg-indigo-500/20 text-indigo-300 text-xs font-mono uppercase tracking-wider">Diya Web Studio • Pre-built Template</span>
            <h1 class="text-3xl sm:text-5xl font-extrabold tracking-tight mt-4 mb-3 gradient-text">OmniAI Intelligence Hub</h1>
            <p class="text-slate-400 text-sm sm:text-base max-w-xl mx-auto">Fully operational, responsive, Lovable-grade agency template generated automatically for you.</p>
        </header>
        <div class="grid grid-cols-1 md:grid-cols-2 gap-6">
            <div class="glass-card p-6 rounded-2xl">
                <h3 class="text-lg font-bold text-white mb-2">⚡ Sub-Second Voice</h3>
                <p class="text-sm text-slate-400">Integrated BidiGenerateContent live audio streaming with zero latency.</p>
            </div>
            <div class="glass-card p-6 rounded-2xl">
                <h3 class="text-lg font-bold text-white mb-2">🛡️ Zero-Trust Security</h3>
                <p class="text-sm text-slate-400">Encrypted Firestore state sync with robust multi-model racing.</p>
            </div>
        </div>
    </div>
</body>
</html>
            """.trimIndent()

            val defaultProj = WebProject(
                id = "default_omni_ai",
                title = "OmniAI Intelligence Hub",
                stack = WebStack.HTML.name,
                prompt = "A stunning Lovable-grade AI & Voice platform landing page",
                summary = "Pre-seeded professional agency template",
                previewHtml = defaultHtml,
                files = listOf(WebFileItem("index.html", defaultHtml)),
                updatedAtMillis = System.currentTimeMillis(),
            )
            p[Keys.LOCAL_WEB_PROJECTS_JSON] = encodeWebProjects(listOf(defaultProj))
        }
    }

    suspend fun addLocalMemory(title: String, content: String, category: String, importance: Int) {
        appContext.diyaDataStore.edit { p ->
            val list = decodeMemories(p[Keys.LOCAL_MEMORIES_JSON]).toMutableList()
            list.add(
                0,
                MemoryItem(
                    id = "mem_${System.currentTimeMillis()}",
                    userId = "local",
                    title = title.trim().take(120),
                    content = content.trim().take(2000),
                    category = category.trim().ifBlank { "Personal" },
                    importance = importance.toLong().coerceIn(1, 5),
                    source = "LOCAL",
                ),
            )
            p[Keys.LOCAL_MEMORIES_JSON] = encodeMemories(list)
        }
    }

    suspend fun deleteLocalMemory(id: String) {
        appContext.diyaDataStore.edit { p ->
            val list = decodeMemories(p[Keys.LOCAL_MEMORIES_JSON]).filterNot { it.id == id }
            p[Keys.LOCAL_MEMORIES_JSON] = encodeMemories(list)
        }
    }

    suspend fun addLocalReminder(title: String, dueAtMillis: Long, repeatType: ReminderRepeat, notes: String?): String {
        val id = "rem_${System.currentTimeMillis()}"
        appContext.diyaDataStore.edit { p ->
            val list = decodeReminders(p[Keys.LOCAL_REMINDERS_JSON]).toMutableList()
            list.add(
                0,
                ReminderItem(
                    id = id,
                    userId = "local",
                    title = title.trim().take(160),
                    dueAtMillis = dueAtMillis,
                    repeatType = repeatType.name,
                    completed = false,
                    notes = notes,
                ),
            )
            p[Keys.LOCAL_REMINDERS_JSON] = encodeReminders(list.sortedBy { it.dueAtMillis })
        }
        return id
    }

    suspend fun toggleLocalReminder(id: String) {
        appContext.diyaDataStore.edit { p ->
            val list = decodeReminders(p[Keys.LOCAL_REMINDERS_JSON]).map {
                if (it.id == id) it.copy(completed = !it.completed) else it
            }
            p[Keys.LOCAL_REMINDERS_JSON] = encodeReminders(list)
        }
    }

    suspend fun deleteLocalReminder(id: String) {
        appContext.diyaDataStore.edit { p ->
            val list = decodeReminders(p[Keys.LOCAL_REMINDERS_JSON]).filterNot { it.id == id }
            p[Keys.LOCAL_REMINDERS_JSON] = encodeReminders(list)
        }
    }

    suspend fun addLocalMacro(name: String, intent: String, triggerPhrase: String, stepsJson: String) {
        appContext.diyaDataStore.edit { p ->
            val list = decodeMacros(p[Keys.LOCAL_MACROS_JSON]).toMutableList()
            list.add(
                VoiceMacro(
                    id = "mac_${System.currentTimeMillis()}",
                    userId = "local",
                    name = name.trim().take(80),
                    intent = intent.trim().take(300),
                    triggerPhrase = triggerPhrase.trim().ifBlank { name }.take(120),
                    stepsJson = stepsJson.ifBlank { "[]" },
                    builtin = false,
                    enabled = true,
                ),
            )
            p[Keys.LOCAL_MACROS_JSON] = encodeMacros(list)
        }
    }

    suspend fun toggleLocalMacro(id: String) {
        appContext.diyaDataStore.edit { p ->
            val list = decodeMacros(p[Keys.LOCAL_MACROS_JSON]).map {
                if (it.id == id) it.copy(enabled = !it.enabled) else it
            }
            p[Keys.LOCAL_MACROS_JSON] = encodeMacros(list)
        }
    }

    suspend fun deleteLocalMacro(id: String) {
        appContext.diyaDataStore.edit { p ->
            val list = decodeMacros(p[Keys.LOCAL_MACROS_JSON]).filterNot { it.id == id }
            p[Keys.LOCAL_MACROS_JSON] = encodeMacros(list)
        }
    }

    suspend fun appendLocalMessage(
        role: String,
        text: String,
        engineUsed: String,
        actionSummary: String?,
        imagePath: String? = null,
    ) {
        appContext.diyaDataStore.edit { p ->
            val list = decodeMessages(p[Keys.LOCAL_MESSAGES_JSON]).toMutableList()
            list += ChatMessage(
                id = "msg_${System.currentTimeMillis()}_${list.size}",
                userId = "local",
                role = role,
                text = text,
                engineUsed = engineUsed,
                actionSummary = actionSummary,
                imagePath = imagePath,
            )
            p[Keys.LOCAL_MESSAGES_JSON] = encodeMessages(list.takeLast(80))
        }
    }

    suspend fun clearLocalMessages() {
        appContext.diyaDataStore.edit { it[Keys.LOCAL_MESSAGES_JSON] = "[]" }
    }

    suspend fun saveWebProject(project: WebProject) {
        appContext.diyaDataStore.edit { p ->
            val current = decodeWebProjects(p[Keys.LOCAL_WEB_PROJECTS_JSON]).toMutableList()
            current.removeAll { it.id == project.id }
            current.add(0, project)
            p[Keys.LOCAL_WEB_PROJECTS_JSON] = encodeWebProjects(current.take(20))
        }
    }

    suspend fun deleteWebProject(id: String) {
        appContext.diyaDataStore.edit { p ->
            val current = decodeWebProjects(p[Keys.LOCAL_WEB_PROJECTS_JSON]).filterNot { it.id == id }
            p[Keys.LOCAL_WEB_PROJECTS_JSON] = encodeWebProjects(current)
        }
    }

    private fun decodeStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun encodeStringList(list: List<String>): String =
        JSONArray().apply { list.forEach { put(it) } }.toString()

    private fun decodeMemories(raw: String?): List<MemoryItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                MemoryItem(
                    id = o.optString("id"),
                    userId = "local",
                    title = o.optString("title"),
                    content = o.optString("content"),
                    category = o.optString("category", "Personal"),
                    importance = o.optLong("importance", 3L),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeMemories(list: List<MemoryItem>): String = JSONArray().apply {
        list.forEach { m ->
            put(
                JSONObject().apply {
                    put("id", m.id)
                    put("title", m.title)
                    put("content", m.content)
                    put("category", m.category)
                    put("importance", m.importance)
                },
            )
        }
    }.toString()

    private fun decodeReminders(raw: String?): List<ReminderItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                ReminderItem(
                    id = o.optString("id"),
                    userId = "local",
                    title = o.optString("title"),
                    dueAtMillis = o.optLong("dueAtMillis"),
                    repeatType = o.optString("repeatType", ReminderRepeat.ONCE.name),
                    completed = o.optBoolean("completed", false),
                    notes = o.optString("notes").takeIf { it.isNotBlank() },
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeReminders(list: List<ReminderItem>): String = JSONArray().apply {
        list.forEach { r ->
            put(
                JSONObject().apply {
                    put("id", r.id)
                    put("title", r.title)
                    put("dueAtMillis", r.dueAtMillis)
                    put("repeatType", r.repeatType)
                    put("completed", r.completed)
                    put("notes", r.notes ?: "")
                },
            )
        }
    }.toString()

    private fun decodeMacros(raw: String?): List<VoiceMacro> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                VoiceMacro(
                    id = o.optString("id"),
                    userId = "local",
                    name = o.optString("name"),
                    intent = o.optString("intent"),
                    triggerPhrase = o.optString("triggerPhrase"),
                    stepsJson = o.optString("stepsJson", "[]"),
                    paramsCsv = o.optString("paramsCsv").takeIf { it.isNotBlank() },
                    builtin = o.optBoolean("builtin", false),
                    enabled = o.optBoolean("enabled", true),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeMacros(list: List<VoiceMacro>): String = JSONArray().apply {
        list.forEach { m ->
            put(
                JSONObject().apply {
                    put("id", m.id)
                    put("name", m.name)
                    put("intent", m.intent)
                    put("triggerPhrase", m.triggerPhrase)
                    put("stepsJson", m.stepsJson)
                    put("paramsCsv", m.paramsCsv ?: "")
                    put("builtin", m.builtin)
                    put("enabled", m.enabled)
                },
            )
        }
    }.toString()

    private fun decodeMessages(raw: String?): List<ChatMessage> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                ChatMessage(
                    id = o.optString("id"),
                    userId = "local",
                    role = o.optString("role", "USER"),
                    text = o.optString("text"),
                    engineUsed = o.optString("engineUsed", "Diya"),
                    actionSummary = o.optString("actionSummary").takeIf { it.isNotBlank() },
                    imagePath = o.optString("imagePath").takeIf { it.isNotBlank() },
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeMessages(list: List<ChatMessage>): String = JSONArray().apply {
        list.forEach { m ->
            put(
                JSONObject().apply {
                    put("id", m.id)
                    put("role", m.role)
                    put("text", m.text)
                    put("engineUsed", m.engineUsed)
                    put("actionSummary", m.actionSummary ?: "")
                    put("imagePath", m.imagePath ?: "")
                },
            )
        }
    }.toString()

    private fun decodeWebProjects(raw: String?): List<WebProject> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val filesArr = o.optJSONArray("files") ?: JSONArray()
                val files = (0 until filesArr.length()).mapNotNull { fi ->
                    val fo = filesArr.optJSONObject(fi) ?: return@mapNotNull null
                    WebFileItem(
                        path = fo.optString("path", "index.html"),
                        content = fo.optString("content", ""),
                    )
                }
                WebProject(
                    id = o.optString("id"),
                    title = o.optString("title", "Untitled Web App"),
                    stack = o.optString("stack", WebStack.HTML.name),
                    prompt = o.optString("prompt", ""),
                    summary = o.optString("summary", ""),
                    previewHtml = o.optString("previewHtml", ""),
                    files = files,
                    updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis()),
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveDownloadedMedia(item: DownloadedMediaItem) {
        appContext.diyaDataStore.edit { p ->
            val current = decodeDownloadedMedia(p[Keys.LOCAL_DOWNLOADED_MEDIA_JSON]).toMutableList()
            current.removeAll { it.id == item.id || it.contentUriString == item.contentUriString }
            current.add(0, item)
            p[Keys.LOCAL_DOWNLOADED_MEDIA_JSON] = encodeDownloadedMedia(current.take(60))
        }
    }

    suspend fun deleteDownloadedMediaRecord(id: String) {
        appContext.diyaDataStore.edit { p ->
            val updated = decodeDownloadedMedia(p[Keys.LOCAL_DOWNLOADED_MEDIA_JSON]).filterNot { it.id == id }
            p[Keys.LOCAL_DOWNLOADED_MEDIA_JSON] = encodeDownloadedMedia(updated)
        }
    }

    private fun decodeDownloadedMedia(raw: String?): List<DownloadedMediaItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val uri = o.optString("contentUriString")
                if (uri.isBlank()) return@mapNotNull null
                DownloadedMediaItem(
                    id = o.optString("id"),
                    title = o.optString("title", "Diya Video"),
                    platform = o.optString("platform", MediaPlatform.WEB_VIDEO.name),
                    qualityLabel = o.optString("qualityLabel", "HD"),
                    fileSizeBytes = o.optLong("fileSizeBytes", 0L),
                    mimeType = o.optString("mimeType", "video/mp4"),
                    contentUriString = uri,
                    sourceUrl = o.optString("sourceUrl", ""),
                    downloadedAtMillis = o.optLong("downloadedAtMillis", System.currentTimeMillis()),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeDownloadedMedia(list: List<DownloadedMediaItem>): String = JSONArray().apply {
        list.forEach { item ->
            put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("platform", item.platform)
                    put("qualityLabel", item.qualityLabel)
                    put("fileSizeBytes", item.fileSizeBytes)
                    put("mimeType", item.mimeType)
                    put("contentUriString", item.contentUriString)
                    put("sourceUrl", item.sourceUrl)
                    put("downloadedAtMillis", item.downloadedAtMillis)
                },
            )
        }
    }.toString()

    private fun encodeWebProjects(list: List<WebProject>): String = JSONArray().apply {
        list.forEach { proj ->
            put(
                JSONObject().apply {
                    put("id", proj.id)
                    put("title", proj.title)
                    put("stack", proj.stack)
                    put("prompt", proj.prompt)
                    put("summary", proj.summary)
                    put("previewHtml", proj.previewHtml)
                    put("updatedAtMillis", proj.updatedAtMillis)
                    put(
                        "files",
                        JSONArray().apply {
                            proj.files.forEach { f ->
                                put(JSONObject().put("path", f.path).put("content", f.content))
                            }
                        },
                    )
                },
            )
        }
    }.toString()
}

package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AiRouteMode(val label: String) {
    GEMINI("Gemini AI (Firebase)"),
    CUSTOM_SERVER("Custom Server"),
    HYBRID("Hybrid (Server + Gemini)"),
    ;

    companion object {
        fun safeFrom(raw: String?): AiRouteMode =
            entries.firstOrNull { it.name == raw } ?: GEMINI
    }
}

enum class AiProviderPreset(
    val title: String,
    val subtitle: String,
    val defaultUrl: String,
    val defaultPath: String,
    val defaultModel: String,
    val needsKey: Boolean,
) {
    GEMINI_DIRECT(
        title = "Google Gemini (Direct Key)",
        subtitle = "Enter your free Gemini API key (AIza... / AQ...)",
        defaultUrl = "https://generativelanguage.googleapis.com",
        defaultPath = "/v1beta/models/gemini-2.5-flash:generateContent",
        defaultModel = "gemini-2.5-flash",
        needsKey = true,
    ),
    FIREBASE_CLOUD(
        title = "Diya Built-in Cloud",
        subtitle = "Built-in Gemini cloud with no API key required",
        defaultUrl = "",
        defaultPath = "",
        defaultModel = "gemini-4-hydrogen",
        needsKey = false,
    ),
    OPENROUTER(
        title = "OpenRouter",
        subtitle = "Free & paid models (DeepSeek, Llama, Claude)",
        defaultUrl = "https://openrouter.ai/api/v1",
        defaultPath = "/chat/completions",
        defaultModel = "openrouter/auto",
        needsKey = true,
    ),
    GROQ(
        title = "Groq (Ultra Fast)",
        subtitle = "Fast Llama 3.3 / Mixtral API",
        defaultUrl = "https://api.groq.com/openai/v1",
        defaultPath = "/chat/completions",
        defaultModel = "llama-3.3-70b-versatile",
        needsKey = true,
    ),
    OPENAI(
        title = "OpenAI",
        subtitle = "GPT-4o / GPT-4o-mini",
        defaultUrl = "https://api.openai.com/v1",
        defaultPath = "/chat/completions",
        defaultModel = "gpt-4o-mini",
        needsKey = true,
    ),
    CUSTOM_SERVER(
        title = "Custom Server",
        subtitle = "Connect your own server URL or local LLM",
        defaultUrl = "",
        defaultPath = "/v1/chat",
        defaultModel = "diya-assistant",
        needsKey = false,
    ),
    ;

    companion object {
        fun safeFrom(raw: String?): AiProviderPreset =
            entries.firstOrNull { it.name == raw } ?: GEMINI_DIRECT
    }
}

enum class CustomServerFormat(val label: String) {
    GENERIC("Generic Diya JSON"),
    OPENAI("OpenAI Chat Completions"),
    ;

    companion object {
        fun safeFrom(raw: String?): CustomServerFormat =
            entries.firstOrNull { it.name == raw } ?: OPENAI
    }
}

enum class TtsEngineMode(val label: String) {
    POCKET_TTS("Unlimited Female Neural Voice"),
    SYSTEM_TTS("Google HD System Voice"),
    ;

    companion object {
        fun safeFrom(raw: String?): TtsEngineMode =
            entries.firstOrNull { it.name == raw } ?: POCKET_TTS
    }
}

enum class ReminderRepeat(val label: String) {
    ONCE("Once"),
    DAILY("Daily"),
    WEEKLY("Weekly"),
    ;

    companion object {
        fun safeFrom(raw: String?): ReminderRepeat =
            entries.firstOrNull { it.name == raw } ?: ONCE
    }
}

enum class OrbStyle(val title: String, val tagline: String) {
    MAYA_2047("Diya 2047", "Signature holographic core — all styles combined"),
    NOVA_3D("Diya Nova 3D", "Glass shell, ambient light, living core"),
    JARVIS("J.A.R.V.I.S.", "Amber circuits, tactical HUD"),
    FRIDAY("F.R.I.D.A.Y.", "Golden visor HUD — sleek and sharp"),
    ULTRON("Ultron", "Geometric energy shards"),
    LIQUID_CORE("Liquid Core", "Fluid living plasma wave"),
    RED_HUD("Red HUD", "Crimson rays, neural core"),
    PULSE_REACTOR("Pulse Reactor", "Reactor core, glyph rings"),
    ;

    companion object {
        fun safeFrom(raw: String?): OrbStyle =
            entries.firstOrNull { it.name == raw } ?: MAYA_2047
    }
}

enum class OrbTheme(
    val title: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val glowHex: Long,
) {
    NEON("Neon", 0xFF22D3EE, 0xFF818CF8, 0xFF06B6D4),
    JARVIS_ORANGE("Jarvis Orange", 0xFFFB923C, 0xFFFBBF24, 0xFFF97316),
    ULTRON_BLUE("Ultron Blue", 0xFF38BDF8, 0xFF2563EB, 0xFF0EA5E9),
    PERSONA("Persona Amber", 0xFFFBBF24, 0xFFF472B6, 0xFFD97706),
    ICE("Ice", 0xFFBAE6FD, 0xFFE0F2FE, 0xFF7DD3FC),
    ANGAARA("Angaara", 0xFFFB7185, 0xFFEF4444, 0xFFF97316),
    TOXIC("Toxic", 0xFF34D399, 0xFFA3E635, 0xFF10B981),
    ;

    companion object {
        fun safeFrom(raw: String?): OrbTheme =
            entries.firstOrNull { it.name == raw } ?: NEON
    }
}

enum class PersonaMode(val label: String, val description: String) {
    NORMAL("Normal", "Standard helpful assistant"),
    BALANCED("Balanced", "Balanced warm and professional tone"),
    NATURAL("Natural", "Ultra-natural conversational voice"),
    FRIENDLY("Friendly", "Super warm, buddy-like and welcoming"),
    PROFESSIONAL("Professional", "Crisp, concise, business-grade responses"),
    FUNNY("Funny", "Witty, humorous, and entertaining"),
    COMPANION("Companion", "Loyal, always-there supportive partner"),
    GF("GF", "Caring, sweet, romantic girlfriend persona"),
    MOM("Mom", "Caring, protective, loving motherly advice"),
    TEACHER("Teacher", "Patient, educational, clear mentor"),
    DEVELOPER("Developer", "Geeky, code-savvy, tech-focused expert"),
    HUNGRY("Hungry", "Obsessed with food, snacks, and delicious recipes"),
    NAUTANKI("Nautanki", "Dramatic, filmy, nautanki, highly expressive dialogue with nautanki flair"),
    CUSTOM("Custom", "Custom user-defined prompt behavior"),
    ;

    companion object {
        fun safeFrom(raw: String?): PersonaMode =
            entries.firstOrNull { it.name.equals(raw, true) } ?: BALANCED
    }
}

data class LocalAppConfig(
    val onboardingCompleted: Boolean = false,
    val assistantName: String = "Diya",
    val userDisplayName: String = "Boss",
    val preferredLanguage: String = "Auto",
    val personaVoice: String = "maya_Sulafat",
    val orbStyle: String = OrbStyle.MAYA_2047.name,
    val orbTheme: String = OrbTheme.NEON.name,
    val aiProvider: String = AiProviderPreset.GEMINI_DIRECT.name,
    val geminiApiKey: String = "",
    val customServerUrl: String = "",
    val customServerPath: String = "/chat/completions",
    val customServerModel: String = "openrouter/auto",
    val customServerApiKey: String = "",
    val customServerFormat: String = CustomServerFormat.OPENAI.name,
    val deepgramApiKey: String = "",
    val youtubeApiKey: String = "",
    val favouriteSong: String = "Kesariya",
    val autoReadNotifications: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val bargeInEnabled: Boolean = true,
    val turnDetectionEnabled: Boolean = true,
    val ttsEngine: String = TtsEngineMode.POCKET_TTS.name,
    val vadSensitivity: Float = 0.55f,
    val guardianModelId: String = "rdn2b6s",
    val customRules: List<String> = emptyList(),
    val wakeupEnabled: Boolean = true,
    val wakeupHour: Int = 6,
    val wakeupMinute: Int = 0,
    val wakeupCustomPrompt: String = "Good morning! Analyze my pending reminders, saved memories, unread WhatsApp messages, and notifications, and give me a smart morning briefing.",
    val autoListenEnabled: Boolean = true,
    val mayaFullDuplexLive: Boolean = false,
    val personaMode: String = PersonaMode.BALANCED.name,
    val customPersonaPrompt: String = "",
    val announceIncomingCalls: Boolean = true,
    val autoAnswerCallsEnabled: Boolean = false,
    val autoAnswerDelaySec: Int = 5,
    val autoAnswerGreeting: String = "Hello! They are busy right now — this is Diya speaking. How can I help you?",
    val autoAnswerTalkBackEnabled: Boolean = true,
    val autoCheckUpdates: Boolean = true,
    val updateSourceInput: String = "",
    val lastUpdateCheckMs: Long = 0L,
    val lastPromptedUpdateVersionCode: Int = 0,
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val userId: String = "",
    val displayName: String = "Diya User",
    val email: String? = null,
    val personaVoice: String = "maya_Sulafat",
    val aiRouteMode: String = AiRouteMode.GEMINI.name,
    val customServerUrl: String? = null,
    val customServerPath: String? = "/v1/chat",
    val customServerFormat: String = CustomServerFormat.GENERIC.name,
    val ttsEngine: String = TtsEngineMode.POCKET_TTS.name,
    val preferredLanguage: String = "Auto",
    val wakeWordEnabled: Boolean = false,
    val bargeInEnabled: Boolean = true,
    val turnDetectionEnabled: Boolean = true,
    val autoReadNotifications: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val category: String = "Personal",
    val importance: Long = 3L,
    val source: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class VoiceMacro(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val intent: String = "",
    val triggerPhrase: String = "",
    val stepsJson: String = "[]",
    val paramsCsv: String? = null,
    val builtin: Boolean = false,
    val enabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ReminderItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val dueAtMillis: Long = 0L,
    val repeatType: String = ReminderRepeat.ONCE.name,
    val completed: Boolean = false,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "USER",
    val text: String = "",
    val engineUsed: String = "Gemini",
    val actionSummary: String? = null,
    val imagePath: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class NativeEngineStatus(
    val id: String,
    val title: String,
    val libraryName: String,
    val nativeLoaded: Boolean,
    val detail: String,
    val roleDescription: String,
)

data class VoiceAssetInfo(
    val id: String,
    val persona: String,
    val voiceName: String,
    val assetPath: String,
    val pitchMultiplier: Float,
    val rateMultiplier: Float,
)

data class BundledModelAsset(
    val name: String,
    val category: String,
    val assetPath: String,
    val sizeKb: Long,
)

data class SearchSource(
    val title: String,
    val url: String,
)

object WebSearchMeta {
    const val HEADER = "🌐 Web Search"

    fun encode(sources: List<SearchSource>): String {
        if (sources.isEmpty()) return HEADER
        val clean = sources
            .filter { it.url.startsWith("http://") || it.url.startsWith("https://") }
            .distinctBy { it.url }
            .take(5)
        if (clean.isEmpty()) return HEADER
        return buildString {
            append(HEADER)
            clean.forEach { src ->
                val safeTitle = src.title.replace("\n", " ").replace("|", " ").trim().take(48).ifBlank { src.url.removePrefix("https://").removePrefix("http://").substringBefore("/") }
                append("\n")
                append(safeTitle)
                append("|")
                append(src.url.trim())
            }
        }
    }

    fun isWebSearchSummary(raw: String?): Boolean =
        raw?.startsWith(HEADER) == true

    fun decode(raw: String?): List<SearchSource> {
        if (!isWebSearchSummary(raw)) return emptyList()
        return raw!!.lineSequence()
            .drop(1)
            .mapNotNull { line ->
                val idx = line.indexOf('|')
                if (idx <= 0) return@mapNotNull null
                val title = line.substring(0, idx).trim()
                val url = line.substring(idx + 1).trim()
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    SearchSource(title = title.ifBlank { url }, url = url)
                } else {
                    null
                }
            }
            .toList()
    }
}

data class DiyaActionPlan(
    val reply: String,
    val actionType: String = "NONE",
    val actionTarget: String = "",
    val actionValue: String = "",
    val memoryTitle: String = "",
    val memoryContent: String = "",
    val reminderTitle: String = "",
    val reminderMinutes: Int = 0,
    val ruleText: String = "",
    val engineUsed: String = "Gemini",
    val webSources: List<SearchSource> = emptyList(),
)

data class ServerTestResult(
    val success: Boolean,
    val statusCode: Int,
    val latencyMs: Long,
    val message: String,
)

enum class WebStack(val label: String, val subtitle: String) {
    HTML("HTML / CSS / JS", "Static & Interactive Web Page"),
    REACT("React + Tailwind", "Live JSX Component & App"),
    NODEJS("Node.js + Express", "Backend API + Live Frontend"),
    ;

    companion object {
        fun safeFrom(raw: String?): WebStack =
            entries.firstOrNull { it.name.equals(raw, true) } ?: HTML
    }
}

data class WebFileItem(
    val path: String,
    val content: String,
)

data class WebProject(
    val id: String,
    val title: String,
    val stack: String,
    val prompt: String,
    val summary: String,
    val previewHtml: String,
    val files: List<WebFileItem>,
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class WebBuildProgress(
    val active: Boolean = false,
    val percent: Int = 0,
    val stageIndex: Int = 0,
    val stageTitle: String = "",
    val detail: String = "",
    val enrichedPrompt: String = "",
    val stackLabel: String = "",
    val isComplete: Boolean = false,
)

data class MarketingCampaignResult(
    val title: String,
    val campaignType: String,
    val hook: String,
    val mainCopy: String,
    val whatsappCopy: String,
    val hashtags: String,
    val seoKeywords: String,
    val imagePrompt: String,
)

enum class MediaPlatform(val displayName: String, val badgeText: String) {
    YOUTUBE("YouTube", "YT"),
    INSTAGRAM("Instagram", "IG"),
    FACEBOOK("Facebook", "FB"),
    TIKTOK("TikTok", "TT"),
    X_TWITTER("X / Twitter", "X"),
    REDDIT("Reddit", "RD"),
    VIMEO("Vimeo", "VM"),
    PINTEREST("Pinterest", "PIN"),
    THREADS("Threads", "TH"),
    DIRECT_MEDIA("Direct Media", "MP4"),
    WEB_VIDEO("Web Video", "WEB"),
    ;

    companion object {
        fun safeFrom(raw: String?): MediaPlatform =
            entries.firstOrNull { it.name.equals(raw, true) } ?: WEB_VIDEO
    }
}

data class VideoQualityOption(
    val id: String,
    val label: String,
    val shortTag: String,
    val width: Int = 0,
    val height: Int = 0,
    val fps: Int = 0,
    val qualityScore: Int = 0,
    val mimeType: String = "video/mp4",
    val downloadUrl: String,
    val audioMuxUrl: String? = null,
    val estimatedBytes: Long = -1L,
    val referer: String? = null,
    val userAgent: String? = null,
    val isAudioOnly: Boolean = false,
    val isHighestRecommended: Boolean = false,
    val hasAudioTrack: Boolean = true,
)

data class VideoAnalysisResult(
    val originalUrl: String,
    val normalizedUrl: String,
    val platform: MediaPlatform,
    val title: String,
    val author: String = "",
    val durationSec: Long = 0L,
    val thumbnailUrl: String? = null,
    val options: List<VideoQualityOption>,
    val note: String? = null,
)

data class VideoDownloadProgress(
    val active: Boolean = false,
    val title: String = "",
    val qualityLabel: String = "",
    val platform: MediaPlatform = MediaPlatform.WEB_VIDEO,
    val progressFraction: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val stageText: String = "",
)

data class DownloadedMediaItem(
    val id: String,
    val title: String,
    val platform: String,
    val qualityLabel: String,
    val fileSizeBytes: Long,
    val mimeType: String,
    val contentUriString: String,
    val sourceUrl: String,
    val downloadedAtMillis: Long = System.currentTimeMillis(),
)

data class DetectedVideoLink(
    val url: String,
    val platform: MediaPlatform,
    val sourceLabel: String = "Clipboard",
    val detectedAtMillis: Long = System.currentTimeMillis(),
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}


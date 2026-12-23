package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AiProviderPreset
import com.example.data.LocalAppConfig
import com.example.data.NativeEngineStatus
import com.example.data.OrbStyle
import com.example.data.OrbTheme
import com.example.data.PersonaMode
import com.example.data.TtsEngineMode
import com.example.ui.DiyaViewModel
import com.example.ui.components.DiyaChip
import com.example.ui.components.DiyaGroupedCard
import com.example.ui.components.DiyaInsetDivider
import com.example.ui.components.DiyaPrimaryButton
import com.example.ui.components.DiyaRow
import com.example.ui.components.DiyaSecondaryButton
import com.example.ui.components.DiyaSectionLabel
import com.example.ui.components.DiyaTextField
import com.example.ui.components.DiyaToggleRow
import com.example.ui.components.OrbVisualizer
import com.example.ui.theme.DiyaBorder
import com.example.ui.theme.DiyaGold
import com.example.ui.theme.DiyaGoldTint
import com.example.ui.theme.DiyaSuccess
import com.example.ui.theme.DiyaSurface
import com.example.ui.theme.DiyaSurfaceRaised
import com.example.ui.theme.DiyaTextPrimary
import com.example.ui.theme.DiyaTextSecondary
import com.example.ui.theme.DiyaTokens

enum class SettingsCategory(
    val title: String,
    val description: String,
    val testTag: String,
) {
    AI(
        title = "AI",
        description = "Provider, model & API key",
        testTag = "settings_category_ai",
    ),
    VOICE(
        title = "Voice",
        description = "Voices, TTS engine, Live Speech & diagnostics",
        testTag = "settings_category_voice",
    ),
    ASSISTANT(
        title = "Assistant",
        description = "Personality, language & profile",
        testTag = "settings_category_assistant",
    ),
    APPEARANCE(
        title = "Appearance",
        description = "Orb style & color theme",
        testTag = "settings_category_appearance",
    ),
    PHONE(
        title = "Phone",
        description = "Incoming calls, auto-answer & call permissions",
        testTag = "settings_category_phone",
    ),
    AUTOMATION(
        title = "Automation",
        description = "WhatsApp auto-reply, driving mode & notifications",
        testTag = "settings_category_automation",
    ),
    PERMISSIONS(
        title = "Permissions",
        description = "Default assistant, battery & accessibility",
        testTag = "settings_category_permissions",
    ),
    ROUTINES(
        title = "Routines",
        description = "Daily wake-up & morning briefing",
        testTag = "settings_category_routines",
    ),
    ACCOUNT(
        title = "Account",
        description = "Google Cloud sync & sign-in",
        testTag = "settings_category_account",
    ),
    APP(
        title = "App",
        description = "Updates, intro replay & version info",
        testTag = "settings_category_app",
    ),
}

enum class SettingsSubPage(
    val parent: SettingsCategory,
    val title: String,
    val description: String,
) {
    VOICE_TTS(
        parent = SettingsCategory.VOICE,
        title = "TTS Engine",
        description = "Choose how speech is synthesized",
    ),
    VOICE_LIVE_SPEECH(
        parent = SettingsCategory.VOICE,
        title = "Live Speech",
        description = "Auto-listen, instant voice & wake word",
    ),
    VOICE_DIAGNOSTICS(
        parent = SettingsCategory.VOICE,
        title = "Diagnostics",
        description = "Native audio engine status & health probe",
    ),
    ASSISTANT_LANGUAGE(
        parent = SettingsCategory.ASSISTANT,
        title = "Language",
        description = "Preferred spoken and reply language",
    ),
    ASSISTANT_PROFILE(
        parent = SettingsCategory.ASSISTANT,
        title = "Name & Profile",
        description = "Assistant name, your name & favourite song",
    ),
    PHONE_AUTO_ANSWER(
        parent = SettingsCategory.PHONE,
        title = "Auto-Answer",
        description = "Delay, greeting & AI conversation",
    ),
    PHONE_PERMISSIONS(
        parent = SettingsCategory.PHONE,
        title = "Call Permissions",
        description = "Contacts, dialing & answer access",
    ),
    APP_UPDATE_SETUP(
        parent = SettingsCategory.APP,
        title = "Update Setup",
        description = "Direct APK link & auto-update source",
    ),
}

@Composable
fun SettingsCategoryBackHeader(
    title: String,
    subtitle: String,
    backContentDescription: String,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(DiyaTokens.ChipRadius),
            color = DiyaSurfaceRaised,
            border = BorderStroke(1.dp, DiyaBorder),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("settings_category_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = backContentDescription,
                    tint = DiyaTextPrimary,
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = DiyaTextPrimary,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = DiyaTextSecondary,
            )
        }
    }
}

@Composable
fun AiSettingsPage(
    config: LocalAppConfig,
    provider: AiProviderPreset,
    onOpenApiSheet: () -> Unit,
) {
    val keyStatus = when (provider) {
        AiProviderPreset.GEMINI_DIRECT -> if (config.geminiApiKey.isNotBlank()) {
            "Gemini Direct Key saved (••••${config.geminiApiKey.takeLast(4)})"
        } else {
            "Paste your free Gemini API key to get started"
        }
        AiProviderPreset.FIREBASE_CLOUD -> "Built-in Cloud mode is active"
        else -> "${provider.title} • ${config.customServerModel}"
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DiyaSectionLabel("Provider")
        DiyaGroupedCard {
            DiyaRow(
                icon = Icons.Rounded.Key,
                title = "API Key & Server",
                subtitle = keyStatus,
                active = config.geminiApiKey.isNotBlank() || provider == AiProviderPreset.FIREBASE_CLOUD,
                onClick = onOpenApiSheet,
                modifier = Modifier.testTag("settings_api_key_card"),
            )
        }
        Surface(
            shape = RoundedCornerShape(DiyaTokens.ChipRadius),
            color = DiyaSurfaceRaised,
            border = BorderStroke(1.dp, DiyaBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Your API key stays on your device. Switch between Gemini Direct, Built-in Cloud, OpenRouter, Groq, or a custom OpenAI-compatible server anytime.",
                style = MaterialTheme.typography.bodySmall,
                color = DiyaTextSecondary,
                modifier = Modifier.padding(14.dp),
            )
        }
    }
}

@Composable
fun VoiceSettingsPage(
    config: LocalAppConfig,
    voiceCount: Int,
    nativeStatuses: List<NativeEngineStatus>,
    onOpenVoicesSheet: () -> Unit,
    onOpenSubPage: (SettingsSubPage) -> Unit,
) {
    val activeVoice = config.personaVoice.substringAfter("_").ifBlank { config.personaVoice }
    val ttsMode = TtsEngineMode.safeFrom(config.ttsEngine)
    val liveEnabledCount = listOf(
        config.autoListenEnabled,
        config.mayaFullDuplexLive,
        config.wakeWordEnabled,
    ).count { it }
    val nativeLoadedCount = nativeStatuses.count { it.nativeLoaded }

    Column(verticalArrangement = Arrangement.spacedBy(DiyaTokens.SectionGap)) {
        Column {
            DiyaSectionLabel("Voices & Synthesis")
            DiyaGroupedCard {
                DiyaRow(
                    icon = Icons.Rounded.RecordVoiceOver,
                    title = "Voice Library",
                    subtitle = "$activeVoice • $voiceCount voices available",
                    onClick = onOpenVoicesSheet,
                    modifier = Modifier.testTag("settings_voice_card"),
                )
                DiyaInsetDivider()
                DiyaRow(
                    icon = Icons.Rounded.Speed,
                    title = "TTS Engine",
                    subtitle = ttsMode.label,
                    onClick = { onOpenSubPage(SettingsSubPage.VOICE_TTS) },
                    modifier = Modifier.testTag("settings_voice_tts_row"),
                )
            }
        }
        Column {
            DiyaSectionLabel("Speech & Health")
            DiyaGroupedCard {
                DiyaRow(
                    icon = Icons.Rounded.Mic,
                    title = "Live Speech",
                    subtitle = "$liveEnabledCount/3 live listening features active",
                    active = liveEnabledCount > 0,
                    onClick = { onOpenSubPage(SettingsSubPage.VOICE_LIVE_SPEECH) },
                    modifier = Modifier.testTag("settings_voice_live_speech_row"),
                )
                DiyaInsetDivider()
                DiyaRow(
                    icon = Icons.Rounded.BugReport,
                    title = "Diagnostics",
                    subtitle = "$nativeLoadedCount/${nativeStatuses.size} native audio modules ready",
                    onClick = { onOpenSubPage(SettingsSubPage.VOICE_DIAGNOSTICS) },
                    modifier = Modifier.testTag("settings_voice_diagnostics_row"),
                )
            }
        }
    }
}

@Composable
fun VoiceTtsSubPage(
    config: LocalAppConfig,
    viewModel: DiyaViewModel,
) {
    val currentTtsMode = TtsEngineMode.safeFrom(config.ttsEngine)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DiyaSectionLabel("Select Engine")
        DiyaGroupedCard {
            TtsEngineMode.entries.forEachIndexed { index, mode ->
                val selected = currentTtsMode == mode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (selected) DiyaGoldTint else DiyaSurface)
                        .clickable { viewModel.saveAutomationToggles(ttsEngine = mode) }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("tts_engine_${mode.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) DiyaGold else DiyaTextPrimary,
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Selected",
                            tint = DiyaGold,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (index < TtsEngineMode.entries.lastIndex) {
                    DiyaInsetDivider(insetStart = false)
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(DiyaTokens.ChipRadius),
            color = DiyaSurfaceRaised,
            border = BorderStroke(1.dp, DiyaBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Auto chooses the fastest available neural voice engine while keeping your selected voice tone consistent.",
                style = MaterialTheme.typography.bodySmall,
                color = DiyaTextSecondary,
                modifier = Modifier.padding(14.dp),
            )
        }
    }
}

@Composable
fun VoiceLiveSpeechSubPage(
    config: LocalAppConfig,
    viewModel: DiyaViewModel,
) {
    Column {
        DiyaSectionLabel("Listening Modes")
        DiyaGroupedCard {
            DiyaToggleRow(
                icon = Icons.Rounded.GraphicEq,
                title = "Hands-Free Auto-Listen",
                subtitle = "Keep listening continuously when Home is open",
                checked = config.autoListenEnabled,
                onCheckedChange = { viewModel.saveAutoListenEnabled(it) },
            )
            DiyaInsetDivider()
            DiyaToggleRow(
                icon = Icons.Rounded.RecordVoiceOver,
                title = "Maya Instant Live Voice (<0.5s)",
                subtitle = "Real-time full-duplex voice (fastest with a Gemini Direct key)",
                checked = config.mayaFullDuplexLive,
                onCheckedChange = { viewModel.saveMayaFullDuplexLive(it) },
            )
            DiyaInsetDivider()
            DiyaToggleRow(
                icon = Icons.Rounded.Mic,
                title = "Screen-Off Always-Ready Voice",
                subtitle = "Say 'Hey Diya' to wake or tell her to stand by",
                checked = config.wakeWordEnabled,
                onCheckedChange = { viewModel.saveAutomationToggles(wakeWordEnabled = it) },
            )
        }
    }
}

@Composable
fun VoiceDiagnosticsSubPage(
    viewModel: DiyaViewModel,
    nativeStatuses: List<NativeEngineStatus>,
    diagnosticReport: String?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DiyaSectionLabel("Native Audio Modules")
        DiyaGroupedCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                nativeStatuses.forEach { st ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = st.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = DiyaTextPrimary,
                            )
                            Text(
                                text = st.libraryName,
                                style = MaterialTheme.typography.labelSmall,
                                color = DiyaTextSecondary,
                            )
                        }
                        Text(
                            text = if (st.nativeLoaded) "Native OK" else "Fallback Ready",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (st.nativeLoaded) DiyaSuccess else DiyaTextSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                DiyaSecondaryButton(
                    text = "Run Engine Probe",
                    onClick = { viewModel.runNativeProbe() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_run_engine_probe_btn"),
                )
                diagnosticReport?.let {
                    Surface(
                        shape = RoundedCornerShape(DiyaTokens.ChipRadius),
                        color = DiyaSurfaceRaised,
                        border = BorderStroke(1.dp, DiyaBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = DiyaTextSecondary,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AssistantSettingsPage(
    config: LocalAppConfig,
    onOpenPersonalitySheet: () -> Unit,
    onOpenSubPage: (SettingsSubPage) -> Unit,
) {
    val activePersona = PersonaMode.safeFrom(config.personaMode)
    val userLabel = config.userDisplayName.ifBlank { "Not set" }
    Column {
        DiyaSectionLabel("Identity & Style")
        DiyaGroupedCard {
            DiyaRow(
                icon = Icons.Rounded.Psychology,
                title = "Personality",
                subtitle = "${activePersona.label} • ${activePersona.description}",
                active = activePersona != PersonaMode.BALANCED,
                onClick = onOpenPersonalitySheet,
                modifier = Modifier.testTag("settings_personality_card"),
            )
            DiyaInsetDivider()
            DiyaRow(
                icon = Icons.Rounded.Language,
                title = "Language",
                subtitle = "Preferred: ${config.preferredLanguage}",
                onClick = { onOpenSubPage(SettingsSubPage.ASSISTANT_LANGUAGE) },
                modifier = Modifier.testTag("settings_assistant_language_row"),
            )
            DiyaInsetDivider()
            DiyaRow(
                icon = Icons.Rounded.Person,
                title = "Name & Profile",
                subtitle = "${config.assistantName} • You: $userLabel",
                onClick = { onOpenSubPage(SettingsSubPage.ASSISTANT_PROFILE) },
                modifier = Modifier.testTag("settings_assistant_profile_row"),
            )
        }
    }
}

@Composable
fun AssistantLanguageSubPage(
    config: LocalAppConfig,
    viewModel: DiyaViewModel,
) {
    val languages = remember {
        listOf(
            "Auto", "English", "Hindi", "Hinglish", "Maithili",
            "Nepali", "Bengali", "Marathi", "Tamil", "Telugu", "Japanese", "Spanish",
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DiyaSectionLabel("Reply Language")
        DiyaGroupedCard {
            languages.forEachIndexed { index, lang ->
                val selected = config.preferredLanguage.equals(lang, ignoreCase = true)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (selected) DiyaGoldTint else DiyaSurface)
                        .clickable { viewModel.saveIdentityAndVoice(preferredLanguage = lang) }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("lang_chip_${lang.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = lang,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (selected) DiyaGold else DiyaTextPrimary,
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Selected",
                            tint = DiyaGold,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (index < languages.lastIndex) {
                    DiyaInsetDivider(insetStart = false)
                }
            }
        }
    }
}

@Composable
fun AssistantProfileSubPage(
    config: LocalAppConfig,
    viewModel: DiyaViewModel,
) {
    var assistantName by remember(config.assistantName) { mutableStateOf(config.assistantName) }
    var userName by remember(config.userDisplayName) { mutableStateOf(config.userDisplayName) }
    var favSong by remember(config.favouriteSong) { mutableStateOf(config.favouriteSong) }

    Column {
        DiyaSectionLabel("Personal Details")
        DiyaGroupedCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DiyaTextField(
                    value = assistantName,
                    onValueChange = { assistantName = it },
                    label = "Assistant Name",
                    modifier = Modifier.fillMaxWidth(),
                )
                DiyaTextField(
                    value = userName,
                    onValueChange = { userName = it },
                    label = "Your Name",
                    modifier = Modifier.fillMaxWidth(),
                )
                DiyaTextField(
                    value = favSong,
                    onValueChange = { favSong = it },
                    label = "Favourite Song",
                    modifier = Modifier.fillMaxWidth(),
                )
                DiyaPrimaryButton(
                    text = "Save Profile",
                    onClick = {
                        viewModel.saveIdentityAndVoice(
                            assistantName = assistantName,
                            userDisplayName = userName,
                            favouriteSong = favSong,
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_save_profile_btn"),
                )
            }
        }
    }
}

@Composable
fun AppearanceSettingsPage(
    config: LocalAppConfig,
    viewModel: DiyaViewModel,
) {
    val currentStyle = OrbStyle.safeFrom(config.orbStyle)
    val currentTheme = OrbTheme.safeFrom(config.orbTheme)

    Column(verticalArrangement = Arrangement.spacedBy(DiyaTokens.SectionGap)) {
        DiyaGroupedCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OrbVisualizer(
                    orbStyle = currentStyle,
                    orbTheme = currentTheme,
                    isListening = false,
                    isSpeaking = true,
                    isThinking = false,
                    amplitude = 0.5f,
                    size = 132.dp,
                )
                Text(
                    text = "${currentStyle.title} • ${currentTheme.title}",
                    style = MaterialTheme.typography.labelLarge,
                    color = DiyaTextSecondary,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DiyaSectionLabel("Color Theme")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OrbTheme.entries.forEach { t ->
                    DiyaChip(
                        label = t.title,
                        selected = t == currentTheme,
                        onClick = { viewModel.saveIdentityAndVoice(orbTheme = t) },
                    )
                }
            }
        }

        Column {
            DiyaSectionLabel("Orb Style")
            DiyaGroupedCard {
                OrbStyle.entries.forEachIndexed { index, st ->
                    val selected = st == currentStyle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (selected) DiyaGoldTint else DiyaSurface)
                            .clickable { viewModel.saveIdentityAndVoice(orbStyle = st) }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("settings_orb_style_${st.name.lowercase()}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = st.title,
                                color = if (selected) DiyaGold else DiyaTextPrimary,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = st.tagline,
                                color = DiyaTextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (selected) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = "Selected",
                                tint = DiyaGold,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    if (index < OrbStyle.entries.lastIndex) {
                        DiyaInsetDivider(insetStart = false)
                    }
                }
            }
        }
    }
}

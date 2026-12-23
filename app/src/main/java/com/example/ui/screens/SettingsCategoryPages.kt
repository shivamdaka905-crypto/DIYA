package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Assistant
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MarkChatRead
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TouchApp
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.AiProviderPreset
import com.example.data.LocalAppConfig
import com.example.data.NativeEngineStatus
import com.example.data.OrbStyle
import com.example.data.OrbTheme
import com.example.data.PersonaMode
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
import com.example.ui.theme.DiyaBorder
import com.example.ui.theme.DiyaError
import com.example.ui.theme.DiyaGoldDeep
import com.example.ui.theme.DiyaSuccess
import com.example.ui.theme.DiyaSurfaceRaised
import com.example.ui.theme.DiyaTextPrimary
import com.example.ui.theme.DiyaTextSecondary
import com.example.ui.theme.DiyaTextTertiary
import com.example.ui.theme.DiyaTokens
import com.example.update.DiyaAppUpdater
import com.example.update.UpdateStatus
import com.example.voice.DiyaAssistantHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

enum class SettingsCategory(
    val title: String,
    val description: String,
    val testTag: String,
) {
    AI_BRAIN(
        title = "AI Brain & API Keys",
        description = "Providers, Gemini key & custom server",
        testTag = "settings_category_ai_brain",
    ),
    VOICE_APPEARANCE(
        title = "Voice, Speech & Look",
        description = "42 voices, TTS, personality, orb & live audio",
        testTag = "settings_category_voice_appearance",
    ),
    CALLS_CONTACTS(
        title = "Calls & Contacts",
        description = "Permissions, call announcements & auto-answer",
        testTag = "settings_category_calls_contacts",
    ),
    AUTOMATION_PERMISSIONS(
        title = "Automation & Permissions",
        description = "Assistant role, accessibility, WhatsApp & notifications",
        testTag = "settings_category_automation_permissions",
    ),
    ROUTINES(
        title = "Routines & Briefing",
        description = "Daily wake-up alarm & custom morning prompt",
        testTag = "settings_category_routines",
    ),
    APP_UPDATES(
        title = "Account, Intro & Updates",
        description = "Cloud sync, intro replay & in-app updates",
        testTag = "settings_category_app_updates",
    ),
}

@Composable
fun SettingsCategoryBackHeader(
    title: String,
    subtitle: String,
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
                    contentDescription = "Back to Settings",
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
fun AiBrainSettingsPage(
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
        DiyaSectionLabel("AI Provider & Key")
        DiyaGroupedCard {
            DiyaRow(
                icon = Icons.Rounded.Key,
                title = "API Key & AI Server",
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
                text = "Your API key stays on your device. You can switch between Gemini Direct, Built-in Cloud, OpenRouter, Groq, or a custom OpenAI-compatible server anytime.",
                style = MaterialTheme.typography.bodySmall,
                color = DiyaTextSecondary,
                modifier = Modifier.padding(14.dp),
            )
        }
    }
}

@Composable
fun VoiceAppearanceSettingsPage(
    config: LocalAppConfig,
    viewModel: DiyaViewModel,
    nativeStatuses: List<NativeEngineStatus>,
    diagnosticReport: String?,
    onOpenPersonaSheet: () -> Unit,
    onOpenPersonalitySheet: () -> Unit,
    onOpenOrbSheet: () -> Unit,
) {
    var showAdvancedDiagnostics by remember { mutableStateOf(false) }
    val activePersona = PersonaMode.safeFrom(config.personaMode)

    Column(verticalArrangement = Arrangement.spacedBy(DiyaTokens.SectionGap)) {
        Column {
            DiyaSectionLabel("Voice, Identity & Look")
            DiyaGroupedCard {
                DiyaRow(
                    icon = Icons.Rounded.RecordVoiceOver,
                    title = "${config.assistantName}, Voices & Language",
                    subtitle = "Language: ${config.preferredLanguage} • Voice: ${config.personaVoice.substringAfter("_")}",
                    onClick = onOpenPersonaSheet,
                    modifier = Modifier.testTag("settings_voice_card"),
                )
                DiyaInsetDivider()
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
                    icon = Icons.Rounded.Palette,
                    title = "Orb Style & Color Theme",
                    subtitle = "${OrbStyle.safeFrom(config.orbStyle).title} • ${OrbTheme.safeFrom(config.orbTheme).title}",
                    onClick = onOpenOrbSheet,
                    modifier = Modifier.testTag("settings_orb_card"),
                )
            }
        }

        Column {
            DiyaSectionLabel("Live Speech & Listening")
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
                    icon = Icons.Rounded.GraphicEq,
                    title = "Screen-Off Always-Ready Voice",
                    subtitle = "Say 'Hey Diya' to wake or tell her to stand by",
                    checked = config.wakeWordEnabled,
                    onCheckedChange = { viewModel.saveAutomationToggles(wakeWordEnabled = it) },
                )
            }
        }

        Column {
            DiyaSectionLabel("Engine Diagnostics")
            DiyaGroupedCard {
                DiyaRow(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Voice Engine Diagnostics",
                    subtitle = "Check native audio modules & run a health probe",
                    showChevron = false,
                    trailing = {
                        Icon(
                            imageVector = if (showAdvancedDiagnostics) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (showAdvancedDiagnostics) "Collapse diagnostics" else "Expand diagnostics",
                            tint = DiyaTextTertiary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    onClick = { showAdvancedDiagnostics = !showAdvancedDiagnostics },
                    modifier = Modifier.testTag("settings_voice_diagnostics_toggle"),
                )
                AnimatedVisibility(
                    visible = showAdvancedDiagnostics,
                    enter = expandVertically(tween(DiyaTokens.MotionDurationMs)) + fadeIn(tween(DiyaTokens.MotionDurationMs)),
                    exit = shrinkVertically(tween(DiyaTokens.MotionDurationMs)) + fadeOut(tween(DiyaTokens.MotionDurationMs)),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        DiyaInsetDivider(insetStart = false)
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            nativeStatuses.forEach { st ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = st.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DiyaTextPrimary,
                                    )
                                    Text(
                                        text = if (st.nativeLoaded) "Native OK" else "Fallback Ready",
                                        style = MaterialTheme.typography.labelSmall,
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
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DiyaTextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CallsContactsSettingsPage(
    config: LocalAppConfig,
    viewModel: DiyaViewModel,
    hasContacts: Boolean,
    hasCallPhone: Boolean,
    hasAnswerCalls: Boolean,
    hasPhoneState: Boolean,
    hasCallLog: Boolean,
    onRequestPermissions: (Array<String>) -> Unit,
) {
    var greetingDraft by remember(config.autoAnswerGreeting) {
        mutableStateOf(config.autoAnswerGreeting)
    }
    val allCallPermsGranted = hasAnswerCalls && hasPhoneState && hasCallLog

    Column(verticalArrangement = Arrangement.spacedBy(DiyaTokens.SectionGap)) {
        Column {
            DiyaSectionLabel("Call & Contacts Permissions")
            DiyaGroupedCard {
                if (!hasContacts || !hasCallPhone || !allCallPermsGranted) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DiyaPrimaryButton(
                            text = "Allow All Call & Contacts Permissions",
                            onClick = {
                                val req = buildList {
                                    if (!hasContacts) add(Manifest.permission.READ_CONTACTS)
                                    if (!hasCallPhone) add(Manifest.permission.CALL_PHONE)
                                    if (!hasPhoneState) add(Manifest.permission.READ_PHONE_STATE)
                                    if (!hasCallLog) add(Manifest.permission.READ_CALL_LOG)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !hasAnswerCalls) {
                                        add(Manifest.permission.ANSWER_PHONE_CALLS)
                                    }
                                }.toTypedArray()
                                onRequestPermissions(req)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_allow_all_calls_btn"),
                        )
                    }
                    DiyaInsetDivider(insetStart = false)
                }
                DiyaRow(
                    icon = Icons.Rounded.Contacts,
                    title = "Contacts Permission",
                    subtitle = if (hasContacts) "Allowed — voice calling & WhatsApp lookup ready" else "Not allowed — tap to allow",
                    statusTint = if (hasContacts) DiyaSuccess else DiyaError,
                    onClick = { onRequestPermissions(arrayOf(Manifest.permission.READ_CONTACTS)) },
                )
                DiyaInsetDivider()
                DiyaRow(
                    icon = Icons.Rounded.Call,
                    title = "Direct Call (Dial) Permission",
                    subtitle = if (hasCallPhone) "Allowed — place phone calls directly" else "Not allowed — tap to allow",
                    statusTint = if (hasCallPhone) DiyaSuccess else DiyaError,
                    onClick = { onRequestPermissions(arrayOf(Manifest.permission.CALL_PHONE)) },
                )
                DiyaInsetDivider()
                DiyaRow(
                    icon = Icons.Rounded.PhoneInTalk,
                    title = "Answer / End / Auto-Answer Permission",
                    subtitle = if (allCallPermsGranted) {
                        "Allowed — answer, end calls & announce caller names"
                    } else {
                        "Not allowed — tap to grant all call permissions"
                    },
                    statusTint = if (allCallPermsGranted) DiyaSuccess else DiyaError,
                    onClick = {
                        val req = buildList {
                            add(Manifest.permission.READ_CONTACTS)
                            add(Manifest.permission.CALL_PHONE)
                            add(Manifest.permission.READ_PHONE_STATE)
                            add(Manifest.permission.READ_CALL_LOG)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                add(Manifest.permission.ANSWER_PHONE_CALLS)
                            }
                        }.toTypedArray()
                        onRequestPermissions(req)
                    },
                )
            }
        }

        Column {
            DiyaSectionLabel("Call Control & Auto-Answer")
            DiyaGroupedCard {
                DiyaToggleRow(
                    icon = Icons.Rounded.PhoneInTalk,
                    title = "Announce Incoming Calls",
                    subtitle = "Read out the caller's name and ask whether to answer or decline",
                    checked = config.announceIncomingCalls,
                    onCheckedChange = {
                        viewModel.saveCallControlSettings(announceIncomingCalls = it)
                    },
                )
                DiyaInsetDivider()
                DiyaToggleRow(
                    icon = Icons.Rounded.Call,
                    title = "Auto-Answer Calls",
                    subtitle = "Answer after the delay, turn on speakerphone, and speak your greeting",
                    checked = config.autoAnswerCallsEnabled,
                    onCheckedChange = {
                        viewModel.saveCallControlSettings(autoAnswerCallsEnabled = it)
                    },
                )
                DiyaInsetDivider()
                DiyaToggleRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Auto-Answer AI Conversation",
                    subtitle = "Listen to the caller after greeting and reply with AI",
                    checked = config.autoAnswerTalkBackEnabled,
                    onCheckedChange = {
                        viewModel.saveCallControlSettings(autoAnswerTalkBackEnabled = it)
                    },
                )
                DiyaInsetDivider(insetStart = false)
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Auto-Answer Delay: ${config.autoAnswerDelaySec} seconds",
                        style = MaterialTheme.typography.labelLarge,
                        color = DiyaTextPrimary,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(3, 5, 8, 12).forEach { sec ->
                            DiyaChip(
                                label = "${sec}s",
                                selected = config.autoAnswerDelaySec == sec,
                                onClick = { viewModel.saveCallControlSettings(autoAnswerDelaySec = sec) },
                            )
                        }
                    }
                    DiyaTextField(
                        value = greetingDraft,
                        onValueChange = { greetingDraft = it },
                        label = "Auto-Answer Greeting",
                        singleLine = false,
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DiyaSecondaryButton(
                        text = "Save Greeting",
                        onClick = { viewModel.saveCallControlSettings(autoAnswerGreeting = greetingDraft) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_save_greeting_btn"),
                    )
                    Text(
                        text = "Note: Standard Android does not allow injecting AI audio directly into the cellular call line, so Diya enables speakerphone for greetings and replies.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DiyaTextTertiary,
                    )
                }
            }
        }
    }
}

@Composable
fun AutomationPermissionsSettingsPage(
    config: LocalAppConfig,
    viewModel: DiyaViewModel,
    isDefaultAssistant: Boolean,
    isBatteryUnrestricted: Boolean,
    accessibilityReady: Boolean,
    notifReady: Boolean,
    recentNotifCount: Int,
    onSetDefaultAssistant: () -> Unit,
    onOpenNotificationsSheet: () -> Unit,
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(DiyaTokens.SectionGap)) {
        Column {
            DiyaSectionLabel("System & Phone Control")
            DiyaGroupedCard {
                DiyaRow(
                    icon = Icons.Rounded.PowerSettingsNew,
                    title = "Default Assistant (Power Button)",
                    subtitle = if (isDefaultAssistant) {
                        "Active — press and hold Power button to launch Diya"
                    } else {
                        "Tap to set Diya as your device's default assistant"
                    },
                    statusTint = if (isDefaultAssistant) DiyaSuccess else null,
                    active = isDefaultAssistant,
                    onClick = onSetDefaultAssistant,
                    modifier = Modifier.testTag("settings_default_assistant_card"),
                )
                DiyaInsetDivider()
                DiyaRow(
                    icon = Icons.Rounded.Assistant,
                    title = "Screen-Off Battery Unrestricted",
                    subtitle = if (isBatteryUnrestricted) {
                        "Unrestricted — Diya stays active when the screen is off"
                    } else {
                        "Tap to disable battery limits for background listening"
                    },
                    statusTint = if (isBatteryUnrestricted) DiyaSuccess else null,
                    active = isBatteryUnrestricted,
                    onClick = { DiyaAssistantHelper.openBatteryOptimizationSettings(context) },
                    modifier = Modifier.testTag("settings_battery_unrestricted_card"),
                )
                DiyaInsetDivider()
                DiyaRow(
                    icon = Icons.Rounded.TouchApp,
                    title = "Accessibility Service (Full Phone Control)",
                    subtitle = if (accessibilityReady) {
                        "Enabled — screenshots, WhatsApp & phone agent ready"
                    } else {
                        "Disabled — tap to enable Accessibility access"
                    },
                    statusTint = if (accessibilityReady) DiyaSuccess else DiyaError,
                    onClick = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    },
                )
                DiyaInsetDivider()
                DiyaRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Notification Reader ($recentNotifCount active)",
                    subtitle = if (notifReady) {
                        "Connected — tap to inspect recent notifications"
                    } else {
                        "Tap to allow Notification Reader access"
                    },
                    statusTint = if (notifReady) DiyaSuccess else null,
                    onClick = {
                        if (notifReady) onOpenNotificationsSheet()
                        else runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                    },
                )
                DiyaInsetDivider()
                DiyaRow(
                    icon = Icons.Rounded.BatteryChargingFull,
                    title = "App Info & Restricted Settings",
                    subtitle = "Open system settings if Accessibility or popups are blocked",
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                },
                            )
                        }
                    },
                )
            }
        }

        Column {
            DiyaSectionLabel("WhatsApp & Message Automation")
            DiyaGroupedCard {
                DiyaToggleRow(
                    icon = Icons.Rounded.MarkChatRead,
                    title = "WhatsApp Auto-Reply",
                    subtitle = "Automatically reply to WhatsApp notifications when busy",
                    checked = config.whatsappAutoReplyEnabled,
                    onCheckedChange = { viewModel.saveAutomationToggles(whatsappAutoReplyEnabled = it) },
                )
                DiyaInsetDivider()
                DiyaToggleRow(
                    icon = Icons.Rounded.DirectionsCar,
                    title = "Driving Mode",
                    subtitle = "Send hands-free auto-replies on WhatsApp while driving",
                    checked = config.drivingModeEnabled,
                    onCheckedChange = { viewModel.saveAutomationToggles(drivingModeEnabled = it) },
                )
                DiyaInsetDivider()
                DiyaToggleRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Read Incoming Messages (Screen Off)",
                    subtitle = "Only reads WhatsApp & IMO messages when the screen is off",
                    checked = config.autoReadNotifications,
                    onCheckedChange = { enabled ->
                        viewModel.saveAutomationToggles(autoReadNotifications = enabled)
                        if (enabled && !notifReady) {
                            runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun RoutinesSettingsPage(
    config: LocalAppConfig,
    viewModel: DiyaViewModel,
) {
    var wakeEnabled by remember(config.wakeupEnabled) { mutableStateOf(config.wakeupEnabled) }
    var wakeHour by remember(config.wakeupHour) { mutableStateOf(config.wakeupHour) }
    var wakeMinute by remember(config.wakeupMinute) { mutableStateOf(config.wakeupMinute) }
    var wakePrompt by remember(config.wakeupCustomPrompt) { mutableStateOf(config.wakeupCustomPrompt) }

    Column {
        DiyaSectionLabel("Daily Wake-Up & Briefing")
        DiyaGroupedCard {
            DiyaToggleRow(
                icon = Icons.Rounded.Alarm,
                title = "Daily Wake-Up (%02d:%02d)".format(wakeHour, wakeMinute),
                subtitle = "Run your custom briefing automatically every morning",
                checked = wakeEnabled,
                onCheckedChange = {
                    wakeEnabled = it
                    viewModel.saveWakeupRoutine(it, wakeHour, wakeMinute, wakePrompt)
                },
            )
            DiyaInsetDivider(insetStart = false)
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(5 to 30, 6 to 0, 6 to 30, 7 to 0, 8 to 0).forEach { (h, m) ->
                        DiyaChip(
                            label = "%02d:%02d".format(h, m),
                            selected = wakeHour == h && wakeMinute == m,
                            onClick = {
                                wakeHour = h
                                wakeMinute = m
                            },
                        )
                    }
                }
                DiyaTextField(
                    value = wakePrompt,
                    onValueChange = { wakePrompt = it },
                    label = "Morning Briefing Prompt",
                    singleLine = false,
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    DiyaSecondaryButton(
                        text = "Analyze Now",
                        onClick = { viewModel.runWakeupBriefingAndSpeak() },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_analyze_now_btn"),
                    )
                    DiyaPrimaryButton(
                        text = "Save %02d:%02d".format(wakeHour, wakeMinute),
                        onClick = { viewModel.saveWakeupRoutine(wakeEnabled, wakeHour, wakeMinute, wakePrompt) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_save_wakeup_btn"),
                    )
                }
            }
        }
    }
}

@Composable
fun AppUpdatesSettingsPage(
    config: LocalAppConfig,
    viewModel: DiyaViewModel,
    signedInUid: String?,
    updateStatus: UpdateStatus,
    onOpenGoogleSyncDialog: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var showUpdateSourceConfig by remember { mutableStateOf(false) }
    var sourceInput by remember(config.updateSourceInput) { mutableStateOf(config.updateSourceInput) }
    var directApkInput by remember { mutableStateOf("") }
    var pushVersionCode by remember { mutableStateOf((BuildConfig.VERSION_CODE + 1).toString()) }
    var pushVersionName by remember { mutableStateOf(BuildConfig.VERSION_NAME) }
    var pushChangelog by remember { mutableStateOf("Bug fixes and performance improvements") }

    val currentUserEmail = remember(signedInUid) { Firebase.auth.currentUser?.email.orEmpty() }
    val isReleaseOwner = currentUserEmail.equals("shivamdaka905@gmail.com", ignoreCase = true)

    val statusSubtitle = when (updateStatus) {
        is UpdateStatus.Checking -> "Checking for updates…"
        is UpdateStatus.Available -> "New update ready: v${updateStatus.info.versionName} (${updateStatus.info.versionCode})"
        is UpdateStatus.Downloading -> "Downloading v${updateStatus.info.versionName} • ${if (updateStatus.progress >= 0f) "${(updateStatus.progress * 100).toInt()}%" else "…"}"
        is UpdateStatus.ReadyToInstall -> "Downloaded v${updateStatus.info.versionName} — tap to install"
        is UpdateStatus.NeedsInstallPermission -> "Enable install permission to finish updating"
        is UpdateStatus.UpToDate -> "Latest version installed (v${BuildConfig.VERSION_NAME})"
        is UpdateStatus.Error -> updateStatus.message
        UpdateStatus.Idle -> "Installed: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"
    }
    val hasUpdateAction = updateStatus is UpdateStatus.Available ||
        updateStatus is UpdateStatus.Downloading ||
        updateStatus is UpdateStatus.ReadyToInstall ||
        updateStatus is UpdateStatus.NeedsInstallPermission

    Column(verticalArrangement = Arrangement.spacedBy(DiyaTokens.SectionGap)) {
        Column {
            DiyaSectionLabel("Account & Intro")
            DiyaGroupedCard {
                DiyaRow(
                    icon = if (signedInUid != null) Icons.Rounded.CloudDone else Icons.Rounded.CloudQueue,
                    title = if (signedInUid != null) "Google Cloud Sync Active" else "Google Cloud Backup (Optional)",
                    subtitle = if (signedInUid != null) {
                        "Tap to disconnect Google account"
                    } else {
                        "Sign in to sync memories and reminders to the cloud"
                    },
                    statusTint = if (signedInUid != null) DiyaSuccess else null,
                    onClick = {
                        if (signedInUid != null) viewModel.signOutCloudSync() else onOpenGoogleSyncDialog()
                    },
                )
                DiyaInsetDivider()
                DiyaRow(
                    icon = Icons.Rounded.Replay,
                    title = "Replay Intro",
                    subtitle = "Watch the welcome intro and setup wizard again",
                    onClick = { viewModel.replayOnboarding() },
                )
            }
        }

        Column {
            DiyaSectionLabel("App Updates")
            DiyaGroupedCard {
                DiyaRow(
                    icon = Icons.Rounded.SystemUpdate,
                    title = if (hasUpdateAction) "Update Available — Tap to Open" else "Check for Updates",
                    subtitle = statusSubtitle,
                    statusTint = when (updateStatus) {
                        is UpdateStatus.Available,
                        is UpdateStatus.ReadyToInstall,
                        -> DiyaGoldDeep
                        is UpdateStatus.UpToDate -> DiyaSuccess
                        is UpdateStatus.Error -> DiyaError
                        else -> null
                    },
                    active = hasUpdateAction,
                    onClick = {
                        if (hasUpdateAction) {
                            viewModel.openUpdateDialog()
                        } else {
                            viewModel.checkForAppUpdate(manual = true)
                        }
                    },
                    modifier = Modifier.testTag("settings_check_update_row"),
                )
                DiyaInsetDivider()
                DiyaToggleRow(
                    icon = Icons.Rounded.Download,
                    title = "Auto Update Popup",
                    subtitle = "Show an in-app popup automatically when a new update is published",
                    checked = config.autoCheckUpdates,
                    onCheckedChange = { viewModel.saveUpdateSettings(autoCheckUpdates = it) },
                )
                DiyaInsetDivider()
                DiyaRow(
                    icon = Icons.Rounded.CloudUpload,
                    title = "Advanced Update Setup (Optional)",
                    subtitle = if (config.updateSourceInput.isNotBlank()) {
                        "Auto source: ${config.updateSourceInput}"
                    } else {
                        "Active source: ${DiyaAppUpdater.DEFAULT_GITHUB_REPO}"
                    },
                    showChevron = false,
                    trailing = {
                        Icon(
                            imageVector = if (showUpdateSourceConfig) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (showUpdateSourceConfig) "Collapse update setup" else "Expand update setup",
                            tint = DiyaTextTertiary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    onClick = { showUpdateSourceConfig = !showUpdateSourceConfig },
                    modifier = Modifier.testTag("settings_update_source_toggle"),
                )
                AnimatedVisibility(
                    visible = showUpdateSourceConfig,
                    enter = expandVertically(tween(DiyaTokens.MotionDurationMs)) + fadeIn(tween(DiyaTokens.MotionDurationMs)),
                    exit = shrinkVertically(tween(DiyaTokens.MotionDurationMs)) + fadeOut(tween(DiyaTokens.MotionDurationMs)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DiyaTextField(
                            value = directApkInput,
                            onValueChange = { directApkInput = it },
                            label = "Direct APK Link (https://...apk)",
                            placeholder = "https://example.com/app-debug.apk",
                            trailingIcon = {
                                IconButton(onClick = { clipboard.getText()?.text?.let { directApkInput = it.trim() } }) {
                                    Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste link", tint = DiyaTextSecondary)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_direct_apk_input"),
                        )
                        DiyaPrimaryButton(
                            text = "Direct Download & Install",
                            icon = Icons.Rounded.Download,
                            enabled = directApkInput.isNotBlank(),
                            onClick = { viewModel.installFromDirectUpdateLink(directApkInput) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_direct_apk_install_btn"),
                        )
                        DiyaInsetDivider(insetStart = false)
                        DiyaTextField(
                            value = sourceInput,
                            onValueChange = { sourceInput = it },
                            label = "Auto-Update Source (GitHub user/repo or JSON URL)",
                            placeholder = "owner/repo or https://.../update.json",
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_update_source_input"),
                        )
                        DiyaSecondaryButton(
                            text = "Save Source & Check",
                            onClick = {
                                viewModel.saveUpdateSettings(updateSourceInput = sourceInput)
                                viewModel.checkForAppUpdate(manual = true)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_save_update_source_btn"),
                        )
                        if (isReleaseOwner) {
                            DiyaInsetDivider(insetStart = false)
                            Text(
                                text = "Admin: Push Update to All Installed Apps",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = DiyaGoldDeep,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                DiyaTextField(
                                    value = pushVersionCode,
                                    onValueChange = { pushVersionCode = it.filter(Char::isDigit) },
                                    label = "Build #",
                                    modifier = Modifier.weight(0.42f),
                                )
                                DiyaTextField(
                                    value = pushVersionName,
                                    onValueChange = { pushVersionName = it },
                                    label = "Version Name",
                                    modifier = Modifier.weight(0.58f),
                                )
                            }
                            DiyaTextField(
                                value = pushChangelog,
                                onValueChange = { pushChangelog = it },
                                label = "Changelog",
                                modifier = Modifier.fillMaxWidth(),
                            )
                            DiyaSecondaryButton(
                                text = "Push Update to Cloud",
                                icon = Icons.Rounded.CloudUpload,
                                enabled = directApkInput.isNotBlank() && pushVersionCode.toIntOrNull() != null,
                                onClick = {
                                    viewModel.publishAppUpdateToCloud(
                                        versionCode = pushVersionCode.toIntOrNull() ?: (BuildConfig.VERSION_CODE + 1),
                                        versionName = pushVersionName,
                                        apkUrl = directApkInput,
                                        changelog = pushChangelog,
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

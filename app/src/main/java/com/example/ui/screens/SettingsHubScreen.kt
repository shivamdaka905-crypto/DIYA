package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Assistant
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MarkChatRead
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.automation.DiyaAccessibilityService
import com.example.automation.DiyaNotificationListener
import com.example.data.AiProviderPreset
import com.example.data.CustomServerFormat
import com.example.data.OrbStyle
import com.example.data.OrbTheme
import com.example.data.PersonaMode
import com.example.data.TtsEngineMode
import com.example.ui.DiyaViewModel
import com.example.ui.auth.AuthScreen
import com.example.R
import com.example.ui.components.DiyaChip
import com.example.ui.components.DiyaEmptyState
import com.example.ui.components.DiyaGroupedCard
import com.example.ui.components.DiyaHeroBannerCard
import com.example.ui.components.DiyaInsetDivider
import com.example.ui.components.DiyaLuxuryBackdrop
import com.example.ui.components.DiyaPearlAvatar
import com.example.ui.components.DiyaPrimaryButton
import com.example.ui.components.DiyaRow
import com.example.ui.components.DiyaScreenTitleBlock
import com.example.ui.components.DiyaSecondaryButton
import com.example.ui.components.DiyaSectionLabel
import com.example.ui.components.DiyaSheetHeader
import com.example.ui.components.DiyaStatusBanner
import com.example.ui.components.DiyaTextField
import com.example.ui.components.DiyaToggleRow
import com.example.ui.components.OrbVisualizer
import com.example.ui.theme.DiyaBackground
import com.example.ui.theme.DiyaBorder
import com.example.ui.theme.DiyaError
import com.example.ui.theme.DiyaGold
import com.example.ui.theme.DiyaGoldBorder
import com.example.ui.theme.DiyaGoldBright
import com.example.ui.theme.DiyaGoldDeep
import com.example.ui.theme.DiyaGoldTint
import com.example.ui.theme.DiyaObsidian
import com.example.ui.theme.DiyaScrim
import com.example.ui.theme.DiyaSuccess
import com.example.ui.theme.DiyaSurface
import com.example.ui.theme.DiyaSurfaceRaised
import com.example.ui.theme.DiyaTextPrimary
import com.example.ui.theme.DiyaTextSecondary
import com.example.ui.theme.DiyaTextTertiary
import com.example.ui.theme.DiyaTokens
import com.example.voice.DiyaAssistantHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsHubScreen(
    viewModel: DiyaViewModel,
    openApiDialogInitially: Boolean = false,
    onConsumedInitialApiDialog: () -> Unit = {},
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val config by viewModel.config.collectAsState()
    val signedInUid by viewModel.signedInUserId.collectAsState()
    val testResult by viewModel.serverTestState.collectAsState()
    val isTesting by viewModel.isTestingServer.collectAsState()
    val voices by viewModel.voiceCatalog.collectAsState()
    val activePreviewId by viewModel.engineHub.activePreviewId.collectAsState()
    val nativeStatuses by viewModel.nativeStatuses.collectAsState()
    val diagnosticReport by viewModel.diagnosticReport.collectAsState()
    val statusBanner by viewModel.statusBanner.collectAsState()

    val accessibilityReady by DiyaAccessibilityService.isConnected.collectAsState()
    val notifReady by DiyaNotificationListener.isConnected.collectAsState()
    val recentNotifs by DiyaNotificationListener.notifications.collectAsState()

    var showApiKeySheet by rememberSaveable { mutableStateOf(openApiDialogInitially) }
    var showPersonaSheet by remember { mutableStateOf(false) }
    var showPersonalitySheet by rememberSaveable { mutableStateOf(false) }
    var showOrbSheet by remember { mutableStateOf(false) }
    var showNotifsSheet by remember { mutableStateOf(false) }
    var showGoogleSyncDialog by remember { mutableStateOf(false) }
    var showAdvancedDiagnostics by remember { mutableStateOf(false) }
    var showUpdateSourceConfig by remember { mutableStateOf(false) }
    val updateStatus by viewModel.updateStatus.collectAsState()

    if (openApiDialogInitially && showApiKeySheet) {
        onConsumedInitialApiDialog()
    }

    var hasContacts by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var hasCallPhone by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var hasAnswerCalls by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var hasPhoneState by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var hasCallLog by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED,
        )
    }

    fun refreshCallPermissions() {
        hasContacts = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        hasCallPhone = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        hasAnswerCalls = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED
        hasPhoneState = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        hasCallLog = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED
    }

    val callPermsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refreshCallPermissions()
        if (hasContacts || hasCallPhone || hasAnswerCalls) {
            viewModel.clearStaleCallPermissionNote()
        }
    }
    val provider = AiProviderPreset.safeFrom(config.aiProvider)

    var isDefaultAssistant by remember { mutableStateOf(DiyaAssistantHelper.isDiyaDefaultAssistant(context)) }
    var isBatteryUnrestricted by remember { mutableStateOf(DiyaAssistantHelper.isIgnoringBatteryOptimizations(context)) }

    val assistantRoleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val nowDefault = DiyaAssistantHelper.isDiyaDefaultAssistant(context)
        isDefaultAssistant = nowDefault
        if (!nowDefault) {
            // Many OEMs (MIUI, ColorOS, OneUI, Vivo) silently cancel ROLE_ASSISTANT intent — open system Digital Assistant picker directly!
            DiyaAssistantHelper.openAssistantSystemSettings(context)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isDefaultAssistant = DiyaAssistantHelper.isDiyaDefaultAssistant(context)
                isBatteryUnrestricted = DiyaAssistantHelper.isIgnoringBatteryOptimizations(context)
                refreshCallPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DiyaLuxuryBackdrop(imageAlpha = 0.55f) {
        LazyColumn(
            contentPadding = PaddingValues(
                start = DiyaTokens.ScreenPadding,
                end = DiyaTokens.ScreenPadding,
                top = 16.dp,
                bottom = 40.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(DiyaTokens.SectionGap),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    DiyaScreenTitleBlock(
                        title = "Settings",
                        subtitle = "${config.assistantName} ko apni pasand aur API key ke hisaab se set karo",
                        trailing = {
                            Surface(
                                shape = RoundedCornerShape(DiyaTokens.PillRadius),
                                color = DiyaObsidian,
                                border = BorderStroke(1.dp, DiyaGoldBright),
                            ) {
                                Text(
                                    text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DiyaGoldBright,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        },
                    )
                    DiyaHeroBannerCard(
                        imageRes = R.drawable.img_diya_hero_gold_1797741776172,
                        eyebrow = "Luxury Edition",
                        title = "${config.assistantName} Control",
                        subtitle = "Voice • Personality • Automation • Cloud",
                        trailing = { DiyaPearlAvatar(size = 48.dp) },
                    )
                    if (statusBanner != null) {
                        DiyaStatusBanner(
                            text = statusBanner!!,
                            onClick = { viewModel.clearBanner() },
                        )
                    }
                }
            }

            // 1. DIMAAG AUR API KEYS
            item {
                Column {
                    DiyaSectionLabel("Dimaag aur API Keys")
                    val keyStatus = when (provider) {
                        AiProviderPreset.GEMINI_DIRECT -> if (config.geminiApiKey.isNotBlank()) {
                            "Gemini Direct Key saved (••••${config.geminiApiKey.takeLast(4)})"
                        } else {
                            "Apni free Gemini API key yahan paste karo"
                        }
                        AiProviderPreset.FIREBASE_CLOUD -> "Diya Built-in Cloud active"
                        else -> "${provider.title} • ${config.customServerModel}"
                    }
                    DiyaGroupedCard {
                        DiyaRow(
                            icon = Icons.Rounded.Key,
                            title = "API Key aur AI Server",
                            subtitle = keyStatus,
                            active = config.geminiApiKey.isNotBlank() || provider == AiProviderPreset.FIREBASE_CLOUD,
                            onClick = {
                                viewModel.clearTestResult()
                                showApiKeySheet = true
                            },
                            modifier = Modifier.testTag("settings_api_key_card"),
                        )
                    }
                }
            }

            // 2. MAIN ASSISTANT & SCREEN-OFF MODE
            item {
                Column {
                    DiyaSectionLabel("Main Assistant & Screen-Off Mode")
                    DiyaGroupedCard {
                        DiyaRow(
                            icon = Icons.Rounded.PowerSettingsNew,
                            title = "Main Assistant (Power Button)",
                            subtitle = if (isDefaultAssistant) {
                                "Active — Power Button / side hold se Diya khulegi"
                            } else {
                                "Set karo — Gemini ki jagah Diya ko main assistant chuno"
                            },
                            statusTint = if (isDefaultAssistant) DiyaSuccess else null,
                            active = isDefaultAssistant,
                            onClick = {
                                if (isDefaultAssistant) {
                                    DiyaAssistantHelper.openAssistantSystemSettings(context)
                                } else {
                                    val pickerIntent = DiyaAssistantHelper.buildDefaultAssistantPickerIntent(context)
                                    runCatching { assistantRoleLauncher.launch(pickerIntent) }
                                        .onFailure { DiyaAssistantHelper.openAssistantSystemSettings(context) }
                                }
                            },
                            modifier = Modifier.testTag("settings_default_assistant_card"),
                        )
                        DiyaInsetDivider()
                        DiyaRow(
                            icon = Icons.Rounded.Assistant,
                            title = "Screen-Off Battery Unrestricted",
                            subtitle = if (isBatteryUnrestricted) {
                                "Unrestricted — Mobile band hone par bhi Diya chalu rahegi"
                            } else {
                                "Tap karke Unrestricted karo taaki screen off par band na ho"
                            },
                            statusTint = if (isBatteryUnrestricted) DiyaSuccess else null,
                            active = isBatteryUnrestricted,
                            onClick = { DiyaAssistantHelper.openBatteryOptimizationSettings(context) },
                            modifier = Modifier.testTag("settings_battery_unrestricted_card"),
                        )
                    }
                }
            }

            // 2B. ASSISTANT AUR LOOK
            item {
                Column {
                    DiyaSectionLabel("Assistant aur Look")
                    val activePersona = PersonaMode.safeFrom(config.personaMode)
                    DiyaGroupedCard {
                        DiyaRow(
                            icon = Icons.Rounded.RecordVoiceOver,
                            title = "${config.assistantName}, Naam aur Awaaz",
                            subtitle = "Bhasha: ${config.preferredLanguage} • Voice: ${config.personaVoice.substringAfter("_")}",
                            onClick = { showPersonaSheet = true },
                            modifier = Modifier.testTag("settings_voice_card"),
                        )
                        DiyaInsetDivider()
                        DiyaRow(
                            icon = Icons.Rounded.Psychology,
                            title = "Personality",
                            subtitle = "${activePersona.label} • ${activePersona.description}",
                            active = activePersona != PersonaMode.BALANCED,
                            onClick = { showPersonalitySheet = true },
                            modifier = Modifier.testTag("settings_personality_card"),
                        )
                        DiyaInsetDivider()
                        DiyaRow(
                            icon = Icons.Rounded.Palette,
                            title = "Orb ka Look aur Rang",
                            subtitle = "${OrbStyle.safeFrom(config.orbStyle).title} • ${OrbTheme.safeFrom(config.orbTheme).title}",
                            onClick = { showOrbSheet = true },
                            modifier = Modifier.testTag("settings_orb_card"),
                        )
                    }
                }
            }

            // 3. WHATSAPP AUR PHONE AUTOMATION
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column {
                        DiyaSectionLabel("WhatsApp aur Phone Automation")
                        DiyaGroupedCard {
                            DiyaToggleRow(
                                icon = Icons.Rounded.MarkChatRead,
                                title = "WhatsApp Auto-Reply",
                                subtitle = "Busy hone par WhatsApp notifications ka khud jawab de",
                                checked = config.whatsappAutoReplyEnabled,
                                onCheckedChange = { viewModel.saveAutomationToggles(whatsappAutoReplyEnabled = it) },
                            )
                            DiyaInsetDivider()
                            DiyaToggleRow(
                                icon = Icons.Rounded.DirectionsCar,
                                title = "Driving Mode",
                                subtitle = "Drive karte waqt incoming WhatsApp par auto reply bhejo",
                                checked = config.drivingModeEnabled,
                                onCheckedChange = { viewModel.saveAutomationToggles(drivingModeEnabled = it) },
                            )
                            DiyaInsetDivider()
                            DiyaToggleRow(
                                icon = Icons.Rounded.GraphicEq,
                                title = "Auto-Listen Hands-Free",
                                subtitle = "Home kholte hi bina tap kare lagataar sunti rahe",
                                checked = config.autoListenEnabled,
                                onCheckedChange = { viewModel.saveAutoListenEnabled(it) },
                            )
                            DiyaInsetDivider()
                            DiyaToggleRow(
                                icon = Icons.Rounded.RecordVoiceOver,
                                title = "Maya Instant Live Voice (<0.5s)",
                                subtitle = "Real-time full-duplex awaaz (Gemini Direct key par ultra-fast)",
                                checked = config.mayaFullDuplexLive,
                                onCheckedChange = { viewModel.saveMayaFullDuplexLive(it) },
                            )
                            DiyaInsetDivider()
                            DiyaToggleRow(
                                icon = Icons.Rounded.NotificationsActive,
                                title = "Incoming Messages Padho (Screen Off)",
                                subtitle = "Sirf phone band hone par WhatsApp & IMO ke messages sunayegi (Instagram/baaki silent)",
                                checked = config.autoReadNotifications,
                                onCheckedChange = { enabled ->
                                    viewModel.saveAutomationToggles(autoReadNotifications = enabled)
                                    if (enabled && !notifReady) {
                                        runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                                    }
                                },
                            )
                            DiyaInsetDivider()
                            DiyaToggleRow(
                                icon = Icons.Rounded.GraphicEq,
                                title = "Screen-Off Always-Ready Voice",
                                subtitle = "'Hey Diya' se jaagegi, 'tum abhi jao / band ho jao' se standby hogi",
                                checked = config.wakeWordEnabled,
                                onCheckedChange = { viewModel.saveAutomationToggles(wakeWordEnabled = it) },
                            )
                        }
                    }

                    DiyaGroupedCard {
                        DiyaRow(
                            icon = Icons.Rounded.TouchApp,
                            title = "Accessibility Service (Full Phone Control)",
                            subtitle = if (accessibilityReady) "Chalu hai — Screenshot, ChatGPT, WhatsApp & Phone Chalao ready" else "Tap karke Accessibility ON karein",
                            statusTint = if (accessibilityReady) DiyaSuccess else DiyaError,
                            onClick = {
                                runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                            },
                        )
                        DiyaInsetDivider()
                        DiyaRow(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "Notifications (${recentNotifs.size} active)",
                            subtitle = if (notifReady) "Reader connected — recent messages dekhein" else "Tap karke Notification Reader allow karein",
                            statusTint = if (notifReady) DiyaSuccess else null,
                            onClick = {
                                if (notifReady) showNotifsSheet = true
                                else runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                            },
                        )
                        DiyaInsetDivider()
                        DiyaRow(
                            icon = Icons.Rounded.Contacts,
                            title = "Contacts Permission",
                            subtitle = if (hasContacts) "Allow hai — naam bol kar call aur WhatsApp message ready" else "Allow nahi hai — Tap karke Allow karein",
                            statusTint = if (hasContacts) DiyaSuccess else DiyaError,
                            onClick = { callPermsLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS)) },
                        )
                        DiyaInsetDivider()
                        DiyaRow(
                            icon = Icons.Rounded.Call,
                            title = "Direct Call (Dial) Permission",
                            subtitle = if (hasCallPhone) "Allow hai — seedha phone call lagegi" else "Allow nahi hai — Tap karke Allow karein",
                            statusTint = if (hasCallPhone) DiyaSuccess else DiyaError,
                            onClick = { callPermsLauncher.launch(arrayOf(Manifest.permission.CALL_PHONE)) },
                        )
                        DiyaInsetDivider()
                        DiyaRow(
                            icon = Icons.Rounded.PhoneInTalk,
                            title = "Answer / Cut / Auto-Answer Permission",
                            subtitle = if (hasAnswerCalls && hasPhoneState && hasCallLog) {
                                "Sab allow hai — call uthana, kaatna & caller naam ready"
                            } else {
                                "Allow nahi hai — Tap karke sab Call permissions Allow karein"
                            },
                            statusTint = if (hasAnswerCalls && hasPhoneState && hasCallLog) DiyaSuccess else DiyaError,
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
                                callPermsLauncher.launch(req)
                            },
                        )
                        DiyaInsetDivider()
                        DiyaRow(
                            icon = Icons.Rounded.BatteryChargingFull,
                            title = "App Info / Restricted Settings",
                            subtitle = "Agar Android popup na dikhe ya Accessibility block ho toh yahan se Allow karein",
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

                    // 3A-2. CALL CONTROL & AUTO-ANSWER
                    var greetingDraft by remember(config.autoAnswerGreeting) {
                        mutableStateOf(config.autoAnswerGreeting)
                    }
                    DiyaSectionLabel("Call Control & Auto-Answer")
                    DiyaGroupedCard {
                        if (!hasContacts || !hasCallPhone || !hasAnswerCalls || !hasPhoneState || !hasCallLog) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                DiyaPrimaryButton(
                                    text = "Sab Call & Contacts Allow Karein",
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
                                        callPermsLauncher.launch(req)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_allow_all_calls_btn"),
                                )
                            }
                            DiyaInsetDivider(insetStart = false)
                        }
                        DiyaToggleRow(
                            icon = Icons.Rounded.PhoneInTalk,
                            title = "Incoming Call Bol Kar Batao",
                            subtitle = "Call aane par caller ka naam bol kar pooche 'uthau ya kaat doon?'",
                            checked = config.announceIncomingCalls,
                            onCheckedChange = {
                                viewModel.saveCallControlSettings(announceIncomingCalls = it)
                            },
                        )
                        DiyaInsetDivider()
                        DiyaToggleRow(
                            icon = Icons.Rounded.Call,
                            title = "Khud Call Uthao (Auto-Answer)",
                            subtitle = "Delay ke baad call khud utha kar speaker ON aur greeting bolegi",
                            checked = config.autoAnswerCallsEnabled,
                            onCheckedChange = {
                                viewModel.saveCallControlSettings(autoAnswerCallsEnabled = it)
                            },
                        )
                        DiyaInsetDivider()
                        DiyaToggleRow(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "Auto-Answer AI Baat-Cheet",
                            subtitle = "Greeting ke baad caller ki baat sun kar Diya reply bolegi",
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
                                text = "Auto-Answer Delay: ${config.autoAnswerDelaySec} second",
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
                                text = "Greeting Save Karein",
                                onClick = { viewModel.saveCallControlSettings(autoAnswerGreeting = greetingDraft) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = "Note: Non-rooted Android direct call audio line me AI awaaz bhejne ki permission nahi deta — isliye Diya speakerphone ON karke greeting aur baat-cheet karti hai.",
                                style = MaterialTheme.typography.bodySmall,
                                color = DiyaTextTertiary,
                            )
                        }
                    }
                }
            }

            // 3B. DAILY WAKE-UP & CUSTOM ANALYSIS
            item {
                var wakeEnabled by remember(config.wakeupEnabled) { mutableStateOf(config.wakeupEnabled) }
                var wakeHour by remember(config.wakeupHour) { mutableStateOf(config.wakeupHour) }
                var wakeMinute by remember(config.wakeupMinute) { mutableStateOf(config.wakeupMinute) }
                var wakePrompt by remember(config.wakeupCustomPrompt) { mutableStateOf(config.wakeupCustomPrompt) }

                Column {
                    DiyaSectionLabel("Daily Wake-Up & Custom Analysis")
                    DiyaGroupedCard {
                        DiyaToggleRow(
                            icon = Icons.Rounded.Alarm,
                            title = "Daily Wake-Up (%02d:%02d)".format(wakeHour, wakeMinute),
                            subtitle = "Roz fixed time par utha kar tumhara custom prompt analyze kare",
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
                                label = "Custom Prompt (Subah analyze karne ke liye)",
                                singleLine = false,
                                minLines = 3,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                DiyaSecondaryButton(
                                    text = "Abhi Analyze Karein",
                                    onClick = { viewModel.runWakeupBriefingAndSpeak() },
                                    modifier = Modifier.weight(1f),
                                )
                                DiyaPrimaryButton(
                                    text = "Save %02d:%02d".format(wakeHour, wakeMinute),
                                    onClick = { viewModel.saveWakeupRoutine(wakeEnabled, wakeHour, wakeMinute, wakePrompt) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            // 4. ACCOUNT AUR INTRO
            item {
                Column {
                    DiyaSectionLabel("Account aur Intro")
                    DiyaGroupedCard {
                        DiyaRow(
                            icon = if (signedInUid != null) Icons.Rounded.CloudDone else Icons.Rounded.CloudQueue,
                            title = if (signedInUid != null) "Google Cloud Sync Active" else "Google Cloud Backup (Optional)",
                            subtitle = if (signedInUid != null) "Tap to disconnect Google account" else "Yaadein & reminders cloud par sync karne ke liye sign in karein",
                            statusTint = if (signedInUid != null) DiyaSuccess else null,
                            onClick = {
                                if (signedInUid != null) viewModel.signOutCloudSync() else showGoogleSyncDialog = true
                            },
                        )
                        DiyaInsetDivider()
                        DiyaRow(
                            icon = Icons.Rounded.Replay,
                            title = "Intro Entry Dubara Dekho",
                            subtitle = "Cinematic welcome aur API setup wizard dobara chalao",
                            onClick = { viewModel.replayOnboarding() },
                        )
                    }
                }
            }

            // 4B. IN-APP UPDATE SYSTEM
            item {
                var sourceInput by remember(config.updateSourceInput) { mutableStateOf(config.updateSourceInput) }
                var directApkInput by remember { mutableStateOf("") }
                var pushVersionCode by remember { mutableStateOf((BuildConfig.VERSION_CODE + 1).toString()) }
                var pushVersionName by remember { mutableStateOf(BuildConfig.VERSION_NAME) }
                var pushChangelog by remember { mutableStateOf("Bug fixes aur performance upgrades") }

                val currentUserEmail = remember(signedInUid) { Firebase.auth.currentUser?.email.orEmpty() }
                val isReleaseOwner = currentUserEmail.equals("shivamdaka905@gmail.com", ignoreCase = true)

                val statusSubtitle = when (val st = updateStatus) {
                    is com.example.update.UpdateStatus.Checking -> "Update check ho raha hai…"
                    is com.example.update.UpdateStatus.Available -> "Naya update ready: v${st.info.versionName} (${st.info.versionCode})"
                    is com.example.update.UpdateStatus.Downloading -> "Downloading v${st.info.versionName} • ${if (st.progress >= 0f) "${(st.progress * 100).toInt()}%" else "…"}"
                    is com.example.update.UpdateStatus.ReadyToInstall -> "Downloaded v${st.info.versionName} — tap to install!"
                    is com.example.update.UpdateStatus.NeedsInstallPermission -> "Install permission ON karke update complete karo"
                    is com.example.update.UpdateStatus.UpToDate -> "Latest version installed (v${BuildConfig.VERSION_NAME})"
                    is com.example.update.UpdateStatus.Error -> st.message
                    com.example.update.UpdateStatus.Idle -> "Installed: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"
                }
                val hasUpdateAction = updateStatus is com.example.update.UpdateStatus.Available ||
                    updateStatus is com.example.update.UpdateStatus.Downloading ||
                    updateStatus is com.example.update.UpdateStatus.ReadyToInstall ||
                    updateStatus is com.example.update.UpdateStatus.NeedsInstallPermission

                Column {
                    DiyaSectionLabel("App Update System")
                    DiyaGroupedCard {
                        DiyaRow(
                            icon = Icons.Rounded.SystemUpdate,
                            title = if (hasUpdateAction) "Naya Update Available — Tap Karo" else "Update Check Karo",
                            subtitle = statusSubtitle,
                            statusTint = when (updateStatus) {
                                is com.example.update.UpdateStatus.Available,
                                is com.example.update.UpdateStatus.ReadyToInstall,
                                -> DiyaGoldDeep
                                is com.example.update.UpdateStatus.UpToDate -> DiyaSuccess
                                is com.example.update.UpdateStatus.Error -> DiyaError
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
                            subtitle = "Naya update publish hote hi app ke andar khud popup khulega",
                            checked = config.autoCheckUpdates,
                            onCheckedChange = { viewModel.saveUpdateSettings(autoCheckUpdates = it) },
                        )
                        DiyaInsetDivider()
                        DiyaRow(
                            icon = Icons.Rounded.CloudUpload,
                            title = "Advanced Update Setup (Optional)",
                            subtitle = if (config.updateSourceInput.isNotBlank()) {
                                "Auto Source: ${config.updateSourceInput}"
                            } else {
                                "Active Auto Source: ${com.example.update.DiyaAppUpdater.DEFAULT_GITHUB_REPO}"
                            },
                            showChevron = false,
                            trailing = {
                                Icon(
                                    imageVector = if (showUpdateSourceConfig) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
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
                                    label = "Direct APK Link (tmpfiles.org / https://...apk)",
                                    placeholder = "https://tmpfiles.org/.../app-debug.apk",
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
                                    label = "Auto-Update Source (GitHub user/repo ya JSON URL)",
                                    placeholder = "shivam/diya-app  ya  https://.../update.json",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_update_source_input"),
                                )
                                DiyaSecondaryButton(
                                    text = "Source Save & Check Karo",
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
                                        label = "Kya naya hai (Changelog)",
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    DiyaSecondaryButton(
                                        text = "Cloud par Push Karo",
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

            // 5. ADVANCED VOICE ENGINE DIAGNOSTICS
            item {
                DiyaGroupedCard {
                    DiyaRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Advanced Voice Engine Diagnostics",
                        showChevron = false,
                        trailing = {
                            Icon(
                                imageVector = if (showAdvancedDiagnostics) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = DiyaTextTertiary,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = { showAdvancedDiagnostics = !showAdvancedDiagnostics },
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
                                    modifier = Modifier.fillMaxWidth(),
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

    // 1. API KEY & CUSTOM SERVER SHEET
    if (showApiKeySheet) {
        ModalBottomSheet(
            onDismissRequest = { showApiKeySheet = false },
            containerColor = DiyaSurface,
            scrimColor = DiyaScrim,
            shape = RoundedCornerShape(topStart = DiyaTokens.SheetRadius, topEnd = DiyaTokens.SheetRadius),
        ) {
            var selectedProvider by remember { mutableStateOf(AiProviderPreset.safeFrom(config.aiProvider)) }
            var geminiKeyInput by remember { mutableStateOf(config.geminiApiKey) }
            var serverUrlInput by remember { mutableStateOf(config.customServerUrl.ifBlank { selectedProvider.defaultUrl }) }
            var serverPathInput by remember { mutableStateOf(config.customServerPath.ifBlank { selectedProvider.defaultPath }) }
            var serverModelInput by remember { mutableStateOf(config.customServerModel.ifBlank { selectedProvider.defaultModel }) }
            var serverKeyInput by remember { mutableStateOf(config.customServerApiKey) }
            var serverFormat by remember { mutableStateOf(CustomServerFormat.safeFrom(config.customServerFormat)) }
            var showPlain by remember { mutableStateOf(false) }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = DiyaTokens.ScreenPadding, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                DiyaSheetHeader(
                    title = "Dimaag aur API Keys",
                    subtitle = "Apni Gemini API key seedha paste karo, ya OpenRouter / Groq / Custom Server chuno.",
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AiProviderPreset.entries.forEach { preset ->
                        DiyaChip(
                            label = preset.title,
                            selected = selectedProvider == preset,
                            onClick = {
                                selectedProvider = preset
                                viewModel.clearTestResult()
                                if (preset.defaultUrl.isNotEmpty() && preset != AiProviderPreset.CUSTOM_SERVER) {
                                    serverUrlInput = preset.defaultUrl
                                    serverPathInput = preset.defaultPath
                                    serverModelInput = preset.defaultModel
                                }
                            },
                        )
                    }
                }

                when (selectedProvider) {
                    AiProviderPreset.GEMINI_DIRECT -> {
                        DiyaTextField(
                            value = geminiKeyInput,
                            onValueChange = {
                                geminiKeyInput = it
                                viewModel.clearTestResult()
                            },
                            label = "Gemini API Key (AIza... / AQ...)",
                            placeholder = "Apni free key paste karo",
                            visualTransformation = if (showPlain) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { clipboard.getText()?.text?.let { geminiKeyInput = it.trim() } }) {
                                    Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste", tint = DiyaTextSecondary)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_gemini_key_input"),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            DiyaSecondaryButton(
                                text = "Free Key",
                                icon = Icons.Rounded.OpenInNew,
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            DiyaPrimaryButton(
                                text = "Test Key",
                                enabled = geminiKeyInput.isNotBlank(),
                                loading = isTesting,
                                onClick = {
                                    viewModel.saveGeminiApiKey(geminiKeyInput)
                                    viewModel.testGeminiApiKey(geminiKeyInput)
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        TextButton(onClick = { showPlain = !showPlain }) {
                            Text(
                                text = if (showPlain) "Key Chhupao" else "Key Dikhao",
                                color = DiyaTextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

                    AiProviderPreset.FIREBASE_CLOUD -> {
                        Surface(
                            shape = RoundedCornerShape(DiyaTokens.ChipRadius),
                            color = DiyaSurfaceRaised,
                            border = BorderStroke(1.dp, DiyaBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Diya Built-in Cloud mode bina kisi personal API key ke chalta hai.",
                                style = MaterialTheme.typography.bodySmall,
                                color = DiyaTextSecondary,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }

                    else -> {
                        DiyaTextField(
                            value = serverUrlInput,
                            onValueChange = { serverUrlInput = it },
                            label = "Base URL",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            DiyaTextField(
                                value = serverPathInput,
                                onValueChange = { serverPathInput = it },
                                label = "Path",
                                modifier = Modifier.weight(1f),
                            )
                            DiyaTextField(
                                value = serverModelInput,
                                onValueChange = { serverModelInput = it },
                                label = "Model ID",
                                modifier = Modifier.weight(1f),
                            )
                        }
                        DiyaTextField(
                            value = serverKeyInput,
                            onValueChange = { serverKeyInput = it },
                            label = "API Key / Bearer Token",
                            visualTransformation = if (showPlain) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { clipboard.getText()?.text?.let { serverKeyInput = it.trim() } }) {
                                    Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste", tint = DiyaTextSecondary)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            DiyaChip(
                                label = "OpenAI Format",
                                selected = serverFormat == CustomServerFormat.OPENAI,
                                onClick = { serverFormat = CustomServerFormat.OPENAI },
                            )
                            DiyaChip(
                                label = "Generic JSON",
                                selected = serverFormat == CustomServerFormat.GENERIC,
                                onClick = { serverFormat = CustomServerFormat.GENERIC },
                            )
                            Spacer(Modifier.weight(1f))
                            DiyaSecondaryButton(
                                text = if (isTesting) "Testing..." else "Test",
                                enabled = serverUrlInput.isNotBlank() && !isTesting,
                                onClick = { viewModel.testCustomServer(serverUrlInput, serverPathInput, serverKeyInput, serverModelInput, serverFormat) },
                            )
                        }
                    }
                }

                testResult?.let { res ->
                    DiyaStatusBanner(text = res.message, isError = !res.success)
                }

                DiyaPrimaryButton(
                    text = "Save Karein",
                    onClick = {
                        viewModel.saveProviderConfig(
                            provider = selectedProvider,
                            geminiKey = geminiKeyInput,
                            serverUrl = serverUrlInput,
                            serverPath = serverPathInput,
                            serverModel = serverModelInput,
                            serverKey = serverKeyInput,
                            serverFormat = serverFormat,
                        )
                        showApiKeySheet = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_save_provider_button"),
                )
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // 2. DIYA IDENTITY, LANGUAGES & ALL 42 VOICES SHEET
    if (showPersonaSheet) {
        ModalBottomSheet(
            onDismissRequest = {
                viewModel.engineHub.stopVoiceSample()
                showPersonaSheet = false
            },
            containerColor = DiyaSurface,
            scrimColor = DiyaScrim,
            shape = RoundedCornerShape(topStart = DiyaTokens.SheetRadius, topEnd = DiyaTokens.SheetRadius),
        ) {
            var assistantName by remember { mutableStateOf(config.assistantName) }
            var userName by remember { mutableStateOf(config.userDisplayName) }
            var favSong by remember { mutableStateOf(config.favouriteSong) }
            var voiceFilter by remember { mutableStateOf("All") }
            var voiceSearch by remember { mutableStateOf("") }
            val filteredVoices = remember(voices, voiceFilter, voiceSearch) {
                voices.filter { v ->
                    val matchesPersona = voiceFilter == "All" || v.persona.equals(voiceFilter, ignoreCase = true)
                    val q = voiceSearch.trim()
                    val matchesQuery = q.isEmpty() ||
                        v.voiceName.contains(q, ignoreCase = true) ||
                        v.persona.contains(q, ignoreCase = true)
                    matchesPersona && matchesQuery
                }
            }
            val mayaCount = remember(voices) { voices.count { it.persona.equals("Maya", ignoreCase = true) } }
            val fridayCount = remember(voices) { voices.count { it.persona.equals("Friday", ignoreCase = true) } }
            val venomCount = remember(voices) { voices.count { it.persona.equals("Venom", ignoreCase = true) } }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DiyaTokens.ScreenPadding)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DiyaSheetHeader(
                    title = "Assistant & Awaaz (${voices.size})",
                    subtitle = "Abhi chuni hui: ${config.personaVoice.replace("_", " • ")}",
                )

                // Voice Picker FIRST so all 42 voices are immediately accessible without scrolling past form fields!
                DiyaSectionLabel("Awaaz Chuno (${filteredVoices.size} / ${voices.size} available)")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        "All" to "All (${voices.size})",
                        "Maya" to "Maya ($mayaCount)",
                        "Friday" to "Friday ($fridayCount)",
                        "Venom" to "Venom ($venomCount)",
                    ).forEach { (key, label) ->
                        DiyaChip(
                            label = label,
                            selected = voiceFilter == key,
                            onClick = { voiceFilter = key },
                            modifier = Modifier.testTag("voice_filter_${key.lowercase()}"),
                        )
                    }
                }
                DiyaTextField(
                    value = voiceSearch,
                    onValueChange = { voiceSearch = it },
                    label = "Awaaz search karo (e.g. Sulafat, Kore, Charon, Aoede)",
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_search_input"),
                )
                DiyaGroupedCard {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(310.dp),
                    ) {
                        items(filteredVoices, key = { it.id }) { v ->
                            val selected = config.personaVoice == v.id
                            val playing = activePreviewId == v.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (selected) DiyaGoldTint else DiyaSurface)
                                    .clickable { viewModel.saveIdentityAndVoice(personaVoice = v.id) }
                                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = v.voiceName,
                                        color = if (selected) DiyaGoldDeep else DiyaTextPrimary,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${v.persona} • ${v.voiceName} Neural Voice",
                                        color = DiyaTextSecondary,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (playing) viewModel.engineHub.stopVoiceSample()
                                        else viewModel.engineHub.playVoiceSample(v)
                                    },
                                ) {
                                    Icon(
                                        imageVector = if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                        contentDescription = "Preview ${v.voiceName}",
                                        tint = if (playing) DiyaGoldDeep else DiyaTextSecondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Surface(
                                    onClick = { viewModel.saveIdentityAndVoice(personaVoice = v.id) },
                                    shape = RoundedCornerShape(DiyaTokens.PillRadius),
                                    color = if (selected) DiyaGold else DiyaSurfaceRaised,
                                    border = BorderStroke(1.dp, if (selected) DiyaGoldDeep else DiyaBorder),
                                    modifier = Modifier.testTag("select_voice_${v.id}"),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    ) {
                                        if (selected) {
                                            Icon(
                                                Icons.Rounded.CheckCircle,
                                                contentDescription = "Active",
                                                tint = DiyaSurface,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                        Text(
                                            text = if (selected) "Active" else "Select",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) DiyaSurface else DiyaTextPrimary,
                                        )
                                    }
                                }
                            }
                            DiyaInsetDivider(insetStart = false)
                        }
                    }
                }

                val currentTtsMode = TtsEngineMode.safeFrom(config.ttsEngine)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TtsEngineMode.entries.forEach { mode ->
                        DiyaChip(
                            label = mode.label,
                            selected = currentTtsMode == mode,
                            onClick = { viewModel.saveAutomationToggles(ttsEngine = mode) },
                        )
                    }
                }

                DiyaSectionLabel("Bhasha (Language)", modifier = Modifier.padding(top = 4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("Auto", "Maithili", "Nepali", "English", "Hindi", "Hinglish", "Bengali", "Marathi", "Tamil", "Telugu", "Japanese", "Spanish").forEach { lang ->
                        DiyaChip(
                            label = lang,
                            selected = config.preferredLanguage.equals(lang, ignoreCase = true),
                            onClick = { viewModel.saveIdentityAndVoice(preferredLanguage = lang) },
                            modifier = Modifier.testTag("lang_chip_${lang.lowercase()}"),
                        )
                    }
                }

                DiyaSectionLabel("Identity & Naam", modifier = Modifier.padding(top = 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    DiyaTextField(
                        value = assistantName,
                        onValueChange = { assistantName = it },
                        label = "Assistant Naam",
                        modifier = Modifier.weight(1f),
                    )
                    DiyaTextField(
                        value = userName,
                        onValueChange = { userName = it },
                        label = "Tumhara Naam",
                        modifier = Modifier.weight(1f),
                    )
                }
                DiyaTextField(
                    value = favSong,
                    onValueChange = { favSong = it },
                    label = "Favourite Gaana",
                    modifier = Modifier.fillMaxWidth(),
                )
                DiyaPrimaryButton(
                    text = "Naam aur Gaana Save Karein",
                    onClick = {
                        viewModel.saveIdentityAndVoice(
                            assistantName = assistantName,
                            userDisplayName = userName,
                            favouriteSong = favSong,
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    // 3. 14 PERSONALITY MODES PICKER SHEET
    if (showPersonalitySheet) {
        ModalBottomSheet(
            onDismissRequest = { showPersonalitySheet = false },
            containerColor = DiyaSurface,
            scrimColor = DiyaScrim,
            shape = RoundedCornerShape(topStart = DiyaTokens.SheetRadius, topEnd = DiyaTokens.SheetRadius),
        ) {
            var pendingPersona by remember(config.personaMode) {
                mutableStateOf(PersonaMode.safeFrom(config.personaMode))
            }
            var customPromptInput by remember(config.customPersonaPrompt) {
                mutableStateOf(config.customPersonaPrompt)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DiyaTokens.ScreenPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DiyaSheetHeader(
                    title = "Personality (${PersonaMode.entries.size} Modes)",
                    subtitle = "${config.assistantName} kaise baat kare — mode chuno aur Select dabao",
                )
                DiyaGroupedCard {
                    LazyColumn(
                        modifier = Modifier.height(if (pendingPersona == PersonaMode.CUSTOM) 240.dp else 330.dp),
                    ) {
                        items(PersonaMode.entries, key = { it.name }) { mode ->
                            val isSelected = pendingPersona == mode
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isSelected) DiyaGoldTint else DiyaSurface)
                                    .clickable { pendingPersona = mode }
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                    .testTag("personality_mode_${mode.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mode.label,
                                        color = if (isSelected) DiyaGold else DiyaTextPrimary,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = mode.description,
                                        color = DiyaTextSecondary,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (isSelected) {
                                    Spacer(Modifier.width(10.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = DiyaGold,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            DiyaInsetDivider(insetStart = false)
                        }
                    }
                }
                if (pendingPersona == PersonaMode.CUSTOM) {
                    DiyaTextField(
                        value = customPromptInput,
                        onValueChange = { customPromptInput = it },
                        label = "Custom Personality Prompt",
                        placeholder = "e.g., Talk like a witty sci-fi captain in Hinglish",
                        singleLine = false,
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("personality_custom_prompt_input"),
                    )
                }
                DiyaPrimaryButton(
                    text = "Select ${pendingPersona.label}",
                    onClick = {
                        viewModel.savePersonaSettings(
                            personaMode = pendingPersona.name,
                            customPersonaPrompt = customPromptInput,
                        )
                        showPersonalitySheet = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("personality_select_button"),
                )
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // 4. ORB STYLE & COLOR THEME PICKER SHEET
    if (showOrbSheet) {
        ModalBottomSheet(
            onDismissRequest = { showOrbSheet = false },
            containerColor = DiyaSurface,
            scrimColor = DiyaScrim,
            shape = RoundedCornerShape(topStart = DiyaTokens.SheetRadius, topEnd = DiyaTokens.SheetRadius),
        ) {
            val currentStyle = OrbStyle.safeFrom(config.orbStyle)
            val currentTheme = OrbTheme.safeFrom(config.orbTheme)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DiyaTokens.ScreenPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DiyaSheetHeader(title = "Orb ka Look aur Rang")
                OrbVisualizer(
                    orbStyle = currentStyle,
                    orbTheme = currentTheme,
                    isListening = false,
                    isSpeaking = true,
                    isThinking = false,
                    amplitude = 0.5f,
                    size = 132.dp,
                )
                DiyaSectionLabel("Rang (Theme)", modifier = Modifier.align(Alignment.Start))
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
                DiyaSectionLabel("Look (Style)", modifier = Modifier.align(Alignment.Start))
                DiyaGroupedCard {
                    LazyColumn(modifier = Modifier.height(210.dp)) {
                        items(OrbStyle.entries) { st ->
                            val selected = st == currentStyle
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (selected) DiyaGoldTint else DiyaSurface)
                                    .clickable { viewModel.saveIdentityAndVoice(orbStyle = st) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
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
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = DiyaGold, modifier = Modifier.size(20.dp))
                                }
                            }
                            DiyaInsetDivider(insetStart = false)
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // 5. RECENT NOTIFICATIONS DIALOG
    if (showNotifsSheet) {
        AlertDialog(
            onDismissRequest = { showNotifsSheet = false },
            containerColor = DiyaSurface,
            shape = RoundedCornerShape(DiyaTokens.SheetRadius),
            title = {
                Text("Recent Notifications", style = MaterialTheme.typography.titleLarge, color = DiyaTextPrimary)
            },
            text = {
                if (recentNotifs.isEmpty()) {
                    DiyaEmptyState(
                        title = "Koi nayi notification nahi",
                        subtitle = "Abhi koi nayi notification nahi hai.",
                        icon = Icons.Rounded.NotificationsNone,
                    )
                } else {
                    DiyaGroupedCard {
                        LazyColumn(modifier = Modifier.height(240.dp)) {
                            items(recentNotifs, key = { it.key }) { n ->
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                        text = "${n.appName} • ${n.title}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = DiyaTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = n.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DiyaTextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                DiyaInsetDivider(insetStart = false)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotifsSheet = false }) {
                    Text("Band karo", color = DiyaGold, style = MaterialTheme.typography.labelLarge)
                }
            },
        )
    }

    // 6. GOOGLE CLOUD SYNC DIALOG
    if (showGoogleSyncDialog) {
        AlertDialog(
            onDismissRequest = { showGoogleSyncDialog = false },
            containerColor = DiyaSurface,
            shape = RoundedCornerShape(DiyaTokens.SheetRadius),
            title = {
                Text("Google Cloud Sync", style = MaterialTheme.typography.titleLarge, color = DiyaTextPrimary)
            },
            text = {
                Box(modifier = Modifier.height(340.dp)) {
                    AuthScreen(
                        onAuthSuccess = {
                            showGoogleSyncDialog = false
                            Firebase.auth.currentUser?.uid?.let { uid ->
                                viewModel.onUserSignedIn(uid)
                            }
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showGoogleSyncDialog = false }) {
                    Text("Baad me", color = DiyaTextSecondary, style = MaterialTheme.typography.labelLarge)
                }
            },
        )
    }
}

package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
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
import com.example.R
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
import com.example.ui.components.OrbVisualizer
import com.example.ui.theme.DiyaBorder
import com.example.ui.theme.DiyaError
import com.example.ui.theme.DiyaGold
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
import com.example.ui.theme.DiyaTokens
import com.example.update.UpdateStatus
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
    val updateStatus by viewModel.updateStatus.collectAsState()

    val accessibilityReady by DiyaAccessibilityService.isConnected.collectAsState()
    val notifReady by DiyaNotificationListener.isConnected.collectAsState()
    val recentNotifs by DiyaNotificationListener.notifications.collectAsState()

    var activeCategoryName by rememberSaveable {
        mutableStateOf(if (openApiDialogInitially) SettingsCategory.AI_BRAIN.name else null)
    }
    val activeCategory = activeCategoryName?.let { name ->
        SettingsCategory.entries.firstOrNull { it.name == name }
    }

    var showApiKeySheet by rememberSaveable { mutableStateOf(openApiDialogInitially) }
    var showPersonaSheet by remember { mutableStateOf(false) }
    var showPersonalitySheet by rememberSaveable { mutableStateOf(false) }
    var showOrbSheet by remember { mutableStateOf(false) }
    var showNotifsSheet by remember { mutableStateOf(false) }
    var showGoogleSyncDialog by remember { mutableStateOf(false) }

    if (openApiDialogInitially && showApiKeySheet) {
        activeCategoryName = SettingsCategory.AI_BRAIN.name
        onConsumedInitialApiDialog()
    }

    BackHandler(enabled = activeCategory != null) {
        activeCategoryName = null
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

    val launchDefaultAssistantPicker = {
        if (isDefaultAssistant) {
            DiyaAssistantHelper.openAssistantSystemSettings(context)
        } else {
            val pickerIntent = DiyaAssistantHelper.buildDefaultAssistantPickerIntent(context)
            runCatching { assistantRoleLauncher.launch(pickerIntent) }
                .onFailure { DiyaAssistantHelper.openAssistantSystemSettings(context) }
        }
    }

    val aiSummary = when (provider) {
        AiProviderPreset.GEMINI_DIRECT -> if (config.geminiApiKey.isNotBlank()) "Gemini Direct Active" else "Add Gemini API key"
        AiProviderPreset.FIREBASE_CLOUD -> "Built-in Cloud Active"
        else -> "${provider.title} • ${config.customServerModel}"
    }
    val voiceSummary = "${voices.size} voices • ${PersonaMode.safeFrom(config.personaMode).label} • ${if (config.mayaFullDuplexLive) "Maya Live" else config.preferredLanguage}"
    val callPermCount = listOf(hasContacts, hasCallPhone, hasAnswerCalls, hasPhoneState, hasCallLog).count { it }
    val callsSummary = "Auto-Answer ${if (config.autoAnswerCallsEnabled) "ON" else "OFF"} • $callPermCount/5 permissions"
    val automationReadyCount = listOf(isDefaultAssistant, isBatteryUnrestricted, accessibilityReady, notifReady).count { it }
    val automationSummary = "$automationReadyCount/4 system services active • WhatsApp ${if (config.whatsappAutoReplyEnabled) "Auto" else "Manual"}"
    val routinesSummary = if (config.wakeupEnabled) {
        "Daily wake-up at %02d:%02d".format(config.wakeupHour, config.wakeupMinute)
    } else {
        "Daily briefing off • tap to configure"
    }
    val updateSummary = when (updateStatus) {
        is UpdateStatus.Available -> "Update ready: v${(updateStatus as UpdateStatus.Available).info.versionName}"
        is UpdateStatus.Downloading -> "Downloading update…"
        is UpdateStatus.ReadyToInstall -> "Ready to install update"
        is UpdateStatus.UpToDate -> "Up to date • v${BuildConfig.VERSION_NAME}"
        is UpdateStatus.Error -> "Check failed • v${BuildConfig.VERSION_NAME}"
        else -> "v${BuildConfig.VERSION_NAME} • ${if (signedInUid != null) "Cloud Synced" else "Local Mode"}"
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
            if (activeCategory == null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        DiyaScreenTitleBlock(
                            title = "Settings",
                            subtitle = "Choose a category to customize ${config.assistantName}",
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
                            subtitle = "Voice • Calls • Automation • Cloud",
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

                item {
                    Column {
                        DiyaSectionLabel("AI & Voice")
                        DiyaGroupedCard {
                            DiyaRow(
                                icon = Icons.Rounded.Key,
                                title = SettingsCategory.AI_BRAIN.title,
                                subtitle = aiSummary,
                                active = config.geminiApiKey.isNotBlank() || provider == AiProviderPreset.FIREBASE_CLOUD,
                                onClick = { activeCategoryName = SettingsCategory.AI_BRAIN.name },
                                modifier = Modifier.testTag(SettingsCategory.AI_BRAIN.testTag),
                            )
                            DiyaInsetDivider()
                            DiyaRow(
                                icon = Icons.Rounded.RecordVoiceOver,
                                title = SettingsCategory.VOICE_APPEARANCE.title,
                                subtitle = voiceSummary,
                                onClick = { activeCategoryName = SettingsCategory.VOICE_APPEARANCE.name },
                                modifier = Modifier.testTag(SettingsCategory.VOICE_APPEARANCE.testTag),
                            )
                        }
                    }
                }

                item {
                    Column {
                        DiyaSectionLabel("Phone & Automation")
                        DiyaGroupedCard {
                            DiyaRow(
                                icon = Icons.Rounded.Call,
                                title = SettingsCategory.CALLS_CONTACTS.title,
                                subtitle = callsSummary,
                                statusTint = if (callPermCount == 5) DiyaSuccess else DiyaError,
                                active = config.autoAnswerCallsEnabled,
                                onClick = { activeCategoryName = SettingsCategory.CALLS_CONTACTS.name },
                                modifier = Modifier.testTag(SettingsCategory.CALLS_CONTACTS.testTag),
                            )
                            DiyaInsetDivider()
                            DiyaRow(
                                icon = Icons.Rounded.Tune,
                                title = SettingsCategory.AUTOMATION_PERMISSIONS.title,
                                subtitle = automationSummary,
                                statusTint = if (automationReadyCount == 4) DiyaSuccess else null,
                                onClick = { activeCategoryName = SettingsCategory.AUTOMATION_PERMISSIONS.name },
                                modifier = Modifier.testTag(SettingsCategory.AUTOMATION_PERMISSIONS.testTag),
                            )
                            DiyaInsetDivider()
                            DiyaRow(
                                icon = Icons.Rounded.Alarm,
                                title = SettingsCategory.ROUTINES.title,
                                subtitle = routinesSummary,
                                active = config.wakeupEnabled,
                                onClick = { activeCategoryName = SettingsCategory.ROUTINES.name },
                                modifier = Modifier.testTag(SettingsCategory.ROUTINES.testTag),
                            )
                        }
                    }
                }

                item {
                    Column {
                        DiyaSectionLabel("Account & App")
                        DiyaGroupedCard {
                            DiyaRow(
                                icon = Icons.Rounded.SystemUpdate,
                                title = SettingsCategory.APP_UPDATES.title,
                                subtitle = updateSummary,
                                statusTint = when (updateStatus) {
                                    is UpdateStatus.Available,
                                    is UpdateStatus.ReadyToInstall,
                                    -> DiyaGoldDeep
                                    is UpdateStatus.UpToDate -> DiyaSuccess
                                    is UpdateStatus.Error -> DiyaError
                                    else -> null
                                },
                                active = updateStatus is UpdateStatus.Available || updateStatus is UpdateStatus.ReadyToInstall,
                                onClick = { activeCategoryName = SettingsCategory.APP_UPDATES.name },
                                modifier = Modifier.testTag(SettingsCategory.APP_UPDATES.testTag),
                            )
                        }
                    }
                }
            } else {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SettingsCategoryBackHeader(
                            title = activeCategory.title,
                            subtitle = activeCategory.description,
                            onBack = { activeCategoryName = null },
                        )
                        if (statusBanner != null) {
                            DiyaStatusBanner(
                                text = statusBanner!!,
                                onClick = { viewModel.clearBanner() },
                            )
                        }
                    }
                }

                item {
                    when (activeCategory) {
                        SettingsCategory.AI_BRAIN -> AiBrainSettingsPage(
                            config = config,
                            provider = provider,
                            onOpenApiSheet = {
                                viewModel.clearTestResult()
                                showApiKeySheet = true
                            },
                        )

                        SettingsCategory.VOICE_APPEARANCE -> VoiceAppearanceSettingsPage(
                            config = config,
                            viewModel = viewModel,
                            nativeStatuses = nativeStatuses,
                            diagnosticReport = diagnosticReport,
                            onOpenPersonaSheet = { showPersonaSheet = true },
                            onOpenPersonalitySheet = { showPersonalitySheet = true },
                            onOpenOrbSheet = { showOrbSheet = true },
                        )

                        SettingsCategory.CALLS_CONTACTS -> CallsContactsSettingsPage(
                            config = config,
                            viewModel = viewModel,
                            hasContacts = hasContacts,
                            hasCallPhone = hasCallPhone,
                            hasAnswerCalls = hasAnswerCalls,
                            hasPhoneState = hasPhoneState,
                            hasCallLog = hasCallLog,
                            onRequestPermissions = { req -> callPermsLauncher.launch(req) },
                        )

                        SettingsCategory.AUTOMATION_PERMISSIONS -> AutomationPermissionsSettingsPage(
                            config = config,
                            viewModel = viewModel,
                            isDefaultAssistant = isDefaultAssistant,
                            isBatteryUnrestricted = isBatteryUnrestricted,
                            accessibilityReady = accessibilityReady,
                            notifReady = notifReady,
                            recentNotifCount = recentNotifs.size,
                            onSetDefaultAssistant = { launchDefaultAssistantPicker() },
                            onOpenNotificationsSheet = { showNotifsSheet = true },
                        )

                        SettingsCategory.ROUTINES -> RoutinesSettingsPage(
                            config = config,
                            viewModel = viewModel,
                        )

                        SettingsCategory.APP_UPDATES -> AppUpdatesSettingsPage(
                            config = config,
                            viewModel = viewModel,
                            signedInUid = signedInUid,
                            updateStatus = updateStatus,
                            onOpenGoogleSyncDialog = { showGoogleSyncDialog = true },
                        )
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
                    title = "AI Brain & API Keys",
                    subtitle = "Paste your Gemini API key directly, or choose OpenRouter, Groq, or a custom server.",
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
                            placeholder = "Paste your free key here",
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
                                text = if (showPlain) "Hide Key" else "Show Key",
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
                                text = "Built-in Cloud mode works without any personal API key.",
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
                    text = "Save",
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

    // 2. IDENTITY, LANGUAGES & ALL 42 VOICES SHEET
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
                    title = "Assistant & Voices (${voices.size})",
                    subtitle = "Selected: ${config.personaVoice.replace("_", " • ")}",
                )

                DiyaSectionLabel("Choose Voice (${filteredVoices.size} / ${voices.size} available)")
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
                    label = "Search voices (e.g. Sulafat, Kore, Charon, Aoede)",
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
                DiyaSectionLabel("TTS Engine", modifier = Modifier.padding(top = 4.dp))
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

                DiyaSectionLabel("Language", modifier = Modifier.padding(top = 4.dp))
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

                DiyaSectionLabel("Identity & Name", modifier = Modifier.padding(top = 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    DiyaTextField(
                        value = assistantName,
                        onValueChange = { assistantName = it },
                        label = "Assistant Name",
                        modifier = Modifier.weight(1f),
                    )
                    DiyaTextField(
                        value = userName,
                        onValueChange = { userName = it },
                        label = "Your Name",
                        modifier = Modifier.weight(1f),
                    )
                }
                DiyaTextField(
                    value = favSong,
                    onValueChange = { favSong = it },
                    label = "Favourite Song",
                    modifier = Modifier.fillMaxWidth(),
                )
                DiyaPrimaryButton(
                    text = "Save Name & Song",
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
                    subtitle = "Choose how ${config.assistantName} talks and tap Select",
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
                        placeholder = "e.g., Talk like a witty sci-fi captain",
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
                DiyaSheetHeader(title = "Orb Style & Color Theme")
                OrbVisualizer(
                    orbStyle = currentStyle,
                    orbTheme = currentTheme,
                    isListening = false,
                    isSpeaking = true,
                    isThinking = false,
                    amplitude = 0.5f,
                    size = 132.dp,
                )
                DiyaSectionLabel("Color Theme", modifier = Modifier.align(Alignment.Start))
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
                DiyaSectionLabel("Orb Style", modifier = Modifier.align(Alignment.Start))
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
                                    Icon(
                                        Icons.Rounded.CheckCircle,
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
                        title = "No new notifications",
                        subtitle = "Incoming notifications will appear here.",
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
                    Text("Close", color = DiyaGold, style = MaterialTheme.typography.labelLarge)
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
                    Text("Later", color = DiyaTextSecondary, style = MaterialTheme.typography.labelLarge)
                }
            },
        )
    }
}

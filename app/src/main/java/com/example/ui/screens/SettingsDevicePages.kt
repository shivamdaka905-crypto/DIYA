package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MarkChatRead
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Security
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.LocalAppConfig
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

@Composable
fun PhoneSettingsPage(
    config: LocalAppConfig,
    viewModel: DiyaViewModel,
    grantedPermissionCount: Int,
    onOpenSubPage: (SettingsSubPage) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DiyaTokens.SectionGap)) {
        Column {
            DiyaSectionLabel("Calls")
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
                DiyaRow(
                    icon = Icons.Rounded.Call,
                    title = "Auto-Answer",
                    subtitle = if (config.autoAnswerCallsEnabled) {
                        "ON • ${config.autoAnswerDelaySec}s delay${if (config.autoAnswerTalkBackEnabled) " • AI Talk-Back" else ""}"
                    } else {
                        "OFF • tap to configure delay & greeting"
                    },
                    active = config.autoAnswerCallsEnabled,
                    onClick = { onOpenSubPage(SettingsSubPage.PHONE_AUTO_ANSWER) },
                    modifier = Modifier.testTag("settings_phone_auto_answer_row"),
                )
            }
        }
        Column {
            DiyaSectionLabel("Access")
            DiyaGroupedCard {
                DiyaRow(
                    icon = Icons.Rounded.Security,
                    title = "Call Permissions",
                    subtitle = "$grantedPermissionCount/5 permissions granted",
                    statusTint = if (grantedPermissionCount == 5) DiyaSuccess else DiyaError,
                    onClick = { onOpenSubPage(SettingsSubPage.PHONE_PERMISSIONS) },
                    modifier = Modifier.testTag("settings_phone_permissions_row"),
                )
            }
        }
    }
}

@Composable
fun PhoneAutoAnswerSubPage(
    config: LocalAppConfig,
    viewModel: DiyaViewModel,
) {
    var greetingDraft by remember(config.autoAnswerGreeting) {
        mutableStateOf(config.autoAnswerGreeting)
    }
    Column(verticalArrangement = Arrangement.spacedBy(DiyaTokens.SectionGap)) {
        Column {
            DiyaSectionLabel("Behavior")
            DiyaGroupedCard {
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
                    title = "AI Conversation Talk-Back",
                    subtitle = "Listen to the caller after greeting and reply with AI",
                    checked = config.autoAnswerTalkBackEnabled,
                    onCheckedChange = {
                        viewModel.saveCallControlSettings(autoAnswerTalkBackEnabled = it)
                    },
                )
            }
        }
        Column {
            DiyaSectionLabel("Delay & Greeting")
            DiyaGroupedCard {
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
fun PhonePermissionsSubPage(
    hasContacts: Boolean,
    hasCallPhone: Boolean,
    hasAnswerCalls: Boolean,
    hasPhoneState: Boolean,
    hasCallLog: Boolean,
    onRequestPermissions: (Array<String>) -> Unit,
) {
    val allCallPermsGranted = hasAnswerCalls && hasPhoneState && hasCallLog
    Column {
        DiyaSectionLabel("Required Access")
        DiyaGroupedCard {
            if (!hasContacts || !hasCallPhone || !allCallPermsGranted) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DiyaPrimaryButton(
                        text = "Allow All Call Permissions",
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
                title = "Contacts",
                subtitle = if (hasContacts) "Allowed — voice calling & WhatsApp lookup ready" else "Not allowed — tap to allow",
                statusTint = if (hasContacts) DiyaSuccess else DiyaError,
                onClick = { onRequestPermissions(arrayOf(Manifest.permission.READ_CONTACTS)) },
            )
            DiyaInsetDivider()
            DiyaRow(
                icon = Icons.Rounded.Call,
                title = "Direct Dial",
                subtitle = if (hasCallPhone) "Allowed — place phone calls directly" else "Not allowed — tap to allow",
                statusTint = if (hasCallPhone) DiyaSuccess else DiyaError,
                onClick = { onRequestPermissions(arrayOf(Manifest.permission.CALL_PHONE)) },
            )
            DiyaInsetDivider()
            DiyaRow(
                icon = Icons.Rounded.PhoneInTalk,
                title = "Answer, End & Caller ID",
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
}

@Composable
fun AutomationSettingsPage(
    config: LocalAppConfig,
    viewModel: DiyaViewModel,
    notifReady: Boolean,
    recentNotifCount: Int,
    onOpenNotificationsSheet: () -> Unit,
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(DiyaTokens.SectionGap)) {
        Column {
            DiyaSectionLabel("Messages")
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
                    title = "Read Messages (Screen Off)",
                    subtitle = "Reads incoming WhatsApp & IMO messages when the screen is off",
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
        Column {
            DiyaSectionLabel("Inbox")
            DiyaGroupedCard {
                DiyaRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Recent Notifications",
                    subtitle = if (notifReady) {
                        "$recentNotifCount captured — tap to inspect"
                    } else {
                        "Enable Notification Reader in Permissions first"
                    },
                    statusTint = if (notifReady) DiyaSuccess else null,
                    onClick = {
                        if (notifReady) onOpenNotificationsSheet()
                        else runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                    },
                    modifier = Modifier.testTag("settings_recent_notifications_row"),
                )
            }
        }
    }
}

@Composable
fun PermissionsSettingsPage(
    isDefaultAssistant: Boolean,
    isBatteryUnrestricted: Boolean,
    accessibilityReady: Boolean,
    notifReady: Boolean,
    onSetDefaultAssistant: () -> Unit,
) {
    val context = LocalContext.current
    Column {
        DiyaSectionLabel("System Access")
        DiyaGroupedCard {
            DiyaRow(
                icon = Icons.Rounded.PowerSettingsNew,
                title = "Default Assistant (Power Button)",
                subtitle = if (isDefaultAssistant) {
                    "Active — press and hold Power button to launch"
                } else {
                    "Tap to set as your device's default assistant"
                },
                statusTint = if (isDefaultAssistant) DiyaSuccess else null,
                active = isDefaultAssistant,
                onClick = onSetDefaultAssistant,
                modifier = Modifier.testTag("settings_default_assistant_card"),
            )
            DiyaInsetDivider()
            DiyaRow(
                icon = Icons.Rounded.Assistant,
                title = "Battery Unrestricted",
                subtitle = if (isBatteryUnrestricted) {
                    "Unrestricted — stays active when the screen is off"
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
                title = "Accessibility Service",
                subtitle = if (accessibilityReady) {
                    "Enabled — screenshots, WhatsApp & phone control ready"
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
                title = "Notification Reader",
                subtitle = if (notifReady) {
                    "Connected — ready to read incoming messages"
                } else {
                    "Tap to allow Notification Reader access"
                },
                statusTint = if (notifReady) DiyaSuccess else DiyaError,
                onClick = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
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
        DiyaSectionLabel("Daily Wake-Up")
        DiyaGroupedCard {
            DiyaToggleRow(
                icon = Icons.Rounded.Alarm,
                title = "Morning Briefing (%02d:%02d)".format(wakeHour, wakeMinute),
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
fun AccountSettingsPage(
    viewModel: DiyaViewModel,
    signedInUid: String?,
    onOpenGoogleSyncDialog: () -> Unit,
) {
    val email = remember(signedInUid) { Firebase.auth.currentUser?.email.orEmpty() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DiyaSectionLabel("Cloud Backup")
        DiyaGroupedCard {
            DiyaRow(
                icon = if (signedInUid != null) Icons.Rounded.CloudDone else Icons.Rounded.CloudQueue,
                title = if (signedInUid != null) "Google Cloud Sync Active" else "Sign in with Google",
                subtitle = if (signedInUid != null) {
                    if (email.isNotBlank()) "$email • Tap to sign out" else "Tap to disconnect Google account"
                } else {
                    "Sync memories and reminders safely across devices"
                },
                statusTint = if (signedInUid != null) DiyaSuccess else null,
                onClick = {
                    if (signedInUid != null) viewModel.signOutCloudSync() else onOpenGoogleSyncDialog()
                },
                modifier = Modifier.testTag("settings_google_sync_row"),
            )
        }
        Surface(
            shape = RoundedCornerShape(DiyaTokens.ChipRadius),
            color = DiyaSurfaceRaised,
            border = BorderStroke(1.dp, DiyaBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Cloud sync is optional. When signed out, all settings, memories, and reminders stay saved on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = DiyaTextSecondary,
                modifier = Modifier.padding(14.dp),
            )
        }
    }
}

@Composable
fun AppSettingsPage(
    config: LocalAppConfig,
    viewModel: DiyaViewModel,
    updateStatus: UpdateStatus,
    onOpenSubPage: (SettingsSubPage) -> Unit,
) {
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
            DiyaSectionLabel("Updates")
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
                    title = "Update Setup",
                    subtitle = if (config.updateSourceInput.isNotBlank()) {
                        "Source: ${config.updateSourceInput}"
                    } else {
                        "Source: ${DiyaAppUpdater.DEFAULT_GITHUB_REPO}"
                    },
                    onClick = { onOpenSubPage(SettingsSubPage.APP_UPDATE_SETUP) },
                    modifier = Modifier.testTag("settings_update_source_toggle"),
                )
            }
        }
        Column {
            DiyaSectionLabel("General")
            DiyaGroupedCard {
                DiyaRow(
                    icon = Icons.Rounded.Replay,
                    title = "Replay Intro",
                    subtitle = "Watch the welcome intro and setup wizard again",
                    onClick = { viewModel.replayOnboarding() },
                    modifier = Modifier.testTag("settings_replay_intro_row"),
                )
                DiyaInsetDivider()
                DiyaRow(
                    icon = Icons.Rounded.Info,
                    title = "App Version",
                    subtitle = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    showChevron = false,
                    onClick = {},
                )
            }
        }
    }
}

@Composable
fun AppUpdateSetupSubPage(
    config: LocalAppConfig,
    viewModel: DiyaViewModel,
    signedInUid: String?,
) {
    val clipboard = LocalClipboardManager.current
    var sourceInput by remember(config.updateSourceInput) { mutableStateOf(config.updateSourceInput) }
    var directApkInput by remember { mutableStateOf("") }
    var pushVersionCode by remember { mutableStateOf((BuildConfig.VERSION_CODE + 1).toString()) }
    var pushVersionName by remember { mutableStateOf(BuildConfig.VERSION_NAME) }
    var pushChangelog by remember { mutableStateOf("Bug fixes and performance improvements") }

    val currentUserEmail = remember(signedInUid) { Firebase.auth.currentUser?.email.orEmpty() }
    val isReleaseOwner = currentUserEmail.equals("shivamdaka905@gmail.com", ignoreCase = true)

    Column(verticalArrangement = Arrangement.spacedBy(DiyaTokens.SectionGap)) {
        Column {
            DiyaSectionLabel("Direct APK Install")
            DiyaGroupedCard {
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
                }
            }
        }
        Column {
            DiyaSectionLabel("Auto-Update Source")
            DiyaGroupedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DiyaTextField(
                        value = sourceInput,
                        onValueChange = { sourceInput = it },
                        label = "GitHub user/repo or update.json URL",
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
                }
            }
        }
        if (isReleaseOwner) {
            Column {
                DiyaSectionLabel("Owner Broadcast")
                DiyaGroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Push Update to All Installed Apps",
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

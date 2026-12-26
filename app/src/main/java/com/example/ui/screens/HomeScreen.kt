package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.ai.LiveConnectionState
import com.example.data.AiProviderPreset
import com.example.data.OrbStyle
import com.example.data.OrbTheme
import com.example.ui.DiyaViewModel
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import com.example.ui.components.DiyaChip
import com.example.ui.components.DiyaHeroBannerCard
import com.example.ui.components.DiyaIconBadge
import com.example.ui.components.DiyaLuxuryBackdrop
import com.example.ui.components.DiyaPearlAvatar
import com.example.ui.components.DiyaPrimaryButton
import com.example.ui.components.DiyaSecondaryButton
import com.example.ui.components.DiyaSectionLabel
import com.example.ui.components.DiyaTextField
import com.example.ui.components.OrbVisualizer
import com.example.ui.theme.DiyaBackground
import com.example.ui.theme.DiyaBorder
import com.example.ui.theme.DiyaDividerColor
import com.example.ui.theme.DiyaError
import com.example.ui.theme.DiyaGold
import com.example.ui.theme.DiyaGoldBorder
import com.example.ui.theme.DiyaGoldBright
import com.example.ui.theme.DiyaGoldDeep
import com.example.ui.theme.DiyaGoldTint
import com.example.ui.theme.DiyaObsidian
import com.example.ui.theme.DiyaOnGold
import com.example.ui.theme.DiyaOnObsidian
import com.example.ui.theme.DiyaScrim
import com.example.ui.theme.DiyaShadowWarm
import com.example.ui.theme.DiyaSurface
import com.example.ui.theme.DiyaSurfaceRaised
import com.example.ui.theme.DiyaTextPrimary
import com.example.ui.theme.DiyaTextSecondary
import com.example.ui.theme.DiyaTextTertiary
import com.example.ui.theme.DiyaTokens
import com.example.ui.theme.JetBrainsMonoFont
import com.example.voice.DiyaVadRecorder
import com.example.voice.resolveSystemRecognitionServiceComponent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar

@Composable
fun HomeScreen(
    viewModel: DiyaViewModel,
    onOpenSettings: () -> Unit,
    onOpenApiKeySettings: () -> Unit,
    onOpenChat: () -> Unit = {},
    onOpenMemory: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val config by viewModel.config.collectAsState()
    val reminders by viewModel.reminders.collectAsState()
    val isSending by viewModel.isSending.collectAsState()
    val streamingPreview by viewModel.streamingPreview.collectAsState()
    val ttsSpeaking by viewModel.engineHub.isSpeaking.collectAsState()
    val ttsActuallyPlaying by viewModel.engineHub.isAudioActuallyPlaying.collectAsState()
    val liveState by viewModel.liveState.collectAsState()
    val liveSpeaking by viewModel.liveSpeaking.collectAsState()
    val liveUserSpeaking by viewModel.liveUserSpeaking.collectAsState()
    val liveAmplitude by viewModel.liveAmplitude.collectAsState()
    val liveMuted by viewModel.liveMuted.collectAsState()
    val liveFallbackNeeded by viewModel.liveFallbackNeeded.collectAsState()
    val liveUserTranscript by viewModel.liveUserTranscript.collectAsState()
    val isScreenRecording by viewModel.isScreenRecording.collectAsState()
    val generatedImagePreviewPath by viewModel.generatedImagePreviewPath.collectAsState()
    val lastReply by viewModel.lastReply.collectAsState()
    val lastActionNote by viewModel.lastActionNote.collectAsState()
    val assistantError by viewModel.assistantError.collectAsState()
    val statusBanner by viewModel.statusBanner.collectAsState()
    val browserUrl by viewModel.browserUrl.collectAsState()
    val showWebStudio by viewModel.showWebStudio.collectAsState()
    val showMarketingHub by viewModel.showMarketingHub.collectAsState()
    val showVideoDownloader by viewModel.showVideoDownloader.collectAsState()
    val detectedVideoLink by viewModel.detectedVideoLink.collectAsState()
    val stopwatchRunning by viewModel.stopwatchRunning.collectAsState()
    val stopwatchElapsedMs by viewModel.stopwatchElapsedMs.collectAsState()
    val stopwatchLaps by viewModel.stopwatchLaps.collectAsState()
    val timerActive by viewModel.timerActive.collectAsState()
    val timerRemainingSec by viewModel.timerRemainingSec.collectAsState()
    val timerLabel by viewModel.timerLabel.collectAsState()
    val isAssistantSleeping by viewModel.isAssistantSleeping.collectAsState()
    val pendingReplyNotif by viewModel.pendingReplyNotification.collectAsState()
    val callSnapshot by viewModel.callState.collectAsState()
    val updateStatus by viewModel.updateStatus.collectAsState()

    var queryText by remember { mutableStateOf("") }
    var latestPartialSpeech by remember { mutableStateOf("") }
    var isListeningFallback by remember { mutableStateOf(false) }
    var isUserSpeakingDuringPlayback by remember { mutableStateOf(false) }
    var isRecognizerStarting by remember { mutableStateOf(false) }
    var isRecognizerSessionOpen by remember { mutableStateOf(false) }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var handsFreeFallbackActive by rememberSaveable { mutableStateOf(config.autoListenEnabled) }
    val systemRecComp = remember { resolveSystemRecognitionServiceComponent(context) }
    val hasSystemRecognizer = remember(systemRecComp) {
        systemRecComp != null || SpeechRecognizer.isRecognitionAvailable(context)
    }
    val orbStyle = OrbStyle.safeFrom(config.orbStyle)
    val orbTheme = OrbTheme.safeFrom(config.orbTheme)
    val provider = AiProviderPreset.safeFrom(config.aiProvider)

    var langUnsupportedFallback by rememberSaveable(config.preferredLanguage) { mutableStateOf(false) }
    var nepaliFallbackToHindi by rememberSaveable(config.preferredLanguage) { mutableStateOf(false) }
    var allowLangDetection by rememberSaveable(config.preferredLanguage) { mutableStateOf(true) }
    var vadAudioFailed by rememberSaveable { mutableStateOf(false) }
    val canUseGeminiAudio = provider == AiProviderPreset.GEMINI_DIRECT && config.geminiApiKey.isNotBlank()
    val prefersGeminiAudioForLang = config.preferredLanguage.equals("Maithili", ignoreCase = true) ||
        config.preferredLanguage.equals("Nepali", ignoreCase = true)
    val forceGeminiAudioStt = !vadAudioFailed && (langUnsupportedFallback || prefersGeminiAudioForLang) && canUseGeminiAudio
    var useVadMode by rememberSaveable { mutableStateOf(!hasSystemRecognizer || forceGeminiAudioStt) }
    var consecutiveSpeechErrors by remember { mutableIntStateOf(0) }
    var emptyTimeoutStreak by remember { mutableIntStateOf(0) }
    var recognizerNonce by remember { mutableIntStateOf(0) }
    var listenTrigger by remember { mutableIntStateOf(0) }
    var micRms by remember { mutableFloatStateOf(0f) }
    var peakSpeechRms by remember { mutableFloatStateOf(0f) }
    var showVoiceNoteDialog by remember { mutableStateOf(false) }
    var showImageGenDialog by remember { mutableStateOf(false) }
    var showPhoneAgentDialog by remember { mutableStateOf(false) }
    var showLangMenu by remember { mutableStateOf(false) }
    var showStudioQuickMenu by remember { mutableStateOf(false) }
    var attachedImageUri by remember { mutableStateOf<Uri?>(null) }

    // Prioritize Google/System Cloud RecognitionService whenever Gemini raw-audio isn't active or fails,
    // guaranteeing the mic NEVER goes deaf silently!
    val useLiveRealtime = (config.mayaFullDuplexLive || !hasSystemRecognizer) &&
        provider == AiProviderPreset.GEMINI_DIRECT &&
        config.geminiApiKey.isNotBlank() &&
        !liveFallbackNeeded
    val liveActive = useLiveRealtime &&
        (liveState == LiveConnectionState.LISTENING || liveState == LiveConnectionState.CONNECTING)
    val isListening = (liveState == LiveConnectionState.LISTENING && !liveMuted) || isListeningFallback
    val isSpeaking = liveSpeaking || ttsSpeaking
    val activeError = assistantError

    LaunchedEffect(config.autoListenEnabled) {
        handsFreeFallbackActive = config.autoListenEnabled
    }

    LaunchedEffect(config.preferredLanguage) {
        langUnsupportedFallback = false
        nepaliFallbackToHindi = false
        allowLangDetection = true
        vadAudioFailed = false
        consecutiveSpeechErrors = 0
        emptyTimeoutStreak = 0
    }

    LaunchedEffect(hasSystemRecognizer, forceGeminiAudioStt) {
        useVadMode = !hasSystemRecognizer || forceGeminiAudioStt
    }

    LaunchedEffect(Unit) {
        viewModel.inspectClipboardForVideoLink()
        if (viewModel.consumeHomeGreetingNeeded()) {
            viewModel.playHomeGreetingVoice(
                isEnglish = config.preferredLanguage.equals("English", ignoreCase = true),
            )
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            attachedImageUri = uri
        }
    }

    val speechRecognizer = remember(recognizerNonce, systemRecComp) {
        runCatching {
            when {
                systemRecComp != null -> SpeechRecognizer.createSpeechRecognizer(context, systemRecComp)
                SpeechRecognizer.isRecognitionAvailable(context) -> SpeechRecognizer.createSpeechRecognizer(context)
                else -> null
            }
        }.getOrNull()
    }
    DisposableEffect(speechRecognizer) {
        onDispose { runCatching { speechRecognizer?.destroy() } }
    }
    LaunchedEffect(useVadMode) {
        if (useVadMode) {
            isRecognizerStarting = false
            isListeningFallback = false
            isRecognizerSessionOpen = false
            runCatching { speechRecognizer?.cancel() }
        }
    }

    var musicUnmuteJob by remember { mutableStateOf<Job?>(null) }
    var partialAutoCommitJob by remember { mutableStateOf<Job?>(null) }
    var restartDebounceJob by remember { mutableStateOf<Job?>(null) }
    var activeUttCommitted by remember { mutableStateOf(false) }
    var beepsMutedState by remember { mutableStateOf(false) }

    fun setSystemBeepStreamsMuted(mute: Boolean) {
        if (beepsMutedState == mute) return
        beepsMutedState = mute
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val dir = if (mute) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE
            am.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, dir, 0)
            am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, dir, 0)
            am.adjustStreamVolume(AudioManager.STREAM_DTMF, dir, 0)
        }
    }

    fun muteMusicBrieflyForBeep(durationMs: Long) {
        // Keep STREAM_MUSIC unmuted so voice/audio is never clipped on start/end transitions
        musicUnmuteJob?.cancel()
    }

    // Only mute system beep streams when SpeechRecognizer fallback is actively running (not during Gemini Live WS)
    LaunchedEffect(handsFreeFallbackActive, useVadMode, useLiveRealtime) {
        if (handsFreeFallbackActive && !useVadMode && !useLiveRealtime) {
            setSystemBeepStreamsMuted(true)
        } else {
            setSystemBeepStreamsMuted(false)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            musicUnmuteJob?.cancel()
            partialAutoCommitJob?.cancel()
            restartDebounceJob?.cancel()
            setSystemBeepStreamsMuted(false)
        }
    }

    fun isHeadsetConnected(): Boolean {
        return runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { dev ->
                dev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    dev.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && dev.type == AudioDeviceInfo.TYPE_USB_HEADSET) ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
            }
        }.getOrDefault(false)
    }

    fun isExternalSpeakerMediaPlaying(): Boolean {
        if (isSpeaking || viewModel.engineHub.isSpeakingOrEchoCooling()) return false
        return runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.isMusicActive && !isHeadsetConnected()
        }.getOrDefault(false)
    }

    fun scheduleRecognizerRestart(delayMs: Long, recreate: Boolean = false) {
        restartDebounceJob?.cancel()
        restartDebounceJob = scope.launch {
            delay(delayMs)
            if (!isActive || isSpeaking || isSending || !handsFreeFallbackActive || useVadMode || useLiveRealtime) {
                return@launch
            }
            if (recreate) {
                isRecognizerSessionOpen = false
                isRecognizerStarting = false
                isListeningFallback = false
                recognizerNonce++
            } else if (!isListeningFallback && !isRecognizerStarting && !isRecognizerSessionOpen) {
                listenTrigger++
            }
        }
    }

    fun commitSpokenUtterance(
        rawText: String,
        stopRecognizer: Boolean = false,
        cancelRecognizer: Boolean = false,
        restartDelayMs: Long = 260L,
    ): Boolean {
        val cleaned = rawText.trim()
        if (activeUttCommitted || cleaned.length < 2) return false
        val isWake = com.example.voice.DiyaWakeSleepHelper.isWakePhrase(cleaned, config.assistantName)
        if (isSpeaking || viewModel.engineHub.isAudioPlayingNow() ||
            (!isWake && viewModel.engineHub.isSpeakingOrEchoCooling())
        ) {
            return false
        }
        if (viewModel.isLikelyEchoOfLastReply(cleaned)) return false
        activeUttCommitted = true
        emptyTimeoutStreak = 0
        latestPartialSpeech = ""
        isListeningFallback = false
        isRecognizerStarting = false
        isRecognizerSessionOpen = false
        micRms = 0f
        partialAutoCommitJob?.cancel()
        viewModel.updateLiveUserTranscript(cleaned)
        if (cancelRecognizer) {
            runCatching { speechRecognizer?.cancel() }
        } else if (stopRecognizer) {
            runCatching { speechRecognizer?.stopListening() }
        }
        val img = attachedImageUri
        attachedImageUri = null
        viewModel.sendQuery(cleaned, attachedImageUri = img, speakReply = true, fromVoice = true)
        scheduleRecognizerRestart(restartDelayMs)
        return true
    }

    fun startFallbackVoiceListen() {
        if (!hasMicPermission) return
        if (isSpeaking || isSending || viewModel.engineHub.isSpeakingOrEchoCooling()) return
        if (isRecognizerStarting || isRecognizerSessionOpen) return
        if (speechRecognizer == null) {
            useVadMode = true
            return
        }
        restartDebounceJob?.cancel()
        isRecognizerStarting = true
        isRecognizerSessionOpen = true
        latestPartialSpeech = ""
        activeUttCommitted = false
        peakSpeechRms = 0f
        partialAutoCommitJob?.cancel()
        if (!beepsMutedState) setSystemBeepStreamsMuted(true)
        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isRecognizerStarting = false
                isListeningFallback = true
                isRecognizerSessionOpen = true
            }
            override fun onBeginningOfSpeech() {
                emptyTimeoutStreak = 0
                micRms = 0.55f
            }
            override fun onRmsChanged(rmsdB: Float) {
                val scaled = ((rmsdB + 2f) / 12f).coerceIn(0.10f, 1f)
                micRms = scaled
                if (scaled > peakSpeechRms) peakSpeechRms = scaled
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                isRecognizerStarting = false
                isListeningFallback = false
                micRms = 0f
                // Quick 90ms window for final ASR transcript before committing latestPartialSpeech
                partialAutoCommitJob?.cancel()
                partialAutoCommitJob = scope.launch {
                    delay(90L)
                    val flushed = latestPartialSpeech.trim()
                    if (!commitSpokenUtterance(flushed, stopRecognizer = true, restartDelayMs = 90L)) {
                        if (!activeUttCommitted) {
                            isRecognizerSessionOpen = false
                            latestPartialSpeech = ""
                            viewModel.updateLiveUserTranscript("")
                            scheduleRecognizerRestart(90L)
                        }
                    }
                }
            }
            override fun onError(error: Int) {
                partialAutoCommitJob?.cancel()
                isRecognizerStarting = false
                isListeningFallback = false
                isRecognizerSessionOpen = false
                micRms = 0f
                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    hasMicPermission = false
                    handsFreeFallbackActive = false
                    latestPartialSpeech = ""
                    viewModel.updateLiveUserTranscript("")
                    return
                }
                if (activeUttCommitted) {
                    latestPartialSpeech = ""
                    scheduleRecognizerRestart(240L)
                    return
                }
                // Always recover recognized speech even if OEM/Google returned ERROR_CLIENT or ERROR_RECOGNIZER_BUSY!
                val recovered = latestPartialSpeech.trim()
                if (commitSpokenUtterance(recovered, restartDelayMs = 260L)) {
                    consecutiveSpeechErrors = 0
                    return
                }
                latestPartialSpeech = ""
                if (!isSending) viewModel.updateLiveUserTranscript("")
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        consecutiveSpeechErrors = 0
                        emptyTimeoutStreak++
                        val backoffDelay = when (emptyTimeoutStreak) {
                            1 -> 280L
                            2 -> 480L
                            3 -> 750L
                            else -> 1_100L
                        }
                        scheduleRecognizerRestart(backoffDelay)
                    }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                    SpeechRecognizer.ERROR_CLIENT -> {
                        runCatching { speechRecognizer.cancel() }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                            allowLangDetection &&
                            config.preferredLanguage.equals("Auto", true)
                        ) {
                            allowLangDetection = false
                            consecutiveSpeechErrors = 0
                            scheduleRecognizerRestart(220L)
                            return
                        }
                        consecutiveSpeechErrors++
                        if (consecutiveSpeechErrors >= 3) {
                            consecutiveSpeechErrors = 0
                            scheduleRecognizerRestart(380L, recreate = true)
                        } else {
                            scheduleRecognizerRestart(420L)
                        }
                    }
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                    SpeechRecognizer.ERROR_SERVER,
                    9 -> { // ERROR_SERVER_DISCONNECTED
                        consecutiveSpeechErrors++
                        if (!hasSystemRecognizer || consecutiveSpeechErrors >= 5) {
                            consecutiveSpeechErrors = 0
                            useVadMode = true
                        } else {
                            scheduleRecognizerRestart(650L)
                        }
                    }
                    12, 13 -> { // ERROR_LANGUAGE_NOT_SUPPORTED / ERROR_LANGUAGE_UNAVAILABLE
                        consecutiveSpeechErrors = 0
                        if (canUseGeminiAudio && !vadAudioFailed &&
                            (config.preferredLanguage.equals("Nepali", true) ||
                                config.preferredLanguage.equals("Maithili", true))
                        ) {
                            langUnsupportedFallback = true
                            useVadMode = true
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                            allowLangDetection &&
                            config.preferredLanguage.equals("Auto", true)
                        ) {
                            allowLangDetection = false
                            scheduleRecognizerRestart(220L)
                        } else if (canUseGeminiAudio && !vadAudioFailed) {
                            langUnsupportedFallback = true
                            useVadMode = true
                        } else if (config.preferredLanguage.equals("Nepali", true) && !nepaliFallbackToHindi) {
                            nepaliFallbackToHindi = true
                            scheduleRecognizerRestart(220L)
                        } else {
                            langUnsupportedFallback = true
                            nepaliFallbackToHindi = true
                            scheduleRecognizerRestart(500L)
                        }
                    }
                    else -> {
                        consecutiveSpeechErrors++
                        if (consecutiveSpeechErrors >= 4 && !hasSystemRecognizer) {
                            useVadMode = true
                        } else {
                            scheduleRecognizerRestart(500L)
                        }
                    }
                }
            }
            override fun onResults(results: Bundle?) {
                partialAutoCommitJob?.cancel()
                isRecognizerStarting = false
                isListeningFallback = false
                isRecognizerSessionOpen = false
                micRms = 0f
                consecutiveSpeechErrors = 0
                emptyTimeoutStreak = 0
                if (activeUttCommitted || isSpeaking || viewModel.engineHub.isSpeakingOrEchoCooling()) {
                    latestPartialSpeech = ""
                    if (!isSending) viewModel.updateLiveUserTranscript("")
                    scheduleRecognizerRestart(220L)
                    return
                }
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    .ifBlank { latestPartialSpeech }
                if (!commitSpokenUtterance(spoken, restartDelayMs = 240L)) {
                    latestPartialSpeech = ""
                    viewModel.updateLiveUserTranscript("")
                    scheduleRecognizerRestart(220L)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                if (isSpeaking || viewModel.engineHub.isSpeakingOrEchoCooling()) return
                val part = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (part.isNotBlank() && !activeUttCommitted) {
                    if (viewModel.isLikelyEchoOfLastReply(part)) return
                    emptyTimeoutStreak = 0
                    latestPartialSpeech = part
                    viewModel.updateLiveUserTranscript(part)
                    // Fast 480ms silence watchdog so quiet/short utterances send immediately
                    partialAutoCommitJob?.cancel()
                    partialAutoCommitJob = scope.launch {
                        delay(480L)
                        val committed = latestPartialSpeech.trim()
                        if (!activeUttCommitted && committed == part.trim() && committed.length >= 2 &&
                            !isSpeaking && !viewModel.engineHub.isSpeakingOrEchoCooling()
                        ) {
                            commitSpokenUtterance(committed, cancelRecognizer = true, restartDelayMs = 90L)
                        }
                    }
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val langTag = resolveSpeechLangTag(config.preferredLanguage, nepaliFallbackToHindi)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 480L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 360L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 320L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                allowLangDetection &&
                config.preferredLanguage.equals("Auto", true)
            ) {
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                putStringArrayListExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
                    arrayListOf("hi-IN", "en-IN", "ne-NP"),
                )
            }
        }
        runCatching { speechRecognizer.startListening(intent) }.onFailure {
            isRecognizerStarting = false
            isListeningFallback = false
            isRecognizerSessionOpen = false
            if (hasSystemRecognizer) {
                scheduleRecognizerRestart(400L, recreate = true)
            } else {
                useVadMode = true
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { perms ->
        val micGranted = perms[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        hasMicPermission = micGranted
        val contactsOrCallGranted = perms[Manifest.permission.READ_CONTACTS] == true ||
            perms[Manifest.permission.CALL_PHONE] == true ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && perms[Manifest.permission.ANSWER_PHONE_CALLS] == true)
        if (contactsOrCallGranted) {
            viewModel.clearStaleCallPermissionNote()
        }
        if (micGranted) {
            handsFreeFallbackActive = true
            consecutiveSpeechErrors = 0
            if (hasSystemRecognizer && !forceGeminiAudioStt) useVadMode = false
            if (useLiveRealtime) {
                viewModel.startLiveAutoListenIfReady()
            } else {
                scheduleRecognizerRestart(100L)
            }
        }
    }

    var autoAskedMic by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        hasMicPermission = micGranted
        val contactsGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val callGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val phoneStateGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val answerGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED
        val callLogGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED
        if ((!micGranted || !contactsGranted || !callGranted || !phoneStateGranted || !answerGranted || !callLogGranted) && !autoAskedMic) {
            autoAskedMic = true
            val reqPerms = buildList {
                if (!micGranted) add(Manifest.permission.RECORD_AUDIO)
                if (!contactsGranted) add(Manifest.permission.READ_CONTACTS)
                if (!callGranted) add(Manifest.permission.CALL_PHONE)
                if (!phoneStateGranted) add(Manifest.permission.READ_PHONE_STATE)
                if (!callLogGranted) add(Manifest.permission.READ_CALL_LOG)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !answerGranted) {
                    add(Manifest.permission.ANSWER_PHONE_CALLS)
                }
            }.toTypedArray()
            if (reqPerms.isNotEmpty()) {
                micPermLauncher.launch(reqPerms)
            }
        }
    }

    // Immediately cancel SpeechRecognizer whenever Diya is thinking or speaking
    LaunchedEffect(isSpeaking, isSending) {
        if (isSpeaking || isSending) {
            restartDebounceJob?.cancel()
            partialAutoCommitJob?.cancel()
            latestPartialSpeech = ""
            activeUttCommitted = false
            isRecognizerStarting = false
            isListeningFallback = false
            isRecognizerSessionOpen = false
            micRms = 0f
            runCatching { speechRecognizer?.cancel() }
        }
    }

    LaunchedEffect(useLiveRealtime, handsFreeFallbackActive, ttsActuallyPlaying, config.bargeInEnabled) {
        if (!useLiveRealtime && handsFreeFallbackActive && ttsActuallyPlaying && config.bargeInEnabled && isHeadsetConnected()) {
            val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (micGranted) {
                val bargedIn = DiyaVadRecorder.watchForBargeInSpeech(
                    context = context,
                    isHeadset = true,
                ) {
                    !useLiveRealtime && handsFreeFallbackActive && viewModel.engineHub.isAudioActuallyPlaying.value && isHeadsetConnected()
                }
                if (bargedIn) {
                    // Keep Diya speaking smoothly while showing LISTENING… until the user finishes speaking!
                    isUserSpeakingDuringPlayback = true
                    val wav = DiyaVadRecorder.captureSingleUtteranceWav(
                        context = context,
                        vadSensitivity = (config.vadSensitivity + 0.15f).coerceAtMost(0.95f),
                        onAmplitude = { micRms = it },
                        shouldAbort = { !handsFreeFallbackActive || useLiveRealtime },
                    )
                    isUserSpeakingDuringPlayback = false
                    micRms = 0f
                    if (wav != null && wav.size > 1600) {
                        viewModel.processVadAudioWav(
                            wavBytes = wav,
                            allowInterruptActiveAudio = true,
                            onFailure = {
                                if (hasSystemRecognizer) {
                                    consecutiveSpeechErrors = 0
                                    emptyTimeoutStreak = 0
                                    if (!forceGeminiAudioStt) useVadMode = false
                                    scheduleRecognizerRestart(90L)
                                }
                            },
                        )
                    } else if (hasSystemRecognizer && !forceGeminiAudioStt && !viewModel.engineHub.isAudioActuallyPlaying.value) {
                        useVadMode = false
                        scheduleRecognizerRestart(90L)
                    }
                }
            }
        } else if (!ttsActuallyPlaying) {
            isUserSpeakingDuringPlayback = false
        }
    }

    // Power-Button / System Assist Trigger: wake voice immediately over lock screen
    LaunchedEffect(Unit) {
        viewModel.assistTriggerEvents.collect {
            viewModel.engineHub.stopSpeaking()
            viewModel.playSfx(R.raw.sfx_turn_ping)
            handsFreeFallbackActive = true
            consecutiveSpeechErrors = 0
            if (hasSystemRecognizer && !forceGeminiAudioStt) useVadMode = false
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            hasMicPermission = granted
            if (granted) {
                if (useLiveRealtime) {
                    viewModel.startLiveAutoListenIfReady()
                } else if (!useVadMode && !isListeningFallback && !isRecognizerStarting) {
                    startFallbackVoiceListen()
                }
            }
        }
    }

    // Auto-recover Gemini Live full-duplex session if a temporary network blip pushed it into fallback
    LaunchedEffect(liveFallbackNeeded, provider, config.geminiApiKey, handsFreeFallbackActive) {
        if (liveFallbackNeeded && provider == AiProviderPreset.GEMINI_DIRECT &&
            config.geminiApiKey.isNotBlank() && handsFreeFallbackActive
        ) {
            delay(15_000L)
            if (isActive && !isSpeaking && !isSending) {
                viewModel.recoverLiveSessionIfReady()
            }
        }
    }

    // Start True Maya Bidirectional Gemini Live Voice automatically once intro hello & echo cooldown end
    LaunchedEffect(useLiveRealtime, handsFreeFallbackActive, ttsSpeaking) {
        if (useLiveRealtime && handsFreeFallbackActive && !ttsSpeaking) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                while (isActive && viewModel.engineHub.isSpeakingOrEchoCooling()) {
                    delay(35L)
                }
                delay(25L)
                if (isActive && useLiveRealtime && handsFreeFallbackActive && !viewModel.engineHub.isSpeakingOrEchoCooling()) {
                    runCatching { speechRecognizer?.cancel() }
                    isListeningFallback = false
                    viewModel.startLiveAutoListenIfReady()
                }
            }
        } else if (!useLiveRealtime || !handsFreeFallbackActive) {
            if (liveState != LiveConnectionState.IDLE) {
                viewModel.stopLiveSession()
            }
        }
    }

    // Continuous Real-Time Cloud Streaming SpeechRecognizer Loop
    LaunchedEffect(
        useLiveRealtime,
        liveActive,
        handsFreeFallbackActive,
        useVadMode,
        isSpeaking,
        isSending,
        isListeningFallback,
        isRecognizerStarting,
        isRecognizerSessionOpen,
        recognizerNonce,
        listenTrigger,
    ) {
        if (!useLiveRealtime && !liveActive && handsFreeFallbackActive && !useVadMode &&
            !isSpeaking && !isSending && !isListeningFallback && !isRecognizerStarting && !isRecognizerSessionOpen
        ) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            hasMicPermission = granted
            if (granted) {
                while (isActive && viewModel.engineHub.isSpeakingOrEchoCooling()) {
                    delay(30L)
                }
                delay(45L)
                if (isActive && !useLiveRealtime && handsFreeFallbackActive && !useVadMode &&
                    !viewModel.engineHub.isSpeakingOrEchoCooling() &&
                    !isSpeaking && !isSending && !isListeningFallback && !isRecognizerStarting && !isRecognizerSessionOpen
                ) {
                    startFallbackVoiceListen()
                }
            }
        }
    }

    // Continuous Zero-Beep Energy-VAD PCM Recorder Loop with instant fallback to SpeechRecognizer on any error
    LaunchedEffect(useLiveRealtime, handsFreeFallbackActive, useVadMode, isSpeaking, isSending) {
        if (!useLiveRealtime && handsFreeFallbackActive && useVadMode && !isSpeaking && !isSending) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            hasMicPermission = granted
            if (granted) {
                while (isActive && viewModel.engineHub.isSpeakingOrEchoCooling()) {
                    delay(35L)
                }
                delay(40L)
                while (isActive && !useLiveRealtime && handsFreeFallbackActive && useVadMode &&
                    !viewModel.engineHub.isSpeakingOrEchoCooling() && !isSpeaking && !isSending
                ) {
                    isListeningFallback = true
                    val wav = DiyaVadRecorder.captureSingleUtteranceWav(
                        context = context,
                        vadSensitivity = config.vadSensitivity,
                        onAmplitude = { micRms = it },
                        shouldAbort = {
                            viewModel.engineHub.isSpeakingOrEchoCooling() ||
                                isSpeaking ||
                                !handsFreeFallbackActive ||
                                useLiveRealtime ||
                                !useVadMode
                        },
                    )
                    isListeningFallback = false
                    micRms = 0f
                    if (wav != null && wav.size > 1600 && !viewModel.engineHub.isSpeakingOrEchoCooling()) {
                        viewModel.processVadAudioWav(
                            wavBytes = wav,
                            onFailure = {
                                // Never leave the user unheard! Switch immediately to fast SpeechRecognizer.
                                if (hasSystemRecognizer) {
                                    vadAudioFailed = true
                                    consecutiveSpeechErrors = 0
                                    emptyTimeoutStreak = 0
                                    useVadMode = false
                                    scheduleRecognizerRestart(140L)
                                }
                            },
                        )
                        if (hasSystemRecognizer && !forceGeminiAudioStt) {
                            consecutiveSpeechErrors = 0
                            emptyTimeoutStreak = 0
                            useVadMode = false
                        }
                        break
                    }
                    delay(80L)
                }
            }
        }
    }

    fun toggleMic() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        hasMicPermission = granted
        if (!granted) {
            micPermLauncher.launch(
                arrayOf(
                    Manifest.permission.RECORD_AUDIO,
                    Manifest.permission.READ_CONTACTS,
                    Manifest.permission.CALL_PHONE,
                ),
            )
            return
        }
        if (isAssistantSleeping) {
            viewModel.wakeUpAssistant(speakGreeting = true)
            handsFreeFallbackActive = true
            vadAudioFailed = false
            consecutiveSpeechErrors = 0
            emptyTimeoutStreak = 0
            isRecognizerSessionOpen = false
            if (hasSystemRecognizer && !forceGeminiAudioStt) useVadMode = false
            if (!useLiveRealtime && !useVadMode) {
                scheduleRecognizerRestart(120L)
            }
            return
        }
        if (useLiveRealtime && (liveState == LiveConnectionState.LISTENING || liveState == LiveConnectionState.CONNECTING)) {
            viewModel.toggleLiveVoiceOrMic()
            return
        }
        if (isSpeaking) {
            viewModel.engineHub.stopSpeaking()
            handsFreeFallbackActive = true
            emptyTimeoutStreak = 0
            isRecognizerSessionOpen = false
            if (!useLiveRealtime && !useVadMode) {
                scheduleRecognizerRestart(90L)
            }
        } else if (isListeningFallback || handsFreeFallbackActive) {
            restartDebounceJob?.cancel()
            partialAutoCommitJob?.cancel()
            handsFreeFallbackActive = false
            viewModel.stopLiveSession()
            runCatching { speechRecognizer?.stopListening() }
            runCatching { speechRecognizer?.cancel() }
            isRecognizerStarting = false
            isListeningFallback = false
            isRecognizerSessionOpen = false
            setSystemBeepStreamsMuted(false)
        } else {
            handsFreeFallbackActive = true
            vadAudioFailed = false
            consecutiveSpeechErrors = 0
            emptyTimeoutStreak = 0
            isRecognizerSessionOpen = false
            if (hasSystemRecognizer && !forceGeminiAudioStt) useVadMode = false
            if (useLiveRealtime) {
                viewModel.startLiveAutoListenIfReady()
            } else if (!useVadMode) {
                startFallbackVoiceListen()
            }
        }
    }

    val greeting = remember {
        val hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hr in 5..11 -> "Good morning,"
            hr in 12..16 -> "Good afternoon,"
            hr in 17..21 -> "Good evening,"
            hr >= 22 -> "Good night,"
            else -> "Up late,"
        }
    }

    val voiceLabel = config.personaVoice.substringAfter("_", "Sulafat")
    val activeRemindersCount = reminders.count { !it.completed }

    val brainBadge = when {
        provider == AiProviderPreset.GEMINI_DIRECT && config.geminiApiKey.isNotBlank() -> "Gemini Active"
        provider == AiProviderPreset.GEMINI_DIRECT -> "Add Key"
        provider == AiProviderPreset.FIREBASE_CLOUD -> "Diya Cloud"
        else -> provider.title.substringBefore(" ")
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        scrimColor = DiyaScrim,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = DiyaSurface,
                drawerContentColor = DiyaTextPrimary,
                drawerShape = RoundedCornerShape(topEnd = DiyaTokens.SheetRadius, bottomEnd = DiyaTokens.SheetRadius),
                modifier = Modifier
                    .fillMaxWidth(0.80f)
                    .fillMaxHeight(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            DiyaPearlAvatar(size = 46.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = config.assistantName.uppercase(),
                                    style = MaterialTheme.typography.titleLarge,
                                    letterSpacing = 1.0.sp,
                                    color = DiyaTextPrimary,
                                )
                                Text(
                                    text = "$voiceLabel • $brainBadge",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DiyaGoldDeep,
                                )
                            }
                        }
                        IconButton(onClick = { scope.launch { drawerState.close() } }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close Menu", tint = DiyaTextSecondary)
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    DiyaHeroBannerCard(
                        imageRes = R.drawable.img_diya_hero_gold_1797741776172,
                        eyebrow = "Luxury AI",
                        title = "Command Center",
                        subtitle = "Studios, automation & cloud memory",
                    )

                    HorizontalDivider(color = DiyaDividerColor, modifier = Modifier.padding(vertical = 10.dp))

                    DiyaSectionLabel("AI STUDIOS")
                    DrawerBoldItem(
                        icon = Icons.Rounded.Code,
                        title = "Website & Code Studio",
                        subtitle = "HTML • React • Node.js",
                        testTag = "drawer_web_studio",
                    ) {
                        scope.launch { drawerState.close() }
                        viewModel.openWebStudio()
                    }
                    DrawerBoldItem(
                        icon = Icons.Rounded.DownloadForOffline,
                        title = "Video Downloader",
                        subtitle = "YouTube • IG • FB • Any Link",
                        testTag = "drawer_video_downloader",
                    ) {
                        scope.launch { drawerState.close() }
                        viewModel.openVideoDownloader()
                    }
                    DrawerBoldItem(
                        icon = Icons.Rounded.Language,
                        title = "Smart AI Browser",
                        subtitle = "Search & AI Read",
                        testTag = "drawer_smart_browser",
                    ) {
                        scope.launch { drawerState.close() }
                        viewModel.openBrowser("https://www.google.com")
                    }
                    DrawerBoldItem(
                        icon = Icons.Rounded.Campaign,
                        title = "Marketing Lab",
                        subtitle = "Ads • Reels • SEO",
                        testTag = "drawer_marketing",
                    ) {
                        scope.launch { drawerState.close() }
                        viewModel.openMarketingHub()
                    }
                    DrawerBoldItem(
                        icon = Icons.Rounded.AutoFixHigh,
                        title = "AI Image / ChatGPT",
                        subtitle = "Generate Photos",
                        testTag = "drawer_ai_image",
                    ) {
                        scope.launch { drawerState.close() }
                        showImageGenDialog = true
                    }

                    HorizontalDivider(color = DiyaDividerColor, modifier = Modifier.padding(vertical = 8.dp))

                    DiyaSectionLabel("PHONE & CONTROL")
                    DrawerBoldItem(
                        icon = Icons.Rounded.SmartToy,
                        title = "Phone Agent",
                        subtitle = "Autonomous AI Agent",
                        testTag = "drawer_phone_agent",
                    ) {
                        scope.launch { drawerState.close() }
                        showPhoneAgentDialog = true
                    }
                    DrawerBoldItem(
                        icon = Icons.Rounded.PhotoCamera,
                        title = "Screenshot & Analyze",
                        subtitle = "Read & explain screen",
                        testTag = "drawer_screenshot",
                    ) {
                        scope.launch { drawerState.close() }
                        viewModel.triggerScreenshot(analyze = true)
                    }
                    DrawerBoldItem(
                        icon = if (isScreenRecording) Icons.Rounded.RadioButtonChecked else Icons.Rounded.Videocam,
                        title = if (isScreenRecording) "Stop Recording" else "Screen Recording",
                        subtitle = "Saved to your Gallery",
                        testTag = "drawer_screen_record",
                    ) {
                        scope.launch { drawerState.close() }
                        viewModel.requestStartScreenRecording()
                    }
                    DrawerBoldItem(
                        icon = Icons.Rounded.Alarm,
                        title = "Morning Briefing",
                        subtitle = "6 AM Smart Analysis",
                        testTag = "drawer_morning_brief",
                    ) {
                        scope.launch { drawerState.close() }
                        viewModel.runWakeupBriefingAndSpeak()
                    }

                    HorizontalDivider(color = DiyaDividerColor, modifier = Modifier.padding(vertical = 8.dp))

                    DiyaSectionLabel("WORKSPACE")
                    DrawerBoldItem(
                        icon = Icons.AutoMirrored.Rounded.Chat,
                        title = "Diya Chat",
                        subtitle = "History & Text Mode",
                        testTag = "drawer_chat",
                    ) {
                        scope.launch { drawerState.close() }
                        onOpenChat()
                    }
                    DrawerBoldItem(
                        icon = Icons.Rounded.Psychology,
                        title = "Memory & Tasks",
                        subtitle = "Memories & Reminders",
                        testTag = "drawer_memory",
                    ) {
                        scope.launch { drawerState.close() }
                        onOpenMemory()
                    }
                    DrawerBoldItem(
                        icon = Icons.Rounded.Settings,
                        title = "Settings & API Key",
                        subtitle = "Voice • Theme • Keys",
                        testTag = "drawer_settings",
                    ) {
                        scope.launch { drawerState.close() }
                        onOpenSettings()
                    }
                }
            }
        },
    ) {
        DiyaLuxuryBackdrop(imageAlpha = 0.78f) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .align(Alignment.Center)
                    .padding(horizontal = DiyaTokens.ScreenPadding, vertical = 12.dp),
            ) {
                // Floating Glass Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = DiyaSurface.copy(alpha = 0.94f),
                            shadowElevation = 4.dp,
                            border = BorderStroke(1.dp, DiyaGoldBorder.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { scope.launch { drawerState.open() } }
                                .testTag("home_drawer_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Menu,
                                    contentDescription = "Open Diya Menu",
                                    tint = DiyaObsidian,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(DiyaTokens.PillRadius),
                            color = DiyaSurface.copy(alpha = 0.94f),
                            shadowElevation = 4.dp,
                            border = BorderStroke(1.dp, if (isListening || isSpeaking) DiyaGold else DiyaGoldBorder.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(RoundedCornerShape(DiyaTokens.PillRadius))
                                .clickable { onOpenSettings() },
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                DiyaPearlAvatar(size = 30.dp)
                                Text(
                                    text = "${config.assistantName} • $voiceLabel",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = DiyaTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (isListening || isSpeaking) DiyaGold else DiyaGoldBright),
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box {
                            Surface(
                                shape = CircleShape,
                                color = DiyaSurface.copy(alpha = 0.94f),
                                shadowElevation = 4.dp,
                                border = BorderStroke(1.dp, DiyaGoldBorder.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { showStudioQuickMenu = true }
                                    .testTag("home_more_menu_button"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "Studios & Video Downloader Menu",
                                        tint = DiyaObsidian,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showStudioQuickMenu,
                                onDismissRequest = { showStudioQuickMenu = false },
                                modifier = Modifier.background(DiyaSurface),
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Website & Code Studio", color = DiyaTextPrimary, fontWeight = FontWeight.SemiBold) },
                                    leadingIcon = { Icon(Icons.Rounded.Code, contentDescription = null, tint = DiyaGoldDeep) },
                                    onClick = {
                                        showStudioQuickMenu = false
                                        viewModel.openWebStudio()
                                    },
                                    modifier = Modifier.testTag("more_menu_web_studio"),
                                )
                                DropdownMenuItem(
                                    text = { Text("Video Downloader", color = DiyaGoldDeep, fontWeight = FontWeight.Bold) },
                                    leadingIcon = { Icon(Icons.Rounded.DownloadForOffline, contentDescription = null, tint = DiyaGoldDeep) },
                                    onClick = {
                                        showStudioQuickMenu = false
                                        viewModel.openVideoDownloader()
                                    },
                                    modifier = Modifier.testTag("more_menu_video_downloader"),
                                )
                                DropdownMenuItem(
                                    text = { Text("Smart AI Browser", color = DiyaTextPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.Language, contentDescription = null, tint = DiyaTextSecondary) },
                                    onClick = {
                                        showStudioQuickMenu = false
                                        viewModel.openBrowser("https://www.google.com")
                                    },
                                    modifier = Modifier.testTag("more_menu_browser"),
                                )
                                DropdownMenuItem(
                                    text = { Text("Marketing Lab", color = DiyaTextPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.Campaign, contentDescription = null, tint = DiyaTextSecondary) },
                                    onClick = {
                                        showStudioQuickMenu = false
                                        viewModel.openMarketingHub()
                                    },
                                    modifier = Modifier.testTag("more_menu_marketing"),
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = DiyaSurface.copy(alpha = 0.94f),
                            shadowElevation = 4.dp,
                            border = BorderStroke(1.dp, DiyaBorder),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = "Scan image",
                                    tint = DiyaObsidian,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = DiyaSurface.copy(alpha = 0.94f),
                            shadowElevation = 4.dp,
                            border = BorderStroke(1.dp, DiyaBorder),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { onOpenSettings() },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "Settings",
                                    tint = DiyaObsidian,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Greeting + Status Pills
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "$greeting ${config.userDisplayName}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = DiyaTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HomeMiniStatPill(
                            label = "Voice",
                            value = if (config.mayaFullDuplexLive) "Instant" else "Standard",
                            modifier = Modifier.weight(1f),
                            onClick = { viewModel.saveMayaFullDuplexLive(!config.mayaFullDuplexLive) },
                        )
                        HomeMiniStatPill(
                            label = "Tasks",
                            value = if (activeRemindersCount == 0) "Clear" else "$activeRemindersCount due",
                            modifier = Modifier.weight(1f),
                            onClick = onOpenMemory,
                        )
                        HomeMiniStatPill(
                            label = "Brain",
                            value = brainBadge,
                            modifier = Modifier.weight(1.15f),
                            onClick = onOpenApiKeySettings,
                        )
                    }
                    com.example.ui.components.DiyaUpdateBanner(
                        status = updateStatus,
                        onClick = { viewModel.openUpdateDialog() },
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }

                Spacer(Modifier.weight(0.55f))

                // Interactive Holographic Orb (gradients intentionally preserved inside OrbVisualizer)
                OrbVisualizer(
                    orbStyle = orbStyle,
                    orbTheme = orbTheme,
                    isListening = liveUserSpeaking || isUserSpeakingDuringPlayback || isListening || (handsFreeFallbackActive && !isSpeaking && !isSending && !liveMuted),
                    isSpeaking = isSpeaking,
                    isThinking = isSending || liveState == LiveConnectionState.CONNECTING,
                    amplitude = when {
                        liveAmplitude > 0.02f -> liveAmplitude
                        isSpeaking -> 0.55f
                        else -> micRms
                    },
                    size = 226.dp,
                    onClick = { toggleMic() },
                    modifier = Modifier.testTag("home_orb_button"),
                )

                Spacer(Modifier.height(12.dp))

                val isOrbActive = !isAssistantSleeping && (liveUserSpeaking || isUserSpeakingDuringPlayback || isSpeaking || isListening || isSending || liveState == LiveConnectionState.CONNECTING)
                Text(
                    text = when {
                        isAssistantSleeping -> "STANDBY • SAY 'HEY ${config.assistantName.uppercase()}'"
                        pendingReplyNotif != null && !isSpeaking && !isSending ->
                            "SPEAK REPLY: ${pendingReplyNotif!!.title.uppercase()} (OR 'SKIP')"
                        liveUserSpeaking || isUserSpeakingDuringPlayback -> "LISTENING…"
                        isSpeaking && (ttsActuallyPlaying || liveSpeaking) -> "SPEAKING…"
                        isSpeaking -> "PREPARING…"
                        liveState == LiveConnectionState.CONNECTING -> "CONNECTING VOICE…"
                        liveMuted -> "MIC MUTED (TAP TO SPEAK)"
                        isSending && streamingPreview.isNotBlank() -> "SPEAKING…"
                        isSending -> "${config.assistantName.uppercase()} IS THINKING…"
                        !hasMicPermission -> "ALLOW MIC (TAP ORB)"
                        isListening || handsFreeFallbackActive -> "LISTENING…"
                        else -> "TAP OR SPEAK…"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = when {
                        isAssistantSleeping -> DiyaTextTertiary
                        pendingReplyNotif != null -> DiyaGoldBright
                        isOrbActive -> DiyaGold
                        else -> DiyaTextSecondary
                    },
                )

                Spacer(Modifier.height(12.dp))

                // Live Transcript / Reply Card
                val liveDisplayText = when {
                    activeError != null -> activeError
                    isSending && streamingPreview.isNotBlank() -> streamingPreview
                    !statusBanner.isNullOrBlank() -> statusBanner!!
                    else -> lastReply
                }
                AnimatedVisibility(
                    visible = liveUserTranscript.isNotBlank() || liveDisplayText.isNotBlank(),
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Surface(
                        shape = RoundedCornerShape(DiyaTokens.BubbleRadius),
                        color = DiyaSurface.copy(alpha = 0.94f),
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.dp, if (activeError != null) DiyaError.copy(alpha = 0.35f) else DiyaGoldBorder.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(
                                elevation = 12.dp,
                                shape = RoundedCornerShape(DiyaTokens.BubbleRadius),
                                ambientColor = DiyaShadowWarm,
                                spotColor = DiyaShadowWarm,
                            ),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (liveUserTranscript.isNotBlank()) {
                                Text(
                                    text = "LIVE VOICE",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DiyaTextTertiary,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = liveUserTranscript,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DiyaTextPrimary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (liveDisplayText.isNotBlank()) Spacer(Modifier.height(8.dp))
                            }
                            if (liveDisplayText.isNotBlank()) {
                                Text(
                                    text = liveDisplayText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = when {
                                        activeError != null -> DiyaError
                                        liveUserTranscript.isNotBlank() -> DiyaTextSecondary
                                        else -> DiyaTextPrimary
                                    },
                                    textAlign = TextAlign.Center,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (!lastActionNote.isNullOrBlank() && activeError == null) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = lastActionNote!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DiyaTextTertiary,
                                    textAlign = TextAlign.Center,
                                )
                                val needsCallPerm = lastActionNote!!.contains("Contacts permission", ignoreCase = true) ||
                                    lastActionNote!!.contains("Phone Call permission", ignoreCase = true) ||
                                    lastActionNote!!.contains("Answer / Cut Call", ignoreCase = true) ||
                                    lastActionNote!!.contains("Answer / End Call", ignoreCase = true)
                                if (needsCallPerm) {
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(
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
                                                micPermLauncher.launch(req)
                                            },
                                            modifier = Modifier.testTag("home_allow_contacts_call_btn"),
                                        ) {
                                            Text("Allow Contacts & Call", color = DiyaGoldDeep, fontWeight = FontWeight.SemiBold)
                                        }
                                        TextButton(
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                            data = Uri.fromParts("package", context.packageName, null)
                                                        },
                                                    )
                                                }
                                            },
                                        ) {
                                            Text("App Info", color = DiyaTextSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Live Incoming / Active Call Quick Control Bar
                AnimatedVisibility(
                    visible = callSnapshot.phase != com.example.automation.CallPhase.IDLE,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(DiyaTokens.BubbleRadius),
                        color = DiyaObsidian.copy(alpha = 0.96f),
                        shadowElevation = 8.dp,
                        border = BorderStroke(1.dp, DiyaGoldBright),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .testTag("home_active_call_bar"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = when (callSnapshot.phase) {
                                    com.example.automation.CallPhase.RINGING ->
                                        "Incoming Call: ${callSnapshot.displayName.ifBlank { callSnapshot.number.ifBlank { "Unknown" } }}"
                                    com.example.automation.CallPhase.OFFHOOK ->
                                        (if (callSnapshot.autoAnswered) "Auto-Call Active: " else "On Call: ") +
                                            callSnapshot.displayName.ifBlank { callSnapshot.number.ifBlank { "Active" } }
                                    else -> ""
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = DiyaGoldBright,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            ) {
                                if (callSnapshot.phase == com.example.automation.CallPhase.RINGING) {
                                    Button(
                                        onClick = { viewModel.answerIncomingCall() },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF1F9D55),
                                            contentColor = Color.White,
                                        ),
                                        modifier = Modifier.testTag("call_answer_btn"),
                                    ) {
                                        Text("Answer")
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { viewModel.toggleSpeakerphone() },
                                        modifier = Modifier.testTag("call_speaker_btn"),
                                    ) {
                                        Text(
                                            text = if (callSnapshot.isSpeakerOn) "Speaker ON" else "Speaker",
                                            color = if (callSnapshot.isSpeakerOn) DiyaGoldBright else Color.White,
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.toggleCallMute() },
                                        modifier = Modifier.testTag("call_mute_btn"),
                                    ) {
                                        Text(
                                            text = if (callSnapshot.isMuted) "Muted" else "Mute",
                                            color = if (callSnapshot.isMuted) DiyaGoldBright else Color.White,
                                        )
                                    }
                                }
                                Button(
                                    onClick = { viewModel.endOrRejectActiveCall() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = DiyaError,
                                        contentColor = Color.White,
                                    ),
                                    modifier = Modifier.testTag("call_end_btn"),
                                ) {
                                    Text(if (callSnapshot.phase == com.example.automation.CallPhase.RINGING) "Decline" else "End Call")
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(0.65f))

                // Live Stopwatch & Countdown Timer Pill (when active)
                AnimatedVisibility(visible = stopwatchRunning || stopwatchElapsedMs > 0L || timerActive) {
                    Surface(
                        shape = RoundedCornerShape(DiyaTokens.CardRadius),
                        color = DiyaSurface,
                        border = BorderStroke(1.dp, DiyaBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (stopwatchRunning || stopwatchElapsedMs > 0L) {
                                val totalTenths = stopwatchElapsedMs / 100L
                                val mins = (totalTenths / 600L)
                                val secs = (totalTenths / 10L) % 60L
                                val tenths = totalTenths % 10L
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = DiyaGold, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "%02d:%02d.%d".format(mins, secs, tenths),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontFamily = JetBrainsMonoFont,
                                            color = DiyaTextPrimary,
                                        )
                                        if (stopwatchLaps.isNotEmpty()) {
                                            Text(
                                                text = "Laps: ${stopwatchLaps.size}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = DiyaTextSecondary,
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { if (stopwatchRunning) viewModel.stopStopwatch() else viewModel.startStopwatch() }) {
                                            Icon(
                                                imageVector = if (stopwatchRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = "Pause/Resume Stopwatch",
                                                tint = DiyaTextPrimary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        IconButton(onClick = { viewModel.lapStopwatch() }) {
                                            Icon(Icons.Rounded.Flag, contentDescription = "Lap", tint = DiyaTextSecondary, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { viewModel.resetStopwatch() }) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Reset", tint = DiyaTextSecondary, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                            if (timerActive) {
                                val m = timerRemainingSec / 60
                                val s = timerRemainingSec % 60
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(Icons.Rounded.Alarm, contentDescription = null, tint = DiyaGold, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "$timerLabel • %02d:%02d".format(m, s),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontFamily = JetBrainsMonoFont,
                                            color = DiyaTextPrimary,
                                        )
                                    }
                                    IconButton(onClick = { viewModel.cancelInAppTimer() }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Cancel Timer", tint = DiyaTextSecondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick Action Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box {
                        DiyaChip(
                            label = config.preferredLanguage.ifBlank { "Auto" },
                            selected = true,
                            icon = Icons.Rounded.Language,
                            onClick = { showLangMenu = true },
                            modifier = Modifier.testTag("voice_lang_chip"),
                        )
                        DropdownMenu(
                            expanded = showLangMenu,
                            onDismissRequest = { showLangMenu = false },
                            modifier = Modifier.background(DiyaSurface),
                        ) {
                            VOICE_LANG_OPTIONS.forEach { option ->
                                val isSelected = config.preferredLanguage.equals(option.value, ignoreCase = true)
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.label,
                                            color = if (isSelected) DiyaGold else DiyaTextPrimary,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        )
                                    },
                                    trailingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Selected language",
                                                tint = DiyaGold,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    } else null,
                                    onClick = {
                                        showLangMenu = false
                                        langUnsupportedFallback = false
                                        consecutiveSpeechErrors = 0
                                        viewModel.saveIdentityAndVoice(preferredLanguage = option.value)
                                    },
                                    modifier = Modifier.testTag("voice_lang_opt_${option.value.lowercase()}"),
                                )
                            }
                        }
                    }
                    DiyaChip(
                        label = "Voice Note",
                        selected = false,
                        icon = Icons.Rounded.RecordVoiceOver,
                        onClick = { showVoiceNoteDialog = true },
                        modifier = Modifier.testTag("qa_whatsapp_voicenote"),
                    )
                    DiyaChip(
                        label = "Web Studio",
                        selected = false,
                        icon = Icons.Rounded.Code,
                        onClick = { viewModel.openWebStudio() },
                        modifier = Modifier.testTag("qa_web_studio"),
                    )
                    DiyaChip(
                        label = "Downloader",
                        selected = false,
                        icon = Icons.Rounded.DownloadForOffline,
                        onClick = { viewModel.openVideoDownloader() },
                        modifier = Modifier.testTag("qa_video_downloader"),
                    )
                    DiyaChip(
                        label = "Browser",
                        selected = false,
                        icon = Icons.Rounded.Language,
                        onClick = { viewModel.openBrowser("https://www.google.com") },
                        modifier = Modifier.testTag("qa_smart_browser"),
                    )
                    DiyaChip(
                        label = "Marketing",
                        selected = false,
                        icon = Icons.Rounded.Campaign,
                        onClick = { viewModel.openMarketingHub() },
                        modifier = Modifier.testTag("qa_marketing"),
                    )
                    DiyaChip(
                        label = "Screenshot",
                        selected = false,
                        icon = Icons.Rounded.PhotoCamera,
                        onClick = { viewModel.triggerScreenshot(analyze = true) },
                        modifier = Modifier.testTag("qa_screenshot"),
                    )
                    DiyaChip(
                        label = if (isScreenRecording) "Stop Rec" else "Record",
                        selected = isScreenRecording,
                        icon = if (isScreenRecording) Icons.Rounded.RadioButtonChecked else Icons.Rounded.Videocam,
                        onClick = { viewModel.requestStartScreenRecording() },
                        modifier = Modifier.testTag("qa_screen_record"),
                    )
                    DiyaChip(
                        label = "Music",
                        selected = false,
                        icon = Icons.Rounded.MusicNote,
                        onClick = { viewModel.sendHomeQuery("Play my favourite song ${config.favouriteSong}") },
                    )
                }

                Spacer(Modifier.height(10.dp))

                // Automatic Video Link Detection Floating Banner
                DetectedVideoLinkBanner(
                    detectedLink = detectedVideoLink,
                    onDownloadClick = { link ->
                        viewModel.openVideoDownloader(link.url, autoAnalyze = true)
                    },
                    onDismissClick = { link ->
                        viewModel.dismissDetectedVideoLink(link.url)
                    },
                    modifier = Modifier.padding(bottom = 8.dp),
                )

                // Attached image preview pill
                AnimatedVisibility(visible = attachedImageUri != null) {
                    Surface(
                        shape = RoundedCornerShape(DiyaTokens.ButtonRadius),
                        color = DiyaSurface,
                        border = BorderStroke(1.dp, DiyaBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = DiyaGold, modifier = Modifier.size(18.dp))
                                Text("Photo attached — ask a question", style = MaterialTheme.typography.bodySmall, color = DiyaTextPrimary)
                            }
                            IconButton(onClick = { attachedImageUri = null }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove photo", tint = DiyaTextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // Bottom Input + Mic Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = queryText,
                        onValueChange = {
                            queryText = it
                            viewModel.onQueryTextLinkCheck(it)
                        },
                        placeholder = {
                            Text(
                                text = "Speak or type to ${config.assistantName}…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = DiyaTextTertiary,
                            )
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = DiyaTextPrimary),
                        shape = RoundedCornerShape(DiyaTokens.InputRadius),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = DiyaSurface,
                            unfocusedContainerColor = DiyaSurface,
                            focusedTextColor = DiyaTextPrimary,
                            unfocusedTextColor = DiyaTextPrimary,
                            focusedBorderColor = DiyaGold,
                            unfocusedBorderColor = DiyaBorder,
                            cursorColor = DiyaGold,
                        ),
                        trailingIcon = {
                            if (queryText.isNotBlank() || attachedImageUri != null) {
                                IconButton(
                                    onClick = {
                                        val t = queryText
                                        val img = attachedImageUri
                                        queryText = ""
                                        attachedImageUri = null
                                        viewModel.sendHomeQuery(t, attachedImageUri = img)
                                    },
                                    modifier = Modifier.testTag("home_send_button"),
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = DiyaGold)
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (queryText.isNotBlank() || attachedImageUri != null) {
                                    val t = queryText
                                    val img = attachedImageUri
                                    queryText = ""
                                    attachedImageUri = null
                                    viewModel.sendHomeQuery(t, attachedImageUri = img)
                                }
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_query_input"),
                    )

                    val micActive = isListening || isSpeaking
                    Surface(
                        shape = CircleShape,
                        color = Color.Transparent,
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.5.dp, DiyaGoldBright),
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(
                                if (micActive) {
                                    Brush.linearGradient(listOf(DiyaGoldDeep, DiyaGold, DiyaGoldBright))
                                } else {
                                    Brush.linearGradient(listOf(DiyaObsidian, Color(0xFF282D3B)))
                                },
                            )
                            .clickable { toggleMic() }
                            .testTag("home_mic_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = when {
                                    isSpeaking -> Icons.Rounded.Stop
                                    isListening -> Icons.Rounded.GraphicEq
                                    else -> Icons.Rounded.Mic
                                },
                                contentDescription = "Speak to Diya",
                                tint = if (micActive) DiyaOnGold else DiyaGoldBright,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    // WhatsApp Voice Note Quick Composer Dialog
    if (showVoiceNoteDialog) {
        var targetContact by remember { mutableStateOf("") }
        var spokenMessage by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showVoiceNoteDialog = false },
            containerColor = DiyaSurface,
            shape = RoundedCornerShape(DiyaTokens.SheetRadius),
            title = { Text("Send WhatsApp Voice Note", style = MaterialTheme.typography.titleLarge, color = DiyaTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${config.assistantName} will generate a voice note and send it on WhatsApp.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DiyaTextSecondary,
                    )
                    DiyaTextField(
                        value = targetContact,
                        onValueChange = { targetContact = it },
                        label = "Recipient (Contact / Number)",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DiyaTextField(
                        value = spokenMessage,
                        onValueChange = { spokenMessage = it },
                        label = "Voice note message",
                        placeholder = "Hey, I'll be there in 10 minutes",
                        singleLine = false,
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                DiyaPrimaryButton(
                    text = "Send",
                    enabled = spokenMessage.isNotBlank(),
                    onClick = {
                        showVoiceNoteDialog = false
                        viewModel.sendWhatsAppVoiceNoteDirect(targetContact, spokenMessage)
                    },
                )
            },
            dismissButton = {
                DiyaSecondaryButton(text = "Cancel", onClick = { showVoiceNoteDialog = false })
            },
        )
    }

    // AI IMAGE & CHATGPT DIALOG
    if (showImageGenDialog) {
        var imgPrompt by remember { mutableStateOf("") }
        var preferChatGpt by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showImageGenDialog = false },
            containerColor = DiyaSurface,
            shape = RoundedCornerShape(DiyaTokens.SheetRadius),
            title = { Text("Generate AI Image", style = MaterialTheme.typography.titleLarge, color = DiyaTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DiyaChip(
                            label = "Diya Direct AI",
                            selected = !preferChatGpt,
                            onClick = { preferChatGpt = false },
                        )
                        DiyaChip(
                            label = "ChatGPT App",
                            selected = preferChatGpt,
                            onClick = { preferChatGpt = true },
                        )
                    }
                    DiyaTextField(
                        value = imgPrompt,
                        onValueChange = { imgPrompt = it },
                        label = "Describe the image",
                        placeholder = "A glowing futuristic motorcycle in Mumbai rain",
                        singleLine = false,
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                DiyaPrimaryButton(
                    text = "Generate",
                    enabled = imgPrompt.isNotBlank(),
                    onClick = {
                        showImageGenDialog = false
                        viewModel.triggerImageGeneration(imgPrompt, preferChatGptApp = preferChatGpt)
                    },
                )
            },
            dismissButton = {
                DiyaSecondaryButton(text = "Cancel", onClick = { showImageGenDialog = false })
            },
        )
    }

    // AUTONOMOUS PHONE CONTROL AGENT DIALOG
    if (showPhoneAgentDialog) {
        var goalText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPhoneAgentDialog = false },
            containerColor = DiyaSurface,
            shape = RoundedCornerShape(DiyaTokens.SheetRadius),
            title = { Text("Autonomous Phone Agent", style = MaterialTheme.typography.titleLarge, color = DiyaTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Describe the task — Diya will open apps, tap, type, and scroll for you.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DiyaTextSecondary,
                    )
                    DiyaTextField(
                        value = goalText,
                        onValueChange = { goalText = it },
                        label = "Task goal",
                        placeholder = "Open YouTube and play Kesariya",
                        singleLine = false,
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        DiyaChip(
                            label = "WhatsApp Msg",
                            selected = false,
                            onClick = { goalText = "Open WhatsApp, send hi to Rahul, and tap Send" },
                        )
                        DiyaChip(
                            label = "WhatsApp Call",
                            selected = false,
                            onClick = { goalText = "Open WhatsApp and place a voice call to Mom" },
                        )
                        DiyaChip(
                            label = "YouTube Search",
                            selected = false,
                            onClick = { goalText = "Open YouTube and search for Kesariya" },
                        )
                        DiyaChip(
                            label = "Ask ChatGPT",
                            selected = false,
                            onClick = { goalText = "Open ChatGPT and ask what the weather is today" },
                        )
                    }
                }
            },
            confirmButton = {
                DiyaPrimaryButton(
                    text = "Start",
                    enabled = goalText.isNotBlank(),
                    onClick = {
                        showPhoneAgentDialog = false
                        viewModel.triggerAutonomousPhoneTask(goalText)
                    },
                )
            },
            dismissButton = {
                DiyaSecondaryButton(text = "Cancel", onClick = { showPhoneAgentDialog = false })
            },
        )
    }

    // GENERATED IMAGE PREVIEW DIALOG
    generatedImagePreviewPath?.let { path ->
        val imgFile = remember(path) { File(path) }
        if (imgFile.exists()) {
            AlertDialog(
                onDismissRequest = { viewModel.clearGeneratedImagePreview() },
                containerColor = DiyaSurface,
                shape = RoundedCornerShape(DiyaTokens.SheetRadius),
                title = { Text("Image Ready", style = MaterialTheme.typography.titleLarge, color = DiyaTextPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AsyncImage(
                            model = imgFile,
                            contentDescription = "Generated AI image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                                .clip(RoundedCornerShape(14.dp)),
                        )
                        Text(
                            text = "Saved to Pictures/Diya in your Gallery.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DiyaTextSecondary,
                        )
                    }
                },
                confirmButton = {
                    DiyaPrimaryButton(
                        text = "Done",
                        onClick = { viewModel.clearGeneratedImagePreview() },
                    )
                },
            )
        }
    }

    // Smart Browser with AI Page Summarizer
    browserUrl?.let { url ->
        SmartBrowserDialog(
            initialUrl = url,
            viewModel = viewModel,
            onDismiss = { viewModel.closeBrowser() },
        )
    }

    // Website & Coding Studio (HTML / React / Node.js)
    if (showWebStudio) {
        WebStudioScreen(
            viewModel = viewModel,
            onDismiss = { viewModel.closeWebStudio() },
        )
    }

    // Marketing & Growth Lab
    if (showMarketingHub) {
        MarketingHubScreen(
            viewModel = viewModel,
            onDismiss = { viewModel.closeMarketingHub() },
        )
    }

    // Multi-Platform Video Downloader (YT, IG, FB, X, TikTok, Any Link)
    if (showVideoDownloader) {
        VideoDownloaderScreen(
            viewModel = viewModel,
            onDismiss = { viewModel.closeVideoDownloader() },
        )
    }
}

@Composable
private fun DrawerBoldItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(DiyaTokens.ButtonRadius),
        color = DiyaSurface,
        shadowElevation = 1.dp,
        border = BorderStroke(1.dp, DiyaBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DiyaTokens.ButtonRadius))
            .clickable { onClick() }
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DiyaIconBadge(icon = icon, active = false)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = DiyaTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = DiyaTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun HomeMiniStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(DiyaTokens.BubbleRadius),
        color = DiyaSurface.copy(alpha = 0.94f),
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, DiyaGoldBorder.copy(alpha = 0.5f)),
        modifier = modifier
            .clip(RoundedCornerShape(DiyaTokens.BubbleRadius))
            .clickable { onClick() },
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = DiyaGoldDeep,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = DiyaTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private data class VoiceLangOption(val value: String, val label: String)

private val VOICE_LANG_OPTIONS = listOf(
    VoiceLangOption("Auto", "Auto • All Languages"),
    VoiceLangOption("Maithili", "Maithili (मैथिली)"),
    VoiceLangOption("Nepali", "Nepali (नेपाली)"),
    VoiceLangOption("English", "English"),
    VoiceLangOption("Hindi", "Hindi (हिन्दी)"),
    VoiceLangOption("Hinglish", "Hinglish"),
    VoiceLangOption("Bengali", "Bengali (বাংলা)"),
    VoiceLangOption("Marathi", "Marathi (मराठी)"),
    VoiceLangOption("Tamil", "Tamil (தமிழ்)"),
    VoiceLangOption("Telugu", "Telugu (తెలుగు)"),
    VoiceLangOption("Japanese", "Japanese (日本語)"),
    VoiceLangOption("Spanish", "Spanish (Español)"),
)

private fun resolveSpeechLangTag(
    preferredLanguage: String,
    nepaliFallbackToHindi: Boolean = false,
): String = when {
    preferredLanguage.equals("English", ignoreCase = true) -> "en-IN"
    preferredLanguage.equals("Nepali", ignoreCase = true) -> if (nepaliFallbackToHindi) "hi-IN" else "ne-NP"
    preferredLanguage.equals("Maithili", ignoreCase = true) -> "hi-IN"
    preferredLanguage.equals("Bengali", ignoreCase = true) -> "bn-IN"
    preferredLanguage.equals("Marathi", ignoreCase = true) -> "mr-IN"
    preferredLanguage.equals("Tamil", ignoreCase = true) -> "ta-IN"
    preferredLanguage.equals("Telugu", ignoreCase = true) -> "te-IN"
    preferredLanguage.equals("Japanese", ignoreCase = true) -> "ja-JP"
    preferredLanguage.equals("Spanish", ignoreCase = true) -> "es-ES"
    else -> "hi-IN"
}

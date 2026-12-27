package com.example.ui

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.ai.DiyaAiEngine
import com.example.ai.DiyaLiveSession
import com.example.ai.LiveAskCallbacks
import com.example.ai.LiveConnectionState
import com.example.automation.CapturedNotification
import com.example.automation.DiyaAccessibilityService
import com.example.automation.DiyaActionExecutor
import com.example.automation.DiyaNotificationListener
import com.example.automation.DiyaScreenRecordService
import com.example.data.AiProviderPreset
import com.example.data.AiRouteMode
import com.example.data.BundledModelAsset
import com.example.data.ChatMessage
import com.example.data.CustomServerFormat
import com.example.data.DetectedVideoLink
import com.example.data.DiyaActionPlan
import com.example.data.DiyaRepository
import com.example.data.DownloadedMediaItem
import com.example.data.LocalAppConfig
import com.example.data.LocalServerPreferences
import com.example.data.MarketingCampaignResult
import com.example.data.MemoryItem
import com.example.data.NativeEngineStatus
import com.example.data.OrbStyle
import com.example.data.OrbTheme
import com.example.data.PersonaMode
import com.example.data.ReminderItem
import com.example.data.ReminderRepeat
import com.example.data.ServerTestResult
import com.example.data.TtsEngineMode
import com.example.data.UserProfile
import com.example.data.VideoAnalysisResult
import com.example.data.VideoDownloadProgress
import com.example.data.VideoQualityOption
import com.example.data.VoiceAssetInfo
import com.example.data.VoiceMacro
import com.example.data.WebBuildProgress
import com.example.data.WebProject
import com.example.data.WebStack
import com.example.engines.NativeEngineHub
import com.example.media.DiyaVideoDownloader
import com.example.voice.DiyaForegroundService
import com.example.voice.DiyaWakeSleepHelper
import com.example.voice.ReminderReceiver
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class DiyaViewModel(
    private val repository: DiyaRepository,
    private val aiEngine: DiyaAiEngine,
    val engineHub: NativeEngineHub,
    private val actionExecutor: DiyaActionExecutor,
    private val localPrefs: LocalServerPreferences,
    private val appContext: Context,
) : ViewModel() {

    private val _signedInUserId = MutableStateFlow(Firebase.auth.currentUser?.uid)
    val signedInUserId: StateFlow<String?> = _signedInUserId.asStateFlow()

    val config: StateFlow<LocalAppConfig> = localPrefs.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), LocalAppConfig())

    val memories: StateFlow<List<MemoryItem>> = _signedInUserId
        .flatMapLatest { uid ->
            if (uid != null) {
                repository.observeMemories(uid).catch { emit(emptyList()) }
            } else {
                localPrefs.localMemoriesFlow
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val macros: StateFlow<List<VoiceMacro>> = _signedInUserId
        .flatMapLatest { uid ->
            if (uid != null) {
                repository.observeMacros(uid).catch { emit(emptyList()) }
            } else {
                localPrefs.localMacrosFlow
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val reminders: StateFlow<List<ReminderItem>> = _signedInUserId
        .flatMapLatest { uid ->
            if (uid != null) {
                repository.observeReminders(uid).catch { emit(emptyList()) }
            } else {
                localPrefs.localRemindersFlow
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val messages: StateFlow<List<ChatMessage>> = _signedInUserId
        .flatMapLatest { uid ->
            if (uid != null) {
                repository.observeMessages(uid).catch { emit(emptyList()) }
            } else {
                localPrefs.localMessagesFlow
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _streamingPreview = MutableStateFlow("")
    val streamingPreview: StateFlow<String> = _streamingPreview.asStateFlow()

    private val _lastReply = MutableStateFlow("")
    val lastReply: StateFlow<String> = _lastReply.asStateFlow()

    private val _lastActionNote = MutableStateFlow<String?>(null)
    val lastActionNote: StateFlow<String?> = _lastActionNote.asStateFlow()

    private val _assistantError = MutableStateFlow<String?>(null)
    val assistantError: StateFlow<String?> = _assistantError.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _browserUrl = MutableStateFlow<String?>(null)
    val browserUrl: StateFlow<String?> = _browserUrl.asStateFlow()

    private val _serverTestState = MutableStateFlow<ServerTestResult?>(null)
    val serverTestState: StateFlow<ServerTestResult?> = _serverTestState.asStateFlow()

    private val _isTestingServer = MutableStateFlow(false)
    val isTestingServer: StateFlow<Boolean> = _isTestingServer.asStateFlow()

    private val _diagnosticReport = MutableStateFlow<String?>(null)
    val diagnosticReport: StateFlow<String?> = _diagnosticReport.asStateFlow()

    private val _nativeStatuses = MutableStateFlow<List<NativeEngineStatus>>(emptyList())
    val nativeStatuses: StateFlow<List<NativeEngineStatus>> = _nativeStatuses.asStateFlow()

    private val _voiceCatalog = MutableStateFlow<List<VoiceAssetInfo>>(emptyList())
    val voiceCatalog: StateFlow<List<VoiceAssetInfo>> = _voiceCatalog.asStateFlow()

    private val _bundledModels = MutableStateFlow<List<BundledModelAsset>>(emptyList())
    val bundledModels: StateFlow<List<BundledModelAsset>> = _bundledModels.asStateFlow()

    private val _liveUserTranscript = MutableStateFlow("")
    val liveUserTranscript: StateFlow<String> = _liveUserTranscript.asStateFlow()

    private val _screenRecordPermissionEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val screenRecordPermissionEvents: SharedFlow<Unit> = _screenRecordPermissionEvents.asSharedFlow()

    private val _generatedImagePreviewPath = MutableStateFlow<String?>(null)
    val generatedImagePreviewPath: StateFlow<String?> = _generatedImagePreviewPath.asStateFlow()

    val isScreenRecording: StateFlow<Boolean> = DiyaScreenRecordService.isRecording

    // Website & Coding Studio State
    val webProjects: StateFlow<List<WebProject>> = localPrefs.localWebProjectsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _activeWebProject = MutableStateFlow<WebProject?>(null)
    val activeWebProject: StateFlow<WebProject?> = _activeWebProject.asStateFlow()

    private val _isGeneratingWeb = MutableStateFlow(false)
    val isGeneratingWeb: StateFlow<Boolean> = _isGeneratingWeb.asStateFlow()

    private val _webBuildProgress = MutableStateFlow(WebBuildProgress())
    val webBuildProgress: StateFlow<WebBuildProgress> = _webBuildProgress.asStateFlow()

    private val _webBuildError = MutableStateFlow<String?>(null)
    val webBuildError: StateFlow<String?> = _webBuildError.asStateFlow()

    private val _showWebStudio = MutableStateFlow(false)
    val showWebStudio: StateFlow<Boolean> = _showWebStudio.asStateFlow()

    // Marketing Studio State
    private val _marketingCampaign = MutableStateFlow<MarketingCampaignResult?>(null)
    val marketingCampaign: StateFlow<MarketingCampaignResult?> = _marketingCampaign.asStateFlow()

    private val _isGeneratingMarketing = MutableStateFlow(false)
    val isGeneratingMarketing: StateFlow<Boolean> = _isGeneratingMarketing.asStateFlow()

    private val _showMarketingHub = MutableStateFlow(false)
    val showMarketingHub: StateFlow<Boolean> = _showMarketingHub.asStateFlow()

    // Multi-Platform Video Downloader & Auto Link Detection State
    val downloadedMedia: StateFlow<List<DownloadedMediaItem>> = localPrefs.downloadedMediaFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _showVideoDownloader = MutableStateFlow(false)
    val showVideoDownloader: StateFlow<Boolean> = _showVideoDownloader.asStateFlow()

    private val _downloaderUrlInput = MutableStateFlow("")
    val downloaderUrlInput: StateFlow<String> = _downloaderUrlInput.asStateFlow()

    private val _isAnalyzingVideo = MutableStateFlow(false)
    val isAnalyzingVideo: StateFlow<Boolean> = _isAnalyzingVideo.asStateFlow()

    private val _videoAnalysisResult = MutableStateFlow<VideoAnalysisResult?>(null)
    val videoAnalysisResult: StateFlow<VideoAnalysisResult?> = _videoAnalysisResult.asStateFlow()

    private val _videoAnalysisError = MutableStateFlow<String?>(null)
    val videoAnalysisError: StateFlow<String?> = _videoAnalysisError.asStateFlow()

    private val _selectedVideoQuality = MutableStateFlow<VideoQualityOption?>(null)
    val selectedVideoQuality: StateFlow<VideoQualityOption?> = _selectedVideoQuality.asStateFlow()

    private val _videoDownloadProgress = MutableStateFlow(VideoDownloadProgress())
    val videoDownloadProgress: StateFlow<VideoDownloadProgress> = _videoDownloadProgress.asStateFlow()

    private val _detectedVideoLink = MutableStateFlow<DetectedVideoLink?>(null)
    val detectedVideoLink: StateFlow<DetectedVideoLink?> = _detectedVideoLink.asStateFlow()

    private val dismissedDetectedUrls = mutableSetOf<String>()
    private var videoAnalyzeJob: Job? = null
    private var videoDownloadJob: Job? = null

    // Smart Browser AI State
    private val _browserSummary = MutableStateFlow<String?>(null)
    val browserSummary: StateFlow<String?> = _browserSummary.asStateFlow()

    private val _isSummarizingPage = MutableStateFlow(false)
    val isSummarizingPage: StateFlow<Boolean> = _isSummarizingPage.asStateFlow()

    private val _pendingBrowseQuestion = MutableStateFlow<String?>(null)
    val pendingBrowseQuestion: StateFlow<String?> = _pendingBrowseQuestion.asStateFlow()

    private val _browserAgentStatus = MutableStateFlow<String?>(null)
    val browserAgentStatus: StateFlow<String?> = _browserAgentStatus.asStateFlow()

    private val _isBrowserAgentRunning = MutableStateFlow(false)
    val isBrowserAgentRunning: StateFlow<Boolean> = _isBrowserAgentRunning.asStateFlow()

    @Volatile
    private var browserAgentCancelRequested = false

    // Live In-App Stopwatch & Countdown Timer
    private val _stopwatchRunning = MutableStateFlow(false)
    val stopwatchRunning: StateFlow<Boolean> = _stopwatchRunning.asStateFlow()

    private val _stopwatchElapsedMs = MutableStateFlow(0L)
    val stopwatchElapsedMs: StateFlow<Long> = _stopwatchElapsedMs.asStateFlow()

    private val _stopwatchLaps = MutableStateFlow<List<Long>>(emptyList())
    val stopwatchLaps: StateFlow<List<Long>> = _stopwatchLaps.asStateFlow()

    private val _timerActive = MutableStateFlow(false)
    val timerActive: StateFlow<Boolean> = _timerActive.asStateFlow()

    private val _timerRemainingSec = MutableStateFlow(0)
    val timerRemainingSec: StateFlow<Int> = _timerRemainingSec.asStateFlow()

    private val _timerLabel = MutableStateFlow("Timer")
    val timerLabel: StateFlow<String> = _timerLabel.asStateFlow()

    private val _navigationEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val navigationEvents: SharedFlow<String> = _navigationEvents.asSharedFlow()

    private val _assistTriggerEvents = MutableSharedFlow<Long>(extraBufferCapacity = 4)
    val assistTriggerEvents: SharedFlow<Long> = _assistTriggerEvents.asSharedFlow()

    private var stopwatchJob: Job? = null
    private var stopwatchBaseMs: Long = 0L
    private var timerJob: Job? = null
    private var activeQueryJob: Job? = null
    private var activeAgentJob: Job? = null
    private var autoAnswerJob: Job? = null

    private val _isAgentRunning = MutableStateFlow(false)
    val isAgentRunning: StateFlow<Boolean> = _isAgentRunning.asStateFlow()

    val isAssistantSleeping: StateFlow<Boolean> = DiyaForegroundService.isSleeping
    val callState: StateFlow<com.example.automation.CallSnapshot> = com.example.automation.DiyaCallManager.callState

    private val appUpdater = com.example.update.DiyaAppUpdater(appContext, repository.firestoreDb)
    val updateStatus: StateFlow<com.example.update.UpdateStatus> = appUpdater.status
    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()

    private val _pendingReplyNotification = MutableStateFlow<CapturedNotification?>(null)
    val pendingReplyNotification: StateFlow<CapturedNotification?> = _pendingReplyNotification.asStateFlow()

    @Volatile
    private var pendingReplyAtMs: Long = 0L

    @Volatile
    private var pendingCallAtMs: Long = 0L

    @Volatile
    private var pendingCallIsWhatsApp: Boolean = false

    fun clearPendingReply() {
        _pendingReplyNotification.value = null
        pendingReplyAtMs = 0L
    }

    private fun clearPendingCall() {
        pendingCallAtMs = 0L
        pendingCallIsWhatsApp = false
    }

    fun wakeUpAssistant(speakGreeting: Boolean = true) {
        val wasSleeping = DiyaForegroundService.isSleeping.value
        DiyaForegroundService.setSleeping(false)
        _assistantError.value = null
        if (speakGreeting && wasSleeping) {
            val cfg = config.value
            val msg = if (cfg.preferredLanguage.equals("English", true)) {
                "I'm awake, ${cfg.userDisplayName}! Tell me what you need."
            } else {
                "Haan ${cfg.userDisplayName}, main jaag gayi! Bolo kya kaam hai?"
            }
            _lastReply.value = msg
            engineHub.playSfx(R.raw.sfx_turn_ping)
            engineHub.speak(
                text = msg,
                voiceId = cfg.personaVoice,
                ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
                preferredLanguage = cfg.preferredLanguage,
            )
        }
    }

    fun putAssistantToSleep(goodbyeText: String? = null) {
        val cfg = config.value
        val bye = goodbyeText?.takeIf { it.isNotBlank() } ?: if (cfg.preferredLanguage.equals("English", true)) {
            "Okay ${cfg.userDisplayName}, going to standby. Just say Hey ${cfg.assistantName} whenever you need me!"
        } else {
            "Theek hai ${cfg.userDisplayName}, main abhi ja rahi hoon. Jab zaroorat ho bas Hey ${cfg.assistantName} bol dena!"
        }
        _lastReply.value = bye
        _lastActionNote.value = "Standby • 'Hey ${cfg.assistantName}' bol kar jagao"
        clearPendingReply()
        DiyaForegroundService.setSleeping(true)
        engineHub.speak(
            text = bye,
            voiceId = cfg.personaVoice,
            ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
            preferredLanguage = cfg.preferredLanguage,
        )
    }

    fun navigateToTab(route: String) {
        _navigationEvents.tryEmit(route)
    }

    fun triggerAssistActivation() {
        DiyaForegroundService.setSleeping(false)
        _navigationEvents.tryEmit("home")
        _assistTriggerEvents.tryEmit(System.currentTimeMillis())
    }

    private var hasPlayedHomeGreeting = false
    fun consumeHomeGreetingNeeded(): Boolean {
        if (hasPlayedHomeGreeting) return false
        hasPlayedHomeGreeting = true
        return true
    }

    val liveSession: DiyaLiveSession = DiyaLiveSession(
        context = appContext,
        aiEngine = aiEngine,
        isExternalAudioSpeaking = { engineHub.isSpeakingOrEchoCooling() },
        onTranscriptUpdate = { userTx, diyaTx ->
            if (userTx != null && (!engineHub.isSpeakingOrEchoCooling() || !isLikelyEchoOfLastReply(userTx))) {
                _liveUserTranscript.value = userTx
            }
            if (diyaTx != null) {
                _assistantError.value = null
                _lastReply.value = diyaTx
            }
        },
        onTurnFinished = { userFinal, diyaFinal ->
            _liveUserTranscript.value = ""
            _assistantError.value = null
            val safeUserFinal = if (
                userFinal.isBlank() ||
                isLikelyEchoOfReply(userFinal, diyaFinal) ||
                isLikelyEchoOfReply(userFinal, _lastReply.value)
            ) "" else userFinal
            if (diyaFinal.isNotBlank()) _lastReply.value = diyaFinal
            viewModelScope.launch {
                val uid = _signedInUserId.value
                if (safeUserFinal.isNotBlank()) {
                    if (uid != null) repository.appendMessage("USER", safeUserFinal, "Live Voice")
                    else localPrefs.appendLocalMessage("USER", safeUserFinal, "Live Voice", null)
                }
                if (diyaFinal.isNotBlank()) {
                    if (uid != null) repository.appendMessage("ASSISTANT", diyaFinal, "Gemini Live", _lastActionNote.value)
                    else localPrefs.appendLocalMessage("ASSISTANT", diyaFinal, "Gemini Live", _lastActionNote.value)
                }
            }
        },
        onToolCall = { name, args ->
            executeLiveToolCall(name, args)
        },
    )

    val liveState: StateFlow<LiveConnectionState> = liveSession.connectionState
    val liveSpeaking: StateFlow<Boolean> = liveSession.isSpeaking
    val liveUserSpeaking: StateFlow<Boolean> = liveSession.isUserSpeaking
    val liveAmplitude: StateFlow<Float> = liveSession.amplitude
    val liveMuted: StateFlow<Boolean> = liveSession.isMuted
    val liveError: StateFlow<String?> = liveSession.liveError
    val liveFallbackNeeded: StateFlow<Boolean> = liveSession.fallbackToHandsFree

    private var lastWakeupScheduleKey: String = ""
    private var lastWarmedKeyHash: Int = 0
    private var lastWarmedVoice: String = ""
    private var lastWarmedLang: String = ""
    private var lastWarmedPersona: String = ""

    init {
        engineHub.setNeuralVoiceSynthesizer { text, voiceId, lang ->
            val key = config.value.geminiApiKey.trim()
            aiEngine.synthesizeGeminiNeuralVoice(key, text, voiceId, lang)
        }
        engineHub.setVoiceNoteNeuralSynthesizer { text, voiceId, lang ->
            val key = config.value.geminiApiKey.trim()
            aiEngine.synthesizeGeminiNeuralVoice(key, text, voiceId, lang, forVoiceNote = true)
        }
        engineHub.setNeuralVoiceStreamer { text, voiceId, lang, onChunk ->
            val key = config.value.geminiApiKey.trim()
            aiEngine.streamGeminiNeuralVoice(key, text, voiceId, lang, onChunk)
        }
        engineHub.setNeuralStreamCanceller {
            aiEngine.cancelActiveVoiceStream()
        }
        NativeEngineHub.setGlobalExternalStopHook {
            liveSession.interruptPlayback()
        }
        viewModelScope.launch {
            localPrefs.ensureLocalMacrosSeeded()
            localPrefs.ensureDefaultWebProjectSeeded()
            val list = localPrefs.localWebProjectsFlow.first()
            val realProject = list.firstOrNull { it.id != "default_omni_ai" }
            if (realProject != null && _activeWebProject.value == null) {
                _activeWebProject.value = realProject
            }
        }
        viewModelScope.launch {
            config.collect { cfg ->
                val cleanKey = cfg.geminiApiKey.trim()
                val personaKey = "${cfg.personaMode}:${cfg.customPersonaPrompt}"
                if (cleanKey.isNotEmpty() && (
                        cleanKey.hashCode() != lastWarmedKeyHash ||
                            cfg.personaVoice != lastWarmedVoice ||
                            cfg.preferredLanguage != lastWarmedLang ||
                            personaKey != lastWarmedPersona
                        )
                ) {
                    val keyChanged = cleanKey.hashCode() != lastWarmedKeyHash
                    lastWarmedKeyHash = cleanKey.hashCode()
                    lastWarmedVoice = cfg.personaVoice
                    lastWarmedLang = cfg.preferredLanguage
                    lastWarmedPersona = personaKey
                    viewModelScope.launch(Dispatchers.IO) {
                        val chatInstr = aiEngine.buildStableLiveChatInstruction(cfg, memories.value)
                        if (keyChanged) {
                            aiEngine.warmUpConnections(cleanKey, cfg.personaVoice, chatInstr)
                        } else {
                            aiEngine.warmUpVoiceSpeaker(cleanKey, cfg.personaVoice, chatInstr)
                        }
                    }
                }
                val key = "${cfg.wakeupEnabled}:${cfg.wakeupHour}:${cfg.wakeupMinute}"
                if (key != lastWakeupScheduleKey) {
                    lastWakeupScheduleKey = key
                    if (cfg.wakeupEnabled) {
                        ReminderReceiver.scheduleDailyWakeup(appContext, cfg.wakeupHour, cfg.wakeupMinute)
                    } else {
                        ReminderReceiver.cancelDailyWakeup(appContext)
                    }
                }
                if (cfg.autoCheckUpdates) {
                    appUpdater.startRealtimeCloudListener { info ->
                        maybeAutoPromptUpdate(info)
                    }
                } else {
                    appUpdater.stopRealtimeCloudListener()
                }
            }
        }
        viewModelScope.launch {
            ReminderReceiver.wakeupTriggeredFlow.collect {
                DiyaForegroundService.setSleeping(false)
                runWakeupBriefingAndSpeak()
            }
        }
        viewModelScope.launch {
            com.example.automation.DiyaCallManager.incomingCallEvents.collect { ev ->
                if (!DiyaForegroundService.isUiInForeground() && DiyaForegroundService.isRunning.value) return@collect
                val cfg = config.value
                val callerLabel = ev.displayName.ifBlank { ev.number.ifBlank { "Unknown" } }
                if (cfg.announceIncomingCalls) {
                    val announceText = if (cfg.autoAnswerCallsEnabled) {
                        "$callerLabel ka call aa raha hai. Main ${cfg.autoAnswerDelaySec} second me khud utha lungi — rokne ke liye call kaat do bolo."
                    } else {
                        "$callerLabel ka call aa raha hai. Kya utha loon ya kaat doon?"
                    }
                    _lastActionNote.value = "Incoming call: $callerLabel"
                    _statusBanner.value = "📞 Incoming call: $callerLabel"
                    engineHub.playSfx(R.raw.sfx_msg_pop)
                    engineHub.speak(
                        text = announceText,
                        voiceId = cfg.personaVoice,
                        ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
                        preferredLanguage = cfg.preferredLanguage,
                    )
                }
                if (cfg.autoAnswerCallsEnabled) {
                    autoAnswerJob?.cancel()
                    autoAnswerJob = viewModelScope.launch {
                        kotlinx.coroutines.delay(cfg.autoAnswerDelaySec.coerceIn(2, 20) * 1000L)
                        if (com.example.automation.DiyaCallManager.callState.value.phase != com.example.automation.CallPhase.RINGING) {
                            return@launch
                        }
                        val ansResult = com.example.automation.DiyaCallManager.answerCall(appContext, turnOnSpeaker = true)
                        _lastActionNote.value = ansResult
                        _statusBanner.value = ansResult
                        if (!com.example.automation.DiyaCallManager.wasLastAnswerSuccessful(ansResult)) {
                            return@launch
                        }
                        com.example.automation.DiyaCallManager.markAutoAnswered()
                        kotlinx.coroutines.delay(800L)
                        val greeting = cfg.autoAnswerGreeting.ifBlank {
                            "Namaste! Abhi ye busy hain, main Diya bol rahi hoon — bataiye kya zaroori baat hai?"
                        }
                        engineHub.speak(
                            text = greeting,
                            voiceId = cfg.personaVoice,
                            ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
                            preferredLanguage = cfg.preferredLanguage,
                        )
                        if (cfg.autoAnswerTalkBackEnabled) {
                            // Wait for greeting playback + echo cooldown before recording caller over loudspeaker
                            var waitedMs = 0L
                            while (engineHub.isSpeakingOrEchoCooling() && waitedMs < 12_000L) {
                                kotlinx.coroutines.delay(150L)
                                waitedMs += 150L
                            }
                            if (com.example.automation.DiyaCallManager.callState.value.phase == com.example.automation.CallPhase.OFFHOOK) {
                                val wav = com.example.voice.DiyaVadRecorder.captureSingleUtteranceWav(
                                    context = appContext,
                                    vadSensitivity = cfg.vadSensitivity,
                                    maxRecordMs = 8_000L,
                                    onAmplitude = {},
                                    shouldAbort = {
                                        com.example.automation.DiyaCallManager.callState.value.phase != com.example.automation.CallPhase.OFFHOOK
                                    },
                                )
                                if (wav != null && wav.size >= 2000 &&
                                    com.example.automation.DiyaCallManager.callState.value.phase == com.example.automation.CallPhase.OFFHOOK
                                ) {
                                    val res = aiEngine.transcribeAndReplyFromAudio(
                                        wavBytes = wav,
                                        config = cfg,
                                        memories = memories.value.take(4),
                                        macros = emptyList(),
                                        recentMessages = emptyList(),
                                    )
                                    val replyText = res?.second?.reply?.takeIf { it.isNotBlank() }
                                    if (replyText != null) {
                                        _lastReply.value = "Auto-Call Reply: $replyText"
                                        engineHub.speak(
                                            text = replyText,
                                            voiceId = cfg.personaVoice,
                                            ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
                                            preferredLanguage = cfg.preferredLanguage,
                                        )
                                        localPrefs.appendLocalMessage(
                                            "ASSISTANT",
                                            "📞 Auto-answered $callerLabel\nCaller: ${res.first}\nDiya: $replyText",
                                            "Auto-Call AI",
                                            callerLabel,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            DiyaNotificationListener.incomingMessages.collect { notif ->
                // NEVER speak notifications aloud while the phone screen is ON!
                // Silently cache replyable WhatsApp/IMO message only so user can voice-reply if they choose.
                if (notif.canReply && DiyaNotificationListener.isAllowedSpokenNotificationApp(notif.packageName, notif.appName)) {
                    _pendingReplyNotification.value = notif
                    pendingReplyAtMs = System.currentTimeMillis()
                }
            }
        }
        viewModelScope.launch {
            var callSyncJob: Job? = null
            com.example.automation.DiyaCallManager.callState.collect { snap ->
                if (snap.phase != com.example.automation.CallPhase.IDLE) {
                    if (callSyncJob?.isActive != true) {
                        callSyncJob = launch {
                            while (com.example.automation.DiyaCallManager.callState.value.phase != com.example.automation.CallPhase.IDLE) {
                                delay(1_200L)
                                com.example.automation.DiyaCallManager.syncWithSystemState(appContext)
                            }
                        }
                    }
                } else {
                    callSyncJob?.cancel()
                    callSyncJob = null
                    val banner = _statusBanner.value
                    if (banner != null && banner.startsWith("📞 Incoming call:")) {
                        _statusBanner.value = null
                    }
                }
            }
        }
        _signedInUserId.value?.let { uid -> onUserSignedIn(uid) }
        refreshEngineInventory()
        viewModelScope.launch {
            delay(1_800L)
            val cfg = config.first()
            val sinceLastMs = System.currentTimeMillis() - cfg.lastUpdateCheckMs
            if (cfg.autoCheckUpdates && sinceLastMs > 2 * 60_000L) {
                checkForAppUpdate(manual = false)
            }
        }
    }

    fun isLikelyEchoOfLastReply(spokenText: String): Boolean {
        val cfg = config.value
        if (DiyaWakeSleepHelper.isWakePhrase(spokenText, cfg.assistantName) ||
            DiyaWakeSleepHelper.isSleepPhrase(spokenText, cfg.assistantName)
        ) {
            return false
        }
        val elapsedMs = System.currentTimeMillis() - engineHub.lastSpeakEndedAtMs
        if (elapsedMs > 1_800L && !engineHub.isSpeakingOrEchoCooling()) return false
        val cNorm = spokenText.lowercase().replace(Regex("[^a-z0-9\\u0900-\\u097F\\s]"), " ").trim()
        val rNorm = _lastReply.value.lowercase().replace(Regex("[^a-z0-9\\u0900-\\u097F\\s]"), " ").trim()
        val cTokens = cNorm.split(Regex("\\s+")).filter { it.length >= 2 }
        // Ignore single trailing echo word picked up within 900ms of speaker finishing unless it's a valid command
        if (cTokens.size < 2) {
            return (elapsedMs <= 900L || engineHub.isSpeakingOrEchoCooling()) &&
                cNorm.length >= 3 &&
                cNorm in rNorm &&
                !DiyaWakeSleepHelper.looksLikeAssistantCommand(spokenText, cfg.assistantName)
        }
        return isLikelyEchoOfReply(spokenText, _lastReply.value)
    }

    private fun isLikelyEchoOfReply(candidate: String, referenceReply: String): Boolean {
        val cNorm = candidate.lowercase().replace(Regex("[^a-z0-9\\u0900-\\u097F\\s]"), " ").trim()
        val rNorm = referenceReply.lowercase().replace(Regex("[^a-z0-9\\u0900-\\u097F\\s]"), " ").trim()
        if (cNorm.length < 4 || rNorm.length < 4) return false
        val cTokens = cNorm.split(Regex("\\s+")).filter { it.length >= 2 }.toSet()
        val rTokens = rNorm.split(Regex("\\s+")).filter { it.length >= 2 }.toSet()
        if (cTokens.isEmpty() || rTokens.isEmpty()) return false
        if (cTokens.size >= 2 && cNorm in rNorm) return true
        val overlap = cTokens.intersect(rTokens).size.toFloat() / cTokens.size.toFloat()
        return cTokens.size >= 2 && overlap >= 0.62f
    }

    fun startLiveAutoListenIfReady() {
        liveSession.startIfReady(config.value, memories.value)
    }

    fun recoverLiveSessionIfReady() {
        val err = liveSession.liveError.value.orEmpty().lowercase()
        if ("invalid" in err || "unauthorized" in err) return
        liveSession.clearFallbackFlag()
        liveSession.startIfReady(config.value, memories.value)
    }

    fun toggleLiveVoiceOrMic() {
        when (liveSession.connectionState.value) {
            LiveConnectionState.LISTENING -> {
                if (liveSession.isSpeaking.value) {
                    liveSession.interruptPlayback()
                } else {
                    liveSession.toggleMute()
                }
            }
            LiveConnectionState.CONNECTING -> liveSession.stop()
            else -> {
                liveSession.clearFallbackFlag()
                liveSession.start(config.value, memories.value)
            }
        }
    }

    fun stopLiveSession() {
        liveSession.stop()
    }

    private suspend fun executeLiveToolCall(name: String, args: org.json.JSONObject): String {
        val cfg = config.value
        if (name == "web_search") {
            val query = args.optString("query").trim()
            if (query.isBlank()) return "Empty search query."
            _lastActionNote.value = "Searching web: $query"
            val webPlan = runCatching {
                aiEngine.askWithGoogleSearch(
                    query = query,
                    config = cfg,
                    memories = memories.value,
                    recentMessages = messages.value.takeLast(8),
                )
            }.getOrNull()
            if (webPlan != null && webPlan.reply.isNotBlank()) {
                val srcNames = webPlan.webSources.take(3).mapNotNull { it.title.takeIf { t -> t.isNotBlank() } }
                val srcNote = if (srcNames.isNotEmpty()) " (Sources: ${srcNames.joinToString(", ")})" else ""
                _lastActionNote.value = "Web Search complete"
                com.example.data.DiyaSessionMemory.recordAction("Searched '$query': ${webPlan.reply.take(240)}")
                return "${webPlan.reply}$srcNote"
            }
            return "Could not fetch live search results right now — answer briefly from your knowledge without opening a browser."
        }
        val plan = when (name) {
            "whatsapp_send_voice_note" -> DiyaActionPlan(
                reply = "",
                actionType = "WHATSAPP_SEND_VOICE_NOTE",
                actionTarget = args.optString("contact"),
                actionValue = args.optString("spoken_text"),
            )
            "whatsapp_send_message" -> DiyaActionPlan(
                reply = "",
                actionType = "WHATSAPP_SEND_MESSAGE",
                actionTarget = args.optString("contact"),
                actionValue = args.optString("message_text"),
            )
            "whatsapp_call" -> DiyaActionPlan(
                reply = "",
                actionType = "WHATSAPP_CALL",
                actionTarget = args.optString("contact"),
            )
            "whatsapp_read_messages" -> DiyaActionPlan(reply = "", actionType = "WHATSAPP_READ_MESSAGES")
            "play_music" -> DiyaActionPlan(reply = "", actionType = "PLAY_MUSIC", actionTarget = args.optString("song"))
            "torch_control" -> DiyaActionPlan(
                reply = "",
                actionType = if (args.optString("state").equals("off", true)) "TORCH_OFF" else "TORCH_ON",
            )
            "open_app" -> DiyaActionPlan(reply = "", actionType = "OPEN_APP", actionTarget = args.optString("app_name"))
            "save_memory" -> if (args.optString("kind").equals("reminder", true)) {
                DiyaActionPlan(
                    reply = "",
                    actionType = "ADD_REMINDER",
                    reminderTitle = args.optString("title"),
                    reminderMinutes = args.optString("value").toIntOrNull() ?: 10,
                )
            } else {
                DiyaActionPlan(
                    reply = "",
                    actionType = "SAVE_MEMORY",
                    memoryTitle = args.optString("title"),
                    memoryContent = args.optString("value").ifBlank { args.optString("content") },
                )
            }
            "add_reminder" -> DiyaActionPlan(
                reply = "",
                actionType = "ADD_REMINDER",
                reminderTitle = args.optString("title"),
                reminderMinutes = args.optString("minutes").toIntOrNull() ?: 10,
            )
            "add_rule" -> DiyaActionPlan(
                reply = "",
                actionType = "ADD_RULE",
                ruleText = args.optString("rule_text"),
            )
            "dial_number" -> DiyaActionPlan(reply = "", actionType = "DIAL_NUMBER", actionTarget = args.optString("target"))
            "answer_call" -> DiyaActionPlan(reply = "", actionType = "ANSWER_CALL")
            "end_call" -> DiyaActionPlan(reply = "", actionType = "END_CALL")
            "call_control" -> {
                val act = when (args.optString("action").trim().lowercase()) {
                    "speaker_on" -> "CALL_SPEAKER_ON"
                    "speaker_off" -> "CALL_SPEAKER_OFF"
                    "mute" -> "CALL_MUTE"
                    "unmute" -> "CALL_UNMUTE"
                    "auto_answer_on" -> "ENABLE_AUTO_ANSWER"
                    "auto_answer_off" -> "DISABLE_AUTO_ANSWER"
                    else -> "NONE"
                }
                DiyaActionPlan(reply = "", actionType = act)
            }
            "read_notifications" -> DiyaActionPlan(reply = "", actionType = "READ_NOTIFICATIONS")
            "take_screenshot" -> DiyaActionPlan(
                reply = "",
                actionType = "TAKE_SCREENSHOT",
                actionTarget = args.optString("mode", "save"),
            )
            "screen_record" -> DiyaActionPlan(
                reply = "",
                actionType = if (args.optString("state").equals("stop", true)) "STOP_SCREEN_RECORDING" else "START_SCREEN_RECORDING",
            )
            "autonomous_phone_task" -> DiyaActionPlan(
                reply = "",
                actionType = "AUTONOMOUS_PHONE_TASK",
                actionValue = args.optString("goal"),
            )
            "stop_task" -> DiyaActionPlan(
                reply = "",
                actionType = "STOP_TASK",
            )
            "go_back" -> DiyaActionPlan(
                reply = "",
                actionType = "GO_BACK",
            )
            "phone_ui_action" -> DiyaActionPlan(
                reply = "",
                actionType = "PHONE_UI_ACTION",
                actionTarget = args.optString("command"),
                actionValue = args.optString("target"),
            )
            "chatgpt_image" -> DiyaActionPlan(
                reply = "",
                actionType = "CHATGPT_IMAGE",
                actionValue = args.optString("prompt"),
            )
            "chatgpt_ask" -> DiyaActionPlan(
                reply = "",
                actionType = "CHATGPT_ASK",
                actionValue = args.optString("question"),
            )
            "generate_image" -> DiyaActionPlan(
                reply = "",
                actionType = "GENERATE_IMAGE",
                actionValue = args.optString("prompt"),
            )
            "run_macro" -> DiyaActionPlan(
                reply = "",
                actionType = "RUN_MACRO",
                actionTarget = args.optString("macro_name"),
                actionValue = args.optString("prompt"),
            )
            "set_wakeup_routine" -> DiyaActionPlan(
                reply = "",
                actionType = "SET_WAKEUP_ROUTINE",
                actionTarget = args.optString("time_hh_mm", "06:00"),
                actionValue = args.optString("custom_prompt"),
            )
            "run_wakeup_briefing" -> DiyaActionPlan(reply = "", actionType = "RUN_WAKEUP_ANALYSIS")
            "device_control" -> {
                val act = args.optString("action").uppercase()
                DiyaActionPlan(
                    reply = "",
                    actionType = when {
                        "TORCH_ON" in act || act == "FLASHLIGHT_ON" -> "TORCH_ON"
                        "TORCH_OFF" in act || act == "FLASHLIGHT_OFF" -> "TORCH_OFF"
                        "MUSIC" in act -> "PLAY_MUSIC"
                        "ALARM" in act -> "SET_ALARM"
                        "TIMER" in act -> "SET_TIMER"
                        "START_STOPWATCH" in act -> "START_STOPWATCH"
                        "STOP_STOPWATCH" in act -> "STOP_STOPWATCH"
                        "DIAL" in act -> "DIAL_NUMBER"
                        else -> "OPEN_APP"
                    },
                    actionTarget = args.optString("target"),
                    actionValue = args.optString("value"),
                )
            }
            "build_website" -> DiyaActionPlan(
                reply = "",
                actionType = "BUILD_WEBSITE",
                actionTarget = args.optString("stack").ifBlank { "HTML" },
                actionValue = args.optString("prompt").ifBlank { "Modern responsive business website" },
            )
            "ai_create" -> {
                val kind = args.optString("kind").lowercase()
                val promptVal = args.optString("prompt")
                DiyaActionPlan(
                    reply = "",
                    actionType = when (kind) {
                        "chatgpt_image" -> "CHATGPT_IMAGE"
                        "build_website", "website" -> "BUILD_WEBSITE"
                        "web_studio" -> if (promptVal.isNotBlank()) "BUILD_WEBSITE" else "OPEN_WEB_STUDIO"
                        "marketing" -> "OPEN_MARKETING_STUDIO"
                        "chat" -> "OPEN_CHAT_TAB"
                        "settings" -> "OPEN_SETTINGS_TAB"
                        else -> "GENERATE_IMAGE"
                    },
                    actionTarget = if (kind in listOf("web_studio", "build_website", "website")) "HTML" else "",
                    actionValue = promptVal,
                )
            }
            else -> DiyaActionPlan(reply = "")
        }
        val note = withContext(Dispatchers.Main) {
            handleActionPlan(plan, cfg, macros.value)
        } ?: "Done"
        _lastActionNote.value = note
        return note
    }

    fun onUserSignedIn(uid: String) {
        _signedInUserId.value = uid
        val user = Firebase.auth.currentUser
        viewModelScope.launch {
            repository.ensureUserSeeded(
                context = appContext,
                userId = uid,
                displayName = user?.displayName ?: config.value.userDisplayName,
                email = user?.email,
            )
            _statusBanner.value = "Google Cloud Sync connected!"
        }
    }

    fun signOutCloudSync() {
        Firebase.auth.signOut()
        _signedInUserId.value = null
        _statusBanner.value = "Cloud Sync disconnected (local mode active)."
    }

    fun refreshEngineInventory() {
        _nativeStatuses.value = engineHub.getNativeStatuses()
        _voiceCatalog.value = engineHub.loadVoiceCatalog()
        _bundledModels.value = engineHub.loadBundledModels()
    }

    fun playSfx(rawResId: Int) {
        engineHub.playSfx(rawResId)
    }

    fun playRawVoiceCue(rawResId: Int, onCompleted: (() -> Unit)? = null) {
        engineHub.playRawVoiceCue(rawResId, onCompleted)
    }

    fun startIntroBed() {
        engineHub.startIntroBed()
    }

    fun stopIntroBed() {
        engineHub.stopIntroBed()
    }

    fun playEntrySoundscape(rawResId: Int) {
        engineHub.playEntrySoundscape(rawResId)
    }

    fun stopEntrySoundscape() {
        engineHub.stopEntrySoundscape()
    }

    fun speakOfflineCue(text: String, preferredLanguage: String = config.value.preferredLanguage) {
        engineHub.speakOfflineCue(
            text = text,
            preferredLanguage = preferredLanguage,
            voiceId = config.value.personaVoice,
        )
    }

    /**
     * Plays the studio-baked Gemini Sulafat "Diya... Made by Shivam Baniya." clip.
     */
    fun playEntrySignatureVoiceIfReady() {
        engineHub.playRawVoiceCue(R.raw.entry_signature)
    }

    /**
     * Plays the NEW intro script in the studio-baked Gemini Sulafat voice.
     */
    fun playOnboardingIntroVoice(isEnglish: Boolean) {
        engineHub.playRawVoiceCue(if (isEnglish) R.raw.intro_film_en else R.raw.intro_film_hi)
    }

    /**
     * Plays the NEW Home greeting in the studio-baked Gemini Sulafat voice.
     */
    fun playHomeGreetingVoice(isEnglish: Boolean) {
        engineHub.playRawVoiceCue(if (isEnglish) R.raw.onb_en_home_hello else R.raw.onb_hi_home_hello)
    }

    fun speakLine(text: String) {
        val cfg = config.value
        engineHub.speak(
            text = text,
            voiceId = cfg.personaVoice,
            ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
            preferredLanguage = cfg.preferredLanguage,
        )
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            engineHub.stopIntroBed()
            engineHub.playSfx(R.raw.sfx_win)
            localPrefs.setOnboardingCompleted(true)
        }
    }

    fun replayOnboarding() {
        viewModelScope.launch {
            localPrefs.setOnboardingCompleted(false)
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
        _assistantError.value = null
    }

    fun updateLiveUserTranscript(text: String) {
        _liveUserTranscript.value = text
    }

    fun closeBrowser() {
        browserAgentCancelRequested = true
        _isBrowserAgentRunning.value = false
        _browserAgentStatus.value = null
        _browserUrl.value = null
        _browserSummary.value = null
        _pendingBrowseQuestion.value = null
    }

    fun openBrowser(urlOrQuery: String, autoQuestion: String? = null) {
        val raw = urlOrQuery.trim()
        val resolved = when {
            raw.isBlank() -> "https://www.google.com"
            raw.startsWith("http://") || raw.startsWith("https://") -> raw
            raw.contains(".") && !raw.contains(" ") -> "https://$raw"
            else -> "https://www.google.com/search?q=${Uri.encode(raw)}"
        }
        browserAgentCancelRequested = true
        _isBrowserAgentRunning.value = false
        _browserAgentStatus.value = null
        _browserSummary.value = null
        _pendingBrowseQuestion.value = autoQuestion
        _browserUrl.value = resolved
    }

    fun clearBrowserSummary() {
        _browserSummary.value = null
    }

    fun setBrowserAgentState(running: Boolean, status: String?) {
        _isBrowserAgentRunning.value = running
        _browserAgentStatus.value = status
        if (!running) {
            browserAgentCancelRequested = false
        }
    }

    fun requestStopBrowserAgent() {
        browserAgentCancelRequested = true
        _isBrowserAgentRunning.value = false
        _browserAgentStatus.value = "Rok diya."
    }

    fun isBrowserAgentCancelled(): Boolean = browserAgentCancelRequested

    fun beginBrowserAgentRun(initialStatus: String) {
        browserAgentCancelRequested = false
        _isBrowserAgentRunning.value = true
        _browserAgentStatus.value = initialStatus
    }

    fun setBrowserSummaryFromAgent(summary: String, speakResult: Boolean = true) {
        _browserSummary.value = summary
        _lastReply.value = summary
        if (speakResult) speakLine(summary)
    }

    suspend fun decideBrowserAgentStep(
        goal: String,
        url: String,
        title: String,
        domSnapshot: String,
        history: List<String>,
    ): org.json.JSONObject = aiEngine.decideNextBrowserStep(
        goal = goal,
        url = url,
        title = title,
        domSnapshot = domSnapshot,
        history = history,
        config = config.value,
    )

    fun consumePendingBrowseQuestion() {
        _pendingBrowseQuestion.value = null
    }

    fun summarizeOpenWebPage(url: String, pageText: String, question: String, speakResult: Boolean = true) {
        if (_isSummarizingPage.value) return
        _isSummarizingPage.value = true
        viewModelScope.launch {
            try {
                val summary = aiEngine.summarizeWebPageText(
                    url = url,
                    pageText = pageText,
                    question = question,
                    config = config.value,
                )
                _browserSummary.value = summary
                _lastReply.value = summary
                if (speakResult) {
                    speakLine(summary)
                }
            } catch (e: Exception) {
                _browserSummary.value = "Page summarize error: ${e.localizedMessage}"
            } finally {
                _isSummarizingPage.value = false
            }
        }
    }

    fun openWebStudio() {
        _showWebStudio.value = true
        _webBuildError.value = null
        viewModelScope.launch {
            localPrefs.ensureDefaultWebProjectSeeded()
            if (_activeWebProject.value?.id == "default_omni_ai") {
                _activeWebProject.value = null
            }
        }
    }

    fun closeWebStudio() {
        _showWebStudio.value = false
    }

    fun clearWebBuildError() {
        _webBuildError.value = null
    }

    fun selectWebProject(project: WebProject?) {
        _activeWebProject.value = project
        _webBuildError.value = null
    }

    fun deleteWebProject(id: String) {
        viewModelScope.launch {
            localPrefs.deleteWebProject(id)
            if (_activeWebProject.value?.id == id) {
                _activeWebProject.value = null
            }
        }
    }

    fun generateOrEditWebProject(prompt: String, stack: WebStack, isEdit: Boolean) {
        if (prompt.isBlank() || _isGeneratingWeb.value) return
        _isGeneratingWeb.value = true
        _showWebStudio.value = true
        _webBuildError.value = null
        val existingCandidate = if (isEdit) _activeWebProject.value?.takeIf { it.id != "default_omni_ai" } else null
        val effectiveIsEdit = existingCandidate != null
        val initialEnriched = aiEngine.enrichWebPrompt(prompt, stack, effectiveIsEdit)
        _webBuildProgress.value = WebBuildProgress(
            active = true,
            percent = 10,
            stageIndex = 0,
            stageTitle = "Internal Prompt Engine",
            detail = if (effectiveIsEdit) "Planning your targeted edit..." else "Analyzing your idea and designing a custom ${stack.label} site...",
            enrichedPrompt = initialEnriched,
            stackLabel = stack.label,
            isComplete = false,
        )
        viewModelScope.launch {
            var tickerJob: Job? = null
            try {
                val existing = existingCandidate
                val codingSubSteps = listOf(
                    "Designing hero layout & responsive grid...",
                    "Writing interactive components & state logic...",
                    "Styling typography, gradients & glass surfaces...",
                    "Wiring navigation, cards & micro-interactions...",
                )
                tickerJob = viewModelScope.launch {
                    delay(420L)
                    var tick = 0
                    while (_isGeneratingWeb.value) {
                        val cur = _webBuildProgress.value
                        if (cur.stageIndex == 1 && cur.percent < 74) {
                            _webBuildProgress.value = cur.copy(
                                percent = (cur.percent + 2).coerceAtMost(74),
                                detail = codingSubSteps[tick % codingSubSteps.size],
                            )
                            tick++
                        }
                        delay(380L)
                    }
                }
                val project = aiEngine.generateOrEditWebProject(
                    prompt = prompt,
                    stack = stack,
                    existingProject = existing,
                    config = config.value,
                    onProgress = { stageIdx, pct, title, detail, enriched ->
                        val prevPct = _webBuildProgress.value.percent
                        _webBuildProgress.value = WebBuildProgress(
                            active = true,
                            percent = maxOf(prevPct, pct).coerceIn(0, 100),
                            stageIndex = stageIdx,
                            stageTitle = title,
                            detail = detail,
                            enrichedPrompt = enriched,
                            stackLabel = stack.label,
                            isComplete = pct >= 100,
                        )
                    },
                )
                tickerJob.cancel()
                localPrefs.saveWebProject(project)
                _activeWebProject.value = project
                _webBuildProgress.value = _webBuildProgress.value.copy(
                    active = true,
                    percent = 100,
                    stageIndex = 4,
                    stageTitle = "Website Ready!",
                    detail = "${project.title} (${project.files.size} files) is now live!",
                    isComplete = true,
                )
                val note = "${project.title} (${WebStack.safeFrom(project.stack).label}) is ready!"
                _lastActionNote.value = note
                _statusBanner.value = note
                engineHub.playSfx(R.raw.sfx_turn_ping)
                speakLine(project.summary)
                delay(750L)
            } catch (e: CancellationException) {
                tickerJob?.cancel()
                throw e
            } catch (e: Exception) {
                tickerJob?.cancel()
                val errMsg = e.localizedMessage?.ifBlank { null }
                    ?: "Website generation failed. Check internet/API key and retry."
                _webBuildError.value = errMsg
                _assistantError.value = "Website Studio error: $errMsg"
            } finally {
                tickerJob?.cancel()
                _isGeneratingWeb.value = false
                _webBuildProgress.value = WebBuildProgress()
            }
        }
    }

    fun openMarketingHub() {
        _showMarketingHub.value = true
    }

    fun closeMarketingHub() {
        _showMarketingHub.value = false
    }

    fun openVideoDownloader(prefillUrl: String? = null, autoAnalyze: Boolean = true) {
        _showVideoDownloader.value = true
        val cleaned = prefillUrl?.let { DiyaVideoDownloader.extractBestVideoUrl(it) ?: it.trim() }
        if (!cleaned.isNullOrBlank()) {
            _downloaderUrlInput.value = cleaned
            _detectedVideoLink.value = null
            if (autoAnalyze) {
                analyzeVideoLink(cleaned)
            }
        }
    }

    fun closeVideoDownloader() {
        _showVideoDownloader.value = false
    }

    fun updateDownloaderUrlInput(raw: String) {
        _downloaderUrlInput.value = raw
        if (raw.isBlank()) {
            _videoAnalysisError.value = null
        }
    }

    fun selectVideoQuality(option: VideoQualityOption) {
        _selectedVideoQuality.value = option
    }

    fun inspectClipboardForVideoLink() {
        runCatching {
            val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            if (!cm.hasPrimaryClip()) return
            val raw = cm.primaryClip?.getItemAt(0)?.coerceToText(appContext)?.toString().orEmpty()
            val candidate = DiyaVideoDownloader.extractBestVideoUrl(raw) ?: return
            if (DiyaVideoDownloader.isAutoDetectableMediaUrl(candidate) && candidate !in dismissedDetectedUrls) {
                val platform = DiyaVideoDownloader.classifyPlatform(candidate)
                _detectedVideoLink.value = DetectedVideoLink(
                    url = candidate,
                    platform = platform,
                    sourceLabel = "Clipboard",
                )
            }
        }
    }

    fun onQueryTextLinkCheck(rawText: String) {
        val candidate = DiyaVideoDownloader.extractBestVideoUrl(rawText) ?: return
        if (DiyaVideoDownloader.isAutoDetectableMediaUrl(candidate) && candidate !in dismissedDetectedUrls) {
            _detectedVideoLink.value = DetectedVideoLink(
                url = candidate,
                platform = DiyaVideoDownloader.classifyPlatform(candidate),
                sourceLabel = "Pasted Link",
            )
        }
    }

    fun dismissDetectedVideoLink(url: String) {
        dismissedDetectedUrls.add(url)
        if (_detectedVideoLink.value?.url == url) {
            _detectedVideoLink.value = null
        }
    }

    fun analyzeVideoLink(rawUrl: String) {
        val cleaned = rawUrl.trim()
        if (cleaned.isBlank()) return
        val extracted = DiyaVideoDownloader.extractBestVideoUrl(cleaned) ?: cleaned
        _downloaderUrlInput.value = extracted
        _videoAnalysisError.value = null
        _videoAnalysisResult.value = null
        _selectedVideoQuality.value = null
        _isAnalyzingVideo.value = true

        videoAnalyzeJob?.cancel()
        videoAnalyzeJob = viewModelScope.launch {
            try {
                val result = DiyaVideoDownloader.analyzeUrl(extracted, appContext)
                _videoAnalysisResult.value = result
                _selectedVideoQuality.value = result.options.firstOrNull { it.isHighestRecommended }
                    ?: result.options.firstOrNull()
                _statusBanner.value = "${result.platform.displayName}: ${result.options.size} quality option(s) ready"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _videoAnalysisError.value = e.localizedMessage ?: "Failed to fetch video streams."
            } finally {
                _isAnalyzingVideo.value = false
            }
        }
    }

    fun startVideoDownload(analysis: VideoAnalysisResult, option: VideoQualityOption) {
        if (_videoDownloadProgress.value.active) return
        _videoAnalysisError.value = null
        videoDownloadJob?.cancel()
        videoDownloadJob = viewModelScope.launch {
            try {
                val saved = DiyaVideoDownloader.downloadVideo(
                    context = appContext,
                    analysis = analysis,
                    option = option,
                    onProgress = { progress ->
                        _videoDownloadProgress.value = progress
                    },
                )
                localPrefs.saveDownloadedMedia(saved)
                dismissedDetectedUrls.add(analysis.normalizedUrl)
                _videoDownloadProgress.value = VideoDownloadProgress()
                val note = "Saved ${saved.title} (${option.shortTag}) to Gallery!"
                _lastActionNote.value = note
                _statusBanner.value = note
                engineHub.playSfx(R.raw.sfx_turn_ping)
            } catch (_: CancellationException) {
                _videoDownloadProgress.value = VideoDownloadProgress()
                _statusBanner.value = "Video download cancelled"
            } catch (e: Exception) {
                _videoDownloadProgress.value = VideoDownloadProgress()
                _videoAnalysisError.value = e.localizedMessage ?: "Video download failed."
            }
        }
    }

    fun cancelActiveVideoDownload() {
        videoDownloadJob?.cancel()
        videoDownloadJob = null
        _videoDownloadProgress.value = VideoDownloadProgress()
    }

    fun deleteDownloadedMediaRecord(id: String) {
        viewModelScope.launch {
            localPrefs.deleteDownloadedMediaRecord(id)
        }
    }

    fun generateMarketingCampaign(business: String, type: String, language: String) {
        if (business.isBlank() || _isGeneratingMarketing.value) return
        _isGeneratingMarketing.value = true
        _showMarketingHub.value = true
        viewModelScope.launch {
            try {
                val camp = aiEngine.generateMarketingCampaign(
                    businessInfo = business,
                    campaignType = type,
                    language = language,
                    config = config.value,
                )
                _marketingCampaign.value = camp
                val note = "${camp.title} marketing campaign is ready!"
                _lastActionNote.value = note
                engineHub.playSfx(R.raw.sfx_turn_ping)
                speakLine("Ad copy and WhatsApp campaign for ${camp.title} are ready!")
            } catch (e: Exception) {
                _assistantError.value = "Marketing error: ${e.localizedMessage}"
            } finally {
                _isGeneratingMarketing.value = false
            }
        }
    }

    fun startStopwatch(): String {
        if (_stopwatchRunning.value) return "Stopwatch is already running."
        _stopwatchRunning.value = true
        val startOffset = _stopwatchElapsedMs.value
        stopwatchBaseMs = System.currentTimeMillis() - startOffset
        stopwatchJob?.cancel()
        stopwatchJob = viewModelScope.launch {
            while (_stopwatchRunning.value) {
                _stopwatchElapsedMs.value = System.currentTimeMillis() - stopwatchBaseMs
                delay(80L)
            }
        }
        return "Stopwatch started!"
    }

    fun stopStopwatch(): String {
        _stopwatchRunning.value = false
        stopwatchJob?.cancel()
        val secs = _stopwatchElapsedMs.value / 1000.0
        return "Stopwatch %.1f seconds par rok di!".format(secs)
    }

    fun resetStopwatch(): String {
        _stopwatchRunning.value = false
        stopwatchJob?.cancel()
        _stopwatchElapsedMs.value = 0L
        _stopwatchLaps.value = emptyList()
        return "Stopwatch zero par reset kar di!"
    }

    fun lapStopwatch(): String {
        val current = _stopwatchElapsedMs.value
        _stopwatchLaps.value = _stopwatchLaps.value + current
        return "Lap ${_stopwatchLaps.value.size} record kiya: %.1f sec".format(current / 1000.0)
    }

    fun startInAppTimer(seconds: Int, label: String) {
        val safeSec = seconds.coerceIn(5, 86400)
        timerJob?.cancel()
        _timerLabel.value = label.ifBlank { "Diya Timer" }
        _timerRemainingSec.value = safeSec
        _timerActive.value = true
        timerJob = viewModelScope.launch {
            while (_timerRemainingSec.value > 0 && _timerActive.value) {
                delay(1000L)
                _timerRemainingSec.value = (_timerRemainingSec.value - 1).coerceAtLeast(0)
            }
            if (_timerActive.value) {
                _timerActive.value = false
                engineHub.playSfx(R.raw.sfx_win)
                val doneMsg = "${_timerLabel.value} ka time poora ho gaya!"
                _statusBanner.value = doneMsg
                speakLine(doneMsg)
            }
        }
    }

    fun cancelInAppTimer() {
        timerJob?.cancel()
        _timerActive.value = false
        _timerRemainingSec.value = 0
    }

    fun clearTestResult() {
        _serverTestState.value = null
    }

    fun testGeminiApiKey(apiKey: String) {
        if (_isTestingServer.value) return
        _isTestingServer.value = true
        _serverTestState.value = null
        viewModelScope.launch {
            try {
                val res = aiEngine.testGeminiApiKey(apiKey)
                _serverTestState.value = res
                if (res.success) {
                    engineHub.playSfx(R.raw.sfx_turn_ping)
                }
            } finally {
                _isTestingServer.value = false
            }
        }
    }

    fun saveGeminiApiKey(apiKey: String) {
        viewModelScope.launch {
            localPrefs.saveGeminiApiKey(apiKey)
            engineHub.playSfx(R.raw.sfx_turn_ping)
            _statusBanner.value = if (apiKey.isNotBlank()) "Gemini API key saved!" else "Key cleared (Built-in Cloud active)."
        }
    }

    fun saveProviderConfig(
        provider: AiProviderPreset,
        geminiKey: String,
        serverUrl: String,
        serverPath: String,
        serverModel: String,
        serverKey: String,
        serverFormat: CustomServerFormat,
    ) {
        viewModelScope.launch {
            localPrefs.saveProviderConfig(
                provider = provider,
                geminiKey = geminiKey,
                serverUrl = serverUrl,
                serverPath = serverPath,
                serverModel = serverModel,
                serverKey = serverKey,
                serverFormat = serverFormat,
            )
            if (_signedInUserId.value != null) {
                val mode = when (provider) {
                    AiProviderPreset.FIREBASE_CLOUD, AiProviderPreset.GEMINI_DIRECT -> AiRouteMode.GEMINI
                    AiProviderPreset.CUSTOM_SERVER -> AiRouteMode.CUSTOM_SERVER
                    else -> AiRouteMode.HYBRID
                }
                repository.updateProfile(
                    aiRouteMode = mode,
                    customServerUrl = serverUrl,
                    customServerPath = serverPath,
                    customServerFormat = serverFormat,
                )
            }
            val cleanGemini = geminiKey.trim()
            if (cleanGemini.isNotEmpty() && provider == AiProviderPreset.GEMINI_DIRECT) {
                viewModelScope.launch(Dispatchers.IO) {
                    val curCfg = config.value
                    val chatInstr = aiEngine.buildStableLiveChatInstruction(curCfg, memories.value)
                    aiEngine.warmUpConnections(cleanGemini, curCfg.personaVoice, chatInstr)
                }
            }
            engineHub.playSfx(R.raw.sfx_turn_ping)
            _statusBanner.value = "${provider.title} saved!"
        }
    }

    fun testCustomServer(
        serverUrl: String,
        serverPath: String,
        apiKey: String,
        modelId: String,
        serverFormat: CustomServerFormat,
    ) {
        if (_isTestingServer.value) return
        _isTestingServer.value = true
        _serverTestState.value = null
        viewModelScope.launch {
            try {
                val res = aiEngine.testCustomServer(serverUrl, serverPath, apiKey, modelId, serverFormat)
                _serverTestState.value = res
                if (res.success) engineHub.playSfx(R.raw.sfx_turn_ping)
            } finally {
                _isTestingServer.value = false
            }
        }
    }

    fun saveOptionalKeys(deepgramKey: String, youtubeKey: String) {
        viewModelScope.launch {
            localPrefs.saveOptionalKeys(deepgramKey, youtubeKey)
            _statusBanner.value = "Optional keys saved."
        }
    }

    fun savePersonaSettings(personaMode: String?, customPersonaPrompt: String?) {
        viewModelScope.launch {
            localPrefs.savePersonaSettings(personaMode, customPersonaPrompt)
            val label = PersonaMode.safeFrom(personaMode).label
            _statusBanner.value = "Personality set: $label"
        }
    }

    fun saveIdentityAndVoice(
        assistantName: String? = null,
        userDisplayName: String? = null,
        preferredLanguage: String? = null,
        personaVoice: String? = null,
        orbStyle: OrbStyle? = null,
        orbTheme: OrbTheme? = null,
        favouriteSong: String? = null,
    ) {
        viewModelScope.launch {
            localPrefs.saveIdentityAndVoice(
                assistantName = assistantName,
                userDisplayName = userDisplayName,
                preferredLanguage = preferredLanguage,
                personaVoice = personaVoice,
                orbStyle = orbStyle,
                orbTheme = orbTheme,
                favouriteSong = favouriteSong,
            )
            if (_signedInUserId.value != null) {
                repository.updateProfile(
                    personaVoice = personaVoice,
                    preferredLanguage = preferredLanguage,
                )
            }
        }
    }

    fun saveAutomationToggles(
        autoReadNotifications: Boolean? = null,
        wakeWordEnabled: Boolean? = null,
        bargeInEnabled: Boolean? = null,
        turnDetectionEnabled: Boolean? = null,
        ttsEngine: TtsEngineMode? = null,
    ) {
        viewModelScope.launch {
            localPrefs.saveAutomationToggles(
                autoReadNotifications = autoReadNotifications,
                wakeWordEnabled = wakeWordEnabled,
                bargeInEnabled = bargeInEnabled,
                turnDetectionEnabled = turnDetectionEnabled,
                ttsEngine = ttsEngine,
            )
            if (wakeWordEnabled != null) {
                if (wakeWordEnabled) DiyaForegroundService.start(appContext)
                else DiyaForegroundService.stop(appContext)
            }
            if (_signedInUserId.value != null) {
                repository.updateProfile(
                    ttsEngine = ttsEngine,
                    wakeWordEnabled = wakeWordEnabled,
                    bargeInEnabled = bargeInEnabled,
                    turnDetectionEnabled = turnDetectionEnabled,
                    autoReadNotifications = autoReadNotifications,
                )
            }
        }
    }

    fun sendWhatsAppVoiceNoteDirect(contact: String, spokenText: String) {
        viewModelScope.launch {
            val cfg = config.value
            val result = actionExecutor.sendWhatsAppVoiceNote(contact, spokenText, cfg)
            _lastActionNote.value = result
            _statusBanner.value = result
        }
    }

    fun sendWhatsAppMessageDirect(contact: String, messageText: String) {
        val result = actionExecutor.sendWhatsAppMessage(contact, messageText)
        _lastActionNote.value = result
        _statusBanner.value = result
    }

    fun answerIncomingCall() {
        autoAnswerJob?.cancel()
        val result = com.example.automation.DiyaCallManager.answerCall(appContext, turnOnSpeaker = false)
        _lastActionNote.value = result
        _statusBanner.value = result
    }

    fun endOrRejectActiveCall() {
        autoAnswerJob?.cancel()
        val result = com.example.automation.DiyaCallManager.endOrRejectCall(appContext)
        _lastActionNote.value = result
        _statusBanner.value = result
        viewModelScope.launch {
            delay(2_200L)
            if (_statusBanner.value == result) {
                _statusBanner.value = null
            }
        }
    }

    fun toggleSpeakerphone() {
        val nowOn = com.example.automation.DiyaCallManager.callState.value.isSpeakerOn
        val result = com.example.automation.DiyaCallManager.setSpeakerphone(appContext, !nowOn)
        _lastActionNote.value = result
        _statusBanner.value = result
    }

    fun toggleCallMute() {
        val nowMuted = com.example.automation.DiyaCallManager.callState.value.isMuted
        val result = com.example.automation.DiyaCallManager.setCallMute(appContext, !nowMuted)
        _lastActionNote.value = result
        _statusBanner.value = result
    }

    fun saveCallControlSettings(
        announceIncomingCalls: Boolean? = null,
        autoAnswerCallsEnabled: Boolean? = null,
        autoAnswerDelaySec: Int? = null,
        autoAnswerGreeting: String? = null,
        autoAnswerTalkBackEnabled: Boolean? = null,
    ) {
        viewModelScope.launch {
            localPrefs.saveCallControlSettings(
                announceIncomingCalls = announceIncomingCalls,
                autoAnswerCallsEnabled = autoAnswerCallsEnabled,
                autoAnswerDelaySec = autoAnswerDelaySec,
                autoAnswerGreeting = autoAnswerGreeting,
                autoAnswerTalkBackEnabled = autoAnswerTalkBackEnabled,
            )
            if (autoAnswerCallsEnabled == false) autoAnswerJob?.cancel()
        }
    }

    fun openUpdateDialog() {
        _showUpdateDialog.value = true
    }

    fun closeUpdateDialog() {
        _showUpdateDialog.value = false
    }

    fun dismissUpdateDialogByUser() {
        val current = updateStatus.value
        if (current is com.example.update.UpdateStatus.Available) {
            viewModelScope.launch {
                localPrefs.saveUpdateSettings(lastPromptedUpdateVersionCode = current.info.versionCode)
            }
        }
        dismissUpdateNotice()
        _showUpdateDialog.value = false
    }

    private fun maybeAutoPromptUpdate(info: com.example.update.AppUpdateInfo) {
        viewModelScope.launch {
            val cfg = localPrefs.configFlow.first()
            if (!cfg.autoCheckUpdates) return@launch
            if (com.example.update.DiyaAppUpdater.shouldAutoShowUpdateDialog(
                    candidateVersionCode = info.versionCode,
                    currentVersionCode = com.example.BuildConfig.VERSION_CODE,
                    lastPromptedVersionCode = cfg.lastPromptedUpdateVersionCode,
                    forceUpdate = info.forceUpdate,
                )
            ) {
                _showUpdateDialog.value = true
            }
        }
    }

    fun checkForAppUpdate(manual: Boolean = false) {
        viewModelScope.launch {
            val cfg = config.value
            val result = appUpdater.checkForUpdates(cfg.updateSourceInput, manual = manual)
            localPrefs.saveUpdateSettings(lastUpdateCheckMs = System.currentTimeMillis())
            when (result) {
                is com.example.update.UpdateStatus.Available -> {
                    if (manual) {
                        _showUpdateDialog.value = true
                        _statusBanner.value = "New update v${result.info.versionName} available!"
                    } else {
                        maybeAutoPromptUpdate(result.info)
                    }
                }
                is com.example.update.UpdateStatus.UpToDate -> {
                    if (manual) _statusBanner.value = "You are already on the latest version!"
                }
                is com.example.update.UpdateStatus.Error -> {
                    if (manual) _statusBanner.value = result.message
                }
                else -> Unit
            }
        }
    }

    fun startAppUpdateDownload(info: com.example.update.AppUpdateInfo) {
        _showUpdateDialog.value = true
        appUpdater.startDownloadAndInstall(info)
    }

    fun cancelAppUpdateDownload() {
        appUpdater.cancelDownload()
    }

    fun installDownloadedUpdate() {
        appUpdater.triggerPendingOrReadyInstall()
    }

    fun openUnknownAppsPermission() {
        appUpdater.openInstallPermissionSettings()
    }

    fun installFromDirectUpdateLink(rawUrl: String) {
        _showUpdateDialog.value = true
        appUpdater.installFromDirectLink(rawUrl)
    }

    fun saveUpdateSettings(autoCheckUpdates: Boolean? = null, updateSourceInput: String? = null) {
        viewModelScope.launch {
            localPrefs.saveUpdateSettings(
                autoCheckUpdates = autoCheckUpdates,
                updateSourceInput = updateSourceInput,
            )
            if (updateSourceInput != null) {
                _statusBanner.value = "Update source saved!"
            }
        }
    }

    fun publishAppUpdateToCloud(
        versionCode: Int,
        versionName: String,
        apkUrl: String,
        changelog: String,
    ) {
        viewModelScope.launch {
            val res = appUpdater.publishReleaseMetadata(versionCode, versionName, apkUrl, changelog)
            _statusBanner.value = res.fold(
                onSuccess = { "Update v$versionName pushed to all devices!" },
                onFailure = { "Cloud push failed: ${it.localizedMessage ?: "Check your sign-in status"}" },
            )
        }
    }

    fun dismissUpdateNotice() {
        appUpdater.dismissErrorOrNotice()
    }

    fun onResumeCheckPendingInstall() {
        appUpdater.onAppResumed()
        val cfg = config.value
        val sinceLastMs = System.currentTimeMillis() - cfg.lastUpdateCheckMs
        val hasSource = com.example.update.DiyaAppUpdater.effectiveUpdateSource(cfg.updateSourceInput).isNotBlank()
        if (cfg.autoCheckUpdates && hasSource && sinceLastMs > 2 * 60_000L) {
            checkForAppUpdate(manual = false)
        }
    }

    fun clearStaleCallPermissionNote() {
        val note = _lastActionNote.value ?: return
        if (note.contains("Contacts permission", ignoreCase = true) ||
            note.contains("Phone Call permission", ignoreCase = true) ||
            note.contains("Answer / Cut Call", ignoreCase = true) ||
            note.contains("Answer / End Call", ignoreCase = true)
        ) {
            _lastActionNote.value = "Call & Contacts permission active!"
            _statusBanner.value = "Call & Contacts ready!"
        }
    }

    fun sendHomeQuery(rawText: String, attachedImageUri: Uri? = null) {
        val clean = rawText.trim()
        if (clean.isEmpty() && attachedImageUri == null) return
        if (attachedImageUri == null && liveSession.isActiveAndConnected()) {
            engineHub.stopSpeaking()
            liveSession.sendTextTurn(clean)
        } else {
            liveSession.interruptPlayback()
            sendQuery(clean, attachedImageUri = attachedImageUri, speakReply = true)
        }
    }

    fun sendQuery(
        rawText: String,
        attachedImageUri: Uri? = null,
        speakReply: Boolean = true,
        fromVoice: Boolean = false,
    ) {
        val cleanText = rawText.trim()
        if (cleanText.isEmpty() && attachedImageUri == null) return

        val cfg = config.value
        val uid = _signedInUserId.value

        // 1. Standby / Sleep Mode Wake-Word Gate ("Hey Diya" / "Wake up Diya" / "हे दिया")
        var effectiveText = cleanText
        if (attachedImageUri == null && DiyaForegroundService.isSleeping.value) {
            if (fromVoice && !DiyaWakeSleepHelper.isWakePhrase(cleanText, cfg.assistantName)) {
                return
            }
            if (DiyaWakeSleepHelper.isWakePhrase(cleanText, cfg.assistantName)) {
                val remainder = DiyaWakeSleepHelper.stripWakePrefix(cleanText, cfg.assistantName)
                if (remainder.isBlank()) {
                    wakeUpAssistant(speakGreeting = speakReply)
                    return
                }
                DiyaForegroundService.setSleeping(false)
                engineHub.playSfx(R.raw.sfx_turn_ping)
                effectiveText = remainder
            } else {
                // Typed/explicit message wakes Diya immediately
                DiyaForegroundService.setSleeping(false)
            }
        }

        // 2. Sleep / Dismiss phrase ("Hey Diya tum abhi jao" / "band ho jao" / "so jao")
        if (attachedImageUri == null && DiyaWakeSleepHelper.isSleepPhrase(effectiveText, cfg.assistantName)) {
            putAssistantToSleep()
            return
        }

        // 2b. Pending Call Target Follow-up (e.g., user said "call laga" -> Diya asked "Kisko?" -> user replies "Rahul")
        val isPendingCallFresh = pendingCallAtMs > 0L && (System.currentTimeMillis() - pendingCallAtMs) < 25_000L
        if (attachedImageUri == null && isPendingCallFresh) {
            if (DiyaWakeSleepHelper.isSkipReplyPhrase(effectiveText)) {
                clearPendingCall()
                val cancelMsg = "Okay, call canceled."
                _lastReply.value = cancelMsg
                _lastActionNote.value = "Call cancelled"
                if (speakReply) engineHub.speak(cancelMsg, cfg.personaVoice, TtsEngineMode.safeFrom(cfg.ttsEngine), cfg.preferredLanguage)
                return
            }
            if (!DiyaWakeSleepHelper.looksLikeAssistantCommand(effectiveText, cfg.assistantName) &&
                effectiveText.length <= 45
            ) {
                val targetName = effectiveText.trim()
                val useWhatsApp = pendingCallIsWhatsApp
                clearPendingCall()
                clearPendingReply()
                val directCallPlan = DiyaActionPlan(
                    reply = if (useWhatsApp) "Calling $targetName on WhatsApp!" else "Calling $targetName!",
                    actionType = if (useWhatsApp) "WHATSAPP_CALL" else "DIAL_NUMBER",
                    actionTarget = targetName,
                    engineUsed = "Diya Instant Call",
                )
                viewModelScope.launch {
                    val actionNote = handleActionPlan(directCallPlan, cfg, macros.value)
                    val effectiveReply = if (
                        actionNote != null &&
                        ("nahi mila" in actionNote || "not found" in actionNote.lowercase() || "permission" in actionNote.lowercase() || "Kis contact" in actionNote || "which contact" in actionNote.lowercase() || "kis contact" in actionNote.lowercase())
                    ) {
                        actionNote
                    } else {
                        directCallPlan.reply
                    }
                    _liveUserTranscript.value = ""
                    _lastReply.value = effectiveReply
                    _lastActionNote.value = actionNote
                    if (speakReply) {
                        engineHub.speak(effectiveReply, cfg.personaVoice, TtsEngineMode.safeFrom(cfg.ttsEngine), cfg.preferredLanguage)
                    }
                }
                return
            } else if (DiyaWakeSleepHelper.parseCallCommand(effectiveText, cfg.assistantName) == null) {
                clearPendingCall()
            }
        }

        // 3. Pending Notification Voice Reply ("reply bhejo ok" or direct spoken answer after message read)
        // Compute local fast-path & command check BEFORE ever treating speech as a message reply!
        val fastPathCandidate = if (attachedImageUri == null) tryInstantLocalFastPath(effectiveText, cfg) else null
        val looksLikeCommand = fastPathCandidate != null || DiyaWakeSleepHelper.looksLikeAssistantCommand(effectiveText, cfg.assistantName)
        val pendingNotif = _pendingReplyNotification.value
        val isPendingFresh = pendingNotif != null && (System.currentTimeMillis() - pendingReplyAtMs) < 45_000L
        if (attachedImageUri == null && isPendingFresh && pendingNotif != null) {
            if (DiyaWakeSleepHelper.isSkipReplyPhrase(effectiveText)) {
                clearPendingReply()
                val msg = "Okay, reply skipped."
                _lastReply.value = msg
                _lastActionNote.value = "Reply skipped"
                if (speakReply) engineHub.speak(msg, cfg.personaVoice, TtsEngineMode.safeFrom(cfg.ttsEngine), cfg.preferredLanguage)
                return
            }
            val (isExplicit, explicitBody) = DiyaWakeSleepHelper.extractExplicitReplyBody(effectiveText)
            val isCallReq = DiyaWakeSleepHelper.isCallIntentPhrase(effectiveText, cfg.assistantName)
            if (!isCallReq && ((isExplicit && !looksLikeCommand) || (fromVoice && !looksLikeCommand))) {
                val body = if (isExplicit) explicitBody else effectiveText
                val sent = DiyaNotificationListener.replyToNotification(appContext, pendingNotif.key, body)
                if (sent) {
                    clearPendingReply()
                    val okMsg = "Replied to ${pendingNotif.title}: $body"
                    _lastReply.value = okMsg
                    _lastActionNote.value = "Replied to ${pendingNotif.title}"
                    viewModelScope.launch(Dispatchers.IO) {
                        if (uid != null) {
                            repository.appendMessage("USER", effectiveText, "Voice Reply")
                            repository.appendMessage("ASSISTANT", okMsg, "Notification Reply", "Sent to ${pendingNotif.title}")
                        } else {
                            localPrefs.appendLocalMessage("USER", effectiveText, "Voice Reply", null)
                            localPrefs.appendLocalMessage("ASSISTANT", okMsg, "Notification Reply", "Sent to ${pendingNotif.title}")
                        }
                    }
                    if (speakReply) engineHub.speak(okMsg, cfg.personaVoice, TtsEngineMode.safeFrom(cfg.ttsEngine), cfg.preferredLanguage)
                    return
                }
            }
        }

        if (_isSending.value) {
            activeQueryJob?.cancel()
            _isSending.value = false
        }

        val promptText = effectiveText.ifBlank { "What is in this photo? Explain briefly." }
        if (fromVoice) {
            _liveUserTranscript.value = promptText
        } else {
            _liveUserTranscript.value = ""
        }
        _assistantError.value = null
        _streamingPreview.value = ""
        _lastActionNote.value = null

        // Async fire-and-forget log so AI inference starts with 0ms DB overhead
        val userMsgText = if (attachedImageUri != null) "[Image] $promptText" else promptText
        viewModelScope.launch(Dispatchers.IO) {
            if (uid != null) repository.appendMessage("USER", userMsgText, "User Input")
            else localPrefs.appendLocalMessage("USER", userMsgText, "User Input", null)
        }

        // Ultra-Fast 0ms Local Fast-Path for greetings & instant hardware/call/studio commands
        val fastPlan = fastPathCandidate ?: if (attachedImageUri == null) tryInstantLocalFastPath(promptText, cfg) else null
        if (fastPlan != null) {
            _isSending.value = true
            activeQueryJob = viewModelScope.launch {
                try {
                    if (fastPlan.engineUsed == "Diya Instant Call Prompt") {
                        clearPendingReply()
                        pendingCallAtMs = System.currentTimeMillis()
                        pendingCallIsWhatsApp = "whatsapp" in promptText.lowercase() || "व्हाट्सएप" in promptText
                    } else if (fastPlan.actionType in listOf("DIAL_NUMBER", "WHATSAPP_CALL")) {
                        clearPendingReply()
                        clearPendingCall()
                    }
                    val actionNote = handleActionPlan(fastPlan, cfg, macros.value)
                    val effectiveReply = if (
                        fastPlan.actionType in listOf("DIAL_NUMBER", "WHATSAPP_CALL") &&
                        actionNote != null &&
                        ("nahi mila" in actionNote || "not found" in actionNote.lowercase() || "permission" in actionNote.lowercase() || "Kis contact" in actionNote || "which contact" in actionNote.lowercase() || "kis contact" in actionNote.lowercase())
                    ) {
                        actionNote
                    } else {
                        fastPlan.reply
                    }
                    _liveUserTranscript.value = ""
                    _lastReply.value = effectiveReply
                    _lastActionNote.value = actionNote
                    viewModelScope.launch(Dispatchers.IO) {
                        if (uid != null) repository.appendMessage("ASSISTANT", effectiveReply, fastPlan.engineUsed, actionNote)
                        else localPrefs.appendLocalMessage("ASSISTANT", effectiveReply, fastPlan.engineUsed, actionNote)
                    }
                    if (speakReply) {
                        engineHub.speak(
                            text = effectiveReply,
                            voiceId = cfg.personaVoice,
                            ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
                            preferredLanguage = cfg.preferredLanguage,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Fast-path action failed", e)
                    _assistantError.value = e.localizedMessage ?: "Action failed."
                } finally {
                    _isSending.value = false
                }
            }
            return
        }

        _isSending.value = true
        activeQueryJob = viewModelScope.launch {
            var handledViaSingleHopLive = false
            try {
                val allMemories = memories.value
                val allMacros = macros.value
                val recentMessages = messages.value

                val rankedMemories = allMemories
                    .sortedByDescending { mem ->
                        engineHub.computeSemanticScore(promptText, "${mem.title} ${mem.content}") +
                            (mem.importance * 0.1)
                    }
                    .take(5)

                val bitmap = attachedImageUri?.let { loadScaledBitmap(it) }

                // LIVE WEB SEARCH (Gemini / ChatGPT style right inside Chat & Voice!)
                val provider = AiProviderPreset.safeFrom(cfg.aiProvider)
                val wantsWebSearch = bitmap == null &&
                    provider == AiProviderPreset.GEMINI_DIRECT &&
                    cfg.geminiApiKey.trim().isNotEmpty() &&
                    aiEngine.isLiveSearchQuery(promptText)
                if (wantsWebSearch) {
                    val searchPlan = aiEngine.askWithGoogleSearch(
                        query = promptText,
                        config = cfg,
                        memories = rankedMemories,
                        recentMessages = recentMessages,
                        onStreamingPreview = { _streamingPreview.value = it },
                    )
                    if (searchPlan != null) {
                        val sourceSummary = com.example.data.WebSearchMeta.encode(searchPlan.webSources)
                        _streamingPreview.value = ""
                        _liveUserTranscript.value = ""
                        _lastReply.value = searchPlan.reply
                        _lastActionNote.value = if (searchPlan.webSources.isNotEmpty()) {
                            "Web Search • ${searchPlan.webSources.size} sources"
                        } else {
                            "Web Search complete"
                        }
                        viewModelScope.launch(Dispatchers.IO) {
                            if (uid != null) {
                                repository.appendMessage("ASSISTANT", searchPlan.reply, searchPlan.engineUsed, sourceSummary)
                            } else {
                                localPrefs.appendLocalMessage("ASSISTANT", searchPlan.reply, searchPlan.engineUsed, sourceSummary)
                            }
                        }
                        if (speakReply) {
                            val spokenShort = searchPlan.reply.replace(Regex("[*_#`]+"), "").take(380)
                            engineHub.speak(
                                text = spokenShort,
                                voiceId = cfg.personaVoice,
                                ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
                                preferredLanguage = cfg.preferredLanguage,
                            )
                        }
                        return@launch
                    }
                }

                // TRUE MAYA SINGLE-HOP FAST PATH:
                // For conversational queries (no image, no device/tool action intent), talk directly over
                // the pre-warmed Gemini Live WebSocket so brain + natural Sulafat voice stream in ~350-600ms!
                val canTrySingleHopLive = bitmap == null &&
                    speakReply &&
                    provider == AiProviderPreset.GEMINI_DIRECT &&
                    cfg.geminiApiKey.trim().isNotEmpty() &&
                    !aiEngine.isLiveSpeakerInCooldown() &&
                    TtsEngineMode.safeFrom(cfg.ttsEngine) != TtsEngineMode.SYSTEM_TTS &&
                    !isLikelyActionOrToolQuery(promptText, allMacros)

                if (canTrySingleHopLive) {
                    var liveReplyText = ""
                    val liveWarm = aiEngine.isChatVoiceWarm(cfg.geminiApiKey, cfg.personaVoice)
                    val liveDeadlineMs = if (liveWarm) 1_600L else 2_600L
                    val liveOk = engineHub.playLivePcmStream(firstChunkDeadlineMs = liveDeadlineMs) { onPcmChunk ->
                        aiEngine.askAndSpeakLive(
                            userMessage = promptText,
                            config = cfg,
                            memories = allMemories,
                            recentMessages = recentMessages,
                            firstChunkDeadlineMs = if (liveWarm) 1_500L else 2_400L,
                            callbacks = LiveAskCallbacks(
                                onFirstAudio = {
                                    _liveUserTranscript.value = ""
                                    _isSending.value = false
                                },
                                onPcmChunk = onPcmChunk,
                                onTextDelta = { partial ->
                                    _liveUserTranscript.value = ""
                                    liveReplyText = partial
                                    _streamingPreview.value = partial
                                    _lastReply.value = partial
                                },
                                onCompleted = { finalText ->
                                    val resolved = finalText.trim().ifBlank { liveReplyText.trim() }
                                    _streamingPreview.value = ""
                                    if (resolved.isNotEmpty()) {
                                        _lastReply.value = resolved
                                        viewModelScope.launch(Dispatchers.IO) {
                                            if (uid != null) {
                                                repository.appendMessage("ASSISTANT", resolved, "Maya Live")
                                            } else {
                                                localPrefs.appendLocalMessage("ASSISTANT", resolved, "Maya Live", null)
                                            }
                                        }
                                    }
                                },
                            ),
                        )
                    }
                    if (liveOk) {
                        handledViaSingleHopLive = true
                        return@launch
                    }
                }

                var earlyTtsFired = false

                val rawPlan = aiEngine.generateAssistantReply(
                    userMessage = promptText,
                    attachedImage = bitmap,
                    config = cfg,
                    memories = rankedMemories,
                    macros = allMacros,
                    recentMessages = recentMessages,
                    onStreamingPreview = { partial ->
                        if (partial.isNotBlank()) _liveUserTranscript.value = ""
                        _streamingPreview.value = partial
                    },
                    onReplyCompleteForTts = { earlyReply ->
                        val isCallPrompt = attachedImageUri == null &&
                            DiyaWakeSleepHelper.isCallIntentPhrase(promptText, cfg.assistantName)
                        val isActionOrSearchPrompt = attachedImageUri == null &&
                            (isLikelyActionOrToolQuery(promptText, allMacros) || aiEngine.isLiveSearchQuery(promptText))
                        if (!isCallPrompt && !isActionOrSearchPrompt && speakReply && !earlyTtsFired &&
                            earlyReply.isNotBlank() && !DiyaAiEngine.isRefusalReply(earlyReply)
                        ) {
                            earlyTtsFired = true
                            _liveUserTranscript.value = ""
                            _lastReply.value = earlyReply
                            engineHub.speak(
                                text = earlyReply,
                                voiceId = cfg.personaVoice,
                                ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
                                preferredLanguage = cfg.preferredLanguage,
                            )
                        }
                    },
                )

                val callCoerced = coerceCallActionPlanIfNeeded(promptText, rawPlan, cfg)
                val coercedPlan = coerceWhatsAppVoiceNotePlanIfNeeded(promptText, callCoerced, cfg)
                val plan = if (DiyaAiEngine.shouldForceAutonomousTask(promptText, coercedPlan)) {
                    coercedPlan.copy(
                        reply = "Checking your screen and doing it now!",
                        actionType = "AUTONOMOUS_PHONE_TASK",
                        actionValue = promptText,
                    )
                } else {
                    coercedPlan
                }
                com.example.data.DiyaSessionMemory.recordFromActionPlan(plan)
                val (resolvedPlan, actionNote) = if (plan.actionType == "WEB_SEARCH") {
                    val q = plan.actionValue.ifBlank { plan.actionTarget.ifBlank { promptText } }
                    val webPlan = aiEngine.askWithGoogleSearch(
                        query = q,
                        config = cfg,
                        memories = rankedMemories,
                        recentMessages = recentMessages,
                        onStreamingPreview = { _streamingPreview.value = it },
                    )
                    if (webPlan != null) {
                        webPlan to com.example.data.WebSearchMeta.encode(webPlan.webSources)
                    } else {
                        plan to handleActionPlan(plan, cfg, allMacros)
                    }
                } else {
                    plan to handleActionPlan(plan, cfg, allMacros)
                }
                if (!actionNote.isNullOrBlank()) {
                    com.example.data.DiyaSessionMemory.recordAction(actionNote)
                }
                val finalReply = if (
                    resolvedPlan.actionType in listOf("DIAL_NUMBER", "WHATSAPP_CALL") &&
                    actionNote != null &&
                    ("nahi mila" in actionNote || "not found" in actionNote.lowercase() || "permission" in actionNote.lowercase() || "Kis contact" in actionNote || "which contact" in actionNote.lowercase() || "kis contact" in actionNote.lowercase())
                ) {
                    actionNote
                } else {
                    resolvedPlan.reply
                }
                _liveUserTranscript.value = ""
                _lastReply.value = finalReply
                _lastActionNote.value = if (com.example.data.WebSearchMeta.isWebSearchSummary(actionNote)) {
                    "Web Search • ${resolvedPlan.webSources.size} sources"
                } else {
                    actionNote
                }

                viewModelScope.launch(Dispatchers.IO) {
                    if (uid != null) {
                        repository.appendMessage("ASSISTANT", finalReply, resolvedPlan.engineUsed, actionNote)
                    } else {
                        localPrefs.appendLocalMessage("ASSISTANT", finalReply, resolvedPlan.engineUsed, actionNote)
                    }
                }

                if (speakReply && !earlyTtsFired) {
                    engineHub.speak(
                        text = finalReply,
                        voiceId = cfg.personaVoice,
                        ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
                        preferredLanguage = cfg.preferredLanguage,
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out", e)
                val msg = "The server is taking too long to respond — please try again."
                _assistantError.value = msg
                if (speakReply) {
                    engineHub.speak(
                        text = msg,
                        voiceId = cfg.personaVoice,
                        ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
                        preferredLanguage = cfg.preferredLanguage,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                val rawMsg = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Connection error."
                val lower = rawMsg.lowercase()
                val uiMsg = when {
                    "app check" in lower || "403" in lower || "permission" in lower || "unauthenticated" in lower ->
                        "Cloud access pending — add a Gemini API key in Settings for instant voice."
                    "key" in lower || "401" in lower || "api_key" in lower ->
                        "Please check your Gemini API key in Settings."
                    "429" in lower || "quota" in lower || "rate limit" in lower || "resource exhausted" in lower ||
                        "load" in lower || "high demand" in lower || "overloaded" in lower || "503" in lower ->
                        "The server is busy right now — please try again in a moment."
                    "timeout" in lower || "timed out" in lower || "connect" in lower ||
                        "unknownhost" in lower || "socket" in lower ->
                        "The server is taking too long to respond — please try again."
                    else -> "Could not get a response — please try again."
                }
                _assistantError.value = uiMsg
                if (speakReply) {
                    val spokenNotice = when {
                        "app check" in lower || "403" in lower || "permission" in lower || "unauthenticated" in lower ->
                            "Add your Gemini API key in Settings for instant voice."
                        "key" in lower || "401" in lower || "api_key" in lower ->
                            "Please check your Gemini API key."
                        "429" in lower || "quota" in lower || "rate limit" in lower || "resource exhausted" in lower ||
                            "load" in lower || "high demand" in lower || "overloaded" in lower || "503" in lower ->
                            "The server is busy, please try again in a second."
                        "timeout" in lower || "timed out" in lower || "connect" in lower ||
                            "unknownhost" in lower || "socket" in lower ->
                            "The server took too long to respond, please try again."
                        else -> "Please say that again."
                    }
                    engineHub.speak(
                        text = spokenNotice,
                        voiceId = cfg.personaVoice,
                        ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
                        preferredLanguage = cfg.preferredLanguage,
                    )
                }
            } finally {
                _liveUserTranscript.value = ""
                _isSending.value = false
                if (!handledViaSingleHopLive) {
                    _streamingPreview.value = ""
                }
            }
        }
    }

    private fun isLikelyActionOrToolQuery(rawText: String, macrosList: List<VoiceMacro>): Boolean {
        if (DiyaWakeSleepHelper.looksLikeAssistantCommand(rawText, config.value.assistantName)) return true
        val lower = rawText.lowercase()
        val toolKeywords = listOf(
            "whatsapp", "व्हाट्सएप", "message bhej", "msg bhej", "send message", "मैसेज भेज", "म्यासेज", "पठाउ", "पठा", "voice note",
            "call", "कॉल", "कल ", "dial", "phone", "फोन", "sms", "uthao", "utha", "kaat", "kaato", "cut ", "answer", "reject", "speaker", "auto answer",
            "उठाओ", "उठाउ", "काटो", "काट", "स्पीकर", "लाई", "गर ", "गर्नु",
            "timer", "टाइमर", "alarm", "अलार्म", "stopwatch", "स्टॉपवॉच", "reminder", "रिमाइंडर",
            "remember", "yaad rakh", "याद रख", "memory save", "save ", "rule add", "रूल",
            "open ", "khol", "खोल", "app ", "कैमरा", "open camera", "calculator", "calendar",
            "youtube", "यूट्यूब", "play music", "play song", "gana bajao", "गाना बजा", "gaana bajao", "bajao",
            "flashlight", "torch", "टॉर्च", "volume", "वॉल्यूम", "mute", "unmute", "silent", "vibrate", "ringer",
            "wifi", "bluetooth", "hotspot", "airplane", "battery", "location", "settings", "सेटिंग",
            "website", "वेबसाइट", "web app", "landing page", "studio", "marketing", "browser", "open google", "google pe", "google par", "google search", "search on", "search kar",
            "screenshot", "स्क्रीनशॉट", "screen record", "रिकॉर्ड", "notification", "नोटिफिकेशन",
            "send email", "mail bhej", "copy to clipboard", "clipboard", "navigate", "route", "chatgpt", "generate image", "image banao", "photo banao", "tasveer banao",
            "macro", "shortcut", "briefing", "wake-up", "wakeup",
            "search", "सर्च", "खोजो", "news", "latest", "weather", "mausam", "price", "rate", "score",
        )
        if (toolKeywords.any { it in lower }) return true
        return macrosList.any { it.enabled && it.triggerPhrase.isNotBlank() && it.triggerPhrase.lowercase() in lower }
    }

    private fun coerceCallActionPlanIfNeeded(
        userSpeech: String,
        plan: DiyaActionPlan,
        cfg: LocalAppConfig,
    ): DiyaActionPlan {
        val parsed = DiyaWakeSleepHelper.parseCallCommand(userSpeech, cfg.assistantName) ?: return plan
        if (plan.actionType in listOf("DIAL_NUMBER", "WHATSAPP_CALL")) {
            return if (plan.actionTarget.isBlank() && parsed.target.isNotBlank()) {
                plan.copy(actionTarget = if (parsed.isVideo) "video ${parsed.target}" else parsed.target)
            } else {
                plan
            }
        }
        val wrongMessageActions = setOf(
            "NONE",
            "WHATSAPP_SEND_MESSAGE",
            "WHATSAPP_SEND_VOICE_NOTE",
            "SEND_SMS",
            "REPLY_NOTIFICATION",
        )
        if (plan.actionType !in wrongMessageActions) return plan
        val resolvedTarget = when {
            parsed.target.isNotBlank() && !com.example.data.DiyaSessionMemory.isPronounTarget(parsed.target) -> parsed.target
            else -> com.example.data.DiyaSessionMemory.resolveContact(
                parsed.target,
                _pendingReplyNotification.value?.title
                    ?: DiyaNotificationListener.latestIncoming.value?.title.orEmpty(),
            )
        }
        if (resolvedTarget.isNotBlank()) {
            com.example.data.DiyaSessionMemory.recordContact(resolvedTarget)
        }
        if (resolvedTarget.isBlank()) {
            clearPendingReply()
            pendingCallAtMs = System.currentTimeMillis()
            pendingCallIsWhatsApp = parsed.isWhatsApp
            return plan.copy(
                reply = if (parsed.isWhatsApp) {
                    "Who should I call on WhatsApp? Say a name or number."
                } else {
                    "Who should I call? Say a name or number."
                },
                actionType = "NONE",
                actionTarget = "",
                actionValue = "",
            )
        }
        clearPendingReply()
        clearPendingCall()
        return plan.copy(
            reply = if (parsed.isWhatsApp) "Calling $resolvedTarget on WhatsApp!" else "Calling $resolvedTarget!",
            actionType = if (parsed.isWhatsApp) "WHATSAPP_CALL" else "DIAL_NUMBER",
            actionTarget = if (parsed.isVideo) "video $resolvedTarget" else resolvedTarget,
            actionValue = "",
        )
    }

    private fun coerceWhatsAppVoiceNotePlanIfNeeded(
        userSpeech: String,
        plan: DiyaActionPlan,
        cfg: LocalAppConfig,
    ): DiyaActionPlan {
        if (plan.actionType in setOf("DIAL_NUMBER", "WHATSAPP_CALL", "WEB_SEARCH", "OPEN_URL")) return plan
        if (!DiyaActionExecutor.isVoiceNoteIntent(userSpeech)) return plan

        val convertibleActions = setOf("WHATSAPP_SEND_MESSAGE", "WHATSAPP_SEND_VOICE_NOTE", "SEND_SMS", "NONE")
        if (plan.actionType !in convertibleActions) return plan

        val (parsedFromSpeechContact, parsedFromSpeechMsg) = actionExecutor.cleanWhatsAppMessageParts(userSpeech, "")
        val (aiContact, aiMsg) = actionExecutor.cleanWhatsAppMessageParts(plan.actionTarget, plan.actionValue)
        val bestContact = aiContact.ifBlank { parsedFromSpeechContact }.trim()
        val bestSpoken = aiMsg.ifBlank { parsedFromSpeechMsg }.trim()
        if (bestContact.isBlank() && bestSpoken.isBlank()) return plan

        val shortReply = if (cfg.preferredLanguage.equals("English", ignoreCase = true)) {
            if (bestContact.isNotBlank()) "Sending voice note to $bestContact!" else "Sending voice note!"
        } else {
            if (bestContact.isNotBlank()) "$bestContact ko voice note bhej rahi hoon!" else "Voice note bhej rahi hoon!"
        }
        return plan.copy(
            reply = if (plan.actionType == "WHATSAPP_SEND_VOICE_NOTE" && plan.reply.isNotBlank()) plan.reply else shortReply,
            actionType = "WHATSAPP_SEND_VOICE_NOTE",
            actionTarget = bestContact,
            actionValue = bestSpoken,
        )
    }

    private fun tryInstantLocalFastPath(rawText: String, cfg: LocalAppConfig): DiyaActionPlan? {
        val norm = rawText.trim().lowercase().replace(Regex("[^a-z0-9\\u0900-\\u097F\\s]"), "").replace(Regex("\\s+"), " ")
        val isEn = cfg.preferredLanguage.equals("English", ignoreCase = true)
        val name = cfg.userDisplayName
        return when {
            norm in setOf(
                "hello", "hi", "hey", "hii", "hlo", "hello diya", "hi diya", "hey diya",
                "hello hello", "hi hi", "hey hey", "namaste", "नमस्ते",
                "हेलो", "हेलो दिया", "हेलो हेलो", "हाय", "हे दिया", "सुन रही हो", "sun rahi ho", "diya", "दिया",
            ) -> {
                DiyaActionPlan(
                    reply = if (isEn) "Hey $name! I'm right here. Tell me what we should do!" else "Haan $name, bolo! Main bilkul yahin hoon, kya kaam hai?",
                    engineUsed = "Diya Instant",
                )
            }
            norm in setOf(
                "kaise ho", "kaisi ho", "kaise ho diya", "kaisi ho diya", "how are you",
                "kya haal hai", "kya haal", "sab theek", "sab badhiya", "aur batao",
                "कैसी हो", "कैसे हो", "अब ब्रो", "कैसा है", "क्या हाल है", "और बताओ",
            ) -> {
                DiyaActionPlan(
                    reply = if (isEn) "I'm doing super awesome, $name! Ready whenever you are." else "Main ekdum mast hoon $name! Aap batao, aaj kya karna hai?",
                    engineUsed = "Diya Instant",
                )
            }
            norm in setOf("thank you", "thanks", "shukriya", "dhanyavad", "thnx", "शुक्रिया", "धन्यवाद", "थैंक यू") -> {
                DiyaActionPlan(
                    reply = if (isEn) "Anytime, $name! Just call me whenever you need anything." else "Are koi baat nahi $name! Jab bhi zaroorat ho bas bol dena.",
                    engineUsed = "Diya Instant",
                )
            }
            norm in setOf("time kya hua", "time kya hua hai", "what time is it", "kitne baje hain", "टाइम क्या हुआ", "कितने बजे हैं") -> {
                val nowFmt = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault()).format(java.util.Date())
                DiyaActionPlan(
                    reply = if (isEn) "It's $nowFmt right now." else "Abhi $nowFmt baj rahe hain, $name.",
                    engineUsed = "Diya Instant",
                )
            }
            norm in setOf(
                "aaj kya date hai", "aaj kya tarikh hai", "what is the date", "today date",
                "aaj kaun sa din hai", "आज क्या तारीख है", "आज कौन सा दिन है",
            ) -> {
                val dateFmt = java.text.SimpleDateFormat("EEEE, d MMMM", java.util.Locale.getDefault()).format(java.util.Date())
                DiyaActionPlan(
                    reply = if (isEn) "Today is $dateFmt." else "Aaj $dateFmt hai, $name.",
                    engineUsed = "Diya Instant",
                )
            }
            norm in setOf("tum kaun ho", "who are you", "apna intro do", "tell me about yourself", "तुम कौन हो") -> {
                DiyaActionPlan(
                    reply = if (isEn) {
                        "I'm ${cfg.assistantName}, your real-time AI voice companion! Just tell me anything you need."
                    } else {
                        "Main ${cfg.assistantName} hoon, $name — aapki super-fast personal AI assistant! Boliye kya madad karoon?"
                    },
                    engineUsed = "Diya Instant",
                )
            }
            norm in setOf("volume up", "volume badhao", "awaaz badhao", "sound badhao", "आवाज़ बढ़ाओ") -> {
                DiyaActionPlan(reply = "Volume increased!", actionType = "VOLUME_UP", engineUsed = "Diya Instant")
            }
            norm in setOf("volume down", "volume kam karo", "awaaz kam karo", "sound kam karo", "आवाज़ कम करो") -> {
                DiyaActionPlan(reply = "Volume decreased!", actionType = "VOLUME_DOWN", engineUsed = "Diya Instant")
            }
            norm in setOf("volume mute", "mute volume", "awaaz band karo", "sound mute karo") -> {
                DiyaActionPlan(reply = "Audio muted!", actionType = "VOLUME_MUTE", engineUsed = "Diya Instant")
            }
            norm in setOf("volume full", "volume max", "full volume", "फुल वॉल्यूम") -> {
                DiyaActionPlan(reply = "Volume set to max!", actionType = "VOLUME_MAX", engineUsed = "Diya Instant")
            }
            (norm.contains("flashlight") || norm.contains("torch") || norm.contains("टॉर्च") || norm.contains("फ्लैशलाइट")) &&
                (norm.contains(" on") || norm.contains("chalu") || norm.contains("jalao") || norm.contains("चालू") || norm.endsWith("on")) -> {
                DiyaActionPlan(reply = "Flashlight ON!", actionType = "TORCH_ON", engineUsed = "Diya Instant")
            }
            (norm.contains("flashlight") || norm.contains("torch") || norm.contains("टॉर्च") || norm.contains("फ्लैशलाइट")) &&
                (norm.contains("off") || norm.contains("band") || norm.contains("bujhao") || norm.contains("बंद")) -> {
                DiyaActionPlan(reply = "Flashlight OFF!", actionType = "TORCH_OFF", engineUsed = "Diya Instant")
            }
            norm.contains("stopwatch") && (norm.contains("start") || norm.contains("chalu") || norm.contains("shuru") || norm.contains("लगा") || norm.contains("चालू")) -> {
                DiyaActionPlan(reply = "Stopwatch started!", actionType = "START_STOPWATCH", engineUsed = "Diya Instant")
            }
            norm.contains("stopwatch") && (norm.contains("stop") || norm.contains("rok") || norm.contains("band") || norm.contains("पॉज़")) -> {
                DiyaActionPlan(reply = "Stopwatch stopped!", actionType = "STOP_STOPWATCH", engineUsed = "Diya Instant")
            }
            norm.contains("stopwatch") && norm.contains("reset") -> {
                DiyaActionPlan(reply = "Stopwatch reset!", actionType = "RESET_STOPWATCH", engineUsed = "Diya Instant")
            }
            norm.contains("stopwatch") && norm.contains("lap") -> {
                DiyaActionPlan(reply = "Lap recorded!", actionType = "LAP_STOPWATCH", engineUsed = "Diya Instant")
            }
            norm in setOf("open camera", "camera kholo", "कैमरा खोलो") -> {
                DiyaActionPlan(reply = "Opening Camera!", actionType = "OPEN_CAMERA", engineUsed = "Diya Instant")
            }
            norm in setOf("open calculator", "calculator kholo", "कैलकुलेटर खोलो") -> {
                DiyaActionPlan(reply = "Opening Calculator!", actionType = "OPEN_CALCULATOR", engineUsed = "Diya Instant")
            }
            norm in setOf("open calendar", "calendar kholo", "कैलेंडर खोलो") -> {
                DiyaActionPlan(reply = "Opening Calendar!", actionType = "OPEN_CALENDAR", engineUsed = "Diya Instant")
            }
            norm in setOf("open youtube", "youtube kholo", "यूट्यूब खोलो") -> {
                DiyaActionPlan(reply = "Opening YouTube!", actionType = "OPEN_APP", actionTarget = "YouTube", engineUsed = "Diya Instant")
            }
            norm in setOf("open whatsapp", "whatsapp kholo", "व्हाट्सएप खोलो") -> {
                DiyaActionPlan(reply = "Opening WhatsApp!", actionType = "OPEN_APP", actionTarget = "WhatsApp", engineUsed = "Diya Instant")
            }
            norm in setOf("open web studio", "web studio kholo", "website studio kholo", "coding studio kholo") -> {
                DiyaActionPlan(reply = "Opening Website Studio!", actionType = "OPEN_WEB_STUDIO", engineUsed = "Diya Instant")
            }
            norm in setOf(
                "open downloader", "video downloader", "open video downloader",
                "downloader kholo", "video download", "download video",
            ) -> {
                DiyaActionPlan(reply = "Opening Video Downloader!", actionType = "OPEN_VIDEO_DOWNLOADER", engineUsed = "Diya Instant")
            }
            DiyaVideoDownloader.extractBestVideoUrl(rawText)?.let { url ->
                val isMedia = DiyaVideoDownloader.isAutoDetectableMediaUrl(url)
                val mentionsDownload = norm.contains("download") || norm.contains("डाउनलोड") || norm.trim() == url.lowercase()
                isMedia && mentionsDownload
            } == true -> {
                val url = DiyaVideoDownloader.extractBestVideoUrl(rawText)!!
                DiyaActionPlan(
                    reply = "Opening Video Downloader for ${DiyaVideoDownloader.classifyPlatform(url).displayName} link!",
                    actionType = "OPEN_VIDEO_DOWNLOADER",
                    actionTarget = url,
                    engineUsed = "Diya Instant",
                )
            }
            norm in setOf("open marketing", "marketing kholo", "marketing studio kholo", "marketing lab kholo") -> {
                DiyaActionPlan(reply = "Opening Marketing Studio!", actionType = "OPEN_MARKETING_STUDIO", engineUsed = "Diya Instant")
            }
            norm in setOf("open browser", "browser kholo", "smart browser kholo", "google kholo") -> {
                DiyaActionPlan(reply = "Opening Smart Browser!", actionType = "OPEN_URL", actionTarget = "https://www.google.com", engineUsed = "Diya Instant")
            }
            norm in setOf("open settings", "settings kholo", "सेटिंग्स खोलो") -> {
                DiyaActionPlan(reply = "Opening Settings!", actionType = "OPEN_SETTINGS_TAB", engineUsed = "Diya Instant")
            }
            norm in setOf("open chat", "chat kholo") -> {
                DiyaActionPlan(reply = "Opening Chat!", actionType = "OPEN_CHAT_TAB", engineUsed = "Diya Instant")
            }
            norm in setOf("take screenshot", "screenshot lo", "स्क्रीनशॉट लो", "screenshot") -> {
                DiyaActionPlan(reply = "Taking screenshot!", actionType = "TAKE_SCREENSHOT", actionTarget = "save", engineUsed = "Diya Instant")
            }
            (norm.contains("screen recording") || norm.contains("स्क्रीन रिकॉर्डिंग")) &&
                (norm.contains("stop") || norm.contains("band") || norm.contains("rok") || norm.contains("बंद")) -> {
                DiyaActionPlan(reply = "Stopping screen recording!", actionType = "STOP_SCREEN_RECORDING", engineUsed = "Diya Instant")
            }
            (norm.contains("screen recording") || norm.contains("स्क्रीन रिकॉर्डिंग")) &&
                (norm.contains("start") || norm.contains("chalu") || norm.contains("shuru") || norm.contains("on") || norm.contains("चालू")) -> {
                DiyaActionPlan(reply = "Starting screen recording!", actionType = "START_SCREEN_RECORDING", engineUsed = "Diya Instant")
            }
            DiyaWakeSleepHelper.parseStopOrBackCommand(rawText, cfg.assistantName) != DiyaWakeSleepHelper.StopCommand.NONE -> {
                val stopCmd = DiyaWakeSleepHelper.parseStopOrBackCommand(rawText, cfg.assistantName)
                stopAutonomousTask()
                engineHub.stopSpeaking()
                liveSession.interruptPlayback()
                if (stopCmd == DiyaWakeSleepHelper.StopCommand.STOP_AND_BACK) {
                    DiyaAccessibilityService.cancelAllAndGoBack()
                    DiyaActionPlan(reply = "Ruk gayi aur back kar diya!", engineUsed = "Diya Instant Stop+Back")
                } else {
                    DiyaActionPlan(reply = "Ruk gayi! Ab kya karun?", engineUsed = "Diya Instant Stop")
                }
            }
            DiyaWakeSleepHelper.parseUiNavigationCommand(rawText, cfg.assistantName) != null -> {
                when (val nav = DiyaWakeSleepHelper.parseUiNavigationCommand(rawText, cfg.assistantName)!!) {
                    is DiyaWakeSleepHelper.UiNavCommand.ScrollSequence -> DiyaActionPlan(
                        reply = if (nav.steps.size == 1) {
                            if (nav.steps.first() == "UP") "Up!" else "Down!"
                        } else {
                            "Scroll done!"
                        },
                        actionType = "PHONE_UI_ACTION",
                        actionTarget = "scroll_seq",
                        actionValue = nav.steps.joinToString(","),
                        engineUsed = "Diya Instant Scroll",
                    )
                    is DiyaWakeSleepHelper.UiNavCommand.ClickTarget -> DiyaActionPlan(
                        reply = "${nav.target} click!",
                        actionType = "PHONE_UI_ACTION",
                        actionTarget = "tap",
                        actionValue = nav.target,
                        engineUsed = "Diya Instant Click",
                    )
                    is DiyaWakeSleepHelper.UiNavCommand.GlobalNav -> DiyaActionPlan(
                        reply = "${nav.action.lowercase().replaceFirstChar { it.uppercase() }}!",
                        actionType = "PHONE_UI_ACTION",
                        actionTarget = nav.action.lowercase(),
                        engineUsed = "Diya Instant Nav",
                    )
                }
            }
            DiyaWakeSleepHelper.parseActiveCallAction(rawText, cfg.assistantName) != null -> {
                val act = DiyaWakeSleepHelper.parseActiveCallAction(rawText, cfg.assistantName)!!
                val replyMsg = when (act) {
                    "ANSWER_CALL" -> "Answering the call!"
                    "END_CALL" -> "Ending the call!"
                    "CALL_SPEAKER_ON" -> "Turning speakerphone ON!"
                    "CALL_SPEAKER_OFF" -> "Turning speakerphone OFF!"
                    "CALL_MUTE" -> "Call mic muted!"
                    "CALL_UNMUTE" -> "Call mic unmuted!"
                    "ENABLE_AUTO_ANSWER" -> "Auto-Answer ON! I will answer incoming calls after ${cfg.autoAnswerDelaySec} seconds."
                    "DISABLE_AUTO_ANSWER" -> "Auto-Answer turned OFF."
                    else -> "Done!"
                }
                DiyaActionPlan(reply = replyMsg, actionType = act, engineUsed = "Diya Instant Call Control")
            }
            DiyaWakeSleepHelper.parseCompoundMessageAndCall(rawText, cfg.assistantName) != null -> {
                val c = DiyaWakeSleepHelper.parseCompoundMessageAndCall(rawText, cfg.assistantName)!!
                val resolvedTarget = com.example.data.DiyaSessionMemory.resolveContact(
                    c.target,
                    _pendingReplyNotification.value?.title
                        ?: DiyaNotificationListener.latestIncoming.value?.title.orEmpty(),
                )
                if (resolvedTarget.isBlank()) {
                    DiyaActionPlan(
                        reply = "Who should I send '${c.messageBody}' to and call? Say a name or number.",
                        actionType = "NONE",
                        engineUsed = "Diya Instant Call Prompt",
                    )
                } else {
                    com.example.data.DiyaSessionMemory.recordContact(resolvedTarget)
                    com.example.data.DiyaSessionMemory.recordMessage(c.messageBody)
                    // Launch message send first, then queue dial right behind it
                    viewModelScope.launch(Dispatchers.IO) {
                        val msgPlan = DiyaActionPlan(
                            reply = "",
                            actionType = "WHATSAPP_SEND_MESSAGE",
                            actionTarget = resolvedTarget,
                            actionValue = c.messageBody,
                        )
                        actionExecutor.execute(msgPlan, cfg) { url -> openBrowser(url) }
                        delay(2_800L)
                        val callPlan = DiyaActionPlan(
                            reply = "",
                            actionType = if (c.isWhatsAppCall) "WHATSAPP_CALL" else "DIAL_NUMBER",
                            actionTarget = resolvedTarget,
                        )
                        actionExecutor.execute(callPlan, cfg) { url -> openBrowser(url) }
                    }
                    DiyaActionPlan(
                        reply = "Got it! Sending '${c.messageBody}' to $resolvedTarget and calling right away!",
                        actionType = "NONE",
                        engineUsed = "Diya Compound Msg+Call",
                    )
                }
            }
            DiyaWakeSleepHelper.parseEmailCommand(rawText, cfg.assistantName) != null -> {
                val em = DiyaWakeSleepHelper.parseEmailCommand(rawText, cfg.assistantName)!!
                val resolvedRecipient = when {
                    em.recipient.isNotBlank() && !com.example.data.DiyaSessionMemory.isPronounTarget(em.recipient) -> em.recipient
                    com.example.data.DiyaSessionMemory.lastMentionedEmail.isNotBlank() -> com.example.data.DiyaSessionMemory.lastMentionedEmail
                    else -> com.example.data.DiyaSessionMemory.resolveContact(em.recipient)
                }
                if (resolvedRecipient.isNotBlank()) {
                    if (resolvedRecipient.contains("@")) com.example.data.DiyaSessionMemory.recordEmail(resolvedRecipient)
                    else com.example.data.DiyaSessionMemory.recordContact(resolvedRecipient)
                }
                com.example.data.DiyaSessionMemory.recordApp("Gmail")
                com.example.data.DiyaSessionMemory.recordMessage(em.body)
                val subj = em.subject.ifBlank { "Message from Diya" }
                DiyaActionPlan(
                    reply = "Writing and sending email to $resolvedRecipient!",
                    actionType = "SEND_EMAIL",
                    actionTarget = resolvedRecipient,
                    actionValue = "$subj|${em.body}",
                    engineUsed = "Diya Instant Email",
                )
            }
            DiyaWakeSleepHelper.parseAppPromptTask(rawText, cfg.assistantName) != null -> {
                val task = DiyaWakeSleepHelper.parseAppPromptTask(rawText, cfg.assistantName)!!
                com.example.data.DiyaSessionMemory.recordApp(task.appName)
                com.example.data.DiyaSessionMemory.recordMessage(task.prompt)
                DiyaAccessibilityService.scheduleAppPromptAutoSend(
                    targetApp = task.appName,
                    promptText = task.prompt,
                    shouldDownload = task.shouldDownload,
                )
                val dlTail = if (task.shouldDownload) " and downloading the result" else ""
                DiyaActionPlan(
                    reply = "Opening ${task.appName}, entering '${task.prompt}', sending it$dlTail!",
                    actionType = "OPEN_APP",
                    actionTarget = task.appName,
                    actionValue = task.prompt,
                    engineUsed = "Diya Auto App Agent",
                )
            }
            DiyaWakeSleepHelper.parseWhatsAppMessageCommand(rawText, cfg.assistantName) != null -> {
                val (rawTarget, body) = DiyaWakeSleepHelper.parseWhatsAppMessageCommand(rawText, cfg.assistantName)!!
                val target = com.example.data.DiyaSessionMemory.resolveContact(
                    rawTarget,
                    _pendingReplyNotification.value?.title
                        ?: DiyaNotificationListener.latestIncoming.value?.title.orEmpty(),
                )
                if (target.isNotBlank()) com.example.data.DiyaSessionMemory.recordContact(target)
                com.example.data.DiyaSessionMemory.recordMessage(body)
                DiyaActionPlan(
                    reply = "Sending WhatsApp message to $target: $body",
                    actionType = "WHATSAPP_SEND_MESSAGE",
                    actionTarget = target,
                    actionValue = body,
                    engineUsed = "Diya Instant Message",
                )
            }
            DiyaWakeSleepHelper.parseCallCommand(rawText, cfg.assistantName) != null -> {
                val parsed = DiyaWakeSleepHelper.parseCallCommand(rawText, cfg.assistantName)!!
                val resolvedTarget = when {
                    parsed.target.isNotBlank() && !com.example.data.DiyaSessionMemory.isPronounTarget(parsed.target) -> parsed.target
                    else -> com.example.data.DiyaSessionMemory.resolveContact(
                        parsed.target,
                        _pendingReplyNotification.value?.title
                            ?: DiyaNotificationListener.latestIncoming.value?.title.orEmpty(),
                    )
                }
                if (resolvedTarget.isNotBlank()) {
                    com.example.data.DiyaSessionMemory.recordContact(resolvedTarget)
                }
                when {
                    resolvedTarget.isBlank() -> DiyaActionPlan(
                        reply = if (parsed.isWhatsApp) {
                            "Who should I call on WhatsApp? Say a name or number."
                        } else {
                            "Who should I call? Say a name or number."
                        },
                        actionType = "NONE",
                        engineUsed = "Diya Instant Call Prompt",
                    )
                    parsed.isWhatsApp -> DiyaActionPlan(
                        reply = "Calling $resolvedTarget on WhatsApp!",
                        actionType = "WHATSAPP_CALL",
                        actionTarget = if (parsed.isVideo) "video $resolvedTarget" else resolvedTarget,
                        engineUsed = "Diya Instant Call",
                    )
                    else -> DiyaActionPlan(
                        reply = "Calling $resolvedTarget!",
                        actionType = "DIAL_NUMBER",
                        actionTarget = resolvedTarget,
                        engineUsed = "Diya Instant Call",
                    )
                }
            }
            (norm.contains("timer") || norm.contains("टाइमर")) &&
                (norm.contains("lagao") || norm.contains("laga") || norm.contains("set") || norm.contains("start") || norm.contains("chalu") || norm.contains("लगाओ") || Regex("\\d+").containsMatchIn(norm)) -> {
                val secs = actionExecutor.parseTimerSeconds(rawText)
                val label = if (secs >= 60 && secs % 60 == 0) "${secs / 60} minute" else "$secs seconds"
                DiyaActionPlan(
                    reply = "Timer set for $label!",
                    actionType = "SET_TIMER",
                    actionTarget = "Diya Timer",
                    actionValue = secs.toString(),
                    engineUsed = "Diya Instant",
                )
            }
            (norm.contains("alarm") || norm.contains("अलार्म")) &&
                (norm.contains("lagao") || norm.contains("laga") || norm.contains("set") || norm.contains("लगाओ") || Regex("\\d+").containsMatchIn(norm)) -> {
                val (hr, min) = actionExecutor.parseAlarmHourMinute(rawText)
                val hhmm = "%02d:%02d".format(hr, min)
                DiyaActionPlan(
                    reply = "Alarm set for $hhmm!",
                    actionType = "SET_ALARM",
                    actionTarget = hhmm,
                    actionValue = "Diya Alarm",
                    engineUsed = "Diya Instant",
                )
            }
            norm in setOf("gana bajao", "gaana bajao", "play music", "play song", "music chalao", "गाना बजाओ", "म्यूजिक चलाओ") -> {
                DiyaActionPlan(
                    reply = "Playing ${cfg.favouriteSong}!",
                    actionType = "PLAY_MUSIC",
                    actionTarget = cfg.favouriteSong,
                    engineUsed = "Diya Instant",
                )
            }
            norm in setOf("wifi settings", "wifi kholo", "वाईफाई खोलो") -> {
                DiyaActionPlan(reply = "Opening Wi-Fi settings!", actionType = "OPEN_WIFI_SETTINGS", engineUsed = "Diya Instant")
            }
            norm in setOf("bluetooth settings", "bluetooth kholo", "ब्लूटूथ खोलो") -> {
                DiyaActionPlan(reply = "Opening Bluetooth settings!", actionType = "OPEN_BLUETOOTH_SETTINGS", engineUsed = "Diya Instant")
            }
            norm in setOf("hotspot settings", "hotspot kholo", "हॉटस्पॉट खोलो") -> {
                DiyaActionPlan(reply = "Opening Hotspot settings!", actionType = "OPEN_HOTSPOT_SETTINGS", engineUsed = "Diya Instant")
            }
            (norm.contains("website") || norm.contains("web app") || norm.contains("landing page") || norm.contains("वेबसाइट")) &&
                (norm.contains("banao") || norm.contains("bana") || norm.contains("create") || norm.contains("build") || norm.contains("make") || norm.contains("design") || norm.contains("बनाओ") || norm.contains("बना")) &&
                !norm.contains("edit") && !norm.contains("change") -> {
                val targetStack = when {
                    norm.contains("node") || norm.contains("express") || norm.contains("backend") -> "NODEJS"
                    norm.contains("react") -> "REACT"
                    else -> "HTML"
                }
                DiyaActionPlan(
                    reply = "Sure! Drafting the architecture prompt and starting your website build right now!",
                    actionType = "BUILD_WEBSITE",
                    actionTarget = targetStack,
                    actionValue = rawText.trim(),
                    engineUsed = "Diya Autonomous Studio",
                )
            }
            else -> null
        }
    }

    private suspend fun handleActionPlan(
        plan: DiyaActionPlan,
        cfg: LocalAppConfig,
        macrosList: List<VoiceMacro>,
    ): String? {
        if (plan.actionType != "NONE" && plan.actionType != "REPLY_NOTIFICATION") {
            clearPendingReply()
        }
        val uid = _signedInUserId.value
        return when (plan.actionType) {
            "SAVE_MEMORY" -> {
                val title = plan.memoryTitle.ifBlank { "Saved Note" }
                val content = plan.memoryContent.ifBlank { plan.reply }
                if (uid != null) {
                    repository.addMemory(title, content, "Personal", 4, source = "VOICE")
                } else {
                    localPrefs.addLocalMemory(title, content, "Personal", 4)
                }
                "Yaad save kar li: $title"
            }
            "ADD_REMINDER" -> {
                val title = plan.reminderTitle.ifBlank { "Diya Reminder" }
                val due: Long
                val noteLabel: String
                if (plan.reminderMinutes <= 0 && plan.actionTarget.contains(":")) {
                    val (hr, min) = actionExecutor.parseAlarmHourMinute(plan.actionTarget)
                    val cal = java.util.Calendar.getInstance().apply {
                        set(java.util.Calendar.HOUR_OF_DAY, hr)
                        set(java.util.Calendar.MINUTE, min)
                        set(java.util.Calendar.SECOND, 0)
                        set(java.util.Calendar.MILLISECOND, 0)
                        if (timeInMillis <= System.currentTimeMillis()) {
                            add(java.util.Calendar.DAY_OF_YEAR, 1)
                        }
                    }
                    due = cal.timeInMillis
                    noteLabel = "%02d:%02d".format(hr, min)
                } else {
                    val mins = plan.reminderMinutes.coerceAtLeast(1)
                    due = System.currentTimeMillis() + mins * 60_000L
                    noteLabel = "$mins min"
                }
                val id = if (uid != null) {
                    repository.addReminder(title, due, ReminderRepeat.ONCE, "Created via ${cfg.assistantName}").getOrNull()
                } else {
                    localPrefs.addLocalReminder(title, due, ReminderRepeat.ONCE, "Created via ${cfg.assistantName}")
                }
                if (id != null) {
                    ReminderReceiver.schedule(appContext, id, title, due, "${cfg.assistantName} Reminder")
                    "Reminder set ($noteLabel): $title"
                } else {
                    "Could not save reminder"
                }
            }
            "SET_TIMER" -> {
                val secs = actionExecutor.parseTimerSeconds(plan.actionValue.ifBlank { plan.actionTarget })
                startInAppTimer(secs, plan.actionTarget)
                actionExecutor.execute(plan, cfg) { url -> openBrowser(url) }
            }
            "START_STOPWATCH" -> startStopwatch()
            "STOP_STOPWATCH" -> stopStopwatch()
            "RESET_STOPWATCH" -> resetStopwatch()
            "LAP_STOPWATCH" -> lapStopwatch()
            "BUILD_WEBSITE" -> {
                val stack = WebStack.safeFrom(plan.actionTarget)
                val sitePrompt = plan.actionValue.ifBlank { plan.reply }
                generateOrEditWebProject(sitePrompt, stack, isEdit = false)
                "Opening Website Studio to build ${stack.label}..."
            }
            "EDIT_WEBSITE" -> {
                val editPrompt = plan.actionValue.ifBlank { plan.reply }
                val stack = WebStack.safeFrom(_activeWebProject.value?.stack ?: plan.actionTarget)
                generateOrEditWebProject(editPrompt, stack, isEdit = _activeWebProject.value != null)
                "Applying edit in Website Studio..."
            }
            "BROWSE_AND_READ" -> {
                val target = plan.actionTarget.ifBlank { plan.actionValue }
                val question = plan.actionValue.ifBlank { "Give a crisp summary and main points of this page" }
                openBrowser(target, autoQuestion = question)
                "Opening Smart Browser to read the page..."
            }
            "MARKETING_GENERATE" -> {
                val cType = plan.actionTarget.ifBlank { "Social & Reels" }
                val biz = plan.actionValue.ifBlank { plan.reply }
                generateMarketingCampaign(biz, cType, cfg.preferredLanguage)
                "Preparing campaign in Marketing Studio..."
            }
            "OPEN_WEB_STUDIO" -> {
                openWebStudio()
                "Opened Website & Code Studio"
            }
            "OPEN_VIDEO_DOWNLOADER" -> {
                openVideoDownloader(plan.actionTarget.takeIf { it.isNotBlank() }, autoAnalyze = true)
                "Opened Video Downloader"
            }
            "OPEN_MARKETING_STUDIO" -> {
                openMarketingHub()
                "Opened Marketing Lab"
            }
            "OPEN_CHAT_TAB" -> {
                navigateToTab("chat")
                "Opened Diya Chat"
            }
            "OPEN_MEMORY_TAB" -> {
                navigateToTab("memory")
                "Opened Memory & Tasks"
            }
            "OPEN_SETTINGS_TAB" -> {
                navigateToTab("settings")
                "Opened Settings"
            }
            "ADD_RULE" -> {
                val rule = plan.ruleText.ifBlank { plan.actionValue }.trim()
                if (rule.isNotBlank()) {
                    localPrefs.addCustomRule(rule)
                    "New rule saved: $rule"
                } else null
            }
            "RUN_MACRO" -> {
                val targetName = plan.actionTarget.trim().lowercase()
                val macro = macrosList.firstOrNull {
                    it.enabled && (it.name.lowercase().contains(targetName) ||
                        it.triggerPhrase.lowercase().contains(targetName))
                }
                if (macro != null) {
                    DiyaAccessibilityService.runMacroSteps(
                        stepsJson = macro.stepsJson,
                        paramValue = plan.actionValue,
                        openAppByName = { app -> actionExecutor.openAppByName(app) },
                    )
                } else {
                    "Shortcut '${plan.actionTarget}' not found"
                }
            }
            "TAKE_SCREENSHOT" -> takeScreenshotAndMaybeAnalyze(
                analyze = plan.actionTarget.equals("analyze", true),
            )
            "START_SCREEN_RECORDING" -> {
                requestStartScreenRecording()
                "Permission dialog shown to start screen recording."
            }
            "STOP_TASK" -> {
                stopAutonomousTask()
                engineHub.stopSpeaking()
                liveSession.interruptPlayback()
                "Ruk gayi! Saara automation stop kar diya."
            }
            "GO_BACK" -> {
                stopAutonomousTask()
                val ok = DiyaAccessibilityService.cancelAllAndGoBack()
                if (ok) "Ruk gayi aur back kar diya!" else "Ruk gayi! (Accessibility back unavailable)"
            }
            "AUTONOMOUS_PHONE_TASK" -> {
                val goal = plan.actionValue.ifBlank { plan.actionTarget }
                triggerAutonomousPhoneTask(goal)
                "Screen monitor active — working until finished: $goal"
            }
            "CHATGPT_IMAGE" -> generateImageAction(
                prompt = plan.actionValue.ifBlank { plan.actionTarget },
                preferChatGptApp = true,
            )
            "CHATGPT_ASK" -> askChatGptAction(
                question = plan.actionValue.ifBlank { plan.actionTarget },
            )
            "GENERATE_IMAGE" -> generateImageAction(
                prompt = plan.actionValue.ifBlank { plan.actionTarget },
                preferChatGptApp = false,
            )
            "SET_WAKEUP_ROUTINE" -> {
                val parts = plan.actionTarget.split(":")
                val hr = parts.getOrNull(0)?.trim()?.toIntOrNull()?.coerceIn(0, 23) ?: 6
                val min = parts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceIn(0, 59) ?: 0
                val prompt = plan.actionValue.ifBlank { cfg.wakeupCustomPrompt }
                saveWakeupRoutine(true, hr, min, prompt)
                "Daily wake-up briefing set for %02d:%02d!".format(hr, min)
            }
            "GO_TO_SLEEP" -> {
                clearPendingReply()
                DiyaForegroundService.setSleeping(true)
                "Standby • Say 'Hey ${cfg.assistantName}' to wake"
            }
            "WAKE_UP" -> {
                DiyaForegroundService.setSleeping(false)
                "I'm awake!"
            }
            "REPLY_NOTIFICATION" -> {
                val target = DiyaNotificationListener.findLatestReplyable(plan.actionTarget.ifBlank { null })
                val body = plan.actionValue.trim()
                if (target != null && body.isNotBlank() &&
                    DiyaNotificationListener.replyToNotification(appContext, target.key, body)
                ) {
                    clearPendingReply()
                    "Replied to ${target.title}: $body"
                } else {
                    "No replyable message found right now."
                }
            }
            "ENABLE_AUTO_ANSWER" -> {
                saveCallControlSettings(autoAnswerCallsEnabled = true)
                "Auto-Answer ON (${cfg.autoAnswerDelaySec}s delay)"
            }
            "DISABLE_AUTO_ANSWER" -> {
                saveCallControlSettings(autoAnswerCallsEnabled = false)
                "Auto-Answer OFF"
            }
            "RUN_WAKEUP_ANALYSIS" -> {
                viewModelScope.launch { runWakeupBriefingAndSpeak() }
                "Running morning briefing..."
            }
            "PHONE_UI_ACTION" -> {
                when (plan.actionTarget.trim().lowercase()) {
                    "scroll_seq" -> {
                        val steps = plan.actionValue.split(",").filter { it.isNotBlank() }
                        DiyaAccessibilityService.instance?.executeScrollSequence(steps)
                            ?: "Enable Accessibility Service in Settings to scroll."
                    }
                    "tap", "click" -> actionExecutor.smartTapOnScreen(plan.actionValue, cfg, aiEngine)
                    else -> actionExecutor.executePhoneUiAction(plan.actionTarget, plan.actionValue)
                }
            }
            else -> actionExecutor.execute(plan, cfg) { url -> openBrowser(url) }
        }
    }

    fun clearGeneratedImagePreview() {
        _generatedImagePreviewPath.value = null
    }

    fun triggerScreenshot(analyze: Boolean) {
        viewModelScope.launch {
            val res = takeScreenshotAndMaybeAnalyze(analyze)
            _lastActionNote.value = res
            _statusBanner.value = res
            if (!analyze) {
                speakLine(res)
            }
        }
    }

    suspend fun takeScreenshotAndMaybeAnalyze(analyze: Boolean): String {
        val (bmp, note) = DiyaAccessibilityService.takeScreenshotAndSave(appContext)
        if (analyze && bmp != null) {
            val cfg = config.value
            val replyPlan = runCatching {
                aiEngine.generateAssistantReply(
                    userMessage = "Is phone screenshot me kya dikh raha hai? Seedhe aur short Hinglish me samjhao.",
                    attachedImage = bmp,
                    config = cfg,
                    memories = memories.value.take(4),
                    macros = macros.value,
                    recentMessages = emptyList(),
                )
            }.getOrNull()
            if (replyPlan != null && replyPlan.reply.isNotBlank()) {
                _lastReply.value = replyPlan.reply
                _lastActionNote.value = note
                val uid = _signedInUserId.value
                if (uid != null) repository.appendMessage("ASSISTANT", replyPlan.reply, replyPlan.engineUsed, note)
                else localPrefs.appendLocalMessage("ASSISTANT", replyPlan.reply, replyPlan.engineUsed, note)
                speakLine(replyPlan.reply)
                return replyPlan.reply
            }
        }
        _lastActionNote.value = note
        _statusBanner.value = note
        return note
    }

    fun requestStartScreenRecording() {
        if (DiyaScreenRecordService.isRecording.value) {
            stopScreenRecording()
        } else {
            _screenRecordPermissionEvents.tryEmit(Unit)
        }
    }

    fun onScreenCapturePermissionResult(resultCode: Int, data: Intent?) {
        if (resultCode == Activity.RESULT_OK && data != null) {
            DiyaScreenRecordService.start(appContext, resultCode, data)
            val msg = "Screen recording started — video will save to Movies/Diya in Gallery!"
            _lastActionNote.value = msg
            _statusBanner.value = msg
            speakLine(msg)
        } else {
            _statusBanner.value = "Screen recording permission canceled."
        }
    }

    fun stopScreenRecording() {
        DiyaScreenRecordService.stop(appContext)
        val msg = "Screen recording stopped and saved to Gallery!"
        _lastActionNote.value = msg
        _statusBanner.value = msg
        speakLine(msg)
    }

    fun stopAutonomousTask() {
        activeAgentJob?.cancel()
        activeAgentJob = null
        _isAgentRunning.value = false
        com.example.automation.DiyaGlowOverlayManager.setPinnedTask(false)
        DiyaAccessibilityService.cancelPendingAutomationWatchers()
    }

    fun triggerAutonomousPhoneTask(goal: String) {
        if (goal.isBlank()) return
        activeAgentJob?.cancel()
        DiyaAccessibilityService.clearAutomationAbort()
        activeAgentJob = viewModelScope.launch {
            _isAgentRunning.value = true
            _isSending.value = true
            try {
                val res = runAutonomousPhoneTask(goal)
                _lastReply.value = res
                _lastActionNote.value = res
                _statusBanner.value = res
                val uid = _signedInUserId.value
                if (uid != null) repository.appendMessage("ASSISTANT", res, "Phone Agent", "Autonomous UI")
                else localPrefs.appendLocalMessage("ASSISTANT", res, "Phone Agent", "Autonomous UI")
                speakLine(res)
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isAgentRunning.value = false
                _isSending.value = false
            }
        }
    }

    private suspend fun waitForScreenChange(
        svc: DiyaAccessibilityService,
        previousSnapshot: String,
        maxWaitMs: Long = 900L,
    ) {
        val deadline = System.currentTimeMillis() + maxWaitMs
        while (System.currentTimeMillis() < deadline) {
            if (DiyaAccessibilityService.isAutomationAborted()) return
            delay(120L)
            if (DiyaAccessibilityService.isAutomationAborted()) return
            val nowTree = svc.readScreenTreeStructured()
            if (nowTree != previousSnapshot) return
        }
    }

    suspend fun runAutonomousPhoneTask(goal: String): String {
        val svc = DiyaAccessibilityService.instance
            ?: return "Enable Diya Accessibility Service in Settings for autonomous phone control."
        DiyaAccessibilityService.clearAutomationAbort()
        val cfg = config.value
        val goalLower = goal.lowercase()
        val isCallGoal = "call" in goalLower || "कॉल" in goalLower || "phone" in goalLower || "फोन" in goalLower
        val stepHistory = mutableListOf<String>()
        var consecutiveTapFails = 0
        var consecutiveAiFails = 0
        var lastActionSignature = ""
        var repeatedActionCount = 0
        val maxSteps = 25
        com.example.automation.DiyaGlowOverlayManager.setPinnedTask(true)
        com.example.automation.DiyaGlowOverlayManager.show(
            mode = com.example.automation.DiyaGlowMode.WORKING,
            statusText = "Starting: ${goal.take(36)}",
            onDismiss = { stopAutonomousTask() },
        )

        try {
        for (stepIdx in 0 until maxSteps) {
            currentCoroutineContext().ensureActive()
            if (DiyaAccessibilityService.isAutomationAborted()) {
                return "Ruk gayi! Automation stopped."
            }
            if (isCallGoal && com.example.automation.DiyaCallManager.callState.value.phase == com.example.automation.CallPhase.OFFHOOK) {
                return "Call connected!"
            }

            // Ultra-fast (<150ms) deterministic click pass BEFORE slow cloud AI!
            val fastHit = svc.tryFastDeterministicStep(goal)
            if (DiyaAccessibilityService.isAutomationAborted()) {
                return "Ruk gayi! Automation stopped."
            }
            if (fastHit != null) {
                consecutiveTapFails = 0
                consecutiveAiFails = 0
                stepHistory += fastHit
                _statusBanner.value = "Step ${stepIdx + 1}/$maxSteps: $fastHit"
                _lastActionNote.value = "Working • Step ${stepIdx + 1}: $fastHit"
                com.example.automation.DiyaGlowOverlayManager.updateStatus(
                    com.example.automation.DiyaGlowMode.WORKING,
                    fastHit,
                )
                delay(380L)
                continue
            }

            val pkg = svc.getCurrentPackageName()
            val tree = svc.readScreenTreeStructured()
            if (!pkg.contains("com.diya.android") && tree.length > 40) {
                com.example.data.DiyaSessionMemory.recordScreenObservation(pkg, tree)
            }
            val isSparse = tree == "No active window" || tree == "No UI elements found" || tree.length < 260
            val needVision = consecutiveTapFails > 0 || isSparse
            val bmp = if (needVision) svc.takeScreenshotBitmap() else null
            val decision = aiEngine.decideNextPhoneStep(goal, pkg, tree, stepHistory, cfg, bmp)
            val tool = decision.optString("tool", "fail").lowercase()
            val target = decision.optString("target", "")
            val text = decision.optString("text", "")
            val submit = decision.optBoolean("submit", false)
            val reason = decision.optString("reason", tool)
            if (DiyaAccessibilityService.isAutomationAborted()) {
                return "Ruk gayi! Automation stopped."
            }
            val actionSig = "${tree.hashCode()}|$tool|${target.lowercase()}"
            if (tool !in setOf("done", "wait", "fail")) {
                if (actionSig == lastActionSignature) {
                    repeatedActionCount++
                    if (repeatedActionCount >= 3) {
                        return "Screen stuck lag raha tha — ruk gayi taaki galat click na ho."
                    }
                } else {
                    lastActionSignature = actionSig
                    repeatedActionCount = 1
                }
            }
            _statusBanner.value = "Step ${stepIdx + 1}/$maxSteps: $reason"
            _lastActionNote.value = "Working • Step ${stepIdx + 1}: $reason"
            com.example.automation.DiyaGlowOverlayManager.updateStatus(
                com.example.automation.DiyaGlowMode.WORKING,
                "Step ${stepIdx + 1}: $reason",
            )

            if (DiyaAccessibilityService.isAutomationAborted()) {
                return "Ruk gayi! Automation stopped."
            }
            when (tool) {
                "open_app" -> {
                    consecutiveTapFails = 0
                    consecutiveAiFails = 0
                    val ok = actionExecutor.openAppByName(target)
                    stepHistory += if (ok) "Opened $target" else "Could not open $target"
                    waitForScreenChange(svc, tree, maxWaitMs = 1_100L)
                }
                "confirm_call" -> {
                    consecutiveAiFails = 0
                    DiyaAccessibilityService.scheduleDialerAutoCall(goal)
                    if ("whatsapp" in goalLower || "व्हाट्सएप" in goalLower) {
                        DiyaAccessibilityService.scheduleWhatsAppAutoCall(goal)
                    }
                    stepHistory += "Triggered auto-call button watcher"
                    waitForScreenChange(svc, tree, maxWaitMs = 1_000L)
                }
                "answer_call" -> {
                    consecutiveAiFails = 0
                    val ans = com.example.automation.DiyaCallManager.answerCall(appContext, turnOnSpeaker = true)
                    stepHistory += ans
                    waitForScreenChange(svc, tree, maxWaitMs = 1_000L)
                    if (com.example.automation.DiyaCallManager.callState.value.phase == com.example.automation.CallPhase.OFFHOOK) {
                        return "Answered call and turned speaker ON!"
                    }
                }
                "tap" -> {
                    consecutiveAiFails = 0
                    var ok = svc.tapByText(target)
                    if (!ok) {
                        val x = decision.optDouble("x", 0.0).toFloat()
                        val y = decision.optDouble("y", 0.0).toFloat()
                        if (x > 0f && y > 0f) {
                            ok = svc.tapAt(x, y)
                        }
                    }
                    consecutiveTapFails = if (ok) 0 else consecutiveTapFails + 1
                    stepHistory += if (ok) "Tapped $target" else "Tap failed: $target"
                    waitForScreenChange(svc, tree, maxWaitMs = 650L)
                }
                "tap_xy" -> {
                    consecutiveTapFails = 0
                    consecutiveAiFails = 0
                    val x = decision.optDouble("x", 0.0).toFloat()
                    val y = decision.optDouble("y", 0.0).toFloat()
                    if (x > 0f && y > 0f) svc.tapAt(x, y)
                    stepHistory += "Tapped @($x,$y)"
                    waitForScreenChange(svc, tree, maxWaitMs = 650L)
                }
                "swipe_up" -> {
                    consecutiveTapFails = 0
                    consecutiveAiFails = 0
                    val dm = appContext.resources.displayMetrics
                    svc.swipe(dm.widthPixels * 0.5f, dm.heightPixels * 0.78f, dm.widthPixels * 0.5f, dm.heightPixels * 0.35f, 280L)
                    stepHistory += "Swiped up"
                    waitForScreenChange(svc, tree, maxWaitMs = 700L)
                }
                "swipe_right" -> {
                    consecutiveTapFails = 0
                    consecutiveAiFails = 0
                    val dm = appContext.resources.displayMetrics
                    svc.swipe(dm.widthPixels * 0.22f, dm.heightPixels * 0.75f, dm.widthPixels * 0.82f, dm.heightPixels * 0.75f, 280L)
                    stepHistory += "Swiped right"
                    waitForScreenChange(svc, tree, maxWaitMs = 700L)
                }
                "type" -> {
                    consecutiveTapFails = 0
                    consecutiveAiFails = 0
                    val ok = svc.typeTextIntoFocused(text, target, submitEnter = submit)
                    stepHistory += if (ok) "Typed '$text'" else "Type failed"
                    waitForScreenChange(svc, tree, maxWaitMs = 700L)
                }
                "scroll_down" -> {
                    consecutiveAiFails = 0
                    svc.scrollForward()
                    stepHistory += "Scrolled down"
                    waitForScreenChange(svc, tree, maxWaitMs = 600L)
                }
                "scroll_up" -> {
                    consecutiveAiFails = 0
                    svc.scrollBackward()
                    stepHistory += "Scrolled up"
                    waitForScreenChange(svc, tree, maxWaitMs = 600L)
                }
                "back" -> {
                    consecutiveAiFails = 0
                    svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                    stepHistory += "Pressed Back"
                    waitForScreenChange(svc, tree, maxWaitMs = 650L)
                }
                "home" -> {
                    consecutiveAiFails = 0
                    svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                    stepHistory += "Pressed Home"
                    waitForScreenChange(svc, tree, maxWaitMs = 700L)
                }
                "wait" -> {
                    stepHistory += "Waited for screen"
                    delay(450L)
                }
                "done" -> {
                    if (isCallGoal && com.example.automation.DiyaCallManager.callState.value.phase != com.example.automation.CallPhase.OFFHOOK) {
                        DiyaAccessibilityService.scheduleDialerAutoCall(goal)
                        if ("whatsapp" in goalLower || "व्हाट्सएप" in goalLower) {
                            DiyaAccessibilityService.scheduleWhatsAppAutoCall(goal)
                        }
                        stepHistory += "Blocked early done — retrying call button"
                        delay(600L)
                    } else {
                        return reason.ifBlank { "Task completed!" }
                    }
                }
                "fail" -> {
                    consecutiveAiFails++
                    consecutiveTapFails++
                    stepHistory += "Retry $consecutiveAiFails after snag: $reason"
                    if (consecutiveAiFails == 2 && !DiyaAccessibilityService.isAutomationAborted()) {
                        svc.scrollForward()
                    }
                    if (consecutiveAiFails >= 4) {
                        return reason.ifBlank { "Target button nahi mila — ruk gayi, please screen check karo." }
                    }
                    delay(400L)
                }
                else -> {
                    consecutiveAiFails++
                    stepHistory += "Unknown step: $tool"
                    if (consecutiveAiFails >= 4) {
                        return reason.ifBlank { "Agla step clear nahi tha — ruk gayi." }
                    }
                    delay(350L)
                }
            }
        }
        return "Task complete (${stepHistory.size} steps)!"
        } finally {
            com.example.automation.DiyaGlowOverlayManager.setPinnedTask(false)
            if (!DiyaAccessibilityService.hasActiveWatcher()) {
                com.example.automation.DiyaGlowOverlayManager.hide(force = true)
            }
        }
    }

    fun triggerImageGeneration(prompt: String, preferChatGptApp: Boolean = false) {
        if (prompt.isBlank()) return
        viewModelScope.launch {
            _isSending.value = true
            try {
                val res = generateImageAction(prompt, preferChatGptApp)
                _lastReply.value = res
                _lastActionNote.value = res
                _statusBanner.value = res
                speakLine(res)
            } finally {
                _isSending.value = false
            }
        }
    }

    suspend fun generateImageAction(prompt: String, preferChatGptApp: Boolean): String {
        val cleanPrompt = prompt.trim().ifBlank { "A beautiful futuristic Indian sunrise digital art" }
        val cfg = config.value
        val hasChatGptApp = runCatching {
            appContext.packageManager.getPackageInfo("com.openai.chatgpt", 0)
        }.isSuccess
        val hasAccessibility = DiyaAccessibilityService.instance != null

        if (preferChatGptApp && hasChatGptApp && hasAccessibility) {
            val macro = macros.value.firstOrNull {
                it.enabled && it.name.contains("chatgpt image", ignoreCase = true)
            }
            if (macro != null) {
                val res = DiyaAccessibilityService.runMacroSteps(
                    stepsJson = macro.stepsJson,
                    paramValue = cleanPrompt,
                    openAppByName = { app -> actionExecutor.openAppByName(app) },
                )
                return "Sent image request to ChatGPT: $res"
            }
        }

        val generated = aiEngine.generateImageBitmap(cleanPrompt, cfg)
        if (generated != null) {
            val (bmp, engineLabel) = generated
            val savedPath = withContext(Dispatchers.IO) {
                DiyaAccessibilityService.saveBitmapToGallery(appContext, bmp, "Diya_AI_Art")
            }
            _generatedImagePreviewPath.value = savedPath
            val msgText = "Your image is ready ($engineLabel) and saved to Pictures/Diya in Gallery!"
            val uid = _signedInUserId.value
            if (uid != null) {
                repository.appendMessage("ASSISTANT", msgText, engineLabel, cleanPrompt)
            } else {
                localPrefs.appendLocalMessage("ASSISTANT", msgText, engineLabel, cleanPrompt, savedPath)
            }
            engineHub.playSfx(R.raw.sfx_msg_pop)
            return msgText
        }

        if (preferChatGptApp && hasChatGptApp) {
            val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Diya Prompt", cleanPrompt))
            actionExecutor.openAppByName("ChatGPT")
            return "Opened ChatGPT and copied your prompt — add a Gemini or OpenAI key in Settings for direct image generation, or enable Accessibility for ChatGPT."
        }
        return "Add a Gemini or OpenAI API key in Settings to generate images (or enable Accessibility for ChatGPT)."
    }

    suspend fun askChatGptAction(question: String): String {
        val cleanQ = question.trim()
        if (cleanQ.isEmpty()) return "What would you like to ask ChatGPT?"
        val hasChatGptApp = runCatching {
            appContext.packageManager.getPackageInfo("com.openai.chatgpt", 0)
        }.isSuccess
        if (hasChatGptApp && DiyaAccessibilityService.instance != null) {
            val macro = macros.value.firstOrNull {
                it.enabled && it.name.contains("chatgpt se poochho", ignoreCase = true)
            }
            if (macro != null) {
                val res = DiyaAccessibilityService.runMacroSteps(
                    stepsJson = macro.stepsJson,
                    paramValue = cleanQ,
                    openAppByName = { app -> actionExecutor.openAppByName(app) },
                )
                return "ChatGPT reply: ${res.take(280)}"
            }
        }
        val plan = aiEngine.generateAssistantReply(
            userMessage = cleanQ,
            attachedImage = null,
            config = config.value,
            memories = memories.value.take(5),
            macros = macros.value,
            recentMessages = messages.value,
        )
        return plan.reply
    }

    fun saveAutoListenEnabled(enabled: Boolean) {
        viewModelScope.launch {
            localPrefs.saveAutoListenEnabled(enabled)
        }
    }

    fun saveMayaFullDuplexLive(enabled: Boolean) {
        viewModelScope.launch {
            localPrefs.saveMayaFullDuplexLive(enabled)
        }
    }

    fun saveWakeupRoutine(enabled: Boolean, hour: Int, minute: Int, customPrompt: String) {
        viewModelScope.launch {
            localPrefs.saveWakeupRoutine(enabled, hour, minute, customPrompt)
            if (enabled) {
                ReminderReceiver.scheduleDailyWakeup(appContext, hour, minute)
                _statusBanner.value = "Daily wake-up alarm set for %02d:%02d!".format(hour, minute)
            } else {
                ReminderReceiver.cancelDailyWakeup(appContext)
                _statusBanner.value = "Daily wake-up alarm turned off."
            }
        }
    }

    fun runWakeupBriefingAndSpeak() {
        if (_isSending.value) return
        _isSending.value = true
        viewModelScope.launch {
            try {
                val cfg = config.value
                val activeReminders = reminders.value.filter { !it.completed }
                val remText = if (activeReminders.isEmpty()) "No pending reminders."
                else activeReminders.take(8).joinToString("; ") { it.title }
                val memText = if (memories.value.isEmpty()) "No saved memories."
                else memories.value.take(6).joinToString("; ") { "${it.title}: ${it.content}" }
                val notifText = DiyaNotificationListener.summarizeLatest()

                val fullPrompt = """
Subah ka Wake-Up Custom Prompt Analysis request:
User Custom Prompt: ${cfg.wakeupCustomPrompt}
Pending Reminders: $remText
Saved Memories: $memText
Recent Notifications: $notifText

Is sab ko analyze karke ${cfg.userDisplayName} ko ek warm, energetic aur useful morning briefing Hinglish me do (3-4 short crisp sentences, voice ke liye perfect).
                """.trimIndent()

                val plan = aiEngine.generateAssistantReply(
                    userMessage = fullPrompt,
                    attachedImage = null,
                    config = cfg,
                    memories = memories.value.take(6),
                    macros = macros.value,
                    recentMessages = emptyList(),
                )
                _lastReply.value = plan.reply
                _lastActionNote.value = "Wake-Up Custom Analysis Complete"
                val uid = _signedInUserId.value
                if (uid != null) {
                    repository.appendMessage("ASSISTANT", plan.reply, plan.engineUsed, "Morning Analysis")
                } else {
                    localPrefs.appendLocalMessage("ASSISTANT", plan.reply, plan.engineUsed, "Morning Analysis")
                }
                engineHub.playSfx(R.raw.sfx_turn_ping)
                engineHub.speak(
                    text = plan.reply,
                    voiceId = cfg.personaVoice,
                    ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
                    preferredLanguage = cfg.preferredLanguage,
                )
            } catch (e: Exception) {
                Log.e(TAG, "Wake-up briefing failed", e)
                _assistantError.value = "Morning analysis error: ${e.localizedMessage}"
            } finally {
                _isSending.value = false
            }
        }
    }

    fun processVadAudioWav(
        wavBytes: ByteArray,
        allowInterruptActiveAudio: Boolean = false,
        onFailure: () -> Unit = {},
    ) {
        if (_isSending.value || wavBytes.size < 2000) return
        if (!allowInterruptActiveAudio && (engineHub.isAudioPlayingNow() || NativeEngineHub.isAnyAudioPlaying())) return
        if (allowInterruptActiveAudio) {
            engineHub.stopSpeaking()
            liveSession.interruptPlayback()
        }
        _isSending.value = true
        _assistantError.value = null
        activeQueryJob?.cancel()
        activeQueryJob = viewModelScope.launch {
            try {
                val cfg = config.value
                val allMacros = macros.value
                val recentMessages = messages.value
                val res = aiEngine.transcribeAndReplyFromAudio(
                    wavBytes = wavBytes,
                    config = cfg,
                    memories = memories.value.take(6),
                    macros = allMacros,
                    recentMessages = recentMessages,
                )
                if (res == null) {
                    Log.w(TAG, "processVadAudioWav: audio STT returned null — notifying UI fallback")
                    onFailure()
                    return@launch
                }

                val (transcript, rawPlan) = res
                if (transcript.isBlank() || isLikelyEchoOfLastReply(transcript)) {
                    return@launch
                }

                // Respect Standby / Sleep Mode wake-word gate
                if (DiyaForegroundService.isSleeping.value) {
                    if (!DiyaWakeSleepHelper.isWakePhrase(transcript, cfg.assistantName) &&
                        rawPlan.actionType != "WAKE_UP"
                    ) {
                        return@launch
                    }
                    DiyaForegroundService.setSleeping(false)
                    engineHub.playSfx(R.raw.sfx_turn_ping)
                    val remainder = DiyaWakeSleepHelper.stripWakePrefix(transcript, cfg.assistantName)
                    if (remainder.isBlank()) {
                        val wakeMsg = "Yes ${cfg.userDisplayName}, I'm awake! How can I help?"
                        _lastReply.value = wakeMsg
                        liveSession.interruptPlayback()
                        engineHub.speak(wakeMsg, cfg.personaVoice, TtsEngineMode.safeFrom(cfg.ttsEngine), cfg.preferredLanguage)
                        return@launch
                    }
                }

                if (DiyaWakeSleepHelper.isSleepPhrase(transcript, cfg.assistantName) ||
                    rawPlan.actionType == "GO_TO_SLEEP"
                ) {
                    putAssistantToSleep(rawPlan.reply.takeIf { rawPlan.actionType == "GO_TO_SLEEP" })
                    return@launch
                }

                val callCoerced = coerceCallActionPlanIfNeeded(transcript, rawPlan, cfg)
                val plan = coerceWhatsAppVoiceNotePlanIfNeeded(transcript, callCoerced, cfg)

                // Pending notification voice reply (NEVER hijack voice commands like "call laga"!)
                val pendingNotif = _pendingReplyNotification.value
                val isPendingFresh = pendingNotif != null && (System.currentTimeMillis() - pendingReplyAtMs) < 45_000L
                val isCommand = DiyaWakeSleepHelper.looksLikeAssistantCommand(transcript, cfg.assistantName)
                if (isPendingFresh && pendingNotif != null && plan.actionType == "NONE" && !isCommand) {
                    if (DiyaWakeSleepHelper.isSkipReplyPhrase(transcript)) {
                        clearPendingReply()
                        val msg = "Okay, reply skipped."
                        _lastReply.value = msg
                        liveSession.interruptPlayback()
                        engineHub.speak(msg, cfg.personaVoice, TtsEngineMode.safeFrom(cfg.ttsEngine), cfg.preferredLanguage)
                        return@launch
                    }
                    val (isExplicit, explicitBody) = DiyaWakeSleepHelper.extractExplicitReplyBody(transcript)
                    val body = if (isExplicit) explicitBody else transcript.trim()
                    if (DiyaNotificationListener.replyToNotification(appContext, pendingNotif.key, body)) {
                        clearPendingReply()
                        val okMsg = "Replied to ${pendingNotif.title}: $body"
                        _lastReply.value = okMsg
                        _lastActionNote.value = "Replied to ${pendingNotif.title}"
                        liveSession.interruptPlayback()
                        engineHub.speak(okMsg, cfg.personaVoice, TtsEngineMode.safeFrom(cfg.ttsEngine), cfg.preferredLanguage)
                        return@launch
                    }
                }

                _liveUserTranscript.value = transcript
                val uid = _signedInUserId.value
                viewModelScope.launch(Dispatchers.IO) {
                    if (uid != null) {
                        repository.appendMessage("USER", transcript, "Voice VAD")
                    } else {
                        localPrefs.appendLocalMessage("USER", transcript, "Voice VAD", null)
                    }
                }

                val actionNote = handleActionPlan(plan, cfg, allMacros)
                val finalReply = if (
                    plan.actionType in listOf("DIAL_NUMBER", "WHATSAPP_CALL") &&
                    actionNote != null &&
                    ("nahi mila" in actionNote || "not found" in actionNote.lowercase() || "permission" in actionNote.lowercase() || "Kis contact" in actionNote || "which contact" in actionNote.lowercase() || "kis contact" in actionNote.lowercase())
                ) {
                    actionNote
                } else {
                    plan.reply
                }
                _lastReply.value = finalReply
                _lastActionNote.value = actionNote
                // Speak FIRST with 0ms DB overhead so voice starts instantaneously!
                liveSession.interruptPlayback()
                engineHub.playSfx(R.raw.sfx_msg_pop)
                engineHub.speak(
                    text = finalReply,
                    voiceId = cfg.personaVoice,
                    ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
                    preferredLanguage = cfg.preferredLanguage,
                )
                viewModelScope.launch(Dispatchers.IO) {
                    if (uid != null) {
                        repository.appendMessage("ASSISTANT", finalReply, plan.engineUsed, actionNote)
                    } else {
                        localPrefs.appendLocalMessage("ASSISTANT", finalReply, plan.engineUsed, actionNote)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "VAD audio turn failed", e)
                onFailure()
            } finally {
                _isSending.value = false
            }
        }
    }

    private suspend fun loadScaledBitmap(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(appContext.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val maxDim = maxOf(info.size.width, info.size.height)
                    if (maxDim > 1280) {
                        val scale = 1280f / maxDim
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1),
                        )
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(appContext.contentResolver, uri)
            }
        }.getOrNull()
    }

    fun runMacro(macro: VoiceMacro, paramInput: String) {
        viewModelScope.launch {
            _statusBanner.value = "Running '${macro.name}'..."
            val result = DiyaAccessibilityService.runMacroSteps(
                stepsJson = macro.stepsJson,
                paramValue = paramInput,
                openAppByName = { app -> actionExecutor.openAppByName(app) },
            )
            _statusBanner.value = result
        }
    }

    fun toggleMacro(macro: VoiceMacro) {
        viewModelScope.launch {
            val uid = _signedInUserId.value
            if (uid != null) repository.toggleMacro(macro.id, !macro.enabled)
            else localPrefs.toggleLocalMacro(macro.id)
        }
    }

    fun createMacro(name: String, intent: String, triggerPhrase: String, stepsJson: String) {
        viewModelScope.launch {
            val uid = _signedInUserId.value
            if (uid != null) repository.addMacro(name, intent, triggerPhrase, stepsJson)
            else localPrefs.addLocalMacro(name, intent, triggerPhrase, stepsJson)
            _statusBanner.value = "Shortcut '$name' added."
        }
    }

    fun deleteMacro(macroId: String) {
        viewModelScope.launch {
            val uid = _signedInUserId.value
            if (uid != null) repository.deleteMacro(macroId)
            else localPrefs.deleteLocalMacro(macroId)
        }
    }

    fun addMemory(title: String, content: String, category: String, importance: Int) {
        viewModelScope.launch {
            val uid = _signedInUserId.value
            if (uid != null) repository.addMemory(title, content, category, importance)
            else localPrefs.addLocalMemory(title, content, category, importance)
            _statusBanner.value = "Memory saved."
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            val uid = _signedInUserId.value
            if (uid != null) repository.deleteMemory(memoryId)
            else localPrefs.deleteLocalMemory(memoryId)
        }
    }

    fun addReminder(title: String, minutesFromNow: Int, repeatType: ReminderRepeat, notes: String?) {
        viewModelScope.launch {
            val due = System.currentTimeMillis() + minutesFromNow.coerceAtLeast(1) * 60_000L
            val uid = _signedInUserId.value
            val id = if (uid != null) {
                repository.addReminder(title, due, repeatType, notes).getOrNull()
            } else {
                localPrefs.addLocalReminder(title, due, repeatType, notes)
            }
            if (id != null) {
                ReminderReceiver.schedule(appContext, id, title, due, notes)
                _statusBanner.value = "Reminder set (in $minutesFromNow min)."
            }
        }
    }

    fun toggleReminder(reminder: ReminderItem) {
        viewModelScope.launch {
            val uid = _signedInUserId.value
            if (uid != null) repository.toggleReminderCompleted(reminder.id, !reminder.completed)
            else localPrefs.toggleLocalReminder(reminder.id)
        }
    }

    fun deleteReminder(reminderId: String) {
        viewModelScope.launch {
            val uid = _signedInUserId.value
            if (uid != null) repository.deleteReminder(reminderId)
            else localPrefs.deleteLocalReminder(reminderId)
        }
    }

    fun addCustomRule(rule: String) {
        viewModelScope.launch {
            localPrefs.addCustomRule(rule)
            _statusBanner.value = "Rule saved."
        }
    }

    fun removeCustomRule(rule: String) {
        viewModelScope.launch {
            localPrefs.removeCustomRule(rule)
        }
    }

    fun clearChat() {
        viewModelScope.launch {
            val uid = _signedInUserId.value
            if (uid != null) repository.clearConversation(messages.value)
            else localPrefs.clearLocalMessages()
        }
    }

    fun updateVadSensitivity(value: Float) {
        viewModelScope.launch { localPrefs.saveVadSensitivity(value) }
    }

    fun updateGuardianModel(modelId: String) {
        viewModelScope.launch {
            localPrefs.saveGuardianModel(modelId)
            _statusBanner.value = "Voice Guardian model updated."
        }
    }

    fun runNativeProbe() {
        _diagnosticReport.value = engineHub.runDiagnosticProbe()
    }

    override fun onCleared() {
        appUpdater.stopRealtimeCloudListener()
        liveSession.stop()
        engineHub.release()
        super.onCleared()
    }

    private companion object {
        const val TAG = "DiyaViewModel"
    }
}

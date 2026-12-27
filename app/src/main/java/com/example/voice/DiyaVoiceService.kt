package com.example.voice

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ai.DiyaAiEngine
import com.example.automation.CapturedNotification
import com.example.automation.DiyaActionExecutor
import com.example.automation.DiyaNotificationListener
import com.example.data.LocalServerPreferences
import com.example.data.ReminderRepeat
import com.example.data.TtsEngineMode
import com.example.engines.NativeEngineHub
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class DiyaForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var notifJob: Job? = null
    private var callJob: Job? = null
    private var autoAnswerJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private val localPrefs by lazy { LocalServerPreferences(applicationContext) }
    private val aiEngine by lazy { DiyaAiEngine() }
    private val engineHub by lazy { NativeEngineHub(applicationContext) }
    private val actionExecutor by lazy { DiyaActionExecutor(applicationContext, engineHub) }
    @Volatile
    private var lastBgSpokenReply: String = ""
    @Volatile
    private var bgPendingReply: CapturedNotification? = null
    @Volatile
    private var bgPendingReplyAtMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        engineHub.setNeuralVoiceSynthesizer { text, voiceId, lang ->
            val key = runCatching { kotlinx.coroutines.runBlocking { localPrefs.configFlow.firstOrNull()?.geminiApiKey } }
                .getOrNull()?.trim().orEmpty()
            aiEngine.synthesizeGeminiNeuralVoice(key, text, voiceId, lang)
        }
        engineHub.setVoiceNoteNeuralSynthesizer { text, voiceId, lang ->
            val key = runCatching { kotlinx.coroutines.runBlocking { localPrefs.configFlow.firstOrNull()?.geminiApiKey } }
                .getOrNull()?.trim().orEmpty()
            aiEngine.synthesizeGeminiNeuralVoice(key, text, voiceId, lang, forVoiceNote = true)
        }
        engineHub.setNeuralVoiceStreamer { text, voiceId, lang, onChunk ->
            val key = runCatching { kotlinx.coroutines.runBlocking { localPrefs.configFlow.firstOrNull()?.geminiApiKey } }
                .getOrNull()?.trim().orEmpty()
            aiEngine.streamGeminiNeuralVoice(key, text, voiceId, lang, onChunk)
        }
        engineHub.setNeuralStreamCanceller {
            aiEngine.cancelActiveVoiceStream()
        }
    }

    @SuppressLint("WakelockTimeout")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        ensureChannel(this)
        val stopIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, DiyaForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_VOICE_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Diya Always-On Assistant Active")
            .setContentText("Listening for WhatsApp, timers, and commands even with screen off")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_VOICE_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_VOICE_ID, notification)
        }

        runCatching {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Diya::ScreenOffAssistantLock").apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire()
            }
        }

        _isRunning.value = true
        startAudioMonitor()
        startNotificationReader()
        startIncomingCallHandler()
        return START_STICKY
    }

    private fun startIncomingCallHandler() {
        if (callJob?.isActive == true) return
        callJob = serviceScope.launch {
            com.example.automation.DiyaCallManager.incomingCallEvents.collect { ev ->
                if (isUiForeground.get()) return@collect
                val cfg = localPrefs.configFlow.firstOrNull() ?: return@collect
                val callerLabel = ev.displayName.ifBlank { ev.number.ifBlank { "Unknown" } }
                if (cfg.announceIncomingCalls && !_isSleeping.value) {
                    val announceText = if (cfg.autoAnswerCallsEnabled) {
                        "Incoming call from $callerLabel. I will auto-answer in ${cfg.autoAnswerDelaySec} seconds."
                    } else {
                        "Incoming call from $callerLabel. Should I answer or decline?"
                    }
                    DiyaAssistantHelper.wakeScreenBriefly(applicationContext, 6_000L)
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
                    autoAnswerJob = serviceScope.launch {
                        delay(cfg.autoAnswerDelaySec.coerceIn(2, 20) * 1000L)
                        if (com.example.automation.DiyaCallManager.callState.value.phase != com.example.automation.CallPhase.RINGING) {
                            return@launch
                        }
                        val ansResult = com.example.automation.DiyaCallManager.answerCall(applicationContext, turnOnSpeaker = true)
                        val answeredOk = com.example.automation.DiyaCallManager.wasLastAnswerSuccessful(ansResult)
                        if (!answeredOk) return@launch
                        com.example.automation.DiyaCallManager.markAutoAnswered()
                        delay(800L)
                        val greeting = cfg.autoAnswerGreeting.ifBlank {
                            "Hello! They are busy right now. This is Diya speaking — how can I help you?"
                        }
                        engineHub.speak(
                            text = greeting,
                            voiceId = cfg.personaVoice,
                            ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
                            preferredLanguage = cfg.preferredLanguage,
                        )
                        if (cfg.autoAnswerTalkBackEnabled) {
                            var waitedMs = 0L
                            while (engineHub.isSpeakingOrEchoCooling() && waitedMs < 12_000L) {
                                delay(150L)
                                waitedMs += 150L
                            }
                            if (com.example.automation.DiyaCallManager.callState.value.phase == com.example.automation.CallPhase.OFFHOOK) {
                                val wav = DiyaVadRecorder.captureSingleUtteranceWav(
                                    context = applicationContext,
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
                                    val recentHistory = localPrefs.localMessagesFlow.firstOrNull().orEmpty().takeLast(12)
                                    val res = aiEngine.transcribeAndReplyFromAudio(
                                        wavBytes = wav,
                                        config = cfg,
                                        memories = localPrefs.localMemoriesFlow.firstOrNull().orEmpty().take(8),
                                        macros = emptyList(),
                                        recentMessages = recentHistory,
                                    )
                                    val replyText = res?.second?.reply?.takeIf { it.isNotBlank() }
                                    if (replyText != null) {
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
    }

    private fun startNotificationReader() {
        if (notifJob?.isActive == true) return
        notifJob = serviceScope.launch {
            DiyaNotificationListener.incomingMessages.collect { notif ->
                if (isUiForeground.get()) return@collect
                val cfg = localPrefs.configFlow.firstOrNull() ?: return@collect
                if (!cfg.autoReadNotifications) return@collect
                if (_isSleeping.value) return@collect
                // HARD RULE: Only speak when phone is OFF/locked AND ONLY for WhatsApp, WhatsApp Business, or IMO!
                if (!DiyaNotificationListener.shouldSpeakIncomingNotification(applicationContext, notif)) {
                    return@collect
                }
                val spokenText = if (DiyaWakeSleepHelper.isOtpMessage(notif.text)) {
                    "OTP message from ${notif.title} on ${notif.appName}. Check your screen for security."
                } else if (notif.canReply) {
                    "Message from ${notif.title} on ${notif.appName}: ${notif.text}. Should I reply?"
                } else {
                    "${notif.appName} from ${notif.title}: ${notif.text}"
                }
                if (notif.canReply) {
                    bgPendingReply = notif
                    bgPendingReplyAtMs = System.currentTimeMillis()
                }
                if (isUiForeground.get() || NativeEngineHub.isAnySpeakingOrEchoCooling()) return@collect
                lastBgSpokenReply = spokenText
                DiyaAssistantHelper.wakeScreenBriefly(applicationContext, 4_000L)
                engineHub.playSfx(R.raw.sfx_msg_pop)
                engineHub.speak(
                    text = spokenText,
                    voiceId = cfg.personaVoice,
                    ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
                    preferredLanguage = cfg.preferredLanguage,
                )
            }
        }
    }

    private fun startAudioMonitor() {
        if (monitorJob?.isActive == true) return
        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            Log.w(TAG, "RECORD_AUDIO not granted; service running in idle state")
            return
        }

        monitorJob = serviceScope.launch {
            while (isActive) {
                try {
                    if (isUiForeground.get() || engineHub.isSpeakingOrEchoCooling()) {
                        _liveMicLevel.value = 0f
                        delay(120L)
                        continue
                    }

                    val cfg = localPrefs.configFlow.firstOrNull() ?: continue
                    val wav = DiyaVadRecorder.captureSingleUtteranceWav(
                        context = applicationContext,
                        vadSensitivity = cfg.vadSensitivity,
                        maxRecordMs = 22_000L,
                        onAmplitude = { _liveMicLevel.value = it },
                        shouldAbort = {
                            !isActive || isUiForeground.get() || engineHub.isSpeakingOrEchoCooling()
                        },
                    )
                    _liveMicLevel.value = 0f

                    if (wav == null || wav.size < 1600 || isUiForeground.get() || engineHub.isSpeakingOrEchoCooling()) {
                        delay(40L)
                        continue
                    }

                    val myTurnGen = bgTurnGeneration.incrementAndGet()
                    val memories = localPrefs.localMemoriesFlow.firstOrNull().orEmpty()
                    val macros = localPrefs.localMacrosFlow.firstOrNull().orEmpty()
                    val recentHistory = localPrefs.localMessagesFlow.firstOrNull().orEmpty().takeLast(20)
                    val res = aiEngine.transcribeAndReplyFromAudio(
                        wavBytes = wav,
                        config = cfg,
                        memories = memories.take(10),
                        macros = macros,
                        recentMessages = recentHistory,
                    ) ?: continue

                    // CRITICAL: If user opened the app or another reply already started speaking while AI was thinking,
                    // discard this background reply so Diya NEVER speaks twice with two different answers!
                    if (isUiForeground.get() || myTurnGen != bgTurnGeneration.get() || NativeEngineHub.isAnySpeakingOrEchoCooling()) {
                        continue
                    }

                    val (transcript, plan) = res
                    if (transcript.isBlank() || isLikelySelfEcho(transcript, lastBgSpokenReply)) {
                        continue
                    }

                    // CRITICAL: Instant STOP / STOP+BACK reflex works even if asleep or while automation is clicking!
                    val bgStopCmd = DiyaWakeSleepHelper.parseStopOrBackCommand(transcript, cfg.assistantName)
                    if (bgStopCmd != DiyaWakeSleepHelper.StopCommand.NONE || plan.actionType in setOf("STOP_TASK", "GO_BACK")) {
                        val doBack = bgStopCmd == DiyaWakeSleepHelper.StopCommand.STOP_AND_BACK || plan.actionType == "GO_BACK"
                        engineHub.stopSpeaking()
                        val stopReply = if (doBack) {
                            com.example.automation.DiyaAccessibilityService.cancelAllAndGoBack()
                            "Ruk gayi aur back kar diya!"
                        } else {
                            com.example.automation.DiyaAccessibilityService.cancelPendingAutomationWatchers()
                            "Ruk gayi! Ab kya karun?"
                        }
                        lastBgSpokenReply = stopReply
                        serviceScope.launch(Dispatchers.IO) {
                            localPrefs.appendLocalMessage("USER", transcript, "Screen-Off Voice", null)
                            localPrefs.appendLocalMessage("ASSISTANT", stopReply, "Diya Instant Stop", if (doBack) "Stopped + Back" else "Stopped")
                        }
                        engineHub.speak(
                            text = stopReply,
                            voiceId = cfg.personaVoice,
                            ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
                            preferredLanguage = cfg.preferredLanguage,
                        )
                        continue
                    }

                    // Wake / Sleep state machine for screen-off "Hey Diya" & "Hey Diya tum abhi jao"
                    if (_isSleeping.value) {
                        if (!DiyaWakeSleepHelper.isWakePhrase(transcript, cfg.assistantName) &&
                            plan.actionType != "WAKE_UP"
                        ) {
                            continue
                        }
                        _isSleeping.value = false
                        DiyaAssistantHelper.wakeScreenBriefly(applicationContext, 10_000L)
                        com.example.automation.DiyaGlowOverlayManager.showFromService(
                            context = applicationContext,
                            mode = com.example.automation.DiyaGlowMode.LISTENING,
                            statusText = "${cfg.assistantName} is listening...",
                            autoHideMs = 0L,
                        )
                        engineHub.playSfx(R.raw.sfx_turn_ping)
                        val cmdAfterWake = DiyaWakeSleepHelper.stripWakePrefix(transcript, cfg.assistantName)
                        if (cmdAfterWake.isBlank()) {
                            val wakeMsg = "Yes ${cfg.userDisplayName}, I'm listening!"
                            lastBgSpokenReply = wakeMsg
                            com.example.automation.DiyaGlowOverlayManager.updateStatus(
                                com.example.automation.DiyaGlowMode.SPEAKING,
                                wakeMsg,
                            )
                            engineHub.speak(
                                text = wakeMsg,
                                voiceId = cfg.personaVoice,
                                ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
                                preferredLanguage = cfg.preferredLanguage,
                            )
                            continue
                        }
                    } else {
                        DiyaAssistantHelper.wakeScreenBriefly(applicationContext, 9_000L)
                        com.example.automation.DiyaGlowOverlayManager.showFromService(
                            context = applicationContext,
                            mode = com.example.automation.DiyaGlowMode.THINKING,
                            statusText = transcript.take(44),
                            autoHideMs = 0L,
                        )
                    }

                    if (DiyaWakeSleepHelper.isSleepPhrase(transcript, cfg.assistantName) ||
                        plan.actionType == "GO_TO_SLEEP"
                    ) {
                        val bye = plan.reply.ifBlank {
                            "Okay ${cfg.userDisplayName}, going to standby. Just say Hey ${cfg.assistantName} whenever you need me!"
                        }
                        lastBgSpokenReply = bye
                        _isSleeping.value = true
                        engineHub.speak(
                            text = bye,
                            voiceId = cfg.personaVoice,
                            ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
                            preferredLanguage = cfg.preferredLanguage,
                        )
                        com.example.automation.DiyaGlowOverlayManager.hide(force = true)
                        continue
                    }

                    // Handle active call controls, instant scroll/click, compound msg+call, email, app prompt+send, WA msg & calls
                    val uiNavCmd = DiyaWakeSleepHelper.parseUiNavigationCommand(transcript, cfg.assistantName)
                    val callAction = DiyaWakeSleepHelper.parseActiveCallAction(transcript, cfg.assistantName)
                    val compoundMsgCall = DiyaWakeSleepHelper.parseCompoundMessageAndCall(transcript, cfg.assistantName)
                    val emailCmd = DiyaWakeSleepHelper.parseEmailCommand(transcript, cfg.assistantName)
                    val appPromptTask = DiyaWakeSleepHelper.parseAppPromptTask(transcript, cfg.assistantName)
                    val safePlan = when {
                        uiNavCmd != null -> when (uiNavCmd) {
                            is DiyaWakeSleepHelper.UiNavCommand.ScrollSequence -> plan.copy(
                                actionType = "PHONE_UI_ACTION",
                                actionTarget = "scroll_seq",
                                actionValue = uiNavCmd.steps.joinToString(","),
                                reply = if (uiNavCmd.steps.size == 1) {
                                    if (uiNavCmd.steps.first() == "UP") "Up!" else "Down!"
                                } else {
                                    "Scrolled!"
                                },
                            )
                            is DiyaWakeSleepHelper.UiNavCommand.ClickTarget -> plan.copy(
                                actionType = "PHONE_UI_ACTION",
                                actionTarget = "tap",
                                actionValue = uiNavCmd.target,
                                reply = "${uiNavCmd.target} click!",
                            )
                            is DiyaWakeSleepHelper.UiNavCommand.GlobalNav -> plan.copy(
                                actionType = "PHONE_UI_ACTION",
                                actionTarget = uiNavCmd.action.lowercase(),
                                actionValue = "",
                                reply = "${uiNavCmd.action.lowercase().replaceFirstChar { it.uppercase() }}!",
                            )
                        }
                        callAction != null -> plan.copy(
                            actionType = callAction,
                            reply = when (callAction) {
                                "ANSWER_CALL" -> "Answering the call!"
                                "END_CALL" -> "Ending the call!"
                                "CALL_SPEAKER_ON" -> "Speakerphone ON!"
                                "CALL_SPEAKER_OFF" -> "Speakerphone OFF!"
                                "CALL_MUTE" -> "Mic muted!"
                                "CALL_UNMUTE" -> "Mic unmuted!"
                                "ENABLE_AUTO_ANSWER" -> "Auto-Answer turned ON!"
                                "DISABLE_AUTO_ANSWER" -> "Auto-Answer turned OFF!"
                                else -> plan.reply
                            },
                        )
                        compoundMsgCall != null -> {
                            val resolvedTarget = com.example.data.DiyaSessionMemory.resolveContact(
                                compoundMsgCall.target,
                                bgPendingReply?.title ?: DiyaNotificationListener.latestIncoming.value?.title.orEmpty(),
                            )
                            if (resolvedTarget.isBlank()) {
                                plan.copy(
                                    reply = "Who should I send '${compoundMsgCall.messageBody}' to and call?",
                                    actionType = "NONE",
                                )
                            } else {
                                com.example.data.DiyaSessionMemory.recordContact(resolvedTarget)
                                com.example.data.DiyaSessionMemory.recordMessage(compoundMsgCall.messageBody)
                                serviceScope.launch {
                                    actionExecutor.execute(
                                        com.example.data.DiyaActionPlan(
                                            reply = "",
                                            actionType = "WHATSAPP_SEND_MESSAGE",
                                            actionTarget = resolvedTarget,
                                            actionValue = compoundMsgCall.messageBody,
                                        ),
                                        cfg,
                                    ) {}
                                    delay(2_800L)
                                    actionExecutor.execute(
                                        com.example.data.DiyaActionPlan(
                                            reply = "",
                                            actionType = if (compoundMsgCall.isWhatsAppCall) "WHATSAPP_CALL" else "DIAL_NUMBER",
                                            actionTarget = resolvedTarget,
                                        ),
                                        cfg,
                                    ) {}
                                }
                                plan.copy(
                                    reply = "Sending '${compoundMsgCall.messageBody}' to $resolvedTarget and calling now!",
                                    actionType = "NONE",
                                )
                            }
                        }
                        emailCmd != null -> {
                            val resolvedRecipient = when {
                                emailCmd.recipient.isNotBlank() && !com.example.data.DiyaSessionMemory.isPronounTarget(emailCmd.recipient) -> emailCmd.recipient
                                com.example.data.DiyaSessionMemory.lastMentionedEmail.isNotBlank() -> com.example.data.DiyaSessionMemory.lastMentionedEmail
                                else -> com.example.data.DiyaSessionMemory.resolveContact(emailCmd.recipient)
                            }
                            plan.copy(
                                reply = "Writing and sending email to $resolvedRecipient!",
                                actionType = "SEND_EMAIL",
                                actionTarget = resolvedRecipient,
                                actionValue = "${emailCmd.subject.ifBlank { "Message from Diya" }}|${emailCmd.body}",
                            )
                        }
                        appPromptTask != null -> {
                            com.example.data.DiyaSessionMemory.recordApp(appPromptTask.appName)
                            com.example.data.DiyaSessionMemory.recordMessage(appPromptTask.prompt)
                            com.example.automation.DiyaAccessibilityService.scheduleAppPromptAutoSend(
                                targetApp = appPromptTask.appName,
                                promptText = appPromptTask.prompt,
                                shouldDownload = appPromptTask.shouldDownload,
                            )
                            plan.copy(
                                reply = "Opening ${appPromptTask.appName} and sending '${appPromptTask.prompt}'!",
                                actionType = "OPEN_APP",
                                actionTarget = appPromptTask.appName,
                                actionValue = appPromptTask.prompt,
                            )
                        }
                        else -> {
                            val waMsg = DiyaWakeSleepHelper.parseWhatsAppMessageCommand(transcript, cfg.assistantName)
                            val wantsVoiceNote = DiyaActionExecutor.isVoiceNoteIntent(transcript)
                            if (wantsVoiceNote && plan.actionType in setOf("WHATSAPP_SEND_MESSAGE", "SEND_SMS")) {
                                val (cleanContact, cleanBody) = actionExecutor.cleanWhatsAppMessageParts(plan.actionTarget, plan.actionValue)
                                val (fbContact, fbBody) = actionExecutor.cleanWhatsAppMessageParts(transcript, "")
                                val target = cleanContact.ifBlank { fbContact }
                                val body = cleanBody.ifBlank { fbBody }
                                if (target.isNotBlank()) com.example.data.DiyaSessionMemory.recordContact(target)
                                com.example.data.DiyaSessionMemory.recordMessage(body)
                                plan.copy(
                                    reply = if (target.isNotBlank()) "$target ko voice note bhej rahi hoon!" else "Voice note bhej rahi hoon!",
                                    actionType = "WHATSAPP_SEND_VOICE_NOTE",
                                    actionTarget = target,
                                    actionValue = body,
                                )
                            } else if (waMsg != null && plan.actionType == "NONE") {
                                val target = com.example.data.DiyaSessionMemory.resolveContact(
                                    waMsg.first,
                                    bgPendingReply?.title ?: DiyaNotificationListener.latestIncoming.value?.title.orEmpty(),
                                )
                                val body = waMsg.second
                                if (target.isNotBlank()) com.example.data.DiyaSessionMemory.recordContact(target)
                                com.example.data.DiyaSessionMemory.recordMessage(body)
                                plan.copy(
                                    reply = if (wantsVoiceNote) "Sending voice note to $target: $body" else "Sending WhatsApp message to $target: $body",
                                    actionType = if (wantsVoiceNote) "WHATSAPP_SEND_VOICE_NOTE" else "WHATSAPP_SEND_MESSAGE",
                                    actionTarget = target,
                                    actionValue = body,
                                )
                            } else {
                                // Coerce any misclassified call request away from messaging into calling
                                val callParsed = DiyaWakeSleepHelper.parseCallCommand(transcript, cfg.assistantName)
                                if (callParsed != null &&
                                    plan.actionType in listOf("NONE", "WHATSAPP_SEND_MESSAGE", "WHATSAPP_SEND_VOICE_NOTE", "SEND_SMS", "REPLY_NOTIFICATION")
                                ) {
                                    val resolvedTarget = when {
                                        callParsed.target.isNotBlank() && !com.example.data.DiyaSessionMemory.isPronounTarget(callParsed.target) -> callParsed.target
                                        else -> com.example.data.DiyaSessionMemory.resolveContact(
                                            callParsed.target,
                                            bgPendingReply?.title ?: DiyaNotificationListener.latestIncoming.value?.title.orEmpty(),
                                        )
                                    }
                                    if (resolvedTarget.isBlank()) {
                                        plan.copy(
                                            reply = if (callParsed.isWhatsApp) "Who should I call on WhatsApp?" else "Who should I call? Say a name or number.",
                                            actionType = "NONE",
                                        )
                                    } else {
                                        com.example.data.DiyaSessionMemory.recordContact(resolvedTarget)
                                        plan.copy(
                                            reply = if (callParsed.isWhatsApp) "Calling $resolvedTarget on WhatsApp!" else "Calling $resolvedTarget!",
                                            actionType = if (callParsed.isWhatsApp) "WHATSAPP_CALL" else "DIAL_NUMBER",
                                            actionTarget = if (callParsed.isVideo) "video $resolvedTarget" else resolvedTarget,
                                            actionValue = "",
                                        )
                                    }
                                } else if (DiyaAiEngine.shouldForceAutonomousTask(transcript, plan)) {
                                    plan.copy(
                                        reply = "Doing it right now!",
                                        actionType = "AUTONOMOUS_PHONE_TASK",
                                        actionValue = transcript,
                                    )
                                } else {
                                    plan
                                }
                            }
                        }
                    }
                    com.example.data.DiyaSessionMemory.recordFromActionPlan(safePlan)

                    // Direct voice reply to an incoming notification that Diya just read aloud
                    val pendingNotif = bgPendingReply
                    val pendingFresh = pendingNotif != null && (System.currentTimeMillis() - bgPendingReplyAtMs) < 45_000L
                    val isCommand = DiyaWakeSleepHelper.looksLikeAssistantCommand(transcript, cfg.assistantName)
                    if (pendingFresh && pendingNotif != null && safePlan.actionType == "NONE" && !isCommand) {
                        if (DiyaWakeSleepHelper.isSkipReplyPhrase(transcript)) {
                            bgPendingReply = null
                            val skipMsg = "Okay, reply skipped."
                            lastBgSpokenReply = skipMsg
                            engineHub.speak(skipMsg, cfg.personaVoice, TtsEngineMode.safeFrom(cfg.ttsEngine), cfg.preferredLanguage)
                            continue
                        }
                        val (isExplicit, explicitBody) = DiyaWakeSleepHelper.extractExplicitReplyBody(transcript)
                        val replyBody = if (isExplicit) explicitBody else transcript.trim()
                        val sent = DiyaNotificationListener.replyToNotification(applicationContext, pendingNotif.key, replyBody)
                        if (sent) {
                            bgPendingReply = null
                            val okMsg = "Replied to ${pendingNotif.title}: $replyBody"
                            lastBgSpokenReply = okMsg
                            localPrefs.appendLocalMessage("USER", transcript, "Screen-Off Reply", null)
                            localPrefs.appendLocalMessage("ASSISTANT", okMsg, "Notification Reply", "Sent to ${pendingNotif.title}")
                            engineHub.speak(okMsg, cfg.personaVoice, TtsEngineMode.safeFrom(cfg.ttsEngine), cfg.preferredLanguage)
                            continue
                        }
                    }

                    if (safePlan.actionType != "NONE" && safePlan.actionType != "REPLY_NOTIFICATION") {
                        bgPendingReply = null
                    }
                    serviceScope.launch(Dispatchers.IO) {
                        localPrefs.appendLocalMessage("USER", transcript, "Screen-Off Voice", null)
                    }
                    val isActionPlan = safePlan.actionType != "NONE"
                    if (isActionPlan) {
                        com.example.automation.DiyaGlowOverlayManager.setPinnedTask(true)
                        com.example.automation.DiyaGlowOverlayManager.updateStatus(
                            com.example.automation.DiyaGlowMode.WORKING,
                            safePlan.reply.ifBlank { "Working on it..." }.take(56),
                        )
                    }
                    val note = executeBackgroundPlan(safePlan, cfg)
                    if (isUiForeground.get() || myTurnGen != bgTurnGeneration.get()) {
                        continue
                    }
                    val finalReply = if (
                        safePlan.actionType in listOf("DIAL_NUMBER", "WHATSAPP_CALL") &&
                        note != null &&
                        ("nahi mila" in note || "not found" in note.lowercase() || "permission" in note.lowercase() || "Kis contact" in note || "which contact" in note.lowercase() || "kisko call" in note.lowercase() || "who should i call" in note.lowercase())
                    ) {
                        note
                    } else if (isActionPlan && safePlan.reply.length > 68) {
                        safePlan.reply.take(64).substringBefore(".").ifBlank { "Doing it right now!" }
                    } else {
                        safePlan.reply.ifBlank { note ?: "Done!" }
                    }
                    lastBgSpokenReply = finalReply
                    serviceScope.launch(Dispatchers.IO) {
                        localPrefs.appendLocalMessage("ASSISTANT", finalReply, safePlan.engineUsed, note)
                    }

                    engineHub.playSfx(R.raw.sfx_msg_pop)
                    com.example.automation.DiyaGlowOverlayManager.updateStatus(
                        if (isActionPlan) com.example.automation.DiyaGlowMode.WORKING else com.example.automation.DiyaGlowMode.SPEAKING,
                        finalReply.take(56),
                    )
                    engineHub.speak(
                        text = finalReply,
                        voiceId = cfg.personaVoice,
                        ttsEngineMode = TtsEngineMode.safeFrom(cfg.ttsEngine),
                        preferredLanguage = cfg.preferredLanguage,
                    )
                    // Cap speech wait so user can always reply quickly instead of being locked out
                    var waitedMs = 0L
                    val maxWaitMs = if (isActionPlan) 2_200L else 3_600L
                    while (isActive && engineHub.isSpeakingOrEchoCooling() && waitedMs < maxWaitMs) {
                        delay(120L)
                        waitedMs += 120L
                    }
                    val keepAliveForWatcher = com.example.automation.DiyaAccessibilityService.hasActiveWatcher() ||
                        safePlan.actionType in setOf(
                            "OPEN_APP",
                            "SEND_EMAIL",
                            "WHATSAPP_SEND_MESSAGE",
                            "WHATSAPP_CALL",
                            "DIAL_NUMBER",
                            "ANSWER_CALL",
                            "AUTONOMOUS_PHONE_TASK",
                        )
                    if (!keepAliveForWatcher) {
                        com.example.automation.DiyaGlowOverlayManager.setPinnedTask(false)
                        com.example.automation.DiyaGlowOverlayManager.hide(force = false)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Screen-off monitor loop tick failed", e)
                    delay(260L)
                }
            }
        }
    }

    private suspend fun executeBackgroundPlan(
        plan: com.example.data.DiyaActionPlan,
        cfg: com.example.data.LocalAppConfig,
    ): String? {
        return when (plan.actionType) {
            "SAVE_MEMORY" -> {
                val title = plan.memoryTitle.ifBlank { "Saved Note" }
                val content = plan.memoryContent.ifBlank { plan.reply }
                localPrefs.addLocalMemory(title, content, "Personal", 4)
                "Yaad save kar li: $title"
            }
            "ADD_REMINDER" -> {
                val title = plan.reminderTitle.ifBlank { "Diya Reminder" }
                val mins = plan.reminderMinutes.coerceAtLeast(1)
                val due = System.currentTimeMillis() + mins * 60_000L
                val id = localPrefs.addLocalReminder(title, due, ReminderRepeat.ONCE, "Screen-Off Voice")
                ReminderReceiver.schedule(applicationContext, id, title, due, "${cfg.assistantName} Reminder")
                "Reminder set ($mins min): $title"
            }
            "STOP_TASK" -> {
                com.example.automation.DiyaAccessibilityService.cancelPendingAutomationWatchers()
                engineHub.stopSpeaking()
                "Ruk gayi! Saara automation band kar diya."
            }
            "GO_BACK" -> {
                val ok = com.example.automation.DiyaAccessibilityService.cancelAllAndGoBack()
                if (ok) "Ruk gayi aur back kar diya!" else "Ruk gayi!"
            }
            "BUILD_WEBSITE", "EDIT_WEBSITE", "OPEN_WEB_STUDIO" -> {
                DiyaAssistantHelper.wakeScreenBriefly(applicationContext, 6_000L)
                val intent = Intent(applicationContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(DiyaAssistantHelper.EXTRA_AUTO_WEB_PROMPT, plan.actionValue.ifBlank { plan.reply })
                    putExtra(DiyaAssistantHelper.EXTRA_AUTO_WEB_STACK, plan.actionTarget.ifBlank { "HTML" })
                }
                runCatching { startActivity(intent) }
                "Opening Website Studio to build your website..."
            }
            "ADD_RULE" -> {
                val r = plan.ruleText.ifBlank { plan.actionValue }.trim()
                if (r.isNotBlank()) {
                    localPrefs.addCustomRule(r)
                    "New rule saved: $r"
                } else null
            }
            "ENABLE_AUTO_ANSWER" -> {
                localPrefs.saveCallControlSettings(autoAnswerCallsEnabled = true)
                "Auto-Answer ON"
            }
            "DISABLE_AUTO_ANSWER" -> {
                autoAnswerJob?.cancel()
                localPrefs.saveCallControlSettings(autoAnswerCallsEnabled = false)
                "Auto-Answer OFF"
            }
            "REPLY_NOTIFICATION" -> {
                val target = DiyaNotificationListener.findLatestReplyable(plan.actionTarget.ifBlank { null })
                val body = plan.actionValue.trim()
                if (target != null && body.isNotBlank() &&
                    DiyaNotificationListener.replyToNotification(applicationContext, target.key, body)
                ) {
                    bgPendingReply = null
                    "Replied to ${target.title}: $body"
                } else {
                    "No replyable message found right now."
                }
            }
            "PHONE_UI_ACTION" -> {
                when (plan.actionTarget.trim().lowercase()) {
                    "scroll_seq" -> {
                        val steps = plan.actionValue.split(",").filter { it.isNotBlank() }
                        com.example.automation.DiyaAccessibilityService.instance?.executeScrollSequence(steps)
                            ?: "Enable Accessibility Service in Settings to scroll."
                    }
                    "tap", "click" -> actionExecutor.smartTapOnScreen(plan.actionValue, cfg, aiEngine)
                    else -> actionExecutor.executePhoneUiAction(plan.actionTarget, plan.actionValue)
                }
            }
            "AUTONOMOUS_PHONE_TASK" -> {
                val goal = plan.actionValue.ifBlank { plan.actionTarget }.trim()
                val fastClick = com.example.automation.DiyaAccessibilityService.instance?.tryFastDeterministicStep(goal)
                if (fastClick != null) {
                    fastClick
                } else {
                    DiyaAssistantHelper.wakeScreenBriefly(applicationContext, 6_000L)
                    val intent = Intent(applicationContext, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(DiyaAssistantHelper.EXTRA_ASSIST_TRIGGER, false)
                    }
                    runCatching { startActivity(intent) }
                    "Screen monitor active: $goal"
                }
            }
            else -> actionExecutor.execute(plan, cfg) { url ->
                DiyaAssistantHelper.wakeScreenBriefly(applicationContext, 4_500L)
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
    }

    private fun isLikelySelfEcho(candidate: String, reference: String): Boolean {
        val cNorm = candidate.lowercase().trim()
        val rNorm = reference.lowercase().trim()
        if (cNorm.length < 4 || rNorm.length < 4) return false
        return cNorm in rNorm
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        notifJob?.cancel()
        callJob?.cancel()
        autoAnswerJob?.cancel()
        serviceScope.cancel()
        runCatching { engineHub.release() }
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        if (activeInstance === this) activeInstance = null
        wakeLock = null
        _isRunning.value = false
        _liveMicLevel.value = 0f
        super.onDestroy()
    }

    companion object {
        private const val TAG = "DiyaVoiceService"
        const val CHANNEL_VOICE_ID = "diya_voice_listener"
        const val CHANNEL_REMINDER_ID = "diya_reminders"
        const val NOTIF_VOICE_ID = 4101
        const val ACTION_STOP = "com.diya.android.STOP_VOICE_LISTENER"

        @Volatile
        private var activeInstance: DiyaForegroundService? = null
        private val bgTurnGeneration = java.util.concurrent.atomic.AtomicLong(0L)
        private val isUiForeground = AtomicBoolean(false)

        fun setUiForeground(foreground: Boolean) {
            isUiForeground.set(foreground)
            if (foreground) {
                // Immediately yield mic & silence any stale background turn when app UI takes over!
                bgTurnGeneration.incrementAndGet()
                activeInstance?.let { svc ->
                    runCatching { svc.aiEngine.cancelActiveVoiceStream() }
                    runCatching { svc.engineHub.stopSpeaking() }
                }
            }
        }

        fun isUiInForeground(): Boolean = isUiForeground.get()

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _isSleeping = MutableStateFlow(false)
        val isSleeping: StateFlow<Boolean> = _isSleeping.asStateFlow()

        fun setSleeping(sleeping: Boolean) {
            _isSleeping.value = sleeping
        }

        private val _liveMicLevel = MutableStateFlow(0f)
        val liveMicLevel: StateFlow<Float> = _liveMicLevel.asStateFlow()

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (nm.getNotificationChannel(CHANNEL_VOICE_ID) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(
                            CHANNEL_VOICE_ID,
                            "Diya Voice Listener",
                            NotificationManager.IMPORTANCE_LOW,
                        )
                    )
                }
                if (nm.getNotificationChannel(CHANNEL_REMINDER_ID) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(
                            CHANNEL_REMINDER_ID,
                            "Diya Reminders",
                            NotificationManager.IMPORTANCE_HIGH,
                        )
                    )
                }
            }
        }

        fun start(context: Context) {
            val intent = Intent(context, DiyaForegroundService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DiyaForegroundService::class.java))
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        DiyaForegroundService.ensureChannel(context)
        DiyaAssistantHelper.wakeScreenBriefly(context, 6_000L)
        val isWakeup = intent.action == ACTION_DAILY_WAKEUP
        val title = intent.getStringExtra(EXTRA_TITLE) ?: if (isWakeup) "6:00 AM • Diya Morning Briefing" else "Diya Reminder"
        val notes = intent.getStringExtra(EXTRA_NOTES) ?: if (isWakeup) "Good morning! Diya is ready with your custom briefing." else "Scheduled reminder from Diya"
        val id = intent.getIntExtra(EXTRA_ID, if (isWakeup) WAKEUP_REQ_CODE else (System.currentTimeMillis() % 100000).toInt())

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (isWakeup) {
                putExtra(EXTRA_TRIGGER_WAKEUP_ANALYSIS, true)
            }
        }
        val openIntent = PendingIntent.getActivity(
            context,
            id,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, DiyaForegroundService.CHANNEL_REMINDER_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(notes)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(if (isWakeup) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(openIntent)

        if (isWakeup) {
            builder.setFullScreenIntent(openIntent, true)
            // Reschedule tomorrow's wake-up alarm automatically
            val hour = intent.getIntExtra(EXTRA_WAKEUP_HOUR, 6)
            val minute = intent.getIntExtra(EXTRA_WAKEUP_MINUTE, 0)
            scheduleDailyWakeup(context, hour, minute)
            // Also wake MainActivity immediately if screen allows
            runCatching { context.startActivity(launchIntent) }
            // Notify live UI if open
            _wakeupTriggeredFlow.tryEmit(System.currentTimeMillis())
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(id, builder.build())
    }

    companion object {
        const val ACTION_DAILY_WAKEUP = "com.diya.android.ACTION_DAILY_WAKEUP"
        const val EXTRA_TITLE = "reminder_title"
        const val EXTRA_NOTES = "reminder_notes"
        const val EXTRA_ID = "reminder_notif_id"
        const val EXTRA_WAKEUP_HOUR = "wakeup_hour"
        const val EXTRA_WAKEUP_MINUTE = "wakeup_minute"
        const val EXTRA_TRIGGER_WAKEUP_ANALYSIS = "trigger_wakeup_analysis"
        const val WAKEUP_REQ_CODE = 60006

        private val _wakeupTriggeredFlow = kotlinx.coroutines.flow.MutableSharedFlow<Long>(extraBufferCapacity = 2)
        val wakeupTriggeredFlow: kotlinx.coroutines.flow.SharedFlow<Long> = _wakeupTriggeredFlow

        fun schedule(context: Context, reminderId: String, title: String, dueAtMillis: Long, notes: String?) {
            if (dueAtMillis <= System.currentTimeMillis()) return
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val reqCode = reminderId.hashCode()
            val intent = Intent(context, ReminderReceiver::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_NOTES, notes ?: "Diya scheduled task")
                putExtra(EXTRA_ID, reqCode)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val showPi = PendingIntent.getActivity(
                context,
                reqCode + 1,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            runCatching {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(dueAtMillis, showPi), pi)
            }.onFailure {
                runCatching {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, dueAtMillis, pi)
                }.onFailure {
                    runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, dueAtMillis, pi) }
                }
            }
        }

        fun scheduleExactAlarm(context: Context, hour: Int, minute: Int, label: String) {
            val cal = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                set(java.util.Calendar.MINUTE, minute.coerceIn(0, 59))
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis() + 3_000L) {
                    add(java.util.Calendar.DAY_OF_YEAR, 1)
                }
            }
            val cleanLabel = label.ifBlank { "Diya Alarm (%02d:%02d)".format(hour, minute) }
            schedule(
                context = context,
                reminderId = "alarm_${hour}_$minute",
                title = "Alarm • $cleanLabel",
                dueAtMillis = cal.timeInMillis,
                notes = "%02d:%02d alarm is ringing!".format(hour, minute),
            )
        }

        fun scheduleDailyWakeup(context: Context, hour: Int, minute: Int) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val cal = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                set(java.util.Calendar.MINUTE, minute.coerceIn(0, 59))
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis() + 5_000L) {
                    add(java.util.Calendar.DAY_OF_YEAR, 1)
                }
            }
            val intent = Intent(context, ReminderReceiver::class.java).apply {
                action = ACTION_DAILY_WAKEUP
                putExtra(EXTRA_TITLE, "Good Morning! %02d:%02d Diya Wake-Up".format(hour, minute))
                putExtra(EXTRA_NOTES, "Good morning! Diya is running your custom morning briefing.")
                putExtra(EXTRA_ID, WAKEUP_REQ_CODE)
                putExtra(EXTRA_WAKEUP_HOUR, hour)
                putExtra(EXTRA_WAKEUP_MINUTE, minute)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                WAKEUP_REQ_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val showPi = PendingIntent.getActivity(
                context,
                WAKEUP_REQ_CODE + 1,
                Intent(context, MainActivity::class.java).putExtra(EXTRA_TRIGGER_WAKEUP_ANALYSIS, true),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            runCatching {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(cal.timeInMillis, showPi), pi)
            }.onFailure {
                runCatching {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
                }
            }
        }

        fun cancelDailyWakeup(context: Context) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = PendingIntent.getBroadcast(
                context,
                WAKEUP_REQ_CODE,
                Intent(context, ReminderReceiver::class.java).setAction(ACTION_DAILY_WAKEUP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            runCatching { am.cancel(pi) }
        }
    }
}

class DiyaBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = com.example.data.LocalServerPreferences(context.applicationContext)
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            val cfg = prefs.configFlow.firstOrNull() ?: return@launch
            if (cfg.wakeupEnabled) {
                ReminderReceiver.scheduleDailyWakeup(context.applicationContext, cfg.wakeupHour, cfg.wakeupMinute)
            }
            if (cfg.wakeWordEnabled) {
                DiyaForegroundService.start(context.applicationContext)
            }
        }
    }
}

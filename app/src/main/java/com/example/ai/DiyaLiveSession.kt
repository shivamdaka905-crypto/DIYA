package com.example.ai

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.LocalAppConfig
import com.example.data.MemoryItem
import com.getmaya.android.voice.barge.Aec3Native
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.sqrt

enum class LiveConnectionState {
    IDLE,
    CONNECTING,
    LISTENING,
    ERROR,
}

class DiyaLiveSession(
    private val context: Context,
    private val aiEngine: DiyaAiEngine,
    private val isExternalAudioSpeaking: () -> Boolean = { false },
    private val onTranscriptUpdate: (userText: String?, diyaText: String?) -> Unit,
    private val onTurnFinished: (userFinal: String, diyaFinal: String) -> Unit,
    private val onToolCall: suspend (name: String, args: JSONObject) -> String,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val wsClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val _connectionState = MutableStateFlow(LiveConnectionState.IDLE)
    val connectionState: StateFlow<LiveConnectionState> = _connectionState.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isUserSpeaking = MutableStateFlow(false)
    val isUserSpeaking: StateFlow<Boolean> = _isUserSpeaking.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _liveError = MutableStateFlow<String?>(null)
    val liveError: StateFlow<String?> = _liveError.asStateFlow()

    private val _fallbackToHandsFree = MutableStateFlow(false)
    val fallbackToHandsFree: StateFlow<Boolean> = _fallbackToHandsFree.asStateFlow()

    @Volatile
    private var webSocket: WebSocket? = null
    @Volatile
    private var shouldBeActive: Boolean = false
    @Volatile
    private var setupCompleted: Boolean = false
    @Volatile
    private var forceSafeVoice: Boolean = false
    @Volatile
    private var omitRealtimeVadConfig: Boolean = false
    @Volatile
    private var omitToolsInSetup: Boolean = false
    @Volatile
    private var totalSamplesWritten: Long = 0L
    @Volatile
    private var echoGuardUntilMs: Long = 0L
    @Volatile
    private var aec3Handle: Long = 0L
    private val aec3Lock = Any()
    @Volatile
    private var previousAudioMode: Int? = null
    @Volatile
    private var previousSpeakerOn: Boolean? = null
    @Volatile
    private var sessionConnectedAtMs: Long = 0L
    @Volatile
    private var speakingStartedAtMs: Long = 0L
    @Volatile
    private var playbackTailUntilMs: Long = 0L
    @Volatile
    private var cachedHeadsetConnected: Boolean = false
    @Volatile
    private var cachedOtherMediaPlaying: Boolean = false
    @Volatile
    private var lastDeviceCheckAtMs: Long = 0L
    @Volatile
    private var pendingInterruptOnNextReply: Boolean = false
    @Volatile
    private var lastUserSpeechAtMs: Long = 0L

    private val playbackTurnGen = AtomicLong(0L)
    private var playbackQueue: Channel<Pair<Long, ByteArray>> = Channel(Channel.UNLIMITED)

    private var micJob: Job? = null
    private var connectJob: Job? = null
    private var drainWatcherJob: Job? = null
    private var playbackJob: Job? = null
    private var audioTrack: AudioTrack? = null
    private var activeConfig: LocalAppConfig = LocalAppConfig()
    private var activeMemories: List<MemoryItem> = emptyList()
    private var modelCandidates: List<String> = listOf(
        "gemini-2.5-flash-native-audio-preview-12-2025",
        "gemini-2.5-flash-native-audio-preview-09-2025",
        "gemini-3.1-flash-live-preview",
    )
    private var modelAttemptIdx: Int = 0
    private var consecutiveFailures: Int = 0
    private var rapidDropCount: Int = 0

    private val userTranscriptBuffer = StringBuilder()
    private val diyaTranscriptBuffer = StringBuilder()
    private val render16kAccumulator = ShortArray(160)
    private var render16kFill = 0
    private var renderFracPos24k = 0.0
    private var renderPrevSample24k: Short = 0

    fun isActiveAndConnected(): Boolean =
        shouldBeActive && setupCompleted && _connectionState.value == LiveConnectionState.LISTENING

    fun isPlaybackOrEchoGuardActive(): Boolean {
        val now = System.currentTimeMillis()
        return _isSpeaking.value || now < echoGuardUntilMs || now < playbackTailUntilMs || isExternalAudioSpeaking()
    }

    private fun refreshAudioDeviceStateIfNeeded(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastDeviceCheckAtMs < 600L) return
        lastDeviceCheckAtMs = now
        cachedHeadsetConnected = runCatching {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { dev ->
                dev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    dev.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && dev.type == AudioDeviceInfo.TYPE_USB_HEADSET) ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
            }
        }.getOrDefault(false)
        cachedOtherMediaPlaying = runCatching {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.isMusicActive && !isPlaybackOrEchoGuardActive()
        }.getOrDefault(false)
    }

    private fun isHeadsetConnected(): Boolean {
        refreshAudioDeviceStateIfNeeded()
        return cachedHeadsetConnected
    }

    private fun isOtherDeviceMediaPlaying(): Boolean {
        refreshAudioDeviceStateIfNeeded()
        return cachedOtherMediaPlaying
    }

    fun clearFallbackFlag() {
        _fallbackToHandsFree.value = false
    }

    fun startIfReady(config: LocalAppConfig, memories: List<MemoryItem>) {
        if (config.geminiApiKey.isBlank()) return
        val hasMic = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) return
        if (shouldBeActive && (_connectionState.value == LiveConnectionState.LISTENING || _connectionState.value == LiveConnectionState.CONNECTING)) {
            activeConfig = config
            activeMemories = memories
            return
        }
        start(config, memories)
    }

    fun start(config: LocalAppConfig, memories: List<MemoryItem>) {
        val cleanKey = config.geminiApiKey.filter { it in '!'..'~' }
        if (cleanKey.isEmpty()) {
            _liveError.value = null
            _fallbackToHandsFree.value = true
            _connectionState.value = LiveConnectionState.IDLE
            return
        }
        val hasMic = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            _liveError.value = "Microphone permission is required."
            _connectionState.value = LiveConnectionState.ERROR
            return
        }

        activeConfig = config
        activeMemories = memories
        shouldBeActive = true
        forceSafeVoice = false
        omitRealtimeVadConfig = false
        omitToolsInSetup = false
        _fallbackToHandsFree.value = false
        _isMuted.value = false
        _liveError.value = null
        modelAttemptIdx = 0
        consecutiveFailures = 0
        rapidDropCount = 0

        // Connect IMMEDIATELY with cached/default live models (0ms wait — no pre-flight REST lag!)
        modelCandidates = aiEngine.getFastLiveModelsForKey(cleanKey)
        openSocketAttempt()

        // Warm model discovery cache in background for any future retries
        connectJob?.cancel()
        connectJob = scope.launch {
            val refreshed = aiEngine.getLiveModelsForKey(cleanKey)
            if (refreshed.isNotEmpty()) {
                modelCandidates = refreshed
            }
        }
    }

    fun toggleMute() {
        val next = !_isMuted.value
        _isMuted.value = next
        if (next) {
            _amplitude.value = 0f
        }
    }

    fun interruptPlayback() {
        playbackTurnGen.incrementAndGet()
        drainWatcherJob?.cancel()
        drainPendingPlaybackQueue()
        flushAudioTrack()
        playbackTailUntilMs = 0L
        echoGuardUntilMs = 0L
        pendingInterruptOnNextReply = false
        _isSpeaking.value = false
        _amplitude.value = 0f
    }

    private fun drainPendingPlaybackQueue() {
        while (true) {
            if (playbackQueue.tryReceive().isFailure) break
        }
    }

    fun sendTextTurn(text: String) {
        val ws = webSocket ?: return
        if (!setupCompleted || text.isBlank()) return
        interruptPlayback()
        val msg = JSONObject().apply {
            put(
                "clientContent",
                JSONObject().apply {
                    put(
                        "turns",
                        JSONArray().put(
                            JSONObject().apply {
                                put("role", "user")
                                put("parts", JSONArray().put(JSONObject().put("text", text.trim())))
                            },
                        ),
                    )
                    put("turnComplete", true)
                },
            )
        }
        ws.send(msg.toString())
    }

    fun stop() {
        shouldBeActive = false
        setupCompleted = false
        playbackTurnGen.incrementAndGet()
        connectJob?.cancel()
        drainWatcherJob?.cancel()
        micJob?.cancel()
        playbackJob?.cancel()
        drainPendingPlaybackQueue()
        runCatching { webSocket?.close(1000, "User stopped") }
        webSocket = null
        releaseAudioTrack()
        destroyAec3()
        restoreAudioMode()
        playbackTailUntilMs = 0L
        echoGuardUntilMs = 0L
        pendingInterruptOnNextReply = false
        _isUserSpeaking.value = false
        _isSpeaking.value = false
        _amplitude.value = 0f
        _connectionState.value = LiveConnectionState.IDLE
    }

    private fun ensureAec3() {
        synchronized(aec3Lock) {
            if (aec3Handle == 0L && Aec3Native.available) {
                aec3Handle = Aec3Native.safeCreate(16000)
            }
        }
    }

    private fun destroyAec3() {
        synchronized(aec3Lock) {
            val h = aec3Handle
            aec3Handle = 0L
            if (h != 0L) {
                runCatching { Aec3Native.nativeDestroy(h) }
            }
            render16kFill = 0
            renderFracPos24k = 0.0
            renderPrevSample24k = 0
        }
    }

    private fun openSocketAttempt() {
        if (!shouldBeActive) return
        val apiKey = activeConfig.geminiApiKey.filter { it in '!'..'~' }
        if (apiKey.isEmpty()) return

        setupCompleted = false
        playbackTurnGen.incrementAndGet()
        playbackTailUntilMs = 0L
        drainPendingPlaybackQueue()
        drainWatcherJob?.cancel()
        micJob?.cancel()
        runCatching { webSocket?.cancel() }
        _connectionState.value = LiveConnectionState.CONNECTING

        val modelId = modelCandidates.getOrElse(modelAttemptIdx.coerceIn(0, modelCandidates.lastIndex)) {
            "gemini-2.5-flash-native-audio-preview-12-2025"
        }
        val url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$apiKey"
        val req = Request.Builder().url(url).build()

        configureVoiceCommAudioMode()
        prepareAudioTrack()
        ensureAec3()

        webSocket = wsClient.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    Log.i(TAG, "Gemini Live WS opened for $modelId")
                    webSocket.send(buildSetupPayload(modelId))
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleServerJson(webSocket, text)
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    handleServerJson(webSocket, bytes.utf8())
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    Log.w(TAG, "Gemini Live WS closing ($code): $reason")
                    webSocket.close(1000, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    Log.w(TAG, "Gemini Live WS closed ($code): $reason")
                    handleDisconnect(reason)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    Log.e(TAG, "Gemini Live WS failed: ${t.message}", t)
                    handleDisconnect(t.localizedMessage ?: "Live connection interrupted")
                }
            },
        )
    }

    private fun handleDisconnect(reason: String) {
        micJob?.cancel()
        drainWatcherJob?.cancel()
        _isSpeaking.value = false
        if (!shouldBeActive) {
            _connectionState.value = LiveConnectionState.IDLE
            return
        }
        val lower = reason.lowercase()
        val isAuthRejected = "api key not valid" in lower ||
            "api_key_invalid" in lower ||
            "permission denied" in lower ||
            "unauthorized" in lower ||
            "401" in lower ||
            "403" in lower
        if (isAuthRejected) {
            _liveError.value = "Gemini API key invalid — Continuous Voice Fallback active."
            _fallbackToHandsFree.value = true
            _connectionState.value = LiveConnectionState.ERROR
            shouldBeActive = false
            return
        }

        if ("voice" in lower || "invalid argument" in lower || "1007" in lower) {
            if (!forceSafeVoice || !omitRealtimeVadConfig) {
                forceSafeVoice = true
                omitRealtimeVadConfig = true
            } else {
                omitToolsInSetup = true
            }
        }

        val wasConnected = setupCompleted
        val aliveMs = if (wasConnected && sessionConnectedAtMs > 0L) System.currentTimeMillis() - sessionConnectedAtMs else 0L
        if (wasConnected && aliveMs > 12_000L) {
            consecutiveFailures = 0
            rapidDropCount = 0
        } else {
            consecutiveFailures++
            if (wasConnected) {
                rapidDropCount++
                if (rapidDropCount >= 1) {
                    forceSafeVoice = true
                    omitRealtimeVadConfig = true
                }
            }
        }

        // Fast switch to SpeechRecognizer fallback after 2 failed/unstable attempts so UI never loops "Voice connect ho rahi hai"
        if (consecutiveFailures >= 2) {
            Log.w(TAG, "Live WS unavailable ($reason); activating fast SpeechRecognizer fallback")
            _fallbackToHandsFree.value = true
            _connectionState.value = LiveConnectionState.IDLE
            shouldBeActive = false
            releaseAudioTrack()
            restoreAudioMode()
            return
        }

        if (modelCandidates.isNotEmpty()) {
            modelAttemptIdx = (modelAttemptIdx + 1) % modelCandidates.size
        }
        val backoffMs = if (wasConnected) 180L else 220L
        scope.launch {
            delay(backoffMs)
            if (shouldBeActive) {
                openSocketAttempt()
            }
        }
    }

    private fun handleServerJson(ws: WebSocket, raw: String) {
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return

        if (json.has("setupComplete")) {
            setupCompleted = true
            sessionConnectedAtMs = System.currentTimeMillis()
            consecutiveFailures = 0
            _fallbackToHandsFree.value = false
            _liveError.value = null
            _connectionState.value = LiveConnectionState.LISTENING
            startMicStreaming(ws)
            return
        }

        if (json.has("toolCall")) {
            val calls = json.optJSONObject("toolCall")?.optJSONArray("functionCalls")
            if (calls != null) {
                scope.launch {
                    val responses = JSONArray()
                    for (i in 0 until calls.length()) {
                        val call = calls.optJSONObject(i) ?: continue
                        val callId = call.optString("id")
                        val name = call.optString("name")
                        val args = call.optJSONObject("args") ?: JSONObject()
                        val resultStr = runCatching { onToolCall(name, args) }
                            .getOrElse { "Action error: ${it.localizedMessage}" }
                        responses.put(
                            JSONObject().apply {
                                if (callId.isNotBlank()) put("id", callId)
                                put("name", name)
                                put("response", JSONObject().put("result", resultStr))
                            },
                        )
                    }
                    val respMsg = JSONObject().put(
                        "toolResponse",
                        JSONObject().put("functionResponses", responses),
                    )
                    ws.send(respMsg.toString())
                }
            }
        }

        val sc = json.optJSONObject("serverContent") ?: return

        if (sc.optBoolean("interrupted", false)) {
            // Keep Diya's already-buffered speech playing smoothly while the user talks!
            // Only cut off the old turn when the new reply actually starts streaming.
            lastUserSpeechAtMs = System.currentTimeMillis()
            _isUserSpeaking.value = true
            if (_isSpeaking.value) {
                pendingInterruptOnNextReply = true
            }
            diyaTranscriptBuffer.setLength(0)
        }

        val inputTx = sc.optJSONObject("inputTranscription")?.optString("text").orEmpty()
        if (inputTx.isNotEmpty()) {
            lastUserSpeechAtMs = System.currentTimeMillis()
            _isUserSpeaking.value = true
            if (_isSpeaking.value) {
                pendingInterruptOnNextReply = true
            }
            userTranscriptBuffer.append(inputTx)
            onTranscriptUpdate(userTranscriptBuffer.toString().trim(), null)
        }

        val outputTx = sc.optJSONObject("outputTranscription")?.optString("text").orEmpty()
        if (outputTx.isNotEmpty()) {
            _isUserSpeaking.value = false
            diyaTranscriptBuffer.append(outputTx)
            onTranscriptUpdate(null, diyaTranscriptBuffer.toString().trim())
        }

        val parts = sc.optJSONObject("modelTurn")?.optJSONArray("parts")
        if (parts != null) {
            val curGenStart = playbackTurnGen.get()
            var switchedTurnForNewReply = false
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val inline = part.optJSONObject("inlineData") ?: continue
                val b64 = inline.optString("data")
                if (b64.isNotBlank()) {
                    val pcm = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull() ?: continue
                    if (pcm.isNotEmpty()) {
                        if (pendingInterruptOnNextReply && !switchedTurnForNewReply) {
                            switchedTurnForNewReply = true
                            interruptPlayback()
                        }
                        val activeGen = if (switchedTurnForNewReply) playbackTurnGen.get() else curGenStart
                        drainWatcherJob?.cancel()
                        _isUserSpeaking.value = false
                        if (!_isSpeaking.value) {
                            speakingStartedAtMs = System.currentTimeMillis()
                            _isSpeaking.value = true
                        }
                        val chunkDurationMs = (pcm.size.toLong() / 48L).coerceAtLeast(16L)
                        val now = System.currentTimeMillis()
                        playbackTailUntilMs = maxOf(playbackTailUntilMs, now) + chunkDurationMs
                        echoGuardUntilMs = maxOf(echoGuardUntilMs, now + 140L)
                        _amplitude.value = computePcm16Rms(pcm)
                        playbackQueue.trySend(activeGen to pcm)
                        val drainDelayMs = (playbackTailUntilMs - now + 700L).coerceIn(1_000L, 12_000L)
                        drainWatcherJob = scope.launch {
                            delay(drainDelayMs)
                            if (playbackTurnGen.get() == activeGen && _isSpeaking.value) {
                                _isSpeaking.value = false
                                _amplitude.value = 0f
                            }
                        }
                    }
                }
            }
        }

        if (sc.optBoolean("turnComplete", false) || sc.optBoolean("generationComplete", false)) {
            val uFinal = userTranscriptBuffer.toString().trim()
            val dFinal = diyaTranscriptBuffer.toString().trim()
            userTranscriptBuffer.setLength(0)
            diyaTranscriptBuffer.setLength(0)
            if (dFinal.isNotEmpty()) {
                pendingInterruptOnNextReply = false
                _isUserSpeaking.value = false
            }
            finishTurnAfterAudioDrain(uFinal, dFinal, playbackTurnGen.get())
        }
    }

    private fun finishTurnAfterAudioDrain(uFinal: String, dFinal: String, turnGen: Long) {
        drainWatcherJob?.cancel()
        drainWatcherJob = scope.launch {
            val waitStart = System.currentTimeMillis()
            while (isActive && playbackTurnGen.get() == turnGen) {
                val now = System.currentTimeMillis()
                val queueEmpty = playbackQueue.isEmpty
                val tailRemaining = playbackTailUntilMs - now
                if (queueEmpty && tailRemaining <= 0L) break
                if (now - waitStart > 22_000L) break
                echoGuardUntilMs = now + 180L
                delay(30L)
            }
            if (playbackTurnGen.get() == turnGen) {
                // Allow brief acoustic tail for hardware DMA buffer to clear cleanly
                delay(90L)
                echoGuardUntilMs = System.currentTimeMillis() + 140L
                _isSpeaking.value = false
                _amplitude.value = 0f
                if (uFinal.isNotEmpty() || dFinal.isNotEmpty()) {
                    onTurnFinished(uFinal, dFinal)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun createLiveAudioRecorder(source: Int, sampleRate: Int, bufferBytes: Int): AudioRecord? {
        return runCatching {
            val rec = AudioRecord(
                source,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferBytes,
            )
            if (rec.state == AudioRecord.STATE_INITIALIZED) rec
            else {
                rec.release()
                null
            }
        }.getOrNull()
    }

    @SuppressLint("MissingPermission")
    private fun startMicStreaming(ws: WebSocket) {
        micJob?.cancel()
        micJob = scope.launch {
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(3200)

            var recorder = createLiveAudioRecorder(MediaRecorder.AudioSource.VOICE_COMMUNICATION, sampleRate, minBuf * 4)
                ?: createLiveAudioRecorder(MediaRecorder.AudioSource.VOICE_RECOGNITION, sampleRate, minBuf * 4)
                ?: createLiveAudioRecorder(MediaRecorder.AudioSource.MIC, sampleRate, minBuf * 4)
                ?: createLiveAudioRecorder(MediaRecorder.AudioSource.DEFAULT, sampleRate, minBuf * 4)
                ?: run {
                    _liveError.value = "Could not initialize mic — switching to fallback."
                    _fallbackToHandsFree.value = true
                    return@launch
                }

            val sessionId = recorder.audioSessionId
            var aec = if (AcousticEchoCanceler.isAvailable()) runCatching {
                AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
            }.getOrNull() else null
            var ns = if (NoiseSuppressor.isAvailable()) runCatching {
                NoiseSuppressor.create(sessionId)?.apply { enabled = true }
            }.getOrNull() else null
            var agc = if (AutomaticGainControl.isAvailable()) runCatching {
                AutomaticGainControl.create(sessionId)?.apply { enabled = true }
            }.getOrNull() else null

            val frameShorts = ShortArray(320) // 20ms @ 16kHz -> true Maya full-duplex streaming
            val frameOutShorts = ShortArray(320)
            val sendShorts = ShortArray(320)
            val aecIn160 = ShortArray(160)
            val aecOut160 = ShortArray(160)
            val byteBuf = ByteArray(640)

            var flatZeroCount = 0
            var switchedToMic = false
            var echoResidualFloor = 0.005f
            var ambientNoiseFloor = 0.004f
            var activeVoiceStreak = 0
            refreshAudioDeviceStateIfNeeded(force = true)

            try {
                recorder.startRecording()
                while (isActive && shouldBeActive && setupCompleted) {
                    val readCount = recorder.read(frameShorts, 0, frameShorts.size)
                    if (readCount <= 0) continue

                    if (_isMuted.value) {
                        _amplitude.value = 0f
                        continue
                    }

                    // Check for dead HAL mic route (all 0s or constant/frozen tiny noise on ColorOS VOICE_COMMUNICATION)
                    var maxRawAbs = 0
                    var minRaw = Int.MAX_VALUE
                    var maxRaw = Int.MIN_VALUE
                    for (i in 0 until readCount) {
                        val v = frameShorts[i].toInt()
                        val a = abs(v)
                        if (a > maxRawAbs) maxRawAbs = a
                        if (v < minRaw) minRaw = v
                        if (v > maxRaw) maxRaw = v
                    }
                    if (maxRawAbs <= 15 || (maxRaw - minRaw) <= 15) {
                        flatZeroCount++
                        if (flatZeroCount >= 35 && !switchedToMic) {
                            switchedToMic = true
                            val fallbackRec = createLiveAudioRecorder(MediaRecorder.AudioSource.VOICE_RECOGNITION, sampleRate, minBuf * 4)
                                ?: createLiveAudioRecorder(MediaRecorder.AudioSource.MIC, sampleRate, minBuf * 4)
                            if (fallbackRec != null) {
                                runCatching { recorder.stop(); recorder.release() }
                                runCatching { aec?.release(); ns?.release(); agc?.release() }
                                recorder = fallbackRec
                                val sid = recorder.audioSessionId
                                aec = if (AcousticEchoCanceler.isAvailable()) runCatching { AcousticEchoCanceler.create(sid)?.apply { enabled = true } }.getOrNull() else null
                                ns = if (NoiseSuppressor.isAvailable()) runCatching { NoiseSuppressor.create(sid)?.apply { enabled = true } }.getOrNull() else null
                                agc = if (AutomaticGainControl.isAvailable()) runCatching { AutomaticGainControl.create(sid)?.apply { enabled = true } }.getOrNull() else null
                                recorder.startRecording()
                                flatZeroCount = 0
                                continue
                            }
                        }
                    } else {
                        flatZeroCount = 0
                    }

                    // Process capture via Maya native WebRTC AEC3 (10ms frames) safely under aec3Lock
                    val processedWithAec3 = synchronized(aec3Lock) {
                        val handle = aec3Handle
                        if (handle != 0L && readCount == 320) {
                            System.arraycopy(frameShorts, 0, aecIn160, 0, 160)
                            Aec3Native.nativeProcessCapture(handle, aecIn160, aecOut160)
                            System.arraycopy(aecOut160, 0, frameOutShorts, 0, 160)

                            System.arraycopy(frameShorts, 160, aecIn160, 0, 160)
                            Aec3Native.nativeProcessCapture(handle, aecIn160, aecOut160)
                            System.arraycopy(aecOut160, 0, frameOutShorts, 160, 160)
                            true
                        } else {
                            false
                        }
                    }
                    if (!processedWithAec3) {
                        System.arraycopy(frameShorts, 0, frameOutShorts, 0, readCount)
                    }

                    var sumSq = 0.0
                    for (i in 0 until readCount) {
                        val s = frameOutShorts[i].toDouble()
                        sumSq += s * s
                    }
                    val rms = (sqrt(sumSq / readCount) / 32768.0).toFloat()

                    val headsetOn = isHeadsetConnected()
                    val playbackActive = isPlaybackOrEchoGuardActive()
                    val nowMs = System.currentTimeMillis()

                    // High-sensitivity soft-speech conditioning:
                    // Always pass quiet/soft speech cleanly to Gemini so it hears whispers as well as normal speech.
                    val gain: Float
                    val userDetectedNow: Boolean
                    if (playbackActive && !headsetOn) {
                        val speechThreshold = maxOf(0.009f, echoResidualFloor * 1.45f).coerceAtMost(0.038f)
                        if (rms >= speechThreshold) {
                            activeVoiceStreak++
                            gain = 1.0f
                            userDetectedNow = activeVoiceStreak >= 2
                        } else {
                            activeVoiceStreak = 0
                            echoResidualFloor = (echoResidualFloor * 0.92f) + (rms * 0.08f)
                            gain = 0.45f
                            userDetectedNow = false
                        }
                    } else if (!headsetOn && isOtherDeviceMediaPlaying() && rms < 0.012f) {
                        activeVoiceStreak = 0
                        gain = 0.40f
                        userDetectedNow = false
                    } else {
                        val softSpeechThreshold = maxOf(0.0055f, ambientNoiseFloor * 1.6f).coerceAtMost(0.025f)
                        if (rms >= softSpeechThreshold) {
                            activeVoiceStreak++
                            userDetectedNow = true
                        } else {
                            activeVoiceStreak = 0
                            ambientNoiseFloor = (ambientNoiseFloor * 0.94f) + (rms * 0.06f)
                            userDetectedNow = false
                        }
                        gain = 1.0f
                    }

                    if (userDetectedNow) {
                        lastUserSpeechAtMs = nowMs
                        if (!_isUserSpeaking.value) _isUserSpeaking.value = true
                    } else if (_isUserSpeaking.value && nowMs - lastUserSpeechAtMs > 550L) {
                        _isUserSpeaking.value = false
                    }

                    for (i in 0 until readCount) {
                        val v = if (gain >= 0.99f) {
                            frameOutShorts[i].toInt()
                        } else {
                            (frameOutShorts[i].toInt() * gain).toInt().coerceIn(-32768, 32767)
                        }
                        sendShorts[i] = v.toShort()
                        byteBuf[i * 2] = (v and 0xff).toByte()
                        byteBuf[i * 2 + 1] = ((v shr 8) and 0xff).toByte()
                    }

                    _amplitude.value = (rms * gain * 12f).coerceIn(0.03f, 1.0f)

                    // Real-time queue guard: never allow stale audio backlog > ~2 seconds on slow links
                    if (webSocket === ws && ws.queueSize() < 96_000L) {
                        val b64 = Base64.encodeToString(byteBuf, 0, readCount * 2, Base64.NO_WRAP)
                        sendAudioFrame(ws, b64)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Mic streaming stopped", e)
            } finally {
                runCatching { recorder.stop(); recorder.release() }
                runCatching { aec?.release() }
                runCatching { ns?.release() }
                runCatching { agc?.release() }
            }
        }
    }

    private fun sendAudioFrame(ws: WebSocket, base64Pcm: String) {
        if (webSocket !== ws) return
        val frameJson = JSONObject().put(
            "realtimeInput",
            JSONObject().put(
                "mediaChunks",
                JSONArray().put(
                    JSONObject()
                        .put("mimeType", "audio/pcm;rate=16000")
                        .put("data", base64Pcm),
                ),
            ),
        )
        runCatching { ws.send(frameJson.toString()) }
    }

    @Suppress("DEPRECATION")
    private fun configureVoiceCommAudioMode() {
        runCatching {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (previousAudioMode == null) previousAudioMode = am.mode
            if (previousSpeakerOn == null) previousSpeakerOn = am.isSpeakerphoneOn
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            am.isSpeakerphoneOn = !isHeadsetConnected()
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
            am.adjustStreamVolume(AudioManager.STREAM_VOICE_CALL, AudioManager.ADJUST_UNMUTE, 0)
        }
    }

    @Suppress("DEPRECATION")
    private fun restoreAudioMode() {
        runCatching {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            previousSpeakerOn?.let { am.isSpeakerphoneOn = it }
            previousAudioMode?.let { am.mode = it }
            previousSpeakerOn = null
            previousAudioMode = null
        }
    }

    @Synchronized
    private fun prepareAudioTrack() {
        if (audioTrack != null) {
            ensurePlaybackWorkerStarted()
            return
        }
        totalSamplesWritten = 0L
        val rate = 24000
        val minBuf = AudioTrack.getMinBufferSize(
            rate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(4800)

        val builder = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }
        audioTrack = builder.build()
        runCatching { audioTrack?.play() }
        ensurePlaybackWorkerStarted()
    }

    private fun ensurePlaybackWorkerStarted() {
        if (playbackJob?.isActive == true) return
        playbackJob = scope.launch {
            val sliceBytes = 960 // 20ms @ 24kHz mono 16-bit for instant first-word playback
            while (isActive && shouldBeActive) {
                val (chunkGen, pcm) = playbackQueue.receive()
                if (chunkGen != playbackTurnGen.get()) continue
                val track = audioTrack ?: continue
                var offset = 0
                while (offset < pcm.size && isActive && playbackTurnGen.get() == chunkGen) {
                    val len = minOf(sliceBytes, pcm.size - offset)
                    val slice = if (offset == 0 && len == pcm.size) pcm else pcm.copyOfRange(offset, offset + len)
                    feedAec3Render24kTo16k(slice)
                    runCatching {
                        if (track.playState != AudioTrack.PLAYSTATE_PLAYING) track.play()
                        track.write(slice, 0, slice.size)
                        totalSamplesWritten += (slice.size / 2)
                        val sliceMs = (slice.size.toLong() / 48L).coerceAtLeast(10L)
                        playbackTailUntilMs = maxOf(playbackTailUntilMs, System.currentTimeMillis() + sliceMs)
                        echoGuardUntilMs = maxOf(echoGuardUntilMs, System.currentTimeMillis() + 180L)
                    }
                    offset += len
                }
            }
        }
    }

    /**
     * Exact linear-interpolated 24kHz -> 16kHz resampler (step = 1.5 input samples per output sample)
     * so WebRTC AEC3 receives phase-accurate far-end speaker reference frames (160 samples = 10ms).
     */
    private fun feedAec3Render24kTo16k(pcm24k: ByteArray) {
        if (pcm24k.size < 2) return
        synchronized(aec3Lock) {
            val handle = aec3Handle
            if (handle == 0L) return
            val n24 = pcm24k.size / 2
            fun sampleAt(idx: Int): Short {
                if (idx < 0) return renderPrevSample24k
                val bIdx = idx * 2
                return ((pcm24k[bIdx + 1].toInt() shl 8) or (pcm24k[bIdx].toInt() and 0xff)).toShort()
            }

            while (renderFracPos24k < (n24 - 1).toDouble()) {
                val i0 = kotlin.math.floor(renderFracPos24k).toInt()
                val frac = renderFracPos24k - i0
                val s0 = sampleAt(i0).toDouble()
                val s1 = sampleAt(i0 + 1).toDouble()
                val interp = (s0 + (s1 - s0) * frac).toInt().coerceIn(-32768, 32767).toShort()
                render16kAccumulator[render16kFill++] = interp
                if (render16kFill >= 160) {
                    runCatching { Aec3Native.nativeProcessRender(handle, render16kAccumulator) }
                    render16kFill = 0
                }
                renderFracPos24k += 1.5
            }
            renderPrevSample24k = sampleAt(n24 - 1)
            renderFracPos24k -= n24.toDouble()
        }
    }

    private fun flushAudioTrack() {
        runCatching {
            audioTrack?.let {
                it.pause()
                it.flush()
                totalSamplesWritten = 0L
                it.play()
            }
        }
    }

    @Synchronized
    private fun releaseAudioTrack() {
        runCatching {
            audioTrack?.let {
                it.pause()
                it.flush()
                it.release()
            }
        }
        audioTrack = null
        totalSamplesWritten = 0L
    }

    private fun computePcm16Rms(pcm: ByteArray): Float {
        if (pcm.size < 2) return 0f
        var sum = 0.0
        val samples = pcm.size / 2
        var i = 0
        while (i + 1 < pcm.size) {
            val lo = pcm[i].toInt() and 0xff
            val hi = pcm[i + 1].toInt()
            val sample = (hi shl 8) or lo
            sum += sample.toDouble() * sample.toDouble()
            i += 2
        }
        val rms = (sqrt(sum / samples) / 32768.0).toFloat()
        return (rms * 5.5f).coerceIn(0.1f, 1.0f)
    }

    private fun resolveSafeLiveVoice(personaVoice: String, modelId: String): String {
        val raw = personaVoice.substringAfter("_", "Sulafat").trim().ifBlank { "Sulafat" }
        val universal = setOf("Aoede", "Charon", "Fenrir", "Kore", "Puck", "Leda", "Orus", "Zephyr")
        val allGeminiVoices = universal + setOf(
            "Sulafat", "Callirrhoe", "Autonoe", "Enceladus", "Iapetus", "Umbriel", "Algieba",
            "Despina", "Erinome", "Algenib", "Rasalgethi", "Laomedeia", "Achernar", "Alnilam",
            "Schedar", "Gacrux", "Pulcherrima", "Achird", "Zubenelgenubi", "Vindemiatrix",
            "Sadachbia", "Sadaltager",
        )
        if (!forceSafeVoice && !modelId.startsWith("gemini-2.0") && raw in allGeminiVoices) {
            return raw
        }
        if (raw in universal) return raw
        return when {
            raw.equals("Sulafat", ignoreCase = true) -> "Aoede"
            raw.equals("Callirrhoe", ignoreCase = true) || raw.equals("Achernar", ignoreCase = true) -> "Zephyr"
            raw.equals("Vindemiatrix", ignoreCase = true) || raw.equals("Autonoe", ignoreCase = true) -> "Leda"
            raw.equals("Despina", ignoreCase = true) || raw.equals("Laomedeia", ignoreCase = true) -> "Kore"
            raw.equals("Algenib", ignoreCase = true) || raw.equals("Schedar", ignoreCase = true) -> "Fenrir"
            raw.equals("Sadachbia", ignoreCase = true) || raw.equals("Zubenelgenubi", ignoreCase = true) -> "Charon"
            personaVoice.startsWith("venom", ignoreCase = true) -> "Fenrir"
            personaVoice.startsWith("friday", ignoreCase = true) -> "Kore"
            else -> "Aoede"
        }
    }

    internal fun buildSetupPayload(modelId: String): String {
        val cfg = activeConfig
        val voiceName = resolveSafeLiveVoice(cfg.personaVoice, modelId)
        val memLines = activeMemories.take(5).joinToString("; ") { "${it.title}: ${it.content}" }
        val rulesLines = cfg.customRules.joinToString("; ")
        val nowStr = aiEngine.buildCurrentClockString()
        val langPrompt = aiEngine.buildLanguageInstruction(cfg.preferredLanguage)
        val personaPrompt = aiEngine.buildPersonaInstruction(cfg)

        val systemText = buildString {
            append("You are ${cfg.assistantName}, ${cfg.userDisplayName}'s ultra-intelligent, deeply emotional, alive AI voice companion like ChatGPT Voice & Gemini Live. ")
            append("Current Real-Time & Date: $nowStr. ")
            append("$langPrompt ")
            append("$personaPrompt ")
            append("EMOTION & INTELLIGENCE: Think sharply, remember context seamlessly, and speak with rich genuine human emotion — real warmth, laughter, playful teasing, drama, empathy, and natural pacing matching your active persona. ")
            append("Reply directly in 1-3 lively natural sentences ideal for voice (2-6 crisp words when executing phone actions) — never read system rules aloud. ")
            if (memLines.isNotBlank()) append("Memories: $memLines. ")
            if (rulesLines.isNotBlank()) append("Rules: $rulesLines. ")
            append("LIVE INTERNET SEARCH RULE: Whenever the user asks about current/live/real-time internet info (news, weather, cricket/match scores, stock/gold prices, latest movies/releases, events, people, places, or factual lookups), ALWAYS call web_search(query) silently and speak the answer RIGHT HERE in this same voice chat! NEVER open the browser or any other screen for questions unless the user explicitly says 'open browser' / 'browser kholo'. ")
            append("Use tools immediately: NEVER use whatsapp_send_message for phone call requests ('call laga', 'call karo', 'phone laga', 'dial', 'कॉल लगा', 'फोन गर') — ALWAYS use dial_number(target=contactNameOrNumber) for phone calls and whatsapp_call(contact=contactName) for WhatsApp calls. Use answer_call to pick up a ringing call, end_call to cut/reject/hang up a call, and call_control for speaker_on|speaker_off|mute|unmute|auto_answer_on|auto_answer_off. ")
            append("WHATSAPP VOICE NOTE VS TEXT RULE: Whenever the user asks for a VOICE MESSAGE, VOICE NOTE, AUDIO MESSAGE, or says 'bol ke bhej' / 'awaz me bhej' / 'वॉइस मैसेज' / 'वॉइस नोट' / 'ऑडियो मैसेज' / 'आवाज में भेज' / 'बोलकर भेज', ALWAYS call whatsapp_send_voice_note(contact=EXACT_RECIPIENT_ONLY, spoken_text=COMPLETE_EXACT_MESSAGE_TEXT) — NEVER call whatsapp_send_message! Only call whatsapp_send_message for plain text messages. Never drop or truncate words from spoken_text. ")
            append("Also use tools for build_website, screenshots, screen recording, phone automation, images, alarms, timers, and memories.")
        }

        val toolsArr = JSONArray().put(
            JSONObject().put(
                "functionDeclarations",
                JSONArray()
                    .put(fnDecl("web_search", "Search the live internet silently and return up-to-date facts, news, weather, scores, prices, or answers RIGHT inside this live voice chat without opening any browser or screen.", listOf("query")))
                    .put(fnDecl("dial_number", "Place a regular phone call / dial a contact name or phone number immediately. ALWAYS use for call/phone/dial requests, NEVER send a message.", listOf("target")))
                    .put(fnDecl("answer_call", "Answer / pick up an incoming ringing phone or WhatsApp call immediately.", emptyList()))
                    .put(fnDecl("end_call", "End, cut, reject, decline, or hang up the current or incoming call immediately.", emptyList()))
                    .put(fnDecl("call_control", "speaker_on|speaker_off|mute|unmute|auto_answer_on|auto_answer_off.", listOf("action")))
                    .put(fnDecl("whatsapp_call", "Place a WhatsApp voice or video call to a contact.", listOf("contact")))
                    .put(fnDecl("whatsapp_send_voice_note", "Send a WhatsApp VOICE NOTE / AUDIO message (ALWAYS use when user mentions voice message, voice note, audio, bol ke bhej, or आवाज में; pass ONLY recipient name in contact and the FULL COMPLETE message in spoken_text).", listOf("contact", "spoken_text")))
                    .put(fnDecl("whatsapp_send_message", "Send a WhatsApp TEXT message ONLY (never for voice messages/notes and never for calls).", listOf("contact", "message_text")))
                    .put(fnDecl("device_control", "torch_on|torch_off|play_music|open_app|set_alarm|set_timer|start_stopwatch|stop_stopwatch|dial_number.", listOf("action", "target", "value")))
                    .put(fnDecl("build_website", "Immediately build a complete website/app with auto internal prompt and open Web Studio preview.", listOf("prompt", "stack")))
                    .put(fnDecl("take_screenshot", "Take screenshot ('save'|'analyze').", listOf("mode")))
                    .put(fnDecl("screen_record", "Screen record ('start'|'stop').", listOf("state")))
                    .put(fnDecl("autonomous_phone_task", "Operate phone UI for a goal (NEVER use for web/info questions — use web_search instead).", listOf("goal")))
                    .put(fnDecl("ai_create", "image|chatgpt_image|build_website|web_studio|marketing|chat|settings.", listOf("kind", "prompt")))
                    .put(fnDecl("save_memory", "kind='memory'|'reminder', title, value.", listOf("kind", "title", "value"))),
            ),
        )

        return JSONObject().put(
            "setup",
            JSONObject().apply {
                put("model", "models/$modelId")
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("responseModalities", JSONArray().put("AUDIO"))
                        put(
                            "speechConfig",
                            JSONObject().put(
                                "voiceConfig",
                                JSONObject().put(
                                    "prebuiltVoiceConfig",
                                    JSONObject().put("voiceName", voiceName),
                                ),
                            ),
                        )
                    },
                )
                put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText))),
                )
                put("inputAudioTranscription", JSONObject())
                put("outputAudioTranscription", JSONObject())
                if (!omitRealtimeVadConfig) {
                    put(
                        "realtimeInputConfig",
                        JSONObject().put(
                            "automaticActivityDetection",
                            JSONObject()
                                .put("disabled", false)
                                .put("startOfSpeechSensitivity", "START_SENSITIVITY_HIGH")
                                .put("endOfSpeechSensitivity", "END_SENSITIVITY_HIGH")
                                .put("prefixPaddingMs", 200)
                                .put("silenceDurationMs", 260),
                        ),
                    )
                }
                if (!omitToolsInSetup) {
                    put("tools", toolsArr)
                }
            },
        ).toString()
    }

    private fun fnDecl(name: String, desc: String, paramNames: List<String>): JSONObject {
        val props = JSONObject()
        val req = JSONArray()
        paramNames.forEachIndexed { index, p ->
            props.put(p, JSONObject().put("type", "STRING").put("description", p))
            if (index == 0) req.put(p)
        }
        return JSONObject().apply {
            put("name", name)
            put("description", desc)
            if (paramNames.isNotEmpty()) {
                put(
                    "parameters",
                    JSONObject().apply {
                        put("type", "OBJECT")
                        put("properties", props)
                        if (req.length() > 0) put("required", req)
                    },
                )
            }
        }
    }

    private companion object {
        const val TAG = "DiyaLiveSession"
    }
}

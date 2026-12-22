package com.example.ai

import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class LiveAskCallbacks(
    val onFirstAudio: () -> Unit,
    val onPcmChunk: (pcm: ByteArray, sampleRate: Int) -> Unit,
    val onTextDelta: (fullSoFar: String) -> Unit,
    val onCompleted: (finalText: String) -> Unit,
)

/**
 * Dual persistent, auto-healing Gemini Live WebSocket engine (exact Maya BidiGenerateContent setup):
 * 1) `ttsSlot`: Strict verbatim 24kHz speaker for fast-path / local / REST replies in the EXACT chosen voice.
 * 2) `chatSlot`: Single-hop Maya conversational brain + 24kHz natural audio + live transcription
 *    in ONE network round-trip (~280-550ms when warm!).
 * Both slots share the same active live model & resolved voice so Diya never sounds different between turns.
 */
class LiveVoiceSpeaker {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val wsClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(18, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cooldownUntilMs: Long = 0L

    @Volatile
    private var liveModels: List<String> = DEFAULT_LIVE_MODELS

    private val sharedModelIndex = AtomicInteger(0)

    private val ttsSlot = PersistentLiveSlot(
        slotName = "TtsSlot",
        enableOutputTranscription = false,
        defaultSystemInstruction = VERBATIM_TTS_INSTRUCTION,
    )

    private val chatSlot = PersistentLiveSlot(
        slotName = "ChatSlot",
        enableOutputTranscription = true,
        defaultSystemInstruction = DEFAULT_CHAT_INSTRUCTION,
    )

    fun isInCooldown(): Boolean = System.currentTimeMillis() < cooldownUntilMs

    fun updateLiveModels(models: List<String>) {
        val merged = (models + DEFAULT_LIVE_MODELS).distinct()
        if (merged.isNotEmpty()) {
            liveModels = merged
        }
    }

    fun isSpeakWarm(apiKey: String, voiceId: String): Boolean {
        val cleanKey = apiKey.filter { it in '!'..'~' }
        return ttsSlot.isWarmFor(cleanKey, voiceId)
    }

    fun isChatWarm(apiKey: String, voiceId: String): Boolean {
        val cleanKey = apiKey.filter { it in '!'..'~' }
        return chatSlot.isWarmFor(cleanKey, voiceId)
    }

    fun warmUp(apiKey: String, voiceId: String, chatSystemInstruction: String = DEFAULT_CHAT_INSTRUCTION) {
        val cleanKey = apiKey.filter { it in '!'..'~' }
        if (cleanKey.isEmpty() || isInCooldown()) return
        ttsSlot.warmUp(cleanKey, voiceId, VERBATIM_TTS_INSTRUCTION)
        chatSlot.warmUp(cleanKey, voiceId, chatSystemInstruction)
    }

    fun cancelActiveTurn() {
        ttsSlot.cancelActiveTurn()
        chatSlot.cancelActiveTurn()
    }

    suspend fun streamSpeak(
        apiKey: String,
        text: String,
        voiceId: String,
        firstChunkDeadlineMs: Long = 2_400L,
        onPcmChunk: (ByteArray, Int) -> Unit,
    ): Boolean {
        val cleanKey = apiKey.filter { it in '!'..'~' }
        val cleanText = text.replace(Regex("[*_`#]+"), " ").replace(Regex("\\s+"), " ").trim()
        if (cleanKey.isEmpty() || cleanText.isEmpty() || isInCooldown()) return false

        return ttsSlot.runTurn(
            cleanKey = cleanKey,
            voiceId = voiceId,
            systemInstruction = VERBATIM_TTS_INSTRUCTION,
            userText = cleanText,
            firstChunkDeadlineMs = firstChunkDeadlineMs,
            onFirstAudio = {},
            onPcmChunk = onPcmChunk,
            onTextDelta = {},
            onCompleted = {},
        )
    }

    suspend fun askAndSpeak(
        apiKey: String,
        userText: String,
        voiceId: String,
        systemInstruction: String,
        firstChunkDeadlineMs: Long = 2_500L,
        turnContextProvider: ((isFirstTurnOnSocket: Boolean) -> String)? = null,
        callbacks: LiveAskCallbacks,
    ): Boolean {
        val cleanKey = apiKey.filter { it in '!'..'~' }
        val cleanText = userText.trim()
        if (cleanKey.isEmpty() || cleanText.isEmpty() || isInCooldown()) return false

        return chatSlot.runTurn(
            cleanKey = cleanKey,
            voiceId = voiceId,
            systemInstruction = systemInstruction.ifBlank { DEFAULT_CHAT_INSTRUCTION },
            userText = cleanText,
            firstChunkDeadlineMs = firstChunkDeadlineMs,
            turnContextProvider = turnContextProvider,
            onFirstAudio = callbacks.onFirstAudio,
            onPcmChunk = callbacks.onPcmChunk,
            onTextDelta = callbacks.onTextDelta,
            onCompleted = callbacks.onCompleted,
        )
    }

    fun closeAll() {
        ttsSlot.closeSocket(disableAutoHeal = true)
        chatSlot.closeSocket(disableAutoHeal = true)
    }

    private inner class PersistentLiveSlot(
        private val slotName: String,
        private val enableOutputTranscription: Boolean,
        defaultSystemInstruction: String,
    ) {
        @Volatile
        private var webSocket: WebSocket? = null

        @Volatile
        private var activeApiKey: String = ""

        @Volatile
        private var activeVoiceRaw: String = "maya_Sulafat"

        @Volatile
        private var activeInstruction: String = defaultSystemInstruction

        @Volatile
        private var activeModelId: String = ""

        @Volatile
        private var setupReady: Boolean = false

        @Volatile
        private var connecting: Boolean = false

        @Volatile
        private var autoHealEnabled: Boolean = false

        @Volatile
        private var forceSafeVoice: Boolean = false

        @Volatile
        private var setupDeferred: CompletableDeferred<Boolean>? = null

        @Volatile
        private var turnDeferred: CompletableDeferred<Boolean>? = null

        @Volatile
        private var chunkHandler: ((ByteArray, Int) -> Unit)? = null

        @Volatile
        private var textDeltaHandler: ((String) -> Unit)? = null

        @Volatile
        private var completedHandler: ((String) -> Unit)? = null

        @Volatile
        private var onFirstAudioCb: (() -> Unit)? = null

        @Volatile
        private var receivedAnyAudioThisTurn: Boolean = false

        @Volatile
        private var firstAudioNotified: Boolean = false

        @Volatile
        private var turnCompletedNotified: Boolean = false

        private val transcriptBuffer = StringBuilder()
        private val turnsInSession = AtomicInteger(0)
        private val consecutiveQuickErrors = AtomicInteger(0)
        private val turnLock = Any()
        private var reconnectJob: Job? = null

        fun isWarmFor(cleanKey: String, voiceId: String): Boolean =
            setupReady &&
                webSocket != null &&
                activeApiKey == cleanKey &&
                activeVoiceRaw == voiceId

        fun warmUp(cleanKey: String, voiceId: String, instruction: String) {
            autoHealEnabled = true
            val voiceChanged = activeVoiceRaw != voiceId
            val instrChanged = enableOutputTranscription &&
                activeInstruction.isNotBlank() &&
                instruction != activeInstruction &&
                setupReady
            if (isWarmFor(cleanKey, voiceId) && !instrChanged && !voiceChanged) return
            if (voiceChanged) {
                forceSafeVoice = false
            }
            scope.launch {
                connectWithFailover(cleanKey, voiceId, instruction)
            }
        }

        fun cancelActiveTurn() {
            val hadTurn = synchronized(turnLock) {
                val active = turnDeferred != null
                chunkHandler = null
                textDeltaHandler = null
                completedHandler = null
                onFirstAudioCb = null
                turnDeferred?.complete(false)
                turnDeferred = null
                transcriptBuffer.setLength(0)
                active
            }
            if (hadTurn) {
                closeSocket(disableAutoHeal = false)
                scheduleAutoReconnect(150L)
            }
        }

        suspend fun runTurn(
            cleanKey: String,
            voiceId: String,
            systemInstruction: String,
            userText: String,
            firstChunkDeadlineMs: Long,
            turnContextProvider: ((isFirstTurnOnSocket: Boolean) -> String)? = null,
            onFirstAudio: () -> Unit,
            onPcmChunk: (ByteArray, Int) -> Unit,
            onTextDelta: (String) -> Unit,
            onCompleted: (String) -> Unit,
        ): Boolean {
            autoHealEnabled = true
            val wasWarm = isWarmFor(cleanKey, voiceId)
            val turnStartMs = System.currentTimeMillis()
            val connected = if (wasWarm) {
                true
            } else {
                val connectBudget = minOf(3_600L, maxOf(2_200L, (firstChunkDeadlineMs * 0.65).toLong()))
                withTimeoutOrNull(connectBudget) {
                    connectWithFailover(cleanKey, voiceId, systemInstruction)
                } ?: run {
                    closeSocket(disableAutoHeal = false)
                    false
                }
            }

            val ws = webSocket
            if (!connected || ws == null || !setupReady) {
                return false
            }

            val firstChunkDeferred = CompletableDeferred<Boolean>()
            val completionDeferred = CompletableDeferred<Boolean>()

            synchronized(turnLock) {
                receivedAnyAudioThisTurn = false
                firstAudioNotified = false
                turnCompletedNotified = false
                transcriptBuffer.setLength(0)
                chunkHandler = onPcmChunk
                textDeltaHandler = onTextDelta
                completedHandler = onCompleted
                onFirstAudioCb = {
                    onFirstAudio()
                    firstChunkDeferred.complete(true)
                }
                turnDeferred = completionDeferred
            }

            val isFirstTurn = turnsInSession.get() == 0
            val ctxPrefix = if (enableOutputTranscription) {
                turnContextProvider?.invoke(isFirstTurn).orEmpty().trim()
            } else {
                ""
            }
            val promptText = if (enableOutputTranscription) {
                if (ctxPrefix.isNotEmpty()) "$ctxPrefix\nUser: $userText" else userText
            } else {
                "Read this exact line aloud word for word without adding anything: $userText"
            }

            val sent = runCatching {
                val payload = JSONObject().put(
                    "clientContent",
                    JSONObject().apply {
                        put(
                            "turns",
                            JSONArray().put(
                                JSONObject().apply {
                                    put("role", "user")
                                    put("parts", JSONArray().put(JSONObject().put("text", promptText)))
                                },
                            ),
                        )
                        put("turnComplete", true)
                    },
                )
                ws.send(payload.toString())
            }.getOrDefault(false)

            if (!sent) {
                cleanupTurn(recycle = true)
                return false
            }

            val connectElapsedMs = System.currentTimeMillis() - turnStartMs
            val chunkWaitMs = if (wasWarm) {
                firstChunkDeadlineMs
            } else {
                maxOf(2_000L, firstChunkDeadlineMs - connectElapsedMs)
            }
            val gotFirstChunk = withTimeoutOrNull(chunkWaitMs) {
                firstChunkDeferred.await()
            } ?: false

            if (!gotFirstChunk) {
                Log.w(TAG, "$slotName ($activeModelId) timed out waiting for first audio (${chunkWaitMs}ms)")
                sharedModelIndex.incrementAndGet()
                cleanupTurn(recycle = true)
                return false
            }

            val completed = withTimeoutOrNull(28_000L) {
                completionDeferred.await()
            } ?: receivedAnyAudioThisTurn

            if (!turnCompletedNotified && enableOutputTranscription) {
                val finalTxt = synchronized(turnLock) { transcriptBuffer.toString().trim() }
                if (finalTxt.isNotEmpty()) {
                    turnCompletedNotified = true
                    completedHandler?.invoke(finalTxt)
                }
            }

            val usedTurns = turnsInSession.incrementAndGet()
            cleanupTurn(recycle = usedTurns >= 24 || !completed)
            return receivedAnyAudioThisTurn
        }

        private suspend fun connectWithFailover(cleanKey: String, voiceId: String, instruction: String): Boolean {
            val sameConfig = activeApiKey == cleanKey &&
                activeVoiceRaw == voiceId &&
                (!enableOutputTranscription || activeInstruction == instruction)
            if (setupReady && webSocket != null && sameConfig) {
                return true
            }
            if (connecting && sameConfig) {
                return setupDeferred?.await() ?: false
            }
            val models = liveModels
            val tries = models.size.coerceIn(1, 2)
            repeat(tries) { attempt ->
                if (isInCooldown()) return false
                val ok = withTimeoutOrNull(2_400L) {
                    ensureConnectedSingleAttempt(cleanKey, voiceId, instruction, models)
                } ?: run {
                    closeSocket(disableAutoHeal = false)
                    false
                }
                if (ok) return true
                if (isInCooldown()) return false
                sharedModelIndex.incrementAndGet()
                Log.w(TAG, "$slotName handshake failed on attempt ${attempt + 1}/$tries, rotating model")
            }
            return false
        }

        private suspend fun ensureConnectedSingleAttempt(
            cleanKey: String,
            voiceId: String,
            instruction: String,
            models: List<String>,
        ): Boolean {
            reconnectJob?.cancel()
            closeSocket(disableAutoHeal = false)
            activeApiKey = cleanKey
            activeVoiceRaw = voiceId
            activeInstruction = instruction
            connecting = true
            setupReady = false
            turnsInSession.set(0)

            val deferred = CompletableDeferred<Boolean>()
            setupDeferred = deferred

            val modelId = models[Math.floorMod(sharedModelIndex.get(), models.size)]
            activeModelId = modelId
            val resolvedVoice = resolveVoiceForModel(voiceId, modelId, forceSafeVoice)
            val url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$cleanKey"
            val req = Request.Builder().url(url).build()

            val socketRef = wsClient.newWebSocket(
                req,
                object : WebSocketListener() {
                    override fun onOpen(ws: WebSocket, response: Response) {
                        // Exact Maya BidiGenerateContent setup payload (no unsupported thinkingConfig in setup!)
                        val setupMsg = JSONObject().put(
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
                                                    JSONObject().put("voiceName", resolvedVoice),
                                                ),
                                            ),
                                        )
                                    },
                                )
                                put(
                                    "systemInstruction",
                                    JSONObject().put(
                                        "parts",
                                        JSONArray().put(
                                            JSONObject().put("text", instruction),
                                        ),
                                    ),
                                )
                                if (enableOutputTranscription) {
                                    put("outputAudioTranscription", JSONObject())
                                }
                            },
                        )
                        ws.send(setupMsg.toString())
                    }

                    override fun onMessage(ws: WebSocket, text: String) {
                        if (webSocket === ws) handleServerJson(text)
                    }

                    override fun onMessage(ws: WebSocket, bytes: ByteString) {
                        if (webSocket === ws) handleServerJson(bytes.utf8())
                    }

                    override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                        if (webSocket === ws) handleClose(reason, code)
                    }

                    override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                        if (webSocket === ws) {
                            val code = response?.code ?: 1006
                            handleClose(t.message ?: "Socket error", code)
                        }
                    }
                },
            )
            webSocket = socketRef
            return deferred.await()
        }

        private fun handleServerJson(raw: String) {
            val json = runCatching { JSONObject(raw) }.getOrNull() ?: return
            if (json.has("error")) {
                val errMsg = json.optJSONObject("error")?.optString("message").orEmpty().ifBlank { "Live speaker error" }
                Log.w(TAG, "$slotName server error ($activeModelId): $errMsg")
                val lower = errMsg.lowercase()
                if ("voice" in lower || "prebuilt" in lower) forceSafeVoice = true
                sharedModelIndex.incrementAndGet()
                handleClose(errMsg, 1007)
                return
            }
            if (json.has("setupComplete")) {
                setupReady = true
                connecting = false
                consecutiveQuickErrors.set(0)
                Log.i(TAG, "$slotName ready on $activeModelId with voice=$activeVoiceRaw")
                setupDeferred?.complete(true)
                return
            }

            val sc = json.optJSONObject("serverContent") ?: return
            if (enableOutputTranscription) {
                val outTx = sc.optJSONObject("outputTranscription")?.optString("text").orEmpty()
                if (outTx.isNotEmpty()) {
                    val snapshot = synchronized(turnLock) {
                        transcriptBuffer.append(outTx)
                        transcriptBuffer.toString().trim()
                    }
                    if (snapshot.isNotEmpty()) {
                        textDeltaHandler?.invoke(snapshot)
                    }
                }
            }

            val parts = sc.optJSONObject("modelTurn")?.optJSONArray("parts")
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val partText = part.optString("text")
                    if (enableOutputTranscription && partText.isNotBlank() && !part.optBoolean("thought", false)) {
                        val snapshot = synchronized(turnLock) {
                            if (transcriptBuffer.isEmpty()) transcriptBuffer.append(partText.trim())
                            transcriptBuffer.toString().trim()
                        }
                        if (snapshot.isNotEmpty()) {
                            textDeltaHandler?.invoke(snapshot)
                        }
                    }
                    val inline = part.optJSONObject("inlineData") ?: continue
                    val b64 = inline.optString("data")
                    if (b64.isBlank()) continue
                    val pcm = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull() ?: continue
                    if (pcm.isNotEmpty()) {
                        receivedAnyAudioThisTurn = true
                        if (!firstAudioNotified) {
                            firstAudioNotified = true
                            onFirstAudioCb?.invoke()
                        }
                        chunkHandler?.invoke(pcm, 24000)
                    }
                }
            }

            if (sc.optBoolean("turnComplete", false)) {
                if (enableOutputTranscription && !turnCompletedNotified) {
                    val finalTxt = synchronized(turnLock) { transcriptBuffer.toString().trim() }
                    turnCompletedNotified = true
                    if (finalTxt.isNotEmpty()) {
                        completedHandler?.invoke(finalTxt)
                    }
                }
                turnDeferred?.complete(receivedAnyAudioThisTurn)
            }
        }

        private fun handleClose(reason: String, code: Int) {
            val wasReady = setupReady
            val lower = reason.lowercase()
            when {
                code == 401 || code == 403 || "401" in lower || "403" in lower || "api key" in lower || "api_key_invalid" in lower -> {
                    cooldownUntilMs = System.currentTimeMillis() + 45_000L
                    autoHealEnabled = false
                }
                "voice" in lower || code == 1007 -> {
                    forceSafeVoice = true
                    sharedModelIndex.incrementAndGet()
                }
                "high demand" in lower || "unavailable" in lower || "overloaded" in lower || "quota" in lower -> {
                    sharedModelIndex.incrementAndGet()
                }
            }

            setupReady = false
            connecting = false
            setupDeferred?.complete(false)
            setupDeferred = null
            turnDeferred?.complete(receivedAnyAudioThisTurn)
            webSocket = null

            if (autoHealEnabled && activeApiKey.isNotEmpty() && !isInCooldown()) {
                val errs = if (wasReady) 0 else consecutiveQuickErrors.incrementAndGet()
                val delayMs = when {
                    wasReady -> 80L
                    errs <= 3 -> 250L
                    errs <= 5 -> 1_200L
                    else -> 8_000L
                }
                scheduleAutoReconnect(delayMs)
            }
        }

        private fun scheduleAutoReconnect(delayMs: Long) {
            reconnectJob?.cancel()
            val key = activeApiKey
            val voice = activeVoiceRaw
            val instr = activeInstruction
            if (!autoHealEnabled || key.isEmpty() || isInCooldown()) return
            reconnectJob = scope.launch {
                delay(delayMs)
                if (autoHealEnabled && !setupReady && !connecting && !isInCooldown()) {
                    connectWithFailover(key, voice, instr)
                }
            }
        }

        private fun cleanupTurn(recycle: Boolean) {
            synchronized(turnLock) {
                chunkHandler = null
                textDeltaHandler = null
                completedHandler = null
                onFirstAudioCb = null
                turnDeferred = null
                transcriptBuffer.setLength(0)
            }
            if (recycle) {
                closeSocket(disableAutoHeal = false)
                scheduleAutoReconnect(100L)
            }
        }

        fun closeSocket(disableAutoHeal: Boolean) {
            if (disableAutoHeal) {
                autoHealEnabled = false
                reconnectJob?.cancel()
            }
            setupReady = false
            connecting = false
            setupDeferred?.complete(false)
            setupDeferred = null
            val ws = webSocket
            webSocket = null
            runCatching { ws?.close(1000, "Reset") }
        }
    }

    private fun resolveVoiceForModel(voiceId: String, modelId: String, forceUniversal: Boolean): String {
        val raw = voiceId.substringAfter("_", "Sulafat").trim().ifBlank { "Sulafat" }
        val universal = setOf("Aoede", "Charon", "Fenrir", "Kore", "Puck", "Leda", "Orus", "Zephyr")
        val allGeminiVoices = universal + setOf(
            "Sulafat", "Callirrhoe", "Autonoe", "Enceladus", "Iapetus", "Umbriel", "Algieba",
            "Despina", "Erinome", "Algenib", "Rasalgethi", "Laomedeia", "Achernar", "Alnilam",
            "Schedar", "Gacrux", "Pulcherrima", "Achird", "Zubenelgenubi", "Vindemiatrix",
            "Sadachbia", "Sadaltager",
        )
        if (!forceUniversal && !modelId.startsWith("gemini-2.0") && raw in allGeminiVoices) {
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
            voiceId.startsWith("venom", ignoreCase = true) -> "Fenrir"
            voiceId.startsWith("friday", ignoreCase = true) -> "Kore"
            else -> "Aoede"
        }
    }

    private companion object {
        const val TAG = "LiveVoiceSpeaker"
        const val VERBATIM_TTS_INSTRUCTION =
            "You are a verbatim voice synthesizer. Speak ONLY the exact text given by the user word-for-word in a warm, natural Indian voice. Never add words, never answer questions, never translate."
        const val DEFAULT_CHAT_INSTRUCTION =
            "You are Diya, Boss's ultra-fast, warm, natural voice companion. Reply ONCE immediately in 1-2 short sentences using ONLY the exact single language the user spoke (Maithili -> Maithili, Nepali -> Nepali, Hindi/Hinglish -> Hindi/Hinglish, English -> English). Never repeat yourself or switch languages mid-reply."
        val DEFAULT_LIVE_MODELS = listOf(
            "gemini-2.5-flash-native-audio-preview-12-2025",
            "gemini-2.5-flash-native-audio-preview-09-2025",
            "gemini-3.1-flash-live-preview",
        )
    }
}

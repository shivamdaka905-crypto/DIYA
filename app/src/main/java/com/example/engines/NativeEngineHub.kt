package com.example.engines

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.R
import com.example.data.BundledModelAsset
import com.example.data.NativeEngineStatus
import com.example.data.TtsEngineMode
import com.example.data.VoiceAssetInfo
import com.getmaya.android.agentic.HunterSttNative
import com.getmaya.android.agentic.ondevice.PocketTtsNative
import com.getmaya.android.core.engine.turn.TurnNative
import com.getmaya.android.data.memory.search.MemEmbedNative
import com.getmaya.android.voice.barge.Aec3Native
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class NativeEngineHub(context: Context) {
    private val appContext = context.applicationContext
    private val hubScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var speechPlayer: MediaPlayer? = null
    private var streamTrack: AudioTrack? = null
    private var introBedPlayer: MediaPlayer? = null
    private var entrySoundPlayer: MediaPlayer? = null
    private var speakJob: Job? = null
    private var systemTtsWatchdogJob: Job? = null
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady: Boolean = false
    @Volatile
    private var pendingSpeech: Triple<String, String, String>? = null
    @Volatile
    private var neuralVoiceSynthesizer: (suspend (text: String, voiceId: String, preferredLanguage: String) -> ByteArray?)? = null
    @Volatile
    private var voiceNoteNeuralSynthesizer: (suspend (text: String, voiceId: String, preferredLanguage: String) -> ByteArray?)? = null
    @Volatile
    private var neuralVoiceStreamer: (suspend (text: String, voiceId: String, preferredLanguage: String, onChunk: (ByteArray, Int) -> Unit) -> Boolean)? = null
    @Volatile
    private var neuralStreamCanceller: (() -> Unit)? = null

    private val pendingSynthUtterances = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isAudioActuallyPlaying = MutableStateFlow(false)
    val isAudioActuallyPlaying: StateFlow<Boolean> = _isAudioActuallyPlaying.asStateFlow()

    @Volatile
    private var echoGuardUntilMs: Long = 0L
    @Volatile
    var lastSpeakEndedAtMs: Long = 0L
        private set

    private val speakEpoch = AtomicLong(0L)

    fun isAudioPlayingNow(): Boolean = _isSpeaking.value || _isAudioActuallyPlaying.value

    fun isSpeakingOrEchoCooling(): Boolean =
        _isSpeaking.value ||
            System.currentTimeMillis() < echoGuardUntilMs ||
            isAnySpeakingOrEchoCooling()

    private fun markSpeechFinished(cooldownMs: Long = 160L, forEpoch: Long = -1L) {
        if (forEpoch >= 0L && forEpoch != speakEpoch.get()) return
        systemTtsWatchdogJob?.cancel()
        val now = System.currentTimeMillis()
        lastSpeakEndedAtMs = now
        echoGuardUntilMs = now + cooldownMs
        globalEchoGuardUntilMs.set(maxOf(globalEchoGuardUntilMs.get(), now + cooldownMs))
        activeSpeakerRef.compareAndSet(this, null)
        _isAudioActuallyPlaying.value = false
        _isSpeaking.value = false
    }

    private val _activePreviewId = MutableStateFlow<String?>(null)
    val activePreviewId: StateFlow<String?> = _activePreviewId.asStateFlow()

    init {
        initSystemTts()
    }

    fun setNeuralVoiceSynthesizer(
        provider: (suspend (text: String, voiceId: String, preferredLanguage: String) -> ByteArray?)?,
    ) {
        neuralVoiceSynthesizer = provider
    }

    fun setVoiceNoteNeuralSynthesizer(
        provider: (suspend (text: String, voiceId: String, preferredLanguage: String) -> ByteArray?)?,
    ) {
        voiceNoteNeuralSynthesizer = provider
    }

    fun setNeuralVoiceStreamer(
        streamer: (suspend (text: String, voiceId: String, preferredLanguage: String, onChunk: (ByteArray, Int) -> Unit) -> Boolean)?,
    ) {
        neuralVoiceStreamer = streamer
    }

    fun setNeuralStreamCanceller(canceller: (() -> Unit)?) {
        neuralStreamCanceller = canceller
    }

    private fun initSystemTts() {
        try {
            // Prefer Google Speech Services (com.google.android.tts) for HD neural voices instead of robotic OEM engines
            tts = TextToSpeech(
                appContext,
                { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        onSystemTtsInitialized()
                    } else {
                        Log.w(TAG, "Google TTS engine unavailable (status=$status), falling back to default system TTS")
                        runCatching { tts?.shutdown() }
                        tts = TextToSpeech(appContext) { fallbackStatus ->
                            if (fallbackStatus == TextToSpeech.SUCCESS) {
                                onSystemTtsInitialized()
                            }
                        }
                    }
                },
                "com.google.android.tts",
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize Google/System TTS", e)
            runCatching {
                tts = TextToSpeech(appContext) { status ->
                    if (status == TextToSpeech.SUCCESS) onSystemTtsInitialized()
                }
            }
        }
    }

    @Volatile
    private var lastSystemUtterance: Triple<String, String, String>? = null
    @Volatile
    private var lastSystemUtteranceId: String? = null
    @Volatile
    private var retriedOfflineForLastUtterance: Boolean = false

    private fun onSystemTtsInitialized() {
        runCatching {
            tts?.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
        }
        val indianHindi = Locale("hi", "IN")
        val indianEng = Locale("en", "IN")
        val result = tts?.setLanguage(indianEng)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(indianHindi)
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (utteranceId?.startsWith("vn_") != true) {
                    _isSpeaking.value = true
                    _isAudioActuallyPlaying.value = true
                }
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId != null) {
                    pendingSynthUtterances.remove(utteranceId)?.complete(true)
                }
                if (utteranceId?.startsWith("vn_") != true) {
                    markSpeechFinished()
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId != null) {
                    pendingSynthUtterances.remove(utteranceId)?.complete(false)
                }
                if (utteranceId?.startsWith("vn_") != true) {
                    if (tryRetryOfflineSystemTts(utteranceId)) return
                    markSpeechFinished(250L)
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                if (utteranceId != null) {
                    pendingSynthUtterances.remove(utteranceId)?.complete(false)
                }
                if (utteranceId?.startsWith("vn_") != true) {
                    if (tryRetryOfflineSystemTts(utteranceId)) return
                    markSpeechFinished(250L)
                }
            }
        })
        ttsReady = true
        pendingSpeech?.let { (text, voiceId, lang) ->
            pendingSpeech = null
            speakViaSystemTts(text, voiceId, lang)
        }
    }

    private fun tryRetryOfflineSystemTts(utteranceId: String?): Boolean {
        val last = lastSystemUtterance ?: return false
        if (utteranceId != null && utteranceId != lastSystemUtteranceId) return false
        if (retriedOfflineForLastUtterance) return false
        retriedOfflineForLastUtterance = true
        hubScope.launch {
            speakViaSystemTts(
                cleanText = last.first,
                voiceId = last.second,
                preferredLanguage = last.third,
                allowNetworkVoices = false,
            )
        }
        return true
    }

    fun getDeviceAbis(): String = Build.SUPPORTED_ABIS.joinToString(", ")

    fun getNativeStatuses(): List<NativeEngineStatus> = listOf(
        NativeEngineStatus(
            id = "hunter_stt",
            title = "HunterSttNative",
            libraryName = "libhunterstt_jni.so",
            nativeLoaded = HunterSttNative.available,
            detail = HunterSttNative.loadDetail,
            roleDescription = "On-device speech-to-text & logprob confidence scoring.",
        ),
        NativeEngineStatus(
            id = "pocket_tts",
            title = "PocketTtsNative",
            libraryName = "libpockettts_jni.so",
            nativeLoaded = PocketTtsNative.available,
            detail = PocketTtsNative.loadDetail,
            roleDescription = "Neural voice synthesis paired with Gemini Expressive TTS.",
        ),
        NativeEngineStatus(
            id = "turn_native",
            title = "TurnNative",
            libraryName = "libturndetector_jni.so",
            nativeLoaded = TurnNative.available,
            detail = TurnNative.loadDetail,
            roleDescription = "End-of-turn conversational detector for hands-free flow.",
        ),
        NativeEngineStatus(
            id = "aec3",
            title = "Aec3Native",
            libraryName = "libmaya_aec3.so",
            nativeLoaded = Aec3Native.available,
            detail = Aec3Native.loadDetail,
            roleDescription = "WebRTC AEC3 echo cancellation & barge-in voice activity.",
        ),
        NativeEngineStatus(
            id = "mem_embed",
            title = "MemEmbedNative",
            libraryName = "libmemembed_jni.so",
            nativeLoaded = MemEmbedNative.available,
            detail = MemEmbedNative.loadDetail,
            roleDescription = "Semantic vector memory embeddings with fast token fallback.",
        ),
    )

    fun loadVoiceCatalog(): List<VoiceAssetInfo> {
        return try {
            val files = appContext.assets.list("voices")?.sorted().orEmpty()
            files.filter { it.endsWith(".ogg") }.map { file ->
                val stem = file.removeSuffix(".ogg")
                val parts = stem.split("_", limit = 2)
                val persona = parts.getOrElse(0) { "diya" }.replaceFirstChar { it.uppercase() }
                val voiceName = parts.getOrElse(1) { stem }
                val (pitch, rate) = when (persona.lowercase()) {
                    "venom" -> 0.88f to 0.96f
                    "friday" -> 1.05f to 1.03f
                    else -> 1.0f to 1.0f
                }
                VoiceAssetInfo(
                    id = stem,
                    persona = if (persona.equals("Maya", ignoreCase = true)) "Diya" else persona,
                    voiceName = voiceName,
                    assetPath = "voices/$file",
                    pitchMultiplier = pitch,
                    rateMultiplier = rate,
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to list voice assets", e)
            emptyList()
        }
    }

    fun loadBundledModels(): List<BundledModelAsset> {
        val folders = listOf(
            "wakeword" to "Wake Word",
            "guardian" to "Voice Guardian / VAD",
            "dtln" to "Noise & Echo (DTLN)",
            "hasi" to "Audio Classifier",
        )
        val result = mutableListOf<BundledModelAsset>()
        for ((dir, category) in folders) {
            val entries = try {
                appContext.assets.list(dir)?.sorted().orEmpty()
            } catch (_: Exception) {
                emptyList()
            }
            for (file in entries) {
                if (file.endsWith(".tflite") || file.endsWith(".bin") || file.endsWith(".json")) {
                    val path = "$dir/$file"
                    val sizeKb = try {
                        appContext.assets.openFd(path).use { it.length / 1024L }
                    } catch (_: Exception) {
                        try {
                            appContext.assets.open(path).use { it.readBytes().size / 1024L }
                        } catch (_: Exception) {
                            0L
                        }
                    }
                    result += BundledModelAsset(
                        name = file,
                        category = category,
                        assetPath = path,
                        sizeKb = sizeKb,
                    )
                }
            }
        }
        return result
    }

    fun playSfx(rawResId: Int) {
        var player: MediaPlayer? = null
        try {
            val afd = appContext.resources.openRawResourceFd(rawResId) ?: return
            player = MediaPlayer()
            afd.use { descriptor ->
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                player.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
            }
            player.setVolume(0.36f, 0.36f)
            player.setOnCompletionListener { releaseMediaPlayerSafely(it) }
            player.setOnErrorListener { mp, _, _ ->
                releaseMediaPlayerSafely(mp)
                true
            }
            val readyPlayer = player
            readyPlayer.setOnPreparedListener { mp ->
                runCatching { mp.start() }
            }
            readyPlayer.prepareAsync()
        } catch (_: Exception) {
            runCatching { player?.release() }
        }
    }

    fun startIntroBed() {
        if (introBedPlayer != null) return
        var player: MediaPlayer? = null
        try {
            val afd = appContext.resources.openRawResourceFd(R.raw.intro_bed) ?: return
            player = MediaPlayer()
            afd.use { descriptor ->
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                player.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
            }
            player.isLooping = true
            player.setVolume(0.16f, 0.16f)
            player.setOnErrorListener { mp, _, _ ->
                if (introBedPlayer === mp) introBedPlayer = null
                releaseMediaPlayerSafely(mp)
                true
            }
            val readyPlayer = player
            introBedPlayer = readyPlayer
            readyPlayer.setOnPreparedListener { mp ->
                if (introBedPlayer === mp) {
                    runCatching { mp.start() }
                } else {
                    releaseMediaPlayerSafely(mp)
                }
            }
            readyPlayer.prepareAsync()
        } catch (e: Exception) {
            runCatching { player?.release() }
            Log.w(TAG, "Intro bed unavailable", e)
        }
    }

    fun stopIntroBed() {
        val old = introBedPlayer
        introBedPlayer = null
        releaseMediaPlayerSafely(old, stopFirst = true)
    }

    fun playEntrySoundscape(rawResId: Int) {
        stopEntrySoundscape()
        var player: MediaPlayer? = null
        try {
            val afd = appContext.resources.openRawResourceFd(rawResId) ?: return
            player = MediaPlayer()
            afd.use { descriptor ->
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                player.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
            }
            player.setVolume(0.44f, 0.44f)
            player.setOnCompletionListener { mp ->
                if (entrySoundPlayer === mp) entrySoundPlayer = null
                releaseMediaPlayerSafely(mp)
            }
            player.setOnErrorListener { mp, _, _ ->
                if (entrySoundPlayer === mp) entrySoundPlayer = null
                releaseMediaPlayerSafely(mp)
                true
            }
            val readyPlayer = player
            entrySoundPlayer = readyPlayer
            readyPlayer.setOnPreparedListener { mp ->
                if (entrySoundPlayer === mp) {
                    runCatching { mp.start() }
                } else {
                    releaseMediaPlayerSafely(mp)
                }
            }
            readyPlayer.prepareAsync()
        } catch (e: Exception) {
            runCatching { player?.release() }
            Log.w(TAG, "Entry soundscape unavailable", e)
        }
    }

    fun stopEntrySoundscape() {
        val old = entrySoundPlayer
        entrySoundPlayer = null
        releaseMediaPlayerSafely(old, stopFirst = true)
    }

    private fun releaseMediaPlayerSafely(mp: MediaPlayer?, stopFirst: Boolean = false) {
        if (mp == null) return
        runCatching { mp.setVolume(0f, 0f) }
        if (stopFirst) {
            runCatching { if (mp.isPlaying) mp.stop() }
        }
        hubScope.launch {
            delay(160L)
            runCatching { mp.release() }
        }
    }

    /**
     * Speaks a short intro/onboarding/signature line immediately using on-device TTS
     * so brand-new scripts work offline with zero API key required.
     */
    fun speakOfflineCue(
        text: String,
        preferredLanguage: String = "Hinglish",
        voiceId: String = "sulafat",
    ) {
        val cleanText = text.replace(Regex("[*_`#]+"), " ").replace(Regex("\\s+"), " ").trim()
        if (cleanText.isEmpty()) return
        speakJob?.cancel()
        stopSpeechPlayerOnly()
        speakViaSystemTts(
            cleanText = cleanText,
            voiceId = voiceId,
            preferredLanguage = preferredLanguage,
        )
    }

    fun playRawVoiceCue(rawResId: Int, onCompleted: (() -> Unit)? = null) {
        stopSpeechPlayerOnly()
        try {
            if (tts?.isSpeaking == true) tts?.stop()
        } catch (_: Exception) {
        }
        var player: MediaPlayer? = null
        try {
            val afd = appContext.resources.openRawResourceFd(rawResId)
            if (afd == null) {
                _isSpeaking.value = false
                onCompleted?.invoke()
                return
            }
            player = MediaPlayer()
            afd.use { descriptor ->
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                player.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
            }
            player.setVolume(0.92f, 0.92f)
            player.setOnCompletionListener { mp ->
                markSpeechFinished(320L)
                if (speechPlayer === mp) speechPlayer = null
                releaseMediaPlayerSafely(mp)
                onCompleted?.invoke()
            }
            player.setOnErrorListener { mp, _, _ ->
                markSpeechFinished(200L)
                if (speechPlayer === mp) speechPlayer = null
                releaseMediaPlayerSafely(mp)
                onCompleted?.invoke()
                true
            }
            val readyPlayer = player
            speechPlayer = readyPlayer
            _isSpeaking.value = true
            _isAudioActuallyPlaying.value = true
            readyPlayer.setOnPreparedListener { mp ->
                if (speechPlayer === mp) {
                    runCatching { mp.start() }
                } else {
                    releaseMediaPlayerSafely(mp)
                }
            }
            readyPlayer.prepareAsync()
        } catch (e: Exception) {
            runCatching { player?.release() }
            Log.w(TAG, "playRawVoiceCue failed", e)
            markSpeechFinished(150L)
            onCompleted?.invoke()
        }
    }

    /**
     * Plays a locally cached neural Gemini voice WAV file if present; returns true if playback started.
     * Never falls back to robotic Android system TTS.
     */
    fun playCachedFile(
        cachedFile: File?,
        volume: Float = 1.0f,
        onCompleted: (() -> Unit)? = null,
    ): Boolean {
        if (cachedFile == null || !cachedFile.exists() || cachedFile.length() <= 200L) return false
        stopSpeechPlayerOnly()
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        var player: MediaPlayer? = null
        return try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                setDataSource(cachedFile.absolutePath)
                setVolume(volume, volume)
                setOnCompletionListener { mp ->
                    markSpeechFinished(260L)
                    mp.release()
                    if (speechPlayer === mp) speechPlayer = null
                    onCompleted?.invoke()
                }
                setOnErrorListener { mp, _, _ ->
                    markSpeechFinished(160L)
                    mp.release()
                    if (speechPlayer === mp) speechPlayer = null
                    onCompleted?.invoke()
                    true
                }
                prepare()
            }
            speechPlayer = player
            _isSpeaking.value = true
            _isAudioActuallyPlaying.value = true
            player.start()
            true
        } catch (e: Exception) {
            runCatching { player?.release() }
            Log.w(TAG, "Cached neural voice playback failed", e)
            false
        }
    }

    /**
     * Prefers a cached Gemini neural voice file for the new script, and falls back
     * seamlessly to the bundled realistic studio recording (never robotic TTS).
     */
    fun playCachedAudioOrRaw(
        cachedFile: File?,
        fallbackRawResId: Int,
        onCompleted: (() -> Unit)? = null,
    ) {
        if (playCachedFile(cachedFile, onCompleted = onCompleted)) return
        playRawVoiceCue(fallbackRawResId, onCompleted = onCompleted)
    }

    fun playVoiceSample(voice: VoiceAssetInfo) {
        stopVoiceSample()
        var player: MediaPlayer? = null
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                appContext.assets.openFd(voice.assetPath).use { afd ->
                    setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                }
                setOnCompletionListener {
                    _activePreviewId.value = null
                    it.release()
                    if (mediaPlayer === it) mediaPlayer = null
                }
                setOnErrorListener { mp, _, _ ->
                    _activePreviewId.value = null
                    mp.release()
                    if (mediaPlayer === mp) mediaPlayer = null
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _activePreviewId.value = voice.id
        } catch (e: Exception) {
            runCatching { player?.release() }
            Log.e(TAG, "Error playing voice preview ${voice.assetPath}", e)
            _activePreviewId.value = null
        }
    }

    fun stopVoiceSample() {
        try {
            mediaPlayer?.let { player ->
                if (player.isPlaying) player.stop()
                player.release()
            }
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
            _activePreviewId.value = null
        }
    }

    private fun stopSpeechPlayerOnly() {
        try {
            speechPlayer?.let { player ->
                if (player.isPlaying) player.stop()
                player.release()
            }
        } catch (_: Exception) {
        } finally {
            speechPlayer = null
        }
        try {
            streamTrack?.let { track ->
                track.pause()
                track.flush()
                track.release()
            }
        } catch (_: Exception) {
        } finally {
            streamTrack = null
        }
    }

    private fun createSpeechAudioTrack(rate: Int, autoPlay: Boolean = true): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(
            rate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(9600)
        // Generous ring buffer (0.5s+ capacity) absorbs network packet jitter cleanly without underruns
        val ringBuf = (minBuf * 3).coerceAtLeast(rate)
        val trackBuilder = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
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
            .setBufferSizeInBytes(ringBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
        return trackBuilder.build().apply {
            if (autoPlay) play()
        }
    }

    /**
     * Streams a single-hop Maya Live brain+voice turn directly into AudioTrack.
     * Suspends until first chunk either succeeds (launching background drain) or times out/fails,
     * returning `true` if audio started playing or `false` to fall back immediately.
     */
    suspend fun playLivePcmStream(
        firstChunkDeadlineMs: Long = 3_400L,
        starter: suspend (onChunk: (ByteArray, Int) -> Unit) -> Boolean,
    ): Boolean {
        val myEpoch = claimGlobalSpeaker()
        runCatching {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
        }
        var activeTrack: AudioTrack? = null
        var totalSamplesWritten = 0L
        var activeRate = 24000
        var trackStarted = false
        var playStartedAtMs = 0L
        val firstChunkReady = CompletableDeferred<Boolean>()
        val trackLock = Any()

        val streamJob = hubScope.launch(Dispatchers.IO) {
            try {
                val ok = runCatching {
                    starter { pcm, rate ->
                        if (myEpoch != speakEpoch.get()) return@starter
                        val trk = synchronized(trackLock) {
                            if (myEpoch != speakEpoch.get()) return@synchronized null
                            if (activeTrack == null) {
                                activeRate = rate
                                val created = createSpeechAudioTrack(rate, autoPlay = false)
                                activeTrack = created
                                streamTrack = created
                            }
                            activeTrack
                        }
                        if (trk != null && myEpoch == speakEpoch.get()) {
                            trk.write(pcm, 0, pcm.size)
                            totalSamplesWritten += (pcm.size / 2)
                            // Pre-buffer ~80ms so the opening word never starts, pauses, and resumes
                            if (!trackStarted && totalSamplesWritten >= (activeRate / 12)) {
                                trackStarted = true
                                playStartedAtMs = System.currentTimeMillis()
                                runCatching { trk.play() }
                            }
                            _isAudioActuallyPlaying.value = true
                            val guard = System.currentTimeMillis() + 360L
                            echoGuardUntilMs = guard
                            globalEchoGuardUntilMs.set(maxOf(globalEchoGuardUntilMs.get(), guard))
                            firstChunkReady.complete(true)
                        }
                    }
                }.getOrDefault(false)
                firstChunkReady.complete(ok && totalSamplesWritten > 0L && myEpoch == speakEpoch.get())
            } catch (ce: CancellationException) {
                firstChunkReady.complete(false)
                throw ce
            } catch (_: Throwable) {
                firstChunkReady.complete(false)
            }
        }

        val gotFirstChunk = withTimeoutOrNull(firstChunkDeadlineMs) {
            firstChunkReady.await()
        } ?: false

        if (!gotFirstChunk || myEpoch != speakEpoch.get()) {
            if (myEpoch == speakEpoch.get()) {
                runCatching { neuralStreamCanceller?.invoke() }
            }
            streamJob.cancel()
            val deadTrack = synchronized(trackLock) {
                val t = activeTrack
                activeTrack = null
                t
            }
            deadTrack?.let { trk ->
                runCatching {
                    trk.pause()
                    trk.flush()
                    trk.release()
                }
                if (streamTrack === trk) streamTrack = null
            }
            if (myEpoch == speakEpoch.get()) {
                activeSpeakerRef.compareAndSet(this, null)
                _isAudioActuallyPlaying.value = false
                _isSpeaking.value = false
            }
            return false
        }

        speakJob = hubScope.launch {
            var finishedMarked = false
            try {
                withTimeoutOrNull(26_000L) {
                    streamJob.join()
                }
                val playedTrack = synchronized(trackLock) {
                    val t = activeTrack
                    activeTrack = null
                    t
                }
                if (playedTrack != null) {
                    if (!trackStarted) {
                        trackStarted = true
                        playStartedAtMs = System.currentTimeMillis()
                        runCatching { playedTrack.play() }
                    }
                    withContext(Dispatchers.IO) {
                        runCatching {
                            val startWait = System.currentTimeMillis()
                            val safeRate = activeRate.coerceAtLeast(16000)
                            val initialHead = playedTrack.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                            val expectedTotalMs = (totalSamplesWritten * 1000L) / safeRate
                            val remainingByHeadMs = ((totalSamplesWritten - initialHead).coerceAtLeast(0L) * 1000L) / safeRate
                            val elapsedSincePlayMs = if (playStartedAtMs > 0L) (startWait - playStartedAtMs).coerceAtLeast(0L) else 0L
                            val remainingByClockMs = (expectedTotalMs - elapsedSincePlayMs).coerceAtLeast(0L)
                            val maxDrainWaitMs = (maxOf(remainingByHeadMs, remainingByClockMs) + 450L).coerceIn(300L, 22_000L)

                            var lastHead = initialHead
                            var lastHeadMovedAtMs = startWait
                            while (myEpoch == speakEpoch.get()) {
                                val head = playedTrack.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                                val now = System.currentTimeMillis()
                                if (head >= totalSamplesWritten) break
                                if (head > lastHead) {
                                    lastHead = head
                                    lastHeadMovedAtMs = now
                                } else if (now - lastHeadMovedAtMs >= 240L && now - startWait >= remainingByClockMs + 60L) {
                                    break
                                }
                                if (now - startWait >= maxDrainWaitMs) break
                                val guard = now + 260L
                                echoGuardUntilMs = guard
                                globalEchoGuardUntilMs.set(maxOf(globalEchoGuardUntilMs.get(), guard))
                                delay(25L)
                            }
                            delay(60L)
                        }
                    }
                    runCatching {
                        playedTrack.stop()
                        playedTrack.release()
                    }
                    if (streamTrack === playedTrack) streamTrack = null
                    finishedMarked = true
                    markSpeechFinished(380L, forEpoch = myEpoch)
                } else {
                    finishedMarked = true
                    markSpeechFinished(220L, forEpoch = myEpoch)
                }
            } catch (ce: CancellationException) {
                runCatching { streamJob.cancel() }
                throw ce
            } finally {
                runCatching { streamJob.cancel() }
                val leftover = synchronized(trackLock) {
                    val t = activeTrack
                    activeTrack = null
                    t
                }
                leftover?.let { trk ->
                    runCatching {
                        trk.pause()
                        trk.flush()
                        trk.release()
                    }
                    if (streamTrack === trk) streamTrack = null
                }
                if (!finishedMarked && myEpoch == speakEpoch.get()) {
                    markSpeechFinished(200L, forEpoch = myEpoch)
                }
            }
        }
        return true
    }

    private fun claimGlobalSpeaker(): Long {
        stopAllOtherSpeakers(this)
        val myEpoch = speakEpoch.incrementAndGet()
        speakJob?.cancel()
        systemTtsWatchdogJob?.cancel()
        runCatching { neuralStreamCanceller?.invoke() }
        stopSpeechPlayerOnly()
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        activeSpeakerRef.set(this)
        _isSpeaking.value = true
        return myEpoch
    }

    fun speak(
        text: String,
        voiceId: String,
        ttsEngineMode: TtsEngineMode,
        preferredLanguage: String,
    ) {
        if (text.isBlank()) return
        val cleanText = text
            .replace(Regex("[*_`#]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleanText.isEmpty()) return

        if (isRecentDuplicateUtterance(cleanText)) {
            Log.d(TAG, "Skipping duplicate utterance within guard window: ${cleanText.take(40)}")
            return
        }

        // Single-speaker atomic claim: stops any other NativeEngineHub instance AND Live session before speaking!
        val myEpoch = claimGlobalSpeaker()
        recordGlobalSpokenUtterance(cleanText)

        runCatching {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
        }

        val streamer = if (ttsEngineMode != TtsEngineMode.SYSTEM_TTS) neuralVoiceStreamer else null
        val synth = if (ttsEngineMode != TtsEngineMode.SYSTEM_TTS) neuralVoiceSynthesizer else null
        if (streamer != null || synth != null) {
            speakJob = hubScope.launch {
                var delegatedOrFinished = false
                try {
                    // 1) Real-time PCM AudioTrack streaming (tight 2.6s first-chunk deadline for instant voice!)
                    if (streamer != null) {
                        var activeTrack: AudioTrack? = null
                        var totalSamplesWritten = 0L
                        var activeRate = 24000
                        var trackStarted = false
                        var playStartedAtMs = 0L
                        val firstChunkReady = CompletableDeferred<Boolean>()
                        val trackLock = Any()

                        val streamJob = launch(Dispatchers.IO) {
                            try {
                                val ok = runCatching {
                                    streamer(cleanText, voiceId, preferredLanguage) { pcm, rate ->
                                        if (myEpoch != speakEpoch.get()) return@streamer
                                        val trk = synchronized(trackLock) {
                                            if (myEpoch != speakEpoch.get()) return@synchronized null
                                            if (activeTrack == null) {
                                                activeRate = rate
                                                val created = createSpeechAudioTrack(rate, autoPlay = false)
                                                activeTrack = created
                                                streamTrack = created
                                            }
                                            activeTrack
                                        }
                                        if (trk != null && myEpoch == speakEpoch.get()) {
                                            trk.write(pcm, 0, pcm.size)
                                            totalSamplesWritten += (pcm.size / 2)
                                            if (!trackStarted && totalSamplesWritten >= (activeRate / 25)) {
                                                trackStarted = true
                                                playStartedAtMs = System.currentTimeMillis()
                                                runCatching { trk.play() }
                                            }
                                            _isAudioActuallyPlaying.value = true
                                            val guard = System.currentTimeMillis() + 360L
                                            echoGuardUntilMs = guard
                                            globalEchoGuardUntilMs.set(maxOf(globalEchoGuardUntilMs.get(), guard))
                                            firstChunkReady.complete(true)
                                        }
                                    }
                                }.getOrDefault(false)
                                firstChunkReady.complete(ok && totalSamplesWritten > 0L && myEpoch == speakEpoch.get())
                            } catch (ce: CancellationException) {
                                firstChunkReady.complete(false)
                                throw ce
                            } catch (_: Throwable) {
                                firstChunkReady.complete(false)
                            }
                        }

                        val gotFirstChunk = withTimeoutOrNull(3_800L) {
                            firstChunkReady.await()
                        } ?: false

                        if (myEpoch != speakEpoch.get()) {
                            streamJob.cancel()
                            val deadTrack = synchronized(trackLock) {
                                val t = activeTrack
                                activeTrack = null
                                t
                            }
                            deadTrack?.let { trk ->
                                runCatching {
                                    trk.pause()
                                    trk.flush()
                                    trk.release()
                                }
                                if (streamTrack === trk) streamTrack = null
                            }
                            delegatedOrFinished = true
                            return@launch
                        }

                        if (!gotFirstChunk) {
                            Log.w(TAG, "Primary voice stream unavailable; switching fast to Unlimited Neural synth")
                            runCatching { neuralStreamCanceller?.invoke() }
                            streamJob.cancel()
                            val deadTrack = synchronized(trackLock) {
                                val t = activeTrack
                                activeTrack = null
                                t
                            }
                            deadTrack?.let { trk ->
                                runCatching {
                                    trk.pause()
                                    trk.flush()
                                    trk.release()
                                }
                                if (streamTrack === trk) streamTrack = null
                            }
                        } else {
                            withTimeoutOrNull(26_000L) {
                                streamJob.join()
                            }
                            val playedTrack = synchronized(trackLock) {
                                val t = activeTrack
                                activeTrack = null
                                t
                            }
                            if (playedTrack != null) {
                                if (!trackStarted) {
                                    trackStarted = true
                                    playStartedAtMs = System.currentTimeMillis()
                                    runCatching { playedTrack.play() }
                                }
                                withContext(Dispatchers.IO) {
                                    runCatching {
                                        val startWait = System.currentTimeMillis()
                                        val safeRate = activeRate.coerceAtLeast(16000)
                                        val initialHead = playedTrack.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                                        val expectedTotalMs = (totalSamplesWritten * 1000L) / safeRate
                                        val remainingByHeadMs = ((totalSamplesWritten - initialHead).coerceAtLeast(0L) * 1000L) / safeRate
                                        val elapsedSincePlayMs = if (playStartedAtMs > 0L) (startWait - playStartedAtMs).coerceAtLeast(0L) else 0L
                                        val remainingByClockMs = (expectedTotalMs - elapsedSincePlayMs).coerceAtLeast(0L)
                                        val maxDrainWaitMs = (maxOf(remainingByHeadMs, remainingByClockMs) + 450L).coerceIn(300L, 22_000L)

                                        var lastHead = initialHead
                                        var lastHeadMovedAtMs = startWait
                                        while (myEpoch == speakEpoch.get()) {
                                            val head = playedTrack.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                                            val now = System.currentTimeMillis()
                                            if (head >= totalSamplesWritten) break
                                            if (head > lastHead) {
                                                lastHead = head
                                                lastHeadMovedAtMs = now
                                            } else if (now - lastHeadMovedAtMs >= 240L && now - startWait >= remainingByClockMs + 60L) {
                                                break
                                            }
                                            if (now - startWait >= maxDrainWaitMs) break
                                            val guard = now + 260L
                                            echoGuardUntilMs = guard
                                            globalEchoGuardUntilMs.set(maxOf(globalEchoGuardUntilMs.get(), guard))
                                            delay(25L)
                                        }
                                        delay(60L)
                                    }
                                }
                                runCatching {
                                    playedTrack.stop()
                                    playedTrack.release()
                                }
                                if (streamTrack === playedTrack) streamTrack = null
                                delegatedOrFinished = true
                                markSpeechFinished(380L, forEpoch = myEpoch)
                                return@launch
                            }
                        }
                    }

                    if (myEpoch != speakEpoch.get()) {
                        delegatedOrFinished = true
                        return@launch
                    }

                    // 2) Guaranteed Unlimited Neural synth (Gemini REST / Firebase / Cloud Neural)
                    if (synth != null) {
                        val audioBytes = withTimeoutOrNull(5_500L) {
                            withContext(Dispatchers.IO) {
                                runCatching { synth(cleanText, voiceId, preferredLanguage) }.getOrNull()
                            }
                        }
                        if (myEpoch != speakEpoch.get()) {
                            delegatedOrFinished = true
                            return@launch
                        }
                        if (audioBytes != null && audioBytes.size > 200) {
                            val ok = playAudioBytes(audioBytes, forEpoch = myEpoch)
                            if (ok) {
                                delegatedOrFinished = true
                                return@launch
                            }
                        }
                    }

                    if (myEpoch != speakEpoch.get()) {
                        delegatedOrFinished = true
                        return@launch
                    }

                    // 3) Instant offline-safe Google HD Female Voice fallback
                    delegatedOrFinished = true
                    speakViaSystemTts(cleanText, voiceId, preferredLanguage)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Log.e(TAG, "Neural TTS pipeline failed unexpectedly", t)
                    if (myEpoch == speakEpoch.get()) {
                        delegatedOrFinished = true
                        speakViaSystemTts(cleanText, voiceId, preferredLanguage)
                    }
                } finally {
                    if (!delegatedOrFinished && myEpoch == speakEpoch.get()) {
                        markSpeechFinished(200L, forEpoch = myEpoch)
                    }
                }
            }
            return
        }

        if (ttsEngineMode == TtsEngineMode.POCKET_TTS && PocketTtsNative.available) {
            try {
                PocketTtsNative.nativeLiveEngines()
            } catch (t: Throwable) {
                Log.w(TAG, "PocketTTS probe fallback", t)
            }
        }

        speakViaSystemTts(cleanText, voiceId, preferredLanguage)
    }

    private fun playAudioBytes(audioBytes: ByteArray, forEpoch: Long = -1L): Boolean {
        var player: MediaPlayer? = null
        var outFile: File? = null
        val isWav = audioBytes.size >= 4 &&
            audioBytes[0] == 'R'.code.toByte() &&
            audioBytes[1] == 'I'.code.toByte() &&
            audioBytes[2] == 'F'.code.toByte() &&
            audioBytes[3] == 'F'.code.toByte()
        val ext = if (isWav) "wav" else "mp3"
        return try {
            val dir = File(appContext.cacheDir, "tts_live").apply { mkdirs() }
            val createdFile = File(dir, "diya_reply_${System.currentTimeMillis()}.$ext")
            outFile = createdFile
            createdFile.writeBytes(audioBytes)
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                setDataSource(createdFile.absolutePath)
                setOnCompletionListener { mp ->
                    markSpeechFinished(380L, forEpoch = forEpoch)
                    runCatching { mp.release() }
                    if (speechPlayer === mp) speechPlayer = null
                    runCatching { createdFile.delete() }
                }
                setOnErrorListener { mp, _, _ ->
                    markSpeechFinished(260L, forEpoch = forEpoch)
                    runCatching { mp.release() }
                    if (speechPlayer === mp) speechPlayer = null
                    runCatching { createdFile.delete() }
                    true
                }
                prepare()
                start()
            }
            speechPlayer = player
            _isSpeaking.value = true
            _isAudioActuallyPlaying.value = true
            val durMs = runCatching { player.duration.toLong() }.getOrDefault(0L)
            val maxWaitMs = maxOf(durMs + 1_800L, 6_000L).coerceAtMost(28_000L)
            systemTtsWatchdogJob?.cancel()
            systemTtsWatchdogJob = hubScope.launch {
                val startMs = System.currentTimeMillis()
                delay(320L)
                while (forEpoch < 0L || forEpoch == speakEpoch.get()) {
                    if (speechPlayer !== player) break
                    val stillPlaying = runCatching { player.isPlaying }.getOrDefault(false)
                    if (!stillPlaying) {
                        Log.d(TAG, "MediaPlayer ended cleanly; clearing speaking state")
                        stopSpeechPlayerOnly()
                        markSpeechFinished(260L, forEpoch = forEpoch)
                        runCatching { createdFile.delete() }
                        break
                    }
                    if (System.currentTimeMillis() - startMs >= maxWaitMs) {
                        Log.w(TAG, "Audio MediaPlayer watchdog clearing stalled playback after ${maxWaitMs}ms")
                        stopSpeechPlayerOnly()
                        markSpeechFinished(180L, forEpoch = forEpoch)
                        runCatching { createdFile.delete() }
                        break
                    }
                    delay(250L)
                }
            }
            true
        } catch (e: Exception) {
            runCatching { player?.release() }
            runCatching { outFile?.delete() }
            Log.w(TAG, "playAudioBytes MediaPlayer failed, trying raw PCM fallback if WAV", e)
            if (isWav && playWavViaAudioTrackFallback(audioBytes, forEpoch = forEpoch)) {
                return true
            }
            markSpeechFinished(200L, forEpoch = forEpoch)
            false
        }
    }

    private fun playWavViaAudioTrackFallback(wavBytes: ByteArray, forEpoch: Long = -1L): Boolean {
        if (wavBytes.size <= 44) return false
        return runCatching {
            val wavRate = ((wavBytes[24].toInt() and 0xFF)) or
                ((wavBytes[25].toInt() and 0xFF) shl 8) or
                ((wavBytes[26].toInt() and 0xFF) shl 16) or
                ((wavBytes[27].toInt() and 0xFF) shl 24)
            val rate = if (wavRate in 8000..96000) wavRate else 24000
            val pcmLen = (wavBytes.size - 44) and 0x7FFFFFFE
            if (pcmLen <= 0) return@runCatching false
            val trk = createSpeechAudioTrack(rate)
            streamTrack = trk
            _isSpeaking.value = true
            _isAudioActuallyPlaying.value = true
            hubScope.launch(Dispatchers.IO) {
                try {
                    var offset = 44
                    while (offset < 44 + pcmLen && (forEpoch < 0L || forEpoch == speakEpoch.get())) {
                        val chunk = minOf(3840, 44 + pcmLen - offset)
                        trk.write(wavBytes, offset, chunk)
                        echoGuardUntilMs = System.currentTimeMillis() + 300L
                        offset += chunk
                    }
                    delay(120L)
                } finally {
                    runCatching {
                        trk.stop()
                        trk.release()
                    }
                    if (streamTrack === trk) streamTrack = null
                    markSpeechFinished(380L, forEpoch = forEpoch)
                }
            }
            true
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    private fun isNetworkAvailable(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val net = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(net) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            } else {
                cm.activeNetworkInfo?.isConnected == true
            }
        }.getOrDefault(false)
    }

    private fun selectBestVoice(targetLocale: Locale, voiceId: String, allowNetworkVoices: Boolean = true) {
        val engine = tts ?: return
        runCatching {
            val allVoices = engine.voices.orEmpty()
            val wantMale = voiceId.startsWith("venom", ignoreCase = true)
            val online = allowNetworkVoices && isNetworkAvailable()
            val matches = allVoices.filter { v ->
                v.locale.language.equals(targetLocale.language, ignoreCase = true) &&
                    !v.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) &&
                    (online || !v.isNetworkConnectionRequired)
            }
            val femaleTokens = listOf("female", "-f-", "ind-f", "hia", "hic", "hie", "hif", "hig", "cfn", "ena", "end", "eni", "sfg", "swara", "neerja", "hemkala", "tanishaa")
            val maleTokens = listOf("male", "-m-", "ind-m", "hid", "hib", "enc", "ene", "madhur", "prabhat")
            val best = matches
                .sortedWith(
                    compareByDescending<Voice> { it.locale.country.equals("IN", ignoreCase = true) }
                        .thenByDescending { n ->
                            val low = n.name.lowercase()
                            "espeak" !in low && "pico" !in low
                        }
                        .thenByDescending { v ->
                            val name = v.name.lowercase()
                            if (wantMale) maleTokens.any { it in name }
                            else femaleTokens.any { it in name } && maleTokens.none { it in name }
                        }
                        .thenByDescending {
                            val n = it.name.lowercase()
                            online && ("network" in n || "neural" in n || "wavenet" in n || "studio" in n || it.isNetworkConnectionRequired)
                        }
                        .thenByDescending { it.quality >= Voice.QUALITY_VERY_HIGH }
                        .thenByDescending { it.quality >= Voice.QUALITY_HIGH },
                )
                .firstOrNull()
            if (best != null) {
                engine.voice = best
            } else if (targetLocale.language.equals("ne", ignoreCase = true) || targetLocale.language.equals("mai", ignoreCase = true)) {
                val hindiFallback = allVoices
                    .filter { v ->
                        v.locale.language.equals("hi", ignoreCase = true) &&
                            !v.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) &&
                            (online || !v.isNetworkConnectionRequired)
                    }
                    .sortedByDescending { v ->
                        val name = v.name.lowercase()
                        if (wantMale) maleTokens.any { it in name }
                        else femaleTokens.any { it in name } && maleTokens.none { it in name }
                    }
                    .firstOrNull()
                if (hindiFallback != null) {
                    engine.voice = hindiFallback
                } else {
                    engine.language = Locale("hi", "IN")
                }
            } else {
                engine.language = targetLocale
            }
        }.onFailure {
            engine.language = targetLocale
        }
    }

    internal fun pickNaturalTargetLocale(cleanText: String, preferredLanguage: String): Locale {
        val hasJapanese = cleanText.any { it in '\u3040'..'\u30FF' || it in '\u4E00'..'\u9FFF' }
        if (hasJapanese || preferredLanguage.equals("Japanese", ignoreCase = true)) {
            return Locale.JAPAN
        }
        val hasBengali = cleanText.any { it in '\u0980'..'\u09FF' }
        if (hasBengali || preferredLanguage.equals("Bengali", ignoreCase = true)) {
            return Locale("bn", "IN")
        }
        val hasTamil = cleanText.any { it in '\u0B80'..'\u0BFF' }
        if (hasTamil || preferredLanguage.equals("Tamil", ignoreCase = true)) {
            return Locale("ta", "IN")
        }
        val hasTelugu = cleanText.any { it in '\u0C00'..'\u0C7F' }
        if (hasTelugu || preferredLanguage.equals("Telugu", ignoreCase = true)) {
            return Locale("te", "IN")
        }
        if (preferredLanguage.equals("Marathi", ignoreCase = true)) {
            return Locale("mr", "IN")
        }
        if (preferredLanguage.equals("Spanish", ignoreCase = true)) {
            return Locale("es", "ES")
        }
        if (preferredLanguage.equals("Nepali", ignoreCase = true)) {
            return Locale("ne", "NP")
        }
        val hasDevanagari = cleanText.any { it in '\u0900'..'\u097F' }
        if (preferredLanguage.equals("English", ignoreCase = true) && !hasDevanagari) {
            return Locale("en", "IN")
        }
        if (preferredLanguage.equals("Auto", ignoreCase = true) && !hasDevanagari) {
            val lower = cleanText.lowercase()
            val romanizedIndicHints = listOf(
                " hai", " nahi", " kya", " mein", " aap", " tum", " karo", " batao",
                " chalo", " theek", " acha", " hoon", " raha", " rahi", " bhai", " yaar",
                " dost", " abhi", " kaise", " kahan", " kaun", " kitna", " bhej", " khol",
                " bajao", " suno", " boliye", " dekho", " laga", " gaya", " gayi",
                " chhi", " achhi", " kiye", " karu", " chh", " kaha", " garna", " tapai",
            )
            val padded = " $lower "
            val hasRomanizedIndic = romanizedIndicHints.any { it in padded }
            if (!hasRomanizedIndic && cleanText.any { it in 'a'..'z' || it in 'A'..'Z' }) {
                return Locale("en", "IN")
            }
        }
        // Hindi, Hinglish, Maithili (Devanagari) use natural Indian Hindi voice
        return Locale("hi", "IN")
    }

    private fun speakViaSystemTts(
        cleanText: String,
        voiceId: String,
        preferredLanguage: String,
        allowNetworkVoices: Boolean = true,
    ) {
        if (!ttsReady) {
            pendingSpeech = Triple(cleanText, voiceId, preferredLanguage)
            _isSpeaking.value = false
            return
        }
        val voiceMeta = loadVoiceCatalog().firstOrNull { it.id == voiceId }
        val targetLocale = pickNaturalTargetLocale(cleanText, preferredLanguage)
        try {
            runCatching {
                val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
            }
            if (allowNetworkVoices) {
                lastSystemUtterance = Triple(cleanText, voiceId, preferredLanguage)
                retriedOfflineForLastUtterance = false
            }
            selectBestVoice(targetLocale, voiceId, allowNetworkVoices = allowNetworkVoices)
            val basePitch = voiceMeta?.pitchMultiplier ?: when {
                voiceId.startsWith("venom", true) -> 0.88f
                voiceId.startsWith("friday", true) -> 1.06f
                else -> 1.04f
            }
            val baseRate = voiceMeta?.rateMultiplier ?: when {
                voiceId.startsWith("venom", true) -> 0.98f
                voiceId.startsWith("friday", true) -> 1.05f
                else -> 1.02f
            }
            tts?.setPitch(basePitch)
            tts?.setSpeechRate(baseRate)
            _isSpeaking.value = true
            val uttId = "diya_${System.currentTimeMillis()}"
            lastSystemUtteranceId = uttId
            val ttsParams = Bundle().apply {
                putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
            }
            val maxWaitMs = maxOf(cleanText.length * 140L, 6_000L).coerceAtMost(24_000L)
            systemTtsWatchdogJob?.cancel()
            systemTtsWatchdogJob = hubScope.launch {
                delay(maxWaitMs)
                if (_isSpeaking.value) {
                    Log.w(TAG, "System TTS watchdog clearing stalled speaking state after ${maxWaitMs}ms")
                    markSpeechFinished(120L)
                }
            }
            val queued = tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, ttsParams, uttId)
            if (queued != TextToSpeech.SUCCESS) {
                markSpeechFinished(80L)
            }
        } catch (e: Exception) {
            Log.e(TAG, "TTS speak failed", e)
            markSpeechFinished(80L)
        }
    }

    suspend fun synthesizeVoiceNoteFile(
        text: String,
        voiceId: String,
        preferredLanguage: String,
    ): File? {
        if (text.isBlank()) return null
        val cleanText = text.replace(Regex("[*_`#]+"), " ").replace(Regex("\\s+"), " ").trim()
        if (cleanText.isEmpty()) return null

        val dir = File(appContext.cacheDir, "voice_notes").apply { mkdirs() }
        val outFile = File(dir, "diya_voicenote_${System.currentTimeMillis()}.wav")

        // Prefer dedicated extended-timeout Neural Voice synthesizer so long voice notes NEVER cut off!
        val synth = voiceNoteNeuralSynthesizer ?: neuralVoiceSynthesizer
        if (synth != null) {
            val audioBytes = withContext(Dispatchers.IO) {
                runCatching { synth(cleanText, voiceId, preferredLanguage) }.getOrNull()
            }
            if (audioBytes != null && audioBytes.size > 800) {
                val isWav = audioBytes.size >= 4 &&
                    audioBytes[0] == 'R'.code.toByte() &&
                    audioBytes[1] == 'I'.code.toByte() &&
                    audioBytes[2] == 'F'.code.toByte() &&
                    audioBytes[3] == 'F'.code.toByte()
                val noteFile = File(dir, "diya_voicenote_${System.currentTimeMillis()}.${if (isWav) "wav" else "mp3"}")
                withContext(Dispatchers.IO) { noteFile.writeBytes(audioBytes) }
                if (noteFile.exists() && noteFile.length() > 800L) return noteFile
            }
        }

        // Fallback to System TTS synthesis (wait up to 3.5s if still initializing)
        if (!ttsReady) {
            repeat(14) {
                if (ttsReady) return@repeat
                delay(250L)
            }
        }
        if (!ttsReady) return null

        val utteranceId = "vn_${System.currentTimeMillis()}"
        val deferred = CompletableDeferred<Boolean>()
        pendingSynthUtterances[utteranceId] = deferred

        val voiceMeta = loadVoiceCatalog().firstOrNull { it.id == voiceId }
        val targetLocale = when {
            preferredLanguage.equals("Hindi", ignoreCase = true) ||
                cleanText.any { it in '\u0900'..'\u097F' } -> Locale("hi", "IN")
            else -> Locale("en", "IN")
        }
        selectBestVoice(targetLocale, voiceId)
        tts?.setPitch(voiceMeta?.pitchMultiplier ?: 1.0f)
        tts?.setSpeechRate(voiceMeta?.rateMultiplier ?: 1.0f)

        val res = tts?.synthesizeToFile(cleanText, Bundle(), outFile, utteranceId) ?: TextToSpeech.ERROR
        if (res != TextToSpeech.SUCCESS) {
            pendingSynthUtterances.remove(utteranceId)
            return null
        }

        val ok = withTimeoutOrNull(25_000L) { deferred.await() } == true
        pendingSynthUtterances.remove(utteranceId)
        return if (ok && outFile.exists() && outFile.length() > 400L) outFile else null
    }

    fun stopSpeaking() {
        speakEpoch.incrementAndGet()
        speakJob?.cancel()
        systemTtsWatchdogJob?.cancel()
        pendingSpeech = null
        runCatching { neuralStreamCanceller?.invoke() }
        stopSpeechPlayerOnly()
        try {
            tts?.stop()
        } catch (_: Exception) {
        } finally {
            activeSpeakerRef.compareAndSet(this, null)
            echoGuardUntilMs = 0L
            _isAudioActuallyPlaying.value = false
            _isSpeaking.value = false
        }
    }

    fun runDiagnosticProbe(): String {
        val sb = StringBuilder()
        sb.appendLine("Device ABIs: ${getDeviceAbis()}")
        getNativeStatuses().forEach { st ->
            sb.appendLine("• ${st.title}: ${if (st.nativeLoaded) "NATIVE OK" else st.detail}")
        }
        if (Aec3Native.available) {
            val handle = Aec3Native.safeCreate(16000)
            if (handle != 0L) {
                val metrics = FloatArray(8)
                Aec3Native.nativeMetrics(handle, metrics)
                Aec3Native.nativeDestroy(handle)
                sb.appendLine("• AEC3 16kHz probe: OK")
            }
        }
        if (PocketTtsNative.available) {
            try {
                val rss = PocketTtsNative.nativeRssKb(true)
                val engines = PocketTtsNative.nativeLiveEngines()
                sb.appendLine("• PocketTTS probe: RSS=${rss}KB, engines=$engines")
            } catch (t: Throwable) {
                sb.appendLine("• PocketTTS probe: ${t.message}")
            }
        }
        sb.appendLine("• Bundled AI/Vad models: ${loadBundledModels().size} files")
        sb.appendLine("• Bundled voice samples: ${loadVoiceCatalog().size} voices")
        return sb.toString().trim()
    }

    fun computeSemanticScore(query: String, candidate: String): Double {
        val qTokens = query.lowercase().split(Regex("[^a-z0-9\\u0900-\\u097F]+")).filter { it.length >= 2 }.toSet()
        val cTokens = candidate.lowercase().split(Regex("[^a-z0-9\\u0900-\\u097F]+")).filter { it.length >= 2 }.toSet()
        if (qTokens.isEmpty() || cTokens.isEmpty()) return 0.0
        val overlap = qTokens.intersect(cTokens).size.toDouble()
        return overlap / kotlin.math.sqrt((qTokens.size * cTokens.size).toDouble())
    }

    fun release() {
        speakJob?.cancel()
        stopEntrySoundscape()
        stopIntroBed()
        stopVoiceSample()
        stopSpeaking()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }

    companion object {
        private const val TAG = "NativeEngineHub"

        private val activeSpeakerRef = AtomicReference<NativeEngineHub?>(null)
        private val globalExternalStopHook = AtomicReference<(() -> Unit)?>(null)
        private val globalEchoGuardUntilMs = AtomicLong(0L)
        private val globalDupLock = Any()
        @Volatile
        private var lastGlobalSpokenKey: String = ""
        @Volatile
        private var lastGlobalSpokenAtMs: Long = 0L

        fun setGlobalExternalStopHook(hook: (() -> Unit)?) {
            globalExternalStopHook.set(hook)
        }

        fun isAnyAudioPlaying(): Boolean =
            activeSpeakerRef.get()?.isAudioPlayingNow() == true

        fun isAnySpeakingOrEchoCooling(): Boolean =
            activeSpeakerRef.get()?._isSpeaking?.value == true ||
                System.currentTimeMillis() < globalEchoGuardUntilMs.get()

        fun stopAllOtherSpeakers(caller: NativeEngineHub?) {
            val prev = activeSpeakerRef.get()
            if (prev != null && prev !== caller) {
                runCatching { prev.stopSpeaking() }
            }
            runCatching { globalExternalStopHook.get()?.invoke() }
        }

        internal fun normalizeSpeechKey(text: String): String =
            text.lowercase().replace(Regex("[^a-z0-9\\u0900-\\u097F]+"), " ").trim().take(120)

        internal fun isRecentDuplicateUtterance(
            text: String,
            nowMs: Long = System.currentTimeMillis(),
            windowMs: Long = 2_800L,
        ): Boolean {
            val key = normalizeSpeechKey(text)
            if (key.length < 4) return false
            return synchronized(globalDupLock) {
                key == lastGlobalSpokenKey && (nowMs - lastGlobalSpokenAtMs) in 0L..windowMs
            }
        }

        internal fun recordGlobalSpokenUtterance(text: String, nowMs: Long = System.currentTimeMillis()) {
            val key = normalizeSpeechKey(text)
            if (key.isEmpty()) return
            synchronized(globalDupLock) {
                lastGlobalSpokenKey = key
                lastGlobalSpokenAtMs = nowMs
            }
        }

        internal fun resetDuplicateTrackerForTest() {
            synchronized(globalDupLock) {
                lastGlobalSpokenKey = ""
                lastGlobalSpokenAtMs = 0L
            }
            globalEchoGuardUntilMs.set(0L)
        }
    }
}

package com.example.ai

import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Unlimited, zero-quota cloud neural TTS synthesizer providing natural female human voices
 * (Swara / Neerja / Hemkala / Google WaveNet) across Hindi, Hinglish, Maithili, Nepali, English, etc.
 * Runs automatically whenever Gemini Live / REST preview TTS hits quota, times out, or has no key,
 * so Diya NEVER drops to a robotic offline voice while online.
 */
object UnlimitedNeuralTts {
    private const val TAG = "UnlimitedNeuralTts"
    private const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
    private const val CHROMIUM_VERSION = "130.0.2849.68"
    private const val SEC_MS_GEC_VERSION = "1-$CHROMIUM_VERSION"
    private const val WIN_EPOCH_OFFSET_SEC = 11_644_473_600L

    @Volatile
    private var edgeCooldownUntilMs: Long = 0L

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(1_800L, TimeUnit.MILLISECONDS)
        .readTimeout(3_200L, TimeUnit.MILLISECONDS)
        .writeTimeout(1_800L, TimeUnit.MILLISECONDS)
        .build()

    private val wsClient = OkHttpClient.Builder()
        .connectTimeout(1_600L, TimeUnit.MILLISECONDS)
        .readTimeout(0L, TimeUnit.MILLISECONDS)
        .build()

    suspend fun synthesizeUnlimitedNeuralMp3(
        text: String,
        voiceId: String,
        preferredLanguage: String,
    ): ByteArray? = withContext(Dispatchers.IO) {
        val clean = sanitizeForSpeech(text)
        if (clean.isEmpty()) return@withContext null

        val now = System.currentTimeMillis()
        if (now < edgeCooldownUntilMs) {
            return@withContext synthesizeGoogleTranslateNeuralMp3(clean, preferredLanguage)
        }

        // Hedged race: give Edge WS (ultra-crisp Swara/Neerja/Hemkala) 520ms head start,
        // then start Google Translate (~120ms) in parallel so cloud neural audio always succeeds fast.
        coroutineScope {
            val edgeJob = async(Dispatchers.IO) {
                runCatching { synthesizeEdgeNeuralMp3(clean, voiceId, preferredLanguage) }.getOrNull()
            }
            val earlyEdge = withTimeoutOrNull(520L) { edgeJob.await() }
            if (earlyEdge != null && earlyEdge.size > 400) {
                return@coroutineScope earlyEdge
            }

            currentCoroutineContext().ensureActive()
            val gtransJob = async(Dispatchers.IO) {
                runCatching { synthesizeGoogleTranslateNeuralMp3(clean, preferredLanguage) }.getOrNull()
            }
            val edgeLate = withTimeoutOrNull(430L) { edgeJob.await() }
            if (edgeLate != null && edgeLate.size > 400) {
                gtransJob.cancel()
                return@coroutineScope edgeLate
            }
            edgeJob.cancel()
            gtransJob.await()
        }
    }

    internal fun sanitizeForSpeech(text: String): String =
        text.replace(Regex("[*_`#~]+"), " ")
            .replace(Regex("https?://\\S+"), "link")
            .replace(Regex("\\s+"), " ")
            .trim()

    internal fun pickVoiceSpec(
        cleanText: String,
        voiceId: String,
        preferredLanguage: String,
    ): Pair<String, String> {
        val wantMale = voiceId.startsWith("venom", ignoreCase = true)
        val hasJapanese = cleanText.any { it in '\u3040'..'\u30FF' || it in '\u4E00'..'\u9FFF' }
        val hasBengali = cleanText.any { it in '\u0980'..'\u09FF' }
        val hasTamil = cleanText.any { it in '\u0B80'..'\u0BFF' }
        val hasTelugu = cleanText.any { it in '\u0C00'..'\u0C7F' }
        val hasDevanagari = cleanText.any { it in '\u0900'..'\u097F' }
        val lowerPref = preferredLanguage.trim().lowercase()

        return when {
            hasJapanese || lowerPref == "japanese" ->
                (if (wantMale) "ja-JP-KeitaNeural" else "ja-JP-NanamiNeural") to "ja"
            hasBengali || lowerPref == "bengali" ->
                (if (wantMale) "bn-IN-BashkarNeural" else "bn-IN-TanishaaNeural") to "bn"
            hasTamil || lowerPref == "tamil" ->
                (if (wantMale) "ta-IN-ValluvarNeural" else "ta-IN-PallaviNeural") to "ta"
            hasTelugu || lowerPref == "telugu" ->
                (if (wantMale) "te-IN-MohanNeural" else "te-IN-ShrutiNeural") to "te"
            lowerPref == "marathi" ->
                (if (wantMale) "mr-IN-ManoharNeural" else "mr-IN-AarohiNeural") to "mr"
            lowerPref == "spanish" ->
                (if (wantMale) "es-ES-AlvaroNeural" else "es-ES-ElviraNeural") to "es"
            lowerPref == "nepali" ->
                (if (wantMale) "ne-NP-SagarNeural" else "ne-NP-HemkalaNeural") to "ne"
            lowerPref == "auto" && hasDevanagari -> {
                val nepaliDeva = listOf(
                    "तपाईं", "कस्तो", "छैन", "छौ", "गर्नु", "गर्नुहोस्", "पठाउ", "पठाउनुहोस्",
                    "राम्रो", "मलाई", "तिमी", "लाई", "आउँदै", "हुन्छ", "गर्न", "भन्नुहोस्",
                    "नेपाली", "कहाँ", "किन", "गर", "उठाउ", "काट्नुहोस्", "अहिले",
                )
                if (nepaliDeva.any { it in cleanText }) {
                    (if (wantMale) "ne-NP-SagarNeural" else "ne-NP-HemkalaNeural") to "ne"
                } else {
                    (if (wantMale) "hi-IN-MadhurNeural" else "hi-IN-SwaraNeural") to "hi"
                }
            }
            lowerPref == "english" && !hasDevanagari ->
                (if (wantMale) "en-IN-PrabhatNeural" else "en-IN-NeerjaNeural") to "en-in"
            lowerPref == "auto" && !hasDevanagari -> {
                val lower = " ${cleanText.lowercase()} "
                val nepaliLatin = listOf(
                    " kasto", " tapai", " garnu", " garnuhos", " pathau", " chhaina", " chhau",
                    " ramro", " malai", " timi", " lai ", " hunchha", " gardai", " ahile",
                )
                if (nepaliLatin.any { it in lower }) {
                    (if (wantMale) "ne-NP-SagarNeural" else "ne-NP-HemkalaNeural") to "ne"
                } else {
                    val indicWords = listOf(
                        " hai", " nahi", " kya", " mein", " aap", " tum", " karo", " batao",
                        " chalo", " theek", " acha", " achha", " hoon", " raha", " rahi", " bhai",
                        " yaar", " dost", " abhi", " kaise", " kahan", " kaun", " kitna", " bhej",
                        " khol", " bajao", " suno", " boliye", " dekho", " laga", " gaya", " gayi",
                        " chhi", " achhi", " kathi", " ahank", " hamra", " kiye", " karu", " ho gaya", " bolo",
                        " kaam", " jao", " aaya", " bhejun", " zaroorat", " madad", " jaldi", " boss",
                    )
                    if (indicWords.any { it in lower }) {
                        (if (wantMale) "hi-IN-MadhurNeural" else "hi-IN-SwaraNeural") to "hi"
                    } else {
                        (if (wantMale) "en-IN-PrabhatNeural" else "en-IN-NeerjaNeural") to "en-in"
                    }
                }
            }
            else ->
                (if (wantMale) "hi-IN-MadhurNeural" else "hi-IN-SwaraNeural") to "hi"
        }
    }

    private suspend fun synthesizeEdgeNeuralMp3(
        cleanText: String,
        voiceId: String,
        preferredLanguage: String,
    ): ByteArray? {
        val (edgeVoice, _) = pickVoiceSpec(cleanText, voiceId, preferredLanguage)
        val reqId = UUID.randomUUID().toString().replace("-", "")
        val url = "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1" +
            "?TrustedClientToken=$TRUSTED_CLIENT_TOKEN" +
            "&Sec-MS-GEC=${generateSecMsGecToken()}" +
            "&Sec-MS-GEC-Version=$SEC_MS_GEC_VERSION" +
            "&ConnectionId=$reqId"

        val request = Request.Builder()
            .url(url)
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
            .header("Accept-Language", "en-US,en;q=0.9,hi;q=0.8")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$CHROMIUM_VERSION Safari/537.36 Edg/$CHROMIUM_VERSION",
            )
            .build()

        val doneDeferred = CompletableDeferred<Boolean>()
        val audioOut = ByteArrayOutputStream()
        val outLock = Any()

        val wsRef = wsClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val ts = edgeTimestampString()
                    val configMsg = "X-Timestamp:$ts\r\n" +
                        "Content-Type:application/json; charset=utf-8\r\n" +
                        "Path:speech.config\r\n\r\n" +
                        """{"context":{"synthesis":{"audio":{"metadataoptions":{"sentenceBoundaryEnabled":"false","wordBoundaryEnabled":"false"},"outputFormat":"audio-24khz-48kbitrate-mono-mp3"}}}}"""
                    webSocket.send(configMsg)

                    val (rateStr, pitchStr) = when {
                        voiceId.startsWith("friday", true) -> "+4%" to "+2Hz"
                        voiceId.startsWith("venom", true) -> "-2%" to "-6Hz"
                        else -> "+2%" to "+1Hz"
                    }
                    val localeTag = edgeVoice.split("-").take(2).joinToString("-")
                    val escapedText = escapeXml(cleanText.take(650))
                    val ssml = "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='$localeTag'>" +
                        "<voice name='$edgeVoice'>" +
                        "<prosody pitch='$pitchStr' rate='$rateStr' volume='+0%'>$escapedText</prosody>" +
                        "</voice></speak>"
                    val ssmlMsg = "X-RequestId:$reqId\r\n" +
                        "Content-Type:application/ssml+xml\r\n" +
                        "X-Timestamp:$ts\r\n" +
                        "Path:ssml\r\n\r\n" +
                        ssml
                    webSocket.send(ssmlMsg)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if ("Path:turn.end" in text) {
                        doneDeferred.complete(true)
                        runCatching { webSocket.close(1000, "Done") }
                    }
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    val raw = bytes.toByteArray()
                    if (raw.size <= 2) return
                    val headerLen = ((raw[0].toInt() and 0xFF) shl 8) or (raw[1].toInt() and 0xFF)
                    val payloadOffset = 2 + headerLen
                    if (payloadOffset < raw.size) {
                        synchronized(outLock) {
                            audioOut.write(raw, payloadOffset, raw.size - payloadOffset)
                        }
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    val code = response?.code ?: 0
                    if (code == 401 || code == 403) {
                        edgeCooldownUntilMs = System.currentTimeMillis() + 21_600_000L
                    }
                    Log.w(TAG, "Edge Neural WS failed (code=$code): ${t.message}")
                    doneDeferred.complete(false)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    doneDeferred.complete(synchronized(outLock) { audioOut.size() > 0 })
                }
            },
        )

        val finished = withTimeoutOrNull(950L) { doneDeferred.await() } ?: false
        runCatching { wsRef.close(1000, "Done") }
        val bytes = synchronized(outLock) { audioOut.toByteArray() }
        if (!finished || bytes.size < 400) {
            if (!finished) {
                edgeCooldownUntilMs = System.currentTimeMillis() + 60_000L
            }
            return null
        }
        return bytes
    }

    private suspend fun synthesizeGoogleTranslateNeuralMp3(
        cleanText: String,
        preferredLanguage: String,
    ): ByteArray? = withContext(Dispatchers.IO) {
        val chunks = splitIntoTtsChunks(cleanText, maxLen = 175).take(8)
        if (chunks.isEmpty()) return@withContext null

        val parts = coroutineScope {
            chunks.map { chunk ->
                async(Dispatchers.IO) {
                    currentCoroutineContext().ensureActive()
                    val (_, tl) = pickVoiceSpec(chunk, "maya_Sulafat", preferredLanguage)
                    val encoded = runCatching { URLEncoder.encode(chunk, "UTF-8") }.getOrNull() ?: return@async null
                    fetchGoogleTranslateChunk(encoded, tl)
                        ?: if (tl != "hi") fetchGoogleTranslateChunk(encoded, "hi") else null
                }
            }.awaitAll()
        }

        val out = ByteArrayOutputStream()
        var writtenCount = 0
        for (part in parts) {
            if (part == null) continue
            val frameOffset = if (writtenCount > 0) findMp3AudioStartAfterId3(part) else 0
            if (frameOffset < part.size) {
                out.write(part, frameOffset, part.size - frameOffset)
                writtenCount++
            }
        }
        out.toByteArray().takeIf { it.size > 400 }
    }

    private fun fetchGoogleTranslateChunk(encodedText: String, tl: String): ByteArray? {
        for (client in listOf("tw-ob", "gtx")) {
            val url = "https://translate.google.com/translate_tts?ie=UTF-8&client=$client&tl=$tl&q=$encodedText"
            val req = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36",
                )
                .header("Referer", "https://translate.google.com/")
                .get()
                .build()
            val candidate = runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val bytes = resp.body?.bytes() ?: return@use null
                    if (bytes.size > 200 && bytes[0] != '<'.code.toByte()) bytes else null
                }
            }.getOrNull()
            if (candidate != null) return candidate
        }
        return null
    }

    internal fun findMp3AudioStartAfterId3(bytes: ByteArray): Int {
        if (bytes.size >= 10 &&
            bytes[0] == 'I'.code.toByte() &&
            bytes[1] == 'D'.code.toByte() &&
            bytes[2] == '3'.code.toByte()
        ) {
            val tagSize = ((bytes[6].toInt() and 0x7F) shl 21) or
                ((bytes[7].toInt() and 0x7F) shl 14) or
                ((bytes[8].toInt() and 0x7F) shl 7) or
                (bytes[9].toInt() and 0x7F)
            val offset = 10 + tagSize
            if (offset in 10 until bytes.size) return offset
        }
        return 0
    }

    internal fun splitIntoTtsChunks(text: String, maxLen: Int = 175): List<String> {
        val trimmed = text.trim()
        if (trimmed.length <= maxLen) return listOf(trimmed)
        val result = mutableListOf<String>()
        var remaining = trimmed
        while (remaining.isNotEmpty()) {
            if (remaining.length <= maxLen) {
                result += remaining
                break
            }
            val slice = remaining.substring(0, maxLen)
            val breakIdx = listOf(
                slice.lastIndexOf('।'),
                slice.lastIndexOf('.'),
                slice.lastIndexOf('!'),
                slice.lastIndexOf('?'),
                slice.lastIndexOf(','),
                slice.lastIndexOf(' '),
            ).maxOrNull()?.takeIf { it >= maxLen / 3 } ?: maxLen
            val chunk = remaining.substring(0, if (breakIdx < maxLen) breakIdx + 1 else maxLen).trim()
            if (chunk.isNotEmpty()) result += chunk
            remaining = remaining.substring(if (breakIdx < maxLen) breakIdx + 1 else maxLen).trimStart()
        }
        return result
    }

    private fun generateSecMsGecToken(): String {
        val nowSec = System.currentTimeMillis() / 1000L
        var ticks = (nowSec + WIN_EPOCH_OFFSET_SEC) * 10_000_000L
        ticks -= ticks % (300L * 10_000_000L)
        val raw = "$ticks$TRUSTED_CLIENT_TOKEN"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.US_ASCII))
        return digest.joinToString("") { "%02X".format(it) }
    }

    private fun edgeTimestampString(): String {
        val sdf = SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT'Z '(Coordinated Universal Time)'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(java.util.Date())
    }

    private fun escapeXml(input: String): String =
        input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
}

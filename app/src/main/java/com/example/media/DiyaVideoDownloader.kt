package com.example.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.DownloadedMediaItem
import com.example.data.MediaPlatform
import com.example.data.VideoAnalysisResult
import com.example.data.VideoDownloadProgress
import com.example.data.VideoQualityOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.util.UUID
import java.util.concurrent.TimeUnit

object DiyaVideoDownloader {

    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val URL_REGEX = Regex("""https?://[^\s<>"'{}|\\^`]+""", RegexOption.IGNORE_CASE)
    private val DIRECT_MEDIA_EXTENSIONS = setOf("mp4", "webm", "mov", "m4v", "mkv", "3gp", "mp3", "m4a", "aac")

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(18, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Extracts the best candidate HTTP/HTTPS URL from arbitrary pasted/shared/clipboard text.
     */
    fun extractBestVideoUrl(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        val matches = URL_REGEX.findAll(rawText).map { cleanTrailingUrlPunctuation(it.value) }.toList()
        if (matches.isEmpty()) return null
        return matches.firstOrNull { isAutoDetectableMediaUrl(it) } ?: matches.firstOrNull()
    }

    /**
     * Returns true when a URL belongs to a known video/social platform or directly points to a media file.
     * Used for automatic clipboard & chat link detection without nagging on ordinary links.
     */
    fun isAutoDetectableMediaUrl(rawUrl: String?): Boolean {
        val url = cleanTrailingUrlPunctuation(rawUrl ?: return false)
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return false
        }
        val platform = classifyPlatform(url)
        return platform != MediaPlatform.WEB_VIDEO
    }

    fun classifyPlatform(rawUrl: String): MediaPlatform {
        val lower = rawUrl.lowercase()
        val host = runCatching { Uri.parse(lower).host.orEmpty() }.getOrDefault("")
        val path = runCatching { Uri.parse(lower).path.orEmpty() }.getOrDefault("")
        val ext = path.substringAfterLast('.', "").substringBefore('?')

        return when {
            host.contains("youtube.com") || host.contains("youtu.be") -> MediaPlatform.YOUTUBE
            host.contains("instagram.com") || host.contains("instagr.am") -> MediaPlatform.INSTAGRAM
            host.contains("facebook.com") || host.contains("fb.watch") || host.contains("fb.com") -> MediaPlatform.FACEBOOK
            host.contains("tiktok.com") -> MediaPlatform.TIKTOK
            host == "x.com" || host.endsWith(".x.com") || host.contains("twitter.com") -> MediaPlatform.X_TWITTER
            host.contains("reddit.com") || host.contains("redd.it") -> MediaPlatform.REDDIT
            host.contains("vimeo.com") -> MediaPlatform.VIMEO
            host.contains("pinterest.") || host == "pin.it" || host.endsWith(".pin.it") -> MediaPlatform.PINTEREST
            host.contains("threads.net") || host.contains("threads.com") -> MediaPlatform.THREADS
            ext in DIRECT_MEDIA_EXTENSIONS -> MediaPlatform.DIRECT_MEDIA
            else -> MediaPlatform.WEB_VIDEO
        }
    }

    fun normalizeUrl(rawInput: String): String {
        val trimmed = rawInput.trim()
        val extracted = extractBestVideoUrl(trimmed)
        if (!extracted.isNullOrBlank()) return extracted
        return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    fun extractYouTubeVideoId(url: String): String? {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        val host = uri.host?.lowercase().orEmpty()
        if (host.contains("youtu.be")) {
            return uri.pathSegments.firstOrNull()?.takeIf { it.length >= 6 }
        }
        val vParam = uri.getQueryParameter("v")
        if (!vParam.isNullOrBlank()) return vParam
        val segments = uri.pathSegments
        val markerIdx = segments.indexOfFirst { it in setOf("shorts", "embed", "live", "v") }
        if (markerIdx >= 0 && markerIdx + 1 < segments.size) {
            return segments[markerIdx + 1].takeIf { it.length >= 6 }
        }
        return null
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> "%.2f GB".format(gb)
            mb >= 1.0 -> "%.1f MB".format(mb)
            else -> "%.0f KB".format(kb.coerceAtLeast(1.0))
        }
    }

    fun sanitizeFileName(raw: String, maxLen: Int = 48): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9._ -]"), " ")
            .replace(Regex("\\s+"), "_")
            .trim('_')
            .ifBlank { "Diya_Video_${System.currentTimeMillis() / 1000}" }
        return cleaned.take(maxLen).trim('_').ifBlank { "Diya_Video" }
    }

    fun sortOptionsHighestFirst(options: List<VideoQualityOption>): List<VideoQualityOption> {
        val deduped = LinkedHashMap<String, VideoQualityOption>()
        options.sortedWith(
            compareBy<VideoQualityOption> { it.isAudioOnly }
                .thenByDescending { it.qualityScore }
                .thenByDescending { it.height }
                .thenByDescending { it.estimatedBytes },
        ).forEach { opt ->
            val key = if (opt.isAudioOnly) "AUDIO_${opt.mimeType}" else "${opt.shortTag}_${opt.height}_${opt.hasAudioTrack}"
            if (!deduped.containsKey(key)) {
                deduped[key] = opt
            }
        }
        val list = deduped.values.toList()
        val bestVideoIdx = list.indexOfFirst { !it.isAudioOnly }.let { if (it >= 0) it else 0 }
        return list.mapIndexed { idx, opt ->
            opt.copy(isHighestRecommended = idx == bestVideoIdx && !opt.isAudioOnly)
        }
    }

    suspend fun analyzeUrl(rawInput: String): VideoAnalysisResult = withContext(Dispatchers.IO) {
        val url = normalizeUrl(rawInput)
        val platform = classifyPlatform(url)

        // 1. Direct downloadable media check
        val directProbe = probeDirectMedia(url)
        if (directProbe != null) {
            return@withContext directProbe
        }

        // 2. Dispatch platform-specific extractors + universal fallback
        val result = when (platform) {
            MediaPlatform.YOUTUBE -> extractYouTube(url)
            MediaPlatform.INSTAGRAM -> extractInstagram(url)
            MediaPlatform.FACEBOOK -> extractFacebook(url)
            MediaPlatform.TIKTOK -> extractTikTok(url)
            MediaPlatform.X_TWITTER -> extractXTwitter(url)
            MediaPlatform.REDDIT -> extractReddit(url)
            MediaPlatform.VIMEO -> extractVimeo(url)
            else -> null
        }

        if (result != null && result.options.isNotEmpty()) {
            return@withContext result.copy(options = sortOptionsHighestFirst(result.options))
        }

        // 3. Cobalt multi-platform API fallback + generic HTML OpenGraph / video-tag extractor
        val cobaltResult = extractViaCobalt(url, platform)
        val htmlResult = extractGenericHtmlMedia(url, platform)

        val mergedTitle = cobaltResult?.title?.takeIf { it.isNotBlank() }
            ?: htmlResult?.title?.takeIf { it.isNotBlank() }
            ?: result?.title?.takeIf { it.isNotBlank() }
            ?: "${platform.displayName} Video"
        val mergedAuthor = result?.author?.ifBlank { htmlResult?.author.orEmpty() }
            ?: htmlResult?.author.orEmpty()
        val mergedThumb = result?.thumbnailUrl ?: htmlResult?.thumbnailUrl ?: cobaltResult?.thumbnailUrl

        val mergedOptions = buildList {
            result?.options?.let(::addAll)
            cobaltResult?.options?.let(::addAll)
            htmlResult?.options?.let(::addAll)
        }

        if (mergedOptions.isNotEmpty()) {
            return@withContext VideoAnalysisResult(
                originalUrl = rawInput,
                normalizedUrl = url,
                platform = platform,
                title = mergedTitle,
                author = mergedAuthor,
                durationSec = result?.durationSec ?: 0L,
                thumbnailUrl = mergedThumb,
                options = sortOptionsHighestFirst(mergedOptions),
                note = cobaltResult?.note ?: htmlResult?.note,
            )
        }

        throw IllegalStateException(
            "Could not extract a direct downloadable stream from ${platform.displayName}. " +
                "This post may be private, age-gated, DRM-protected, or require login in the browser.",
        )
    }

    private fun probeDirectMedia(url: String): VideoAnalysisResult? {
        val ext = runCatching { Uri.parse(url).path.orEmpty().substringAfterLast('.', "").lowercase() }.getOrDefault("")
        val req = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", DESKTOP_UA)
            .build()
        val resp = runCatching { client.newCall(req).execute() }.getOrNull()
        val contentType = resp?.header("Content-Type")?.lowercase().orEmpty()
        val contentLength = resp?.header("Content-Length")?.toLongOrNull() ?: -1L
        val finalUrl = resp?.request?.url?.toString() ?: url
        resp?.close()

        val isMedia = contentType.startsWith("video/") ||
            contentType.startsWith("audio/") ||
            ext in DIRECT_MEDIA_EXTENSIONS

        if (!isMedia) return null
        val isAudio = contentType.startsWith("audio/") || ext in setOf("mp3", "m4a", "aac")
        val mime = when {
            contentType.startsWith("video/") || contentType.startsWith("audio/") -> contentType.substringBefore(';').trim()
            isAudio -> if (ext == "mp3") "audio/mpeg" else "audio/mp4"
            else -> "video/mp4"
        }
        val title = runCatching {
            URLDecoder.decode(Uri.parse(finalUrl).lastPathSegment ?: "Diya_Video", "UTF-8")
                .substringBeforeLast('.')
        }.getOrDefault("Direct Media")

        return VideoAnalysisResult(
            originalUrl = url,
            normalizedUrl = finalUrl,
            platform = MediaPlatform.DIRECT_MEDIA,
            title = title.ifBlank { "Direct Video" },
            options = listOf(
                VideoQualityOption(
                    id = "direct_source",
                    label = if (isAudio) "Original Audio (${ext.uppercase().ifBlank { "AUDIO" }})" else "Original Source Quality",
                    shortTag = if (isAudio) ext.uppercase().ifBlank { "AUDIO" } else "MAX",
                    qualityScore = if (isAudio) 500 else 3000,
                    mimeType = mime,
                    downloadUrl = finalUrl,
                    estimatedBytes = contentLength,
                    isAudioOnly = isAudio,
                    isHighestRecommended = !isAudio,
                    hasAudioTrack = true,
                ),
            ),
        )
    }

    private fun extractYouTube(url: String): VideoAnalysisResult? {
        val videoId = extractYouTubeVideoId(url) ?: return null
        var title = "YouTube Video"
        var author = ""
        var durationSec = 0L
        var thumb: String? = "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg"

        // Fetch metadata via YouTube oEmbed (fast & reliable)
        runCatching {
            val encoded = URLEncoder.encode("https://www.youtube.com/watch?v=$videoId", "UTF-8")
            val oReq = Request.Builder()
                .url("https://www.youtube.com/oembed?url=$encoded&format=json")
                .header("User-Agent", DESKTOP_UA)
                .build()
            client.newCall(oReq).execute().use { r ->
                if (r.isSuccessful) {
                    val obj = JSONObject(r.body?.string().orEmpty())
                    title = obj.optString("title", title).ifBlank { title }
                    author = obj.optString("author_name", "")
                    val tUrl = obj.optString("thumbnail_url")
                    if (tUrl.isNotBlank()) thumb = tUrl
                }
            }
        }

        val options = mutableListOf<VideoQualityOption>()

        // Strategy 1: Cobalt API (produces ready muxed highest-res MP4s when reachable)
        extractViaCobalt(url, MediaPlatform.YOUTUBE)?.let { cobalt ->
            options.addAll(cobalt.options)
        }

        // Strategy 2: YouTube InnerTube player endpoints (ANDROID_VR, IOS, ANDROID)
        val innerTubeClients = listOf(
            Triple("ANDROID_VR", "1.60.19", "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; Quest 3 Build/SQ3A.220605.009.A1) gzip"),
            Triple("IOS", "20.10.4", "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_1 like Mac OS X;)"),
            Triple("ANDROID", "20.10.38", "com.google.android.youtube/20.10.38 (Linux; U; Android 15) gzip"),
        )

        var bestAudioUrl: String? = null
        var bestAudioSize = -1L

        for ((clientName, clientVersion, ua) in innerTubeClients) {
            if (options.count { !it.isAudioOnly && it.qualityScore >= 1080 } >= 2) break
            val payload = JSONObject().apply {
                put("videoId", videoId)
                put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject().apply {
                            put("clientName", clientName)
                            put("clientVersion", clientVersion)
                            put("hl", "en")
                            put("gl", "US")
                        },
                    ),
                )
            }
            val req = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("User-Agent", ua)
                .header("Content-Type", "application/json")
                .header("Origin", "https://www.youtube.com")
                .build()

            runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val bodyStr = resp.body?.string().orEmpty()
                    if (bodyStr.isBlank()) return@use
                    val root = JSONObject(bodyStr)
                    val vd = root.optJSONObject("videoDetails")
                    if (vd != null) {
                        vd.optString("title").takeIf { it.isNotBlank() }?.let { title = it }
                        vd.optString("author").takeIf { it.isNotBlank() }?.let { author = it }
                        durationSec = vd.optString("lengthSeconds").toLongOrNull() ?: durationSec
                    }
                    val sd = root.optJSONObject("streamingData") ?: return@use
                    val adaptive = sd.optJSONArray("adaptiveFormats") ?: JSONArray()
                    val muxed = sd.optJSONArray("formats") ?: JSONArray()

                    // Find best M4A audio track first so adaptive HD MP4s get paired cleanly via MediaMuxer
                    for (i in 0 until adaptive.length()) {
                        val f = adaptive.optJSONObject(i) ?: continue
                        val mime = f.optString("mimeType").lowercase()
                        val direct = f.optString("url")
                        if (direct.isNotBlank() && mime.startsWith("audio/mp4")) {
                            bestAudioUrl = direct
                            bestAudioSize = f.optString("contentLength").toLongOrNull() ?: -1L
                            val kbps = (f.optInt("bitrate", 128000) / 1000).coerceAtLeast(64)
                            options.add(
                                VideoQualityOption(
                                    id = "yt_audio_m4a_$kbps",
                                    label = "Audio Only (${kbps}kbps M4A)",
                                    shortTag = "M4A",
                                    qualityScore = 400 + kbps,
                                    mimeType = "audio/mp4",
                                    downloadUrl = direct,
                                    estimatedBytes = bestAudioSize,
                                    userAgent = ua,
                                    isAudioOnly = true,
                                    hasAudioTrack = true,
                                ),
                            )
                            break
                        }
                    }

                    // Muxed formats (already contain video + audio)
                    for (i in 0 until muxed.length()) {
                        val f = muxed.optJSONObject(i) ?: continue
                        val direct = f.optString("url")
                        if (direct.isBlank()) continue
                        val height = f.optInt("height", 0)
                        val width = f.optInt("width", 0)
                        val fps = f.optInt("fps", 30)
                        val size = f.optString("contentLength").toLongOrNull() ?: -1L
                        val mime = f.optString("mimeType").substringBefore(';').ifBlank { "video/mp4" }
                        if (height > 0) {
                            options.add(
                                VideoQualityOption(
                                    id = "yt_mux_${height}_${fps}",
                                    label = "${resolutionBadge(height)} MP4",
                                    shortTag = "${height}p",
                                    width = width,
                                    height = height,
                                    fps = fps,
                                    qualityScore = height * 10 + fps,
                                    mimeType = mime,
                                    downloadUrl = direct,
                                    estimatedBytes = size,
                                    userAgent = ua,
                                    hasAudioTrack = true,
                                ),
                            )
                        }
                    }

                    // Adaptive MP4 video formats (1080p / 1440p / 2160p / 720p) paired with M4A audio
                    for (i in 0 until adaptive.length()) {
                        val f = adaptive.optJSONObject(i) ?: continue
                        val direct = f.optString("url")
                        val mime = f.optString("mimeType").lowercase()
                        if (direct.isBlank() || !mime.startsWith("video/mp4")) continue
                        val height = f.optInt("height", 0)
                        val width = f.optInt("width", 0)
                        val fps = f.optInt("fps", 30)
                        val rawSize = f.optString("contentLength").toLongOrNull() ?: -1L
                        val estTotal = if (rawSize > 0 && bestAudioSize > 0) rawSize + bestAudioSize else rawSize
                        if (height >= 360) {
                            options.add(
                                VideoQualityOption(
                                    id = "yt_adp_${height}_${fps}",
                                    label = "${resolutionBadge(height)}${if (fps >= 50) " ${fps}fps" else ""} HD MP4",
                                    shortTag = "${height}p",
                                    width = width,
                                    height = height,
                                    fps = fps,
                                    qualityScore = height * 10 + fps + (if (bestAudioUrl != null) 5 else 0),
                                    mimeType = "video/mp4",
                                    downloadUrl = direct,
                                    audioMuxUrl = bestAudioUrl,
                                    estimatedBytes = estTotal,
                                    userAgent = ua,
                                    hasAudioTrack = bestAudioUrl != null,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // Strategy 3: Watch HTML ytInitialPlayerResponse fallback if InnerTube gave nothing
        if (options.isEmpty()) {
            runCatching {
                val htmlReq = Request.Builder()
                    .url("https://www.youtube.com/watch?v=$videoId")
                    .header("User-Agent", DESKTOP_UA)
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()
                client.newCall(htmlReq).execute().use { resp ->
                    val html = resp.body?.string().orEmpty()
                    val jsonMatch = Regex("""var\s+ytInitialPlayerResponse\s*=\s*(\{.*?\});""", RegexOption.DOT_MATCHES_ALL)
                        .find(html)?.groupValues?.getOrNull(1)
                    if (!jsonMatch.isNullOrBlank()) {
                        val root = JSONObject(jsonMatch)
                        val sd = root.optJSONObject("streamingData")
                        val muxed = sd?.optJSONArray("formats") ?: JSONArray()
                        for (i in 0 until muxed.length()) {
                            val f = muxed.optJSONObject(i) ?: continue
                            val direct = f.optString("url")
                            if (direct.isBlank()) continue
                            val h = f.optInt("height", 360)
                            options.add(
                                VideoQualityOption(
                                    id = "yt_html_$h",
                                    label = "${resolutionBadge(h)} MP4",
                                    shortTag = "${h}p",
                                    width = f.optInt("width", 0),
                                    height = h,
                                    qualityScore = h * 10,
                                    mimeType = "video/mp4",
                                    downloadUrl = direct,
                                    hasAudioTrack = true,
                                ),
                            )
                        }
                    }
                }
            }
        }

        return if (options.isNotEmpty()) {
            VideoAnalysisResult(
                originalUrl = url,
                normalizedUrl = "https://www.youtube.com/watch?v=$videoId",
                platform = MediaPlatform.YOUTUBE,
                title = title,
                author = author,
                durationSec = durationSec,
                thumbnailUrl = thumb,
                options = options,
            )
        } else {
            null
        }
    }

    private fun extractInstagram(url: String): VideoAnalysisResult? {
        val options = mutableListOf<VideoQualityOption>()
        var title = "Instagram Reel / Video"
        var author = ""
        var thumb: String? = null

        extractViaCobalt(url, MediaPlatform.INSTAGRAM)?.let { c ->
            if (c.title.isNotBlank()) title = c.title
            thumb = c.thumbnailUrl ?: thumb
            options.addAll(c.options)
        }

        // Try direct page & embed captioned page
        val cleanBase = url.substringBefore('?').trimEnd('/')
        val candidatePages = listOf(
            url,
            "$cleanBase/embed/captioned/",
            "$cleanBase/?__a=1&__d=dis",
        )
        for (pageUrl in candidatePages) {
            runCatching {
                val req = Request.Builder()
                    .url(pageUrl)
                    .header("User-Agent", MOBILE_UA)
                    .header("Accept", "text/html,application/json;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) return@use

                    val ogTitle = extractMetaContent(body, "og:title")
                    if (!ogTitle.isNullOrBlank() && title == "Instagram Reel / Video") {
                        title = ogTitle.substringBefore(" on Instagram").ifBlank { ogTitle }
                    }
                    extractMetaContent(body, "og:image")?.let { if (thumb == null) thumb = it }

                    // Parse video_versions arrays from embedded JSON
                    val verRegex = Regex(""""url"\s*:\s*"(https?:[^"]+?\.mp4[^"]*)"[^}]*?"width"\s*:\s*(\d+)[^}]*?"height"\s*:\s*(\d+)""")
                    verRegex.findAll(body).forEachIndexed { idx, m ->
                        val vUrl = unescapeJsonString(m.groupValues[1])
                        val w = m.groupValues[2].toIntOrNull() ?: 0
                        val h = m.groupValues[3].toIntOrNull() ?: 0
                        if (vUrl.startsWith("http")) {
                            val heightScore = maxOf(h, if (w >= 1080) 1080 else w)
                            options.add(
                                VideoQualityOption(
                                    id = "ig_ver_${heightScore}_$idx",
                                    label = if (heightScore > 0) "${resolutionBadge(heightScore)} (${w}x${h})" else "HD Instagram MP4",
                                    shortTag = if (heightScore > 0) "${heightScore}p" else "HD",
                                    width = w,
                                    height = h,
                                    qualityScore = (heightScore.takeIf { it > 0 } ?: 720) * 10,
                                    mimeType = "video/mp4",
                                    downloadUrl = vUrl,
                                    referer = "https://www.instagram.com/",
                                    hasAudioTrack = true,
                                ),
                            )
                        }
                    }

                    // Fallback single video_url / og:video
                    val singleVideo = extractMetaContent(body, "og:video:secure_url")
                        ?: extractMetaContent(body, "og:video")
                        ?: Regex(""""video_url"\s*:\s*"(https?:[^"]+)"""").find(body)?.groupValues?.getOrNull(1)?.let(::unescapeJsonString)
                    if (!singleVideo.isNullOrBlank()) {
                        options.add(
                            VideoQualityOption(
                                id = "ig_direct_${options.size}",
                                label = "Original Quality MP4",
                                shortTag = "HD",
                                height = 1080,
                                qualityScore = 10800,
                                mimeType = "video/mp4",
                                downloadUrl = singleVideo,
                                referer = "https://www.instagram.com/",
                                hasAudioTrack = true,
                            ),
                        )
                    }
                }
            }
        }

        return if (options.isNotEmpty()) {
            VideoAnalysisResult(
                originalUrl = url,
                normalizedUrl = url,
                platform = MediaPlatform.INSTAGRAM,
                title = title,
                author = author,
                thumbnailUrl = thumb,
                options = options,
            )
        } else {
            null
        }
    }

    private fun extractFacebook(url: String): VideoAnalysisResult? {
        val options = mutableListOf<VideoQualityOption>()
        var title = "Facebook Video"
        var thumb: String? = null

        extractViaCobalt(url, MediaPlatform.FACEBOOK)?.let { c ->
            if (c.title.isNotBlank()) title = c.title
            thumb = c.thumbnailUrl ?: thumb
            options.addAll(c.options)
        }

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Sec-Fetch-Site", "none")
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@use

                extractMetaContent(body, "og:title")?.let { if (it.isNotBlank()) title = it }
                extractMetaContent(body, "og:image")?.let { if (thumb == null) thumb = it }

                val hdKeys = listOf(
                    "playable_url_quality_hd",
                    "browser_native_hd_url",
                    "hd_src_no_ratelimit",
                    "hd_src",
                )
                val sdKeys = listOf(
                    "playable_url",
                    "browser_native_sd_url",
                    "sd_src_no_ratelimit",
                    "sd_src",
                )

                hdKeys.forEachIndexed { idx, key ->
                    val match = Regex(""""$key"\s*:\s*"(https?:[^"]+)"""").find(body)?.groupValues?.getOrNull(1)
                    if (!match.isNullOrBlank()) {
                        options.add(
                            VideoQualityOption(
                                id = "fb_hd_$idx",
                                label = "1080p / HD Quality MP4",
                                shortTag = "HD",
                                height = 1080,
                                qualityScore = 10800,
                                mimeType = "video/mp4",
                                downloadUrl = unescapeJsonString(match),
                                referer = "https://www.facebook.com/",
                                hasAudioTrack = true,
                            ),
                        )
                    }
                }
                sdKeys.forEachIndexed { idx, key ->
                    val match = Regex(""""$key"\s*:\s*"(https?:[^"]+)"""").find(body)?.groupValues?.getOrNull(1)
                    if (!match.isNullOrBlank()) {
                        options.add(
                            VideoQualityOption(
                                id = "fb_sd_$idx",
                                label = "480p Standard MP4",
                                shortTag = "480p",
                                height = 480,
                                qualityScore = 4800,
                                mimeType = "video/mp4",
                                downloadUrl = unescapeJsonString(match),
                                referer = "https://www.facebook.com/",
                                hasAudioTrack = true,
                            ),
                        )
                    }
                }
                val ogVid = extractMetaContent(body, "og:video:secure_url") ?: extractMetaContent(body, "og:video")
                if (!ogVid.isNullOrBlank()) {
                    options.add(
                        VideoQualityOption(
                            id = "fb_og",
                            label = "HD Facebook Video MP4",
                            shortTag = "HD",
                            height = 720,
                            qualityScore = 7200,
                            mimeType = "video/mp4",
                            downloadUrl = ogVid,
                            referer = "https://www.facebook.com/",
                            hasAudioTrack = true,
                        ),
                    )
                }
            }
        }

        return if (options.isNotEmpty()) {
            VideoAnalysisResult(
                originalUrl = url,
                normalizedUrl = url,
                platform = MediaPlatform.FACEBOOK,
                title = title,
                thumbnailUrl = thumb,
                options = options,
            )
        } else {
            null
        }
    }

    private fun extractTikTok(url: String): VideoAnalysisResult? {
        val options = mutableListOf<VideoQualityOption>()
        var title = "TikTok Video"
        var author = ""
        var durationSec = 0L
        var thumb: String? = null

        runCatching {
            val encoded = URLEncoder.encode(url, "UTF-8")
            val req = Request.Builder()
                .url("https://www.tikwm.com/api/?url=$encoded&hd=1")
                .header("User-Agent", DESKTOP_UA)
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val root = JSONObject(resp.body?.string().orEmpty())
                    val data = root.optJSONObject("data")
                    if (data != null) {
                        data.optString("title").takeIf { it.isNotBlank() }?.let { title = it }
                        data.optJSONObject("author")?.optString("nickname")?.takeIf { it.isNotBlank() }?.let { author = it }
                        durationSec = data.optLong("duration", 0L)
                        data.optString("cover").takeIf { it.isNotBlank() }?.let { thumb = it }

                        data.optString("hdplay").takeIf { it.startsWith("http") }?.let { hd ->
                            options.add(
                                VideoQualityOption(
                                    id = "tt_hd",
                                    label = "1080p HD (No Watermark)",
                                    shortTag = "1080p",
                                    height = 1080,
                                    qualityScore = 10800,
                                    mimeType = "video/mp4",
                                    downloadUrl = hd,
                                    estimatedBytes = data.optLong("hd_size", -1L),
                                    hasAudioTrack = true,
                                ),
                            )
                        }
                        data.optString("play").takeIf { it.startsWith("http") }?.let { sd ->
                            options.add(
                                VideoQualityOption(
                                    id = "tt_sd",
                                    label = "720p Standard (No Watermark)",
                                    shortTag = "720p",
                                    height = 720,
                                    qualityScore = 7200,
                                    mimeType = "video/mp4",
                                    downloadUrl = sd,
                                    estimatedBytes = data.optLong("size", -1L),
                                    hasAudioTrack = true,
                                ),
                            )
                        }
                        data.optString("music").takeIf { it.startsWith("http") }?.let { mp3 ->
                            options.add(
                                VideoQualityOption(
                                    id = "tt_audio",
                                    label = "Audio Only (MP3)",
                                    shortTag = "MP3",
                                    qualityScore = 320,
                                    mimeType = "audio/mpeg",
                                    downloadUrl = mp3,
                                    isAudioOnly = true,
                                    hasAudioTrack = true,
                                ),
                            )
                        }
                    }
                }
            }
        }

        if (options.isEmpty()) {
            extractViaCobalt(url, MediaPlatform.TIKTOK)?.let { c ->
                options.addAll(c.options)
                thumb = c.thumbnailUrl ?: thumb
                if (c.title.isNotBlank()) title = c.title
            }
        }

        return if (options.isNotEmpty()) {
            VideoAnalysisResult(
                originalUrl = url,
                normalizedUrl = url,
                platform = MediaPlatform.TIKTOK,
                title = title,
                author = author,
                durationSec = durationSec,
                thumbnailUrl = thumb,
                options = options,
            )
        } else {
            null
        }
    }

    private fun extractXTwitter(url: String): VideoAnalysisResult? {
        val options = mutableListOf<VideoQualityOption>()
        var title = "X / Twitter Video"
        var author = ""
        var thumb: String? = null

        val pathPart = runCatching { Uri.parse(url).path.orEmpty() }.getOrDefault("")
        if (pathPart.contains("/status/")) {
            val apiEndpoints = listOf(
                "https://api.vxtwitter.com$pathPart",
                "https://api.fxtwitter.com$pathPart",
            )
            for (endpoint in apiEndpoints) {
                if (options.isNotEmpty()) break
                runCatching {
                    val req = Request.Builder().url(endpoint).header("User-Agent", DESKTOP_UA).build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use
                        val root = JSONObject(resp.body?.string().orEmpty())
                        val text = root.optString("text").ifBlank {
                            root.optJSONObject("tweet")?.optString("text").orEmpty()
                        }
                        if (text.isNotBlank()) title = text.take(80)
                        author = root.optString("user_name").ifBlank {
                            root.optJSONObject("tweet")?.optJSONObject("author")?.optString("name").orEmpty()
                        }

                        // vxtwitter format
                        val mediaExt = root.optJSONArray("media_extended")
                        if (mediaExt != null) {
                            for (i in 0 until mediaExt.length()) {
                                val m = mediaExt.optJSONObject(i) ?: continue
                                val mUrl = m.optString("url")
                                val type = m.optString("type")
                                if (type == "video" && mUrl.startsWith("http")) {
                                    thumb = thumb ?: m.optString("thumbnail_url").takeIf { it.isNotBlank() }
                                    val sizeObj = m.optJSONObject("size")
                                    val h = sizeObj?.optInt("height", 720) ?: 720
                                    val w = sizeObj?.optInt("width", 1280) ?: 1280
                                    options.add(
                                        VideoQualityOption(
                                            id = "x_vx_$i",
                                            label = "${resolutionBadge(h)} MP4",
                                            shortTag = "${h}p",
                                            width = w,
                                            height = h,
                                            qualityScore = h * 10,
                                            mimeType = "video/mp4",
                                            downloadUrl = mUrl,
                                            hasAudioTrack = true,
                                        ),
                                    )
                                }
                            }
                        }

                        // fxtwitter multiple resolution variants
                        val fxVideos = root.optJSONObject("tweet")
                            ?.optJSONObject("media")
                            ?.optJSONArray("videos")
                        if (fxVideos != null) {
                            for (i in 0 until fxVideos.length()) {
                                val v = fxVideos.optJSONObject(i) ?: continue
                                thumb = thumb ?: v.optString("thumbnail_url").takeIf { it.isNotBlank() }
                                val variants = v.optJSONArray("variants")
                                if (variants != null) {
                                    for (j in 0 until variants.length()) {
                                        val vr = variants.optJSONObject(j) ?: continue
                                        val vUrl = vr.optString("url")
                                        val contentType = vr.optString("content_type")
                                        if (contentType.contains("mp4", true) && vUrl.startsWith("http")) {
                                            val dimMatch = Regex("""/(\d+)x(\d+)/""").find(vUrl)
                                            val w = dimMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                                            val h = dimMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 720
                                            val br = vr.optInt("bitrate", 0)
                                            options.add(
                                                VideoQualityOption(
                                                    id = "x_fx_${i}_$j",
                                                    label = "${resolutionBadge(h)} (${w}x${h})",
                                                    shortTag = "${h}p",
                                                    width = w,
                                                    height = h,
                                                    qualityScore = h * 10 + (br / 10000),
                                                    mimeType = "video/mp4",
                                                    downloadUrl = vUrl,
                                                    hasAudioTrack = true,
                                                ),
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

        if (options.isEmpty()) {
            extractViaCobalt(url, MediaPlatform.X_TWITTER)?.let { c ->
                options.addAll(c.options)
            }
        }

        return if (options.isNotEmpty()) {
            VideoAnalysisResult(
                originalUrl = url,
                normalizedUrl = url,
                platform = MediaPlatform.X_TWITTER,
                title = title,
                author = author,
                thumbnailUrl = thumb,
                options = options,
            )
        } else {
            null
        }
    }

    private fun extractReddit(url: String): VideoAnalysisResult? {
        val options = mutableListOf<VideoQualityOption>()
        var title = "Reddit Video"
        var author = ""
        var thumb: String? = null

        runCatching {
            val headReq = Request.Builder().url(url).header("User-Agent", DESKTOP_UA).build()
            val resolvedUrl = client.newCall(headReq).execute().use { it.request.url.toString() }
            val jsonUrl = resolvedUrl.substringBefore('?').trimEnd('/') + ".json"
            val req = Request.Builder().url(jsonUrl).header("User-Agent", DESKTOP_UA).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val arr = JSONArray(resp.body?.string().orEmpty())
                val postData = arr.optJSONObject(0)
                    ?.optJSONObject("data")
                    ?.optJSONArray("children")
                    ?.optJSONObject(0)
                    ?.optJSONObject("data") ?: return@use

                title = postData.optString("title", title).ifBlank { title }
                author = postData.optString("author", "")
                thumb = postData.optString("thumbnail").takeIf { it.startsWith("http") }

                val rv = postData.optJSONObject("secure_media")?.optJSONObject("reddit_video")
                    ?: postData.optJSONObject("media")?.optJSONObject("reddit_video")
                if (rv != null) {
                    val fallback = rv.optString("fallback_url").substringBefore('?')
                    val baseDir = fallback.substringBeforeLast('/')
                    val audioUrl = "$baseDir/DASH_AUDIO_128.mp4".let { candidate ->
                        if (headExists(candidate)) candidate else "$baseDir/DASH_audio.mp4".takeIf(::headExists)
                    }
                    val maxH = rv.optInt("height", 720)
                    listOf(1080, 720, 480, 360).filter { it <= maxOf(maxH, 720) }.forEach { h ->
                        val cand = if (h == maxH && fallback.contains("DASH_")) fallback else "$baseDir/DASH_$h.mp4"
                        val size = headContentLength(cand)
                        if (size > 0 || h == maxH) {
                            options.add(
                                VideoQualityOption(
                                    id = "rd_$h",
                                    label = "${resolutionBadge(h)} MP4",
                                    shortTag = "${h}p",
                                    height = h,
                                    qualityScore = h * 10,
                                    mimeType = "video/mp4",
                                    downloadUrl = cand,
                                    audioMuxUrl = audioUrl,
                                    estimatedBytes = size,
                                    hasAudioTrack = audioUrl != null,
                                ),
                            )
                        }
                    }
                }
            }
        }

        return if (options.isNotEmpty()) {
            VideoAnalysisResult(
                originalUrl = url,
                normalizedUrl = url,
                platform = MediaPlatform.REDDIT,
                title = title,
                author = author,
                thumbnailUrl = thumb,
                options = options,
            )
        } else {
            null
        }
    }

    private fun extractVimeo(url: String): VideoAnalysisResult? {
        val vidId = Regex("""vimeo\.com/(?:video/)?(\d+)""").find(url)?.groupValues?.getOrNull(1)
            ?: return null
        val options = mutableListOf<VideoQualityOption>()
        var title = "Vimeo Video"
        var thumb: String? = null
        var author = ""

        runCatching {
            val req = Request.Builder()
                .url("https://player.vimeo.com/video/$vidId/config")
                .header("User-Agent", DESKTOP_UA)
                .header("Referer", "https://vimeo.com/")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val root = JSONObject(resp.body?.string().orEmpty())
                val videoObj = root.optJSONObject("video")
                if (videoObj != null) {
                    title = videoObj.optString("title", title).ifBlank { title }
                    author = videoObj.optJSONObject("owner")?.optString("name").orEmpty()
                    thumb = videoObj.optJSONObject("thumbs")?.optString("base")?.takeIf { it.startsWith("http") }
                }
                val prog = root.optJSONObject("request")?.optJSONObject("files")?.optJSONArray("progressive")
                if (prog != null) {
                    for (i in 0 until prog.length()) {
                        val f = prog.optJSONObject(i) ?: continue
                        val fUrl = f.optString("url")
                        val h = f.optInt("height", 0)
                        val w = f.optInt("width", 0)
                        if (fUrl.startsWith("http") && h > 0) {
                            options.add(
                                VideoQualityOption(
                                    id = "vm_$h",
                                    label = "${resolutionBadge(h)} (${w}x${h}) MP4",
                                    shortTag = "${h}p",
                                    width = w,
                                    height = h,
                                    qualityScore = h * 10,
                                    mimeType = "video/mp4",
                                    downloadUrl = fUrl,
                                    hasAudioTrack = true,
                                ),
                            )
                        }
                    }
                }
            }
        }

        return if (options.isNotEmpty()) {
            VideoAnalysisResult(
                originalUrl = url,
                normalizedUrl = url,
                platform = MediaPlatform.VIMEO,
                title = title,
                author = author,
                thumbnailUrl = thumb,
                options = options,
            )
        } else {
            null
        }
    }

    private fun extractViaCobalt(url: String, platform: MediaPlatform): VideoAnalysisResult? {
        val instances = listOf(
            "https://api.cobalt.tools/",
        )
        val presets = listOf(
            Triple("max", "Highest Available Quality", 21600),
            Triple("1080", "1080p Full HD MP4", 10800),
            Triple("720", "720p HD MP4", 7200),
            Triple("audio", "Audio Only (MP3)", 320),
        )
        val found = mutableListOf<VideoQualityOption>()

        for (endpoint in instances) {
            for ((qVal, label, score) in presets) {
                val payload = JSONObject().apply {
                    put("url", url)
                    if (qVal == "audio") {
                        put("downloadMode", "audio")
                        put("audioFormat", "mp3")
                    } else {
                        put("videoQuality", qVal)
                        put("filenameStyle", "pretty")
                    }
                }
                val req = Request.Builder()
                    .url(endpoint)
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json")
                    .header("User-Agent", DESKTOP_UA)
                    .build()

                val hit = runCatching {
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use false
                        val obj = JSONObject(resp.body?.string().orEmpty())
                        val status = obj.optString("status")
                        when (status) {
                            "tunnel", "redirect" -> {
                                val dlUrl = obj.optString("url")
                                if (dlUrl.startsWith("http")) {
                                    val isAudio = qVal == "audio"
                                    val tag = when (qVal) {
                                        "max" -> "MAX"
                                        "audio" -> "MP3"
                                        else -> "${qVal}p"
                                    }
                                    found.add(
                                        VideoQualityOption(
                                            id = "cobalt_$qVal",
                                            label = label,
                                            shortTag = tag,
                                            height = qVal.toIntOrNull() ?: if (qVal == "max") 2160 else 0,
                                            qualityScore = score,
                                            mimeType = if (isAudio) "audio/mpeg" else "video/mp4",
                                            downloadUrl = dlUrl,
                                            isAudioOnly = isAudio,
                                            hasAudioTrack = true,
                                        ),
                                    )
                                    true
                                } else {
                                    false
                                }
                            }
                            "picker" -> {
                                val picker = obj.optJSONArray("picker") ?: JSONArray()
                                var added = false
                                for (i in 0 until picker.length()) {
                                    val item = picker.optJSONObject(i) ?: continue
                                    val itemUrl = item.optString("url")
                                    val itemType = item.optString("type")
                                    if (itemUrl.startsWith("http") && (itemType == "video" || itemType.isBlank())) {
                                        found.add(
                                            VideoQualityOption(
                                                id = "cobalt_pick_$i",
                                                label = "Video Clip ${i + 1} (Best HD)",
                                                shortTag = "HD",
                                                height = 1080,
                                                qualityScore = 10800 - i,
                                                mimeType = "video/mp4",
                                                downloadUrl = itemUrl,
                                                hasAudioTrack = true,
                                            ),
                                        )
                                        added = true
                                    }
                                }
                                added
                            }
                            else -> false
                        }
                    }
                }.getOrDefault(false)

                if (!hit && qVal == "max") break
            }
            if (found.isNotEmpty()) break
        }

        return if (found.isNotEmpty()) {
            VideoAnalysisResult(
                originalUrl = url,
                normalizedUrl = url,
                platform = platform,
                title = "${platform.displayName} Video",
                options = found,
            )
        } else {
            null
        }
    }

    private fun extractGenericHtmlMedia(url: String, platform: MediaPlatform): VideoAnalysisResult? {
        val options = mutableListOf<VideoQualityOption>()
        var title = "${platform.displayName} Video"
        var author = ""
        var thumb: String? = null

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return@use

                extractMetaContent(html, "og:title")?.let { if (it.isNotBlank()) title = it }
                if (title == "${platform.displayName} Video") {
                    Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                        .find(html)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { title = it }
                }
                extractMetaContent(html, "og:image")?.let { thumb = it }
                extractMetaContent(html, "author")?.let { author = it }

                val candidates = linkedSetOf<String>()
                listOf("og:video:secure_url", "og:video:url", "og:video", "twitter:player:stream").forEach { meta ->
                    extractMetaContent(html, meta)?.takeIf { it.startsWith("http") }?.let { candidates.add(it) }
                }
                Regex(""""contentUrl"\s*:\s*"(https?:[^"]+)"""").findAll(html).forEach {
                    candidates.add(unescapeJsonString(it.groupValues[1]))
                }
                Regex("""<(?:video|source)[^>]+src=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)
                    .findAll(html).forEach { candidates.add(it.groupValues[1].replace("&amp;", "&")) }
                Regex("""https?://[^\s"'<>\\]+\.mp4(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
                    .findAll(html).take(8).forEach { candidates.add(it.value.replace("&amp;", "&")) }

                candidates.forEachIndexed { idx, cand ->
                    if (!cand.contains(".m3u8", ignoreCase = true)) {
                        val size = headContentLength(cand)
                        val guessedHeight = Regex("""(2160|1440|1080|720|480|360)""").find(cand)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 720
                        options.add(
                            VideoQualityOption(
                                id = "web_mp4_$idx",
                                label = "${resolutionBadge(guessedHeight)} MP4",
                                shortTag = "${guessedHeight}p",
                                height = guessedHeight,
                                qualityScore = guessedHeight * 10 + (if (size > 0) 20 else 0),
                                mimeType = "video/mp4",
                                downloadUrl = cand,
                                estimatedBytes = size,
                                referer = url,
                                hasAudioTrack = true,
                            ),
                        )
                    }
                }
            }
        }

        return if (options.isNotEmpty()) {
            VideoAnalysisResult(
                originalUrl = url,
                normalizedUrl = url,
                platform = platform,
                title = title,
                author = author,
                thumbnailUrl = thumb,
                options = options,
            )
        } else {
            null
        }
    }

    suspend fun downloadVideo(
        context: Context,
        analysis: VideoAnalysisResult,
        option: VideoQualityOption,
        onProgress: (VideoDownloadProgress) -> Unit,
    ): DownloadedMediaItem = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "video_dl").apply { mkdirs() }
        val jobId = UUID.randomUUID().toString().take(8)
        val ext = when {
            option.isAudioOnly && option.mimeType.contains("mpeg") -> "mp3"
            option.isAudioOnly -> "m4a"
            option.mimeType.contains("webm") -> "webm"
            else -> "mp4"
        }
        val cleanTitle = sanitizeFileName(analysis.title)
        val finalFileName = "${cleanTitle}_${option.shortTag}_$jobId.$ext"

        val primaryTemp = File(tempDir, "primary_$jobId.$ext")
        val audioTemp = File(tempDir, "audio_$jobId.m4a")
        val muxedTemp = File(tempDir, "muxed_$jobId.mp4")

        try {
            val needsMux = !option.audioMuxUrl.isNullOrBlank() && ext == "mp4"
            onProgress(
                VideoDownloadProgress(
                    active = true,
                    title = analysis.title,
                    qualityLabel = option.label,
                    platform = analysis.platform,
                    progressFraction = 0.02f,
                    stageText = "Connecting to ${analysis.platform.displayName} server...",
                ),
            )

            val primaryBytes = downloadToFile(
                url = option.downloadUrl,
                destFile = primaryTemp,
                referer = option.referer,
                userAgent = option.userAgent,
            ) { downloaded, total ->
                val rawFrac = if (total > 0L) downloaded.toFloat() / total.toFloat() else 0.35f
                val scaled = if (needsMux) rawFrac * 0.72f else rawFrac * 0.96f
                onProgress(
                    VideoDownloadProgress(
                        active = true,
                        title = analysis.title,
                        qualityLabel = option.label,
                        platform = analysis.platform,
                        progressFraction = scaled.coerceIn(0.02f, 0.96f),
                        downloadedBytes = downloaded,
                        totalBytes = total,
                        stageText = if (total > 0L) {
                            "Downloading ${formatBytes(downloaded)} / ${formatBytes(total)}"
                        } else {
                            "Downloading ${formatBytes(downloaded)}..."
                        },
                    ),
                )
            }

            var outputFile = primaryTemp
            if (needsMux && option.audioMuxUrl != null) {
                onProgress(
                    VideoDownloadProgress(
                        active = true,
                        title = analysis.title,
                        qualityLabel = option.label,
                        platform = analysis.platform,
                        progressFraction = 0.75f,
                        downloadedBytes = primaryBytes,
                        totalBytes = option.estimatedBytes,
                        stageText = "Downloading HD audio track...",
                    ),
                )
                val audioResult = runCatching {
                    downloadToFile(
                        url = option.audioMuxUrl,
                        destFile = audioTemp,
                        referer = option.referer,
                        userAgent = option.userAgent,
                    ) { downloaded, total ->
                        val frac = 0.75f + (if (total > 0) (downloaded.toFloat() / total.toFloat()) * 0.16f else 0.08f)
                        onProgress(
                            VideoDownloadProgress(
                                active = true,
                                title = analysis.title,
                                qualityLabel = option.label,
                                platform = analysis.platform,
                                progressFraction = frac.coerceIn(0.75f, 0.91f),
                                stageText = "Downloading HD audio (${formatBytes(downloaded)})...",
                            ),
                        )
                    }
                }
                if (audioResult.isSuccess && audioTemp.length() > 1024L) {
                    onProgress(
                        VideoDownloadProgress(
                            active = true,
                            title = analysis.title,
                            qualityLabel = option.label,
                            platform = analysis.platform,
                            progressFraction = 0.93f,
                            stageText = "Muxing crystal-clear HD video & audio...",
                        ),
                    )
                    val muxOk = runCatching {
                        muxMp4VideoAndAudio(primaryTemp, audioTemp, muxedTemp)
                    }.getOrDefault(false)
                    if (muxOk && muxedTemp.length() > primaryTemp.length() / 2) {
                        outputFile = muxedTemp
                    }
                }
            }

            onProgress(
                VideoDownloadProgress(
                    active = true,
                    title = analysis.title,
                    qualityLabel = option.label,
                    platform = analysis.platform,
                    progressFraction = 0.98f,
                    stageText = "Saving to Gallery (${if (option.isAudioOnly) "Music/Diya Downloads" else "Movies/Diya Downloads"})...",
                ),
            )

            val savedUri = saveFileToDeviceMediaLibrary(
                context = context,
                sourceFile = outputFile,
                displayName = finalFileName,
                mimeType = option.mimeType,
                isAudio = option.isAudioOnly,
            )

            return@withContext DownloadedMediaItem(
                id = UUID.randomUUID().toString(),
                title = analysis.title,
                platform = analysis.platform.name,
                qualityLabel = option.label,
                fileSizeBytes = outputFile.length(),
                mimeType = option.mimeType,
                contentUriString = savedUri.toString(),
                sourceUrl = analysis.normalizedUrl,
                downloadedAtMillis = System.currentTimeMillis(),
            )
        } finally {
            runCatching { primaryTemp.delete() }
            runCatching { audioTemp.delete() }
            runCatching { muxedTemp.delete() }
        }
    }

    private suspend fun downloadToFile(
        url: String,
        destFile: File,
        referer: String?,
        userAgent: String?,
        onChunk: (Long, Long) -> Unit,
    ): Long {
        val ctx = currentCoroutineContext()
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent ?: DESKTOP_UA)
            .header("Accept", "*/*")
        if (!referer.isNullOrBlank()) {
            reqBuilder.header("Referer", referer)
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Download failed (HTTP ${resp.code})")
            }
            val body = resp.body ?: throw IllegalStateException("Empty media stream")
            val total = body.contentLength()
            var copied = 0L
            var lastEmit = 0L
            body.byteStream().use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        ctx.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 160L) {
                            lastEmit = now
                            onChunk(copied, total)
                        }
                    }
                    output.flush()
                }
            }
            if (copied <= 0L) throw IllegalStateException("Downloaded file is empty")
            onChunk(copied, total)
            return copied
        }
    }

    private fun muxMp4VideoAndAudio(videoFile: File, audioFile: File, outputFile: File): Boolean {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            val vIdx = (0 until videoExtractor.trackCount).firstOrNull { i ->
                videoExtractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: return false
            val aIdx = (0 until audioExtractor.trackCount).firstOrNull { i ->
                audioExtractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return false

            videoExtractor.selectTrack(vIdx)
            audioExtractor.selectTrack(aIdx)

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxVideoTrack = muxer.addTrack(videoExtractor.getTrackFormat(vIdx))
            val muxAudioTrack = muxer.addTrack(audioExtractor.getTrackFormat(aIdx))
            muxer.start()

            val buffer = ByteBuffer.allocate(1024 * 1024)
            val info = MediaCodec.BufferInfo()

            while (true) {
                buffer.clear()
                val size = videoExtractor.readSampleData(buffer, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = videoExtractor.sampleTime
                info.flags = videoExtractor.sampleFlags
                muxer.writeSampleData(muxVideoTrack, buffer, info)
                videoExtractor.advance()
            }

            while (true) {
                buffer.clear()
                val size = audioExtractor.readSampleData(buffer, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = audioExtractor.sampleTime
                info.flags = audioExtractor.sampleFlags
                muxer.writeSampleData(muxAudioTrack, buffer, info)
                audioExtractor.advance()
            }

            muxer.stop()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    private fun saveFileToDeviceMediaLibrary(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
        isAudio: Boolean,
    ): Uri {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val collection = if (isAudio) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val relativeDir = if (isAudio) {
                "${Environment.DIRECTORY_MUSIC}/Diya Downloads"
            } else {
                "${Environment.DIRECTORY_MOVIES}/Diya Downloads"
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values)
                ?: throw IllegalStateException("Could not create MediaStore destination")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input ->
                        input.copyTo(out)
                    }
                } ?: throw IllegalStateException("Failed to open MediaStore output stream")

                val doneValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                return uri
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
        } else {
            val subDir = File(
                context.getExternalFilesDir(if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES),
                "Diya Downloads",
            ).apply { mkdirs() }
            val dest = File(subDir, displayName)
            sourceFile.copyTo(dest, overwrite = true)
            return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
        }
    }

    private fun headExists(url: String): Boolean = headContentLength(url) > 0L

    private fun headContentLength(url: String): Long = runCatching {
        val req = Request.Builder().url(url).head().header("User-Agent", DESKTOP_UA).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) -1L else resp.header("Content-Length")?.toLongOrNull() ?: 1L
        }
    }.getOrDefault(-1L)

    private fun cleanTrailingUrlPunctuation(url: String): String =
        url.trim().trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}', '\'', '"')

    private fun extractMetaContent(html: String, propertyName: String): String? {
        val p1 = Regex(
            """<meta[^>]+(?:property|name)=["']${Regex.escape(propertyName)}["'][^>]+content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE,
        )
        val p2 = Regex(
            """<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["']${Regex.escape(propertyName)}["']""",
            RegexOption.IGNORE_CASE,
        )
        val raw = p1.find(html)?.groupValues?.getOrNull(1)
            ?: p2.find(html)?.groupValues?.getOrNull(1)
        return raw?.replace("&amp;", "&")?.replace("&#039;", "'")?.replace("&quot;", "\"")?.trim()
    }

    private fun unescapeJsonString(raw: String): String =
        raw.replace("\\/", "/")
            .replace("\\u0026", "&")
            .replace("\\u002F", "/")
            .replace("\\u003d", "=")
            .replace("\\\"", "\"")

    private fun resolutionBadge(height: Int): String = when {
        height >= 2160 -> "2160p 4K UHD"
        height >= 1440 -> "1440p 2K QHD"
        height >= 1080 -> "1080p Full HD"
        height >= 720 -> "720p HD"
        height >= 480 -> "480p SD"
        else -> "${height}p"
    }
}

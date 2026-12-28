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
import android.webkit.CookieManager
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
    private const val CRAWLER_UA =
        "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)"
    private const val WHATSAPP_UA =
        "WhatsApp/2.24.20.76 A"
    private const val REDDIT_UA =
        "android:com.diya.android:v3.2.8 (by /u/DiyaApp)"
    private const val IG_APP_ID = "936619743392459"

    private val URL_REGEX = Regex("""https?://[^\s<>"'{}|\\^`]+""", RegexOption.IGNORE_CASE)
    private val DIRECT_MEDIA_EXTENSIONS = setOf("mp4", "webm", "mov", "m4v", "mkv", "3gp", "mp3", "m4a", "aac")

    private val SHORT_HOSTS = listOf(
        "instagr.am",
        "fb.watch",
        "fb.com",
        "vm.tiktok.com",
        "vt.tiktok.com",
        "pin.it",
        "t.co",
        "redd.it",
        "dai.ly",
    )

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(16, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    private val shortClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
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
     */
    fun isAutoDetectableMediaUrl(rawUrl: String?): Boolean {
        val url = cleanTrailingUrlPunctuation(rawUrl ?: return false)
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return false
        }
        val platform = classifyPlatform(url)
        if (platform != MediaPlatform.WEB_VIDEO) return true
        val host = runCatching { Uri.parse(url.lowercase()).host.orEmpty() }.getOrDefault("")
        return host.contains("dailymotion.com") || host == "dai.ly" || host.endsWith(".dai.ly")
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

    fun extractInstagramShortcode(rawUrl: String): String? {
        val clean = rawUrl.substringBefore('#').substringBefore('?')
        if (clean.contains("/share/", ignoreCase = true)) return null
        val match = Regex(
            """instagram\.com/(?:[^/]+/)?(?:reel|reels|p|tv)/([A-Za-z0-9_-]{5,})""",
            RegexOption.IGNORE_CASE,
        ).find(clean)
        return match?.groupValues?.getOrNull(1)
    }

    fun extractDailymotionVideoId(rawUrl: String): String? {
        val m1 = Regex("""dailymotion\.com/(?:embed/)?video/([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE).find(rawUrl)
        if (m1 != null) return m1.groupValues[1]
        val m2 = Regex("""dai\.ly/([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE).find(rawUrl)
        return m2?.groupValues?.getOrNull(1)
    }

    fun extractPinterestPinId(rawUrl: String): String? =
        Regex("""/pin/(\d+)""").find(rawUrl)?.groupValues?.getOrNull(1)

    fun normalizeTikWmUrl(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "https://www.tikwm.com$trimmed"
            else -> trimmed
        }
    }

    /**
     * Unescapes single- and double-escaped JSON / HTML media URLs commonly emitted by Meta
     * (Instagram, Facebook, Threads), TikTok, and Pinterest embedded payloads.
     */
    fun unescapeMediaUrl(raw: String): String {
        var s = raw.trim()
        repeat(2) {
            s = s.replace("\\\\/", "/")
                .replace("\\/", "/")
                .replace("\\\\u0026", "&")
                .replace("\\u0026", "&")
                .replace("\\\\u002F", "/")
                .replace("\\u002F", "/")
                .replace("\\u002f", "/")
                .replace("\\\\u003d", "=")
                .replace("\\u003d", "=")
                .replace("\\u003D", "=")
                .replace("\\u003a", ":")
                .replace("\\u003A", ":")
                .replace("\\u00253A", ":")
                .replace("\\u00252F", "/")
                .replace("\\u00253F", "?")
                .replace("\\u00253D", "=")
                .replace("\\u002526", "&")
                .replace("\\u0025", "%")
                .replace("\\\"", "\"")
                .replace("&amp;", "&")
                .replace("&#x2F;", "/")
                .replace("&#038;", "&")
                .replace("&#38;", "&")
        }
        return s.trim().trimEnd('\\', '"', '\'')
    }

    /**
     * Order-independent MP4 URL extractor handling nested/escaped JSON payloads, OpenGraph tags,
     * JSON-LD contentUrl, and HTML5 video/source tags.
     */
    fun extractAllMp4Urls(rawText: String): List<String> {
        if (rawText.isBlank()) return emptyList()
        val found = LinkedHashSet<String>()

        // Unescape a working copy so double-escaped JSON blobs match reliably
        val decoded = unescapeMediaUrl(rawText)
        val sources = listOf(rawText, decoded)

        val keyPatterns = listOf(
            Regex(""""(?:video_url|playable_url_quality_hd|playable_url|browser_native_hd_url|browser_native_sd_url|hd_src_no_ratelimit|hd_src|sd_src_no_ratelimit|sd_src|contentUrl|playAddr|downloadAddr)"\s*:\s*"(https?:[^"]+)"""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]+(?:property|name)=["'](?:og:video:secure_url|og:video:url|og:video|twitter:player:stream)["'][^>]+content=["'](https?:[^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]+content=["'](https?:[^"']+)["'][^>]+(?:property|name)=["'](?:og:video:secure_url|og:video:url|og:video|twitter:player:stream)["']""", RegexOption.IGNORE_CASE),
            Regex("""<(?:video|source)[^>]+src=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE),
        )

        for (src in sources) {
            for (pattern in keyPatterns) {
                pattern.findAll(src).forEach { m ->
                    val candidate = unescapeMediaUrl(m.groupValues[1])
                    if (isAcceptableDirectMp4(candidate)) found.add(candidate)
                }
            }
        }

        // Broad direct MP4 URL scan (especially useful for fbcdn/cdninstagram/v1.pinimg.com blobs)
        Regex("""https?://[^\s"'<>\\]+?\.mp4(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
            .findAll(decoded)
            .take(30)
            .forEach { m ->
                val candidate = unescapeMediaUrl(m.value)
                if (isAcceptableDirectMp4(candidate)) found.add(candidate)
            }

        // Prefer non-range-fragment URLs when both exist
        val nonFragments = found.filterNot {
            it.contains("bytestart=", ignoreCase = true) || it.contains("byteend=", ignoreCase = true)
        }
        return if (nonFragments.isNotEmpty()) nonFragments else found.toList()
    }

    private fun isAcceptableDirectMp4(url: String): Boolean {
        val lower = url.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        if (lower.contains(".m3u8") || lower.contains(".mpd")) return false
        if (lower.contains("init.mp4") || lower.contains("mime=audio") || lower.contains("mime%3daudio")) return false
        if (lower.contains("static.cdninstagram.com") || lower.contains("static.xx.fbcdn.net")) return false
        return true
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

    suspend fun analyzeUrl(
        rawInput: String,
        context: Context? = null,
    ): VideoAnalysisResult = withContext(Dispatchers.IO) {
        val inputUrl = normalizeUrl(rawInput)
        val resolvedUrl = if (needsRedirectExpansion(inputUrl)) resolveFinalUrl(inputUrl) else inputUrl
        val platform = classifyPlatform(resolvedUrl).let {
            if (it == MediaPlatform.WEB_VIDEO) classifyPlatform(inputUrl) else it
        }

        // 1. Direct downloadable media check
        val directProbe = probeDirectMedia(resolvedUrl)
        if (directProbe != null) {
            return@withContext directProbe
        }

        // 2. Dispatch platform-specific extractors
        val result = when (platform) {
            MediaPlatform.YOUTUBE -> extractYouTube(resolvedUrl)
            MediaPlatform.INSTAGRAM -> extractInstagram(resolvedUrl)
            MediaPlatform.FACEBOOK -> extractFacebook(resolvedUrl)
            MediaPlatform.TIKTOK -> extractTikTok(resolvedUrl)
            MediaPlatform.X_TWITTER -> extractXTwitter(resolvedUrl)
            MediaPlatform.REDDIT -> extractReddit(resolvedUrl)
            MediaPlatform.VIMEO -> extractVimeo(resolvedUrl)
            MediaPlatform.THREADS -> extractThreads(resolvedUrl)
            MediaPlatform.PINTEREST -> extractPinterest(resolvedUrl)
            else -> {
                if (extractDailymotionVideoId(resolvedUrl) != null) {
                    extractDailymotion(resolvedUrl)
                } else {
                    null
                }
            }
        }

        if (result != null && result.options.isNotEmpty()) {
            return@withContext result.copy(options = sortOptionsHighestFirst(result.options))
        }

        // 3. Generic HTML OpenGraph / JSON-LD / video-tag extractor (desktop + crawler UAs)
        val htmlResult = extractGenericHtmlMedia(resolvedUrl, platform)
        if (htmlResult != null && htmlResult.options.isNotEmpty()) {
            return@withContext htmlResult.copy(
                originalUrl = rawInput,
                normalizedUrl = resolvedUrl,
                title = htmlResult.title.ifBlank { result?.title.orEmpty() }.ifBlank { "${platform.displayName} Video" },
                author = htmlResult.author.ifBlank { result?.author.orEmpty() },
                thumbnailUrl = htmlResult.thumbnailUrl ?: result?.thumbnailUrl,
                options = sortOptionsHighestFirst(htmlResult.options),
            )
        }

        // 4. Real on-device Android WebView fallback (runs JS, CookieManager & intercepts live CDN streams)
        if (context != null) {
            val sniffTargets = buildWebViewFallbackUrls(resolvedUrl, platform)
            val sniffed = DiyaWebVideoSniffer.sniffVideoUrls(context, sniffTargets)
            if (sniffed != null && sniffed.options.isNotEmpty()) {
                return@withContext VideoAnalysisResult(
                    originalUrl = rawInput,
                    normalizedUrl = resolvedUrl,
                    platform = platform,
                    title = cleanTitle(sniffed.title.ifBlank { result?.title.orEmpty() }, platform),
                    author = sniffed.author.ifBlank { result?.author.orEmpty() },
                    durationSec = result?.durationSec ?: 0L,
                    thumbnailUrl = sniffed.thumbnailUrl ?: result?.thumbnailUrl,
                    options = sortOptionsHighestFirst(sniffed.options),
                    note = "Extracted via browser engine",
                )
            }
        }

        throw IllegalStateException(
            "Could not extract a direct downloadable stream from ${platform.displayName}. " +
                "This post may be private, age-gated, DRM-protected, or require login in the browser.",
        )
    }

    private fun buildWebViewFallbackUrls(url: String, platform: MediaPlatform): List<String> {
        val list = LinkedHashSet<String>()
        when (platform) {
            MediaPlatform.INSTAGRAM -> {
                val sc = extractInstagramShortcode(url)
                if (!sc.isNullOrBlank()) {
                    list.add("https://www.instagram.com/reel/$sc/embed/captioned/")
                    list.add("https://www.instagram.com/p/$sc/embed/captioned/")
                }
                list.add(url)
            }
            MediaPlatform.FACEBOOK -> {
                val enc = URLEncoder.encode(url, "UTF-8")
                list.add("https://www.facebook.com/plugins/video.php?href=$enc&show_text=false")
                list.add(url)
            }
            MediaPlatform.YOUTUBE -> {
                val vid = extractYouTubeVideoId(url)
                if (!vid.isNullOrBlank()) {
                    list.add("https://m.youtube.com/watch?v=$vid")
                } else {
                    list.add(url)
                }
            }
            else -> list.add(url)
        }
        return list.toList()
    }

    private fun needsRedirectExpansion(url: String): Boolean {
        val lower = url.lowercase()
        val host = runCatching { Uri.parse(lower).host.orEmpty() }.getOrDefault("")
        if (SHORT_HOSTS.any { host == it || host.endsWith(".$it") }) return true
        return lower.contains("/share/")
    }

    private fun resolveFinalUrl(url: String): String = runCatching {
        val req = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", MOBILE_UA)
            .header("Accept", "text/html,*/*;q=0.8")
            .build()
        shortClient.newCall(req).execute().use { resp ->
            val finalStr = resp.request.url.toString()
            if (finalStr.startsWith("http")) finalStr else url
        }
    }.getOrDefault(url)

    private fun probeDirectMedia(url: String): VideoAnalysisResult? {
        val ext = runCatching { Uri.parse(url).path.orEmpty().substringAfterLast('.', "").lowercase() }.getOrDefault("")
        val req = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", DESKTOP_UA)
            .build()
        val resp = runCatching { shortClient.newCall(req).execute() }.getOrNull()
        val contentType = resp?.header("Content-Type")?.lowercase().orEmpty()
        val contentLength = resp?.header("Content-Length")?.toLongOrNull() ?: -1L
        val finalUrl = resp?.request?.url?.toString() ?: url
        resp?.close()

        val isMedia = contentType.startsWith("video/") ||
            contentType.startsWith("audio/") ||
            (ext in DIRECT_MEDIA_EXTENSIONS && !contentType.startsWith("text/html"))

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

        runCatching {
            val encoded = URLEncoder.encode("https://www.youtube.com/watch?v=$videoId", "UTF-8")
            val oReq = Request.Builder()
                .url("https://www.youtube.com/oembed?url=$encoded&format=json")
                .header("User-Agent", DESKTOP_UA)
                .build()
            shortClient.newCall(oReq).execute().use { r ->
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

        data class YtClientSpec(
            val name: String,
            val version: String,
            val ua: String,
            val includeThirdPartyEmbed: Boolean = false,
            val extra: JSONObject.() -> Unit = {},
        )

        val innerTubeClients = listOf(
            YtClientSpec(
                name = "ANDROID_VR",
                version = "1.62.27",
                ua = "com.google.android.apps.youtube.vr.oculus/1.62.27 (Linux; U; Android 12L; Quest 3 Build/SQ3A.220605.009.A1) gzip",
            ) {
                put("androidSdkVersion", 32)
                put("osName", "Android")
                put("osVersion", "12L")
                put("deviceMake", "Oculus")
                put("deviceModel", "Quest 3")
            },
            YtClientSpec(
                name = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
                version = "2.0",
                ua = "Mozilla/5.0 (SmartHub; SMART-TV; U; Linux/SmartTV) AppleWebKit/531.2+ (KHTML, like Gecko) WebBrowser/1.0 SmartTV Safari/531.2+",
                includeThirdPartyEmbed = true,
            ),
            YtClientSpec(
                name = "ANDROID_CREATOR",
                version = "25.04.100",
                ua = "com.google.android.apps.youtube.creator/25.04.100 (Linux; U; Android 15) gzip",
            ) {
                put("androidSdkVersion", 35)
                put("osName", "Android")
                put("osVersion", "15")
            },
            YtClientSpec(
                name = "IOS",
                version = "20.11.6",
                ua = "com.google.ios.youtube/20.11.6 (iPhone16,2; U; CPU iOS 18_3_1 like Mac OS X;)",
            ) {
                put("deviceMake", "Apple")
                put("deviceModel", "iPhone16,2")
                put("osName", "iPhone")
                put("osVersion", "18.3.1.22D72")
            },
            YtClientSpec(
                name = "ANDROID",
                version = "20.11.39",
                ua = "com.google.android.youtube/20.11.39 (Linux; U; Android 15) gzip",
            ) {
                put("androidSdkVersion", 35)
                put("osName", "Android")
                put("osVersion", "15")
            },
            YtClientSpec(
                name = "ANDROID_TESTSUITE",
                version = "1.9",
                ua = "com.google.android.youtube/1.9 (Linux; U; Android 15) gzip",
            ) {
                put("androidSdkVersion", 35)
                put("osName", "Android")
                put("osVersion", "15")
            },
            YtClientSpec(
                name = "MWEB",
                version = "2.20250220.01.00",
                ua = MOBILE_UA,
            ),
        )

        var fallbackOptions: List<VideoQualityOption> = emptyList()
        var foundVerifiedWorkingHd = false

        for (spec in innerTubeClients) {
            if (foundVerifiedWorkingHd) break
            val clientObj = JSONObject().apply {
                put("clientName", spec.name)
                put("clientVersion", spec.version)
                put("hl", "en")
                put("gl", "US")
                spec.extra(this)
            }
            val payload = JSONObject().apply {
                put("videoId", videoId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
                put("context", JSONObject().apply {
                    put("client", clientObj)
                    if (spec.includeThirdPartyEmbed) {
                        put("thirdParty", JSONObject().put("embedUrl", "https://www.youtube.com/"))
                    }
                })
            }
            val req = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("User-Agent", spec.ua)
                .header("Content-Type", "application/json")
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/watch?v=$videoId")
                .build()

            val clientOptions = mutableListOf<VideoQualityOption>()
            var clientAudioUrl: String? = null
            var clientAudioSize = -1L

            runCatching {
                shortClient.newCall(req).execute().use { resp ->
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

                    for (i in 0 until adaptive.length()) {
                        val f = adaptive.optJSONObject(i) ?: continue
                        val mime = f.optString("mimeType").lowercase()
                        val direct = f.optString("url")
                        if (direct.isNotBlank() && mime.startsWith("audio/mp4")) {
                            clientAudioUrl = direct
                            clientAudioSize = f.optString("contentLength").toLongOrNull() ?: -1L
                            val kbps = (f.optInt("bitrate", 128000) / 1000).coerceAtLeast(64)
                            clientOptions.add(
                                VideoQualityOption(
                                    id = "yt_audio_m4a_${kbps}_${spec.name.lowercase()}",
                                    label = "Audio Only (${kbps}kbps M4A)",
                                    shortTag = "M4A",
                                    qualityScore = 400 + kbps,
                                    mimeType = "audio/mp4",
                                    downloadUrl = direct,
                                    estimatedBytes = clientAudioSize,
                                    userAgent = spec.ua,
                                    isAudioOnly = true,
                                    hasAudioTrack = true,
                                ),
                            )
                            break
                        }
                    }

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
                            clientOptions.add(
                                VideoQualityOption(
                                    id = "yt_mux_${height}_${fps}_${spec.name.lowercase()}",
                                    label = "${resolutionBadge(height)} MP4",
                                    shortTag = "${height}p",
                                    width = width,
                                    height = height,
                                    fps = fps,
                                    qualityScore = height * 10 + fps,
                                    mimeType = mime,
                                    downloadUrl = direct,
                                    estimatedBytes = size,
                                    userAgent = spec.ua,
                                    hasAudioTrack = true,
                                ),
                            )
                        }
                    }

                    for (i in 0 until adaptive.length()) {
                        val f = adaptive.optJSONObject(i) ?: continue
                        val direct = f.optString("url")
                        val mime = f.optString("mimeType").lowercase()
                        if (direct.isBlank() || !mime.startsWith("video/mp4")) continue
                        val height = f.optInt("height", 0)
                        val width = f.optInt("width", 0)
                        val fps = f.optInt("fps", 30)
                        val rawSize = f.optString("contentLength").toLongOrNull() ?: -1L
                        val estTotal = if (rawSize > 0 && clientAudioSize > 0) rawSize + clientAudioSize else rawSize
                        if (height >= 360) {
                            clientOptions.add(
                                VideoQualityOption(
                                    id = "yt_adp_${height}_${fps}_${spec.name.lowercase()}",
                                    label = "${resolutionBadge(height)}${if (fps >= 50) " ${fps}fps" else ""} HD MP4",
                                    shortTag = "${height}p",
                                    width = width,
                                    height = height,
                                    fps = fps,
                                    qualityScore = height * 10 + fps + (if (clientAudioUrl != null) 5 else 0),
                                    mimeType = "video/mp4",
                                    downloadUrl = direct,
                                    audioMuxUrl = clientAudioUrl,
                                    estimatedBytes = estTotal,
                                    userAgent = spec.ua,
                                    hasAudioTrack = clientAudioUrl != null,
                                ),
                            )
                        }
                    }
                }
            }

            if (clientOptions.isNotEmpty()) {
                if (fallbackOptions.isEmpty()) fallbackOptions = clientOptions
                val sampleVideo = clientOptions.filter { !it.isAudioOnly }.maxByOrNull { it.qualityScore }
                val sampleMuxed = clientOptions.firstOrNull { !it.isAudioOnly && it.audioMuxUrl == null }
                val sampleOk = sampleVideo != null && probeStreamAccessible(sampleVideo.downloadUrl, spec.ua)
                val muxedOk = !sampleOk && sampleMuxed != null && probeStreamAccessible(sampleMuxed.downloadUrl, spec.ua)

                if (sampleOk) {
                    // Prefer this client's working streams; strip dead 403 audio mux link if audio fails probe
                    val audioOk = clientAudioUrl == null || probeStreamAccessible(clientAudioUrl!!, spec.ua)
                    val finalized = clientOptions.map { opt ->
                        if (opt.audioMuxUrl != null && !audioOk) {
                            opt.copy(audioMuxUrl = null, hasAudioTrack = false)
                        } else opt
                    }
                    options.addAll(finalized)
                    if (finalized.any { !it.isAudioOnly && it.qualityScore >= 7200 }) {
                        foundVerifiedWorkingHd = true
                    }
                } else if (muxedOk) {
                    options.addAll(clientOptions.filter { it.audioMuxUrl == null })
                }
            }
        }

        if (options.isEmpty() && fallbackOptions.isNotEmpty()) {
            options.addAll(fallbackOptions)
        }

        if (options.isEmpty()) {
            runCatching {
                val htmlReq = Request.Builder()
                    .url("https://www.youtube.com/watch?v=$videoId")
                    .header("User-Agent", DESKTOP_UA)
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()
                shortClient.newCall(htmlReq).execute().use { resp ->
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
        val seenUrls = LinkedHashSet<String>()

        val shortcode = extractInstagramShortcode(url)
        val cleanBase = url.substringBefore('#').substringBefore('?').trimEnd('/')

        val requests = buildList {
            if (!shortcode.isNullOrBlank()) {
                add(Triple("https://www.instagram.com/p/$shortcode/embed/captioned/", CRAWLER_UA, false))
                add(Triple("https://www.instagram.com/reel/$shortcode/embed/captioned/", CRAWLER_UA, false))
                add(Triple("https://www.instagram.com/p/$shortcode/embed/", MOBILE_UA, false))
                add(Triple("https://www.instagram.com/p/$shortcode/?__a=1&__d=dis", MOBILE_UA, true))
                add(
                    Triple(
                        "https://www.instagram.com/graphql/query/?query_hash=b3055c01b4b222b8a47dc12b090e4e64&variables=" +
                            URLEncoder.encode("""{"shortcode":"$shortcode"}""", "UTF-8"),
                        DESKTOP_UA,
                        true,
                    ),
                )
            }
            add(Triple(url, CRAWLER_UA, false))
            add(Triple(url, WHATSAPP_UA, false))
            add(Triple(cleanBase, MOBILE_UA, false))
        }

        fun recordOption(rawVideoUrl: String, w: Int = 0, h: Int = 0, labelHint: String? = null) {
            val vUrl = unescapeMediaUrl(rawVideoUrl)
            if (!isAcceptableDirectMp4(vUrl) || !seenUrls.add(vUrl)) return
            val scoreH = when {
                h > 0 -> h
                w >= 1080 -> 1080
                else -> Regex("""(2160|1440|1080|720|480|360)""").find(vUrl)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 720
            }
            val isFrag = vUrl.contains("bytestart=", true) || vUrl.contains("byteend=", true)
            options.add(
                VideoQualityOption(
                    id = "ig_${scoreH}_${options.size}",
                    label = labelHint ?: if (w > 0 && h > 0) "${resolutionBadge(scoreH)} (${w}x${h})" else "${resolutionBadge(scoreH)} MP4",
                    shortTag = "${scoreH}p",
                    width = w,
                    height = scoreH,
                    qualityScore = scoreH * 10 + (if (isFrag) -200 else 50),
                    mimeType = "video/mp4",
                    downloadUrl = vUrl,
                    referer = "https://www.instagram.com/",
                    userAgent = MOBILE_UA,
                    hasAudioTrack = true,
                ),
            )
        }

        for ((targetUrl, ua, useIgHeaders) in requests) {
            if (options.any { it.qualityScore >= 7200 }) break
            runCatching {
                val rb = Request.Builder()
                    .url(targetUrl)
                    .header("User-Agent", ua)
                    .header("Accept", "text/html,application/json,application/xhtml+xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .header("Referer", "https://www.instagram.com/")
                if (useIgHeaders) {
                    rb.header("X-IG-App-ID", IG_APP_ID)
                    rb.header("X-Requested-With", "XMLHttpRequest")
                }
                shortClient.newCall(rb.build()).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) return@use

                    extractMetaContent(body, "og:title")?.takeIf { it.isNotBlank() }?.let { ogT ->
                        if (title == "Instagram Reel / Video") {
                            title = ogT.substringBefore(" on Instagram").ifBlank { ogT }
                        }
                    }
                    extractMetaContent(body, "og:image")?.takeIf { it.startsWith("http") }?.let {
                        if (thumb == null) thumb = it
                    }
                    if (author.isBlank()) {
                        Regex(""""username"\s*:\s*"([^"]{1,40})"""").find(body)?.groupValues?.getOrNull(1)?.let {
                            author = "@$it"
                        }
                    }

                    // 1. Order-independent video_versions array parsing
                    val unescaped = unescapeMediaUrl(body)
                    Regex(""""video_versions"\s*:\s*(\[[^\]]{10,8000}\])""")
                        .findAll(unescaped)
                        .forEach { m ->
                            runCatching {
                                val arr = JSONArray(m.groupValues[1])
                                for (i in 0 until arr.length()) {
                                    val obj = arr.optJSONObject(i) ?: continue
                                    val vUrl = obj.optString("url")
                                    val w = obj.optInt("width", 0)
                                    val h = obj.optInt("height", 0)
                                    if (vUrl.startsWith("http")) recordOption(vUrl, w, h)
                                }
                            }
                        }

                    // 2. JSON object fallback when endpoint returns clean JSON (graphql / __a=1)
                    if (body.trimStart().startsWith("{")) {
                        runCatching {
                            val root = JSONObject(body)
                            val media = root.optJSONObject("data")?.optJSONObject("shortcode_media")
                                ?: root.optJSONObject("graphql")?.optJSONObject("shortcode_media")
                                ?: root.optJSONArray("items")?.optJSONObject(0)
                            if (media != null) {
                                media.optString("display_url").takeIf { it.startsWith("http") }?.let {
                                    if (thumb == null) thumb = it
                                }
                                val caption = media.optJSONObject("edge_media_to_caption")
                                    ?.optJSONArray("edges")?.optJSONObject(0)
                                    ?.optJSONObject("node")?.optString("text")
                                    ?: media.optJSONObject("caption")?.optString("text")
                                if (!caption.isNullOrBlank() && title == "Instagram Reel / Video") {
                                    title = caption.take(80)
                                }
                                media.optString("video_url").takeIf { it.startsWith("http") }?.let {
                                    recordOption(it, 1080, 1920, "1080p Original MP4")
                                }
                                val vv = media.optJSONArray("video_versions")
                                if (vv != null) {
                                    for (i in 0 until vv.length()) {
                                        val item = vv.optJSONObject(i) ?: continue
                                        recordOption(item.optString("url"), item.optInt("width", 0), item.optInt("height", 0))
                                    }
                                }
                            }
                        }
                    }

                    // 3. Extract any remaining escaped/embedded MP4 URLs (contextJSON, gql_data, og:video, <video>)
                    extractAllMp4Urls(body).forEach { cand ->
                        recordOption(cand)
                    }
                }
            }
        }

        val normalized = if (!shortcode.isNullOrBlank()) "https://www.instagram.com/reel/$shortcode/" else url
        return if (options.isNotEmpty()) {
            VideoAnalysisResult(
                originalUrl = url,
                normalizedUrl = normalized,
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
        val seen = LinkedHashSet<String>()

        val encoded = URLEncoder.encode(url, "UTF-8")
        val mobileUrl = url.replace(Regex("""https?://(?:www\.|web\.)?facebook\.com"""), "https://m.facebook.com")
        val mbasicUrl = url.replace(Regex("""https?://(?:www\.|web\.|m\.)?facebook\.com"""), "https://mbasic.facebook.com")

        val candidates = listOf(
            "https://www.facebook.com/plugins/video.php?href=$encoded&show_text=false" to CRAWLER_UA,
            url to CRAWLER_UA,
            url to DESKTOP_UA,
            mobileUrl to MOBILE_UA,
            mbasicUrl to CRAWLER_UA,
        )

        fun addFbOption(rawUrl: String, height: Int, label: String, score: Int) {
            val clean = unescapeMediaUrl(rawUrl)
            if (!isAcceptableDirectMp4(clean) || !seen.add(clean)) return
            options.add(
                VideoQualityOption(
                    id = "fb_${height}_${options.size}",
                    label = label,
                    shortTag = if (height >= 720) "HD" else "${height}p",
                    height = height,
                    qualityScore = score,
                    mimeType = "video/mp4",
                    downloadUrl = clean,
                    referer = "https://www.facebook.com/",
                    userAgent = DESKTOP_UA,
                    hasAudioTrack = true,
                ),
            )
        }

        val hdKeys = listOf("playable_url_quality_hd", "browser_native_hd_url", "hd_src_no_ratelimit", "hd_src")
        val sdKeys = listOf("playable_url", "browser_native_sd_url", "sd_src_no_ratelimit", "sd_src")

        for ((targetUrl, ua) in candidates) {
            if (options.any { it.height >= 1080 }) break
            runCatching {
                val req = Request.Builder()
                    .url(targetUrl)
                    .header("User-Agent", ua)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .header("Sec-Fetch-Site", "none")
                    .build()
                shortClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) return@use

                    extractMetaContent(body, "og:title")?.takeIf { it.isNotBlank() }?.let {
                        if (title == "Facebook Video") title = it
                    }
                    extractMetaContent(body, "og:image")?.takeIf { it.startsWith("http") }?.let {
                        if (thumb == null) thumb = it
                    }

                    val decoded = unescapeMediaUrl(body)
                    for (src in listOf(body, decoded)) {
                        hdKeys.forEach { key ->
                            Regex(""""$key"\s*:\s*"(https?:[^"]+)"""").findAll(src).forEach { m ->
                                addFbOption(m.groupValues[1], 1080, "1080p / HD Quality MP4", 10850)
                            }
                        }
                        sdKeys.forEach { key ->
                            Regex(""""$key"\s*:\s*"(https?:[^"]+)"""").findAll(src).forEach { m ->
                                addFbOption(m.groupValues[1], 480, "480p Standard MP4", 4800)
                            }
                        }
                    }

                    extractAllMp4Urls(body).forEach { mp4 ->
                        val h = if (mp4.contains("hd", true)) 720 else 480
                        addFbOption(mp4, h, "${resolutionBadge(h)} MP4", h * 10)
                    }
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
            shortClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val root = JSONObject(resp.body?.string().orEmpty())
                val data = root.optJSONObject("data") ?: return@use

                data.optString("title").takeIf { it.isNotBlank() }?.let { title = it }
                data.optJSONObject("author")?.optString("nickname")?.takeIf { it.isNotBlank() }?.let { author = it }
                durationSec = data.optLong("duration", 0L)
                data.optString("cover").takeIf { it.isNotBlank() }?.let { thumb = normalizeTikWmUrl(it) }

                data.optString("hdplay").takeIf { it.isNotBlank() }?.let(::normalizeTikWmUrl)?.takeIf { it.startsWith("http") }?.let { hd ->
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
                data.optString("play").takeIf { it.isNotBlank() }?.let(::normalizeTikWmUrl)?.takeIf { it.startsWith("http") }?.let { sd ->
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
                data.optString("music").takeIf { it.isNotBlank() }?.let(::normalizeTikWmUrl)?.takeIf { it.startsWith("http") }?.let { mp3 ->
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

        // Fallback: HTML __UNIVERSAL_DATA_FOR_REHYDRATION__ / og:video
        if (options.isEmpty()) {
            for (ua in listOf(MOBILE_UA, CRAWLER_UA)) {
                if (options.isNotEmpty()) break
                runCatching {
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", ua)
                        .header("Accept", "text/html,*/*;q=0.8")
                        .build()
                    shortClient.newCall(req).execute().use { resp ->
                        val html = resp.body?.string().orEmpty()
                        if (html.isBlank()) return@use
                        extractMetaContent(html, "og:title")?.takeIf { it.isNotBlank() }?.let { title = it }
                        extractMetaContent(html, "og:image")?.takeIf { it.startsWith("http") }?.let { thumb = it }
                        extractAllMp4Urls(html).forEachIndexed { idx, mp4 ->
                            options.add(
                                VideoQualityOption(
                                    id = "tt_html_$idx",
                                    label = "720p TikTok MP4",
                                    shortTag = "720p",
                                    height = 720,
                                    qualityScore = 7200 - idx,
                                    mimeType = "video/mp4",
                                    downloadUrl = mp4,
                                    referer = "https://www.tiktok.com/",
                                    userAgent = ua,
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
            // fxtwitter first (reliable HTTP 200), vxtwitter as secondary fallback
            val apiEndpoints = listOf(
                "https://api.fxtwitter.com$pathPart",
                "https://api.vxtwitter.com$pathPart",
            )
            for (endpoint in apiEndpoints) {
                if (options.isNotEmpty()) break
                runCatching {
                    val req = Request.Builder().url(endpoint).header("User-Agent", DESKTOP_UA).build()
                    shortClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use
                        val root = JSONObject(resp.body?.string().orEmpty())
                        val text = root.optString("text").ifBlank {
                            root.optJSONObject("tweet")?.optString("text").orEmpty()
                        }
                        if (text.isNotBlank()) title = text.take(80)
                        author = root.optString("user_name").ifBlank {
                            root.optJSONObject("tweet")?.optJSONObject("author")?.optString("name").orEmpty()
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
                                                    label = if (w > 0) "${resolutionBadge(h)} (${w}x${h})" else "${resolutionBadge(h)} MP4",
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
                                } else {
                                    v.optString("url").takeIf { it.startsWith("http") && it.contains(".mp4", true) }?.let { direct ->
                                        val h = v.optInt("height", 720)
                                        val w = v.optInt("width", 1280)
                                        options.add(
                                            VideoQualityOption(
                                                id = "x_fx_dir_$i",
                                                label = "${resolutionBadge(h)} MP4",
                                                shortTag = "${h}p",
                                                width = w,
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

                        // vxtwitter format fallback
                        val mediaExt = root.optJSONArray("media_extended")
                        if (mediaExt != null) {
                            for (i in 0 until mediaExt.length()) {
                                val m = mediaExt.optJSONObject(i) ?: continue
                                val mUrl = m.optString("url")
                                val type = m.optString("type")
                                if ((type == "video" || type == "gif") && mUrl.startsWith("http")) {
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
                    }
                }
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

        val cleanBase = url.substringBefore('?').trimEnd('/')
        val jsonCandidates = listOf(
            "$cleanBase.json?raw_json=1",
            cleanBase.replace("www.reddit.com", "old.reddit.com") + ".json?raw_json=1",
        ).distinct()

        for (jsonUrl in jsonCandidates) {
            if (options.isNotEmpty()) break
            runCatching {
                val req = Request.Builder()
                    .url(jsonUrl)
                    .header("User-Agent", REDDIT_UA)
                    .header("Accept", "application/json")
                    .build()
                shortClient.newCall(req).execute().use { resp ->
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
                        ?: postData.optJSONArray("crosspost_parent_list")?.optJSONObject(0)
                            ?.optJSONObject("secure_media")?.optJSONObject("reddit_video")
                        ?: return@use

                    val fallback = rv.optString("fallback_url").substringBefore('?')
                    val baseDir = fallback.substringBeforeLast('/')
                    val audioUrl = listOf(
                        "$baseDir/DASH_AUDIO_128.mp4",
                        "$baseDir/DASH_AUDIO_64.mp4",
                        "$baseDir/DASH_audio.mp4",
                    ).firstOrNull(::headExists)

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
                                    userAgent = REDDIT_UA,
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
            shortClient.newCall(req).execute().use { resp ->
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

    private fun extractThreads(url: String): VideoAnalysisResult? {
        val options = mutableListOf<VideoQualityOption>()
        var title = "Threads Video"
        var thumb: String? = null
        val seen = LinkedHashSet<String>()

        for (ua in listOf(CRAWLER_UA, WHATSAPP_UA, MOBILE_UA)) {
            if (options.isNotEmpty()) break
            runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", ua)
                    .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()
                shortClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) return@use
                    extractMetaContent(body, "og:title")?.takeIf { it.isNotBlank() }?.let { title = it }
                    extractMetaContent(body, "og:image")?.takeIf { it.startsWith("http") }?.let { thumb = it }

                    extractAllMp4Urls(body).forEachIndexed { idx, mp4 ->
                        if (seen.add(mp4)) {
                            options.add(
                                VideoQualityOption(
                                    id = "th_$idx",
                                    label = "HD Threads MP4",
                                    shortTag = "HD",
                                    height = 1080,
                                    qualityScore = 10800 - idx,
                                    mimeType = "video/mp4",
                                    downloadUrl = mp4,
                                    referer = "https://www.threads.net/",
                                    userAgent = MOBILE_UA,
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
                platform = MediaPlatform.THREADS,
                title = title,
                thumbnailUrl = thumb,
                options = options,
            )
        } else {
            null
        }
    }

    private fun extractPinterest(url: String): VideoAnalysisResult? {
        val options = mutableListOf<VideoQualityOption>()
        var title = "Pinterest Video"
        var thumb: String? = null
        val seen = LinkedHashSet<String>()

        for (ua in listOf(CRAWLER_UA, DESKTOP_UA)) {
            if (options.isNotEmpty()) break
            runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", ua)
                    .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.8")
                    .build()
                shortClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) return@use
                    extractMetaContent(body, "og:title")?.takeIf { it.isNotBlank() }?.let { title = it }
                    extractMetaContent(body, "og:image")?.takeIf { it.startsWith("http") }?.let { thumb = it }

                    val decoded = unescapeMediaUrl(body)
                    // Extract structured video_list MP4 entries first (e.g. V_720P, V_1080P)
                    Regex("""https?://v\d*\.pinimg\.com/videos/[^\s"'<>\\]+?\.mp4""", RegexOption.IGNORE_CASE)
                        .findAll(decoded)
                        .forEachIndexed { idx, m ->
                            val vUrl = unescapeMediaUrl(m.value)
                            if (seen.add(vUrl)) {
                                val h = Regex("""(\d{3,4})p""", RegexOption.IGNORE_CASE).find(vUrl)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 720
                                options.add(
                                    VideoQualityOption(
                                        id = "pin_${h}_$idx",
                                        label = "${resolutionBadge(h)} MP4",
                                        shortTag = "${h}p",
                                        height = h,
                                        qualityScore = h * 10,
                                        mimeType = "video/mp4",
                                        downloadUrl = vUrl,
                                        referer = "https://www.pinterest.com/",
                                        hasAudioTrack = true,
                                    ),
                                )
                            }
                        }

                    if (options.isEmpty()) {
                        extractAllMp4Urls(body).forEachIndexed { idx, mp4 ->
                            if (seen.add(mp4)) {
                                options.add(
                                    VideoQualityOption(
                                        id = "pin_gen_$idx",
                                        label = "HD Pinterest MP4",
                                        shortTag = "HD",
                                        height = 720,
                                        qualityScore = 7200 - idx,
                                        mimeType = "video/mp4",
                                        downloadUrl = mp4,
                                        referer = "https://www.pinterest.com/",
                                        hasAudioTrack = true,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }

        return if (options.isNotEmpty()) {
            VideoAnalysisResult(
                originalUrl = url,
                normalizedUrl = url,
                platform = MediaPlatform.PINTEREST,
                title = title,
                thumbnailUrl = thumb,
                options = options,
            )
        } else {
            null
        }
    }

    private fun extractDailymotion(url: String): VideoAnalysisResult? {
        val vidId = extractDailymotionVideoId(url) ?: return null
        val options = mutableListOf<VideoQualityOption>()
        var title = "Dailymotion Video"
        var author = ""
        var durationSec = 0L
        var thumb: String? = null

        runCatching {
            val req = Request.Builder()
                .url("https://www.dailymotion.com/player/metadata/video/$vidId")
                .header("User-Agent", DESKTOP_UA)
                .build()
            shortClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val root = JSONObject(resp.body?.string().orEmpty())
                root.optString("title").takeIf { it.isNotBlank() }?.let { title = it }
                root.optJSONObject("owner")?.optString("screenname")?.takeIf { it.isNotBlank() }?.let { author = it }
                durationSec = root.optLong("duration", 0L)
                root.optString("thumbnail_url").takeIf { it.startsWith("http") }?.let { thumb = it }

                val qualities = root.optJSONObject("qualities") ?: return@use
                val keys = qualities.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val h = k.toIntOrNull() ?: continue
                    val arr = qualities.optJSONArray(k) ?: continue
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val type = item.optString("type")
                        val dlUrl = item.optString("url")
                        if (type.contains("mp4", true) && dlUrl.startsWith("http")) {
                            options.add(
                                VideoQualityOption(
                                    id = "dm_$h",
                                    label = "${resolutionBadge(h)} MP4",
                                    shortTag = "${h}p",
                                    height = h,
                                    qualityScore = h * 10,
                                    mimeType = "video/mp4",
                                    downloadUrl = dlUrl,
                                    referer = "https://www.dailymotion.com/",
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
                platform = MediaPlatform.WEB_VIDEO,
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

    private fun extractGenericHtmlMedia(url: String, platform: MediaPlatform): VideoAnalysisResult? {
        val options = mutableListOf<VideoQualityOption>()
        var title = "${platform.displayName} Video"
        var author = ""
        var thumb: String? = null
        val seen = LinkedHashSet<String>()

        for (ua in listOf(DESKTOP_UA, CRAWLER_UA)) {
            if (options.isNotEmpty()) break
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", ua)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .build()

            runCatching {
                shortClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val html = resp.body?.string().orEmpty()
                    if (html.isBlank()) return@use

                    extractMetaContent(html, "og:title")?.let { if (it.isNotBlank()) title = it }
                    if (title == "${platform.displayName} Video") {
                        Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                            .find(html)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { title = it }
                    }
                    extractMetaContent(html, "og:image")?.let { if (thumb == null) thumb = it }
                    extractMetaContent(html, "author")?.let { if (author.isBlank()) author = it }

                    extractAllMp4Urls(html).take(10).forEachIndexed { idx, cand ->
                        if (seen.add(cand)) {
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
                                    userAgent = ua,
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
            var activeOption = option
            var needsMux = !activeOption.audioMuxUrl.isNullOrBlank() && ext == "mp4"
            onProgress(
                VideoDownloadProgress(
                    active = true,
                    title = analysis.title,
                    qualityLabel = activeOption.label,
                    platform = analysis.platform,
                    progressFraction = 0.02f,
                    stageText = "Connecting to ${analysis.platform.displayName} server...",
                ),
            )

            val emitPrimaryProgress: (Long, Long) -> Unit = { downloaded, total ->
                val rawFrac = if (total > 0L) downloaded.toFloat() / total.toFloat() else 0.35f
                val scaled = if (needsMux) rawFrac * 0.72f else rawFrac * 0.96f
                onProgress(
                    VideoDownloadProgress(
                        active = true,
                        title = analysis.title,
                        qualityLabel = activeOption.label,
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

            val primaryBytes = try {
                downloadToFile(
                    url = activeOption.downloadUrl,
                    destFile = primaryTemp,
                    referer = activeOption.referer,
                    userAgent = activeOption.userAgent,
                    onChunk = emitPrimaryProgress,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (firstErr: Exception) {
                val msg = firstErr.message.orEmpty()
                val isBlocked = analysis.platform == MediaPlatform.YOUTUBE &&
                    ("HTTP 403" in msg || "HTTP 410" in msg)
                if (!isBlocked) throw firstErr

                onProgress(
                    VideoDownloadProgress(
                        active = true,
                        title = analysis.title,
                        qualityLabel = activeOption.label,
                        platform = analysis.platform,
                        progressFraction = 0.05f,
                        stageText = "Switching to backup HD server...",
                    ),
                )
                val fresh = extractYouTube(analysis.normalizedUrl)
                val candidates = fresh?.options.orEmpty()
                    .filter { it.isAudioOnly == activeOption.isAudioOnly && it.downloadUrl != activeOption.downloadUrl }
                    .sortedWith(
                        compareByDescending<VideoQualityOption> { it.height == activeOption.height }
                            .thenByDescending { it.height in 1..activeOption.height }
                            .thenByDescending { it.qualityScore },
                    )
                val working = candidates.firstOrNull { probeStreamAccessible(it.downloadUrl, it.userAgent, it.referer) }
                    ?: candidates.firstOrNull()
                    ?: throw firstErr
                activeOption = working
                needsMux = !activeOption.audioMuxUrl.isNullOrBlank() && ext == "mp4"
                downloadToFile(
                    url = activeOption.downloadUrl,
                    destFile = primaryTemp,
                    referer = activeOption.referer,
                    userAgent = activeOption.userAgent,
                    onChunk = emitPrimaryProgress,
                )
            }

            var outputFile = primaryTemp
            if (needsMux && activeOption.audioMuxUrl != null) {
                onProgress(
                    VideoDownloadProgress(
                        active = true,
                        title = analysis.title,
                        qualityLabel = activeOption.label,
                        platform = analysis.platform,
                        progressFraction = 0.75f,
                        downloadedBytes = primaryBytes,
                        totalBytes = activeOption.estimatedBytes,
                        stageText = "Downloading HD audio track...",
                    ),
                )
                val audioResult = runCatching {
                    downloadToFile(
                        url = activeOption.audioMuxUrl!!,
                        destFile = audioTemp,
                        referer = activeOption.referer,
                        userAgent = activeOption.userAgent,
                    ) { downloaded, total ->
                        val frac = 0.75f + (if (total > 0) (downloaded.toFloat() / total.toFloat()) * 0.16f else 0.08f)
                        onProgress(
                            VideoDownloadProgress(
                                active = true,
                                title = analysis.title,
                                qualityLabel = activeOption.label,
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
                            qualityLabel = activeOption.label,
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
                    qualityLabel = activeOption.label,
                    platform = analysis.platform,
                    progressFraction = 0.98f,
                    stageText = "Saving to Gallery (${if (activeOption.isAudioOnly) "Music/Diya Downloads" else "Movies/Diya Downloads"})...",
                ),
            )

            val savedUri = saveFileToDeviceMediaLibrary(
                context = context,
                sourceFile = outputFile,
                displayName = finalFileName,
                mimeType = activeOption.mimeType,
                isAudio = activeOption.isAudioOnly,
            )

            return@withContext DownloadedMediaItem(
                id = UUID.randomUUID().toString(),
                title = analysis.title,
                platform = analysis.platform.name,
                qualityLabel = activeOption.label,
                fileSizeBytes = outputFile.length(),
                mimeType = activeOption.mimeType,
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

    internal fun isYouTubeStreamUrl(url: String): Boolean {
        val low = url.lowercase()
        return low.contains("googlevideo.com") || low.contains("youtube.com/videoplayback")
    }

    internal fun parseContentRangeTotal(contentRange: String?): Long {
        if (contentRange.isNullOrBlank()) return -1L
        val afterSlash = contentRange.substringAfter('/', "").trim()
        return afterSlash.toLongOrNull()?.takeIf { it > 0L } ?: -1L
    }

    internal fun appendGoogleVideoRangeParam(url: String, start: Long, end: Long): String {
        if (!isYouTubeStreamUrl(url) || url.contains("range=")) return url
        val sep = if ('?' in url) '&' else '?'
        return "$url${sep}range=$start-$end"
    }

    private fun probeStreamAccessible(url: String, userAgent: String?, referer: String? = null): Boolean = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent ?: DESKTOP_UA)
            .header("Range", "bytes=0-1")
            .header("Accept", "*/*")
        if (!isYouTubeStreamUrl(url) && !referer.isNullOrBlank()) {
            req.header("Referer", referer)
        }
        shortClient.newCall(req.build()).execute().use { resp ->
            resp.code in listOf(200, 206)
        }
    }.getOrDefault(false)

    private suspend fun downloadToFile(
        url: String,
        destFile: File,
        referer: String?,
        userAgent: String?,
        onChunk: (Long, Long) -> Unit,
    ): Long {
        val isYt = isYouTubeStreamUrl(url)
        if (isYt) {
            // 1) Preferred for googlevideo.com: chunked Range download (4 MB chunks) with matching native UA and NO cookies
            val chunkResult = runCatching {
                downloadChunkedGoogleVideo(
                    url = url,
                    destFile = destFile,
                    userAgent = userAgent ?: DESKTOP_UA,
                    useQueryRange = false,
                    sendYouTubeOrigin = false,
                    onChunk = onChunk,
                )
            }
            if (chunkResult.isSuccess) return chunkResult.getOrThrow()
            val err1 = chunkResult.exceptionOrNull()
            if (err1 is CancellationException) throw err1

            // 2) Retry using &range=start-end query parameter + YouTube Origin/Referer headers
            val queryRangeResult = runCatching {
                downloadChunkedGoogleVideo(
                    url = url,
                    destFile = destFile,
                    userAgent = userAgent ?: DESKTOP_UA,
                    useQueryRange = true,
                    sendYouTubeOrigin = true,
                    onChunk = onChunk,
                )
            }
            if (queryRangeResult.isSuccess) return queryRangeResult.getOrThrow()
            val err2 = queryRangeResult.exceptionOrNull()
            if (err2 is CancellationException) throw err2

            // 3) Single-shot fallback with desktop UA + Origin/Referer
            return downloadSingleShotToFile(
                url = url,
                destFile = destFile,
                referer = "https://www.youtube.com/",
                userAgent = DESKTOP_UA,
                includeCookies = false,
                origin = "https://www.youtube.com",
                onChunk = onChunk,
            )
        }
        return downloadSingleShotToFile(
            url = url,
            destFile = destFile,
            referer = referer,
            userAgent = userAgent,
            includeCookies = true,
            origin = null,
            onChunk = onChunk,
        )
    }

    private suspend fun downloadChunkedGoogleVideo(
        url: String,
        destFile: File,
        userAgent: String,
        useQueryRange: Boolean,
        sendYouTubeOrigin: Boolean,
        onChunk: (Long, Long) -> Unit,
    ): Long {
        val ctx = currentCoroutineContext()
        val chunkSize = 4L * 1024L * 1024L // 4 MB chunks avoid YouTube CDN throttling / 403
        var offset = 0L
        var totalSize = -1L
        var lastEmit = 0L

        FileOutputStream(destFile).use { output ->
            while (totalSize < 0L || offset < totalSize) {
                ctx.ensureActive()
                val end = if (totalSize > 0L) (offset + chunkSize - 1L).coerceAtMost(totalSize - 1L) else offset + chunkSize - 1L
                val targetUrl = if (useQueryRange) appendGoogleVideoRangeParam(url, offset, end) else url
                val reqBuilder = Request.Builder()
                    .url(targetUrl)
                    .header("User-Agent", userAgent)
                    .header("Accept", "*/*")
                if (!useQueryRange) {
                    reqBuilder.header("Range", "bytes=$offset-$end")
                }
                if (sendYouTubeOrigin) {
                    reqBuilder.header("Origin", "https://www.youtube.com")
                    reqBuilder.header("Referer", "https://www.youtube.com/")
                }

                var chunkRead = 0L
                var serverSentFullBody = false
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Download failed (HTTP ${resp.code})")
                    }
                    val contentType = resp.header("Content-Type")?.lowercase().orEmpty()
                    if (contentType.contains("text/html") || contentType.contains("application/json")) {
                        throw IllegalStateException("Server returned a webpage instead of a video stream.")
                    }
                    val body = resp.body ?: throw IllegalStateException("Empty media stream")
                    val crTotal = parseContentRangeTotal(resp.header("Content-Range"))
                    if (crTotal > 0L) {
                        totalSize = crTotal
                    } else if (resp.code == 200 && offset == 0L) {
                        val cl = body.contentLength()
                        if (cl > 0L) totalSize = cl
                        serverSentFullBody = true
                    }

                    body.byteStream().use { input ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            ctx.ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            chunkRead += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 160L) {
                                lastEmit = now
                                onChunk(offset + chunkRead, totalSize)
                            }
                        }
                    }
                }
                offset += chunkRead
                if (chunkRead <= 0L) break
                if (serverSentFullBody) break
            }
            output.flush()
        }
        if (offset <= 0L) throw IllegalStateException("Downloaded file is empty")
        onChunk(offset, totalSize)
        return offset
    }

    private suspend fun downloadSingleShotToFile(
        url: String,
        destFile: File,
        referer: String?,
        userAgent: String?,
        includeCookies: Boolean,
        origin: String?,
        onChunk: (Long, Long) -> Unit,
    ): Long {
        val ctx = currentCoroutineContext()
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent ?: DESKTOP_UA)
            .header("Accept", "*/*")
        if (!origin.isNullOrBlank()) {
            reqBuilder.header("Origin", origin)
        }
        if (!referer.isNullOrBlank()) {
            reqBuilder.header("Referer", referer)
        }
        if (includeCookies) {
            val cookie = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
            if (!cookie.isNullOrBlank()) {
                reqBuilder.header("Cookie", cookie)
            }
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Download failed (HTTP ${resp.code})")
            }
            val contentType = resp.header("Content-Type")?.lowercase().orEmpty()
            if (contentType.contains("text/html") || contentType.contains("application/json")) {
                throw IllegalStateException("Server returned a webpage instead of a video stream. Try analyzing again.")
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
        shortClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) -1L else resp.header("Content-Length")?.toLongOrNull() ?: 1L
        }
    }.getOrDefault(-1L)

    private fun cleanTrailingUrlPunctuation(url: String): String =
        url.trim().trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}', '\'', '"')

    private fun cleanTitle(raw: String, platform: MediaPlatform): String {
        val trimmed = raw.trim()
        return if (trimmed.isBlank()) "${platform.displayName} Video" else trimmed
    }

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

    private fun resolutionBadge(height: Int): String = when {
        height >= 2160 -> "2160p 4K UHD"
        height >= 1440 -> "1440p 2K QHD"
        height >= 1080 -> "1080p Full HD"
        height >= 720 -> "720p HD"
        height >= 480 -> "480p SD"
        else -> "${height}p"
    }
}

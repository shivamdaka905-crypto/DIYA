package com.example.media

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.VideoQualityOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Offscreen Android WebView fallback sniffer that runs on the device's real network stack,
 * TLS fingerprint, JavaScript engine, and CookieManager session.
 *
 * Used only when direct OkHttp extractors cannot obtain a downloadable stream (for example,
 * JavaScript-rendered reels/videos on Instagram, Facebook, Threads, Pinterest, TikTok, X, or
 * arbitrary HTML5 video pages).
 */
object DiyaWebVideoSniffer {

    data class SniffedMediaResult(
        val title: String,
        val author: String,
        val thumbnailUrl: String?,
        val options: List<VideoQualityOption>,
    )

    private const val MOBILE_CHROME_UA =
        "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val EXCLUDED_EXTENSIONS = listOf(
        ".js", ".mjs", ".css", ".png", ".jpg", ".jpeg", ".webp", ".gif",
        ".svg", ".ico", ".woff", ".woff2", ".ttf", ".json", ".xml", ".html",
        ".m3u8", ".mpd", ".ts", ".m4s", ".vtt", ".srt",
    )

    private val VIDEO_HOST_HINTS = listOf(
        "cdninstagram.com",
        "fbcdn.net",
        "video.twimg.com",
        "v1.pinimg.com",
        "v.pinimg.com",
        "tiktokcdn",
        "byteoversea",
        "ibytedtos",
        "v.redd.it",
        "googlevideo.com",
        "vimeocdn.com",
        "dmcdn.net",
        "streamable",
    )

    private const val DOM_PROBE_JS = """
        (function() {
          try {
            var videos = [];
            var metaContent = function(sel) {
              var el = document.querySelector(sel);
              return el ? (el.getAttribute('content') || '') : '';
            };
            var title = metaContent("meta[property='og:title']") || document.title || '';
            var thumb = metaContent("meta[property='og:image']") || '';
            var author = metaContent("meta[name='author']") || '';

            var pushUrl = function(u, w, h) {
              if (!u || typeof u !== 'string') return;
              if (u.indexOf('http') !== 0) return;
              videos.push({ url: u, w: w || 0, h: h || 0 });
            };

            pushUrl(metaContent("meta[property='og:video:secure_url']"), 0, 0);
            pushUrl(metaContent("meta[property='og:video:url']"), 0, 0);
            pushUrl(metaContent("meta[property='og:video']"), 0, 0);
            pushUrl(metaContent("meta[name='twitter:player:stream']"), 0, 0);

            document.querySelectorAll('video').forEach(function(v) {
              try {
                v.muted = true;
                var p = v.play();
                if (p && p.catch) p.catch(function(){});
              } catch (_) {}
              pushUrl(v.currentSrc || '', v.videoWidth || 0, v.videoHeight || 0);
              pushUrl(v.src || '', v.videoWidth || 0, v.videoHeight || 0);
              v.querySelectorAll('source').forEach(function(s) {
                pushUrl(s.src || s.getAttribute('src') || '', v.videoWidth || 0, v.videoHeight || 0);
              });
            });

            document.querySelectorAll('script[type="application/ld+json"]').forEach(function(s) {
              try {
                var txt = s.textContent || '';
                var matches = txt.match(/https?:\/\/[^"'\s\\]+\.mp4[^"'\s\\]*/gi) || [];
                matches.forEach(function(u) { pushUrl(u, 0, 0); });
              } catch (_) {}
            });

            try {
              var entries = performance.getEntriesByType('resource') || [];
              entries.forEach(function(e) {
                if (!e || !e.name) return;
                var n = e.name;
                if (n.indexOf('.mp4') >= 0 || n.indexOf('mime=video') >= 0 || n.indexOf('videoplayback') >= 0) {
                  pushUrl(n, 0, 0);
                }
              });
            } catch (_) {}

            return JSON.stringify({ title: title, thumb: thumb, author: author, videos: videos });
          } catch (err) {
            return JSON.stringify({ title: '', thumb: '', author: '', videos: [] });
          }
        })();
    """

    private data class CandidateMedia(
        val url: String,
        val width: Int = 0,
        val height: Int = 0,
        val sourceRank: Int = 0,
    )

    suspend fun sniffVideoUrls(
        context: Context,
        candidatePageUrls: List<String>,
        timeoutPerUrlMs: Long = 8_500L,
    ): SniffedMediaResult? {
        if (candidatePageUrls.isEmpty()) return null
        val appContext = context.applicationContext ?: context
        for (pageUrl in candidatePageUrls.distinct().take(3)) {
            val found = runCatching {
                sniffSingleUrl(appContext, pageUrl, timeoutPerUrlMs)
            }.getOrNull()
            if (found != null && found.options.isNotEmpty()) {
                return found
            }
        }
        return null
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun sniffSingleUrl(
        context: Context,
        pageUrl: String,
        timeoutMs: Long,
    ): SniffedMediaResult? {
        val candidates = CopyOnWriteArrayList<CandidateMedia>()
        val titleRef = AtomicReference("")
        val authorRef = AtomicReference("")
        val thumbRef = AtomicReference<String?>(null)
        val pageFinished = AtomicBoolean(false)
        val webViewRef = AtomicReference<WebView?>(null)
        val mainHandler = Handler(Looper.getMainLooper())

        try {
            withContext(Dispatchers.Main.immediate) {
                val wv = WebView(context)
                wv.layoutParams = ViewGroup.LayoutParams(1080, 1920)
                wv.layout(0, 0, 1080, 1920)

                val cookieMgr = runCatching { CookieManager.getInstance() }.getOrNull()
                runCatching {
                    cookieMgr?.setAcceptCookie(true)
                    cookieMgr?.setAcceptThirdPartyCookies(wv, true)
                }

                wv.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    mediaPlaybackRequiresUserGesture = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    cacheMode = WebSettings.LOAD_DEFAULT
                    userAgentString = MOBILE_CHROME_UA
                }

                wv.webChromeClient = WebChromeClient()
                wv.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): WebResourceResponse? {
                        val reqUrl = request?.url?.toString().orEmpty()
                        if (isLikelyVideoStreamUrl(reqUrl)) {
                            addCandidate(candidates, reqUrl, sourceRank = 1)
                        }
                        return null
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        pageFinished.set(true)
                    }
                }

                webViewRef.set(wv)
                wv.loadUrl(pageUrl)
            }

            val startMs = System.currentTimeMillis()
            var nextProbeAt = startMs + 1_400L
            var firstHitAt = 0L

            while (System.currentTimeMillis() - startMs < timeoutMs) {
                val now = System.currentTimeMillis()
                if (pageFinished.get() || now >= nextProbeAt) {
                    nextProbeAt = now + 1_300L
                    withContext(Dispatchers.Main.immediate) {
                        val wv = webViewRef.get() ?: return@withContext
                        wv.evaluateJavascript(DOM_PROBE_JS) { rawResult ->
                            parseDomProbeResult(rawResult, candidates, titleRef, authorRef, thumbRef)
                        }
                    }
                }

                val hasGoodDirect = candidates.any { isNonFragmentMp4(it.url) }
                if (hasGoodDirect) {
                    if (firstHitAt == 0L) {
                        firstHitAt = now
                    } else if (now - firstHitAt >= 1_100L) {
                        break
                    }
                }

                delay(350L)
            }

            // One final flush of DOM inspection on main thread
            mainHandler.post {
                runCatching {
                    webViewRef.get()?.evaluateJavascript(DOM_PROBE_JS) { rawResult ->
                        parseDomProbeResult(rawResult, candidates, titleRef, authorRef, thumbRef)
                    }
                }
            }
            delay(250L)

            val bestList = selectBestCandidates(candidates)
            if (bestList.isEmpty()) return null

            val refererBase = runCatching {
                val uri = Uri.parse(pageUrl)
                "${uri.scheme ?: "https"}://${uri.host}/"
            }.getOrNull()

            val options = bestList.mapIndexed { idx, item ->
                val guessedHeight = when {
                    item.height > 0 -> item.height
                    item.width >= 1080 -> 1080
                    else -> Regex("""(2160|1440|1080|720|480|360)""")
                        .find(item.url)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 720
                }
                val isFragment = item.url.contains("bytestart=", ignoreCase = true) ||
                    item.url.contains("byteend=", ignoreCase = true)
                val badge = when {
                    guessedHeight >= 2160 -> "2160p 4K UHD"
                    guessedHeight >= 1440 -> "1440p 2K QHD"
                    guessedHeight >= 1080 -> "1080p Full HD"
                    guessedHeight >= 720 -> "720p HD"
                    guessedHeight >= 480 -> "480p SD"
                    else -> "${guessedHeight}p"
                }
                VideoQualityOption(
                    id = "sniff_${guessedHeight}_$idx",
                    label = if (item.width > 0 && item.height > 0) {
                        "$badge (${item.width}x${item.height})"
                    } else {
                        "$badge MP4"
                    },
                    shortTag = "${guessedHeight}p",
                    width = item.width,
                    height = guessedHeight,
                    qualityScore = guessedHeight * 10 + (if (isFragment) -200 else 50) + item.sourceRank * 10,
                    mimeType = if (item.url.contains(".webm", true)) "video/webm" else "video/mp4",
                    downloadUrl = item.url,
                    referer = refererBase ?: pageUrl,
                    userAgent = MOBILE_CHROME_UA,
                    hasAudioTrack = true,
                )
            }

            return SniffedMediaResult(
                title = titleRef.get().orEmpty().trim(),
                author = authorRef.get().orEmpty().trim(),
                thumbnailUrl = thumbRef.get()?.takeIf { it.startsWith("http") },
                options = options,
            )
        } finally {
            withContext(Dispatchers.Main.immediate) {
                webViewRef.getAndSet(null)?.let { wv ->
                    runCatching {
                        wv.stopLoading()
                        wv.webChromeClient = null
                        wv.loadUrl("about:blank")
                        wv.clearHistory()
                        wv.removeAllViews()
                        wv.destroy()
                    }
                }
            }
        }
    }

    private fun parseDomProbeResult(
        rawJsResult: String?,
        candidates: CopyOnWriteArrayList<CandidateMedia>,
        titleRef: AtomicReference<String>,
        authorRef: AtomicReference<String>,
        thumbRef: AtomicReference<String?>,
    ) {
        if (rawJsResult.isNullOrBlank() || rawJsResult == "null") return
        runCatching {
            val unquoted = if (rawJsResult.startsWith("\"") && rawJsResult.endsWith("\"")) {
                JSONObject("{\"v\":$rawJsResult}").getString("v")
            } else {
                rawJsResult
            }
            val obj = JSONObject(unquoted)
            val t = obj.optString("title").trim()
            if (t.isNotBlank() && titleRef.get().isBlank()) titleRef.set(t)
            val a = obj.optString("author").trim()
            if (a.isNotBlank() && authorRef.get().isBlank()) authorRef.set(a)
            val th = obj.optString("thumb").trim()
            if (th.startsWith("http") && thumbRef.get().isNullOrBlank()) thumbRef.set(th)

            val arr = obj.optJSONArray("videos") ?: return@runCatching
            for (i in 0 until arr.length()) {
                val v = arr.optJSONObject(i) ?: continue
                val u = v.optString("url")
                if (isLikelyVideoStreamUrl(u)) {
                    addCandidate(
                        candidates = candidates,
                        rawUrl = u,
                        width = v.optInt("w", 0),
                        height = v.optInt("h", 0),
                        sourceRank = 2,
                    )
                }
            }
        }
    }

    private fun addCandidate(
        candidates: CopyOnWriteArrayList<CandidateMedia>,
        rawUrl: String,
        width: Int = 0,
        height: Int = 0,
        sourceRank: Int = 0,
    ) {
        val clean = DiyaVideoDownloader.unescapeMediaUrl(rawUrl)
        if (!clean.startsWith("http", ignoreCase = true)) return
        if (candidates.any { it.url == clean }) return
        candidates.add(CandidateMedia(clean, width, height, sourceRank))
    }

    private fun selectBestCandidates(all: List<CandidateMedia>): List<CandidateMedia> {
        if (all.isEmpty()) return emptyList()
        val nonFragments = all.filter { isNonFragmentMp4(it.url) }
        val pool = if (nonFragments.isNotEmpty()) nonFragments else all
        return pool
            .distinctBy { it.url }
            .sortedWith(
                compareByDescending<CandidateMedia> { it.height }
                    .thenByDescending { it.width }
                    .thenByDescending { it.sourceRank }
                    .thenByDescending { !it.url.contains("audio", ignoreCase = true) },
            )
            .take(5)
    }

    private fun isNonFragmentMp4(url: String): Boolean {
        val lower = url.lowercase()
        if (lower.contains("bytestart=") || lower.contains("byteend=")) return false
        if (lower.contains("init.mp4") || lower.contains("_audio") || lower.contains("mime=audio")) return false
        return lower.contains(".mp4") || lower.contains(".webm") || lower.contains(".mov") || lower.contains("mime=video")
    }

    internal fun isLikelyVideoStreamUrl(rawUrl: String): Boolean {
        if (rawUrl.isBlank()) return false
        val lower = rawUrl.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        if (lower.contains("static.cdninstagram.com") ||
            lower.contains("static.xx.fbcdn.net") ||
            lower.contains("emoji") ||
            lower.contains("sprite") ||
            lower.contains("favicon") ||
            lower.contains("avatar")
        ) {
            return false
        }
        val pathOnly = lower.substringBefore('?').substringBefore('#')
        if (EXCLUDED_EXTENSIONS.any { pathOnly.endsWith(it) }) return false
        if (lower.contains(".m3u8") || lower.contains(".mpd")) return false
        if (lower.contains("mime=audio") || lower.contains("mime%3daudio")) return false

        val hasMediaExt = pathOnly.endsWith(".mp4") || pathOnly.endsWith(".webm") || pathOnly.endsWith(".mov") || pathOnly.endsWith(".m4v")
        val hasVideoQuery = lower.contains("mime=video") || lower.contains("mime%3dvideo") || lower.contains("videoplayback")
        val onVideoCdn = VIDEO_HOST_HINTS.any { lower.contains(it) } &&
            (lower.contains(".mp4") || lower.contains("/video/") || lower.contains("o1/v/t") || lower.contains("t16/f") || lower.contains("xpv_asset"))

        return hasMediaExt || hasVideoQuery || onVideoCdn
    }
}

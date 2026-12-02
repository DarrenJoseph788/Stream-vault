package com.example.data.remote

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.model.CustomHeaderConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap

enum class StreamKind {
    NONE,
    DIRECT_VIDEO,
    HLS_MANIFEST
}

data class ExtractedStream(
    val url: String,
    val isHls: Boolean,
    val headers: CustomHeaderConfig,
    val sourceLabel: String
)

object StreamUrlClassifier {

    private val AD_HOST_KEYWORDS = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googletagmanager.com",
        "google-analytics.com",
        "popads.net",
        "popcash.net",
        "propellerads",
        "adsterra",
        "adnxs.com",
        "mc.yandex.ru",
        "histats.com",
        "cloudflareinsights.com",
        "facebook.net",
        "scorecardresearch.com",
        "taboola.com",
        "outbrain.com",
        "exoclick",
        "juicyads",
        "trafficjunky"
    )

    private val NON_MEDIA_EXTENSIONS = listOf(
        ".js", ".mjs", ".css", ".png", ".jpg", ".jpeg", ".webp", ".gif",
        ".svg", ".woff", ".woff2", ".ttf", ".eot", ".ico", ".wasm",
        ".vtt", ".srt", ".ass", ".ts", ".m4s", ".aac", ".key"
    )

    private val DIRECT_VIDEO_EXTENSIONS = listOf(".mp4", ".m4v", ".webm", ".mov", ".mkv")

    fun isAdOrTrackerHost(rawHost: String?): Boolean {
        val host = rawHost?.lowercase().orEmpty()
        if (host.isEmpty()) return false
        return AD_HOST_KEYWORDS.any { marker -> host.contains(marker) }
    }

    fun isHeavySegmentOrAsset(rawUrl: String): Boolean {
        val path = rawUrl.toHttpUrlOrNull()?.encodedPath?.lowercase().orEmpty()
        return path.endsWith(".ts") ||
            path.endsWith(".m4s") ||
            path.endsWith(".png") ||
            path.endsWith(".jpg") ||
            path.endsWith(".jpeg") ||
            path.endsWith(".webp") ||
            path.endsWith(".gif")
    }

    fun classifyStreamUrl(rawUrl: String): StreamKind {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return StreamKind.NONE
        val parsed = trimmed.toHttpUrlOrNull() ?: return StreamKind.NONE
        if (isAdOrTrackerHost(parsed.host)) return StreamKind.NONE

        val lowerPath = parsed.encodedPath.lowercase()
        val lowerFull = trimmed.lowercase()

        if (lowerPath.endsWith(".m3u8") ||
            lowerFull.contains(".m3u8?") ||
            lowerFull.contains(".m3u8&") ||
            lowerFull.contains("/master.m3u8") ||
            lowerFull.contains("/playlist.m3u8") ||
            lowerFull.contains("/index.m3u8")
        ) {
            return StreamKind.HLS_MANIFEST
        }

        if (DIRECT_VIDEO_EXTENSIONS.any { lowerPath.endsWith(it) } ||
            lowerFull.contains(".mp4?") ||
            lowerFull.contains("mime=video/mp4") ||
            lowerFull.contains("mime=video%2fmp4")
        ) {
            return StreamKind.DIRECT_VIDEO
        }

        if (NON_MEDIA_EXTENSIONS.any { lowerPath.endsWith(it) }) {
            return StreamKind.NONE
        }

        return StreamKind.NONE
    }
}

object ResolvedStreamCache {
    private const val CACHE_TTL_MS = 30 * 60 * 1000L

    private data class CacheEntry(
        val stream: ExtractedStream,
        val cachedAtMs: Long
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    private fun buildKey(
        mediaType: String,
        tmdbId: Int,
        season: Int?,
        episode: Int?
    ): String {
        val normType = mediaType.lowercase()
        return if (normType == "tv") {
            "tv:$tmdbId:${season ?: 1}:${episode ?: 1}"
        } else {
            "movie:$tmdbId"
        }
    }

    fun get(
        mediaType: String,
        tmdbId: Int,
        season: Int? = null,
        episode: Int? = null
    ): ExtractedStream? {
        val key = buildKey(mediaType, tmdbId, season, episode)
        val entry = cache[key] ?: return null
        if (System.currentTimeMillis() - entry.cachedAtMs > CACHE_TTL_MS) {
            cache.remove(key)
            return null
        }
        return entry.stream
    }

    fun put(
        mediaType: String,
        tmdbId: Int,
        season: Int? = null,
        episode: Int? = null,
        stream: ExtractedStream
    ) {
        val key = buildKey(mediaType, tmdbId, season, episode)
        val existing = cache[key]
        // Keep an already-cached direct MP4 over an HLS playlist when both arrive for the same item
        if (existing != null &&
            System.currentTimeMillis() - existing.cachedAtMs < CACHE_TTL_MS &&
            !existing.stream.isHls &&
            stream.isHls
        ) {
            return
        }
        cache[key] = CacheEntry(stream = stream, cachedAtMs = System.currentTimeMillis())
    }

    fun recordIfMediaUrl(
        mediaType: String,
        tmdbId: Int,
        season: Int?,
        episode: Int?,
        rawUrl: String,
        requestHeaders: Map<String, String>?,
        fallbackReferer: String,
        sourceLabel: String
    ): ExtractedStream? {
        val kind = StreamUrlClassifier.classifyStreamUrl(rawUrl)
        if (kind == StreamKind.NONE) return null

        val headers = buildHeadersFromCapture(
            rawUrl = rawUrl,
            requestHeaders = requestHeaders,
            fallbackReferer = fallbackReferer
        )
        val extracted = ExtractedStream(
            url = rawUrl.trim(),
            isHls = (kind == StreamKind.HLS_MANIFEST),
            headers = headers,
            sourceLabel = sourceLabel
        )
        put(mediaType, tmdbId, season, episode, extracted)
        return extracted
    }

    fun buildHeadersFromCapture(
        rawUrl: String,
        requestHeaders: Map<String, String>?,
        fallbackReferer: String
    ): CustomHeaderConfig {
        val referer = findHeaderCaseInsensitive(requestHeaders, "Referer")
            ?.ifBlank { null }
            ?: fallbackReferer
        val origin = findHeaderCaseInsensitive(requestHeaders, "Origin")
            ?.ifBlank { null }
            ?: referer.toHttpUrlOrNull()?.let { "${it.scheme}://${it.host}" }.orEmpty()
        val userAgent = findHeaderCaseInsensitive(requestHeaders, "User-Agent")
            ?.ifBlank { null }
            ?: CustomHeaderConfig.MOBILE_CHROME_UA
        val cookie = runCatching { CookieManager.getInstance().getCookie(rawUrl).orEmpty() }.getOrDefault("")

        val extraLines = buildList {
            add("Accept: */*")
            if (origin.isNotBlank()) add("Origin: $origin")
            if (cookie.isNotBlank()) add("Cookie: $cookie")
        }.joinToString("\n")

        return CustomHeaderConfig(
            referer = referer,
            userAgent = userAgent,
            extraHeadersRaw = extraLines
        )
    }

    private fun findHeaderCaseInsensitive(
        headers: Map<String, String>?,
        targetKey: String
    ): String? {
        if (headers == null) return null
        return headers.entries.firstOrNull { it.key.equals(targetKey, ignoreCase = true) }?.value
    }
}

class WebViewStreamExtractor(private val appContext: Context) {

    suspend fun extractStream(
        embedTargets: List<Pair<String, String>>,
        perServerTimeoutMs: Long = 13_000L
    ): ExtractedStream? {
        for ((sourceLabel, embedUrl) in embedTargets) {
            val extracted = extractFromSingleUrl(
                embedUrl = embedUrl,
                sourceLabel = sourceLabel,
                timeoutMs = perServerTimeoutMs
            )
            if (extracted != null) {
                Log.i(TAG, "Extracted ${if (extracted.isHls) "HLS" else "MP4"} from $sourceLabel: ${extracted.url}")
                return extracted
            }
        }
        return null
    }

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    private suspend fun extractFromSingleUrl(
        embedUrl: String,
        sourceLabel: String,
        timeoutMs: Long
    ): ExtractedStream? = withContext(Dispatchers.Main) {
        val resultDeferred = CompletableDeferred<ExtractedStream?>()
        val mainHandler = Handler(Looper.getMainLooper())
        var bestHlsCandidate: ExtractedStream? = null
        var pendingHlsCommit: Runnable? = null
        var webView: WebView? = null
        var cleanedUp = false

        fun finishWith(stream: ExtractedStream?) {
            pendingHlsCommit?.let { mainHandler.removeCallbacks(it) }
            pendingHlsCommit = null
            if (!resultDeferred.isCompleted) {
                resultDeferred.complete(stream)
            }
        }

        fun submitCandidate(candidateUrl: String, reqHeaders: Map<String, String>?, docReferer: String?) {
            val kind = StreamUrlClassifier.classifyStreamUrl(candidateUrl)
            if (kind == StreamKind.NONE || resultDeferred.isCompleted) return

            val referer = docReferer?.takeIf { it.startsWith("http") } ?: embedUrl
            val candidate = ExtractedStream(
                url = candidateUrl.trim(),
                isHls = (kind == StreamKind.HLS_MANIFEST),
                headers = ResolvedStreamCache.buildHeadersFromCapture(
                    rawUrl = candidateUrl,
                    requestHeaders = reqHeaders,
                    fallbackReferer = referer
                ),
                sourceLabel = "$sourceLabel stream"
            )

            if (!candidate.isHls) {
                // Direct MP4 takes immediate priority
                finishWith(candidate)
                return
            }

            val lowerUrl = candidate.url.lowercase()
            val isMaster = lowerUrl.contains("master") || lowerUrl.contains("playlist")
            if (bestHlsCandidate == null || isMaster) {
                bestHlsCandidate = candidate
            }

            if (isMaster) {
                // Wait briefly in case a direct MP4 follows, otherwise commit master playlist
                pendingHlsCommit?.let { mainHandler.removeCallbacks(it) }
                val commitRunnable = Runnable { finishWith(bestHlsCandidate) }
                pendingHlsCommit = commitRunnable
                mainHandler.postDelayed(commitRunnable, 450L)
            } else if (pendingHlsCommit == null) {
                val commitRunnable = Runnable { finishWith(bestHlsCandidate) }
                pendingHlsCommit = commitRunnable
                mainHandler.postDelayed(commitRunnable, 1100L)
            }
        }

        fun cleanupWebView() {
            if (cleanedUp) return
            cleanedUp = true
            pendingHlsCommit?.let { mainHandler.removeCallbacks(it) }
            pendingHlsCommit = null
            webView?.let { wv ->
                runCatching {
                    wv.stopLoading()
                    wv.onPause()
                    wv.removeJavascriptInterface("SvtvStreamBridge")
                    wv.removeAllViews()
                    wv.destroy()
                }
            }
            webView = null
        }

        try {
            val wv = WebView(appContext).apply {
                measure(
                    View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY)
                )
                layout(0, 0, 1280, 720)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
                }
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.loadsImagesAutomatically = false
                settings.blockNetworkImage = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mediaPlaybackRequiresUserGesture = false
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                settings.userAgentString = CustomHeaderConfig.MOBILE_CHROME_UA
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

                addJavascriptInterface(
                    ExtractorJsBridge { foundUrl, pageReferer ->
                        mainHandler.post {
                            submitCandidate(foundUrl, null, pageReferer)
                        }
                    },
                    "SvtvStreamBridge"
                )

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val reqUri = request?.url ?: return false
                        val scheme = reqUri.scheme?.lowercase().orEmpty()
                        if (scheme != "http" && scheme != "https") return true
                        if (StreamUrlClassifier.isAdOrTrackerHost(reqUri.host)) return true
                        if (request.isForMainFrame) {
                            val targetHost = reqUri.host?.lowercase().orEmpty()
                            val embedHost = embedUrl.toHttpUrlOrNull()?.host?.lowercase().orEmpty()
                            if (embedHost.isNotEmpty() &&
                                targetHost != embedHost &&
                                !targetHost.endsWith(".$embedHost")
                            ) {
                                return true
                            }
                        }
                        return false
                    }

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val reqUrl = request?.url?.toString().orEmpty()
                        if (reqUrl.isNotEmpty()) {
                            val host = request?.url?.host
                            if (StreamUrlClassifier.isAdOrTrackerHost(host)) {
                                return WebResourceResponse(
                                    "text/plain",
                                    "utf-8",
                                    ByteArrayInputStream(ByteArray(0))
                                )
                            }
                            if (StreamUrlClassifier.classifyStreamUrl(reqUrl) != StreamKind.NONE) {
                                val headersCopy = request?.requestHeaders?.toMap()
                                mainHandler.post {
                                    submitCandidate(reqUrl, headersCopy, embedUrl)
                                }
                            } else if (StreamUrlClassifier.isHeavySegmentOrAsset(reqUrl)) {
                                // Prevent offscreen extractor from downloading/decoding heavy video chunks or images
                                return WebResourceResponse(
                                    "application/octet-stream",
                                    null,
                                    ByteArrayInputStream(ByteArray(0))
                                )
                            }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        super.onPageStarted(view, url, favicon)
                        view?.evaluateJavascript(EXTRACTOR_SNIFFER_JS, null)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        view?.evaluateJavascript(EXTRACTOR_SNIFFER_JS, null)
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?
                    ): Boolean {
                        Log.w(TAG, "Extractor WebView renderer exited for $sourceLabel (didCrash=${detail?.didCrash()})")
                        cleanedUp = true
                        runCatching { view?.destroy() }
                        webView = null
                        finishWith(bestHlsCandidate)
                        return true
                    }
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        super.onProgressChanged(view, newProgress)
                        if (newProgress == 100) {
                            view?.evaluateJavascript(EXTRACTOR_SNIFFER_JS, null)
                        }
                    }

                    override fun onPermissionRequest(request: android.webkit.PermissionRequest?) {
                        request?.deny()
                    }
                }
            }

            webView = wv
            wv.onResume()
            wv.loadUrl(embedUrl)

            withTimeoutOrNull(timeoutMs) {
                resultDeferred.await()
            } ?: bestHlsCandidate
        } catch (e: Exception) {
            Log.w(TAG, "Extractor error for $sourceLabel: ${e.message}")
            bestHlsCandidate
        } finally {
            cleanupWebView()
        }
    }

    private class ExtractorJsBridge(
        private val onUrl: (String, String?) -> Unit
    ) {
        @JavascriptInterface
        fun onCandidateUrl(url: String?, pageReferer: String?) {
            if (!url.isNullOrBlank()) {
                onUrl(url, pageReferer)
            }
        }
    }

    companion object {
        private const val TAG = "SVTVStreamExtractor"

        private const val EXTRACTOR_SNIFFER_JS = """
            (function() {
              if (typeof document === 'undefined') return;
              try { window.open = function() { return null; }; } catch (e) {}

              if (!window.__svtvEmeGuarded && typeof navigator !== 'undefined' && navigator.requestMediaKeySystemAccess) {
                window.__svtvEmeGuarded = true;
                try {
                  navigator.requestMediaKeySystemAccess = function() {
                    return Promise.reject(new DOMException('Unsupported keySystem', 'NotSupportedError'));
                  };
                } catch (e) {}
              }

              function report(u) {
                try {
                  if (typeof u === 'string' && u.indexOf('https://') === 0 && typeof SvtvStreamBridge !== 'undefined') {
                    SvtvStreamBridge.onCandidateUrl(u, location.href);
                  }
                } catch (e) {}
              }

              if (!window.__svtvSnifferHooked) {
                window.__svtvSnifferHooked = true;

                if (typeof window.fetch === 'function') {
                  var origFetch = window.fetch;
                  window.fetch = function(input) {
                    try {
                      var url = (typeof input === 'string') ? input : (input && input.url);
                      if (url) report(url);
                    } catch (e) {}
                    return origFetch.apply(this, arguments);
                  };
                }

                if (typeof XMLHttpRequest !== 'undefined') {
                  var origOpen = XMLHttpRequest.prototype.open;
                  XMLHttpRequest.prototype.open = function(method, url) {
                    try { if (url) report(String(url)); } catch (e) {}
                    return origOpen.apply(this, arguments);
                  };
                }
              }

              function scanDomAndClickPlay() {
                try {
                  var videos = document.querySelectorAll('video, source');
                  for (var i = 0; i < videos.length; i++) {
                    var v = videos[i];
                    if (v.currentSrc) report(v.currentSrc);
                    if (v.src) report(v.src);
                    if (v.muted !== undefined && !v.muted) v.muted = true;
                    if (v.pause && !v.paused) {
                      try { v.pause(); } catch (e) {}
                    }
                  }
                  if (!window.__svtvExtractorClicked) {
                    var btns = document.querySelectorAll(
                      '.vjs-big-play-button, .plyr__control--overlaid, .jw-icon-display, button[aria-label*="Play" i], [role="button"][aria-label*="Play" i], #play, .play-button'
                    );
                    for (var b = 0; b < btns.length; b++) {
                      var btn = btns[b];
                      if (btn && btn.offsetParent !== null) {
                        window.__svtvExtractorClicked = true;
                        try { btn.click(); } catch (e) {}
                        break;
                      }
                    }
                  }
                } catch (e) {}
              }

              scanDomAndClickPlay();
              if (!window.__svtvSniffTimer) {
                var count = 0;
                window.__svtvSniffTimer = setInterval(function() {
                  count++;
                  scanDomAndClickPlay();
                  if (count >= 12) {
                    clearInterval(window.__svtvSniffTimer);
                    window.__svtvSniffTimer = null;
                  }
                }, 650);
              }
            })();
        """
    }
}

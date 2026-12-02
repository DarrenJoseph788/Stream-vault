package com.example.data.remote

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import android.webkit.PermissionRequest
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

enum class StreamKind {
    DIRECT_VIDEO,
    HLS_MANIFEST,
    NONE
}

data class ExtractedStreamCandidate(
    val streamUrl: String,
    val kind: StreamKind,
    val headers: CustomHeaderConfig
)

object StreamUrlClassifier {

    private val AD_OR_ANALYTICS_HOSTS = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "google-analytics.com",
        "googletagmanager.com",
        "facebook.net",
        "popads.net",
        "adsterra",
        "propellerads",
        "exoclick",
        "histats.com",
        "mc.yandex.ru",
        "cloudflareinsights.com",
        "juicyads",
        "chaturbate"
    )

    private val NON_STREAM_EXTENSIONS = listOf(
        ".ts", ".m4s", ".aac", ".vtt", ".srt",
        ".png", ".jpg", ".jpeg", ".webp", ".gif", ".svg",
        ".woff", ".woff2", ".css", ".js", ".html", ".htm", ".json"
    )

    fun classifyStreamUrl(rawUrl: String?): StreamKind {
        val url = rawUrl.orEmpty().trim()
        if (!url.startsWith("https://", ignoreCase = true) &&
            !url.startsWith("http://", ignoreCase = true)
        ) {
            return StreamKind.NONE
        }
        val lower = url.lowercase()
        val host = runCatching { Uri.parse(url).host.orEmpty().lowercase() }.getOrDefault("")
        if (AD_OR_ANALYTICS_HOSTS.any { bad -> host.contains(bad) || lower.contains(bad) }) {
            return StreamKind.NONE
        }

        val pathNoQuery = lower.substringBefore('?').substringBefore('#')
        if (NON_STREAM_EXTENSIONS.any { ext -> pathNoQuery.endsWith(ext) }) {
            return StreamKind.NONE
        }

        if (pathNoQuery.endsWith(".m3u8") ||
            lower.contains(".m3u8?") ||
            lower.contains(".m3u8&")
        ) {
            return StreamKind.HLS_MANIFEST
        }

        if (pathNoQuery.endsWith(".mp4") ||
            pathNoQuery.endsWith(".m4v") ||
            pathNoQuery.endsWith(".mkv") ||
            pathNoQuery.endsWith(".webm") ||
            pathNoQuery.endsWith(".mov") ||
            lower.contains(".mp4?") ||
            lower.contains(".mp4&")
        ) {
            return StreamKind.DIRECT_VIDEO
        }

        return StreamKind.NONE
    }
}

class WebViewStreamExtractor(private val context: Context) {

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun extractStreamFromEmbed(
        embedUrl: String,
        refererOrigin: String,
        timeoutMs: Long = 14_000L
    ): ExtractedStreamCandidate? {
        val resultDeferred = CompletableDeferred<ExtractedStreamCandidate?>()
        val mainHandler = Handler(Looper.getMainLooper())
        var webView: WebView? = null

        val timeoutRunnable = Runnable {
            if (!resultDeferred.isCompleted) {
                resultDeferred.complete(null)
            }
        }

        withContext(Dispatchers.Main) {
            try {
                val created = WebView(context.applicationContext).apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                    }
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    settings.userAgentString = CustomHeaderConfig.MOBILE_CHROME_UA
                    settings.setSupportMultipleWindows(false)
                    settings.javaScriptCanOpenWindowsAutomatically = false
                }
                webView = created

                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(created, true)

                val initialReferer = refererOrigin.ifBlank { embedUrl }

                created.webChromeClient = object : WebChromeClient() {
                    override fun onPermissionRequest(request: PermissionRequest?) {
                        // Deny protected-media / DRM factory requests in background extraction
                        request?.deny()
                    }
                }

                created.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val reqUrl = request?.url?.toString().orEmpty()
                        val kind = StreamUrlClassifier.classifyStreamUrl(reqUrl)
                        if (kind != StreamKind.NONE && !resultDeferred.isCompleted) {
                            val reqHeaders = request?.requestHeaders.orEmpty()
                            val capturedReferer = reqHeaders["Referer"]
                                ?: reqHeaders["referer"]
                                ?: initialReferer
                            val capturedUa = reqHeaders["User-Agent"]
                                ?: reqHeaders["user-agent"]
                                ?: CustomHeaderConfig.MOBILE_CHROME_UA
                            val cookieHeader = runCatching {
                                CookieManager.getInstance().getCookie(reqUrl)
                                    ?: CookieManager.getInstance().getCookie(embedUrl)
                            }.getOrNull().orEmpty()

                            val extraLines = buildList {
                                val origin = reqHeaders["Origin"] ?: reqHeaders["origin"]
                                if (!origin.isNullOrBlank()) {
                                    add("Origin: $origin")
                                } else {
                                    val refUri = runCatching { Uri.parse(capturedReferer) }.getOrNull()
                                    if (refUri != null && !refUri.scheme.isNullOrBlank() && !refUri.host.isNullOrBlank()) {
                                        add("Origin: ${refUri.scheme}://${refUri.host}")
                                    }
                                }
                                if (cookieHeader.isNotBlank()) {
                                    add("Cookie: $cookieHeader")
                                }
                            }.joinToString("\n")

                            Log.i(TAG, "Intercepted stream ($kind): $reqUrl")
                            resultDeferred.complete(
                                ExtractedStreamCandidate(
                                    streamUrl = reqUrl,
                                    kind = kind,
                                    headers = CustomHeaderConfig(
                                        referer = capturedReferer,
                                        userAgent = capturedUa,
                                        extraHeadersRaw = extraLines
                                    )
                                )
                            )
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val nextUrl = request?.url?.toString().orEmpty()
                        val host = runCatching { Uri.parse(nextUrl).host.orEmpty().lowercase() }.getOrDefault("")
                        val embedHost = runCatching { Uri.parse(embedUrl).host.orEmpty().lowercase() }.getOrDefault("")
                        // Block popups/redirects to unrelated ad domains
                        return host.isNotEmpty() &&
                            embedHost.isNotEmpty() &&
                            !host.endsWith(embedHost) &&
                            !host.contains("vidlink") &&
                            !host.contains("vidsrc") &&
                            !host.contains("embed")
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        // Nudge HTML5 players that wait for a click/tap to request the stream manifest
                        view?.evaluateJavascript(
                            """
                            (function() {
                              try {
                                var btn = document.querySelector('button, .play, [aria-label*="Play" i], .vjs-big-play-button');
                                if (btn) btn.click();
                                var vids = document.querySelectorAll('video');
                                for (var i = 0; i < vids.length; i++) {
                                  if (vids[i].src && vids[i].src.indexOf('http') === 0) {
                                    return vids[i].src;
                                  }
                                  vids[i].muted = true;
                                  vids[i].play().catch(function(){});
                                }
                              } catch (e) {}
                              return "";
                            })();
                            """.trimIndent()
                        ) { jsResult ->
                            val cleaned = jsResult?.trim('"').orEmpty()
                            val kind = StreamUrlClassifier.classifyStreamUrl(cleaned)
                            if (kind != StreamKind.NONE && !resultDeferred.isCompleted) {
                                resultDeferred.complete(
                                    ExtractedStreamCandidate(
                                        streamUrl = cleaned,
                                        kind = kind,
                                        headers = CustomHeaderConfig(
                                            referer = initialReferer,
                                            userAgent = CustomHeaderConfig.MOBILE_CHROME_UA
                                        )
                                    )
                                )
                            }
                        }
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?
                    ): Boolean {
                        Log.w(TAG, "Background extractor WebView renderer terminated (didCrash=${detail?.didCrash()})")
                        if (!resultDeferred.isCompleted) {
                            resultDeferred.complete(null)
                        }
                        return true
                    }
                }

                mainHandler.postDelayed(timeoutRunnable, timeoutMs)
                created.loadUrl(embedUrl, mapOf("Referer" to initialReferer))
            } catch (e: Exception) {
                Log.w(TAG, "Failed to initialize WebViewStreamExtractor", e)
                if (!resultDeferred.isCompleted) {
                    resultDeferred.complete(null)
                }
            }
        }

        val extracted = withTimeoutOrNull(timeoutMs + 500L) {
            resultDeferred.await()
        }

        withContext(Dispatchers.Main) {
            mainHandler.removeCallbacks(timeoutRunnable)
            webView?.apply {
                stopLoading()
                webChromeClient = null
                loadUrl("about:blank")
                destroy()
            }
            webView = null
        }

        return extracted
    }

    companion object {
        private const val TAG = "SVTVStreamExtractor"
    }
}

package com.example.data.remote

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.data.model.CustomHeaderConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.util.concurrent.TimeUnit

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
        "chaturbate",
        "acscdn.com",
        "alwingulla.com",
        "onclkds.com",
        "onclickalgo",
        "popcash",
        "hilltopads",
        "clickadu",
        "monetag",
        "pubfuture",
        "adnxs.com",
        "taboola.com",
        "outbrain.com",
        "mgid.com"
    )

    private val NON_STREAM_EXTENSIONS = listOf(
        ".ts", ".m4s", ".aac", ".vtt", ".srt",
        ".png", ".jpg", ".jpeg", ".webp", ".gif", ".svg",
        ".woff", ".woff2", ".css", ".js", ".html", ".htm", ".json"
    )

    fun isBlockedAdHost(rawUrl: String?): Boolean {
        val url = rawUrl.orEmpty().trim()
        if (url.isEmpty()) return false
        val lower = url.lowercase()
        val host = runCatching { Uri.parse(url).host.orEmpty().lowercase() }.getOrDefault("")
        return AD_OR_ANALYTICS_HOSTS.any { bad -> host.contains(bad) || lower.contains(bad) }
    }

    fun classifyStreamUrl(rawUrl: String?): StreamKind {
        val url = rawUrl.orEmpty().trim()
        if (!url.startsWith("https://", ignoreCase = true) &&
            !url.startsWith("http://", ignoreCase = true)
        ) {
            return StreamKind.NONE
        }
        if (isBlockedAdHost(url)) {
            return StreamKind.NONE
        }

        val lower = url.lowercase()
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

/**
 * Pure OkHttp background stream resolver for embed URLs.
 * Never creates offscreen/detached WebView instances, avoiding Chromium renderer process crashes.
 */
class WebViewStreamExtractor(@Suppress("UNUSED_PARAMETER") context: Context) {

    private val probeClient = TmdbClient.downloadOkHttp.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun extractStreamFromEmbed(
        embedUrl: String,
        refererOrigin: String,
        @Suppress("UNUSED_PARAMETER") timeoutMs: Long = 10_000L
    ): ExtractedStreamCandidate? = withContext(Dispatchers.IO) {
        val initialReferer = refererOrigin.ifBlank { embedUrl }
        val directCandidate = inspectEndpoint(embedUrl, initialReferer, depth = 0)
        if (directCandidate != null) {
            Log.i(TAG, "Resolved stream via OkHttp (${directCandidate.kind}): ${directCandidate.streamUrl}")
        }
        directCandidate
    }

    private fun inspectEndpoint(
        targetUrl: String,
        referer: String,
        depth: Int
    ): ExtractedStreamCandidate? {
        if (depth > 1 || !targetUrl.startsWith("https://", ignoreCase = true)) {
            return null
        }

        val headers = CustomHeaderConfig(
            referer = referer,
            userAgent = CustomHeaderConfig.MOBILE_CHROME_UA
        )

        return runCatching {
            val request = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", CustomHeaderConfig.MOBILE_CHROME_UA)
                .header("Referer", referer)
                .header("Accept", "text/html,application/xhtml+xml,application/json,*/*")
                .get()
                .build()

            probeClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null

                val finalUrl = response.request.url.toString()
                val contentType = response.header("Content-Type")
                val finalUrlKind = StreamUrlClassifier.classifyStreamUrl(finalUrl)
                if (finalUrlKind != StreamKind.NONE &&
                    MediaStreamResolver.isMediaContentType(contentType, finalUrl)
                ) {
                    return@use ExtractedStreamCandidate(
                        streamUrl = finalUrl,
                        kind = finalUrlKind,
                        headers = headers
                    )
                }

                val body = response.body ?: return@use null
                val rawText = body.charStream().use { reader ->
                    val buffer = CharArray(MAX_SCAN_CHARS)
                    val read = reader.read(buffer)
                    if (read > 0) String(buffer, 0, read) else ""
                }
                if (rawText.isBlank()) return@use null

                val unescaped = rawText.replace("\\/", "/")
                val match = MEDIA_URL_REGEX.findAll(unescaped)
                    .map { it.value.trimEnd('"', '\'', '\\', ')', ',', ';') }
                    .firstOrNull { candidate ->
                        StreamUrlClassifier.classifyStreamUrl(candidate) != StreamKind.NONE &&
                            MediaStreamResolver.isValidDirectMediaUrl(candidate)
                    }

                if (match != null) {
                    val kind = StreamUrlClassifier.classifyStreamUrl(match)
                    return@use ExtractedStreamCandidate(
                        streamUrl = match,
                        kind = kind,
                        headers = headers
                    )
                }

                if (depth == 0) {
                    val iframeUrl = IFRAME_SRC_REGEX.find(unescaped)?.groupValues?.getOrNull(1)?.trim()
                    if (!iframeUrl.isNullOrBlank() &&
                        iframeUrl.startsWith("https://", ignoreCase = true) &&
                        !StreamUrlClassifier.isBlockedAdHost(iframeUrl)
                    ) {
                        return@use inspectEndpoint(iframeUrl, referer = finalUrl, depth = 1)
                    }
                }
                null
            }
        }.getOrNull()
    }

    companion object {
        private const val TAG = "SVTVStreamExtractor"
        private const val MAX_SCAN_CHARS = 512 * 1024
        private val MEDIA_URL_REGEX =
            Regex("""https://[^\s"'<>\\]+?\.(?:mp4|m3u8)(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
        private val IFRAME_SRC_REGEX =
            Regex("""<iframe[^>]+src=["'](https://[^"']+)["']""", RegexOption.IGNORE_CASE)
    }
}

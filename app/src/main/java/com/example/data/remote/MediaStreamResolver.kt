package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.data.local.SettingsDataStore
import com.example.data.model.CustomHeaderConfig
import com.example.data.model.DownloadQuality
import com.example.data.model.SampleStreamCatalog
import com.example.data.model.StreamServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed class StreamResolutionResult {
    data class Available(
        val url: String,
        val headers: CustomHeaderConfig = CustomHeaderConfig(
            userAgent = CustomHeaderConfig.MOBILE_CHROME_UA,
            extraHeadersRaw = "Accept: video/mp4,video/*;q=0.9,*/*;q=0.5"
        ),
        val sourceLabel: String = "Direct MP4 stream",
        val isHls: Boolean = false
    ) : StreamResolutionResult()

    data class Unavailable(
        val reason: String = DEFAULT_UNAVAILABLE_MESSAGE
    ) : StreamResolutionResult()

    companion object {
        const val DEFAULT_UNAVAILABLE_MESSAGE = "Offline download unavailable for this title"
    }
}

data class MediaStreamLookupKey(
    val mediaType: String,
    val tmdbId: Int,
    val season: Int? = null,
    val episode: Int? = null,
    val quality: DownloadQuality = DownloadQuality.HD_720
)

class MediaStreamResolver(
    private val settingsDataStore: SettingsDataStore,
    private val appContext: Context? = null,
    private val httpClient: OkHttpClient = TmdbClient.downloadOkHttp
) {

    private val probeClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val webViewExtractor: WebViewStreamExtractor? by lazy {
        appContext?.let { WebViewStreamExtractor(it.applicationContext) }
    }

    suspend fun resolveStream(
        tmdbId: Int,
        mediaType: String,
        season: Int? = null,
        episode: Int? = null,
        quality: DownloadQuality = DownloadQuality.HD_720,
        explicitUrlHint: String? = null
    ): StreamResolutionResult = withContext(Dispatchers.IO) {
        val normType = mediaType.lowercase()
        val lookupKey = MediaStreamLookupKey(
            mediaType = normType,
            tmdbId = tmdbId,
            season = season,
            episode = episode,
            quality = quality
        )

        val candidates = mutableListOf<StreamCandidate>()

        val hint = explicitUrlHint?.trim().orEmpty()
        if (hint.isNotEmpty() && isValidDirectMediaUrl(hint)) {
            val hintIsHls = StreamUrlClassifier.classifyStreamUrl(hint) == StreamKind.HLS_MANIFEST
            candidates.add(
                StreamCandidate(
                    url = hint,
                    headers = defaultMediaHeaders(),
                    isHls = hintIsHls
                )
            )
        }

        ResolvedStreamCache.get(normType, tmdbId, season, episode)?.let { cached ->
            candidates.add(
                StreamCandidate(
                    url = cached.url,
                    headers = cached.headers,
                    sourceLabel = cached.sourceLabel,
                    isHls = cached.isHls,
                    capturedFromWebView = true
                )
            )
        }

        resolveFromConfiguredProxy(lookupKey)?.let { candidates.add(it) }
        DirectStreamRegistry.findCandidate(lookupKey)?.let { candidates.add(it) }

        for (candidate in candidates.distinctBy { it.url }) {
            val verified = verifyCandidate(candidate, tmdbId)
            if (verified != null) return@withContext verified
        }

        // Extract directly from SVTV's embed servers using headless Chromium WebView
        val extractor = webViewExtractor
        if (extractor != null && tmdbId > 0) {
            val targets = buildEmbedTargets(lookupKey)
            val extracted = extractor.extractStream(targets)
            if (extracted != null) {
                ResolvedStreamCache.put(normType, tmdbId, season, episode, extracted)
                val extractedCandidate = StreamCandidate(
                    url = extracted.url,
                    headers = extracted.headers,
                    sourceLabel = extracted.sourceLabel,
                    isHls = extracted.isHls,
                    capturedFromWebView = true
                )
                val verified = verifyCandidate(extractedCandidate, tmdbId)
                if (verified != null) return@withContext verified
            }
        }

        StreamResolutionResult.Unavailable(StreamResolutionResult.DEFAULT_UNAVAILABLE_MESSAGE)
    }

    private fun verifyCandidate(candidate: StreamCandidate, tmdbId: Int): StreamResolutionResult.Available? {
        if (!isValidDirectMediaUrl(candidate.url)) {
            Log.w(TAG, "Rejected non-direct or embed URL for tmdbId=$tmdbId: ${candidate.url}")
            return null
        }

        val isHls = candidate.isHls ||
            StreamUrlClassifier.classifyStreamUrl(candidate.url) == StreamKind.HLS_MANIFEST

        if (isHls) {
            val hlsOk = verifyHlsReachable(candidate.url, candidate.headers, candidate.capturedFromWebView)
            if (hlsOk) {
                return StreamResolutionResult.Available(
                    url = candidate.url,
                    headers = candidate.headers,
                    sourceLabel = candidate.sourceLabel,
                    isHls = true
                )
            }
            return null
        }

        if (verifyDirectMediaReachable(candidate.url, candidate.headers, candidate.capturedFromWebView)) {
            return StreamResolutionResult.Available(
                url = candidate.url,
                headers = candidate.headers,
                sourceLabel = candidate.sourceLabel,
                isHls = false
            )
        }
        return null
    }

    private suspend fun buildEmbedTargets(key: MediaStreamLookupKey): List<Pair<String, String>> {
        val preferredServer = runCatching { settingsDataStore.preferredServerFlow.first() }
            .getOrDefault(StreamServer.VIDLINK)
        val orderedServers = listOf(preferredServer) + StreamServer.entries.filter { it != preferredServer }

        val targets = mutableListOf<Pair<String, String>>()
        orderedServers.forEach { server ->
            val s = key.season ?: 1
            val e = key.episode ?: 1
            targets.add(server.label to server.buildEmbedUrl(key.mediaType, key.tmdbId, s, e))
        }

        val s = key.season ?: 1
        val e = key.episode ?: 1
        if (key.mediaType == "tv") {
            targets.add("Vidsrc.cc" to "https://vidsrc.cc/v2/embed/tv/${key.tmdbId}/$s/$e")
            targets.add("Embed.su" to "https://embed.su/embed/tv/${key.tmdbId}/$s/$e")
            targets.add("Vidsrc.to" to "https://vidsrc.to/embed/tv/${key.tmdbId}/$s/$e")
        } else {
            targets.add("Vidsrc.cc" to "https://vidsrc.cc/v2/embed/movie/${key.tmdbId}")
            targets.add("Embed.su" to "https://embed.su/embed/movie/${key.tmdbId}")
            targets.add("Vidsrc.to" to "https://vidsrc.to/embed/movie/${key.tmdbId}")
        }
        return targets.distinctBy { it.second }
    }

    private suspend fun resolveFromConfiguredProxy(key: MediaStreamLookupKey): StreamCandidate? {
        val connection = runCatching { settingsDataStore.tmdbConnectionFlow.first() }.getOrNull()
            ?: return null
        if (!connection.isUsingProxy) return null

        val base = connection.effectiveBaseUrl.toHttpUrlOrNull() ?: return null
        val urlBuilder = base.newBuilder()
            .addPathSegments("stream/resolve")
            .addQueryParameter("mediaType", key.mediaType)
            .addQueryParameter("tmdbId", key.tmdbId.toString())
            .addQueryParameter("quality", key.quality.label.substringBefore(" "))
        if (key.mediaType == "tv" && key.season != null && key.episode != null) {
            urlBuilder.addQueryParameter("season", key.season.toString())
            urlBuilder.addQueryParameter("episode", key.episode.toString())
        }

        val request = Request.Builder()
            .url(urlBuilder.build())
            .get()
            .header("Accept", "application/json")
            .build()

        return runCatching {
            probeClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@use null
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@use null
                val json = JSONObject(body)
                val resolvedUrl = json.optString("url", "").trim()
                if (!isValidDirectMediaUrl(resolvedUrl)) return@use null

                val headersObj = json.optJSONObject("headers")
                val referer = headersObj?.optString("Referer", "").orEmpty()
                val userAgent = headersObj?.optString("User-Agent", "").orEmpty()
                    .ifBlank { CustomHeaderConfig.MOBILE_CHROME_UA }
                val extraLines = buildList {
                    add("Accept: video/mp4,video/*;q=0.9,*/*;q=0.5")
                    headersObj?.keys()?.forEach { headerKey ->
                        if (!headerKey.equals("Referer", ignoreCase = true) &&
                            !headerKey.equals("User-Agent", ignoreCase = true)
                        ) {
                            val headerVal = headersObj.optString(headerKey, "").trim()
                            if (headerVal.isNotEmpty()) add("$headerKey: $headerVal")
                        }
                    }
                }.joinToString("\n")

                val isHls = json.optBoolean("isHls", false) ||
                    StreamUrlClassifier.classifyStreamUrl(resolvedUrl) == StreamKind.HLS_MANIFEST

                StreamCandidate(
                    url = resolvedUrl,
                    headers = CustomHeaderConfig(
                        referer = referer,
                        userAgent = userAgent,
                        extraHeadersRaw = extraLines
                    ),
                    sourceLabel = "Proxy direct stream",
                    isHls = isHls
                )
            }
        }.onFailure { err ->
            Log.d(TAG, "Proxy stream lookup skipped/failed for tmdbId=${key.tmdbId}: ${err.message}")
        }.getOrNull()
    }

    private fun verifyHlsReachable(
        url: String,
        headers: CustomHeaderConfig,
        capturedFromWebView: Boolean
    ): Boolean {
        val headerMap = headers.toHeaderMap()
        val getReq = Request.Builder()
            .url(url)
            .get()
            .apply {
                headerMap.forEach { (k, v) -> header(k, v) }
            }
            .build()

        val result = runCatching {
            probeClient.newCall(getReq).execute().use { resp ->
                val ct = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase().orEmpty()
                if (ct == "text/html" || ct == "application/xhtml+xml") {
                    return@use false
                }
                if (resp.isSuccessful) {
                    val bodyPrefix = resp.body?.source()?.let { source ->
                        source.request(64)
                        source.buffer.clone().readUtf8(minOf(source.buffer.size, 64L))
                    }.orEmpty()
                    return@use bodyPrefix.contains("#EXTM3U") || isMediaContentType(ct, url)
                }
                if (capturedFromWebView && (resp.code == 403 || resp.code == 401)) {
                    // Some HLS CDNs bind tokens strictly to Chromium TLS fingerprint/session; allow Media3 to try
                    Log.w(TAG, "HLS probe HTTP ${resp.code} on OkHttp; deferring to Media3 for $url")
                    return@use true
                }
                false
            }
        }
        return result.getOrElse { err ->
            Log.w(TAG, "HLS preflight error for $url: ${err.message}")
            capturedFromWebView
        }
    }

    private fun verifyDirectMediaReachable(
        url: String,
        headers: CustomHeaderConfig,
        capturedFromWebView: Boolean
    ): Boolean {
        val headerMap = headers.toHeaderMap()
        val headReq = Request.Builder()
            .url(url)
            .head()
            .apply {
                headerMap.forEach { (k, v) -> header(k, v) }
            }
            .build()

        val headCheck = runCatching {
            probeClient.newCall(headReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    return@use isMediaContentType(resp.header("Content-Type"), url)
                }
                if (resp.code == 405 || resp.code == 501 || resp.code == 403) {
                    null // Retry with 1-byte Range GET
                } else {
                    Log.w(TAG, "HEAD preflight failed HTTP ${resp.code} for $url")
                    false
                }
            }
        }.getOrNull()

        if (headCheck != null) return headCheck

        val rangeReq = Request.Builder()
            .url(url)
            .get()
            .header("Range", "bytes=0-0")
            .apply {
                headerMap.forEach { (k, v) -> header(k, v) }
            }
            .build()

        return runCatching {
            probeClient.newCall(rangeReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    isMediaContentType(resp.header("Content-Type"), url)
                } else if (capturedFromWebView && (resp.code == 403 || resp.code == 416)) {
                    true
                } else {
                    Log.w(TAG, "Range preflight failed HTTP ${resp.code} for $url")
                    false
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Preflight network error for $url: ${err.message}")
        }.getOrDefault(capturedFromWebView)
    }

    companion object {
        private const val TAG = "SVTVStreamResolver"

        private val EMBED_HOST_MARKERS = listOf(
            "vidlink.pro",
            "vidsrc.xyz",
            "vidsrc.to",
            "vidsrc.me",
            "vidsrc.in",
            "vidsrc.cc",
            "embed.su",
            "2embed.",
            "superembed.",
            "youtube.com",
            "youtu.be"
        )

        private val MEDIA_EXTENSIONS = listOf(".mp4", ".m4v", ".webm", ".mov", ".mkv", ".m3u8")

        fun defaultMediaHeaders(): CustomHeaderConfig = CustomHeaderConfig(
            userAgent = CustomHeaderConfig.MOBILE_CHROME_UA,
            extraHeadersRaw = "Accept: video/mp4,video/*;q=0.9,*/*;q=0.5"
        )

        fun isValidDirectMediaUrl(rawUrl: String): Boolean {
            val trimmed = rawUrl.trim()
            if (!trimmed.startsWith("https://", ignoreCase = true)) return false
            val parsed = trimmed.toHttpUrlOrNull() ?: return false
            val host = parsed.host.lowercase()
            if (EMBED_HOST_MARKERS.any { marker -> host == marker || host.endsWith(".$marker") || host.contains(marker) }) {
                return false
            }
            return true
        }

        fun isMediaContentType(contentTypeHeader: String?, url: String): Boolean {
            val ct = contentTypeHeader?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            if (ct == "text/html" || ct == "application/xhtml+xml" || ct == "application/json") {
                return false
            }
            if (ct.startsWith("video/") ||
                ct == "application/octet-stream" ||
                ct == "binary/octet-stream" ||
                ct == "application/vnd.apple.mpegurl" ||
                ct == "application/x-mpegurl" ||
                ct == "audio/mpegurl" ||
                ct == "audio/x-mpegurl"
            ) {
                return true
            }
            val path = url.toHttpUrlOrNull()?.encodedPath?.lowercase().orEmpty()
            if (ct == "text/plain") {
                return path.endsWith(".m3u8")
            }
            if (ct.isEmpty()) {
                return MEDIA_EXTENSIONS.any { path.endsWith(it) }
            }
            return false
        }
    }
}

private data class StreamCandidate(
    val url: String,
    val headers: CustomHeaderConfig,
    val sourceLabel: String = "Direct MP4 stream",
    val isHls: Boolean = false,
    val capturedFromWebView: Boolean = false
)

private object DirectStreamRegistry {
    private val openLicensedMovies = mapOf(
        999001 to SampleStreamCatalog.DEFAULT_SAMPLE_MP4,
        10378 to "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
        45745 to "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
        125824 to "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
        9791 to "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4"
    )

    fun findCandidate(key: MediaStreamLookupKey): StreamCandidate? {
        if (key.mediaType == "movie") {
            val url = openLicensedMovies[key.tmdbId] ?: return null
            return StreamCandidate(
                url = url,
                headers = MediaStreamResolver.defaultMediaHeaders(),
                sourceLabel = if (key.tmdbId == 999001) "SVTV sample MP4" else "Verified open-license MP4",
                isHls = false
            )
        }
        return null
    }
}

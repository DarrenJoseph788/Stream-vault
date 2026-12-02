package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.data.model.CustomHeaderConfig
import com.example.data.model.StreamServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

sealed interface StreamResolutionResult {
    data class Success(
        val streamUrl: String,
        val kind: StreamKind,
        val headers: CustomHeaderConfig,
        val server: StreamServer
    ) : StreamResolutionResult

    data class Unavailable(
        val reason: String = DEFAULT_UNAVAILABLE_MESSAGE
    ) : StreamResolutionResult

    companion object {
        const val DEFAULT_UNAVAILABLE_MESSAGE = "Offline download unavailable for this title"
    }
}

class MediaStreamResolver(context: Context) {

    private val extractor = WebViewStreamExtractor(context.applicationContext)

    private data class CachedStream(
        val result: StreamResolutionResult.Success,
        val cachedAtMs: Long
    )

    private val interceptedCache = ConcurrentHashMap<String, CachedStream>()

    fun cacheInterceptedStream(
        mediaType: String,
        tmdbId: Int,
        season: Int?,
        episode: Int?,
        streamUrl: String,
        headers: CustomHeaderConfig,
        server: StreamServer
    ) {
        val kind = StreamUrlClassifier.classifyStreamUrl(streamUrl)
        if (kind == StreamKind.NONE || !isValidDirectMediaUrl(streamUrl)) return
        val key = buildCacheKey(mediaType, tmdbId, season, episode)
        interceptedCache[key] = CachedStream(
            result = StreamResolutionResult.Success(
                streamUrl = streamUrl,
                kind = kind,
                headers = headers,
                server = server
            ),
            cachedAtMs = System.currentTimeMillis()
        )
    }

    suspend fun resolveStream(
        mediaType: String,
        tmdbId: Int,
        season: Int? = null,
        episode: Int? = null,
        preferredServer: StreamServer = StreamServer.VIDLINK,
        directOverrideUrl: String = ""
    ): StreamResolutionResult {
        val directTrimmed = directOverrideUrl.trim()
        if (directTrimmed.isNotEmpty() && isValidDirectMediaUrl(directTrimmed)) {
            val cleanDirectHeaders = CustomHeaderConfig(
                referer = "",
                userAgent = CustomHeaderConfig.MOBILE_CHROME_UA
            )
            val verifiedKind = verifyStreamEndpoint(
                url = directTrimmed,
                headers = cleanDirectHeaders
            )
            if (verifiedKind != StreamKind.NONE) {
                return StreamResolutionResult.Success(
                    streamUrl = directTrimmed,
                    kind = verifiedKind,
                    headers = cleanDirectHeaders,
                    server = preferredServer
                )
            }
        }

        val cacheKey = buildCacheKey(mediaType, tmdbId, season, episode)
        val cached = interceptedCache[cacheKey]
        if (cached != null && System.currentTimeMillis() - cached.cachedAtMs < CACHE_TTL_MS) {
            val verifiedKind = verifyStreamEndpoint(cached.result.streamUrl, cached.result.headers)
            if (verifiedKind != StreamKind.NONE) {
                return cached.result.copy(kind = verifiedKind)
            }
            interceptedCache.remove(cacheKey)
        }

        val serverOrder = buildList {
            add(preferredServer)
            StreamServer.entries.forEach { candidate ->
                if (candidate != preferredServer) add(candidate)
            }
        }

        for (server in serverOrder) {
            val embedUrl = server.buildEmbedUrl(
                mediaType = mediaType,
                tmdbId = tmdbId,
                season = season ?: 1,
                episode = episode ?: 1
            )
            Log.i(TAG, "Resolving direct stream via ${server.label}: $embedUrl")
            val candidate = extractor.extractStreamFromEmbed(
                embedUrl = embedUrl,
                refererOrigin = server.originUrl
            ) ?: continue

            val verifiedKind = verifyStreamEndpoint(candidate.streamUrl, candidate.headers)
            if (verifiedKind != StreamKind.NONE) {
                val success = StreamResolutionResult.Success(
                    streamUrl = candidate.streamUrl,
                    kind = verifiedKind,
                    headers = candidate.headers,
                    server = server
                )
                interceptedCache[cacheKey] = CachedStream(success, System.currentTimeMillis())
                return success
            }
        }

        return StreamResolutionResult.Unavailable(StreamResolutionResult.DEFAULT_UNAVAILABLE_MESSAGE)
    }

    private suspend fun verifyStreamEndpoint(
        url: String,
        headers: CustomHeaderConfig
    ): StreamKind = withContext(Dispatchers.IO) {
        if (!isValidDirectMediaUrl(url)) return@withContext StreamKind.NONE
        val urlKind = StreamUrlClassifier.classifyStreamUrl(url)

        val headerMap = headers.toHeaderMap()
        val okHttp = TmdbClient.downloadOkHttp

        // Probe with HEAD first, then fallback to a 1-byte ranged GET if HEAD is unsupported
        val headResult = probeRequest(okHttp, url, headerMap, useHead = true)
        if (headResult != null) {
            val (code, contentType) = headResult
            if (code in 200..399 && isMediaContentType(contentType, url)) {
                return@withContext resolveKindFromResponse(contentType, url, urlKind)
            }
            if (code == 401 || code == 404 || code == 410) {
                Log.w(TAG, "Rejected stream candidate HTTP $code for $url")
                return@withContext StreamKind.NONE
            }
            if (code == 403 && headerMap.containsKey("Referer")) {
                val noRefHeaders = mapOf("User-Agent" to CustomHeaderConfig.MOBILE_CHROME_UA)
                val retryHead = probeRequest(okHttp, url, noRefHeaders, useHead = true)
                if (retryHead != null && retryHead.first in 200..399 && isMediaContentType(retryHead.second, url)) {
                    return@withContext resolveKindFromResponse(retryHead.second, url, urlKind)
                }
            } else if (code == 403) {
                Log.w(TAG, "Rejected stream candidate HTTP 403 for $url")
                return@withContext StreamKind.NONE
            }
        }

        val getResult = probeRequest(okHttp, url, headerMap, useHead = false)
        if (getResult != null) {
            val (code, contentType) = getResult
            if (code in 200..399 && isMediaContentType(contentType, url)) {
                return@withContext resolveKindFromResponse(contentType, url, urlKind)
            }
            if (code == 403 && headerMap.containsKey("Referer")) {
                val noRefHeaders = mapOf("User-Agent" to CustomHeaderConfig.MOBILE_CHROME_UA)
                val retryGet = probeRequest(okHttp, url, noRefHeaders, useHead = false)
                if (retryGet != null && retryGet.first in 200..399 && isMediaContentType(retryGet.second, url)) {
                    return@withContext resolveKindFromResponse(retryGet.second, url, urlKind)
                }
            }
            Log.w(TAG, "Rejected GET probe HTTP $code contentType=$contentType for $url")
            return@withContext StreamKind.NONE
        }

        urlKind
    }

    private fun probeRequest(
        client: okhttp3.OkHttpClient,
        url: String,
        headers: Map<String, String>,
        useHead: Boolean
    ): Pair<Int, String?>? {
        return runCatching {
            val builder = Request.Builder().url(url)
            headers.forEach { (k, v) -> builder.header(k, v) }
            if (useHead) {
                builder.head()
            } else {
                builder.header("Range", "bytes=0-0")
                builder.get()
            }
            client.newCall(builder.build()).execute().use { resp ->
                resp.code to resp.header("Content-Type")
            }
        }.getOrNull()
    }

    private fun resolveKindFromResponse(
        contentType: String?,
        url: String,
        urlKind: StreamKind
    ): StreamKind {
        val ct = contentType.orEmpty().lowercase()
        return when {
            ct.contains("mpegurl") || ct.contains("m3u8") -> StreamKind.HLS_MANIFEST
            ct.startsWith("video/") -> StreamKind.DIRECT_VIDEO
            urlKind != StreamKind.NONE -> urlKind
            else -> StreamKind.DIRECT_VIDEO
        }
    }

    private fun buildCacheKey(
        mediaType: String,
        tmdbId: Int,
        season: Int?,
        episode: Int?
    ): String = "${mediaType}_${tmdbId}_${season ?: 0}_${episode ?: 0}"

    companion object {
        private const val TAG = "SVTVStreamResolver"
        private const val CACHE_TTL_MS = 20L * 60L * 1000L

        private val EMBED_PAGE_HOSTS = listOf(
            "vidlink.pro",
            "vidsrc.xyz",
            "vidsrc.to",
            "vidsrc.me",
            "embed.su",
            "youtube.com",
            "youtu.be",
            "vimeo.com"
        )

        fun isValidDirectMediaUrl(rawUrl: String?): Boolean {
            val trimmed = rawUrl.orEmpty().trim()
            if (!trimmed.startsWith("https://", ignoreCase = true)) {
                return false
            }
            val lower = trimmed.lowercase()
            if (EMBED_PAGE_HOSTS.any { host ->
                    lower.contains("://$host/") &&
                        StreamUrlClassifier.classifyStreamUrl(trimmed) == StreamKind.NONE
                }
            ) {
                return false
            }
            if (lower.contains("vidlink.pro/movie/") ||
                lower.contains("vidlink.pro/tv/") ||
                lower.contains("vidsrc.xyz/embed/") ||
                lower.contains("vidsrc.to/embed/") ||
                lower.contains("embed.su/embed/") ||
                lower.contains("youtube.com/watch")
            ) {
                return false
            }
            return true
        }

        fun isMediaContentType(contentType: String?, url: String): Boolean {
            val ct = contentType.orEmpty().trim().lowercase()
            if (ct.isEmpty()) {
                return StreamUrlClassifier.classifyStreamUrl(url) != StreamKind.NONE
            }
            if (ct.contains("text/html") ||
                ct.contains("application/json") ||
                ct.contains("application/xhtml") ||
                ct.contains("text/plain")
            ) {
                return false
            }
            return ct.startsWith("video/") ||
                ct.contains("mpegurl") ||
                ct.contains("m3u8") ||
                ct.contains("octet-stream") ||
                ct.contains("mp2t")
        }
    }
}

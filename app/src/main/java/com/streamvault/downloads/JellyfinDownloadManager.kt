package com.streamvault.downloads

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class JellyfinConfig(
    val serverUrl: String,
    val apiKey: String
)

data class MediaDownloadRequest(
    val title: String,
    val year: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val quality: String = "720p",
    val tmdbId: String? = null,
    val isSeries: Boolean = false,
    val fallbackDirectUrl: String? = null
)

sealed class DownloadOutcome {
    data class Success(val fileName: String, val bytesWritten: Long, val uri: Uri) : DownloadOutcome()
    data class Unavailable(val reason: String = "Offline download unavailable for this title") : DownloadOutcome()
    data class Error(val message: String) : DownloadOutcome()
}

class JellyfinDownloadManager(
    private val context: Context,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()
) {
    private val browserUserAgent =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    suspend fun downloadMedia(
        requestItem: MediaDownloadRequest,
        moviesTreeUri: Uri?,
        jellyfinConfig: JellyfinConfig?,
        onProgress: (bytesDownloaded: Long, contentLength: Long) -> Unit = { _, _ -> }
    ): DownloadOutcome = withContext(Dispatchers.IO) {
        try {
            val resolvedSource = resolveDownloadSource(requestItem, jellyfinConfig)
                ?: return@withContext DownloadOutcome.Unavailable()

            val fileName = buildUnderscoreFileName(
                title = requestItem.title,
                year = requestItem.year,
                season = requestItem.season,
                episode = requestItem.episode,
                quality = requestItem.quality,
                extension = resolvedSource.extension
            )

            val targetFile = createTargetDocumentFile(
                moviesTreeUri = moviesTreeUri,
                fileName = fileName,
                mimeType = resolvedSource.mimeType
            ) ?: return@withContext DownloadOutcome.Error("IllegalStateException: SAF Movies folder is not writable")

            var bytesWritten = 0L
            try {
                val reqBuilder = Request.Builder()
                    .url(resolvedSource.url)
                    .header("User-Agent", browserUserAgent)

                resolvedSource.authToken?.takeIf { it.isNotBlank() }?.let { token ->
                    reqBuilder.header("Authorization", "MediaBrowser Token=\"$token\"")
                }

                client.newCall(reqBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code}: ${response.message}")
                    }

                    val body = response.body ?: throw IOException("Empty response body")
                    val totalBytes = body.contentLength()

                    context.contentResolver.openOutputStream(targetFile.uri, "w")?.use { out ->
                        body.byteStream().use { input ->
                            val buffer = ByteArray(8 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                out.write(buffer, 0, read)
                                bytesWritten += read
                                onProgress(bytesWritten, totalBytes)
                            }
                            out.flush()
                        }
                    } ?: throw IOException("Failed to open output stream for ${targetFile.uri}")
                }

                DownloadOutcome.Success(fileName = fileName, bytesWritten = bytesWritten, uri = targetFile.uri)
            } catch (ex: Exception) {
                if (bytesWritten == 0L) {
                    targetFile.delete()
                }
                throw ex
            }
        } catch (t: Throwable) {
            val label = t::class.simpleName ?: "Error"
            DownloadOutcome.Error("$label: ${t.message ?: "Unknown error"}")
        }
    }

    private data class ResolvedSource(
        val url: String,
        val extension: String,
        val mimeType: String,
        val authToken: String? = null
    )

    private fun resolveDownloadSource(
        item: MediaDownloadRequest,
        jellyfin: JellyfinConfig?
    ): ResolvedSource? {
        val cleanBaseUrl = jellyfin?.serverUrl?.trim()?.trimEnd('/')
        val token = jellyfin?.apiKey?.trim()

        if (!cleanBaseUrl.isNullOrEmpty() && !token.isNullOrEmpty() && !item.tmdbId.isNullOrBlank()) {
            val jellyfinMatch = findJellyfinItemByTmdb(
                baseUrl = cleanBaseUrl,
                token = token,
                tmdbId = item.tmdbId,
                isSeries = item.isSeries,
                season = item.season,
                episode = item.episode
            )
            if (jellyfinMatch != null) {
                val (itemId, ext) = jellyfinMatch
                val mime = if (ext.equals("mkv", ignoreCase = true)) "video/x-matroska" else "video/mp4"
                return ResolvedSource(
                    url = "$cleanBaseUrl/Items/$itemId/Download",
                    extension = ext,
                    mimeType = mime,
                    authToken = token
                )
            }
        }

        val fallback = item.fallbackDirectUrl?.trim().orEmpty()
        if (fallback.startsWith("https://", ignoreCase = true) || fallback.startsWith("http://", ignoreCase = true)) {
            val ext = guessExtensionFromUrl(fallback)
            val mime = if (ext == "mkv") "video/x-matroska" else "video/mp4"
            return ResolvedSource(
                url = fallback,
                extension = ext,
                mimeType = mime,
                authToken = null
            )
        }

        return null
    }

    private fun findJellyfinItemByTmdb(
        baseUrl: String,
        token: String,
        tmdbId: String,
        isSeries: Boolean,
        season: Int?,
        episode: Int?
    ): Pair<String, String>? {
        val encodedProvider = URLEncoder.encode("tmdb.${tmdbId.trim()}", "UTF-8")
        val typeFilter = if (isSeries) "Series" else "Movie"
        val itemsUrl =
            "$baseUrl/Items?AnyProviderIdEquals=$encodedProvider&IncludeItemTypes=$typeFilter&Recursive=true&Fields=ProviderIds,MediaSources,Path"

        val req = Request.Builder()
            .url(itemsUrl)
            .header("User-Agent", browserUserAgent)
            .header("Authorization", "MediaBrowser Token=\"$token\"")
            .build()

        client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${response.message}")
            }
            val raw = response.body?.string().orEmpty()
            val items = JSONObject(raw).optJSONArray("Items") ?: return null
            if (items.length() == 0) return null

            if (!isSeries) {
                val movieObj = items.getJSONObject(0)
                val id = movieObj.optString("Id").takeIf { it.isNotBlank() } ?: return null
                val ext = extractContainerExtension(movieObj)
                return id to ext
            }

            val seriesId = items.getJSONObject(0).optString("Id").takeIf { it.isNotBlank() } ?: return null
            return findMatchingEpisode(
                baseUrl = baseUrl,
                token = token,
                seriesId = seriesId,
                season = season,
                episode = episode
            )
        }
    }

    private fun findMatchingEpisode(
        baseUrl: String,
        token: String,
        seriesId: String,
        season: Int?,
        episode: Int?
    ): Pair<String, String>? {
        val episodesUrl =
            "$baseUrl/Shows/$seriesId/Episodes?Fields=MediaSources,Path"

        val req = Request.Builder()
            .url(episodesUrl)
            .header("User-Agent", browserUserAgent)
            .header("Authorization", "MediaBrowser Token=\"$token\"")
            .build()

        client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${response.message}")
            }
            val raw = response.body?.string().orEmpty()
            val episodes: JSONArray = JSONObject(raw).optJSONArray("Items") ?: return null

            for (i in 0 until episodes.length()) {
                val ep = episodes.getJSONObject(i)
                val epSeason = if (ep.has("ParentIndexNumber") && !ep.isNull("ParentIndexNumber")) {
                    ep.getInt("ParentIndexNumber")
                } else null
                val epNumber = if (ep.has("IndexNumber") && !ep.isNull("IndexNumber")) {
                    ep.getInt("IndexNumber")
                } else null

                val seasonMatches = season == null || epSeason == season
                val episodeMatches = episode == null || epNumber == episode

                if (seasonMatches && episodeMatches) {
                    val epId = ep.optString("Id").takeIf { it.isNotBlank() } ?: continue
                    return epId to extractContainerExtension(ep)
                }
            }
            return null
        }
    }

    private fun extractContainerExtension(itemJson: JSONObject): String {
        val sources = itemJson.optJSONArray("MediaSources")
        if (sources != null && sources.length() > 0) {
            val container = sources.getJSONObject(0).optString("Container").lowercase()
            if (container.isNotBlank()) {
                return container.removePrefix(".")
            }
        }
        val path = itemJson.optString("Path").lowercase()
        if (path.endsWith(".mkv")) return "mkv"
        if (path.endsWith(".webm")) return "webm"
        return "mp4"
    }

    private fun guessExtensionFromUrl(url: String): String {
        val lower = url.substringBefore("?").lowercase()
        return when {
            lower.endsWith(".mkv") -> "mkv"
            lower.endsWith(".webm") -> "webm"
            else -> "mp4"
        }
    }

    private fun createTargetDocumentFile(
        moviesTreeUri: Uri?,
        fileName: String,
        mimeType: String
    ): DocumentFile? {
        if (moviesTreeUri == null) return null
        val rootDir = DocumentFile.fromTreeUri(context, moviesTreeUri) ?: return null
        if (!rootDir.canWrite()) return null

        val svtvDir = rootDir.findFile("SVTV") ?: rootDir.createDirectory("SVTV") ?: return null
        svtvDir.findFile(fileName)?.delete()
        return svtvDir.createFile(mimeType, fileName)
    }

    fun buildUnderscoreFileName(
        title: String,
        year: String? = null,
        season: Int? = null,
        episode: Int? = null,
        quality: String = "720p",
        sourceTag: String = "SVTV",
        extension: String = "mp4"
    ): String {
        val parts = mutableListOf<String>()
        cleanSegment(title).takeIf { it.isNotEmpty() }?.let { parts.add(it) }
        year?.let { cleanSegment(it) }?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }

        if (season != null && episode != null) {
            val s = season.toString().padStart(2, '0')
            val e = episode.toString().padStart(2, '0')
            parts.add("S${s}E${e}")
        } else {
            cleanSegment(quality).takeIf { it.isNotEmpty() }?.let { parts.add(it) }
        }

        cleanSegment(sourceTag).takeIf { it.isNotEmpty() }?.let { parts.add(it) }
        val cleanExt = extension.trim().removePrefix(".").ifEmpty { "mp4" }
        return "${parts.joinToString("_")}.$cleanExt"
    }

    private fun cleanSegment(input: String): String {
        return input
            .trim()
            .replace(Regex("[^A-Za-z0-9]+"), "_")
            .trim('_')
    }
}

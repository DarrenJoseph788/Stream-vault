package com.example.data.remote

import android.util.Log
import com.example.data.model.CustomHeaderConfig
import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.net.URLEncoder

data class DirectMediaMatch(
    val streamUrl: String,
    val kind: StreamKind,
    val headers: CustomHeaderConfig,
    val providerName: String
)

data class ArchiveMetadataResponse(
    val server: String? = null,
    val dir: String? = null,
    val files: List<ArchiveMetadataFile> = emptyList()
)

data class ArchiveMetadataFile(
    val name: String? = null,
    val format: String? = null,
    val source: String? = null,
    val size: Any? = null
)

data class ArchiveSearchResponse(
    val response: ArchiveSearchBody? = null
)

data class ArchiveSearchBody(
    val docs: List<ArchiveSearchDoc> = emptyList()
)

data class ArchiveSearchDoc(
    val identifier: String? = null,
    val title: String? = null,
    val year: Any? = null,
    val downloads: Long? = null
)

interface InternetArchiveMetadataApiService {
    @GET("metadata/{identifier}")
    suspend fun getMetadata(
        @Path("identifier") identifier: String
    ): ArchiveMetadataResponse

    @GET("advancedsearch.php")
    suspend fun searchMovies(
        @Query("q") query: String,
        @Query("fl[]") fields: List<String> = listOf("identifier", "title", "year", "downloads"),
        @Query("sort[]") sort: String = "downloads desc",
        @Query("rows") rows: Int = 10,
        @Query("page") page: Int = 1,
        @Query("output") output: String = "json"
    ): ArchiveSearchResponse
}

object ArchiveIdentifierMapper {

    private val tmdbMovieIdToIdentifier = mapOf(
        19 to "Metropolis_1927",
        234 to "das_kabinett_des_doktor_caligari",
        653 to "Nosferatu_1922",
        832 to "M_1931",
        961 to "TheGeneral1927",
        992 to "SherlockJr1924",
        3085 to "his_girl_friday",
        4808 to "Charade_1963",
        10098 to "TheKid1921",
        10331 to "Night_of_the_Living_Dead_1968",
        10378 to "BigBuckBunny_328",
        10513 to "Plan_9_from_Outer_Space_1959",
        15856 to "house_on_haunted_hill_ipod",
        16093 to "CarnivalofSouls",
        16750 to "ElephantsDream",
        18733 to "DOA_1949",
        20403 to "Detour1945",
        24127 to "TheLittleShopOfHorrors1960",
        45745 to "Sintel",
        122813 to "Tears-of-Steel"
    )

    private val normalizedTitleToIdentifier = mapOf(
        "metropolis" to "Metropolis_1927",
        "the cabinet of dr caligari" to "das_kabinett_des_doktor_caligari",
        "nosferatu" to "Nosferatu_1922",
        "the general" to "TheGeneral1927",
        "sherlock jr" to "SherlockJr1924",
        "his girl friday" to "his_girl_friday",
        "charade" to "Charade_1963",
        "the kid" to "TheKid1921",
        "night of the living dead" to "Night_of_the_Living_Dead_1968",
        "big buck bunny" to "BigBuckBunny_328",
        "plan 9 from outer space" to "Plan_9_from_Outer_Space_1959",
        "house on haunted hill" to "house_on_haunted_hill_ipod",
        "carnival of souls" to "CarnivalofSouls",
        "elephants dream" to "ElephantsDream",
        "detour" to "Detour1945",
        "the little shop of horrors" to "TheLittleShopOfHorrors1960",
        "sintel" to "Sintel",
        "tears of steel" to "Tears-of-Steel"
    )

    fun findIdentifier(tmdbId: Int, mediaType: String, title: String): String? {
        if (mediaType.equals("tv", ignoreCase = true)) {
            return null
        }
        tmdbMovieIdToIdentifier[tmdbId]?.let { return it }
        val normalized = normalizeTitle(title)
        return if (normalized.isNotEmpty()) normalizedTitleToIdentifier[normalized] else null
    }

    internal fun normalizeTitle(raw: String): String {
        return raw.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}

class DirectMediaResolver(
    private val okHttpClient: OkHttpClient = TmdbClient.downloadOkHttp,
    archiveBaseUrl: String = ARCHIVE_BASE_URL
) {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val archiveService: InternetArchiveMetadataApiService = Retrofit.Builder()
        .baseUrl(archiveBaseUrl)
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(InternetArchiveMetadataApiService::class.java)

    /**
     * For movie downloads only: checks Internet Archive first (curated mapping + Archive search)
     * and verifies a downloadable non-zero .mp4/.webm file before returning a match.
     */
    suspend fun resolveDirectDownload(
        tmdbId: Int,
        mediaType: String,
        title: String,
        releaseYear: String = ""
    ): DirectMediaMatch? = withContext(Dispatchers.IO) {
        if (mediaType.equals("tv", ignoreCase = true)) {
            return@withContext null
        }

        val mappedIdentifier = ArchiveIdentifierMapper.findIdentifier(
            tmdbId = tmdbId,
            mediaType = mediaType,
            title = title
        )
        if (!mappedIdentifier.isNullOrBlank()) {
            resolveFromInternetArchive(mappedIdentifier)?.let { return@withContext it }
        }

        val normalizedTitle = ArchiveIdentifierMapper.normalizeTitle(title)
        if (normalizedTitle.isNotBlank()) {
            val searchedIdentifiers = searchArchiveMovieIdentifiers(
                title = title,
                releaseYear = releaseYear
            )
            for (candidateId in searchedIdentifiers) {
                if (candidateId == mappedIdentifier) continue
                resolveFromInternetArchive(candidateId)?.let { return@withContext it }
            }
        }

        null
    }

    private suspend fun searchArchiveMovieIdentifiers(
        title: String,
        releaseYear: String
    ): List<String> {
        val cleanQueryTitle = title.replace("\"", " ").trim()
        if (cleanQueryTitle.isEmpty()) return emptyList()
        val luceneQuery =
            "(collection:feature_films OR mediatype:movies) AND mediatype:movies AND title:\"$cleanQueryTitle\""
        return try {
            val searchResp = archiveService.searchMovies(query = luceneQuery)
            selectMatchingArchiveIdentifiers(
                docs = searchResp.response?.docs.orEmpty(),
                targetTitle = title,
                targetYear = releaseYear
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Internet Archive search skipped for '$title': ${e.message}")
            emptyList()
        }
    }

    private suspend fun resolveFromInternetArchive(identifier: String): DirectMediaMatch? {
        return try {
            val metadata = archiveService.getMetadata(identifier)
            val candidateUrls = selectBestArchiveMediaUrls(identifier, metadata)
            for (candidateUrl in candidateUrls) {
                if (verifyDirectFileReachable(candidateUrl)) {
                    return DirectMediaMatch(
                        streamUrl = candidateUrl,
                        kind = StreamKind.DIRECT_VIDEO,
                        headers = CustomHeaderConfig(
                            referer = "",
                            userAgent = CustomHeaderConfig.MOBILE_CHROME_UA
                        ),
                        providerName = "Internet Archive"
                    )
                }
            }
            null
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Internet Archive lookup skipped for $identifier: ${e.message}")
            null
        }
    }

    private fun verifyDirectFileReachable(url: String): Boolean {
        if (!MediaStreamResolver.isValidDirectMediaUrl(url)) return false
        val headCheck = probeUrl(url, useHead = true)
        if (headCheck != null) {
            val (code, contentType) = headCheck
            if (code in 200..399 && !isWebpageOrJson(contentType)) {
                return true
            }
            if (code == 404 || code == 410 || code == 401) {
                return false
            }
        }
        val rangeCheck = probeUrl(url, useHead = false) ?: return false
        return rangeCheck.first in 200..399 && !isWebpageOrJson(rangeCheck.second)
    }

    private fun probeUrl(url: String, useHead: Boolean): Pair<Int, String?>? {
        return runCatching {
            val builder = Request.Builder()
                .url(url)
                .header("User-Agent", CustomHeaderConfig.MOBILE_CHROME_UA)
            if (useHead) {
                builder.head()
            } else {
                builder.header("Range", "bytes=0-0")
                builder.get()
            }
            okHttpClient.newCall(builder.build()).execute().use { response ->
                response.code to response.header("Content-Type")
            }
        }.getOrNull()
    }

    private fun isWebpageOrJson(contentType: String?): Boolean {
        val ct = contentType.orEmpty().lowercase()
        return ct.contains("text/html") ||
            ct.contains("application/xhtml") ||
            ct.contains("application/json")
    }

    companion object {
        private const val TAG = "SVTVDirectMedia"
        private const val ARCHIVE_BASE_URL = "https://archive.org/"
        private const val MIN_FEATURE_BYTES = 5L * 1024L * 1024L

        fun selectMatchingArchiveIdentifiers(
            docs: List<ArchiveSearchDoc>,
            targetTitle: String,
            targetYear: String = ""
        ): List<String> {
            val normalizedTarget = ArchiveIdentifierMapper.normalizeTitle(targetTitle)
            if (normalizedTarget.isEmpty()) return emptyList()
            val cleanTargetYear = Regex("\\b(19\\d{2}|20\\d{2})\\b")
                .find(targetYear)?.groupValues?.getOrNull(1).orEmpty()

            return docs.mapNotNull { doc ->
                val id = doc.identifier?.trim().orEmpty()
                val rawDocTitle = doc.title?.trim().orEmpty()
                if (id.isEmpty() || rawDocTitle.isEmpty()) return@mapNotNull null

                val strippedTitle = rawDocTitle.replace(Regex("\\s*\\((19\\d{2}|20\\d{2})\\)\\s*$"), "")
                val normDocTitle = ArchiveIdentifierMapper.normalizeTitle(rawDocTitle)
                val normStrippedTitle = ArchiveIdentifierMapper.normalizeTitle(strippedTitle)
                val exactTitleMatch = normDocTitle == normalizedTarget || normStrippedTitle == normalizedTarget
                if (!exactTitleMatch) return@mapNotNull null

                val docYear = when (val y = doc.year) {
                    is Number -> y.toInt().toString()
                    is String -> y.trim().take(4)
                    else -> ""
                }
                val yearMismatchPenalty = if (
                    cleanTargetYear.isNotEmpty() &&
                    docYear.isNotEmpty() &&
                    docYear != cleanTargetYear
                ) {
                    1
                } else {
                    0
                }
                Triple(id, yearMismatchPenalty, -(doc.downloads ?: 0L))
            }
                .sortedWith(compareBy<Triple<String, Int, Long>>({ it.second }, { it.third }))
                .map { it.first }
                .distinct()
                .take(3)
        }

        fun selectBestArchiveMediaUrls(
            identifier: String,
            metadata: ArchiveMetadataResponse
        ): List<String> {
            val validFiles = metadata.files.mapNotNull { file ->
                val name = file.name?.trim().orEmpty()
                val lower = name.lowercase()
                val sizeBytes = parseArchiveFileSize(file.size)
                val isSupportedExt = lower.endsWith(".mp4") || lower.endsWith(".webm")
                if (name.isEmpty() || !isSupportedExt || sizeBytes <= 0L) {
                    null
                } else {
                    ArchiveCandidate(
                        name = name,
                        isMp4 = lower.endsWith(".mp4"),
                        format = file.format.orEmpty().lowercase(),
                        sizeBytes = sizeBytes
                    )
                }
            }

            if (validFiles.isEmpty()) return emptyList()

            val sorted = validFiles.sortedWith(
                compareBy<ArchiveCandidate>(
                    { if (it.isMp4) 0 else 1 },
                    { if (it.sizeBytes >= MIN_FEATURE_BYTES) 0 else 1 },
                    {
                        when {
                            it.format.contains("mpeg4") || it.format.contains("h.264") -> 0
                            it.format.contains("webm") -> 1
                            else -> 2
                        }
                    },
                    { it.sizeBytes }
                )
            )

            val encodedIdentifier = encodeUrlPathSegment(identifier.trim())
            val server = metadata.server.orEmpty()
                .trim()
                .removePrefix("https://")
                .removePrefix("http://")
                .trimEnd('/')
            val rawDir = metadata.dir.orEmpty().trim()
            val normalizedDir = if (rawDir.isNotEmpty()) {
                "/" + rawDir.trim('/')
            } else {
                ""
            }

            val urls = linkedSetOf<String>()
            sorted.take(2).forEach { candidate ->
                val encodedFile = encodeArchiveFilePath(candidate.name)
                urls.add("https://archive.org/download/$encodedIdentifier/$encodedFile")
                if (server.isNotEmpty() && normalizedDir.isNotEmpty()) {
                    urls.add("https://$server$normalizedDir/$encodedFile")
                }
            }
            return urls.toList()
        }

        internal fun parseArchiveFileSize(rawSize: Any?): Long {
            return when (rawSize) {
                is Number -> rawSize.toLong()
                is String -> rawSize.trim().toLongOrNull() ?: 0L
                else -> 0L
            }
        }

        internal fun encodeArchiveFilePath(filePath: String): String {
            return filePath.split('/')
                .filter { it.isNotEmpty() }
                .joinToString("/") { segment -> encodeUrlPathSegment(segment) }
        }

        internal fun encodeUrlPathSegment(segment: String): String {
            return URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }

        private data class ArchiveCandidate(
            val name: String,
            val isMp4: Boolean,
            val format: String,
            val sizeBytes: Long
        )
    }
}

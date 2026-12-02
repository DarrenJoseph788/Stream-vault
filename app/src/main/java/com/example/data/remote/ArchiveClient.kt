package com.example.data.remote

import com.squareup.moshi.FromJson
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonReader
import com.squareup.moshi.Moshi
import com.squareup.moshi.ToJson
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

@JvmInline
value class ArchiveStringValue(val value: String)

object ArchiveStringValueAdapter {
    @FromJson
    fun fromJson(reader: JsonReader): ArchiveStringValue? {
        return when (reader.peek()) {
            JsonReader.Token.NULL -> {
                reader.nextNull<Unit>()
                null
            }
            JsonReader.Token.STRING -> ArchiveStringValue(reader.nextString())
            JsonReader.Token.NUMBER -> ArchiveStringValue(reader.nextString())
            JsonReader.Token.BOOLEAN -> ArchiveStringValue(reader.nextBoolean().toString())
            JsonReader.Token.BEGIN_ARRAY -> {
                var first: String? = null
                reader.beginArray()
                while (reader.hasNext()) {
                    val item = when (reader.peek()) {
                        JsonReader.Token.STRING -> reader.nextString()
                        JsonReader.Token.NUMBER -> reader.nextString()
                        else -> {
                            reader.skipValue()
                            null
                        }
                    }
                    if (first == null && !item.isNullOrBlank()) {
                        first = item
                    }
                }
                reader.endArray()
                first?.let { ArchiveStringValue(it) }
            }
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    @ToJson
    fun toJson(value: ArchiveStringValue?): String? = value?.value
}

@JsonClass(generateAdapter = true)
data class ArchiveSearchResponse(
    val response: ArchiveSearchBody? = null
)

@JsonClass(generateAdapter = true)
data class ArchiveSearchBody(
    val numFound: Int = 0,
    val start: Int = 0,
    val docs: List<ArchiveDoc> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ArchiveDoc(
    val identifier: String = "",
    val title: ArchiveStringValue? = null,
    val year: ArchiveStringValue? = null
) {
    val displayTitle: String
        get() = title?.value?.trim()?.takeIf { it.isNotEmpty() } ?: identifier

    val releaseYear: String
        get() = year?.value?.trim()?.take(4)?.takeIf { it.isNotEmpty() } ?: "—"
}

@JsonClass(generateAdapter = true)
data class ArchiveMetadataResponse(
    val metadata: ArchiveItemMetadata? = null,
    val files: List<ArchiveFile> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ArchiveItemMetadata(
    val identifier: String = "",
    val title: ArchiveStringValue? = null,
    val description: ArchiveStringValue? = null,
    val year: ArchiveStringValue? = null,
    val runtime: ArchiveStringValue? = null
) {
    val displayTitle: String
        get() = title?.value?.trim()?.takeIf { it.isNotEmpty() } ?: identifier

    val releaseYear: String
        get() = year?.value?.trim()?.take(4)?.takeIf { it.isNotEmpty() } ?: "—"

    val cleanDescription: String
        get() = description?.value
            ?.replace(Regex("<[^>]*>"), " ")
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            .orEmpty()
}

@JsonClass(generateAdapter = true)
data class ArchiveFile(
    val name: String = "",
    val format: String? = null,
    val size: ArchiveStringValue? = null,
    val length: ArchiveStringValue? = null
) {
    val sizeBytes: Long
        get() = size?.value?.trim()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
}

data class ArchiveResolvedMovie(
    val identifier: String,
    val title: String,
    val year: String,
    val description: String,
    val runtimeLabel: String?,
    val posterUrl: String,
    val mp4Url: String,
    val fileName: String,
    val fileSizeBytes: Long
)

interface ArchiveApiService {
    @GET("advancedsearch.php")
    suspend fun searchFeatureFilms(
        @Query("q") q: String,
        @Query("fl[]") fields: List<String> = listOf("identifier", "title", "year"),
        @Query("sort[]") sort: String? = null,
        @Query("rows") rows: Int = 50,
        @Query("page") page: Int = 1,
        @Query("output") output: String = "json"
    ): ArchiveSearchResponse

    @GET("metadata/{identifier}")
    suspend fun getMetadata(
        @Path("identifier") identifier: String
    ): ArchiveMetadataResponse
}

object ArchiveClient {

    const val BASE_URL = "https://archive.org/"
    const val FEATURE_FILMS_BASE_QUERY = "collection:feature_films AND mediatype:movies"
    const val DEFAULT_SORT = "downloads desc"
    const val DEFAULT_ROWS = 50
    const val MIN_PREFERRED_SIZE_BYTES = 100L * 1024L * 1024L

    private val moshi: Moshi = Moshi.Builder()
        .add(ArchiveStringValueAdapter)
        .addLast(KotlinJsonAdapterFactory())
        .build()

    // Plain HTTP client with NO API key and NO custom headers
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
        )
        .build()

    val api: ArchiveApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(ArchiveApiService::class.java)
    }

    fun buildSearchQuery(query: String?): String {
        val cleaned = query.orEmpty()
            .replace("(", " ")
            .replace(")", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (cleaned.isEmpty()) {
            FEATURE_FILMS_BASE_QUERY
        } else {
            "$FEATURE_FILMS_BASE_QUERY AND title:($cleaned)"
        }
    }

    fun buildPosterUrl(identifier: String): String {
        val safeId = encodePathComponent(identifier.trim())
        return "https://archive.org/services/img/$safeId"
    }

    fun buildDirectDownloadUrl(identifier: String, filename: String): String {
        val safeId = encodePathComponent(identifier.trim())
        val encodedFile = filename.trim()
            .trimStart('/')
            .split('/')
            .joinToString("/") { segment -> encodePathComponent(segment) }
        return "https://archive.org/download/$safeId/$encodedFile"
    }

    fun selectBestMp4File(files: List<ArchiveFile>): ArchiveFile? {
        val matching = files.filter { file ->
            file.name.endsWith(".mp4", ignoreCase = true) &&
                (file.format.equals("MPEG4", ignoreCase = true) ||
                    file.format.equals("h.264", ignoreCase = true))
        }
        if (matching.isEmpty()) return null

        val above100Mb = matching.filter { it.sizeBytes > MIN_PREFERRED_SIZE_BYTES }
        return if (above100Mb.isNotEmpty()) {
            above100Mb.minByOrNull { it.sizeBytes }
        } else {
            matching.firstOrNull()
        }
    }

    suspend fun searchMovies(
        query: String? = null,
        page: Int = 1,
        rows: Int = DEFAULT_ROWS
    ): Result<List<ArchiveDoc>> {
        return try {
            val trimmed = query.orEmpty().trim()
            val q = buildSearchQuery(trimmed)
            val sort = if (trimmed.isEmpty()) DEFAULT_SORT else null
            val response = api.searchFeatureFilms(
                q = q,
                sort = sort,
                rows = rows,
                page = page
            )
            val docs = response.response?.docs.orEmpty()
                .filter { it.identifier.isNotBlank() }
            Result.success(docs)
        } catch (e: HttpException) {
            Result.failure(
                ArchiveApiException(
                    "Archive.org returned HTTP ${e.code()} while loading feature films."
                )
            )
        } catch (e: IOException) {
            Result.failure(
                ArchiveApiException(
                    "Network failure while contacting Archive.org. Check your internet connection and try again."
                )
            )
        } catch (e: Exception) {
            Result.failure(
                ArchiveApiException(
                    e.localizedMessage ?: "Unable to load movies from Archive.org."
                )
            )
        }
    }

    suspend fun fetchMovieWithMp4(identifier: String): Result<ArchiveResolvedMovie> {
        val trimmedId = identifier.trim()
        if (trimmedId.isEmpty()) {
            return Result.failure(ArchiveApiException("Missing Archive.org movie identifier."))
        }
        return try {
            val response = api.getMetadata(trimmedId)
            val meta = response.metadata
            val mp4File = selectBestMp4File(response.files)
                ?: return Result.failure(
                    ArchiveNoMp4Exception(
                        "No playable MP4 file (MPEG4 / h.264) was found on Archive.org for \"${meta?.displayTitle ?: trimmedId}\"."
                    )
                )
            val directUrl = buildDirectDownloadUrl(trimmedId, mp4File.name)
            val posterUrl = buildPosterUrl(trimmedId)
            Result.success(
                ArchiveResolvedMovie(
                    identifier = trimmedId,
                    title = meta?.displayTitle ?: trimmedId,
                    year = meta?.releaseYear ?: "—",
                    description = meta?.cleanDescription.orEmpty(),
                    runtimeLabel = meta?.runtime?.value?.trim()?.takeIf { it.isNotEmpty() },
                    posterUrl = posterUrl,
                    mp4Url = directUrl,
                    fileName = mp4File.name,
                    fileSizeBytes = mp4File.sizeBytes
                )
            )
        } catch (e: HttpException) {
            Result.failure(
                ArchiveApiException(
                    when (e.code()) {
                        404 -> "Archive.org item \"$trimmedId\" was not found."
                        else -> "Archive.org returned HTTP ${e.code()} while loading movie files."
                    }
                )
            )
        } catch (e: IOException) {
            Result.failure(
                ArchiveApiException(
                    "Network failure while loading movie files from Archive.org. Check your internet connection and try again."
                )
            )
        } catch (e: Exception) {
            Result.failure(
                ArchiveApiException(
                    e.localizedMessage ?: "Unable to resolve Archive.org movie stream."
                )
            )
        }
    }

    suspend fun fetchMetadataOnly(identifier: String): Result<ArchiveMetadataResponse> {
        return try {
            Result.success(api.getMetadata(identifier.trim()))
        } catch (e: HttpException) {
            Result.failure(
                ArchiveApiException("Archive.org returned HTTP ${e.code()} while loading details.")
            )
        } catch (e: IOException) {
            Result.failure(
                ArchiveApiException("Network failure while contacting Archive.org. Please check your connection.")
            )
        } catch (e: Exception) {
            Result.failure(
                ArchiveApiException(e.localizedMessage ?: "Unable to load Archive.org movie details.")
            )
        }
    }

    private fun encodePathComponent(component: String): String {
        return URLEncoder.encode(component, "UTF-8").replace("+", "%20")
    }
}

open class ArchiveApiException(override val message: String) : Exception(message)

class ArchiveNoMp4Exception(message: String) : ArchiveApiException(message)

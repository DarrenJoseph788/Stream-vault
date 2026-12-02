package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import java.util.Locale

@JsonClass(generateAdapter = true)
data class TmdbPagedResponse<T>(
    val page: Int = 1,
    val results: List<T> = emptyList(),
    @Json(name = "total_pages") val totalPages: Int = 1,
    @Json(name = "total_results") val totalResults: Int = 0
)

@JsonClass(generateAdapter = true)
data class TmdbMediaItem(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    val overview: String? = null,
    @Json(name = "poster_path") val posterPath: String? = null,
    @Json(name = "backdrop_path") val backdropPath: String? = null,
    @Json(name = "release_date") val releaseDate: String? = null,
    @Json(name = "first_air_date") val firstAirDate: String? = null,
    @Json(name = "vote_average") val voteAverage: Double = 0.0,
    @Json(name = "media_type") val mediaType: String? = null,
    @Json(name = "genre_ids") val genreIds: List<Int> = emptyList(),
    val archiveIdentifier: String? = null
) {
    val isArchiveItem: Boolean
        get() = !archiveIdentifier.isNullOrBlank() || mediaType == "archive"

    val displayTitle: String
        get() = title?.takeIf { it.isNotBlank() } ?: name?.takeIf { it.isNotBlank() } ?: "Untitled"

    val releaseYear: String
        get() {
            val raw = releaseDate?.takeIf { it.isNotBlank() } ?: firstAirDate
            return raw?.take(4) ?: "—"
        }

    fun resolvedMediaType(fallback: String = "movie"): String {
        return when {
            !archiveIdentifier.isNullOrBlank() -> "archive"
            mediaType == "archive" || mediaType == "movie" || mediaType == "tv" -> mediaType
            !title.isNullOrBlank() -> "movie"
            !name.isNullOrBlank() -> "tv"
            else -> fallback
        }
    }

    val formattedRating: String
        get() = if (voteAverage > 0) String.format(Locale.US, "%.1f", voteAverage) else "NR"

    val posterUrl: String?
        get() = resolveTmdbOrFullImageUrl(posterPath, size = "w500")

    val backdropUrl: String?
        get() = resolveTmdbOrFullImageUrl(backdropPath, size = "original")
}

internal fun resolveTmdbOrFullImageUrl(path: String?, size: String = "w500"): String? {
    val trimmed = path?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return if (trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
    ) {
        trimmed
    } else {
        "https://image.tmdb.org/t/p/$size$trimmed"
    }
}

@JsonClass(generateAdapter = true)
data class TmdbMediaDetail(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    val overview: String? = null,
    val tagline: String? = null,
    @Json(name = "poster_path") val posterPath: String? = null,
    @Json(name = "backdrop_path") val backdropPath: String? = null,
    @Json(name = "release_date") val releaseDate: String? = null,
    @Json(name = "first_air_date") val firstAirDate: String? = null,
    @Json(name = "vote_average") val voteAverage: Double = 0.0,
    val runtime: Int? = null,
    @Json(name = "episode_run_time") val episodeRunTime: List<Int> = emptyList(),
    val genres: List<TmdbGenre> = emptyList(),
    val seasons: List<TmdbSeasonSummary> = emptyList(),
    val credits: TmdbCredits? = null,
    val similar: TmdbPagedResponse<TmdbMediaItem>? = null,
    @Json(name = "number_of_seasons") val numberOfSeasons: Int? = null,
    @Json(name = "number_of_episodes") val numberOfEpisodes: Int? = null,
    val archiveIdentifier: String? = null
) {
    val isArchiveItem: Boolean
        get() = !archiveIdentifier.isNullOrBlank()

    val displayTitle: String
        get() = title?.takeIf { it.isNotBlank() } ?: name?.takeIf { it.isNotBlank() } ?: "Untitled"

    val releaseYear: String
        get() = (releaseDate?.takeIf { it.isNotBlank() } ?: firstAirDate)?.take(4) ?: "—"

    val formattedRating: String
        get() = if (voteAverage > 0) String.format(Locale.US, "%.1f", voteAverage) else "NR"

    val durationLabel: String?
        get() {
            val mins = runtime ?: episodeRunTime.firstOrNull() ?: return null
            if (mins <= 0) return null
            val h = mins / 60
            val m = mins % 60
            return if (h > 0) "${h}h ${m}m" else "${m}m"
        }

    val posterUrl: String?
        get() = resolveTmdbOrFullImageUrl(posterPath, size = "w500")

    val backdropUrl: String?
        get() = resolveTmdbOrFullImageUrl(backdropPath, size = "original")
}

@JsonClass(generateAdapter = true)
data class TmdbGenre(
    val id: Int,
    val name: String
)

@JsonClass(generateAdapter = true)
data class TmdbSeasonSummary(
    val id: Int,
    val name: String,
    @Json(name = "season_number") val seasonNumber: Int,
    @Json(name = "episode_count") val episodeCount: Int = 0,
    @Json(name = "poster_path") val posterPath: String? = null
)

@JsonClass(generateAdapter = true)
data class TmdbCredits(
    val cast: List<TmdbCastMember> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TmdbCastMember(
    val id: Int,
    val name: String,
    val character: String? = null,
    @Json(name = "profile_path") val profilePath: String? = null
) {
    val profileUrl: String?
        get() = profilePath?.let { "https://image.tmdb.org/t/p/w500$it" }
}

@JsonClass(generateAdapter = true)
data class TmdbSeasonDetail(
    val id: Int? = null,
    val name: String? = null,
    @Json(name = "season_number") val seasonNumber: Int = 1,
    val episodes: List<TmdbEpisode> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TmdbEpisode(
    val id: Int,
    val name: String,
    val overview: String? = null,
    @Json(name = "episode_number") val episodeNumber: Int,
    @Json(name = "season_number") val seasonNumber: Int,
    @Json(name = "still_path") val stillPath: String? = null,
    val runtime: Int? = null,
    @Json(name = "vote_average") val voteAverage: Double = 0.0
) {
    val stillUrl: String?
        get() = stillPath?.let { "https://image.tmdb.org/t/p/w500$it" }
}

enum class DownloadQuality(val label: String, val estimatedBytes: Long) {
    FHD_1080("1080p Full HD", 1_450_000_000L),
    HD_720("720p HD", 780_000_000L),
    SD_480("480p Data Saver", 360_000_000L)
}

object SampleStreamCatalog {
    const val DEFAULT_SAMPLE_MP4 =
        "https://download.blender.org/peach/bigbuckbunny_movies/BigBuckBunny_320x180.mp4"
    const val DEFAULT_SAMPLE_FILENAME = "BigBuckBunny_320x180.mp4"
}

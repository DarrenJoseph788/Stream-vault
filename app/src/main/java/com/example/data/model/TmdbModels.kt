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
    @Json(name = "genre_ids") val genreIds: List<Int> = emptyList()
) {
    val displayTitle: String
        get() = title?.takeIf { it.isNotBlank() } ?: name?.takeIf { it.isNotBlank() } ?: "Untitled"

    val releaseYear: String
        get() {
            val raw = releaseDate?.takeIf { it.isNotBlank() } ?: firstAirDate
            return raw?.take(4) ?: "—"
        }

    fun resolvedMediaType(fallback: String = "movie"): String {
        return when {
            mediaType == "movie" || mediaType == "tv" -> mediaType
            !title.isNullOrBlank() -> "movie"
            !name.isNullOrBlank() -> "tv"
            else -> fallback
        }
    }

    val formattedRating: String
        get() = if (voteAverage > 0) String.format(Locale.US, "%.1f", voteAverage) else "NR"

    val posterUrl: String?
        get() = posterPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w500$it" }

    val backdropUrl: String?
        get() = backdropPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/original$it" }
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
    @Json(name = "number_of_episodes") val numberOfEpisodes: Int? = null
) {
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
        get() = posterPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w500$it" }

    val backdropUrl: String?
        get() = backdropPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/original$it" }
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

enum class StreamServer(
    val label: String,
    val originUrl: String,
    val description: String
) {
    VIDLINK(
        label = "VidLink Pro",
        originUrl = "https://vidlink.pro/",
        description = "Primary fast embed & stream player"
    ),
    VIDSRC_XYZ(
        label = "VidSrc XYZ",
        originUrl = "https://vidsrc.xyz/",
        description = "Mirror stream host"
    ),
    VIDSRC_TO(
        label = "VidSrc To",
        originUrl = "https://vidsrc.to/",
        description = "Secondary mirror stream host"
    ),
    EMBED_SU(
        label = "Embed.su",
        originUrl = "https://embed.su/",
        description = "Backup embed host"
    );

    fun buildEmbedUrl(mediaType: String, tmdbId: Int, season: Int = 1, episode: Int = 1): String {
        val isTv = mediaType.equals("tv", ignoreCase = true)
        return when (this) {
            VIDLINK -> if (isTv) {
                "https://vidlink.pro/tv/$tmdbId/$season/$episode?primaryColor=0A84FF&secondaryColor=1C1C1E&iconColor=FFFFFF&autoplay=true"
            } else {
                "https://vidlink.pro/movie/$tmdbId?primaryColor=0A84FF&secondaryColor=1C1C1E&iconColor=FFFFFF&autoplay=true"
            }
            VIDSRC_XYZ -> if (isTv) {
                "https://vidsrc.xyz/embed/tv/$tmdbId/$season-$episode"
            } else {
                "https://vidsrc.xyz/embed/movie/$tmdbId"
            }
            VIDSRC_TO -> if (isTv) {
                "https://vidsrc.to/embed/tv/$tmdbId/$season/$episode"
            } else {
                "https://vidsrc.to/embed/movie/$tmdbId"
            }
            EMBED_SU -> if (isTv) {
                "https://embed.su/embed/tv/$tmdbId/$season/$episode"
            } else {
                "https://embed.su/embed/movie/$tmdbId"
            }
        }
    }

    companion object {
        fun fromName(name: String?): StreamServer {
            return entries.firstOrNull { it.name == name } ?: VIDLINK
        }
    }
}

enum class DownloadQuality(val label: String, val estimatedBytes: Long) {
    FHD_1080("1080p Full HD", 1_450_000_000L),
    HD_720("720p HD", 780_000_000L),
    SD_480("480p Data Saver", 360_000_000L)
}

object SampleStreamCatalog {
    const val DEFAULT_SAMPLE_MP4 =
        "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4"
    const val DEFAULT_SAMPLE_FILENAME = "ForBiggerBlazes_720p_SVTV.mp4"
}

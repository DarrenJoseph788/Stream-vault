package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.TmdbMediaItem
import com.example.data.model.resolveTmdbOrFullImageUrl

@Entity(tableName = "watchlist")
data class WatchlistEntity(
    @PrimaryKey val uniqueKey: String,
    val tmdbId: Int,
    val mediaType: String,
    val title: String,
    val posterPath: String?,
    val backdropPath: String?,
    val overview: String,
    val voteAverage: Double,
    val releaseYear: String,
    val addedAt: Long = System.currentTimeMillis()
) {
    val archiveIdentifier: String?
        get() = if (mediaType == "archive") uniqueKey.removePrefix("archive_") else null

    fun toMediaItem(): TmdbMediaItem = TmdbMediaItem(
        id = tmdbId,
        title = if (mediaType != "tv") title else null,
        name = if (mediaType == "tv") title else null,
        overview = overview,
        posterPath = posterPath,
        backdropPath = backdropPath,
        releaseDate = if (mediaType != "tv") releaseYear else null,
        firstAirDate = if (mediaType == "tv") releaseYear else null,
        voteAverage = voteAverage,
        mediaType = mediaType,
        archiveIdentifier = archiveIdentifier
    )

    companion object {
        fun keyFor(mediaType: String, tmdbId: Int, archiveIdentifier: String? = null): String {
            return if (mediaType == "archive" && !archiveIdentifier.isNullOrBlank()) {
                "archive_$archiveIdentifier"
            } else {
                "${mediaType}_$tmdbId"
            }
        }
    }
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED
}

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val tmdbId: Int,
    val mediaType: String,
    val title: String,
    val releaseYear: String = "",
    val posterPath: String?,
    val backdropPath: String?,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    val quality: String,
    val sourceUrl: String,
    val headersJson: String = "",
    val localFilePath: String,
    val fileUri: String,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val status: String = DownloadStatus.QUEUED.name,
    val errorMessage: String? = null,
    val downloadedAt: Long = System.currentTimeMillis(),
    val systemDownloadId: Long = -1L
) {
    val downloadStatus: DownloadStatus
        get() = DownloadStatus.entries.firstOrNull { it.name == status } ?: DownloadStatus.QUEUED

    val progressFraction: Float
        get() = when {
            downloadStatus == DownloadStatus.COMPLETED -> 1f
            totalBytes > 0L -> (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    val progressPercent: Int
        get() = (progressFraction * 100).toInt()

    val posterUrl: String?
        get() = resolveTmdbOrFullImageUrl(posterPath, size = "w500")

    val displaySubtitle: String
        get() = when {
            mediaType == "archive" -> "Archive.org · Free Movie"
            mediaType == "tv" && season != null && episode != null -> {
                val epPart = episodeTitle?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                "S${season.toString().padStart(2, '0')}E${episode.toString().padStart(2, '0')}$epPart"
            }
            else -> "Movie · $quality"
        }

    companion object {
        fun buildId(
            mediaType: String,
            tmdbId: Int,
            season: Int? = null,
            episode: Int? = null,
            archiveIdentifier: String? = null
        ): String {
            return when {
                mediaType == "archive" && !archiveIdentifier.isNullOrBlank() -> "archive_$archiveIdentifier"
                mediaType == "tv" && season != null && episode != null -> "tv_${tmdbId}_s${season}_e${episode}"
                else -> "${mediaType}_${tmdbId}"
            }
        }
    }
}

package com.example.data.repository

import com.example.data.local.TmdbConnectionConfig
import com.example.data.local.WatchlistDao
import com.example.data.local.WatchlistEntity
import com.example.data.model.TmdbMediaDetail
import com.example.data.model.TmdbMediaItem
import com.example.data.model.TmdbSeasonDetail
import com.example.data.remote.TmdbApiService
import com.example.data.remote.TmdbClient
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import retrofit2.HttpException

data class HomeFeedData(
    val heroItem: TmdbMediaItem?,
    val trending: List<TmdbMediaItem>,
    val popularMovies: List<TmdbMediaItem>,
    val topRatedMovies: List<TmdbMediaItem>,
    val popularTv: List<TmdbMediaItem>,
    val actionMovies: List<TmdbMediaItem>,
    val sciFiMovies: List<TmdbMediaItem>
)

data class MoviesCatalogData(
    val popular: List<TmdbMediaItem>,
    val topRated: List<TmdbMediaItem>,
    val action: List<TmdbMediaItem>,
    val sciFi: List<TmdbMediaItem>,
    val thriller: List<TmdbMediaItem>
)

data class TvCatalogData(
    val popular: List<TmdbMediaItem>,
    val topRated: List<TmdbMediaItem>,
    val actionAdventure: List<TmdbMediaItem>,
    val sciFiFantasy: List<TmdbMediaItem>
)

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String, val isAuthError: Boolean = false) : UiState<Nothing>
}

class MediaRepository(
    private val api: TmdbApiService,
    private val watchlistDao: WatchlistDao
) {
    val watchlist: Flow<List<WatchlistEntity>> = watchlistDao.getAllWatchlist()

    fun isInWatchlist(mediaType: String, tmdbId: Int): Flow<Boolean> =
        watchlistDao.isInWatchlist(WatchlistEntity.keyFor(mediaType, tmdbId))

    suspend fun toggleWatchlist(
        tmdbId: Int,
        mediaType: String,
        title: String,
        posterPath: String?,
        backdropPath: String?,
        overview: String,
        voteAverage: Double,
        releaseYear: String,
        currentlySaved: Boolean
    ) {
        val key = WatchlistEntity.keyFor(mediaType, tmdbId)
        if (currentlySaved) {
            watchlistDao.deleteByKey(key)
        } else {
            watchlistDao.insert(
                WatchlistEntity(
                    uniqueKey = key,
                    tmdbId = tmdbId,
                    mediaType = mediaType,
                    title = title,
                    posterPath = posterPath,
                    backdropPath = backdropPath,
                    overview = overview,
                    voteAverage = voteAverage,
                    releaseYear = releaseYear
                )
            )
        }
    }

    suspend fun removeFromWatchlist(uniqueKey: String) {
        watchlistDao.deleteByKey(uniqueKey)
    }

    suspend fun fetchHomeFeed(connection: TmdbConnectionConfig): Result<HomeFeedData> =
        runApiCall(connection) { apiKey ->
            coroutineScope {
                val trendingDeferred = async { api.getTrendingAll(apiKey) }
                val popularMoviesDeferred = async { api.getPopularMovies(apiKey) }
                val topRatedMoviesDeferred = async { api.getTopRatedMovies(apiKey) }
                val popularTvDeferred = async { api.getPopularTv(apiKey) }
                val actionDeferred = async { api.discoverMoviesByGenre(apiKey, genreId = "28") }
                val sciFiDeferred = async { api.discoverMoviesByGenre(apiKey, genreId = "878") }

                val trending = trendingDeferred.await().results.filter {
                    it.mediaType == "movie" || it.mediaType == "tv" || !it.posterPath.isNullOrBlank()
                }
                HomeFeedData(
                    heroItem = trending.firstOrNull { !it.backdropPath.isNullOrBlank() } ?: trending.firstOrNull(),
                    trending = trending,
                    popularMovies = popularMoviesDeferred.await().results.map { it.copy(mediaType = "movie") },
                    topRatedMovies = topRatedMoviesDeferred.await().results.map { it.copy(mediaType = "movie") },
                    popularTv = popularTvDeferred.await().results.map { it.copy(mediaType = "tv") },
                    actionMovies = actionDeferred.await().results.map { it.copy(mediaType = "movie") },
                    sciFiMovies = sciFiDeferred.await().results.map { it.copy(mediaType = "movie") }
                )
            }
        }

    suspend fun fetchMoviesCatalog(connection: TmdbConnectionConfig): Result<MoviesCatalogData> =
        runApiCall(connection) { apiKey ->
            coroutineScope {
                val popular = async { api.getPopularMovies(apiKey) }
                val topRated = async { api.getTopRatedMovies(apiKey) }
                val action = async { api.discoverMoviesByGenre(apiKey, "28") }
                val sciFi = async { api.discoverMoviesByGenre(apiKey, "878") }
                val thriller = async { api.discoverMoviesByGenre(apiKey, "53") }
                MoviesCatalogData(
                    popular = popular.await().results.map { it.copy(mediaType = "movie") },
                    topRated = topRated.await().results.map { it.copy(mediaType = "movie") },
                    action = action.await().results.map { it.copy(mediaType = "movie") },
                    sciFi = sciFi.await().results.map { it.copy(mediaType = "movie") },
                    thriller = thriller.await().results.map { it.copy(mediaType = "movie") }
                )
            }
        }

    suspend fun fetchTvCatalog(connection: TmdbConnectionConfig): Result<TvCatalogData> =
        runApiCall(connection) { apiKey ->
            coroutineScope {
                val popular = async { api.getPopularTv(apiKey) }
                val topRated = async { api.getTopRatedTv(apiKey) }
                val actionAdv = async { api.discoverTvByGenre(apiKey, "10759") }
                val sciFiFan = async { api.discoverTvByGenre(apiKey, "10765") }
                TvCatalogData(
                    popular = popular.await().results.map { it.copy(mediaType = "tv") },
                    topRated = topRated.await().results.map { it.copy(mediaType = "tv") },
                    actionAdventure = actionAdv.await().results.map { it.copy(mediaType = "tv") },
                    sciFiFantasy = sciFiFan.await().results.map { it.copy(mediaType = "tv") }
                )
            }
        }

    suspend fun searchMulti(connection: TmdbConnectionConfig, query: String): Result<List<TmdbMediaItem>> =
        runApiCall(connection) { apiKey ->
            api.searchMulti(apiKey, query).results.filter {
                (it.mediaType == "movie" || it.mediaType == "tv") &&
                    (!it.posterPath.isNullOrBlank() || !it.backdropPath.isNullOrBlank())
            }
        }

    suspend fun fetchMediaDetail(
        connection: TmdbConnectionConfig,
        mediaType: String,
        tmdbId: Int
    ): Result<TmdbMediaDetail> = runApiCall(connection) { apiKey ->
        if (mediaType == "tv") {
            api.getTvDetail(tmdbId, apiKey)
        } else {
            api.getMovieDetail(tmdbId, apiKey)
        }
    }

    suspend fun fetchSeasonEpisodes(
        connection: TmdbConnectionConfig,
        tvId: Int,
        seasonNumber: Int
    ): Result<TmdbSeasonDetail> = runApiCall(connection) { apiKey ->
        api.getTvSeasonDetail(tvId, seasonNumber, apiKey)
    }

    private suspend fun <T> runApiCall(
        connection: TmdbConnectionConfig,
        block: suspend (apiKey: String?) -> T
    ): Result<T> {
        return try {
            TmdbClient.setBaseUrl(connection.effectiveBaseUrl)
            Result.success(block(connection.requestApiKey))
        } catch (e: HttpException) {
            val message = when (e.code()) {
                401 -> "TMDB rejected the request (401). Check your TMDB proxy worker secret or enter a valid TMDB v3 API key in Settings."
                404 -> "Requested title was not found on TMDB."
                429 -> "TMDB rate limit reached. Please wait a moment and try again."
                else -> "TMDB API error (${e.code()}): ${e.message()}"
            }
            Result.failure(TmdbApiException(message, isAuthError = e.code() == 401))
        } catch (e: Exception) {
            Result.failure(TmdbApiException(e.localizedMessage ?: "Network error while contacting TMDB."))
        }
    }
}

class TmdbApiException(
    override val message: String,
    val isAuthError: Boolean = false
) : Exception(message)

package com.example.data.remote

import com.example.data.model.TmdbMediaDetail
import com.example.data.model.TmdbMediaItem
import com.example.data.model.TmdbPagedResponse
import com.example.data.model.TmdbSeasonDetail
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface TmdbApiService {

    @GET("trending/all/week")
    suspend fun getTrendingAll(
        @Query("api_key") apiKey: String? = null,
        @Query("page") page: Int = 1
    ): TmdbPagedResponse<TmdbMediaItem>

    @GET("movie/popular")
    suspend fun getPopularMovies(
        @Query("api_key") apiKey: String? = null,
        @Query("page") page: Int = 1
    ): TmdbPagedResponse<TmdbMediaItem>

    @GET("movie/top_rated")
    suspend fun getTopRatedMovies(
        @Query("api_key") apiKey: String? = null,
        @Query("page") page: Int = 1
    ): TmdbPagedResponse<TmdbMediaItem>

    @GET("tv/popular")
    suspend fun getPopularTv(
        @Query("api_key") apiKey: String? = null,
        @Query("page") page: Int = 1
    ): TmdbPagedResponse<TmdbMediaItem>

    @GET("tv/top_rated")
    suspend fun getTopRatedTv(
        @Query("api_key") apiKey: String? = null,
        @Query("page") page: Int = 1
    ): TmdbPagedResponse<TmdbMediaItem>

    @GET("discover/movie")
    suspend fun discoverMoviesByGenre(
        @Query("api_key") apiKey: String? = null,
        @Query("with_genres") genreId: String,
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("page") page: Int = 1
    ): TmdbPagedResponse<TmdbMediaItem>

    @GET("discover/tv")
    suspend fun discoverTvByGenre(
        @Query("api_key") apiKey: String? = null,
        @Query("with_genres") genreId: String,
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("page") page: Int = 1
    ): TmdbPagedResponse<TmdbMediaItem>

    @GET("search/multi")
    suspend fun searchMulti(
        @Query("api_key") apiKey: String? = null,
        @Query("query") query: String,
        @Query("include_adult") includeAdult: Boolean = false,
        @Query("page") page: Int = 1
    ): TmdbPagedResponse<TmdbMediaItem>

    @GET("movie/{movie_id}")
    suspend fun getMovieDetail(
        @Path("movie_id") movieId: Int,
        @Query("api_key") apiKey: String? = null,
        @Query("append_to_response") append: String = "credits,similar"
    ): TmdbMediaDetail

    @GET("tv/{tv_id}")
    suspend fun getTvDetail(
        @Path("tv_id") tvId: Int,
        @Query("api_key") apiKey: String? = null,
        @Query("append_to_response") append: String = "credits,similar"
    ): TmdbMediaDetail

    @GET("tv/{tv_id}/season/{season_number}")
    suspend fun getTvSeasonDetail(
        @Path("tv_id") tvId: Int,
        @Path("season_number") seasonNumber: Int,
        @Query("api_key") apiKey: String? = null
    ): TmdbSeasonDetail
}

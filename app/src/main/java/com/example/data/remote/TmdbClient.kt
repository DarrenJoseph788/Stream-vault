package com.example.data.remote

import com.example.data.local.TmdbConnectionConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object TmdbClient {

    private const val BASE_URL = TmdbConnectionConfig.DEFAULT_TMDB_BASE_URL
    private val defaultBaseHttpUrl: HttpUrl = BASE_URL.toHttpUrl()

    @Volatile
    private var activeBaseHttpUrl: HttpUrl = defaultBaseHttpUrl

    fun setBaseUrl(rawUrl: String) {
        val normalized = TmdbConnectionConfig.normalizeTmdbProxyBaseUrl(rawUrl)
        activeBaseHttpUrl = normalized?.toHttpUrlOrNull() ?: defaultBaseHttpUrl
    }

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val dynamicBaseUrlInterceptor = Interceptor { chain ->
        val originalRequest = chain.request()
        val targetBase = activeBaseHttpUrl
        if (targetBase == defaultBaseHttpUrl) {
            return@Interceptor chain.proceed(originalRequest)
        }

        val originalUrl = originalRequest.url
        val relativeEndpoint = originalUrl.encodedPath
            .removePrefix("/3/")
            .removePrefix("/")
        val basePath = targetBase.encodedPath.trimEnd('/')
        val combinedPath = if (basePath.isEmpty()) {
            "/$relativeEndpoint"
        } else {
            "$basePath/$relativeEndpoint"
        }

        val rewrittenUrl = originalUrl.newBuilder()
            .scheme(targetBase.scheme)
            .host(targetBase.host)
            .port(targetBase.port)
            .encodedPath(combinedPath)
            .build()

        chain.proceed(
            originalRequest.newBuilder()
                .url(rewrittenUrl)
                .build()
        )
    }

    private val apiOkHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .addInterceptor(dynamicBaseUrlInterceptor)
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
        )
        .build()

    val downloadOkHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val api: TmdbApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(apiOkHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(TmdbApiService::class.java)
    }
}

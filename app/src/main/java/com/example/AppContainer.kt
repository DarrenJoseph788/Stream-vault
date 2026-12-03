package com.example

import android.content.Context
import com.example.data.ads.AdMobController
import com.example.data.local.SettingsDataStore
import com.example.data.local.StreamVaultDatabase
import com.example.data.remote.DirectMediaResolver
import com.example.data.remote.MediaStreamResolver
import com.example.data.remote.TmdbClient
import com.example.data.repository.DownloadRepository
import com.example.data.repository.MediaRepository
import com.streamvault.downloads.JellyfinDownloadManager

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database = StreamVaultDatabase.getInstance(appContext)

    val settingsDataStore = SettingsDataStore(appContext)
    val streamResolver = MediaStreamResolver(appContext)
    val directMediaResolver = DirectMediaResolver(
        okHttpClient = TmdbClient.downloadOkHttp
    )
    val jellyfinDownloadManager = JellyfinDownloadManager(
        context = appContext,
        client = TmdbClient.downloadOkHttp
    )
    val mediaRepository = MediaRepository(
        api = TmdbClient.api,
        watchlistDao = database.watchlistDao()
    )
    val downloadRepository = DownloadRepository(
        context = appContext,
        downloadDao = database.downloadDao(),
        settingsDataStore = settingsDataStore,
        streamResolver = streamResolver,
        directMediaResolver = directMediaResolver,
        jellyfinDownloadManager = jellyfinDownloadManager
    )
    val adMobController = AdMobController(appContext)
}

package com.example

import android.content.Context
import com.example.data.ads.AdMobController
import com.example.data.local.SettingsDataStore
import com.example.data.local.StreamVaultDatabase
import com.example.data.remote.TmdbClient
import com.example.data.repository.DownloadRepository
import com.example.data.repository.MediaRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database = StreamVaultDatabase.getInstance(appContext)

    val settingsDataStore = SettingsDataStore(appContext)
    val mediaRepository = MediaRepository(
        api = TmdbClient.api,
        watchlistDao = database.watchlistDao()
    )
    val downloadRepository = DownloadRepository(
        context = appContext,
        downloadDao = database.downloadDao(),
        okHttpClient = TmdbClient.downloadOkHttp
    )
    val adMobController = AdMobController(appContext)
}

package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.DownloadEntity
import com.example.data.local.SettingsDataStore
import com.example.data.model.CustomHeaderConfig
import com.example.data.model.CustomHeaderPreset
import com.example.data.model.DownloadQuality
import com.example.data.remote.MediaStreamResolver
import com.example.data.remote.StreamResolutionResult
import com.example.data.repository.DownloadRepository
import com.example.data.repository.DownloadRequest
import com.example.ui.util.LocalFolderVideo
import com.example.ui.util.StorageAccessHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DownloadsViewModel(
    private val downloadRepository: DownloadRepository,
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    val downloads: StateFlow<List<DownloadEntity>> = downloadRepository.allDownloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalStorageBytes: StateFlow<Long> = downloadRepository.totalStorageBytes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val lastCustomHeaders: StateFlow<CustomHeaderConfig> = settingsDataStore.lastCustomHeadersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CustomHeaderConfig())

    val headerPresets: StateFlow<List<CustomHeaderPreset>> = settingsDataStore.customHeaderPresetsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val storageFolderUri: StateFlow<String> = settingsDataStore.storageFolderUriFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val storagePromptDismissed: StateFlow<Boolean> = settingsDataStore.storagePromptDismissedFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    private val _localFolderVideos = MutableStateFlow<List<LocalFolderVideo>>(emptyList())
    val localFolderVideos: StateFlow<List<LocalFolderVideo>> = _localFolderVideos.asStateFlow()

    fun onStorageTreeGranted(context: Context, treeUri: Uri) {
        viewModelScope.launch {
            val persisted = StorageAccessHelper.persistTreePermission(context, treeUri)
            if (persisted || treeUri.toString().isNotBlank()) {
                val uriString = treeUri.toString()
                settingsDataStore.saveStorageFolderUri(uriString)
                refreshLocalFolderVideos(context, uriString)
            }
        }
    }

    fun onLegacyStorageGranted(context: Context) {
        viewModelScope.launch {
            settingsDataStore.saveStorageFolderUri(StorageAccessHelper.LEGACY_PUBLIC_DOWNLOADS)
            refreshLocalFolderVideos(context, StorageAccessHelper.LEGACY_PUBLIC_DOWNLOADS)
        }
    }

    fun clearStorageAccess(context: Context) {
        viewModelScope.launch {
            val current = settingsDataStore.storageFolderUriFlow.first()
            StorageAccessHelper.releaseTreePermission(context, current)
            settingsDataStore.clearStorageFolderUri()
            _localFolderVideos.value = emptyList()
        }
    }

    fun dismissStoragePrompt() {
        viewModelScope.launch {
            settingsDataStore.markStoragePromptDismissed()
        }
    }

    fun refreshLocalFolderVideos(context: Context, uriOverride: String? = null) {
        viewModelScope.launch {
            val savedUri = uriOverride ?: settingsDataStore.storageFolderUriFlow.first()
            val files = withContext(Dispatchers.IO) {
                StorageAccessHelper.listVideosInGrantedFolder(context, savedUri)
            }
            _localFolderVideos.value = files
        }
    }

    fun triggerBackgroundDownload(
        tmdbId: Int,
        mediaType: String,
        title: String,
        releaseYear: String = "",
        posterPath: String?,
        backdropPath: String?,
        season: Int? = null,
        episode: Int? = null,
        episodeTitle: String? = null,
        quality: DownloadQuality = DownloadQuality.HD_720,
        explicitUrlHint: String = "",
        onFeedback: (String) -> Unit
    ) {
        viewModelScope.launch {
            val msg = downloadRepository.autoDownload(
                DownloadRequest(
                    tmdbId = tmdbId,
                    mediaType = mediaType,
                    title = title,
                    releaseYear = releaseYear,
                    posterPath = posterPath,
                    backdropPath = backdropPath,
                    season = season,
                    episode = episode,
                    episodeTitle = episodeTitle,
                    quality = quality,
                    sourceUrl = explicitUrlHint
                )
            )
            onFeedback(msg)
        }
    }

    fun triggerBackgroundBulkDownload(
        requests: List<DownloadRequest>,
        onFeedback: (String) -> Unit
    ) {
        viewModelScope.launch {
            val msg = downloadRepository.autoBulkDownload(requests)
            onFeedback(msg)
        }
    }

    suspend fun resolveStream(
        tmdbId: Int,
        mediaType: String,
        season: Int? = null,
        episode: Int? = null,
        quality: DownloadQuality = DownloadQuality.HD_720,
        explicitUrlHint: String? = null
    ): StreamResolutionResult {
        return downloadRepository.resolveStream(
            tmdbId = tmdbId,
            mediaType = mediaType,
            season = season,
            episode = episode,
            quality = quality,
            explicitUrlHint = explicitUrlHint
        )
    }

    fun startDownload(
        tmdbId: Int,
        mediaType: String,
        title: String,
        releaseYear: String = "",
        posterPath: String?,
        backdropPath: String?,
        season: Int? = null,
        episode: Int? = null,
        episodeTitle: String? = null,
        quality: DownloadQuality,
        sourceUrl: String = "",
        customHeaders: CustomHeaderConfig = MediaStreamResolver.defaultMediaHeaders()
    ): String {
        return downloadRepository.startDownload(
            DownloadRequest(
                tmdbId = tmdbId,
                mediaType = mediaType,
                title = title,
                releaseYear = releaseYear,
                posterPath = posterPath,
                backdropPath = backdropPath,
                season = season,
                episode = episode,
                episodeTitle = episodeTitle,
                quality = quality,
                sourceUrl = sourceUrl,
                customHeaders = customHeaders
            )
        )
    }

    fun startBulkDownloads(requests: List<DownloadRequest>): Int {
        return downloadRepository.startBulkDownloads(requests)
    }

    fun deleteHeaderPreset(presetId: String) {
        viewModelScope.launch {
            settingsDataStore.deleteHeaderPreset(presetId)
        }
    }

    fun pauseDownload(id: String) = downloadRepository.pauseDownload(id)

    fun resumeDownload(id: String) = downloadRepository.resumeDownload(id)

    fun retryDownload(id: String) = downloadRepository.retryDownload(id)

    fun deleteDownload(id: String) = downloadRepository.deleteDownload(id)

    fun clearAllDownloads() = downloadRepository.clearAllDownloads()

    class Factory(
        private val downloadRepository: DownloadRepository,
        private val settingsDataStore: SettingsDataStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DownloadsViewModel(downloadRepository, settingsDataStore) as T
        }
    }
}

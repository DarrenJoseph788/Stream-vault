package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.DownloadEntity
import com.example.data.local.SettingsDataStore
import com.example.data.model.CustomHeaderConfig
import com.example.data.model.CustomHeaderPreset
import com.example.data.model.DownloadQuality
import com.example.data.repository.DownloadRepository
import com.example.data.repository.DownloadRequest
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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

    fun startDownload(
        tmdbId: Int,
        mediaType: String,
        title: String,
        posterPath: String?,
        backdropPath: String?,
        season: Int? = null,
        episode: Int? = null,
        episodeTitle: String? = null,
        quality: DownloadQuality,
        sourceUrl: String,
        customHeaders: CustomHeaderConfig
    ): String {
        viewModelScope.launch {
            settingsDataStore.saveCustomHeadersAndPreset(customHeaders)
        }
        return downloadRepository.startDownload(
            DownloadRequest(
                tmdbId = tmdbId,
                mediaType = mediaType,
                title = title,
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

    fun startBulkDownloads(
        requests: List<DownloadRequest>,
        customHeaders: CustomHeaderConfig
    ): Int {
        viewModelScope.launch {
            settingsDataStore.saveCustomHeadersAndPreset(customHeaders)
        }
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

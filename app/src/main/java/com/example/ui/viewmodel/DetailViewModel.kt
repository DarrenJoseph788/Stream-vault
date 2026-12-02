package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.DownloadEntity
import com.example.data.local.SettingsDataStore
import com.example.data.model.TmdbEpisode
import com.example.data.model.TmdbMediaDetail
import com.example.data.repository.DownloadRepository
import com.example.data.repository.MediaRepository
import com.example.data.repository.TmdbApiException
import com.example.data.repository.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DetailViewModel(
    private val tmdbId: Int,
    private val mediaType: String,
    private val archiveIdentifier: String?,
    private val mediaRepository: MediaRepository,
    private val downloadRepository: DownloadRepository,
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    private val isArchiveTitle: Boolean
        get() = mediaType == "archive" || !archiveIdentifier.isNullOrBlank()

    private val _detailState = MutableStateFlow<UiState<TmdbMediaDetail>>(UiState.Loading)
    val detailState: StateFlow<UiState<TmdbMediaDetail>> = _detailState.asStateFlow()

    private val _archiveMp4Url = MutableStateFlow<String?>(null)
    val archiveMp4Url: StateFlow<String?> = _archiveMp4Url.asStateFlow()

    private val _archiveStreamError = MutableStateFlow<String?>(null)
    val archiveStreamError: StateFlow<String?> = _archiveStreamError.asStateFlow()

    private val _archiveFileSizeBytes = MutableStateFlow(0L)
    val archiveFileSizeBytes: StateFlow<Long> = _archiveFileSizeBytes.asStateFlow()

    private val _episodesState = MutableStateFlow<UiState<List<TmdbEpisode>>>(UiState.Idle)
    val episodesState: StateFlow<UiState<List<TmdbEpisode>>> = _episodesState.asStateFlow()

    private val _selectedSeason = MutableStateFlow(1)
    val selectedSeason: StateFlow<Int> = _selectedSeason.asStateFlow()

    private val _selectedEpisode = MutableStateFlow(1)
    val selectedEpisode: StateFlow<Int> = _selectedEpisode.asStateFlow()

    val isInWatchlist: StateFlow<Boolean> =
        mediaRepository.isInWatchlist(mediaType, tmdbId, archiveIdentifier)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val allDownloads: StateFlow<List<DownloadEntity>> = downloadRepository.allDownloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        loadDetail()
    }

    fun loadDetail() {
        viewModelScope.launch {
            if (isArchiveTitle) {
                val safeIdentifier = archiveIdentifier?.trim().orEmpty()
                if (safeIdentifier.isEmpty()) {
                    _detailState.value = UiState.Error("Missing Archive.org movie identifier.")
                    return@launch
                }
                _detailState.value = UiState.Loading
                _archiveMp4Url.value = null
                _archiveStreamError.value = null
                _archiveFileSizeBytes.value = 0L

                mediaRepository.fetchArchiveDetail(safeIdentifier).fold(
                    onSuccess = { bundle ->
                        _detailState.value = UiState.Success(bundle.detail)
                        _archiveMp4Url.value = bundle.directMp4Url
                        _archiveStreamError.value = bundle.streamError
                        _archiveFileSizeBytes.value = bundle.mp4FileSizeBytes
                    },
                    onFailure = { err ->
                        _detailState.value = UiState.Error(
                            message = err.message ?: "Unable to load movie from Archive.org."
                        )
                    }
                )
                return@launch
            }

            val connection = settingsDataStore.tmdbConnectionFlow.first()
            if (!connection.isConfigured) {
                _detailState.value = UiState.Error(
                    "TMDB proxy URL or personal API key is not configured.",
                    isAuthError = true
                )
                return@launch
            }
            _detailState.value = UiState.Loading
            mediaRepository.fetchMediaDetail(connection, mediaType, tmdbId).fold(
                onSuccess = { detail ->
                    _detailState.value = UiState.Success(detail)
                    if (mediaType == "tv") {
                        val firstSeason = detail.seasons
                            .firstOrNull { it.seasonNumber >= 1 }?.seasonNumber
                            ?: detail.seasons.firstOrNull()?.seasonNumber
                            ?: 1
                        selectSeason(firstSeason)
                    }
                },
                onFailure = { err ->
                    _detailState.value = UiState.Error(
                        message = err.message ?: "Failed to load title details.",
                        isAuthError = (err as? TmdbApiException)?.isAuthError == true
                    )
                }
            )
        }
    }

    fun selectSeason(seasonNumber: Int) {
        _selectedSeason.value = seasonNumber
        _selectedEpisode.value = 1
        viewModelScope.launch {
            val connection = settingsDataStore.tmdbConnectionFlow.first()
            if (!connection.isConfigured) return@launch
            _episodesState.value = UiState.Loading
            mediaRepository.fetchSeasonEpisodes(connection, tmdbId, seasonNumber).fold(
                onSuccess = { season ->
                    _episodesState.value = UiState.Success(season.episodes)
                },
                onFailure = { err ->
                    _episodesState.value = UiState.Error(
                        err.message ?: "Unable to load episodes."
                    )
                }
            )
        }
    }

    fun toggleWatchlist(detail: TmdbMediaDetail) {
        viewModelScope.launch {
            mediaRepository.toggleWatchlist(
                tmdbId = detail.id,
                mediaType = mediaType,
                title = detail.displayTitle,
                posterPath = detail.posterPath,
                backdropPath = detail.backdropPath,
                overview = detail.overview.orEmpty(),
                voteAverage = detail.voteAverage,
                releaseYear = detail.releaseYear,
                currentlySaved = isInWatchlist.value,
                archiveIdentifier = detail.archiveIdentifier ?: archiveIdentifier
            )
        }
    }

    class Factory(
        private val tmdbId: Int,
        private val mediaType: String,
        private val archiveIdentifier: String?,
        private val mediaRepository: MediaRepository,
        private val downloadRepository: DownloadRepository,
        private val settingsDataStore: SettingsDataStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DetailViewModel(
                tmdbId = tmdbId,
                mediaType = mediaType,
                archiveIdentifier = archiveIdentifier,
                mediaRepository = mediaRepository,
                downloadRepository = downloadRepository,
                settingsDataStore = settingsDataStore
            ) as T
        }
    }
}

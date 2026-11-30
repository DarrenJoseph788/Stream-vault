package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.SettingsDataStore
import com.example.data.local.TmdbConnectionConfig
import com.example.data.local.WatchlistEntity
import com.example.data.model.TmdbMediaItem
import com.example.data.repository.HomeFeedData
import com.example.data.repository.MediaRepository
import com.example.data.repository.MoviesCatalogData
import com.example.data.repository.TmdbApiException
import com.example.data.repository.TvCatalogData
import com.example.data.repository.UiState
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
class HomeViewModel(
    private val mediaRepository: MediaRepository,
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    val tmdbConnection: StateFlow<TmdbConnectionConfig> = settingsDataStore.tmdbConnectionFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, TmdbConnectionConfig())

    val watchlist: StateFlow<List<WatchlistEntity>> = mediaRepository.watchlist
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _homeState = MutableStateFlow<UiState<HomeFeedData>>(UiState.Idle)
    val homeState: StateFlow<UiState<HomeFeedData>> = _homeState.asStateFlow()

    private val _moviesState = MutableStateFlow<UiState<MoviesCatalogData>>(UiState.Idle)
    val moviesState: StateFlow<UiState<MoviesCatalogData>> = _moviesState.asStateFlow()

    private val _tvState = MutableStateFlow<UiState<TvCatalogData>>(UiState.Idle)
    val tvState: StateFlow<UiState<TvCatalogData>> = _tvState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchState = MutableStateFlow<UiState<List<TmdbMediaItem>>>(UiState.Idle)
    val searchState: StateFlow<UiState<List<TmdbMediaItem>>> = _searchState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsDataStore.tmdbConnectionFlow
                .distinctUntilChanged()
                .collectLatest { config ->
                    if (!config.isConfigured) {
                        _homeState.value = UiState.Idle
                        _moviesState.value = UiState.Idle
                        _tvState.value = UiState.Idle
                    } else {
                        loadAllCatalogs(config)
                    }
                }
        }

        viewModelScope.launch {
            _searchQuery
                .debounce(400L)
                .distinctUntilChanged()
                .collectLatest { query ->
                    val trimmed = query.trim()
                    if (trimmed.isEmpty()) {
                        _searchState.value = UiState.Idle
                    } else {
                        val config = settingsDataStore.tmdbConnectionFlow.first()
                        if (!config.isConfigured) {
                            _searchState.value = UiState.Error(
                                "Connect a TMDB proxy URL or enter a personal API key in Settings to search.",
                                isAuthError = true
                            )
                        } else {
                            performSearch(config, trimmed)
                        }
                    }
                }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearSearch() {
        _searchQuery.value = ""
        _searchState.value = UiState.Idle
    }

    fun refreshCatalogs() {
        viewModelScope.launch {
            val config = settingsDataStore.tmdbConnectionFlow.first()
            if (config.isConfigured) {
                loadAllCatalogs(config)
            }
        }
    }

    private fun loadAllCatalogs(config: TmdbConnectionConfig) {
        viewModelScope.launch {
            _homeState.value = UiState.Loading
            mediaRepository.fetchHomeFeed(config).fold(
                onSuccess = { _homeState.value = UiState.Success(it) },
                onFailure = { err ->
                    _homeState.value = UiState.Error(
                        message = err.message ?: "Unable to load Home feed.",
                        isAuthError = (err as? TmdbApiException)?.isAuthError == true
                    )
                }
            )
        }
        viewModelScope.launch {
            _moviesState.value = UiState.Loading
            mediaRepository.fetchMoviesCatalog(config).fold(
                onSuccess = { _moviesState.value = UiState.Success(it) },
                onFailure = { err ->
                    _moviesState.value = UiState.Error(
                        message = err.message ?: "Unable to load Movies catalog.",
                        isAuthError = (err as? TmdbApiException)?.isAuthError == true
                    )
                }
            )
        }
        viewModelScope.launch {
            _tvState.value = UiState.Loading
            mediaRepository.fetchTvCatalog(config).fold(
                onSuccess = { _tvState.value = UiState.Success(it) },
                onFailure = { err ->
                    _tvState.value = UiState.Error(
                        message = err.message ?: "Unable to load TV catalog.",
                        isAuthError = (err as? TmdbApiException)?.isAuthError == true
                    )
                }
            )
        }
    }

    private suspend fun performSearch(config: TmdbConnectionConfig, query: String) {
        _searchState.value = UiState.Loading
        mediaRepository.searchMulti(config, query).fold(
            onSuccess = { _searchState.value = UiState.Success(it) },
            onFailure = { err ->
                _searchState.value = UiState.Error(
                    message = err.message ?: "Search failed.",
                    isAuthError = (err as? TmdbApiException)?.isAuthError == true
                )
            }
        )
    }

    fun saveProxyUrl(url: String, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = settingsDataStore.saveProxyUrl(url)
            onComplete(ok)
        }
    }

    fun clearProxyUrl() {
        viewModelScope.launch {
            settingsDataStore.clearProxyUrl()
        }
    }

    fun saveApiKey(key: String) {
        viewModelScope.launch {
            settingsDataStore.saveApiKey(key)
        }
    }

    fun clearSavedApiKey() {
        viewModelScope.launch {
            settingsDataStore.clearApiKey()
        }
    }

    fun toggleWatchlist(item: TmdbMediaItem, currentlySaved: Boolean) {
        viewModelScope.launch {
            mediaRepository.toggleWatchlist(
                tmdbId = item.id,
                mediaType = item.resolvedMediaType(),
                title = item.displayTitle,
                posterPath = item.posterPath,
                backdropPath = item.backdropPath,
                overview = item.overview.orEmpty(),
                voteAverage = item.voteAverage,
                releaseYear = item.releaseYear,
                currentlySaved = currentlySaved
            )
        }
    }

    fun removeFromWatchlist(uniqueKey: String) {
        viewModelScope.launch {
            mediaRepository.removeFromWatchlist(uniqueKey)
        }
    }

    class Factory(
        private val mediaRepository: MediaRepository,
        private val settingsDataStore: SettingsDataStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(mediaRepository, settingsDataStore) as T
        }
    }
}

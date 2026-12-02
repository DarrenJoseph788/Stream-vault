package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.SettingsDataStore
import com.example.data.local.TmdbConnectionConfig
import com.example.data.local.WatchlistEntity
import com.example.data.model.TmdbMediaItem
import com.example.data.remote.ArchiveClient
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

    private val _freeMoviesState = MutableStateFlow<UiState<List<TmdbMediaItem>>>(UiState.Loading)
    val freeMoviesState: StateFlow<UiState<List<TmdbMediaItem>>> = _freeMoviesState.asStateFlow()

    private val _freeCatalogQuery = MutableStateFlow("")
    val freeCatalogQuery: StateFlow<String> = _freeCatalogQuery.asStateFlow()

    private val _freeCatalogState = MutableStateFlow<UiState<List<TmdbMediaItem>>>(UiState.Loading)
    val freeCatalogState: StateFlow<UiState<List<TmdbMediaItem>>> = _freeCatalogState.asStateFlow()

    private val _freeCatalogPage = MutableStateFlow(1)
    val freeCatalogPage: StateFlow<Int> = _freeCatalogPage.asStateFlow()

    private val _isLoadingMoreFree = MutableStateFlow(false)
    val isLoadingMoreFree: StateFlow<Boolean> = _isLoadingMoreFree.asStateFlow()

    private val _canLoadMoreFree = MutableStateFlow(true)
    val canLoadMoreFree: StateFlow<Boolean> = _canLoadMoreFree.asStateFlow()

    private val _moviesState = MutableStateFlow<UiState<MoviesCatalogData>>(UiState.Idle)
    val moviesState: StateFlow<UiState<MoviesCatalogData>> = _moviesState.asStateFlow()

    private val _tvState = MutableStateFlow<UiState<TvCatalogData>>(UiState.Idle)
    val tvState: StateFlow<UiState<TvCatalogData>> = _tvState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchState = MutableStateFlow<UiState<List<TmdbMediaItem>>>(UiState.Idle)
    val searchState: StateFlow<UiState<List<TmdbMediaItem>>> = _searchState.asStateFlow()

    private val _freeSearchResults = MutableStateFlow<List<TmdbMediaItem>>(emptyList())
    val freeSearchResults: StateFlow<List<TmdbMediaItem>> = _freeSearchResults.asStateFlow()

    init {
        loadFreeMoviesRow()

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
            _freeCatalogQuery
                .debounce(400L)
                .distinctUntilChanged()
                .collectLatest { query ->
                    loadFreeCatalog(query = query.trim(), page = 1, append = false)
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
                        _freeSearchResults.value = emptyList()
                    } else {
                        launch {
                            mediaRepository.fetchFreeMovies(query = trimmed, page = 1).onSuccess { list ->
                                _freeSearchResults.value = list
                            }.onFailure {
                                _freeSearchResults.value = emptyList()
                            }
                        }
                        val config = settingsDataStore.tmdbConnectionFlow.first()
                        if (!config.isConfigured) {
                            _searchState.value = UiState.Success(emptyList())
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
        _freeSearchResults.value = emptyList()
    }

    fun updateFreeCatalogQuery(query: String) {
        _freeCatalogQuery.value = query
    }

    fun refreshFreeMovies() {
        loadFreeMoviesRow()
        loadFreeCatalog(query = _freeCatalogQuery.value.trim(), page = 1, append = false)
    }

    fun loadNextFreeCatalogPage() {
        if (_isLoadingMoreFree.value || !_canLoadMoreFree.value) return
        val nextPage = _freeCatalogPage.value + 1
        loadFreeCatalog(query = _freeCatalogQuery.value.trim(), page = nextPage, append = true)
    }

    fun refreshCatalogs() {
        loadFreeMoviesRow()
        viewModelScope.launch {
            val config = settingsDataStore.tmdbConnectionFlow.first()
            if (config.isConfigured) {
                loadAllCatalogs(config)
            }
        }
    }

    private fun loadFreeMoviesRow() {
        viewModelScope.launch {
            _freeMoviesState.value = UiState.Loading
            mediaRepository.fetchFreeMovies(query = null, page = 1).fold(
                onSuccess = { _freeMoviesState.value = UiState.Success(it) },
                onFailure = { err ->
                    _freeMoviesState.value = UiState.Error(
                        message = err.message ?: "Unable to load Free Movies from Archive.org."
                    )
                }
            )
        }
    }

    private fun loadFreeCatalog(query: String, page: Int, append: Boolean) {
        viewModelScope.launch {
            if (append) {
                _isLoadingMoreFree.value = true
            } else {
                _freeCatalogState.value = UiState.Loading
                _freeCatalogPage.value = 1
                _canLoadMoreFree.value = true
            }

            mediaRepository.fetchFreeMovies(query = query.ifBlank { null }, page = page).fold(
                onSuccess = { items ->
                    _canLoadMoreFree.value = items.size >= ArchiveClient.DEFAULT_ROWS
                    _freeCatalogPage.value = page
                    if (append) {
                        val existing = (_freeCatalogState.value as? UiState.Success)?.data.orEmpty()
                        val merged = (existing + items).distinctBy { it.archiveIdentifier ?: it.id.toString() }
                        _freeCatalogState.value = UiState.Success(merged)
                    } else {
                        _freeCatalogState.value = UiState.Success(items)
                    }
                    _isLoadingMoreFree.value = false
                },
                onFailure = { err ->
                    _isLoadingMoreFree.value = false
                    if (!append) {
                        _freeCatalogState.value = UiState.Error(
                            message = err.message ?: "Unable to load Free Movies from Archive.org."
                        )
                    }
                }
            )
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
                currentlySaved = currentlySaved,
                archiveIdentifier = item.archiveIdentifier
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

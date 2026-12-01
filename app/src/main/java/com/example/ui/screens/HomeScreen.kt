package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.local.WatchlistEntity
import com.example.data.model.TmdbMediaItem
import com.example.data.repository.HomeFeedData
import com.example.data.repository.UiState
import com.example.ui.components.ApiKeyOnboardingCard
import com.example.ui.components.DownloadTarget
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.HeroBanner
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MediaCarouselRow
import com.example.ui.components.MediaLandscapeCard
import com.example.ui.components.Top10CarouselRow
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary

@Composable
fun HomeScreen(
    hasApiKey: Boolean,
    homeState: UiState<HomeFeedData>,
    searchQuery: String,
    searchState: UiState<List<TmdbMediaItem>>,
    watchlistKeys: Set<String>,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    onItemClick: (TmdbMediaItem) -> Unit,
    onWatchNow: (TmdbMediaItem) -> Unit,
    onToggleWatchlist: (TmdbMediaItem, Boolean) -> Unit,
    onRequestDownload: (DownloadTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    if (searchQuery.isNotBlank()) {
        SearchResultsContent(
            query = searchQuery,
            searchState = searchState,
            onItemClick = onItemClick,
            onRetry = onRetry,
            onOpenSettings = onOpenSettings,
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        if (!hasApiKey) {
            item {
                ApiKeyOnboardingCard(onConfigureKey = onOpenSettings)
            }
            return@LazyColumn
        }

        when (homeState) {
            UiState.Idle, UiState.Loading -> {
                item { LoadingStateView() }
            }
            is UiState.Error -> {
                item {
                    ErrorStateCard(
                        message = homeState.message,
                        isAuthError = homeState.isAuthError,
                        onRetry = onRetry,
                        onOpenSettings = onOpenSettings
                    )
                }
            }
            is UiState.Success -> {
                val feed = homeState.data
                val heroSlides = feed.trending
                    .take(10)
                    .ifEmpty { listOfNotNull(feed.heroItem) }
                if (heroSlides.isNotEmpty()) {
                    item {
                        HeroBanner(
                            items = heroSlides,
                            watchlistKeys = watchlistKeys,
                            onWatchNow = onWatchNow,
                            onToggleWatchlist = onToggleWatchlist,
                            onDownloadClick = { hero ->
                                onRequestDownload(
                                    DownloadTarget(
                                        tmdbId = hero.id,
                                        mediaType = hero.resolvedMediaType(),
                                        title = hero.displayTitle,
                                        releaseYear = hero.releaseYear,
                                        posterPath = hero.posterPath,
                                        backdropPath = hero.backdropPath
                                    )
                                )
                            }
                        )
                    }
                }

                item {
                    Top10CarouselRow(
                        title = "Top 10 This Week",
                        items = feed.trending,
                        onItemClick = onItemClick
                    )
                }

                item {
                    MediaCarouselRow(
                        title = "Popular Movies",
                        items = feed.popularMovies,
                        onItemClick = onItemClick
                    )
                }

                item {
                    MediaCarouselRow(
                        title = "Top Rated Movies",
                        items = feed.topRatedMovies,
                        onItemClick = onItemClick
                    )
                }

                item {
                    MediaCarouselRow(
                        title = "Popular TV Shows",
                        items = feed.popularTv,
                        onItemClick = onItemClick
                    )
                }

                item {
                    MediaCarouselRow(
                        title = "Action & Adrenaline",
                        items = feed.actionMovies,
                        onItemClick = onItemClick
                    )
                }

                item {
                    MediaCarouselRow(
                        title = "Sci-Fi & Future Worlds",
                        items = feed.sciFiMovies,
                        onItemClick = onItemClick
                    )
                }

                item { Spacer(modifier = Modifier.height(12.dp)) }
            }
        }
    }
}

@Composable
fun SearchResultsContent(
    query: String,
    searchState: UiState<List<TmdbMediaItem>>,
    onItemClick: (TmdbMediaItem) -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = "Results for \"$query\"",
            style = MaterialTheme.typography.headlineMedium,
            color = AppleTextPrimary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )

        when (searchState) {
            UiState.Idle, UiState.Loading -> {
                LoadingStateView()
            }
            is UiState.Error -> {
                ErrorStateCard(
                    message = searchState.message,
                    isAuthError = searchState.isAuthError,
                    onRetry = onRetry,
                    onOpenSettings = onOpenSettings
                )
            }
            is UiState.Success -> {
                val results = searchState.data
                if (results.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Outlined.SearchOff,
                        title = "No Matches Found",
                        subtitle = "Try another movie title, TV show, or keyword."
                    )
                } else {
                    Text(
                        text = "${results.size} titles found",
                        style = MaterialTheme.typography.labelMedium,
                        color = AppleTextSecondary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                    )
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 168.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(
                            items = results,
                            key = { "${it.resolvedMediaType()}_${it.id}" }
                        ) { item ->
                            MediaLandscapeCard(
                                item = item,
                                onClick = { onItemClick(item) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.TmdbMediaItem
import com.example.data.repository.HomeFeedData
import com.example.data.repository.UiState
import com.example.ui.components.ApiKeyOnboardingCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.HeroBanner
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MediaCarouselRow
import com.example.ui.components.MediaLandscapeCard
import com.example.ui.components.Top10CarouselRow
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.AppleCardSurface
import com.example.ui.theme.AppleHairline
import com.example.ui.theme.AppleObsidian
import com.example.ui.theme.ApplePureWhite
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary

@Composable
fun HomeScreen(
    hasApiKey: Boolean,
    homeState: UiState<HomeFeedData>,
    freeMoviesState: UiState<List<TmdbMediaItem>>,
    searchQuery: String,
    searchState: UiState<List<TmdbMediaItem>>,
    freeSearchResults: List<TmdbMediaItem>,
    watchlistKeys: Set<String>,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    onRetryFreeMovies: () -> Unit,
    onSeeAllFreeMovies: () -> Unit,
    onItemClick: (TmdbMediaItem) -> Unit,
    onToggleWatchlist: (TmdbMediaItem, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    if (searchQuery.isNotBlank()) {
        SearchResultsContent(
            query = searchQuery,
            searchState = searchState,
            freeSearchResults = freeSearchResults,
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
                FreeMoviesHomeSection(
                    freeMoviesState = freeMoviesState,
                    onItemClick = onItemClick,
                    onRetry = onRetryFreeMovies,
                    onSeeAll = onSeeAllFreeMovies
                )
            }
            item {
                ApiKeyOnboardingCard(onConfigureKey = onOpenSettings)
            }
            return@LazyColumn
        }

        when (homeState) {
            UiState.Idle, UiState.Loading -> {
                item {
                    FreeMoviesHomeSection(
                        freeMoviesState = freeMoviesState,
                        onItemClick = onItemClick,
                        onRetry = onRetryFreeMovies,
                        onSeeAll = onSeeAllFreeMovies
                    )
                }
                item { LoadingStateView() }
            }
            is UiState.Error -> {
                item {
                    FreeMoviesHomeSection(
                        freeMoviesState = freeMoviesState,
                        onItemClick = onItemClick,
                        onRetry = onRetryFreeMovies,
                        onSeeAll = onSeeAllFreeMovies
                    )
                }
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
                            onWatchNow = onItemClick,
                            onToggleWatchlist = onToggleWatchlist,
                            onDownloadClick = {}
                        )
                    }
                }

                item {
                    FreeMoviesHomeSection(
                        freeMoviesState = freeMoviesState,
                        onItemClick = onItemClick,
                        onRetry = onRetryFreeMovies,
                        onSeeAll = onSeeAllFreeMovies
                    )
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
private fun FreeMoviesHomeSection(
    freeMoviesState: UiState<List<TmdbMediaItem>>,
    onItemClick: (TmdbMediaItem) -> Unit,
    onRetry: () -> Unit,
    onSeeAll: () -> Unit
) {
    when (freeMoviesState) {
        UiState.Idle, UiState.Loading -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Free Movies",
                    style = MaterialTheme.typography.titleLarge,
                    color = AppleTextPrimary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        color = AppleBlue,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Loading Archive.org feature films…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppleTextSecondary
                    )
                }
            }
        }
        is UiState.Error -> {
            Surface(
                color = AppleCardSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, AppleHairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Free Movies Unavailable",
                            style = MaterialTheme.typography.titleMedium,
                            color = AppleTextPrimary
                        )
                        Text(
                            text = freeMoviesState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = AppleTextSecondary
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ApplePureWhite,
                            contentColor = AppleObsidian
                        ),
                        shape = CircleShape,
                        modifier = Modifier.testTag("retry_free_movies_home_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retry", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        is UiState.Success -> {
            val items = freeMoviesState.data
            if (items.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    MediaCarouselRow(
                        title = "Free Movies",
                        items = items,
                        onItemClick = onItemClick,
                        modifier = Modifier.testTag("home_free_movies_row")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Archive.org feature films · Play & Download free",
                            style = MaterialTheme.typography.labelMedium,
                            color = AppleTextSecondary
                        )
                        TextButton(
                            onClick = onSeeAll,
                            modifier = Modifier.testTag("see_all_free_movies_button")
                        ) {
                            Text("Free to Watch →", color = AppleBlue)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SearchResultsContent(
    query: String,
    searchState: UiState<List<TmdbMediaItem>>,
    freeSearchResults: List<TmdbMediaItem>,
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
                if (freeSearchResults.isNotEmpty()) {
                    MediaCarouselRow(
                        title = "Free Movies (Archive.org)",
                        items = freeSearchResults,
                        onItemClick = onItemClick,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                }
                LoadingStateView()
            }
            is UiState.Error -> {
                if (freeSearchResults.isNotEmpty()) {
                    MediaCarouselRow(
                        title = "Free Movies (Archive.org)",
                        items = freeSearchResults,
                        onItemClick = onItemClick,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                }
                ErrorStateCard(
                    message = searchState.message,
                    isAuthError = searchState.isAuthError,
                    onRetry = onRetry,
                    onOpenSettings = onOpenSettings
                )
            }
            is UiState.Success -> {
                val results = searchState.data
                if (results.isEmpty() && freeSearchResults.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Outlined.SearchOff,
                        title = "No Matches Found",
                        subtitle = "Try another movie title, TV show, or keyword."
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 168.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (freeSearchResults.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Text(
                                    text = "Free Movies (${freeSearchResults.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = AppleTextPrimary
                                )
                            }
                            items(
                                items = freeSearchResults,
                                key = { "free_${it.archiveIdentifier ?: it.id}" }
                            ) { item ->
                                MediaLandscapeCard(
                                    item = item,
                                    onClick = { onItemClick(item) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        if (results.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Text(
                                    text = "TMDB Catalog (${results.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = AppleTextPrimary,
                                    modifier = Modifier.padding(top = if (freeSearchResults.isNotEmpty()) 8.dp else 0.dp)
                                )
                            }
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
}

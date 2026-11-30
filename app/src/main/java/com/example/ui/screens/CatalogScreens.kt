package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.WatchlistEntity
import com.example.data.model.TmdbMediaItem
import com.example.data.repository.MoviesCatalogData
import com.example.data.repository.TvCatalogData
import com.example.data.repository.UiState
import com.example.ui.components.ApiKeyOnboardingCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MediaCarouselRow
import com.example.ui.components.MediaLandscapeCard
import com.example.ui.theme.AppleFrostedBorder
import com.example.ui.theme.AppleFrostedPill
import com.example.ui.theme.AppleObsidian
import com.example.ui.theme.ApplePureWhite
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary

@Composable
fun MoviesScreen(
    hasApiKey: Boolean,
    moviesState: UiState<MoviesCatalogData>,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    onItemClick: (TmdbMediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val filters = listOf("All", "Popular", "Top Rated", "Action", "Sci-Fi", "Thriller")
    var selectedFilter by remember { mutableStateOf("All") }

    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = "Movies",
            style = MaterialTheme.typography.headlineMedium,
            color = AppleTextPrimary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )

        if (!hasApiKey) {
            ApiKeyOnboardingCard(onConfigureKey = onOpenSettings)
            return
        }

        AppleFilterChipRow(
            filters = filters,
            selectedFilter = selectedFilter,
            onSelect = { selectedFilter = it }
        )

        when (moviesState) {
            UiState.Idle, UiState.Loading -> LoadingStateView()
            is UiState.Error -> ErrorStateCard(
                message = moviesState.message,
                isAuthError = moviesState.isAuthError,
                onRetry = onRetry,
                onOpenSettings = onOpenSettings
            )
            is UiState.Success -> {
                val data = moviesState.data
                if (selectedFilter == "All") {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 12.dp, bottom = 100.dp),
                        verticalArrangement = Arrangement.spacedBy(26.dp)
                    ) {
                        item { MediaCarouselRow("Popular Movies", data.popular, onItemClick) }
                        item { MediaCarouselRow("Top Rated", data.topRated, onItemClick) }
                        item { MediaCarouselRow("Action", data.action, onItemClick) }
                        item { MediaCarouselRow("Sci-Fi", data.sciFi, onItemClick) }
                        item { MediaCarouselRow("Thriller", data.thriller, onItemClick) }
                    }
                } else {
                    val gridItems = when (selectedFilter) {
                        "Popular" -> data.popular
                        "Top Rated" -> data.topRated
                        "Action" -> data.action
                        "Sci-Fi" -> data.sciFi
                        else -> data.thriller
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 168.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        items(gridItems, key = { it.id }) { item ->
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

@Composable
fun TvShowsScreen(
    hasApiKey: Boolean,
    tvState: UiState<TvCatalogData>,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    onItemClick: (TmdbMediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val filters = listOf("All", "Popular", "Top Rated", "Action & Adventure", "Sci-Fi & Fantasy")
    var selectedFilter by remember { mutableStateOf("All") }

    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = "TV Shows",
            style = MaterialTheme.typography.headlineMedium,
            color = AppleTextPrimary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )

        if (!hasApiKey) {
            ApiKeyOnboardingCard(onConfigureKey = onOpenSettings)
            return
        }

        AppleFilterChipRow(
            filters = filters,
            selectedFilter = selectedFilter,
            onSelect = { selectedFilter = it }
        )

        when (tvState) {
            UiState.Idle, UiState.Loading -> LoadingStateView()
            is UiState.Error -> ErrorStateCard(
                message = tvState.message,
                isAuthError = tvState.isAuthError,
                onRetry = onRetry,
                onOpenSettings = onOpenSettings
            )
            is UiState.Success -> {
                val data = tvState.data
                if (selectedFilter == "All") {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 12.dp, bottom = 100.dp),
                        verticalArrangement = Arrangement.spacedBy(26.dp)
                    ) {
                        item { MediaCarouselRow("Popular Series", data.popular, onItemClick) }
                        item { MediaCarouselRow("Top Rated Series", data.topRated, onItemClick) }
                        item { MediaCarouselRow("Action & Adventure", data.actionAdventure, onItemClick) }
                        item { MediaCarouselRow("Sci-Fi & Fantasy", data.sciFiFantasy, onItemClick) }
                    }
                } else {
                    val gridItems = when (selectedFilter) {
                        "Popular" -> data.popular
                        "Top Rated" -> data.topRated
                        "Action & Adventure" -> data.actionAdventure
                        else -> data.sciFiFantasy
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 168.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        items(gridItems, key = { it.id }) { item ->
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

@Composable
fun WatchlistScreen(
    watchlist: List<WatchlistEntity>,
    onItemClick: (TmdbMediaItem) -> Unit,
    onRemove: (String) -> Unit,
    onBrowseHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        RowHeader(
            title = "Up Next & Watchlist",
            subtitle = "${watchlist.size} saved ${if (watchlist.size == 1) "title" else "titles"}"
        )

        if (watchlist.isEmpty()) {
            EmptyStateView(
                icon = Icons.Outlined.BookmarkBorder,
                title = "Your Watchlist Is Empty",
                subtitle = "Tap + Up Next on any movie or TV series to save it here for quick access.",
                actionLabel = "Explore Catalog",
                onAction = onBrowseHome
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 168.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    items = watchlist,
                    key = { it.uniqueKey }
                ) { entry ->
                    val mediaItem = entry.toMediaItem()
                    Box(modifier = Modifier.fillMaxWidth()) {
                        MediaLandscapeCard(
                            item = mediaItem,
                            onClick = { onItemClick(mediaItem) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Surface(
                            color = AppleObsidian.copy(alpha = 0.72f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, AppleFrostedBorder),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .size(36.dp)
                        ) {
                            IconButton(
                                onClick = { onRemove(entry.uniqueKey) },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("remove_watchlist_${entry.uniqueKey}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.BookmarkRemove,
                                    contentDescription = "Remove ${entry.title} from watchlist",
                                    tint = AppleRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppleFilterChipRow(
    filters: List<String>,
    selectedFilter: String,
    onSelect: (String) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(filters) { filter ->
            val selected = selectedFilter == filter
            FilterChip(
                selected = selected,
                onClick = { onSelect(filter) },
                label = {
                    Text(
                        text = filter,
                        style = MaterialTheme.typography.labelLarge
                    )
                },
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = ApplePureWhite,
                    selectedLabelColor = AppleObsidian,
                    containerColor = AppleFrostedPill,
                    labelColor = AppleTextSecondary
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = AppleFrostedBorder,
                    selectedBorderColor = ApplePureWhite
                )
            )
        }
    }
}

@Composable
private fun RowHeader(title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = AppleTextPrimary
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = AppleTextSecondary
        )
    }
}

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadStatus
import com.example.data.model.TmdbCastMember
import com.example.data.model.TmdbEpisode
import com.example.data.model.TmdbMediaDetail
import com.example.data.model.TmdbMediaItem
import com.example.data.repository.UiState
import com.example.ui.components.BulkDownloadTarget
import com.example.ui.components.DownloadTarget
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MediaCarouselRow
import com.example.ui.components.MetaBadge
import com.example.ui.components.RatingBadge
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.AppleCardSurface
import com.example.ui.theme.AppleElevated
import com.example.ui.theme.AppleFrostedBorder
import com.example.ui.theme.AppleFrostedPill
import com.example.ui.theme.AppleHairline
import com.example.ui.theme.AppleMint
import com.example.ui.theme.AppleModalSurface
import com.example.ui.theme.AppleObsidian
import com.example.ui.theme.ApplePureWhite
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary

@Composable
fun DetailScreen(
    mediaType: String,
    detailState: UiState<TmdbMediaDetail>,
    episodesState: UiState<List<TmdbEpisode>>,
    selectedSeason: Int,
    selectedEpisode: Int,
    isInWatchlist: Boolean,
    downloads: List<DownloadEntity>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlayStream: (title: String, season: Int, episode: Int) -> Unit,
    onToggleWatchlist: (TmdbMediaDetail) -> Unit,
    onSelectSeason: (Int) -> Unit,
    onSelectEpisodeAndPlay: (title: String, episodeNumber: Int) -> Unit,
    onRequestDownload: (DownloadTarget) -> Unit,
    onRequestBulkDownload: (BulkDownloadTarget) -> Unit,
    onPlayOffline: (DownloadEntity) -> Unit,
    onNavigateToSimilar: (TmdbMediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val downloadsMap = remember(downloads) { downloads.associateBy { it.id } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AppleObsidian)
    ) {
        when (detailState) {
            UiState.Idle, UiState.Loading -> {
                Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                    DetailTopBarOverlay(onBack = onBack)
                    LoadingStateView()
                }
            }
            is UiState.Error -> {
                Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                    DetailTopBarOverlay(onBack = onBack)
                    ErrorStateCard(
                        message = detailState.message,
                        isAuthError = detailState.isAuthError,
                        onRetry = onRetry,
                        onOpenSettings = onOpenSettings
                    )
                }
            }
            is UiState.Success -> {
                val detail = detailState.data
                val currentDownloadId = DownloadEntity.buildId(
                    mediaType = mediaType,
                    tmdbId = detail.id,
                    season = if (mediaType == "tv") selectedSeason else null,
                    episode = if (mediaType == "tv") selectedEpisode else null
                )
                val currentDownload = downloadsMap[currentDownloadId]

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(bottom = 44.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    item {
                        DetailHeroHeader(
                            detail = detail,
                            mediaType = mediaType,
                            isInWatchlist = isInWatchlist,
                            onBack = onBack,
                            onWatchNow = {
                                onPlayStream(detail.displayTitle, selectedSeason, selectedEpisode)
                            },
                            onToggleWatchlist = { onToggleWatchlist(detail) },
                            onDownload = {
                                onRequestDownload(
                                    DownloadTarget(
                                        tmdbId = detail.id,
                                        mediaType = mediaType,
                                        title = detail.displayTitle,
                                        releaseYear = detail.releaseYear,
                                        posterPath = detail.posterPath,
                                        backdropPath = detail.backdropPath,
                                        season = if (mediaType == "tv") selectedSeason else null,
                                        episode = if (mediaType == "tv") selectedEpisode else null
                                    )
                                )
                            }
                        )
                    }

                    if (currentDownload?.downloadStatus == DownloadStatus.COMPLETED) {
                        item {
                            Surface(
                                color = AppleModalSurface,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, AppleMint.copy(alpha = 0.45f)),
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.OfflinePin,
                                            contentDescription = null,
                                            tint = AppleMint
                                        )
                                        Column {
                                            Text(
                                                text = "Downloaded Offline Copy Ready",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = AppleTextPrimary
                                            )
                                            Text(
                                                text = currentDownload.displaySubtitle,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = AppleTextSecondary
                                            )
                                        }
                                    }
                                    Button(
                                        onClick = { onPlayOffline(currentDownload) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ApplePureWhite,
                                            contentColor = AppleObsidian
                                        ),
                                        shape = CircleShape
                                    ) {
                                        Text("Play Offline", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    if (!detail.overview.isNullOrBlank()) {
                        item {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "About",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = AppleTextPrimary
                                )
                                if (!detail.tagline.isNullOrBlank()) {
                                    Text(
                                        text = "\"${detail.tagline}\"",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = AppleTextPrimary.copy(alpha = 0.85f),
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Text(
                                    text = detail.overview,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = AppleTextSecondary
                                )
                            }
                        }
                    }

                    if (mediaType == "tv" && detail.seasons.isNotEmpty()) {
                        item {
                            SeasonAndEpisodesSection(
                                detail = detail,
                                selectedSeason = selectedSeason,
                                selectedEpisode = selectedEpisode,
                                episodesState = episodesState,
                                downloadsMap = downloadsMap,
                                onSelectSeason = onSelectSeason,
                                onPlayEpisode = { epNum ->
                                    onSelectEpisodeAndPlay(detail.displayTitle, epNum)
                                },
                                onDownloadEpisode = { ep ->
                                    onRequestDownload(
                                        DownloadTarget(
                                            tmdbId = detail.id,
                                            mediaType = "tv",
                                            title = detail.displayTitle,
                                            releaseYear = detail.releaseYear,
                                            posterPath = detail.posterPath,
                                            backdropPath = detail.backdropPath,
                                            season = ep.seasonNumber,
                                            episode = ep.episodeNumber,
                                            episodeTitle = ep.name
                                        )
                                    )
                                },
                                onRequestBulkDownload = { episodes, preselected ->
                                    onRequestBulkDownload(
                                        BulkDownloadTarget(
                                            tmdbId = detail.id,
                                            title = detail.displayTitle,
                                            releaseYear = detail.releaseYear,
                                            posterPath = detail.posterPath,
                                            backdropPath = detail.backdropPath,
                                            season = selectedSeason,
                                            episodes = episodes,
                                            preselectedEpisodeNumbers = preselected
                                        )
                                    )
                                },
                                onPlayOffline = onPlayOffline
                            )
                        }
                    }

                    val cast = detail.credits?.cast.orEmpty().take(15)
                    if (cast.isNotEmpty()) {
                        item {
                            CastSection(cast = cast)
                        }
                    }

                    val similar = detail.similar?.results.orEmpty()
                        .filter { !it.posterPath.isNullOrBlank() || !it.backdropPath.isNullOrBlank() }
                        .map { it.copy(mediaType = mediaType) }
                    if (similar.isNotEmpty()) {
                        item {
                            MediaCarouselRow(
                                title = "Related",
                                items = similar,
                                onItemClick = onNavigateToSimilar
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailTopBarOverlay(onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = AppleObsidian.copy(alpha = 0.65f),
            shape = CircleShape,
            border = BorderStroke(1.dp, AppleFrostedBorder)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("detail_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Navigate back",
                    tint = AppleTextPrimary
                )
            }
        }
    }
}

@Composable
private fun DetailHeroHeader(
    detail: TmdbMediaDetail,
    mediaType: String,
    isInWatchlist: Boolean,
    onBack: () -> Unit,
    onWatchNow: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onDownload: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(410.dp)
            .background(AppleObsidian)
    ) {
        AsyncImage(
            model = detail.backdropUrl ?: detail.posterUrl,
            contentDescription = detail.displayTitle,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to AppleObsidian.copy(alpha = 0.28f),
                        0.45f to AppleObsidian.copy(alpha = 0.55f),
                        0.82f to AppleObsidian.copy(alpha = 0.94f),
                        1.0f to AppleObsidian
                    )
                )
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            DetailTopBarOverlay(onBack = onBack)
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RatingBadge(rating = detail.formattedRating)
                MetaBadge(text = detail.releaseYear)
                detail.durationLabel?.let { MetaBadge(text = it) }
                if (mediaType == "tv" && detail.numberOfSeasons != null) {
                    MetaBadge(text = "${detail.numberOfSeasons} Seasons")
                }
            }

            Text(
                text = detail.displayTitle,
                style = MaterialTheme.typography.displaySmall,
                color = AppleTextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (detail.genres.isNotEmpty()) {
                Text(
                    text = detail.genres.take(4).joinToString(" · ") { it.name },
                    style = MaterialTheme.typography.labelLarge,
                    color = AppleTextSecondary
                )
            }

            Row(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onWatchNow,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ApplePureWhite,
                        contentColor = AppleObsidian
                    ),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("detail_watch_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Play", fontWeight = FontWeight.Bold)
                }

                Surface(
                    onClick = onToggleWatchlist,
                    color = AppleFrostedPill,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, AppleFrostedBorder),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("detail_watchlist_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isInWatchlist) Icons.Filled.Check else Icons.Filled.Add,
                            contentDescription = null,
                            tint = if (isInWatchlist) AppleMint else ApplePureWhite,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isInWatchlist) "In Up Next" else "Up Next",
                            style = MaterialTheme.typography.labelLarge,
                            color = ApplePureWhite
                        )
                    }
                }

                Surface(
                    onClick = onDownload,
                    color = AppleFrostedPill,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, AppleFrostedBorder),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("detail_download_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = "Download",
                            tint = ApplePureWhite
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeasonAndEpisodesSection(
    detail: TmdbMediaDetail,
    selectedSeason: Int,
    selectedEpisode: Int,
    episodesState: UiState<List<TmdbEpisode>>,
    downloadsMap: Map<String, DownloadEntity>,
    onSelectSeason: (Int) -> Unit,
    onPlayEpisode: (Int) -> Unit,
    onDownloadEpisode: (TmdbEpisode) -> Unit,
    onRequestBulkDownload: (List<TmdbEpisode>, Set<Int>) -> Unit,
    onPlayOffline: (DownloadEntity) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var selectionMode by remember(selectedSeason) { mutableStateOf(false) }
    var selectedEpisodeNumbers by remember(selectedSeason) { mutableStateOf(emptySet<Int>()) }

    val validSeasons = remember(detail.seasons) {
        detail.seasons.filter { it.seasonNumber >= 1 }.ifEmpty { detail.seasons }
    }
    val currentSeasonLabel = validSeasons.firstOrNull { it.seasonNumber == selectedSeason }?.name
        ?: "Season $selectedSeason"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Episodes",
                style = MaterialTheme.typography.titleLarge,
                color = AppleTextPrimary
            )

            Box {
                Surface(
                    onClick = { menuExpanded = true },
                    color = AppleFrostedPill,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, AppleFrostedBorder),
                    modifier = Modifier.testTag("season_dropdown_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = currentSeasonLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = AppleTextPrimary
                        )
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = AppleTextPrimary)
                    }
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.background(AppleModalSurface)
                ) {
                    validSeasons.forEach { season ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "${season.name} (${season.episodeCount} eps)",
                                    color = AppleTextPrimary
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onSelectSeason(season.seasonNumber)
                            }
                        )
                    }
                }
            }
        }

        when (episodesState) {
            UiState.Idle, UiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = ApplePureWhite, strokeWidth = 2.5.dp)
                }
            }
            is UiState.Error -> {
                Text(
                    text = episodesState.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppleRed
                )
            }
            is UiState.Success -> {
                val episodes = episodesState.data
                if (episodes.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!selectionMode) {
                            Surface(
                                onClick = {
                                    selectionMode = true
                                    selectedEpisodeNumbers = emptySet()
                                },
                                color = AppleFrostedPill,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, AppleFrostedBorder),
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("bulk_select_episodes_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SelectAll,
                                        contentDescription = null,
                                        tint = ApplePureWhite,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Select Episodes",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ApplePureWhite
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    onRequestBulkDownload(
                                        episodes,
                                        episodes.map { it.episodeNumber }.toSet()
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ApplePureWhite,
                                    contentColor = AppleObsidian
                                ),
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("download_season_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Download Season (${episodes.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            val allSelected = selectedEpisodeNumbers.size == episodes.size
                            Surface(
                                onClick = {
                                    selectedEpisodeNumbers = if (allSelected) {
                                        emptySet()
                                    } else {
                                        episodes.map { it.episodeNumber }.toSet()
                                    }
                                },
                                color = AppleFrostedPill,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, AppleFrostedBorder),
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("bulk_toggle_all_button")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (allSelected) "Clear" else "Select All",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ApplePureWhite
                                    )
                                }
                            }

                            Surface(
                                onClick = {
                                    selectionMode = false
                                    selectedEpisodeNumbers = emptySet()
                                },
                                color = Color.Transparent,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, AppleFrostedBorder),
                                modifier = Modifier.height(40.dp)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Cancel",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = AppleTextSecondary
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            Button(
                                onClick = {
                                    val chosen = selectedEpisodeNumbers
                                    selectionMode = false
                                    selectedEpisodeNumbers = emptySet()
                                    onRequestBulkDownload(episodes, chosen)
                                },
                                enabled = selectedEpisodeNumbers.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ApplePureWhite,
                                    contentColor = AppleObsidian
                                ),
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("download_selected_episodes_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Download (${selectedEpisodeNumbers.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    episodes.forEach { ep ->
                        val isPlayingEp = ep.episodeNumber == selectedEpisode
                        val isChecked = ep.episodeNumber in selectedEpisodeNumbers
                        val downloadId = DownloadEntity.buildId("tv", detail.id, ep.seasonNumber, ep.episodeNumber)
                        val savedDownload = downloadsMap[downloadId]

                        EpisodeCard(
                            episode = ep,
                            isSelected = isPlayingEp,
                            selectionMode = selectionMode,
                            isChecked = isChecked,
                            savedDownload = savedDownload,
                            onPlay = {
                                if (selectionMode) {
                                    selectedEpisodeNumbers = if (isChecked) {
                                        selectedEpisodeNumbers - ep.episodeNumber
                                    } else {
                                        selectedEpisodeNumbers + ep.episodeNumber
                                    }
                                } else {
                                    onPlayEpisode(ep.episodeNumber)
                                }
                            },
                            onDownload = { onDownloadEpisode(ep) },
                            onPlayOffline = { savedDownload?.let(onPlayOffline) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeCard(
    episode: TmdbEpisode,
    isSelected: Boolean,
    selectionMode: Boolean,
    isChecked: Boolean,
    savedDownload: DownloadEntity?,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onPlayOffline: () -> Unit
) {
    Surface(
        color = when {
            selectionMode && isChecked -> AppleElevated
            isSelected -> AppleElevated
            else -> AppleCardSurface
        },
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                selectionMode && isChecked -> AppleBlue
                isSelected -> ApplePureWhite.copy(alpha = 0.72f)
                else -> AppleHairline
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onPlay)
            .testTag("episode_card_${episode.seasonNumber}_${episode.episodeNumber}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectionMode) {
                    Icon(
                        imageVector = if (isChecked) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = if (isChecked) "Selected episode ${episode.episodeNumber}" else "Select episode ${episode.episodeNumber}",
                        tint = if (isChecked) AppleBlue else AppleTextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .width(126.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AppleModalSurface)
                ) {
                    AsyncImage(
                        model = episode.stillUrl,
                        contentDescription = episode.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        color = AppleObsidian.copy(alpha = 0.72f),
                        shape = CircleShape,
                        border = BorderStroke(0.75.dp, AppleFrostedBorder),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Play episode ${episode.episodeNumber}",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${episode.episodeNumber}. ${episode.name}",
                        style = MaterialTheme.typography.titleMedium,
                        color = AppleTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    episode.runtime?.takeIf { it > 0 }?.let { mins ->
                        Text(
                            text = "${mins}m",
                            style = MaterialTheme.typography.labelMedium,
                            color = AppleTextSecondary
                        )
                    }
                }

                if (!selectionMode) {
                    if (savedDownload?.downloadStatus == DownloadStatus.COMPLETED) {
                        IconButton(onClick = onPlayOffline) {
                            Icon(
                                imageVector = Icons.Filled.OfflinePin,
                                contentDescription = "Play episode offline",
                                tint = AppleMint
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onDownload,
                            modifier = Modifier.testTag("download_ep_${episode.episodeNumber}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "Download episode ${episode.episodeNumber}",
                                tint = AppleTextPrimary
                            )
                        }
                    }
                }
            }

            if (!episode.overview.isNullOrBlank()) {
                Text(
                    text = episode.overview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppleTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CastSection(cast: List<TmdbCastMember>) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Cast & Crew",
            style = MaterialTheme.typography.titleLarge,
            color = AppleTextPrimary,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(cast, key = { it.id }) { member ->
                Column(
                    modifier = Modifier.width(88.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(AppleModalSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        if (member.profileUrl != null) {
                            AsyncImage(
                                model = member.profileUrl,
                                contentDescription = member.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Person,
                                contentDescription = null,
                                tint = AppleTextSecondary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    Text(
                        text = member.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = AppleTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!member.character.isNullOrBlank()) {
                        Text(
                            text = member.character,
                            style = MaterialTheme.typography.labelSmall,
                            color = AppleTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

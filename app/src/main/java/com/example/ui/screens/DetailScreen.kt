package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadStatus
import com.example.data.model.StreamServer
import com.example.data.model.TmdbCastMember
import com.example.data.model.TmdbEpisode
import com.example.data.model.TmdbMediaDetail
import com.example.data.model.TmdbMediaItem
import com.example.data.repository.UiState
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
    preferredServer: StreamServer,
    isInWatchlist: Boolean,
    downloads: List<DownloadEntity>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectServer: (StreamServer) -> Unit,
    onWatchNow: (detail: TmdbMediaDetail, season: Int, episode: Int) -> Unit,
    onToggleWatchlist: (TmdbMediaDetail) -> Unit,
    onSelectSeason: (Int) -> Unit,
    onRequestDownload: (DownloadTarget) -> Unit,
    onRetryDownload: (String) -> Unit,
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
                val firstEpisode = (episodesState as? UiState.Success)?.data?.firstOrNull()
                val primaryDownloadId = DownloadEntity.buildId(
                    mediaType = mediaType,
                    tmdbId = detail.id,
                    season = if (mediaType == "tv") selectedSeason else null,
                    episode = if (mediaType == "tv") (firstEpisode?.episodeNumber ?: 1) else null
                )
                val primaryDownload = downloadsMap[primaryDownloadId]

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
                                val epNum = if (mediaType == "tv") (firstEpisode?.episodeNumber ?: 1) else 1
                                onWatchNow(detail, selectedSeason, epNum)
                            },
                            onToggleWatchlist = { onToggleWatchlist(detail) },
                            onDownload = {
                                val epNum = if (mediaType == "tv") (firstEpisode?.episodeNumber ?: 1) else null
                                val epTitle = if (mediaType == "tv") firstEpisode?.name else null
                                onRequestDownload(
                                    DownloadTarget(
                                        tmdbId = detail.id,
                                        mediaType = mediaType,
                                        title = detail.displayTitle,
                                        releaseYear = detail.releaseYear,
                                        posterPath = detail.posterPath,
                                        backdropPath = detail.backdropPath,
                                        season = if (mediaType == "tv") selectedSeason else null,
                                        episode = epNum,
                                        episodeTitle = epTitle
                                    )
                                )
                            }
                        )
                    }

                    item {
                        ServerSelectionSection(
                            selectedServer = preferredServer,
                            onSelectServer = onSelectServer
                        )
                    }

                    if (primaryDownload != null) {
                        item {
                            DetailDownloadStatusCard(
                                download = primaryDownload,
                                onPlayOffline = { onPlayOffline(primaryDownload) },
                                onRetry = { onRetryDownload(primaryDownload.id) }
                            )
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
                                episodesState = episodesState,
                                downloadsMap = downloadsMap,
                                onSelectSeason = onSelectSeason,
                                onPlayEpisode = { ep ->
                                    onWatchNow(detail, ep.seasonNumber, ep.episodeNumber)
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
                                onRetryDownload = onRetryDownload,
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

                    item {
                        Text(
                            text = stringResource(R.string.embed_disclaimer),
                            style = MaterialTheme.typography.labelSmall,
                            color = AppleTextSecondary,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerSelectionSection(
    selectedServer: StreamServer,
    onSelectServer: (StreamServer) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Stream Host · ${selectedServer.label}",
            style = MaterialTheme.typography.titleMedium,
            color = AppleTextPrimary,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(StreamServer.entries) { server ->
                val selected = server == selectedServer
                FilterChip(
                    selected = selected,
                    onClick = { onSelectServer(server) },
                    label = {
                        Text(
                            text = server.label,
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
                    ),
                    modifier = Modifier.testTag("detail_server_${server.name}")
                )
            }
        }
    }
}

@Composable
private fun DetailDownloadStatusCard(
    download: DownloadEntity,
    onPlayOffline: () -> Unit,
    onRetry: () -> Unit
) {
    Surface(
        color = AppleModalSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            1.dp,
            when (download.downloadStatus) {
                DownloadStatus.COMPLETED -> AppleMint.copy(alpha = 0.45f)
                DownloadStatus.FAILED -> AppleRed.copy(alpha = 0.45f)
                else -> AppleFrostedBorder
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (download.downloadStatus == DownloadStatus.COMPLETED) {
                            Icons.Filled.OfflinePin
                        } else {
                            Icons.Filled.Download
                        },
                        contentDescription = null,
                        tint = when (download.downloadStatus) {
                            DownloadStatus.COMPLETED -> AppleMint
                            DownloadStatus.FAILED -> AppleRed
                            else -> AppleBlue
                        }
                    )
                    Column {
                        Text(
                            text = when (download.downloadStatus) {
                                DownloadStatus.COMPLETED -> "Offline Copy Ready"
                                DownloadStatus.DOWNLOADING -> "Downloading (${download.progressPercent}%)"
                                DownloadStatus.QUEUED -> "Resolving & Queued"
                                DownloadStatus.PAUSED -> "Download Paused (${download.progressPercent}%)"
                                DownloadStatus.FAILED -> "Download Unavailable / Failed"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = AppleTextPrimary
                        )
                        val fileName = download.localFilePath.substringAfterLast('/', "").ifBlank {
                            "Movies/SVTV/"
                        }
                        Text(
                            text = if (fileName.startsWith("Movies/")) fileName else "Movies/SVTV/$fileName",
                            style = MaterialTheme.typography.labelMedium,
                            color = AppleTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                when (download.downloadStatus) {
                    DownloadStatus.COMPLETED -> {
                        Button(
                            onClick = onPlayOffline,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ApplePureWhite,
                                contentColor = AppleObsidian
                            ),
                            shape = CircleShape,
                            modifier = Modifier.testTag("detail_play_offline_button")
                        ) {
                            Text("Play Offline", fontWeight = FontWeight.Bold)
                        }
                    }
                    DownloadStatus.FAILED -> {
                        OutlinedButton(
                            onClick = onRetry,
                            border = BorderStroke(1.dp, AppleFrostedBorder),
                            shape = CircleShape,
                            modifier = Modifier.testTag("detail_retry_download_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, tint = ApplePureWhite, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retry", color = ApplePureWhite)
                        }
                    }
                    else -> Unit
                }
            }

            if (download.downloadStatus == DownloadStatus.DOWNLOADING || download.downloadStatus == DownloadStatus.PAUSED) {
                LinearProgressIndicator(
                    progress = { download.progressFraction },
                    color = ApplePureWhite,
                    trackColor = AppleElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                )
            }

            if (!download.errorMessage.isNullOrBlank()) {
                Text(
                    text = download.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (download.downloadStatus == DownloadStatus.FAILED) AppleRed else AppleTextSecondary
                )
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
                    Text("Watch Now", fontWeight = FontWeight.Bold)
                }

                Surface(
                    onClick = onDownload,
                    color = AppleFrostedPill,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, AppleFrostedBorder),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("detail_download_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = "Download",
                            tint = ApplePureWhite,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Download",
                            style = MaterialTheme.typography.labelLarge,
                            color = ApplePureWhite
                        )
                    }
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
            }
        }
    }
}

@Composable
private fun SeasonAndEpisodesSection(
    detail: TmdbMediaDetail,
    selectedSeason: Int,
    episodesState: UiState<List<TmdbEpisode>>,
    downloadsMap: Map<String, DownloadEntity>,
    onSelectSeason: (Int) -> Unit,
    onPlayEpisode: (TmdbEpisode) -> Unit,
    onDownloadEpisode: (TmdbEpisode) -> Unit,
    onRetryDownload: (String) -> Unit,
    onPlayOffline: (DownloadEntity) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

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
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    episodesState.data.forEach { ep ->
                        val dlId = DownloadEntity.buildId(
                            mediaType = "tv",
                            tmdbId = detail.id,
                            season = ep.seasonNumber,
                            episode = ep.episodeNumber
                        )
                        EpisodeCard(
                            episode = ep,
                            download = downloadsMap[dlId],
                            onPlay = { onPlayEpisode(ep) },
                            onDownload = { onDownloadEpisode(ep) },
                            onRetry = { onRetryDownload(dlId) },
                            onPlayOffline = { downloadsMap[dlId]?.let(onPlayOffline) }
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
    download: DownloadEntity?,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onRetry: () -> Unit,
    onPlayOffline: () -> Unit
) {
    Surface(
        color = AppleCardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, AppleHairline),
        modifier = Modifier
            .fillMaxWidth()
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onPlay,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ApplePureWhite,
                        contentColor = AppleObsidian
                    ),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .height(40.dp)
                        .testTag("play_episode_${episode.seasonNumber}_${episode.episodeNumber}")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Play", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                }

                when (download?.downloadStatus) {
                    DownloadStatus.COMPLETED -> {
                        OutlinedButton(
                            onClick = onPlayOffline,
                            border = BorderStroke(1.dp, AppleMint.copy(alpha = 0.55f)),
                            shape = CircleShape,
                            modifier = Modifier.height(40.dp)
                        ) {
                            Icon(Icons.Filled.OfflinePin, contentDescription = null, tint = AppleMint, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Offline", color = AppleMint, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                        Text(
                            text = if (download.downloadStatus == DownloadStatus.QUEUED) "Resolving…" else "${download.progressPercent}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = AppleBlue
                        )
                    }
                    DownloadStatus.FAILED -> {
                        OutlinedButton(
                            onClick = onRetry,
                            border = BorderStroke(1.dp, AppleRed.copy(alpha = 0.55f)),
                            shape = CircleShape,
                            modifier = Modifier.height(40.dp)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, tint = AppleRed, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retry", color = AppleRed, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    else -> {
                        OutlinedButton(
                            onClick = onDownload,
                            border = BorderStroke(1.dp, AppleFrostedBorder),
                            shape = CircleShape,
                            modifier = Modifier
                                .height(40.dp)
                                .testTag("download_episode_${episode.seasonNumber}_${episode.episodeNumber}")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, tint = ApplePureWhite, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Download", color = ApplePureWhite, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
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

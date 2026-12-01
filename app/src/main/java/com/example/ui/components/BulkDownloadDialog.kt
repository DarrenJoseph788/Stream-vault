package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadStatus
import com.example.data.model.DownloadQuality
import com.example.data.model.TmdbEpisode
import com.example.data.remote.StreamResolutionResult
import com.example.data.repository.DownloadRequest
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
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import com.example.ui.util.DownloadFilenameFormatter
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

data class BulkDownloadTarget(
    val tmdbId: Int,
    val title: String,
    val releaseYear: String = "",
    val posterPath: String?,
    val backdropPath: String?,
    val season: Int,
    val episodes: List<TmdbEpisode>,
    val preselectedEpisodeNumbers: Set<Int>
)

@Composable
fun BulkDownloadDialog(
    target: BulkDownloadTarget,
    downloads: List<DownloadEntity>,
    resolveEpisodeStream: suspend (BulkDownloadTarget, TmdbEpisode, DownloadQuality) -> StreamResolutionResult,
    onStartBulkDownloads: (requests: List<DownloadRequest>) -> Unit,
    onDismiss: () -> Unit
) {
    val downloadsMap = remember(downloads) { downloads.associateBy { it.id } }
    var selectedQuality by remember { mutableStateOf(DownloadQuality.HD_720) }
    var selectedEpisodes by remember(target) {
        mutableStateOf(
            target.preselectedEpisodeNumbers.ifEmpty {
                target.episodes.map { it.episodeNumber }.toSet()
            }
        )
    }
    var showEpisodeChecklist by remember { mutableStateOf(true) }
    var isResolving by remember(target, selectedQuality) { mutableStateOf(true) }
    val resolvedEpisodes = remember { mutableStateMapOf<Int, StreamResolutionResult.Available>() }

    LaunchedEffect(target, selectedQuality) {
        isResolving = true
        resolvedEpisodes.clear()
        val results = coroutineScope {
            target.episodes.map { ep ->
                async {
                    ep.episodeNumber to resolveEpisodeStream(target, ep, selectedQuality)
                }
            }.awaitAll()
        }
        results.forEach { (epNumber, res) ->
            if (res is StreamResolutionResult.Available) {
                resolvedEpisodes[epNumber] = res
            }
        }
        isResolving = false
    }

    val chosenEpisodes = remember(target.episodes, selectedEpisodes) {
        target.episodes.filter { it.episodeNumber in selectedEpisodes }
    }
    val readyEpisodes = chosenEpisodes.filter { resolvedEpisodes.containsKey(it.episodeNumber) }
    val samplePreviewFile = chosenEpisodes.firstOrNull()?.let { ep ->
        DownloadFilenameFormatter.format(
            mediaType = "tv",
            title = target.title,
            releaseYear = target.releaseYear,
            season = ep.seasonNumber,
            episode = ep.episodeNumber,
            quality = selectedQuality
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = AppleModalSurface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, AppleFrostedBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (target.posterPath != null) {
                            AsyncImage(
                                model = "https://image.tmdb.org/t/p/w500${target.posterPath}",
                                contentDescription = target.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 48.dp, height = 68.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AppleCardSurface)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Bulk Season Download",
                                style = MaterialTheme.typography.labelMedium,
                                color = AppleBlue,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = target.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = AppleTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Season ${target.season} · ${selectedEpisodes.size} of ${target.episodes.size} episodes selected",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppleTextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = AppleTextSecondary)
                    }
                }

                // Episode checklist section
                Surface(
                    color = AppleCardSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, AppleHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showEpisodeChecklist = !showEpisodeChecklist }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Episodes (${selectedEpisodes.size}/${target.episodes.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = AppleTextPrimary
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = {
                                        selectedEpisodes = if (selectedEpisodes.size == target.episodes.size) {
                                            emptySet()
                                        } else {
                                            target.episodes.map { it.episodeNumber }.toSet()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (selectedEpisodes.size == target.episodes.size) "Clear All" else "Entire Season",
                                        color = AppleBlue,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                Icon(
                                    imageVector = if (showEpisodeChecklist) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = null,
                                    tint = AppleTextSecondary
                                )
                            }
                        }

                        AnimatedVisibility(visible = showEpisodeChecklist) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 210.dp)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(target.episodes, key = { it.episodeNumber }) { ep ->
                                    val checked = ep.episodeNumber in selectedEpisodes
                                    val dlId = DownloadEntity.buildId("tv", target.tmdbId, ep.seasonNumber, ep.episodeNumber)
                                    val isDone = downloadsMap[dlId]?.downloadStatus == DownloadStatus.COMPLETED
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (checked) AppleElevated else AppleModalSurface)
                                            .clickable {
                                                selectedEpisodes = if (checked) {
                                                    selectedEpisodes - ep.episodeNumber
                                                } else {
                                                    selectedEpisodes + ep.episodeNumber
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                            .testTag("bulk_ep_checkbox_${ep.episodeNumber}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (checked) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                            contentDescription = null,
                                            tint = if (checked) AppleBlue else AppleTextSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = "E${ep.episodeNumber.toString().padStart(2, '0')} · ${ep.name}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = AppleTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isDone) {
                                            Text(
                                                text = "Ready",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AppleMint
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Quality chips
                Text(
                    text = "Select Quality",
                    style = MaterialTheme.typography.titleMedium,
                    color = AppleTextPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DownloadQuality.entries.forEach { quality ->
                        val selected = selectedQuality == quality
                        FilterChip(
                            selected = selected,
                            onClick = { selectedQuality = quality },
                            label = {
                                Text(
                                    text = quality.label.substringBefore(" "),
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
                                borderColor = AppleHairline,
                                selectedBorderColor = ApplePureWhite
                            )
                        )
                    }
                }

                when {
                    isResolving -> {
                        Surface(
                            color = AppleCardSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, AppleHairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = AppleBlue,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Checking direct streams for Season ${target.season}…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AppleTextSecondary
                                )
                            }
                        }
                    }

                    readyEpisodes.isNotEmpty() -> {
                        Surface(
                            color = AppleCardSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, AppleMint.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = AppleMint,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${readyEpisodes.size} of ${chosenEpisodes.size} selected episodes ready",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = AppleMint
                                    )
                                    if (!samplePreviewFile.isNullOrBlank()) {
                                        Text(
                                            text = "Saves to Movies/SVTV/$samplePreviewFile",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AppleTextSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        Surface(
                            color = AppleCardSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, AppleHairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bulk_download_unavailable_notice")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Info,
                                    contentDescription = null,
                                    tint = AppleTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = StreamResolutionResult.DEFAULT_UNAVAILABLE_MESSAGE,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AppleTextPrimary
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, AppleFrostedBorder),
                        shape = CircleShape
                    ) {
                        Text("Close", color = AppleTextSecondary)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = {
                            val requests = readyEpisodes.mapNotNull { ep ->
                                val resolved = resolvedEpisodes[ep.episodeNumber] ?: return@mapNotNull null
                                DownloadRequest(
                                    tmdbId = target.tmdbId,
                                    mediaType = "tv",
                                    title = target.title,
                                    releaseYear = target.releaseYear,
                                    posterPath = target.posterPath,
                                    backdropPath = target.backdropPath,
                                    season = ep.seasonNumber,
                                    episode = ep.episodeNumber,
                                    episodeTitle = ep.name,
                                    quality = selectedQuality,
                                    sourceUrl = resolved.url,
                                    customHeaders = resolved.headers
                                )
                            }
                            if (requests.isNotEmpty()) {
                                onStartBulkDownloads(requests)
                                onDismiss()
                            }
                        },
                        enabled = !isResolving && readyEpisodes.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ApplePureWhite,
                            contentColor = AppleObsidian
                        ),
                        shape = CircleShape,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("start_bulk_download_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Download ${readyEpisodes.size} ${if (readyEpisodes.size == 1) "Episode" else "Episodes"}",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

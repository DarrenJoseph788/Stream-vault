package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.data.model.CustomHeaderConfig
import com.example.data.model.CustomHeaderPreset
import com.example.data.model.DownloadQuality
import com.example.data.model.SampleStreamCatalog
import com.example.data.model.TmdbEpisode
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
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary

data class BulkDownloadTarget(
    val tmdbId: Int,
    val title: String,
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
    initialCustomHeaders: CustomHeaderConfig,
    headerPresets: List<CustomHeaderPreset>,
    onDeleteHeaderPreset: (String) -> Unit,
    onStartBulkDownloads: (requests: List<DownloadRequest>, headers: CustomHeaderConfig) -> Unit,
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
    var urlPattern by remember { mutableStateOf("") }
    var showEpisodeChecklist by remember { mutableStateOf(true) }
    var showPerEpisodeUrls by remember { mutableStateOf(false) }
    val perEpisodeOverrides = remember { mutableStateMapOf<Int, String>() }

    var headersExpanded by remember { mutableStateOf(!initialCustomHeaders.isEmpty) }
    var referer by remember(initialCustomHeaders) { mutableStateOf(initialCustomHeaders.referer) }
    var userAgent by remember(initialCustomHeaders) { mutableStateOf(initialCustomHeaders.userAgent) }
    var extraHeaders by remember(initialCustomHeaders) { mutableStateOf(initialCustomHeaders.extraHeadersRaw) }

    val currentHeadersConfig = CustomHeaderConfig(
        referer = referer,
        userAgent = userAgent,
        extraHeadersRaw = extraHeaders
    )
    val activeHeaderCount = currentHeadersConfig.toHeaderMap().size

    val chosenEpisodes = remember(target.episodes, selectedEpisodes) {
        target.episodes.filter { it.episodeNumber in selectedEpisodes }
    }

    fun resolveEpisodeUrl(ep: TmdbEpisode): String {
        val custom = perEpisodeOverrides[ep.episodeNumber]?.trim().orEmpty()
        if (custom.isNotEmpty()) return custom
        val raw = urlPattern.trim()
        if (raw.isEmpty()) return ""
        val ss = ep.seasonNumber.toString().padStart(2, '0')
        val ee = ep.episodeNumber.toString().padStart(2, '0')
        return raw
            .replace("{ss}", ss)
            .replace("{ee}", ee)
            .replace("{season}", ep.seasonNumber.toString())
            .replace("{episode}", ep.episodeNumber.toString())
            .replace("{s}", ep.seasonNumber.toString())
            .replace("{e}", ep.episodeNumber.toString())
    }

    val readyCount = chosenEpisodes.count { resolveEpisodeUrl(it).isNotBlank() }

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

                // URL pattern or direct MP4 URL
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "MP4 URL or Pattern",
                        style = MaterialTheme.typography.titleMedium,
                        color = AppleTextPrimary
                    )
                    Surface(
                        onClick = { urlPattern = SampleStreamCatalog.DEFAULT_SAMPLE_MP4 },
                        color = AppleBlue.copy(alpha = 0.16f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, AppleBlue.copy(alpha = 0.5f)),
                        modifier = Modifier.testTag("bulk_test_sample_mp4_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Filled.Science, contentDescription = null, tint = AppleBlue, modifier = Modifier.size(15.dp))
                            Text("Test Sample MP4", style = MaterialTheme.typography.labelLarge, color = AppleBlue)
                        }
                    }
                }

                OutlinedTextField(
                    value = urlPattern,
                    onValueChange = { urlPattern = it },
                    placeholder = { Text("https://cdn.example.com/s{ss}e{ee}.mp4") },
                    leadingIcon = { Icon(Icons.Filled.Link, contentDescription = null, tint = AppleTextSecondary) },
                    trailingIcon = if (urlPattern.isNotEmpty()) {
                        {
                            IconButton(onClick = { urlPattern = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear URL", tint = AppleTextSecondary)
                            }
                        }
                    } else null,
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ApplePureWhite,
                        unfocusedBorderColor = AppleFrostedBorder,
                        focusedTextColor = AppleTextPrimary,
                        unfocusedTextColor = AppleTextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bulk_url_pattern_input")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = { urlPattern += "{ss}" },
                        label = { Text("+ {ss} Season") },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = AppleCardSurface,
                            labelColor = AppleTextPrimary
                        )
                    )
                    AssistChip(
                        onClick = { urlPattern += "{ee}" },
                        label = { Text("+ {ee} Episode") },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = AppleCardSurface,
                            labelColor = AppleTextPrimary
                        )
                    )
                }

                Text(
                    text = "Use {ss} and {ee} placeholders for per-episode files, enter a direct MP4 URL, or customize individual episode URLs below.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppleTextSecondary
                )

                // Expandable per-episode URL overrides
                if (chosenEpisodes.isNotEmpty()) {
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
                                    .clickable { showPerEpisodeUrls = !showPerEpisodeUrls }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Per-Episode URLs (Optional)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = AppleTextPrimary
                                )
                                Icon(
                                    imageVector = if (showPerEpisodeUrls) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = null,
                                    tint = AppleTextSecondary
                                )
                            }

                            AnimatedVisibility(visible = showPerEpisodeUrls) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    chosenEpisodes.forEach { ep ->
                                        val overrideText = perEpisodeOverrides[ep.episodeNumber]
                                            ?: resolveEpisodeUrl(ep)
                                        OutlinedTextField(
                                            value = overrideText,
                                            onValueChange = { perEpisodeOverrides[ep.episodeNumber] = it },
                                            label = { Text("E${ep.episodeNumber.toString().padStart(2, '0')} · ${ep.name}") },
                                            singleLine = true,
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = AppleBlue,
                                                unfocusedBorderColor = AppleFrostedBorder,
                                                focusedTextColor = AppleTextPrimary,
                                                unfocusedTextColor = AppleTextPrimary
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Custom Headers Section
                Surface(
                    color = AppleCardSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        if (activeHeaderCount > 0) AppleBlue.copy(alpha = 0.55f) else AppleHairline
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { headersExpanded = !headersExpanded }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Tune,
                                    contentDescription = null,
                                    tint = if (activeHeaderCount > 0) AppleBlue else AppleTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Custom Headers (Optional)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = AppleTextPrimary
                                )
                            }
                            Icon(
                                imageVector = if (headersExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = null,
                                tint = AppleTextSecondary
                            )
                        }

                        AnimatedVisibility(visible = headersExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (headerPresets.isNotEmpty()) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(headerPresets, key = { it.id }) { preset ->
                                            InputChip(
                                                selected = currentHeadersConfig == preset.config,
                                                onClick = {
                                                    referer = preset.config.referer
                                                    userAgent = preset.config.userAgent
                                                    extraHeaders = preset.config.extraHeadersRaw
                                                },
                                                label = { Text(preset.label, style = MaterialTheme.typography.labelMedium) },
                                                trailingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Filled.Close,
                                                        contentDescription = "Remove preset",
                                                        modifier = Modifier
                                                            .size(16.dp)
                                                            .clickable { onDeleteHeaderPreset(preset.id) }
                                                    )
                                                },
                                                colors = InputChipDefaults.inputChipColors(
                                                    containerColor = AppleElevated,
                                                    labelColor = AppleTextPrimary
                                                )
                                            )
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = referer,
                                    onValueChange = { referer = it },
                                    label = { Text("Referer") },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = AppleBlue,
                                        unfocusedBorderColor = AppleFrostedBorder,
                                        focusedTextColor = AppleTextPrimary,
                                        unfocusedTextColor = AppleTextPrimary
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = userAgent,
                                    onValueChange = { userAgent = it },
                                    label = { Text("User-Agent") },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = AppleBlue,
                                        unfocusedBorderColor = AppleFrostedBorder,
                                        focusedTextColor = AppleTextPrimary,
                                        unfocusedTextColor = AppleTextPrimary
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = extraHeaders,
                                    onValueChange = { extraHeaders = it },
                                    label = { Text("Extra Headers (Key: Value per line)") },
                                    minLines = 2,
                                    maxLines = 3,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = AppleBlue,
                                        unfocusedBorderColor = AppleFrostedBorder,
                                        focusedTextColor = AppleTextPrimary,
                                        unfocusedTextColor = AppleTextPrimary
                                    ),
                                    modifier = Modifier.fillMaxWidth()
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
                            val requests = chosenEpisodes.mapNotNull { ep ->
                                val resolved = resolveEpisodeUrl(ep)
                                if (resolved.isBlank()) null else {
                                    DownloadRequest(
                                        tmdbId = target.tmdbId,
                                        mediaType = "tv",
                                        title = target.title,
                                        posterPath = target.posterPath,
                                        backdropPath = target.backdropPath,
                                        season = ep.seasonNumber,
                                        episode = ep.episodeNumber,
                                        episodeTitle = ep.name,
                                        quality = selectedQuality,
                                        sourceUrl = resolved,
                                        customHeaders = currentHeadersConfig
                                    )
                                }
                            }
                            if (requests.isNotEmpty()) {
                                onStartBulkDownloads(requests, currentHeadersConfig)
                                onDismiss()
                            }
                        },
                        enabled = readyCount > 0,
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
                            text = "Queue $readyCount ${if (readyCount == 1) "Episode" else "Episodes"}",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

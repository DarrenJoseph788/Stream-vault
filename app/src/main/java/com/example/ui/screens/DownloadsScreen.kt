package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.data.model.CustomHeaderConfig
import com.example.ui.components.EmptyStateView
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
import com.example.ui.util.formatBytes

@Composable
fun DownloadsScreen(
    downloads: List<DownloadEntity>,
    totalStorageBytes: Long,
    onPlayOffline: (DownloadEntity) -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClearAll: () -> Unit,
    onTestSampleMp4: () -> Unit,
    onBrowseHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmClearAll by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AppleObsidian)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Downloads",
                    style = MaterialTheme.typography.headlineMedium,
                    color = AppleTextPrimary
                )
                Text(
                    text = "Internal StreamVaultDownloads/",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppleTextSecondary
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = onTestSampleMp4,
                    color = AppleFrostedPill,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, AppleFrostedBorder),
                    modifier = Modifier
                        .height(40.dp)
                        .testTag("downloads_test_sample_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Science,
                            contentDescription = null,
                            tint = AppleBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Test MP4",
                            style = MaterialTheme.typography.labelLarge,
                            color = ApplePureWhite
                        )
                    }
                }

                if (downloads.isNotEmpty()) {
                    Surface(
                        onClick = { confirmClearAll = true },
                        color = AppleRed.copy(alpha = 0.14f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, AppleRed.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("clear_all_downloads_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = null,
                                tint = AppleRed,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = stringResource(R.string.clear_all_downloads),
                                style = MaterialTheme.typography.labelLarge,
                                color = AppleRed
                            )
                        }
                    }
                }
            }
        }

        StorageUsageSummaryCard(
            totalBytes = totalStorageBytes,
            itemCount = downloads.size,
            completedCount = downloads.count { it.downloadStatus == DownloadStatus.COMPLETED },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )

        if (downloads.isEmpty()) {
            EmptyStateView(
                icon = Icons.Outlined.DownloadForOffline,
                title = "No Offline Downloads",
                subtitle = "Tap Test MP4 above to try a direct download immediately, or tap Download on any movie or episode with a direct .mp4 URL.",
                actionLabel = "Test Sample MP4",
                onAction = onTestSampleMp4
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    items = downloads,
                    key = { it.id }
                ) { item ->
                    DownloadItemCard(
                        item = item,
                        onPlayOffline = { onPlayOffline(item) },
                        onPause = { onPause(item.id) },
                        onResume = { onResume(item.id) },
                        onDelete = { onDelete(item.id) }
                    )
                }

                item {
                    Surface(
                        color = AppleCardSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, AppleHairline)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = AppleBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Downloads use native Android OkHttp streaming with optional Referer, User-Agent, and extra headers, saving files to filesDir/StreamVaultDownloads/ for offline Media3 playback.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppleTextSecondary
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            containerColor = AppleModalSurface,
            title = { Text("Clear All Downloads?", color = AppleTextPrimary) },
            text = {
                Text(
                    "This deletes all ${downloads.size} cached video files from internal storage and clears your downloads list.",
                    color = AppleTextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearAll = false
                        onClearAll()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppleRed,
                        contentColor = ApplePureWhite
                    ),
                    shape = CircleShape
                ) {
                    Text("Clear All", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) {
                    Text("Cancel", color = AppleTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun StorageUsageSummaryCard(
    totalBytes: Long,
    itemCount: Int,
    completedCount: Int,
    modifier: Modifier = Modifier
) {
    val readyRatio = if (itemCount > 0) completedCount.toFloat() / itemCount.toFloat() else 0f

    Surface(
        color = AppleModalSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, AppleHairline),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = AppleFrostedPill,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, AppleHairline),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.FolderZip,
                                contentDescription = null,
                                tint = AppleBlue
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Storage Used",
                            style = MaterialTheme.typography.labelMedium,
                            color = AppleTextSecondary
                        )
                        Text(
                            text = formatBytes(totalBytes),
                            style = MaterialTheme.typography.titleLarge,
                            color = AppleTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Surface(
                    color = AppleFrostedPill,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, AppleHairline)
                ) {
                    Text(
                        text = "$completedCount / $itemCount ready",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (completedCount > 0) AppleMint else AppleTextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { readyRatio },
                color = AppleBlue,
                trackColor = AppleElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
            )
        }
    }
}

@Composable
private fun DownloadItemCard(
    item: DownloadEntity,
    onPlayOffline: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit
) {
    val headerConfig = remember(item.headersJson) {
        CustomHeaderConfig.fromJsonString(item.headersJson)
    }

    Surface(
        color = AppleModalSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, AppleHairline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("download_card_${item.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (item.posterUrl != null) {
                    AsyncImage(
                        model = item.posterUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 64.dp, height = 90.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AppleCardSurface)
                    )
                } else {
                    Surface(
                        color = AppleCardSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, AppleHairline),
                        modifier = Modifier.size(width = 64.dp, height = 90.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = ApplePureWhite
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = AppleTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.displaySubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppleTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val statusColor = when (item.downloadStatus) {
                            DownloadStatus.COMPLETED -> AppleMint
                            DownloadStatus.FAILED -> AppleRed
                            DownloadStatus.DOWNLOADING -> AppleBlue
                            else -> AppleTextSecondary
                        }
                        val statusLabel = when (item.downloadStatus) {
                            DownloadStatus.COMPLETED -> "Ready"
                            DownloadStatus.DOWNLOADING -> "Downloading ${item.progressPercent}%"
                            DownloadStatus.PAUSED -> "Paused ${item.progressPercent}%"
                            DownloadStatus.FAILED -> "Failed"
                            DownloadStatus.QUEUED -> "Queued"
                        }

                        Surface(
                            color = statusColor.copy(alpha = 0.14f),
                            shape = CircleShape
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (item.downloadStatus == DownloadStatus.COMPLETED) {
                                    Icon(
                                        imageVector = Icons.Filled.OfflinePin,
                                        contentDescription = null,
                                        tint = AppleMint,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        val sizeText = if (item.totalBytes > 0L && item.downloadStatus != DownloadStatus.COMPLETED) {
                            "${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}"
                        } else {
                            formatBytes(item.downloadedBytes)
                        }
                        Text(
                            text = sizeText,
                            style = MaterialTheme.typography.labelMedium,
                            color = AppleTextSecondary
                        )
                    }

                    if (!headerConfig.isEmpty) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = null,
                                tint = AppleBlue,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "Headers: ${headerConfig.summaryLabel()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AppleBlue,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("delete_download_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete ${item.title}",
                        tint = AppleRed
                    )
                }
            }

            if (item.downloadStatus == DownloadStatus.DOWNLOADING || item.downloadStatus == DownloadStatus.PAUSED) {
                LinearProgressIndicator(
                    progress = { item.progressFraction },
                    color = ApplePureWhite,
                    trackColor = AppleElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                )
            }

            if (!item.errorMessage.isNullOrBlank()) {
                Surface(
                    color = AppleRed.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AppleRed.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = item.errorMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = AppleRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (item.downloadStatus) {
                    DownloadStatus.DOWNLOADING -> {
                        OutlinedButton(
                            onClick = onPause,
                            border = BorderStroke(1.dp, AppleFrostedBorder),
                            shape = CircleShape,
                            modifier = Modifier.height(40.dp)
                        ) {
                            Icon(Icons.Filled.Pause, contentDescription = null, tint = ApplePureWhite, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pause", color = AppleTextPrimary)
                        }
                    }
                    DownloadStatus.PAUSED -> {
                        Button(
                            onClick = onResume,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppleFrostedPill,
                                contentColor = ApplePureWhite
                            ),
                            shape = CircleShape,
                            modifier = Modifier.height(40.dp)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Resume")
                        }
                    }
                    DownloadStatus.FAILED -> {
                        Button(
                            onClick = onResume,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppleFrostedPill,
                                contentColor = ApplePureWhite
                            ),
                            shape = CircleShape,
                            modifier = Modifier.height(40.dp)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry")
                        }
                    }
                    DownloadStatus.COMPLETED -> {
                        Button(
                            onClick = onPlayOffline,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ApplePureWhite,
                                contentColor = AppleObsidian
                            ),
                            shape = CircleShape,
                            modifier = Modifier
                                .height(42.dp)
                                .testTag("play_offline_${item.id}")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Play Offline", fontWeight = FontWeight.Bold)
                        }
                    }
                    DownloadStatus.QUEUED -> Unit
                }
            }
        }
    }
}

package com.example.ui.components

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadStatus
import com.example.data.model.AdMobSettings
import com.example.data.model.BannerVisibilityState
import com.example.data.model.CustomHeaderConfig
import com.example.data.model.DownloadQuality
import com.example.data.model.InterstitialLoadState
import com.example.data.remote.StreamResolutionResult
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
import com.example.ui.util.DownloadFilenameFormatter
import com.example.ui.util.formatBytes

data class DownloadTarget(
    val tmdbId: Int,
    val mediaType: String,
    val title: String,
    val releaseYear: String = "",
    val posterPath: String?,
    val backdropPath: String?,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    val initialStreamUrl: String = ""
) {
    val downloadId: String
        get() = DownloadEntity.buildId(mediaType, tmdbId, season, episode)
}

@Composable
fun StreamVaultSettingsDialog(
    connection: com.example.data.local.TmdbConnectionConfig,
    onSaveProxyUrl: (String) -> Unit,
    onClearProxyUrl: () -> Unit,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    adMobSettings: AdMobSettings,
    isAdMobInitialized: Boolean,
    bannerState: BannerVisibilityState,
    bannerStatusMessage: String,
    interstitialState: InterstitialLoadState,
    interstitialStatusMessage: String,
    adMobLogs: List<String>,
    onUpdateAdMobSettings: (AdMobSettings) -> Unit,
    onResetAdMobTestIds: () -> Unit,
    onShowBanner: () -> Unit,
    onHideBanner: () -> Unit,
    onRemoveBanner: () -> Unit,
    onLoadInterstitial: () -> Unit,
    onShowInterstitial: (Activity?) -> Unit,
    onLoadAndShowInterstitial: (Activity?) -> Unit,
    onClearAdMobLogs: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) }
    var useProxyMode by remember(connection.isUsingLocalKey, connection.isUsingProxy) {
        mutableStateOf(!connection.isUsingLocalKey)
    }
    var proxyUrlInput by remember(connection.proxyUrl, connection.isUsingLocalProxyOverride) {
        mutableStateOf(
            if (connection.isUsingLocalProxyOverride) connection.proxyUrl else ""
        )
    }
    var apiKeyInput by remember(connection.isUsingLocalKey, connection.apiKey) {
        mutableStateOf(if (connection.isUsingLocalKey) connection.apiKey else "")
    }
    var showKey by remember { mutableStateOf(false) }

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
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge,
                        color = AppleTextPrimary
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = AppleTextSecondary)
                    }
                }

                // Segmented pill selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        label = { Text("TMDB Connection") },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ApplePureWhite,
                            selectedLabelColor = AppleObsidian,
                            containerColor = AppleFrostedPill,
                            labelColor = AppleTextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selectedTab == 0,
                            borderColor = AppleHairline,
                            selectedBorderColor = ApplePureWhite
                        ),
                        modifier = Modifier.testTag("settings_tab_tmdb")
                    )
                    FilterChip(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        label = { Text("AdMob Controls") },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ApplePureWhite,
                            selectedLabelColor = AppleObsidian,
                            containerColor = AppleFrostedPill,
                            labelColor = AppleTextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selectedTab == 1,
                            borderColor = AppleHairline,
                            selectedBorderColor = ApplePureWhite
                        ),
                        modifier = Modifier.testTag("settings_tab_admob")
                    )
                }

                if (selectedTab == 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Key,
                            contentDescription = null,
                            tint = ApplePureWhite,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = AppleTextPrimary
                        )
                    }

                    Text(
                        text = stringResource(R.string.settings_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppleTextSecondary
                    )

                    Surface(
                        color = AppleCardSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            when {
                                connection.isUsingLocalProxyOverride || connection.isUsingLocalKey -> AppleBlue.copy(alpha = 0.5f)
                                connection.hasBuiltInProxy -> AppleMint.copy(alpha = 0.5f)
                                else -> AppleRed.copy(alpha = 0.45f)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = when {
                                    connection.isUsingLocalProxyOverride || connection.isUsingLocalKey -> AppleBlue
                                    connection.hasBuiltInProxy -> AppleMint
                                    else -> AppleRed
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = when {
                                    connection.isUsingLocalProxyOverride ->
                                        "Custom keyless proxy active (${connection.proxyUrl}). No TMDB key is stored in the APK."
                                    connection.isUsingLocalKey ->
                                        "Personal TMDB key active on this device only (never compiled into the APK)."
                                    connection.hasBuiltInProxy ->
                                        "Keyless proxy URL is active. TMDB loads via your server proxy with zero API keys inside the APK."
                                    else ->
                                        "No TMDB proxy URL or local key configured yet. Deploy tmdb-proxy/ and enter its URL below, or paste a personal TMDB v3 key."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppleTextSecondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = useProxyMode,
                            onClick = { useProxyMode = true },
                            label = { Text("Keyless Proxy") },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AppleBlue,
                                selectedLabelColor = ApplePureWhite,
                                containerColor = AppleFrostedPill,
                                labelColor = AppleTextSecondary
                            ),
                            modifier = Modifier.testTag("mode_chip_proxy")
                        )
                        FilterChip(
                            selected = !useProxyMode,
                            onClick = { useProxyMode = false },
                            label = { Text("Device-Only Key") },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AppleBlue,
                                selectedLabelColor = ApplePureWhite,
                                containerColor = AppleFrostedPill,
                                labelColor = AppleTextSecondary
                            ),
                            modifier = Modifier.testTag("mode_chip_key")
                        )
                    }

                    if (useProxyMode) {
                        OutlinedTextField(
                            value = proxyUrlInput,
                            onValueChange = { proxyUrlInput = it },
                            label = { Text("Backend TMDB Proxy URL") },
                            placeholder = {
                                Text(
                                    if (connection.hasBuiltInProxy) "Override: ${connection.builtInProxyUrl}"
                                    else "https://svtv-tmdb-proxy.yourname.workers.dev/"
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Filled.Link, contentDescription = null, tint = AppleTextSecondary)
                            },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ApplePureWhite,
                                unfocusedBorderColor = AppleFrostedBorder,
                                focusedTextColor = AppleTextPrimary,
                                unfocusedTextColor = AppleTextPrimary,
                                focusedLabelColor = ApplePureWhite,
                                unfocusedLabelColor = AppleTextSecondary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tmdb_proxy_url_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (connection.isUsingLocalProxyOverride || connection.isUsingLocalKey) {
                                TextButton(
                                    onClick = {
                                        onClearProxyUrl()
                                        onClearApiKey()
                                        onDismiss()
                                    },
                                    modifier = Modifier.testTag("clear_proxy_url_button")
                                ) {
                                    Text(
                                        text = if (connection.hasBuiltInProxy) "Use Bundled Proxy" else "Clear Proxy",
                                        color = AppleRed
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.width(1.dp))
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onDismiss,
                                    border = BorderStroke(1.dp, AppleFrostedBorder),
                                    shape = CircleShape
                                ) {
                                    Text("Close", color = AppleTextSecondary)
                                }
                                Button(
                                    onClick = {
                                        onSaveProxyUrl(proxyUrlInput.trim())
                                        onDismiss()
                                    },
                                    enabled = proxyUrlInput.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ApplePureWhite,
                                        contentColor = AppleObsidian
                                    ),
                                    shape = CircleShape,
                                    modifier = Modifier.testTag("save_proxy_url_button")
                                ) {
                                    Text("Save Proxy", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            label = { Text(stringResource(R.string.api_key_label)) },
                            placeholder = {
                                Text("Paste TMDB v3 API key (32-char hex)…")
                            },
                            singleLine = true,
                            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showKey = !showKey }) {
                                    Icon(
                                        imageVector = if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (showKey) "Hide key" else "Show key",
                                        tint = AppleTextSecondary
                                    )
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ApplePureWhite,
                                unfocusedBorderColor = AppleFrostedBorder,
                                focusedTextColor = AppleTextPrimary,
                                unfocusedTextColor = AppleTextPrimary,
                                focusedLabelColor = ApplePureWhite,
                                unfocusedLabelColor = AppleTextSecondary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tmdb_api_key_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (connection.isUsingLocalKey) {
                                TextButton(
                                    onClick = {
                                        onClearApiKey()
                                        onDismiss()
                                    },
                                    modifier = Modifier.testTag("clear_api_key_button")
                                ) {
                                    Text(
                                        text = if (connection.hasBuiltInProxy) "Use Bundled Proxy" else stringResource(R.string.clear_key),
                                        color = AppleRed
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.width(1.dp))
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onDismiss,
                                    border = BorderStroke(1.dp, AppleFrostedBorder),
                                    shape = CircleShape
                                ) {
                                    Text("Close", color = AppleTextSecondary)
                                }
                                Button(
                                    onClick = {
                                        onSaveApiKey(apiKeyInput.trim())
                                        onDismiss()
                                    },
                                    enabled = apiKeyInput.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ApplePureWhite,
                                        contentColor = AppleObsidian
                                    ),
                                    shape = CircleShape,
                                    modifier = Modifier.testTag("save_api_key_button")
                                ) {
                                    Text(stringResource(R.string.save_key), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    AdMobControlsSection(
                        settings = adMobSettings,
                        isSdkInitialized = isAdMobInitialized,
                        bannerState = bannerState,
                        bannerStatusMessage = bannerStatusMessage,
                        interstitialState = interstitialState,
                        interstitialStatusMessage = interstitialStatusMessage,
                        statusLogs = adMobLogs,
                        onUpdateSettings = onUpdateAdMobSettings,
                        onResetToTestIds = onResetAdMobTestIds,
                        onShowBanner = onShowBanner,
                        onHideBanner = onHideBanner,
                        onRemoveBanner = onRemoveBanner,
                        onLoadInterstitial = onLoadInterstitial,
                        onShowInterstitial = onShowInterstitial,
                        onLoadAndShowInterstitial = onLoadAndShowInterstitial,
                        onClearLogs = onClearAdMobLogs
                    )
                }
            }
        }
    }
}

private sealed interface ResolutionUiState {
    data object Resolving : ResolutionUiState
    data class Available(
        val url: String,
        val headers: CustomHeaderConfig,
        val sourceLabel: String
    ) : ResolutionUiState

    data class Unavailable(val message: String) : ResolutionUiState
}

@Composable
fun DownloadOptionsDialog(
    target: DownloadTarget,
    existingDownload: DownloadEntity?,
    resolveStream: suspend (DownloadTarget, DownloadQuality) -> StreamResolutionResult,
    onStartDownload: (quality: DownloadQuality, resolvedUrl: String, resolvedHeaders: CustomHeaderConfig) -> Unit,
    onPauseDownload: (String) -> Unit,
    onResumeDownload: (String) -> Unit,
    onDeleteDownload: (String) -> Unit,
    onPlayOffline: (DownloadEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedQuality by remember { mutableStateOf(DownloadQuality.HD_720) }
    var resolutionState by remember(target.downloadId) {
        mutableStateOf<ResolutionUiState>(ResolutionUiState.Resolving)
    }

    LaunchedEffect(target, selectedQuality) {
        resolutionState = ResolutionUiState.Resolving
        resolutionState = when (val result = resolveStream(target, selectedQuality)) {
            is StreamResolutionResult.Available -> ResolutionUiState.Available(
                url = result.url,
                headers = result.headers,
                sourceLabel = result.sourceLabel
            )
            is StreamResolutionResult.Unavailable -> ResolutionUiState.Unavailable(
                message = result.reason
            )
        }
    }

    val plannedFileName = remember(target, selectedQuality) {
        DownloadFilenameFormatter.format(
            mediaType = target.mediaType,
            title = target.title,
            releaseYear = target.releaseYear,
            season = target.season,
            episode = target.episode,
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
                                text = "Offline Download",
                                style = MaterialTheme.typography.labelMedium,
                                color = AppleBlue,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = target.title.ifBlank { "SVTV Download" },
                                style = MaterialTheme.typography.titleLarge,
                                color = AppleTextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (target.mediaType == "tv" && target.season != null && target.episode != null) {
                                Text(
                                    text = "Season ${target.season} · Episode ${target.episode}${target.episodeTitle?.let { " — $it" }.orEmpty()}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AppleTextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else if (target.releaseYear.isNotBlank() && target.releaseYear != "—") {
                                Text(
                                    text = target.releaseYear,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AppleTextSecondary
                                )
                            }
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = AppleTextSecondary)
                    }
                }

                if (existingDownload != null) {
                    ExistingDownloadStatusCard(
                        entity = existingDownload,
                        onPause = { onPauseDownload(existingDownload.id) },
                        onResume = { onResumeDownload(existingDownload.id) },
                        onDelete = { onDeleteDownload(existingDownload.id) },
                        onPlayOffline = {
                            onDismiss()
                            onPlayOffline(existingDownload)
                        }
                    )
                }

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

                when (val res = resolutionState) {
                    is ResolutionUiState.Resolving -> {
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
                                    text = "Resolving direct media stream…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AppleTextSecondary
                                )
                            }
                        }
                    }

                    is ResolutionUiState.Available -> {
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
                                        text = "${res.sourceLabel} ready",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = AppleMint
                                    )
                                    Text(
                                        text = "Saves to Movies/SVTV/$plannedFileName",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AppleTextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    is ResolutionUiState.Unavailable -> {
                        Surface(
                            color = AppleCardSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, AppleHairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("download_unavailable_notice")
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
                                    text = res.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AppleTextPrimary
                                )
                            }
                        }
                    }
                }

                Surface(
                    color = AppleCardSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, AppleHairline)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = AppleBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.download_modal_note),
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppleTextSecondary
                        )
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
                    val availableState = resolutionState as? ResolutionUiState.Available
                    Button(
                        onClick = {
                            if (availableState != null) {
                                onStartDownload(
                                    selectedQuality,
                                    availableState.url,
                                    availableState.headers
                                )
                                onDismiss()
                            }
                        },
                        enabled = availableState != null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ApplePureWhite,
                            contentColor = AppleObsidian
                        ),
                        shape = CircleShape,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("start_download_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (existingDownload != null) "Re-Download" else "Download",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExistingDownloadStatusCard(
    entity: DownloadEntity,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
    onPlayOffline: () -> Unit
) {
    Surface(
        color = AppleCardSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, AppleHairline)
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
                Text(
                    text = when (entity.downloadStatus) {
                        DownloadStatus.DOWNLOADING -> "Downloading (${entity.progressPercent}%)"
                        DownloadStatus.PAUSED -> "Paused (${entity.progressPercent}%)"
                        DownloadStatus.COMPLETED -> "Ready Offline"
                        DownloadStatus.FAILED -> "Download Failed"
                        DownloadStatus.QUEUED -> "Queued"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = when (entity.downloadStatus) {
                        DownloadStatus.COMPLETED -> AppleMint
                        DownloadStatus.FAILED -> AppleRed
                        else -> AppleTextPrimary
                    }
                )
                Text(
                    text = if (entity.totalBytes > 0L) {
                        "${formatBytes(entity.downloadedBytes)} / ${formatBytes(entity.totalBytes)}"
                    } else {
                        formatBytes(entity.downloadedBytes)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = AppleTextSecondary
                )
            }

            if (entity.downloadStatus == DownloadStatus.DOWNLOADING || entity.downloadStatus == DownloadStatus.PAUSED) {
                LinearProgressIndicator(
                    progress = { entity.progressFraction },
                    color = ApplePureWhite,
                    trackColor = AppleElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                )
            }

            if (!entity.errorMessage.isNullOrBlank()) {
                Surface(
                    color = AppleRed.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AppleRed.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = entity.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppleRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (entity.downloadStatus) {
                    DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING, DownloadStatus.PAUSED -> {
                        OutlinedButton(
                            onClick = onDelete,
                            border = BorderStroke(1.dp, AppleFrostedBorder),
                            shape = CircleShape
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = AppleRed, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Cancel", color = AppleRed)
                        }
                    }
                    DownloadStatus.FAILED -> {
                        OutlinedButton(
                            onClick = onResume,
                            border = BorderStroke(1.dp, AppleFrostedBorder),
                            shape = CircleShape
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = ApplePureWhite, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retry", color = AppleTextPrimary)
                        }
                    }
                    DownloadStatus.COMPLETED -> {
                        Button(
                            onClick = onPlayOffline,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ApplePureWhite,
                                contentColor = AppleObsidian
                            ),
                            shape = CircleShape
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play Offline", fontWeight = FontWeight.Bold)
                        }
                    }
                    else -> Unit
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onDelete)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete download",
                            tint = AppleRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("Delete", style = MaterialTheme.typography.labelLarge, color = AppleRed)
                    }
                }
            }
        }
    }
}

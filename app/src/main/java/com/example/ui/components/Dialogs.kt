package com.example.ui.components

import android.app.Activity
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
import com.example.data.model.CustomHeaderPreset
import com.example.data.model.DownloadQuality
import com.example.data.model.InterstitialLoadState
import com.example.data.model.SampleStreamCatalog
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

data class DownloadTarget(
    val tmdbId: Int,
    val mediaType: String,
    val title: String,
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

@Composable
fun DownloadOptionsDialog(
    target: DownloadTarget,
    existingDownload: DownloadEntity?,
    initialCustomHeaders: CustomHeaderConfig,
    headerPresets: List<CustomHeaderPreset>,
    onDeleteHeaderPreset: (String) -> Unit,
    onStartDownload: (titleOverride: String, quality: DownloadQuality, streamUrl: String, headers: CustomHeaderConfig) -> Unit,
    onPauseDownload: (String) -> Unit,
    onResumeDownload: (String) -> Unit,
    onDeleteDownload: (String) -> Unit,
    onPlayOffline: (DownloadEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var displayTitle by remember(target.title) { mutableStateOf(target.title) }
    var selectedQuality by remember { mutableStateOf(DownloadQuality.HD_720) }
    var streamUrl by remember(existingDownload?.sourceUrl, target.initialStreamUrl) {
        mutableStateOf(
            existingDownload?.sourceUrl?.takeIf { it.isNotBlank() }
                ?: target.initialStreamUrl
        )
    }

    val restoredHeaders = remember(existingDownload?.headersJson, initialCustomHeaders) {
        if (!existingDownload?.headersJson.isNullOrBlank()) {
            CustomHeaderConfig.fromJsonString(existingDownload?.headersJson)
        } else {
            initialCustomHeaders
        }
    }

    var headersExpanded by remember { mutableStateOf(!restoredHeaders.isEmpty) }
    var referer by remember(restoredHeaders) { mutableStateOf(restoredHeaders.referer) }
    var userAgent by remember(restoredHeaders) { mutableStateOf(restoredHeaders.userAgent) }
    var extraHeaders by remember(restoredHeaders) { mutableStateOf(restoredHeaders.extraHeadersRaw) }

    val currentHeadersConfig = CustomHeaderConfig(
        referer = referer,
        userAgent = userAgent,
        extraHeadersRaw = extraHeaders
    )
    val activeHeaderCount = currentHeadersConfig.toHeaderMap().size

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
                                contentDescription = displayTitle,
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
                                text = displayTitle.ifBlank { "Custom MP4 Stream" },
                                style = MaterialTheme.typography.titleLarge,
                                color = AppleTextPrimary
                            )
                            if (target.mediaType == "tv" && target.season != null && target.episode != null) {
                                Text(
                                    text = "Season ${target.season} · Episode ${target.episode}${target.episodeTitle?.let { " — $it" }.orEmpty()}",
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Direct Stream / MP4 URL",
                        style = MaterialTheme.typography.titleMedium,
                        color = AppleTextPrimary
                    )

                    FilledTestSampleButton(
                        onClick = {
                            streamUrl = SampleStreamCatalog.DEFAULT_SAMPLE_MP4
                            if (displayTitle.isBlank()) {
                                displayTitle = "For Bigger Blazes (Sample)"
                            }
                            selectedQuality = DownloadQuality.HD_720
                        }
                    )
                }

                OutlinedTextField(
                    value = streamUrl,
                    onValueChange = { streamUrl = it },
                    placeholder = { Text("https://example.com/video.mp4") },
                    leadingIcon = {
                        Icon(Icons.Filled.Link, contentDescription = null, tint = AppleTextSecondary)
                    },
                    trailingIcon = if (streamUrl.isNotEmpty()) {
                        {
                            IconButton(onClick = { streamUrl = "" }) {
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
                        .testTag("direct_stream_url_input")
                )

                Text(
                    text = "Saves via Android DownloadManager to Downloads/SVTV/${target.downloadId}.mp4",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppleTextSecondary
                )

                // Collapsible Custom Headers Section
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
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("toggle_custom_headers"),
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
                                if (activeHeaderCount > 0) {
                                    Surface(
                                        color = AppleBlue.copy(alpha = 0.18f),
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = "$activeHeaderCount active",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AppleBlue,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Icon(
                                imageVector = if (headersExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (headersExpanded) "Collapse headers" else "Expand headers",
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
                                    Text(
                                        text = "Recent Header Presets",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AppleTextSecondary
                                    )
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        contentPadding = PaddingValues(vertical = 2.dp)
                                    ) {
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
                                                        contentDescription = "Remove preset ${preset.label}",
                                                        modifier = Modifier
                                                            .size(16.dp)
                                                            .clickable { onDeleteHeaderPreset(preset.id) }
                                                    )
                                                },
                                                colors = InputChipDefaults.inputChipColors(
                                                    containerColor = AppleElevated,
                                                    labelColor = AppleTextPrimary,
                                                    selectedContainerColor = AppleBlue.copy(alpha = 0.22f),
                                                    selectedLabelColor = AppleBlue
                                                )
                                            )
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = referer,
                                    onValueChange = { referer = it },
                                    label = { Text("Referer") },
                                    placeholder = { Text("https://example.com/") },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = AppleBlue,
                                        unfocusedBorderColor = AppleFrostedBorder,
                                        focusedTextColor = AppleTextPrimary,
                                        unfocusedTextColor = AppleTextPrimary,
                                        focusedLabelColor = AppleBlue,
                                        unfocusedLabelColor = AppleTextSecondary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("header_referer_input")
                                )

                                OutlinedTextField(
                                    value = userAgent,
                                    onValueChange = { userAgent = it },
                                    label = { Text("User-Agent") },
                                    placeholder = { Text("Mozilla/5.0 ...") },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = AppleBlue,
                                        unfocusedBorderColor = AppleFrostedBorder,
                                        focusedTextColor = AppleTextPrimary,
                                        unfocusedTextColor = AppleTextPrimary,
                                        focusedLabelColor = AppleBlue,
                                        unfocusedLabelColor = AppleTextSecondary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("header_user_agent_input")
                                )

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AssistChip(
                                        onClick = { userAgent = CustomHeaderConfig.MOBILE_CHROME_UA },
                                        label = { Text("Mobile UA") },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = AppleElevated,
                                            labelColor = AppleTextPrimary
                                        )
                                    )
                                    AssistChip(
                                        onClick = { userAgent = CustomHeaderConfig.DESKTOP_CHROME_UA },
                                        label = { Text("Desktop UA") },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = AppleElevated,
                                            labelColor = AppleTextPrimary
                                        )
                                    )
                                    if (!currentHeadersConfig.isEmpty) {
                                        TextButton(
                                            onClick = {
                                                referer = ""
                                                userAgent = ""
                                                extraHeaders = ""
                                            }
                                        ) {
                                            Text("Clear", color = AppleRed)
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = extraHeaders,
                                    onValueChange = { extraHeaders = it },
                                    label = { Text("Extra Headers (Key: Value per line)") },
                                    placeholder = { Text("Origin: https://example.com\nCookie: session=abc") },
                                    minLines = 2,
                                    maxLines = 4,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = AppleBlue,
                                        unfocusedBorderColor = AppleFrostedBorder,
                                        focusedTextColor = AppleTextPrimary,
                                        unfocusedTextColor = AppleTextPrimary,
                                        focusedLabelColor = AppleBlue,
                                        unfocusedLabelColor = AppleTextSecondary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("header_extra_input")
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
                    Button(
                        onClick = {
                            onStartDownload(
                                displayTitle.ifBlank { "Custom MP4 Stream" },
                                selectedQuality,
                                streamUrl,
                                currentHeadersConfig
                            )
                        },
                        enabled = streamUrl.isNotBlank(),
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
                            text = if (existingDownload != null) "Re-Download MP4" else "Download MP4",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilledTestSampleButton(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = AppleBlue.copy(alpha = 0.16f),
        shape = CircleShape,
        border = BorderStroke(1.dp, AppleBlue.copy(alpha = 0.5f)),
        modifier = Modifier.testTag("test_sample_mp4_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Science,
                contentDescription = null,
                tint = AppleBlue,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "Test Sample MP4",
                style = MaterialTheme.typography.labelLarge,
                color = AppleBlue
            )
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

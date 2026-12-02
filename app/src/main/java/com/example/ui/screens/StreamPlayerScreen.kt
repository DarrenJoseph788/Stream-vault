package com.example.ui.screens

import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.data.model.CustomHeaderConfig
import com.example.data.model.StreamServer
import com.example.ui.components.StreamEmbedWebView
import com.example.ui.theme.AppleFrostedBorder
import com.example.ui.theme.AppleFrostedPill
import com.example.ui.theme.AppleModalSurface
import com.example.ui.theme.AppleObsidian
import com.example.ui.theme.ApplePureWhite
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary

@Composable
fun StreamPlayerScreen(
    tmdbId: Int,
    mediaType: String,
    season: Int,
    episode: Int,
    title: String,
    initialServer: StreamServer,
    onSelectServer: (StreamServer) -> Unit,
    onStreamIntercepted: (server: StreamServer, url: String, headers: CustomHeaderConfig) -> Unit,
    onRequestDownload: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activity = LocalActivity.current
    var activeServer by remember(initialServer) { mutableStateOf(initialServer) }
    var reloadToken by remember { mutableIntStateOf(0) }
    var isPlayerLoadingOrError by remember { mutableStateOf(true) }
    var isVideoPlaying by remember { mutableStateOf(false) }
    var showControlsOverlay by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }

    val embedUrl = remember(activeServer, mediaType, tmdbId, season, episode) {
        activeServer.buildEmbedUrl(
            mediaType = mediaType,
            tmdbId = tmdbId,
            season = season,
            episode = episode
        )
    }

    val episodeSubtitle = if (mediaType.equals("tv", ignoreCase = true)) {
        "S${season.toString().padStart(2, '0')}E${episode.toString().padStart(2, '0')} · ${activeServer.label}"
    } else {
        activeServer.label
    }

    BackHandler(onBack = onBack)

    DisposableEffect(activity) {
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (activity != null) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            val window = activity.window
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (activity != null) {
                val window = activity.window
                WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
                activity.requestedOrientation = prevOrientation
            }
        }
    }

    LaunchedEffect(isPlayerLoadingOrError, isVideoPlaying, interactionTick, showControlsOverlay) {
        if (isPlayerLoadingOrError || !isVideoPlaying) {
            showControlsOverlay = true
        } else if (showControlsOverlay) {
            delay(3500L)
            showControlsOverlay = false
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.pressed }) {
                            showControlsOverlay = true
                            interactionTick++
                        }
                    }
                }
            }
            .testTag("landscape_player_screen")
    ) {
        val isLandscapeBounds = maxWidth >= maxHeight
        var orientationSettled by remember { mutableStateOf(isLandscapeBounds) }

        LaunchedEffect(isLandscapeBounds) {
            if (isLandscapeBounds) {
                orientationSettled = true
            } else {
                delay(280L)
                orientationSettled = true
            }
        }

        if (orientationSettled) {
            StreamEmbedWebView(
                embedUrl = embedUrl,
                reloadToken = reloadToken,
                onStreamIntercepted = { streamUrl, headers ->
                    isVideoPlaying = true
                    onStreamIntercepted(activeServer, streamUrl, headers)
                },
                onLoadingChanged = { loadingOrErr ->
                    isPlayerLoadingOrError = loadingOrErr
                },
                onPlaybackStateChanged = { playing ->
                    isVideoPlaying = playing
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = ApplePureWhite, strokeWidth = 2.5.dp)
            }
        }

        AnimatedVisibility(
            visible = showControlsOverlay,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            Surface(
                color = AppleModalSurface.copy(alpha = 0.78f),
                modifier = Modifier
                    .fillMaxWidth()
                    .displayCutoutPadding()
            ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("player_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = AppleTextPrimary
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Column {
                            Text(
                                text = title.ifBlank { "Now Playing" },
                                style = MaterialTheme.typography.titleMedium,
                                color = AppleTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = episodeSubtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = AppleTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = onRequestDownload,
                            color = AppleFrostedPill,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, AppleFrostedBorder),
                            modifier = Modifier.testTag("player_download_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = "Download offline",
                                    tint = ApplePureWhite,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Download",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ApplePureWhite,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        IconButton(
                            onClick = { reloadToken++ },
                            modifier = Modifier.testTag("player_reload_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Reload player",
                                tint = AppleTextPrimary
                            )
                        }
                    }
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(StreamServer.entries) { server ->
                        val selected = server == activeServer
                        Surface(
                            onClick = {
                                if (activeServer != server) {
                                    activeServer = server
                                    onSelectServer(server)
                                }
                            },
                            color = if (selected) ApplePureWhite else AppleFrostedPill,
                            shape = CircleShape,
                            border = BorderStroke(
                                1.dp,
                                if (selected) ApplePureWhite else AppleFrostedBorder
                            ),
                            modifier = Modifier.testTag("server_pill_${server.name}")
                        ) {
                            Text(
                                text = server.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) AppleObsidian else AppleTextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

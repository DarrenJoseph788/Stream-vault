package com.example.ui.screens

import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.data.model.StreamServer
import com.example.data.remote.ResolvedStreamCache
import com.example.ui.components.EmbedWebViewBox
import com.example.ui.theme.AppleFrostedBorder
import com.example.ui.theme.AppleHairline
import com.example.ui.theme.AppleModalSurface
import com.example.ui.theme.AppleObsidian
import com.example.ui.theme.ApplePureWhite
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import kotlinx.coroutines.delay

@Composable
fun StreamPlayerScreen(
    mediaType: String,
    tmdbId: Int,
    season: Int,
    episode: Int,
    title: String,
    selectedServer: StreamServer,
    onSelectServer: (StreamServer) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activity = LocalActivity.current
    var showOverlay by remember { mutableStateOf(true) }
    var interactionEpoch by remember { mutableLongStateOf(0L) }

    BackHandler(onBack = onBack)

    // Auto-hide controls after 3 seconds of idle touch so zero buttons remain on screen
    LaunchedEffect(showOverlay, interactionEpoch) {
        if (showOverlay) {
            delay(3000L)
            showOverlay = false
        }
    }

    DisposableEffect(activity) {
        val previousOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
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
                activity.requestedOrientation = previousOrientation
            }
        }
    }

    val embedUrl = remember(selectedServer, mediaType, tmdbId, season, episode) {
        selectedServer.buildEmbedUrl(mediaType, tmdbId, season, episode)
    }

    val headerLabel = remember(mediaType, title, season, episode) {
        val safeTitle = title.ifBlank { "Now Playing" }
        if (mediaType == "tv") {
            val s = season.toString().padStart(2, '0')
            val e = episode.toString().padStart(2, '0')
            "$safeTitle · S${s}E${e}"
        } else {
            safeTitle
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any {
                                it.changedToDownIgnoreConsumed() || it.changedToUpIgnoreConsumed()
                            }
                        ) {
                            showOverlay = true
                            interactionEpoch++
                        }
                    }
                }
            }
            .testTag("landscape_player_screen")
    ) {
        EmbedWebViewBox(
            url = embedUrl,
            modifier = Modifier
                .fillMaxSize()
                .testTag("embedded_player_container"),
            onMediaIntercepted = { capturedUrl, reqHeaders ->
                ResolvedStreamCache.recordIfMediaUrl(
                    mediaType = mediaType,
                    tmdbId = tmdbId,
                    season = if (mediaType == "tv") season else null,
                    episode = if (mediaType == "tv") episode else null,
                    rawUrl = capturedUrl,
                    requestHeaders = reqHeaders,
                    fallbackReferer = embedUrl,
                    sourceLabel = selectedServer.label
                )
            }
        )

        // Show controls only during active interaction; zero buttons on screen when idle
        AnimatedVisibility(
            visible = showOverlay,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .displayCutoutPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Surface(
                color = AppleModalSurface.copy(alpha = 0.84f),
                shape = CircleShape,
                border = BorderStroke(1.dp, AppleFrostedBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("player_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Exit player",
                                tint = ApplePureWhite
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = headerLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = AppleTextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = AppleObsidian.copy(alpha = 0.65f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, AppleHairline)
                        ) {
                            Row(
                                modifier = Modifier.padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                StreamServer.entries.forEach { server ->
                                    val selected = server == selectedServer
                                    Surface(
                                        onClick = {
                                            interactionEpoch++
                                            onSelectServer(server)
                                        },
                                        color = if (selected) ApplePureWhite else Color.Transparent,
                                        shape = CircleShape,
                                        modifier = Modifier.testTag("server_chip_${server.name}")
                                    ) {
                                        Text(
                                            text = server.label.substringAfter("· ").trim(),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (selected) AppleObsidian else AppleTextSecondary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        IconButton(
                            onClick = { showOverlay = false },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("hide_player_hud_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VisibilityOff,
                                contentDescription = "Hide player controls",
                                tint = AppleTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

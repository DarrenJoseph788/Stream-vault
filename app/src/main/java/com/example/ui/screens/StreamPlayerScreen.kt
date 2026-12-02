package com.example.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.ui.components.OfflineMediaPlayer

@Composable
fun StreamPlayerScreen(
    streamUrl: String,
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    OfflineMediaPlayer(
        title = title.ifBlank { "Archive.org Film" },
        subtitle = subtitle.ifBlank { "MP4" },
        fileUri = streamUrl,
        isOffline = false,
        onClose = onBack,
        modifier = modifier
            .fillMaxSize()
            .testTag("landscape_player_screen")
    )
}

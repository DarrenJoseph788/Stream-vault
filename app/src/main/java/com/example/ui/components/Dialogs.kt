package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.R
import com.example.data.local.DownloadEntity
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.AppleCardSurface
import com.example.ui.theme.AppleFrostedBorder
import com.example.ui.theme.AppleFrostedPill
import com.example.ui.theme.AppleHairline
import com.example.ui.theme.AppleMint
import com.example.ui.theme.AppleModalSurface
import com.example.ui.theme.AppleObsidian
import com.example.ui.theme.ApplePureWhite
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import com.example.ui.util.AppUpdateChecker
import com.example.ui.util.AppUpdateResult
import kotlinx.coroutines.launch

data class DownloadTarget(
    val tmdbId: Int,
    val mediaType: String,
    val title: String,
    val releaseYear: String = "",
    val posterPath: String?,
    val backdropPath: String?,
    val initialStreamUrl: String = "",
    val archiveIdentifier: String? = null
) {
    val downloadId: String
        get() = DownloadEntity.buildId(
            mediaType = mediaType,
            tmdbId = tmdbId,
            archiveIdentifier = archiveIdentifier
        )
}

private sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class Result(val result: AppUpdateResult) : UpdateUiState
}

@Composable
fun StreamVaultSettingsDialog(
    onShowFeedback: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var showTermsDialog by remember { mutableStateOf(false) }
    var updateState by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Idle) }

    fun openExternalLink(url: String) {
        openExternalUrl(context, url) {
            onShowFeedback("No browser or Telegram app found. Visit $url")
        }
    }

    fun triggerUpdateCheck() {
        if (updateState is UpdateUiState.Checking) return
        updateState = UpdateUiState.Checking
        coroutineScope.launch {
            val result = AppUpdateChecker.checkForUpdates(BuildConfig.VERSION_NAME)
            updateState = UpdateUiState.Result(result)
        }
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
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.settings_title_main),
                            style = MaterialTheme.typography.titleLarge,
                            color = AppleTextPrimary
                        )
                        Text(
                            text = "SVTV · v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelMedium,
                            color = AppleTextSecondary
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("close_settings_dialog_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close settings",
                            tint = AppleTextSecondary
                        )
                    }
                }

                SettingsActionCard(
                    icon = Icons.AutoMirrored.Filled.Send,
                    iconTint = AppleBlue,
                    title = stringResource(R.string.settings_contact_us_title),
                    subtitle = stringResource(R.string.settings_contact_us_subtitle),
                    trailingContent = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = AppleTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = { openExternalLink(AppUpdateChecker.CONTACT_TELEGRAM_URL) },
                    modifier = Modifier.testTag("settings_contact_us_button")
                )

                SettingsActionCard(
                    icon = Icons.Filled.Description,
                    iconTint = ApplePureWhite,
                    title = stringResource(R.string.settings_terms_title),
                    subtitle = stringResource(R.string.settings_terms_subtitle),
                    trailingContent = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = AppleTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = { showTermsDialog = true },
                    modifier = Modifier.testTag("settings_terms_of_use_button")
                )

                SettingsActionCard(
                    icon = Icons.Filled.SystemUpdate,
                    iconTint = AppleMint,
                    title = stringResource(R.string.settings_updates_title),
                    subtitle = stringResource(
                        R.string.settings_updates_subtitle,
                        BuildConfig.VERSION_NAME,
                        BuildConfig.VERSION_CODE
                    ),
                    trailingContent = {
                        if (updateState is UpdateUiState.Checking) {
                            CircularProgressIndicator(
                                color = AppleMint,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                tint = AppleTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    onClick = { triggerUpdateCheck() },
                    modifier = Modifier.testTag("settings_check_updates_button")
                )

                AnimatedVisibility(visible = updateState !is UpdateUiState.Idle) {
                    UpdateCheckStatusBanner(
                        state = updateState,
                        onRetry = { triggerUpdateCheck() },
                        onOpenReleaseChannel = { openExternalLink(AppUpdateChecker.CONTACT_TELEGRAM_URL) }
                    )
                }

                SettingsActionCard(
                    icon = Icons.Filled.Public,
                    iconTint = AppleBlue,
                    title = stringResource(R.string.settings_archive_credit_title),
                    subtitle = stringResource(R.string.settings_archive_credit_subtitle),
                    trailingContent = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = AppleTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = { openExternalLink("https://archive.org/details/feature_films") },
                    modifier = Modifier.testTag("settings_archive_credit")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, AppleFrostedBorder),
                        shape = CircleShape,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Close", color = AppleTextPrimary)
                    }
                }
            }
        }
    }

    if (showTermsDialog) {
        TermsOfUseDialog(
            onOpenContact = { openExternalLink(AppUpdateChecker.CONTACT_TELEGRAM_URL) },
            onDismiss = { showTermsDialog = false }
        )
    }
}

@Composable
private fun SettingsActionCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    trailingContent: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = AppleCardSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, AppleHairline),
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = AppleTextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = AppleTextSecondary
                )
            }
            trailingContent()
        }
    }
}

@Composable
private fun UpdateCheckStatusBanner(
    state: UpdateUiState,
    onRetry: () -> Unit,
    onOpenReleaseChannel: () -> Unit
) {
    when (state) {
        UpdateUiState.Idle -> Unit
        UpdateUiState.Checking -> {
            Surface(
                color = AppleCardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AppleHairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("update_status_checking")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        color = AppleBlue,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Checking for newer SVTV versions…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppleTextSecondary
                    )
                }
            }
        }
        is UpdateUiState.Result -> {
            when (val res = state.result) {
                is AppUpdateResult.UpdateAvailable -> {
                    Surface(
                        color = AppleBlue.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AppleBlue.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_status_available")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SystemUpdate,
                                    contentDescription = null,
                                    tint = AppleBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Update Available: v${res.latestVersion}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = AppleTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "A newer version of SVTV is available (you are running v${res.currentVersion}). Download the latest release from our Telegram channel.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AppleTextSecondary
                            )
                            Button(
                                onClick = onOpenReleaseChannel,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ApplePureWhite,
                                    contentColor = AppleObsidian
                                ),
                                shape = CircleShape,
                                modifier = Modifier
                                    .height(44.dp)
                                    .testTag("open_update_channel_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Get Update", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                is AppUpdateResult.UpToDate -> {
                    Surface(
                        color = AppleMint.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AppleMint.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_status_up_to_date")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = AppleMint,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "You're up to date (v${res.currentVersion})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = AppleMint,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = "No newer release was found. Follow t.me/svtvmovies for upcoming versions and announcements.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AppleTextSecondary
                            )
                            TextButton(
                                onClick = onOpenReleaseChannel,
                                modifier = Modifier.testTag("visit_release_channel_button")
                            ) {
                                Text("Open t.me/svtvmovies", color = AppleBlue)
                            }
                        }
                    }
                }
                is AppUpdateResult.CheckFailed -> {
                    Surface(
                        color = AppleCardSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AppleHairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_status_failed")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = AppleTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Update Check Unavailable",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = AppleTextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = res.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = AppleTextSecondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onRetry,
                                    border = BorderStroke(1.dp, AppleFrostedBorder),
                                    shape = CircleShape
                                ) {
                                    Text("Retry", color = AppleTextPrimary)
                                }
                                TextButton(onClick = onOpenReleaseChannel) {
                                    Text("Open Telegram", color = AppleBlue)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TermsOfUseDialog(
    onOpenContact: () -> Unit,
    onDismiss: () -> Unit
) {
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
                .testTag("terms_of_use_dialog")
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(AppleFrostedPill),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Description,
                                contentDescription = null,
                                tint = ApplePureWhite,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.terms_doc_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = AppleTextPrimary
                            )
                            Text(
                                text = stringResource(R.string.terms_doc_updated),
                                style = MaterialTheme.typography.labelSmall,
                                color = AppleTextSecondary
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close terms of use",
                            tint = AppleTextSecondary
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TermsSectionCard(
                        title = stringResource(R.string.terms_section_acceptance_title),
                        body = stringResource(R.string.terms_section_acceptance_body)
                    )
                    TermsSectionCard(
                        title = stringResource(R.string.terms_section_service_title),
                        body = stringResource(R.string.terms_section_service_body)
                    )
                    TermsSectionCard(
                        title = stringResource(R.string.terms_section_tmdb_title),
                        body = stringResource(R.string.terms_section_tmdb_body)
                    )
                    TermsSectionCard(
                        title = stringResource(R.string.terms_section_downloads_title),
                        body = stringResource(R.string.terms_section_downloads_body)
                    )
                    TermsSectionCard(
                        title = stringResource(R.string.terms_section_privacy_title),
                        body = stringResource(R.string.terms_section_privacy_body)
                    )
                    TermsSectionCard(
                        title = stringResource(R.string.terms_section_contact_title),
                        body = stringResource(R.string.terms_section_contact_body)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onOpenContact,
                        modifier = Modifier.testTag("terms_contact_support_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            tint = AppleBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Contact Support", color = AppleBlue)
                    }

                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ApplePureWhite,
                            contentColor = AppleObsidian
                        ),
                        shape = CircleShape,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("close_terms_of_use_button")
                    ) {
                        Text("Close", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun TermsSectionCard(
    title: String,
    body: String
) {
    Surface(
        color = AppleCardSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, AppleHairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = AppleTextPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = AppleTextSecondary
            )
        }
    }
}

private fun openExternalUrl(
    context: Context,
    url: String,
    onFailure: () -> Unit
) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val launched = runCatching {
        context.startActivity(intent)
    }.isSuccess
    if (!launched) {
        onFailure()
    }
}

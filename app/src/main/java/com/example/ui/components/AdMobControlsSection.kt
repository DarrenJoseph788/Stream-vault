package com.example.ui.components

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdsClick
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AdMobSettings
import com.example.data.model.BannerPosition
import com.example.data.model.BannerVisibilityState
import com.example.data.model.InterstitialLoadState
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.AppleCardSurface
import com.example.ui.theme.AppleElevated
import com.example.ui.theme.AppleFrostedBorder
import com.example.ui.theme.AppleFrostedPill
import com.example.ui.theme.AppleHairline
import com.example.ui.theme.AppleMint
import com.example.ui.theme.AppleObsidian
import com.example.ui.theme.ApplePureWhite
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdMobControlsSection(
    settings: AdMobSettings,
    isSdkInitialized: Boolean,
    bannerState: BannerVisibilityState,
    bannerStatusMessage: String,
    interstitialState: InterstitialLoadState,
    interstitialStatusMessage: String,
    statusLogs: List<String>,
    onUpdateSettings: (AdMobSettings) -> Unit,
    onResetToTestIds: () -> Unit,
    onShowBanner: () -> Unit,
    onHideBanner: () -> Unit,
    onRemoveBanner: () -> Unit,
    onLoadInterstitial: () -> Unit,
    onShowInterstitial: (Activity?) -> Unit,
    onLoadAndShowInterstitial: (Activity?) -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activity = LocalActivity.current
    var bannerInput by remember(settings.bannerAdUnitId) { mutableStateOf(settings.bannerAdUnitId) }
    var interstitialInput by remember(settings.interstitialAdUnitId) { mutableStateOf(settings.interstitialAdUnitId) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Runtime & Test Mode status header
        Surface(
            color = AppleCardSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, AppleHairline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AdsClick,
                            contentDescription = null,
                            tint = AppleAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isSdkInitialized) "Native AdMob SDK (Initialized)" else "Native AdMob SDK (On-Demand)",
                            style = MaterialTheme.typography.labelLarge,
                            color = AppleTextPrimary
                        )
                    }

                    Surface(
                        color = if (settings.testMode) AppleMint.copy(alpha = 0.16f) else AppleRed.copy(alpha = 0.16f),
                        shape = CircleShape
                    ) {
                        Text(
                            text = if (settings.testMode) "TEST MODE" else "LIVE IDs",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (settings.testMode) AppleMint else AppleRed,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Force Google Test Ad Units",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppleTextPrimary
                        )
                        Text(
                            text = "Keeps Google official test IDs active for safe testing.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AppleTextSecondary
                        )
                    }
                    Switch(
                        checked = settings.testMode,
                        onCheckedChange = { enabled ->
                            onUpdateSettings(settings.copy(testMode = enabled))
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = AppleObsidian,
                            checkedTrackColor = AppleMint
                        ),
                        modifier = Modifier.testTag("admob_test_mode_switch")
                    )
                }
            }
        }

        // Ad Unit IDs
        OutlinedTextField(
            value = bannerInput,
            onValueChange = {
                bannerInput = it
                onUpdateSettings(settings.copy(bannerAdUnitId = it))
            },
            label = { Text("Banner Ad Unit ID") },
            enabled = !settings.testMode,
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AppleBlue,
                unfocusedBorderColor = AppleFrostedBorder,
                focusedTextColor = AppleTextPrimary,
                unfocusedTextColor = AppleTextPrimary,
                disabledTextColor = AppleTextSecondary,
                disabledBorderColor = AppleHairline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admob_banner_unit_input")
        )

        OutlinedTextField(
            value = interstitialInput,
            onValueChange = {
                interstitialInput = it
                onUpdateSettings(settings.copy(interstitialAdUnitId = it))
            },
            label = { Text("Interstitial Ad Unit ID") },
            enabled = !settings.testMode,
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AppleBlue,
                unfocusedBorderColor = AppleFrostedBorder,
                focusedTextColor = AppleTextPrimary,
                unfocusedTextColor = AppleTextPrimary,
                disabledTextColor = AppleTextSecondary,
                disabledBorderColor = AppleHairline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admob_interstitial_unit_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Position:",
                    style = MaterialTheme.typography.labelLarge,
                    color = AppleTextSecondary
                )
                BannerPosition.entries.forEach { pos ->
                    val selected = settings.bannerPosition == pos
                    FilterChip(
                        selected = selected,
                        onClick = { onUpdateSettings(settings.copy(bannerPosition = pos)) },
                        label = { Text(pos.label) },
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

            TextButton(
                onClick = onResetToTestIds,
                modifier = Modifier.testTag("reset_admob_test_ids_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.RestartAlt,
                    contentDescription = null,
                    tint = AppleBlue,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Reset Test IDs", color = AppleBlue)
            }
        }

        // Banner Controls
        Text(
            text = "Banner Controls · $bannerStatusMessage",
            style = MaterialTheme.typography.labelLarge,
            color = AppleTextPrimary
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onShowBanner,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ApplePureWhite,
                    contentColor = AppleObsidian
                ),
                shape = CircleShape,
                modifier = Modifier.testTag("admob_show_banner_button")
            ) {
                Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Show Banner", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = onHideBanner,
                enabled = bannerState == BannerVisibilityState.VISIBLE,
                border = BorderStroke(1.dp, AppleFrostedBorder),
                shape = CircleShape,
                modifier = Modifier.testTag("admob_hide_banner_button")
            ) {
                Icon(Icons.Filled.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Hide Banner", color = AppleTextPrimary)
            }

            OutlinedButton(
                onClick = onRemoveBanner,
                border = BorderStroke(1.dp, AppleRed.copy(alpha = 0.5f)),
                shape = CircleShape,
                modifier = Modifier.testTag("admob_remove_banner_button")
            ) {
                Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = AppleRed, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Remove Banner", color = AppleRed)
            }
        }

        // Interstitial Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Interstitial · $interstitialStatusMessage",
                style = MaterialTheme.typography.labelLarge,
                color = AppleTextPrimary,
                modifier = Modifier.weight(1f)
            )
            Surface(
                color = when (interstitialState) {
                    InterstitialLoadState.READY -> AppleMint.copy(alpha = 0.18f)
                    InterstitialLoadState.FAILED -> AppleRed.copy(alpha = 0.18f)
                    else -> AppleElevated
                },
                shape = CircleShape
            ) {
                Text(
                    text = interstitialState.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = when (interstitialState) {
                        InterstitialLoadState.READY -> AppleMint
                        InterstitialLoadState.FAILED -> AppleRed
                        else -> AppleTextSecondary
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onLoadInterstitial,
                enabled = interstitialState != InterstitialLoadState.LOADING,
                border = BorderStroke(1.dp, AppleFrostedBorder),
                shape = CircleShape,
                modifier = Modifier.testTag("admob_load_interstitial_button")
            ) {
                Text("Load Interstitial", color = AppleTextPrimary)
            }

            Button(
                onClick = { onShowInterstitial(activity) },
                enabled = interstitialState == InterstitialLoadState.READY,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ApplePureWhite,
                    contentColor = AppleObsidian
                ),
                shape = CircleShape,
                modifier = Modifier.testTag("admob_show_interstitial_button")
            ) {
                Text("Show Interstitial", fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = { onLoadAndShowInterstitial(activity) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppleFrostedPill,
                    contentColor = AppleTextPrimary
                ),
                shape = CircleShape,
                modifier = Modifier.testTag("admob_load_and_show_button")
            ) {
                Text("Load & Show")
            }
        }

        // Live status logs
        Surface(
            color = AppleObsidian,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, AppleHairline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AdMob Event Log",
                        style = MaterialTheme.typography.labelMedium,
                        color = AppleBlue
                    )
                    if (statusLogs.isNotEmpty()) {
                        TextButton(
                            onClick = onClearLogs,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Clear", style = MaterialTheme.typography.labelSmall, color = AppleTextSecondary)
                        }
                    }
                }
                if (statusLogs.isEmpty()) {
                    Text(
                        text = "No AdMob events recorded yet. Tap Show Banner or Load Interstitial to test.",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppleTextSecondary
                    )
                } else {
                    statusLogs.take(6).forEach { line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.labelSmall,
                            color = AppleTextSecondary
                        )
                    }
                }
            }
        }
    }
}

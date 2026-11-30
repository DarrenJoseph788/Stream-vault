package com.example.ui.components

import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.BannerVisibilityState
import com.example.ui.theme.AppleHairline
import com.example.ui.theme.AppleObsidian
import com.example.ui.theme.AppleTextSecondary
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

@Composable
fun AdMobBannerBar(
    adUnitId: String,
    visibilityState: BannerVisibilityState,
    onAdLoaded: () -> Unit,
    onAdFailed: (LoadAdError) -> Unit,
    modifier: Modifier = Modifier
) {
    if (visibilityState == BannerVisibilityState.REMOVED) return

    AnimatedVisibility(
        visible = visibilityState == BannerVisibilityState.VISIBLE,
        modifier = modifier
    ) {
        key(adUnitId) {
            val context = LocalContext.current
            val adView = remember(adUnitId) {
                AdView(context).apply {
                    setAdSize(AdSize.BANNER)
                    this.adUnitId = adUnitId
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    adListener = object : AdListener() {
                        override fun onAdLoaded() {
                            onAdLoaded()
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            onAdFailed(error)
                        }
                    }
                    loadAd(AdRequest.Builder().build())
                }
            }

            DisposableEffect(adView) {
                onDispose {
                    adView.destroy()
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .background(AppleObsidian.copy(alpha = 0.92f))
                    .border(0.5.dp, AppleHairline)
                    .padding(vertical = 2.dp)
                    .testTag("admob_banner_container"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "AdMob Banner",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppleTextSecondary
                )
                AndroidView(
                    factory = { adView },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

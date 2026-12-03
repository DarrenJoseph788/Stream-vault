package com.example.ui.components

import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.BannerVisibilityState
import com.example.ui.theme.AppleHairline
import com.example.ui.theme.AppleObsidian
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

@Composable
fun AdMobBannerBar(
    adUnitId: String,
    visibilityState: BannerVisibilityState,
    isSdkInitialized: Boolean,
    onAdLoaded: () -> Unit,
    onAdFailed: (LoadAdError) -> Unit,
    modifier: Modifier = Modifier
) {
    if (visibilityState == BannerVisibilityState.REMOVED) return

    AnimatedVisibility(
        visible = visibilityState == BannerVisibilityState.VISIBLE,
        modifier = modifier
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val widthDp = maxWidth.value.toInt().coerceAtLeast(320)
            key(adUnitId, widthDp) {
                val context = LocalContext.current
                var isBannerLoaded by remember(adUnitId, widthDp) { mutableStateOf(false) }
                var hasBannerFailed by remember(adUnitId, widthDp) { mutableStateOf(false) }
                var hasRequestedLoad by remember(adUnitId, widthDp) { mutableStateOf(false) }

                val adaptiveSize = remember(context, widthDp) {
                    AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp)
                }

                val adView = remember(adUnitId, widthDp) {
                    AdView(context).apply {
                        setAdSize(adaptiveSize)
                        this.adUnitId = adUnitId
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                        adListener = object : AdListener() {
                            override fun onAdLoaded() {
                                isBannerLoaded = true
                                hasBannerFailed = false
                                onAdLoaded()
                            }

                            override fun onAdFailedToLoad(error: LoadAdError) {
                                isBannerLoaded = false
                                hasBannerFailed = true
                                onAdFailed(error)
                            }
                        }
                    }
                }

                LaunchedEffect(adView, isSdkInitialized) {
                    if (isSdkInitialized && !hasRequestedLoad) {
                        hasRequestedLoad = true
                        adView.loadAd(AdRequest.Builder().build())
                    }
                }

                val containerModifier = if (isBannerLoaded) {
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .background(AppleObsidian.copy(alpha = 0.94f))
                        .border(0.5.dp, AppleHairline)
                        .wrapContentHeight()
                } else if (hasBannerFailed) {
                    Modifier
                        .fillMaxWidth()
                        .height(0.dp)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                }

                Box(
                    modifier = containerModifier.testTag("admob_banner_container"),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { adView },
                        onRelease = { view -> view.destroy() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

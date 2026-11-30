package com.example.data.ads

import android.app.Activity
import android.content.Context
import com.example.data.model.BannerPosition
import com.example.data.model.BannerVisibilityState
import com.example.data.model.InterstitialLoadState
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AdMobController(private val appContext: Context) {

    private var interstitialAd: InterstitialAd? = null
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val _isSdkInitialized = MutableStateFlow(false)
    val isSdkInitialized: StateFlow<Boolean> = _isSdkInitialized.asStateFlow()

    private val _bannerState = MutableStateFlow(BannerVisibilityState.HIDDEN)
    val bannerState: StateFlow<BannerVisibilityState> = _bannerState.asStateFlow()

    private val _bannerStatusMessage = MutableStateFlow("Banner hidden")
    val bannerStatusMessage: StateFlow<String> = _bannerStatusMessage.asStateFlow()

    private val _interstitialState = MutableStateFlow(InterstitialLoadState.IDLE)
    val interstitialState: StateFlow<InterstitialLoadState> = _interstitialState.asStateFlow()

    private val _interstitialStatusMessage = MutableStateFlow("Not loaded")
    val interstitialStatusMessage: StateFlow<String> = _interstitialStatusMessage.asStateFlow()

    private val _statusLogs = MutableStateFlow<List<String>>(emptyList())
    val statusLogs: StateFlow<List<String>> = _statusLogs.asStateFlow()

    fun ensureInitialized(onReady: (() -> Unit)? = null) {
        if (_isSdkInitialized.value) {
            onReady?.invoke()
            return
        }
        try {
            MobileAds.initialize(appContext) {
                _isSdkInitialized.value = true
                appendLog("MobileAds SDK initialized")
                onReady?.invoke()
            }
        } catch (e: Exception) {
            appendLog("MobileAds init error: ${e.localizedMessage}")
        }
    }

    fun showBanner(position: BannerPosition) {
        _bannerState.value = BannerVisibilityState.VISIBLE
        _bannerStatusMessage.value = "Banner visible (${position.label})"
        appendLog("Banner requested at ${position.label}")
        ensureInitialized()
    }

    fun hideBanner() {
        _bannerState.value = BannerVisibilityState.HIDDEN
        _bannerStatusMessage.value = "Banner hidden"
        appendLog("Banner hidden")
    }

    fun removeBanner() {
        _bannerState.value = BannerVisibilityState.REMOVED
        _bannerStatusMessage.value = "Banner removed & destroyed"
        appendLog("Banner removed and AdView destroyed")
    }

    fun onBannerLoaded() {
        _bannerStatusMessage.value = "Banner ad loaded"
        appendLog("Banner onAdLoaded")
    }

    fun onBannerFailed(error: LoadAdError) {
        _bannerStatusMessage.value = "Banner failed (${error.code}): ${error.message}"
        appendLog("Banner onAdFailedToLoad [${error.code}]: ${error.message}")
    }

    fun loadInterstitial(adUnitId: String, onLoaded: (() -> Unit)? = null) {
        if (_interstitialState.value == InterstitialLoadState.LOADING) {
            appendLog("Interstitial load already in progress")
            return
        }
        _interstitialState.value = InterstitialLoadState.LOADING
        _interstitialStatusMessage.value = "Loading interstitial…"
        appendLog("Loading interstitial ($adUnitId)…")

        ensureInitialized {
            val request = AdRequest.Builder().build()
            InterstitialAd.load(
                appContext,
                adUnitId,
                request,
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        interstitialAd = ad
                        _interstitialState.value = InterstitialLoadState.READY
                        _interstitialStatusMessage.value = "Interstitial ready to show"
                        appendLog("Interstitial onAdLoaded")
                        onLoaded?.invoke()
                    }

                    override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                        interstitialAd = null
                        _interstitialState.value = InterstitialLoadState.FAILED
                        _interstitialStatusMessage.value =
                            "Load failed (${loadAdError.code}): ${loadAdError.message}"
                        appendLog("Interstitial onAdFailedToLoad [${loadAdError.code}]: ${loadAdError.message}")
                    }
                }
            )
        }
    }

    fun showInterstitial(activity: Activity?) {
        val ad = interstitialAd
        if (ad == null) {
            _interstitialStatusMessage.value = "No interstitial loaded yet"
            appendLog("Show skipped: interstitial not loaded")
            return
        }
        if (activity == null) {
            _interstitialStatusMessage.value = "No active Activity to present ad"
            appendLog("Show skipped: missing Activity reference")
            return
        }

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                _interstitialStatusMessage.value = "Interstitial showing fullscreen"
                appendLog("Interstitial onAdShowedFullScreenContent")
            }

            override fun onAdDismissedFullScreenContent() {
                interstitialAd = null
                _interstitialState.value = InterstitialLoadState.IDLE
                _interstitialStatusMessage.value = "Interstitial dismissed"
                appendLog("Interstitial onAdDismissedFullScreenContent")
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                interstitialAd = null
                _interstitialState.value = InterstitialLoadState.FAILED
                _interstitialStatusMessage.value =
                    "Show failed (${adError.code}): ${adError.message}"
                appendLog("Interstitial onAdFailedToShow [${adError.code}]: ${adError.message}")
            }
        }

        ad.show(activity)
    }

    fun loadAndShowInterstitial(activity: Activity?, adUnitId: String) {
        val existing = interstitialAd
        if (existing != null) {
            showInterstitial(activity)
        } else {
            loadInterstitial(adUnitId) {
                showInterstitial(activity)
            }
        }
    }

    fun clearLogs() {
        _statusLogs.value = emptyList()
    }

    private fun appendLog(message: String) {
        val stamp = timeFormat.format(Date())
        _statusLogs.value = (listOf("[$stamp] $message") + _statusLogs.value).take(25)
    }
}

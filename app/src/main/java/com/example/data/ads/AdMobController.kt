package com.example.data.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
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

class AdMobController(
    private val appContext: Context,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {

    private var interstitialAd: InterstitialAd? = null
    private var loadedInterstitialUnitId: String? = null
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private var lastInterstitialDismissedAtMs: Long = 0L
    private var isActionGateInFlight: Boolean = false
    private var pendingWaitTimeoutRunnable: Runnable? = null
    private var pendingWaitHandler: ((loadedAd: InterstitialAd?) -> Unit)? = null

    private val _isSdkInitialized = MutableStateFlow(false)
    val isSdkInitialized: StateFlow<Boolean> = _isSdkInitialized.asStateFlow()

    private val _bannerState = MutableStateFlow(BannerVisibilityState.VISIBLE)
    val bannerState: StateFlow<BannerVisibilityState> = _bannerState.asStateFlow()

    private val _bannerStatusMessage = MutableStateFlow("Banner enabled")
    val bannerStatusMessage: StateFlow<String> = _bannerStatusMessage.asStateFlow()

    private val _interstitialState = MutableStateFlow(InterstitialLoadState.IDLE)
    val interstitialState: StateFlow<InterstitialLoadState> = _interstitialState.asStateFlow()

    private val _interstitialStatusMessage = MutableStateFlow("Not loaded")
    val interstitialStatusMessage: StateFlow<String> = _interstitialStatusMessage.asStateFlow()

    private val _statusLogs = MutableStateFlow<List<String>>(emptyList())
    val statusLogs: StateFlow<List<String>> = _statusLogs.asStateFlow()

    fun initializeAds(position: BannerPosition, interstitialAdUnitId: String) {
        if (_bannerState.value != BannerVisibilityState.REMOVED) {
            _bannerState.value = BannerVisibilityState.VISIBLE
            _bannerStatusMessage.value = "Banner visible (${position.label})"
        }
        ensureInitialized {
            loadInterstitial(interstitialAdUnitId)
        }
    }

    fun ensureInitialized(onReady: (() -> Unit)? = null) {
        if (_isSdkInitialized.value) {
            runOnMainThread { onReady?.invoke() }
            return
        }
        try {
            MobileAds.initialize(appContext) {
                runOnMainThread {
                    _isSdkInitialized.value = true
                    appendLog("MobileAds SDK initialized")
                    onReady?.invoke()
                }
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
        runOnMainThread {
            val cleanUnitId = adUnitId.trim()
            if (cleanUnitId.isEmpty()) return@runOnMainThread

            if (interstitialAd != null && loadedInterstitialUnitId == cleanUnitId) {
                _interstitialState.value = InterstitialLoadState.READY
                onLoaded?.invoke()
                return@runOnMainThread
            }

            if (_interstitialState.value == InterstitialLoadState.LOADING && loadedInterstitialUnitId == cleanUnitId) {
                appendLog("Interstitial load already in progress")
                return@runOnMainThread
            }

            interstitialAd = null
            loadedInterstitialUnitId = cleanUnitId
            _interstitialState.value = InterstitialLoadState.LOADING
            _interstitialStatusMessage.value = "Loading interstitial…"
            appendLog("Loading interstitial ($cleanUnitId)…")

            ensureInitialized {
                val request = AdRequest.Builder().build()
                InterstitialAd.load(
                    appContext,
                    cleanUnitId,
                    request,
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(ad: InterstitialAd) {
                            interstitialAd = ad
                            loadedInterstitialUnitId = cleanUnitId
                            _interstitialState.value = InterstitialLoadState.READY
                            _interstitialStatusMessage.value = "Interstitial ready to show"
                            appendLog("Interstitial onAdLoaded")
                            onLoaded?.invoke()
                            deliverPendingWaitResult(ad)
                        }

                        override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                            interstitialAd = null
                            _interstitialState.value = InterstitialLoadState.FAILED
                            _interstitialStatusMessage.value =
                                "Load failed (${loadAdError.code}): ${loadAdError.message}"
                            appendLog("Interstitial onAdFailedToLoad [${loadAdError.code}]: ${loadAdError.message}")
                            deliverPendingWaitResult(null)
                        }
                    }
                )
            }
        }
    }

    fun showInterstitial(activity: Activity?, preloadUnitId: String? = null, onFinished: (() -> Unit)? = null) {
        runOnMainThread {
            val ad = interstitialAd
            if (ad == null || !isActivityPresentable(activity)) {
                if (ad == null) {
                    _interstitialStatusMessage.value = "No interstitial loaded yet"
                    appendLog("Show skipped: interstitial not loaded")
                } else {
                    _interstitialStatusMessage.value = "No active Activity to present ad"
                    appendLog("Show skipped: Activity unavailable")
                }
                onFinished?.invoke()
                return@runOnMainThread
            }
            presentInterstitialInternal(
                activity = activity!!,
                ad = ad,
                preloadUnitId = preloadUnitId ?: loadedInterstitialUnitId,
                onFinished = onFinished
            )
        }
    }

    fun loadAndShowInterstitial(activity: Activity?, adUnitId: String) {
        runWithInterstitial(activity = activity, adUnitId = adUnitId) {}
    }

    /**
     * Policy-compliant Play/Download interstitial gate:
     * - Prevents double-tap stacking while an ad gate is active.
     * - Enforces post-dismissal cooldown to prevent back-to-back disruptive ads.
     * - Shows preloaded interstitial immediately, or waits briefly (up to 2.5s) if loading.
     * - Always executes [onProceed] on dismiss, failure, offline, or timeout without blocking core features.
     */
    fun runWithInterstitial(
        activity: Activity?,
        adUnitId: String,
        onProceed: () -> Unit
    ) {
        runOnMainThread {
            if (isActionGateInFlight) {
                appendLog("Action tap ignored: interstitial gate already active")
                return@runOnMainThread
            }

            isActionGateInFlight = true
            var completed = false
            fun completeOnce() {
                if (completed) return
                completed = true
                clearPendingWait()
                isActionGateInFlight = false
                onProceed()
            }

            if (!isActivityPresentable(activity)) {
                appendLog("Proceeding without ad: Activity unavailable")
                completeOnce()
                return@runOnMainThread
            }

            val cleanUnitId = adUnitId.trim()
            if (cleanUnitId.isEmpty()) {
                completeOnce()
                return@runOnMainThread
            }

            if (isWithinInterstitialCooldown(lastInterstitialDismissedAtMs, clockMs())) {
                appendLog("Proceeding within ad cooldown window")
                if (interstitialAd == null && _interstitialState.value != InterstitialLoadState.LOADING) {
                    loadInterstitial(cleanUnitId)
                }
                completeOnce()
                return@runOnMainThread
            }

            val readyAd = interstitialAd?.takeIf { loadedInterstitialUnitId == cleanUnitId || loadedInterstitialUnitId == null }
            if (readyAd != null) {
                presentInterstitialInternal(
                    activity = activity!!,
                    ad = readyAd,
                    preloadUnitId = cleanUnitId,
                    onFinished = ::completeOnce
                )
                return@runOnMainThread
            }

            val timeoutRunnable = Runnable {
                appendLog("Proceeding without ad: interstitial load timed out")
                completeOnce()
            }
            pendingWaitTimeoutRunnable = timeoutRunnable
            pendingWaitHandler = { loadedAd ->
                if (loadedAd != null && isActivityPresentable(activity)) {
                    presentInterstitialInternal(
                        activity = activity!!,
                        ad = loadedAd,
                        preloadUnitId = cleanUnitId,
                        onFinished = ::completeOnce
                    )
                } else {
                    completeOnce()
                }
            }
            mainHandler.postDelayed(timeoutRunnable, MAX_AD_WAIT_MS)
            loadInterstitial(cleanUnitId)
        }
    }

    private fun presentInterstitialInternal(
        activity: Activity,
        ad: InterstitialAd,
        preloadUnitId: String?,
        onFinished: (() -> Unit)?
    ) {
        var callbackCompleted = false
        fun finishOnce() {
            if (callbackCompleted) return
            callbackCompleted = true
            onFinished?.invoke()
        }

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                _interstitialStatusMessage.value = "Interstitial showing fullscreen"
                appendLog("Interstitial onAdShowedFullScreenContent")
            }

            override fun onAdDismissedFullScreenContent() {
                lastInterstitialDismissedAtMs = clockMs()
                interstitialAd = null
                _interstitialState.value = InterstitialLoadState.IDLE
                _interstitialStatusMessage.value = "Interstitial dismissed"
                appendLog("Interstitial onAdDismissedFullScreenContent")
                finishOnce()
                if (!preloadUnitId.isNullOrBlank()) {
                    loadInterstitial(preloadUnitId)
                }
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                interstitialAd = null
                _interstitialState.value = InterstitialLoadState.FAILED
                _interstitialStatusMessage.value =
                    "Show failed (${adError.code}): ${adError.message}"
                appendLog("Interstitial onAdFailedToShow [${adError.code}]: ${adError.message}")
                finishOnce()
                if (!preloadUnitId.isNullOrBlank()) {
                    loadInterstitial(preloadUnitId)
                }
            }
        }

        try {
            interstitialAd = null
            ad.show(activity)
        } catch (e: Exception) {
            interstitialAd = null
            _interstitialState.value = InterstitialLoadState.FAILED
            appendLog("Interstitial show exception: ${e.localizedMessage}")
            finishOnce()
        }
    }

    private fun deliverPendingWaitResult(ad: InterstitialAd?) {
        val handler = pendingWaitHandler ?: return
        clearPendingWait()
        handler.invoke(ad)
    }

    private fun clearPendingWait() {
        pendingWaitTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingWaitTimeoutRunnable = null
        pendingWaitHandler = null
    }

    private fun isActivityPresentable(activity: Activity?): Boolean {
        if (activity == null || activity.isFinishing || activity.isDestroyed) return false
        if (activity is ComponentActivity) {
            return activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        return true
    }

    private fun runOnMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    fun clearLogs() {
        _statusLogs.value = emptyList()
    }

    private fun appendLog(message: String) {
        val stamp = timeFormat.format(Date())
        _statusLogs.value = (listOf("[$stamp] $message") + _statusLogs.value).take(25)
    }

    companion object {
        const val INTERSTITIAL_COOLDOWN_MS: Long = 10_000L
        const val MAX_AD_WAIT_MS: Long = 2_500L

        fun isWithinInterstitialCooldown(
            lastDismissedAtMs: Long,
            nowMs: Long,
            cooldownMs: Long = INTERSTITIAL_COOLDOWN_MS
        ): Boolean {
            if (lastDismissedAtMs <= 0L) return false
            val elapsed = nowMs - lastDismissedAtMs
            return elapsed in 0L until cooldownMs
        }
    }
}

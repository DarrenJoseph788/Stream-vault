package com.example.ui.viewmodel

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ads.AdMobController
import com.example.data.local.SettingsDataStore
import com.example.data.model.AdMobSettings
import com.example.data.model.BannerPosition
import com.example.data.model.BannerVisibilityState
import com.example.data.model.InterstitialLoadState
import com.google.android.gms.ads.LoadAdError
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdMobViewModel(
    private val adMobController: AdMobController,
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    val settings: StateFlow<AdMobSettings> = settingsDataStore.adMobSettingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AdMobSettings())

    val isSdkInitialized: StateFlow<Boolean> = adMobController.isSdkInitialized
    val bannerState: StateFlow<BannerVisibilityState> = adMobController.bannerState
    val bannerStatusMessage: StateFlow<String> = adMobController.bannerStatusMessage
    val interstitialState: StateFlow<InterstitialLoadState> = adMobController.interstitialState
    val interstitialStatusMessage: StateFlow<String> = adMobController.interstitialStatusMessage
    val statusLogs: StateFlow<List<String>> = adMobController.statusLogs

    fun updateSettings(newSettings: AdMobSettings) {
        viewModelScope.launch {
            settingsDataStore.saveAdMobSettings(newSettings)
        }
    }

    fun resetToGoogleTestIds() {
        viewModelScope.launch {
            settingsDataStore.resetAdMobToTestIds()
        }
    }

    fun showBanner() {
        adMobController.showBanner(settings.value.bannerPosition)
    }

    fun hideBanner() {
        adMobController.hideBanner()
    }

    fun removeBanner() {
        adMobController.removeBanner()
    }

    fun onBannerLoaded() {
        adMobController.onBannerLoaded()
    }

    fun onBannerFailed(error: LoadAdError) {
        adMobController.onBannerFailed(error)
    }

    fun setBannerPosition(position: BannerPosition) {
        updateSettings(settings.value.copy(bannerPosition = position))
    }

    fun initializeAds() {
        adMobController.initializeAds(
            position = settings.value.bannerPosition,
            interstitialAdUnitId = settings.value.effectiveInterstitialUnitId
        )
    }

    fun loadInterstitial() {
        adMobController.loadInterstitial(settings.value.effectiveInterstitialUnitId)
    }

    fun showInterstitial(activity: Activity?) {
        adMobController.showInterstitial(activity, settings.value.effectiveInterstitialUnitId)
    }

    fun loadAndShowInterstitial(activity: Activity?) {
        adMobController.loadAndShowInterstitial(activity, settings.value.effectiveInterstitialUnitId)
    }

    fun runWithInterstitial(activity: Activity?, onProceed: () -> Unit) {
        adMobController.runWithInterstitial(
            activity = activity,
            adUnitId = settings.value.effectiveInterstitialUnitId,
            onProceed = onProceed
        )
    }

    fun clearLogs() {
        adMobController.clearLogs()
    }

    class Factory(
        private val adMobController: AdMobController,
        private val settingsDataStore: SettingsDataStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AdMobViewModel(adMobController, settingsDataStore) as T
        }
    }
}

package com.example.data.model

object AdMobTestIds {
    const val TEST_APP_ID = "ca-app-pub-3940256099942544~3347511713"
    const val TEST_BANNER_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
    const val TEST_INTERSTITIAL_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"
}

enum class BannerPosition(val label: String) {
    BOTTOM("Bottom"),
    TOP("Top")
}

enum class BannerVisibilityState {
    HIDDEN,
    VISIBLE,
    REMOVED
}

enum class InterstitialLoadState(val label: String) {
    IDLE("Idle"),
    LOADING("Loading…"),
    READY("Ready"),
    FAILED("Failed")
}

data class AdMobSettings(
    val testMode: Boolean = true,
    val bannerAdUnitId: String = AdMobTestIds.TEST_BANNER_UNIT_ID,
    val interstitialAdUnitId: String = AdMobTestIds.TEST_INTERSTITIAL_UNIT_ID,
    val bannerPosition: BannerPosition = BannerPosition.BOTTOM
) {
    val effectiveBannerUnitId: String
        get() = if (testMode) {
            AdMobTestIds.TEST_BANNER_UNIT_ID
        } else {
            bannerAdUnitId.trim().ifEmpty { AdMobTestIds.TEST_BANNER_UNIT_ID }
        }

    val effectiveInterstitialUnitId: String
        get() = if (testMode) {
            AdMobTestIds.TEST_INTERSTITIAL_UNIT_ID
        } else {
            interstitialAdUnitId.trim().ifEmpty { AdMobTestIds.TEST_INTERSTITIAL_UNIT_ID }
        }
}

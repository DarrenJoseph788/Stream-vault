package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.data.model.AdMobSettings
import com.example.data.model.AdMobTestIds
import com.example.data.model.BannerPosition
import com.example.data.model.CustomHeaderConfig
import com.example.data.model.CustomHeaderPreset
import com.example.data.model.StreamServer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "streamvault_settings")

data class TmdbConnectionConfig(
    val proxyUrl: String = "",
    val apiKey: String = "",
    val builtInProxyUrl: String = "",
    val isUsingLocalProxyOverride: Boolean = false,
    val isUsingLocalKey: Boolean = false
) {
    val hasBuiltInProxy: Boolean get() = builtInProxyUrl.isNotBlank()
    val isUsingProxy: Boolean get() = proxyUrl.isNotBlank()
    val isConfigured: Boolean get() = proxyUrl.isNotBlank() || apiKey.isNotBlank()
    val requestApiKey: String? get() = if (isUsingProxy) null else apiKey.takeIf { it.isNotBlank() }
    val effectiveBaseUrl: String
        get() = normalizeTmdbProxyBaseUrl(proxyUrl) ?: DEFAULT_TMDB_BASE_URL

    companion object {
        const val DEFAULT_TMDB_BASE_URL = "https://api.themoviedb.org/3/"
        const val PROXY_PLACEHOLDER = "MY_TMDB_PROXY_URL"
        const val API_KEY_PLACEHOLDER = "MY_TMDB_API_KEY"

        fun normalizeTmdbProxyBaseUrl(raw: String?): String? {
            val trimmed = raw.orEmpty().trim()
            if (trimmed.isEmpty() || trimmed == PROXY_PLACEHOLDER) return null
            val withScheme = if (
                trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "https://$trimmed"
            }
            val parsed = withScheme.toHttpUrlOrNull() ?: return null
            val base = parsed.toString()
            return if (base.endsWith("/")) base else "$base/"
        }
    }
}

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val TMDB_PROXY_URL = stringPreferencesKey("tmdb_proxy_url")
        val TMDB_API_KEY = stringPreferencesKey("tmdb_api_key")
        val PREFERRED_SERVER = stringPreferencesKey("preferred_server")
        val LAST_CUSTOM_HEADERS = stringPreferencesKey("last_custom_headers")
        val CUSTOM_HEADER_PRESETS = stringPreferencesKey("custom_header_presets")
        val ADMOB_TEST_MODE = booleanPreferencesKey("admob_test_mode")
        val ADMOB_BANNER_UNIT_ID = stringPreferencesKey("admob_banner_unit_id")
        val ADMOB_INTERSTITIAL_UNIT_ID = stringPreferencesKey("admob_interstitial_unit_id")
        val ADMOB_BANNER_POSITION = stringPreferencesKey("admob_banner_position")
        val STORAGE_TREE_URI = stringPreferencesKey("storage_tree_uri")
        val STORAGE_PROMPT_DISMISSED = booleanPreferencesKey("storage_prompt_dismissed")
    }

    val builtInProxyUrl: String
        get() = TmdbConnectionConfig.normalizeTmdbProxyBaseUrl(BuildConfig.TMDB_PROXY_URL).orEmpty()

    val builtInApiKey: String
        get() = BuildConfig.TMDB_API_KEY.trim()
            .takeIf { it.isNotBlank() && it != TmdbConnectionConfig.API_KEY_PLACEHOLDER }
            .orEmpty()

    val hasBuiltInProxy: Boolean
        get() = builtInProxyUrl.isNotBlank()

    val tmdbConnectionFlow: Flow<TmdbConnectionConfig> = context.dataStore.data.map { prefs ->
        val localProxy = TmdbConnectionConfig.normalizeTmdbProxyBaseUrl(prefs[Keys.TMDB_PROXY_URL]).orEmpty()
        val localKey = prefs[Keys.TMDB_API_KEY].orEmpty().trim()
        val bundledProxy = builtInProxyUrl
        val bundledKey = builtInApiKey

        when {
            localProxy.isNotBlank() -> TmdbConnectionConfig(
                proxyUrl = localProxy,
                apiKey = "",
                builtInProxyUrl = bundledProxy,
                isUsingLocalProxyOverride = true,
                isUsingLocalKey = false
            )
            localKey.isNotBlank() -> TmdbConnectionConfig(
                proxyUrl = "",
                apiKey = localKey,
                builtInProxyUrl = bundledProxy,
                isUsingLocalProxyOverride = false,
                isUsingLocalKey = true
            )
            bundledProxy.isNotBlank() -> TmdbConnectionConfig(
                proxyUrl = bundledProxy,
                apiKey = "",
                builtInProxyUrl = bundledProxy,
                isUsingLocalProxyOverride = false,
                isUsingLocalKey = false
            )
            bundledKey.isNotBlank() -> TmdbConnectionConfig(
                proxyUrl = "",
                apiKey = bundledKey,
                builtInProxyUrl = "",
                isUsingLocalProxyOverride = false,
                isUsingLocalKey = false
            )
            else -> TmdbConnectionConfig(
                proxyUrl = "",
                apiKey = "",
                builtInProxyUrl = "",
                isUsingLocalProxyOverride = false,
                isUsingLocalKey = false
            )
        }
    }

    val preferredServerFlow: Flow<StreamServer> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.PREFERRED_SERVER]
        StreamServer.entries.firstOrNull { it.name == raw } ?: StreamServer.VIDLINK
    }

    val lastCustomHeadersFlow: Flow<CustomHeaderConfig> = context.dataStore.data.map { prefs ->
        CustomHeaderConfig.fromJsonString(prefs[Keys.LAST_CUSTOM_HEADERS])
    }

    val customHeaderPresetsFlow: Flow<List<CustomHeaderPreset>> = context.dataStore.data.map { prefs ->
        CustomHeaderPreset.listFromJson(prefs[Keys.CUSTOM_HEADER_PRESETS])
    }

    val adMobSettingsFlow: Flow<AdMobSettings> = context.dataStore.data.map { prefs ->
        val posRaw = prefs[Keys.ADMOB_BANNER_POSITION]
        val secretBanner = BuildConfig.ADMOB_BANNER_UNIT_ID.trim()
            .ifBlank { AdMobTestIds.TEST_BANNER_UNIT_ID }
        val secretInterstitial = BuildConfig.ADMOB_INTERSTITIAL_UNIT_ID.trim()
            .ifBlank { AdMobTestIds.TEST_INTERSTITIAL_UNIT_ID }
        val hasCustomSecretUnitIds =
            secretBanner != AdMobTestIds.TEST_BANNER_UNIT_ID ||
                secretInterstitial != AdMobTestIds.TEST_INTERSTITIAL_UNIT_ID

        AdMobSettings(
            testMode = prefs[Keys.ADMOB_TEST_MODE] ?: !hasCustomSecretUnitIds,
            bannerAdUnitId = prefs[Keys.ADMOB_BANNER_UNIT_ID]
                ?.takeIf { it.isNotBlank() } ?: secretBanner,
            interstitialAdUnitId = prefs[Keys.ADMOB_INTERSTITIAL_UNIT_ID]
                ?.takeIf { it.isNotBlank() } ?: secretInterstitial,
            bannerPosition = BannerPosition.entries.firstOrNull { it.name == posRaw }
                ?: BannerPosition.BOTTOM
        )
    }

    val storageFolderUriFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.STORAGE_TREE_URI].orEmpty()
    }

    val storagePromptDismissedFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.STORAGE_PROMPT_DISMISSED] ?: false
    }

    suspend fun saveStorageFolderUri(uri: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.STORAGE_TREE_URI] = uri.trim()
            prefs[Keys.STORAGE_PROMPT_DISMISSED] = true
        }
    }

    suspend fun clearStorageFolderUri() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.STORAGE_TREE_URI)
        }
    }

    suspend fun markStoragePromptDismissed() {
        context.dataStore.edit { prefs ->
            prefs[Keys.STORAGE_PROMPT_DISMISSED] = true
        }
    }

    suspend fun saveProxyUrl(proxyUrl: String): Boolean {
        val normalized = TmdbConnectionConfig.normalizeTmdbProxyBaseUrl(proxyUrl) ?: return false
        context.dataStore.edit { prefs ->
            prefs[Keys.TMDB_PROXY_URL] = normalized
            prefs.remove(Keys.TMDB_API_KEY)
        }
        return true
    }

    suspend fun clearProxyUrl() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.TMDB_PROXY_URL)
        }
    }

    suspend fun saveApiKey(apiKey: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TMDB_API_KEY] = apiKey.trim()
            prefs.remove(Keys.TMDB_PROXY_URL)
        }
    }

    suspend fun clearApiKey() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.TMDB_API_KEY)
        }
    }

    suspend fun savePreferredServer(server: StreamServer) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PREFERRED_SERVER] = server.name
        }
    }

    suspend fun saveCustomHeadersAndPreset(config: CustomHeaderConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_CUSTOM_HEADERS] = config.toJsonString()
            if (!config.isEmpty) {
                val existing = CustomHeaderPreset.listFromJson(prefs[Keys.CUSTOM_HEADER_PRESETS])
                val label = when {
                    config.referer.isNotBlank() -> config.referer.removePrefix("https://").removePrefix("http://").trimEnd('/')
                    config.userAgent.contains("Mobile") -> "Mobile UA"
                    config.userAgent.contains("Windows") -> "Desktop UA"
                    else -> config.summaryLabel()
                }.take(28)
                val newPreset = CustomHeaderPreset(
                    id = config.toJsonString().hashCode().toString(),
                    label = label.ifBlank { "Custom Preset" },
                    config = config
                )
                val deduplicated = listOf(newPreset) + existing.filterNot { it.id == newPreset.id }
                prefs[Keys.CUSTOM_HEADER_PRESETS] = CustomHeaderPreset.listToJson(deduplicated.take(5))
            }
        }
    }

    suspend fun deleteHeaderPreset(presetId: String) {
        context.dataStore.edit { prefs ->
            val existing = CustomHeaderPreset.listFromJson(prefs[Keys.CUSTOM_HEADER_PRESETS])
            prefs[Keys.CUSTOM_HEADER_PRESETS] = CustomHeaderPreset.listToJson(
                existing.filterNot { it.id == presetId }
            )
        }
    }

    suspend fun saveAdMobSettings(settings: AdMobSettings) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ADMOB_TEST_MODE] = settings.testMode
            prefs[Keys.ADMOB_BANNER_UNIT_ID] = settings.bannerAdUnitId.trim()
            prefs[Keys.ADMOB_INTERSTITIAL_UNIT_ID] = settings.interstitialAdUnitId.trim()
            prefs[Keys.ADMOB_BANNER_POSITION] = settings.bannerPosition.name
        }
    }

    suspend fun resetAdMobToTestIds() {
        context.dataStore.edit { prefs ->
            prefs[Keys.ADMOB_TEST_MODE] = true
            prefs[Keys.ADMOB_BANNER_UNIT_ID] = AdMobTestIds.TEST_BANNER_UNIT_ID
            prefs[Keys.ADMOB_INTERSTITIAL_UNIT_ID] = AdMobTestIds.TEST_INTERSTITIAL_UNIT_ID
        }
    }
}

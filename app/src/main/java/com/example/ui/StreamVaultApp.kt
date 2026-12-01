package com.example.ui

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.AppContainer
import com.example.data.local.DownloadStatus
import com.example.data.model.BannerPosition
import com.example.data.model.SampleStreamCatalog
import com.example.data.model.StreamServer
import com.example.ui.components.AdMobBannerBar
import com.example.ui.components.BulkDownloadDialog
import com.example.ui.components.BulkDownloadTarget
import com.example.ui.components.DownloadOptionsDialog
import com.example.ui.components.DownloadTarget
import com.example.ui.components.NavTabSpec
import com.example.ui.components.OfflineMediaPlayer
import com.example.ui.components.StreamVaultSettingsDialog
import com.example.ui.components.StreamVaultTopBar
import com.example.ui.screens.DetailScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MoviesScreen
import com.example.ui.screens.StreamPlayerScreen
import com.example.ui.screens.TvShowsScreen
import com.example.ui.screens.WatchlistScreen
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.AppleFrostedBorder
import com.example.ui.theme.AppleFrostedPill
import com.example.ui.theme.AppleModalSurface
import com.example.ui.theme.AppleObsidian
import com.example.ui.theme.ApplePureWhite
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import com.example.ui.util.StorageAccessHelper
import com.example.ui.viewmodel.AdMobViewModel
import com.example.ui.viewmodel.DetailViewModel
import com.example.ui.viewmodel.DownloadsViewModel
import com.example.ui.viewmodel.HomeViewModel
import kotlinx.coroutines.launch

private enum class TopLevelTab(
    val route: String,
    val label: String,
    val shortLabel: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
    MOVIES("movies", "Movies", "Movies", Icons.Filled.Movie, Icons.Outlined.Movie),
    TV("tv", "TV Shows", "TV", Icons.Filled.Tv, Icons.Outlined.Tv),
    WATCHLIST("watchlist", "Watchlist", "Up Next", Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder),
    DOWNLOADS("downloads", "Downloads", "Saved", Icons.Filled.Download, Icons.Outlined.Download);

    fun toNavTabSpec() = NavTabSpec(
        route = route,
        label = label,
        selectedIcon = selectedIcon,
        unselectedIcon = unselectedIcon
    )
}

@Composable
fun StreamVaultApp(appContainer: AppContainer) {
    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.Factory(appContainer.mediaRepository, appContainer.settingsDataStore)
    )
    val downloadsViewModel: DownloadsViewModel = viewModel(
        factory = DownloadsViewModel.Factory(
            appContainer.downloadRepository,
            appContainer.settingsDataStore
        )
    )
    val adMobViewModel: AdMobViewModel = viewModel(
        factory = AdMobViewModel.Factory(
            appContainer.adMobController,
            appContainer.settingsDataStore
        )
    )

    val tmdbConnection by homeViewModel.tmdbConnection.collectAsStateWithLifecycle()
    val homeState by homeViewModel.homeState.collectAsStateWithLifecycle()
    val moviesState by homeViewModel.moviesState.collectAsStateWithLifecycle()
    val tvState by homeViewModel.tvState.collectAsStateWithLifecycle()
    val searchQuery by homeViewModel.searchQuery.collectAsStateWithLifecycle()
    val searchState by homeViewModel.searchState.collectAsStateWithLifecycle()
    val watchlist by homeViewModel.watchlist.collectAsStateWithLifecycle()

    val downloads by downloadsViewModel.downloads.collectAsStateWithLifecycle()
    val totalStorageBytes by downloadsViewModel.totalStorageBytes.collectAsStateWithLifecycle()
    val lastCustomHeaders by downloadsViewModel.lastCustomHeaders.collectAsStateWithLifecycle()
    val headerPresets by downloadsViewModel.headerPresets.collectAsStateWithLifecycle()
    val storageFolderUri by downloadsViewModel.storageFolderUri.collectAsStateWithLifecycle()
    val storagePromptDismissed by downloadsViewModel.storagePromptDismissed.collectAsStateWithLifecycle()
    val localFolderVideos by downloadsViewModel.localFolderVideos.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val hasStorageAccess = remember(storageFolderUri, downloads.size) {
        StorageAccessHelper.hasStorageAccess(context, storageFolderUri)
    }
    val grantedFolderLabel = remember(storageFolderUri, hasStorageAccess) {
        if (hasStorageAccess) {
            if (StorageAccessHelper.isLegacyStoragePermissionRequired() && storageFolderUri.isBlank()) {
                "Public Downloads"
            } else {
                StorageAccessHelper.formatGrantedFolderName(storageFolderUri)
            }
        } else {
            "Not Granted"
        }
    }

    LaunchedEffect(storageFolderUri, hasStorageAccess) {
        if (hasStorageAccess) {
            downloadsViewModel.refreshLocalFolderVideos(context)
        }
    }

    val adMobSettings by adMobViewModel.settings.collectAsStateWithLifecycle()
    val isAdMobInitialized by adMobViewModel.isSdkInitialized.collectAsStateWithLifecycle()
    val bannerState by adMobViewModel.bannerState.collectAsStateWithLifecycle()
    val bannerStatusMessage by adMobViewModel.bannerStatusMessage.collectAsStateWithLifecycle()
    val interstitialState by adMobViewModel.interstitialState.collectAsStateWithLifecycle()
    val interstitialStatusMessage by adMobViewModel.interstitialStatusMessage.collectAsStateWithLifecycle()
    val adMobLogs by adMobViewModel.statusLogs.collectAsStateWithLifecycle()

    val watchlistKeys = remember(watchlist) { watchlist.map { it.uniqueKey }.toSet() }
    val activeDownloadCount = remember(downloads) {
        downloads.count { it.downloadStatus == DownloadStatus.DOWNLOADING }
    }
    val navTabSpecs = remember { TopLevelTab.entries.map { it.toNavTabSpec() } }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isTopLevelRoute = TopLevelTab.entries.any { it.route == currentRoute }
    val isPlayerRoute = currentRoute?.startsWith("player/") == true

    var showSettingsDialog by remember { mutableStateOf(false) }
    var activeDownloadTarget by remember { mutableStateOf<DownloadTarget?>(null) }
    var activeBulkDownloadTarget by remember { mutableStateOf<BulkDownloadTarget?>(null) }
    var activeOfflinePlayback by remember { mutableStateOf<OfflinePlayItem?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val openDocumentTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            downloadsViewModel.onStorageTreeGranted(context, treeUri)
            val folderName = StorageAccessHelper.formatGrantedFolderName(treeUri.toString())
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Storage access granted: $folderName")
            }
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Storage access cancelled. You can allow it anytime in Downloads.")
            }
        }
    }

    val legacyStoragePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            downloadsViewModel.onLegacyStorageGranted(context)
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Phone storage permission granted")
            }
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Storage permission denied. Enable it in Android Settings or Downloads.")
            }
        }
    }

    fun requestPhoneStorageAccess() {
        if (StorageAccessHelper.isLegacyStoragePermissionRequired()) {
            legacyStoragePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            openDocumentTreeLauncher.launch(StorageAccessHelper.initialDownloadsTreeUri())
        }
    }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun navigateToDetail(mediaType: String, tmdbId: Int) {
        navController.navigate("detail/$mediaType/$tmdbId")
    }

    fun navigateToPlayer(
        mediaType: String,
        tmdbId: Int,
        title: String,
        season: Int = 1,
        episode: Int = 1
    ) {
        val encodedTitle = Uri.encode(title)
        navController.navigate("player/$mediaType/$tmdbId?season=$season&episode=$episode&title=$encodedTitle")
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(AppleObsidian)
    ) {
        val useWideInlineTabs = maxWidth >= 680.dp

        Scaffold(
            containerColor = AppleObsidian,
            contentWindowInsets = if (isPlayerRoute) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column {
                    if (isTopLevelRoute) {
                        StreamVaultTopBar(
                            searchQuery = searchQuery,
                            onSearchQueryChange = {
                                homeViewModel.updateSearchQuery(it)
                                if (currentRoute != TopLevelTab.HOME.route && it.isNotBlank()) {
                                    navigateToTab(TopLevelTab.HOME.route)
                                }
                            },
                            onClearSearch = homeViewModel::clearSearch,
                            hasApiKey = tmdbConnection.isConfigured,
                            onOpenSettings = { showSettingsDialog = true },
                            showInlineTabs = useWideInlineTabs,
                            tabs = navTabSpecs,
                            currentRoute = currentRoute,
                            onSelectTab = ::navigateToTab
                        )
                    }
                    if (isTopLevelRoute && adMobSettings.bannerPosition == BannerPosition.TOP) {
                        AdMobBannerBar(
                            adUnitId = adMobSettings.effectiveBannerUnitId,
                            visibilityState = bannerState,
                            onAdLoaded = adMobViewModel::onBannerLoaded,
                            onAdFailed = adMobViewModel::onBannerFailed
                        )
                    }
                }
            },
            bottomBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (isTopLevelRoute && adMobSettings.bannerPosition == BannerPosition.BOTTOM) {
                        AdMobBannerBar(
                            adUnitId = adMobSettings.effectiveBannerUnitId,
                            visibilityState = bannerState,
                            onAdLoaded = adMobViewModel::onBannerLoaded,
                            onAdFailed = adMobViewModel::onBannerFailed
                        )
                    }
                    if (isTopLevelRoute && !useWideInlineTabs) {
                        FloatingAppleTabBar(
                            currentRoute = currentRoute,
                            activeDownloadCount = activeDownloadCount,
                            onSelectTab = ::navigateToTab
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                NavHost(
                    navController = navController,
                    startDestination = TopLevelTab.HOME.route
                ) {
                    composable(TopLevelTab.HOME.route) {
                        HomeScreen(
                            hasApiKey = tmdbConnection.isConfigured,
                            homeState = homeState,
                            searchQuery = searchQuery,
                            searchState = searchState,
                            watchlistKeys = watchlistKeys,
                            onOpenSettings = { showSettingsDialog = true },
                            onRetry = homeViewModel::refreshCatalogs,
                            onItemClick = { item ->
                                navigateToDetail(item.resolvedMediaType(), item.id)
                            },
                            onWatchNow = { item ->
                                navigateToPlayer(
                                    mediaType = item.resolvedMediaType(),
                                    tmdbId = item.id,
                                    title = item.displayTitle
                                )
                            },
                            onToggleWatchlist = { item, saved ->
                                homeViewModel.toggleWatchlist(item, saved)
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (saved) "Removed from Up Next" else "Added to Up Next"
                                    )
                                }
                            },
                            onRequestDownload = { target -> activeDownloadTarget = target }
                        )
                    }

                    composable(TopLevelTab.MOVIES.route) {
                        MoviesScreen(
                            hasApiKey = tmdbConnection.isConfigured,
                            moviesState = moviesState,
                            onOpenSettings = { showSettingsDialog = true },
                            onRetry = homeViewModel::refreshCatalogs,
                            onItemClick = { item -> navigateToDetail("movie", item.id) }
                        )
                    }

                    composable(TopLevelTab.TV.route) {
                        TvShowsScreen(
                            hasApiKey = tmdbConnection.isConfigured,
                            tvState = tvState,
                            onOpenSettings = { showSettingsDialog = true },
                            onRetry = homeViewModel::refreshCatalogs,
                            onItemClick = { item -> navigateToDetail("tv", item.id) }
                        )
                    }

                    composable(TopLevelTab.WATCHLIST.route) {
                        WatchlistScreen(
                            watchlist = watchlist,
                            onItemClick = { item ->
                                navigateToDetail(item.resolvedMediaType(), item.id)
                            },
                            onRemove = { key ->
                                homeViewModel.removeFromWatchlist(key)
                            },
                            onBrowseHome = { navigateToTab(TopLevelTab.HOME.route) }
                        )
                    }

                    composable(TopLevelTab.DOWNLOADS.route) {
                        DownloadsScreen(
                            downloads = downloads,
                            totalStorageBytes = totalStorageBytes,
                            hasStorageAccess = hasStorageAccess,
                            grantedFolderLabel = grantedFolderLabel,
                            localFolderVideos = localFolderVideos,
                            onRequestStorageAccess = ::requestPhoneStorageAccess,
                            onRefreshFolderVideos = { downloadsViewModel.refreshLocalFolderVideos(context) },
                            onPlayLocalVideo = { video ->
                                activeOfflinePlayback = OfflinePlayItem(
                                    title = video.name,
                                    subtitle = "Phone Storage · $grantedFolderLabel",
                                    fileUri = video.uri
                                )
                            },
                            onPlayOffline = { entity ->
                                activeOfflinePlayback = OfflinePlayItem(
                                    title = entity.title,
                                    subtitle = entity.displaySubtitle,
                                    fileUri = entity.fileUri
                                )
                            },
                            onPause = downloadsViewModel::pauseDownload,
                            onResume = downloadsViewModel::resumeDownload,
                            onDelete = downloadsViewModel::deleteDownload,
                            onClearAll = downloadsViewModel::clearAllDownloads,
                            onTestSampleMp4 = {
                                activeDownloadTarget = DownloadTarget(
                                    tmdbId = 999001,
                                    mediaType = "movie",
                                    title = "For Bigger Blazes (Sample)",
                                    posterPath = null,
                                    backdropPath = null,
                                    initialStreamUrl = SampleStreamCatalog.DEFAULT_SAMPLE_MP4
                                )
                            },
                            onBrowseHome = { navigateToTab(TopLevelTab.HOME.route) }
                        )
                    }

                    composable(
                        route = "detail/{mediaType}/{tmdbId}",
                        arguments = listOf(
                            navArgument("mediaType") { type = NavType.StringType },
                            navArgument("tmdbId") { type = NavType.IntType }
                        )
                    ) { entry ->
                        val mediaType = entry.arguments?.getString("mediaType") ?: "movie"
                        val tmdbId = entry.arguments?.getInt("tmdbId") ?: 0
                        val detailViewModel: DetailViewModel = viewModel(
                            key = "detail_${mediaType}_$tmdbId",
                            factory = DetailViewModel.Factory(
                                tmdbId = tmdbId,
                                mediaType = mediaType,
                                mediaRepository = appContainer.mediaRepository,
                                downloadRepository = appContainer.downloadRepository,
                                settingsDataStore = appContainer.settingsDataStore
                            )
                        )

                        val detailState by detailViewModel.detailState.collectAsStateWithLifecycle()
                        val episodesState by detailViewModel.episodesState.collectAsStateWithLifecycle()
                        val selectedSeason by detailViewModel.selectedSeason.collectAsStateWithLifecycle()
                        val selectedEpisode by detailViewModel.selectedEpisode.collectAsStateWithLifecycle()
                        val isInWatchlist by detailViewModel.isInWatchlist.collectAsStateWithLifecycle()
                        val detailDownloads by detailViewModel.allDownloads.collectAsStateWithLifecycle()

                        DetailScreen(
                            mediaType = mediaType,
                            detailState = detailState,
                            episodesState = episodesState,
                            selectedSeason = selectedSeason,
                            selectedEpisode = selectedEpisode,
                            isInWatchlist = isInWatchlist,
                            downloads = detailDownloads,
                            onBack = { navController.popBackStack() },
                            onRetry = detailViewModel::loadDetail,
                            onOpenSettings = { showSettingsDialog = true },
                            onPlayStream = { title, season, episode ->
                                navigateToPlayer(
                                    mediaType = mediaType,
                                    tmdbId = tmdbId,
                                    title = title,
                                    season = season,
                                    episode = episode
                                )
                            },
                            onToggleWatchlist = { detail ->
                                val wasSaved = isInWatchlist
                                detailViewModel.toggleWatchlist(detail)
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (wasSaved) "Removed from Up Next" else "Added to Up Next"
                                    )
                                }
                            },
                            onSelectSeason = detailViewModel::selectSeason,
                            onSelectEpisodeAndPlay = { title, episodeNum ->
                                detailViewModel.selectEpisodeAndPlay(episodeNum)
                                navigateToPlayer(
                                    mediaType = mediaType,
                                    tmdbId = tmdbId,
                                    title = title,
                                    season = selectedSeason,
                                    episode = episodeNum
                                )
                            },
                            onRequestDownload = { target -> activeDownloadTarget = target },
                            onRequestBulkDownload = { bulkTarget -> activeBulkDownloadTarget = bulkTarget },
                            onPlayOffline = { entity ->
                                activeOfflinePlayback = OfflinePlayItem(
                                    title = entity.title,
                                    subtitle = entity.displaySubtitle,
                                    fileUri = entity.fileUri
                                )
                            },
                            onNavigateToSimilar = { item ->
                                navigateToDetail(item.resolvedMediaType(mediaType), item.id)
                            }
                        )
                    }

                    composable(
                        route = "player/{mediaType}/{tmdbId}?season={season}&episode={episode}&title={title}",
                        arguments = listOf(
                            navArgument("mediaType") { type = NavType.StringType },
                            navArgument("tmdbId") { type = NavType.IntType },
                            navArgument("season") {
                                type = NavType.IntType
                                defaultValue = 1
                            },
                            navArgument("episode") {
                                type = NavType.IntType
                                defaultValue = 1
                            },
                            navArgument("title") {
                                type = NavType.StringType
                                defaultValue = ""
                            }
                        )
                    ) { entry ->
                        val mediaType = entry.arguments?.getString("mediaType") ?: "movie"
                        val tmdbId = entry.arguments?.getInt("tmdbId") ?: 0
                        val season = entry.arguments?.getInt("season") ?: 1
                        val episode = entry.arguments?.getInt("episode") ?: 1
                        val title = entry.arguments?.getString("title").orEmpty()
                        val preferredServer by appContainer.settingsDataStore.preferredServerFlow
                            .collectAsStateWithLifecycle(initialValue = StreamServer.VIDLINK)

                        StreamPlayerScreen(
                            mediaType = mediaType,
                            tmdbId = tmdbId,
                            season = season,
                            episode = episode,
                            title = title,
                            selectedServer = preferredServer,
                            onSelectServer = { server ->
                                coroutineScope.launch {
                                    appContainer.settingsDataStore.savePreferredServer(server)
                                }
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }

    if (showSettingsDialog) {
        StreamVaultSettingsDialog(
            connection = tmdbConnection,
            onSaveProxyUrl = { url ->
                homeViewModel.saveProxyUrl(url) { saved ->
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(
                            if (saved) "TMDB keyless proxy URL saved"
                            else "Invalid proxy URL — enter a valid https:// address"
                        )
                    }
                }
            },
            onClearProxyUrl = {
                homeViewModel.clearProxyUrl()
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Cleared local proxy URL override")
                }
            },
            onSaveApiKey = { key ->
                homeViewModel.saveApiKey(key)
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Personal TMDB API key saved locally on device")
                }
            },
            onClearApiKey = {
                homeViewModel.clearSavedApiKey()
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Cleared local TMDB API key")
                }
            },
            adMobSettings = adMobSettings,
            isAdMobInitialized = isAdMobInitialized,
            bannerState = bannerState,
            bannerStatusMessage = bannerStatusMessage,
            interstitialState = interstitialState,
            interstitialStatusMessage = interstitialStatusMessage,
            adMobLogs = adMobLogs,
            onUpdateAdMobSettings = adMobViewModel::updateSettings,
            onResetAdMobTestIds = adMobViewModel::resetToGoogleTestIds,
            onShowBanner = adMobViewModel::showBanner,
            onHideBanner = adMobViewModel::hideBanner,
            onRemoveBanner = adMobViewModel::removeBanner,
            onLoadInterstitial = adMobViewModel::loadInterstitial,
            onShowInterstitial = adMobViewModel::showInterstitial,
            onLoadAndShowInterstitial = adMobViewModel::loadAndShowInterstitial,
            onClearAdMobLogs = adMobViewModel::clearLogs,
            onDismiss = { showSettingsDialog = false }
        )
    }

    activeDownloadTarget?.let { target ->
        val existing = downloads.firstOrNull { it.id == target.downloadId }
        DownloadOptionsDialog(
            target = target,
            existingDownload = existing,
            initialCustomHeaders = lastCustomHeaders,
            headerPresets = headerPresets,
            onDeleteHeaderPreset = downloadsViewModel::deleteHeaderPreset,
            onStartDownload = { titleOverride, quality, url, headers ->
                downloadsViewModel.startDownload(
                    tmdbId = target.tmdbId,
                    mediaType = target.mediaType,
                    title = titleOverride,
                    posterPath = target.posterPath,
                    backdropPath = target.backdropPath,
                    season = target.season,
                    episode = target.episode,
                    episodeTitle = target.episodeTitle,
                    quality = quality,
                    sourceUrl = url,
                    customHeaders = headers
                )
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Queued $titleOverride in Android DownloadManager…")
                }
            },
            onPauseDownload = downloadsViewModel::pauseDownload,
            onResumeDownload = downloadsViewModel::resumeDownload,
            onDeleteDownload = downloadsViewModel::deleteDownload,
            onPlayOffline = { entity ->
                activeOfflinePlayback = OfflinePlayItem(
                    title = entity.title,
                    subtitle = entity.displaySubtitle,
                    fileUri = entity.fileUri
                )
            },
            onDismiss = { activeDownloadTarget = null }
        )
    }

    activeBulkDownloadTarget?.let { bulkTarget ->
        BulkDownloadDialog(
            target = bulkTarget,
            downloads = downloads,
            initialCustomHeaders = lastCustomHeaders,
            headerPresets = headerPresets,
            onDeleteHeaderPreset = downloadsViewModel::deleteHeaderPreset,
            onStartBulkDownloads = { requests, headers ->
                val count = downloadsViewModel.startBulkDownloads(requests, headers)
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(
                        "Queued $count ${if (count == 1) "episode" else "episodes"} via Android DownloadManager"
                    )
                }
            },
            onDismiss = { activeBulkDownloadTarget = null }
        )
    }

    if (!hasStorageAccess && !storagePromptDismissed) {
        AlertDialog(
            onDismissRequest = { downloadsViewModel.dismissStoragePrompt() },
            containerColor = AppleModalSurface,
            icon = {
                Icon(
                    imageVector = Icons.Filled.FolderOpen,
                    contentDescription = null,
                    tint = AppleBlue,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text("Allow Phone Storage Access", color = AppleTextPrimary)
            },
            text = {
                Text(
                    "SVTV needs permission to access your phone's Downloads/storage folder so it can save downloaded movies & shows and play local videos.",
                    color = AppleTextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        downloadsViewModel.dismissStoragePrompt()
                        requestPhoneStorageAccess()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ApplePureWhite,
                        contentColor = AppleObsidian
                    ),
                    shape = CircleShape,
                    modifier = Modifier.testTag("dialog_allow_storage_button")
                ) {
                    Text("Allow Access", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { downloadsViewModel.dismissStoragePrompt() },
                    modifier = Modifier.testTag("dialog_not_now_storage_button")
                ) {
                    Text("Not Now", color = AppleTextSecondary)
                }
            }
        )
    }

    activeOfflinePlayback?.let { item ->
        Dialog(
            onDismissRequest = { activeOfflinePlayback = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            OfflineMediaPlayer(
                title = item.title,
                subtitle = item.subtitle,
                fileUri = item.fileUri,
                onClose = { activeOfflinePlayback = null }
            )
        }
    }
}

private data class OfflinePlayItem(
    val title: String,
    val subtitle: String,
    val fileUri: String
)

@Composable
private fun FloatingAppleTabBar(
    currentRoute: String?,
    activeDownloadCount: Int,
    onSelectTab: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = AppleModalSurface.copy(alpha = 0.88f),
            shape = RoundedCornerShape(32.dp),
            border = BorderStroke(1.dp, AppleFrostedBorder),
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 540.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TopLevelTab.entries.forEach { tab ->
                    val selected = currentRoute == tab.route
                    val interactionSource = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clip(CircleShape)
                            .background(if (selected) AppleFrostedPill else Color.Transparent)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = androidx.compose.material3.ripple(color = ApplePureWhite),
                                onClick = { onSelectTab(tab.route) }
                            )
                            .testTag("nav_tab_${tab.route}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            TabIconWithBadge(
                                tab = tab,
                                selected = selected,
                                activeDownloadCount = activeDownloadCount
                            )
                            Text(
                                text = tab.shortLabel,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) AppleTextPrimary else AppleTextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: TopLevelTab,
    selected: Boolean,
    activeDownloadCount: Int
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    val tint = if (selected) ApplePureWhite else AppleTextSecondary
    if (tab == TopLevelTab.DOWNLOADS && activeDownloadCount > 0) {
        BadgedBox(
            badge = {
                Badge(containerColor = AppleBlue, contentColor = ApplePureWhite) {
                    Text(activeDownloadCount.toString())
                }
            }
        ) {
            Icon(
                imageVector = icon,
                contentDescription = tab.label,
                tint = tint,
                modifier = Modifier.size(21.dp)
            )
        }
    } else {
        Icon(
            imageVector = icon,
            contentDescription = tab.label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
    }
}

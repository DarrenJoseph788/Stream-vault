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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayCircle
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
import com.example.data.model.DownloadQuality
import com.example.data.model.SampleStreamCatalog
import com.example.ui.components.AdMobBannerBar
import com.example.ui.components.DownloadTarget
import com.example.ui.components.NavTabSpec
import com.example.ui.components.OfflineMediaPlayer
import com.example.ui.components.StreamVaultSettingsDialog
import com.example.ui.components.StreamVaultTopBar
import com.example.ui.screens.DetailScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.FreeToWatchScreen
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
    FREE("free", "Free to Watch", "Free", Icons.Filled.PlayCircle, Icons.Outlined.PlayCircle),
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
    val freeMoviesState by homeViewModel.freeMoviesState.collectAsStateWithLifecycle()
    val freeCatalogQuery by homeViewModel.freeCatalogQuery.collectAsStateWithLifecycle()
    val freeCatalogState by homeViewModel.freeCatalogState.collectAsStateWithLifecycle()
    val isLoadingMoreFree by homeViewModel.isLoadingMoreFree.collectAsStateWithLifecycle()
    val canLoadMoreFree by homeViewModel.canLoadMoreFree.collectAsStateWithLifecycle()
    val moviesState by homeViewModel.moviesState.collectAsStateWithLifecycle()
    val tvState by homeViewModel.tvState.collectAsStateWithLifecycle()
    val searchQuery by homeViewModel.searchQuery.collectAsStateWithLifecycle()
    val searchState by homeViewModel.searchState.collectAsStateWithLifecycle()
    val freeSearchResults by homeViewModel.freeSearchResults.collectAsStateWithLifecycle()
    val watchlist by homeViewModel.watchlist.collectAsStateWithLifecycle()

    val downloads by downloadsViewModel.downloads.collectAsStateWithLifecycle()
    val totalStorageBytes by downloadsViewModel.totalStorageBytes.collectAsStateWithLifecycle()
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
                "StreamVaultDownloads"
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
    val bannerState by adMobViewModel.bannerState.collectAsStateWithLifecycle()

    val watchlistKeys = remember(watchlist) { watchlist.map { it.uniqueKey }.toSet() }
    val activeDownloadCount = remember(downloads) {
        downloads.count { it.downloadStatus == DownloadStatus.DOWNLOADING }
    }
    val navTabSpecs = remember { TopLevelTab.entries.map { it.toNavTabSpec() } }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isTopLevelRoute = TopLevelTab.entries.any { it.route == currentRoute }
    val isPlayerRoute = currentRoute?.startsWith("player") == true

    var showSettingsDialog by remember { mutableStateOf(false) }
    var activeOfflinePlayback by remember { mutableStateOf<OfflinePlayItem?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    fun startDirectBackgroundDownload(target: DownloadTarget) {
        val existing = downloads.firstOrNull { it.id == target.downloadId }
        if (existing?.downloadStatus == DownloadStatus.COMPLETED) {
            activeOfflinePlayback = OfflinePlayItem(
                title = existing.title,
                subtitle = existing.displaySubtitle,
                fileUri = existing.fileUri
            )
            return
        }
        downloadsViewModel.triggerBackgroundDownload(
            tmdbId = target.tmdbId,
            mediaType = target.mediaType,
            title = target.title,
            releaseYear = target.releaseYear,
            posterPath = target.posterPath,
            backdropPath = target.backdropPath,
            quality = DownloadQuality.HD_720,
            directMp4Url = target.initialStreamUrl,
            archiveIdentifier = target.archiveIdentifier
        ) { feedback ->
            coroutineScope.launch {
                snackbarHostState.showSnackbar(feedback)
            }
        }
    }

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

    fun navigateToDetail(mediaType: String, tmdbId: Int, archiveIdentifier: String? = null) {
        val encodedArchiveId = Uri.encode(archiveIdentifier.orEmpty())
        navController.navigate("detail/$mediaType/$tmdbId?archiveId=$encodedArchiveId")
    }

    fun navigateToDirectPlayer(
        url: String,
        title: String,
        subtitle: String
    ) {
        val encodedUrl = Uri.encode(url)
        val encodedTitle = Uri.encode(title)
        val encodedSubtitle = Uri.encode(subtitle)
        navController.navigate("player?url=$encodedUrl&title=$encodedTitle&subtitle=$encodedSubtitle")
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(AppleObsidian)
    ) {
        val useWideInlineTabs = maxWidth >= 840.dp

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
                            freeMoviesState = freeMoviesState,
                            searchQuery = searchQuery,
                            searchState = searchState,
                            freeSearchResults = freeSearchResults,
                            watchlistKeys = watchlistKeys,
                            onOpenSettings = { showSettingsDialog = true },
                            onRetry = homeViewModel::refreshCatalogs,
                            onRetryFreeMovies = homeViewModel::refreshFreeMovies,
                            onSeeAllFreeMovies = { navigateToTab(TopLevelTab.FREE.route) },
                            onItemClick = { item ->
                                navigateToDetail(
                                    mediaType = item.resolvedMediaType(),
                                    tmdbId = item.id,
                                    archiveIdentifier = item.archiveIdentifier
                                )
                            },
                            onToggleWatchlist = { item, saved ->
                                homeViewModel.toggleWatchlist(item, saved)
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (saved) "Removed from Up Next" else "Added to Up Next"
                                    )
                                }
                            }
                        )
                    }

                    composable(TopLevelTab.FREE.route) {
                        FreeToWatchScreen(
                            freeCatalogState = freeCatalogState,
                            query = freeCatalogQuery,
                            isLoadingMore = isLoadingMoreFree,
                            canLoadMore = canLoadMoreFree,
                            onQueryChange = homeViewModel::updateFreeCatalogQuery,
                            onRetry = homeViewModel::refreshFreeMovies,
                            onLoadMore = homeViewModel::loadNextFreeCatalogPage,
                            onItemClick = { item ->
                                navigateToDetail(
                                    mediaType = "archive",
                                    tmdbId = item.id,
                                    archiveIdentifier = item.archiveIdentifier
                                )
                            }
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
                                navigateToDetail(
                                    mediaType = item.resolvedMediaType(),
                                    tmdbId = item.id,
                                    archiveIdentifier = item.archiveIdentifier
                                )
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
                                startDirectBackgroundDownload(
                                    DownloadTarget(
                                        tmdbId = 999001,
                                        mediaType = "movie",
                                        title = "Big Buck Bunny (Sample)",
                                        releaseYear = "2008",
                                        posterPath = null,
                                        backdropPath = null,
                                        initialStreamUrl = SampleStreamCatalog.DEFAULT_SAMPLE_MP4
                                    )
                                )
                            },
                            onBrowseHome = { navigateToTab(TopLevelTab.FREE.route) }
                        )
                    }

                    composable(
                        route = "detail/{mediaType}/{tmdbId}?archiveId={archiveId}",
                        arguments = listOf(
                            navArgument("mediaType") { type = NavType.StringType },
                            navArgument("tmdbId") { type = NavType.IntType },
                            navArgument("archiveId") {
                                type = NavType.StringType
                                defaultValue = ""
                            }
                        )
                    ) { entry ->
                        val mediaType = entry.arguments?.getString("mediaType") ?: "movie"
                        val tmdbId = entry.arguments?.getInt("tmdbId") ?: 0
                        val archiveId = entry.arguments?.getString("archiveId")
                            ?.takeIf { it.isNotBlank() }

                        val detailViewModel: DetailViewModel = viewModel(
                            key = "detail_${mediaType}_${tmdbId}_${archiveId.orEmpty()}",
                            factory = DetailViewModel.Factory(
                                tmdbId = tmdbId,
                                mediaType = mediaType,
                                archiveIdentifier = archiveId,
                                mediaRepository = appContainer.mediaRepository,
                                downloadRepository = appContainer.downloadRepository,
                                settingsDataStore = appContainer.settingsDataStore
                            )
                        )

                        val detailState by detailViewModel.detailState.collectAsStateWithLifecycle()
                        val archiveMp4Url by detailViewModel.archiveMp4Url.collectAsStateWithLifecycle()
                        val archiveStreamError by detailViewModel.archiveStreamError.collectAsStateWithLifecycle()
                        val archiveFileSizeBytes by detailViewModel.archiveFileSizeBytes.collectAsStateWithLifecycle()
                        val episodesState by detailViewModel.episodesState.collectAsStateWithLifecycle()
                        val selectedSeason by detailViewModel.selectedSeason.collectAsStateWithLifecycle()
                        val isInWatchlist by detailViewModel.isInWatchlist.collectAsStateWithLifecycle()
                        val detailDownloads by detailViewModel.allDownloads.collectAsStateWithLifecycle()

                        DetailScreen(
                            mediaType = mediaType,
                            detailState = detailState,
                            archiveMp4Url = archiveMp4Url,
                            archiveStreamError = archiveStreamError,
                            archiveFileSizeBytes = archiveFileSizeBytes,
                            episodesState = episodesState,
                            selectedSeason = selectedSeason,
                            isInWatchlist = isInWatchlist,
                            downloads = detailDownloads,
                            onBack = { navController.popBackStack() },
                            onRetry = detailViewModel::loadDetail,
                            onOpenSettings = { showSettingsDialog = true },
                            onPlayDirectUrl = { url, title, subtitle ->
                                navigateToDirectPlayer(url = url, title = title, subtitle = subtitle)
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
                            onRequestDownload = ::startDirectBackgroundDownload,
                            onRetryDownload = downloadsViewModel::retryDownload,
                            onPlayOffline = { entity ->
                                activeOfflinePlayback = OfflinePlayItem(
                                    title = entity.title,
                                    subtitle = entity.displaySubtitle,
                                    fileUri = entity.fileUri
                                )
                            },
                            onNavigateToSimilar = { item ->
                                navigateToDetail(
                                    mediaType = item.resolvedMediaType(mediaType),
                                    tmdbId = item.id,
                                    archiveIdentifier = item.archiveIdentifier
                                )
                            }
                        )
                    }

                    composable(
                        route = "player?url={url}&title={title}&subtitle={subtitle}",
                        arguments = listOf(
                            navArgument("url") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                            navArgument("title") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                            navArgument("subtitle") {
                                type = NavType.StringType
                                defaultValue = ""
                            }
                        )
                    ) { entry ->
                        val streamUrl = entry.arguments?.getString("url").orEmpty()
                        val title = entry.arguments?.getString("title").orEmpty()
                        val subtitle = entry.arguments?.getString("subtitle").orEmpty()

                        StreamPlayerScreen(
                            streamUrl = streamUrl,
                            title = title,
                            subtitle = subtitle,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }

    if (showSettingsDialog) {
        StreamVaultSettingsDialog(
            onShowFeedback = { message ->
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(message)
                }
            },
            onDismiss = { showSettingsDialog = false }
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
                    "SVTV needs permission to access your phone's Downloads folder so it can save downloaded videos to StreamVaultDownloads/ and play local files.",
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
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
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
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = AppleModalSurface.copy(alpha = 0.88f),
            shape = RoundedCornerShape(32.dp),
            border = BorderStroke(1.dp, AppleFrostedBorder),
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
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

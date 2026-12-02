package com.example.data.repository

import android.app.DownloadManager
import android.content.Context
import android.database.Cursor
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.util.Log
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadStatus
import com.example.data.local.SettingsDataStore
import com.example.data.model.CustomHeaderConfig
import com.example.data.model.DownloadQuality
import com.example.data.remote.MediaStreamResolver
import com.example.data.remote.StreamResolutionResult
import com.example.ui.util.DownloadFilenameFormatter
import com.example.ui.util.StorageAccessHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class DownloadRequest(
    val tmdbId: Int,
    val mediaType: String,
    val title: String,
    val releaseYear: String = "",
    val posterPath: String?,
    val backdropPath: String?,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    val quality: DownloadQuality,
    val sourceUrl: String = "",
    val customHeaders: CustomHeaderConfig = MediaStreamResolver.defaultMediaHeaders()
)

class DownloadRepository(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val settingsDataStore: SettingsDataStore,
    private val streamResolver: MediaStreamResolver
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadManager: DownloadManager? =
        context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
    private val hlsDownloader = HlsMediaDownloader(context.applicationContext)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private var pollingJob: Job? = null

    private val legacyDownloadsDir: File
        get() = File(context.filesDir, "StreamVaultDownloads")

    val allDownloads: Flow<List<DownloadEntity>> = downloadDao.getAllDownloads()

    val totalStorageBytes: Flow<Long> = allDownloads.map { items ->
        val trackedBytes = items.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
        val legacyBytes = legacyDownloadsDir.takeIf { it.exists() }?.listFiles()?.sumOf { it.length() } ?: 0L
        maxOf(trackedBytes, legacyBytes)
    }

    init {
        scope.launch {
            syncActiveSystemDownloads()
            if (downloadDao.getActiveDownloads().isNotEmpty()) {
                ensurePollingLoop()
            }
        }
    }

    fun observeDownload(id: String): Flow<DownloadEntity?> = downloadDao.observeById(id)

    suspend fun resolveStream(
        tmdbId: Int,
        mediaType: String,
        season: Int? = null,
        episode: Int? = null,
        quality: DownloadQuality = DownloadQuality.HD_720,
        explicitUrlHint: String? = null
    ): StreamResolutionResult {
        return streamResolver.resolveStream(
            tmdbId = tmdbId,
            mediaType = mediaType,
            season = season,
            episode = episode,
            quality = quality,
            explicitUrlHint = explicitUrlHint
        )
    }

    suspend fun autoDownload(request: DownloadRequest): String {
        val id = DownloadEntity.buildId(
            mediaType = request.mediaType,
            tmdbId = request.tmdbId,
            season = request.season,
            episode = request.episode
        )
        val existing = downloadDao.getById(id)
        if (existing?.downloadStatus == DownloadStatus.COMPLETED) {
            return "${request.title} is already saved in Movies/SVTV/"
        }
        if (existing?.downloadStatus == DownloadStatus.DOWNLOADING ||
            existing?.downloadStatus == DownloadStatus.QUEUED
        ) {
            return "${request.title} is already downloading"
        }

        upsertPendingResolutionRow(id, request)
        launchBackgroundResolveAndDownload(id, request)
        return "Downloading ${request.title} to Movies/SVTV/"
    }

    suspend fun autoBulkDownload(requests: List<DownloadRequest>): String {
        if (requests.isEmpty()) return StreamResolutionResult.DEFAULT_UNAVAILABLE_MESSAGE

        val queuedList = mutableListOf<Pair<String, DownloadRequest>>()
        for (req in requests) {
            val id = DownloadEntity.buildId(
                mediaType = req.mediaType,
                tmdbId = req.tmdbId,
                season = req.season,
                episode = req.episode
            )
            val existing = downloadDao.getById(id)
            if (existing?.downloadStatus == DownloadStatus.COMPLETED ||
                existing?.downloadStatus == DownloadStatus.DOWNLOADING ||
                existing?.downloadStatus == DownloadStatus.QUEUED
            ) {
                continue
            }
            upsertPendingResolutionRow(id, req)
            queuedList.add(id to req)
        }

        if (queuedList.isEmpty()) {
            return "Selected episodes are already downloaded or downloading"
        }

        scope.launch {
            queuedList.forEach { (id, req) ->
                enqueueSystemDownload(id, req)
            }
        }
        val count = queuedList.size
        return "Downloading $count ${if (count == 1) "episode" else "episodes"} to Movies/SVTV/"
    }

    private suspend fun upsertPendingResolutionRow(id: String, request: DownloadRequest) {
        downloadDao.upsert(
            DownloadEntity(
                id = id,
                tmdbId = request.tmdbId,
                mediaType = request.mediaType,
                title = request.title,
                releaseYear = request.releaseYear,
                posterPath = request.posterPath,
                backdropPath = request.backdropPath,
                season = request.season,
                episode = request.episode,
                episodeTitle = request.episodeTitle,
                quality = request.quality.label,
                sourceUrl = request.sourceUrl,
                headersJson = request.customHeaders.toJsonString(),
                localFilePath = "",
                fileUri = "",
                downloadedBytes = 0L,
                totalBytes = 0L,
                status = DownloadStatus.QUEUED.name,
                errorMessage = null,
                systemDownloadId = -2L
            )
        )
    }

    private fun launchBackgroundResolveAndDownload(id: String, request: DownloadRequest) {
        activeJobs.remove(id)?.cancel()
        val job = scope.launch {
            try {
                enqueueSystemDownload(id, request)
            } finally {
                activeJobs.remove(id)
            }
        }
        activeJobs[id] = job
    }

    fun startDownload(request: DownloadRequest): String {
        val id = DownloadEntity.buildId(
            mediaType = request.mediaType,
            tmdbId = request.tmdbId,
            season = request.season,
            episode = request.episode
        )
        scope.launch {
            upsertPendingResolutionRow(id, request)
            launchBackgroundResolveAndDownload(id, request)
        }
        return id
    }

    fun startBulkDownloads(requests: List<DownloadRequest>): Int {
        if (requests.isEmpty()) return 0
        scope.launch {
            requests.forEach { req ->
                val id = DownloadEntity.buildId(
                    mediaType = req.mediaType,
                    tmdbId = req.tmdbId,
                    season = req.season,
                    episode = req.episode
                )
                upsertPendingResolutionRow(id, req)
                enqueueSystemDownload(id, req)
            }
        }
        return requests.size
    }

    fun retryDownload(id: String) {
        scope.launch {
            val existing = downloadDao.getById(id) ?: return@launch
            val quality = DownloadQuality.entries.firstOrNull { it.label == existing.quality }
                ?: DownloadQuality.HD_720
            val headers = CustomHeaderConfig.fromJsonString(existing.headersJson)
            val request = DownloadRequest(
                tmdbId = existing.tmdbId,
                mediaType = existing.mediaType,
                title = existing.title,
                releaseYear = existing.releaseYear,
                posterPath = existing.posterPath,
                backdropPath = existing.backdropPath,
                season = existing.season,
                episode = existing.episode,
                episodeTitle = existing.episodeTitle,
                quality = quality,
                sourceUrl = existing.sourceUrl,
                customHeaders = if (headers.isEmpty) MediaStreamResolver.defaultMediaHeaders() else headers
            )
            upsertPendingResolutionRow(id, request)
            launchBackgroundResolveAndDownload(id, request)
        }
    }

    fun resumeDownload(id: String) = retryDownload(id)

    fun pauseDownload(id: String) {
        deleteDownload(id)
    }

    fun deleteDownload(id: String) {
        activeJobs.remove(id)?.cancel()
        scope.launch {
            val existing = downloadDao.getById(id)
            if (existing != null) {
                if (existing.systemDownloadId > 0L) {
                    runCatching { downloadManager?.remove(existing.systemDownloadId) }
                }
                if (existing.localFilePath.isNotBlank()) {
                    runCatching { File(existing.localFilePath).takeIf { it.exists() }?.delete() }
                }
            }
            File(legacyDownloadsDir, "$id.mp4").takeIf { it.exists() }?.delete()
            downloadDao.deleteById(id)
        }
    }

    fun clearAllDownloads() {
        pollingJob?.cancel()
        pollingJob = null
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        scope.launch {
            val all = downloadDao.getActiveDownloads()
            val allIds = all.mapNotNull { it.systemDownloadId.takeIf { sid -> sid > 0L } }
            if (allIds.isNotEmpty()) {
                runCatching { downloadManager?.remove(*allIds.toLongArray()) }
            }
            legacyDownloadsDir.takeIf { it.exists() }?.listFiles()?.forEach { it.delete() }
            context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?.let { File(it, "SVTV") }
                ?.takeIf { it.exists() }
                ?.listFiles()
                ?.forEach { it.delete() }
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?.let { File(it, "SVTV") }
                ?.takeIf { it.exists() }
                ?.listFiles()
                ?.forEach { it.delete() }
            downloadDao.clearAll()
        }
    }

    private suspend fun enqueueSystemDownload(id: String, request: DownloadRequest) {
        val resolvedResult = streamResolver.resolveStream(
            tmdbId = request.tmdbId,
            mediaType = request.mediaType,
            season = request.season,
            episode = request.episode,
            quality = request.quality,
            explicitUrlHint = request.sourceUrl.takeIf { it.isNotBlank() }
        )

        if (resolvedResult !is StreamResolutionResult.Available) {
            val unavailableMsg = (resolvedResult as? StreamResolutionResult.Unavailable)?.reason
                ?: StreamResolutionResult.DEFAULT_UNAVAILABLE_MESSAGE
            Log.w(TAG, "Stream unavailable for id=$id (${request.title}): $unavailableMsg")
            downloadDao.upsert(
                DownloadEntity(
                    id = id,
                    tmdbId = request.tmdbId,
                    mediaType = request.mediaType,
                    title = request.title,
                    releaseYear = request.releaseYear,
                    posterPath = request.posterPath,
                    backdropPath = request.backdropPath,
                    season = request.season,
                    episode = request.episode,
                    episodeTitle = request.episodeTitle,
                    quality = request.quality.label,
                    sourceUrl = "",
                    headersJson = "",
                    localFilePath = "",
                    fileUri = "",
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    status = DownloadStatus.FAILED.name,
                    errorMessage = unavailableMsg,
                    systemDownloadId = -1L
                )
            )
            return
        }

        if (resolvedResult.isHls) {
            enqueueHlsDownload(
                id = id,
                request = request.copy(
                    sourceUrl = resolvedResult.url,
                    customHeaders = resolvedResult.headers
                ),
                resolvedResult = resolvedResult
            )
        } else {
            enqueueResolvedDownload(id, request, resolvedResult)
            ensurePollingLoop()
        }
    }

    private suspend fun enqueueHlsDownload(
        id: String,
        request: DownloadRequest,
        resolvedResult: StreamResolutionResult.Available
    ) {
        val fileName = DownloadFilenameFormatter.format(
            mediaType = request.mediaType,
            title = request.title,
            releaseYear = request.releaseYear,
            season = request.season,
            episode = request.episode,
            quality = request.quality
        )
        val effectiveHeaders = mergeHeaders(resolvedResult.headers, request.customHeaders)
        val headersJson = effectiveHeaders.toJsonString()

        downloadDao.upsert(
            DownloadEntity(
                id = id,
                tmdbId = request.tmdbId,
                mediaType = request.mediaType,
                title = request.title,
                releaseYear = request.releaseYear,
                posterPath = request.posterPath,
                backdropPath = request.backdropPath,
                season = request.season,
                episode = request.episode,
                episodeTitle = request.episodeTitle,
                quality = request.quality.label,
                sourceUrl = resolvedResult.url,
                headersJson = headersJson,
                localFilePath = "",
                fileUri = "",
                downloadedBytes = 0L,
                totalBytes = 0L,
                status = DownloadStatus.DOWNLOADING.name,
                errorMessage = null,
                systemDownloadId = -2L
            )
        )

        val hlsResult = hlsDownloader.downloadToMoviesMp4(
            downloadId = id,
            hlsUrl = resolvedResult.url,
            headers = effectiveHeaders,
            outputFileName = fileName,
            onProgress = { downloadedBytes, totalBytes ->
                downloadDao.updateSystemDownloadState(
                    id = id,
                    downloadedBytes = downloadedBytes,
                    totalBytes = totalBytes,
                    status = DownloadStatus.DOWNLOADING.name,
                    errorMessage = null,
                    localFilePath = "",
                    fileUri = ""
                )
            }
        )

        when (hlsResult) {
            is HlsDownloadResult.Success -> {
                val grantedFolderUri = settingsDataStore.storageFolderUriFlow.first()
                val exportedUri = StorageAccessHelper.exportToGrantedFolder(
                    context = context,
                    savedUri = grantedFolderUri,
                    sourceUriString = hlsResult.fileUri,
                    sourceFilePath = hlsResult.localFilePath,
                    fileName = fileName
                )
                downloadDao.updateSystemDownloadState(
                    id = id,
                    downloadedBytes = hlsResult.totalBytes,
                    totalBytes = hlsResult.totalBytes,
                    status = DownloadStatus.COMPLETED.name,
                    errorMessage = null,
                    localFilePath = hlsResult.localFilePath,
                    fileUri = exportedUri?.toString() ?: hlsResult.fileUri
                )
            }
            is HlsDownloadResult.Failure -> {
                downloadDao.updateSystemDownloadState(
                    id = id,
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    status = DownloadStatus.FAILED.name,
                    errorMessage = hlsResult.reason,
                    localFilePath = "",
                    fileUri = ""
                )
            }
        }
    }

    private suspend fun enqueueResolvedDownload(
        id: String,
        request: DownloadRequest,
        resolvedResult: StreamResolutionResult.Available
    ) {
        val existing = downloadDao.getById(id)
        if (existing != null && existing.systemDownloadId > 0L) {
            runCatching { downloadManager?.remove(existing.systemDownloadId) }
        }
        if (existing?.localFilePath?.isNotBlank() == true) {
            runCatching { File(existing.localFilePath).takeIf { it.exists() }?.delete() }
        }

        val resolvedUrl = resolvedResult.url.trim()
        val effectiveHeaders = mergeHeaders(resolvedResult.headers, request.customHeaders)
        val headersJson = effectiveHeaders.toJsonString()

        val dm = downloadManager
        if (dm == null) {
            Log.e(TAG, "DownloadManager system service unavailable for id=$id")
            downloadDao.upsert(
                DownloadEntity(
                    id = id,
                    tmdbId = request.tmdbId,
                    mediaType = request.mediaType,
                    title = request.title,
                    releaseYear = request.releaseYear,
                    posterPath = request.posterPath,
                    backdropPath = request.backdropPath,
                    season = request.season,
                    episode = request.episode,
                    episodeTitle = request.episodeTitle,
                    quality = request.quality.label,
                    sourceUrl = resolvedUrl,
                    headersJson = headersJson,
                    localFilePath = "",
                    fileUri = "",
                    status = DownloadStatus.FAILED.name,
                    errorMessage = "Android DownloadManager service is unavailable on this device.",
                    systemDownloadId = -1L
                )
            )
            return
        }

        val fileName = DownloadFilenameFormatter.format(
            mediaType = request.mediaType,
            title = request.title,
            releaseYear = request.releaseYear,
            season = request.season,
            episode = request.episode,
            quality = request.quality
        )
        val subPath = "SVTV/$fileName"
        val notificationTitle = if (request.mediaType == "tv" && request.season != null && request.episode != null) {
            val s = request.season.toString().padStart(2, '0')
            val e = request.episode.toString().padStart(2, '0')
            "${request.title} · S${s}E${e}"
        } else {
            request.title
        }

        try {
            val dmRequest = DownloadManager.Request(Uri.parse(resolvedUrl)).apply {
                setTitle(notificationTitle)
                setDescription("SVTV · $fileName")
                setMimeType("video/mp4")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
                effectiveHeaders.toHeaderMap().forEach { (key, value) ->
                    addRequestHeader(key, value)
                }
            }

            val plannedPath = configureMoviesDestination(dmRequest, subPath, fileName)
            val systemId = dm.enqueue(dmRequest)
            Log.i(TAG, "Enqueued DownloadManager id=$systemId url=$resolvedUrl dest=$plannedPath")

            downloadDao.upsert(
                DownloadEntity(
                    id = id,
                    tmdbId = request.tmdbId,
                    mediaType = request.mediaType,
                    title = request.title,
                    releaseYear = request.releaseYear,
                    posterPath = request.posterPath,
                    backdropPath = request.backdropPath,
                    season = request.season,
                    episode = request.episode,
                    episodeTitle = request.episodeTitle,
                    quality = request.quality.label,
                    sourceUrl = resolvedUrl,
                    headersJson = headersJson,
                    localFilePath = plannedPath,
                    fileUri = "",
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    status = DownloadStatus.QUEUED.name,
                    errorMessage = null,
                    systemDownloadId = systemId
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Exception queuing DownloadManager for id=$id url=$resolvedUrl", e)
            downloadDao.upsert(
                DownloadEntity(
                    id = id,
                    tmdbId = request.tmdbId,
                    mediaType = request.mediaType,
                    title = request.title,
                    releaseYear = request.releaseYear,
                    posterPath = request.posterPath,
                    backdropPath = request.backdropPath,
                    season = request.season,
                    episode = request.episode,
                    episodeTitle = request.episodeTitle,
                    quality = request.quality.label,
                    sourceUrl = resolvedUrl,
                    headersJson = headersJson,
                    localFilePath = "",
                    fileUri = "",
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    status = DownloadStatus.FAILED.name,
                    errorMessage = e.localizedMessage ?: "Failed to queue download in Android DownloadManager.",
                    systemDownloadId = -1L
                )
            )
        }
    }

    private fun configureMoviesDestination(
        dmRequest: DownloadManager.Request,
        subPath: String,
        fileName: String
    ): String {
        val canWritePublicMovies =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
                StorageAccessHelper.hasLegacyWritePermission(context)

        if (canWritePublicMovies) {
            val publicMoviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
            val targetSubdirFile = File(publicMoviesDir, subPath)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                runCatching {
                    targetSubdirFile.parentFile?.mkdirs()
                    if (targetSubdirFile.exists()) targetSubdirFile.delete()
                }
            }
            try {
                dmRequest.setDestinationInExternalPublicDir(Environment.DIRECTORY_MOVIES, subPath)
                return targetSubdirFile.absolutePath
            } catch (subDirError: Exception) {
                Log.w(TAG, "Public Movies/SVTV destination failed, trying Movies root: ${subDirError.message}")
                try {
                    dmRequest.setDestinationInExternalPublicDir(Environment.DIRECTORY_MOVIES, fileName)
                    return File(publicMoviesDir, fileName).absolutePath
                } catch (rootError: Exception) {
                    Log.w(TAG, "Public Movies root destination failed, falling back to app Movies dir: ${rootError.message}")
                }
            }
        }

        val appMoviesDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
        val fallbackTarget = File(appMoviesDir, subPath)
        fallbackTarget.parentFile?.mkdirs()
        if (fallbackTarget.exists()) fallbackTarget.delete()
        dmRequest.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_MOVIES, subPath)
        return fallbackTarget.absolutePath
    }

    private fun mergeHeaders(
        primary: CustomHeaderConfig,
        secondary: CustomHeaderConfig
    ): CustomHeaderConfig {
        val mergedUa = primary.userAgent.ifBlank { secondary.userAgent }
            .ifBlank { CustomHeaderConfig.MOBILE_CHROME_UA }
        val mergedReferer = primary.referer.ifBlank { secondary.referer }
        val mergedExtra = listOf(secondary.extraHeadersRaw, primary.extraHeadersRaw)
            .filter { it.isNotBlank() }
            .joinToString("\n")
        return CustomHeaderConfig(
            referer = mergedReferer,
            userAgent = mergedUa,
            extraHeadersRaw = mergedExtra
        )
    }

    private fun ensurePollingLoop() {
        if (pollingJob?.isActive == true) return
        pollingJob = scope.launch {
            while (isActive) {
                val hasRemaining = syncActiveSystemDownloads()
                if (!hasRemaining) break
                delay(450L)
            }
        }
    }

    private suspend fun syncActiveSystemDownloads(): Boolean {
        val dm = downloadManager ?: return false
        val activeItems = downloadDao.getActiveDownloads()
        if (activeItems.isEmpty()) return false

        val systemItems = activeItems.filter { it.systemDownloadId > 0L }
        if (systemItems.isEmpty()) return false

        val ids = systemItems.map { it.systemDownloadId }.toLongArray()
        val foundIds = mutableSetOf<Long>()

        val cursor: Cursor? = runCatching {
            dm.query(DownloadManager.Query().setFilterById(*ids))
        }.getOrNull()

        cursor?.use { c ->
            val idIdx = c.getColumnIndex(DownloadManager.COLUMN_ID)
            val statusIdx = c.getColumnIndex(DownloadManager.COLUMN_STATUS)
            val bytesIdx = c.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val totalIdx = c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val reasonIdx = c.getColumnIndex(DownloadManager.COLUMN_REASON)
            val uriIdx = c.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)

            while (c.moveToNext()) {
                val sysId = if (idIdx >= 0) c.getLong(idIdx) else continue
                foundIds.add(sysId)
                val entity = systemItems.firstOrNull { it.systemDownloadId == sysId } ?: continue

                val dmStatus = if (statusIdx >= 0) c.getInt(statusIdx) else DownloadManager.STATUS_PENDING
                val bytesSoFar = if (bytesIdx >= 0) c.getLong(bytesIdx).coerceAtLeast(0L) else 0L
                val totalBytes = if (totalIdx >= 0) c.getLong(totalIdx).coerceAtLeast(0L) else 0L
                val reason = if (reasonIdx >= 0) c.getInt(reasonIdx) else 0
                val localUri = if (uriIdx >= 0) c.getString(uriIdx).orEmpty() else ""

                when (dmStatus) {
                    DownloadManager.STATUS_PENDING -> {
                        downloadDao.updateSystemDownloadState(
                            id = entity.id,
                            downloadedBytes = bytesSoFar,
                            totalBytes = totalBytes,
                            status = DownloadStatus.QUEUED.name,
                            errorMessage = null,
                            localFilePath = entity.localFilePath,
                            fileUri = entity.fileUri
                        )
                    }
                    DownloadManager.STATUS_RUNNING -> {
                        downloadDao.updateSystemDownloadState(
                            id = entity.id,
                            downloadedBytes = bytesSoFar,
                            totalBytes = totalBytes,
                            status = DownloadStatus.DOWNLOADING.name,
                            errorMessage = null,
                            localFilePath = entity.localFilePath,
                            fileUri = entity.fileUri
                        )
                    }
                    DownloadManager.STATUS_PAUSED -> {
                        val pauseNote = when (reason) {
                            DownloadManager.PAUSED_WAITING_FOR_NETWORK -> "Waiting for network…"
                            DownloadManager.PAUSED_QUEUED_FOR_WIFI -> "Waiting for Wi-Fi…"
                            DownloadManager.PAUSED_WAITING_TO_RETRY -> "Paused — retrying automatically…"
                            else -> null
                        }
                        downloadDao.updateSystemDownloadState(
                            id = entity.id,
                            downloadedBytes = bytesSoFar,
                            totalBytes = totalBytes,
                            status = DownloadStatus.PAUSED.name,
                            errorMessage = pauseNote,
                            localFilePath = entity.localFilePath,
                            fileUri = entity.fileUri
                        )
                    }
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        val contentUri = runCatching {
                            dm.getUriForDownloadedFile(sysId)?.toString()
                        }.getOrNull().orEmpty()
                        val resolvedUri = contentUri.ifBlank { localUri }
                        val resolvedPath = localUri.takeIf { it.startsWith("file://") }
                            ?.let { Uri.parse(it).path.orEmpty() }
                            ?.ifBlank { entity.localFilePath }
                            ?: entity.localFilePath
                        val finalSize = maxOf(bytesSoFar, totalBytes)

                        val grantedFolderUri = settingsDataStore.storageFolderUriFlow.first()
                        val quality = DownloadQuality.entries.firstOrNull { it.label == entity.quality }
                            ?: DownloadQuality.HD_720
                        val exportName = DownloadFilenameFormatter.format(
                            mediaType = entity.mediaType,
                            title = entity.title,
                            releaseYear = entity.releaseYear,
                            season = entity.season,
                            episode = entity.episode,
                            quality = quality
                        )
                        val exportedUri = StorageAccessHelper.exportToGrantedFolder(
                            context = context,
                            savedUri = grantedFolderUri,
                            sourceUriString = resolvedUri,
                            sourceFilePath = resolvedPath,
                            fileName = exportName
                        )

                        if (resolvedPath.isNotBlank() && File(resolvedPath).exists()) {
                            runCatching {
                                MediaScannerConnection.scanFile(
                                    context,
                                    arrayOf(resolvedPath),
                                    arrayOf("video/mp4"),
                                    null
                                )
                            }
                        }

                        downloadDao.updateSystemDownloadState(
                            id = entity.id,
                            downloadedBytes = finalSize,
                            totalBytes = finalSize,
                            status = DownloadStatus.COMPLETED.name,
                            errorMessage = null,
                            localFilePath = resolvedPath,
                            fileUri = exportedUri?.toString() ?: resolvedUri
                        )
                    }
                    DownloadManager.STATUS_FAILED -> {
                        val message = formatDownloadManagerReason(reason)
                        Log.e(
                            TAG,
                            "DownloadManager STATUS_FAILED id=${entity.id} sysId=$sysId COLUMN_REASON=$reason msg=\"$message\" url=${entity.sourceUrl}"
                        )
                        downloadDao.updateSystemDownloadState(
                            id = entity.id,
                            downloadedBytes = bytesSoFar,
                            totalBytes = totalBytes,
                            status = DownloadStatus.FAILED.name,
                            errorMessage = message,
                            localFilePath = entity.localFilePath,
                            fileUri = entity.fileUri
                        )
                    }
                }
            }
        }

        systemItems.filter { it.systemDownloadId !in foundIds }.forEach { missing ->
            Log.w(TAG, "DownloadManager entry missing for id=${missing.id} sysId=${missing.systemDownloadId}")
            downloadDao.updateSystemDownloadState(
                id = missing.id,
                downloadedBytes = missing.downloadedBytes,
                totalBytes = missing.totalBytes,
                status = DownloadStatus.FAILED.name,
                errorMessage = "Download was cancelled or removed from Android Download Manager.",
                localFilePath = missing.localFilePath,
                fileUri = missing.fileUri
            )
        }

        return downloadDao.getActiveDownloads().isNotEmpty()
    }

    companion object {
        private const val TAG = "SVTVDownload"

        fun formatDownloadManagerReason(reason: Int): String {
            return when (reason) {
                DownloadManager.ERROR_UNKNOWN ->
                    "Download failed due to an unknown transfer error (code $reason)."
                DownloadManager.ERROR_CANNOT_RESUME ->
                    "Android DownloadManager could not resume this stream (code $reason)."
                DownloadManager.ERROR_DEVICE_NOT_FOUND ->
                    "External Movies storage volume is not available (code $reason)."
                DownloadManager.ERROR_FILE_ALREADY_EXISTS ->
                    "Destination file already exists in Movies/SVTV (code $reason)."
                DownloadManager.ERROR_FILE_ERROR ->
                    "Storage write error while saving to Movies/SVTV (code $reason)."
                DownloadManager.ERROR_HTTP_DATA_ERROR ->
                    "Network or HTTP data error while transferring video (code $reason)."
                DownloadManager.ERROR_INSUFFICIENT_SPACE ->
                    "Insufficient storage space on device (code $reason)."
                DownloadManager.ERROR_TOO_MANY_REDIRECTS ->
                    "Too many HTTP redirects from stream host (code $reason)."
                DownloadManager.ERROR_UNHANDLED_HTTP_CODE ->
                    "Stream server returned an unhandled HTTP status code (code $reason)."
                403 ->
                    "Stream host refused access (HTTP 403)."
                404 ->
                    "Media file not found on stream host (HTTP 404)."
                410 ->
                    "Stream link expired or is no longer available (HTTP 410)."
                in 400..499 ->
                    "Stream host rejected download request (HTTP $reason)."
                in 500..599 ->
                    "Stream host server error (HTTP $reason)."
                else ->
                    "Android DownloadManager failed (COLUMN_REASON $reason)."
            }
        }
    }
}

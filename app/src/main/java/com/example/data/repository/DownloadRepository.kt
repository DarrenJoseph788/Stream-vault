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
import com.example.data.model.DownloadQuality
import com.example.data.model.SampleStreamCatalog
import com.example.data.remote.ArchiveClient
import com.example.ui.util.DownloadFilenameFormatter
import com.example.ui.util.StorageAccessHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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
    val quality: DownloadQuality = DownloadQuality.HD_720,
    val sourceUrl: String = "",
    val archiveIdentifier: String? = null
)

class DownloadRepository(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val settingsDataStore: SettingsDataStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadManager: DownloadManager? =
        context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private var pollingJob: Job? = null

    private val legacyDownloadsDir: File
        get() = File(context.filesDir, DOWNLOAD_SUBFOLDER)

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

    suspend fun autoDownload(request: DownloadRequest): String {
        val id = DownloadEntity.buildId(
            mediaType = request.mediaType,
            tmdbId = request.tmdbId,
            season = request.season,
            episode = request.episode,
            archiveIdentifier = request.archiveIdentifier
        )
        val existing = downloadDao.getById(id)
        if (existing?.downloadStatus == DownloadStatus.COMPLETED) {
            return "${request.title} is already saved in $DOWNLOAD_SUBFOLDER/"
        }
        if (existing?.downloadStatus == DownloadStatus.DOWNLOADING ||
            existing?.downloadStatus == DownloadStatus.QUEUED
        ) {
            return "${request.title} is already downloading"
        }

        upsertQueuedRow(id, request)
        launchBackgroundDownload(id, request)
        return "Downloading ${request.title} to $DOWNLOAD_SUBFOLDER/"
    }

    private suspend fun upsertQueuedRow(id: String, request: DownloadRequest) {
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
                headersJson = "",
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

    private fun launchBackgroundDownload(id: String, request: DownloadRequest) {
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

    fun retryDownload(id: String) {
        scope.launch {
            val existing = downloadDao.getById(id) ?: return@launch
            val quality = DownloadQuality.entries.firstOrNull { it.label == existing.quality }
                ?: DownloadQuality.HD_720
            val archiveId = if (existing.mediaType == "archive" || existing.id.startsWith("archive_")) {
                existing.id.removePrefix("archive_")
            } else {
                null
            }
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
                archiveIdentifier = archiveId
            )
            upsertQueuedRow(id, request)
            launchBackgroundDownload(id, request)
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
            val active = downloadDao.getActiveDownloads()
            val allIds = active.mapNotNull { it.systemDownloadId.takeIf { sid -> sid > 0L } }
            if (allIds.isNotEmpty()) {
                runCatching { downloadManager?.remove(*allIds.toLongArray()) }
            }
            legacyDownloadsDir.takeIf { it.exists() }?.listFiles()?.forEach { it.delete() }
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?.let { File(it, DOWNLOAD_SUBFOLDER) }
                ?.takeIf { it.exists() }
                ?.listFiles()
                ?.forEach { it.delete() }
            downloadDao.clearAll()
        }
    }

    private suspend fun enqueueSystemDownload(id: String, request: DownloadRequest) {
        val archiveId = request.archiveIdentifier?.takeIf { it.isNotBlank() }
        val resolvedUrl = when {
            isDirectMp4Url(request.sourceUrl) -> request.sourceUrl.trim()
            archiveId != null -> {
                val resolved = ArchiveClient.fetchMovieWithMp4(archiveId)
                val movie = resolved.getOrNull()
                if (movie == null) {
                    val errorMsg = resolved.exceptionOrNull()?.message
                        ?: "No playable MP4 file found on Archive.org."
                    markFailed(id, request, "", errorMsg)
                    return
                }
                movie.mp4Url
            }
            else -> {
                markFailed(
                    id = id,
                    request = request,
                    sourceUrl = "",
                    errorMessage = "Only direct .mp4 URLs from Archive.org or sample MP4 are supported."
                )
                return
            }
        }

        val existing = downloadDao.getById(id)
        if (existing != null && existing.systemDownloadId > 0L) {
            runCatching { downloadManager?.remove(existing.systemDownloadId) }
        }
        if (existing?.localFilePath?.isNotBlank() == true) {
            runCatching { File(existing.localFilePath).takeIf { it.exists() }?.delete() }
        }

        val dm = downloadManager
        if (dm == null) {
            markFailed(
                id = id,
                request = request,
                sourceUrl = resolvedUrl,
                errorMessage = "Android DownloadManager service is unavailable on this device."
            )
            return
        }

        val fileName = resolveOutputFilename(request, resolvedUrl)
        val subPath = "$DOWNLOAD_SUBFOLDER/$fileName"

        try {
            val dmRequest = DownloadManager.Request(Uri.parse(resolvedUrl)).apply {
                setTitle(request.title.ifBlank { fileName })
                setDescription("$DOWNLOAD_SUBFOLDER/$fileName")
                setMimeType("video/mp4")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
            }

            val plannedPath = configureDestination(dmRequest, subPath, fileName)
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
                    headersJson = "",
                    localFilePath = plannedPath,
                    fileUri = "",
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    status = DownloadStatus.QUEUED.name,
                    errorMessage = null,
                    systemDownloadId = systemId
                )
            )
            ensurePollingLoop()
        } catch (e: Exception) {
            Log.e(TAG, "Exception queuing DownloadManager for id=$id url=$resolvedUrl", e)
            markFailed(
                id = id,
                request = request,
                sourceUrl = resolvedUrl,
                errorMessage = e.localizedMessage ?: "Failed to queue download in Android DownloadManager."
            )
        }
    }

    private suspend fun markFailed(
        id: String,
        request: DownloadRequest,
        sourceUrl: String,
        errorMessage: String
    ) {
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
                sourceUrl = sourceUrl,
                headersJson = "",
                localFilePath = "",
                fileUri = "",
                downloadedBytes = 0L,
                totalBytes = 0L,
                status = DownloadStatus.FAILED.name,
                errorMessage = errorMessage,
                systemDownloadId = -1L
            )
        )
    }

    private fun resolveOutputFilename(request: DownloadRequest, resolvedUrl: String): String {
        val archiveId = request.archiveIdentifier?.takeIf { it.isNotBlank() }
        return when {
            archiveId != null -> DownloadFilenameFormatter.formatArchiveFilename(archiveId)
            resolvedUrl == SampleStreamCatalog.DEFAULT_SAMPLE_MP4 ->
                SampleStreamCatalog.DEFAULT_SAMPLE_FILENAME
            else -> DownloadFilenameFormatter.format(
                mediaType = request.mediaType,
                title = request.title,
                releaseYear = request.releaseYear,
                season = request.season,
                episode = request.episode,
                quality = request.quality
            )
        }
    }

    private fun configureDestination(
        dmRequest: DownloadManager.Request,
        subPath: String,
        fileName: String
    ): String {
        val canWritePublicDownloads =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
                StorageAccessHelper.hasLegacyWritePermission(context)

        if (canWritePublicDownloads) {
            val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val targetSubdirFile = File(publicDir, subPath)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                runCatching {
                    targetSubdirFile.parentFile?.mkdirs()
                    if (targetSubdirFile.exists()) targetSubdirFile.delete()
                }
            }
            try {
                dmRequest.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, subPath)
                return targetSubdirFile.absolutePath
            } catch (subDirError: Exception) {
                Log.w(TAG, "Public $subPath destination failed, trying Downloads root: ${subDirError.message}")
                try {
                    dmRequest.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                    return File(publicDir, fileName).absolutePath
                } catch (rootError: Exception) {
                    Log.w(TAG, "Public Downloads root failed, falling back to app external Downloads: ${rootError.message}")
                }
            }
        }

        val appDownloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        val fallbackTarget = File(appDownloadsDir, subPath)
        fallbackTarget.parentFile?.mkdirs()
        if (fallbackTarget.exists()) fallbackTarget.delete()
        dmRequest.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, subPath)
        return fallbackTarget.absolutePath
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
                        val exportName = entity.localFilePath.substringAfterLast('/', "")
                            .takeIf { it.endsWith(".mp4", ignoreCase = true) }
                            ?: if (entity.mediaType == "archive") {
                                DownloadFilenameFormatter.formatArchiveFilename(entity.id.removePrefix("archive_"))
                            } else {
                                DownloadFilenameFormatter.format(
                                    mediaType = entity.mediaType,
                                    title = entity.title,
                                    releaseYear = entity.releaseYear,
                                    season = entity.season,
                                    episode = entity.episode
                                )
                            }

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
        const val DOWNLOAD_SUBFOLDER = "StreamVaultDownloads"

        fun isDirectMp4Url(rawUrl: String?): Boolean {
            val trimmed = rawUrl.orEmpty().trim()
            if (!trimmed.startsWith("https://", ignoreCase = true) &&
                !trimmed.startsWith("http://", ignoreCase = true)
            ) {
                return false
            }
            val pathWithoutQuery = trimmed.substringBefore('?').substringBefore('#')
            return pathWithoutQuery.endsWith(".mp4", ignoreCase = true)
        }

        fun formatDownloadManagerReason(reason: Int): String {
            return when (reason) {
                DownloadManager.ERROR_UNKNOWN ->
                    "Download failed due to an unknown transfer error (code $reason)."
                DownloadManager.ERROR_CANNOT_RESUME ->
                    "Android DownloadManager could not resume this stream (code $reason)."
                DownloadManager.ERROR_DEVICE_NOT_FOUND ->
                    "External Downloads storage volume is not available (code $reason)."
                DownloadManager.ERROR_FILE_ALREADY_EXISTS ->
                    "Destination file already exists in $DOWNLOAD_SUBFOLDER (code $reason)."
                DownloadManager.ERROR_FILE_ERROR ->
                    "Storage write error while saving to $DOWNLOAD_SUBFOLDER (code $reason)."
                DownloadManager.ERROR_HTTP_DATA_ERROR ->
                    "Network or HTTP data error while transferring MP4 video (code $reason)."
                DownloadManager.ERROR_INSUFFICIENT_SPACE ->
                    "Insufficient storage space on device (code $reason)."
                DownloadManager.ERROR_TOO_MANY_REDIRECTS ->
                    "Too many HTTP redirects from media host (code $reason)."
                DownloadManager.ERROR_UNHANDLED_HTTP_CODE ->
                    "Media server returned an unhandled HTTP status code (code $reason)."
                403 ->
                    "Media host refused access (HTTP 403)."
                404 ->
                    "MP4 file not found on host (HTTP 404)."
                410 ->
                    "Media link expired or is no longer available (HTTP 410)."
                in 400..499 ->
                    "Media host rejected download request (HTTP $reason)."
                in 500..599 ->
                    "Media host server error (HTTP $reason)."
                else ->
                    "Android DownloadManager failed (COLUMN_REASON $reason)."
            }
        }
    }
}

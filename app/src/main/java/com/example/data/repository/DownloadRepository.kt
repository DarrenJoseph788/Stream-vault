package com.example.data.repository

import android.app.DownloadManager
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadStatus
import com.example.data.local.SettingsDataStore
import com.example.data.model.CustomHeaderConfig
import com.example.data.model.DownloadQuality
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

data class DownloadRequest(
    val tmdbId: Int,
    val mediaType: String,
    val title: String,
    val posterPath: String?,
    val backdropPath: String?,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    val quality: DownloadQuality,
    val sourceUrl: String,
    val customHeaders: CustomHeaderConfig = CustomHeaderConfig()
)

class DownloadRepository(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val settingsDataStore: SettingsDataStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadManager: DownloadManager? =
        context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager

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

    fun startDownload(request: DownloadRequest): String {
        val id = DownloadEntity.buildId(
            mediaType = request.mediaType,
            tmdbId = request.tmdbId,
            season = request.season,
            episode = request.episode
        )
        scope.launch {
            enqueueSystemDownload(id, request)
            ensurePollingLoop()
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
                enqueueSystemDownload(id, req)
            }
            ensurePollingLoop()
        }
        return requests.size
    }

    fun retryDownload(id: String) {
        scope.launch {
            val existing = downloadDao.getById(id) ?: return@launch
            val quality = DownloadQuality.entries.firstOrNull { it.label == existing.quality }
                ?: DownloadQuality.HD_720
            val headers = CustomHeaderConfig.fromJsonString(existing.headersJson)
            enqueueSystemDownload(
                id = id,
                request = DownloadRequest(
                    tmdbId = existing.tmdbId,
                    mediaType = existing.mediaType,
                    title = existing.title,
                    posterPath = existing.posterPath,
                    backdropPath = existing.backdropPath,
                    season = existing.season,
                    episode = existing.episode,
                    episodeTitle = existing.episodeTitle,
                    quality = quality,
                    sourceUrl = existing.sourceUrl,
                    customHeaders = headers
                )
            )
            ensurePollingLoop()
        }
    }

    fun resumeDownload(id: String) = retryDownload(id)

    fun pauseDownload(id: String) {
        // Android's public DownloadManager manages pause/network retries internally; cancelling removes it.
        deleteDownload(id)
    }

    fun deleteDownload(id: String) {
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
        scope.launch {
            val all = downloadDao.getActiveDownloads()
            val allIds = all.mapNotNull { it.systemDownloadId.takeIf { sid -> sid > 0L } }
            if (allIds.isNotEmpty()) {
                runCatching { downloadManager?.remove(*allIds.toLongArray()) }
            }
            legacyDownloadsDir.takeIf { it.exists() }?.listFiles()?.forEach { it.delete() }
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?.let { File(it, "SVTV") }
                ?.takeIf { it.exists() }
                ?.listFiles()
                ?.forEach { it.delete() }
            downloadDao.clearAll()
        }
    }

    private suspend fun enqueueSystemDownload(id: String, request: DownloadRequest) {
        val trimmedUrl = request.sourceUrl.trim()
        val headersJson = request.customHeaders.toJsonString()
        val existing = downloadDao.getById(id)
        if (existing != null && existing.systemDownloadId > 0L) {
            runCatching { downloadManager?.remove(existing.systemDownloadId) }
        }

        if (!trimmedUrl.startsWith("http://") && !trimmedUrl.startsWith("https://")) {
            downloadDao.upsert(
                DownloadEntity(
                    id = id,
                    tmdbId = request.tmdbId,
                    mediaType = request.mediaType,
                    title = request.title,
                    posterPath = request.posterPath,
                    backdropPath = request.backdropPath,
                    season = request.season,
                    episode = request.episode,
                    episodeTitle = request.episodeTitle,
                    quality = request.quality.label,
                    sourceUrl = trimmedUrl,
                    headersJson = headersJson,
                    localFilePath = "",
                    fileUri = "",
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    status = DownloadStatus.FAILED.name,
                    errorMessage = "Invalid URL: must start with http:// or https:// and point to a direct MP4 stream.",
                    systemDownloadId = -1L
                )
            )
            return
        }

        val dm = downloadManager
        if (dm == null) {
            downloadDao.upsert(
                DownloadEntity(
                    id = id,
                    tmdbId = request.tmdbId,
                    mediaType = request.mediaType,
                    title = request.title,
                    posterPath = request.posterPath,
                    backdropPath = request.backdropPath,
                    season = request.season,
                    episode = request.episode,
                    episodeTitle = request.episodeTitle,
                    quality = request.quality.label,
                    sourceUrl = trimmedUrl,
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

        val safeBaseName = id.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val fileName = "$safeBaseName.mp4"
        val subPath = "SVTV/$fileName"
        val notificationTitle = if (request.mediaType == "tv" && request.season != null && request.episode != null) {
            val s = request.season.toString().padStart(2, '0')
            val e = request.episode.toString().padStart(2, '0')
            "${request.title} · S${s}E${e}"
        } else {
            request.title
        }

        try {
            val dmRequest = DownloadManager.Request(Uri.parse(trimmedUrl)).apply {
                setTitle(notificationTitle)
                setDescription("SVTV · ${request.quality.label}")
                setMimeType("video/mp4")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
                request.customHeaders.toHeaderMap().forEach { (key, value) ->
                    addRequestHeader(key, value)
                }
            }

            var plannedPath = ""
            val canWritePublicDownloads =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
                    StorageAccessHelper.hasLegacyWritePermission(context)

            if (canWritePublicDownloads) {
                try {
                    dmRequest.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, subPath)
                    plannedPath = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        subPath
                    ).absolutePath
                } catch (_: Exception) {
                    val fallbackDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    val target = File(fallbackDir, subPath)
                    target.parentFile?.mkdirs()
                    if (target.exists()) target.delete()
                    dmRequest.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, subPath)
                    plannedPath = target.absolutePath
                }
            } else {
                val appDownloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                val target = File(appDownloadsDir, subPath)
                target.parentFile?.mkdirs()
                if (target.exists()) target.delete()
                dmRequest.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, subPath)
                plannedPath = target.absolutePath
            }

            val systemId = dm.enqueue(dmRequest)
            downloadDao.upsert(
                DownloadEntity(
                    id = id,
                    tmdbId = request.tmdbId,
                    mediaType = request.mediaType,
                    title = request.title,
                    posterPath = request.posterPath,
                    backdropPath = request.backdropPath,
                    season = request.season,
                    episode = request.episode,
                    episodeTitle = request.episodeTitle,
                    quality = request.quality.label,
                    sourceUrl = trimmedUrl,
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
            downloadDao.upsert(
                DownloadEntity(
                    id = id,
                    tmdbId = request.tmdbId,
                    mediaType = request.mediaType,
                    title = request.title,
                    posterPath = request.posterPath,
                    backdropPath = request.backdropPath,
                    season = request.season,
                    episode = request.episode,
                    episodeTitle = request.episodeTitle,
                    quality = request.quality.label,
                    sourceUrl = trimmedUrl,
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
                        val safeName = "${entity.id.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.mp4"
                        val exportedUri = StorageAccessHelper.exportToGrantedFolder(
                            context = context,
                            savedUri = grantedFolderUri,
                            sourceUriString = resolvedUri,
                            sourceFilePath = resolvedPath,
                            fileName = safeName
                        )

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
                        downloadDao.updateSystemDownloadState(
                            id = entity.id,
                            downloadedBytes = bytesSoFar,
                            totalBytes = totalBytes,
                            status = DownloadStatus.FAILED.name,
                            errorMessage = mapDownloadManagerError(reason),
                            localFilePath = entity.localFilePath,
                            fileUri = entity.fileUri
                        )
                    }
                }
            }
        }

        // Handle downloads removed externally from system Downloads app
        systemItems.filter { it.systemDownloadId !in foundIds }.forEach { missing ->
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

    private fun mapDownloadManagerError(reason: Int): String {
        return when (reason) {
            DownloadManager.ERROR_CANNOT_RESUME -> "Android DownloadManager could not resume this stream."
            DownloadManager.ERROR_DEVICE_NOT_FOUND -> "Storage volume not available for download."
            DownloadManager.ERROR_FILE_ALREADY_EXISTS -> "Destination file already exists."
            DownloadManager.ERROR_FILE_ERROR -> "Storage write error while saving file."
            DownloadManager.ERROR_HTTP_DATA_ERROR -> "HTTP data error while streaming MP4."
            DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Insufficient storage space on device."
            DownloadManager.ERROR_TOO_MANY_REDIRECTS -> "Too many HTTP redirects from stream host."
            DownloadManager.ERROR_UNHANDLED_HTTP_CODE -> "Server returned an unexpected HTTP status code."
            in 400..599 -> "HTTP $reason from stream host — check URL or custom Referer/User-Agent headers."
            else -> "Android DownloadManager failed (code $reason)."
        }
    }
}

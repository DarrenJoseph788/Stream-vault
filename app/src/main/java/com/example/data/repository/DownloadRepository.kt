package com.example.data.repository

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadStatus
import com.example.data.local.SettingsDataStore
import com.example.data.model.CustomHeaderConfig
import com.example.data.model.DownloadQuality
import com.example.data.model.SampleStreamCatalog
import com.example.data.remote.DirectMediaResolver
import com.example.data.remote.MediaStreamResolver
import com.example.data.remote.StreamKind
import com.example.data.remote.StreamResolutionResult
import com.example.data.remote.TmdbClient
import com.example.ui.util.DownloadFilenameFormatter
import com.example.ui.util.StorageAccessHelper
import com.streamvault.downloads.DownloadOutcome
import com.streamvault.downloads.JellyfinConfig as StreamVaultJellyfinConfig
import com.streamvault.downloads.JellyfinDownloadManager
import com.streamvault.downloads.MediaDownloadRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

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
    val sourceUrl: String = ""
)

class DownloadRepository(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val settingsDataStore: SettingsDataStore,
    private val streamResolver: MediaStreamResolver,
    private val directMediaResolver: DirectMediaResolver = DirectMediaResolver(),
    private val jellyfinDownloadManager: JellyfinDownloadManager = JellyfinDownloadManager(context.applicationContext)
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val hlsDownloader = HlsMediaDownloader(context.applicationContext)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val directDownloadClient: OkHttpClient = TmdbClient.downloadOkHttp.newBuilder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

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
            // Any in-flight download from a previous process session is no longer running in memory.
            val staleActive = downloadDao.getActiveDownloads()
            staleActive.forEach { stale ->
                if (!activeJobs.containsKey(stale.id)) {
                    downloadDao.updateProgress(
                        id = stale.id,
                        downloadedBytes = stale.downloadedBytes,
                        totalBytes = stale.totalBytes,
                        status = DownloadStatus.FAILED.name,
                        errorMessage = "Download interrupted. Tap Retry to download again."
                    )
                }
            }
        }
    }

    fun observeDownload(id: String): Flow<DownloadEntity?> = downloadDao.observeById(id)

    suspend fun autoDownload(request: DownloadRequest): String {
        val id = DownloadEntity.buildId(
            mediaType = request.mediaType,
            tmdbId = request.tmdbId,
            season = request.season,
            episode = request.episode
        )
        val existing = downloadDao.getById(id)
        if (existing?.downloadStatus == DownloadStatus.COMPLETED) {
            return "${request.title} is already saved in Movies/$DOWNLOAD_SUBFOLDER/"
        }
        if (existing?.downloadStatus == DownloadStatus.DOWNLOADING ||
            existing?.downloadStatus == DownloadStatus.QUEUED
        ) {
            return "${request.title} is already downloading"
        }

        upsertQueuedRow(id, request, "Resolving direct stream for ${request.title}…")
        launchBackgroundDownload(id, request)
        return "Downloading ${request.title} to Movies/$DOWNLOAD_SUBFOLDER/"
    }

    private suspend fun upsertQueuedRow(
        id: String,
        request: DownloadRequest,
        statusNote: String? = null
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
                sourceUrl = request.sourceUrl,
                headersJson = "",
                localFilePath = "",
                fileUri = "",
                downloadedBytes = 0L,
                totalBytes = 0L,
                status = DownloadStatus.QUEUED.name,
                errorMessage = statusNote,
                systemDownloadId = -1L
            )
        )
    }

    private fun launchBackgroundDownload(id: String, request: DownloadRequest) {
        activeJobs.remove(id)?.cancel()
        val job = scope.launch {
            try {
                resolveAndDownload(id, request)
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
            val isJellyfinUrl = existing.sourceUrl.contains("/Items/", ignoreCase = true) &&
                existing.sourceUrl.substringBefore('?').endsWith("/Download", ignoreCase = true)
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
                sourceUrl = existing.sourceUrl
                    .takeIf { !isJellyfinUrl && MediaStreamResolver.isValidDirectMediaUrl(it) }
                    .orEmpty()
            )
            upsertQueuedRow(id, request, "Re-resolving stream for ${request.title}…")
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
                if (existing.fileUri.startsWith("content://", ignoreCase = true)) {
                    StorageAccessHelper.deleteDocumentIfExists(context, existing.fileUri)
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
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        scope.launch {
            val all = downloadDao.getAllDownloads().first()
            all.forEach { item ->
                if (item.fileUri.startsWith("content://", ignoreCase = true)) {
                    StorageAccessHelper.deleteDocumentIfExists(context, item.fileUri)
                }
                if (item.localFilePath.isNotBlank()) {
                    runCatching { File(item.localFilePath).takeIf { it.exists() }?.delete() }
                }
            }
            legacyDownloadsDir.takeIf { it.exists() }?.listFiles()?.forEach { it.delete() }
            context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?.let { File(it, DOWNLOAD_SUBFOLDER) }
                ?.takeIf { it.exists() }
                ?.listFiles()
                ?.forEach { it.delete() }
            downloadDao.clearAll()
        }
    }

    private suspend fun resolveAndDownload(id: String, request: DownloadRequest) {
        val preferredServer = settingsDataStore.preferredServerFlow.first()
        val grantedTreeUri = settingsDataStore.storageFolderUriFlow.first()
        val safMoviesTreeUri = if (StorageAccessHelper.hasPersistedSafGrant(context, grantedTreeUri)) {
            runCatching { Uri.parse(grantedTreeUri) }.getOrNull()
        } else {
            null
        }

        var jellyfinErrorReason: String? = null
        if (request.sourceUrl.isBlank()) {
            val jfSettings = settingsDataStore.jellyfinConfigFlow.first()
            val canTryJellyfin = jfSettings.serverUrl.isNotBlank() &&
                jfSettings.apiKey.isNotBlank() &&
                safMoviesTreeUri != null

            if (canTryJellyfin) {
                downloadDao.updateProgress(
                    id = id,
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    status = DownloadStatus.DOWNLOADING.name,
                    errorMessage = null
                )
                var lastProgressUpdateMs = 0L
                val jellyfinFinished = java.util.concurrent.atomic.AtomicBoolean(false)
                val outcome = jellyfinDownloadManager.downloadMedia(
                    requestItem = MediaDownloadRequest(
                        title = request.title,
                        year = DownloadFilenameFormatter.extractYear(request.releaseYear).ifBlank { null },
                        season = request.season,
                        episode = request.episode,
                        quality = request.quality.label.substringBefore(" ").ifBlank { "720p" },
                        tmdbId = request.tmdbId.toString(),
                        isSeries = request.mediaType.equals("tv", ignoreCase = true),
                        fallbackDirectUrl = null
                    ),
                    moviesTreeUri = safMoviesTreeUri,
                    jellyfinConfig = StreamVaultJellyfinConfig(
                        serverUrl = jfSettings.serverUrl,
                        apiKey = jfSettings.apiKey
                    ),
                    onProgress = { downloaded, total ->
                        val now = System.currentTimeMillis()
                        if (!jellyfinFinished.get() && now - lastProgressUpdateMs >= 250L) {
                            lastProgressUpdateMs = now
                            scope.launch {
                                if (!jellyfinFinished.get()) {
                                    downloadDao.updateProgress(
                                        id = id,
                                        downloadedBytes = downloaded,
                                        totalBytes = total.coerceAtLeast(0L),
                                        status = DownloadStatus.DOWNLOADING.name,
                                        errorMessage = null
                                    )
                                }
                            }
                        }
                    }
                )
                jellyfinFinished.set(true)

                when (outcome) {
                    is DownloadOutcome.Success -> {
                        val publicMovies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                        val displayPath = File(File(publicMovies, DOWNLOAD_SUBFOLDER), outcome.fileName).absolutePath
                        downloadDao.updateSystemDownloadState(
                            id = id,
                            downloadedBytes = outcome.bytesWritten,
                            totalBytes = outcome.bytesWritten,
                            status = DownloadStatus.COMPLETED.name,
                            errorMessage = null,
                            localFilePath = displayPath,
                            fileUri = outcome.uri.toString()
                        )
                        return
                    }
                    is DownloadOutcome.Error -> {
                        jellyfinErrorReason = outcome.message
                    }
                    is DownloadOutcome.Unavailable -> Unit
                }
            }
        }

        val resolution = if (request.sourceUrl == SampleStreamCatalog.DEFAULT_SAMPLE_MP4) {
            StreamResolutionResult.Success(
                streamUrl = SampleStreamCatalog.DEFAULT_SAMPLE_MP4,
                kind = StreamKind.DIRECT_VIDEO,
                headers = CustomHeaderConfig(
                    referer = "",
                    userAgent = CustomHeaderConfig.MOBILE_CHROME_UA
                ),
                server = preferredServer
            )
        } else {
            val isMovieDownload = !request.mediaType.equals("tv", ignoreCase = true)
            val directMatch = if (isMovieDownload && request.sourceUrl.isBlank()) {
                try {
                    directMediaResolver.resolveDirectDownload(
                        tmdbId = request.tmdbId,
                        mediaType = request.mediaType,
                        title = request.title,
                        releaseYear = request.releaseYear
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    null
                }
            } else {
                null
            }

            if (directMatch != null) {
                StreamResolutionResult.Success(
                    streamUrl = directMatch.streamUrl,
                    kind = directMatch.kind,
                    headers = directMatch.headers,
                    server = preferredServer
                )
            } else {
                val resolvedFallback = try {
                    streamResolver.resolveStream(
                        mediaType = request.mediaType,
                        tmdbId = request.tmdbId,
                        season = request.season,
                        episode = request.episode,
                        preferredServer = preferredServer,
                        directOverrideUrl = request.sourceUrl
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    StreamResolutionResult.Unavailable(
                        StreamResolutionResult.DEFAULT_UNAVAILABLE_MESSAGE
                    )
                }

                if (resolvedFallback is StreamResolutionResult.Unavailable &&
                    isMovieDownload &&
                    request.sourceUrl.isNotBlank()
                ) {
                    val secondaryDirectMatch = try {
                        directMediaResolver.resolveDirectDownload(
                            tmdbId = request.tmdbId,
                            mediaType = request.mediaType,
                            title = request.title,
                            releaseYear = request.releaseYear
                        )
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        null
                    }
                    if (secondaryDirectMatch != null) {
                        StreamResolutionResult.Success(
                            streamUrl = secondaryDirectMatch.streamUrl,
                            kind = secondaryDirectMatch.kind,
                            headers = secondaryDirectMatch.headers,
                            server = preferredServer
                        )
                    } else {
                        resolvedFallback
                    }
                } else {
                    resolvedFallback
                }
            }
        }

        when (resolution) {
            is StreamResolutionResult.Unavailable -> {
                markFailed(
                    id = id,
                    request = request,
                    sourceUrl = "",
                    errorMessage = jellyfinErrorReason ?: resolution.reason
                )
            }
            is StreamResolutionResult.Success -> {
                val fileName = resolveOutputFilename(
                    request = request,
                    resolvedUrl = resolution.streamUrl
                )
                if (resolution.kind == StreamKind.HLS_MANIFEST) {
                    runHlsDownload(id, request, resolution, fileName)
                } else {
                    downloadDirectMp4WithOkHttp(
                        id = id,
                        request = request,
                        resolution = resolution,
                        initialFileName = fileName
                    )
                }
            }
        }
    }

    private suspend fun runHlsDownload(
        id: String,
        request: DownloadRequest,
        resolution: StreamResolutionResult.Success,
        fileName: String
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
                sourceUrl = resolution.streamUrl,
                headersJson = resolution.headers.toJson(),
                localFilePath = "",
                fileUri = "",
                downloadedBytes = 0L,
                totalBytes = 0L,
                status = DownloadStatus.DOWNLOADING.name,
                errorMessage = "Downloading HLS stream via ${resolution.server.label}…",
                systemDownloadId = -1L
            )
        )

        val grantedTree = settingsDataStore.storageFolderUriFlow.first()
        val outcome = hlsDownloader.downloadHlsToMoviesMp4(
            hlsUrl = resolution.streamUrl,
            headers = resolution.headers,
            outputFileName = fileName,
            grantedSafTreeUri = grantedTree,
            onProgress = { downloaded, total ->
                downloadDao.updateProgress(
                    id = id,
                    downloadedBytes = downloaded,
                    totalBytes = total,
                    status = DownloadStatus.DOWNLOADING.name,
                    errorMessage = null
                )
            }
        )

        outcome.fold(
            onSuccess = { saved ->
                downloadDao.updateSystemDownloadState(
                    id = id,
                    downloadedBytes = saved.totalBytes,
                    totalBytes = saved.totalBytes,
                    status = DownloadStatus.COMPLETED.name,
                    errorMessage = null,
                    localFilePath = saved.localFilePath,
                    fileUri = saved.fileUri
                )
            },
            onFailure = { err ->
                markFailed(
                    id = id,
                    request = request,
                    sourceUrl = resolution.streamUrl,
                    errorMessage = err.localizedMessage ?: "Failed to download HLS stream."
                )
            }
        )
    }

    private interface OutputSink {
        val fileUri: String
        val displayPath: String
        fun openOutputStream(): OutputStream
        fun finalizeSuccess()
        fun cleanupPartial()
    }

    private fun openDestinationSink(fileName: String, grantedTreeUri: String): OutputSink? {
        // 1. User-granted SAF directory -> Movies/SVTV/<fileName> via DocumentFile
        if (StorageAccessHelper.hasPersistedSafGrant(context, grantedTreeUri)) {
            val safDoc = StorageAccessHelper.createSvtvMp4Document(context, grantedTreeUri, fileName)
            if (safDoc != null) {
                val publicMovies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                val plannedDisplayPath = File(File(publicMovies, DOWNLOAD_SUBFOLDER), fileName).absolutePath
                return object : OutputSink {
                    override val fileUri: String = safDoc.uri.toString()
                    override val displayPath: String = plannedDisplayPath

                    override fun openOutputStream(): OutputStream {
                        return context.contentResolver.openOutputStream(safDoc.uri, "w")
                            ?: context.contentResolver.openOutputStream(safDoc.uri)
                            ?: throw IllegalStateException("Unable to open SAF output stream for $fileName")
                    }

                    override fun finalizeSuccess() = Unit

                    override fun cleanupPartial() {
                        runCatching { safDoc.delete() }
                    }
                }
            }
        }

        // 2. MediaStore Videos (Android 10+) -> Movies/SVTV/<fileName>
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val mimeType = StorageAccessHelper.videoMimeTypeForFileName(fileName)
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, mimeType)
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$DOWNLOAD_SUBFOLDER")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val insertedUri = runCatching { resolver.insert(collection, values) }.getOrNull()
            if (insertedUri != null) {
                val publicMovies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                val plannedDisplayPath = File(File(publicMovies, DOWNLOAD_SUBFOLDER), fileName).absolutePath
                return object : OutputSink {
                    override val fileUri: String = insertedUri.toString()
                    override val displayPath: String = plannedDisplayPath

                    override fun openOutputStream(): OutputStream {
                        return resolver.openOutputStream(insertedUri, "w")
                            ?: resolver.openOutputStream(insertedUri)
                            ?: throw IllegalStateException("Unable to open MediaStore output stream for $fileName")
                    }

                    override fun finalizeSuccess() {
                        val doneValues = ContentValues().apply {
                            put(MediaStore.Video.Media.IS_PENDING, 0)
                        }
                        runCatching { resolver.update(insertedUri, doneValues, null, null) }
                    }

                    override fun cleanupPartial() {
                        runCatching { resolver.delete(insertedUri, null, null) }
                    }
                }
            }
        }

        // 3. Legacy public Movies/SVTV/ or app-external Movies/SVTV/ File fallback
        val publicSvtvDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            DOWNLOAD_SUBFOLDER
        )
        val canUsePublicFile = StorageAccessHelper.hasLegacyWritePermission(context) &&
            runCatching { (publicSvtvDir.exists() || publicSvtvDir.mkdirs()) && publicSvtvDir.canWrite() }
                .getOrDefault(false)

        val targetDir = if (canUsePublicFile) {
            publicSvtvDir
        } else {
            val appMovies = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: legacyDownloadsDir
            File(appMovies, DOWNLOAD_SUBFOLDER).apply { mkdirs() }
        }
        val destFile = File(targetDir, fileName)
        if (destFile.exists()) {
            destFile.delete()
        }

        return object : OutputSink {
            override val fileUri: String = Uri.fromFile(destFile).toString()
            override val displayPath: String = destFile.absolutePath

            override fun openOutputStream(): OutputStream = FileOutputStream(destFile)

            override fun finalizeSuccess() {
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(destFile.absolutePath),
                    arrayOf(StorageAccessHelper.videoMimeTypeForFileName(fileName)),
                    null
                )
            }

            override fun cleanupPartial() {
                runCatching { destFile.delete() }
            }
        }
    }

    private fun executeDirectRequestWithHeaders(
        url: String,
        headers: CustomHeaderConfig
    ): Response {
        val headerMap = headers.toHeaderMap().toMutableMap()
        if (headerMap["User-Agent"].isNullOrBlank()) {
            headerMap["User-Agent"] = CustomHeaderConfig.MOBILE_CHROME_UA
        }

        fun buildRequest(map: Map<String, String>): Request {
            val builder = Request.Builder().url(url).get()
            map.forEach { (k, v) -> builder.header(k, v) }
            return builder.build()
        }

        val initialResponse = directDownloadClient.newCall(buildRequest(headerMap)).execute()
        if (initialResponse.code == 403 && headerMap.containsKey("Referer")) {
            initialResponse.close()
            val fallbackHeaders = mapOf("User-Agent" to CustomHeaderConfig.MOBILE_CHROME_UA)
            return directDownloadClient.newCall(buildRequest(fallbackHeaders)).execute()
        }
        return initialResponse
    }

    private suspend fun downloadDirectMp4WithOkHttp(
        id: String,
        request: DownloadRequest,
        resolution: StreamResolutionResult.Success,
        initialFileName: String
    ) {
        val resolvedUrl = resolution.streamUrl
        val existing = downloadDao.getById(id)
        if (existing?.fileUri?.startsWith("content://", ignoreCase = true) == true) {
            StorageAccessHelper.deleteDocumentIfExists(context, existing.fileUri)
        }
        if (existing?.localFilePath?.isNotBlank() == true) {
            runCatching { File(existing.localFilePath).takeIf { it.exists() }?.delete() }
        }

        val grantedTreeUri = settingsDataStore.storageFolderUriFlow.first()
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
                headersJson = resolution.headers.toJson(),
                localFilePath = "",
                fileUri = "",
                downloadedBytes = 0L,
                totalBytes = 0L,
                status = DownloadStatus.DOWNLOADING.name,
                errorMessage = null,
                systemDownloadId = -1L
            )
        )

        var sink: OutputSink? = null
        try {
            val response = executeDirectRequestWithHeaders(resolvedUrl, resolution.headers)
            response.use { resp ->
                if (!resp.isSuccessful) {
                    val errorMsg = formatHttpFailureReason(resp.code, resp.message)
                    Log.w(TAG, "Direct OkHttp download failed HTTP ${resp.code} for $resolvedUrl")
                    markFailed(id, request, resolvedUrl, errorMsg)
                    return
                }

                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("text/html") ||
                    contentType.contains("application/json") ||
                    contentType.contains("application/xhtml")
                ) {
                    markFailed(
                        id = id,
                        request = request,
                        sourceUrl = resolvedUrl,
                        errorMessage = "Stream URL returned a webpage ($contentType) instead of a video file."
                    )
                    return
                }

                val body = resp.body
                if (body == null) {
                    markFailed(id, request, resolvedUrl, "Empty video response body from media server.")
                    return
                }

                val fileName = initialFileName
                val totalBytes = body.contentLength().coerceAtLeast(0L)
                sink = openDestinationSink(fileName, grantedTreeUri)
                val activeSink = sink
                if (activeSink == null) {
                    markFailed(
                        id = id,
                        request = request,
                        sourceUrl = resolvedUrl,
                        errorMessage = "Unable to create output file in Movies/$DOWNLOAD_SUBFOLDER/."
                    )
                    return
                }

                Log.i(TAG, "Streaming OkHttp download url=$resolvedUrl -> ${activeSink.fileUri} (size=$totalBytes)")

                var downloadedBytes = 0L
                var lastProgressUpdateMs = 0L
                val buffer = ByteArray(64 * 1024)

                body.byteStream().use { input ->
                    activeSink.openOutputStream().use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read

                            val now = System.currentTimeMillis()
                            if (now - lastProgressUpdateMs >= 250L) {
                                lastProgressUpdateMs = now
                                downloadDao.updateSystemDownloadState(
                                    id = id,
                                    downloadedBytes = downloadedBytes,
                                    totalBytes = totalBytes,
                                    status = DownloadStatus.DOWNLOADING.name,
                                    errorMessage = null,
                                    localFilePath = activeSink.displayPath,
                                    fileUri = activeSink.fileUri
                                )
                            }
                        }
                        output.flush()
                    }
                }

                if (downloadedBytes <= 0L) {
                    activeSink.cleanupPartial()
                    markFailed(id, request, resolvedUrl, "Downloaded video file was empty (0 B).")
                    return
                }

                activeSink.finalizeSuccess()
                val finalTotal = maxOf(totalBytes, downloadedBytes)
                downloadDao.updateSystemDownloadState(
                    id = id,
                    downloadedBytes = downloadedBytes,
                    totalBytes = finalTotal,
                    status = DownloadStatus.COMPLETED.name,
                    errorMessage = null,
                    localFilePath = activeSink.displayPath,
                    fileUri = activeSink.fileUri
                )
                Log.i(TAG, "Completed OkHttp download id=$id bytes=$downloadedBytes uri=${activeSink.fileUri}")
            }
        } catch (ce: CancellationException) {
            sink?.cleanupPartial()
            throw ce
        } catch (e: Exception) {
            sink?.cleanupPartial()
            Log.e(TAG, "Exception during OkHttp download id=$id url=$resolvedUrl", e)
            markFailed(
                id = id,
                request = request,
                sourceUrl = resolvedUrl,
                errorMessage = formatExceptionReason(e)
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

    private fun resolveOutputFilename(
        request: DownloadRequest,
        resolvedUrl: String
    ): String {
        if (resolvedUrl == SampleStreamCatalog.DEFAULT_SAMPLE_MP4) {
            return SampleStreamCatalog.DEFAULT_SAMPLE_FILENAME
        }
        return DownloadFilenameFormatter.format(
            mediaType = request.mediaType,
            title = request.title,
            releaseYear = request.releaseYear,
            season = request.season,
            episode = request.episode,
            quality = request.quality
        )
    }

    companion object {
        private const val TAG = "SVTVDownload"
        const val DOWNLOAD_SUBFOLDER = "SVTV"

        fun formatHttpFailureReason(httpCode: Int, httpMessage: String = ""): String {
            val detail = httpMessage.trim().takeIf { it.isNotEmpty() }?.let { " $it" }.orEmpty()
            return when (httpCode) {
                401 -> "Media host requires authorization (HTTP 401$detail)."
                403 -> "Media host refused access (HTTP 403$detail)."
                404 -> "Video file not found on host (HTTP 404$detail)."
                410 -> "Media link expired or is no longer available (HTTP 410$detail)."
                429 -> "Media host rate-limited this download (HTTP 429$detail)."
                in 400..499 -> "Media host rejected download request (HTTP $httpCode$detail)."
                in 500..599 -> "Media host server error (HTTP $httpCode$detail)."
                else -> "Download failed with HTTP $httpCode$detail."
            }
        }

        fun formatExceptionReason(throwable: Throwable): String {
            val simpleName = throwable::class.java.simpleName.ifBlank { "Exception" }
            val message = throwable.localizedMessage?.trim()?.takeIf { it.isNotEmpty() }
                ?: "Download failed"
            return "$simpleName: $message"
        }
    }
}

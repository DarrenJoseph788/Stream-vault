package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadStatus
import com.example.data.model.CustomHeaderConfig
import com.example.data.model.DownloadQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLException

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
    private val okHttpClient: OkHttpClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    val downloadsDir: File
        get() = File(context.filesDir, "StreamVaultDownloads").apply {
            if (!exists()) mkdirs()
        }

    val allDownloads: Flow<List<DownloadEntity>> = downloadDao.getAllDownloads()

    val totalStorageBytes: Flow<Long> = allDownloads.map { items ->
        val diskBytes = downloadsDir.listFiles()?.sumOf { it.length() } ?: 0L
        if (diskBytes > 0L) diskBytes else items.sumOf { it.downloadedBytes }
    }

    fun observeDownload(id: String): Flow<DownloadEntity?> = downloadDao.observeById(id)

    fun startDownload(request: DownloadRequest): String {
        val id = DownloadEntity.buildId(
            mediaType = request.mediaType,
            tmdbId = request.tmdbId,
            season = request.season,
            episode = request.episode
        )
        val trimmedUrl = request.sourceUrl.trim()
        val destFile = File(downloadsDir, "$id.mp4")
        val fileUri = Uri.fromFile(destFile).toString()
        val headersJson = request.customHeaders.toJsonString()

        activeJobs[id]?.cancel()

        val job = scope.launch {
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
                        localFilePath = destFile.absolutePath,
                        fileUri = fileUri,
                        downloadedBytes = 0L,
                        totalBytes = 0L,
                        status = DownloadStatus.FAILED.name,
                        errorMessage = "Invalid URL: must start with http:// or https:// and point to a direct MP4 stream."
                    )
                )
                return@launch
            }

            if (destFile.exists()) {
                destFile.delete()
            }

            val entity = DownloadEntity(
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
                localFilePath = destFile.absolutePath,
                fileUri = fileUri,
                downloadedBytes = 0L,
                totalBytes = 0L,
                status = DownloadStatus.DOWNLOADING.name
            )
            downloadDao.upsert(entity)
            executeStreamingDownload(
                id = id,
                url = trimmedUrl,
                customHeaders = request.customHeaders,
                destFile = destFile,
                resumeFromBytes = 0L
            )
        }
        activeJobs[id] = job
        return id
    }

    fun pauseDownload(id: String) {
        activeJobs.remove(id)?.cancel()
        scope.launch {
            val existing = downloadDao.getById(id) ?: return@launch
            val currentFileBytes = File(existing.localFilePath).takeIf { it.exists() }?.length()
                ?: existing.downloadedBytes
            downloadDao.updateProgress(
                id = id,
                downloadedBytes = currentFileBytes,
                totalBytes = existing.totalBytes,
                status = DownloadStatus.PAUSED.name,
                errorMessage = null
            )
        }
    }

    fun resumeDownload(id: String) {
        activeJobs[id]?.cancel()
        val job = scope.launch {
            val existing = downloadDao.getById(id) ?: return@launch
            val destFile = File(existing.localFilePath)
            val existingBytes = if (destFile.exists()) destFile.length() else 0L
            val headers = CustomHeaderConfig.fromJsonString(existing.headersJson)
            downloadDao.updateProgress(
                id = id,
                downloadedBytes = existingBytes,
                totalBytes = existing.totalBytes,
                status = DownloadStatus.DOWNLOADING.name,
                errorMessage = null
            )
            executeStreamingDownload(
                id = id,
                url = existing.sourceUrl,
                customHeaders = headers,
                destFile = destFile,
                resumeFromBytes = existingBytes
            )
        }
        activeJobs[id] = job
    }

    fun deleteDownload(id: String) {
        activeJobs.remove(id)?.cancel()
        scope.launch {
            val existing = downloadDao.getById(id)
            if (existing != null) {
                File(existing.localFilePath).takeIf { it.exists() }?.delete()
            } else {
                File(downloadsDir, "$id.mp4").takeIf { it.exists() }?.delete()
            }
            downloadDao.deleteById(id)
        }
    }

    fun clearAllDownloads() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        scope.launch {
            downloadsDir.listFiles()?.forEach { it.delete() }
            downloadDao.clearAll()
        }
    }

    private suspend fun executeStreamingDownload(
        id: String,
        url: String,
        customHeaders: CustomHeaderConfig,
        destFile: File,
        resumeFromBytes: Long
    ) {
        try {
            val requestBuilder = Request.Builder().url(url)
            customHeaders.toHeaderMap().forEach { (key, value) ->
                requestBuilder.header(key, value)
            }
            if (resumeFromBytes > 0L) {
                requestBuilder.header("Range", "bytes=$resumeFromBytes-")
            }

            val call = okHttpClient.newCall(requestBuilder.build())
            call.execute().use { response ->
                if (!response.isSuccessful && response.code != 206) {
                    val reason = formatHttpErrorMessage(response.code, response.message)
                    downloadDao.updateProgress(
                        id = id,
                        downloadedBytes = resumeFromBytes,
                        totalBytes = 0L,
                        status = DownloadStatus.FAILED.name,
                        errorMessage = reason
                    )
                    return
                }

                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("text/html") || contentType.contains("application/xhtml")) {
                    downloadDao.updateProgress(
                        id = id,
                        downloadedBytes = 0L,
                        totalBytes = 0L,
                        status = DownloadStatus.FAILED.name,
                        errorMessage = "Host returned HTML ($contentType) instead of a binary video stream. Use a direct .mp4 URL."
                    )
                    return
                }

                val body = response.body ?: run {
                    downloadDao.updateProgress(
                        id = id,
                        downloadedBytes = resumeFromBytes,
                        totalBytes = 0L,
                        status = DownloadStatus.FAILED.name,
                        errorMessage = "HTTP ${response.code}: Empty response body from host."
                    )
                    return
                }

                val isPartial = response.code == 206
                val appendMode = isPartial && resumeFromBytes > 0L
                val startingBytes = if (appendMode) resumeFromBytes else 0L
                val bodyLength = body.contentLength()
                val totalBytes = if (bodyLength > 0L) startingBytes + bodyLength else 0L

                destFile.parentFile?.mkdirs()

                body.byteStream().use { input ->
                    FileOutputStream(destFile, appendMode).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var bytesCopied = startingBytes
                        var lastEmitTime = 0L

                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            bytesCopied += read

                            val now = System.currentTimeMillis()
                            if (now - lastEmitTime >= 150L) {
                                lastEmitTime = now
                                downloadDao.updateProgress(
                                    id = id,
                                    downloadedBytes = bytesCopied,
                                    totalBytes = totalBytes,
                                    status = DownloadStatus.DOWNLOADING.name
                                )
                            }
                        }
                        output.flush()
                        val finalSize = destFile.length()
                        downloadDao.updateProgress(
                            id = id,
                            downloadedBytes = finalSize,
                            totalBytes = if (totalBytes > 0L) maxOf(totalBytes, finalSize) else finalSize,
                            status = DownloadStatus.COMPLETED.name,
                            errorMessage = null
                        )
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val currentBytes = if (destFile.exists()) destFile.length() else resumeFromBytes
            val detailedError = when (e) {
                is UnknownHostException -> "Network error: Host not found (${e.message}). Check URL or connectivity."
                is SocketTimeoutException -> "Connection timed out while downloading stream."
                is SSLException -> "TLS/SSL handshake failed: ${e.localizedMessage ?: "certificate rejected"}."
                is IllegalArgumentException -> "Invalid URL or custom header format: ${e.localizedMessage}"
                else -> e.localizedMessage ?: "Stream download failed."
            }
            downloadDao.updateProgress(
                id = id,
                downloadedBytes = currentBytes,
                totalBytes = 0L,
                status = DownloadStatus.FAILED.name,
                errorMessage = detailedError
            )
        } finally {
            activeJobs.remove(id)
        }
    }

    private fun formatHttpErrorMessage(code: Int, statusText: String): String {
        val label = statusText.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
        return when (code) {
            401 -> "HTTP 401 Unauthorized$label — host requires valid auth or Cookie header."
            403 -> "HTTP 403 Forbidden$label — stream host rejected request. Try adding Referer & User-Agent headers."
            404 -> "HTTP 404 Not Found$label — MP4 file does not exist or link expired."
            416 -> "HTTP 416 Range Not Satisfiable$label — try starting a fresh download."
            429 -> "HTTP 429 Too Many Requests$label — host rate-limited this download."
            in 500..599 -> "HTTP $code Server Error$label — stream host is temporarily unavailable."
            else -> "HTTP $code$label — host rejected the download request."
        }
    }
}

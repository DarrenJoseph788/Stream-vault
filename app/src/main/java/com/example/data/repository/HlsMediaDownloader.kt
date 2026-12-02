package com.example.data.repository

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExoPlayerAssetLoader
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.data.model.CustomHeaderConfig
import com.example.ui.util.StorageAccessHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

sealed class HlsDownloadResult {
    data class Success(
        val fileUri: String,
        val localFilePath: String,
        val totalBytes: Long
    ) : HlsDownloadResult()

    data class Failure(val reason: String) : HlsDownloadResult()
}

class HlsMediaDownloader(private val context: Context) {

    // Serialize Transformer runs so hardware codecs are never over-allocated
    private val exportMutex = Mutex()

    @OptIn(UnstableApi::class)
    suspend fun downloadToMoviesMp4(
        downloadId: String,
        hlsUrl: String,
        headers: CustomHeaderConfig,
        outputFileName: String,
        onProgress: suspend (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): HlsDownloadResult = exportMutex.withLock {
        val tempDir = File(context.cacheDir, "svtv_hls_tmp").apply { mkdirs() }
        val safeId = downloadId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val tempFile = File(tempDir, "${safeId}_${System.currentTimeMillis()}.mp4")
        if (tempFile.exists()) tempFile.delete()

        val resultDeferred = CompletableDeferred<Result<Unit>>()
        val mainHandler = Handler(Looper.getMainLooper())
        var transformerRef: Transformer? = null
        var progressRunnable: Runnable? = null
        val latestProgressPct = java.util.concurrent.atomic.AtomicInteger(0)

        try {
            withContext(Dispatchers.Main) {
                val headerMap = headers.toHeaderMap()
                    .filterKeys { !it.equals("User-Agent", ignoreCase = true) }

                val httpDataSourceFactory = DefaultHttpDataSource.Factory()
                    .setUserAgent(headers.userAgent.ifBlank { CustomHeaderConfig.MOBILE_CHROME_UA })
                    .setAllowCrossProtocolRedirects(true)
                    .setConnectTimeoutMs(15_000)
                    .setReadTimeoutMs(20_000)
                    .apply {
                        if (headerMap.isNotEmpty()) {
                            setDefaultRequestProperties(headerMap)
                        }
                    }

                val mediaSourceFactory = DefaultMediaSourceFactory(context)
                    .setDataSourceFactory(httpDataSourceFactory)

                val assetLoaderFactory = ExoPlayerAssetLoader.Factory(
                    context,
                    DefaultDecoderFactory.Builder(context).build(),
                    Clock.DEFAULT,
                    mediaSourceFactory
                )

                val transformer = Transformer.Builder(context)
                    .setAssetLoaderFactory(assetLoaderFactory)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            progressRunnable?.let { mainHandler.removeCallbacks(it) }
                            if (!resultDeferred.isCompleted) {
                                resultDeferred.complete(Result.success(Unit))
                            }
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            progressRunnable?.let { mainHandler.removeCallbacks(it) }
                            Log.e(
                                TAG,
                                "HLS export error [${exportException.errorCodeName}] for $hlsUrl: ${exportException.message}",
                                exportException
                            )
                            if (!resultDeferred.isCompleted) {
                                resultDeferred.complete(Result.failure(exportException))
                            }
                        }
                    })
                    .build()

                transformerRef = transformer

                val mediaItem = MediaItem.Builder()
                    .setUri(hlsUrl)
                    .setMimeType(MimeTypes.APPLICATION_M3U8)
                    .build()
                val editedMediaItem = EditedMediaItem.Builder(mediaItem).build()

                transformer.start(editedMediaItem, tempFile.absolutePath)

                val progressHolder = ProgressHolder()
                val poller = object : Runnable {
                    override fun run() {
                        if (resultDeferred.isCompleted) return
                        val state = runCatching { transformer.getProgress(progressHolder) }
                            .getOrDefault(Transformer.PROGRESS_STATE_NOT_STARTED)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            latestProgressPct.set(progressHolder.progress.coerceIn(1, 99))
                        }
                        if (state != Transformer.PROGRESS_STATE_NOT_STARTED && !resultDeferred.isCompleted) {
                            mainHandler.postDelayed(this, 600L)
                        }
                    }
                }
                progressRunnable = poller
                mainHandler.postDelayed(poller, 600L)
            }

            // Pump progress periodically from IO while awaiting completion
            while (!resultDeferred.isCompleted) {
                kotlinx.coroutines.delay(650L)
                val currentBytes = tempFile.length().coerceAtLeast(0L)
                val pct = latestProgressPct.get()
                if (currentBytes > 0L) {
                    val estTotal = if (pct > 0) (currentBytes * 100L) / pct else maxOf(currentBytes * 2L, 1024L)
                    onProgress(currentBytes, maxOf(currentBytes, estTotal))
                } else if (pct > 0) {
                    onProgress(pct.toLong(), 100L)
                }
            }

            val outcome = resultDeferred.await()
            if (outcome.isFailure) {
                val err = outcome.exceptionOrNull()
                return@withLock HlsDownloadResult.Failure(
                    err?.localizedMessage ?: "Failed to download HLS video stream."
                )
            }

            if (!tempFile.exists() || tempFile.length() <= 0L) {
                return@withLock HlsDownloadResult.Failure("Downloaded video file was empty.")
            }

            val published = publishToMoviesDirectory(tempFile, outputFileName)
            if (published != null) {
                HlsDownloadResult.Success(
                    fileUri = published.first,
                    localFilePath = published.second,
                    totalBytes = published.third
                )
            } else {
                HlsDownloadResult.Failure("Failed to save downloaded video to Movies/SVTV/.")
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            withContext(Dispatchers.Main.immediate) {
                progressRunnable?.let { mainHandler.removeCallbacks(it) }
                runCatching { transformerRef?.cancel() }
            }
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected HLS download failure: ${e.message}", e)
            HlsDownloadResult.Failure(e.localizedMessage ?: "HLS video download failed.")
        } finally {
            withContext(Dispatchers.Main.immediate) {
                progressRunnable?.let { mainHandler.removeCallbacks(it) }
            }
            runCatching { if (tempFile.exists()) tempFile.delete() }
        }
    }

    private suspend fun publishToMoviesDirectory(
        sourceFile: File,
        fileName: String
    ): Triple<String, String, Long>? = withContext(Dispatchers.IO) {
        val fileSize = sourceFile.length().coerceAtLeast(0L)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/SVTV")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }

            val insertedUri = runCatching {
                resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            }.getOrNull()

            if (insertedUri != null) {
                val copied = runCatching {
                    FileInputStream(sourceFile).use { input ->
                        resolver.openOutputStream(insertedUri)?.use { output ->
                            input.copyTo(output)
                        } ?: error("Null output stream for $insertedUri")
                    }
                    val doneValues = ContentValues().apply {
                        put(MediaStore.Video.Media.IS_PENDING, 0)
                    }
                    resolver.update(insertedUri, doneValues, null, null)
                    true
                }.getOrDefault(false)

                if (copied) {
                    val publicPath = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                        "SVTV/$fileName"
                    ).absolutePath
                    return@withContext Triple(insertedUri.toString(), publicPath, fileSize)
                } else {
                    runCatching { resolver.delete(insertedUri, null, null) }
                }
            }
        }

        val targetDir = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            StorageAccessHelper.hasLegacyWritePermission(context)
        ) {
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "SVTV")
        } else {
            File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "SVTV")
        }
        targetDir.mkdirs()
        val destFile = File(targetDir, fileName)
        if (destFile.exists()) destFile.delete()

        return@withContext runCatching {
            sourceFile.copyTo(destFile, overwrite = true)
            MediaScannerConnection.scanFile(
                context,
                arrayOf(destFile.absolutePath),
                arrayOf("video/mp4"),
                null
            )
            Triple(Uri.fromFile(destFile).toString(), destFile.absolutePath, destFile.length())
        }.getOrNull()
    }

    companion object {
        private const val TAG = "SVTVHlsDownloader"
    }
}

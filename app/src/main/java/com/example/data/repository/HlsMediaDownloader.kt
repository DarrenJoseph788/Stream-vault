package com.example.data.repository

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class HlsDownloadOutcome(
    val localFilePath: String,
    val fileUri: String,
    val totalBytes: Long
)

class HlsMediaDownloader(private val context: Context) {

    @OptIn(UnstableApi::class)
    suspend fun downloadHlsToMoviesMp4(
        hlsUrl: String,
        headers: CustomHeaderConfig,
        outputFileName: String,
        grantedSafTreeUri: String = "",
        onProgress: suspend (downloadedBytes: Long, estimatedTotalBytes: Long) -> Unit
    ): Result<HlsDownloadOutcome> {
        val tempFile = File(context.cacheDir, "hls_tmp_${System.currentTimeMillis()}_$outputFileName")
        val completion = CompletableDeferred<Result<Unit>>()
        var transformerRef: Transformer? = null

        withContext(Dispatchers.Main) {
            try {
                val httpFactory = DefaultHttpDataSource.Factory()
                    .setAllowCrossProtocolRedirects(true)
                    .setConnectTimeoutMs(20_000)
                    .setReadTimeoutMs(30_000)
                    .setDefaultRequestProperties(headers.toHeaderMap())

                val mediaSourceFactory = DefaultMediaSourceFactory(context)
                    .setDataSourceFactory(httpFactory)

                val assetLoaderFactory = ExoPlayerAssetLoader.Factory(
                    context,
                    DefaultDecoderFactory.Builder(context).build(),
                    Clock.DEFAULT,
                    mediaSourceFactory
                )

                val transformer = Transformer.Builder(context)
                    .setAssetLoaderFactory(assetLoaderFactory)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (!completion.isCompleted) {
                                completion.complete(Result.success(Unit))
                            }
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            Log.e(TAG, "HLS Transformer export error", exportException)
                            if (!completion.isCompleted) {
                                completion.complete(
                                    Result.failure(
                                        Exception(
                                            exportException.localizedMessage
                                                ?: "Unable to remux HLS video stream (${exportException.errorCodeName})."
                                        )
                                    )
                                )
                            }
                        }
                    })
                    .build()

                transformerRef = transformer
                val editedItem = EditedMediaItem.Builder(MediaItem.fromUri(hlsUrl)).build()
                transformer.start(editedItem, tempFile.absolutePath)
            } catch (e: Exception) {
                if (!completion.isCompleted) {
                    completion.complete(Result.failure(e))
                }
            }
        }

        val progressHolder = ProgressHolder()
        try {
            while (!completion.isCompleted) {
                delay(500L)
                val progressState = withContext(Dispatchers.Main) {
                    transformerRef?.getProgress(progressHolder) ?: Transformer.PROGRESS_STATE_NOT_STARTED
                }
                val currentBytes = tempFile.takeIf { it.exists() }?.length() ?: 0L
                val pct = if (progressState == Transformer.PROGRESS_STATE_AVAILABLE) {
                    progressHolder.progress.coerceIn(1, 99)
                } else {
                    0
                }
                val estimatedTotal = if (pct > 0 && currentBytes > 0L) {
                    (currentBytes * 100L) / pct
                } else {
                    100L
                }
                val reportedBytes = if (pct > 0 && currentBytes == 0L) pct.toLong() else currentBytes
                onProgress(reportedBytes, estimatedTotal.coerceAtLeast(reportedBytes))
            }

            val exportResult = completion.await()
            if (exportResult.isFailure) {
                runCatching { tempFile.delete() }
                return Result.failure(exportResult.exceptionOrNull() ?: Exception("HLS export failed."))
            }

            return withContext(Dispatchers.IO) {
                if (!tempFile.exists() || tempFile.length() <= 0L) {
                    return@withContext Result.failure(Exception("Downloaded HLS file was empty."))
                }
                persistTempMp4ToMovies(tempFile, outputFileName, grantedSafTreeUri)
            }
        } catch (t: Throwable) {
            withContext(Dispatchers.Main) {
                runCatching { transformerRef?.cancel() }
            }
            runCatching { tempFile.delete() }
            return Result.failure(t)
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private fun persistTempMp4ToMovies(
        tempFile: File,
        fileName: String,
        grantedSafTreeUri: String
    ): Result<HlsDownloadOutcome> {
        val totalBytes = tempFile.length()

        // Prefer writing directly into the user-granted SAF Movies/SVTV/ DocumentFile directory
        if (StorageAccessHelper.hasPersistedSafGrant(context, grantedSafTreeUri)) {
            val safDoc = StorageAccessHelper.createSvtvMp4Document(context, grantedSafTreeUri, fileName)
            if (safDoc != null) {
                val copiedToSaf = runCatching {
                    context.contentResolver.openOutputStream(safDoc.uri, "w")?.use { out ->
                        FileInputStream(tempFile).use { input ->
                            input.copyTo(out)
                        }
                    } ?: error("Failed to open SAF output stream")
                }.isSuccess
                if (copiedToSaf) {
                    val displayPath = "${Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES).absolutePath}/SVTV/$fileName"
                    return Result.success(
                        HlsDownloadOutcome(
                            localFilePath = displayPath,
                            fileUri = safDoc.uri.toString(),
                            totalBytes = totalBytes
                        )
                    )
                }
                runCatching { safDoc.delete() }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, StorageAccessHelper.videoMimeTypeForFileName(fileName))
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/SVTV")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val insertedUri = runCatching { resolver.insert(collection, values) }.getOrNull()
            if (insertedUri != null) {
                val copied = runCatching {
                    resolver.openOutputStream(insertedUri)?.use { out ->
                        FileInputStream(tempFile).use { input ->
                            input.copyTo(out)
                        }
                    }
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(insertedUri, values, null, null)
                }.isSuccess
                if (copied) {
                    val path = "${Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES).absolutePath}/SVTV/$fileName"
                    return Result.success(
                        HlsDownloadOutcome(
                            localFilePath = path,
                            fileUri = insertedUri.toString(),
                            totalBytes = totalBytes
                        )
                    )
                }
                runCatching { resolver.delete(insertedUri, null, null) }
            }
        }

        val targetDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            "SVTV"
        )
        val fallbackDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "SVTV")
        val destDir = if (runCatching { targetDir.mkdirs() || targetDir.exists() }.getOrDefault(false) && targetDir.canWrite()) {
            targetDir
        } else {
            fallbackDir.apply { mkdirs() }
        }
        val destFile = File(destDir, fileName)
        if (destFile.exists()) destFile.delete()
        FileInputStream(tempFile).use { input ->
            FileOutputStream(destFile).use { out ->
                input.copyTo(out)
            }
        }
        MediaScannerConnection.scanFile(
            context,
            arrayOf(destFile.absolutePath),
            arrayOf(StorageAccessHelper.videoMimeTypeForFileName(fileName)),
            null
        )
        return Result.success(
            HlsDownloadOutcome(
                localFilePath = destFile.absolutePath,
                fileUri = Uri.fromFile(destFile).toString(),
                totalBytes = destFile.length()
            )
        )
    }

    companion object {
        private const val TAG = "SVTVHlsDownloader"
    }
}

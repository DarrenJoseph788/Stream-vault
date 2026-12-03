package com.example.ui.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileInputStream

data class LocalFolderVideo(
    val uri: String,
    val name: String,
    val sizeBytes: Long
)

object StorageAccessHelper {

    const val LEGACY_PUBLIC_MOVIES = "legacy_public_movies"
    const val SVTV_SUBFOLDER = "SVTV"
    private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "mov", "m4v", "avi", "ts")

    fun isLegacyStoragePermissionRequired(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    fun hasLegacyWritePermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasStorageAccess(context: Context, savedUri: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return hasLegacyWritePermission(context) || hasPersistedSafGrant(context, savedUri)
        }
        return hasPersistedSafGrant(context, savedUri)
    }

    fun hasPersistedSafGrant(context: Context, savedUri: String): Boolean {
        if (savedUri.isBlank() || savedUri == LEGACY_PUBLIC_MOVIES) return false
        return runCatching {
            context.contentResolver.persistedUriPermissions.any { perm ->
                perm.uri.toString() == savedUri && perm.isReadPermission && perm.isWritePermission
            }
        }.getOrDefault(false)
    }

    fun persistTreePermission(context: Context, treeUri: Uri): Boolean {
        return runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
            true
        }.getOrDefault(false)
    }

    fun releaseTreePermission(context: Context, savedUri: String) {
        if (savedUri.isBlank() || savedUri == LEGACY_PUBLIC_MOVIES) return
        runCatching {
            val uri = Uri.parse(savedUri)
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.releasePersistableUriPermission(uri, flags)
        }
    }

    fun initialMoviesTreeUri(): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        return runCatching {
            DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "primary:Movies"
            )
        }.getOrNull()
    }

    fun formatGrantedFolderName(savedUri: String): String {
        if (savedUri.isBlank()) return "Not Granted"
        if (savedUri == LEGACY_PUBLIC_MOVIES) return "Movies/$SVTV_SUBFOLDER"
        val decoded = Uri.decode(savedUri)
        val treePart = decoded.substringAfter("/tree/", missingDelimiterValue = decoded)
        val afterColon = treePart.substringAfter(":", missingDelimiterValue = treePart)
        return afterColon.ifBlank { "Phone Storage" }
    }

    fun isDefaultMoviesFolder(savedUri: String): Boolean {
        val label = formatGrantedFolderName(savedUri).trimEnd('/')
        return label.equals("Movies", ignoreCase = true) ||
            label.equals("Movies/$SVTV_SUBFOLDER", ignoreCase = true)
    }

    /**
     * Resolves (or creates) the `SVTV/` child DocumentFile inside the user-granted SAF directory.
     * If the user already granted `.../SVTV`, writes directly into that directory without nesting.
     */
    fun resolveOrCreateSvtvDirectory(context: Context, savedUri: String): DocumentFile? {
        if (!hasPersistedSafGrant(context, savedUri)) return null
        val treeUri = runCatching { Uri.parse(savedUri) }.getOrNull() ?: return null
        val rootDoc = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        if (!rootDoc.exists() || !rootDoc.canWrite()) return null

        val folderLabel = formatGrantedFolderName(savedUri).trimEnd('/')
        if (rootDoc.name.equals(SVTV_SUBFOLDER, ignoreCase = true) ||
            folderLabel.equals(SVTV_SUBFOLDER, ignoreCase = true) ||
            folderLabel.endsWith("/$SVTV_SUBFOLDER", ignoreCase = true)
        ) {
            return rootDoc
        }

        val existingSvtv = rootDoc.findFile(SVTV_SUBFOLDER)?.takeIf { it.isDirectory && it.exists() }
        return existingSvtv ?: rootDoc.createDirectory(SVTV_SUBFOLDER)
    }

    fun videoMimeTypeForFileName(fileName: String): String {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".mkv") -> "video/x-matroska"
            lower.endsWith(".webm") -> "video/webm"
            lower.endsWith(".mov") -> "video/quicktime"
            lower.endsWith(".m4v") -> "video/x-m4v"
            lower.endsWith(".avi") -> "video/x-msvideo"
            lower.endsWith(".ts") -> "video/mp2t"
            else -> "video/mp4"
        }
    }

    /**
     * Creates (or replaces) a video DocumentFile inside the granted SAF `Movies/SVTV/` folder.
     */
    fun createSvtvMp4Document(
        context: Context,
        savedUri: String,
        fileName: String
    ): DocumentFile? {
        val svtvDir = resolveOrCreateSvtvDirectory(context, savedUri) ?: return null
        svtvDir.findFile(fileName)?.let { existing ->
            if (existing.isFile) {
                runCatching { existing.delete() }
            }
        }
        return svtvDir.createFile(videoMimeTypeForFileName(fileName), fileName)
    }

    fun deleteDocumentIfExists(context: Context, uriString: String) {
        if (!uriString.startsWith("content://", ignoreCase = true)) return
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return
        val deleted = runCatching {
            DocumentFile.fromSingleUri(context, uri)?.delete() == true
        }.getOrDefault(false)
        if (!deleted) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
        }
    }

    fun listVideosInGrantedFolder(context: Context, savedUri: String): List<LocalFolderVideo> {
        if (savedUri.isBlank()) return emptyList()
        if (savedUri == LEGACY_PUBLIC_MOVIES ||
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && !savedUri.startsWith("content://"))
        ) {
            val svtvDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                SVTV_SUBFOLDER
            )
            return svtvDir.listFiles()
                ?.filter { file -> file.isFile && file.extension.lowercase() in VIDEO_EXTENSIONS }
                ?.sortedBy { it.name.lowercase() }
                ?.map { file ->
                    LocalFolderVideo(
                        uri = Uri.fromFile(file).toString(),
                        name = file.name,
                        sizeBytes = file.length()
                    )
                }.orEmpty()
        }

        if (!hasPersistedSafGrant(context, savedUri)) return emptyList()

        val treeUri = runCatching { Uri.parse(savedUri) }.getOrNull() ?: return emptyList()
        val rootDoc = DocumentFile.fromTreeUri(context, treeUri) ?: return emptyList()

        val dirsToScan = buildList {
            add(rootDoc)
            val svtvChild = rootDoc.findFile(SVTV_SUBFOLDER)
            if (svtvChild != null && svtvChild.isDirectory) {
                add(svtvChild)
            }
        }

        val seenUris = HashSet<String>()
        val results = mutableListOf<LocalFolderVideo>()
        for (dir in dirsToScan) {
            runCatching {
                dir.listFiles().forEach { doc ->
                    if (!doc.isFile) return@forEach
                    val name = doc.name.orEmpty()
                    val mime = doc.type.orEmpty()
                    val ext = name.substringAfterLast('.', "").lowercase()
                    val isVideo = mime.startsWith("video/") || ext in VIDEO_EXTENSIONS
                    val uriStr = doc.uri.toString()
                    if (isVideo && seenUris.add(uriStr)) {
                        results.add(
                            LocalFolderVideo(
                                uri = uriStr,
                                name = name,
                                sizeBytes = doc.length().coerceAtLeast(0L)
                            )
                        )
                    }
                }
            }
        }
        return results.sortedBy { it.name.lowercase() }
    }

    fun exportToGrantedFolder(
        context: Context,
        savedUri: String,
        sourceUriString: String,
        sourceFilePath: String,
        fileName: String
    ): Uri? {
        if (!hasPersistedSafGrant(context, savedUri)) {
            return null
        }
        val targetDoc = createSvtvMp4Document(context, savedUri, fileName) ?: return null
        return runCatching {
            val inputStream = when {
                sourceUriString.startsWith("content://") ->
                    context.contentResolver.openInputStream(Uri.parse(sourceUriString))
                sourceFilePath.isNotBlank() && File(sourceFilePath).exists() ->
                    FileInputStream(File(sourceFilePath))
                else -> null
            } ?: run {
                runCatching { targetDoc.delete() }
                return null
            }

            inputStream.use { input ->
                context.contentResolver.openOutputStream(targetDoc.uri)?.use { output ->
                    input.copyTo(output)
                } ?: run {
                    runCatching { targetDoc.delete() }
                    return null
                }
            }
            targetDoc.uri
        }.getOrElse {
            runCatching { targetDoc.delete() }
            null
        }
    }
}

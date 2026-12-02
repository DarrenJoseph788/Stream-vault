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
import java.io.File
import java.io.FileInputStream

data class LocalFolderVideo(
    val uri: String,
    val name: String,
    val sizeBytes: Long
)

object StorageAccessHelper {

    const val LEGACY_PUBLIC_DOWNLOADS = "legacy_public_downloads"
    private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "mov", "m4v")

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
        if (savedUri.isBlank() || savedUri == LEGACY_PUBLIC_DOWNLOADS) return false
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
        if (savedUri.isBlank() || savedUri == LEGACY_PUBLIC_DOWNLOADS) return
        runCatching {
            val uri = Uri.parse(savedUri)
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.releasePersistableUriPermission(uri, flags)
        }
    }

    fun initialDownloadsTreeUri(): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        return runCatching {
            DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "primary:Download"
            )
        }.getOrNull()
    }

    fun formatGrantedFolderName(savedUri: String): String {
        if (savedUri.isBlank()) return "Not Granted"
        if (savedUri == LEGACY_PUBLIC_DOWNLOADS) return "StreamVaultDownloads"
        val decoded = Uri.decode(savedUri)
        val treePart = decoded.substringAfter("/tree/", missingDelimiterValue = decoded)
        val afterColon = treePart.substringAfter(":", missingDelimiterValue = treePart)
        return afterColon.ifBlank { "Phone Storage" }
    }

    fun isDefaultDownloadsFolder(savedUri: String): Boolean {
        val label = formatGrantedFolderName(savedUri).trimEnd('/')
        return label.equals("Download", ignoreCase = true) ||
            label.equals("Downloads", ignoreCase = true) ||
            label.equals("StreamVaultDownloads", ignoreCase = true) ||
            label.equals("Download/StreamVaultDownloads", ignoreCase = true)
    }

    fun listVideosInGrantedFolder(context: Context, savedUri: String): List<LocalFolderVideo> {
        if (savedUri.isBlank()) return emptyList()
        if (savedUri == LEGACY_PUBLIC_DOWNLOADS || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && !savedUri.startsWith("content://")) {
            val downloadsDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "StreamVaultDownloads"
            )
            return downloadsDir.listFiles()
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
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return emptyList()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )

        val results = mutableListOf<LocalFolderVideo>()
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                while (cursor.moveToNext()) {
                    val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else continue
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                    val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx).coerceAtLeast(0L) else 0L

                    val ext = name.substringAfterLast('.', "").lowercase()
                    val isVideo = mime.startsWith("video/") || ext in VIDEO_EXTENSIONS
                    if (isVideo && mime != DocumentsContract.Document.MIME_TYPE_DIR) {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        results.add(
                            LocalFolderVideo(
                                uri = docUri.toString(),
                                name = name,
                                sizeBytes = size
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
        if (!hasPersistedSafGrant(context, savedUri) || isDefaultDownloadsFolder(savedUri)) {
            return null
        }
        val treeUri = runCatching { Uri.parse(savedUri) }.getOrNull() ?: return null
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return null
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)

        return runCatching {
            val createdUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                "video/mp4",
                fileName
            ) ?: return null

            val inputStream = when {
                sourceUriString.startsWith("content://") ->
                    context.contentResolver.openInputStream(Uri.parse(sourceUriString))
                sourceFilePath.isNotBlank() && File(sourceFilePath).exists() ->
                    FileInputStream(File(sourceFilePath))
                else -> null
            } ?: return null

            inputStream.use { input ->
                context.contentResolver.openOutputStream(createdUri)?.use { output ->
                    input.copyTo(output)
                }
            }
            createdUri
        }.getOrNull()
    }
}

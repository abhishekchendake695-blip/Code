package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class ApkExportResult(
    val fileName: String,
    val sizeBytes: Long,
    val savedLocation: String,
    val contentUri: Uri?
)

object ApkExporter {
    const val EXPORT_FILE_NAME = "CodePocket-v1.0.apk"

    fun getInstalledApkSizeBytes(context: Context): Long {
        val source = File(context.applicationInfo.sourceDir)
        return if (source.exists()) source.length() else 0L
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format("%.2f MB", mb) else "${bytes / 1024} KB"
    }

    suspend fun saveApkToDownloads(context: Context): Result<ApkExportResult> = withContext(Dispatchers.IO) {
        try {
            val sourceFile = File(context.applicationInfo.sourceDir)
            if (!sourceFile.exists() || !sourceFile.canRead()) {
                return@withContext Result.failure(IllegalStateException("Installed APK source is unavailable."))
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, EXPORT_FILE_NAME)
                    put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }

                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Unable to create file in Downloads."))

                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input ->
                        input.copyTo(out, bufferSize = 16 * 1024)
                    }
                } ?: return@withContext Result.failure(IllegalStateException("Failed to open Downloads output stream."))

                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)

                Result.success(
                    ApkExportResult(
                        fileName = EXPORT_FILE_NAME,
                        sizeBytes = sourceFile.length(),
                        savedLocation = "Downloads/$EXPORT_FILE_NAME",
                        contentUri = uri
                    )
                )
            } else {
                Result.failure(IllegalStateException("USE_SAF_PICKER"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun copyApkToUri(context: Context, destinationUri: Uri): Result<ApkExportResult> = withContext(Dispatchers.IO) {
        try {
            val sourceFile = File(context.applicationInfo.sourceDir)
            if (!sourceFile.exists()) {
                return@withContext Result.failure(IllegalStateException("Installed APK source is unavailable."))
            }
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out, bufferSize = 16 * 1024)
                }
            } ?: return@withContext Result.failure(IllegalStateException("Cannot write to selected destination."))

            Result.success(
                ApkExportResult(
                    fileName = EXPORT_FILE_NAME,
                    sizeBytes = sourceFile.length(),
                    savedLocation = destinationUri.lastPathSegment ?: EXPORT_FILE_NAME,
                    contentUri = destinationUri
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createShareApkIntent(context: Context): Result<Intent> = withContext(Dispatchers.IO) {
        try {
            val sourceFile = File(context.applicationInfo.sourceDir)
            if (!sourceFile.exists()) {
                return@withContext Result.failure(IllegalStateException("Installed APK source is unavailable."))
            }
            val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val exportFile = File(exportsDir, EXPORT_FILE_NAME)
            sourceFile.inputStream().use { input ->
                exportFile.outputStream().use { out ->
                    input.copyTo(out, bufferSize = 16 * 1024)
                }
            }
            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                exportFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, shareUri)
                putExtra(Intent.EXTRA_SUBJECT, EXPORT_FILE_NAME)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            Result.success(Intent.createChooser(intent, "Share $EXPORT_FILE_NAME"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

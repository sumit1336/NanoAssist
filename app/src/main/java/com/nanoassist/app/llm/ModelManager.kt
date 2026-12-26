package com.nanoassist.app.llm

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.nanoassist.app.hardware.DeviceStatusProvider
import com.nanoassist.app.model.DownloadState
import com.nanoassist.app.model.InstalledModel
import com.nanoassist.app.model.ModelSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Manages .litertlm model files strictly inside app-private filesDir/models/
 * (never bundled in APK assets/). Supports auto-discovery for `adb push`,
 * SAF file import, cancellable HTTP download with progress, and deletion.
 */
class ModelManager(
    private val context: Context,
    private val statusProvider: DeviceStatusProvider
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null

    val modelsDir: File = File(context.filesDir, "models").apply { mkdirs() }

    private val _installedModels = MutableStateFlow<List<InstalledModel>>(emptyList())
    val installedModels: StateFlow<List<InstalledModel>> = _installedModels.asStateFlow()

    private val _downloadState = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()

    init {
        refreshInstalledModels()
    }

    fun refreshInstalledModels(): List<InstalledModel> {
        val found = mutableListOf<InstalledModel>()
        // Scan both filesDir/models and top-level filesDir (convenient for adb push)
        listOf(modelsDir, context.filesDir).forEach { dir ->
            dir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".litertlm", ignoreCase = true) && it.length() > 0L }
                ?.forEach { file ->
                    found.add(
                        InstalledModel(
                            fileName = file.name,
                            absolutePath = file.absolutePath,
                            sizeBytes = file.length()
                        )
                    )
                }
        }
        val distinct = found.distinctBy { it.absolutePath }.sortedBy { it.fileName.lowercase() }
        _installedModels.value = distinct
        return distinct
    }

    fun downloadModel(spec: ModelSpec, onComplete: (InstalledModel) -> Unit) {
        if (downloadJob?.isActive == true) return

        val requiredBytes = spec.expectedSizeBytes + (100L * 1024L * 1024L)
        val freeBytes = statusProvider.freeInternalStorageBytes()
        if (freeBytes > 0L && freeBytes < requiredBytes) {
            _downloadState.value = DownloadState.Error(
                "Not enough free storage. Need ~${formatBytes(requiredBytes)}, have ${formatBytes(freeBytes)}."
            )
            return
        }

        downloadJob = scope.launch {
            val partFile = File(modelsDir, "${spec.fileName}.part")
            val destFile = File(modelsDir, spec.fileName)
            var conn: HttpURLConnection? = null
            try {
                _downloadState.value = DownloadState.Downloading(
                    modelId = spec.id,
                    displayName = spec.displayName,
                    bytesDownloaded = 0L,
                    totalBytes = spec.expectedSizeBytes
                )

                val existingBytes = if (partFile.exists()) partFile.length() else 0L
                val url = URL(spec.downloadUrl)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "NanoAssist-Android/1.0")
                    if (existingBytes > 0L) {
                        setRequestProperty("Range", "bytes=$existingBytes-")
                    }
                }

                val code = conn.responseCode
                if (code !in listOf(HttpURLConnection.HTTP_OK, HttpURLConnection.HTTP_PARTIAL)) {
                    throw IllegalStateException("Download failed (HTTP $code). Check internet connection and try again.")
                }

                val append = code == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0L
                var downloaded = if (append) existingBytes else 0L
                val contentLength = conn.contentLengthLong
                val totalBytes = when {
                    append && contentLength > 0L -> existingBytes + contentLength
                    contentLength > 0L -> contentLength
                    else -> spec.expectedSizeBytes
                }

                conn.inputStream.use { input ->
                    FileOutputStream(partFile, append).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var lastUiUpdateMs = 0L
                        while (isActive) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastUiUpdateMs > 120L) {
                                lastUiUpdateMs = now
                                _downloadState.value = DownloadState.Downloading(
                                    modelId = spec.id,
                                    displayName = spec.displayName,
                                    bytesDownloaded = downloaded,
                                    totalBytes = totalBytes
                                )
                            }
                        }
                    }
                }

                if (!isActive) throw CancellationException("Download cancelled")
                if (downloaded < (spec.expectedSizeBytes * 0.90).toLong()) {
                    throw IllegalStateException("Download appears incomplete (${formatBytes(downloaded)}). Tap Download to resume.")
                }

                if (destFile.exists()) destFile.delete()
                if (!partFile.renameTo(destFile)) {
                    partFile.copyTo(destFile, overwrite = true)
                    partFile.delete()
                }

                val installed = InstalledModel(
                    fileName = destFile.name,
                    absolutePath = destFile.absolutePath,
                    sizeBytes = destFile.length()
                )
                refreshInstalledModels()
                _downloadState.value = DownloadState.Idle
                withContext(Dispatchers.Main) { onComplete(installed) }
            } catch (_: CancellationException) {
                _downloadState.value = DownloadState.Idle
            } catch (e: Exception) {
                _downloadState.value = DownloadState.Error(
                    e.message ?: "Download failed. Please check your connection."
                )
            } finally {
                conn?.disconnect()
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _downloadState.value = DownloadState.Idle
    }

    fun importFromUri(uri: Uri, onComplete: (InstalledModel) -> Unit) {
        if (downloadJob?.isActive == true) return
        downloadJob = scope.launch {
            try {
                val displayName = resolveDisplayName(uri) ?: "imported_model.litertlm"
                val safeName = if (displayName.endsWith(".litertlm", ignoreCase = true)) {
                    displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                } else {
                    "${displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.litertlm"
                }

                _downloadState.value = DownloadState.Importing(safeName)
                val destFile = File(modelsDir, safeName)
                val tempFile = File(modelsDir, "$safeName.import")

                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                } ?: throw IllegalStateException("Could not open the selected file.")

                if (tempFile.length() == 0L) {
                    tempFile.delete()
                    throw IllegalStateException("Selected file is empty.")
                }

                if (destFile.exists()) destFile.delete()
                if (!tempFile.renameTo(destFile)) {
                    tempFile.copyTo(destFile, overwrite = true)
                    tempFile.delete()
                }

                val installed = InstalledModel(
                    fileName = destFile.name,
                    absolutePath = destFile.absolutePath,
                    sizeBytes = destFile.length()
                )
                refreshInstalledModels()
                _downloadState.value = DownloadState.Idle
                withContext(Dispatchers.Main) { onComplete(installed) }
            } catch (e: Exception) {
                _downloadState.value = DownloadState.Error(e.message ?: "Import failed.")
            }
        }
    }

    fun deleteModel(model: InstalledModel): Boolean {
        val deleted = try {
            File(model.absolutePath).delete()
        } catch (_: Exception) {
            false
        }
        refreshInstalledModels()
        return deleted
    }

    fun clearDownloadError() {
        if (_downloadState.value is DownloadState.Error) {
            _downloadState.value = DownloadState.Idle
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 MB"
            val gb = bytes / (1024.0 * 1024.0 * 1024.0)
            return if (gb >= 1.0) {
                String.format("%.2f GB", gb)
            } else {
                val mb = bytes / (1024.0 * 1024.0)
                String.format("%.0f MB", mb)
            }
        }
    }
}

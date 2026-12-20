package com.example.voice

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manages the separately installable offline Piper/VITS neural voice models inside
 * JARVIS private application storage (`filesDir/voice_models/`).
 *
 * Guarantees:
 * - Zero bundled large models in the APK
 * - SAF import without broad storage permissions; never deletes the user's original file
 * - Safe archive extraction (.tar.bz2 / .tar / .zip) with path-traversal protection
 * - Real resumable HTTP Range downloads from official k2-fsa/sherpa-onnx releases
 * - Explicit storage checks, SHA-256 verification, and honest error reporting
 */
class VoiceModelManager(
    private val context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val prefs = context.getSharedPreferences("jarvis_neural_voice_models", Context.MODE_PRIVATE)

    val modelsRootDir: File
        get() = File(context.filesDir, "voice_models").apply { if (!exists()) mkdirs() }

    private val stagingDir: File
        get() = File(context.cacheDir, "voice_model_staging").apply { if (!exists()) mkdirs() }

    private val _status = MutableStateFlow(VoiceModelStatus.NOT_INSTALLED)
    val status: StateFlow<VoiceModelStatus> = _status.asStateFlow()

    private val _installedModel = MutableStateFlow<InstalledVoiceModelInfo?>(null)
    val installedModel: StateFlow<InstalledVoiceModelInfo?> = _installedModel.asStateFlow()

    private val _downloadProgress = MutableStateFlow<VoiceDownloadProgress?>(null)
    val downloadProgress: StateFlow<VoiceDownloadProgress?> = _downloadProgress.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val cancelFlag = AtomicBoolean(false)
    private val pauseFlag = AtomicBoolean(false)

    init {
        refreshInstalledState()
    }

    fun getAvailableFreeSpaceBytes(): Long {
        return runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            stat.availableBytes
        }.getOrDefault(0L)
    }

    fun getStorageUsedBytes(): Long = directorySize(modelsRootDir) + directorySize(stagingDir)

    fun isOnMeteredNetwork(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        val isWifiOrEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        return !isWifiOrEthernet && cm.isActiveNetworkMetered
    }

    fun hasInternetConnection(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun refreshInstalledState(): InstalledVoiceModelInfo? {
        val metaJson = prefs.getString(KEY_INSTALLED_INFO, null)
        if (metaJson.isNullOrBlank()) {
            _installedModel.value = null
            if (_status.value != VoiceModelStatus.DOWNLOADING && _status.value != VoiceModelStatus.INSTALLING) {
                _status.value = VoiceModelStatus.NOT_INSTALLED
            }
            return null
        }
        val info = runCatching { json.decodeFromString<InstalledVoiceModelInfo>(metaJson) }.getOrNull()
        if (info == null) {
            _installedModel.value = null
            _status.value = VoiceModelStatus.ERROR
            _lastError.value = "Saved voice model metadata is unreadable. Please reinstall or re-import."
            return null
        }
        val paths = resolveInstalledModelPaths(info)
        return if (paths != null && paths.onnxFile.exists() && paths.tokensFile.exists()) {
            _installedModel.value = info
            if (_status.value != VoiceModelStatus.DOWNLOADING && _status.value != VoiceModelStatus.INSTALLING) {
                _status.value = VoiceModelStatus.READY
            }
            info
        } else {
            _installedModel.value = null
            _status.value = VoiceModelStatus.ERROR
            _lastError.value = "Installed voice model files are missing or incomplete. Please reinstall."
            null
        }
    }

    data class ModelFilePaths(
        val modelDir: File,
        val onnxFile: File,
        val tokensFile: File,
        val lexiconFile: File?,
        val espeakDataDir: File?
    )

    fun resolveInstalledModelPaths(info: InstalledVoiceModelInfo? = _installedModel.value): ModelFilePaths? {
        val meta = info ?: return null
        val dir = File(modelsRootDir, meta.modelId)
        if (!dir.exists() || !dir.isDirectory) return null
        return findModelFilesInDirectory(dir, meta.onnxFileName)
    }

    /**
     * Option A: Import voice model archive (.tar.bz2 / .tar / .zip) or files from Android SAF.
     * Never requests broad storage permissions and never modifies/deletes the source URI.
     */
    suspend fun importFromSafUri(
        uri: Uri,
        displayHint: String? = null
    ): Result<InstalledVoiceModelInfo> = withContext(Dispatchers.IO) {
        cancelFlag.set(false)
        _lastError.value = null
        _status.value = VoiceModelStatus.INSTALLING

        val fileName = displayHint ?: queryDisplayName(uri) ?: "imported_voice_model"
        val lowerName = fileName.lowercase()
        val tempFile = File(stagingDir, "import_${System.currentTimeMillis()}_$fileName")

        try {
            val freeBytes = getAvailableFreeSpaceBytes()
            if (freeBytes < MIN_IMPORT_FREE_BYTES) {
                return@withContext failWith(
                    "Insufficient storage space (${formatBytes(freeBytes)} free). Free at least ${formatBytes(MIN_IMPORT_FREE_BYTES)} and try again."
                )
            }

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        if (cancelFlag.get()) throw CancellationException("Import cancelled")
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                    }
                }
            } ?: return@withContext failWith("Could not open the selected file from device storage.")

            if (tempFile.length() < 1024L) {
                return@withContext failWith("Selected file is too small to be a valid Piper/VITS neural voice model.")
            }

            val installResult = installFromLocalArchiveOrFile(
                archiveOrFile = tempFile,
                modelId = inferModelId(lowerName),
                displayName = inferDisplayName(lowerName),
                version = "imported-local",
                accent = if (lowerName.contains("gb")) "en-GB" else if (lowerName.contains("us")) "en-US" else "en",
                sourceMethod = "IMPORT",
                expectedSha256 = null
            )
            installResult
        } catch (ce: CancellationException) {
            _status.value = if (_installedModel.value != null) VoiceModelStatus.READY else VoiceModelStatus.NOT_INSTALLED
            Result.failure(ce)
        } catch (e: Exception) {
            failWith("Import failed: ${e.localizedMessage ?: "Unsupported or corrupt archive."}")
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    /**
     * Option B: Resumable HTTP Range download from official k2-fsa/sherpa-onnx release.
     */
    suspend fun downloadAndInstallModel(
        spec: VoiceModelSpec,
        allowMetered: Boolean
    ): Result<InstalledVoiceModelInfo> = withContext(Dispatchers.IO) {
        if (!hasInternetConnection()) {
            return@withContext failWith("Internet connection required to download a voice model. You can import a model offline instead.")
        }
        if (isOnMeteredNetwork() && !allowMetered) {
            return@withContext failWith("Mobile data confirmation required before downloading ${formatBytes(spec.approximateSizeBytes)}.")
        }
        val freeBytes = getAvailableFreeSpaceBytes()
        if (freeBytes < spec.minRequiredFreeSpaceBytes) {
            return@withContext failWith(
                "Insufficient storage: ${formatBytes(freeBytes)} available, ${formatBytes(spec.minRequiredFreeSpaceBytes)} recommended."
            )
        }

        cancelFlag.set(false)
        pauseFlag.set(false)
        _lastError.value = null
        _status.value = VoiceModelStatus.DOWNLOADING

        val partFile = File(stagingDir, "${spec.archiveFileName}.part")
        var existingBytes = if (partFile.exists()) partFile.length() else 0L

        try {
            val reqBuilder = Request.Builder().url(spec.downloadUrl)
            if (existingBytes > 0L) {
                reqBuilder.header("Range", "bytes=$existingBytes-")
            }

            httpClient.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful && response.code != 206) {
                    return@withContext failWith("Download failed (HTTP ${response.code}). Check network and retry.")
                }
                val isResumed = response.code == 206
                if (!isResumed) {
                    existingBytes = 0L
                }
                val body = response.body ?: return@withContext failWith("Empty response from voice model host.")
                val remainingLength = body.contentLength()
                val totalBytes = if (remainingLength > 0L) existingBytes + remainingLength else spec.approximateSizeBytes

                FileOutputStream(partFile, isResumed).use { fos ->
                    BufferedInputStream(body.byteStream(), 16 * 1024).use { bis ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = existingBytes
                        var lastReportTime = System.currentTimeMillis()
                        var bytesSinceReport = 0L

                        while (true) {
                            if (cancelFlag.get()) {
                                runCatching { partFile.delete() }
                                _downloadProgress.value = null
                                _status.value = if (_installedModel.value != null) VoiceModelStatus.READY else VoiceModelStatus.NOT_INSTALLED
                                return@withContext Result.failure(CancellationException("Download cancelled"))
                            }
                            if (pauseFlag.get()) {
                                _downloadProgress.value = VoiceDownloadProgress(spec.id, downloaded, totalBytes, 0L, null, isPaused = true)
                                _status.value = VoiceModelStatus.PAUSED
                                return@withContext Result.failure(CancellationException("Download paused"))
                            }

                            val read = bis.read(buffer)
                            if (read <= 0) break
                            fos.write(buffer, 0, read)
                            downloaded += read
                            bytesSinceReport += read

                            val now = System.currentTimeMillis()
                            val elapsedMs = now - lastReportTime
                            if (elapsedMs >= 250L) {
                                val speed = (bytesSinceReport * 1000L) / elapsedMs.coerceAtLeast(1L)
                                val eta = if (speed > 0L && totalBytes > downloaded) (totalBytes - downloaded) / speed else null
                                _downloadProgress.value = VoiceDownloadProgress(spec.id, downloaded, totalBytes, speed, eta, isPaused = false)
                                lastReportTime = now
                                bytesSinceReport = 0L
                            }
                        }
                        _downloadProgress.value = VoiceDownloadProgress(spec.id, downloaded, totalBytes, 0L, 0L, isPaused = false)
                    }
                }
            }

            _status.value = VoiceModelStatus.INSTALLING
            val installed = installFromLocalArchiveOrFile(
                archiveOrFile = partFile,
                modelId = spec.id,
                displayName = spec.displayName,
                version = spec.version,
                accent = spec.accent,
                sourceMethod = "DOWNLOAD",
                expectedSha256 = spec.expectedSha256
            )
            if (installed.isSuccess) {
                runCatching { partFile.delete() }
                _downloadProgress.value = null
            }
            installed
        } catch (ce: CancellationException) {
            Result.failure(ce)
        } catch (e: Exception) {
            failWith("Network download interrupted: ${e.localizedMessage ?: "Retry to resume from saved bytes."}")
        }
    }

    fun pauseDownload() {
        pauseFlag.set(true)
    }

    fun cancelActiveOperation() {
        cancelFlag.set(true)
        pauseFlag.set(false)
        _downloadProgress.value = null
        if (_status.value == VoiceModelStatus.DOWNLOADING || _status.value == VoiceModelStatus.PAUSED || _status.value == VoiceModelStatus.INSTALLING) {
            _status.value = if (_installedModel.value != null) VoiceModelStatus.READY else VoiceModelStatus.NOT_INSTALLED
        }
    }

    fun deleteInstalledModel(): Boolean {
        cancelActiveOperation()
        val ok = runCatching {
            modelsRootDir.deleteRecursively()
            stagingDir.deleteRecursively()
            modelsRootDir.mkdirs()
            stagingDir.mkdirs()
            prefs.edit().remove(KEY_INSTALLED_INFO).apply()
            true
        }.getOrDefault(false)
        _installedModel.value = null
        _lastError.value = null
        _status.value = VoiceModelStatus.NOT_INSTALLED
        return ok
    }

    /**
     * Core installer used by both SAF import and HTTP download, and directly testable in JVM/Robolectric.
     */
    internal fun installFromLocalArchiveOrFile(
        archiveOrFile: File,
        modelId: String,
        displayName: String,
        version: String,
        accent: String,
        sourceMethod: String,
        expectedSha256: String?
    ): Result<InstalledVoiceModelInfo> {
        if (!archiveOrFile.exists() || archiveOrFile.length() == 0L) {
            return failWith("Model archive file is missing or empty.")
        }
        val actualDigest = computeSha256(archiveOrFile)
        if (!expectedSha256.isNullOrBlank() && !actualDigest.equals(expectedSha256, ignoreCase = true)) {
            return failWith("Checksum mismatch! File integrity check failed. Re-download or re-import the archive.")
        }

        val targetTempDir = File(stagingDir, "extract_${System.currentTimeMillis()}")
        targetTempDir.mkdirs()
        try {
            val lower = archiveOrFile.name.lowercase().removeSuffix(".part")
            when {
                lower.endsWith(".tar.bz2") || lower.endsWith(".tbz2") -> {
                    FileInputStream(archiveOrFile).use { fis ->
                        BZip2CompressorInputStream(BufferedInputStream(fis)).use { bz ->
                            extractTarStream(bz, targetTempDir)
                        }
                    }
                }
                lower.endsWith(".tar") -> {
                    FileInputStream(archiveOrFile).use { fis ->
                        extractTarStream(BufferedInputStream(fis), targetTempDir)
                    }
                }
                lower.endsWith(".zip") -> {
                    FileInputStream(archiveOrFile).use { fis ->
                        extractZipStream(BufferedInputStream(fis), targetTempDir)
                    }
                }
                else -> {
                    return failWith("Unsupported archive format. Select a .tar.bz2, .tar, or .zip Piper/VITS Sherpa-ONNX model bundle.")
                }
            }

            val found = findModelFilesInDirectory(targetTempDir, preferredOnnx = null)
                ?: return failWith(
                    "Invalid voice model archive: missing required .onnx acoustic model or tokens.txt file."
                )

            // Move atomically into private storage
            val finalDir = File(modelsRootDir, modelId)
            if (finalDir.exists()) finalDir.deleteRecursively()
            val sourceRoot = found.modelDir
            if (!sourceRoot.renameTo(finalDir)) {
                sourceRoot.copyRecursively(finalDir, overwrite = true)
            }

            val finalSize = directorySize(finalDir)
            val info = InstalledVoiceModelInfo(
                modelId = modelId,
                displayName = displayName,
                version = version,
                accent = accent,
                installedAtMillis = System.currentTimeMillis(),
                totalSizeBytes = finalSize,
                onnxFileName = found.onnxFile.name,
                hasEspeakDataDir = found.espeakDataDir != null,
                sha256Digest = actualDigest,
                sourceMethod = sourceMethod
            )
            prefs.edit().putString(KEY_INSTALLED_INFO, json.encodeToString(info)).apply()
            _installedModel.value = info
            _lastError.value = null
            _status.value = VoiceModelStatus.READY
            return Result.success(info)
        } catch (e: Exception) {
            return failWith("Model validation/extraction failed: ${e.localizedMessage ?: "Invalid archive."}")
        } finally {
            runCatching { targetTempDir.deleteRecursively() }
        }
    }

    private fun extractTarStream(input: InputStream, destDir: File) {
        TarArchiveInputStream(input).use { tis ->
            val destCanonical = destDir.canonicalFile
            var entry = tis.nextTarEntry
            while (entry != null) {
                val outFile = File(destDir, entry.name)
                val outCanonical = outFile.canonicalFile
                if (!outCanonical.path.startsWith(destCanonical.path + File.separator) && outCanonical != destCanonical) {
                    throw SecurityException("Blocked unsafe archive entry path: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos -> tis.copyTo(fos) }
                }
                entry = tis.nextTarEntry
            }
        }
    }

    private fun extractZipStream(input: InputStream, destDir: File) {
        ZipInputStream(input).use { zis ->
            val destCanonical = destDir.canonicalFile
            var entry = zis.nextEntry
            while (entry != null) {
                val outFile = File(destDir, entry.name)
                val outCanonical = outFile.canonicalFile
                if (!outCanonical.path.startsWith(destCanonical.path + File.separator) && outCanonical != destCanonical) {
                    throw SecurityException("Blocked unsafe zip entry path: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    private fun findModelFilesInDirectory(root: File, preferredOnnx: String?): ModelFilePaths? {
        val allFiles = root.walkTopDown().maxDepth(4).toList()
        val onnx = preferredOnnx?.let { name ->
            allFiles.firstOrNull { it.isFile && it.name.equals(name, ignoreCase = true) }
        } ?: allFiles.firstOrNull { it.isFile && it.name.endsWith(".onnx", ignoreCase = true) }
            ?: return null

        val parentDir = onnx.parentFile ?: root
        val tokens = File(parentDir, "tokens.txt").takeIf { it.isFile }
            ?: allFiles.firstOrNull { it.isFile && it.name.equals("tokens.txt", ignoreCase = true) }
            ?: return null

        val lexicon = File(parentDir, "lexicon.txt").takeIf { it.isFile }
            ?: allFiles.firstOrNull { it.isFile && it.name.equals("lexicon.txt", ignoreCase = true) }

        val espeakDir = File(parentDir, "espeak-ng-data").takeIf { it.isDirectory }
            ?: allFiles.firstOrNull { it.isDirectory && it.name.equals("espeak-ng-data", ignoreCase = true) }

        return ModelFilePaths(
            modelDir = parentDir,
            onnxFile = onnx,
            tokensFile = tokens,
            lexiconFile = lexicon,
            espeakDataDir = espeakDir
        )
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = fis.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    private fun inferModelId(lowerName: String): String = when {
        lowerName.contains("alan") -> OfficialVoiceCatalog.ALAN_GB_MALE.id
        lowerName.contains("ryan") -> OfficialVoiceCatalog.RYAN_US_MALE.id
        else -> "custom-piper-${lowerName.substringBefore('.').replace(Regex("[^a-z0-9_-]"), "_").take(32)}"
    }

    private fun inferDisplayName(lowerName: String): String = when {
        lowerName.contains("alan") -> OfficialVoiceCatalog.ALAN_GB_MALE.displayName
        lowerName.contains("ryan") -> OfficialVoiceCatalog.RYAN_US_MALE.displayName
        else -> "Imported Piper/VITS Voice"
    }

    private fun directorySize(file: File): Long {
        if (!file.exists()) return 0L
        return if (file.isFile) file.length()
        else file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun failWith(message: String): Result<InstalledVoiceModelInfo> {
        _lastError.value = message
        _status.value = VoiceModelStatus.ERROR
        return Result.failure(IllegalStateException(message))
    }

    companion object {
        private const val KEY_INSTALLED_INFO = "installed_voice_model_json"
        private const val MIN_IMPORT_FREE_BYTES = 180L * 1024L * 1024L

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 MB"
            val mb = bytes / (1024.0 * 1024.0)
            return if (mb >= 1024.0) "%.2f GB".format(mb / 1024.0) else "%.1f MB".format(mb)
        }
    }
}

package com.example.data.gguf

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

data class LocalGgufModel(
    val fileName: String,
    val absolutePath: String,
    val sizeBytes: Long
) {
    val uriString: String get() = Uri.fromFile(File(absolutePath)).toString()
}

data class CuratedGgufPreset(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val sizeLabel: String,
    val expectedSizeBytes: Long,
    val fileName: String,
    val downloadUrl: String
)

sealed interface GgufDownloadState {
    data object Idle : GgufDownloadState
    data class Downloading(
        val displayName: String,
        val fileName: String,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : GgufDownloadState {
        val progress: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

        val percent: Int
            get() = (progress * 100f).toInt().coerceIn(0, 100)
    }

    data class Paused(
        val displayName: String,
        val fileName: String,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : GgufDownloadState {
        val progress: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

        val percent: Int
            get() = (progress * 100f).toInt().coerceIn(0, 100)
    }

    data class Completed(val model: LocalGgufModel) : GgufDownloadState
    data class Error(val message: String) : GgufDownloadState
}

class GgufModelManager private constructor(context: Context) {

    private val appContext = context.applicationContext

    private val modelsDir: File by lazy {
        File(appContext.filesDir, "gguf_models").apply {
            if (!exists()) mkdirs()
        }
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val _installedModels = MutableStateFlow<List<LocalGgufModel>>(emptyList())
    val installedModels: StateFlow<List<LocalGgufModel>> = _installedModels.asStateFlow()

    private val _partialDownloads = MutableStateFlow<Map<String, Long>>(emptyMap())
    val partialDownloads: StateFlow<Map<String, Long>> = _partialDownloads.asStateFlow()

    private val _downloadState = MutableStateFlow<GgufDownloadState>(GgufDownloadState.Idle)
    val downloadState: StateFlow<GgufDownloadState> = _downloadState.asStateFlow()

    private var activeDownloadJob: Job? = null
    private val downloadSeq = AtomicLong(0L)

    val curatedPresets: List<CuratedGgufPreset> = listOf(
        CuratedGgufPreset(
            id = "qwen25-05b",
            displayName = "Qwen2.5-0.5B-Instruct",
            subtitle = "Modelo principal en español · Rápido y ligero sin internet",
            sizeLabel = "491 MB · Q4_K_M",
            expectedSizeBytes = 491L * 1024L * 1024L,
            fileName = "qwen2.5-0.5b-instruct-q4_k_m.gguf",
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf?download=true"
        ),
        CuratedGgufPreset(
            id = "smollm2-360m",
            displayName = "SmolLM2-360M-Instruct",
            subtitle = "Alternativa ultra compacta para equipos con poca memoria",
            sizeLabel = "386 MB · Q8_0",
            expectedSizeBytes = 386L * 1024L * 1024L,
            fileName = "SmolLM2-360M-Instruct-Q8_0.gguf",
            downloadUrl = "https://huggingface.co/bartowski/SmolLM2-360M-Instruct-GGUF/resolve/main/SmolLM2-360M-Instruct-Q8_0.gguf?download=true"
        ),
        CuratedGgufPreset(
            id = "smollm2-135m",
            displayName = "SmolLM2-135M-Instruct",
            subtitle = "Edición mini rápida (~145 MB) · Conocimiento integrado",
            sizeLabel = "145 MB · Q8_0",
            expectedSizeBytes = 145L * 1024L * 1024L,
            fileName = "SmolLM2-135M-Instruct-Q8_0.gguf",
            downloadUrl = "https://huggingface.co/bartowski/SmolLM2-135M-Instruct-GGUF/resolve/main/SmolLM2-135M-Instruct-Q8_0.gguf?download=true"
        )
    )

    init {
        refreshInstalledModels()
    }

    fun getPartialBytes(fileName: String): Long {
        val partFile = File(modelsDir, "$fileName.part")
        return if (partFile.exists() && partFile.isFile) partFile.length() else 0L
    }

    fun refreshInstalledModels() {
        val files = modelsDir.listFiles().orEmpty()
        val installed = files
            .filter { it.isFile && it.name.endsWith(".gguf", ignoreCase = true) && it.length() > 4 }
            .sortedByDescending { it.lastModified() }
            .map { LocalGgufModel(it.name, it.absolutePath, it.length()) }
        _installedModels.value = installed

        val installedNames = installed.map { it.fileName }.toSet()
        val partials = mutableMapOf<String, Long>()
        var latestPausedCandidate: Pair<File, String>? = null

        files.filter { it.isFile && it.name.endsWith(".gguf.part", ignoreCase = true) }
            .sortedByDescending { it.lastModified() }
            .forEach { partFile ->
                val baseName = partFile.name.removeSuffix(".part")
                if (baseName in installedNames || partFile.length() <= 0L) {
                    if (baseName in installedNames) {
                        partFile.delete()
                    }
                } else {
                    partials[baseName] = partFile.length()
                    if (latestPausedCandidate == null) {
                        latestPausedCandidate = partFile to baseName
                    }
                }
            }
        _partialDownloads.value = partials

        if (_downloadState.value is GgufDownloadState.Idle) {
            latestPausedCandidate?.let { (partFile, baseName) ->
                val preset = curatedPresets.firstOrNull { it.fileName == baseName }
                if (preset != null) {
                    _downloadState.value = GgufDownloadState.Paused(
                        displayName = preset.displayName,
                        fileName = preset.fileName,
                        downloadedBytes = partFile.length(),
                        totalBytes = preset.expectedSizeBytes
                    )
                }
            }
        }
    }

    fun normalizeHuggingFaceUrl(rawInput: String): Pair<String, String>? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val url = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> {
                if (trimmed.contains("huggingface.co/") && trimmed.contains("/blob/")) {
                    trimmed.replace("/blob/", "/resolve/")
                } else {
                    trimmed
                }
            }
            trimmed.count { it == '/' } >= 2 && trimmed.endsWith(".gguf", ignoreCase = true) -> {
                val parts = trimmed.split("/", limit = 3)
                "https://huggingface.co/${parts[0]}/${parts[1]}/resolve/main/${parts[2]}?download=true"
            }
            else -> return null
        }

        val cleanPath = url.substringBefore("?").substringAfterLast("/")
        val fileName = if (cleanPath.endsWith(".gguf", ignoreCase = true)) {
            cleanPath.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        } else {
            "modelo_hf_${System.currentTimeMillis()}.gguf"
        }

        val finalUrl = if (url.contains("huggingface.co/") && !url.contains("download=true")) {
            val separator = if ('?' in url) "&" else "?"
            "${url}${separator}download=true"
        } else {
            url
        }
        return finalUrl to fileName
    }

    suspend fun downloadModel(
        url: String,
        fileName: String,
        displayName: String = fileName,
        expectedBytes: Long = -1L,
        onProgress: ((downloadedBytes: Long, totalBytes: Long, percent: Int) -> Unit)? = null
    ): LocalGgufModel? = coroutineScope {
        val myToken = downloadSeq.incrementAndGet()
        activeDownloadJob?.cancel()
        var result: LocalGgufModel? = null
        val job = launch(Dispatchers.IO) {
            val partFile = File(modelsDir, "$fileName.part")
            val targetFile = File(modelsDir, fileName)
            var resolvedTotal = expectedBytes
            try {
                var existingBytes = if (partFile.exists() && partFile.isFile) partFile.length() else 0L
                val initialPct = if (expectedBytes > 0L && existingBytes > 0L) {
                    ((existingBytes * 100L) / expectedBytes).toInt().coerceIn(0, 100)
                } else {
                    0
                }
                if (downloadSeq.get() == myToken) {
                    _downloadState.value = GgufDownloadState.Downloading(
                        displayName = displayName,
                        fileName = fileName,
                        downloadedBytes = existingBytes,
                        totalBytes = expectedBytes
                    )
                }
                onProgress?.invoke(existingBytes, expectedBytes, initialPct)

                fun buildRequest(offsetBytes: Long): Request {
                    val builder = Request.Builder().url(url)
                    if (offsetBytes > 0L) {
                        builder.header("Range", "bytes=$offsetBytes-")
                    }
                    return builder.build()
                }

                var alreadyFullyDownloaded = false
                var response = client.newCall(buildRequest(existingBytes)).execute()
                if (response.code == 416 && existingBytes > 0L) {
                    val totalFromRange = parseContentRangeTotal(response.header("Content-Range"))
                    response.close()
                    if (totalFromRange > 0L && existingBytes == totalFromRange) {
                        alreadyFullyDownloaded = true
                    } else {
                        partFile.delete()
                        existingBytes = 0L
                        refreshInstalledModels()
                        response = client.newCall(buildRequest(0L)).execute()
                    }
                }

                if (!alreadyFullyDownloaded) {
                    response.use { activeResponse ->
                        if (!activeResponse.isSuccessful) {
                            refreshInstalledModels()
                            if (downloadSeq.get() == myToken) {
                                _downloadState.value = GgufDownloadState.Error(
                                    "No se pudo descargar (HTTP ${activeResponse.code}). Verifica tu conexión."
                                )
                            }
                            return@launch
                        }
                        val body = activeResponse.body ?: run {
                            refreshInstalledModels()
                            if (downloadSeq.get() == myToken) {
                                _downloadState.value = GgufDownloadState.Error("Respuesta vacía del servidor.")
                            }
                            return@launch
                        }

                        val isPartialAppend = activeResponse.code == 206 && existingBytes > 0L
                        if (!isPartialAppend && activeResponse.code == 200) {
                            existingBytes = 0L
                        }

                        val contentLength = body.contentLength()
                        resolvedTotal = if (isPartialAppend) {
                            val fromHeader = parseContentRangeTotal(activeResponse.header("Content-Range"))
                            when {
                                fromHeader > 0L -> fromHeader
                                contentLength > 0L -> existingBytes + contentLength
                                else -> expectedBytes
                            }
                        } else {
                            if (contentLength > 0L) contentLength else expectedBytes
                        }

                        var downloaded = existingBytes
                        val buffer = ByteArray(64 * 1024)

                        body.byteStream().use { input ->
                            FileOutputStream(partFile, isPartialAppend).use { output ->
                                var lastEmit = 0L
                                var lastPercent = -1
                                while (true) {
                                    ensureActive()
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                    downloaded += read
                                    val now = System.currentTimeMillis()
                                    val pct = if (resolvedTotal > 0L) {
                                        ((downloaded * 100L) / resolvedTotal).toInt().coerceIn(0, 100)
                                    } else {
                                        0
                                    }
                                    if (now - lastEmit > 140L || pct != lastPercent) {
                                        lastEmit = now
                                        lastPercent = pct
                                        if (downloadSeq.get() == myToken) {
                                            _downloadState.value = GgufDownloadState.Downloading(
                                                displayName = displayName,
                                                fileName = fileName,
                                                downloadedBytes = downloaded,
                                                totalBytes = resolvedTotal
                                            )
                                        }
                                        onProgress?.invoke(downloaded, resolvedTotal, pct)
                                    }
                                }
                                output.flush()
                            }
                        }
                    }
                }

                if (!hasValidGgufHeader(partFile)) {
                    partFile.delete()
                    refreshInstalledModels()
                    if (downloadSeq.get() == myToken) {
                        _downloadState.value = GgufDownloadState.Error(
                            "El archivo descargado no tiene encabezado GGUF válido."
                        )
                    }
                    return@launch
                }

                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
                refreshInstalledModels()
                val installed = LocalGgufModel(targetFile.name, targetFile.absolutePath, targetFile.length())
                result = installed
                if (downloadSeq.get() == myToken) {
                    _downloadState.value = GgufDownloadState.Completed(installed)
                }
            } catch (e: CancellationException) {
                val savedBytes = if (partFile.exists()) partFile.length() else 0L
                refreshInstalledModels()
                if (downloadSeq.get() == myToken) {
                    _downloadState.value = if (savedBytes > 0L) {
                        GgufDownloadState.Paused(
                            displayName = displayName,
                            fileName = fileName,
                            downloadedBytes = savedBytes,
                            totalBytes = resolvedTotal
                        )
                    } else {
                        GgufDownloadState.Idle
                    }
                }
                throw e
            } catch (e: Exception) {
                refreshInstalledModels()
                if (downloadSeq.get() == myToken) {
                    _downloadState.value = GgufDownloadState.Error(
                        e.localizedMessage ?: "Error de red al descargar el modelo."
                    )
                }
            }
        }
        activeDownloadJob = job
        job.join()
        result
    }

    fun cancelDownload() {
        val current = _downloadState.value
        activeDownloadJob?.cancel()
        activeDownloadJob = null
        if (current is GgufDownloadState.Downloading) {
            val partFile = File(modelsDir, "${current.fileName}.part")
            val savedBytes = maxOf(
                if (partFile.exists()) partFile.length() else 0L,
                current.downloadedBytes
            )
            if (savedBytes > 0L) {
                _downloadState.value = GgufDownloadState.Paused(
                    displayName = current.displayName,
                    fileName = current.fileName,
                    downloadedBytes = savedBytes,
                    totalBytes = current.totalBytes
                )
            } else {
                _downloadState.value = GgufDownloadState.Idle
            }
            refreshInstalledModels()
        } else if (current !is GgufDownloadState.Paused) {
            _downloadState.value = GgufDownloadState.Idle
            refreshInstalledModels()
        }
    }

    fun clearDownloadStatus() {
        if (_downloadState.value !is GgufDownloadState.Downloading) {
            _downloadState.value = GgufDownloadState.Idle
            refreshInstalledModels()
        }
    }

    suspend fun importLocalGguf(uri: Uri): Result<LocalGgufModel> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = resolveFileName(uri) ?: "modelo_local_${System.currentTimeMillis()}.gguf"
            val safeName = rawName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .let { if (it.endsWith(".gguf", ignoreCase = true)) it else "$it.gguf" }
            val tempFile = File(modelsDir, "$safeName.importing")
            val finalFile = File(modelsDir, safeName)

            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: error("No se pudo leer el archivo seleccionado.")

            if (!hasValidGgufHeader(tempFile)) {
                tempFile.delete()
                error("El archivo seleccionado no es un modelo .gguf válido.")
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
            refreshInstalledModels()
            LocalGgufModel(finalFile.name, finalFile.absolutePath, finalFile.length())
        }
    }

    fun deleteModel(fileName: String) {
        val target = File(modelsDir, fileName)
        if (target.exists()) {
            target.delete()
        }
        val partFile = File(modelsDir, "$fileName.part")
        if (partFile.exists()) {
            partFile.delete()
        }
        refreshInstalledModels()
    }

    private fun hasValidGgufHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 4) return false
        return runCatching {
            FileInputStream(file).use { fis ->
                val header = ByteArray(4)
                val read = fis.read(header)
                read == 4 &&
                    header[0] == 'G'.code.toByte() &&
                    header[1] == 'G'.code.toByte() &&
                    header[2] == 'U'.code.toByte() &&
                    header[3] == 'F'.code.toByte()
            }
        }.getOrDefault(false)
    }

    private fun resolveFileName(uri: Uri): String? {
        appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx != -1 && cursor.moveToFirst()) {
                return cursor.getString(nameIdx)
            }
        }
        return uri.lastPathSegment?.substringAfterLast("/")
    }

    companion object {
        @Volatile
        private var INSTANCE: GgufModelManager? = null

        fun getInstance(context: Context): GgufModelManager {
            val appCtx = context.applicationContext
            val existing = INSTANCE
            if (existing != null && existing.appContext === appCtx) {
                return existing
            }
            return synchronized(this) {
                val current = INSTANCE
                if (current != null && current.appContext === appCtx) {
                    current
                } else {
                    GgufModelManager(appCtx).also { INSTANCE = it }
                }
            }
        }

        fun parseContentRangeTotal(contentRangeHeader: String?): Long {
            val raw = contentRangeHeader?.trim() ?: return -1L
            val totalPart = raw.substringAfter("/", "").trim()
            if (totalPart.isEmpty() || totalPart == "*") return -1L
            return totalPart.toLongOrNull() ?: -1L
        }
    }
}

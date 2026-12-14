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

    private val _downloadState = MutableStateFlow<GgufDownloadState>(GgufDownloadState.Idle)
    val downloadState: StateFlow<GgufDownloadState> = _downloadState.asStateFlow()

    private var activeDownloadJob: Job? = null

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
        )
    )

    init {
        refreshInstalledModels()
    }

    fun refreshInstalledModels() {
        val list = modelsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".gguf", ignoreCase = true) && it.length() > 4 }
            ?.sortedByDescending { it.lastModified() }
            ?.map { LocalGgufModel(it.name, it.absolutePath, it.length()) }
            .orEmpty()
        _installedModels.value = list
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
        activeDownloadJob?.cancel()
        var result: LocalGgufModel? = null
        val job = launch(Dispatchers.IO) {
            val partFile = File(modelsDir, "$fileName.part")
            val targetFile = File(modelsDir, fileName)
            try {
                _downloadState.value = GgufDownloadState.Downloading(
                    displayName = displayName,
                    fileName = fileName,
                    downloadedBytes = 0L,
                    totalBytes = expectedBytes
                )
                onProgress?.invoke(0L, expectedBytes, 0)

                val request = Request.Builder().url(url).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        _downloadState.value = GgufDownloadState.Error(
                            "No se pudo descargar (HTTP ${response.code}). Verifica tu conexión o el enlace."
                        )
                        return@launch
                    }
                    val body = response.body ?: run {
                        _downloadState.value = GgufDownloadState.Error("Respuesta vacía del servidor.")
                        return@launch
                    }
                    val contentLength = body.contentLength()
                    val resolvedTotal = if (contentLength > 0L) contentLength else expectedBytes
                    var downloaded = 0L
                    val buffer = ByteArray(64 * 1024)

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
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
                                    _downloadState.value = GgufDownloadState.Downloading(
                                        displayName = displayName,
                                        fileName = fileName,
                                        downloadedBytes = downloaded,
                                        totalBytes = resolvedTotal
                                    )
                                    onProgress?.invoke(downloaded, resolvedTotal, pct)
                                }
                            }
                            output.flush()
                        }
                    }
                }

                if (!hasValidGgufHeader(partFile)) {
                    partFile.delete()
                    _downloadState.value = GgufDownloadState.Error(
                        "El archivo descargado no tiene encabezado GGUF válido."
                    )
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
                _downloadState.value = GgufDownloadState.Completed(installed)
            } catch (e: CancellationException) {
                partFile.delete()
                _downloadState.value = GgufDownloadState.Idle
                throw e
            } catch (e: Exception) {
                partFile.delete()
                _downloadState.value = GgufDownloadState.Error(
                    e.localizedMessage ?: "Error de red al descargar el modelo."
                )
            }
        }
        activeDownloadJob = job
        job.join()
        result
    }

    fun cancelDownload() {
        activeDownloadJob?.cancel()
        activeDownloadJob = null
        _downloadState.value = GgufDownloadState.Idle
    }

    fun clearDownloadStatus() {
        if (_downloadState.value !is GgufDownloadState.Downloading) {
            _downloadState.value = GgufDownloadState.Idle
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
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: GgufModelManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}

package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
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
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class GitHubReleaseInfo(
    val tagName: String,
    val releaseName: String,
    val changelog: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val apkFileName: String
)

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data class Available(val release: GitHubReleaseInfo) : AppUpdateState
    data class Downloading(
        val release: GitHubReleaseInfo,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : AppUpdateState {
        val progress: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

        val percent: Int
            get() = (progress * 100f).toInt().coerceIn(0, 100)
    }

    data class ReadyToInstall(
        val release: GitHubReleaseInfo,
        val apkFile: File
    ) : AppUpdateState

    data object UpToDate : AppUpdateState
    data class NotConfigured(val message: String) : AppUpdateState
    data class Error(
        val message: String,
        val retryRelease: GitHubReleaseInfo? = null
    ) : AppUpdateState
}

enum class InstallLaunchResult {
    Launched,
    NeedsUnknownSourcesPermission,
    Failed
}

class AppUpdateManager private constructor(context: Context) {

    private val appContext = context.applicationContext

    private val updatesDir: File by lazy {
        File(appContext.cacheDir, "updates").apply {
            if (!exists()) mkdirs()
        }
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val _updateState = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val updateState: StateFlow<AppUpdateState> = _updateState.asStateFlow()

    private var downloadJob: Job? = null

    fun isRepoConfigured(): Boolean {
        val parts = GITHUB_REPO.trim().split("/").filter { it.isNotBlank() }
        return parts.size == 2
    }

    suspend fun checkForUpdate(silent: Boolean = false) = withContext(Dispatchers.IO) {
        if (!isRepoConfigured()) {
            if (!silent) {
                _updateState.value = AppUpdateState.NotConfigured(
                    "Servicio de actualizaciones no disponible."
                )
            }
            return@withContext
        }

        if (_updateState.value is AppUpdateState.Downloading) return@withContext
        if (!silent) {
            _updateState.value = AppUpdateState.Checking
        }

        try {
            val cleanRepo = GITHUB_REPO.trim().trim('/')
            val apiUrl = "https://api.github.com/repos/$cleanRepo/releases/latest"
            val request = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("Cache-Control", "no-cache")
                .header("User-Agent", "LumenAI-Android/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    _updateState.value = if (silent) AppUpdateState.Idle else AppUpdateState.UpToDate
                    return@withContext
                }
                if (!response.isSuccessful) {
                    if (!silent) {
                        _updateState.value = AppUpdateState.Error(
                            "No se pudo verificar si hay actualizaciones (HTTP ${response.code})."
                        )
                    }
                    return@withContext
                }
                val bodyString = response.body?.string().orEmpty()
                val latest = parseLatestReleaseJson(
                    jsonString = bodyString,
                    currentVersionName = BuildConfig.VERSION_NAME,
                    currentVersionCode = BuildConfig.VERSION_CODE
                )

                _updateState.value = when {
                    latest != null -> AppUpdateState.Available(latest)
                    silent -> AppUpdateState.Idle
                    else -> AppUpdateState.UpToDate
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!silent) {
                _updateState.value = AppUpdateState.Error(
                    e.localizedMessage ?: "Error de conexión al buscar actualizaciones."
                )
            }
        }
    }

    suspend fun downloadAndPrepareUpdate(release: GitHubReleaseInfo): File? = coroutineScope {
        downloadJob?.cancel()
        var installedApk: File? = null
        val job = launch(Dispatchers.IO) {
            val partFile = File(updatesDir, "${release.apkFileName}.part")
            val targetFile = File(updatesDir, release.apkFileName)
            try {
                _updateState.value = AppUpdateState.Downloading(
                    release = release,
                    downloadedBytes = 0L,
                    totalBytes = release.apkSizeBytes
                )

                val request = Request.Builder()
                    .url(release.apkUrl)
                    .header("User-Agent", "LumenAI-Android/${BuildConfig.VERSION_NAME}")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        _updateState.value = AppUpdateState.Error(
                            message = "No se pudo descargar la actualización (HTTP ${response.code}).",
                            retryRelease = release
                        )
                        return@launch
                    }
                    val body = response.body ?: run {
                        _updateState.value = AppUpdateState.Error(
                            message = "Respuesta vacía al descargar la actualización.",
                            retryRelease = release
                        )
                        return@launch
                    }
                    val contentLength = body.contentLength()
                    val resolvedTotal = if (contentLength > 0L) contentLength else release.apkSizeBytes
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
                                    _updateState.value = AppUpdateState.Downloading(
                                        release = release,
                                        downloadedBytes = downloaded,
                                        totalBytes = resolvedTotal
                                    )
                                }
                            }
                            output.flush()
                        }
                    }
                }

                if (!hasValidApkZipHeader(partFile)) {
                    partFile.delete()
                    _updateState.value = AppUpdateState.Error(
                        message = "El archivo de actualización descargado no es válido.",
                        retryRelease = release
                    )
                    return@launch
                }

                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
                installedApk = targetFile
                _updateState.value = AppUpdateState.ReadyToInstall(release, targetFile)
            } catch (e: CancellationException) {
                partFile.delete()
                _updateState.value = AppUpdateState.Available(release)
                throw e
            } catch (e: Exception) {
                partFile.delete()
                _updateState.value = AppUpdateState.Error(
                    message = e.localizedMessage ?: "Error al descargar la actualización.",
                    retryRelease = release
                )
            }
        }
        downloadJob = job
        job.join()
        installedApk
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
    }

    fun dismissUpdatePrompt() {
        if (_updateState.value !is AppUpdateState.Downloading) {
            _updateState.value = AppUpdateState.Idle
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun launchApkInstaller(apkFile: File): InstallLaunchResult {
        if (!apkFile.exists()) return InstallLaunchResult.Failed
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { appContext.startActivity(settingsIntent) }
            return InstallLaunchResult.NeedsUnknownSourcesPermission
        }

        return runCatching {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            appContext.startActivity(installIntent)
            InstallLaunchResult.Launched
        }.getOrElse {
            InstallLaunchResult.Failed
        }
    }

    private fun hasValidApkZipHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 4) return false
        return runCatching {
            FileInputStream(file).use { fis ->
                val header = ByteArray(4)
                val read = fis.read(header)
                read == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        }.getOrDefault(false)
    }

    companion object {
        private const val GITHUB_REPO = "lxexecutorexecutor-sudo/Lemon"

        @Volatile
        private var INSTANCE: AppUpdateManager? = null

        fun getInstance(context: Context): AppUpdateManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppUpdateManager(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun parseLatestReleaseJson(
            jsonString: String,
            currentVersionName: String,
            currentVersionCode: Int
        ): GitHubReleaseInfo? {
            if (jsonString.isBlank()) return null
            val root = runCatching { JSONObject(jsonString) }.getOrNull() ?: return null
            if (root.optBoolean("draft", false)) return null

            val tagName = root.optString("tag_name").trim()
            if (tagName.isEmpty()) return null
            if (!isRemoteVersionNewer(tagName, currentVersionName, currentVersionCode)) {
                return null
            }

            val assets = root.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name").trim()
                val downloadUrl = asset.optString("browser_download_url").trim()
                if (assetName.endsWith(".apk", ignoreCase = true) && downloadUrl.isNotEmpty()) {
                    val releaseTitle = root.optString("name").trim().ifEmpty { tagName }
                    val changelog = root.optString("body").trim()
                    val size = asset.optLong("size", -1L)
                    return GitHubReleaseInfo(
                        tagName = tagName,
                        releaseName = releaseTitle,
                        changelog = changelog,
                        apkUrl = downloadUrl,
                        apkSizeBytes = size,
                        apkFileName = assetName
                    )
                }
            }
            return null
        }

        fun isRemoteVersionNewer(
            remoteTag: String,
            currentVersionName: String,
            currentVersionCode: Int
        ): Boolean {
            val plusCodeMatch = Regex("""\+(\d+)$""").find(remoteTag.trim())
            if (plusCodeMatch != null) {
                val remoteCode = plusCodeMatch.groupValues[1].toIntOrNull()
                if (remoteCode != null) {
                    return remoteCode > currentVersionCode
                }
            }

            val remoteParts = extractVersionParts(remoteTag)
            val currentParts = extractVersionParts(currentVersionName)
            if (remoteParts.isEmpty()) return false

            val maxLen = maxOf(remoteParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r > c) return true
                if (r < c) return false
            }
            return false
        }

        private fun extractVersionParts(raw: String): List<Int> {
            val clean = raw.substringBefore("+").trim()
            return Regex("""\d+""").findAll(clean)
                .mapNotNull { it.value.toIntOrNull() }
                .toList()
        }
    }
}

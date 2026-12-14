package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.DeviceAccountManager
import com.example.data.gguf.GgufModelManager
import com.example.update.AppUpdateManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Lumen AI", appName)
    }

    @Test
    fun `device account initializes with local LMN identifier`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = DeviceAccountManager(context)
        val account = manager.ensureAccountInitialized()
        assertTrue(account.deviceId.startsWith("LMN-"))
        assertEquals(false, account.hasCompletedWelcome)
    }

    @Test
    fun `huggingface blob and shorthand urls normalize to direct download`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ggufManager = GgufModelManager.getInstance(context)

        val fromBlob = ggufManager.normalizeHuggingFaceUrl(
            "https://huggingface.co/miusuario/mirepo/blob/main/mi-modelo.gguf"
        )
        assertNotNull(fromBlob)
        assertEquals(
            "https://huggingface.co/miusuario/mirepo/resolve/main/mi-modelo.gguf?download=true",
            fromBlob?.first
        )
        assertEquals("mi-modelo.gguf", fromBlob?.second)

        val fromShorthand = ggufManager.normalizeHuggingFaceUrl("miusuario/mirepo/custom.gguf")
        assertNotNull(fromShorthand)
        assertEquals(
            "https://huggingface.co/miusuario/mirepo/resolve/main/custom.gguf?download=true",
            fromShorthand?.first
        )
        assertEquals("custom.gguf", fromShorthand?.second)
    }

    @Test
    fun `first curated model is Qwen2_5-0_5B-Instruct with 491 MB size`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ggufManager = GgufModelManager.getInstance(context)
        val firstPreset = ggufManager.curatedPresets.first()

        assertEquals("Qwen2.5-0.5B-Instruct", firstPreset.displayName)
        assertTrue(firstPreset.sizeLabel.contains("491 MB"))
        assertEquals(491L * 1024L * 1024L, firstPreset.expectedSizeBytes)
    }

    @Test
    fun `github release version comparison and apk extraction work`() {
        assertTrue(AppUpdateManager.isRemoteVersionNewer("v1.1", "1.0", 1))
        assertTrue(AppUpdateManager.isRemoteVersionNewer("v2.0.0", "1.0", 1))
        assertFalse(AppUpdateManager.isRemoteVersionNewer("v1.0", "1.0", 1))
        assertFalse(AppUpdateManager.isRemoteVersionNewer("v0.9", "1.0", 1))

        val json = """
            {
              "tag_name": "v1.2",
              "name": "Lumen AI 1.2",
              "body": "Mejoras de velocidad",
              "draft": false,
              "assets": [
                {
                  "name": "lumen-ai-v1.2.apk",
                  "size": 25000000,
                  "browser_download_url": "https://github.com/user/repo/releases/download/v1.2/lumen-ai-v1.2.apk"
                }
              ]
            }
        """.trimIndent()

        val newer = AppUpdateManager.parseLatestReleaseJson(json, "1.0", 1)
        assertNotNull(newer)
        assertEquals("v1.2", newer?.tagName)
        assertEquals("lumen-ai-v1.2.apk", newer?.apkFileName)

        val sameVersion = AppUpdateManager.parseLatestReleaseJson(json, "1.2", 2)
        assertNull(sameVersion)
    }

    @Test
    fun `partial model file preserves paused progress and parses content range`() {
        assertEquals(2048L, GgufModelManager.parseContentRangeTotal("bytes 100-999/2048"))
        assertEquals(491520L, GgufModelManager.parseContentRangeTotal("bytes */491520"))
        assertEquals(-1L, GgufModelManager.parseContentRangeTotal("bytes 0-10/*"))
        assertEquals(-1L, GgufModelManager.parseContentRangeTotal(null))

        val paused = com.example.data.gguf.GgufDownloadState.Paused(
            displayName = "Qwen2.5-0.5B-Instruct",
            fileName = "qwen2.5-0.5b-instruct-q4_k_m.gguf",
            downloadedBytes = 250L,
            totalBytes = 1000L
        )
        assertEquals(25, paused.percent)
        assertEquals(0.25f, paused.progress, 0.001f)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val ggufManager = GgufModelManager.getInstance(context)
        val firstPreset = ggufManager.curatedPresets.first()
        val modelsDir = java.io.File(context.filesDir, "gguf_models").apply { mkdirs() }
        val partFile = java.io.File(modelsDir, "${firstPreset.fileName}.part")
        val savedBytes = firstPreset.expectedSizeBytes / 2L
        java.io.RandomAccessFile(partFile, "rw").use { it.setLength(savedBytes) }

        try {
            ggufManager.clearDownloadStatus()
            assertEquals(savedBytes, ggufManager.getPartialBytes(firstPreset.fileName))
            assertEquals(savedBytes, ggufManager.partialDownloads.value[firstPreset.fileName])
            val restored = ggufManager.downloadState.value as? com.example.data.gguf.GgufDownloadState.Paused
            assertNotNull(restored)
            assertEquals(firstPreset.fileName, restored?.fileName)
            assertEquals(50, restored?.percent)
        } finally {
            partFile.delete()
            ggufManager.clearDownloadStatus()
        }
    }
}

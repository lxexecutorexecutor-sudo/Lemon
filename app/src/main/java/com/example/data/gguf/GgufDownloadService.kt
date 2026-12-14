package com.example.data.gguf

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.notifications.LumenNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

class GgufDownloadService : Service() {

    companion object {
        const val ACTION_START = "com.example.action.START_GGUF_DOWNLOAD"
        const val ACTION_CANCEL = "com.example.action.CANCEL_GGUF_DOWNLOAD"
        private const val EXTRA_URL = "extra_url"
        private const val EXTRA_FILE_NAME = "extra_file_name"
        private const val EXTRA_DISPLAY_NAME = "extra_display_name"
        private const val EXTRA_EXPECTED_BYTES = "extra_expected_bytes"

        private const val CHANNEL_DOWNLOAD_ID = "lumen_model_download_channel"
        private const val FOREGROUND_NOTIF_ID = 4001

        fun startDownload(
            context: Context,
            url: String,
            fileName: String,
            displayName: String,
            expectedBytes: Long = -1L
        ) {
            val intent = Intent(context, GgufDownloadService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_FILE_NAME, fileName)
                putExtra(EXTRA_DISPLAY_NAME, displayName)
                putExtra(EXTRA_EXPECTED_BYTES, expectedBytes)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancelDownload(context: Context) {
            val intent = Intent(context, GgufDownloadService::class.java).apply {
                action = ACTION_CANCEL
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var currentJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = GgufModelManager.getInstance(applicationContext)
        when (intent?.action) {
            ACTION_CANCEL -> {
                currentJob?.cancel()
                manager.cancelDownload()
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val url = intent.getStringExtra(EXTRA_URL).orEmpty()
                val fileName = intent.getStringExtra(EXTRA_FILE_NAME).orEmpty()
                val displayName = intent.getStringExtra(EXTRA_DISPLAY_NAME) ?: fileName
                val expectedBytes = intent.getLongExtra(EXTRA_EXPECTED_BYTES, -1L)

                if (url.isBlank() || fileName.isBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }

                ensureDownloadChannel()
                val existingBytes = manager.getPartialBytes(fileName)
                val initialPercent = if (expectedBytes > 0L && existingBytes > 0L) {
                    ((existingBytes * 100L) / expectedBytes).toInt().coerceIn(0, 100)
                } else {
                    0
                }
                val initialNotification = buildProgressNotification(
                    displayName = displayName,
                    percent = initialPercent,
                    downloadedBytes = existingBytes,
                    totalBytes = expectedBytes
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceCompat.startForeground(
                        this,
                        FOREGROUND_NOTIF_ID,
                        initialNotification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                } else {
                    startForeground(FOREGROUND_NOTIF_ID, initialNotification)
                }

                currentJob?.cancel()
                currentJob = serviceScope.launch {
                    var lastNotifTime = 0L
                    var lastNotifPct = -1
                    val installed = manager.downloadModel(
                        url = url,
                        fileName = fileName,
                        displayName = displayName,
                        expectedBytes = expectedBytes
                    ) { downloaded, total, percent ->
                        val now = System.currentTimeMillis()
                        if (now - lastNotifTime > 450L || percent != lastNotifPct) {
                            lastNotifTime = now
                            lastNotifPct = percent
                            val notif = buildProgressNotification(
                                displayName = displayName,
                                percent = percent,
                                downloadedBytes = downloaded,
                                totalBytes = total
                            )
                            runCatching {
                                NotificationManagerCompat.from(this@GgufDownloadService)
                                    .notify(FOREGROUND_NOTIF_ID, notif)
                            }
                        }
                    }

                    ServiceCompat.stopForeground(
                        this@GgufDownloadService,
                        ServiceCompat.STOP_FOREGROUND_REMOVE
                    )

                    if (installed != null) {
                        LumenNotificationHelper.showNotification(
                            context = applicationContext,
                            title = "$displayName descargado",
                            body = "Listo al 100 %. Ya puedes chatear sin internet en Lumen AI."
                        )
                    }
                    stopSelf(startId)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    private fun ensureDownloadChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_DOWNLOAD_ID,
                "Descargas de modelos",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Progreso de descarga en segundo plano de modelos GGUF."
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildProgressNotification(
        displayName: String,
        percent: Int,
        downloadedBytes: Long,
        totalBytes: Long
    ) = run {
        val openIntent = PendingIntent.getActivity(
            this,
            5001,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val cancelIntent = PendingIntent.getService(
            this,
            5002,
            Intent(this, GgufDownloadService::class.java).apply { action = ACTION_CANCEL },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val sizeText = if (totalBytes > 0L) {
            "$percent% · ${formatMb(downloadedBytes)} / ${formatMb(totalBytes)}"
        } else {
            "$percent% · ${formatMb(downloadedBytes)}"
        }

        NotificationCompat.Builder(this, CHANNEL_DOWNLOAD_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Descargando $displayName")
            .setContentText("$sizeText · Segundo plano")
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, percent, totalBytes <= 0L)
            .setContentIntent(openIntent)
            .addAction(0, "Pausar", cancelIntent)
            .build()
    }

    private fun formatMb(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }
}

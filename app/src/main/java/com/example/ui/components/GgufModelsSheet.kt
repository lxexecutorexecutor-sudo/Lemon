package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.gguf.CuratedGgufPreset
import com.example.data.gguf.GgufDownloadState
import com.example.data.gguf.GgufEngineState
import com.example.data.gguf.LocalGgufModel
import com.example.ui.theme.LumenEmerald
import com.example.ui.theme.LumenEmeraldDark
import com.example.ui.theme.LumenEmeraldSoft
import com.example.ui.theme.LumenError
import com.example.ui.theme.LumenErrorSoft
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GgufModelsBottomSheet(
    installedModels: List<LocalGgufModel>,
    partialBytesMap: Map<String, Long> = emptyMap(),
    curatedPresets: List<CuratedGgufPreset>,
    downloadState: GgufDownloadState,
    engineState: GgufEngineState,
    onDownloadPreset: (CuratedGgufPreset) -> Unit,
    onCancelDownload: () -> Unit,
    onClearDownloadStatus: () -> Unit,
    onActivateModel: (LocalGgufModel) -> Unit,
    onUnloadModel: () -> Unit,
    onDeleteModel: (LocalGgufModel) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = "Modelos",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                EngineStatusBanner(
                    engineState = engineState,
                    onUnload = onUnloadModel
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            GgufDownloaderAndListTab(
                installedModels = installedModels,
                partialBytesMap = partialBytesMap,
                curatedPresets = curatedPresets,
                downloadState = downloadState,
                engineState = engineState,
                onDownloadPreset = onDownloadPreset,
                onCancelDownload = onCancelDownload,
                onClearDownloadStatus = onClearDownloadStatus,
                onActivateModel = onActivateModel,
                onDeleteModel = onDeleteModel
            )
        }
    }
}

@Composable
private fun EngineStatusBanner(
    engineState: GgufEngineState,
    onUnload: () -> Unit
) {
    val (bg, fg, text) = when (engineState) {
        is GgufEngineState.Ready -> Triple(
            LumenEmeraldSoft,
            LumenEmeraldDark,
            "Activo sin internet: ${engineState.model.fileName}"
        )
        is GgufEngineState.Loading -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurface,
            "Cargando en memoria: ${engineState.fileName}…"
        )
        is GgufEngineState.Error -> Triple(
            LumenErrorSoft,
            LumenError,
            engineState.message
        )
        GgufEngineState.Unloaded -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            "Sin modelo activo · Descarga uno disponible abajo"
        )
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.2f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (engineState is GgufEngineState.Loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Icon(
                    imageVector = if (engineState is GgufEngineState.Ready) {
                        AppIcons.WifiOff
                    } else {
                        AppIcons.Memory
                    },
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = fg,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (engineState is GgufEngineState.Ready) {
                TextButton(
                    onClick = onUnload,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("Descargar RAM", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun GgufDownloaderAndListTab(
    installedModels: List<LocalGgufModel>,
    partialBytesMap: Map<String, Long>,
    curatedPresets: List<CuratedGgufPreset>,
    downloadState: GgufDownloadState,
    engineState: GgufEngineState,
    onDownloadPreset: (CuratedGgufPreset) -> Unit,
    onCancelDownload: () -> Unit,
    onClearDownloadStatus: () -> Unit,
    onActivateModel: (LocalGgufModel) -> Unit,
    onDeleteModel: (LocalGgufModel) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        when (downloadState) {
            is GgufDownloadState.Downloading -> {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Descargando ${downloadState.displayName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Segundo plano activo · Puedes pausar y retomar después",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = onCancelDownload,
                                modifier = Modifier.testTag("sheet_pause_download_button")
                            ) {
                                Text("Pausar")
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { downloadState.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.outlineVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "0%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val sizeLabel = if (downloadState.totalBytes > 0L) {
                                "${downloadState.percent}% · ${formatBytes(downloadState.downloadedBytes)} / ${formatBytes(downloadState.totalBytes)}"
                            } else {
                                "${downloadState.percent}% · ${formatBytes(downloadState.downloadedBytes)}"
                            }
                            Text(
                                text = sizeLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "100%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            is GgufDownloadState.Paused -> {
                val matchingPreset = curatedPresets.firstOrNull { it.fileName == downloadState.fileName }
                    ?: curatedPresets.firstOrNull()
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Pausado: ${downloadState.displayName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Avance guardado al ${downloadState.percent}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (matchingPreset != null) {
                                Button(
                                    onClick = { onDownloadPreset(matchingPreset) },
                                    shape = RoundedCornerShape(20.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("sheet_resume_download_button")
                                ) {
                                    Text("Reanudar")
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { downloadState.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.outlineVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "0%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val sizeLabel = if (downloadState.totalBytes > 0L) {
                                "${downloadState.percent}% · ${formatBytes(downloadState.downloadedBytes)} / ${formatBytes(downloadState.totalBytes)}"
                            } else {
                                "${downloadState.percent}% · ${formatBytes(downloadState.downloadedBytes)}"
                            }
                            Text(
                                text = sizeLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "100%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            is GgufDownloadState.Error -> {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = LumenErrorSoft,
                    border = BorderStroke(1.dp, LumenError.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = LumenError,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onClearDownloadStatus) {
                            Text("OK", color = LumenError)
                        }
                    }
                }
            }
            is GgufDownloadState.Completed -> {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = LumenEmeraldSoft,
                    border = BorderStroke(1.dp, LumenEmerald.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = LumenEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Descargado al 100 % · Listo para chatear: ${downloadState.model.fileName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = LumenEmeraldDark,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            GgufDownloadState.Idle -> Unit
        }

        Text(
            text = "Modelos disponibles",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        curatedPresets.forEachIndexed { index, preset ->
            val alreadyInstalled = installedModels.any { it.fileName == preset.fileName }
            val isThisDownloading = downloadState is GgufDownloadState.Downloading &&
                downloadState.fileName == preset.fileName
            val savedBytes = partialBytesMap[preset.fileName] ?: 0L
            val hasSavedProgress = !alreadyInstalled && !isThisDownloading && savedBytes > 0L
            val savedPercent = if (hasSavedProgress && preset.expectedSizeBytes > 0L) {
                ((savedBytes * 100L) / preset.expectedSizeBytes).toInt().coerceIn(1, 99)
            } else {
                0
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (index == 0) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.background,
                border = BorderStroke(
                    1.dp,
                    if (index == 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = preset.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = preset.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (hasSavedProgress) {
                                "${preset.sizeLabel} · Guardado ${formatBytes(savedBytes)} ($savedPercent%)"
                            } else {
                                preset.sizeLabel
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onDownloadPreset(preset) },
                        enabled = !alreadyInstalled && downloadState !is GgufDownloadState.Downloading,
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("download_preset_${preset.id}")
                    ) {
                        Text(
                            when {
                                alreadyInstalled -> "Descargado"
                                isThisDownloading -> "${downloadState.percent}%"
                                hasSavedProgress -> "Reanudar $savedPercent%"
                                else -> "Descargar"
                            }
                        )
                    }
                }
            }
        }

        if (installedModels.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = "Modelos descargados (${installedModels.size})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            installedModels.forEach { model ->
                val isActive = (engineState as? GgufEngineState.Ready)?.model?.fileName == model.fileName
                val isLoading = (engineState as? GgufEngineState.Loading)?.fileName == model.fileName
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isActive) LumenEmeraldSoft else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (isActive) LumenEmerald.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = model.fileName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatBytes(model.sizeBytes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isActive) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = LumenEmerald
                            ) {
                                Text(
                                    text = "Activo",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onActivateModel(model) },
                                enabled = !isLoading,
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(if (isLoading) "Cargando…" else "Activar")
                            }
                        }
                        IconButton(
                            onClick = { onDeleteModel(model) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = AppIcons.DeleteOutline,
                                contentDescription = "Eliminar modelo",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.1f MB", mb)
    }
}

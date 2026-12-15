package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import com.example.R
import com.example.data.AttachmentHelper
import com.example.data.ChatAttachment
import com.example.data.gguf.GgufDownloadState
import com.example.data.gguf.GgufEngineState
import com.example.data.local.MessageEntity
import com.example.ui.InAppPushBanner
import com.example.ui.theme.LumenEmerald
import com.example.ui.theme.LumenEmeraldDark
import com.example.ui.theme.LumenEmeraldSoft
import com.example.ui.theme.LumenError
import com.example.ui.theme.LumenErrorSoft
import com.example.update.AppUpdateState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LumenTopBar(
    engineState: GgufEngineState,
    downloadState: GgufDownloadState,
    onOpenDrawer: () -> Unit,
    onNewChat: () -> Unit,
    onModeBadgeClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("open_drawer_button")
            ) {
                ChatGptTwoLineMenuIcon(
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onModeBadgeClick)
                    .testTag("top_model_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AnimatedLumenLogo(
                        size = 18.dp,
                        showBorder = false
                    )
                    Text(
                        text = "Lumen AI",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    val isReady = engineState is GgufEngineState.Ready
                    val isDownloading = downloadState is GgufDownloadState.Downloading
                    val badgeBg = when {
                        isReady || !isDownloading -> LumenEmeraldSoft
                        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                    }
                    val badgeFg = when {
                        isReady || !isDownloading -> LumenEmeraldDark
                        else -> MaterialTheme.colorScheme.primary
                    }
                    val badgeLabel = when {
                        downloadState is GgufDownloadState.Downloading -> "${downloadState.percent}%"
                        downloadState is GgufDownloadState.Paused -> "${downloadState.percent}% pausado"
                        engineState is GgufEngineState.Ready -> {
                            when {
                                engineState.model.fileName.contains("qwen2.5-0.5b", ignoreCase = true) -> "Qwen2.5"
                                engineState.model.fileName.contains("135m", ignoreCase = true) -> "145 MB"
                                else -> "Offline"
                            }
                        }
                        engineState is GgufEngineState.Loading -> "Cargando…"
                        else -> "Integrada"
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = badgeBg,
                        border = BorderStroke(
                            1.dp,
                            LumenEmerald.copy(alpha = 0.35f)
                        )
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = badgeFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            IconButton(
                onClick = onNewChat,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("new_chat_button")
            ) {
                Icon(
                    imageVector = AppIcons.EditNote,
                    contentDescription = stringResource(R.string.cd_new_chat),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        HorizontalDivider(
            thickness = 0.6.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        )
    }
}

@Composable
private fun ChatGptTwoLineMenuIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val stroke = 2.dp.toPx()
        val y1 = size.height * 0.34f
        val y2 = size.height * 0.66f
        drawLine(
            color = tint,
            start = Offset(size.width * 0.12f, y1),
            end = Offset(size.width * 0.88f, y1),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(size.width * 0.12f, y2),
            end = Offset(size.width * 0.62f, y2),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

private data class PromptSuggestion(
    val category: String,
    val title: String,
    val subtitle: String,
    val fullPrompt: String
)

private val defaultSuggestions = listOf(
    PromptSuggestion(
        category = "Conocimiento",
        title = "Inteligencia Artificial",
        subtitle = "Cómo funcionan los modelos",
        fullPrompt = "¿Qué es la inteligencia artificial y cómo funcionan los modelos de lenguaje?"
    ),
    PromptSuggestion(
        category = "CSS Puro",
        title = "Cuadrado animado",
        subtitle = "Degradado y vista previa",
        fullPrompt = "Crea un cuadrado animado con degradado esmeralda usando solo CSS puro."
    ),
    PromptSuggestion(
        category = "Java",
        title = "Programa en Java",
        subtitle = "Bucle y consola ejecutable",
        fullPrompt = "Escribe un programa completo en Java con un bucle for y salida System.out.println."
    ),
    PromptSuggestion(
        category = "Ciencia",
        title = "Agujeros negros",
        subtitle = "Cómo nacen y qué los define",
        fullPrompt = "Explícame qué son los agujeros negros y cómo se forman."
    )
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatEmptyState(
    accountName: String?,
    engineState: GgufEngineState,
    downloadState: GgufDownloadState,
    hasInstalledModels: Boolean,
    onOpenGgufSheet: () -> Unit,
    onDownloadDefaultModel: () -> Unit,
    onActivateInstalledModel: () -> Unit,
    onCancelDownload: () -> Unit,
    onSuggestionClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    val infiniteTransition = rememberInfiniteTransition(label = "empty_emblem")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.045f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val personalGreeting = remember(accountName) {
        val clean = accountName?.trim().orEmpty()
        if (clean.isNotEmpty() && !clean.equals("Mi perfil", ignoreCase = true)) {
            "Hola, $clean · ¿Qué exploramos?"
        } else {
            "¿En qué te puedo ayudar?"
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 560.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(380)) + scaleIn(
                    initialScale = 0.88f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedLumenLogo(
                        size = 70.dp,
                        modifier = Modifier.scale(pulse)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = personalGreeting,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = LumenEmeraldSoft,
                        border = BorderStroke(1.dp, LumenEmerald.copy(alpha = 0.28f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onOpenGgufSheet)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.AutoAwesome,
                                contentDescription = null,
                                tint = LumenEmeraldDark,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = when {
                                    engineState is GgufEngineState.Ready -> "Modelo local activo · ${engineState.model.fileName}"
                                    hasInstalledModels -> "IA integrada activa · Modelo listo para activar"
                                    else -> "IA integrada activa · Lista para conversar"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = LumenEmeraldDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (downloadState is GgufDownloadState.Downloading ||
                        downloadState is GgufDownloadState.Paused ||
                        downloadState is GgufDownloadState.Error ||
                        engineState is GgufEngineState.Loading
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        ModelSetupGateCard(
                            engineState = engineState,
                            downloadState = downloadState,
                            hasInstalledModels = hasInstalledModels,
                            onDownloadDefaultModel = onDownloadDefaultModel,
                            onActivateInstalledModel = onActivateInstalledModel,
                            onCancelDownload = onCancelDownload,
                            onOpenGgufSheet = onOpenGgufSheet
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(460, delayMillis = 80)) + slideInVertically(
                    initialOffsetY = { 30 },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    maxItemsInEachRow = 2
                ) {
                    defaultSuggestions.forEach { suggestion ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .widthIn(min = 148.dp, max = 250.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onSuggestionClick(suggestion.fullPrompt) }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = suggestion.category.uppercase(Locale.getDefault()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LumenEmeraldDark,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Text(
                                    text = suggestion.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = suggestion.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelSetupGateCard(
    engineState: GgufEngineState,
    downloadState: GgufDownloadState,
    hasInstalledModels: Boolean,
    onDownloadDefaultModel: () -> Unit,
    onActivateInstalledModel: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenGgufSheet: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when {
                downloadState is GgufDownloadState.Downloading -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = downloadState.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Descargando en segundo plano…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = "${downloadState.percent}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { downloadState.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.outlineVariant
                    )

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
                        val sizeText = if (downloadState.totalBytes > 0L) {
                            "${formatMegabytes(downloadState.downloadedBytes)} / ${formatMegabytes(downloadState.totalBytes)}"
                        } else {
                            formatMegabytes(downloadState.downloadedBytes)
                        }
                        Text(
                            text = sizeText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "100%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = "Puedes salir de la app; la descarga continúa en segundo plano y al llegar al 100 % se desbloqueará el chat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = onCancelDownload,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("empty_cancel_download_button")
                    ) {
                        Text("Pausar y guardar progreso")
                    }
                }

                downloadState is GgufDownloadState.Paused -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = downloadState.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Descarga pausada · Progreso guardado",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = "${downloadState.percent}% guardado",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { downloadState.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.outlineVariant
                    )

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
                        val sizeText = if (downloadState.totalBytes > 0L) {
                            "${formatMegabytes(downloadState.downloadedBytes)} / ${formatMegabytes(downloadState.totalBytes)}"
                        } else {
                            formatMegabytes(downloadState.downloadedBytes)
                        }
                        Text(
                            text = sizeText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "100%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = "Tu descarga quedó guardada. Cuando quieras puedes continuarla desde el ${downloadState.percent}%.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = onDownloadDefaultModel,
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("empty_resume_download_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Reanudar descarga (${downloadState.percent}%)")
                    }

                    TextButton(
                        onClick = onOpenGgufSheet,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .testTag("empty_open_models_button")
                    ) {
                        Text("Ver todos los modelos")
                    }
                }

                engineState is GgufEngineState.Loading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.4.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Preparando ${engineState.fileName}…",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Desbloqueando el chat sin internet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                downloadState is GgufDownloadState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = LumenErrorSoft,
                        border = BorderStroke(1.dp, LumenError.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = LumenError,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Button(
                        onClick = onDownloadDefaultModel,
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("empty_retry_download_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Reanudar descarga")
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Qwen2.5-0.5B-Instruct",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "491 MB · Q4_K_M · Funciona 100 % sin internet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = "491 MB",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = if (hasInstalledModels) {
                            "Ya tienes un modelo descargado. Actívalo para empezar a chatear."
                        } else {
                            "Descárgalo primero (0 % a 100 %, también en segundo plano) para desbloquear el chat."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (hasInstalledModels) {
                        Button(
                            onClick = onActivateInstalledModel,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("empty_activate_installed_button")
                        ) {
                            Text("Activar modelo para chatear")
                        }
                    } else {
                        Button(
                            onClick = onDownloadDefaultModel,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("empty_download_default_button")
                        ) {
                            Icon(
                                imageVector = AppIcons.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Descargar Qwen2.5-0.5B-Instruct (491 MB)")
                        }
                    }

                    TextButton(
                        onClick = onOpenGgufSheet,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .testTag("empty_open_models_button")
                    ) {
                        Text("Ver todos los modelos (incluye 145 MB)")
                    }
                }
            }
        }
    }
}

private fun formatMegabytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.1f MB", mb)
    }
}

@Composable
fun ChatMessageList(
    messages: List<MessageEntity>,
    streamingMessageId: String?,
    expandedCodeBlockKeys: Set<String>,
    onToggleCodeExpanded: (String) -> Unit,
    onRegenerateLast: () -> Unit,
    onQuickFollowUp: (String) -> Unit,
    onReusePrompt: (String) -> Unit,
    onSendAsNotification: (String) -> Unit,
    onViewAttachment: (ChatAttachment) -> Unit,
    onPreviewCode: (CodePreviewRequest) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var autoFollowBottom by remember { mutableStateOf(true) }
    var isProgrammaticScroll by remember { mutableStateOf(false) }
    var previousMessageCount by remember { mutableIntStateOf(messages.size) }
    val latestMessages = rememberUpdatedState(messages)

    // Immediately stop auto-follow on ANY manual user drag upward, and never fight the user's finger
    val nestedScrollConnection = remember(listState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    if (available.y > 0.5f) {
                        autoFollowBottom = false
                    } else if (available.y < -0.5f && !listState.canScrollForward) {
                        autoFollowBottom = true
                    }
                }
                return Offset.Zero
            }
        }
    }

    // Pause auto-follow immediately whenever the user starts dragging manually
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                autoFollowBottom = false
            }
        }
    }

    // Re-enable auto-follow only when the user manually scrolls back to the bottom
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress to listState.canScrollForward }
            .collect { (scrolling, canScrollForward) ->
                if (!isProgrammaticScroll) {
                    if (!scrolling && !canScrollForward) {
                        autoFollowBottom = true
                    } else if (scrolling && canScrollForward) {
                        autoFollowBottom = false
                    }
                }
            }
    }

    // Single non-restarting collector for streaming auto-follow: avoids cancelling coroutines on every token
    LaunchedEffect(listState) {
        snapshotFlow {
            val current = latestMessages.value
            Triple(current.size, current.lastOrNull()?.content?.length ?: 0, autoFollowBottom)
        }.collect { (size, _, shouldFollow) ->
            if (size == 0) return@collect
            val current = latestMessages.value
            val lastMsg = current.lastOrNull()
            val userJustSent = size > previousMessageCount && lastMsg?.role == "user"
            previousMessageCount = size
            if (userJustSent) {
                autoFollowBottom = true
            }
            if (autoFollowBottom && shouldFollow && !listState.isScrollInProgress) {
                isProgrammaticScroll = true
                try {
                    listState.scrollToItem(index = size, scrollOffset = 0)
                } finally {
                    isProgrammaticScroll = false
                }
            }
        }
    }

    val lastAssistantId = remember(messages) {
        messages.lastOrNull { it.role == "assistant" }?.id
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.Center)
                .nestedScroll(nestedScrollConnection)
        ) {
            items(
                items = messages,
                key = { it.id }
            ) { message ->
                if (message.role == "user") {
                    UserMessageBubble(
                        message = message,
                        onViewAttachment = onViewAttachment,
                        onReusePrompt = onReusePrompt
                    )
                } else {
                    val isStreaming = message.id == streamingMessageId
                    val isLastAssistant = message.id == lastAssistantId
                    AssistantMessageRow(
                        message = message,
                        isStreaming = isStreaming,
                        isLastAssistant = isLastAssistant,
                        expandedCodeBlockKeys = expandedCodeBlockKeys,
                        onToggleCodeExpanded = onToggleCodeExpanded,
                        onRegenerate = onRegenerateLast,
                        onQuickFollowUp = onQuickFollowUp,
                        onNotify = { onSendAsNotification(message.content) },
                        onPreviewCode = onPreviewCode
                    )
                }
            }
            item(key = "bottom_anchor_spacer") {
                Spacer(modifier = Modifier.height(14.dp))
            }
        }

        AnimatedVisibility(
            visible = !autoFollowBottom && listState.canScrollForward,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.9f),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.9f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, LumenEmerald.copy(alpha = 0.45f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable {
                        autoFollowBottom = true
                        scope.launch {
                            isProgrammaticScroll = true
                            try {
                                listState.animateScrollToItem(index = messages.size, scrollOffset = 0)
                            } finally {
                                isProgrammaticScroll = false
                            }
                        }
                    }
                    .testTag("jump_to_bottom_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Ir al final",
                        tint = LumenEmeraldDark,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Ir al final",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

private fun formatMessageTime(timestampMillis: Long): String {
    return runCatching {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestampMillis))
    }.getOrDefault("")
}

@Composable
private fun UserMessageBubble(
    message: MessageEntity,
    onViewAttachment: (ChatAttachment) -> Unit,
    onReusePrompt: (String) -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    var showTools by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(Unit) { visible = true }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1600L)
            copied = false
        }
    }
    val attachments = remember(message.attachmentsJson) {
        AttachmentHelper.decodeList(message.attachmentsJson)
    }
    val timeLabel = remember(message.createdAt) { formatMessageTime(message.createdAt) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + slideInVertically(
            initialOffsetY = { 18 },
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMedium
            )
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 6.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 6.dp))
                    .clickable { showTools = !showTools }
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (attachments.isNotEmpty()) {
                        MessageAttachmentsColumn(
                            attachments = attachments,
                            onViewAttachment = onViewAttachment
                        )
                    }
                    if (message.content.isNotBlank()) {
                        Text(
                            text = message.content,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (timeLabel.isNotBlank()) {
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                            modifier = Modifier.align(Alignment.End)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showTools && message.content.isNotBlank()) {
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactPillAction(
                        icon = if (copied) Icons.Outlined.Check else AppIcons.ContentCopy,
                        label = if (copied) "Copiado" else "Copiar",
                        tint = if (copied) LumenEmeraldDark else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = {
                            clipboard.setText(AnnotatedString(message.content))
                            copied = true
                        }
                    )
                    CompactPillAction(
                        icon = AppIcons.EditNote,
                        label = "Editar",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = {
                            onReusePrompt(message.content)
                            showTools = false
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantMessageRow(
    message: MessageEntity,
    isStreaming: Boolean,
    isLastAssistant: Boolean,
    expandedCodeBlockKeys: Set<String>,
    onToggleCodeExpanded: (String) -> Unit,
    onRegenerate: () -> Unit,
    onQuickFollowUp: (String) -> Unit,
    onNotify: () -> Unit,
    onPreviewCode: (CodePreviewRequest) -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val timeLabel = remember(message.createdAt) { formatMessageTime(message.createdAt) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800L)
            copied = false
        }
    }

    val followUpSuggestions = remember(message.content, isLastAssistant, isStreaming) {
        if (!isLastAssistant || isStreaming || message.content.isBlank()) {
            emptyList()
        } else if (message.content.contains("```")) {
            listOf("Explicar paso a paso", "Dame un ejemplo", "Más simple")
        } else {
            listOf("Explícalo más simple", "Dame un ejemplo", "Profundiza más")
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        AnimatedLumenLogo(
            size = 32.dp,
            modifier = Modifier.padding(top = 2.dp)
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                Text(
                    text = "Lumen AI",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (timeLabel.isNotBlank() && !isStreaming) {
                    Text(
                        text = "· $timeLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            RichAssistantMessageBody(
                rawContent = message.content,
                isStreaming = isStreaming,
                onPreviewCode = onPreviewCode,
                messageId = message.id,
                expandedCodeBlockKeys = expandedCodeBlockKeys,
                onToggleCodeExpanded = onToggleCodeExpanded
            )

            if (!isStreaming && message.content.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactPillAction(
                        icon = if (copied) Icons.Outlined.Check else AppIcons.ContentCopy,
                        label = if (copied) "Copiado" else "Copiar",
                        tint = if (copied) LumenEmeraldDark else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = {
                            val cleaned = RichMessageParser.parseAssistantContent(
                                message.content,
                                isStreaming = false
                            ).bodyText.ifBlank { message.content }
                            clipboardManager.setText(AnnotatedString(cleaned))
                            copied = true
                        }
                    )

                    if (isLastAssistant) {
                        CompactPillAction(
                            icon = Icons.Outlined.Refresh,
                            label = "Regenerar",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = onRegenerate
                        )
                    }

                    CompactPillAction(
                        icon = AppIcons.NotificationsActive,
                        label = "Guardar aviso",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = onNotify
                    )
                }
            }

            if (followUpSuggestions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    followUpSuggestions.forEach { chip ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = LumenEmeraldSoft.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, LumenEmerald.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { onQuickFollowUp(chip) }
                                .testTag("followup_chip_${chip.lowercase().replace(" ", "_")}")
                        ) {
                            Text(
                                text = chip,
                                style = MaterialTheme.typography.labelMedium,
                                color = LumenEmeraldDark,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactPillAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint
            )
        }
    }
}

@Composable
fun ChatComposer(
    text: String,
    pendingAttachments: List<ChatAttachment> = emptyList(),
    isGenerating: Boolean,
    isChatUnlocked: Boolean,
    isDownloading: Boolean,
    downloadPercent: Int,
    pausedPercent: Int? = null,
    onTextChanged: (String) -> Unit,
    onRemoveAttachment: (String) -> Unit = {},
    onViewAttachment: (ChatAttachment) -> Unit = {},
    onSend: () -> Unit,
    onStop: () -> Unit,
    onQuickActionsClick: () -> Unit,
    onOpenModels: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasContent = text.isNotBlank() || pendingAttachments.isNotEmpty()
    val canSend = isChatUnlocked && (hasContent || isGenerating)
    val buttonColor by animateColorAsState(
        targetValue = when {
            !isChatUnlocked -> MaterialTheme.colorScheme.outlineVariant
            isGenerating -> MaterialTheme.colorScheme.primary
            hasContent -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = tween(200),
        label = "send_bg"
    )
    val buttonScale by animateFloatAsState(
        targetValue = if (canSend) 1f else 0.94f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "send_scale"
    )

    val borderColor by animateColorAsState(
        targetValue = if (hasContent || isGenerating) {
            LumenEmerald.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = tween(220),
        label = "composer_border"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = 1.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (pendingAttachments.isNotEmpty()) {
                    PendingAttachmentsStrip(
                        attachments = pendingAttachments,
                        onViewAttachment = onViewAttachment,
                        onRemoveAttachment = onRemoveAttachment
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    IconButton(
                        onClick = onQuickActionsClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("quick_actions_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_quick_actions),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp, max = 140.dp)
                            .padding(horizontal = 4.dp, vertical = 11.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (text.isEmpty()) {
                            val hintText = when {
                                isDownloading -> "Pregunta lo que quieras · Modelo al $downloadPercent%"
                                pausedPercent != null -> "Pregunta lo que quieras…"
                                pendingAttachments.isNotEmpty() -> "Pregunta sobre tus archivos…"
                                else -> stringResource(R.string.chat_placeholder)
                            }
                            Text(
                                text = hintText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = text,
                            onValueChange = onTextChanged,
                            maxLines = 6,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(LumenEmerald),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                                imeAction = ImeAction.Send
                            ),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (hasContent && !isGenerating) onSend()
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chat_input")
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Surface(
                        shape = CircleShape,
                        color = buttonColor,
                        modifier = Modifier
                            .padding(bottom = 4.dp, end = 2.dp)
                            .size(38.dp)
                            .scale(buttonScale)
                            .clip(CircleShape)
                            .clickable(enabled = canSend) {
                                if (isGenerating) onStop() else onSend()
                            }
                            .testTag("send_message_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            AnimatedContent(
                                targetState = isGenerating,
                                transitionSpec = {
                                    (fadeIn(tween(150)) + scaleIn(initialScale = 0.8f)) togetherWith
                                        (fadeOut(tween(120)) + scaleOut(targetScale = 0.8f))
                                },
                                label = "send_stop_icon"
                            ) { generating ->
                                Icon(
                                    imageVector = if (generating) AppIcons.Stop else AppIcons.ArrowUpward,
                                    contentDescription = stringResource(
                                        if (generating) R.string.cd_stop_generation else R.string.cd_send_message
                                    ),
                                    tint = if (canSend) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FloatingPushBanner(
    banner: InAppPushBanner?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = banner != null,
        enter = fadeIn(tween(220)) + slideInVertically(
            initialOffsetY = { -it },
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMedium
            )
        ),
        exit = fadeOut(tween(180)) + slideOutVertically(targetOffsetY = { -it }),
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (banner != null) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AppIcons.NotificationsActive,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = banner.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = banner.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MandatoryAppUpdateDialog(
    updateState: AppUpdateState,
    isOnline: Boolean,
    onUpdateClick: () -> Unit,
    onInstallClick: () -> Unit
) {
    val shouldShow = when (updateState) {
        is AppUpdateState.ReadyToInstall -> true
        is AppUpdateState.Available,
        is AppUpdateState.Downloading -> isOnline
        is AppUpdateState.Error -> isOnline && updateState.retryRelease != null
        else -> false
    }
    if (!shouldShow) return

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = LumenEmeraldSoft,
                        border = BorderStroke(1.dp, LumenEmerald.copy(alpha = 0.35f)),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AppIcons.CloudDownload,
                                contentDescription = null,
                                tint = LumenEmeraldDark,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    when (updateState) {
                        is AppUpdateState.Available -> {
                            Text(
                                text = "Actualización disponible",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = LumenEmeraldSoft
                            ) {
                                Text(
                                    text = "Versión ${updateState.release.tagName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = LumenEmeraldDark,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = updateState.release.changelog.ifBlank {
                                    "Hay una nueva versión de Lumen AI lista para instalar y continuar."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = onUpdateClick,
                                shape = RoundedCornerShape(26.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("mandatory_update_button")
                            ) {
                                Text("Actualizar ahora", style = MaterialTheme.typography.titleSmall)
                            }
                        }

                        is AppUpdateState.Downloading -> {
                            Text(
                                text = "Actualizando Lumen AI",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Descargando versión ${updateState.release.tagName}…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            LinearProgressIndicator(
                                progress = { updateState.progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.outlineVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "0%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${updateState.percent}%",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "100%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        is AppUpdateState.ReadyToInstall -> {
                            Text(
                                text = "Actualización lista",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Toca instalar para completar la actualización a ${updateState.release.tagName} sin perder tus chats.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = onInstallClick,
                                shape = RoundedCornerShape(26.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("mandatory_install_button")
                            ) {
                                Text("Instalar actualización", style = MaterialTheme.typography.titleSmall)
                            }
                        }

                        is AppUpdateState.Error -> {
                            Text(
                                text = "No se pudo completar",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = LumenErrorSoft,
                                border = BorderStroke(1.dp, LumenError.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = updateState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LumenError,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                            Button(
                                onClick = onUpdateClick,
                                shape = RoundedCornerShape(26.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("mandatory_retry_button")
                            ) {
                                Text("Reintentar actualización", style = MaterialTheme.typography.titleSmall)
                            }
                        }

                        else -> Unit
                    }
                }
            }
        }
    }
}




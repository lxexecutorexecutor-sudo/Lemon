package com.example.ui.components

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LumenEmerald
import com.example.ui.theme.LumenEmeraldDark
import com.example.ui.theme.LumenEmeraldSoft
import kotlinx.coroutines.delay

private data class WebConsoleEntry(
    val level: String,
    val message: String
)

private class WebConsoleBridge(
    private val onEntry: (WebConsoleEntry) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun post(level: String, message: String) {
        mainHandler.post {
            onEntry(WebConsoleEntry(level = level.lowercase(), message = message))
        }
    }
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun CodePreviewDialog(
    request: CodePreviewRequest,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Vista previa, 1 = Código, 2 = Consola
    var darkCanvas by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }
    val consoleEntries = remember(request) { mutableStateListOf<WebConsoleEntry>() }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800L)
            copied = false
        }
    }

    val isCssPreview = request.language.lowercase() in setOf("css", "scss")
    val isWebPreview = request.language.lowercase() in setOf(
        "html", "htm", "css", "scss", "svg", "javascript", "js"
    )
    var combineWithHtml by remember(request) {
        mutableStateOf(!isCssPreview && request.companionHtml.isNotBlank())
    }
    val htmlDocument = remember(request, darkCanvas, combineWithHtml) {
        if (isWebPreview) {
            RichMessageParser.buildHtmlDocument(
                code = request.code,
                language = request.language,
                companionHtml = request.companionHtml,
                companionCss = request.companionCss,
                companionJs = request.companionJs,
                darkCanvas = darkCanvas,
                useCompanionHtml = combineWithHtml
            )
        } else {
            ""
        }
    }
    val javaInspection = remember(request) {
        if (!isWebPreview) RichMessageParser.inspectJavaCode(request.code) else null
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.88f)
                    .widthIn(max = 680.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(SyntaxHighlighter.badgeColorFor(request.language))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Vista ${request.language.uppercase()}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = when {
                                isCssPreview && combineWithHtml && request.companionHtml.isNotBlank() ->
                                    "CSS combinado con el HTML del mensaje"
                                isCssPreview -> "Vista previa visual de estilos CSS"
                                isWebPreview && request.companionHtml.isNotBlank() ->
                                    "Combinado con el HTML del mensaje"
                                isWebPreview -> "Renderizado en vivo sin internet"
                                else -> "Inspector de estructura y consola Java"
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isWebPreview) {
                            IconButton(
                                onClick = {
                                    consoleEntries.clear()
                                    reloadKey++
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("preview_reload_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Recargar vista previa",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(request.code))
                                copied = true
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = if (copied) Icons.Outlined.Check else AppIcons.ContentCopy,
                                contentDescription = "Copiar código",
                                tint = if (copied) LumenEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cerrar vista previa",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PreviewTabChip(
                            label = if (isWebPreview) "Vista previa" else "Consola",
                            selected = activeTab == 0,
                            onClick = { activeTab = 0 },
                            tag = "preview_tab_main"
                        )
                        PreviewTabChip(
                            label = "Código",
                            selected = activeTab == 1,
                            onClick = { activeTab = 1 },
                            tag = "preview_tab_code"
                        )
                        if (isWebPreview) {
                            val consoleLabel = if (consoleEntries.isEmpty()) {
                                "Consola"
                            } else {
                                "Consola (${consoleEntries.size})"
                            }
                            PreviewTabChip(
                                label = consoleLabel,
                                selected = activeTab == 2,
                                onClick = { activeTab = 2 },
                                tag = "preview_tab_console"
                            )
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (darkCanvas) Color(0xFF14161B) else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable {
                                        darkCanvas = !darkCanvas
                                        consoleEntries.clear()
                                        reloadKey++
                                    }
                                    .testTag("preview_theme_toggle")
                            ) {
                                Text(
                                    text = if (darkCanvas) "Fondo oscuro" else "Fondo blanco",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (darkCanvas) Color.White else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                            if (isCssPreview && request.companionHtml.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (combineWithHtml) LumenEmeraldSoft else MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(
                                        1.dp,
                                        if (combineWithHtml) LumenEmerald.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable {
                                            combineWithHtml = !combineWithHtml
                                            consoleEntries.clear()
                                            reloadKey++
                                        }
                                        .testTag("preview_css_html_toggle")
                                ) {
                                    Text(
                                        text = if (combineWithHtml) "Con HTML" else "Solo CSS",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (combineWithHtml) LumenEmeraldDark else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (activeTab) {
                            0 -> {
                                if (isWebPreview) {
                                    AndroidView(
                                        factory = { ctx ->
                                            WebView(ctx).apply {
                                                setBackgroundColor(
                                                    if (darkCanvas) android.graphics.Color.parseColor("#0F1117")
                                                    else android.graphics.Color.WHITE
                                                )
                                                webViewClient = WebViewClient()
                                                webChromeClient = object : WebChromeClient() {
                                                    override fun onConsoleMessage(cm: ConsoleMessage?): Boolean {
                                                        if (cm != null) {
                                                            val lvl = cm.messageLevel()?.name?.lowercase() ?: "log"
                                                            val msg = cm.message().orEmpty()
                                                            if (msg.isNotBlank()) {
                                                                consoleEntries.add(WebConsoleEntry(lvl, msg))
                                                            }
                                                        }
                                                        return true
                                                    }
                                                }
                                                addJavascriptInterface(
                                                    WebConsoleBridge { entry ->
                                                        if (consoleEntries.size < 120) {
                                                            consoleEntries.add(entry)
                                                        }
                                                    },
                                                    "LumenConsole"
                                                )
                                                settings.javaScriptEnabled = true
                                                settings.domStorageEnabled = true
                                                settings.allowFileAccess = false
                                                settings.allowContentAccess = false
                                                settings.useWideViewPort = true
                                                settings.loadWithOverviewMode = false
                                                settings.textZoom = 100
                                                tag = Pair(htmlDocument, reloadKey)
                                                loadDataWithBaseURL(
                                                    "https://lumen.local/",
                                                    htmlDocument,
                                                    "text/html",
                                                    "UTF-8",
                                                    null
                                                )
                                            }
                                        },
                                        update = { webView ->
                                            webView.setBackgroundColor(
                                                if (darkCanvas) android.graphics.Color.parseColor("#0F1117")
                                                else android.graphics.Color.WHITE
                                            )
                                            val signature = Pair(htmlDocument, reloadKey)
                                            if (webView.tag != signature) {
                                                webView.tag = signature
                                                webView.loadDataWithBaseURL(
                                                    "https://lumen.local/",
                                                    htmlDocument,
                                                    "text/html",
                                                    "UTF-8",
                                                    null
                                                )
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else if (javaInspection != null) {
                                    JavaInspectionView(
                                        inspection = javaInspection,
                                        code = request.code
                                    )
                                }
                            }
                            1 -> {
                                NumberedCodeScrollView(
                                    code = request.code,
                                    language = request.language
                                )
                            }
                            else -> {
                                WebConsoleView(
                                    entries = consoleEntries,
                                    onClear = { consoleEntries.clear() }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(request.code))
                                copied = true
                            },
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (copied) "Copiado" else "Copiar código")
                        }
                        Button(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(22.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cerrar")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    if (selected) {
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(18.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            modifier = Modifier.testTag(tag)
        ) {
            Text(label)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(18.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            modifier = Modifier.testTag(tag)
        ) {
            Text(label)
        }
    }
}

@Composable
private fun WebConsoleView(
    entries: List<WebConsoleEntry>,
    onClear: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Mensajes de consola (${entries.size})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (entries.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            val text = entries.joinToString("\n") { "[${it.level}] ${it.message}" }
                            clipboard.setText(AnnotatedString(text))
                        },
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("Copiar", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onClear,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("Limpiar", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF0D1117),
            border = BorderStroke(1.dp, Color(0xFF30363D)),
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            if (entries.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Sin mensajes en consola todavía.\nUsa console.log(...) en tu código para ver la salida aquí.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF8B949E)
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    entries.forEach { entry ->
                        val color = when (entry.level) {
                            "error" -> Color(0xFFFF7B72)
                            "warn", "warning" -> Color(0xFFF2CC60)
                            else -> Color(0xFFE6EDF3)
                        }
                        Text(
                            text = "> ${entry.message}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            color = color
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JavaInspectionView(
    inspection: JavaInspectionResult,
    code: String
) {
    val clipboard = LocalClipboardManager.current
    var copiedOut by remember { mutableStateOf(false) }

    LaunchedEffect(copiedOut) {
        if (copiedOut) {
            delay(1800L)
            copiedOut = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (inspection.classNames.isNotEmpty() || inspection.fieldSignatures.isNotEmpty() || inspection.methodSignatures.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Estructura Java",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (inspection.classNames.isNotEmpty()) {
                        Text(
                            text = "Clases: ${inspection.classNames.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (inspection.fieldSignatures.isNotEmpty()) {
                        Text(
                            text = "Variables: ${inspection.fieldSignatures.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (inspection.methodSignatures.isNotEmpty()) {
                        Text(
                            text = "Métodos: ${inspection.methodSignatures.joinToString(" · ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF0D1117),
            border = BorderStroke(1.dp, Color(0xFF30363D)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Consola de salida",
                        style = MaterialTheme.typography.labelLarge,
                        color = LumenEmerald
                    )
                    if (inspection.consoleLines.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF21262D),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    clipboard.setText(AnnotatedString(inspection.consoleLines.joinToString("\n")))
                                    copiedOut = true
                                }
                        ) {
                            Text(
                                text = if (copiedOut) "✓ Copiado" else "Copiar salida",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (copiedOut) Color(0xFF6EE7B7) else Color(0xFFD6DCE5),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                if (inspection.consoleLines.isNotEmpty()) {
                    SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            inspection.consoleLines.forEach { out ->
                                Text(
                                    text = "> $out",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    color = Color(0xFFE6EDF3)
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = inspection.note ?: "Sin salida de consola directa.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF8B949E)
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = LumenEmeraldSoft,
            border = BorderStroke(1.dp, LumenEmerald.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Código fuente (${code.lines().size} líneas)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = LumenEmeraldDark,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }

        NumberedCodeScrollView(
            code = code,
            language = "java",
            modifier = Modifier.heightIn(min = 140.dp, max = 320.dp)
        )
    }
}

@Composable
fun NumberedCodeScrollView(
    code: String,
    language: String,
    modifier: Modifier = Modifier
) {
    val lines = remember(code) { code.lines() }
    val highlightedLines = remember(code, language) {
        lines.map { line -> SyntaxHighlighter.highlight(line, language) }
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0D1117),
        border = BorderStroke(1.dp, Color(0xFF30363D)),
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        SelectionContainer {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    highlightedLines.forEachIndexed { idx, annotatedLine ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = String.format("%3d", idx + 1),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = Color(0xFF6E7681)
                            )
                            Text(
                                text = annotatedLine,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

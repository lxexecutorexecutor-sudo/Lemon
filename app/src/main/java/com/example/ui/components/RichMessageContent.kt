package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LumenEmerald
import kotlinx.coroutines.delay

@Composable
fun RichAssistantMessageBody(
    rawContent: String,
    isStreaming: Boolean,
    onPreviewCode: (CodePreviewRequest) -> Unit,
    modifier: Modifier = Modifier,
    messageId: String = ""
) {
    val parsed = remember(rawContent, isStreaming) {
        RichMessageParser.parseAssistantContent(rawContent, isStreaming)
    }
    val segments = remember(parsed.bodyText) {
        RichMessageParser.parseSegments(parsed.bodyText)
    }

    val companionHtml = remember(segments) {
        segments.filterIsInstance<MessageSegment.CodeBlock>()
            .filter { it.language == "html" || it.language == "htm" || it.language == "svg" }
            .joinToString("\n\n") { it.code }
    }
    val companionCss = remember(segments) {
        segments.filterIsInstance<MessageSegment.CodeBlock>()
            .filter { it.language == "css" || it.language == "scss" }
            .joinToString("\n\n") { it.code }
    }
    val companionJs = remember(segments) {
        segments.filterIsInstance<MessageSegment.CodeBlock>()
            .filter { it.language == "javascript" || it.language == "js" }
            .joinToString("\n\n") { it.code }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (parsed.thinkingText.isNotBlank() || parsed.isThinkingInProgress) {
            ThinkingDisclosureCard(
                thinkingText = parsed.thinkingText,
                isThinking = parsed.isThinkingInProgress
            )
        }

        if (segments.isEmpty() && isStreaming && !parsed.isThinkingInProgress && parsed.thinkingText.isBlank()) {
            StreamingPulseRow(label = "Pensando…")
        } else if (segments.isEmpty() && isStreaming && parsed.thinkingText.isNotBlank() && !parsed.isThinkingInProgress) {
            StreamingPulseRow(label = "Escribiendo respuesta…")
        } else {
            segments.forEachIndexed { index, segment ->
                val isLast = index == segments.lastIndex
                when (segment) {
                    is MessageSegment.MarkdownText -> {
                        val display = if (isStreaming && isLast && parsed.bodyText.isNotBlank()) {
                            "${segment.text} ●"
                        } else {
                            segment.text
                        }
                        FormattedMarkdownText(text = display)
                    }
                    is MessageSegment.CodeBlock -> {
                        val lang = segment.language.lowercase()
                        val blockKey = "${messageId}_code_$index"
                        key(blockKey) {
                            CodeBlockCard(
                                block = segment,
                                blockKey = blockKey,
                                onPreview = {
                                    onPreviewCode(
                                        CodePreviewRequest(
                                            language = segment.language,
                                            code = segment.code,
                                            companionHtml = if (lang in setOf("css", "scss", "javascript", "js")) companionHtml else "",
                                            companionCss = if (lang in setOf("html", "htm", "svg", "javascript", "js")) companionCss else "",
                                            companionJs = if (lang in setOf("html", "htm", "css", "scss", "svg")) companionJs else ""
                                        )
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingPulseRow(label: String) {
    val infiniteTransition = rememberInfiniteTransition(label = "thinking_dot")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(top = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = alpha))
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ThinkingDisclosureCard(
    thinkingText: String,
    isThinking: Boolean
) {
    var expanded by remember(isThinking) { mutableStateOf(isThinking) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { expanded = !expanded }
            .testTag("thinking_disclosure_card")
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = AppIcons.Psychology,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isThinking) "Pensando…" else "Cómo piensa Lumen AI",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) AppIcons.ExpandLess else AppIcons.ExpandMore,
                    contentDescription = if (expanded) "Ocultar pensamiento" else "Ver pensamiento",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(
                visible = expanded && thinkingText.isNotBlank(),
                enter = fadeIn(tween(180)) + expandVertically(),
                exit = fadeOut(tween(140)) + shrinkVertically()
            ) {
                Column {
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = thinkingText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun FormattedMarkdownText(text: String) {
    val annotated = remember(text) { buildSimpleMarkdown(text) }
    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface
    )
}

private fun buildSimpleMarkdown(input: String): AnnotatedString {
    return buildAnnotatedString {
        val lines = input.lines()
        lines.forEachIndexed { idx, rawLine ->
            val line = when {
                rawLine.startsWith("### ") -> rawLine.removePrefix("### ").trim()
                rawLine.startsWith("## ") -> rawLine.removePrefix("## ").trim()
                rawLine.startsWith("# ") -> rawLine.removePrefix("# ").trim()
                rawLine.startsWith("- ") -> "• ${rawLine.removePrefix("- ")}"
                rawLine.startsWith("* ") -> "• ${rawLine.removePrefix("* ")}"
                else -> rawLine
            }
            val isHeading = rawLine.startsWith("#")
            if (isHeading) {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    appendInlineMarkdown(line)
                }
            } else {
                appendInlineMarkdown(line)
            }
            if (idx < lines.lastIndex) append('\n')
        }
    }
}

private fun AnnotatedString.Builder.appendInlineMarkdown(line: String) {
    var i = 0
    while (i < line.length) {
        if (i + 1 < line.length && line[i] == '*' && line[i + 1] == '*') {
            val end = line.indexOf("**", startIndex = i + 2)
            if (end != -1) {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(line.substring(i + 2, end))
                }
                i = end + 2
                continue
            }
        }
        if (line[i] == '`') {
            val end = line.indexOf('`', startIndex = i + 1)
            if (end != -1) {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = Color(0xFFECEEF2),
                        fontSize = 13.sp
                    )
                ) {
                    append(" ${line.substring(i + 1, end)} ")
                }
                i = end + 1
                continue
            }
        }
        append(line[i])
        i++
    }
}

private const val COLLAPSED_LINE_LIMIT = 14

@Composable
fun CodeBlockCard(
    block: MessageSegment.CodeBlock,
    onPreview: () -> Unit,
    modifier: Modifier = Modifier,
    blockKey: String = ""
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    var expanded by rememberSaveable(blockKey) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800L)
            copied = false
        }
    }

    val allLines = remember(block.code) { block.code.lines() }
    val totalLines = allLines.size
    val isCollapsible = totalLines > COLLAPSED_LINE_LIMIT + 2
    val visibleLines = remember(allLines, expanded, isCollapsible) {
        if (isCollapsible && !expanded) allLines.take(COLLAPSED_LINE_LIMIT) else allLines
    }
    val highlightedLines = remember(visibleLines, block.language) {
        visibleLines.map { line -> SyntaxHighlighter.highlight(line, block.language) }
    }
    val previewSupported = remember(block.language) {
        RichMessageParser.isPreviewable(block.language)
    }
    val accentColor = remember(block.language) {
        SyntaxHighlighter.badgeColorFor(block.language)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF0D1117),
        border = BorderStroke(1.dp, Color(0xFF30363D)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("code_block_card_${block.language}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top bar with language pill, line count, Ver button, and Copiar button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF161B22))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                    Text(
                        text = block.language.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFE6EDF3)
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF21262D)
                    ) {
                        Text(
                            text = if (totalLines == 1) "1 línea" else "$totalLines líneas",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF8B949E),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (previewSupported) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = LumenEmerald.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, LumenEmerald.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onPreview)
                                .testTag("code_preview_button_${block.language}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.PlayArrow,
                                    contentDescription = "Ver vista previa",
                                    tint = Color(0xFF6EE7B7),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Ver",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF6EE7B7)
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (copied) LumenEmerald.copy(alpha = 0.22f) else Color(0xFF21262D),
                        border = BorderStroke(
                            1.dp,
                            if (copied) LumenEmerald.copy(alpha = 0.55f) else Color(0xFF30363D)
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                clipboard.setText(AnnotatedString(block.code))
                                copied = true
                            }
                            .testTag("code_copy_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (copied) Icons.Outlined.Check else AppIcons.ContentCopy,
                                contentDescription = "Copiar código",
                                tint = if (copied) Color(0xFF6EE7B7) else Color(0xFFE6EDF3),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (copied) "Copiado" else "Copiar",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = if (copied) Color(0xFF6EE7B7) else Color(0xFFE6EDF3)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = Color(0xFF21262D))

            // Numbered & syntax-highlighted code box (cuadrado de copia)
            SelectionContainer {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        highlightedLines.indices.forEach { idx ->
                            Text(
                                text = String.format("%2d", idx + 1),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 19.sp,
                                color = Color(0xFF6E7681)
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        highlightedLines.forEach { annotatedLine ->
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

            if (isCollapsible) {
                HorizontalDivider(thickness = 1.dp, color = Color(0xFF21262D))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF161B22))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { expanded = !expanded }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("code_expand_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (expanded) AppIcons.ExpandLess else AppIcons.ExpandMore,
                            contentDescription = null,
                            tint = Color(0xFF79C0FF),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (expanded) "Contraer" else "Ver todo ($totalLines líneas)",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF79C0FF)
                        )
                    }

                    Text(
                        text = if (copied) "✓ Copiado al portapapeles" else "Copiar bloque",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (copied) Color(0xFF6EE7B7) else Color(0xFF8B949E),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                clipboard.setText(AnnotatedString(block.code))
                                copied = true
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

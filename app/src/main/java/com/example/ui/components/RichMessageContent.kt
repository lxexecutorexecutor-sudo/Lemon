package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LumenEmerald
import com.example.ui.theme.LumenEmeraldDark
import com.example.ui.theme.LumenEmeraldSoft
import kotlinx.coroutines.delay

data class ParsedAssistantContent(
    val thinkingText: String,
    val isThinkingInProgress: Boolean,
    val bodyText: String
)

sealed interface MessageSegment {
    data class MarkdownText(val text: String) : MessageSegment
    data class CodeBlock(
        val language: String,
        val code: String,
        val isClosed: Boolean
    ) : MessageSegment
}

data class CodePreviewRequest(
    val language: String,
    val code: String,
    val companionCss: String = "",
    val companionJs: String = ""
)

data class JavaInspectionResult(
    val classNames: List<String>,
    val methodSignatures: List<String>,
    val consoleLines: List<String>,
    val note: String?
)

object RichMessageParser {

    private val thinkCompleteRegex = Regex(
        pattern = "<(think|thought)>(.*?)</\\1>",
        options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val thinkOpenRegex = Regex(
        pattern = "<(think|thought)>(.*)$",
        options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    fun parseAssistantContent(raw: String, isStreaming: Boolean): ParsedAssistantContent {
        if (raw.isEmpty()) {
            return ParsedAssistantContent("", false, "")
        }

        val thoughts = mutableListOf<String>()
        var remaining = thinkCompleteRegex.replace(raw) { match ->
            val inner = match.groupValues[2].trim()
            if (inner.isNotEmpty()) thoughts.add(inner)
            ""
        }

        var inProgress = false
        val openMatch = thinkOpenRegex.find(remaining)
        if (openMatch != null) {
            val inner = openMatch.groupValues[2].trim()
            if (inner.isNotEmpty()) thoughts.add(inner)
            remaining = remaining.substring(0, openMatch.range.first)
            inProgress = isStreaming
        }

        return ParsedAssistantContent(
            thinkingText = thoughts.joinToString("\n\n").trim(),
            isThinkingInProgress = inProgress,
            bodyText = remaining.trim()
        )
    }

    fun parseSegments(body: String): List<MessageSegment> {
        if (body.isBlank()) return emptyList()
        val segments = mutableListOf<MessageSegment>()
        val lines = body.lines()
        val textBuffer = StringBuilder()
        val codeBuffer = StringBuilder()
        var inCode = false
        var codeLang = ""

        fun flushText() {
            val txt = textBuffer.toString().trim()
            if (txt.isNotEmpty()) {
                segments.add(MessageSegment.MarkdownText(txt))
            }
            textBuffer.clear()
        }

        for (line in lines) {
            val trimmed = line.trimStart()
            if (trimmed.startsWith("```")) {
                if (!inCode) {
                    flushText()
                    inCode = true
                    codeLang = trimmed.removePrefix("```").trim().lowercase()
                    codeBuffer.clear()
                } else {
                    val codeText = codeBuffer.toString().trimEnd()
                    segments.add(
                        MessageSegment.CodeBlock(
                            language = resolveLanguage(codeLang, codeText),
                            code = codeText,
                            isClosed = true
                        )
                    )
                    inCode = false
                    codeLang = ""
                    codeBuffer.clear()
                }
            } else if (inCode) {
                if (codeBuffer.isNotEmpty()) codeBuffer.append('\n')
                codeBuffer.append(line)
            } else {
                if (textBuffer.isNotEmpty()) textBuffer.append('\n')
                textBuffer.append(line)
            }
        }

        if (inCode) {
            val codeText = codeBuffer.toString().trimEnd()
            segments.add(
                MessageSegment.CodeBlock(
                    language = resolveLanguage(codeLang, codeText),
                    code = codeText,
                    isClosed = false
                )
            )
        } else {
            flushText()
        }

        return segments
    }

    fun resolveLanguage(explicitLang: String, code: String): String {
        val norm = explicitLang.trim().lowercase()
        if (norm.isNotEmpty()) {
            return when (norm) {
                "htm" -> "html"
                "js" -> "javascript"
                else -> norm
            }
        }
        val sample = code.trim()
        return when {
            sample.startsWith("<!doctype", ignoreCase = true) ||
                sample.contains("<html", ignoreCase = true) ||
                sample.contains("<body", ignoreCase = true) ||
                (sample.contains("<div", ignoreCase = true) && sample.contains("</div", ignoreCase = true)) -> "html"
            sample.contains("public class ", ignoreCase = false) ||
                sample.contains("System.out.print") -> "java"
            Regex("""[.#a-zA-Z0-9_-]+\s*\{[^}]*(color|background|display|margin|padding|font-size)\s*:""").containsMatchIn(sample) -> "css"
            else -> "código"
        }
    }

    fun isPreviewable(language: String): Boolean {
        return language.lowercase() in setOf("html", "htm", "css", "java", "svg", "javascript", "js")
    }

    fun buildHtmlDocument(
        code: String,
        language: String,
        companionCss: String = "",
        companionJs: String = ""
    ): String {
        val lang = language.lowercase()
        if (lang == "css") {
            val extractedClasses = Regex("""\.([a-zA-Z_-][a-zA-Z0-9_-]*)""")
                .findAll(code)
                .map { it.groupValues[1] }
                .distinct()
                .take(8)
                .toList()
            val dynamicSamples = extractedClasses.joinToString("\n") { cls ->
                """<div class="$cls">Elemento .$cls</div>"""
            }
            return """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                  <meta charset="utf-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  <style>
                    body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; padding: 20px; margin: 0; background: #ffffff; color: #0d0d0d; }
                    .lumen-preview-wrap { display: flex; flex-direction: column; gap: 14px; }
                    $code
                  </style>
                </head>
                <body>
                  <div class="lumen-preview-wrap">
                    <header><h1>Vista previa CSS</h1><p>Así se aplican los estilos generados.</p></header>
                    <main class="card container box">
                      <h2>Tarjeta de ejemplo</h2>
                      <p>Texto de muestra con <a href="#">enlace</a> y detalles visuales.</p>
                      <button class="btn button primary">Botón de acción</button>
                      <input type="text" placeholder="Campo de texto" />
                      <ul><li>Elemento uno</li><li>Elemento dos</li></ul>
                    </main>
                    $dynamicSamples
                  </div>
                </body>
                </html>
            """.trimIndent()
        }

        if (lang == "javascript" || lang == "js") {
            return """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                  <meta charset="utf-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  <style>
                    body { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; padding: 16px; background: #ffffff; color: #0d0d0d; }
                    .log-line { padding: 8px 10px; border-bottom: 1px solid #eceef2; font-size: 13px; }
                  </style>
                </head>
                <body>
                  <div id="app"></div>
                  <div id="console"></div>
                  <script>
                    (function() {
                      var out = document.getElementById('console');
                      var origLog = console.log;
                      console.log = function() {
                        var msg = Array.prototype.slice.call(arguments).map(function(a){
                          return typeof a === 'object' ? JSON.stringify(a) : String(a);
                        }).join(' ');
                        var div = document.createElement('div');
                        div.className = 'log-line';
                        div.textContent = '> ' + msg;
                        out.appendChild(div);
                        if (origLog) origLog.apply(console, arguments);
                      };
                      try {
                        $code
                      } catch (e) {
                        console.log('Error: ' + e.message);
                      }
                    })();
                  </script>
                </body>
                </html>
            """.trimIndent()
        }

        val hasFullHtml = code.contains("<html", ignoreCase = true) ||
            code.contains("<!doctype", ignoreCase = true)

        val extraHead = buildString {
            if (companionCss.isNotBlank()) {
                append("<style>\n").append(companionCss).append("\n</style>")
            }
        }
        val extraScript = buildString {
            if (companionJs.isNotBlank()) {
                append("<script>\n").append(companionJs).append("\n</script>")
            }
        }

        return if (hasFullHtml) {
            var doc = code
            if (extraHead.isNotBlank()) {
                doc = if (doc.contains("</head>", ignoreCase = true)) {
                    doc.replaceFirst("</head>", "$extraHead\n</head>", ignoreCase = true)
                } else {
                    "$extraHead\n$doc"
                }
            }
            if (extraScript.isNotBlank()) {
                doc = if (doc.contains("</body>", ignoreCase = true)) {
                    doc.replaceFirst("</body>", "$extraScript\n</body>", ignoreCase = true)
                } else {
                    "$doc\n$extraScript"
                }
            }
            doc
        } else {
            """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                  <meta charset="utf-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  $extraHead
                </head>
                <body>
                  $code
                  $extraScript
                </body>
                </html>
            """.trimIndent()
        }
    }

    fun inspectJavaCode(code: String): JavaInspectionResult {
        val classes = Regex("""\b(?:public\s+|final\s+|abstract\s+)*(?:class|interface|enum)\s+([A-Za-z_][A-Za-z0-9_]*)""")
            .findAll(code)
            .map { it.groupValues[1] }
            .distinct()
            .toList()

        val methods = Regex("""\b(?:public|private|protected)?\s*(?:static\s+)?[A-Za-z0-9_<>\[\]]+\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)""")
            .findAll(code)
            .map { "${it.groupValues[1]}(${it.groupValues[2].trim()})" }
            .filterNot { it.startsWith("if(") || it.startsWith("for(") || it.startsWith("while(") || it.startsWith("switch(") }
            .distinct()
            .toList()

        val vars = linkedMapOf<String, String>()
        val consoleLines = mutableListOf<String>()
        val lines = code.lines()

        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (line.isEmpty() || line.startsWith("//") || line.startsWith("/*") || line.startsWith("*")) {
                i++
                continue
            }

            // Capture simple for(int k = start; k < end; k++) { ... }
            val forMatch = Regex("""for\s*\(\s*int\s+(\w+)\s*=\s*(-?\d+)\s*;\s*\w+\s*(<=|<)\s*(-?\d+)\s*;\s*\w+\+\+\s*\)""").find(line)
            if (forMatch != null) {
                val varName = forMatch.groupValues[1]
                val startVal = forMatch.groupValues[2].toIntOrNull() ?: 0
                val op = forMatch.groupValues[3]
                val endVal = forMatch.groupValues[4].toIntOrNull() ?: 0
                val loopBody = mutableListOf<String>()
                var depth = line.count { it == '{' } - line.count { it == '}' }
                if (depth > 0) {
                    var j = i + 1
                    while (j < lines.size && depth > 0) {
                        val bLine = lines[j]
                        depth += bLine.count { it == '{' } - bLine.count { it == '}' }
                        if (depth > 0 || !bLine.trim().startsWith("}")) {
                            loopBody.add(bLine.trim())
                        }
                        j++
                    }
                    i = j - 1
                }
                val limit = if (op == "<=") endVal else endVal - 1
                var iterCount = 0
                for (v in startVal..limit) {
                    if (iterCount++ >= 30) {
                        consoleLines.add("… (salida truncada)")
                        break
                    }
                    vars[varName] = v.toString()
                    for (b in loopBody) {
                        evalSimpleJavaLine(b, vars, consoleLines)
                    }
                }
                i++
                continue
            }

            evalSimpleJavaLine(line, vars, consoleLines)
            i++
        }

        val note = when {
            consoleLines.isNotEmpty() -> null
            methods.isNotEmpty() || classes.isNotEmpty() ->
                "Estructura Java lista. Agrega System.out.println(...) para ver su salida en consola."
            else -> "Código Java listo para copiar o revisar línea por línea."
        }

        return JavaInspectionResult(
            classNames = classes,
            methodSignatures = methods,
            consoleLines = consoleLines,
            note = note
        )
    }

    private fun evalSimpleJavaLine(
        rawLine: String,
        vars: MutableMap<String, String>,
        console: MutableList<String>
    ) {
        val line = rawLine.trim().removeSuffix(";")
        val decl = Regex("""^(?:String|int|long|double|float|boolean|var)\s+(\w+)\s*=\s*(.+)$""").find(line)
        if (decl != null) {
            val name = decl.groupValues[1]
            val expr = decl.groupValues[2].trim()
            vars[name] = evalJavaExpression(expr, vars)
            return
        }

        val printMatch = Regex("""System\.out\.(println|print)\((.*)\)$""").find(line)
        if (printMatch != null) {
            val fn = printMatch.groupValues[1]
            val arg = printMatch.groupValues[2].trim()
            val value = if (arg.isEmpty()) "" else evalJavaExpression(arg, vars)
            if (fn == "println" || console.isEmpty()) {
                console.add(value)
            } else {
                console[console.lastIndex] = console.last() + value
            }
        }
    }

    private fun evalJavaExpression(expr: String, vars: Map<String, String>): String {
        val parts = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        for (ch in expr) {
            if (ch == '"') {
                inQuotes = !inQuotes
                cur.append(ch)
            } else if (ch == '+' && !inQuotes) {
                parts.add(cur.toString().trim())
                cur.clear()
            } else {
                cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) parts.add(cur.toString().trim())

        if (parts.size == 1) {
            val single = parts[0]
            if (single.startsWith("\"") && single.endsWith("\"") && single.length >= 2) {
                return single.substring(1, single.length - 1)
            }
            vars[single]?.let { return it }
            // Check simple arithmetic like a * b or i + 1
            return single
        }

        val sb = StringBuilder()
        var allNumbers = true
        var numericSum = 0.0
        for (p in parts) {
            val resolved = when {
                p.startsWith("\"") && p.endsWith("\"") && p.length >= 2 -> {
                    allNumbers = false
                    p.substring(1, p.length - 1)
                }
                vars.containsKey(p) -> {
                    val v = vars.getValue(p)
                    val num = v.toDoubleOrNull()
                    if (num != null) numericSum += num else allNumbers = false
                    v
                }
                p.toDoubleOrNull() != null -> {
                    numericSum += p.toDouble()
                    p
                }
                else -> {
                    allNumbers = false
                    p
                }
            }
            sb.append(resolved)
        }
        return if (allNumbers) {
            if (numericSum % 1.0 == 0.0) numericSum.toLong().toString() else numericSum.toString()
        } else {
            sb.toString()
        }
    }
}

@Composable
fun RichAssistantMessageBody(
    rawContent: String,
    isStreaming: Boolean,
    onPreviewCode: (CodePreviewRequest) -> Unit,
    modifier: Modifier = Modifier
) {
    val parsed = remember(rawContent, isStreaming) {
        RichMessageParser.parseAssistantContent(rawContent, isStreaming)
    }
    val segments = remember(parsed.bodyText) {
        RichMessageParser.parseSegments(parsed.bodyText)
    }

    val companionCss = remember(segments) {
        segments.filterIsInstance<MessageSegment.CodeBlock>()
            .filter { it.language == "css" }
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
                        CodeBlockCard(
                            block = segment,
                            onPreview = {
                                onPreviewCode(
                                    CodePreviewRequest(
                                        language = segment.language,
                                        code = segment.code,
                                        companionCss = if (segment.language == "html") companionCss else "",
                                        companionJs = if (segment.language == "html") companionJs else ""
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

@Composable
fun CodeBlockCard(
    block: MessageSegment.CodeBlock,
    onPreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800L)
            copied = false
        }
    }

    val previewSupported = remember(block.language) {
        RichMessageParser.isPreviewable(block.language)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF14161B),
        border = BorderStroke(1.dp, Color(0xFF282C34)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("code_block_card_${block.language}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1F232B))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.Code,
                        contentDescription = null,
                        tint = Color(0xFF9AA4B2),
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = block.language.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFD6DCE5)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (previewSupported) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = LumenEmerald.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, LumenEmerald.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onPreview)
                                .testTag("code_preview_button_${block.language}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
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
                                    color = Color(0xFF6EE7B7)
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF2B303B),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                clipboard.setText(AnnotatedString(block.code))
                                copied = true
                            }
                            .testTag("code_copy_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (copied) Icons.Outlined.Check else AppIcons.ContentCopy,
                                contentDescription = "Copiar código",
                                tint = if (copied) Color(0xFF6EE7B7) else Color(0xFFD6DCE5),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (copied) "Copiado" else "Copiar",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (copied) Color(0xFF6EE7B7) else Color(0xFFD6DCE5)
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = block.code,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = Color(0xFFECEFF4)
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CodePreviewDialog(
    request: CodePreviewRequest,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Vista previa, 1 = Código

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800L)
            copied = false
        }
    }

    val isWebPreview = request.language.lowercase() in setOf("html", "htm", "css", "svg", "javascript", "js")
    val htmlDocument = remember(request) {
        if (isWebPreview) {
            RichMessageParser.buildHtmlDocument(
                code = request.code,
                language = request.language,
                companionCss = request.companionCss,
                companionJs = request.companionJs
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
                .padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.86f)
                    .widthIn(max = 640.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = AppIcons.Code,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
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
                            Text(
                                text = if (isWebPreview) "Renderizado en vivo sin internet" else "Inspector y consola Java",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (activeTab == 0) {
                            Button(
                                onClick = { activeTab = 0 },
                                shape = RoundedCornerShape(18.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text("Vista previa")
                            }
                            OutlinedButton(
                                onClick = { activeTab = 1 },
                                shape = RoundedCornerShape(18.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text("Código")
                            }
                        } else {
                            OutlinedButton(
                                onClick = { activeTab = 0 },
                                shape = RoundedCornerShape(18.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text("Vista previa")
                            }
                            Button(
                                onClick = { activeTab = 1 },
                                shape = RoundedCornerShape(18.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text("Código")
                            }
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (activeTab == 0) {
                            if (isWebPreview) {
                                AndroidView(
                                    factory = { ctx ->
                                        WebView(ctx).apply {
                                            setBackgroundColor(android.graphics.Color.WHITE)
                                            webViewClient = WebViewClient()
                                            settings.javaScriptEnabled = true
                                            settings.domStorageEnabled = true
                                            settings.allowFileAccess = false
                                            settings.allowContentAccess = false
                                            settings.useWideViewPort = true
                                            settings.loadWithOverviewMode = true
                                            loadDataWithBaseURL(null, htmlDocument, "text/html", "UTF-8", null)
                                        }
                                    },
                                    update = { webView ->
                                        webView.loadDataWithBaseURL(null, htmlDocument, "text/html", "UTF-8", null)
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else if (javaInspection != null) {
                                JavaInspectionView(
                                    inspection = javaInspection,
                                    code = request.code
                                )
                            }
                        } else {
                            NumberedCodeScrollView(code = request.code)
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
private fun JavaInspectionView(
    inspection: JavaInspectionResult,
    code: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (inspection.classNames.isNotEmpty() || inspection.methodSignatures.isNotEmpty()) {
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
            color = Color(0xFF14161B),
            border = BorderStroke(1.dp, Color(0xFF282C34)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Consola de salida",
                    style = MaterialTheme.typography.labelLarge,
                    color = LumenEmerald
                )
                if (inspection.consoleLines.isNotEmpty()) {
                    inspection.consoleLines.forEach { out ->
                        Text(
                            text = "> $out",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            color = Color(0xFFECEFF4)
                        )
                    }
                } else {
                    Text(
                        text = inspection.note ?: "Sin salida de consola directa.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB8C0CC)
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
                color = LumenEmeraldDark,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }

        NumberedCodeScrollView(
            code = code,
            modifier = Modifier.heightIn(min = 140.dp, max = 320.dp)
        )
    }
}

@Composable
private fun NumberedCodeScrollView(
    code: String,
    modifier: Modifier = Modifier
) {
    val lines = remember(code) { code.lines() }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF14161B),
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .horizontalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                lines.forEachIndexed { idx, lineText ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = String.format("%2d", idx + 1),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = Color(0xFF6B7280)
                        )
                        Text(
                            text = lineText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            color = Color(0xFFECEFF4)
                        )
                    }
                }
            }
        }
    }
}

package com.example.ui.components

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sqrt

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
    val companionHtml: String = "",
    val companionCss: String = "",
    val companionJs: String = ""
)

data class JavaInspectionResult(
    val classNames: List<String>,
    val fieldSignatures: List<String>,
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
                    val rawFence = trimmed.removePrefix("```").trim()
                    codeLang = rawFence.split(Regex("\\s+")).firstOrNull().orEmpty().lowercase()
                    codeBuffer.clear()
                } else {
                    val rawCode = codeBuffer.toString().trimEnd()
                    val resolvedLang = resolveLanguage(codeLang, rawCode)
                    val (finalLang, finalCode) = unwrapStyleOnlyCss(resolvedLang, rawCode)
                    segments.add(
                        MessageSegment.CodeBlock(
                            language = finalLang,
                            code = finalCode,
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
            val rawCode = codeBuffer.toString().trimEnd()
            val resolvedLang = resolveLanguage(codeLang, rawCode)
            val (finalLang, finalCode) = unwrapStyleOnlyCss(resolvedLang, rawCode)
            segments.add(
                MessageSegment.CodeBlock(
                    language = finalLang,
                    code = finalCode,
                    isClosed = false
                )
            )
        } else {
            flushText()
        }

        return segments
    }

    private fun unwrapStyleOnlyCss(language: String, code: String): Pair<String, String> {
        if (language != "html" && language != "código") return language to code
        val styleMatches = Regex("""<style[^>]*>(.*?)</style>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .findAll(code)
            .toList()
        if (styleMatches.isEmpty()) return language to code

        val withoutStyles = code
            .replace(Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("""<!DOCTYPE[^>]*>""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""<style[^>]*>.*?</style>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), "")
            .replace(Regex("""</?(?:html|head|meta|title|body|link)[^>]*>""", RegexOption.IGNORE_CASE), "")
            .trim()

        val pureCss = styleMatches.joinToString("\n\n") { it.groupValues[1].trim() }.trim()
        if (pureCss.isEmpty()) return language to code

        if (withoutStyles.isEmpty()) {
            return "css" to pureCss
        }

        // Small local LLMs often emit <!DOCTYPE html><style>...</style><body><div class="cuadrado"></div></body>
        // even when the user asked strictly for CSS. Unwrap into pure CSS when the remaining markup
        // is only trivial empty/label wrapper elements.
        val hasSubstantiveMarkup = Regex(
            """<(script|svg|h1|h2|h3|h4|h5|h6|p|ul|ol|li|table|form|nav|header|footer|section|article|main|img|a|input|textarea|select|video|canvas)\b""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(withoutStyles)

        if (!hasSubstantiveMarkup) {
            val openTagsCount = Regex("""<[a-zA-Z][^/>]*>""").findAll(withoutStyles).count()
            val plainText = withoutStyles.replace(Regex("""<[^>]+>"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (openTagsCount <= 3 && plainText.length <= 24) {
                return "css" to pureCss
            }
        }

        return language to code
    }

    fun resolveLanguage(explicitLang: String, code: String): String {
        val norm = explicitLang.trim().lowercase()
            .substringBefore(':')
            .trim()
        if (norm.isNotEmpty()) {
            return when (norm) {
                "htm", "xhtml" -> "html"
                "scss", "sass" -> "css"
                "js", "mjs", "jsx" -> "javascript"
                "ts", "tsx" -> "typescript"
                "kt", "kts" -> "kotlin"
                "py" -> "python"
                "sh", "bash", "zsh" -> "bash"
                else -> norm
            }
        }
        val sample = code.trim()
        return when {
            sample.contains("public class ", ignoreCase = false) ||
                sample.contains("System.out.print") ||
                sample.contains("public static void main") -> "java"
            Regex("""<style[^>]*>.*</style>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).containsMatchIn(sample) &&
                !Regex("""<(div|p|h1|h2|h3|button|section|main|header|footer|ul|table)\b""", RegexOption.IGNORE_CASE).containsMatchIn(sample) -> "css"
            sample.startsWith("<!doctype", ignoreCase = true) ||
                sample.contains("<html", ignoreCase = true) ||
                sample.contains("<body", ignoreCase = true) ||
                Regex("""<[a-zA-Z][a-zA-Z0-9-]*(\s+[^>]*)?>.*</[a-zA-Z][a-zA-Z0-9-]*>""", RegexOption.DOT_MATCHES_ALL)
                    .containsMatchIn(sample) -> "html"
            sample.contains("@keyframes", ignoreCase = true) ||
                sample.contains(":root", ignoreCase = true) ||
                Regex("""([.#]?[a-zA-Z_*][a-zA-Z0-9_,\s.:>#~+*()-]*)\s*\{[^}]*(color|background|background-color|display|width|height|margin|padding|border|border-radius|flex|grid|font-size|transform|animation)\s*:""", RegexOption.IGNORE_CASE)
                    .containsMatchIn(sample) -> "css"
            sample.contains("document.querySelector") ||
                sample.contains("console.log(") ||
                sample.contains("addEventListener(") -> "javascript"
            else -> "código"
        }
    }

    fun isPreviewable(language: String): Boolean {
        return language.lowercase() in setOf(
            "html", "htm", "css", "scss", "java", "svg", "javascript", "js"
        )
    }

    fun buildHtmlDocument(
        code: String,
        language: String,
        companionHtml: String = "",
        companionCss: String = "",
        companionJs: String = "",
        darkCanvas: Boolean = false,
        useCompanionHtml: Boolean = language.lowercase() in setOf("javascript", "js")
    ): String {
        val lang = language.lowercase()
        val canvasBg = if (darkCanvas) "#0F1117" else "#FFFFFF"
        val canvasText = if (darkCanvas) "#F3F4F6" else "#0D0D0D"
        val canvasMuted = if (darkCanvas) "#9CA3AF" else "#6B7280"
        val stageBg = if (darkCanvas) "#171B24" else "#F8FAFC"
        val stageBorder = if (darkCanvas) "#2B3242" else "#E2E8F0"

        val consoleBridgeScript = """
            <script>
              (function() {
                if (window.__lumenBridgeInstalled) return;
                window.__lumenBridgeInstalled = true;
                function stringifyArg(a) {
                  if (a === null) return 'null';
                  if (a === undefined) return 'undefined';
                  if (typeof a === 'object') {
                    try { return JSON.stringify(a); } catch (e) { return String(a); }
                  }
                  return String(a);
                }
                ['log', 'warn', 'error', 'info'].forEach(function(level) {
                  var orig = console[level];
                  console[level] = function() {
                    var msg = Array.prototype.slice.call(arguments).map(stringifyArg).join(' ');
                    if (window.LumenConsole && typeof window.LumenConsole.post === 'function') {
                      window.LumenConsole.post(level, msg);
                    }
                    if (orig) orig.apply(console, arguments);
                  };
                });
                window.addEventListener('error', function(ev) {
                  if (window.LumenConsole && typeof window.LumenConsole.post === 'function') {
                    window.LumenConsole.post('error', ev.message || 'Error de ejecución');
                  }
                });
              })();
            </script>
        """.trimIndent()

        if (lang == "css" || lang == "scss") {
            val normalizedCss = normalizeStandaloneCss(code)
            if (useCompanionHtml && companionHtml.isNotBlank()) {
                val combinedCss = buildString {
                    if (companionCss.isNotBlank()) append(companionCss).append("\n\n")
                    append(normalizedCss)
                }
                return injectIntoHtml(
                    html = companionHtml,
                    css = combinedCss,
                    js = companionJs,
                    consoleBridge = consoleBridgeScript,
                    canvasBg = canvasBg,
                    canvasText = canvasText
                )
            }

            val strippedForSelectors = normalizedCss
                .replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
                .replace(Regex("@keyframes\\s+[a-zA-Z0-9_-]+\\s*\\{(?:[^{}]*|\\{[^}]*\\})*\\}", RegexOption.DOT_MATCHES_ALL), "")

            val classSelectors = Regex("""\.([a-zA-Z_-][a-zA-Z0-9_-]*)""")
                .findAll(strippedForSelectors)
                .map { it.groupValues[1] }
                .filterNot { it.startsWith("lumen-") }
                .distinct()
                .take(12)
                .toList()

            val idSelectors = Regex("""#([a-zA-Z_-][a-zA-Z0-9_-]*)""")
                .findAll(strippedForSelectors)
                .map { it.groupValues[1] }
                .filterNot { it.length in setOf(3, 4, 6, 8) && it.all { ch -> ch.isDigit() || ch.lowercaseChar() in 'a'..'f' } && !normalizedCss.contains("#$it\\s*\\{".toRegex()) }
                .filter { selector ->
                    Regex("""#$selector(?:\s*[:.\[{,>~+\s])""").containsMatchIn(strippedForSelectors)
                }
                .distinct()
                .take(8)
                .toList()

            val idSamples = idSelectors.joinToString("\n") { idName ->
                val needsText = !selectorDeclaresExplicitSize(strippedForSelectors, "#$idName")
                val inner = if (needsText) "#$idName" else ""
                """
                    <div class="lumen-stage-item">
                      <span class="lumen-chip-label">#$idName</span>
                      <div id="$idName">$inner</div>
                    </div>
                """.trimIndent()
            }

            val classSamples = classSelectors.joinToString("\n") { cls ->
                val needsText = !selectorDeclaresExplicitSize(strippedForSelectors, ".$cls")
                val inner = when {
                    cls.contains("btn", ignoreCase = true) || cls.contains("boton", ignoreCase = true) -> "Botón .$cls"
                    needsText -> ".$cls"
                    else -> ""
                }
                val tag = if (cls.contains("btn", ignoreCase = true) || cls.contains("boton", ignoreCase = true)) "button" else "div"
                """
                    <div class="lumen-stage-item">
                      <span class="lumen-chip-label">.$cls</span>
                      <$tag class="$cls">$inner</$tag>
                    </div>
                """.trimIndent()
            }

            // Build only targeted elements for tag selectors actually styled in CSS (no generic HTML page boilerplate!)
            val targetedTagHtml = buildTargetedCssTagSamples(strippedForSelectors, classSelectors.isEmpty() && idSelectors.isEmpty())

            return """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                  <meta charset="utf-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  $consoleBridgeScript
                  <style>
                    * { box-sizing: border-box; }
                    html, body {
                      margin: 0;
                      padding: 0;
                      min-height: 100%;
                      background: $canvasBg;
                      color: $canvasText;
                      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
                    }
                    .lumen-stage-root {
                      padding: 18px;
                      display: flex;
                      flex-direction: column;
                      gap: 16px;
                      min-height: 100vh;
                    }
                    .lumen-stage-item {
                      padding: 14px;
                      border-radius: 14px;
                      background: $stageBg;
                      border: 1px solid $stageBorder;
                      display: flex;
                      flex-direction: column;
                      align-items: center;
                      justify-content: center;
                      gap: 12px;
                      overflow-x: auto;
                    }
                    .lumen-chip-label {
                      align-self: flex-start;
                      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
                      font-size: 11px;
                      font-weight: 600;
                      color: $canvasMuted;
                      background: $canvasBg;
                      border: 1px solid $stageBorder;
                      padding: 2px 8px;
                      border-radius: 999px;
                    }
                  </style>
                  <style>
                    $normalizedCss
                  </style>
                </head>
                <body>
                  <div class="lumen-stage-root">
                    $idSamples
                    $classSamples
                    $targetedTagHtml
                  </div>
                </body>
                </html>
            """.trimIndent()
        }

        if (lang == "javascript" || lang == "js") {
            if (companionHtml.isNotBlank()) {
                val combinedJs = buildString {
                    if (companionJs.isNotBlank() && companionJs != code) {
                        append(companionJs).append("\n\n")
                    }
                    append(code)
                }
                return injectIntoHtml(
                    html = companionHtml,
                    css = companionCss,
                    js = combinedJs,
                    consoleBridge = consoleBridgeScript,
                    canvasBg = canvasBg,
                    canvasText = canvasText
                )
            }

            return """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                  <meta charset="utf-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  $consoleBridgeScript
                  <style>
                    body {
                      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
                      padding: 16px;
                      margin: 0;
                      background: $canvasBg;
                      color: $canvasText;
                    }
                    .log-line {
                      padding: 8px 10px;
                      border-bottom: 1px solid $stageBorder;
                      font-size: 13px;
                      white-space: pre-wrap;
                      word-break: break-word;
                    }
                    .log-error { color: #EF4444; }
                    .log-empty { color: $canvasMuted; font-size: 12px; padding: 8px 0; }
                  </style>
                  ${if (companionCss.isNotBlank()) "<style>\n$companionCss\n</style>" else ""}
                </head>
                <body>
                  <div id="app"></div>
                  <div id="console"><div class="log-empty">Consola JavaScript activa:</div></div>
                  <script>
                    (function() {
                      var out = document.getElementById('console');
                      var origLog = console.log;
                      var origErr = console.error;
                      function appendLine(text, isErr) {
                        var div = document.createElement('div');
                        div.className = isErr ? 'log-line log-error' : 'log-line';
                        div.textContent = '> ' + text;
                        out.appendChild(div);
                      }
                      console.log = function() {
                        var msg = Array.prototype.slice.call(arguments).map(function(a){
                          return typeof a === 'object' ? JSON.stringify(a) : String(a);
                        }).join(' ');
                        appendLine(msg, false);
                        if (origLog) origLog.apply(console, arguments);
                      };
                      console.error = function() {
                        var msg = Array.prototype.slice.call(arguments).map(String).join(' ');
                        appendLine(msg, true);
                        if (origErr) origErr.apply(console, arguments);
                      };
                      try {
                        $code
                      } catch (e) {
                        console.error('Error: ' + e.message);
                      }
                    })();
                  </script>
                </body>
                </html>
            """.trimIndent()
        }

        return injectIntoHtml(
            html = code,
            css = companionCss,
            js = companionJs,
            consoleBridge = consoleBridgeScript,
            canvasBg = canvasBg,
            canvasText = canvasText
        )
    }

    private fun normalizeStandaloneCss(rawCss: String): String {
        val trimmed = rawCss.trim()
        if (!trimmed.contains('{') && trimmed.contains(':')) {
            return ".cuadrado {\n  $trimmed\n}"
        }
        return trimmed
    }

    private fun buildTargetedCssTagSamples(strippedCss: String, noClassOrIdFound: Boolean): String {
        val tagsPresent = Regex("""(?:^|[}\s,])(h1|h2|h3|p|a|button|input|ul|li|nav|table|div|span|body)\s*[,{:]""", RegexOption.IGNORE_CASE)
            .findAll(strippedCss)
            .map { it.groupValues[1].lowercase() }
            .distinct()
            .toList()

        val parts = mutableListOf<String>()
        if ("h1" in tagsPresent) parts += """<div class="lumen-stage-item"><span class="lumen-chip-label">h1</span><h1>Encabezado H1</h1></div>"""
        if ("h2" in tagsPresent) parts += """<div class="lumen-stage-item"><span class="lumen-chip-label">h2</span><h2>Encabezado H2</h2></div>"""
        if ("h3" in tagsPresent) parts += """<div class="lumen-stage-item"><span class="lumen-chip-label">h3</span><h3>Encabezado H3</h3></div>"""
        if ("p" in tagsPresent) parts += """<div class="lumen-stage-item"><span class="lumen-chip-label">p</span><p>Texto estilizado con CSS.</p></div>"""
        if ("a" in tagsPresent) parts += """<div class="lumen-stage-item"><span class="lumen-chip-label">a</span><a href="#">Enlace CSS</a></div>"""
        if ("button" in tagsPresent) parts += """<div class="lumen-stage-item"><span class="lumen-chip-label">button</span><button type="button">Botón CSS</button></div>"""
        if ("input" in tagsPresent) parts += """<div class="lumen-stage-item"><span class="lumen-chip-label">input</span><input type="text" placeholder="Campo CSS" /></div>"""
        if ("ul" in tagsPresent || "li" in tagsPresent) parts += """<div class="lumen-stage-item"><span class="lumen-chip-label">ul / li</span><ul><li>Elemento 1</li><li>Elemento 2</li></ul></div>"""
        if ("div" in tagsPresent && noClassOrIdFound) {
            val inner = if (selectorDeclaresExplicitSize(strippedCss, "div")) "" else "div"
            parts += """<div class="lumen-stage-item"><span class="lumen-chip-label">div</span><div>$inner</div></div>"""
        }

        if (parts.isEmpty() && noClassOrIdFound) {
            parts += """<div class="lumen-stage-item"><span class="lumen-chip-label">CSS activo</span><div class="cuadrado" style="width:96px;height:96px;border-radius:16px;border:1px dashed currentColor;display:flex;align-items:center;justify-content:center;font-size:12px;">CSS</div></div>"""
        }
        return parts.joinToString("\n")
    }

    private fun selectorDeclaresExplicitSize(css: String, selector: String): Boolean {
        val escaped = Regex.escape(selector)
        val blockRegex = Regex("""$escaped[^{]*\{([^}]*)\}""", RegexOption.DOT_MATCHES_ALL)
        val match = blockRegex.find(css) ?: return false
        val body = match.groupValues[1].lowercase()
        val hasHeight = body.contains("height:") || body.contains("height :") ||
            body.contains("min-height") || body.contains("aspect-ratio")
        val hasWidth = body.contains("width:") || body.contains("width :") || body.contains("min-width")
        return hasHeight && hasWidth
    }

    private fun injectIntoHtml(
        html: String,
        css: String,
        js: String,
        consoleBridge: String,
        canvasBg: String,
        canvasText: String
    ): String {
        val hasFullHtml = html.contains("<html", ignoreCase = true) ||
            html.contains("<!doctype", ignoreCase = true)

        val extraHead = buildString {
            append(consoleBridge).append('\n')
            append("<style>html, body { background-color: ").append(canvasBg)
                .append("; color: ").append(canvasText).append("; }</style>\n")
            if (css.isNotBlank()) {
                append("<style>\n").append(css).append("\n</style>")
            }
        }
        val extraScript = buildString {
            if (js.isNotBlank()) {
                append("<script>\n").append(js).append("\n</script>")
            }
        }

        return if (hasFullHtml) {
            var doc = html
            doc = if (doc.contains("</head>", ignoreCase = true)) {
                doc.replaceFirst("</head>", "$extraHead\n</head>", ignoreCase = true)
            } else if (doc.contains("<body", ignoreCase = true)) {
                doc.replaceFirst("<body", "<head>$extraHead</head>\n<body", ignoreCase = true)
            } else {
                "$extraHead\n$doc"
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
                  $html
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

        val fields = Regex("""^\s*(?:public|private|protected)?\s*(?:static\s+)?(?:final\s+)?(?:String|int|long|double|float|boolean|char)\s+([A-Za-z_][A-Za-z0-9_]*)\b""", RegexOption.MULTILINE)
            .findAll(code)
            .map { it.groupValues[1] }
            .distinct()
            .take(12)
            .toList()

        val methods = Regex("""\b(?:public|private|protected)?\s*(?:static\s+)?[A-Za-z0-9_<>\[\]]+\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)""")
            .findAll(code)
            .map { "${it.groupValues[1]}(${it.groupValues[2].trim()})" }
            .filterNot {
                it.startsWith("if(") || it.startsWith("for(") || it.startsWith("while(") ||
                    it.startsWith("switch(") || it.startsWith("catch(") || it.startsWith("return(")
            }
            .distinct()
            .toList()

        val vars = linkedMapOf<String, String>()
        val consoleLines = mutableListOf<String>()
        val lines = code.lines()

        executeJavaLines(lines = lines, startIndex = 0, endExclusive = lines.size, vars = vars, console = consoleLines)

        val note = when {
            consoleLines.isNotEmpty() -> null
            methods.isNotEmpty() || classes.isNotEmpty() ->
                "Estructura Java analizada. Agrega System.out.println(...) para ver su salida en consola."
            else -> "Código Java listo para copiar o revisar línea por línea."
        }

        return JavaInspectionResult(
            classNames = classes,
            fieldSignatures = fields,
            methodSignatures = methods,
            consoleLines = consoleLines,
            note = note
        )
    }

    private fun executeJavaLines(
        lines: List<String>,
        startIndex: Int,
        endExclusive: Int,
        vars: MutableMap<String, String>,
        console: MutableList<String>,
        depth: Int = 0
    ) {
        if (depth > 6 || console.size >= 80) return
        var i = startIndex
        while (i < endExclusive && console.size < 80) {
            val line = lines[i].trim()
            if (line.isEmpty() || line.startsWith("//") || line.startsWith("/*") || line.startsWith("*")) {
                i++
                continue
            }

            val forMatch = Regex("""for\s*\(\s*(?:int\s+)?(\w+)\s*=\s*(.+?)\s*;\s*\w+\s*(<=|<|>=|>)\s*(.+?)\s*;\s*(\w+\+\+|\w+--|\w+\s*\+=\s*\d+)\s*\)""").find(line)
            if (forMatch != null) {
                val varName = forMatch.groupValues[1]
                val startVal = evalJavaNumeric(forMatch.groupValues[2], vars)?.toInt() ?: 0
                val op = forMatch.groupValues[3]
                val endVal = evalJavaNumeric(forMatch.groupValues[4], vars)?.toInt() ?: 0
                val stepExpr = forMatch.groupValues[5]
                val step = when {
                    stepExpr.endsWith("++") -> 1
                    stepExpr.endsWith("--") -> -1
                    else -> stepExpr.substringAfter("+=").trim().toIntOrNull() ?: 1
                }
                val (bodyStart, bodyEnd, nextIndex) = findBraceBlock(lines, i, endExclusive)
                var current = startVal
                var guard = 0
                fun cond(v: Int): Boolean = when (op) {
                    "<" -> v < endVal
                    "<=" -> v <= endVal
                    ">" -> v > endVal
                    ">=" -> v >= endVal
                    else -> false
                }
                while (cond(current) && guard < 40 && console.size < 80) {
                    vars[varName] = current.toString()
                    executeJavaLines(lines, bodyStart, bodyEnd, vars, console, depth + 1)
                    current += step
                    guard++
                }
                if (guard >= 40) console.add("… (bucle limitado a 40 iteraciones)")
                i = nextIndex
                continue
            }

            val whileMatch = Regex("""^while\s*\((.+)\)\s*\{?$""").find(line)
            if (whileMatch != null) {
                val condExpr = whileMatch.groupValues[1].trim()
                val (bodyStart, bodyEnd, nextIndex) = findBraceBlock(lines, i, endExclusive)
                var guard = 0
                while (evalJavaBoolean(condExpr, vars) && guard < 40 && console.size < 80) {
                    executeJavaLines(lines, bodyStart, bodyEnd, vars, console, depth + 1)
                    guard++
                }
                if (guard >= 40) console.add("… (while limitado a 40 iteraciones)")
                i = nextIndex
                continue
            }

            val ifMatch = Regex("""^if\s*\((.+)\)\s*\{?$""").find(line)
            if (ifMatch != null) {
                val condExpr = ifMatch.groupValues[1].trim()
                val (ifStart, ifEnd, afterIf) = findBraceBlock(lines, i, endExclusive)
                val nextLineTrim = if (afterIf < endExclusive) lines[afterIf].trim() else ""
                val inlineElse = if (ifEnd < endExclusive) lines[ifEnd].trim().contains("else") else false
                val hasElse = inlineElse || nextLineTrim.startsWith("else")

                val condResult = evalJavaBoolean(condExpr, vars)
                if (hasElse) {
                    val elseHeaderIdx = if (inlineElse) ifEnd else afterIf
                    val (elseStart, elseEnd, afterElse) = findBraceBlock(lines, elseHeaderIdx, endExclusive)
                    if (condResult) {
                        executeJavaLines(lines, ifStart, ifEnd, vars, console, depth + 1)
                    } else {
                        executeJavaLines(lines, elseStart, elseEnd, vars, console, depth + 1)
                    }
                    i = afterElse
                } else {
                    if (condResult) {
                        executeJavaLines(lines, ifStart, ifEnd, vars, console, depth + 1)
                    }
                    i = afterIf
                }
                continue
            }

            evalSimpleJavaLine(line, vars, console)
            i++
        }
    }

    private fun findBraceBlock(lines: List<String>, headerIdx: Int, limit: Int): Triple<Int, Int, Int> {
        var braceDepth = 0
        var sawOpen = false
        var bodyStart = headerIdx + 1
        var idx = headerIdx
        while (idx < limit) {
            val l = lines[idx]
            for (ch in l) {
                if (ch == '{') {
                    if (!sawOpen) {
                        sawOpen = true
                        bodyStart = idx + 1
                    }
                    braceDepth++
                } else if (ch == '}') {
                    braceDepth--
                    if (sawOpen && braceDepth <= 0) {
                        return Triple(bodyStart, idx, idx + 1)
                    }
                }
            }
            if (!sawOpen && idx > headerIdx) {
                return Triple(headerIdx + 1, headerIdx + 2, headerIdx + 2)
            }
            idx++
        }
        return Triple(bodyStart, limit, limit)
    }

    private fun evalSimpleJavaLine(
        rawLine: String,
        vars: MutableMap<String, String>,
        console: MutableList<String>
    ) {
        val line = rawLine.trim().removeSuffix(";").trim()
        if (line.isEmpty() || line == "{" || line == "}") return

        val decl = Regex("""^(?:final\s+)?(?:String|int|long|double|float|boolean|char|var)\s+(\w+)\s*=\s*(.+)$""").find(line)
        if (decl != null) {
            val name = decl.groupValues[1]
            val expr = decl.groupValues[2].trim()
            vars[name] = evalJavaExpression(expr, vars)
            return
        }

        val incDec = Regex("""^(\+\+(\w+)|(\w+)\+\+|--(\w+)|(\w+)--)$""").find(line)
        if (incDec != null) {
            val name = incDec.groupValues[2].ifEmpty {
                incDec.groupValues[3].ifEmpty {
                    incDec.groupValues[4].ifEmpty { incDec.groupValues[5] }
                }
            }
            val current = vars[name]?.toDoubleOrNull() ?: 0.0
            val next = if (line.contains("++")) current + 1.0 else current - 1.0
            vars[name] = formatNum(next)
            return
        }

        val compound = Regex("""^(\w+)\s*(\+=|-=|\*=|/=)\s*(.+)$""").find(line)
        if (compound != null) {
            val name = compound.groupValues[1]
            val op = compound.groupValues[2]
            val rhs = evalJavaNumeric(compound.groupValues[3], vars)
            val lhs = vars[name]?.toDoubleOrNull() ?: 0.0
            if (rhs != null) {
                val res = when (op) {
                    "+=" -> lhs + rhs
                    "-=" -> lhs - rhs
                    "*=" -> lhs * rhs
                    "/=" -> if (rhs != 0.0) lhs / rhs else lhs
                    else -> lhs
                }
                vars[name] = formatNum(res)
            } else if (op == "+=") {
                vars[name] = (vars[name] ?: "") + evalJavaExpression(compound.groupValues[3], vars)
            }
            return
        }

        val assign = Regex("""^(\w+)\s*=\s*(.+)$""").find(line)
        if (assign != null && !line.contains("==")) {
            val name = assign.groupValues[1]
            vars[name] = evalJavaExpression(assign.groupValues[2], vars)
            return
        }

        val printMatch = Regex("""System\.out\.(println|print|printf)\((.*)\)$""").find(line)
        if (printMatch != null) {
            val fn = printMatch.groupValues[1]
            val arg = printMatch.groupValues[2].trim()
            val value = if (arg.isEmpty()) "" else evalJavaExpression(arg, vars)
            if (fn == "println" || fn == "printf" || console.isEmpty()) {
                console.add(value)
            } else {
                console[console.lastIndex] = console.last() + value
            }
        }
    }

    private fun evalJavaBoolean(expr: String, vars: Map<String, String>): Boolean {
        val cleaned = expr.trim()
        if (cleaned.equals("true", ignoreCase = true)) return true
        if (cleaned.equals("false", ignoreCase = true)) return false

        val ops = listOf("==", "!=", "<=", ">=", "<", ">")
        for (op in ops) {
            val idx = cleaned.indexOf(op)
            if (idx > 0) {
                val leftRaw = cleaned.substring(0, idx).trim()
                val rightRaw = cleaned.substring(idx + op.length).trim()
                val leftNum = evalJavaNumeric(leftRaw, vars)
                val rightNum = evalJavaNumeric(rightRaw, vars)
                if (leftNum != null && rightNum != null) {
                    return when (op) {
                        "==" -> leftNum == rightNum
                        "!=" -> leftNum != rightNum
                        "<=" -> leftNum <= rightNum
                        ">=" -> leftNum >= rightNum
                        "<" -> leftNum < rightNum
                        ">" -> leftNum > rightNum
                        else -> false
                    }
                }
                val lStr = evalJavaExpression(leftRaw, vars)
                val rStr = evalJavaExpression(rightRaw, vars)
                return when (op) {
                    "==" -> lStr == rStr
                    "!=" -> lStr != rStr
                    else -> false
                }
            }
        }
        return vars[cleaned]?.toBooleanStrictOrNull() ?: false
    }

    private fun evalJavaExpression(expr: String, vars: Map<String, String>): String {
        val trimmed = expr.trim()
        // If no string quotes are present, try pure math expression first (respects *, /, %, +, -, parens, Math.*)
        if (!trimmed.contains('"')) {
            evalJavaNumeric(trimmed, vars)?.let { return formatNum(it) }
        }

        val parts = splitTopLevelPlus(trimmed)
        if (parts.size == 1) {
            val single = parts[0]
            if (single.startsWith("\"") && single.endsWith("\"") && single.length >= 2) {
                return single.substring(1, single.length - 1)
            }
            if (single.startsWith("'") && single.endsWith("'") && single.length == 3) {
                return single.substring(1, 2)
            }
            resolveStringMethods(single, vars)?.let { return it }
            vars[single]?.let { return it }
            evalJavaNumeric(single, vars)?.let { return formatNum(it) }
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
                else -> {
                    val methodRes = resolveStringMethods(p, vars)
                    if (methodRes != null) {
                        val num = methodRes.toDoubleOrNull()
                        if (num != null) numericSum += num else allNumbers = false
                        methodRes
                    } else {
                        val num = evalJavaNumeric(p, vars)
                        if (num != null) {
                            numericSum += num
                            formatNum(num)
                        } else {
                            allNumbers = false
                            p
                        }
                    }
                }
            }
            sb.append(resolved)
        }
        return if (allNumbers) formatNum(numericSum) else sb.toString()
    }

    private fun resolveStringMethods(expr: String, vars: Map<String, String>): String? {
        val lenMatch = Regex("""^(\w+)\.length\(\)$""").find(expr)
        if (lenMatch != null) {
            val value = vars[lenMatch.groupValues[1]] ?: return null
            return value.length.toString()
        }
        val upperMatch = Regex("""^(\w+)\.toUpperCase\(\)$""").find(expr)
        if (upperMatch != null) {
            return vars[upperMatch.groupValues[1]]?.uppercase(Locale.getDefault())
        }
        val lowerMatch = Regex("""^(\w+)\.toLowerCase\(\)$""").find(expr)
        if (lowerMatch != null) {
            return vars[lowerMatch.groupValues[1]]?.lowercase(Locale.getDefault())
        }
        return null
    }

    private fun splitTopLevelPlus(expr: String): List<String> {
        val parts = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var parenDepth = 0
        for (ch in expr) {
            if (ch == '"') {
                inQuotes = !inQuotes
                cur.append(ch)
            } else if (!inQuotes && ch == '(') {
                parenDepth++
                cur.append(ch)
            } else if (!inQuotes && ch == ')' && parenDepth > 0) {
                parenDepth--
                cur.append(ch)
            } else if (ch == '+' && !inQuotes && parenDepth == 0) {
                parts.add(cur.toString().trim())
                cur.clear()
            } else {
                cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) parts.add(cur.toString().trim())
        return parts
    }

    private fun evalJavaNumeric(rawExpr: String, vars: Map<String, String>): Double? {
        val expr = rawExpr.trim()
        if (expr.isEmpty()) return null
        return runCatching {
            val parser = object {
                var pos = -1
                var ch = 0

                fun nextChar() {
                    ch = if (++pos < expr.length) expr[pos].code else -1
                }

                fun eat(charToEat: Int): Boolean {
                    while (ch == ' '.code) nextChar()
                    if (ch == charToEat) {
                        nextChar()
                        return true
                    }
                    return false
                }

                fun parse(): Double {
                    nextChar()
                    val x = parseExpression()
                    while (ch == ' '.code) nextChar()
                    if (pos < expr.length) error("Unexpected char")
                    return x
                }

                fun parseExpression(): Double {
                    var x = parseTerm()
                    while (true) {
                        x = when {
                            eat('+'.code) -> x + parseTerm()
                            eat('-'.code) -> x - parseTerm()
                            else -> return x
                        }
                    }
                }

                fun parseTerm(): Double {
                    var x = parseFactor()
                    while (true) {
                        x = when {
                            eat('*'.code) -> x * parseFactor()
                            eat('/'.code) -> x / parseFactor()
                            eat('%'.code) -> x % parseFactor()
                            else -> return x
                        }
                    }
                }

                fun parseFactor(): Double {
                    if (eat('+'.code)) return parseFactor()
                    if (eat('-'.code)) return -parseFactor()
                    var x: Double
                    val startPos = pos
                    if (eat('('.code)) {
                        x = parseExpression()
                        if (!eat(')'.code)) error("Missing )")
                    } else if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                        while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                        x = expr.substring(startPos, pos).toDouble()
                    } else if (ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code || ch == '_'.code) {
                        while (ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code || ch in '0'.code..'9'.code || ch == '_'.code || ch == '.'.code) {
                            nextChar()
                        }
                        val ident = expr.substring(startPos, pos)
                        if (eat('('.code)) {
                            val arg1 = parseExpression()
                            x = if (eat(','.code)) {
                                val arg2 = parseExpression()
                                if (!eat(')'.code)) error("Missing )")
                                when (ident) {
                                    "Math.pow" -> arg1.pow(arg2)
                                    "Math.max" -> max(arg1, arg2)
                                    "Math.min" -> min(arg1, arg2)
                                    else -> error("Unknown fn $ident")
                                }
                            } else {
                                if (!eat(')'.code)) error("Missing )")
                                when (ident) {
                                    "Math.sqrt" -> sqrt(arg1)
                                    "Math.abs" -> abs(arg1)
                                    "Math.round" -> round(arg1)
                                    else -> error("Unknown fn $ident")
                                }
                            }
                        } else {
                            x = when {
                                ident.endsWith(".length") -> {
                                    val v = vars[ident.removeSuffix(".length")] ?: error("Missing var")
                                    v.length.toDouble()
                                }
                                else -> vars[ident]?.toDoubleOrNull() ?: error("Unknown var $ident")
                            }
                        }
                    } else {
                        error("Unexpected: ${ch.toChar()}")
                    }
                    return x
                }
            }
            parser.parse()
        }.getOrNull()
    }

    private fun formatNum(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "0"
        return if (value % 1.0 == 0.0) value.toLong().toString() else String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
    }
}

package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

object SyntaxHighlighter {

    private val ColorDefault = Color(0xFFE6EDF3)
    private val ColorKeyword = Color(0xFFFF7B72)
    private val ColorTypeOrTag = Color(0xFF7EE787)
    private val ColorAttributeOrProp = Color(0xFF79C0FF)
    private val ColorString = Color(0xFFA5D6FF)
    private val ColorNumber = Color(0xFFF2CC60)
    private val ColorComment = Color(0xFF8B949E)
    private val ColorSelectorOrAnnotation = Color(0xFFD2A8FF)
    private val ColorBracket = Color(0xFF9AA4B2)

    private val javaKeywords = setOf(
        "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class",
        "const", "continue", "default", "do", "double", "else", "enum", "extends", "final",
        "finally", "float", "for", "goto", "if", "implements", "import", "instanceof", "int",
        "interface", "long", "native", "new", "package", "private", "protected", "public",
        "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
        "throw", "throws", "transient", "try", "void", "volatile", "while", "var", "true",
        "false", "null"
    )

    private val jsAndKotlinKeywords = setOf(
        "fun", "val", "var", "const", "let", "function", "return", "if", "else", "for", "while",
        "do", "switch", "case", "break", "continue", "class", "object", "interface", "import",
        "export", "from", "async", "await", "try", "catch", "finally", "new", "this", "true",
        "false", "null", "undefined", "when", "data", "sealed", "override", "private", "public"
    )

    fun badgeColorFor(language: String): Color = when (language.lowercase()) {
        "html", "htm", "svg" -> Color(0xFFF97316)
        "css", "scss" -> Color(0xFF38BDF8)
        "java" -> Color(0xFFFBBF24)
        "javascript", "js" -> Color(0xFFFACC15)
        "kotlin", "kt" -> Color(0xFFA78BFA)
        "python", "py" -> Color(0xFF34D399)
        else -> Color(0xFF9AA4B2)
    }

    fun highlight(code: String, language: String): AnnotatedString {
        if (code.isEmpty()) return AnnotatedString("")
        val lang = language.lowercase()
        return buildAnnotatedString {
            append(code)
            addStyle(SpanStyle(color = ColorDefault), 0, code.length)

            when {
                lang in setOf("html", "htm", "svg", "xml") -> applyHtmlHighlighting(code)
                lang in setOf("css", "scss") -> applyCssHighlighting(code)
                lang == "java" -> applyCLikeHighlighting(code, javaKeywords)
                else -> applyCLikeHighlighting(code, jsAndKotlinKeywords + javaKeywords)
            }
        }
    }

    private fun AnnotatedString.Builder.applyHtmlHighlighting(code: String) {
        val commentRegex = Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL)
        val doctypeRegex = Regex("""<!DOCTYPE[^>]*>""", RegexOption.IGNORE_CASE)
        val tagNameRegex = Regex("""</?\s*([A-Za-z][A-Za-z0-9-]*)""")
        val attrRegex = Regex("""\s([A-Za-z_:][A-Za-z0-9_.:-]*)\s*=""")
        val stringRegex = Regex(""""[^"]*"|'[^']*'""")

        doctypeRegex.findAll(code).forEach {
            addStyle(SpanStyle(color = ColorKeyword, fontWeight = FontWeight.SemiBold), it.range.first, it.range.last + 1)
        }
        tagNameRegex.findAll(code).forEach { m ->
            val group = m.groups[1] ?: return@forEach
            addStyle(SpanStyle(color = ColorTypeOrTag, fontWeight = FontWeight.Medium), group.range.first, group.range.last + 1)
        }
        attrRegex.findAll(code).forEach { m ->
            val group = m.groups[1] ?: return@forEach
            addStyle(SpanStyle(color = ColorAttributeOrProp), group.range.first, group.range.last + 1)
        }
        stringRegex.findAll(code).forEach {
            addStyle(SpanStyle(color = ColorString), it.range.first, it.range.last + 1)
        }
        commentRegex.findAll(code).forEach {
            addStyle(SpanStyle(color = ColorComment, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1)
        }
    }

    private fun AnnotatedString.Builder.applyCssHighlighting(code: String) {
        val commentRegex = Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL)
        val atRuleRegex = Regex("""@[a-zA-Z_-]+""")
        val selectorRegex = Regex("""(?:^|[}\s,])([.#][a-zA-Z_-][a-zA-Z0-9_-]*)""")
        val propRegex = Regex("""([a-z-]+)\s*:""")
        val hexColorRegex = Regex("""#[0-9a-fA-F]{3,8}\b""")
        val unitNumberRegex = Regex("""\b\d+(?:\.\d+)?(?:px|rem|em|%|vh|vw|s|ms|deg)?\b""")
        val stringRegex = Regex(""""[^"]*"|'[^']*'""")

        selectorRegex.findAll(code).forEach { m ->
            val g = m.groups[1] ?: return@forEach
            addStyle(SpanStyle(color = ColorSelectorOrAnnotation, fontWeight = FontWeight.Medium), g.range.first, g.range.last + 1)
        }
        atRuleRegex.findAll(code).forEach {
            addStyle(SpanStyle(color = ColorKeyword, fontWeight = FontWeight.SemiBold), it.range.first, it.range.last + 1)
        }
        propRegex.findAll(code).forEach { m ->
            val g = m.groups[1] ?: return@forEach
            addStyle(SpanStyle(color = ColorAttributeOrProp), g.range.first, g.range.last + 1)
        }
        unitNumberRegex.findAll(code).forEach {
            addStyle(SpanStyle(color = ColorNumber), it.range.first, it.range.last + 1)
        }
        hexColorRegex.findAll(code).forEach {
            addStyle(SpanStyle(color = ColorTypeOrTag, fontWeight = FontWeight.SemiBold), it.range.first, it.range.last + 1)
        }
        stringRegex.findAll(code).forEach {
            addStyle(SpanStyle(color = ColorString), it.range.first, it.range.last + 1)
        }
        commentRegex.findAll(code).forEach {
            addStyle(SpanStyle(color = ColorComment, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1)
        }
    }

    private fun AnnotatedString.Builder.applyCLikeHighlighting(
        code: String,
        keywords: Set<String>
    ) {
        val wordRegex = Regex("""\b[A-Za-z_][A-Za-z0-9_]*\b""")
        val annotationRegex = Regex("""@[A-Za-z_][A-Za-z0-9_]*""")
        val numberRegex = Regex("""\b\d+(?:\.\d+)?[fFdDlL]?\b""")
        val stringRegex = Regex(""""(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'""")
        val lineCommentRegex = Regex("""//[^\n]*""")
        val blockCommentRegex = Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL)
        val braceRegex = Regex("""[{}()\[\]]""")

        braceRegex.findAll(code).forEach {
            addStyle(SpanStyle(color = ColorBracket), it.range.first, it.range.last + 1)
        }
        wordRegex.findAll(code).forEach { m ->
            val word = m.value
            when {
                word in keywords -> addStyle(
                    SpanStyle(color = ColorKeyword, fontWeight = FontWeight.Medium),
                    m.range.first,
                    m.range.last + 1
                )
                word.first().isUpperCase() -> addStyle(
                    SpanStyle(color = ColorTypeOrTag),
                    m.range.first,
                    m.range.last + 1
                )
            }
        }
        annotationRegex.findAll(code).forEach {
            addStyle(SpanStyle(color = ColorSelectorOrAnnotation), it.range.first, it.range.last + 1)
        }
        numberRegex.findAll(code).forEach {
            addStyle(SpanStyle(color = ColorNumber), it.range.first, it.range.last + 1)
        }
        stringRegex.findAll(code).forEach {
            addStyle(SpanStyle(color = ColorString), it.range.first, it.range.last + 1)
        }
        lineCommentRegex.findAll(code).forEach {
            addStyle(SpanStyle(color = ColorComment, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1)
        }
        blockCommentRegex.findAll(code).forEach {
            addStyle(SpanStyle(color = ColorComment, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1)
        }
    }
}

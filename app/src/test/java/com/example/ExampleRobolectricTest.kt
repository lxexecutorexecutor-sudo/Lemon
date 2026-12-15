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

    @Test
    fun `chat attachments encode decode and build prompt context cleanly`() {
        val attachments = listOf(
            com.example.data.ChatAttachment(
                id = "att-1",
                displayName = "foto.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 204800L,
                localPath = "/tmp/foto.jpg",
                kind = com.example.data.AttachmentKind.IMAGE,
                summary = "Imagen · 1080×1920 · 200 KB"
            ),
            com.example.data.ChatAttachment(
                id = "att-2",
                displayName = "clip.mp4",
                mimeType = "video/mp4",
                sizeBytes = 4194304L,
                localPath = "/tmp/clip.mp4",
                kind = com.example.data.AttachmentKind.VIDEO,
                summary = "Video · 0:12 · 4.0 MB"
            ),
            com.example.data.ChatAttachment(
                id = "att-3",
                displayName = "notas.txt",
                mimeType = "text/plain",
                sizeBytes = 128L,
                localPath = "/tmp/notas.txt",
                kind = com.example.data.AttachmentKind.FILE,
                summary = "Archivo TXT · 1 KB",
                textExcerpt = "Contenido de prueba"
            )
        )

        val encoded = com.example.data.AttachmentHelper.encodeList(attachments)
        val decoded = com.example.data.AttachmentHelper.decodeList(encoded)
        assertEquals(3, decoded.size)
        assertEquals("foto.jpg", decoded[0].displayName)
        assertEquals(com.example.data.AttachmentKind.VIDEO, decoded[1].kind)
        assertEquals("Contenido de prueba", decoded[2].textExcerpt)

        val promptContext = com.example.data.AttachmentHelper.buildPromptContext(decoded)
        assertTrue(promptContext.contains("foto.jpg"))
        assertTrue(promptContext.contains("clip.mp4"))
        assertTrue(promptContext.contains("Contenido de prueba"))
    }

    @Test
    fun `rich message parser extracts thinking blocks and code blocks accurately`() {
        val streamingRaw = "<think>Analizando estructura HTML y estilos..."
        val streamingParsed = com.example.ui.components.RichMessageParser.parseAssistantContent(
            streamingRaw,
            isStreaming = true
        )
        assertTrue(streamingParsed.isThinkingInProgress)
        assertTrue(streamingParsed.thinkingText.contains("Analizando estructura HTML"))
        assertEquals("", streamingParsed.bodyText)

        val finishedRaw = """
            <think>Paso 1: crear tarjeta.
            Paso 2: agregar botón.</think>
            Aquí tienes tu página:
            ```html
            <div class="card">Hola Lumen</div>
            ```
            ```css
            .card { color: #0d0d0d; }
            ```
        """.trimIndent()
        val parsed = com.example.ui.components.RichMessageParser.parseAssistantContent(
            finishedRaw,
            isStreaming = false
        )
        assertFalse(parsed.isThinkingInProgress)
        assertTrue(parsed.thinkingText.contains("Paso 1"))
        val segments = com.example.ui.components.RichMessageParser.parseSegments(parsed.bodyText)
        assertEquals(3, segments.size)
        val htmlBlock = segments[1] as com.example.ui.components.MessageSegment.CodeBlock
        val cssBlock = segments[2] as com.example.ui.components.MessageSegment.CodeBlock
        assertEquals("html", htmlBlock.language)
        assertEquals("css", cssBlock.language)
        assertTrue(com.example.ui.components.RichMessageParser.isPreviewable("html"))
        assertTrue(com.example.ui.components.RichMessageParser.isPreviewable("css"))
        assertTrue(com.example.ui.components.RichMessageParser.isPreviewable("java"))

        val combinedHtml = com.example.ui.components.RichMessageParser.buildHtmlDocument(
            code = htmlBlock.code,
            language = "html",
            companionCss = cssBlock.code
        )
        assertTrue(combinedHtml.contains(".card { color: #0d0d0d; }"))
        assertTrue(combinedHtml.contains("Hola Lumen"))
    }

    @Test
    fun `java inspector extracts structure and evaluates stdout cleanly`() {
        val javaCode = """
            public class Saludo {
                private int total = 10;
                public static void main(String[] args) {
                    String app = "Lumen";
                    System.out.println("Hola " + app);
                    int calc = 2 + 3 * 4;
                    System.out.println("Calc=" + calc);
                    if (calc >= 14) {
                        System.out.println("OK");
                    } else {
                        System.out.println("NO");
                    }
                    for (int i = 1; i <= 2; i++) {
                        System.out.println("Paso " + i);
                    }
                    int count = 0;
                    while (count < 2) {
                        System.out.println("W" + count);
                        count++;
                    }
                }
            }
        """.trimIndent()
        val result = com.example.ui.components.RichMessageParser.inspectJavaCode(javaCode)
        assertEquals(listOf("Saludo"), result.classNames)
        assertTrue(result.fieldSignatures.contains("total"))
        assertTrue(result.methodSignatures.any { it.startsWith("main(") })
        assertEquals(
            listOf("Hola Lumen", "Calc=14", "OK", "Paso 1", "Paso 2", "W0", "W1"),
            result.consoleLines
        )
    }

    @Test
    fun `standalone css and companion html previews render classes ids and dark canvas`() {
        val cssSquare = """
            .cuadrado {
              width: 140px;
              height: 140px;
              background: #10a37f;
              border-radius: 16px;
            }
            #caja {
              color: #ffffff;
              padding: 12px;
            }
        """.trimIndent()

        val standaloneDoc = com.example.ui.components.RichMessageParser.buildHtmlDocument(
            code = cssSquare,
            language = "css",
            darkCanvas = true
        )
        assertTrue(standaloneDoc.contains("""class="cuadrado""""))
        assertTrue(standaloneDoc.contains("""id="caja""""))
        assertTrue(standaloneDoc.contains("background: #0F1117"))
        assertTrue(standaloneDoc.contains("width: 140px"))
        assertFalse(standaloneDoc.contains("Título principal"))

        // Default CSS preview stays pure CSS even if companionHtml exists unless toggled on
        val defaultCssOnlyDoc = com.example.ui.components.RichMessageParser.buildHtmlDocument(
            code = ".cuadrado { background: red; }",
            language = "css",
            companionHtml = """<div class="cuadrado">Cuadro real</div>"""
        )
        assertFalse(defaultCssOnlyDoc.contains("Cuadro real"))

        val pairedDoc = com.example.ui.components.RichMessageParser.buildHtmlDocument(
            code = ".cuadrado { background: red; }",
            language = "css",
            companionHtml = """<div class="cuadrado">Cuadro real</div>""",
            useCompanionHtml = true
        )
        assertTrue(pairedDoc.contains("""<div class="cuadrado">Cuadro real</div>"""))
        assertTrue(pairedDoc.contains(".cuadrado { background: red; }"))

        // Style-only block wrapped in <style> unwraps into pure css block
        val wrappedCssSegments = com.example.ui.components.RichMessageParser.parseSegments(
            """
            ```html
            <style>
            .cuadrado { width: 100px; height: 100px; background: blue; }
            </style>
            ```
            """.trimIndent()
        )
        assertEquals(1, wrappedCssSegments.size)
        val cssBlock = wrappedCssSegments.first() as com.example.ui.components.MessageSegment.CodeBlock
        assertEquals("css", cssBlock.language)
        assertFalse(cssBlock.code.contains("<style>"))
    }

    @Test
    fun `syntax highlighter produces styled spans for html css and java`() {
        val htmlStyled = com.example.ui.components.SyntaxHighlighter.highlight(
            """<div class="cuadrado">Hola</div>""",
            "html"
        )
        val cssStyled = com.example.ui.components.SyntaxHighlighter.highlight(
            """.cuadrado { color: #10a37f; width: 100px; }""",
            "css"
        )
        val javaStyled = com.example.ui.components.SyntaxHighlighter.highlight(
            """public class App { int x = 5; }""",
            "java"
        )
        assertTrue(htmlStyled.spanStyles.isNotEmpty())
        assertTrue(cssStyled.spanStyles.isNotEmpty())
        assertTrue(javaStyled.spanStyles.isNotEmpty())
    }

    @Test
    fun `system prompt keeps fixed Lumen AI identity without codex mention`() {
        val prompt = com.example.data.DeviceAccount.DEFAULT_SYSTEM_PROMPT
        assertTrue(prompt.contains("Lumen AI"))
        assertFalse(prompt.lowercase().contains("codex"))
    }

    @Test
    fun `css inside html boilerplate with empty wrapper div unwraps to pure css`() {
        val wrappedWithEmptyDiv = """
            ```html
            <!DOCTYPE html>
            <html>
            <head>
            <style>
            .cuadrado {
              width: 120px;
              height: 120px;
              background: linear-gradient(45deg, #b91c1c, #14532d);
            }
            </style>
            </head>
            <body>
            <div class="cuadrado"></div>
            </body>
            </html>
            ```
        """.trimIndent()

        val segments = com.example.ui.components.RichMessageParser.parseSegments(wrappedWithEmptyDiv)
        assertEquals(1, segments.size)
        val block = segments.first() as com.example.ui.components.MessageSegment.CodeBlock
        assertEquals("css", block.language)
        assertTrue(block.code.contains(".cuadrado"))
        assertFalse(block.code.contains("<!DOCTYPE"))

        val substantiveHtml = """
            ```html
            <style>.hero { color: #10a37f; }</style>
            <h1>Lumen AI</h1>
            <p>Página completa de bienvenida con contenido real.</p>
            ```
        """.trimIndent()
        val htmlSegments = com.example.ui.components.RichMessageParser.parseSegments(substantiveHtml)
        assertEquals(1, htmlSegments.size)
        val htmlBlock = htmlSegments.first() as com.example.ui.components.MessageSegment.CodeBlock
        assertEquals("html", htmlBlock.language)
    }

    @Test
    fun `online knowledge service cleans queries and builds google and wikipedia responses`() {
        val cleaned = com.example.data.OnlineKnowledgeService.cleanSearchQuery("¿Qué es la inteligencia artificial?")
        assertEquals("la inteligencia artificial", cleaned)

        val googleUrl = com.example.data.OnlineKnowledgeService.buildGoogleSearchUrl("Estrella de Belén")
        assertTrue(googleUrl.startsWith("https://www.google.com/search?q="))
        assertTrue(googleUrl.contains("Estrella"))

        val fakeWiki = com.example.data.OnlineKnowledgeResult(
            articles = listOf(
                com.example.data.WikipediaArticleSnippet(
                    title = "Navidad",
                    summary = "La Navidad es una festividad anual conmemorativa.",
                    pageUrl = "https://es.wikipedia.org/wiki/Navidad",
                    language = "es"
                )
            ),
            googleSearchUrl = "https://www.google.com/search?q=Navidad",
            queryUsed = "Navidad"
        )
        val direct = com.example.data.OnlineKnowledgeService.formatDirectOnlineAnswer("¿Qué es Navidad?", fakeWiki)
        assertTrue(direct.contains("**Navidad**"))
        assertTrue(direct.contains("festividad anual conmemorativa"))
        assertFalse(direct.contains("Wikipedia", ignoreCase = true))
        assertFalse(direct.contains("wikipedia.org"))
        assertFalse(direct.contains("google.com/search"))
        assertEquals("", com.example.data.OnlineKnowledgeService.buildSourceFooter(fakeWiki))
    }

    @Test
    fun `curated presets include compact 145 MB SmolLM2 option`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ggufManager = GgufModelManager.getInstance(context)
        val compact = ggufManager.curatedPresets.firstOrNull { it.id == "smollm2-135m" }
        assertNotNull(compact)
        assertTrue(compact!!.sizeLabel.contains("145 MB"))
    }

    @Test
    fun `internal knowledge base resolves encyclopedia math pure css and follow ups`() {
        val adnAnswer = com.example.data.InternalKnowledgeBase.generateSmartAnswer("¿Qué es el ADN?")
        assertEquals("ADN y Genética", adnAnswer.matchedTopicTitle)
        assertTrue(adnAnswer.responseText.contains("doble hélice"))
        assertFalse(adnAnswer.responseText.contains("Google", ignoreCase = true))

        val pctAnswer = com.example.data.InternalKnowledgeBase.generateSmartAnswer("Calcula 15% de 840")
        assertTrue(pctAnswer.responseText.contains("126"))

        val mathAnswer = com.example.data.InternalKnowledgeBase.generateSmartAnswer("Cuánto es 2 + 3 * 4")
        assertTrue(mathAnswer.responseText.contains("14"))

        val cssAnswer = com.example.data.InternalKnowledgeBase.generateSmartAnswer("Haz un cuadrado animado en CSS")
        assertTrue(cssAnswer.responseText.contains("```css"))
        assertFalse(cssAnswer.responseText.contains("<!DOCTYPE html>"))

        val prior = listOf(
            com.example.data.local.MessageEntity(
                id = "m1",
                conversationId = "c1",
                role = "assistant",
                content = "### ADN\n\nEl ADN guarda información genética. Está formado por cuatro bases nitrogenadas. Permite fabricar proteínas esenciales.",
                createdAt = 1000L
            )
        )
        val followUp = com.example.data.InternalKnowledgeBase.generateSmartAnswer(
            rawPrompt = "Explícalo más simple",
            priorMessages = prior
        )
        assertEquals("Seguimiento", followUp.matchedTopicTitle)
        assertTrue(followUp.responseText.contains("En pocas palabras"))
    }
}

package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class WikipediaArticleSnippet(
    val title: String,
    val summary: String,
    val pageUrl: String,
    val language: String
)

data class OnlineKnowledgeResult(
    val articles: List<WikipediaArticleSnippet>,
    val googleSearchUrl: String,
    val queryUsed: String
)

object OnlineKnowledgeService {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun buildGoogleSearchUrl(query: String): String {
        val cleaned = cleanSearchQuery(query)
        val encoded = URLEncoder.encode(cleaned, "UTF-8")
        return "https://www.google.com/search?q=$encoded"
    }

    suspend fun searchWikipedia(rawQuery: String): OnlineKnowledgeResult = withContext(Dispatchers.IO) {
        val query = cleanSearchQuery(rawQuery)
        val googleUrl = buildGoogleSearchUrl(query)
        if (query.length < 2) {
            return@withContext OnlineKnowledgeResult(emptyList(), googleUrl, query)
        }

        val esResults = queryWikipediaLang(query, "es")
        val initialResults = if (esResults.isNotEmpty()) {
            esResults
        } else {
            queryWikipediaLang(query, "en")
        }

        val articles = if (initialResults.isNotEmpty()) {
            initialResults
        } else {
            val fallbackKeyword = query.split(" ")
                .filter { it.length >= 4 }
                .sortedByDescending { it.length }
                .take(2)
                .joinToString(" ")
            if (fallbackKeyword.length >= 4 && fallbackKeyword != query) {
                queryWikipediaLang(fallbackKeyword, "es").ifEmpty {
                    queryWikipediaLang(fallbackKeyword, "en")
                }
            } else {
                emptyList()
            }
        }

        OnlineKnowledgeResult(
            articles = articles,
            googleSearchUrl = googleUrl,
            queryUsed = query
        )
    }

    fun buildPromptContext(result: OnlineKnowledgeResult): String {
        if (result.articles.isEmpty()) return ""
        return buildString {
            append("\n\n[Contexto interno de conocimiento actualizado]\n")
            result.articles.take(2).forEach { article ->
                append("Tema: ${article.title}\n")
                append(article.summary.take(1200)).append('\n')
            }
            append("Integra toda esta información de forma natural como conocimiento propio en español. No menciones fuentes, páginas web, enlaces ni Wikipedia.")
        }
    }

    fun formatDirectOnlineAnswer(
        userQuestion: String,
        result: OnlineKnowledgeResult
    ): String {
        if (result.articles.isEmpty()) {
            return "No encontré datos precisos sobre **\"${result.queryUsed}\"** ahora mismo. Intenta reformular tu pregunta con más detalle."
        }

        val primary = result.articles.first()
        return buildString {
            append("**${primary.title}**\n\n")
            append(primary.summary.trim())
            val extras = result.articles.drop(1).filter {
                it.summary.isNotBlank() && !it.title.equals(primary.title, ignoreCase = true)
            }
            if (extras.isNotEmpty()) {
                append("\n\n")
                extras.forEach { extra ->
                    append("- **${extra.title}:** ${extra.summary.take(220).trim()}\n")
                }
            }
        }.trim()
    }

    fun buildSourceFooter(result: OnlineKnowledgeResult): String {
        return ""
    }

    internal fun cleanSearchQuery(raw: String): String {
        val stripped = raw
            .replace(Regex("\\[Archivos adjuntos][\\s\\S]*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[¿?¡!\"'()]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .replace(
                Regex(
                    "^(qué es|que es|quién es|quien es|quién fue|quien fue|cuándo|cuando|dónde|donde|cómo funciona|como funciona|explícame|explicame|dime sobre|háblame de|hablame de|busca en wikipedia|busca en google|busca|investiga sobre|cuál es|cual es)\\s+",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .trim()
        return stripped.take(120)
    }

    private fun queryWikipediaLang(query: String, lang: String): List<WikipediaArticleSnippet> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val searchUrl =
            "https://$lang.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&utf8=&format=json&srlimit=3"

        val searchJson = executeGet(searchUrl) ?: return emptyList()
        val searchArray = runCatching {
            JSONObject(searchJson).getJSONObject("query").getJSONArray("search")
        }.getOrNull() ?: return emptyList()

        val titles = mutableListOf<String>()
        for (i in 0 until minOf(searchArray.length(), 3)) {
            val title = searchArray.optJSONObject(i)?.optString("title").orEmpty().trim()
            if (title.isNotEmpty()) titles += title
        }
        if (titles.isEmpty()) return emptyList()

        val snippets = mutableListOf<WikipediaArticleSnippet>()
        for (title in titles.take(2)) {
            val summary = fetchWikipediaSummary(title, lang)
            if (summary != null) {
                snippets += summary
            }
        }
        return snippets
    }

    private fun fetchWikipediaSummary(title: String, lang: String): WikipediaArticleSnippet? {
        val encodedTitle = URLEncoder.encode(title.replace(" ", "_"), "UTF-8")
        val restUrl = "https://$lang.wikipedia.org/api/rest_v1/page/summary/$encodedTitle"
        val jsonStr = executeGet(restUrl) ?: return null
        return runCatching {
            val obj = JSONObject(jsonStr)
            val resolvedTitle = obj.optString("title", title).ifBlank { title }
            val extract = obj.optString("extract", "").trim()
            if (extract.isBlank()) return@runCatching null
            val desktopUrl = obj.optJSONObject("content_urls")
                ?.optJSONObject("desktop")
                ?.optString("page")
                ?.takeIf { it.isNotBlank() }
                ?: "https://$lang.wikipedia.org/wiki/$encodedTitle"

            WikipediaArticleSnippet(
                title = resolvedTitle,
                summary = extract,
                pageUrl = desktopUrl,
                language = lang
            )
        }.getOrNull()
    }

    private fun executeGet(url: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "LumenAI/1.7 (Android; Offline-First+Wikipedia)")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull()
    }
}

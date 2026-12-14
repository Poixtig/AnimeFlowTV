package com.animeflow.tv.core.scraper

import com.animeflow.tv.core.model.ApiBodyType
import com.animeflow.tv.core.model.ApiRequestConfig
import com.animeflow.tv.core.model.CrawlConfigItem
import com.animeflow.tv.core.model.EpisodeResourceLine
import com.animeflow.tv.core.model.SearchResourceItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.Locale

interface ScraperHttpTransport {
    suspend fun execute(request: Request): String
}

class OkHttpScraperTransport(
    private val client: OkHttpClient,
) : ScraperHttpTransport {
    override suspend fun execute(request: Request): String = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->
            response.body?.string().orEmpty()
        }
    }
}

/**
 * Unified AnimeFlow rule engine dispatching between XPath and API/JSONPath modes,
 * including automatic whitespace-compacted retry on empty search results.
 */
class RuleEngine(
    private val transport: ScraperHttpTransport,
) {
    suspend fun search(
        keyword: String,
        config: CrawlConfigItem,
    ): List<SearchResourceItem> {
        val primary = executeSearchOnce(keyword, config)
        if (primary.isNotEmpty()) return primary

        val compact = keyword.replace(Regex("\\s+"), "")
        if (compact.isNotEmpty() && compact != keyword) {
            return executeSearchOnce(compact, config)
        }
        return emptyList()
    }

    private suspend fun executeSearchOnce(
        keyword: String,
        config: CrawlConfigItem,
    ): List<SearchResourceItem> {
        return if (config.usesApiSearch && config.searchApiConfig != null) {
            val apiCfg = config.searchApiConfig!!
            val req = buildApiRequest(apiCfg.request, mapOf("keyword" to keyword))
            val raw = transport.execute(req)
            ApiJsonPathParser.parseSearch(raw, apiCfg)
        } else {
            val encoded = URLEncoder.encode(keyword, "UTF-8")
            val url = config.searchUrl.replace("{keyword}", encoded)
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", DEFAULT_USER_AGENT)
                .build()
            val raw = transport.execute(req)
            HtmlXPathParser.parseSearch(raw, config)
        }
    }

    suspend fun fetchChapters(
        sourceUrl: String,
        config: CrawlConfigItem,
    ): List<EpisodeResourceLine> {
        return if (config.usesApiChapter && config.chapterApiConfig != null) {
            val apiCfg = config.chapterApiConfig!!
            val req = buildApiRequest(apiCfg.request, mapOf("source" to sourceUrl))
            val raw = transport.execute(req)
            ApiJsonPathParser.parseChapters(raw, apiCfg, source = sourceUrl, baseUrl = config.baseUrl)
        } else {
            val resolved = HtmlXPathParser.resolveSourceUrl(config.baseUrl, sourceUrl)
            val req = Request.Builder()
                .url(resolved)
                .header("User-Agent", DEFAULT_USER_AGENT)
                .build()
            val raw = transport.execute(req)
            HtmlXPathParser.parseChapters(raw, config)
        }
    }

    private fun buildApiRequest(
        reqCfg: ApiRequestConfig,
        variables: Map<String, String>,
    ): Request {
        val renderedUrl = RuleTemplate.render(reqCfg.url.trim(), variables, urlEncodeValues = true)
        val urlBuilder = renderedUrl.toHttpUrl().newBuilder()
        reqCfg.query.forEach { (k, v) ->
            val rawVal = if (v is JsonPrimitive) v.content else v.toString()
            urlBuilder.addQueryParameter(k, RuleTemplate.render(rawVal, variables))
        }

        val builder = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", DEFAULT_USER_AGENT)

        reqCfg.headers.forEach { (k, v) ->
            val rawVal = if (v is JsonPrimitive) v.content else v.toString()
            builder.header(k, RuleTemplate.render(rawVal, variables))
        }

        val method = reqCfg.method.uppercase(Locale.ROOT)
        if (method == "POST") {
            val bodyStr = reqCfg.body?.let { elem ->
                val raw = if (elem is JsonPrimitive) elem.content else elem.toString()
                RuleTemplate.render(raw, variables)
            }.orEmpty()
            val body = when (ApiBodyType.normalize(reqCfg.bodyType)) {
                ApiBodyType.JSON -> bodyStr.toRequestBody("application/json; charset=utf-8".toMediaType())
                ApiBodyType.FORM -> FormBody.Builder().build()
                else -> "".toRequestBody(null)
            }
            builder.post(body)
        }
        return builder.build()
    }

    companion object {
        private const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
    }
}

/**
 * Ranks search results by title similarity against the target anime name and aliases.
 */
object SourceWeightRanker {
    fun rankMatches(
        queryTitles: List<String>,
        candidates: List<SearchResourceItem>,
    ): List<SearchResourceItem> {
        val normalizedTargets = queryTitles.map(::normalizeTitle).filter { it.isNotEmpty() }
        if (normalizedTargets.isEmpty()) return candidates
        return candidates.sortedByDescending { item ->
            val normCandidate = normalizeTitle(item.name)
            normalizedTargets.maxOfOrNull { target -> diceSimilarity(target, normCandidate) } ?: 0.0
        }
    }

    private fun normalizeTitle(raw: String): String =
        raw.lowercase(Locale.ROOT).replace(Regex("[\\s\\p{Punct}]+"), "")

    private fun diceSimilarity(a: String, b: String): Double {
        if (a == b) return 1.0
        if (a.length < 2 || b.length < 2) {
            return if (a.contains(b) || b.contains(a)) 0.7 else 0.0
        }
        val bigramsA = a.windowed(2).groupingBy { it }.eachCount()
        val bigramsB = b.windowed(2).groupingBy { it }.eachCount()
        var intersection = 0
        for ((k, countA) in bigramsA) {
            val countB = bigramsB[k] ?: 0
            intersection += minOf(countA, countB)
        }
        return (2.0 * intersection) / (a.length - 1 + b.length - 1)
    }
}

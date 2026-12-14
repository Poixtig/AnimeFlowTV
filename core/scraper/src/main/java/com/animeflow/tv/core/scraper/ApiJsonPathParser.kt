package com.animeflow.tv.core.scraper

import com.animeflow.tv.core.model.ApiChapterConfig
import com.animeflow.tv.core.model.ApiChapterFormat
import com.animeflow.tv.core.model.ApiSearchConfig
import com.animeflow.tv.core.model.EpisodeResource
import com.animeflow.tv.core.model.EpisodeResourceLine
import com.animeflow.tv.core.model.SearchResourceItem
import com.jayway.jsonpath.Configuration
import com.jayway.jsonpath.JsonPath
import com.jayway.jsonpath.Option
import java.net.URLEncoder

/**
 * Renders both `{var}` and `@var` rule template variables.
 */
object RuleTemplate {
    private val bracePattern = Regex("\\{([A-Za-z0-9_]+)\\}")
    private val atPattern = Regex("@([A-Za-z0-9_]+)")

    fun render(
        template: String,
        variables: Map<String, String>,
        urlEncodeValues: Boolean = false,
    ): String {
        var result = bracePattern.replace(template) { match ->
            val key = match.groupValues[1]
            val value = variables[key] ?: return@replace match.value
            if (urlEncodeValues) URLEncoder.encode(value, "UTF-8") else value
        }
        result = atPattern.replace(result) { match ->
            val key = match.groupValues[1]
            val value = variables[key] ?: return@replace match.value
            if (urlEncodeValues) URLEncoder.encode(value, "UTF-8") else value
        }
        return result
    }
}

/**
 * JSONPath parser supporting AnimeFlow Rule API Level 2 (nested/delimited) and Level 3 (sourceTemplate).
 */
object ApiJsonPathParser {

    private val config: Configuration = Configuration.defaultConfiguration()
        .addOptions(Option.SUPPRESS_EXCEPTIONS)

    fun parseSearch(rawJson: String, searchConfig: ApiSearchConfig): List<SearchResourceItem> {
        val document = config.jsonProvider().parse(rawJson)
        val rawItems = readAsList(document, searchConfig.listPath)
        return rawItems.mapNotNull { entry ->
            val name = readAsString(entry, searchConfig.namePath).trim()
            val rawSource = readAsString(entry, searchConfig.sourcePath).trim()
            if (name.isEmpty() && rawSource.isEmpty()) return@mapNotNull null
            val link = if (searchConfig.sourceTemplate.isNotBlank()) {
                RuleTemplate.render(searchConfig.sourceTemplate, mapOf("source" to rawSource))
            } else {
                rawSource
            }
            SearchResourceItem(name = name, link = link)
        }
    }

    fun parseChapters(
        rawJson: String,
        chapterConfig: ApiChapterConfig,
        source: String,
        baseUrl: String,
    ): List<EpisodeResourceLine> {
        val document = config.jsonProvider().parse(rawJson)
        val capturedVars = mutableMapOf("source" to source)
        chapterConfig.variables.forEach { (key, path) ->
            val value = readAsString(document, path)
            if (value.isNotEmpty()) capturedVars[key] = value
        }

        return when (ApiChapterFormat.normalize(chapterConfig.format)) {
            ApiChapterFormat.DELIMITED -> parseDelimited(document, chapterConfig, capturedVars, baseUrl)
            else -> parseNested(document, chapterConfig, capturedVars, baseUrl)
        }
    }

    private fun parseDelimited(
        document: Any,
        cfg: ApiChapterConfig,
        vars: Map<String, String>,
        baseUrl: String,
    ): List<EpisodeResourceLine> {
        val roadNamesRaw = readAsString(document, cfg.roadNamesPath)
        val roadEpisodesRaw = readAsString(document, cfg.roadEpisodesPath)
        if (roadEpisodesRaw.isBlank()) return emptyList()

        val roadNames = if (roadNamesRaw.isNotBlank()) roadNamesRaw.split(cfg.roadSeparator) else emptyList()
        val roadEpisodeBlocks = roadEpisodesRaw.split(cfg.roadSeparator)

        return roadEpisodeBlocks.mapIndexed { idx, block ->
            val lineName = roadNames.getOrNull(idx)?.trim()?.takeIf { it.isNotEmpty() } ?: "线路 ${idx + 1}"
            val episodes = block.split(cfg.episodeSeparator)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .mapIndexed { epIdx, token ->
                    val pair = token.split(cfg.fieldSeparator, limit = 2)
                    val epName = if (pair.size == 2) pair[0].trim() else "第 ${epIdx + 1} 集"
                    val rawUrl = if (pair.size == 2) pair[1].trim() else pair[0].trim()
                    val finalUrl = buildEpisodeUrl(cfg, rawUrl, epIdx, vars, baseUrl)
                    EpisodeResource(episodeSort = epIdx + 1, link = finalUrl, name = epName)
                }
            EpisodeResourceLine(lineName = lineName, episodes = episodes)
        }
    }

    private fun parseNested(
        document: Any,
        cfg: ApiChapterConfig,
        vars: Map<String, String>,
        baseUrl: String,
    ): List<EpisodeResourceLine> {
        val roadNodes = if (cfg.roadsPath.isBlank()) listOf(document) else readAsList(document, cfg.roadsPath)
        return roadNodes.mapIndexed { idx, road ->
            val lineName = readAsString(road, cfg.roadNamePath).trim().ifEmpty { "线路 ${idx + 1}" }
            val epNodes = readAsList(road, cfg.episodesPath)
            val episodes = epNodes.mapIndexed { epIdx, epNode ->
                val epName = readAsString(epNode, cfg.episodeNamePath).trim().ifEmpty { "第 ${epIdx + 1} 集" }
                val rawUrl = if (cfg.episodeUrlPath.isNotBlank()) readAsString(epNode, cfg.episodeUrlPath).trim() else ""
                val finalUrl = buildEpisodeUrl(cfg, rawUrl, epIdx, vars, baseUrl)
                EpisodeResource(episodeSort = epIdx + 1, link = finalUrl, name = epName)
            }
            EpisodeResourceLine(lineName = lineName, episodes = episodes)
        }
    }

    private fun buildEpisodeUrl(
        cfg: ApiChapterConfig,
        rawUrl: String,
        episodeIndex: Int,
        vars: Map<String, String>,
        baseUrl: String,
    ): String {
        val page = cfg.episodePage
        if (page != null && page.url.isNotBlank()) {
            val allVars = vars + mapOf(
                "episodeUrl" to rawUrl,
                "episodeIndex" to episodeIndex.toString(),
                "episodeNumber" to (episodeIndex + 1).toString(),
            )
            val renderedBase = RuleTemplate.render(page.url, allVars)
            val renderedQuery = page.query.entries.joinToString("&") { (k, v) ->
                val valueStr = v.toString().trim('"')
                "$k=${RuleTemplate.render(valueStr, allVars, urlEncodeValues = true)}"
            }
            val combined = if (renderedQuery.isNotEmpty()) {
                val sep = if (renderedBase.contains("?")) "&" else "?"
                "$renderedBase$sep$renderedQuery"
            } else {
                renderedBase
            }
            return HtmlXPathParser.resolveSourceUrl(baseUrl, combined)
        }
        return if (rawUrl.isNotEmpty()) HtmlXPathParser.resolveSourceUrl(baseUrl, rawUrl) else ""
    }

    private fun readAsList(node: Any, path: String): List<Any> {
        if (path.isBlank()) return emptyList()
        val result: Any? = runCatching { JsonPath.using(config).parse(node).read<Any>(path) }.getOrNull()
        return when (result) {
            is List<*> -> result.filterNotNull()
            null -> emptyList()
            else -> listOf(result)
        }
    }

    private fun readAsString(node: Any, path: String): String {
        if (path.isBlank()) return ""
        val result: Any? = runCatching { JsonPath.using(config).parse(node).read<Any>(path) }.getOrNull()
        return when (result) {
            null -> ""
            is List<*> -> result.firstOrNull()?.toString().orEmpty()
            else -> result.toString()
        }
    }
}

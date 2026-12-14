package com.animeflow.tv.core.scraper

import com.animeflow.tv.core.model.CrawlConfigItem
import com.animeflow.tv.core.model.EpisodeResource
import com.animeflow.tv.core.model.EpisodeResourceLine
import com.animeflow.tv.core.model.SearchResourceItem
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.seimicrawler.xpath.JXDocument
import org.seimicrawler.xpath.JXNode
import java.net.URI
import kotlin.math.min

/**
 * 100% compatible Kotlin port of AnimeFlow's HtmlCrawler using Jsoup + JsoupXpath.
 */
object HtmlXPathParser {

    fun parseSearch(html: String, config: CrawlConfigItem): List<SearchResourceItem> {
        if (config.searchList.isBlank()) return emptyList()
        val doc = JXDocument.create(Jsoup.parse(html))
        val listNodes = evalNodes(doc, config.searchList)
        val nameNodes = evalNodes(doc, normalizeConcat(config.searchList, config.searchName))
        val linkNodes = evalNodes(doc, normalizeConcat(config.searchList, config.searchLink))

        val count = min(min(listNodes.size, nameNodes.size), linkNodes.size)
        return (0 until count).map { idx ->
            val name = extractText(nameNodes[idx])
            val link = extractHref(linkNodes[idx])
            SearchResourceItem(name = name, link = link)
        }
    }

    fun parseChapters(html: String, config: CrawlConfigItem): List<EpisodeResourceLine> {
        if (config.lineList.isBlank()) return emptyList()
        val doc = JXDocument.create(Jsoup.parse(html))
        val lineNameNodes = if (config.lineNames.isNotBlank()) evalNodes(doc, config.lineNames) else emptyList()
        val lineListNodes = evalNodes(doc, config.lineList)

        return lineListNodes.mapIndexed { lineIdx, lineNode ->
            // Match HtmlCrawler: extract ONLY direct text nodes (excluding child element text)
            val lineName = lineNameNodes.getOrNull(lineIdx)?.asElement()?.ownText()?.trim()
                ?: lineNameNodes.getOrNull(lineIdx)?.asString()?.trim()
                ?: "线路 ${lineIdx + 1}"

            val lineElement = lineNode.asElement()
            val episodeNodes = if (lineElement != null && config.episode.isNotBlank()) {
                evalRelativeNodes(lineElement, config.episode)
            } else {
                emptyList()
            }

            val episodes = episodeNodes.mapIndexed { epIdx, epNode ->
                EpisodeResource(
                    episodeSort = epIdx + 1,
                    link = extractHref(epNode),
                    name = extractText(epNode),
                )
            }
            EpisodeResourceLine(lineName = lineName, episodes = episodes)
        }
    }

    fun resolveSourceUrl(baseUrl: String, sourceUrl: String): String {
        val trimmed = sourceUrl.trim()
        if (trimmed.isEmpty()) return baseUrl
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        if (trimmed.startsWith("//")) return "https:$trimmed"
        return runCatching { URI(baseUrl).resolve(trimmed).toString() }
            .getOrElse { "${baseUrl.trimEnd('/')}/${trimmed.trimStart('/')}" }
    }

    private fun normalizeConcat(prefix: String, suffix: String): String {
        val cleanPrefix = prefix.trim().replace(Regex("\\s+/"), "/")
        val cleanSuffix = suffix.trim().replace(Regex("\\s+/"), "/")
        return "$cleanPrefix$cleanSuffix"
    }

    private fun evalNodes(doc: JXDocument, rawXpath: String): List<JXNode> {
        val cleaned = rawXpath.trim().replace(Regex("\\s+/"), "/")
        return runCatching { doc.selN(cleaned) }.getOrDefault(emptyList())
    }

    private fun evalRelativeNodes(element: Element, rawXpath: String): List<JXNode> {
        val cleaned = rawXpath.trim().replace(Regex("\\s+/"), "/")
        // Wrap element in a detached document so relative `//a` queries scope strictly to this line
        val subDoc = JXDocument.create(Jsoup.parseBodyFragment(element.outerHtml()))
        return runCatching { subDoc.selN(cleaned) }.getOrDefault(emptyList())
    }

    private fun extractText(node: JXNode): String {
        val el = node.asElement()
        return if (el != null) el.text().trim() else node.asString()?.trim().orEmpty()
    }

    private fun extractHref(node: JXNode): String {
        val el = node.asElement()
        return if (el != null) el.attr("href").trim() else node.asString()?.trim().orEmpty()
    }
}

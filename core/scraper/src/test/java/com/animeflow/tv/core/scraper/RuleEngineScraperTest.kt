package com.animeflow.tv.core.scraper

import com.animeflow.tv.core.model.ApiChapterConfig
import com.animeflow.tv.core.model.ApiChapterFormat
import com.animeflow.tv.core.model.ApiEpisodePageConfig
import com.animeflow.tv.core.model.ApiRequestConfig
import com.animeflow.tv.core.model.ApiSearchConfig
import com.animeflow.tv.core.model.CrawlConfigItem
import com.animeflow.tv.core.model.RuleApiLevel
import com.animeflow.tv.core.model.RuleCompatibility
import com.animeflow.tv.core.model.SearchResourceItem
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Request
import org.junit.Test

class RuleEngineScraperTest {

    @Test
    fun `HtmlXPathParser extracts search results and direct-text-only lineNames`() {
        val config = CrawlConfigItem(
            name = "AGE动漫",
            baseUrl = "https://www.agedm.vip",
            searchUrl = "https://www.agedm.vip/search?query={keyword}",
            searchList = "//div[@class='card']",
            searchName = "//h5/a",
            searchLink = "//h5/a",
            lineNames = "//ul[@class='tabs']/li/button",
            lineList = "//div[@class='tab-pane']",
            episode = "//ul/li/a",
        )

        val searchHtml = """
            <html><body>
              <div class="card"><h5><a href="/detail/20250001">葬送的芙莉莲</a></h5></div>
              <div class="card"><h5><a href="/detail/20250002">迷宫饭</a></h5></div>
            </body></html>
        """.trimIndent()

        val searchItems = HtmlXPathParser.parseSearch(searchHtml, config)
        assertThat(searchItems).containsExactly(
            SearchResourceItem("葬送的芙莉莲", "/detail/20250001"),
            SearchResourceItem("迷宫饭", "/detail/20250002"),
        ).inOrder()

        // Button has a child <span> badge that must be EXCLUDED from lineName (direct text only)
        val detailHtml = """
            <html><body>
              <ul class="tabs">
                <li><button>播放线路1<span>HD</span></button></li>
                <li><button>备用线路<span>VIP</span></button></li>
              </ul>
              <div class="tab-pane"><ul>
                <li><a href="/play/1/1">第01集</a></li>
                <li><a href="/play/1/2">第02集</a></li>
              </ul></div>
              <div class="tab-pane"><ul>
                <li><a href="/play/2/1">第01集</a></li>
              </ul></div>
            </body></html>
        """.trimIndent()

        val lines = HtmlXPathParser.parseChapters(detailHtml, config)
        assertThat(lines).hasSize(2)
        assertThat(lines[0].lineName).isEqualTo("播放线路1")
        assertThat(lines[0].episodes).hasSize(2)
        assertThat(lines[0].episodes[1].name).isEqualTo("第02集")
        assertThat(lines[0].episodes[1].link).isEqualTo("/play/1/2")
        assertThat(lines[1].lineName).isEqualTo("备用线路")
        assertThat(lines[1].episodes).hasSize(1)
    }

    @Test
    fun `ApiJsonPathParser parses API Level 2 delimited and Level 3 sourceTemplate rules`() {
        val searchCfg = ApiSearchConfig(
            request = ApiRequestConfig(url = "https://api.example.com/search?wd={keyword}"),
            listPath = "$.list[*]",
            namePath = "$.vod_name",
            sourcePath = "$.vod_id",
            sourceTemplate = "/detail/{source}",
        )
        val searchJson = """
            { "list": [ { "vod_id": 9527, "vod_name": "胆大党" } ] }
        """.trimIndent()

        val results = ApiJsonPathParser.parseSearch(searchJson, searchCfg)
        assertThat(results).containsExactly(SearchResourceItem("胆大党", "/detail/9527"))

        val chapterCfg = ApiChapterConfig(
            request = ApiRequestConfig(url = "https://api.example.com/detail?id={source}"),
            format = ApiChapterFormat.DELIMITED,
            roadNamesPath = "$.vod_play_from",
            roadEpisodesPath = "$.vod_play_url",
            episodePage = ApiEpisodePageConfig(
                url = "/watch/{source}",
                query = mapOf("url" to JsonPrimitive("{episodeUrl}"), "ep" to JsonPrimitive("{episodeNumber}")),
            ),
        )
        val roadSep = "$$$"
        val fieldSep = "$"
        val chapterJson =
            """{"vod_play_from":"主线${roadSep}备线","vod_play_url":"第1集${fieldSep}https://cdn.a/1.m3u8#第2集${fieldSep}https://cdn.a/2.m3u8${roadSep}第1集${fieldSep}https://cdn.b/1.m3u8"}"""

        val lines = ApiJsonPathParser.parseChapters(
            rawJson = chapterJson,
            chapterConfig = chapterCfg,
            source = "9527",
            baseUrl = "https://watch.example.com",
        )
        assertThat(lines).hasSize(2)
        assertThat(lines[0].lineName).isEqualTo("主线")
        assertThat(lines[0].episodes).hasSize(2)
        assertThat(lines[0].episodes[0].link).contains("https://watch.example.com/watch/9527?")
        assertThat(lines[0].episodes[0].link).contains("ep=1")
        assertThat(lines[1].lineName).isEqualTo("备线")
        assertThat(lines[1].episodes).hasSize(1)
    }

    @Test
    fun `RuleEngine retries search with compacted whitespace when primary returns empty`(): Unit = runBlocking {
        val seenUrls = mutableListOf<String>()
        val fakeTransport = object : ScraperHttpTransport {
            override suspend fun execute(request: Request): String {
                val url = request.url.toString()
                seenUrls.add(url)
                return if (url.contains("FrierenSeason2")) {
                    """<html><body><div class="c"><a href="/ok">Frieren Season 2</a></div></body></html>"""
                } else {
                    "<html><body></body></html>"
                }
            }
        }

        val config = CrawlConfigItem(
            name = "Mock",
            baseUrl = "https://mock.test",
            searchUrl = "https://mock.test/s?q={keyword}",
            searchList = "//div[@class='c']",
            searchName = "//a",
            searchLink = "//a",
        )
        val engine = RuleEngine(fakeTransport)
        val found = engine.search("Frieren Season 2", config)

        assertThat(seenUrls).hasSize(2)
        assertThat(found).containsExactly(SearchResourceItem("Frieren Season 2", "/ok"))
    }

    @Test
    fun `SourceWeightRanker ranks closer anime titles first and RuleApiLevel validates compatibility`() {
        val ranked = SourceWeightRanker.rankMatches(
            queryTitles = listOf("葬送的芙莉莲"),
            candidates = listOf(
                SearchResourceItem("完全无关的番剧", "/1"),
                SearchResourceItem("葬送的芙莉莲 第二季", "/2"),
                SearchResourceItem("葬送的芙莉莲", "/3"),
            ),
        )
        assertThat(ranked.first().link).isEqualTo("/3")
        assertThat(ranked[1].link).isEqualTo("/2")

        assertThat(RuleApiLevel.check("3")).isEqualTo(RuleCompatibility.Compatible)
        assertThat(RuleApiLevel.check("4")).isEqualTo(RuleCompatibility.RequiresNewerClient)
        assertThat(RuleApiLevel.check("0")).isEqualTo(RuleCompatibility.Invalid)
    }
}

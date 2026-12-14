package com.animeflow.tv.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

object RuleMode {
    const val XPATH = "xpath"
    const val API = "api"

    fun normalize(value: String?): String = if (value == API) API else XPATH
}

object ApiBodyType {
    const val NONE = "none"
    const val JSON = "json"
    const val FORM = "form"

    fun normalize(value: String?): String = when (value) {
        JSON -> JSON
        FORM -> FORM
        else -> NONE
    }
}

object ApiChapterFormat {
    const val NESTED = "nested"
    const val DELIMITED = "delimited"

    fun normalize(value: String?): String = if (value == DELIMITED) DELIMITED else NESTED
}

object CaptchaType {
    const val IMAGE_CAPTCHA = 1
    const val AUTO_CLICK_BUTTON = 2
}

object CaptchaDetectType {
    const val XPATH = 1
    const val TEXT = 2
    const val REGEX = 3
}

enum class RuleCompatibility {
    Compatible,
    RequiresNewerClient,
    Invalid,
}

/**
 * Exact compatibility checker ported from lib/core/crawler/rule_api_level.dart.
 * Supports Level 1 (XPath), Level 2 (API mode), and Level 3 (sourceTemplate).
 */
object RuleApiLevel {
    const val LEGACY_XPATH = 1
    const val API_MODE = 2
    const val SOURCE_TEMPLATE = 3
    const val CURRENT = SOURCE_TEMPLATE
    const val DEFAULT_API = "1"

    fun check(rawApi: String?): RuleCompatibility {
        val raw = rawApi?.trim().orEmpty()
        if (raw.isEmpty()) return RuleCompatibility.Compatible
        val parsed = raw.toIntOrNull() ?: return RuleCompatibility.Invalid
        if (parsed < 1) return RuleCompatibility.Invalid
        if (parsed > CURRENT) return RuleCompatibility.RequiresNewerClient
        return RuleCompatibility.Compatible
    }
}

@Serializable
data class AntiCrawlerConfig(
    val enabled: Boolean = false,
    val captchaType: Int = CaptchaType.IMAGE_CAPTCHA,
    val captchaImage: String = "",
    val captchaInput: String = "",
    val captchaButton: String = "",
    val captchaDetectType: Int = CaptchaDetectType.XPATH,
    val captchaDetectValue: String = "",
    val captchaPageUrl: String = "",
    val captchaScript: String = "",
)

@Serializable
data class ApiRequestConfig(
    val method: String = "GET",
    val url: String = "",
    val headers: Map<String, JsonElement> = emptyMap(),
    val query: Map<String, JsonElement> = emptyMap(),
    val bodyType: String = ApiBodyType.NONE,
    val body: JsonElement? = null,
)

@Serializable
data class ApiSearchConfig(
    val request: ApiRequestConfig = ApiRequestConfig(),
    val listPath: String = "$.data[*]",
    val namePath: String = "$.name",
    val sourcePath: String = "$.url",
    val sourceTemplate: String = "",
)

@Serializable
data class ApiEpisodePageConfig(
    val url: String = "",
    val query: Map<String, JsonElement> = emptyMap(),
)

@Serializable
data class ApiChapterConfig(
    val request: ApiRequestConfig = ApiRequestConfig(),
    val format: String = ApiChapterFormat.NESTED,
    val roadsPath: String = "$.data.roads[*]",
    val roadNamePath: String = "$.name",
    val episodesPath: String = "$.episodes[*]",
    val episodeNamePath: String = "$.name",
    val episodeUrlPath: String = "$.url",
    val roadNamesPath: String = "",
    val roadEpisodesPath: String = "",
    val roadSeparator: String = "$$$",
    val episodeSeparator: String = "#",
    val fieldSeparator: String = "$",
    val variables: Map<String, String> = emptyMap(),
    val episodePage: ApiEpisodePageConfig? = null,
)

/**
 * 100% lossless schema match for AnimeFlow's CrawlConfigItem (API Level 1/2/3).
 */
@Serializable
data class CrawlConfigItem(
    val version: String = "",
    val name: String = "",
    val iconUrl: String = "",
    val baseUrl: String = "",
    val searchUrl: String = "",
    val searchList: String = "",
    val searchName: String = "",
    val searchLink: String = "",
    val lineNames: String = "",
    val lineList: String = "",
    val episode: String = "",
    val antiCrawlerConfig: AntiCrawlerConfig = AntiCrawlerConfig(),
    val searchMode: String = RuleMode.XPATH,
    val chapterMode: String = RuleMode.XPATH,
    val searchApiConfig: ApiSearchConfig? = null,
    val chapterApiConfig: ApiChapterConfig? = null,
    val api: String = RuleApiLevel.DEFAULT_API,
) {
    val usesApiSearch: Boolean get() = RuleMode.normalize(searchMode) == RuleMode.API
    val usesApiChapter: Boolean get() = RuleMode.normalize(chapterMode) == RuleMode.API
    val compatibility: RuleCompatibility get() = RuleApiLevel.check(api)
}

@Serializable
data class PluginCatalogItem(
    val name: String,
    val path: String,
    val version: String,
    val icon: String? = null,
    val updateTime: JsonElement? = null,
    val api: String? = null,
)

data class SearchResourceItem(
    val name: String,
    val link: String,
)

data class EpisodeResource(
    val episodeSort: Int,
    val link: String,
    val name: String = "",
)

data class EpisodeResourceLine(
    val lineName: String,
    val episodes: List<EpisodeResource>,
)

data class SniffedVideoSource(
    val videoUrl: String,
    val headers: Map<String, String> = emptyMap(),
)

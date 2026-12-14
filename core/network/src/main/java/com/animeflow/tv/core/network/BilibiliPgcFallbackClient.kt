package com.animeflow.tv.core.network

import com.animeflow.tv.core.model.AppLogBuffer
import com.animeflow.tv.core.model.BgmCalendarEntry
import com.animeflow.tv.core.model.BgmEpisode
import com.animeflow.tv.core.model.BgmEpisodePage
import com.animeflow.tv.core.model.BgmHotEntry
import com.animeflow.tv.core.model.BgmHotPage
import com.animeflow.tv.core.model.BgmImages
import com.animeflow.tv.core.model.BgmRating
import com.animeflow.tv.core.model.BgmSubject
import com.animeflow.tv.core.model.BgmSubjectPage
import com.animeflow.tv.core.model.BgmTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Domestic Mainland China fallback catalog backed by Bilibili's public PGC endpoints.
 * Used automatically when `api.bgm.tv` / `next.bgm.tv` are SNI-blocked (`Connection reset`).
 */
class BilibiliPgcFallbackClient(
    private val json: Json,
) {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
                    )
                    .header("Referer", "https://www.bilibili.com/")
                    .header("Cookie", "buvid3=infoc;")
                    .build()
                chain.proceed(req)
            }
            .build()
    }

    suspend fun getCalendar(): Map<String, List<BgmCalendarEntry>> = withContext(Dispatchers.IO) {
        val url = "https://api.bilibili.com/pgc/web/timeline?types=1&before=6&after=6"
        val root = executeJson(url)
        val days = root["result"]?.jsonArray ?: JsonArray(emptyList())
        val map = linkedMapOf<String, List<BgmCalendarEntry>>()
        for (dayEl in days) {
            val dayObj = dayEl.jsonObject
            val dayOfWeek = dayObj["day_of_week"]?.jsonPrimitive?.intOrNull ?: continue
            val episodes = dayObj["episodes"]?.jsonArray ?: continue
            val entries = episodes.mapNotNull { epEl ->
                val ep = epEl.jsonObject
                val seasonId = ep["season_id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                val title = ep["title"]?.jsonPrimitive?.content.orEmpty()
                if (title.isBlank()) return@mapNotNull null
                val cover = normalizeCover(ep["cover"]?.jsonPrimitive?.content)
                val pubIndex = ep["pub_index"]?.jsonPrimitive?.content.orEmpty()
                val pubTime = ep["pub_time"]?.jsonPrimitive?.content.orEmpty()
                val summaryHint = listOf(pubIndex, pubTime).filter { it.isNotBlank() }.joinToString(" · ")
                BgmCalendarEntry(
                    subject = BgmSubject(
                        id = toSubjectId(seasonId),
                        name = title,
                        nameCN = title,
                        summary = summaryHint,
                        date = dayObj["date"]?.jsonPrimitive?.content.orEmpty(),
                        images = cover?.let { BgmImages(large = it, common = it, medium = it) },
                    ),
                    watchers = 0,
                )
            }
            if (entries.isNotEmpty()) {
                val key = dayOfWeek.toString()
                map[key] = map[key].orEmpty() + entries
            }
        }
        AppLogBuffer.log("BilibiliFallback", "时间表加载成功，共 ${map.values.sumOf { it.size }} 条")
        map
    }

    suspend fun getHotSubjects(limit: Int = 20, offset: Int = 0): BgmHotPage = withContext(Dispatchers.IO) {
        val safeLimit = limit.coerceIn(1, 30)
        val page = (offset / safeLimit) + 1
        val url = "https://api.bilibili.com/pgc/season/index/result" +
            "?season_version=-1&spoken_language_type=-1&area=-1&is_finish=-1&copyright=-1" +
            "&season_status=-1&season_month=-1&year=-1&style_id=-1&order=3&st=1&sort=0" +
            "&page=$page&season_type=1&pagesize=$safeLimit&type=1"
        val root = executeJson(url)
        val dataObj = root["data"]?.jsonObject ?: JsonObject(emptyMap())
        val list = dataObj["list"]?.jsonArray ?: JsonArray(emptyList())
        val entries = list.mapNotNull { el ->
            val subject = parseIndexItem(el.jsonObject) ?: return@mapNotNull null
            BgmHotEntry(subject = subject, count = 0)
        }
        val total = dataObj["total"]?.jsonPrimitive?.intOrNull ?: entries.size
        AppLogBuffer.log("BilibiliFallback", "热门新番加载成功，${entries.size} 条")
        BgmHotPage(data = entries, total = total)
    }

    suspend fun getRankingSubjects(
        sort: String,
        page: Int,
        year: Int? = null,
        month: Int? = null,
    ): BgmSubjectPage = withContext(Dispatchers.IO) {
        val order = when (sort.lowercase()) {
            "heat", "trends" -> 2 // 播放量
            "date" -> 0 // 更新时间
            else -> 4 // 最高评分
        }
        val seasonMonth = when (month) {
            1, 2, 3 -> 1
            4, 5, 6 -> 4
            7, 8, 9 -> 7
            10, 11, 12 -> 10
            else -> -1
        }
        val yearParam = year?.let { URLEncoder.encode("[$it,${it + 1})", "UTF-8") } ?: "-1"
        val url = "https://api.bilibili.com/pgc/season/index/result" +
            "?season_version=-1&spoken_language_type=-1&area=-1&is_finish=-1&copyright=-1" +
            "&season_status=-1&season_month=$seasonMonth&year=$yearParam&style_id=-1" +
            "&order=$order&st=1&sort=0&page=${page.coerceAtLeast(1)}&season_type=1&pagesize=24&type=1"
        val root = executeJson(url)
        val dataObj = root["data"]?.jsonObject ?: JsonObject(emptyMap())
        val list = dataObj["list"]?.jsonArray ?: JsonArray(emptyList())
        val items = list.mapNotNull { parseIndexItem(it.jsonObject) }
        val total = dataObj["total"]?.jsonPrimitive?.intOrNull ?: items.size
        AppLogBuffer.log("BilibiliFallback", "排行榜加载成功，${items.size} 条")
        BgmSubjectPage(data = items, total = total)
    }

    suspend fun getSubjectDetail(subjectId: Int): BgmSubject = withContext(Dispatchers.IO) {
        val seasonId = toSeasonId(subjectId)
        val url = "https://api.bilibili.com/pgc/view/web/season?season_id=$seasonId"
        val root = executeJson(url)
        val res = root["result"]?.jsonObject ?: error("Bilibili 番剧详情为空")
        val title = res["title"]?.jsonPrimitive?.content.orEmpty()
        val cover = normalizeCover(res["cover"]?.jsonPrimitive?.content)
        val evaluate = res["evaluate"]?.jsonPrimitive?.content.orEmpty()
        val score = res["rating"]?.jsonObject?.get("score")?.jsonPrimitive?.doubleOrNull ?: 0.0
        val ratingCount = res["rating"]?.jsonObject?.get("count")?.jsonPrimitive?.intOrNull ?: 0
        val pubDate = res["publish"]?.jsonObject?.get("pub_time_show")?.jsonPrimitive?.content.orEmpty()
        val styles = res["styles"]?.jsonArray?.mapNotNull { el ->
            el.jsonPrimitive.content.takeIf { it.isNotBlank() }?.let { BgmTag(name = it) }
        }.orEmpty()
        val eps = res["episodes"]?.jsonArray?.size ?: 0
        BgmSubject(
            id = subjectId,
            name = title,
            nameCN = title,
            summary = evaluate,
            date = pubDate,
            images = cover?.let { BgmImages(large = it, common = it, medium = it) },
            rating = if (score > 0.0) BgmRating(score = score, total = ratingCount) else null,
            eps = eps,
            totalEpisodes = eps,
            tags = styles,
        )
    }

    suspend fun getSubjectEpisodes(subjectId: Int): BgmEpisodePage = withContext(Dispatchers.IO) {
        val seasonId = toSeasonId(subjectId)
        val url = "https://api.bilibili.com/pgc/view/web/season?season_id=$seasonId"
        val root = executeJson(url)
        val res = root["result"]?.jsonObject ?: return@withContext BgmEpisodePage()
        val rawEps = res["episodes"]?.jsonArray ?: return@withContext BgmEpisodePage()
        val mapped = rawEps.mapIndexed { idx, el ->
            val ep = el.jsonObject
            val epId = ep["id"]?.jsonPrimitive?.intOrNull ?: (idx + 1)
            val epTitle = ep["title"]?.jsonPrimitive?.content.orEmpty()
            val longTitle = ep["long_title"]?.jsonPrimitive?.content.orEmpty()
            val sortVal = epTitle.toDoubleOrNull() ?: (idx + 1).toDouble()
            BgmEpisode(
                id = epId,
                subjectID = subjectId,
                sort = sortVal,
                ep = sortVal,
                type = 0,
                name = epTitle,
                nameCN = longTitle.ifBlank { "第 $epTitle 话" },
                airdate = "",
                duration = "",
                desc = longTitle,
            )
        }
        BgmEpisodePage(data = mapped, total = mapped.size)
    }

    suspend fun searchSubjects(keyword: String): BgmSubjectPage = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(keyword, "UTF-8")
        val url = "https://api.bilibili.com/x/web-interface/search/type?search_type=media_bangumi&keyword=$encoded"
        val root = executeJson(url)
        val results = root["data"]?.jsonObject?.get("result")?.jsonArray ?: JsonArray(emptyList())
        val items = results.mapNotNull { el ->
            val obj = el.jsonObject
            val seasonId = obj["season_id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val rawTitle = obj["title"]?.jsonPrimitive?.content.orEmpty()
            val cleanTitle = rawTitle.replace(EM_TAG_REGEX, "")
            if (cleanTitle.isBlank()) return@mapNotNull null
            val cover = normalizeCover(obj["cover"]?.jsonPrimitive?.content)
            val score = obj["media_score"]?.jsonObject?.get("score")?.jsonPrimitive?.doubleOrNull ?: 0.0
            val desc = obj["desc"]?.jsonPrimitive?.content.orEmpty()
            val styles = obj["styles"]?.jsonPrimitive?.content.orEmpty()
            BgmSubject(
                id = toSubjectId(seasonId),
                name = cleanTitle,
                nameCN = cleanTitle,
                summary = desc,
                date = styles,
                images = cover?.let { BgmImages(large = it, common = it, medium = it) },
                rating = if (score > 0.0) BgmRating(score = score) else null,
            )
        }
        AppLogBuffer.log("BilibiliFallback", "搜索「$keyword」成功，${items.size} 条")
        BgmSubjectPage(data = items, total = items.size)
    }

    private fun parseIndexItem(obj: JsonObject): BgmSubject? {
        val seasonId = obj["season_id"]?.jsonPrimitive?.intOrNull ?: return null
        val title = obj["title"]?.jsonPrimitive?.content.orEmpty()
        if (title.isBlank()) return null
        val cover = normalizeCover(obj["cover"]?.jsonPrimitive?.content)
        val score = obj["score"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0
        val indexShow = obj["index_show"]?.jsonPrimitive?.content.orEmpty()
        val orderText = obj["order"]?.jsonPrimitive?.content.orEmpty()
        val subtitle = listOf(indexShow, orderText).filter { it.isNotBlank() }.joinToString(" · ")
        return BgmSubject(
            id = toSubjectId(seasonId),
            name = title,
            nameCN = title,
            summary = subtitle,
            date = indexShow,
            images = cover?.let { BgmImages(large = it, common = it, medium = it) },
            rating = if (score > 0.0) BgmRating(score = score) else null,
        )
    }

    private fun executeJson(url: String): JsonObject {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("HTTP ${resp.code} ($url)")
            }
            val body = resp.body?.string().orEmpty()
            val root = json.parseToJsonElement(body).jsonObject
            val code = root["code"]?.jsonPrimitive?.intOrNull ?: 0
            if (code != 0) {
                val msg = root["message"]?.jsonPrimitive?.content ?: "code=$code"
                error("Bilibili API 错误: $msg")
            }
            return root
        }
    }

    private fun normalizeCover(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://") -> "https://" + trimmed.removePrefix("http://")
            else -> trimmed
        }
    }

    companion object {
        const val SEASON_ID_OFFSET = 1_000_000_000
        private val EM_TAG_REGEX = Regex("</?em[^>]*>")

        fun isBilibiliSubjectId(subjectId: Int): Boolean = subjectId >= SEASON_ID_OFFSET
        fun toSubjectId(seasonId: Int): Int = SEASON_ID_OFFSET + seasonId
        fun toSeasonId(subjectId: Int): Int = (subjectId - SEASON_ID_OFFSET).coerceAtLeast(1)
    }
}

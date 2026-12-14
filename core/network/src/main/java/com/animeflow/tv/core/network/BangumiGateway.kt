package com.animeflow.tv.core.network

import com.animeflow.tv.core.model.AppLogBuffer
import com.animeflow.tv.core.model.BgmActor
import com.animeflow.tv.core.model.BgmCalendarEntry
import com.animeflow.tv.core.model.BgmCharacter
import com.animeflow.tv.core.model.BgmCharacterPage
import com.animeflow.tv.core.model.BgmCommentPage
import com.animeflow.tv.core.model.BgmEpisodePage
import com.animeflow.tv.core.model.BgmHotEntry
import com.animeflow.tv.core.model.BgmHotPage
import com.animeflow.tv.core.model.BgmImages
import com.animeflow.tv.core.model.BgmRecommendation
import com.animeflow.tv.core.model.BgmRelationItem
import com.animeflow.tv.core.model.BgmRelationPage
import com.animeflow.tv.core.model.BgmStaffPage
import com.animeflow.tv.core.model.BgmStaffPerson
import com.animeflow.tv.core.model.BgmSubject
import com.animeflow.tv.core.model.BgmSubjectPage
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class PublicWeekday(
    val id: Int = 1,
    val en: String = "",
    val cn: String = "",
)

@Serializable
data class PublicCalendarDay(
    val weekday: PublicWeekday = PublicWeekday(),
    val items: List<BgmSubject> = emptyList(),
)

@Serializable
data class PublicCharacterDto(
    val id: Int = 0,
    val name: String = "",
    val relation: String = "",
    val images: BgmImages? = null,
    val actors: List<BgmActor> = emptyList(),
)

@Serializable
data class PublicPersonDto(
    val id: Int = 0,
    val name: String = "",
    val relation: String = "",
    val images: BgmImages? = null,
)

@Serializable
data class PublicRelatedSubjectDto(
    val id: Int = 0,
    val name: String = "",
    @SerialName("name_cn") val nameCn: String = "",
    val relation: String = "",
    val images: BgmImages? = null,
)

interface PublicBangumiApi {
    @GET("/calendar")
    suspend fun getCalendar(): List<PublicCalendarDay>

    @GET("/v0/subjects")
    suspend fun getSubjects(
        @Query("type") type: Int = 2,
        @Query("sort") sort: String = "rank",
        @Query("cat") cat: Int? = null,
        @Query("year") year: Int? = null,
        @Query("month") month: Int? = null,
        @Query("limit") limit: Int = 24,
        @Query("offset") offset: Int = 0,
    ): BgmSubjectPage

    @GET("/v0/subjects/{subjectId}")
    suspend fun getSubjectDetail(@Path("subjectId") subjectId: Int): BgmSubject

    @GET("/v0/episodes")
    suspend fun getSubjectEpisodes(
        @Query("subject_id") subjectId: Int,
        @Query("type") type: Int = 0,
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0,
    ): BgmEpisodePage

    @GET("/v0/subjects/{subjectId}/characters")
    suspend fun getSubjectCharacters(@Path("subjectId") subjectId: Int): List<PublicCharacterDto>

    @GET("/v0/subjects/{subjectId}/persons")
    suspend fun getSubjectPersons(@Path("subjectId") subjectId: Int): List<PublicPersonDto>

    @GET("/v0/subjects/{subjectId}/subjects")
    suspend fun getSubjectRelations(@Path("subjectId") subjectId: Int): List<PublicRelatedSubjectDto>

    @POST("/v0/search/subjects")
    suspend fun searchSubjects(
        @Body body: Map<String, @JvmSuppressWildcards JsonElement>,
        @Query("limit") limit: Int = 24,
        @Query("offset") offset: Int = 0,
    ): BgmSubjectPage
}

interface NextBangumiApi {
    @GET("/p1/trending/subjects")
    suspend fun getTrendingSubjects(
        @Query("type") type: Int = 2,
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
    ): BgmHotPage
}

/**
 * Unified resilient gateway for anime discovery, search, and detail metadata.
 * Uses [AnimeFlowService] when app credentials are configured, and automatically
 * falls back to official public Bangumi endpoints (`api.bgm.tv` & `next.bgm.tv`)
 * so the TV app works out-of-the-box with zero private keys.
 */
class BangumiGateway(
    private val animeFlowService: AnimeFlowService,
    private val publicBangumiApi: PublicBangumiApi,
    private val nextBangumiApi: NextBangumiApi,
    private val credentials: AnimeFlowCredentials,
) {
    private val hasFlowCredentials: Boolean
        get() = credentials.appId.isNotBlank() && credentials.secret.isNotBlank()

    suspend fun getCalendar(): Map<String, List<BgmCalendarEntry>> {
        if (hasFlowCredentials) {
            val flow = runCatching { animeFlowService.getCalendar().data }
                .onFailure { AppLogBuffer.log("BangumiGateway", "Flow getCalendar 失败，切换公网", it) }
                .getOrNull()
            if (!flow.isNullOrEmpty()) return flow
        }
        AppLogBuffer.log("BangumiGateway", "请求公网 api.bgm.tv/calendar")
        val days = runCatching { publicBangumiApi.getCalendar() }
            .onFailure { AppLogBuffer.log("BangumiGateway", "公网 /calendar 失败", it) }
            .getOrThrow()
        AppLogBuffer.log("BangumiGateway", "公网 /calendar 成功，返回 ${days.size} 天")
        return days.associate { day ->
            day.weekday.id.toString() to day.items.map { subject ->
                BgmCalendarEntry(subject = subject, watchers = 0)
            }
        }
    }

    suspend fun getHotSubjects(limit: Int = 20, offset: Int = 0): BgmHotPage {
        if (hasFlowCredentials) {
            val flow = runCatching { animeFlowService.getHotSubjects(limit = limit, offset = offset).data }
                .onFailure { AppLogBuffer.log("BangumiGateway", "Flow getHotSubjects 失败，切换公网", it) }
                .getOrNull()
            if (flow != null && flow.data.isNotEmpty()) return flow
        }
        AppLogBuffer.log("BangumiGateway", "请求公网 next.bgm.tv/p1/trending/subjects")
        val nextHot = runCatching { nextBangumiApi.getTrendingSubjects(limit = limit, offset = offset) }
            .onFailure { AppLogBuffer.log("BangumiGateway", "next.bgm.tv 热门接口失败，回退 v0/subjects", it) }
            .getOrNull()
        if (nextHot != null && nextHot.data.isNotEmpty()) {
            AppLogBuffer.log("BangumiGateway", "next.bgm.tv 热门成功，${nextHot.data.size} 条")
            return nextHot
        }

        AppLogBuffer.log("BangumiGateway", "请求公网 api.bgm.tv/v0/subjects?sort=rank")
        val ranked = runCatching { publicBangumiApi.getSubjects(type = 2, sort = "rank", limit = limit, offset = offset) }
            .onFailure { AppLogBuffer.log("BangumiGateway", "公网 v0/subjects 失败", it) }
            .getOrThrow()
        AppLogBuffer.log("BangumiGateway", "公网 v0/subjects 成功，${ranked.data.size} 条")
        return BgmHotPage(
            data = ranked.data.map { BgmHotEntry(subject = it, count = 0) },
            total = ranked.total,
        )
    }

    suspend fun getRankingSubjects(
        sort: String,
        page: Int,
        cat: Int? = null,
        year: Int? = null,
        month: Int? = null,
        tags: List<String>? = null,
    ): BgmSubjectPage {
        if (hasFlowCredentials) {
            val flow = runCatching {
                animeFlowService.getRankingSubjects(
                    sort = sort,
                    page = page,
                    cat = cat,
                    year = year,
                    month = month,
                    tags = tags,
                ).data
            }.getOrNull()
            if (flow != null && flow.data.isNotEmpty()) return flow
        }
        val limit = 24
        val offset = ((page - 1).coerceAtLeast(0)) * limit
        val mappedSort = when (sort.lowercase()) {
            "heat", "trends" -> "heat"
            "date" -> "date"
            else -> "rank"
        }
        return publicBangumiApi.getSubjects(
            type = 2,
            sort = mappedSort,
            cat = cat,
            year = year,
            month = month,
            limit = limit,
            offset = offset,
        )
    }

    suspend fun getSubjectDetail(subjectId: Int): BgmSubject {
        if (hasFlowCredentials) {
            val flow = runCatching { animeFlowService.getSubjectDetail(subjectId).data }.getOrNull()
            if (flow != null) return flow
        }
        return publicBangumiApi.getSubjectDetail(subjectId)
    }

    suspend fun getSubjectEpisodes(subjectId: Int, limit: Int = 100, offset: Int = 0): BgmEpisodePage {
        if (hasFlowCredentials) {
            val flow = runCatching { animeFlowService.getSubjectEpisodes(subjectId, limit, offset).data }.getOrNull()
            if (flow != null && flow.data.isNotEmpty()) return flow
        }
        return publicBangumiApi.getSubjectEpisodes(subjectId = subjectId, limit = limit, offset = offset)
    }

    suspend fun getSubjectCharacters(subjectId: Int): BgmCharacterPage {
        if (hasFlowCredentials) {
            val flow = runCatching { animeFlowService.getSubjectCharacters(subjectId).data }.getOrNull()
            if (flow != null && flow.data.isNotEmpty()) return flow
        }
        val list = publicBangumiApi.getSubjectCharacters(subjectId).map { dto ->
            BgmCharacter(
                id = dto.id,
                name = dto.name,
                relation = dto.relation,
                images = dto.images,
                actors = dto.actors,
            )
        }
        return BgmCharacterPage(data = list, total = list.size)
    }

    suspend fun getSubjectStaff(subjectId: Int): BgmStaffPage {
        if (hasFlowCredentials) {
            val flow = runCatching { animeFlowService.getSubjectStaff(subjectId).data }.getOrNull()
            if (flow != null && flow.data.isNotEmpty()) return flow
        }
        val list = publicBangumiApi.getSubjectPersons(subjectId).map { dto ->
            BgmStaffPerson(
                id = dto.id,
                name = dto.name,
                relation = dto.relation,
                images = dto.images,
            )
        }
        return BgmStaffPage(data = list, total = list.size)
    }

    suspend fun getSubjectComments(subjectId: Int): BgmCommentPage {
        if (hasFlowCredentials) {
            val flow = runCatching { animeFlowService.getSubjectComments(subjectId).data }.getOrNull()
            if (flow != null) return flow
        }
        return BgmCommentPage()
    }

    suspend fun getSubjectRelations(subjectId: Int): BgmRelationPage {
        if (hasFlowCredentials) {
            val flow = runCatching { animeFlowService.getSubjectRelations(subjectId).data }.getOrNull()
            if (flow != null && flow.data.isNotEmpty()) return flow
        }
        val list = publicBangumiApi.getSubjectRelations(subjectId).map { dto ->
            BgmRelationItem(
                subject = BgmSubject(
                    id = dto.id,
                    name = dto.name,
                    nameCnSnake = dto.nameCn,
                    images = dto.images,
                ),
                relation = dto.relation,
            )
        }
        return BgmRelationPage(data = list, total = list.size)
    }

    suspend fun getSubjectRecommendations(subjectId: Int): List<BgmRecommendation> {
        if (hasFlowCredentials) {
            val flow = runCatching { animeFlowService.getSubjectRecommendations(subjectId).data }.getOrNull()
            if (!flow.isNullOrEmpty()) return flow
        }
        return emptyList()
    }

    suspend fun searchSubjects(keyword: String, limit: Int = 24, offset: Int = 0): BgmSubjectPage {
        val body = mapOf(
            "keyword" to JsonPrimitive(keyword),
            "filter" to JsonObject(mapOf("type" to JsonArray(listOf(JsonPrimitive(2))))),
        )
        if (hasFlowCredentials) {
            val flow = runCatching {
                animeFlowService.searchSubjects(body = body, limit = limit, offset = offset).data
            }.getOrNull()
            if (flow != null) return flow
        }
        return publicBangumiApi.searchSubjects(body = body, limit = limit, offset = offset)
    }
}

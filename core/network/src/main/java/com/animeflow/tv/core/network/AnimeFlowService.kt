package com.animeflow.tv.core.network

import com.animeflow.tv.core.model.BangumiBindInfo
import com.animeflow.tv.core.model.BgmCalendarEntry
import com.animeflow.tv.core.model.BgmCharacterPage
import com.animeflow.tv.core.model.BgmCommentPage
import com.animeflow.tv.core.model.BgmEpisodePage
import com.animeflow.tv.core.model.BgmHotPage
import com.animeflow.tv.core.model.BgmRecommendation
import com.animeflow.tv.core.model.BgmRelationPage
import com.animeflow.tv.core.model.BgmStaffPage
import com.animeflow.tv.core.model.BgmSubject
import com.animeflow.tv.core.model.BgmSubjectPage
import com.animeflow.tv.core.model.BgmUserCollectionPage
import com.animeflow.tv.core.model.CaptchaItem
import com.animeflow.tv.core.model.CollectionConflictItem
import com.animeflow.tv.core.model.CollectionUpdateResult
import com.animeflow.tv.core.model.ConflictResolutionRequest
import com.animeflow.tv.core.model.DanmakuCommentsPayload
import com.animeflow.tv.core.model.DanmakuSearchResponse
import com.animeflow.tv.core.model.FlowApiEnvelope
import com.animeflow.tv.core.model.FlowToken
import com.animeflow.tv.core.model.FlowUser
import com.animeflow.tv.core.model.GithubRelease
import com.animeflow.tv.core.model.OnlineCount
import com.animeflow.tv.core.model.PlayHistoryItem
import com.animeflow.tv.core.model.SearchSuggestionsResponse
import com.animeflow.tv.core.model.SendDanmakuRequest
import com.animeflow.tv.core.model.TraceMoeResponse
import com.animeflow.tv.core.model.WallpaperPage
import com.animeflow.tv.core.model.WatchingSubject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface AnimeFlowService {

    // --- Discovery & Bangumi Proxy ---
    @GET("/api/v1/bangumi/calendar")
    suspend fun getCalendar(
        @Query("year") year: Int? = null,
        @Query("month") month: Int? = null,
        @Query("useImageCdn") useImageCdn: Boolean = false,
    ): FlowApiEnvelope<Map<String, List<BgmCalendarEntry>>>

    @GET("/api/v1/bangumi/trending/subjects")
    suspend fun getHotSubjects(
        @Query("type") type: Int = 2,
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
        @Query("useImageCdn") useImageCdn: Boolean = false,
    ): FlowApiEnvelope<BgmHotPage>

    @GET("/api/v1/bangumi/subjects")
    suspend fun getRankingSubjects(
        @Query("type") type: Int = 2,
        @Query("sort") sort: String,
        @Query("page") page: Int,
        @Query("cat") cat: Int? = null,
        @Query("year") year: Int? = null,
        @Query("month") month: Int? = null,
        @Query("tags") tags: List<String>? = null,
        @Query("useImageCdn") useImageCdn: Boolean = false,
    ): FlowApiEnvelope<BgmSubjectPage>

    @GET("/api/v1/bangumi/subjects/{subjectId}")
    suspend fun getSubjectDetail(
        @Path("subjectId") subjectId: Int,
        @Query("useImageCdn") useImageCdn: Boolean = false,
    ): FlowApiEnvelope<BgmSubject>

    @GET("/api/v1/bangumi/subjects/{subjectId}/episodes")
    suspend fun getSubjectEpisodes(
        @Path("subjectId") subjectId: Int,
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0,
    ): FlowApiEnvelope<BgmEpisodePage>

    @GET("/api/v1/bangumi/subjects/{subjectId}/stills")
    suspend fun getSubjectStills(
        @Path("subjectId") subjectId: Int,
    ): FlowApiEnvelope<List<String>>

    @GET("/api/v1/bangumi/subjects/{subjectId}/characters")
    suspend fun getSubjectCharacters(
        @Path("subjectId") subjectId: Int,
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
        @Query("type") type: Int? = null,
    ): FlowApiEnvelope<BgmCharacterPage>

    @GET("/api/v1/bangumi/subjects/{subjectId}/staffs/persons")
    suspend fun getSubjectStaff(
        @Path("subjectId") subjectId: Int,
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
    ): FlowApiEnvelope<BgmStaffPage>

    @GET("/api/v1/bangumi/subjects/{subjectId}/comments")
    suspend fun getSubjectComments(
        @Path("subjectId") subjectId: Int,
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
    ): FlowApiEnvelope<BgmCommentPage>

    @GET("/api/v1/bangumi/subjects/{subjectId}/relations")
    suspend fun getSubjectRelations(
        @Path("subjectId") subjectId: Int,
        @Query("type") type: Int = 2,
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
    ): FlowApiEnvelope<BgmRelationPage>

    @GET("/api/bangumi/subjects/{subjectId}/recommendations")
    suspend fun getSubjectRecommendations(
        @Path("subjectId") subjectId: Int,
        @Header("X-Api-Version") apiVersion: String = "2",
    ): FlowApiEnvelope<List<BgmRecommendation>>

    @POST("/api/v1/bangumi/search/subjects")
    suspend fun searchSubjects(
        @Body body: Map<String, @JvmSuppressWildcards JsonElement>,
        @Query("limit") limit: Int = 24,
        @Query("offset") offset: Int = 0,
        @Query("useImageCdn") useImageCdn: Boolean = false,
    ): FlowApiEnvelope<BgmSubjectPage>

    @GET("/api/v1/bangumi/search/suggestions")
    suspend fun searchSuggestions(
        @Query("keyword") keyword: String,
        @Query("limit") limit: Int = 20,
        @Query("type") type: Int = 2,
    ): FlowApiEnvelope<SearchSuggestionsResponse>

    // --- Danmaku ---
    @GET("/api/danmaku")
    suspend fun getMergedDanmaku(
        @Query("subjectId") subjectId: Int,
        @Query("episodeId") episodeId: Int,
        @Query("withRelated") withRelated: Boolean = true,
        @Header("X-Api-Version") apiVersion: String = "2",
    ): FlowApiEnvelope<DanmakuCommentsPayload>

    @GET("/api/v1/danmaku/{episodeId}")
    suspend fun getDanDanPlayDanmaku(
        @Path("episodeId") dandanEpisodeId: Int,
        @Query("withRelated") withRelated: Boolean = true,
    ): FlowApiEnvelope<DanmakuCommentsPayload>

    @GET("/api/v1/danmaku/search/episodes")
    suspend fun searchDanmakuEpisodes(
        @Query("anime") title: String,
        @Query("v2") v2: Boolean = true,
    ): FlowApiEnvelope<DanmakuSearchResponse>

    @POST("/api/danmaku")
    suspend fun sendDanmaku(
        @Body request: SendDanmakuRequest,
        @Header("X-Api-Version") apiVersion: String = "2",
    ): FlowApiEnvelope<JsonElement>

    // --- Account & Bangumi OAuth ---
    @POST("/api/verify/captcha")
    suspend fun generateCaptcha(@Query("captchaId") captchaId: String? = null): FlowApiEnvelope<CaptchaItem>

    @POST("/api/v1/account/email/login")
    suspend fun emailLogin(@Body body: Map<String, String>): FlowApiEnvelope<FlowToken>

    @POST("/api/v1/account/logout")
    suspend fun logout(): FlowApiEnvelope<JsonElement>

    @GET("/api/v1/users")
    suspend fun getCurrentUser(): FlowApiEnvelope<FlowUser>

    @GET("/api/oauth/session")
    suspend fun createOAuthSession(
        @Query("platform") platform: String = "ANDROID",
        @Query("bindMode") bindMode: Boolean = true,
    ): FlowApiEnvelope<Map<String, String>>

    @GET("/api/oauth/bind-code")
    suspend fun pollOAuthBindCode(
        @Query("sessionId") sessionId: String,
    ): FlowApiEnvelope<String>

    @POST("/api/v1/account/oauth/bangumi/login")
    suspend fun bangumiLogin(@Body body: Map<String, String>): FlowApiEnvelope<FlowToken>

    @GET("/api/v1/account/oauth/bangumi")
    suspend fun getBangumiBindInfo(): FlowApiEnvelope<BangumiBindInfo>

    @POST("/api/v1/account/oauth/bangumi/bind")
    suspend fun bindBangumi(@Body body: Map<String, String>): FlowApiEnvelope<BangumiBindInfo>

    @POST("/api/v1/account/oauth/bangumi/unbind")
    suspend fun unbindBangumi(): FlowApiEnvelope<BangumiBindInfo>

    // --- Collections, Progress & Sync ---
    @GET("/api/v1/users/collections")
    suspend fun getMyCollections(
        @Query("subjectType") subjectType: Int = 2,
        @Query("type") type: Int,
        @Query("limit") limit: Int = 30,
        @Query("offset") offset: Int = 0,
        @Query("keyword") keyword: String? = null,
        @Query("sort") sort: String? = null,
    ): FlowApiEnvelope<BgmUserCollectionPage>

    @PUT("/api/v1/users/collections/{subjectId}")
    suspend fun updateCollection(
        @Path("subjectId") subjectId: Int,
        @Body body: Map<String, @JvmSuppressWildcards JsonElement>,
    ): FlowApiEnvelope<CollectionUpdateResult>

    @DELETE("/api/v1/users/collections/{subjectId}")
    suspend fun cancelCollection(@Path("subjectId") subjectId: Int): FlowApiEnvelope<JsonElement>

    @PUT("/api/v1/users/episodes/{episodeId}/watch")
    suspend fun updateEpisodeWatched(
        @Path("episodeId") episodeId: Int,
        @Body body: Map<String, Boolean>,
    ): FlowApiEnvelope<JsonElement>

    @PUT("/api/v1/users/subjects/{subjectId}/episodes/watch")
    suspend fun markAllEpisodesWatched(@Path("subjectId") subjectId: Int): FlowApiEnvelope<JsonElement>

    @GET("/api/v1/users/play-history")
    suspend fun getPlayHistory(
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0,
    ): FlowApiEnvelope<List<PlayHistoryItem>>

    @PUT("/api/v1/users/play-history")
    suspend fun savePlayHistory(@Body body: Map<String, @JvmSuppressWildcards JsonElement>): FlowApiEnvelope<JsonElement>

    @DELETE("/api/v1/users/play-history/subjects/{subjectId}/progress")
    suspend fun clearSubjectPlayProgress(@Path("subjectId") subjectId: Int): FlowApiEnvelope<JsonElement>

    @GET("/api/v1/users/collections/sync")
    suspend fun getCollectionSyncStatus(): FlowApiEnvelope<com.animeflow.tv.core.model.BgmCollectionSyncStatusItem>

    @POST("/api/v1/users/collections/sync")
    suspend fun triggerCollectionSync(
        @Query("subjectType") subjectType: Int = 2,
        @Query("requestId") requestId: String,
    ): FlowApiEnvelope<com.animeflow.tv.core.model.BgmCollectionSyncStatusItem>

    @GET("/api/v1/users/collections/sync/{taskId}/conflicts")
    suspend fun getCollectionConflicts(
        @Path("taskId") taskId: Long,
        @Query("offset") offset: Int = 0,
        @Query("limit") limit: Int = 20,
    ): FlowApiEnvelope<List<CollectionConflictItem>>

    @POST("/api/v1/users/collections/sync/{taskId}/conflicts")
    suspend fun resolveCollectionConflicts(
        @Path("taskId") taskId: Long,
        @Body body: ConflictResolutionRequest,
    ): FlowApiEnvelope<com.animeflow.tv.core.model.BgmCollectionSyncStatusItem>

    // --- Presence ---
    @PUT("/api/v1/presence/{presenceId}")
    suspend fun sendPresenceHeartbeat(
        @Path("presenceId") presenceId: String,
        @Body body: Map<String, @JvmSuppressWildcards JsonElement>,
    ): FlowApiEnvelope<JsonElement>

    @DELETE("/api/v1/presence/{presenceId}")
    suspend fun sendPresenceOffline(@Path("presenceId") presenceId: String): FlowApiEnvelope<JsonElement>

    // --- Wallpapers & Releases ---
    @GET("/api/wallpapers")
    suspend fun getWallpapers(
        @Query("sort") sort: String = "heat",
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 24,
        @Query("keyword") keyword: String? = null,
    ): FlowApiEnvelope<WallpaperPage>

    @GET("/api/wallpapers/favorites")
    suspend fun getFavoriteWallpapers(
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 24,
    ): FlowApiEnvelope<WallpaperPage>

    @PUT("/api/wallpapers/favorites/{subjectId}")
    suspend fun favoriteWallpaper(@Path("subjectId") subjectId: Int): FlowApiEnvelope<JsonElement>

    @DELETE("/api/wallpapers/favorites/{subjectId}")
    suspend fun unfavoriteWallpaper(@Path("subjectId") subjectId: Int): FlowApiEnvelope<JsonElement>

    @GET("/api/v1/releases/latest")
    suspend fun getLatestRelease(): FlowApiEnvelope<GithubRelease>
}

interface TraceMoeService {
    @POST("/search")
    suspend fun searchByImageBytes(
        @Body imageBody: RequestBody,
        @Query("anilistInfo") anilistInfo: Int = 2,
    ): TraceMoeResponse

    @POST("/search")
    suspend fun searchByImageUrl(
        @Query("url") imageUrl: String,
        @Query("anilistInfo") anilistInfo: Int = 2,
    ): TraceMoeResponse
}

/**
 * Signed Server-Sent Events (SSE) stream client for real-time community presence and sync events.
 */
class FlowSseClient(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val baseUrl: String = NetworkEndpoints.ANIME_FLOW_BASE_URL,
) {
    fun observeOnlineCount(): Flow<OnlineCount> =
        observeSse("/api/v1/presence/online-count", OnlineCount.serializer())

    fun observeSubjectOnlineCount(subjectId: Int, presenceId: String? = null): Flow<OnlineCount> {
        val query = presenceId?.takeIf { it.isNotBlank() }?.let { "?presenceId=$it" }.orEmpty()
        return observeSse("/api/v1/presence/subjects/$subjectId/online-count$query", OnlineCount.serializer())
    }

    fun observeWatchingSubjects(): Flow<List<WatchingSubject>> =
        observeSse("/api/v1/presence/watching-subjects", ListSerializer(WatchingSubject.serializer()))

    fun <T> observeSse(
        pathAndQuery: String,
        deserializer: DeserializationStrategy<T>,
    ): Flow<T> = callbackFlow {
        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + pathAndQuery)
            .header("Accept", "text/event-stream, application/json")
            .build()

        val factory = EventSources.createFactory(okHttpClient)
        val eventSource = factory.newEventSource(
            request,
            object : EventSourceListener() {
                override fun onEvent(
                    eventSource: EventSource,
                    id: String?,
                    type: String?,
                    data: String,
                ) {
                    runCatching { json.decodeFromString(deserializer, data) }
                        .onSuccess { trySend(it) }
                }

                override fun onFailure(
                    eventSource: EventSource,
                    t: Throwable?,
                    response: Response?,
                ) {
                    close(t)
                }

                override fun onClosed(eventSource: EventSource) {
                    close()
                }
            },
        )
        awaitClose { eventSource.cancel() }
    }
}

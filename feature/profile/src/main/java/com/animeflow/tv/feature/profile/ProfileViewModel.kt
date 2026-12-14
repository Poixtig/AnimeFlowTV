package com.animeflow.tv.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.animeflow.tv.core.companion.CompanionEvent
import com.animeflow.tv.core.companion.CompanionEventBus
import com.animeflow.tv.core.database.AppSettingsStore
import com.animeflow.tv.core.database.LocalCollectionDao
import com.animeflow.tv.core.model.BangumiBindInfo
import com.animeflow.tv.core.model.BgmCollectionSyncStatus
import com.animeflow.tv.core.model.BgmCollectionSyncStatusItem
import com.animeflow.tv.core.model.CollectType
import com.animeflow.tv.core.model.CollectionConflictItem
import com.animeflow.tv.core.model.ConflictResolutionEntry
import com.animeflow.tv.core.model.ConflictResolutionRequest
import com.animeflow.tv.core.model.FlowUser
import com.animeflow.tv.core.network.AnimeFlowService
import com.animeflow.tv.core.network.NetworkEndpoints
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.URLEncoder
import java.util.UUID
import javax.inject.Inject

data class ProfileCollectionCard(
    val subjectId: Int,
    val title: String,
    val coverUrl: String?,
    val collectType: CollectType,
    val epStatus: Int = 0,
    val totalEpisodes: Int = 0,
    val rate: Int = 0,
)

data class OAuthQrState(
    val active: Boolean = false,
    val bindMode: Boolean = false,
    val sessionId: String = "",
    val authorizeUrl: String = "",
    val remainingSeconds: Int = 60,
    val statusText: String = "",
)

data class ProfileUiState(
    val isLoading: Boolean = true,
    val isLoggedIn: Boolean = false,
    val user: FlowUser? = null,
    val bangumiBind: BangumiBindInfo? = null,
    val selectedTab: CollectType = CollectType.Watching,
    val collections: List<ProfileCollectionCard> = emptyList(),
    val syncStatus: BgmCollectionSyncStatusItem? = null,
    val conflicts: List<CollectionConflictItem> = emptyList(),
    val conflictSelections: Map<Long, Int> = emptyMap(),
    val showConflictDialog: Boolean = false,
    val isSubmittingConflicts: Boolean = false,
    val oauthQr: OAuthQrState = OAuthQrState(),
    val message: String? = null,
)

/**
 * Pure helper to construct Bangumi OAuth authorize URL matching openAnimeFlow protocol.
 */
fun buildBangumiAuthorizeUrl(sessionId: String): String {
    val encodedRedirect = URLEncoder.encode(NetworkEndpoints.BGM_OAUTH_CALLBACK, "UTF-8")
    val encodedState = URLEncoder.encode(sessionId, "UTF-8")
    return "${NetworkEndpoints.BGM_TV_BASE_URL}/oauth/authorize" +
        "?response_type=code" +
        "&client_id=${NetworkEndpoints.BGM_CLIENT_ID}" +
        "&redirect_uri=$encodedRedirect" +
        "&state=$encodedState"
}

/**
 * Pure helper to build a [ConflictResolutionRequest] from conflict list and user selections.
 * Defaults any unselected conflict to remote (Bangumi) type, falling back to local type or Watching (3).
 */
fun buildConflictResolutionRequest(
    conflicts: List<CollectionConflictItem>,
    selections: Map<Long, Int>,
    requestId: String = UUID.randomUUID().toString(),
): ConflictResolutionRequest {
    val entries = conflicts.map { item ->
        val chosen = selections[item.conflictId]
            ?: item.remoteType
            ?: item.localType
            ?: CollectType.Watching.value
        ConflictResolutionEntry(
            conflictId = item.conflictId,
            conflictVersion = item.conflictVersion,
            selectedType = chosen,
        )
    }
    return ConflictResolutionRequest(requestId = requestId, items = entries)
}

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val api: AnimeFlowService,
    private val settingsStore: AppSettingsStore,
    private val localCollectionDao: LocalCollectionDao,
    private val companionEventBus: CompanionEventBus,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private var oauthPollingJob: Job? = null
    private var syncPollingJob: Job? = null

    init {
        refreshAll()
        observeCompanionAuthCode()
    }

    private fun observeCompanionAuthCode() {
        viewModelScope.launch {
            companionEventBus.events.collect { event ->
                if (event is CompanionEvent.BangumiAuthCodeReceived) {
                    val bindMode = _uiState.value.oauthQr.bindMode || _uiState.value.isLoggedIn
                    completeBangumiOAuthWithCode(code = event.code, bindMode = bindMode)
                }
            }
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, message = null) }
            val token = settingsStore.getToken()
            val hasToken = !token?.accessToken.isNullOrBlank()
            if (hasToken) {
                val user = runCatching { api.getCurrentUser().data }.getOrNull()
                val bind = runCatching { api.getBangumiBindInfo().data }.getOrNull()
                val sync = runCatching { api.getCollectionSyncStatus().data }.getOrNull()
                _uiState.update {
                    it.copy(
                        isLoggedIn = user != null,
                        user = user,
                        bangumiBind = bind,
                        syncStatus = sync,
                    )
                }
                val syncTaskId = sync?.taskId
                if (sync != null && sync.parsedStatus == BgmCollectionSyncStatus.WaitingConflict && syncTaskId != null) {
                    loadConflicts(syncTaskId)
                }
            } else {
                _uiState.update {
                    it.copy(
                        isLoggedIn = false,
                        user = null,
                        bangumiBind = null,
                        syncStatus = null,
                    )
                }
            }
            loadCollections(_uiState.value.selectedTab)
        }
    }

    fun selectTab(tab: CollectType) {
        if (tab == CollectType.None) return
        _uiState.update { it.copy(selectedTab = tab) }
        viewModelScope.launch {
            loadCollections(tab)
        }
    }

    private suspend fun loadCollections(tab: CollectType) {
        _uiState.update { it.copy(isLoading = true) }
        val remoteCards = if (_uiState.value.isLoggedIn) {
            runCatching {
                api.getMyCollections(subjectType = 2, type = tab.value, limit = 50, offset = 0)
                    .data?.data.orEmpty().map { entry ->
                        val subject = entry.subject
                        ProfileCollectionCard(
                            subjectId = entry.subjectId,
                            title = subject?.displayTitle?.takeIf { it.isNotBlank() } ?: "番剧 #${entry.subjectId}",
                            coverUrl = subject?.images?.bestPoster,
                            collectType = CollectType.fromValue(entry.type),
                            epStatus = entry.epStatus,
                            totalEpisodes = subject?.totalEpisodes?.takeIf { it > 0 } ?: (subject?.eps ?: 0),
                            rate = entry.rate,
                        )
                    }
            }.getOrNull()
        } else {
            null
        }

        val cards = if (!remoteCards.isNullOrEmpty()) {
            remoteCards
        } else {
            localCollectionDao.observeByType(tab.value).first().map { local ->
                ProfileCollectionCard(
                    subjectId = local.subjectId,
                    title = local.subjectName,
                    coverUrl = local.cover.ifBlank { null },
                    collectType = CollectType.fromValue(local.collectType),
                    rate = local.rate,
                )
            }
        }
        _uiState.update { it.copy(isLoading = false, collections = cards) }
    }

    fun startBangumiOAuth(bindMode: Boolean) {
        oauthPollingJob?.cancel()
        oauthPollingJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    oauthQr = OAuthQrState(
                        active = true,
                        bindMode = bindMode,
                        remainingSeconds = 60,
                        statusText = "正在向服务器申请 Bangumi OAuth 会话...",
                    ),
                )
            }
            val sessionResult = runCatching {
                api.createOAuthSession(platform = "ANDROID", bindMode = bindMode).data
            }.getOrNull()

            val sessionId = sessionResult?.get("sessionId")
                ?: sessionResult?.get("state")
                ?: UUID.randomUUID().toString()
            val authorizeUrl = buildBangumiAuthorizeUrl(sessionId)

            _uiState.update {
                it.copy(
                    oauthQr = OAuthQrState(
                        active = true,
                        bindMode = bindMode,
                        sessionId = sessionId,
                        authorizeUrl = authorizeUrl,
                        remainingSeconds = 60,
                        statusText = "请用手机扫描二维码并授权 Bangumi（每 2 秒自动检测）",
                    ),
                )
            }

            // Poll GET /api/oauth/bind-code?sessionId=<state> every 2s up to 60s
            var elapsed = 0
            while (elapsed < 60) {
                delay(2_000L)
                elapsed += 2
                val remaining = (60 - elapsed).coerceAtLeast(0)
                val code = runCatching {
                    api.pollOAuthBindCode(sessionId = sessionId).data
                }.getOrNull()?.takeIf { it.isNotBlank() }

                if (code != null) {
                    completeBangumiOAuthWithCode(code = code, bindMode = bindMode)
                    return@launch
                }
                _uiState.update {
                    it.copy(
                        oauthQr = it.oauthQr.copy(
                            remainingSeconds = remaining,
                            statusText = if (remaining > 0) {
                                "等待手机端完成 Bangumi 授权...（剩余 ${remaining}s）"
                            } else {
                                "授权会话已超时，请重新获取二维码"
                            },
                        ),
                    )
                }
            }
        }
    }

    private suspend fun completeBangumiOAuthWithCode(code: String, bindMode: Boolean) {
        oauthPollingJob?.cancel()
        _uiState.update {
            it.copy(oauthQr = it.oauthQr.copy(statusText = "已收到授权码，正在完成登录/绑定..."))
        }
        val success = if (bindMode && _uiState.value.isLoggedIn) {
            runCatching { api.bindBangumi(mapOf("code" to code)).code == 0 || api.bindBangumi(mapOf("code" to code)).data != null }
                .getOrDefault(false)
        } else {
            runCatching {
                val token = api.bangumiLogin(mapOf("code" to code)).data
                if (token != null && token.accessToken.isNotBlank()) {
                    settingsStore.saveToken(token)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
        }

        _uiState.update {
            it.copy(
                oauthQr = OAuthQrState(active = false),
                message = if (success) "Bangumi 账号授权成功" else "Bangumi 授权失败，请重试",
            )
        }
        if (success) {
            refreshAll()
        }
    }

    fun dismissOAuthQr() {
        oauthPollingJob?.cancel()
        _uiState.update { it.copy(oauthQr = OAuthQrState(active = false)) }
    }

    fun unbindBangumi() {
        viewModelScope.launch {
            runCatching { api.unbindBangumi() }
            refreshAll()
            _uiState.update { it.copy(message = "已解除 Bangumi 账号绑定") }
        }
    }

    fun logout() {
        viewModelScope.launch {
            runCatching { api.logout() }
            settingsStore.clearToken()
            refreshAll()
            _uiState.update { it.copy(message = "已退出当前账号") }
        }
    }

    fun triggerBidirectionalSync() {
        if (!_uiState.value.isLoggedIn) {
            _uiState.update { it.copy(message = "请先登录并绑定 Bangumi 后再发起双向同步") }
            return
        }
        syncPollingJob?.cancel()
        syncPollingJob = viewModelScope.launch {
            _uiState.update { it.copy(message = "正在发起 Bangumi 双向追番同步...") }
            val triggered = runCatching {
                api.triggerCollectionSync(
                    subjectType = 2,
                    requestId = UUID.randomUUID().toString(),
                ).data
            }.getOrNull()

            if (triggered == null) {
                _uiState.update { it.copy(message = "发起同步失败，请稍后重试") }
                return@launch
            }
            _uiState.update { it.copy(syncStatus = triggered) }

            var current: BgmCollectionSyncStatusItem = triggered
            repeat(20) {
                if (!current.parsedStatus.isRunning) return@repeat
                delay(2_000L)
                val polled = runCatching { api.getCollectionSyncStatus().data }.getOrNull() ?: return@repeat
                current = polled
                _uiState.update { it.copy(syncStatus = polled) }
            }

            val conflictTaskId = current.taskId
            if (current.parsedStatus == BgmCollectionSyncStatus.WaitingConflict && conflictTaskId != null) {
                loadConflicts(conflictTaskId)
            } else {
                loadCollections(_uiState.value.selectedTab)
                _uiState.update {
                    it.copy(message = "同步状态：${current.parsedStatus.label}")
                }
            }
        }
    }

    fun openConflictDialog() {
        val taskId = _uiState.value.syncStatus?.taskId ?: return
        viewModelScope.launch {
            loadConflicts(taskId)
        }
    }

    private suspend fun loadConflicts(taskId: Long) {
        val list = runCatching {
            api.getCollectionConflicts(taskId = taskId, offset = 0, limit = 50).data.orEmpty()
        }.getOrDefault(emptyList())

        val defaults = list.associate { item ->
            item.conflictId to (item.remoteType ?: item.localType ?: CollectType.Watching.value)
        }
        _uiState.update {
            it.copy(
                conflicts = list,
                conflictSelections = defaults,
                showConflictDialog = list.isNotEmpty(),
                message = if (list.isNotEmpty()) "发现 ${list.size} 条收藏冲突，请选择保留方案" else null,
            )
        }
    }

    fun selectConflictChoice(conflictId: Long, selectedType: Int) {
        _uiState.update { state ->
            state.copy(conflictSelections = state.conflictSelections + (conflictId to selectedType))
        }
    }

    fun submitConflictResolutions() {
        val taskId = _uiState.value.syncStatus?.taskId ?: return
        val conflicts = _uiState.value.conflicts
        if (conflicts.isEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingConflicts = true) }
            val request = buildConflictResolutionRequest(
                conflicts = conflicts,
                selections = _uiState.value.conflictSelections,
            )
            val result = runCatching {
                api.resolveCollectionConflicts(taskId = taskId, body = request).data
            }.getOrNull()

            _uiState.update {
                it.copy(
                    isSubmittingConflicts = false,
                    showConflictDialog = false,
                    conflicts = emptyList(),
                    syncStatus = result ?: it.syncStatus,
                    message = if (result != null) "冲突裁决已提交：${result.parsedStatus.label}" else "提交冲突裁决失败",
                )
            }
            loadCollections(_uiState.value.selectedTab)
        }
    }

    fun dismissConflictDialog() {
        _uiState.update { it.copy(showConflictDialog = false) }
    }

    override fun onCleared() {
        oauthPollingJob?.cancel()
        syncPollingJob?.cancel()
        super.onCleared()
    }
}

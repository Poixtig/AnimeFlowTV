package com.animeflow.tv.feature.community

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.animeflow.tv.core.database.AppSettingsStore
import com.animeflow.tv.core.model.WatchingSubject
import com.animeflow.tv.core.network.AnimeFlowService
import com.animeflow.tv.core.network.FlowSseClient
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import javax.inject.Inject

data class CommunityUiState(
    val onlineCount: Int = 0,
    val watchingSubjects: List<WatchingSubject> = emptyList(),
    val sseConnected: Boolean = false,
    val isLoading: Boolean = true,
    val statusMessage: String = "正在连接实时同看频道...",
)

@HiltViewModel
class CommunityViewModel @Inject constructor(
    private val api: AnimeFlowService,
    private val sseClient: FlowSseClient,
    private val settingsStore: AppSettingsStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CommunityUiState())
    val uiState: StateFlow<CommunityUiState> = _uiState.asStateFlow()

    private var onlineJob: Job? = null
    private var watchingJob: Job? = null

    private val presenceController = PresenceLeaveController(
        scope = viewModelScope,
        sendHeartbeat = {
            val presenceId = settingsStore.getOrCreatePresenceId()
            val visitorId = settingsStore.getOrCreateVisitorId()
            api.sendPresenceHeartbeat(
                presenceId = presenceId,
                body = mapOf(
                    "visitorId" to JsonPrimitive(visitorId),
                    "platform" to JsonPrimitive("ANDROID_TV"),
                ),
            )
        },
        sendOffline = {
            val presenceId = settingsStore.getOrCreatePresenceId()
            api.sendPresenceOffline(presenceId)
        },
    )

    fun onScreenEnter() {
        presenceController.onEnter()
        connectStreams()
    }

    fun onScreenLeave() {
        presenceController.onLeave()
        onlineJob?.cancel()
        watchingJob?.cancel()
    }

    fun reconnect() {
        onlineJob?.cancel()
        watchingJob?.cancel()
        connectStreams()
    }

    private fun connectStreams() {
        onlineJob = viewModelScope.launch {
            var retryDelay = 3_000L
            while (isActive) {
                var failed = false
                sseClient.observeOnlineCount()
                    .catch {
                        failed = true
                        _uiState.update {
                            it.copy(
                                sseConnected = false,
                                statusMessage = "实时连接波动，${retryDelay / 1000}s 后自动重连...",
                            )
                        }
                    }
                    .collect { payload ->
                        retryDelay = 3_000L
                        _uiState.update {
                            it.copy(
                                onlineCount = payload.effectiveCount,
                                sseConnected = true,
                                isLoading = false,
                                statusMessage = "实时 SSE 已连接",
                            )
                        }
                    }
                if (failed) {
                    delay(retryDelay)
                    retryDelay = (retryDelay * 2).coerceAtMost(15_000L)
                } else {
                    delay(3_000L)
                }
            }
        }

        watchingJob = viewModelScope.launch {
            var retryDelay = 3_000L
            while (isActive) {
                var failed = false
                sseClient.observeWatchingSubjects()
                    .catch { failed = true }
                    .collect { subjects ->
                        retryDelay = 3_000L
                        _uiState.update {
                            it.copy(
                                watchingSubjects = subjects.sortedByDescending { s -> s.watchingCount },
                                isLoading = false,
                                sseConnected = true,
                            )
                        }
                    }
                if (failed) {
                    delay(retryDelay)
                    retryDelay = (retryDelay * 2).coerceAtMost(15_000L)
                } else {
                    delay(3_000L)
                }
            }
        }
    }

    override fun onCleared() {
        onlineJob?.cancel()
        watchingJob?.cancel()
        presenceController.shutdown()
        super.onCleared()
    }
}

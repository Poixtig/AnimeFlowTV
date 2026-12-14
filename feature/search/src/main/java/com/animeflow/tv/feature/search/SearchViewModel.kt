package com.animeflow.tv.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.animeflow.tv.core.companion.CompanionEvent
import com.animeflow.tv.core.companion.CompanionEventBus
import com.animeflow.tv.core.companion.LanCompanionServer
import com.animeflow.tv.core.database.SearchHistoryDao
import com.animeflow.tv.core.database.SearchHistoryEntity
import com.animeflow.tv.core.model.BgmSubject
import com.animeflow.tv.core.model.TraceMoeResult
import com.animeflow.tv.core.network.AnimeFlowService
import com.animeflow.tv.core.network.TraceMoeService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject

enum class SearchTab(val label: String) {
    KEYWORD("番剧搜索"),
    TRACE_MOE("trace.moe 识番"),
}

data class SearchUiState(
    val activeTab: SearchTab = SearchTab.KEYWORD,
    val query: String = "",
    val isSearching: Boolean = false,
    val searchError: String? = null,
    val results: List<BgmSubject> = emptyList(),
    val history: List<SearchHistoryEntity> = emptyList(),
    val isTracing: Boolean = false,
    val traceError: String? = null,
    val traceResults: List<TraceMoeResult> = emptyList(),
    val companionHintUrl: String = "",
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val service: AnimeFlowService,
    private val traceMoeService: TraceMoeService,
    private val searchHistoryDao: SearchHistoryDao,
    private val companionEventBus: CompanionEventBus,
    private val companionServer: LanCompanionServer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    init {
        companionServer.start()
        _uiState.update { it.copy(companionHintUrl = companionServer.routeUrl("search")) }
        viewModelScope.launch {
            searchHistoryDao.observeRecent(limit = 16).collect { list ->
                _uiState.update { it.copy(history = list) }
            }
        }
        viewModelScope.launch {
            companionEventBus.events.collect { event ->
                when (event) {
                    is CompanionEvent.SearchKeywordReceived -> submitSearch(event.keyword)
                    is CompanionEvent.TraceImageReceived -> traceByImageBytes(event.bytes, event.mimeType)
                    else -> Unit
                }
            }
        }
    }

    fun selectTab(tab: SearchTab) {
        val route = if (tab == SearchTab.TRACE_MOE) "trace" else "search"
        _uiState.update {
            it.copy(
                activeTab = tab,
                companionHintUrl = companionServer.routeUrl(route),
            )
        }
    }

    fun appendKey(token: String) {
        _uiState.update { it.copy(query = it.query + token) }
    }

    fun backspace() {
        _uiState.update { state ->
            if (state.query.isEmpty()) state else state.copy(query = state.query.dropLast(1))
        }
    }

    fun clearQuery() {
        _uiState.update { it.copy(query = "", results = emptyList(), searchError = null) }
    }

    fun submitSearch(overrideQuery: String? = null) {
        val keyword = (overrideQuery ?: _uiState.value.query).trim()
        if (keyword.isEmpty()) return
        _uiState.update { it.copy(query = keyword, activeTab = SearchTab.KEYWORD, isSearching = true, searchError = null) }
        viewModelScope.launch {
            searchHistoryDao.upsert(SearchHistoryEntity(keyword = keyword))
            runCatching {
                service.searchSubjects(
                    body = mapOf(
                        "keyword" to JsonPrimitive(keyword),
                        "sort" to JsonPrimitive("match"),
                    ),
                    limit = 24,
                    offset = 0,
                )
            }.onSuccess { resp ->
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        results = resp.data?.data.orEmpty(),
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isSearching = false, searchError = err.message ?: "搜索失败")
                }
            }
        }
    }

    fun deleteHistoryItem(keyword: String) {
        viewModelScope.launch {
            searchHistoryDao.delete(keyword)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            searchHistoryDao.clearAll()
        }
    }

    fun traceByImageBytes(bytes: ByteArray, mimeType: String = "image/jpeg") {
        viewModelScope.launch {
            _uiState.update { it.copy(activeTab = SearchTab.TRACE_MOE, isTracing = true, traceError = null) }
            runCatching {
                val body = bytes.toRequestBody(mimeType.toMediaType())
                traceMoeService.searchByImageBytes(body, anilistInfo = 2)
            }.onSuccess { resp ->
                if (!resp.error.isNullOrBlank()) {
                    _uiState.update { it.copy(isTracing = false, traceError = resp.error) }
                } else {
                    _uiState.update {
                        it.copy(
                            isTracing = false,
                            traceResults = resp.result.sortedByDescending { r -> r.similarity },
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isTracing = false, traceError = err.message ?: "识番请求失败") }
            }
        }
    }

    fun traceByImageUrl(imageUrl: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(activeTab = SearchTab.TRACE_MOE, isTracing = true, traceError = null) }
            runCatching {
                traceMoeService.searchByImageUrl(imageUrl, anilistInfo = 2)
            }.onSuccess { resp ->
                _uiState.update {
                    it.copy(
                        isTracing = false,
                        traceResults = resp.result.sortedByDescending { r -> r.similarity },
                        traceError = resp.error?.takeIf { e -> e.isNotBlank() },
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isTracing = false, traceError = err.message ?: "识番请求失败") }
            }
        }
    }

    companion object {
        val KEYBOARD_KEYS: List<String> = listOf(
            "A", "B", "C", "D", "E", "F",
            "G", "H", "I", "J", "K", "L",
            "M", "N", "O", "P", "Q", "R",
            "S", "T", "U", "V", "W", "X",
            "Y", "Z", "0", "1", "2", "3",
            "4", "5", "6", "7", "8", "9",
        )
    }
}

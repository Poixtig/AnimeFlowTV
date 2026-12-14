package com.animeflow.tv.feature.ranking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.animeflow.tv.core.model.BgmSubject
import com.animeflow.tv.core.network.AnimeFlowService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class RankingSort(val apiValue: String, val label: String) {
    RANK("rank", "高分榜"),
    HEAT("heat", "人气榜"),
    MATCH("match", "综合榜"),
}

enum class RankingLayoutMode(val label: String) {
    GRID("海报网格"),
    CARDS("榜单卡片"),
}

data class RankingUiState(
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    val sort: RankingSort = RankingSort.RANK,
    val selectedYear: Int? = null,
    val selectedTag: String? = null,
    val layoutMode: RankingLayoutMode = RankingLayoutMode.GRID,
    val page: Int = 1,
    val hasMore: Boolean = true,
    val items: List<BgmSubject> = emptyList(),
)

@HiltViewModel
class RankingViewModel @Inject constructor(
    private val service: AnimeFlowService,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RankingUiState())
    val uiState: StateFlow<RankingUiState> = _uiState.asStateFlow()

    init {
        loadFirstPage()
    }

    fun selectSort(sort: RankingSort) {
        if (sort == _uiState.value.sort) return
        _uiState.update { it.copy(sort = sort) }
        loadFirstPage()
    }

    fun selectYear(year: Int?) {
        if (year == _uiState.value.selectedYear) return
        _uiState.update { it.copy(selectedYear = year) }
        loadFirstPage()
    }

    fun selectTag(tag: String?) {
        if (tag == _uiState.value.selectedTag) return
        _uiState.update { it.copy(selectedTag = tag) }
        loadFirstPage()
    }

    fun toggleLayoutMode() {
        _uiState.update { state ->
            val next = if (state.layoutMode == RankingLayoutMode.GRID) {
                RankingLayoutMode.CARDS
            } else {
                RankingLayoutMode.GRID
            }
            state.copy(layoutMode = next)
        }
    }

    fun loadFirstPage() {
        viewModelScope.launch {
            val s = _uiState.value
            _uiState.update { it.copy(isLoading = true, errorMessage = null, page = 1) }
            runCatching {
                service.getRankingSubjects(
                    sort = s.sort.apiValue,
                    page = 1,
                    year = s.selectedYear,
                    tags = s.selectedTag?.let(::listOf),
                )
            }.onSuccess { resp ->
                val list = resp.data?.data.orEmpty()
                val total = resp.data?.total ?: list.size
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        items = list,
                        page = 1,
                        hasMore = list.isNotEmpty() && list.size < total,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = err.message ?: "排行榜加载失败")
                }
            }
        }
    }

    fun prefetchIfNeeded(focusedIndex: Int) {
        val s = _uiState.value
        if (s.isLoading || s.isLoadingMore || !s.hasMore) return
        if (focusedIndex < (s.items.size - PREFETCH_THRESHOLD).coerceAtLeast(0)) return

        val nextPage = s.page + 1
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            runCatching {
                service.getRankingSubjects(
                    sort = s.sort.apiValue,
                    page = nextPage,
                    year = s.selectedYear,
                    tags = s.selectedTag?.let(::listOf),
                )
            }.onSuccess { resp ->
                val more = resp.data?.data.orEmpty()
                val total = resp.data?.total ?: Int.MAX_VALUE
                _uiState.update { state ->
                    val merged = (state.items + more).distinctBy { it.id }
                    state.copy(
                        isLoadingMore = false,
                        page = nextPage,
                        items = merged,
                        hasMore = more.isNotEmpty() && merged.size < total,
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(isLoadingMore = false) }
            }
        }
    }

    companion object {
        const val PREFETCH_THRESHOLD = 6
        val YEAR_FILTERS: List<Pair<Int?, String>> = listOf(
            null to "全部年份",
            2026 to "2026",
            2025 to "2025",
            2024 to "2024",
            2023 to "2023",
        )
        val TAG_FILTERS: List<Pair<String?, String>> = listOf(
            null to "全部标签",
            "原创" to "原创",
            "漫改" to "漫改",
            "轻改" to "轻改",
            "科幻" to "科幻",
            "奇幻" to "奇幻",
        )
    }
}

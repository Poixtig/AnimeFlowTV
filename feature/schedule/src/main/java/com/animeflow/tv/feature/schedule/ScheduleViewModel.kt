package com.animeflow.tv.feature.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.animeflow.tv.core.database.LocalCollectionDao
import com.animeflow.tv.core.database.LocalCollectionEntity
import com.animeflow.tv.core.model.BgmCalendarEntry
import com.animeflow.tv.core.model.BgmSubject
import com.animeflow.tv.core.model.CollectType
import com.animeflow.tv.core.network.AnimeFlowService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

enum class ScheduleSort(val label: String) {
    WATCHERS("热度优先"),
    SCORE("评分优先"),
    COLLECTED("追番优先"),
}

data class SeasonOption(
    val label: String,
    val year: Int?,
    val month: Int?,
)

data class ScheduleUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val selectedWeekday: Int = ScheduleViewModel.currentWeekdayIndex(),
    val selectedSeasonIndex: Int = 0,
    val selectedSort: ScheduleSort = ScheduleSort.WATCHERS,
    val seasons: List<SeasonOption> = ScheduleViewModel.defaultSeasonOptions(),
    val rawCalendar: Map<String, List<BgmCalendarEntry>> = emptyMap(),
    val collectedIds: Set<Int> = emptySet(),
    val displayedEntries: List<BgmCalendarEntry> = emptyList(),
)

@HiltViewModel
class ScheduleViewModel @Inject constructor(
    private val service: AnimeFlowService,
    private val localCollectionDao: LocalCollectionDao,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScheduleUiState())
    val uiState: StateFlow<ScheduleUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            localCollectionDao.observeByType(CollectType.Watching.value).collect { list ->
                val ids = list.map { it.subjectId }.toSet()
                _uiState.update { state ->
                    state.copy(collectedIds = ids).recomputeDisplayed()
                }
            }
        }
        loadCalendar()
    }

    fun selectWeekday(dayIndex: Int) {
        _uiState.update { it.copy(selectedWeekday = dayIndex.coerceIn(1, 7)).recomputeDisplayed() }
    }

    fun selectSeason(index: Int) {
        if (index == _uiState.value.selectedSeasonIndex) return
        _uiState.update { it.copy(selectedSeasonIndex = index) }
        loadCalendar()
    }

    fun selectSort(sort: ScheduleSort) {
        _uiState.update { it.copy(selectedSort = sort).recomputeDisplayed() }
    }

    fun toggleQuickCollect(subject: BgmSubject) {
        viewModelScope.launch {
            val existing = localCollectionDao.getBySubjectId(subject.id)
            if (existing != null && !existing.cancelledLocally) {
                localCollectionDao.markCancelled(subject.id)
            } else {
                localCollectionDao.upsert(
                    LocalCollectionEntity(
                        subjectId = subject.id,
                        subjectName = subject.displayTitle,
                        cover = subject.images?.bestPoster.orEmpty(),
                        collectType = CollectType.Watching.value,
                    ),
                )
            }
        }
    }

    fun loadCalendar() {
        val season = _uiState.value.seasons.getOrNull(_uiState.value.selectedSeasonIndex)
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                service.getCalendar(year = season?.year, month = season?.month)
            }.onSuccess { resp ->
                val map = resp.data.orEmpty()
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        rawCalendar = map,
                    ).recomputeDisplayed()
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoading = false, errorMessage = err.message ?: "时间表加载失败") }
            }
        }
    }

    private fun ScheduleUiState.recomputeDisplayed(): ScheduleUiState {
        val list = rawCalendar[selectedWeekday.toString()].orEmpty()
        val sorted = when (selectedSort) {
            ScheduleSort.WATCHERS -> list.sortedByDescending { it.watchers }
            ScheduleSort.SCORE -> list.sortedByDescending { it.subject.rating?.score ?: 0.0 }
            ScheduleSort.COLLECTED -> list.sortedWith(
                compareByDescending<BgmCalendarEntry> { collectedIds.contains(it.subject.id) }
                    .thenByDescending { it.watchers },
            )
        }
        return copy(displayedEntries = sorted)
    }

    companion object {
        val WEEKDAYS = listOf(
            1 to "周一",
            2 to "周二",
            3 to "周三",
            4 to "周四",
            5 to "周五",
            6 to "周六",
            7 to "周日",
        )

        fun currentWeekdayIndex(cal: Calendar = Calendar.getInstance()): Int =
            when (cal.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> 1
                Calendar.TUESDAY -> 2
                Calendar.WEDNESDAY -> 3
                Calendar.THURSDAY -> 4
                Calendar.FRIDAY -> 5
                Calendar.SATURDAY -> 6
                else -> 7
            }

        fun defaultSeasonOptions(): List<SeasonOption> = listOf(
            SeasonOption("本季新番", null, null),
            SeasonOption("2026年10月", 2026, 10),
            SeasonOption("2026年7月", 2026, 7),
            SeasonOption("2026年4月", 2026, 4),
            SeasonOption("2026年1月", 2026, 1),
        )
    }
}

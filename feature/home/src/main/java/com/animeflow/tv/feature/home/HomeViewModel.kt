package com.animeflow.tv.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.animeflow.tv.core.database.LocalCollectionDao
import com.animeflow.tv.core.database.LocalCollectionEntity
import com.animeflow.tv.core.database.PlayHistoryDao
import com.animeflow.tv.core.database.PlayHistoryEntity
import com.animeflow.tv.core.model.AppLogBuffer
import com.animeflow.tv.core.model.BgmCalendarEntry
import com.animeflow.tv.core.model.BgmHotEntry
import com.animeflow.tv.core.model.BgmSubject
import com.animeflow.tv.core.model.CollectType
import com.animeflow.tv.core.network.BangumiGateway
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

data class HomeUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val heroItems: List<BgmSubject> = emptyList(),
    val recentHistory: List<PlayHistoryEntity> = emptyList(),
    val todayCalendar: List<BgmCalendarEntry> = emptyList(),
    val hotAnime: List<BgmHotEntry> = emptyList(),
    val myWatching: List<LocalCollectionEntity> = emptyList(),
    val todayWeekdayLabel: String = HomeViewModel.currentWeekdayLabel(),
)

sealed interface HomeEffect {
    data class ShowMessage(val text: String) : HomeEffect
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val gateway: BangumiGateway,
    private val playHistoryDao: PlayHistoryDao,
    private val localCollectionDao: LocalCollectionDao,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<HomeEffect>()
    val effects: SharedFlow<HomeEffect> = _effects.asSharedFlow()

    init {
        observeLocalRows()
        refresh()
    }

    private fun observeLocalRows() {
        viewModelScope.launch {
            combine(
                playHistoryDao.observeRecent(limit = 16),
                localCollectionDao.observeByType(CollectType.Watching.value),
            ) { history, watching ->
                history to watching
            }.collect { (history, watching) ->
                _uiState.update { state ->
                    state.copy(
                        recentHistory = history,
                        myWatching = watching,
                    )
                }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            AppLogBuffer.log("HomeViewModel", "开始刷新首页数据")
            runCatching {
                coroutineScope {
                    val hotDeferred = async {
                        runCatching { gateway.getHotSubjects(limit = 20) }
                    }
                    val calendarDeferred = async {
                        runCatching { gateway.getCalendar() }
                    }
                    val hotRes = hotDeferred.await()
                    val calRes = calendarDeferred.await()
                    val hotList = hotRes.getOrNull()?.data.orEmpty()
                    val calendarMap = calRes.getOrNull().orEmpty()
                    val todayKey = currentBangumiWeekdayKey()
                    val todayEntries = calendarMap[todayKey]
                        ?: calendarMap.values.firstOrNull().orEmpty()
                    val firstErr = hotRes.exceptionOrNull() ?: calRes.exceptionOrNull()
                    Triple(hotList, todayEntries, firstErr)
                }
            }.onSuccess { (hotList, todayEntries, firstErr) ->
                val heroes = hotList.take(6).map { it.subject }
                val errMsg = if (hotList.isEmpty() && todayEntries.isEmpty()) {
                    val reason = firstErr?.let { "${it::class.java.simpleName}: ${it.message}" } ?: "未知网络错误"
                    AppLogBuffer.log("HomeViewModel", "首页加载无数据: $reason", firstErr)
                    "无法连接番剧服务 ($reason)"
                } else {
                    null
                }
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        heroItems = heroes,
                        hotAnime = hotList,
                        todayCalendar = todayEntries,
                        errorMessage = errMsg,
                    )
                }
            }.onFailure { err ->
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "加载首页失败",
                    )
                }
            }
        }
    }

    fun quickToggleWatching(subject: BgmSubject) {
        viewModelScope.launch {
            val existing = localCollectionDao.getBySubjectId(subject.id)
            if (existing != null && !existing.cancelledLocally && existing.collectType == CollectType.Watching.value) {
                localCollectionDao.markCancelled(subject.id)
                _effects.emit(HomeEffect.ShowMessage("已移出「在看」：${subject.displayTitle}"))
            } else {
                localCollectionDao.upsert(
                    LocalCollectionEntity(
                        subjectId = subject.id,
                        subjectName = subject.displayTitle,
                        cover = subject.images?.bestPoster.orEmpty(),
                        collectType = CollectType.Watching.value,
                        cancelledLocally = false,
                    ),
                )
                _effects.emit(HomeEffect.ShowMessage("已加入「在看」：${subject.displayTitle}"))
            }
        }
    }

    companion object {
        fun currentBangumiWeekdayKey(calendar: Calendar = Calendar.getInstance()): String {
            return when (calendar.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> "1"
                Calendar.TUESDAY -> "2"
                Calendar.WEDNESDAY -> "3"
                Calendar.THURSDAY -> "4"
                Calendar.FRIDAY -> "5"
                Calendar.SATURDAY -> "6"
                else -> "7"
            }
        }

        fun currentWeekdayLabel(calendar: Calendar = Calendar.getInstance()): String {
            return when (calendar.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> "周一"
                Calendar.TUESDAY -> "周二"
                Calendar.WEDNESDAY -> "周三"
                Calendar.THURSDAY -> "周四"
                Calendar.FRIDAY -> "周五"
                Calendar.SATURDAY -> "周六"
                else -> "周日"
            }
        }
    }
}

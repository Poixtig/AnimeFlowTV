package com.animeflow.tv.feature.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.animeflow.tv.core.database.DownloadTaskDao
import com.animeflow.tv.core.database.DownloadTaskEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

enum class DownloadFilter(val label: String) {
    All("全部任务"),
    Active("下载中"),
    Completed("已完成"),
}

data class DownloadsUiState(
    val filter: DownloadFilter = DownloadFilter.All,
    val tasks: List<DownloadTaskEntity> = emptyList(),
    val totalCount: Int = 0,
    val completedCount: Int = 0,
)

fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}

fun nextDownloadStatusOnToggle(currentStatus: String): String = when (currentStatus.uppercase()) {
    "DOWNLOADING", "QUEUED" -> "PAUSED"
    "PAUSED", "FAILED" -> "QUEUED"
    else -> currentStatus
}

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    private val downloadTaskDao: DownloadTaskDao,
) : ViewModel() {

    private val filterFlow = MutableStateFlow(DownloadFilter.All)

    val uiState: StateFlow<DownloadsUiState> = combine(
        downloadTaskDao.observeAll(),
        filterFlow,
    ) { allTasks, filter ->
        val filtered = when (filter) {
            DownloadFilter.All -> allTasks
            DownloadFilter.Active -> allTasks.filter { it.status.uppercase() != "COMPLETED" }
            DownloadFilter.Completed -> allTasks.filter { it.status.uppercase() == "COMPLETED" }
        }
        DownloadsUiState(
            filter = filter,
            tasks = filtered,
            totalCount = allTasks.size,
            completedCount = allTasks.count { it.status.uppercase() == "COMPLETED" },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DownloadsUiState(),
    )

    fun selectFilter(filter: DownloadFilter) {
        filterFlow.value = filter
    }

    fun togglePauseResume(task: DownloadTaskEntity) {
        val next = nextDownloadStatusOnToggle(task.status)
        if (next == task.status) return
        viewModelScope.launch {
            downloadTaskDao.upsert(
                task.copy(
                    status = next,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            downloadTaskDao.deleteById(taskId)
        }
    }

    fun clearCompleted() {
        viewModelScope.launch {
            uiState.value.tasks
                .filter { it.status.uppercase() == "COMPLETED" }
                .forEach { downloadTaskDao.deleteById(it.taskId) }
        }
    }
}

package com.animeflow.tv.feature.downloads

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.animeflow.tv.core.database.DownloadTaskEntity
import com.animeflow.tv.core.ui.components.TvActionChip
import com.animeflow.tv.core.ui.theme.TvColors
import com.animeflow.tv.core.ui.theme.TvOverscanContainer

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DownloadsScreen(
    onPlayEpisode: (subjectId: Int, episodeId: Int, episodeSort: Int) -> Unit,
    onOpenDetail: (Int) -> Unit,
    onBack: () -> Unit,
    viewModel: DownloadsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    BackHandler(onBack = onBack)

    TvOverscanContainer {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "离线缓存管理",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TvColors.TextPrimary,
                    )
                    Text(
                        text = "共 ${state.totalCount} 项任务 · 已完成 ${state.completedCount} 项",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TvColors.TextSecondary,
                    )
                }

                Row(
                    modifier = Modifier
                        .focusRestorer()
                        .focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (state.completedCount > 0) {
                        TvActionChip(
                            label = "清理已完成",
                            onClick = { viewModel.clearCompleted() },
                        )
                    }
                    TvActionChip(
                        label = "返回",
                        selected = true,
                        onClick = onBack,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            LazyRow(
                modifier = Modifier
                    .focusRestorer()
                    .focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(DownloadFilter.entries, key = { it.name }) { filter ->
                    TvActionChip(
                        label = filter.label,
                        selected = state.filter == filter,
                        onClick = { viewModel.selectFilter(filter) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (state.tasks.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "当前暂无离线缓存任务，可在番剧详情页选择剧集加入缓存",
                        style = MaterialTheme.typography.titleLarge,
                        color = TvColors.TextMuted,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .focusRestorer()
                        .focusGroup(),
                ) {
                    items(state.tasks, key = { it.taskId }) { task ->
                        DownloadTaskRow(
                            task = task,
                            onPlay = { onPlayEpisode(task.subjectId, task.episodeId, task.episodeSort) },
                            onOpenDetail = { onOpenDetail(task.subjectId) },
                            onTogglePauseResume = { viewModel.togglePauseResume(task) },
                            onDelete = { viewModel.deleteTask(task.taskId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadTaskRow(
    task: DownloadTaskEntity,
    onPlay: () -> Unit,
    onOpenDetail: () -> Unit,
    onTogglePauseResume: () -> Unit,
    onDelete: () -> Unit,
) {
    val upperStatus = task.status.uppercase()
    val statusLabel = when (upperStatus) {
        "COMPLETED" -> "已完成"
        "DOWNLOADING" -> "下载中 ${task.progressPercent}%"
        "PAUSED" -> "已暂停 ${task.progressPercent}%"
        "FAILED" -> "下载失败"
        else -> "排队中"
    }
    val statusColor = when (upperStatus) {
        "COMPLETED" -> TvColors.Primary
        "PAUSED", "FAILED" -> TvColors.AmberGold
        else -> TvColors.TextSecondary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TvColors.Surface)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (task.cover.isNotBlank()) {
            AsyncImage(
                model = task.cover,
                contentDescription = task.subjectName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(64.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(8.dp)),
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "${task.subjectName} · 第 ${task.episodeSort} 话",
                style = MaterialTheme.typography.titleMedium,
                color = TvColors.TextPrimary,
            )
            Text(
                text = "$statusLabel · ${formatByteSize(task.downloadedBytes)} / ${formatByteSize(task.totalBytes)}",
                style = MaterialTheme.typography.labelLarge,
                color = statusColor,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(TvColors.SurfaceElevated),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((task.progressPercent / 100f).coerceIn(0f, 1f))
                        .height(6.dp)
                        .background(if (upperStatus == "PAUSED" || upperStatus == "FAILED") TvColors.AmberGold else TvColors.Primary),
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (upperStatus == "COMPLETED") {
                TvActionChip(label = "离线播放", selected = true, onClick = onPlay)
            } else {
                TvActionChip(
                    label = if (upperStatus == "PAUSED" || upperStatus == "FAILED") "继续" else "暂停",
                    onClick = onTogglePauseResume,
                )
            }
            TvActionChip(label = "详情", onClick = onOpenDetail)
            TvActionChip(label = "删除", onClick = onDelete)
        }
    }
}

package com.animeflow.tv.feature.community

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.animeflow.tv.core.ui.components.TvActionChip
import com.animeflow.tv.core.ui.components.TvPosterCard
import com.animeflow.tv.core.ui.components.TvSkeletonCard
import com.animeflow.tv.core.ui.theme.TvColors
import com.animeflow.tv.core.ui.theme.TvOverscanContainer

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CommunityScreen(
    onOpenDetail: (Int) -> Unit,
    viewModel: CommunityViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        viewModel.onScreenEnter()
        onDispose { viewModel.onScreenLeave() }
    }

    TvOverscanContainer {
        Column(modifier = Modifier.fillMaxSize()) {
            // Live presence header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(TvColors.Surface)
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(if (state.sseConnected) TvColors.Success else TvColors.AmberGold),
                        )
                        Text(
                            text = "社区实时同看",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TvColors.TextPrimary,
                        )
                        Text(
                            text = "${state.onlineCount} 人在线",
                            style = MaterialTheme.typography.titleMedium,
                            color = TvColors.AmberGold,
                        )
                    }
                    Text(
                        text = "${state.statusMessage} · 离开页面 10 秒后自动退订在线状态",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TvColors.TextSecondary,
                    )
                }

                TvActionChip(
                    label = "重新连接",
                    onClick = { viewModel.reconnect() },
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (state.isLoading && state.watchingSubjects.isEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(5) { TvSkeletonCard() }
                }
            } else if (state.watchingSubjects.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "当前暂无热门同看番剧，稍后会自动推送更新",
                        style = MaterialTheme.typography.titleLarge,
                        color = TvColors.TextMuted,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .focusRestorer()
                        .focusGroup(),
                ) {
                    items(state.watchingSubjects, key = { it.subjectId }) { subject ->
                        TvPosterCard(
                            title = subject.displayTitle,
                            imageUrl = subject.cover,
                            ratingText = "${subject.watchingCount} 人在看",
                            badgeText = "实时热播",
                            onClick = { onOpenDetail(subject.subjectId) },
                        )
                    }
                }
            }
        }
    }
}

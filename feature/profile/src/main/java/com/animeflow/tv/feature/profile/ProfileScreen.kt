package com.animeflow.tv.feature.profile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.animeflow.tv.core.companion.QrCodeGenerator
import com.animeflow.tv.core.model.BgmCollectionSyncStatus
import com.animeflow.tv.core.model.CollectType
import com.animeflow.tv.core.ui.components.TvActionChip
import com.animeflow.tv.core.ui.components.TvPosterCard
import com.animeflow.tv.core.ui.components.TvSkeletonCard
import com.animeflow.tv.core.ui.theme.TvColors
import com.animeflow.tv.core.ui.theme.TvOverscanContainer

private val PROFILE_TABS = listOf(
    CollectType.Watching,
    CollectType.PlanToWatch,
    CollectType.Watched,
    CollectType.OnHold,
    CollectType.Abandoned,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ProfileScreen(
    onOpenDetail: (Int) -> Unit,
    onOpenDownloads: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    if (state.oauthQr.active) {
        BackHandler { viewModel.dismissOAuthQr() }
    } else if (state.showConflictDialog) {
        BackHandler { viewModel.dismissConflictDialog() }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        TvOverscanContainer {
            Column(modifier = Modifier.fillMaxSize()) {
                // Account & Sync Header Card
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(TvColors.Surface)
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.user?.nickname?.takeIf { it.isNotBlank() }
                                ?: if (state.isLoggedIn) "AnimeFlow 会员" else "我的追番（本地模式）",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TvColors.TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val bindSummary = when {
                            state.bangumiBind?.bound == true ->
                                "Bangumi 已绑定：${state.bangumiBind?.nickname ?: state.bangumiBind?.username ?: "已连接"}"
                            state.isLoggedIn -> "尚未绑定 Bangumi 账号"
                            else -> "扫码登录 Bangumi 开启跨端云同步与双向进度对齐"
                        }
                        Text(
                            text = bindSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TvColors.TextSecondary,
                        )
                        state.syncStatus?.let { sync ->
                            val isConflict = sync.parsedStatus == BgmCollectionSyncStatus.WaitingConflict ||
                                sync.pendingConflictCount > 0
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "同步状态：${sync.parsedStatus.label}" +
                                    if (sync.pendingConflictCount > 0) "（${sync.pendingConflictCount} 条冲突待裁决）" else "",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isConflict) TvColors.AmberGold else TvColors.Primary,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .focusRestorer()
                            .focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (!state.isLoggedIn) {
                            TvActionChip(
                                label = "Bangumi 扫码登录",
                                selected = true,
                                onClick = { viewModel.startBangumiOAuth(bindMode = false) },
                            )
                        } else {
                            if (state.bangumiBind?.bound != true) {
                                TvActionChip(
                                    label = "扫码绑定 Bangumi",
                                    selected = true,
                                    onClick = { viewModel.startBangumiOAuth(bindMode = true) },
                                )
                            } else {
                                TvActionChip(
                                    label = "双向同步",
                                    selected = true,
                                    onClick = { viewModel.triggerBidirectionalSync() },
                                )
                            }
                            if ((state.syncStatus?.pendingConflictCount ?: 0) > 0 ||
                                state.syncStatus?.parsedStatus == BgmCollectionSyncStatus.WaitingConflict
                            ) {
                                TvActionChip(
                                    label = "处理冲突",
                                    onClick = { viewModel.openConflictDialog() },
                                )
                            }
                            TvActionChip(
                                label = "退出登录",
                                onClick = { viewModel.logout() },
                            )
                        }
                        TvActionChip(
                            label = "离线缓存",
                            onClick = onOpenDownloads,
                        )
                    }
                }

                state.message?.let { msg ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelLarge,
                        color = TvColors.AmberGold,
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Collection status tabs
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRestorer()
                        .focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(PROFILE_TABS, key = { it.value }) { tab ->
                        TvActionChip(
                            label = tab.label,
                            selected = state.selectedTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Collections poster grid
                if (state.isLoading) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(6) { TvSkeletonCard() }
                    }
                } else if (state.collections.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "「${state.selectedTab.label}」分类暂无番剧记录",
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
                        items(state.collections, key = { it.subjectId }) { item ->
                            val epBadge = if (item.totalEpisodes > 0) {
                                "看到 ${item.epStatus}/${item.totalEpisodes} 话"
                            } else if (item.epStatus > 0) {
                                "看到第 ${item.epStatus} 话"
                            } else {
                                item.collectType.label
                            }
                            TvPosterCard(
                                title = item.title,
                                imageUrl = item.coverUrl,
                                ratingText = item.rate.takeIf { it > 0 }?.let { "★ $it" },
                                badgeText = epBadge,
                                onClick = { onOpenDetail(item.subjectId) },
                            )
                        }
                    }
                }
            }
        }

        // Bangumi OAuth QR Modal
        if (state.oauthQr.active) {
            val qrModalFocusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { qrModalFocusRequester.requestFocus() } }
            val qrBitmap = remember(state.oauthQr.authorizeUrl) {
                state.oauthQr.authorizeUrl.takeIf { it.isNotBlank() }?.let {
                    QrCodeGenerator.generateImageBitmap(it, sizePx = 320)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TvColors.ScrimDark),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(TvColors.Surface)
                        .padding(32.dp),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap,
                            contentDescription = "Bangumi OAuth 登录二维码",
                            modifier = Modifier
                                .size(230.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    }
                    Column(
                        modifier = Modifier.width(380.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = if (state.oauthQr.bindMode) "扫码绑定 Bangumi" else "Bangumi 扫码登录",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TvColors.TextPrimary,
                        )
                        Text(
                            text = state.oauthQr.statusText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TvColors.AmberGold,
                        )
                        Text(
                            text = "使用手机浏览器扫描左侧二维码，完成 Bangumi 授权后电视端将自动登录并同步追番进度。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TvColors.TextSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TvActionChip(
                                label = "刷新二维码",
                                onClick = { viewModel.startBangumiOAuth(state.oauthQr.bindMode) },
                            )
                            TvActionChip(
                                label = "取消",
                                selected = true,
                                modifier = Modifier.focusRequester(qrModalFocusRequester),
                                onClick = { viewModel.dismissOAuthQr() },
                            )
                        }
                    }
                }
            }
        }

        // Bidirectional Sync Conflict Resolution Modal
        if (state.showConflictDialog) {
            val conflictModalFocusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { conflictModalFocusRequester.requestFocus() } }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TvColors.ScrimDark),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.78f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(TvColors.Surface)
                        .padding(28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "双向同步冲突裁决（${state.conflicts.size} 项）",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TvColors.AmberGold,
                    )
                    Text(
                        text = "检测到本地收藏状态与 Bangumi 云端不一致，请逐项选择保留方案后提交：",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TvColors.TextSecondary,
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .focusRestorer()
                            .focusGroup(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(state.conflicts, key = { it.conflictId }) { item ->
                            val localType = CollectType.fromValue(item.localType ?: 0)
                            val remoteType = CollectType.fromValue(item.remoteType ?: 0)
                            val selected = state.conflictSelections[item.conflictId] ?: remoteType.value
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(TvColors.SurfaceElevated)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.subjectName ?: "番剧 #${item.subjectId}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TvColors.TextPrimary,
                                    )
                                    Text(
                                        text = "本地：${localType.label}  |  Bangumi：${remoteType.label}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TvColors.TextMuted,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TvActionChip(
                                        label = "保留本地 (${localType.label})",
                                        selected = selected == localType.value,
                                        onClick = { viewModel.selectConflictChoice(item.conflictId, localType.value) },
                                    )
                                    TvActionChip(
                                        label = "采用 Bangumi (${remoteType.label})",
                                        selected = selected == remoteType.value,
                                        onClick = { viewModel.selectConflictChoice(item.conflictId, remoteType.value) },
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TvActionChip(
                            label = "稍后处理",
                            onClick = { viewModel.dismissConflictDialog() },
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        TvActionChip(
                            label = if (state.isSubmittingConflicts) "提交中..." else "确认提交裁决",
                            selected = true,
                            modifier = Modifier.focusRequester(conflictModalFocusRequester),
                            onClick = {
                                if (!state.isSubmittingConflicts) {
                                    viewModel.submitConflictResolutions()
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

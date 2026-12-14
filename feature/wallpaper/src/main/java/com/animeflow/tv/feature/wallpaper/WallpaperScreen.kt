package com.animeflow.tv.feature.wallpaper

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.animeflow.tv.core.model.WallpaperItem
import com.animeflow.tv.core.ui.components.TvActionChip
import com.animeflow.tv.core.ui.focus.onTvLongPressOk
import com.animeflow.tv.core.ui.theme.TvColors
import com.animeflow.tv.core.ui.theme.TvOverscanContainer
import kotlinx.coroutines.delay

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun WallpaperScreen(
    onOpenDetail: (Int) -> Unit,
    viewModel: WallpaperViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val screensaverIdx = state.screensaverIndex
    if (screensaverIdx != null && screensaverIdx in state.items.indices) {
        val current = state.items[screensaverIdx]
        BackHandler { viewModel.exitScreensaver() }
        LaunchedEffect(screensaverIdx) {
            delay(10_000L)
            viewModel.stepScreensaver(+1)
        }
        TvScreensaverOverlay(
            item = current,
            index = screensaverIdx,
            total = state.items.size,
            onPrev = { viewModel.stepScreensaver(-1) },
            onNext = { viewModel.stepScreensaver(+1) },
            onToggleFavorite = { viewModel.toggleFavorite(current) },
            onOpenDetail = {
                viewModel.exitScreensaver()
                onOpenDetail(current.subjectId)
            },
            onExit = { viewModel.exitScreensaver() },
        )
        return
    }

    TvOverscanContainer {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "高清番剧壁纸库",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TvColors.TextPrimary,
                    )
                    Text(
                        text = "确认键全屏屏保预览 · 长按确认键收藏/取消收藏",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TvColors.TextSecondary,
                    )
                }

                LazyRow(
                    modifier = Modifier
                        .focusRestorer()
                        .focusGroup(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(WallpaperTab.entries, key = { it.name }) { tab ->
                        TvActionChip(
                            label = tab.label,
                            selected = state.selectedTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                        )
                    }
                    if (state.items.isNotEmpty()) {
                        item {
                            TvActionChip(
                                label = "启动客厅屏保",
                                onClick = { viewModel.openScreensaver(0) },
                            )
                        }
                    }
                }
            }

            state.statusMessage?.let { msg ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelLarge,
                    color = TvColors.AmberGold,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (state.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "正在加载高清壁纸...",
                        style = MaterialTheme.typography.titleLarge,
                        color = TvColors.TextSecondary,
                    )
                }
            } else if (state.items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "暂无壁纸内容",
                        style = MaterialTheme.typography.titleLarge,
                        color = TvColors.TextMuted,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .focusRestorer()
                        .focusGroup(),
                ) {
                    itemsIndexed(
                        items = state.items,
                        key = { idx, it -> "${it.subjectId}_${it.imageUrl}_$idx" },
                    ) { index, item ->
                        if (index >= state.items.lastIndex - 5 && state.hasMore) {
                            LaunchedEffect(index) { viewModel.loadNextPage() }
                        }
                        WallpaperCard(
                            item = item,
                            onClick = { viewModel.openScreensaver(index) },
                            onLongClick = { viewModel.toggleFavorite(item) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WallpaperCard(
    item: WallpaperItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val displayTitle = item.nameCn?.takeIf { it.isNotBlank() } ?: item.name
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = TvColors.SurfaceElevated,
            focusedContainerColor = TvColors.SurfaceVariant,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(1.dp, TvColors.BorderSubtle),
                shape = RoundedCornerShape(14.dp),
            ),
            focusedBorder = Border(
                border = BorderStroke(2.5.dp, TvColors.FocusBorder),
                shape = RoundedCornerShape(14.dp),
            ),
        ),
        glow = ClickableSurfaceDefaults.glow(
            focusedGlow = Glow(elevationColor = TvColors.FocusGlow, elevation = 14.dp),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .onTvLongPressOk(onShortClick = onClick, onLongClick = onLongClick),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = item.imageUrl.ifBlank { item.cover },
                contentDescription = displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, TvColors.ScrimDark)),
                    ),
            )
            if (item.favorited) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(TvColors.AmberGoldContainer)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "★ 已收藏",
                        style = MaterialTheme.typography.labelMedium,
                        color = TvColors.AmberGold,
                    )
                }
            }
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleMedium,
                color = TvColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun TvScreensaverOverlay(
    item: WallpaperItem,
    index: Int,
    total: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenDetail: () -> Unit,
    onExit: () -> Unit,
) {
    val displayTitle = item.nameCn?.takeIf { it.isNotBlank() } ?: item.name
    val overlayFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { overlayFocusRequester.requestFocus() }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { event ->
                if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (event.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            onPrev()
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            onNext()
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            },
    ) {
        AsyncImage(
            model = item.imageUrl.ifBlank { item.cover },
            contentDescription = displayTitle,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, TvColors.ScrimDark))),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 48.dp, vertical = 27.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TvColors.TextPrimary,
                )
                Text(
                    text = "客厅屏保轮播 (${index + 1}/$total) · 左右键切图 · 返回键退出",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TvColors.TextSecondary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvActionChip(
                    label = if (item.favorited) "★ 已收藏" else "☆ 收藏壁纸",
                    modifier = Modifier.focusRequester(overlayFocusRequester),
                    selected = item.favorited,
                    onClick = onToggleFavorite,
                )
                if (item.subjectId > 0) {
                    TvActionChip(
                        label = "查看番剧详情",
                        onClick = onOpenDetail,
                    )
                }
                TvActionChip(
                    label = "退出屏保",
                    onClick = onExit,
                )
            }
        }
    }
}

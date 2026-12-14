package com.animeflow.tv.feature.search

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.animeflow.tv.core.model.TraceMoeResult
import com.animeflow.tv.core.ui.components.TvActionChip
import com.animeflow.tv.core.ui.components.TvPosterCard
import com.animeflow.tv.core.ui.components.TvSkeletonCard
import com.animeflow.tv.core.ui.focus.ProvideTvGoldenZonePivot
import com.animeflow.tv.core.ui.focus.onTvLongPressOk
import com.animeflow.tv.core.ui.theme.TvColors
import com.animeflow.tv.core.ui.theme.TvOverscanContainer
import java.util.Locale

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SearchScreen(
    onOpenDetail: (Int) -> Unit,
    onOpenCompanionQr: () -> Unit = {},
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()?.let { bytes ->
                viewModel.traceByImageBytes(bytes)
            }
        }
    }

    TvOverscanContainer(
        modifier = Modifier
            .fillMaxSize()
            .background(TvColors.Background),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header row: tabs + persistent companion scan-to-input card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRestorer()
                    .focusGroup(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SearchTab.entries.forEach { tab ->
                        TvActionChip(
                            label = tab.label,
                            selected = state.activeTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                        )
                    }
                }
                TvActionChip(
                    label = "手机扫码输入 / 传图",
                    selected = false,
                    onClick = onOpenCompanionQr,
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            if (state.activeTab == SearchTab.KEYWORD) {
                KeywordSearchPane(
                    state = state,
                    onKeyPress = viewModel::appendKey,
                    onBackspace = viewModel::backspace,
                    onClear = viewModel::clearQuery,
                    onSubmit = { viewModel.submitSearch() },
                    onPickHistory = { viewModel.submitSearch(it) },
                    onDeleteHistory = viewModel::deleteHistoryItem,
                    onOpenDetail = onOpenDetail,
                )
            } else {
                TraceMoePane(
                    state = state,
                    onPickLocalImage = { imagePickerLauncher.launch("image/*") },
                    onOpenCompanionQr = onOpenCompanionQr,
                    onSearchMatchedTitle = { title -> viewModel.submitSearch(title) },
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun KeywordSearchPane(
    state: SearchUiState,
    onKeyPress: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit,
    onPickHistory: (String) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onOpenDetail: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // Left pane: query display + TV D-pad keyboard + search history
        Column(
            modifier = Modifier
                .width(340.dp)
                .fillMaxHeight()
                .focusRestorer()
                .focusGroup(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(TvColors.SurfaceElevated)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Text(
                    text = state.query.ifEmpty { "遥控器输入关键词或手机扫码推送..." },
                    style = MaterialTheme.typography.titleMedium,
                    color = if (state.query.isEmpty()) TvColors.TextMuted else TvColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvActionChip(label = "搜索", selected = true, onClick = onSubmit)
                TvActionChip(label = "退格", onClick = onBackspace)
                TvActionChip(label = "空格", onClick = { onKeyPress(" ") })
                TvActionChip(label = "清空", onClick = onClear)
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .height(260.dp)
                    .focusRestorer(),
            ) {
                items(SearchViewModel.KEYBOARD_KEYS, key = { it }) { key ->
                    Surface(
                        onClick = { onKeyPress(key) },
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = TvColors.Surface,
                            focusedContainerColor = TvColors.Primary,
                            contentColor = TvColors.TextPrimary,
                            focusedContentColor = TvColors.OnPrimary,
                        ),
                        border = ClickableSurfaceDefaults.border(
                            focusedBorder = Border(border = BorderStroke(2.dp, TvColors.TextPrimary), shape = RoundedCornerShape(8.dp)),
                        ),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(38.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(text = key, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            if (state.history.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "搜索历史（长按 OK 删除单条）",
                    style = MaterialTheme.typography.labelMedium,
                    color = TvColors.TextMuted,
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.focusRestorer(),
                ) {
                    items(state.history, key = { it.keyword }) { entry ->
                        TvActionChip(
                            label = entry.keyword,
                            modifier = Modifier.onTvLongPressOk(
                                onShortClick = { onPickHistory(entry.keyword) },
                                onLongClick = { onDeleteHistory(entry.keyword) },
                            ),
                            onClick = { onPickHistory(entry.keyword) },
                        )
                    }
                }
            }
        }

        // Right pane: search results grid
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = when {
                    state.isSearching -> "正在搜索「${state.query}」..."
                    state.results.isNotEmpty() -> "搜索结果（${state.results.size}）"
                    else -> "输入番剧名称或扫码推送搜索词"
                },
                style = MaterialTheme.typography.titleLarge,
                color = TvColors.TextPrimary,
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (state.isSearching) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    items(8) { TvSkeletonCard(cardWidth = 148.dp) }
                }
            } else if (state.searchError != null) {
                Text(
                    text = state.searchError,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TvColors.AmberGold,
                )
            } else {
                ProvideTvGoldenZonePivot {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .focusRestorer(),
                    ) {
                        items(state.results, key = { it.id }) { subject ->
                            TvPosterCard(
                                title = subject.displayTitle,
                                subtitle = subject.date,
                                imageUrl = subject.images?.bestPoster,
                                ratingText = subject.rating?.score?.takeIf { it > 0.0 }?.let {
                                    String.format(Locale.US, "%.1f", it)
                                },
                                cardWidth = 148.dp,
                                onClick = { onOpenDetail(subject.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TraceMoePane(
    state: SearchUiState,
    onPickLocalImage: () -> Unit,
    onOpenCompanionQr: () -> Unit,
    onSearchMatchedTitle: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Column(
            modifier = Modifier
                .width(340.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(TvColors.Surface)
                .padding(20.dp)
                .focusRestorer()
                .focusGroup(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "trace.moe 截图识番",
                style = MaterialTheme.typography.headlineMedium,
                color = TvColors.TextPrimary,
            )
            Text(
                text = "手机扫码打开局域网协同页上传番剧截图，或直接读取电视本地/U盘图片，大屏自动展示相似度与精确时间点。",
                style = MaterialTheme.typography.bodyLarge,
                color = TvColors.TextSecondary,
            )
            TvActionChip(
                label = "打开手机扫码传图",
                selected = true,
                onClick = onOpenCompanionQr,
            )
            TvActionChip(
                label = "选择电视本地 / U盘图片",
                selected = false,
                onClick = onPickLocalImage,
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = when {
                    state.isTracing -> "正在通过 trace.moe 识别画面..."
                    state.traceResults.isNotEmpty() -> "识别结果（点击直达番剧搜索）"
                    else -> "等待上传截图"
                },
                style = MaterialTheme.typography.titleLarge,
                color = TvColors.TextPrimary,
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (state.traceError != null) {
                Text(
                    text = state.traceError,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TvColors.AmberGold,
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .focusRestorer(),
                ) {
                    items(state.traceResults) { match ->
                        TraceMoeResultCard(
                            item = match,
                            onClick = {
                                val title = match.anilist?.title?.bestTitle ?: match.filename.orEmpty()
                                if (title.isNotBlank()) onSearchMatchedTitle(title)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TraceMoeResultCard(
    item: TraceMoeResult,
    onClick: () -> Unit,
) {
    val similarityPct = (item.similarity * 100.0).coerceIn(0.0, 100.0)
    val timestamp = item.from?.toInt()?.let { sec ->
        String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60)
    } ?: "--:--"

    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = TvColors.Surface,
            focusedContainerColor = TvColors.SurfaceVariant,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(border = BorderStroke(1.dp, TvColors.BorderSubtle), shape = RoundedCornerShape(14.dp)),
            focusedBorder = Border(border = BorderStroke(2.5.dp, TvColors.FocusBorder), shape = RoundedCornerShape(14.dp)),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AsyncImage(
                model = item.image,
                contentDescription = item.anilist?.title?.bestTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(144.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(TvColors.SurfaceElevated),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.anilist?.title?.bestTitle ?: item.filename.orEmpty(),
                    style = MaterialTheme.typography.titleLarge,
                    color = TvColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "第 ${item.episode?.toString()?.trim('"') ?: "?"} 话 · 时间点 $timestamp",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TvColors.TextSecondary,
                )
            }
            Text(
                text = String.format(Locale.US, "%.1f%%", similarityPct),
                style = MaterialTheme.typography.headlineMedium,
                color = TvColors.AmberGold,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

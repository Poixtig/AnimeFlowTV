package com.animeflow.tv.feature.ranking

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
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
import com.animeflow.tv.core.model.BgmSubject
import com.animeflow.tv.core.ui.components.TvActionChip
import com.animeflow.tv.core.ui.components.TvPosterCard
import com.animeflow.tv.core.ui.components.TvSkeletonCard
import com.animeflow.tv.core.ui.focus.ProvideTvGoldenZonePivot
import com.animeflow.tv.core.ui.theme.TvColors
import com.animeflow.tv.core.ui.theme.TvOverscanContainer
import java.util.Locale

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun RankingScreen(
    onOpenDetail: (Int) -> Unit,
    viewModel: RankingViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    TvOverscanContainer(
        modifier = Modifier
            .fillMaxSize()
            .background(TvColors.Background),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "番剧排行榜",
                    style = MaterialTheme.typography.headlineLarge,
                    color = TvColors.TextPrimary,
                )
                TvActionChip(
                    label = "切换布局：${state.layoutMode.label}",
                    selected = false,
                    onClick = viewModel::toggleLayoutMode,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Sort + Year filters
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .focusRestorer()
                    .focusGroup(),
            ) {
                items(RankingSort.entries, key = { "sort_${it.name}" }) { sort ->
                    TvActionChip(
                        label = sort.label,
                        selected = state.sort == sort,
                        onClick = { viewModel.selectSort(sort) },
                    )
                }
                items(RankingViewModel.YEAR_FILTERS, key = { "year_${it.second}" }) { (year, label) ->
                    TvActionChip(
                        label = label,
                        selected = state.selectedYear == year,
                        onClick = { viewModel.selectYear(year) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Tag filters
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .focusRestorer()
                    .focusGroup(),
            ) {
                items(RankingViewModel.TAG_FILTERS, key = { "tag_${it.second}" }) { (tag, label) ->
                    TvActionChip(
                        label = label,
                        selected = state.selectedTag == tag,
                        onClick = { viewModel.selectTag(tag) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (state.isLoading) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    items(10) { TvSkeletonCard(cardWidth = 160.dp) }
                }
            } else if (state.errorMessage != null) {
                TvActionChip(
                    label = "${state.errorMessage} · 点击重试",
                    onClick = viewModel::loadFirstPage,
                )
            } else {
                ProvideTvGoldenZonePivot {
                    if (state.layoutMode == RankingLayoutMode.GRID) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(5),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            verticalArrangement = Arrangement.spacedBy(22.dp),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 28.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .focusRestorer(),
                        ) {
                            itemsIndexed(state.items, key = { _, item -> item.id }) { index, subject ->
                                TvPosterCard(
                                    title = subject.displayTitle,
                                    subtitle = subject.date,
                                    imageUrl = subject.images?.bestPoster,
                                    ratingText = subject.rating?.score?.takeIf { it > 0.0 }?.let {
                                        String.format(Locale.US, "%.1f", it)
                                    },
                                    badgeText = "#${index + 1}",
                                    cardWidth = 160.dp,
                                    modifier = Modifier.onFocusChanged {
                                        if (it.isFocused) viewModel.prefetchIfNeeded(index)
                                    },
                                    onClick = { onOpenDetail(subject.id) },
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 28.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .focusRestorer(),
                        ) {
                            itemsIndexed(state.items, key = { _, item -> item.id }) { index, subject ->
                                RankingRowCard(
                                    rankNumber = index + 1,
                                    subject = subject,
                                    modifier = Modifier.onFocusChanged {
                                        if (it.isFocused) viewModel.prefetchIfNeeded(index)
                                    },
                                    onClick = { onOpenDetail(subject.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RankingRowCard(
    rankNumber: Int,
    subject: BgmSubject,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = TvColors.Surface,
            focusedContainerColor = TvColors.SurfaceVariant,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        border = ClickableSurfaceDefaults.border(
            border = Border(border = BorderStroke(1.dp, TvColors.BorderSubtle), shape = RoundedCornerShape(14.dp)),
            focusedBorder = Border(border = BorderStroke(2.5.dp, TvColors.FocusBorder), shape = RoundedCornerShape(14.dp)),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .height(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (rankNumber <= 3) TvColors.AmberGoldContainer else TvColors.SurfaceElevated),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "#$rankNumber",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (rankNumber <= 3) TvColors.AmberGold else TvColors.TextSecondary,
                    fontWeight = FontWeight.Bold,
                )
            }

            AsyncImage(
                model = subject.images?.bestPoster,
                contentDescription = subject.displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(72.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(TvColors.SurfaceElevated),
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = subject.displayTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = TvColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                val tagsLine = subject.tags.take(4).joinToString(" · ") { it.name }
                Text(
                    text = listOf(subject.date, tagsLine).filter { it.isNotBlank() }.joinToString("  |  "),
                    style = MaterialTheme.typography.labelLarge,
                    color = TvColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subject.summary.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = subject.summary,
                        style = MaterialTheme.typography.bodyLarge,
                        color = TvColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            val score = subject.rating?.score ?: 0.0
            if (score > 0.0) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = String.format(Locale.US, "%.1f", score),
                        style = MaterialTheme.typography.headlineMedium,
                        color = TvColors.AmberGold,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${subject.rating?.total ?: 0} 人评",
                        style = MaterialTheme.typography.labelMedium,
                        color = TvColors.TextMuted,
                    )
                }
            }
        }
    }
}

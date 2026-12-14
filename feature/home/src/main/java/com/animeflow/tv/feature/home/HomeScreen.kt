package com.animeflow.tv.feature.home

import android.widget.Toast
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.Carousel
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.tv.material3.rememberCarouselState
import coil3.compose.AsyncImage
import com.animeflow.tv.core.model.BgmSubject
import com.animeflow.tv.core.ui.components.TvActionChip
import com.animeflow.tv.core.ui.components.TvPosterCard
import com.animeflow.tv.core.ui.components.TvSkeletonCard
import com.animeflow.tv.core.ui.focus.ProvideTvGoldenZonePivot
import com.animeflow.tv.core.ui.theme.TvColors
import java.util.Locale

@OptIn(ExperimentalComposeUiApi::class, ExperimentalTvMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenDetail: (subjectId: Int) -> Unit,
    onQuickPlay: (subjectId: Int, episodeId: Int, episodeSort: Int) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is HomeEffect.ShowMessage -> {
                    Toast.makeText(context, effect.text, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    ProvideTvGoldenZonePivot {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(TvColors.Background)
                .focusRestorer()
                .focusGroup(),
            contentPadding = PaddingValues(start = 48.dp, end = 48.dp, top = 27.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            item(key = "hero_carousel") {
                if (state.heroItems.isNotEmpty()) {
                    HomeHeroCarousel(
                        heroes = state.heroItems,
                        onOpenDetail = onOpenDetail,
                        onPlayNow = { subject -> onQuickPlay(subject.id, 0, 1) },
                    )
                } else if (state.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(290.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(TvColors.SurfaceElevated),
                    )
                } else if (state.errorMessage != null) {
                    HomeErrorBanner(
                        message = state.errorMessage!!,
                        onRetry = viewModel::refresh,
                    )
                }
            }

            if (state.recentHistory.isNotEmpty()) {
                item(key = "row_recent") {
                    HomeSwimlaneHeader(title = "最近观看", subtitle = "一键续播")
                    Spacer(modifier = Modifier.height(14.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.focusRestorer(),
                    ) {
                        items(state.recentHistory, key = { it.subjectId }) { item ->
                            val fraction = if (item.durationSeconds > 0) {
                                (item.positionSeconds.toFloat() / item.durationSeconds.toFloat()).coerceIn(0f, 1f)
                            } else {
                                null
                            }
                            TvPosterCard(
                                title = item.subjectName,
                                subtitle = "看到第 ${item.episodeSort} 集",
                                imageUrl = item.cover,
                                badgeText = formatProgressBadge(item.positionSeconds),
                                progressFraction = fraction,
                                onClick = { onQuickPlay(item.subjectId, item.episodeId, item.episodeSort) },
                                onLongClick = { onOpenDetail(item.subjectId) },
                            )
                        }
                    }
                }
            }

            item(key = "row_today") {
                HomeSwimlaneHeader(
                    title = "今日放送 · ${state.todayWeekdayLabel}",
                    subtitle = "长按确认键快捷加入在看",
                )
                Spacer(modifier = Modifier.height(14.dp))
                if (state.isLoading && state.todayCalendar.isEmpty()) {
                    SkeletonPosterRow()
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.focusRestorer(),
                    ) {
                        items(state.todayCalendar, key = { it.subject.id }) { entry ->
                            val s = entry.subject
                            TvPosterCard(
                                title = s.displayTitle,
                                subtitle = if (entry.watchers > 0) "${entry.watchers} 人在看" else s.date,
                                imageUrl = s.images?.bestPoster,
                                ratingText = s.rating?.score?.takeIf { it > 0.0 }?.let {
                                    String.format(Locale.US, "%.1f", it)
                                },
                                onClick = { onOpenDetail(s.id) },
                                onLongClick = { viewModel.quickToggleWatching(s) },
                            )
                        }
                    }
                }
            }

            item(key = "row_hot") {
                HomeSwimlaneHeader(title = "热门新番", subtitle = "全站高人气推荐")
                Spacer(modifier = Modifier.height(14.dp))
                if (state.isLoading && state.hotAnime.isEmpty()) {
                    SkeletonPosterRow()
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.focusRestorer(),
                    ) {
                        items(state.hotAnime, key = { it.subject.id }) { entry ->
                            val s = entry.subject
                            TvPosterCard(
                                title = s.displayTitle,
                                subtitle = s.date.ifBlank { "热度 ${entry.count}" },
                                imageUrl = s.images?.bestPoster,
                                ratingText = s.rating?.score?.takeIf { it > 0.0 }?.let {
                                    String.format(Locale.US, "%.1f", it)
                                },
                                badgeText = if (entry.count > 0) "热度 ${entry.count}" else null,
                                onClick = { onOpenDetail(s.id) },
                                onLongClick = { viewModel.quickToggleWatching(s) },
                            )
                        }
                    }
                }
            }

            if (state.myWatching.isNotEmpty()) {
                item(key = "row_watching") {
                    HomeSwimlaneHeader(title = "我的追番更新", subtitle = "在看列表")
                    Spacer(modifier = Modifier.height(14.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.focusRestorer(),
                    ) {
                        items(state.myWatching, key = { it.subjectId }) { col ->
                            TvPosterCard(
                                title = col.subjectName,
                                subtitle = "在看中",
                                imageUrl = col.cover,
                                ratingText = col.rate.takeIf { it > 0 }?.toString(),
                                onClick = { onOpenDetail(col.subjectId) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun HomeHeroCarousel(
    heroes: List<BgmSubject>,
    onOpenDetail: (Int) -> Unit,
    onPlayNow: (BgmSubject) -> Unit,
) {
    val carouselState = rememberCarouselState()
    Carousel(
        itemCount = heroes.size,
        carouselState = carouselState,
        autoScrollDurationMillis = 7_000L,
        modifier = Modifier
            .fillMaxWidth()
            .height(296.dp)
            .clip(RoundedCornerShape(16.dp)),
    ) { index ->
        val subject = heroes[index]
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(TvColors.SurfaceElevated),
        ) {
            // Subtle atmospheric backdrop using aspect-safe cropped fill + dark cinema scrim
            val cover = subject.images?.bestPoster
            if (!cover.isNullOrBlank()) {
                AsyncImage(
                    model = cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = 0.28f,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                TvColors.Background,
                                TvColors.Background.copy(alpha = 0.88f),
                                TvColors.Background.copy(alpha = 0.42f),
                            ),
                        ),
                    ),
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp, vertical = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val score = subject.rating?.score ?: 0.0
                        if (score > 0.0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(TvColors.AmberGoldContainer)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "★ ${String.format(Locale.US, "%.1f", score)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TvColors.AmberGold,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        if (subject.date.isNotBlank()) {
                            Text(
                                text = subject.date,
                                style = MaterialTheme.typography.labelLarge,
                                color = TvColors.TextSecondary,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = subject.displayTitle,
                        style = MaterialTheme.typography.headlineLarge,
                        color = TvColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = subject.summary.ifBlank { "点击查看番剧详情、剧集与多源播放线路。" },
                        style = MaterialTheme.typography.bodyLarge,
                        color = TvColors.TextSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        TvActionChip(
                            label = "立即播放",
                            selected = true,
                            onClick = { onPlayNow(subject) },
                        )
                        TvActionChip(
                            label = "番剧详情",
                            selected = false,
                            onClick = { onOpenDetail(subject.id) },
                        )
                    }
                }

                // Crisp 2:3 vertical poster card on right — never stretched to 16:9
                if (!cover.isNullOrBlank()) {
                    AsyncImage(
                        model = cover,
                        contentDescription = subject.displayTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeSwimlaneHeader(
    title: String,
    subtitle: String? = null,
) {
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = TvColors.TextPrimary,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelLarge,
                color = TvColors.TextMuted,
                modifier = Modifier.padding(bottom = 2.dp),
            )
        }
    }
}

@Composable
private fun SkeletonPosterRow() {
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        repeat(6) { TvSkeletonCard() }
    }
}

@Composable
private fun HomeErrorBanner(
    message: String,
    onRetry: () -> Unit,
) {
    Surface(
        onClick = onRetry,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = TvColors.AmberGoldContainer,
            focusedContainerColor = TvColors.SurfaceVariant,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(border = BorderStroke(1.dp, TvColors.AmberGold), shape = RoundedCornerShape(14.dp)),
            focusedBorder = Border(border = BorderStroke(2.5.dp, TvColors.AmberGold), shape = RoundedCornerShape(14.dp)),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = TvColors.AmberGold,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = "按确认重试",
                style = MaterialTheme.typography.labelLarge,
                color = TvColors.TextPrimary,
            )
        }
    }
}

private fun formatProgressBadge(positionSeconds: Int): String {
    val mins = positionSeconds / 60
    val secs = positionSeconds % 60
    return String.format(Locale.US, "续播 %02d:%02d", mins, secs)
}

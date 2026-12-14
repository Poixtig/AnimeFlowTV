package com.animeflow.tv.feature.home

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.animeflow.tv.core.model.BgmSubject
import com.animeflow.tv.core.ui.components.TvActionChip
import com.animeflow.tv.core.ui.components.TvPosterCard
import com.animeflow.tv.core.ui.components.TvSkeletonCard
import com.animeflow.tv.core.ui.components.TvWidescreenCard
import com.animeflow.tv.core.ui.focus.ProvideTvGoldenZonePivot
import com.animeflow.tv.core.ui.theme.TvColors
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(ExperimentalComposeUiApi::class)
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
            contentPadding = PaddingValues(bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            item(key = "hero_showcase") {
                if (state.heroItems.isNotEmpty()) {
                    TvOsHeroShowcase(
                        heroes = state.heroItems,
                        onOpenDetail = onOpenDetail,
                        onPlayNow = { subject -> onQuickPlay(subject.id, 0, 1) },
                    )
                } else if (state.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(410.dp)
                            .background(TvColors.Surface),
                    )
                } else if (state.errorMessage != null) {
                    Box(modifier = Modifier.padding(start = 56.dp, end = 56.dp, top = 96.dp)) {
                        HomeErrorBanner(
                            message = state.errorMessage!!,
                            onRetry = viewModel::refresh,
                        )
                    }
                }
            }

            if (state.recentHistory.isNotEmpty()) {
                item(key = "row_recent") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HomeSwimlaneHeader(
                            title = "继续观看",
                            subtitle = "Up Next · 一键续播",
                            modifier = Modifier.padding(horizontal = 56.dp),
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 56.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            modifier = Modifier.focusRestorer(),
                        ) {
                            items(state.recentHistory, key = { it.subjectId }) { item ->
                                val fraction = if (item.durationSeconds > 0) {
                                    (item.positionSeconds.toFloat() / item.durationSeconds.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    null
                                }
                                TvWidescreenCard(
                                    title = item.subjectName,
                                    subtitle = "第 ${item.episodeSort} 集",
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
            }

            item(key = "row_today") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HomeSwimlaneHeader(
                        title = "今日放送 · ${state.todayWeekdayLabel}",
                        subtitle = "长按确认键快捷加入在看",
                        modifier = Modifier.padding(horizontal = 56.dp),
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    if (state.isLoading && state.todayCalendar.isEmpty()) {
                        SkeletonPosterRow(modifier = Modifier.padding(horizontal = 56.dp))
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 56.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            modifier = Modifier.focusRestorer(),
                        ) {
                            items(state.todayCalendar, key = { it.subject.id }) { entry ->
                                val s = entry.subject
                                TvPosterCard(
                                    title = s.displayTitle,
                                    subtitle = if (entry.watchers > 0) "${entry.watchers} 人在看" else s.date,
                                    imageUrl = s.images?.bestPoster,
                                    ratingText = s.rating?.score?.takeIf { it > 0.0 }?.let {
                                        String.format(Locale.US, "★ %.1f", it)
                                    },
                                    onClick = { onOpenDetail(s.id) },
                                    onLongClick = { viewModel.quickToggleWatching(s) },
                                )
                            }
                        }
                    }
                }
            }

            item(key = "row_hot") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HomeSwimlaneHeader(
                        title = "热门新番",
                        subtitle = "高人气口碑推荐",
                        modifier = Modifier.padding(horizontal = 56.dp),
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    if (state.isLoading && state.hotAnime.isEmpty()) {
                        SkeletonPosterRow(modifier = Modifier.padding(horizontal = 56.dp))
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 56.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            modifier = Modifier.focusRestorer(),
                        ) {
                            items(state.hotAnime, key = { it.subject.id }) { entry ->
                                val s = entry.subject
                                TvPosterCard(
                                    title = s.displayTitle,
                                    subtitle = s.date.ifBlank { if (entry.count > 0) "热度 ${entry.count}" else "" },
                                    imageUrl = s.images?.bestPoster,
                                    ratingText = s.rating?.score?.takeIf { it > 0.0 }?.let {
                                        String.format(Locale.US, "★ %.1f", it)
                                    },
                                    onClick = { onOpenDetail(s.id) },
                                    onLongClick = { viewModel.quickToggleWatching(s) },
                                )
                            }
                        }
                    }
                }
            }

            if (state.myWatching.isNotEmpty()) {
                item(key = "row_watching") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HomeSwimlaneHeader(
                            title = "我的追番",
                            subtitle = "正在追看",
                            modifier = Modifier.padding(horizontal = 56.dp),
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 56.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            modifier = Modifier.focusRestorer(),
                        ) {
                            items(state.myWatching, key = { it.subjectId }) { col ->
                                TvPosterCard(
                                    title = col.subjectName,
                                    subtitle = "在看中",
                                    imageUrl = col.cover,
                                    ratingText = col.rate.takeIf { it > 0 }?.let { "★ $it" },
                                    onClick = { onOpenDetail(col.subjectId) },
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
private fun TvOsHeroShowcase(
    heroes: List<BgmSubject>,
    onOpenDetail: (Int) -> Unit,
    onPlayNow: (BgmSubject) -> Unit,
) {
    var activeIndex by remember { mutableIntStateOf(0) }
    val safeIndex = activeIndex.coerceIn(0, heroes.lastIndex)
    val subject = heroes[safeIndex]

    LaunchedEffect(heroes.size, safeIndex) {
        delay(8_000L)
        activeIndex = (safeIndex + 1) % heroes.size
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(410.dp)
            .background(TvColors.Surface),
    ) {
        val cover = subject.images?.bestPoster
        if (!cover.isNullOrBlank()) {
            AsyncImage(
                model = cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.42f,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Multi-stop cinema vignette (top scrim for floating glass tab bar, bottom fade into obsidian canvas)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            TvColors.Background.copy(alpha = 0.96f),
                            TvColors.Background.copy(alpha = 0.80f),
                            TvColors.Background.copy(alpha = 0.25f),
                        ),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            TvColors.Background.copy(alpha = 0.65f),
                            Color.Transparent,
                            TvColors.Background,
                        ),
                    ),
                ),
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 56.dp, end = 56.dp, top = 84.dp, bottom = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(32.dp),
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
                                .clip(RoundedCornerShape(999.dp))
                                .background(TvColors.GlassSurface)
                                .border(1.dp, TvColors.GlassSpecularBorder, RoundedCornerShape(999.dp))
                                .padding(horizontal = 12.dp, vertical = 4.dp),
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
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(TvColors.GlassSurface)
                                .border(1.dp, TvColors.GlassHairline, RoundedCornerShape(999.dp))
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = subject.date,
                                style = MaterialTheme.typography.labelLarge,
                                color = TvColors.TextSecondary,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = subject.displayTitle,
                    style = MaterialTheme.typography.displaySmall,
                    color = TvColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = subject.summary.ifBlank { "点击立即播放或查看剧集详情与多源播放线路。" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = TvColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(22.dp))

                Row(
                    modifier = Modifier.focusRestorer().focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TvActionChip(
                        label = "▶  立即播放",
                        selected = true,
                        onClick = { onPlayNow(subject) },
                    )
                    TvActionChip(
                        label = "查看详情",
                        selected = false,
                        onClick = { onOpenDetail(subject.id) },
                    )
                    if (heroes.size > 1) {
                        Spacer(modifier = Modifier.width(8.dp))
                        TvActionChip(
                            label = "‹",
                            onClick = {
                                activeIndex = if (safeIndex == 0) heroes.lastIndex else safeIndex - 1
                            },
                        )
                        TvActionChip(
                            label = "›",
                            onClick = {
                                activeIndex = (safeIndex + 1) % heroes.size
                            },
                        )
                    }
                }

                if (heroes.size > 1) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        heroes.indices.forEach { idx ->
                            Box(
                                modifier = Modifier
                                    .size(width = if (idx == safeIndex) 20.dp else 6.dp, height = 6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (idx == safeIndex) TvColors.FocusRing else TvColors.GlassSpecularBorder,
                                    ),
                            )
                        }
                    }
                }
            }

            if (!cover.isNullOrBlank()) {
                AsyncImage(
                    model = cover,
                    contentDescription = subject.displayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxHeight(0.92f)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.dp, TvColors.GlassSpecularBorder, RoundedCornerShape(18.dp)),
                )
            }
        }
    }
}

@Composable
private fun HomeSwimlaneHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = TvColors.TextPrimary,
            fontWeight = FontWeight.SemiBold,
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
private fun SkeletonPosterRow(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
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
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = TvColors.AmberGoldContainer,
            focusedContainerColor = TvColors.SurfaceVariant,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(border = BorderStroke(1.dp, TvColors.AmberGold), shape = RoundedCornerShape(16.dp)),
            focusedBorder = Border(border = BorderStroke(2.5.dp, TvColors.FocusRing), shape = RoundedCornerShape(16.dp)),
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

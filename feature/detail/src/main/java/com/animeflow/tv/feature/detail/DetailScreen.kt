package com.animeflow.tv.feature.detail

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
import com.animeflow.tv.core.model.BgmCharacter
import com.animeflow.tv.core.model.BgmComment
import com.animeflow.tv.core.model.BgmEpisode
import com.animeflow.tv.core.model.BgmRating
import com.animeflow.tv.core.model.BgmStaffPerson
import com.animeflow.tv.core.model.BgmSubject
import com.animeflow.tv.core.model.CollectType
import com.animeflow.tv.core.ui.components.TvActionChip
import com.animeflow.tv.core.ui.components.TvPosterCard
import com.animeflow.tv.core.ui.focus.ProvideTvGoldenZonePivot
import com.animeflow.tv.core.ui.focus.onTvLongPressOk
import com.animeflow.tv.core.ui.theme.TvColors
import java.util.Locale

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DetailScreen(
    subjectId: Int,
    onPlayEpisode: (subjectId: Int, episodeId: Int, episodeSort: Int) -> Unit,
    onOpenRelatedSubject: (subjectId: Int) -> Unit,
    onBack: () -> Unit,
    viewModel: DetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(subjectId) {
        viewModel.loadSubject(subjectId)
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is DetailEffect.ShowMessage -> {
                    Toast.makeText(context, effect.text, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvColors.Background),
    ) {
        // Full-bleed dark gradient backdrop (no heavy RenderEffect blur)
        val coverUrl = state.subject?.images?.bestPoster
        if (!coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.20f,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                TvColors.Background.copy(alpha = 0.55f),
                                TvColors.Background.copy(alpha = 0.92f),
                                TvColors.Background,
                            ),
                        ),
                    ),
            )
        }

        if (state.isLoading && state.subject == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "正在加载番剧详情...",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TvColors.TextSecondary,
                )
            }
        } else if (state.errorMessage != null && state.subject == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = state.errorMessage!!,
                        style = MaterialTheme.typography.titleLarge,
                        color = TvColors.AmberGold,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TvActionChip(label = "重试", selected = true, onClick = { viewModel.loadSubject(subjectId) })
                        TvActionChip(label = "返回", onClick = onBack)
                    }
                }
            }
        } else {
            val subject = state.subject ?: return@Box
            ProvideTvGoldenZonePivot {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .focusRestorer()
                        .focusGroup(),
                    contentPadding = PaddingValues(horizontal = 48.dp, vertical = 27.dp),
                    verticalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    item(key = "hero_info") {
                        DetailHeroHeader(
                            subject = subject,
                            collectType = state.collectType,
                            resumeEpisodeSort = state.playHistory?.episodeSort,
                            onPlayPrimary = {
                                val targetEp = state.playHistory?.let { hist ->
                                    state.episodes.firstOrNull { it.id == hist.episodeId }
                                } ?: state.episodes.firstOrNull()
                                onPlayEpisode(
                                    subject.id,
                                    targetEp?.id ?: 0,
                                    targetEp?.sort?.toInt() ?: (state.playHistory?.episodeSort ?: 1),
                                )
                            },
                            onSelectCollectType = viewModel::updateCollectType,
                            onMarkAllWatched = viewModel::markAllWatched,
                        )
                    }

                    if (state.episodes.isNotEmpty()) {
                        item(key = "episodes") {
                            DetailSectionHeader(
                                title = "剧集列表（共 ${state.episodes.size} 话）",
                                subtitle = "短按 OK 播放 · 长按 OK 标记/取消已看",
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.focusRestorer(),
                            ) {
                                items(state.episodes, key = { it.id }) { ep ->
                                    EpisodeChipCard(
                                        episode = ep,
                                        onPlay = { onPlayEpisode(subject.id, ep.id, ep.sort.toInt()) },
                                        onToggleWatched = { viewModel.toggleEpisodeWatched(ep) },
                                    )
                                }
                            }
                        }
                    }

                    if (state.characters.isNotEmpty()) {
                        item(key = "characters") {
                            DetailSectionHeader(title = "角色与声优")
                            Spacer(modifier = Modifier.height(12.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.focusRestorer(),
                            ) {
                                items(state.characters, key = { it.id }) { char ->
                                    CharacterCard(character = char)
                                }
                            }
                        }
                    }

                    if (state.staff.isNotEmpty()) {
                        item(key = "staff") {
                            DetailSectionHeader(title = "制作人员")
                            Spacer(modifier = Modifier.height(12.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.focusRestorer(),
                            ) {
                                items(state.staff, key = { "${it.id}_${it.relation}" }) { person ->
                                    StaffCard(person = person)
                                }
                            }
                        }
                    }

                    if (state.comments.isNotEmpty()) {
                        item(key = "comments") {
                            DetailSectionHeader(title = "短评吐槽")
                            Spacer(modifier = Modifier.height(12.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.focusRestorer(),
                            ) {
                                items(state.comments, key = { it.id }) { comment ->
                                    CommentCard(comment = comment)
                                }
                            }
                        }
                    }

                    if (state.relations.isNotEmpty()) {
                        item(key = "relations") {
                            DetailSectionHeader(title = "关联作品")
                            Spacer(modifier = Modifier.height(12.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(18.dp),
                                modifier = Modifier.focusRestorer(),
                            ) {
                                items(state.relations, key = { it.subject.id }) { rel ->
                                    TvPosterCard(
                                        title = rel.subject.displayTitle,
                                        subtitle = rel.relation,
                                        imageUrl = rel.subject.images?.bestPoster,
                                        onClick = { onOpenRelatedSubject(rel.subject.id) },
                                    )
                                }
                            }
                        }
                    }

                    if (state.recommendations.isNotEmpty()) {
                        item(key = "recommendations") {
                            DetailSectionHeader(title = "相似推荐")
                            Spacer(modifier = Modifier.height(12.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(18.dp),
                                modifier = Modifier.focusRestorer(),
                            ) {
                                items(state.recommendations, key = { it.id }) { rec ->
                                    TvPosterCard(
                                        title = rec.nameCn.ifBlank { rec.name },
                                        imageUrl = rec.cover,
                                        ratingText = rec.score.takeIf { it > 0.0 }?.let {
                                            String.format(Locale.US, "%.1f", it)
                                        },
                                        onClick = { onOpenRelatedSubject(rec.id) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DetailHeroHeader(
    subject: BgmSubject,
    collectType: CollectType,
    resumeEpisodeSort: Int?,
    onPlayPrimary: () -> Unit,
    onSelectCollectType: (CollectType) -> Unit,
    onMarkAllWatched: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // Aspect-ratio-safe 2:3 poster
        AsyncImage(
            model = subject.images?.bestPoster,
            contentDescription = subject.displayTitle,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(210.dp)
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(14.dp))
                .background(TvColors.SurfaceElevated),
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = subject.displayTitle,
                style = MaterialTheme.typography.displaySmall,
                color = TvColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subject.name.isNotBlank() && subject.name != subject.displayTitle) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subject.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = TvColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            val meta = listOf(
                subject.date.takeIf { it.isNotBlank() },
                subject.eps.takeIf { it > 0 }?.let { "共 $it 话" },
                subject.rating?.rank?.takeIf { it > 0 }?.let { "Rank #$it" },
            ).filterNotNull().joinToString("  ·  ")

            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelLarge,
                    color = TvColors.TextSecondary,
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            Text(
                text = subject.summary.ifBlank { "暂无简介" },
                style = MaterialTheme.typography.bodyLarge,
                color = TvColors.TextSecondary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Primary playback & collection actions
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .focusRestorer()
                    .focusGroup(),
            ) {
                item(key = "play_now") {
                    val label = if (resumeEpisodeSort != null) "续播第 $resumeEpisodeSort 话" else "立即播放"
                    TvActionChip(label = label, selected = true, onClick = onPlayPrimary)
                }
                item(key = "mark_all") {
                    TvActionChip(label = "全部已看", selected = false, onClick = onMarkAllWatched)
                }
                items(
                    listOf(
                        CollectType.PlanToWatch,
                        CollectType.Watching,
                        CollectType.Watched,
                        CollectType.OnHold,
                        CollectType.Abandoned,
                    ),
                    key = { "collect_${it.value}" },
                ) { type ->
                    val active = collectType == type
                    TvActionChip(
                        label = if (active) "✓ ${type.label}" else type.label,
                        selected = active,
                        onClick = {
                            onSelectCollectType(if (active) CollectType.None else type)
                        },
                    )
                }
            }
        }

        // Compose Canvas 1-10 Rating Distribution Bar Chart
        subject.rating?.let { rating ->
            if (rating.score > 0.0 || rating.count.isNotEmpty()) {
                RatingHistogramCard(rating = rating)
            }
        }
    }
}

@Composable
private fun RatingHistogramCard(rating: BgmRating) {
    val buckets = (1..10).map { scoreKey -> rating.count[scoreKey.toString()] ?: 0 }
    val maxCount = (buckets.maxOrNull() ?: 1).coerceAtLeast(1)

    Column(
        modifier = Modifier
            .width(230.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(TvColors.Surface)
            .padding(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = String.format(Locale.US, "%.1f", rating.score),
                style = MaterialTheme.typography.headlineLarge,
                color = TvColors.AmberGold,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "${rating.total} 人评分",
                style = MaterialTheme.typography.labelMedium,
                color = TvColors.TextMuted,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp),
        ) {
            val barCount = 10
            val gap = 4.dp.toPx()
            val barWidth = (size.width - gap * (barCount - 1)) / barCount
            buckets.forEachIndexed { idx, count ->
                val fraction = (count.toFloat() / maxCount.toFloat()).coerceIn(0.06f, 1f)
                val barHeight = size.height * fraction
                val left = idx * (barWidth + gap)
                val top = size.height - barHeight
                drawRoundRect(
                    color = if (idx >= 7) TvColors.AmberGold else TvColors.Primary.copy(alpha = 0.72f),
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = "1分", style = MaterialTheme.typography.labelMedium, color = TvColors.TextMuted)
            Text(text = "5分", style = MaterialTheme.typography.labelMedium, color = TvColors.TextMuted)
            Text(text = "10分", style = MaterialTheme.typography.labelMedium, color = TvColors.AmberGold)
        }
    }
}

@Composable
private fun EpisodeChipCard(
    episode: BgmEpisode,
    onPlay: () -> Unit,
    onToggleWatched: () -> Unit,
) {
    Surface(
        onClick = onPlay,
        modifier = Modifier
            .width(156.dp)
            .onTvLongPressOk(onShortClick = onPlay, onLongClick = onToggleWatched),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (episode.watched) TvColors.PrimaryContainer else TvColors.Surface,
            focusedContainerColor = TvColors.Primary,
            contentColor = TvColors.TextPrimary,
            focusedContentColor = TvColors.OnPrimary,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(1.dp, if (episode.watched) TvColors.Primary else TvColors.BorderSubtle),
                shape = RoundedCornerShape(12.dp),
            ),
            focusedBorder = Border(border = BorderStroke(2.5.dp, TvColors.TextPrimary), shape = RoundedCornerShape(12.dp)),
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "EP ${episode.sort.toInt()}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                if (episode.watched) {
                    Text(
                        text = "已看",
                        style = MaterialTheme.typography.labelMedium,
                        color = TvColors.AmberGold,
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = episode.displayTitle,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CharacterCard(character: BgmCharacter) {
    Surface(
        onClick = {},
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = TvColors.Surface,
            focusedContainerColor = TvColors.SurfaceVariant,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(border = BorderStroke(2.dp, TvColors.FocusBorder), shape = RoundedCornerShape(12.dp)),
        ),
        modifier = Modifier.width(196.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = character.images?.bestPoster,
                contentDescription = character.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(TvColors.SurfaceElevated),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = character.nameCN.ifBlank { character.name },
                    style = MaterialTheme.typography.titleMedium,
                    color = TvColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val cv = character.actors.firstOrNull()?.let { it.nameCN.ifBlank { it.name } }.orEmpty()
                Text(
                    text = if (cv.isNotBlank()) "CV: $cv" else character.relation,
                    style = MaterialTheme.typography.labelMedium,
                    color = TvColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun StaffCard(person: BgmStaffPerson) {
    Surface(
        onClick = {},
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = TvColors.Surface,
            focusedContainerColor = TvColors.SurfaceVariant,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(border = BorderStroke(2.dp, TvColors.FocusBorder), shape = RoundedCornerShape(12.dp)),
        ),
        modifier = Modifier.width(180.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = person.relation.ifBlank { "制作人员" },
                style = MaterialTheme.typography.labelMedium,
                color = TvColors.AmberGold,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = person.nameCN.ifBlank { person.name },
                style = MaterialTheme.typography.titleMedium,
                color = TvColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CommentCard(comment: BgmComment) {
    Surface(
        onClick = {},
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = TvColors.Surface,
            focusedContainerColor = TvColors.SurfaceVariant,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(border = BorderStroke(2.dp, TvColors.FocusBorder), shape = RoundedCornerShape(12.dp)),
        ),
        modifier = Modifier.width(300.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = comment.user?.nickname?.ifBlank { comment.user?.username.orEmpty() } ?: "匿名观众",
                    style = MaterialTheme.typography.labelLarge,
                    color = TvColors.TextPrimary,
                    maxLines = 1,
                )
                if (comment.rate > 0) {
                    Text(
                        text = "★ ${comment.rate}",
                        style = MaterialTheme.typography.labelLarge,
                        color = TvColors.AmberGold,
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = comment.comment,
                style = MaterialTheme.typography.bodyLarge,
                color = TvColors.TextSecondary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DetailSectionHeader(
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

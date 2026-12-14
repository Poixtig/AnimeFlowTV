package com.animeflow.tv.feature.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.animeflow.tv.core.ui.components.TvActionChip
import com.animeflow.tv.core.ui.components.TvPosterCard
import com.animeflow.tv.core.ui.components.TvSkeletonCard
import com.animeflow.tv.core.ui.focus.ProvideTvGoldenZonePivot
import com.animeflow.tv.core.ui.theme.TvColors
import com.animeflow.tv.core.ui.theme.TvOverscanContainer
import java.util.Locale

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ScheduleScreen(
    onOpenDetail: (Int) -> Unit,
    viewModel: ScheduleViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    TvOverscanContainer(
        modifier = Modifier
            .fillMaxSize()
            .background(TvColors.Background),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = "新番时间表",
                style = MaterialTheme.typography.headlineLarge,
                color = TvColors.TextPrimary,
            )
            Spacer(modifier = Modifier.height(14.dp))

            // Weekday row
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .focusRestorer()
                    .focusGroup(),
            ) {
                items(ScheduleViewModel.WEEKDAYS, key = { it.first }) { (day, label) ->
                    TvActionChip(
                        label = label,
                        selected = state.selectedWeekday == day,
                        onClick = { viewModel.selectWeekday(day) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Season & sort filter row
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .focusRestorer()
                    .focusGroup(),
            ) {
                itemsIndexed(state.seasons, key = { idx, _ -> "season_$idx" }) { idx, option ->
                    TvActionChip(
                        label = option.label,
                        selected = state.selectedSeasonIndex == idx,
                        onClick = { viewModel.selectSeason(idx) },
                    )
                }
                items(ScheduleSort.entries, key = { "sort_${it.name}" }) { sort ->
                    TvActionChip(
                        label = sort.label,
                        selected = state.selectedSort == sort,
                        onClick = { viewModel.selectSort(sort) },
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
                    selected = false,
                    onClick = viewModel::loadCalendar,
                )
            } else {
                ProvideTvGoldenZonePivot {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(5),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 28.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .focusRestorer(),
                    ) {
                        items(state.displayedEntries, key = { it.subject.id }) { entry ->
                            val s = entry.subject
                            val collected = state.collectedIds.contains(s.id)
                            TvPosterCard(
                                title = s.displayTitle,
                                subtitle = if (entry.watchers > 0) "${entry.watchers} 人在看" else s.date,
                                imageUrl = s.images?.bestPoster,
                                ratingText = s.rating?.score?.takeIf { it > 0.0 }?.let {
                                    String.format(Locale.US, "%.1f", it)
                                },
                                badgeText = if (collected) "已追番" else null,
                                cardWidth = 160.dp,
                                onClick = { onOpenDetail(s.id) },
                                onLongClick = { viewModel.toggleQuickCollect(s) },
                            )
                        }
                    }
                }
            }
        }
    }
}

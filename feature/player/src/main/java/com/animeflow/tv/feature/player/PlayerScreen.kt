package com.animeflow.tv.feature.player

import android.app.Activity
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.animeflow.tv.core.danmaku.DanmakuOverlay
import com.animeflow.tv.core.player.AspectRatioMode
import com.animeflow.tv.core.player.PlayerEngineType
import com.animeflow.tv.core.player.UpscalerPreset
import com.animeflow.tv.core.ui.components.TvActionChip
import com.animeflow.tv.core.ui.components.TvSettingRow
import com.animeflow.tv.core.ui.theme.TvColors
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PlayerScreen(
    subjectId: Int,
    episodeId: Int,
    episodeSort: Int,
    onExitPlayer: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Keep TV screen awake during playback
    DisposableEffect(context) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(subjectId, episodeId, episodeSort) {
        viewModel.startPlayback(subjectId, episodeId, episodeSort)
    }

    // Auto-hide OSD after 5s while playing and menu is closed
    LaunchedEffect(state.isOsdVisible, state.isMenuOpen, state.playback.isPlaying) {
        if (state.isOsdVisible && !state.isMenuOpen && state.playback.isPlaying) {
            delay(5_000L)
            viewModel.setOsdVisible(false)
        }
    }

    BackHandler {
        if (state.isMenuOpen) {
            viewModel.toggleMenu(false)
        } else {
            onExitPlayer()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (keyEvent.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_MENU -> {
                        viewModel.toggleMenu()
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        viewModel.togglePlayPause()
                        viewModel.setOsdVisible(true)
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        viewModel.seekBy(10_000L)
                        viewModel.setOsdVisible(true)
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_REWIND -> {
                        viewModel.seekBy(-10_000L)
                        viewModel.setOsdVisible(true)
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_NEXT -> {
                        viewModel.playNextEpisode()
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                        viewModel.playPreviousEpisode()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (!state.isMenuOpen) {
                            viewModel.seekBy(10_000L)
                            viewModel.setOsdVisible(true)
                            true
                        } else {
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (!state.isMenuOpen) {
                            viewModel.seekBy(-10_000L)
                            viewModel.setOsdVisible(true)
                            true
                        } else {
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        if (!state.isMenuOpen && !state.isOsdVisible) {
                            viewModel.togglePlayPause()
                            viewModel.setOsdVisible(true)
                            true
                        } else {
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (!state.isMenuOpen && !state.isOsdVisible) {
                            viewModel.setOsdVisible(true)
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            },
    ) {
        // Video rendering surface (Media3 PlayerView)
        val exo = viewModel.activePlayer.exoPlayerOrNull
        if (exo != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        player = exo
                    }
                },
                update = { view ->
                    view.player = exo
                    view.resizeMode = when (state.playback.aspectMode) {
                        AspectRatioMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        AspectRatioMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        AspectRatioMode.RATIO_16_9 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        AspectRatioMode.RATIO_4_3 -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // High-FPS Canvas Danmaku Layer with OpenCC & AI Face Avoidance
        DanmakuOverlay(
            danmakuList = state.danmakuList,
            currentPositionMs = state.playback.positionMs,
            config = state.danmakuConfig,
            faceMasks = state.faceMasks,
            modifier = Modifier.fillMaxSize(),
        )

        // Status / buffering / error center pill
        val centerMessage = state.playback.errorMessage ?: state.statusMessage.takeIf { it.isNotBlank() }
        if (centerMessage != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(12.dp))
                    .background(TvColors.ScrimDark)
                    .padding(horizontal = 24.dp, vertical = 14.dp),
            ) {
                Text(
                    text = centerMessage,
                    style = MaterialTheme.typography.titleMedium,
                    color = TvColors.AmberGold,
                )
            }
        }

        // Cinema OSD (top title bar + bottom seek bar & quick controls)
        if (state.isOsdVisible) {
            PlayerOsdOverlay(
                state = state,
                onTogglePlay = viewModel::togglePlayPause,
                onSeekBack = { viewModel.seekBy(-10_000L) },
                onSeekForward = { viewModel.seekBy(10_000L) },
                onNextEpisode = viewModel::playNextEpisode,
                onOpenMenu = { viewModel.toggleMenu(true) },
                onToggleDanmaku = {
                    viewModel.updateDanmakuConfig { it.copy(enabled = !it.enabled) }
                },
            )
        }

        // Right-side D-pad Menu Drawer (Episodes / Sources / Danmaku / Upscaler / Speed)
        if (state.isMenuOpen) {
            PlayerRightDrawer(
                state = state,
                onSelectSection = viewModel::selectMenuSection,
                onSelectEpisode = viewModel::selectEpisode,
                onSelectLine = viewModel::selectLine,
                onUpdateDanmaku = viewModel::updateDanmakuConfig,
                onSelectUpscaler = viewModel::setUpscalerPreset,
                onSwitchEngine = viewModel::switchEngine,
                onSelectSpeed = viewModel::setSpeed,
                onSelectAspect = viewModel::setAspectMode,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PlayerOsdOverlay(
    state: PlayerUiState,
    onTogglePlay: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onNextEpisode: () -> Unit,
    onOpenMenu: () -> Unit,
    onToggleDanmaku: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Top gradient header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(TvColors.ScrimDark, Color.Transparent),
                    ),
                )
                .padding(horizontal = 48.dp, vertical = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "${state.subjectTitle} · 第 ${state.currentEpisodeSort} 话",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TvColors.TextPrimary,
                )
                Text(
                    text = listOf(
                        state.activeSourceName.takeIf { it.isNotBlank() }?.let { "源：$it" },
                        state.playback.engineType.label,
                        state.playback.upscalerPreset.label,
                    ).filterNotNull().joinToString("  ·  "),
                    style = MaterialTheme.typography.labelLarge,
                    color = TvColors.TextSecondary,
                )
            }
            Text(
                text = "按 菜单键 打开设置抽屉",
                style = MaterialTheme.typography.labelLarge,
                color = TvColors.AmberGold,
            )
        }

        // Bottom gradient seek bar & action row
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, TvColors.ScrimDark),
                    ),
                )
                .padding(horizontal = 48.dp, vertical = 24.dp)
                .focusRestorer()
                .focusGroup(),
        ) {
            val fraction = if (state.playback.durationMs > 0L) {
                (state.playback.positionMs.toFloat() / state.playback.durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatTimeMs(state.playback.positionMs),
                    style = MaterialTheme.typography.labelLarge,
                    color = TvColors.TextPrimary,
                )
                Text(
                    text = formatTimeMs(state.playback.durationMs),
                    style = MaterialTheme.typography.labelLarge,
                    color = TvColors.TextSecondary,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(TvColors.BorderSubtle),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(6.dp)
                        .background(TvColors.Primary),
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvActionChip(
                    label = if (state.playback.isPlaying) "暂停" else "播放",
                    selected = true,
                    onClick = onTogglePlay,
                )
                TvActionChip(label = "快退 10s", onClick = onSeekBack)
                TvActionChip(label = "快进 10s", onClick = onSeekForward)
                TvActionChip(label = "下一话", onClick = onNextEpisode)
                TvActionChip(
                    label = if (state.danmakuConfig.enabled) "弹幕：开" else "弹幕：关",
                    selected = state.danmakuConfig.enabled,
                    onClick = onToggleDanmaku,
                )
                TvActionChip(label = "更多设置", onClick = onOpenMenu)
            }
        }
    }
}

@kotlin.OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PlayerRightDrawer(
    state: PlayerUiState,
    onSelectSection: (PlayerMenuSection) -> Unit,
    onSelectEpisode: (com.animeflow.tv.core.model.BgmEpisode) -> Unit,
    onSelectLine: (Int) -> Unit,
    onUpdateDanmaku: ((com.animeflow.tv.core.danmaku.DanmakuConfig) -> com.animeflow.tv.core.danmaku.DanmakuConfig) -> Unit,
    onSelectUpscaler: (UpscalerPreset) -> Unit,
    onSwitchEngine: (PlayerEngineType) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectAspect: (AspectRatioMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .width(520.dp)
            .fillMaxHeight()
            .background(TvColors.Surface.copy(alpha = 0.96f))
            .padding(20.dp)
            .focusRestorer()
            .focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Left section tabs
        Column(
            modifier = Modifier
                .width(148.dp)
                .fillMaxHeight()
                .focusRestorer(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PlayerMenuSection.entries.forEach { section ->
                TvActionChip(
                    label = section.label,
                    selected = state.activeMenuSection == section,
                    onClick = { onSelectSection(section) },
                )
            }
        }

        // Right options list
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .focusRestorer(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (state.activeMenuSection) {
                PlayerMenuSection.EPISODES -> {
                    items(state.episodes, key = { it.id }) { ep ->
                        TvSettingRow(
                            title = "第 ${ep.sort.toInt()} 话 · ${ep.displayTitle}",
                            trailingText = if (ep.sort.toInt() == state.currentEpisodeSort) "播放中" else null,
                            onClick = { onSelectEpisode(ep) },
                        )
                    }
                }
                PlayerMenuSection.SOURCES -> {
                    itemsIndexed(state.lines) { idx, line ->
                        TvSettingRow(
                            title = line.lineName,
                            subtitle = "共 ${line.episodes.size} 集",
                            trailingText = if (idx == state.activeLineIndex) "当前" else null,
                            onClick = { onSelectLine(idx) },
                        )
                    }
                }
                PlayerMenuSection.DANMAKU -> {
                    item {
                        TvSettingRow(
                            title = "弹幕开关",
                            trailingText = if (state.danmakuConfig.enabled) "已开启" else "已关闭",
                            onClick = { onUpdateDanmaku { it.copy(enabled = !it.enabled) } },
                        )
                    }
                    item {
                        TvSettingRow(
                            title = "繁转简 (OpenCC)",
                            trailingText = if (state.danmakuConfig.convertToSimplified) "开" else "关",
                            onClick = { onUpdateDanmaku { it.copy(convertToSimplified = !it.convertToSimplified) } },
                        )
                    }
                    item {
                        TvSettingRow(
                            title = "AI 人物面部避让 (LiteRT)",
                            subtitle = "自动检测人物区域并弱化遮挡弹幕",
                            trailingText = if (state.danmakuConfig.faceAvoidanceEnabled) "开" else "关",
                            onClick = { onUpdateDanmaku { it.copy(faceAvoidanceEnabled = !it.faceAvoidanceEnabled) } },
                        )
                    }
                    item {
                        TvSettingRow(
                            title = "弹幕透明度",
                            trailingText = "${(state.danmakuConfig.opacity * 100).toInt()}%",
                            onClick = {
                                onUpdateDanmaku {
                                    val next = if (it.opacity >= 0.95f) 0.45f else (it.opacity + 0.2f).coerceAtMost(1.0f)
                                    it.copy(opacity = next)
                                }
                            },
                        )
                    }
                }
                PlayerMenuSection.UPSCALER -> {
                    items(UpscalerPreset.entries, key = { it.name }) { preset ->
                        TvSettingRow(
                            title = preset.label,
                            trailingText = if (state.playback.upscalerPreset == preset) "当前" else null,
                            onClick = { onSelectUpscaler(preset) },
                        )
                    }
                    items(PlayerEngineType.entries, key = { "eng_${it.name}" }) { eng ->
                        TvSettingRow(
                            title = eng.label,
                            trailingText = if (state.playback.engineType == eng) "当前" else null,
                            onClick = { onSwitchEngine(eng) },
                        )
                    }
                }
                PlayerMenuSection.SPEED_ASPECT -> {
                    items(listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f), key = { "spd_$it" }) { spd ->
                        TvSettingRow(
                            title = "${spd}x 倍速",
                            trailingText = if (state.playback.playbackSpeed == spd) "当前" else null,
                            onClick = { onSelectSpeed(spd) },
                        )
                    }
                    items(AspectRatioMode.entries, key = { "asp_${it.name}" }) { mode ->
                        TvSettingRow(
                            title = "画面比例：${mode.label}",
                            trailingText = if (state.playback.aspectMode == mode) "当前" else null,
                            onClick = { onSelectAspect(mode) },
                        )
                    }
                }
            }
        }
    }
}

private fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}

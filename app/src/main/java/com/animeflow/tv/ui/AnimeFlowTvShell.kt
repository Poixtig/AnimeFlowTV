package com.animeflow.tv.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.animeflow.tv.R
import com.animeflow.tv.core.companion.LanCompanionServer
import com.animeflow.tv.core.companion.QrCodeGenerator
import com.animeflow.tv.core.model.TvTopDestination
import com.animeflow.tv.core.ui.components.TvActionChip
import com.animeflow.tv.core.ui.theme.TvColors
import com.animeflow.tv.feature.community.CommunityScreen
import com.animeflow.tv.feature.detail.DetailScreen
import com.animeflow.tv.feature.downloads.DownloadsScreen
import com.animeflow.tv.feature.home.HomeScreen
import com.animeflow.tv.feature.player.PlayerScreen
import com.animeflow.tv.feature.profile.ProfileScreen
import com.animeflow.tv.feature.ranking.RankingScreen
import com.animeflow.tv.feature.schedule.ScheduleScreen
import com.animeflow.tv.feature.search.SearchScreen
import com.animeflow.tv.feature.settings.SettingsScreen
import com.animeflow.tv.feature.sources.SourcesScreen
import com.animeflow.tv.feature.wallpaper.WallpaperScreen

private const val EXIT_CONFIRM_WINDOW_MS = 2_000L

private data class ActivePlaybackRequest(
    val subjectId: Int,
    val episodeId: Int,
    val episodeSort: Int,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AnimeFlowTvShell(
    onExitApp: () -> Unit,
) {
    val context = LocalContext.current
    var activeDestination by remember { mutableStateOf(TvTopDestination.Home) }
    val detailStack = remember { mutableStateListOf<Int>() }
    var activePlayback by remember { mutableStateOf<ActivePlaybackRequest?>(null) }
    var showSourcesOverlay by remember { mutableStateOf(false) }
    var showDownloadsOverlay by remember { mutableStateOf(false) }
    var companionQrRoute by remember { mutableStateOf<String?>(null) }
    var isTopBarFocused by remember { mutableStateOf(false) }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }

    val topBarFocusRequester = remember { FocusRequester() }
    val contentFocusRequester = remember { FocusRequester() }

    val openDetail: (Int) -> Unit = { subjectId ->
        showSourcesOverlay = false
        showDownloadsOverlay = false
        if (detailStack.lastOrNull() != subjectId) {
            detailStack.add(subjectId)
        }
    }

    val launchPlayer: (Int, Int, Int) -> Unit = { subjectId, episodeId, episodeSort ->
        activePlayback = ActivePlaybackRequest(subjectId, episodeId, episodeSort)
    }

    activePlayback?.let { req ->
        PlayerScreen(
            subjectId = req.subjectId,
            episodeId = req.episodeId,
            episodeSort = req.episodeSort,
            onExitPlayer = { activePlayback = null },
        )
        return
    }

    if (showSourcesOverlay) {
        SourcesScreen(onBack = { showSourcesOverlay = false })
        return
    }

    if (showDownloadsOverlay) {
        DownloadsScreen(
            onPlayEpisode = launchPlayer,
            onOpenDetail = openDetail,
            onBack = { showDownloadsOverlay = false },
        )
        return
    }

    BackHandler {
        when {
            companionQrRoute != null -> companionQrRoute = null
            detailStack.isNotEmpty() -> detailStack.removeAt(detailStack.lastIndex)
            !isTopBarFocused -> runCatching { topBarFocusRequester.requestFocus() }
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressMs <= EXIT_CONFIRM_WINDOW_MS) {
                    onExitApp()
                } else {
                    lastBackPressMs = now
                    Toast.makeText(
                        context,
                        context.getString(R.string.press_back_again_to_exit),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    val currentDetailId = detailStack.lastOrNull()
    if (currentDetailId != null) {
        DetailScreen(
            subjectId = currentDetailId,
            onPlayEpisode = launchPlayer,
            onOpenRelatedSubject = openDetail,
            onBack = {
                if (detailStack.isNotEmpty()) {
                    detailStack.removeAt(detailStack.lastIndex)
                }
            },
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvColors.Background),
    ) {
        // Edge-to-edge active page content (no left rail stealing width!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = if (activeDestination == TvTopDestination.Home) 0.dp else 82.dp)
                .focusRequester(contentFocusRequester)
                .focusRestorer()
                .focusGroup()
                .focusProperties {
                    up = topBarFocusRequester
                },
        ) {
            when (activeDestination) {
                TvTopDestination.Home -> HomeScreen(
                    onOpenDetail = openDetail,
                    onQuickPlay = launchPlayer,
                    onOpenLogsQr = { companionQrRoute = "/logs" },
                )
                TvTopDestination.Schedule -> ScheduleScreen(
                    onOpenDetail = openDetail,
                )
                TvTopDestination.Ranking -> RankingScreen(
                    onOpenDetail = openDetail,
                )
                TvTopDestination.Search -> SearchScreen(
                    onOpenDetail = openDetail,
                    onOpenCompanionQr = { companionQrRoute = "/search" },
                )
                TvTopDestination.Community -> CommunityScreen(
                    onOpenDetail = openDetail,
                )
                TvTopDestination.Wallpaper -> WallpaperScreen(
                    onOpenDetail = openDetail,
                )
                TvTopDestination.Profile -> ProfileScreen(
                    onOpenDetail = openDetail,
                    onOpenDownloads = { showDownloadsOverlay = true },
                )
                TvTopDestination.Settings -> SettingsScreen(
                    onOpenSources = { showSourcesOverlay = true },
                    onOpenDownloads = { showDownloadsOverlay = true },
                    onOpenLogsQr = { companionQrRoute = "/logs" },
                )
            }
        }

        // tvOS 26 Floating Liquid Glass Top Tab Bar (overscan-safe, unclipped focus scale)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp, start = 48.dp, end = 48.dp)
                .align(Alignment.TopCenter),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .background(TvColors.GlassSurface, RoundedCornerShape(999.dp))
                    .border(
                        width = 1.dp,
                        color = TvColors.GlassSpecularBorder,
                        shape = RoundedCornerShape(999.dp),
                    ),
            ) {
                LazyRow(
                    modifier = Modifier
                        .focusRequester(topBarFocusRequester)
                        .focusRestorer()
                        .focusGroup()
                        .onFocusChanged { isTopBarFocused = it.hasFocus }
                        .focusProperties {
                            down = contentFocusRequester
                        },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                items(TvTopDestination.entries, key = { it.name }) { destination ->
                    val selected = destination == activeDestination
                    TvGlassTabItem(
                        label = destination.label,
                        icon = destination.icon(),
                        selected = selected,
                        onClick = {
                            if (activeDestination != destination) {
                                activeDestination = destination
                            } else {
                                runCatching { contentFocusRequester.requestFocus() }
                            }
                        },
                    )
                }
            }
            }
        }

        companionQrRoute?.let { route ->
            val qrCloseFocusRequester = remember { FocusRequester() }
            LaunchedEffect(route) { runCatching { qrCloseFocusRequester.requestFocus() } }
            val isLogs = route == "/logs"
            val lanUrl = remember(route) { "http://${LanCompanionServer.resolveLanIpv4()}:${LanCompanionServer.DEFAULT_PORT}$route" }
            val qrBitmap = remember(lanUrl) { QrCodeGenerator.generateImageBitmap(lanUrl, sizePx = 320) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TvColors.ScrimDark),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .background(TvColors.Surface)
                        .border(1.dp, TvColors.GlassSpecularBorder, RoundedCornerShape(22.dp))
                        .padding(32.dp),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap,
                            contentDescription = "手机扫码二维码",
                            modifier = Modifier
                                .size(220.dp)
                                .clip(RoundedCornerShape(14.dp)),
                        )
                    }
                    Column(
                        modifier = Modifier.width(380.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = if (isLogs) "手机扫码导出运行与崩溃日志" else "手机扫码协同输入 / 传图",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TvColors.TextPrimary,
                        )
                        Text(
                            text = lanUrl,
                            style = MaterialTheme.typography.titleMedium,
                            color = TvColors.AmberGold,
                        )
                        Text(
                            text = if (isLogs) {
                                "请确保手机与电视处于同一 Wi-Fi / 局域网，扫码后可在手机浏览器一键复制或下载完整运行日志与崩溃堆栈。"
                            } else {
                                "扫码后可在手机端输入搜索词、上传 trace.moe 识番截图、发送弹幕或导入数据源规则，电视端秒级同步。"
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = TvColors.TextSecondary,
                        )
                        TvActionChip(
                            label = "关闭窗口",
                            selected = true,
                            modifier = Modifier.focusRequester(qrCloseFocusRequester),
                            onClick = { companionQrRoute = null },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvGlassTabItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(999.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) TvColors.GlassHairline else Color.Transparent,
            focusedContainerColor = TvColors.FocusRing,
            contentColor = if (selected) TvColors.TextPrimary else TvColors.TextSecondary,
            focusedContentColor = TvColors.OnPrimary,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) TvColors.GlassSpecularBorder else Color.Transparent,
                ),
                shape = RoundedCornerShape(999.dp),
            ),
            focusedBorder = Border(
                border = BorderStroke(1.5.dp, TvColors.FocusRing),
                shape = RoundedCornerShape(999.dp),
            ),
        ),
        glow = ClickableSurfaceDefaults.glow(
            focusedGlow = Glow(elevationColor = TvColors.FocusGlow, elevation = 10.dp),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

private fun TvTopDestination.icon(): ImageVector = when (this) {
    TvTopDestination.Home -> Icons.Rounded.Home
    TvTopDestination.Schedule -> Icons.Rounded.CalendarMonth
    TvTopDestination.Ranking -> Icons.Rounded.Leaderboard
    TvTopDestination.Search -> Icons.Rounded.Search
    TvTopDestination.Community -> Icons.Rounded.Groups
    TvTopDestination.Wallpaper -> Icons.Rounded.Wallpaper
    TvTopDestination.Profile -> Icons.Rounded.CollectionsBookmark
    TvTopDestination.Settings -> Icons.Rounded.Settings
}

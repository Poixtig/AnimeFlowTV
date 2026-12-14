package com.animeflow.tv.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.NavigationDrawer
import androidx.tv.material3.NavigationDrawerItem
import androidx.tv.material3.NavigationDrawerItemDefaults
import androidx.tv.material3.Text
import androidx.tv.material3.rememberDrawerState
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
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    var activeDestination by remember { mutableStateOf(TvTopDestination.Home) }
    val detailStack = remember { mutableStateListOf<Int>() }
    var activePlayback by remember { mutableStateOf<ActivePlaybackRequest?>(null) }
    var showSourcesOverlay by remember { mutableStateOf(false) }
    var showDownloadsOverlay by remember { mutableStateOf(false) }
    var showCompanionQrModal by remember { mutableStateOf(false) }
    var isDrawerFocused by remember { mutableStateOf(false) }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }

    val drawerFocusRequester = remember { FocusRequester() }
    val contentFocusRequester = remember { FocusRequester() }

    val railWidth by animateDpAsState(
        targetValue = if (isDrawerFocused || drawerState.currentValue == DrawerValue.Open) 210.dp else 72.dp,
        label = "drawerRailWidth",
    )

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
            showCompanionQrModal -> showCompanionQrModal = false
            detailStack.isNotEmpty() -> detailStack.removeAt(detailStack.lastIndex)
            !isDrawerFocused -> runCatching { drawerFocusRequester.requestFocus() }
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

    Box(modifier = Modifier.fillMaxSize()) {
        NavigationDrawer(
            drawerState = drawerState,
            modifier = Modifier
                .fillMaxSize()
                .background(TvColors.Background),
            drawerContent = {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(railWidth)
                        .background(TvColors.Surface)
                        .padding(horizontal = 10.dp, vertical = 27.dp)
                        .focusRequester(drawerFocusRequester)
                        .focusRestorer()
                        .focusGroup()
                        .onFocusChanged { state ->
                            isDrawerFocused = state.hasFocus
                            drawerState.setValue(
                                if (state.hasFocus) DrawerValue.Open else DrawerValue.Closed,
                            )
                        }
                        .focusProperties {
                            right = contentFocusRequester
                        },
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TvTopDestination.entries.forEach { destination ->
                        val selected = destination == activeDestination
                        NavigationDrawerItem(
                            selected = selected,
                            onClick = {
                                activeDestination = destination
                                runCatching { contentFocusRequester.requestFocus() }
                            },
                            leadingContent = {
                                Icon(
                                    imageVector = destination.icon(),
                                    contentDescription = destination.label,
                                )
                            },
                            colors = NavigationDrawerItemDefaults.colors(
                                contentColor = TvColors.TextSecondary,
                                focusedContainerColor = TvColors.Primary,
                                focusedContentColor = TvColors.OnPrimary,
                                selectedContainerColor = TvColors.PrimaryContainer,
                                selectedContentColor = TvColors.OnPrimaryContainer,
                            ),
                        ) {
                            if (isDrawerFocused || drawerState.currentValue == DrawerValue.Open) {
                                Text(
                                    text = destination.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(contentFocusRequester)
                    .focusRestorer()
                    .focusGroup()
                    .focusProperties {
                        left = drawerFocusRequester
                    },
            ) {
                when (activeDestination) {
                    TvTopDestination.Home -> HomeScreen(
                        onOpenDetail = openDetail,
                        onQuickPlay = launchPlayer,
                    )
                    TvTopDestination.Schedule -> ScheduleScreen(
                        onOpenDetail = openDetail,
                    )
                    TvTopDestination.Ranking -> RankingScreen(
                        onOpenDetail = openDetail,
                    )
                    TvTopDestination.Search -> SearchScreen(
                        onOpenDetail = openDetail,
                        onOpenCompanionQr = { showCompanionQrModal = true },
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
                    )
                }
            }
        }

        if (showCompanionQrModal) {
            val qrCloseFocusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { qrCloseFocusRequester.requestFocus() } }
            val lanUrl = remember { "http://${LanCompanionServer.resolveLanIpv4()}:${LanCompanionServer.DEFAULT_PORT}/search" }
            val qrBitmap = remember(lanUrl) { QrCodeGenerator.generateImageBitmap(lanUrl, sizePx = 320) }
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
                            contentDescription = "手机扫码协同二维码",
                            modifier = Modifier
                                .size(220.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    }
                    Column(
                        modifier = Modifier.width(360.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "手机扫码协同输入",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TvColors.TextPrimary,
                        )
                        Text(
                            text = lanUrl,
                            style = MaterialTheme.typography.titleMedium,
                            color = TvColors.AmberGold,
                        )
                        Text(
                            text = "扫码后可在手机端输入搜索词、上传 trace.moe 识番截图、发送弹幕或导入数据源规则，电视端秒级同步。",
                            style = MaterialTheme.typography.bodyLarge,
                            color = TvColors.TextSecondary,
                        )
                        TvActionChip(
                            label = "关闭窗口",
                            selected = true,
                            modifier = Modifier.focusRequester(qrCloseFocusRequester),
                            onClick = { showCompanionQrModal = false },
                        )
                    }
                }
            }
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

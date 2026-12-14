package com.animeflow.tv.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.animeflow.tv.core.network.DownloadProgress
import com.animeflow.tv.core.network.RulesMirror
import com.animeflow.tv.core.ui.components.TvActionChip
import com.animeflow.tv.core.ui.components.TvSettingRow
import com.animeflow.tv.core.ui.theme.TvColors
import com.animeflow.tv.core.ui.theme.TvOverscanContainer

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SettingsScreen(
    onOpenSources: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenLogsQr: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings

    TvOverscanContainer {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = "系统设置",
                style = MaterialTheme.typography.headlineMedium,
                color = TvColors.TextPrimary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = state.statusMessage ?: "左侧切换设置分类，右侧按确认键循环切换或执行操作",
                style = MaterialTheme.typography.bodyMedium,
                color = if (state.statusMessage != null) TvColors.AmberGold else TvColors.TextSecondary,
            )
            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                // Left category pane
                LazyColumn(
                    modifier = Modifier
                        .width(248.dp)
                        .fillMaxHeight()
                        .focusRestorer()
                        .focusGroup(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(SettingsCategory.entries, key = { it.name }) { category ->
                        TvActionChip(
                            label = category.label,
                            selected = state.selectedCategory == category,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { viewModel.selectCategory(category) },
                        )
                    }
                }

                // Right detail settings pane
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .focusRestorer()
                        .focusGroup(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Text(
                            text = state.selectedCategory.description,
                            style = MaterialTheme.typography.labelLarge,
                            color = TvColors.TextMuted,
                        )
                    }

                    when (state.selectedCategory) {
                        SettingsCategory.Playback -> {
                            item {
                                TvSettingRow(
                                    title = "默认播放内核",
                                    subtitle = "Media3/ExoPlayer 硬件兼容极佳；libmpv 支持高阶 Anime4K 着色器",
                                    trailingText = if (settings.playerEngine == "libmpv") "libmpv" else "Media3 (ExoPlayer)",
                                    onClick = { viewModel.cyclePlayerEngine() },
                                )
                            }
                            item {
                                TvSettingRow(
                                    title = "GPU 实时超分档位",
                                    subtitle = "内置原版 AMD FSR 1.0 与 Anime4K 着色器管线",
                                    trailingText = upscaleLabel(settings.upscalePreset),
                                    onClick = { viewModel.cycleUpscalePreset() },
                                )
                            }
                            item {
                                TvSettingRow(
                                    title = "播完自动连播下一集",
                                    subtitle = "剧集结束后自动切入下一话并上报 Bangumi 进度",
                                    trailingText = boolLabel(settings.autoNextEpisode),
                                    onClick = { viewModel.toggleAutoNext() },
                                )
                            }
                            item {
                                TvSettingRow(
                                    title = "底部迷你进度条",
                                    subtitle = "隐藏播放控制栏时在屏幕底缘显示微弱播放进度",
                                    trailingText = boolLabel(settings.showMiniProgressBar),
                                    onClick = { viewModel.toggleMiniProgress() },
                                )
                            }
                            item {
                                TvSettingRow(
                                    title = "播放页同看人数角标",
                                    subtitle = "在播放界面展示当前实时在线同看人数",
                                    trailingText = boolLabel(settings.showOnlineWatchersBadge),
                                    onClick = { viewModel.toggleWatchersBadge() },
                                )
                            }
                        }

                        SettingsCategory.Danmaku -> {
                            item {
                                TvSettingRow(
                                    title = "全局弹幕开关",
                                    subtitle = "默认聚合弹弹Play、Bilibili 与巴哈姆特弹幕源",
                                    trailingText = boolLabel(settings.danmakuEnabled),
                                    onClick = { viewModel.toggleDanmakuEnabled() },
                                )
                            }
                            item {
                                TvSettingRow(
                                    title = "弹幕字号",
                                    subtitle = "适配 3 米客厅观影距离",
                                    trailingText = "${settings.danmakuFontSizeSp} sp",
                                    onClick = { viewModel.cycleDanmakuFontSize() },
                                )
                            }
                            item {
                                TvSettingRow(
                                    title = "弹幕不透明度",
                                    subtitle = "调节弹幕与画面的对比度",
                                    trailingText = "${(settings.danmakuOpacity * 100).toInt()}%",
                                    onClick = { viewModel.cycleDanmakuOpacity() },
                                )
                            }
                            item {
                                TvSettingRow(
                                    title = "弹幕滚动速度",
                                    subtitle = "数值越高滚动越快",
                                    trailingText = "${settings.danmakuSpeed}x",
                                    onClick = { viewModel.cycleDanmakuSpeed() },
                                )
                            }
                            item {
                                TvSettingRow(
                                    title = "弹幕显示区域",
                                    subtitle = "限制弹幕占据屏幕顶部的最大比例",
                                    trailingText = "${(settings.danmakuAreaFraction * 100).toInt()}%",
                                    onClick = { viewModel.cycleDanmakuArea() },
                                )
                            }
                            item {
                                TvSettingRow(
                                    title = "弹幕简繁转换",
                                    subtitle = "内置轻量级简繁词库转换",
                                    trailingText = chineseModeLabel(settings.danmakuChineseMode),
                                    onClick = { viewModel.cycleDanmakuChineseMode() },
                                )
                            }
                            item {
                                TvSettingRow(
                                    title = "高密度防重叠模式",
                                    subtitle = "允许紧凑轨道排版以保留更多高能弹幕",
                                    trailingText = boolLabel(settings.danmakuDenseMode),
                                    onClick = { viewModel.toggleDanmakuDenseMode() },
                                )
                            }
                            item {
                                TvSettingRow(
                                    title = "AI 人物面部避让",
                                    subtitle = "使用 LiteRT 人物检测模型对弹幕应用避让遮罩",
                                    trailingText = boolLabel(settings.danmakuFaceAvoidance),
                                    onClick = { viewModel.toggleFaceAvoidance() },
                                )
                            }
                        }

                        SettingsCategory.SourcesAndStorage -> {
                            item {
                                TvSettingRow(
                                    title = "插件数据源管理中心",
                                    subtitle = "管理 XPath/JSONPath 规则、遥控器长按排序、官方仓库与扫码导入",
                                    trailingText = "进入 →",
                                    onClick = onOpenSources,
                                )
                            }
                            item {
                                TvSettingRow(
                                    title = "离线缓存队列管理",
                                    subtitle = "查看已缓存剧集、暂停/继续或清理本地离线任务",
                                    trailingText = "进入 →",
                                    onClick = onOpenDownloads,
                                )
                            }
                        }

                        SettingsCategory.Network -> {
                            item {
                                TvSettingRow(
                                    title = "规则与资源加速镜像",
                                    subtitle = "支持 GH-Proxy (.org/.com)、GHFast、GHProxy.net、KKGitHub、jsDelivr 与直连",
                                    trailingText = settings.rulesMirror.label,
                                    onClick = { viewModel.cycleRulesMirror() },
                                )
                            }
                            item {
                                TvSettingRow(
                                    title = "Cloudflare 优选 IP 加速",
                                    subtitle = "对 ligg.top 启用白名单优选 IP 与 DoH 智能解析",
                                    trailingText = boolLabel(settings.preferredFlowIpEnabled),
                                    onClick = { viewModel.togglePreferredFlowIp() },
                                )
                            }
                            item {
                                TvSettingRow(
                                    title = "ECH 加密图像路由",
                                    subtitle = "通过阿里 DoH + 共享 ECH 域名加速 lain.bgm.tv 封面加载",
                                    trailingText = boolLabel(settings.echEnabled),
                                    onClick = { viewModel.toggleEchEnabled() },
                                )
                            }
                        }

                        SettingsCategory.DisplayAndFonts -> {
                            item {
                                TvSettingRow(
                                    title = "水平安全边距 (Overscan)",
                                    subtitle = "防止老旧电视屏幕边缘裁切 UI 元素",
                                    trailingText = "${settings.overscanHorizontalDp} dp",
                                    onClick = { viewModel.cycleOverscanHorizontal() },
                                )
                            }
                            item {
                                TvSettingRow(
                                    title = "垂直安全边距 (Overscan)",
                                    subtitle = "上下边缘安全留白",
                                    trailingText = "${settings.overscanVerticalDp} dp",
                                    onClick = { viewModel.cycleOverscanVertical() },
                                )
                            }
                            item {
                                TvSettingRow(
                                    title = "刷新官方字体库目录",
                                    subtitle = "通过当前镜像拉取 openAnimeFlow/animeFlow-assets 字体清单",
                                    trailingText = if (state.isLoadingFonts) "加载中..." else "刷新 (${state.fonts.size})",
                                    onClick = { viewModel.loadFontCatalog() },
                                )
                            }
                            items(state.fonts, key = { it.id }) { font ->
                                TvSettingRow(
                                    title = font.name,
                                    subtitle = "作者：${font.author} · 字体族：${font.family}",
                                    trailingText = "${font.size / 1024} KB",
                                    onClick = { },
                                )
                            }
                        }

                        SettingsCategory.Updates -> {
                            item {
                                TvSettingRow(
                                    title = "扫码导出运行与崩溃日志",
                                    subtitle = "生成局域网二维码，手机扫码即可查看、复制或下载完整日志与崩溃堆栈",
                                    trailingText = "显示二维码 →",
                                    onClick = onOpenLogsQr,
                                )
                            }
                            item {
                                TvSettingRow(
                                    title = "清空历史诊断日志",
                                    subtitle = "清除内存运行日志与本地崩溃记录",
                                    trailingText = "清空",
                                    onClick = { viewModel.clearDiagnosticLogs() },
                                )
                            }
                            item {
                                TvSettingRow(
                                    title = "检查应用内更新",
                                    subtitle = "当前版本：v${state.currentVersion} (Build ${state.currentVersionCode}) · 固定签名可直接覆盖安装",
                                    trailingText = if (state.isCheckingUpdate) "检查中..." else "立即检查",
                                    onClick = { viewModel.checkAppUpdate() },
                                )
                            }

                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(TvColors.GlassSurface)
                                        .border(1.dp, TvColors.GlassHairline, RoundedCornerShape(16.dp))
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = "国内更新与下载镜像（失败时自动依次回退）",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TvColors.TextPrimary,
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.focusRestorer().focusGroup(),
                                    ) {
                                        items(RulesMirror.entries, key = { it.name }) { mirror ->
                                            TvActionChip(
                                                label = mirror.label,
                                                selected = settings.rulesMirror == mirror,
                                                onClick = { viewModel.selectRulesMirror(mirror) },
                                            )
                                        }
                                    }
                                }
                            }

                            state.latestRelease?.let { release ->
                                item {
                                    val progress = state.downloadProgress
                                    val apkAsset = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                                    val actionLabel = when {
                                        progress is DownloadProgress.Downloading -> "下载中 ${progress.percent}%"
                                        state.downloadedApkFile?.exists() == true -> "立即安装 (${release.tagName})"
                                        state.hasUpdateAvailable -> "下载并安装 ${release.tagName}"
                                        else -> "重新下载 ${release.tagName}"
                                    }
                                    val actionSubtitle = when (progress) {
                                        is DownloadProgress.Downloading ->
                                            "正在通过 ${progress.mirror.label} 下载：${formatMb(progress.bytesRead)} / ${formatMb(progress.totalBytes)}"
                                        is DownloadProgress.Ready ->
                                            "安装包已就绪（${progress.mirror.label}），按确认键拉起系统安装"
                                        is DownloadProgress.Error ->
                                            "上次下载失败：${progress.message}，按确认键重试"
                                        DownloadProgress.Idle ->
                                            if (apkAsset != null && apkAsset.size > 0L) {
                                                "安装包：${apkAsset.name} (${formatMb(apkAsset.size)}) · 镜像：${settings.rulesMirror.label}"
                                            } else {
                                                "安装包：AnimeFlowTV.apk · 镜像：${settings.rulesMirror.label}"
                                            }
                                    }

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(TvColors.GlassSurface)
                                            .border(1.dp, TvColors.GlassSpecularBorder, RoundedCornerShape(16.dp))
                                            .padding(20.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = if (state.hasUpdateAvailable) {
                                                "发现新版本：${release.name.ifBlank { release.tagName }}"
                                            } else {
                                                "当前已是最新版本：${release.tagName}"
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (state.hasUpdateAvailable) TvColors.AmberGold else TvColors.Primary,
                                        )
                                        if (release.body.isNotBlank()) {
                                            Text(
                                                text = release.body.take(450),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = TvColors.TextSecondary,
                                            )
                                        }
                                        TvSettingRow(
                                            title = actionLabel,
                                            subtitle = actionSubtitle,
                                            trailingText = if (progress is DownloadProgress.Downloading) "${progress.percent}%" else "执行 →",
                                            onClick = { viewModel.downloadAndInstallUpdate() },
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
}

private fun formatMb(bytes: Long): String {
    if (bytes <= 0L) return "未知大小"
    return String.format("%.1f MB", bytes / (1024f * 1024f))
}

private fun boolLabel(enabled: Boolean): String = if (enabled) "已开启" else "已关闭"

private fun upscaleLabel(preset: String): String = when (preset) {
    "low_power" -> "省电 (FSR 1.0)"
    "lightweight" -> "轻量 (Anime4K CNN S)"
    "efficiency" -> "效率 (Anime4K Fast)"
    "quality" -> "质量 (Anime4K HQ)"
    else -> "关闭"
}

private fun chineseModeLabel(mode: String): String = when (mode) {
    "s2t" -> "简体 → 繁体"
    "t2s" -> "繁体 → 简体"
    else -> "保持原文"
}

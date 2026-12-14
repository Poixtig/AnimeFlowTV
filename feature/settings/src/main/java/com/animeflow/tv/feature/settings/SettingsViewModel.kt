package com.animeflow.tv.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.animeflow.tv.core.database.AppSettingsSnapshot
import com.animeflow.tv.core.model.AppLogBuffer
import com.animeflow.tv.core.database.AppSettingsStore
import com.animeflow.tv.core.model.FontItem
import com.animeflow.tv.core.model.GithubRelease
import com.animeflow.tv.core.network.AppUpdateManager
import com.animeflow.tv.core.network.DownloadProgress
import com.animeflow.tv.core.network.NetworkEndpoints
import com.animeflow.tv.core.network.RulesMirror
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import javax.inject.Inject
import javax.inject.Named

enum class SettingsCategory(val label: String, val description: String) {
    Playback("播放与超分", "播放内核、FSR 1.0 / Anime4K 着色器、连播"),
    Danmaku("弹幕与避让", "字号、透明度、简繁转换、AI 人物避让"),
    SourcesAndStorage("数据源与缓存", "插件规则库、排序管理与离线下载"),
    Network("网络与镜像", "规则/资源镜像源、优选 IP、ECH 路由"),
    DisplayAndFonts("画面与字体", "TV 安全边距 Overscan 与官方字体目录"),
    Updates("更新与关于", "应用内检查更新、国内多镜像加速与一键安装"),
}

data class SettingsExtrasState(
    val selectedCategory: SettingsCategory = SettingsCategory.Playback,
    val fonts: List<FontItem> = emptyList(),
    val isLoadingFonts: Boolean = false,
    val currentVersion: String = "",
    val currentVersionCode: Long = 0L,
    val latestRelease: GithubRelease? = null,
    val hasUpdateAvailable: Boolean = false,
    val checkedViaMirror: RulesMirror? = null,
    val isCheckingUpdate: Boolean = false,
    val downloadProgress: DownloadProgress = DownloadProgress.Idle,
    val downloadedApkFile: File? = null,
    val statusMessage: String? = null,
)

data class SettingsUiState(
    val settings: AppSettingsSnapshot = AppSettingsSnapshot(),
    val selectedCategory: SettingsCategory = SettingsCategory.Playback,
    val fonts: List<FontItem> = emptyList(),
    val isLoadingFonts: Boolean = false,
    val currentVersion: String = "",
    val currentVersionCode: Long = 0L,
    val latestRelease: GithubRelease? = null,
    val hasUpdateAvailable: Boolean = false,
    val checkedViaMirror: RulesMirror? = null,
    val isCheckingUpdate: Boolean = false,
    val downloadProgress: DownloadProgress = DownloadProgress.Idle,
    val downloadedApkFile: File? = null,
    val statusMessage: String? = null,
)

private val ENGINE_OPTIONS = listOf("media3", "libmpv")
private val UPSCALE_OPTIONS = listOf("off", "low_power", "lightweight", "efficiency", "quality")
private val CHINESE_MODE_OPTIONS = listOf("none", "s2t", "t2s")
private val DANMAKU_FONT_SIZES = listOf(16, 18, 20, 22, 24, 28)
private val DANMAKU_OPACITIES = listOf(0.5f, 0.7f, 0.85f, 1.0f)
private val DANMAKU_SPEEDS = listOf(0.75f, 1.0f, 1.25f, 1.5f)
private val DANMAKU_AREAS = listOf(0.25f, 0.5f, 0.75f, 1.0f)
private val OVERSCAN_H_OPTIONS = listOf(24, 36, 48, 60)
private val OVERSCAN_V_OPTIONS = listOf(16, 20, 27, 36)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsStore: AppSettingsStore,
    private val updateManager: AppUpdateManager,
    @Named("refresh") private val httpClient: OkHttpClient,
    private val json: Json,
) : ViewModel() {

    private val extras = MutableStateFlow(
        SettingsExtrasState(
            currentVersion = updateManager.getCurrentVersionName(),
            currentVersionCode = updateManager.getCurrentVersionCode(),
        ),
    )

    private var downloadJob: Job? = null

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsStore.settings,
        extras,
    ) { snapshot, extra ->
        SettingsUiState(
            settings = snapshot,
            selectedCategory = extra.selectedCategory,
            fonts = extra.fonts,
            isLoadingFonts = extra.isLoadingFonts,
            currentVersion = extra.currentVersion,
            currentVersionCode = extra.currentVersionCode,
            latestRelease = extra.latestRelease,
            hasUpdateAvailable = extra.hasUpdateAvailable,
            checkedViaMirror = extra.checkedViaMirror,
            isCheckingUpdate = extra.isCheckingUpdate,
            downloadProgress = extra.downloadProgress,
            downloadedApkFile = extra.downloadedApkFile,
            statusMessage = extra.statusMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState(
            currentVersion = updateManager.getCurrentVersionName(),
            currentVersionCode = updateManager.getCurrentVersionCode(),
        ),
    )

    fun clearDiagnosticLogs() {
        AppLogBuffer.clear()
        extras.value = extras.value.copy(statusMessage = "运行与崩溃日志已清空")
    }

    fun selectCategory(category: SettingsCategory) {
        extras.value = extras.value.copy(selectedCategory = category, statusMessage = null)
        if (category == SettingsCategory.DisplayAndFonts && extras.value.fonts.isEmpty()) {
            loadFontCatalog()
        }
    }

    fun cyclePlayerEngine() = updateSetting { prefs ->
        val next = nextInCycle(uiState.value.settings.playerEngine, ENGINE_OPTIONS)
        prefs[AppSettingsStore.KEY_PLAYER_ENGINE] = next
    }

    fun cycleUpscalePreset() = updateSetting { prefs ->
        val next = nextInCycle(uiState.value.settings.upscalePreset, UPSCALE_OPTIONS)
        prefs[AppSettingsStore.KEY_UPSCALE_PRESET] = next
    }

    fun toggleAutoNext() = updateSetting { prefs ->
        prefs[AppSettingsStore.KEY_AUTO_NEXT] = !uiState.value.settings.autoNextEpisode
    }

    fun toggleMiniProgress() = updateSetting { prefs ->
        prefs[AppSettingsStore.KEY_MINI_PROGRESS] = !uiState.value.settings.showMiniProgressBar
    }

    fun toggleWatchersBadge() = updateSetting { prefs ->
        prefs[AppSettingsStore.KEY_WATCHERS_BADGE] = !uiState.value.settings.showOnlineWatchersBadge
    }

    fun toggleDanmakuEnabled() = updateSetting { prefs ->
        prefs[AppSettingsStore.KEY_DANMAKU_ENABLED] = !uiState.value.settings.danmakuEnabled
    }

    fun cycleDanmakuFontSize() = updateSetting { prefs ->
        val next = nextInCycle(uiState.value.settings.danmakuFontSizeSp, DANMAKU_FONT_SIZES)
        prefs[AppSettingsStore.KEY_DANMAKU_FONT_SIZE] = next
    }

    fun cycleDanmakuOpacity() = updateSetting { prefs ->
        val next = nextInCycle(uiState.value.settings.danmakuOpacity, DANMAKU_OPACITIES)
        prefs[AppSettingsStore.KEY_DANMAKU_OPACITY] = next
    }

    fun cycleDanmakuSpeed() = updateSetting { prefs ->
        val next = nextInCycle(uiState.value.settings.danmakuSpeed, DANMAKU_SPEEDS)
        prefs[AppSettingsStore.KEY_DANMAKU_SPEED] = next
    }

    fun cycleDanmakuArea() = updateSetting { prefs ->
        val next = nextInCycle(uiState.value.settings.danmakuAreaFraction, DANMAKU_AREAS)
        prefs[AppSettingsStore.KEY_DANMAKU_AREA] = next
    }

    fun toggleDanmakuDenseMode() = updateSetting { prefs ->
        prefs[AppSettingsStore.KEY_DANMAKU_DENSE] = !uiState.value.settings.danmakuDenseMode
    }

    fun cycleDanmakuChineseMode() = updateSetting { prefs ->
        val next = nextInCycle(uiState.value.settings.danmakuChineseMode, CHINESE_MODE_OPTIONS)
        prefs[AppSettingsStore.KEY_DANMAKU_CHINESE] = next
    }

    fun toggleFaceAvoidance() = updateSetting { prefs ->
        prefs[AppSettingsStore.KEY_DANMAKU_FACE_AVOID] = !uiState.value.settings.danmakuFaceAvoidance
    }

    fun cycleRulesMirror() = updateSetting { prefs ->
        val next = nextInCycle(uiState.value.settings.rulesMirror, RulesMirror.entries)
        prefs[AppSettingsStore.KEY_RULES_MIRROR] = next.name
    }

    fun selectRulesMirror(mirror: RulesMirror) = updateSetting { prefs ->
        prefs[AppSettingsStore.KEY_RULES_MIRROR] = mirror.name
    }

    fun togglePreferredFlowIp() = updateSetting { prefs ->
        prefs[AppSettingsStore.KEY_PREFERRED_IP_ENABLED] = !uiState.value.settings.preferredFlowIpEnabled
    }

    fun toggleEchEnabled() = updateSetting { prefs ->
        prefs[AppSettingsStore.KEY_ECH_ENABLED] = !uiState.value.settings.echEnabled
    }

    fun cycleOverscanHorizontal() = updateSetting { prefs ->
        val next = nextInCycle(uiState.value.settings.overscanHorizontalDp, OVERSCAN_H_OPTIONS)
        prefs[AppSettingsStore.KEY_OVERSCAN_H] = next
    }

    fun cycleOverscanVertical() = updateSetting { prefs ->
        val next = nextInCycle(uiState.value.settings.overscanVerticalDp, OVERSCAN_V_OPTIONS)
        prefs[AppSettingsStore.KEY_OVERSCAN_V] = next
    }

    fun loadFontCatalog() {
        viewModelScope.launch {
            extras.value = extras.value.copy(isLoadingFonts = true, statusMessage = null)
            val mirror = uiState.value.settings.rulesMirror
            val url = mirror.resolveUrl("${NetworkEndpoints.FONT_REPO_BASE}/index.json")
            val fetched = withContext(Dispatchers.IO) {
                runCatching {
                    val req = Request.Builder().url(url).build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use emptyList()
                        val body = resp.body?.string().orEmpty()
                        json.decodeFromString(ListSerializer(FontItem.serializer()), body)
                    }
                }.getOrDefault(emptyList())
            }
            extras.value = extras.value.copy(
                fonts = fetched,
                isLoadingFonts = false,
                statusMessage = if (fetched.isEmpty()) "字体仓库拉取失败，可尝试切换镜像源" else "已加载 ${fetched.size} 款官方字体",
            )
        }
    }

    fun checkAppUpdate() {
        if (extras.value.isCheckingUpdate) return
        viewModelScope.launch {
            val preferred = uiState.value.settings.rulesMirror
            extras.value = extras.value.copy(
                isCheckingUpdate = true,
                statusMessage = "正在通过 ${preferred.label} 检查更新...",
            )
            val result = updateManager.checkLatestRelease(preferred)
            result.fold(
                onSuccess = { checked ->
                    extras.value = extras.value.copy(
                        latestRelease = checked.release,
                        hasUpdateAvailable = checked.hasUpdate,
                        checkedViaMirror = checked.usedMirror,
                        isCheckingUpdate = false,
                        statusMessage = if (checked.hasUpdate) {
                            "发现新版本 ${checked.release.tagName}（来源：${checked.usedMirror.label}）"
                        } else {
                            "当前已是最新版本 v${checked.currentVersion}（已校验：${checked.usedMirror.label}）"
                        },
                    )
                },
                onFailure = { err ->
                    extras.value = extras.value.copy(
                        isCheckingUpdate = false,
                        statusMessage = "检查更新失败：${err.message ?: "请检查网络或切换镜像"}",
                    )
                },
            )
        }
    }

    fun downloadAndInstallUpdate() {
        val release = extras.value.latestRelease ?: return
        if (extras.value.downloadProgress is DownloadProgress.Downloading) return

        val readyFile = extras.value.downloadedApkFile
        if (readyFile != null && readyFile.exists()) {
            triggerInstall(readyFile)
            return
        }

        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            val preferred = uiState.value.settings.rulesMirror
            updateManager.downloadApk(release, preferred).collect { progress ->
                when (progress) {
                    DownloadProgress.Idle -> Unit
                    is DownloadProgress.Downloading -> {
                        extras.value = extras.value.copy(
                            downloadProgress = progress,
                            statusMessage = "正在通过 ${progress.mirror.label} 下载安装包：${progress.percent}%",
                        )
                    }
                    is DownloadProgress.Ready -> {
                        extras.value = extras.value.copy(
                            downloadProgress = progress,
                            downloadedApkFile = progress.file,
                            statusMessage = "下载完成（${progress.mirror.label}），正在拉起系统安装器...",
                        )
                        triggerInstall(progress.file)
                    }
                    is DownloadProgress.Error -> {
                        extras.value = extras.value.copy(
                            downloadProgress = progress,
                            statusMessage = "下载失败：${progress.message}",
                        )
                    }
                }
            }
        }
    }

    private fun triggerInstall(file: File) {
        updateManager.installApk(file).onFailure { err ->
            extras.value = extras.value.copy(
                statusMessage = err.message ?: "无法拉起系统安装器",
            )
        }
    }

    private fun updateSetting(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        viewModelScope.launch {
            settingsStore.update(block)
        }
    }

    private fun <T> nextInCycle(current: T, options: List<T>): T {
        val idx = options.indexOf(current)
        return if (idx < 0) options.first() else options[(idx + 1) % options.size]
    }
}

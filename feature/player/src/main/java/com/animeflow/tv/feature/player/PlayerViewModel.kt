package com.animeflow.tv.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.animeflow.tv.core.danmaku.DanmakuConfig
import com.animeflow.tv.core.danmaku.FaceMaskRect
import com.animeflow.tv.core.database.PlayHistoryDao
import com.animeflow.tv.core.database.SourceRuleDao
import com.animeflow.tv.core.model.BgmEpisode
import com.animeflow.tv.core.model.BgmSubject
import com.animeflow.tv.core.model.CrawlConfigItem
import com.animeflow.tv.core.model.DanmakuItem
import com.animeflow.tv.core.model.EpisodeResourceLine
import com.animeflow.tv.core.model.SendDanmakuRequest
import com.animeflow.tv.core.network.AnimeFlowService
import com.animeflow.tv.core.player.AnimePlayerFactory
import com.animeflow.tv.core.player.AnimeVideoPlayer
import com.animeflow.tv.core.player.AspectRatioMode
import com.animeflow.tv.core.player.PlaybackProgressTracker
import com.animeflow.tv.core.player.PlayerEngineType
import com.animeflow.tv.core.player.PlayerPlaybackState
import com.animeflow.tv.core.player.UpscalerPreset
import com.animeflow.tv.core.scraper.HeadlessWebViewSniffer
import com.animeflow.tv.core.scraper.RuleEngine
import com.animeflow.tv.core.scraper.SourceWeightRanker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import javax.inject.Inject

enum class PlayerMenuSection(val label: String) {
    EPISODES("选集"),
    SOURCES("换源 / 线路"),
    DANMAKU("弹幕与避让"),
    UPSCALER("超分与内核"),
    SPEED_ASPECT("倍速与画面"),
}

data class PlayerUiState(
    val subjectId: Int = 0,
    val subjectTitle: String = "",
    val coverUrl: String = "",
    val episodes: List<BgmEpisode> = emptyList(),
    val currentEpisodeId: Int = 0,
    val currentEpisodeSort: Int = 1,
    val sourceNames: List<String> = emptyList(),
    val activeSourceName: String = "",
    val lines: List<EpisodeResourceLine> = emptyList(),
    val activeLineIndex: Int = 0,
    val resolvedStreamUrl: String? = null,
    val statusMessage: String = "正在解析播放地址...",
    val danmakuList: List<DanmakuItem> = emptyList(),
    val danmakuConfig: DanmakuConfig = DanmakuConfig(),
    val faceMasks: List<FaceMaskRect> = emptyList(),
    val playback: PlayerPlaybackState = PlayerPlaybackState(),
    val isOsdVisible: Boolean = true,
    val isMenuOpen: Boolean = false,
    val activeMenuSection: PlayerMenuSection = PlayerMenuSection.EPISODES,
)

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val service: AnimeFlowService,
    private val sourceRuleDao: SourceRuleDao,
    private val playHistoryDao: PlayHistoryDao,
    private val ruleEngine: RuleEngine,
    private val sniffer: HeadlessWebViewSniffer,
    private val playerFactory: AnimePlayerFactory,
    private val progressTracker: PlaybackProgressTracker,
    private val json: Json,
) : ViewModel() {

    private var player: AnimeVideoPlayer = playerFactory.create(PlayerEngineType.MEDIA3)
    val activePlayer: AnimeVideoPlayer get() = player

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var cachedRules: List<CrawlConfigItem> = emptyList()
    private var currentSubject: BgmSubject? = null

    init {
        observePlayerState()
    }

    private fun observePlayerState() {
        viewModelScope.launch {
            player.state.collect { playbackState ->
                _uiState.update { it.copy(playback = playbackState) }
                val s = _uiState.value
                if (s.subjectId > 0 && playbackState.positionMs > 0) {
                    progressTracker.onProgressTick(
                        subjectId = s.subjectId,
                        subjectName = s.subjectTitle,
                        cover = s.coverUrl,
                        episodeId = s.currentEpisodeId,
                        episodeSort = s.currentEpisodeSort,
                        positionMs = playbackState.positionMs,
                        durationMs = playbackState.durationMs,
                    )
                }
            }
        }
    }

    fun startPlayback(subjectId: Int, episodeId: Int, episodeSort: Int) {
        if (subjectId <= 0) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    subjectId = subjectId,
                    currentEpisodeId = episodeId,
                    currentEpisodeSort = episodeSort.coerceAtLeast(1),
                    statusMessage = "正在加载番剧信息与弹幕...",
                )
            }

            val subject = runCatching { service.getSubjectDetail(subjectId).data }.getOrNull()
            currentSubject = subject
            val episodes = runCatching { service.getSubjectEpisodes(subjectId).data?.data.orEmpty() }
                .getOrDefault(emptyList())
                .sortedBy { it.sort }
            val resolvedEp = episodes.firstOrNull { it.id == episodeId }
                ?: episodes.firstOrNull { it.sort.toInt() == episodeSort }
                ?: episodes.firstOrNull()

            val history = playHistoryDao.getBySubjectId(subjectId)
            val resumePosMs = if (history != null && history.episodeSort == (resolvedEp?.sort?.toInt() ?: episodeSort)) {
                history.positionSeconds * 1000L
            } else {
                0L
            }

            _uiState.update {
                it.copy(
                    subjectTitle = subject?.displayTitle ?: "番剧 #$subjectId",
                    coverUrl = subject?.images?.bestPoster.orEmpty(),
                    episodes = episodes,
                    currentEpisodeId = resolvedEp?.id ?: episodeId,
                    currentEpisodeSort = resolvedEp?.sort?.toInt() ?: episodeSort.coerceAtLeast(1),
                )
            }

            loadDanmaku(subjectId, resolvedEp?.id ?: episodeId)
            resolveAndPlayFromRules(
                queryTitles = listOfNotNull(subject?.displayTitle, subject?.name).filter { it.isNotBlank() },
                targetEpisodeSort = resolvedEp?.sort?.toInt() ?: episodeSort.coerceAtLeast(1),
                startPositionMs = resumePosMs,
            )
        }
    }

    private suspend fun loadDanmaku(subjectId: Int, episodeId: Int) {
        if (episodeId <= 0) return
        val comments = runCatching {
            service.getMergedDanmaku(subjectId = subjectId, episodeId = episodeId).data?.comments.orEmpty()
        }.getOrDefault(emptyList())
        val parsed = comments.mapNotNull { DanmakuItem.fromRaw(it.m, it.p) }
            .sortedBy { it.timeSeconds }
        _uiState.update { it.copy(danmakuList = parsed) }
    }

    private suspend fun resolveAndPlayFromRules(
        queryTitles: List<String>,
        targetEpisodeSort: Int,
        startPositionMs: Long,
    ) {
        val entities = sourceRuleDao.getEnabledOrdered()
        cachedRules = entities.mapNotNull { entity ->
            runCatching { json.decodeFromString(CrawlConfigItem.serializer(), entity.rawJson) }.getOrNull()
        }
        _uiState.update { it.copy(sourceNames = cachedRules.map { r -> r.name }) }

        if (cachedRules.isEmpty()) {
            _uiState.update {
                it.copy(statusMessage = "尚未导入数据源规则，请前往「设置 → 数据源管理」扫码导入")
            }
            return
        }

        val keyword = queryTitles.firstOrNull().orEmpty()
        for (rule in cachedRules) {
            _uiState.update { it.copy(activeSourceName = rule.name, statusMessage = "正在检索源：${rule.name}...") }
            val candidates = runCatching { ruleEngine.search(keyword, rule) }.getOrDefault(emptyList())
            val best = SourceWeightRanker.rankMatches(queryTitles, candidates).firstOrNull() ?: continue
            val lines = runCatching { ruleEngine.fetchChapters(best.link, rule) }.getOrDefault(emptyList())
            if (lines.isEmpty()) continue

            _uiState.update { it.copy(lines = lines, activeLineIndex = 0) }
            val targetEp = lines.first().episodes.firstOrNull { it.episodeSort == targetEpisodeSort }
                ?: lines.first().episodes.firstOrNull()
                ?: continue

            sniffAndStart(targetEp.link, rule.baseUrl, startPositionMs)
            return
        }

        _uiState.update { it.copy(statusMessage = "所有已启用数据源均未匹配到可播放剧集，按菜单键切换源或线路") }
    }

    private suspend fun sniffAndStart(episodePageUrl: String, referer: String, startPositionMs: Long) {
        _uiState.update { it.copy(statusMessage = "正在嗅探高清视频流...") }
        val directUrl = if (episodePageUrl.endsWith(".m3u8", ignoreCase = true) ||
            episodePageUrl.endsWith(".mp4", ignoreCase = true)
        ) {
            episodePageUrl to mapOf("Referer" to referer)
        } else {
            val sniffed = sniffer.sniff(episodePageUrl, timeoutMs = 15_000L)
            if (sniffed != null) {
                sniffed.videoUrl to (sniffed.headers + ("Referer" to referer))
            } else {
                null
            }
        }

        if (directUrl == null) {
            _uiState.update { it.copy(statusMessage = "视频流嗅探超时，请按菜单键切换其他线路") }
            return
        }

        _uiState.update {
            it.copy(
                resolvedStreamUrl = directUrl.first,
                statusMessage = "",
            )
        }
        player.prepare(
            url = directUrl.first,
            headers = directUrl.second,
            startPositionMs = startPositionMs,
            autoPlay = true,
        )
    }

    fun selectEpisode(episode: BgmEpisode) {
        _uiState.update { it.copy(isMenuOpen = false) }
        startPlayback(_uiState.value.subjectId, episode.id, episode.sort.toInt())
    }

    fun playNextEpisode() {
        val s = _uiState.value
        val next = s.episodes.firstOrNull { it.sort.toInt() > s.currentEpisodeSort } ?: return
        selectEpisode(next)
    }

    fun playPreviousEpisode() {
        val s = _uiState.value
        val prev = s.episodes.lastOrNull { it.sort.toInt() < s.currentEpisodeSort } ?: return
        selectEpisode(prev)
    }

    fun selectLine(lineIndex: Int) {
        val s = _uiState.value
        val line = s.lines.getOrNull(lineIndex) ?: return
        val ep = line.episodes.firstOrNull { it.episodeSort == s.currentEpisodeSort }
            ?: line.episodes.firstOrNull()
            ?: return
        _uiState.update { it.copy(activeLineIndex = lineIndex, isMenuOpen = false) }
        viewModelScope.launch {
            sniffAndStart(ep.link, referer = "", startPositionMs = s.playback.positionMs)
        }
    }

    fun togglePlayPause() = player.togglePlayPause()
    fun seekBy(deltaMs: Long) = player.seekBy(deltaMs)
    fun setSpeed(speed: Float) = player.setPlaybackSpeed(speed)
    fun setAspectMode(mode: AspectRatioMode) = player.setAspectMode(mode)
    fun setUpscalerPreset(preset: UpscalerPreset) = player.setUpscalerPreset(preset)

    fun switchEngine(engineType: PlayerEngineType) {
        if (engineType == _uiState.value.playback.engineType) return
        val pos = _uiState.value.playback.positionMs
        val url = _uiState.value.resolvedStreamUrl
        player.release()
        player = playerFactory.create(engineType)
        observePlayerState()
        if (!url.isNullOrBlank()) {
            player.prepare(url, startPositionMs = pos, autoPlay = true)
        }
    }

    fun updateDanmakuConfig(transform: (DanmakuConfig) -> DanmakuConfig) {
        _uiState.update { it.copy(danmakuConfig = transform(it.danmakuConfig)) }
    }

    fun sendDanmaku(text: String, type: Int = 1, colorRgb24: Int = 0xFFFFFF) {
        val s = _uiState.value
        if (text.isBlank() || s.subjectId <= 0 || s.currentEpisodeId <= 0) return
        val timeSec = s.playback.positionMs / 1000.0
        val cleanColor = colorRgb24 and 0xFFFFFF
        viewModelScope.launch {
            val localItem = DanmakuItem(
                message = text,
                timeSeconds = timeSec,
                type = type,
                colorArgb = (0xFF shl 24) or cleanColor,
                source = "Local",
            )
            _uiState.update { it.copy(danmakuList = (it.danmakuList + localItem).sortedBy { d -> d.timeSeconds }) }
            runCatching {
                service.sendDanmaku(
                    SendDanmakuRequest(
                        subjectId = s.subjectId,
                        episodeId = s.currentEpisodeId,
                        comment = text,
                        time = timeSec,
                        type = type,
                        color = cleanColor,
                    ),
                )
            }
        }
    }

    fun setOsdVisible(visible: Boolean) {
        _uiState.update { it.copy(isOsdVisible = visible) }
    }

    fun toggleMenu(open: Boolean? = null) {
        _uiState.update { state ->
            val next = open ?: !state.isMenuOpen
            state.copy(isMenuOpen = next, isOsdVisible = if (next) true else state.isOsdVisible)
        }
    }

    fun selectMenuSection(section: PlayerMenuSection) {
        _uiState.update { it.copy(activeMenuSection = section) }
    }

    override fun onCleared() {
        player.release()
        super.onCleared()
    }
}

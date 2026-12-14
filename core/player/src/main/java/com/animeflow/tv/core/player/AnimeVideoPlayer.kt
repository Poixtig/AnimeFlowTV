package com.animeflow.tv.core.player

import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.StateFlow

enum class PlayerEngineType(val label: String) {
    MEDIA3("Media3 / ExoPlayer（推荐）"),
    LIBMPV("libmpv（进阶 GLSL）"),
}

enum class UpscalerPreset(val label: String) {
    OFF("关闭超分"),
    FSR_1_0("AMD FSR 1.0（低功耗）"),
    ANIME4K_LIGHT("Anime4K 轻量档 (CNN S)"),
    ANIME4K_EFFICIENCY("Anime4K 效率档 (CNN M)"),
    ANIME4K_QUALITY("Anime4K 质量档 (CNN VL)"),
}

enum class AspectRatioMode(val label: String) {
    FIT("自适应"),
    FILL("铺满裁剪"),
    RATIO_16_9("16:9 宽屏"),
    RATIO_4_3("4:3 经典"),
}

data class PlayerPlaybackState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val aspectMode: AspectRatioMode = AspectRatioMode.FIT,
    val upscalerPreset: UpscalerPreset = UpscalerPreset.OFF,
    val engineType: PlayerEngineType = PlayerEngineType.MEDIA3,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val errorMessage: String? = null,
)

/**
 * Unified TV video player abstraction supporting Media3/ExoPlayer and libmpv engines.
 */
interface AnimeVideoPlayer {
    val state: StateFlow<PlayerPlaybackState>
    val exoPlayerOrNull: ExoPlayer?

    fun prepare(
        url: String,
        headers: Map<String, String> = emptyMap(),
        startPositionMs: Long = 0L,
        autoPlay: Boolean = true,
    )

    fun play()
    fun pause()
    fun togglePlayPause()
    fun seekTo(positionMs: Long)
    fun seekBy(deltaMs: Long)
    fun setPlaybackSpeed(speed: Float)
    fun setAspectMode(mode: AspectRatioMode)
    fun setUpscalerPreset(preset: UpscalerPreset)
    fun release()
}

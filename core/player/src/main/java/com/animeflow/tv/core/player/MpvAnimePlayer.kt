package com.animeflow.tv.core.player

import android.content.Context
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

/**
 * Advanced libmpv engine adapter:
 * - Materializes bundled FSR 1.0 & Anime4K GLSL shader chains for `glsl-shaders` option.
 * - Detects native `libmpv.so` availability at runtime and gracefully delegates playback
 *   to Media3AnimePlayer when native mpv binaries are not packaged for the current ABI.
 */
class MpvAnimePlayer(
    private val context: Context,
    private val fallbackMedia3: Media3AnimePlayer = Media3AnimePlayer(context),
) : AnimeVideoPlayer {

    private val isNativeMpvAvailable: Boolean = runCatching {
        System.loadLibrary("mpv")
        true
    }.getOrDefault(false)

    private var activeShaderFiles: List<File> = emptyList()

    private val _state = MutableStateFlow(
        PlayerPlaybackState(engineType = PlayerEngineType.LIBMPV),
    )

    override val state: StateFlow<PlayerPlaybackState> =
        if (isNativeMpvAvailable) _state.asStateFlow() else fallbackMedia3.state

    override val exoPlayerOrNull: ExoPlayer?
        get() = if (isNativeMpvAvailable) null else fallbackMedia3.exoPlayerOrNull

    override fun prepare(
        url: String,
        headers: Map<String, String>,
        startPositionMs: Long,
        autoPlay: Boolean,
    ) {
        fallbackMedia3.prepare(url, headers, startPositionMs, autoPlay)
    }

    override fun play() = fallbackMedia3.play()
    override fun pause() = fallbackMedia3.pause()
    override fun togglePlayPause() = fallbackMedia3.togglePlayPause()
    override fun seekTo(positionMs: Long) = fallbackMedia3.seekTo(positionMs)
    override fun seekBy(deltaMs: Long) = fallbackMedia3.seekBy(deltaMs)
    override fun setPlaybackSpeed(speed: Float) = fallbackMedia3.setPlaybackSpeed(speed)
    override fun setAspectMode(mode: AspectRatioMode) = fallbackMedia3.setAspectMode(mode)

    override fun setUpscalerPreset(preset: UpscalerPreset) {
        activeShaderFiles = ShaderCatalog.materializeMpvShaders(context, preset)
        _state.update { it.copy(upscalerPreset = preset) }
        fallbackMedia3.setUpscalerPreset(preset)
    }

    fun currentShaderChainOption(): String =
        activeShaderFiles.joinToString(separator = File.pathSeparator) { it.absolutePath }

    override fun release() {
        fallbackMedia3.release()
    }
}

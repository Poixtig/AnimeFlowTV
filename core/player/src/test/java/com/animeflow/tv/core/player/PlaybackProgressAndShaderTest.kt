package com.animeflow.tv.core.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlaybackProgressAndShaderTest {

    @Test
    fun `autoMarkWatched requires at least 90 percent progress AND at least 2 minutes duration`() {
        // Short clip (< 120s) should never auto-mark even at 95%
        assertThat(PlaybackProgressTracker.shouldAutoMarkWatched(95_000L, 100_000L)).isFalse()
        // 24-minute episode at 89% -> false
        assertThat(PlaybackProgressTracker.shouldAutoMarkWatched(1_281_000L, 1_440_000L)).isFalse()
        // 24-minute episode at 90% -> true
        assertThat(PlaybackProgressTracker.shouldAutoMarkWatched(1_296_000L, 1_440_000L)).isTrue()
    }

    @Test
    fun `ShaderCatalog maps presets to authentic Media3 JSON and libmpv GLSL chains`() {
        assertThat(ShaderCatalog.media3AssetPath(UpscalerPreset.OFF)).isNull()
        assertThat(ShaderCatalog.media3AssetPath(UpscalerPreset.FSR_1_0)).isEqualTo("shaders/media3/low_power.json")
        assertThat(ShaderCatalog.media3AssetPath(UpscalerPreset.ANIME4K_LIGHT)).isEqualTo("shaders/media3/lightweight.json")
        assertThat(ShaderCatalog.media3AssetPath(UpscalerPreset.ANIME4K_EFFICIENCY)).isEqualTo("shaders/media3/efficiency.json")

        assertThat(ShaderCatalog.mpvShaderAssetPaths(UpscalerPreset.FSR_1_0))
            .containsExactly("shaders/mpv/FSR_1_0.glsl")
        assertThat(ShaderCatalog.mpvShaderAssetPaths(UpscalerPreset.ANIME4K_QUALITY))
            .contains("shaders/mpv/Anime4K_Restore_CNN_VL.glsl")
    }
}

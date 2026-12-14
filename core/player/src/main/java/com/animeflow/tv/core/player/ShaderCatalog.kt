package com.animeflow.tv.core.player

import android.content.Context
import java.io.File

/**
 * Maps AnimeFlow upscaler presets to the authentic bundled Media3 JSON passes and libmpv GLSL chains
 * imported verbatim from openAnimeFlow/AnimeFlow.
 */
object ShaderCatalog {

    fun media3AssetPath(preset: UpscalerPreset): String? = when (preset) {
        UpscalerPreset.OFF -> null
        UpscalerPreset.FSR_1_0 -> "shaders/media3/low_power.json"
        UpscalerPreset.ANIME4K_LIGHT -> "shaders/media3/lightweight.json"
        UpscalerPreset.ANIME4K_EFFICIENCY -> "shaders/media3/efficiency.json"
        UpscalerPreset.ANIME4K_QUALITY -> "shaders/media3/efficiency.json"
    }

    fun mpvShaderAssetPaths(preset: UpscalerPreset): List<String> = when (preset) {
        UpscalerPreset.OFF -> emptyList()
        UpscalerPreset.FSR_1_0 -> listOf("shaders/mpv/FSR_1_0.glsl")
        UpscalerPreset.ANIME4K_LIGHT -> listOf(
            "shaders/mpv/Anime4K_Clamp_Highlights.glsl",
            "shaders/mpv/Anime4K_Restore_CNN_S.glsl",
            "shaders/mpv/Anime4K_Upscale_CNN_x2_S.glsl",
            "shaders/mpv/Anime4K_AutoDownscalePre_x2.glsl",
        )
        UpscalerPreset.ANIME4K_EFFICIENCY -> listOf(
            "shaders/mpv/Anime4K_Clamp_Highlights.glsl",
            "shaders/mpv/Anime4K_Restore_CNN_M.glsl",
            "shaders/mpv/Anime4K_Upscale_CNN_x2_M.glsl",
            "shaders/mpv/Anime4K_AutoDownscalePre_x2.glsl",
        )
        UpscalerPreset.ANIME4K_QUALITY -> listOf(
            "shaders/mpv/Anime4K_Clamp_Highlights.glsl",
            "shaders/mpv/Anime4K_Restore_CNN_VL.glsl",
            "shaders/mpv/Anime4K_Upscale_CNN_x2_VL.glsl",
            "shaders/mpv/Anime4K_AutoDownscalePre_x2.glsl",
            "shaders/mpv/Anime4K_AutoDownscalePre_x4.glsl",
        )
    }

    fun loadMedia3BundleJson(context: Context, preset: UpscalerPreset): String? {
        val path = media3AssetPath(preset) ?: return null
        return runCatching {
            context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
    }

    /**
     * Extracts bundled GLSL shader files to app cache for libmpv `glsl-shaders` option.
     */
    fun materializeMpvShaders(context: Context, preset: UpscalerPreset): List<File> {
        val assets = mpvShaderAssetPaths(preset)
        if (assets.isEmpty()) return emptyList()
        val outDir = File(context.cacheDir, "animeflow_shaders").apply { mkdirs() }
        return assets.mapNotNull { assetPath ->
            val fileName = assetPath.substringAfterLast('/')
            val target = File(outDir, fileName)
            runCatching {
                if (!target.exists() || target.length() == 0L) {
                    context.assets.open(assetPath).use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    }
                }
                target
            }.getOrNull()
        }
    }
}

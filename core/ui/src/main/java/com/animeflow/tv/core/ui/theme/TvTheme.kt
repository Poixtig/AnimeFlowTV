package com.animeflow.tv.core.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

data class TvOverscanPadding(
    val horizontal: Dp = 48.dp,
    val vertical: Dp = 27.dp,
) {
    fun asPaddingValues(): PaddingValues =
        PaddingValues(horizontal = horizontal, vertical = vertical)
}

val LocalTvOverscan = staticCompositionLocalOf { TvOverscanPadding() }

private val AnimeFlowDarkColorScheme = darkColorScheme(
    primary = TvColors.Primary,
    onPrimary = TvColors.OnPrimary,
    primaryContainer = TvColors.PrimaryContainer,
    onPrimaryContainer = TvColors.OnPrimaryContainer,
    secondary = TvColors.Secondary,
    secondaryContainer = TvColors.SecondaryContainer,
    background = TvColors.Background,
    onBackground = TvColors.TextPrimary,
    surface = TvColors.Surface,
    onSurface = TvColors.TextPrimary,
    surfaceVariant = TvColors.SurfaceVariant,
    onSurfaceVariant = TvColors.TextSecondary,
    error = TvColors.AmberGold,
    onError = TvColors.OnPrimary,
    errorContainer = TvColors.AmberGoldContainer,
    border = TvColors.BorderSubtle,
)

@Composable
fun AnimeFlowTvTheme(
    overscan: TvOverscanPadding = TvOverscanPadding(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalTvOverscan provides overscan) {
        MaterialTheme(
            colorScheme = AnimeFlowDarkColorScheme,
            typography = TvTypography,
            content = content,
        )
    }
}

/**
 * Standard 10-foot Overscan safe container (48dp horizontal / 27dp vertical by default).
 */
@Composable
fun TvOverscanContainer(
    modifier: Modifier = Modifier,
    applyHorizontal: Boolean = true,
    applyVertical: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val overscan = LocalTvOverscan.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(TvColors.Background)
            .padding(
                horizontal = if (applyHorizontal) overscan.horizontal else 0.dp,
                vertical = if (applyVertical) overscan.vertical else 0.dp,
            ),
        content = content,
    )
}

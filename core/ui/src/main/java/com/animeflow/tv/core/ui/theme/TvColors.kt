package com.animeflow.tv.core.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Apple tvOS 26 inspired "Liquid Glass" + dark obsidian cinema palette.
 * High-contrast, 60fps-friendly (layered alpha + hairline specular borders, zero heavy RenderEffect blur).
 */
object TvColors {
    val Background = Color(0xFF06070B)
    val Surface = Color(0xFF10131C)
    val SurfaceElevated = Color(0xFF171B26)
    val SurfaceVariant = Color(0xFF212736)

    // Liquid Glass & Specular Highlights
    val GlassSurface = Color(0xC2181C28)
    val GlassSelected = Color(0x3D60A5FA)
    val GlassSpecularBorder = Color(0x33FFFFFF)
    val GlassHairline = Color(0x1CFFFFFF)
    val FocusRing = Color(0xFFFFFFFF)

    val Primary = Color(0xFF60A5FA)
    val PrimaryContainer = Color(0xFF1E3A5F)
    val OnPrimary = Color(0xFF06070B)
    val OnPrimaryContainer = Color(0xFFE0F2FE)

    val Secondary = Color(0xFFA78BFA)
    val SecondaryContainer = Color(0xFF2E1E5B)

    val AmberGold = Color(0xFFF59E0B)
    val AmberGoldContainer = Color(0xFF452B06)
    val Success = Color(0xFF34D399)

    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFFCBD5E1)
    val TextMuted = Color(0xFF94A3B8)

    val BorderSubtle = Color(0x26FFFFFF)
    val FocusBorder = Color(0xFFFFFFFF)
    val FocusGlow = Color(0x4DFFFFFF)
    val ScrimDark = Color(0xD906070B)
}

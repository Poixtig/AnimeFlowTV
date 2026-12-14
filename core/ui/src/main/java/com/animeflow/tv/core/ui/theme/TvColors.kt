package com.animeflow.tv.core.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 10-foot dark cinema palette designed for living-room TV displays.
 * Avoids harsh saturated red for warnings/errors in favor of warm amber gold (#F59E0B).
 */
object TvColors {
    val Background = Color(0xFF0B0D12)
    val Surface = Color(0xFF141821)
    val SurfaceElevated = Color(0xFF1C2230)
    val SurfaceVariant = Color(0xFF242C3D)

    val Primary = Color(0xFF60A5FA)
    val PrimaryContainer = Color(0xFF1E3A5F)
    val OnPrimary = Color(0xFF061120)
    val OnPrimaryContainer = Color(0xFFE0F2FE)

    val Secondary = Color(0xFFA78BFA)
    val SecondaryContainer = Color(0xFF2E1E5B)

    val AmberGold = Color(0xFFF59E0B)
    val AmberGoldContainer = Color(0xFF452B06)
    val Success = Color(0xFF34D399)

    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFFCBD5E1)
    val TextMuted = Color(0xFF94A3B8)

    val BorderSubtle = Color(0x33FFFFFF)
    val FocusBorder = Color(0xFF60A5FA)
    val FocusGlow = Color(0x5560A5FA)
    val ScrimDark = Color(0xCC0B0D12)
}

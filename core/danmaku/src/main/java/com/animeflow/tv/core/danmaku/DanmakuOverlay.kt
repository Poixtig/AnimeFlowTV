package com.animeflow.tv.core.danmaku

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import com.animeflow.tv.core.model.DanmakuItem
import com.animeflow.tv.core.model.DanmakuType

data class DanmakuConfig(
    val enabled: Boolean = true,
    val opacity: Float = 0.85f,
    val fontSizeSp: Float = 22f,
    val speedMultiplier: Float = 1.0f,
    val displayAreaFraction: Float = 0.65f,
    val convertToSimplified: Boolean = true,
    val faceAvoidanceEnabled: Boolean = false,
    val blockedKeywords: Set<String> = emptySet(),
)

/**
 * High-frame-rate Compose Canvas danmaku overlay:
 * - Renders scrolling (type=1), top-pinned (type=5), and bottom-pinned (type=4) danmaku.
 * - Supports OpenCC Simplified conversion, opacity/speed/area/font controls, keyword filtering,
 *   and AI face-avoidance lane skipping when [faceMasks] are present.
 */
@Composable
fun DanmakuOverlay(
    danmakuList: List<DanmakuItem>,
    currentPositionMs: Long,
    config: DanmakuConfig,
    faceMasks: List<FaceMaskRect> = emptyList(),
    modifier: Modifier = Modifier,
) {
    if (!config.enabled || danmakuList.isEmpty()) return

    val density = LocalDensity.current
    val textSizePx = with(density) { config.fontSizeSp.spToPx() }
    val scrollDurationSec = (8.5 / config.speedMultiplier.coerceIn(0.5f, 2.5f))
    val pinnedDurationSec = 4.2

    val fillPaint = remember(textSizePx, config.opacity) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = textSizePx
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            style = Paint.Style.FILL
        }
    }
    val strokePaint = remember(textSizePx, config.opacity) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = textSizePx
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            style = Paint.Style.STROKE
            strokeWidth = 3.2f
        }
    }

    val currentSec = currentPositionMs / 1000.0
    val alphaInt = (config.opacity.coerceIn(0.15f, 1.0f) * 255f).toInt()

    Canvas(modifier = modifier.fillMaxSize()) {
        val canvasWidth = size.width
        val canvasHeight = size.height
        if (canvasWidth <= 0f || canvasHeight <= 0f) return@Canvas

        val maxAreaHeight = canvasHeight * config.displayAreaFraction.coerceIn(0.25f, 1.0f)
        val laneHeight = textSizePx * 1.38f
        val maxLanes = (maxAreaHeight / laneHeight).toInt().coerceAtLeast(1)

        val native = drawContext.canvas.nativeCanvas
        val activeWindow = danmakuList.filter { item ->
            val delta = currentSec - item.timeSeconds
            val lifetime = if (item.type == DanmakuType.SCROLL) scrollDurationSec else pinnedDurationSec
            delta in 0.0..lifetime
        }

        activeWindow.forEachIndexed { idx, item ->
            val rawText = if (config.convertToSimplified) {
                SimpleTraditionalConverter.toSimplified(item.message)
            } else {
                item.message
            }
            if (config.blockedKeywords.any { kw -> kw.isNotBlank() && rawText.contains(kw, ignoreCase = true) }) {
                return@forEachIndexed
            }

            val delta = currentSec - item.timeSeconds
            val textWidth = fillPaint.measureText(rawText)
            val laneIndex = (idx % maxLanes)
            val y = when (item.type) {
                DanmakuType.BOTTOM -> canvasHeight - (laneIndex + 1) * laneHeight
                else -> (laneIndex + 1) * laneHeight
            }

            val x = when (item.type) {
                DanmakuType.SCROLL -> {
                    val progress = (delta / scrollDurationSec).toFloat().coerceIn(0f, 1f)
                    canvasWidth - progress * (canvasWidth + textWidth)
                }
                else -> (canvasWidth - textWidth) / 2f
            }

            // AI face avoidance: reduce opacity or skip drawing if danmaku intersects a detected face box
            val intersectsFace = config.faceAvoidanceEnabled && faceMasks.any { mask ->
                val boxLeft = mask.left * canvasWidth
                val boxRight = mask.right * canvasWidth
                val boxTop = mask.top * canvasHeight
                val boxBottom = mask.bottom * canvasHeight
                val textTop = y - textSizePx
                x < boxRight && (x + textWidth) > boxLeft && y > boxTop && textTop < boxBottom
            }

            val effectiveAlpha = if (intersectsFace) (alphaInt * 0.14f).toInt() else alphaInt
            strokePaint.color = (effectiveAlpha shl 24) or 0x000000
            fillPaint.color = (effectiveAlpha shl 24) or item.rgb24

            native.drawText(rawText, x, y, strokePaint)
            native.drawText(rawText, x, y, fillPaint)
        }
    }
}

private fun Float.spToPx(): Float = this * 2.0f

package com.animeflow.tv.core.ui.focus

import android.view.KeyEvent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

/**
 * Outcome emitted when handling DPAD_CENTER / ENTER key transitions.
 */
enum class TvOkKeyOutcome {
    None,
    ShortPress,
    LongPress,
}

/**
 * Pure, testable state machine distinguishing short OK click (< 500ms) from long OK press (>= 500ms).
 */
class TvOkKeyPressTracker(
    private val longPressThresholdMs: Long = DEFAULT_LONG_PRESS_THRESHOLD_MS,
) {
    private var downTimestampMs: Long? = null
    private var longPressDispatched: Boolean = false

    fun onKeyDown(timestampMs: Long, repeatCount: Int): TvOkKeyOutcome {
        if (repeatCount == 0 && downTimestampMs == null) {
            downTimestampMs = timestampMs
            longPressDispatched = false
            return TvOkKeyOutcome.None
        }
        val started = downTimestampMs ?: return TvOkKeyOutcome.None
        if (!longPressDispatched && timestampMs - started >= longPressThresholdMs) {
            longPressDispatched = true
            return TvOkKeyOutcome.LongPress
        }
        return TvOkKeyOutcome.None
    }

    fun onKeyUp(timestampMs: Long): TvOkKeyOutcome {
        val started = downTimestampMs ?: return TvOkKeyOutcome.None
        val alreadyLongPressed = longPressDispatched
        reset()
        if (alreadyLongPressed) return TvOkKeyOutcome.None
        return if (timestampMs - started >= longPressThresholdMs) {
            TvOkKeyOutcome.LongPress
        } else {
            TvOkKeyOutcome.ShortPress
        }
    }

    fun reset() {
        downTimestampMs = null
        longPressDispatched = false
    }

    companion object {
        const val DEFAULT_LONG_PRESS_THRESHOLD_MS: Long = 500L

        fun isOkKeyCode(nativeKeyCode: Int): Boolean =
            nativeKeyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                nativeKeyCode == KeyEvent.KEYCODE_ENTER ||
                nativeKeyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
    }
}

/**
 * Intercepts DPAD_CENTER / ENTER on Android TV remotes:
 * - Hold >= [thresholdMs] (default 500ms) -> triggers [onLongClick]
 * - Release < [thresholdMs] -> triggers [onShortClick]
 */
fun Modifier.onTvLongPressOk(
    enabled: Boolean = true,
    thresholdMs: Long = TvOkKeyPressTracker.DEFAULT_LONG_PRESS_THRESHOLD_MS,
    onShortClick: () -> Unit,
    onLongClick: () -> Unit,
): Modifier = composed {
    val tracker = remember(thresholdMs) { TvOkKeyPressTracker(thresholdMs) }
    onPreviewKeyEvent { keyEvent ->
        if (!enabled) return@onPreviewKeyEvent false
        val native = keyEvent.nativeKeyEvent
        if (!TvOkKeyPressTracker.isOkKeyCode(keyEvent.key.nativeKeyCode)) {
            return@onPreviewKeyEvent false
        }
        when (keyEvent.type) {
            KeyEventType.KeyDown -> {
                val outcome = tracker.onKeyDown(native.eventTime, native.repeatCount)
                if (outcome == TvOkKeyOutcome.LongPress) {
                    onLongClick()
                }
                true
            }

            KeyEventType.KeyUp -> {
                when (tracker.onKeyUp(native.eventTime)) {
                    TvOkKeyOutcome.LongPress -> onLongClick()
                    TvOkKeyOutcome.ShortPress -> onShortClick()
                    TvOkKeyOutcome.None -> Unit
                }
                true
            }

            else -> false
        }
    }
}

/**
 * Custom BringIntoViewSpec keeping the focused TV item anchored in the golden visual zone
 * (~35% from leading edge), preventing clipped cards at viewport boundaries.
 */
@OptIn(ExperimentalFoundationApi::class)
class TvGoldenZoneBringIntoViewSpec(
    private val parentFraction: Float = 0.35f,
    private val childFraction: Float = 0.5f,
) : BringIntoViewSpec {
    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float {
        val leadingTarget = containerSize * parentFraction - size * childFraction
        val target = leadingTarget.coerceIn(0f, (containerSize - size).coerceAtLeast(0f))
        return offset - target
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProvideTvGoldenZonePivot(
    parentFraction: Float = 0.35f,
    childFraction: Float = 0.5f,
    content: @Composable () -> Unit,
) {
    val spec = remember(parentFraction, childFraction) {
        TvGoldenZoneBringIntoViewSpec(parentFraction, childFraction)
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}

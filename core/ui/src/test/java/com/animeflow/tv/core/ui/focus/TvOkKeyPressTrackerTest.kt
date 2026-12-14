package com.animeflow.tv.core.ui.focus

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TvOkKeyPressTrackerTest {

    @Test
    fun shortPress_triggersShortPressOnKeyUp() {
        val tracker = TvOkKeyPressTracker(longPressThresholdMs = 500L)

        assertThat(tracker.onKeyDown(timestampMs = 1_000L, repeatCount = 0))
            .isEqualTo(TvOkKeyOutcome.None)
        assertThat(tracker.onKeyUp(timestampMs = 1_250L))
            .isEqualTo(TvOkKeyOutcome.ShortPress)
    }

    @Test
    fun holdWithRepeat_triggersLongPressOnceAndIgnoresKeyUp() {
        val tracker = TvOkKeyPressTracker(longPressThresholdMs = 500L)

        assertThat(tracker.onKeyDown(timestampMs = 1_000L, repeatCount = 0))
            .isEqualTo(TvOkKeyOutcome.None)
        assertThat(tracker.onKeyDown(timestampMs = 1_300L, repeatCount = 1))
            .isEqualTo(TvOkKeyOutcome.None)
        assertThat(tracker.onKeyDown(timestampMs = 1_500L, repeatCount = 2))
            .isEqualTo(TvOkKeyOutcome.LongPress)
        // Subsequent repeats and KeyUp must not re-fire
        assertThat(tracker.onKeyDown(timestampMs = 1_700L, repeatCount = 3))
            .isEqualTo(TvOkKeyOutcome.None)
        assertThat(tracker.onKeyUp(timestampMs = 1_800L))
            .isEqualTo(TvOkKeyOutcome.None)
    }

    @Test
    fun holdWithoutRepeat_triggersLongPressOnKeyUp() {
        val tracker = TvOkKeyPressTracker(longPressThresholdMs = 500L)

        assertThat(tracker.onKeyDown(timestampMs = 2_000L, repeatCount = 0))
            .isEqualTo(TvOkKeyOutcome.None)
        assertThat(tracker.onKeyUp(timestampMs = 2_650L))
            .isEqualTo(TvOkKeyOutcome.LongPress)
    }

    @Test
    fun goldenZoneBringIntoViewSpec_anchorsFocusedItemAround35Percent() {
        val spec = TvGoldenZoneBringIntoViewSpec(parentFraction = 0.35f, childFraction = 0.5f)
        // Container = 1000px, item = 200px -> target leading = 350 - 100 = 250px
        val delta = spec.calculateScrollDistance(offset = 600f, size = 200f, containerSize = 1000f)
        assertThat(delta).isWithin(0.01f).of(350f)
    }
}

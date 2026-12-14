package com.animeflow.tv.feature.community

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PresenceLeaveControllerTest {

    @Test
    fun leaveUnsubscribesOnlyAfterTenSecondGracePeriod(): Unit = runTest {
        var heartbeats = 0
        var offlines = 0

        val controller = PresenceLeaveController(
            scope = this,
            sendHeartbeat = { heartbeats++ },
            sendOffline = { offlines++ },
            heartbeatIntervalMs = 60_000L,
            leaveGraceDelayMs = 10_000L,
        )

        controller.onEnter()
        runCurrent()
        assertThat(heartbeats).isEqualTo(1)
        assertThat(offlines).isEqualTo(0)

        controller.onLeave()
        advanceTimeBy(9_500L)
        runCurrent()
        assertThat(offlines).isEqualTo(0)

        advanceTimeBy(600L)
        runCurrent()
        assertThat(offlines).isEqualTo(1)
        controller.shutdown()
    }

    @Test
    fun reEnteringWithinTenSecondsCancelsOfflineCall(): Unit = runTest {
        var heartbeats = 0
        var offlines = 0

        val controller = PresenceLeaveController(
            scope = this,
            sendHeartbeat = { heartbeats++ },
            sendOffline = { offlines++ },
            heartbeatIntervalMs = 60_000L,
            leaveGraceDelayMs = 10_000L,
        )

        controller.onEnter()
        runCurrent()
        controller.onLeave()
        advanceTimeBy(5_000L)
        runCurrent()
        assertThat(offlines).isEqualTo(0)

        // User returns before 10s expires
        controller.onEnter()
        advanceTimeBy(15_000L)
        runCurrent()
        assertThat(offlines).isEqualTo(0)
        assertThat(heartbeats).isGreaterThan(1)
        controller.shutdown()
    }
}

package com.animeflow.tv.feature.community

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Implements the AnimeFlow community presence protocol:
 * - Immediate heartbeat on enter + periodic 60-second heartbeat while active.
 * - 10-second grace timer on leave before issuing `DELETE /api/v1/presence/{presenceId}`,
 *   cancelled immediately if the user returns within the 10-second window.
 */
class PresenceLeaveController(
    private val scope: CoroutineScope,
    private val sendHeartbeat: suspend () -> Unit,
    private val sendOffline: suspend () -> Unit,
    private val heartbeatIntervalMs: Long = 60_000L,
    private val leaveGraceDelayMs: Long = 10_000L,
) {
    private var heartbeatJob: Job? = null
    private var leaveUnsubscribeJob: Job? = null

    fun onEnter() {
        leaveUnsubscribeJob?.cancel()
        leaveUnsubscribeJob = null
        if (heartbeatJob?.isActive == true) return
        heartbeatJob = scope.launch {
            while (isActive) {
                runCatching { sendHeartbeat() }
                delay(heartbeatIntervalMs)
            }
        }
    }

    fun onLeave() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        leaveUnsubscribeJob?.cancel()
        leaveUnsubscribeJob = scope.launch {
            delay(leaveGraceDelayMs)
            runCatching { sendOffline() }
        }
    }

    fun shutdown() {
        heartbeatJob?.cancel()
        leaveUnsubscribeJob?.cancel()
    }
}

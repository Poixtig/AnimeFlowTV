package com.animeflow.tv.core.companion

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed interface CompanionEvent {
    data class SearchKeywordReceived(val keyword: String) : CompanionEvent
    data class TraceImageReceived(val bytes: ByteArray, val mimeType: String = "image/jpeg") : CompanionEvent
    data class DanmakuSendReceived(
        val text: String,
        val type: Int = 1,
        val colorRgb24: Int = 0xFFFFFF,
    ) : CompanionEvent
    data class RuleImported(val ruleName: String) : CompanionEvent
    data class BangumiAuthCodeReceived(val code: String) : CompanionEvent
}

class CompanionEventBus {
    private val _events = MutableSharedFlow<CompanionEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<CompanionEvent> = _events.asSharedFlow()

    suspend fun emit(event: CompanionEvent) {
        _events.emit(event)
    }

    fun tryEmit(event: CompanionEvent): Boolean = _events.tryEmit(event)
}

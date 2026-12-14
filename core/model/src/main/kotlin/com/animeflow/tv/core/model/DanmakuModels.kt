package com.animeflow.tv.core.model

import kotlinx.serialization.Serializable

object DanmakuType {
    const val SCROLL: Int = 1
    const val BOTTOM: Int = 4
    const val TOP: Int = 5
}

/**
 * Unified danmaku item matching AnimeFlow's DanDanPlay / Bilibili / Gamer merged format:
 * `{ "m": "text", "p": "time,type,color,source[,bgmUserId]" }`.
 */
data class DanmakuItem(
    val message: String,
    val originalMessage: String = message,
    val timeSeconds: Double,
    val type: Int,
    val colorArgb: Int,
    val source: String,
    val bgmUserId: Int? = null,
) {
    val rgb24: Int get() = colorArgb and 0xFFFFFF

    companion object {
        fun fromRaw(m: String, p: String): DanmakuItem? {
            val parts = p.split(',')
            if (parts.size < 4) return null
            val time = parts[0].toDoubleOrNull() ?: return null
            val type = parts[1].toIntOrNull() ?: return null
            val rawColor = parts[2].toIntOrNull() ?: 0xFFFFFF
            val argb = (0xFF shl 24) or (rawColor and 0xFFFFFF)
            val source = parts[3]
            val bgmUserId = parts.getOrNull(4)?.toIntOrNull()
            return DanmakuItem(
                message = m,
                originalMessage = m,
                timeSeconds = time,
                type = type,
                colorArgb = argb,
                source = source,
                bgmUserId = bgmUserId,
            )
        }
    }
}

@Serializable
data class RawDanmakuComment(
    val m: String = "",
    val p: String = "",
)

@Serializable
data class DanmakuCommentsPayload(
    val comments: List<RawDanmakuComment> = emptyList(),
)

@Serializable
data class SendDanmakuRequest(
    val subjectId: Int,
    val episodeId: Int,
    val comment: String,
    val time: Double,
    val type: Int,
    val color: Int,
)

@Serializable
data class DanmakuEpisodeMatch(
    val episodeId: Int = 0,
    val episodeTitle: String = "",
)

@Serializable
data class DanmakuAnimeMatch(
    val animeId: Int = 0,
    val animeTitle: String = "",
    val episodes: List<DanmakuEpisodeMatch> = emptyList(),
)

@Serializable
data class DanmakuSearchResponse(
    val animes: List<DanmakuAnimeMatch> = emptyList(),
)

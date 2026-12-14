package com.animeflow.tv.core.player

import android.content.Context
import com.animeflow.tv.core.database.PlayHistoryDao
import com.animeflow.tv.core.database.PlayHistoryEntity
import com.animeflow.tv.core.network.AnimeFlowService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.JsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Exact port of AnimeFlow's playback_progress_manager.dart:
 * - Debounces history saves to every 3 seconds.
 * - Auto-marks an episode watched when progress >= 90% AND total duration >= 120 seconds.
 */
class PlaybackProgressTracker @Inject constructor(
    private val playHistoryDao: PlayHistoryDao,
    private val service: AnimeFlowService,
) {
    private var lastSavedAtMs: Long = 0L
    private val markedWatchedEpisodeIds = mutableSetOf<Int>()

    suspend fun onProgressTick(
        subjectId: Int,
        subjectName: String,
        cover: String,
        episodeId: Int,
        episodeSort: Int,
        positionMs: Long,
        durationMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        forceSave: Boolean = false,
    ): Boolean {
        val posSec = (positionMs / 1000L).toInt().coerceAtLeast(0)
        val durSec = (durationMs / 1000L).toInt().coerceAtLeast(0)

        if (forceSave || (nowMs - lastSavedAtMs >= SAVE_DEBOUNCE_MS && posSec > 0)) {
            lastSavedAtMs = nowMs
            playHistoryDao.upsert(
                PlayHistoryEntity(
                    subjectId = subjectId,
                    subjectName = subjectName,
                    cover = cover,
                    episodeId = episodeId,
                    episodeSort = episodeSort,
                    positionSeconds = posSec,
                    durationSeconds = durSec,
                    updatedAt = nowMs,
                ),
            )
            runCatching {
                service.savePlayHistory(
                    mapOf(
                        "subjectId" to JsonPrimitive(subjectId),
                        "episodeId" to JsonPrimitive(episodeId),
                        "episodeSort" to JsonPrimitive(episodeSort),
                        "position" to JsonPrimitive(posSec),
                        "duration" to JsonPrimitive(durSec),
                    ),
                )
            }
        }

        val shouldMark = shouldAutoMarkWatched(positionMs, durationMs)
        if (shouldMark && episodeId > 0 && markedWatchedEpisodeIds.add(episodeId)) {
            runCatching {
                service.updateEpisodeWatched(
                    episodeId = episodeId,
                    body = mapOf("watched" to true),
                )
            }
            return true
        }
        return false
    }

    companion object {
        const val SAVE_DEBOUNCE_MS = 3_000L
        const val MIN_DURATION_FOR_AUTO_WATCH_MS = 120_000L
        const val AUTO_WATCH_RATIO = 0.90

        fun shouldAutoMarkWatched(positionMs: Long, durationMs: Long): Boolean {
            if (durationMs < MIN_DURATION_FOR_AUTO_WATCH_MS) return false
            return positionMs.toDouble() / durationMs.toDouble() >= AUTO_WATCH_RATIO
        }
    }
}

class AnimePlayerFactory @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun create(engineType: PlayerEngineType): AnimeVideoPlayer = when (engineType) {
        PlayerEngineType.MEDIA3 -> Media3AnimePlayer(context)
        PlayerEngineType.LIBMPV -> MpvAnimePlayer(context)
    }
}

@Module
@InstallIn(SingletonComponent::class)
object PlayerModule {

    @Provides
    @Singleton
    fun providePlayerFactory(
        @ApplicationContext context: Context,
    ): AnimePlayerFactory = AnimePlayerFactory(context)
}

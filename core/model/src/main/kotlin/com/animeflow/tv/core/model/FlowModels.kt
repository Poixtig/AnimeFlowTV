package com.animeflow.tv.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FlowApiEnvelope<T>(
    val code: Int,
    val message: String = "",
    val data: T? = null,
    val authReason: String? = null,
)

class AnimeFlowApiException(
    val code: Int,
    override val message: String,
    val authReason: String? = null,
) : Exception(message)

@Serializable
data class FlowToken(
    val accessToken: String = "",
    val refreshToken: String = "",
    val tokenType: String = "Bearer",
    val sessionId: String? = null,
    val expiresIn: Long? = null,
)

@Serializable
data class FlowUser(
    val id: Long = 0,
    val email: String? = null,
    val nickname: String = "",
    val avatar: String? = null,
    val backgroundId: Int? = null,
    val backgroundUrl: String? = null,
)

@Serializable
data class CaptchaItem(
    val captchaId: String = "",
    val captchaImage: String = "",
)

@Serializable
data class BangumiBindInfo(
    val bound: Boolean = false,
    val platformUid: Long? = null,
    val username: String? = null,
    val nickname: String? = null,
    val avatar: String? = null,
)

enum class BgmCollectionSyncStatus(val label: String) {
    Idle("未同步"),
    Queued("排队中"),
    Running("同步中"),
    WaitingConflict("等待处理冲突"),
    PartialFailed("部分失败"),
    Success("同步完成"),
    Failed("同步失败"),
    Cancelled("已取消"),
    Unknown("未知状态");

    val isRunning: Boolean get() = this == Running || this == Queued

    companion object {
        fun fromApi(raw: String?): BgmCollectionSyncStatus = when (raw?.uppercase()) {
            "IDLE" -> Idle
            "QUEUED" -> Queued
            "RUNNING" -> Running
            "WAITING_CONFLICT" -> WaitingConflict
            "PARTIAL_FAILED" -> PartialFailed
            "SUCCESS" -> Success
            "FAILED" -> Failed
            "CANCELLED" -> Cancelled
            else -> Unknown
        }
    }
}

@Serializable
data class BgmCollectionSyncStatusItem(
    val status: String = "IDLE",
    val userId: Long? = null,
    val syncedCount: Int = 0,
    val scannedCount: Int = 0,
    val totalCount: Int = 0,
    val message: String? = null,
    val startedAt: Long? = null,
    val finishedAt: Long? = null,
    val taskId: Long? = null,
    val phase: String? = null,
    val pendingConflictCount: Int = 0,
    val failedCount: Int = 0,
    val statusVersion: Long? = null,
) {
    val parsedStatus: BgmCollectionSyncStatus get() = BgmCollectionSyncStatus.fromApi(status)
}

@Serializable
data class CollectionConflictItem(
    val conflictId: Long = 0,
    val subjectId: Int = 0,
    val subjectType: Int? = null,
    val subjectName: String? = null,
    val subjectImage: String? = null,
    val localType: Int? = null,
    val remoteType: Int? = null,
    val localVersion: Int? = null,
    val conflictVersion: Int = 0,
    val status: String? = null,
)

@Serializable
data class ConflictResolutionEntry(
    val conflictId: Long,
    val conflictVersion: Int,
    val selectedType: Int,
)

@Serializable
data class ConflictResolutionRequest(
    val requestId: String? = null,
    val items: List<ConflictResolutionEntry>,
)

enum class CollectionRemoteSyncStatus(val apiValue: String) {
    LocalOnly("LOCAL_ONLY"),
    Pending("PENDING"),
    Synced("SYNCED"),
    AuthRequired("AUTH_REQUIRED"),
    Conflict("CONFLICT"),
    Unknown("UNKNOWN");

    val needsAttention: Boolean
        get() = this == Pending || this == AuthRequired || this == Conflict

    companion object {
        fun parse(raw: String?): CollectionRemoteSyncStatus =
            entries.firstOrNull { it.apiValue == raw } ?: Unknown
    }
}

@Serializable
data class CollectionUpdateResult(
    val localSaved: Boolean = true,
    val remoteSyncStatus: String = "UNKNOWN",
    val localVersion: Int? = null,
) {
    val parsedRemoteStatus: CollectionRemoteSyncStatus
        get() = CollectionRemoteSyncStatus.parse(remoteSyncStatus)
}

@Serializable
data class OnlineCount(
    val count: Int = 0,
    val onlineCount: Int? = null,
) {
    val effectiveCount: Int get() = onlineCount ?: count
}

@Serializable
data class WatchingSubject(
    val subjectId: Int = 0,
    val name: String = "",
    val nameCn: String? = null,
    val cover: String? = null,
    val watchingCount: Int = 0,
) {
    val displayTitle: String get() = nameCn?.takeIf { it.isNotBlank() } ?: name
}

enum class PlayHistoryEventType(val value: String) {
    Default("DEFAULT"),
    ForceOverwrite("FORCE_OVERWRITE"),
}

@Serializable
data class PlayHistoryItem(
    val subjectId: Int = 0,
    val episodeId: Int = 0,
    val episodeSort: Int = 0,
    val subjectName: String = "",
    val cover: String = "",
    val alias: List<String> = emptyList(),
    val positionSeconds: Int = 0,
    val durationSeconds: Int = 0,
    val updatedAt: Long = 0L,
) {
    val progressFraction: Float
        get() = if (durationSeconds > 0) (positionSeconds.toFloat() / durationSeconds).coerceIn(0f, 1f) else 0f
}

@Serializable
data class WallpaperItem(
    val subjectId: Int = 0,
    val name: String = "",
    val nameCn: String? = null,
    val imageUrl: String = "",
    val cover: String? = null,
    val favorited: Boolean = false,
)

@Serializable
data class WallpaperPage(
    val items: List<WallpaperItem> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    val pageSize: Int = 20,
)

@Serializable
data class ReleaseAsset(
    val name: String = "",
    val size: Long = 0,
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
)

@Serializable
data class GithubRelease(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val prerelease: Boolean = false,
    val assets: List<ReleaseAsset> = emptyList(),
)

@Serializable
data class FontItem(
    val id: String,
    val name: String,
    val family: String,
    val author: String,
    val preview: String,
    val font: String,
    val size: Long,
)

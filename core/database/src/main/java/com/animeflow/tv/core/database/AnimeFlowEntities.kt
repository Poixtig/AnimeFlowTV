package com.animeflow.tv.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "source_rules")
data class SourceRuleEntity(
    @PrimaryKey val name: String,
    val version: String,
    val apiLevel: String,
    val rawJson: String,
    val enabled: Boolean = true,
    val sortOrder: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "play_history")
data class PlayHistoryEntity(
    @PrimaryKey val subjectId: Int,
    val subjectName: String,
    val cover: String,
    val episodeId: Int,
    val episodeSort: Int,
    val positionSeconds: Int,
    val durationSeconds: Int,
    val aliasCsv: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "local_collections")
data class LocalCollectionEntity(
    @PrimaryKey val subjectId: Int,
    val subjectName: String,
    val cover: String,
    val collectType: Int,
    val rate: Int = 0,
    val cancelledLocally: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val keyword: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "download_tasks")
data class DownloadTaskEntity(
    @PrimaryKey val taskId: String,
    val subjectId: Int,
    val subjectName: String,
    val cover: String,
    val episodeId: Int,
    val episodeSort: Int,
    val sourceUrl: String,
    val localFilePath: String? = null,
    val status: String = "QUEUED",
    val progressPercent: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis(),
)

package com.animeflow.tv.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface SourceRuleDao {
    @Query("SELECT * FROM source_rules ORDER BY sortOrder ASC, updatedAt ASC")
    fun observeAll(): Flow<List<SourceRuleEntity>>

    @Query("SELECT * FROM source_rules WHERE enabled = 1 ORDER BY sortOrder ASC")
    suspend fun getEnabledOrdered(): List<SourceRuleEntity>

    @Query("SELECT * FROM source_rules WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): SourceRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SourceRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<SourceRuleEntity>)

    @Query("UPDATE source_rules SET enabled = :enabled WHERE name = :name")
    suspend fun setEnabled(name: String, enabled: Boolean)

    @Query("UPDATE source_rules SET sortOrder = :sortOrder WHERE name = :name")
    suspend fun updateSortOrder(name: String, sortOrder: Int)

    @Query("DELETE FROM source_rules WHERE name = :name")
    suspend fun deleteByName(name: String)
}

@Dao
interface PlayHistoryDao {
    @Query("SELECT * FROM play_history ORDER BY updatedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<PlayHistoryEntity>>

    @Query("SELECT * FROM play_history WHERE subjectId = :subjectId LIMIT 1")
    suspend fun getBySubjectId(subjectId: Int): PlayHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PlayHistoryEntity)

    @Query("DELETE FROM play_history WHERE subjectId = :subjectId")
    suspend fun deleteBySubjectId(subjectId: Int)
}

@Dao
interface LocalCollectionDao {
    @Query("SELECT * FROM local_collections WHERE cancelledLocally = 0 AND collectType = :type ORDER BY updatedAt DESC")
    fun observeByType(type: Int): Flow<List<LocalCollectionEntity>>

    @Query("SELECT * FROM local_collections WHERE subjectId = :subjectId LIMIT 1")
    suspend fun getBySubjectId(subjectId: Int): LocalCollectionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalCollectionEntity)

    @Query("UPDATE local_collections SET cancelledLocally = 1, collectType = 0, updatedAt = :timestamp WHERE subjectId = :subjectId")
    suspend fun markCancelled(subjectId: Int, timestamp: Long = System.currentTimeMillis())
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY updatedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 20): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE keyword = :keyword")
    suspend fun delete(keyword: String)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}

@Dao
interface DownloadTaskDao {
    @Query("SELECT * FROM download_tasks ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<DownloadTaskEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadTaskEntity)

    @Query("DELETE FROM download_tasks WHERE taskId = :taskId")
    suspend fun deleteById(taskId: String)
}

@Database(
    entities = [
        SourceRuleEntity::class,
        PlayHistoryEntity::class,
        LocalCollectionEntity::class,
        SearchHistoryEntity::class,
        DownloadTaskEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AnimeFlowDatabase : RoomDatabase() {
    abstract fun sourceRuleDao(): SourceRuleDao
    abstract fun playHistoryDao(): PlayHistoryDao
    abstract fun localCollectionDao(): LocalCollectionDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun downloadTaskDao(): DownloadTaskDao
}

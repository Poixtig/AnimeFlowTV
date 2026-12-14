package com.animeflow.tv.core.database

import android.content.Context
import androidx.room.Room
import com.animeflow.tv.core.network.FlowTokenStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AnimeFlowDatabase =
        Room.databaseBuilder(context, AnimeFlowDatabase::class.java, "animeflow_tv.db")
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun provideSourceRuleDao(db: AnimeFlowDatabase): SourceRuleDao = db.sourceRuleDao()

    @Provides
    fun providePlayHistoryDao(db: AnimeFlowDatabase): PlayHistoryDao = db.playHistoryDao()

    @Provides
    fun provideLocalCollectionDao(db: AnimeFlowDatabase): LocalCollectionDao = db.localCollectionDao()

    @Provides
    fun provideSearchHistoryDao(db: AnimeFlowDatabase): SearchHistoryDao = db.searchHistoryDao()

    @Provides
    fun provideDownloadTaskDao(db: AnimeFlowDatabase): DownloadTaskDao = db.downloadTaskDao()

    @Provides
    @Singleton
    fun provideAppSettingsStore(
        @ApplicationContext context: Context,
        json: Json,
    ): AppSettingsStore = AppSettingsStore(context, json)

    @Provides
    @Singleton
    fun provideFlowTokenStore(store: AppSettingsStore): FlowTokenStore = store
}

package com.animeflow.tv.core.companion

import com.animeflow.tv.core.database.SourceRuleDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object CompanionModule {

    @Provides
    @Singleton
    fun provideCompanionEventBus(): CompanionEventBus = CompanionEventBus()

    @Provides
    @Singleton
    fun provideLanCompanionServer(
        eventBus: CompanionEventBus,
        sourceRuleDao: SourceRuleDao,
        json: Json,
    ): LanCompanionServer = LanCompanionServer(
        eventBus = eventBus,
        sourceRuleDao = sourceRuleDao,
        json = json,
    )
}

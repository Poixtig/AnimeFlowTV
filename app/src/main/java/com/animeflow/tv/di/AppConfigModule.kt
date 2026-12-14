package com.animeflow.tv.di

import com.animeflow.tv.BuildConfig
import com.animeflow.tv.core.network.AnimeFlowCredentials
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppConfigModule {

    @Provides
    @Singleton
    fun provideAnimeFlowCredentials(): AnimeFlowCredentials =
        AnimeFlowCredentials(
            appId = BuildConfig.ANIME_FLOW_APP_ID,
            secret = BuildConfig.ANIME_FLOW_SECRET,
        )
}

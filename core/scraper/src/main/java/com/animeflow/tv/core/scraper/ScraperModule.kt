package com.animeflow.tv.core.scraper

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ScraperModule {

    @Provides
    @Singleton
    fun provideScraperHttpTransport(): ScraperHttpTransport {
        val client = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
        return OkHttpScraperTransport(client)
    }

    @Provides
    @Singleton
    fun provideRuleEngine(transport: ScraperHttpTransport): RuleEngine = RuleEngine(transport)

    @Provides
    @Singleton
    fun provideHeadlessWebViewSniffer(
        @ApplicationContext context: Context,
    ): HeadlessWebViewSniffer = HeadlessWebViewSniffer(context)
}

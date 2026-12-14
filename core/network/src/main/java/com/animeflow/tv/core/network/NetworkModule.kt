package com.animeflow.tv.core.network

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
        encodeDefaults = true
    }

    @Provides
    @Singleton
    fun provideSmartDns(json: Json): FlowSmartDns = FlowSmartDns(json = json)

    @Provides
    @Singleton
    @Named("refresh")
    fun provideRefreshOkHttpClient(dns: FlowSmartDns): OkHttpClient =
        OkHttpClient.Builder()
            .dns(dns)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()

    @Provides
    @Singleton
    @Named("flow")
    fun provideFlowOkHttpClient(
        credentials: AnimeFlowCredentials,
        tokenStore: FlowTokenStore,
        @Named("refresh") refreshClient: OkHttpClient,
        dns: FlowSmartDns,
        json: Json,
    ): OkHttpClient =
        OkHttpClient.Builder()
            .dns(dns)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .addInterceptor(FlowSignatureInterceptor(credentials, tokenStore))
            .addInterceptor(
                FlowTokenRefreshInterceptor(
                    credentials = credentials,
                    tokenStore = tokenStore,
                    refreshClient = refreshClient,
                    json = json,
                ),
            )
            .build()

    @Provides
    @Singleton
    fun provideAnimeFlowService(
        @Named("flow") okHttpClient: OkHttpClient,
        json: Json,
    ): AnimeFlowService =
        Retrofit.Builder()
            .baseUrl(NetworkEndpoints.ANIME_FLOW_BASE_URL + "/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(AnimeFlowService::class.java)

    @Provides
    @Singleton
    fun provideTraceMoeService(json: Json): TraceMoeService =
        Retrofit.Builder()
            .baseUrl(NetworkEndpoints.TRACE_MOE_BASE_URL + "/")
            .client(
                OkHttpClient.Builder()
                    .connectTimeout(20, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .build(),
            )
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(TraceMoeService::class.java)

    @Provides
    @Singleton
    fun provideFlowSseClient(
        @Named("flow") okHttpClient: OkHttpClient,
        json: Json,
    ): FlowSseClient = FlowSseClient(okHttpClient, json)
}

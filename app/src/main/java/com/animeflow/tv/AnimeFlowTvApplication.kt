package com.animeflow.tv

import android.app.Application
import android.os.Build
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.animeflow.tv.core.model.AppLogBuffer
import dagger.hilt.android.HiltAndroidApp
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Named

@HiltAndroidApp
class AnimeFlowTvApplication : Application(), SingletonImageLoader.Factory {

    @Inject
    @Named("publicBgm")
    lateinit var publicBgmOkHttpClient: OkHttpClient

    override fun onCreate() {
        super.onCreate()
        val meta = "AnimeFlowTV ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) | " +
            "${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"
        AppLogBuffer.installCrashHandler(filesDir, meta)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { publicBgmOkHttpClient }))
            }
            .build()
    }
}

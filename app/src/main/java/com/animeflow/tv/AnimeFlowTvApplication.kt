package com.animeflow.tv

import android.app.Application
import android.os.Build
import com.animeflow.tv.core.model.AppLogBuffer
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class AnimeFlowTvApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val meta = "AnimeFlowTV ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) | " +
            "${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"
        AppLogBuffer.installCrashHandler(filesDir, meta)
    }
}

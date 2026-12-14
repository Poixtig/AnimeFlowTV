package com.animeflow.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.animeflow.tv.core.ui.theme.AnimeFlowTvTheme
import com.animeflow.tv.ui.AnimeFlowTvShell
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AnimeFlowTvTheme {
                AnimeFlowTvShell(onExitApp = { finish() })
            }
        }
    }
}

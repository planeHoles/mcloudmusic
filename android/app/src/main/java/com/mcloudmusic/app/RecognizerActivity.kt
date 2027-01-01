package com.mcloudmusic.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

/**
 * Entry point for the launcher shortcut "听歌识曲" (long-press the app icon).
 * Uses the same 暮色/晨光 theme as the rest of QuarkMedia and finishes back
 * to the launcher when the user closes the recognizer.
 */
class RecognizerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppThemeModeState = parseAppTheme(SettingsStore(this).themeMode)
        setContent {
            MCloudTheme {
                SongRecognizerScreen(onClose = { finish() })
            }
        }
    }
}

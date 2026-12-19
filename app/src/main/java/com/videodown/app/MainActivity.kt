package com.videodown.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.videodown.app.ui.VideoDownApp
import com.videodown.app.ui.theme.VideoDownTheme

/** The single Activity. Everything on screen is Compose (like a React root). */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Draw behind the status/navigation bars; light icons because the app is black.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            VideoDownTheme {
                VideoDownApp()
            }
        }
    }
}

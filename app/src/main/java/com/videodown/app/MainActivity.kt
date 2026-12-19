package com.videodown.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.videodown.app.ui.VideoDownApp
import com.videodown.app.ui.theme.VideoDownTheme
import kotlinx.coroutines.flow.MutableStateFlow

/** The single Activity. Everything on screen is Compose (like a React root). */
class MainActivity : ComponentActivity() {

    /** A web link another app asked us to open (consumed once by the UI). */
    private val incomingUrl = MutableStateFlow<String?>(null)

    /** Set when a download notification was tapped: show the Downloads screen. */
    private val openDownloads = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Draw behind the status/navigation bars; light icons because the app is black.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            incomingUrl.value = linkFrom(intent)
            openDownloads.value = intent?.getBooleanExtra(EXTRA_OPEN_DOWNLOADS, false) == true
        }
        setContent {
            VideoDownTheme {
                VideoDownApp(incomingUrl = incomingUrl, openDownloads = openDownloads)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        linkFrom(intent)?.let { incomingUrl.value = it }
        if (intent.getBooleanExtra(EXTRA_OPEN_DOWNLOADS, false)) openDownloads.value = true
    }

    private fun linkFrom(intent: Intent?): String? =
        intent?.takeIf { it.action == Intent.ACTION_VIEW }?.dataString

    companion object {
        const val EXTRA_OPEN_DOWNLOADS = "open_downloads"
    }
}

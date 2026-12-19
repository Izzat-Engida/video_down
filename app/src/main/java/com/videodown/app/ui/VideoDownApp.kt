package com.videodown.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.videodown.app.ui.browser.BrowserScreen
import com.videodown.app.ui.components.BrowserBar
import com.videodown.app.ui.downloads.DownloadsScreen
import com.videodown.app.ui.settings.SettingsScreen
import kotlinx.coroutines.launch

enum class Screen { Browser, Downloads, Settings }

/**
 * App root: picks the screen and wires state from the ViewModel into it.
 * Navigation is a simple saved enum + the system Back button (enough for 3 screens).
 */
@Composable
fun VideoDownApp(vm: AppViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var screen by rememberSaveable { mutableStateOf(Screen.Browser) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val notYet: (String) -> Unit = { what -> Toast.makeText(context, "$what comes in a later step", Toast.LENGTH_SHORT).show() }

    // System Back: Settings → Downloads → Browser, then leave the app.
    BackHandler(enabled = screen != Screen.Browser) {
        screen = if (screen == Screen.Settings) Screen.Downloads else Screen.Browser
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Snackbar(
                    data,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    actionColor = MaterialTheme.colorScheme.primary,
                    shape = MaterialTheme.shapes.small,
                )
            }
        },
        bottomBar = {
            if (screen != Screen.Settings) {
                BrowserBar(
                    url = if (screen == Screen.Browser) state.url else null,
                    downloadsSelected = screen == Screen.Downloads,
                    activeDownloads = state.runningCount,
                    onBack = { if (screen == Screen.Browser) notYet("Page history") else screen = Screen.Browser },
                    onSubmitUrl = vm::loadUrl,
                    onAddressClick = if (screen == Screen.Browser) null else ({ screen = Screen.Browser }),
                    onDownloads = { screen = if (screen == Screen.Downloads) Screen.Browser else Screen.Downloads },
                    onTabs = { notYet("Tabs") },
                    modifier = Modifier.imePadding(),
                )
            }
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            when (screen) {
                Screen.Browser -> BrowserScreen(
                    detected = state.detected,
                    cardVisible = state.videoCardVisible,
                    onDismissCard = vm::dismissVideoCard,
                    onDownload = { video, option ->
                        vm.startDownload(video, option)
                        scope.launch {
                            snackbar.currentSnackbarData?.dismiss()
                            val r = snackbar.showSnackbar("Added ${option.label} to downloads", actionLabel = "View")
                            if (r == SnackbarResult.ActionPerformed) screen = Screen.Downloads
                        }
                    },
                )
                Screen.Downloads -> DownloadsScreen(
                    active = state.active,
                    done = state.done,
                    onTogglePause = vm::togglePause,
                    onOpenSettings = { screen = Screen.Settings },
                    onPlay = { notYet("The video player") },
                )
                Screen.Settings -> SettingsScreen(onBack = { screen = Screen.Downloads })
            }
        }
    }
}

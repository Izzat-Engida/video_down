package com.videodown.app.ui

import android.content.Intent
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.videodown.app.ui.browser.BrowserViewModel
import com.videodown.app.ui.browser.FullscreenVideo
import com.videodown.app.ui.browser.TabsSheet
import com.videodown.app.ui.components.BrowserBar
import com.videodown.app.ui.downloads.DownloadsScreen
import com.videodown.app.ui.settings.SettingsScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

enum class Screen { Browser, Downloads, Settings }

/**
 * App root: picks the screen and wires ViewModel state into it.
 * Navigation is a saved enum plus the system Back button (enough for 3 screens).
 */
@Composable
fun VideoDownApp(
    incomingUrl: MutableStateFlow<String?> = MutableStateFlow(null),
    vm: AppViewModel = viewModel(),
    browser: BrowserViewModel = viewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val tabs by browser.tabs.collectAsStateWithLifecycle()
    val currentId by browser.currentId.collectAsStateWithLifecycle()
    val fullscreenView by browser.fullscreen.collectAsStateWithLifecycle()
    val detected by browser.detected.collectAsStateWithLifecycle()
    val cardHidden by browser.cardHidden.collectAsStateWithLifecycle()
    val tab = tabs.firstOrNull { it.id == currentId } ?: tabs.first()

    var screen by rememberSaveable { mutableStateOf(Screen.Browser) }
    var settingsReturnTo by rememberSaveable { mutableStateOf(Screen.Browser) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var showTabs by rememberSaveable { mutableStateOf(false) }

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val toast: (String) -> Unit = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }

    LaunchedEffect(browser) { browser.messages.collect(toast) }

    // Links opened from other apps.
    val linkFromOutside by incomingUrl.collectAsStateWithLifecycle()
    LaunchedEffect(linkFromOutside) {
        val url = linkFromOutside ?: return@LaunchedEffect
        incomingUrl.value = null
        browser.openFromOutside(url)
        screen = Screen.Browser
        editing = false
    }

    fun openSettings() {
        settingsReturnTo = screen
        screen = Screen.Settings
        showTabs = false
    }

    // System Back, most specific first (later BackHandlers win):
    // leave Settings/Downloads → page history → Home → exit app.
    BackHandler(enabled = screen == Screen.Browser && browser.canGoBack(tab)) { browser.goBack() }
    BackHandler(enabled = screen != Screen.Browser) {
        screen = if (screen == Screen.Settings) settingsReturnTo else Screen.Browser
    }
    BackHandler(enabled = editing) { editing = false }

    Box(Modifier.fillMaxSize()) {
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
                        tab = if (screen == Screen.Browser) tab else null,
                        tabCount = tabs.size,
                        activeDownloads = state.runningCount,
                        downloadsSelected = screen == Screen.Downloads,
                        editing = editing,
                        canGoBack = if (screen == Screen.Browser) browser.canGoBack(tab) else true,
                        onEditingChange = { on ->
                            if (on) screen = Screen.Browser
                            editing = on
                        },
                        onSubmit = browser::load,
                        onBack = { if (screen == Screen.Browser) browser.goBack() else screen = Screen.Browser },
                        onReload = browser::reload,
                        onStop = browser::stop,
                        onDownloads = { screen = if (screen == Screen.Downloads) Screen.Browser else Screen.Downloads },
                        onTabs = { showTabs = true },
                        modifier = Modifier.imePadding(),
                    )
                }
            },
        ) { inner ->
            Box(Modifier.fillMaxSize().padding(inner)) {
                when (screen) {
                    Screen.Browser -> BrowserScreen(
                        tab = tab,
                        webView = if (tab.isHome) null else browser.webView(tab.id),
                        detected = detected[tab.id].orEmpty(),
                        cardVisible = tab.id !in cardHidden,
                        onSearch = { editing = true },
                        onOpen = browser::load,
                        onRetry = browser::reload,
                        onDismissCard = { browser.hideCard(tab.id) },
                        onShowCard = { browser.showCard(tab.id) },
                        onDownload = { video, option ->
                            vm.startDownload(video, option)
                            scope.launch {
                                snackbar.currentSnackbarData?.dismiss()
                                val r = snackbar.showSnackbar(
                                    "Added ${option.label} (simulated until Step 4)",
                                    actionLabel = "View",
                                )
                                if (r == SnackbarResult.ActionPerformed) screen = Screen.Downloads
                            }
                        },
                    )
                    Screen.Downloads -> DownloadsScreen(
                        active = state.active,
                        done = state.done,
                        onTogglePause = vm::togglePause,
                        onOpenSettings = ::openSettings,
                        onPlay = { toast("The video player comes in Step 6") },
                    )
                    Screen.Settings -> SettingsScreen(onBack = { screen = settingsReturnTo })
                }
            }
        }

        // Full-screen video sits on top of everything, including the bars.
        fullscreenView?.let { FullscreenVideo(it, onExit = browser::exitFullscreen) }
    }

    if (showTabs) {
        TabsSheet(
            tabs = tabs,
            currentId = currentId,
            onDismiss = { showTabs = false },
            onSelect = { browser.select(it); screen = Screen.Browser; showTabs = false },
            onClose = browser::close,
            onNewTab = { browser.newTab(); screen = Screen.Browser; showTabs = false },
            onForward = { browser.goForward(); showTabs = false },
            onShare = {
                showTabs = false
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, tab.url)
                context.startActivity(Intent.createChooser(send, null))
            },
            onSettings = ::openSettings,
        )
    }
}

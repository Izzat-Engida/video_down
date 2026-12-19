package com.videodown.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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
import com.videodown.app.ui.browser.SiteSheet
import com.videodown.app.ui.browser.TabsSheet
import com.videodown.app.adblock.AdBlocker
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
    openDownloads: MutableStateFlow<Boolean> = MutableStateFlow(false),
    vm: AppViewModel = viewModel(),
    browser: BrowserViewModel = viewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val tabs by browser.tabs.collectAsStateWithLifecycle()
    val currentId by browser.currentId.collectAsStateWithLifecycle()
    val fullscreenView by browser.fullscreen.collectAsStateWithLifecycle()
    val detected by browser.detected.collectAsStateWithLifecycle()
    val cardHidden by browser.cardHidden.collectAsStateWithLifecycle()
    val blocked by browser.blocked.collectAsStateWithLifecycle()
    val adblockOn by AdBlocker.enabled.collectAsStateWithLifecycle()
    val allowedSites by AdBlocker.allowedSites.collectAsStateWithLifecycle()
    var showSite by rememberSaveable { mutableStateOf(false) }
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
    LaunchedEffect(vm) { vm.messages.collect(toast) }

    // A download notification was tapped.
    val showDownloads by openDownloads.collectAsStateWithLifecycle()
    LaunchedEffect(showDownloads) {
        if (showDownloads) {
            openDownloads.value = false
            screen = Screen.Downloads
            editing = false
        }
    }

    // Android 13+: ask once (at the first download) for permission to show progress notifications.
    var askedNotifications by rememberSaveable { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    fun askForNotificationsOnce() {
        if (askedNotifications || Build.VERSION.SDK_INT < 33) return
        askedNotifications = true
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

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
                        blockedCount = if (screen == Screen.Browser) blocked[tab.id] ?: 0 else 0,
                        onSiteInfo = { showSite = true },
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
                            val refused = vm.startDownload(video, option)
                            if (refused == null) askForNotificationsOnce()
                            scope.launch {
                                snackbar.currentSnackbarData?.dismiss()
                                if (refused != null) {
                                    snackbar.showSnackbar(refused)
                                    return@launch
                                }
                                val r = snackbar.showSnackbar("Downloading ${option.label}", actionLabel = "View")
                                if (r == SnackbarResult.ActionPerformed) screen = Screen.Downloads
                            }
                        },
                    )
                    Screen.Downloads -> DownloadsScreen(
                        active = state.active,
                        done = state.done,
                        onTogglePause = vm::togglePause,
                        onCancel = vm::cancel,
                        onDelete = vm::delete,
                        onOpenSettings = ::openSettings,
                        onPlay = { d ->
                            // Until the in-app player (Step 6), open it in the phone's video player.
                            val uri = d.savedUri ?: return@DownloadsScreen
                            val view = Intent(Intent.ACTION_VIEW)
                                .setDataAndType(Uri.parse(uri), d.mime ?: "video/*")
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            runCatching { context.startActivity(view) }.onFailure { toast("No app can play this video") }
                        },
                        onShare = { d ->
                            val uri = d.savedUri ?: return@DownloadsScreen
                            val send = Intent(Intent.ACTION_SEND)
                                .setType(d.mime ?: "video/*")
                                .putExtra(Intent.EXTRA_STREAM, Uri.parse(uri))
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            context.startActivity(Intent.createChooser(send, null))
                        },
                    )
                    Screen.Settings -> SettingsScreen(onBack = { screen = settingsReturnTo })
                }
            }
        }

        // Full-screen video sits on top of everything, including the bars.
        fullscreenView?.let { FullscreenVideo(it, onExit = browser::exitFullscreen) }
    }

    if (showSite && !tab.isHome) {
        SiteSheet(
            tab = tab,
            blockedCount = blocked[tab.id] ?: 0,
            blockerOn = adblockOn,
            siteAllowed = AdBlocker.site(tab.host) in allowedSites,
            onDismiss = { showSite = false },
            onSetSiteAllowed = { allow -> browser.setAdsAllowedHere(allow) },
            onOpenSettings = { showSite = false; openSettings() },
        )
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

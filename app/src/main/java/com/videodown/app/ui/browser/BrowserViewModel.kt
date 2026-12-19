package com.videodown.app.ui.browser

import android.annotation.SuppressLint
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.view.View
import android.view.ViewGroup
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Owns the tabs and their WebViews.
 *
 * WebViews live here (not in the composable) so a page keeps its state while you look at
 * Downloads or Settings. Each WebView is built on a MutableContextWrapper: while it is on
 * screen its base context is the Activity, otherwise the Application, so the Activity
 * never leaks.
 */
class BrowserViewModel(app: Application) : AndroidViewModel(app) {

    private val webViews = HashMap<Long, WebView>()
    private var nextId = 1L

    private val _tabs = MutableStateFlow(listOf(TabInfo(id = nextId++)))
    val tabs: StateFlow<List<TabInfo>> = _tabs.asStateFlow()

    private val _currentId = MutableStateFlow(_tabs.value.first().id)
    val currentId: StateFlow<Long> = _currentId.asStateFlow()

    /** The page's full-screen video view, or null. */
    private val _fullscreen = MutableStateFlow<View?>(null)
    val fullscreen: StateFlow<View?> = _fullscreen.asStateFlow()
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null

    /** Short messages for a toast ("No app can open this link"). */
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val currentTab: TabInfo
        get() = _tabs.value.firstOrNull { it.id == _currentId.value } ?: _tabs.value.first()

    /** The WebView for a tab, created on first use. */
    fun webView(id: Long): WebView = webViews.getOrPut(id) { createWebView(id) }

    // ---- Navigation -------------------------------------------------------------------

    fun load(input: String) {
        val url = UrlInput.toUrl(input)
        if (url.isEmpty()) return
        val id = _currentId.value
        update(id) { it.copy(url = url, error = null, loading = true, progress = 5) }
        webView(id).loadUrl(url)
    }

    fun reload() {
        val tab = currentTab
        if (tab.isHome) return
        val wv = webViews[tab.id]
        if (wv == null || tab.error != null) load(tab.url) else wv.reload()
    }

    fun stop() {
        webViews[_currentId.value]?.stopLoading()
        update(_currentId.value) { it.copy(loading = false) }
    }

    /** True when Back has something to do (page history, or leaving a page for Home). */
    fun canGoBack(tab: TabInfo = currentTab): Boolean = tab.canGoBack || !tab.isHome

    fun goBack() {
        val tab = currentTab
        val wv = webViews[tab.id]
        when {
            wv != null && wv.canGoBack() -> wv.goBack()
            !tab.isHome -> goHome(tab.id)
        }
    }

    fun goForward() {
        webViews[_currentId.value]?.takeIf { it.canGoForward() }?.goForward()
    }

    /** Back past the first page returns to the Home page; the old WebView is thrown away. */
    private fun goHome(id: Long) {
        webViews.remove(id)?.let(::destroy)
        update(id) { TabInfo(id) }
    }

    // ---- Tabs ---------------------------------------------------------------------------

    fun newTab() {
        val tab = TabInfo(nextId++)
        _tabs.update { it + tab }
        select(tab.id)
    }

    fun select(id: Long) {
        if (id == _currentId.value) return
        webViews[_currentId.value]?.onPause()   // stop sound/video in the tab we leave
        _currentId.value = id
        webViews[id]?.onResume()
    }

    fun close(id: Long) {
        webViews.remove(id)?.let(::destroy)
        val rest = _tabs.value.filter { it.id != id }
        if (rest.isEmpty()) {
            val fresh = TabInfo(nextId++)
            _tabs.value = listOf(fresh)
            _currentId.value = fresh.id
        } else {
            _tabs.value = rest
            if (_currentId.value == id) {
                _currentId.value = rest.last().id
                webViews[rest.last().id]?.onResume()
            }
        }
    }

    fun exitFullscreen() {
        fullscreenCallback?.onCustomViewHidden()
        fullscreenCallback = null
        _fullscreen.value = null
    }

    override fun onCleared() {
        webViews.values.forEach(::destroy)
        webViews.clear()
    }

    // ---- WebView setup ------------------------------------------------------------------

    private fun update(id: Long, change: (TabInfo) -> TabInfo) =
        _tabs.update { list -> list.map { if (it.id == id) change(it) else it } }

    private fun destroy(wv: WebView) {
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.stopLoading()
        wv.destroy()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(id: Long): WebView =
        WebView(MutableContextWrapper(getApplication<Application>())).apply {
            setBackgroundColor(Color.BLACK)   // avoids a white flash before the page paints
            settings.apply {
                javaScriptEnabled = true      // most video sites need it
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = true
                loadWithOverviewMode = true
                useWideViewPort = true
                builtInZoomControls = true
                displayZoomControls = false
                setSupportMultipleWindows(false)          // pop-up windows open nothing
                javaScriptCanOpenWindowsAutomatically = false
                allowFileAccess = false
                allowContentAccess = false
            }
            webViewClient = PageClient(id)
            webChromeClient = ChromeClient(id)
            setDownloadListener { _, _, _, _, _ ->
                _messages.tryEmit("Saving files from pages arrives in Step 4")
            }
        }

    private fun isBlank(url: String?) = url == null || url == "about:blank"

    private inner class PageClient(private val id: Long) : WebViewClient() {

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            if (isBlank(url)) return
            update(id) { it.copy(url = url!!, loading = true, error = null) }
        }

        override fun onPageFinished(view: WebView, url: String?) {
            if (isBlank(url)) return
            update(id) {
                it.copy(
                    loading = false,
                    progress = 100,
                    title = view.title.orEmpty(),
                    canGoBack = view.canGoBack(),
                    canGoForward = view.canGoForward(),
                )
            }
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            if (isBlank(url)) return
            update(id) { it.copy(url = url!!, canGoBack = view.canGoBack(), canGoForward = view.canGoForward()) }
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) {
                update(id) { it.copy(loading = false, error = error.description?.toString() ?: "Unknown error") }
            }
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            handler.cancel()   // never load pages with a broken certificate
            update(id) { it.copy(loading = false, error = "This site's security certificate isn't trusted.") }
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val uri = request.url
            return when (uri.scheme?.lowercase()) {
                "http", "https", "about", "data", "blob" -> false   // let the WebView handle it
                "javascript" -> true
                "intent" -> { openIntentUri(view, uri.toString()); true }
                else -> { openExternal(uri); true }                  // tel:, mailto:, market:, app links
            }
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            // The page's process crashed or was killed for memory. Drop the WebView instead of crashing the app.
            if (webViews[id] === view) webViews.remove(id)
            destroy(view)
            update(id) { it.copy(loading = false, error = "This page stopped working.") }
            return true
        }
    }

    private inner class ChromeClient(private val id: Long) : WebChromeClient() {

        override fun onProgressChanged(view: WebView, newProgress: Int) {
            update(id) { it.copy(progress = newProgress, loading = newProgress < 100) }
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            update(id) { it.copy(title = title.orEmpty()) }
        }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            if (_fullscreen.value != null) {
                callback.onCustomViewHidden()
                return
            }
            fullscreenCallback = callback
            _fullscreen.value = view
        }

        override fun onHideCustomView() {
            fullscreenCallback = null
            _fullscreen.value = null
        }

        // A downloader has no business using the camera, mic or location.
        override fun onPermissionRequest(request: PermissionRequest) = request.deny()

        override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback) =
            callback.invoke(origin, false, false)
    }

    // ---- Links to other apps --------------------------------------------------------------

    private fun openExternal(uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW, uri)
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            getApplication<Application>().startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            _messages.tryEmit("No app can open this link")
        }
    }

    /** intent:// links (used by many sites to open their app). Locked down so a page can't start private app screens. */
    private fun openIntentUri(view: WebView, raw: String) {
        val intent = try {
            Intent.parseUri(raw, Intent.URI_INTENT_SCHEME)
        } catch (_: Exception) {
            _messages.tryEmit("This link is broken")
            return
        }
        intent.addCategory(Intent.CATEGORY_BROWSABLE)
        intent.component = null
        intent.selector = null
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            getApplication<Application>().startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            val fallback = intent.getStringExtra("browser_fallback_url")
            if (fallback != null && (fallback.startsWith("https://") || fallback.startsWith("http://"))) {
                view.loadUrl(fallback)
            } else {
                _messages.tryEmit("No app can open this link")
            }
        }
    }
}

package com.videodown.app.ui.browser

import android.net.Uri

/** What the UI needs to know about one tab. The WebView itself lives in BrowserViewModel. */
data class TabInfo(
    val id: Long,
    val url: String = "",            // "" = the tab shows the Home page
    val title: String = "",
    val progress: Int = 0,           // 0..100
    val loading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val error: String? = null,       // main-page load error, shown with a Retry button
) {
    val isHome: Boolean get() = url.isEmpty()
    val isSecure: Boolean get() = url.startsWith("https://")
    val host: String
        get() = runCatching { Uri.parse(url).host }.getOrNull()?.removePrefix("www.") ?: url
    val displayTitle: String
        get() = when {
            isHome -> "New tab"
            title.isNotBlank() && title != url -> title
            else -> host
        }
}

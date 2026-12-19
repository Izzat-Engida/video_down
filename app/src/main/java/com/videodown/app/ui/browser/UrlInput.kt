package com.videodown.app.ui.browser

import java.net.URLEncoder

/** Turns what the user typed in the address bar into a URL to load. */
object UrlInput {
    const val SEARCH_URL = "https://duckduckgo.com/?q="

    private val hasScheme = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")
    private val hostLike = Regex("^[^\\s/?#]+\\.[^\\s/?#]{2,}([/?#].*)?$")
    private val localHost = Regex("^(localhost|\\d{1,3}(\\.\\d{1,3}){3})(:\\d+)?([/?#].*)?$")

    /**
     * "https://x.com"  -> unchanged
     * "x.com/page"     -> "https://x.com/page"
     * "cat videos"     -> DuckDuckGo search
     */
    fun toUrl(input: String): String {
        val text = input.trim()
        return when {
            text.isEmpty() -> ""
            hasScheme.containsMatchIn(text) && !text.contains(' ') && looksLikeUrlWithScheme(text) -> text
            localHost.matches(text) -> "http://$text"
            hostLike.matches(text) -> "https://$text"
            else -> SEARCH_URL + URLEncoder.encode(text, "UTF-8")
        }
    }

    // "http://…", "https://…", "about:…" count as URLs; "note: buy milk" does not.
    private fun looksLikeUrlWithScheme(text: String): Boolean {
        val scheme = text.substringBefore(':').lowercase()
        return scheme in setOf("http", "https", "about") ||
            (text.contains("://") && scheme != "javascript" && scheme != "file")
    }
}

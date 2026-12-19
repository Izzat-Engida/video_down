package com.videodown.app.adblock

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.webkit.WebResourceResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.util.Arrays

/**
 * Blocks requests to known ad / tracker domains.
 *
 * The block list (assets/adblock/domains.txt, from StevenBlack/hosts, MIT) has ~92k domains.
 * Instead of keeping 92k Strings (~15 MB), each domain is kept as a 64-bit fingerprint in a
 * sorted LongArray (~0.7 MB) and looked up with a binary search. A request is blocked when its
 * host, or any parent of it (ads.x.example.com → x.example.com → example.com), is listed.
 *
 * Called from WebView background threads: all state is immutable or volatile.
 */
object AdBlocker {
    private const val PREFS = "adblock"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_ALLOWED = "allowed_sites"

    private lateinit var prefs: SharedPreferences
    @Volatile private var hashes = LongArray(0)

    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    /** Sites where the user turned the blocker off ("example.com"). */
    private val _allowedSites = MutableStateFlow<Set<String>>(emptySet())
    val allowedSites: StateFlow<Set<String>> = _allowedSites.asStateFlow()

    private val _domainCount = MutableStateFlow(0)
    val domainCount: StateFlow<Int> = _domainCount.asStateFlow()

    /** Called once from App.onCreate. Loading the list takes a moment, so it runs in the background. */
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _enabled.value = prefs.getBoolean(KEY_ENABLED, true)
        _allowedSites.value = prefs.getStringSet(KEY_ALLOWED, emptySet()).orEmpty().toSet()
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val list = LongArrayBuilder()
            app.assets.open("adblock/domains.txt").bufferedReader().useLines { lines ->
                lines.forEach { d -> if (d.isNotBlank()) list.add(hash(d.trim())) }
            }
            val arr = list.toArray()
            Arrays.sort(arr)
            hashes = arr
            _domainCount.value = arr.size
        }
    }

    fun setEnabled(on: Boolean) {
        _enabled.value = on
        prefs.edit().putBoolean(KEY_ENABLED, on).apply()
    }

    fun isSiteAllowed(host: String?): Boolean = host != null && site(host) in _allowedSites.value

    /** Turn blocking off (allowed = true) or back on for one site. */
    fun setSiteAllowed(host: String, allowed: Boolean) {
        val s = site(host)
        val next = if (allowed) _allowedSites.value + s else _allowedSites.value - s
        _allowedSites.value = next
        prefs.edit().putStringSet(KEY_ALLOWED, next).apply()
    }

    fun clearAllowedSites() {
        _allowedSites.value = emptySet()
        prefs.edit().remove(KEY_ALLOWED).apply()
    }

    /** Is blocking active on a page from [pageHost]? */
    fun activeFor(pageHost: String?): Boolean = _enabled.value && !isSiteAllowed(pageHost)

    /**
     * Should a request to [url], made by a page on [pageHost], be blocked?
     * Requests to the page's own host are never blocked (that would break the site itself).
     */
    fun shouldBlock(url: String, pageHost: String?): Boolean {
        if (!activeFor(pageHost)) return false
        val list = hashes
        if (list.isEmpty()) return false
        val host = hostOf(url) ?: return false
        if (pageHost != null && host == pageHost.lowercase()) return false
        var h: String = host
        while (true) {
            if (Arrays.binarySearch(list, hash(h)) >= 0) return true
            val dot = h.indexOf('.')
            if (dot < 0 || h.indexOf('.', dot + 1) < 0) return false   // stop at "example.com"
            h = h.substring(dot + 1)
        }
    }

    /** What a blocked request gets back: an empty "403 Blocked" (fails fast, no retries). */
    fun blockedResponse() = WebResourceResponse(
        "text/plain", "utf-8", 403, "Blocked", mapOf("Cache-Control" to "no-store"), ByteArrayInputStream(ByteArray(0)),
    )

    fun site(host: String): String = host.lowercase().removePrefix("www.")

    private fun hostOf(url: String): String? = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull()

    /** FNV-1a 64-bit: fast, and collisions among ~100k domains are practically impossible. */
    private fun hash(s: String): Long {
        var h = -0x340d631b7bdddcdbL   // 0xcbf29ce484222325
        for (c in s) {
            h = h xor c.code.toLong()
            h *= 0x100000001b3L
        }
        return h
    }

    private class LongArrayBuilder {
        private var data = LongArray(100_000)
        private var size = 0
        fun add(v: Long) {
            if (size == data.size) data = data.copyOf(size * 2)
            data[size++] = v
        }
        fun toArray(): LongArray = data.copyOf(size)
    }

    /**
     * Hides empty ad boxes left on the page. Deliberately conservative: only selectors that
     * are ad slots on every site, so normal page content is never hidden.
     */
    const val HIDE_ADS_JS = """
(function () {
  if (document.getElementById('__vd_hide_ads')) return;
  var s = document.createElement('style');
  s.id = '__vd_hide_ads';
  s.textContent = 'ins.adsbygoogle,.adsbygoogle,[id^="div-gpt-ad"],[id^="google_ads_iframe"],' +
    'iframe[src*="doubleclick.net"],iframe[src*="googlesyndication.com"],iframe[src*="amazon-adsystem.com"],' +
    'amp-ad,amp-embed[type="ad"],[data-ad-slot],[data-google-query-id]{display:none!important}';
  (document.head || document.documentElement).appendChild(s);
})();
"""
}

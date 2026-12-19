package com.videodown.app.detect

import android.webkit.CookieManager
import java.net.HttpURLConnection
import java.net.URL

/**
 * Asks the server how big a file is and what type it is, without downloading it:
 * a HEAD request, or if the server refuses that, a GET for just the first byte.
 * Sends the same cookies / Referer / User-Agent the page used, or many sites answer 403.
 * Blocking: call from Dispatchers.IO.
 */
object MediaProbe {

    data class Result(val bytes: Long?, val mime: String?)

    fun probe(url: String, pageUrl: String, headers: Map<String, String>): Result? {
        head(url, pageUrl, headers)?.let { if (it.bytes != null || it.mime != null) return it }
        return firstByte(url, pageUrl, headers)
    }

    private fun head(url: String, pageUrl: String, headers: Map<String, String>): Result? =
        request(url, pageUrl, headers, "HEAD", range = false) { c ->
            if (c.responseCode !in 200..299) return@request null
            Result(c.getHeaderFieldLong("Content-Length", -1).takeIf { it > 0 }, c.contentType)
        }

    private fun firstByte(url: String, pageUrl: String, headers: Map<String, String>): Result? =
        request(url, pageUrl, headers, "GET", range = true) { c ->
            if (c.responseCode !in 200..299) return@request null
            // "Content-Range: bytes 0-0/52428800" → total size
            val total = c.getHeaderField("Content-Range")?.substringAfter('/', "")?.toLongOrNull()
            val length = if (c.responseCode == 200) c.getHeaderFieldLong("Content-Length", -1).takeIf { it > 0 } else null
            Result(total ?: length, c.contentType)
        }

    private inline fun request(
        url: String,
        pageUrl: String,
        headers: Map<String, String>,
        method: String,
        range: Boolean,
        read: (HttpURLConnection) -> Result?,
    ): Result? {
        val c = runCatching { URL(url).openConnection() as HttpURLConnection }.getOrNull() ?: return null
        return try {
            c.requestMethod = method
            c.instanceFollowRedirects = true
            c.connectTimeout = 8_000
            c.readTimeout = 8_000
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (headers.keys.none { it.equals("Referer", true) } && pageUrl.isNotEmpty()) {
                c.setRequestProperty("Referer", pageUrl)
            }
            CookieManager.getInstance().getCookie(url)?.let { c.setRequestProperty("Cookie", it) }
            if (range) c.setRequestProperty("Range", "bytes=0-0")
            read(c)
        } catch (_: Exception) {
            null
        } finally {
            if (range) runCatching { c.inputStream.close() }
            c.disconnect()
        }
    }
}

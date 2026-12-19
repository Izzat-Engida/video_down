package com.videodown.app.stream

import android.webkit.CookieManager
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** One quality of a stream, as offered on the "Video found" card. */
data class StreamVariant(
    val id: String,            // HLS: the quality's playlist URL · DASH: representation id
    val audioId: String?,      // HLS: separate audio playlist URL · DASH: audio representation id
    val label: String,         // "1080p", "720p", "Audio", "Original"
    val height: Int,
    val estBytes: Long?,       // bitrate × duration (an estimate)
)

/** What a playlist/manifest says about a stream. */
data class StreamInfo(
    val variants: List<StreamVariant>,   // best first
    val subPlaylists: Set<String>,       // URLs that belong to this stream (not separate videos)
    val durationSec: Double,
    val isLive: Boolean,
    val drm: Boolean,
) {
    /** Why this stream can't be downloaded, or null if it can. */
    val blockedReason: String?
        get() = when {
            drm -> "DRM-protected: can't be downloaded"
            isLive -> "Live stream: can't be downloaded"
            variants.isEmpty() -> "No playable qualities found"
            else -> null
        }
}

object StreamFetch {
    private const val MAX_TEXT = 8 * 1024 * 1024

    /** GET a playlist/manifest as text, with the page's cookies and headers. Blocking (IO thread). */
    fun text(url: String, pageUrl: String, headers: Map<String, String>): String {
        val c = connect(url, pageUrl, headers, null)
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode} for playlist")
            val bytes = c.inputStream.use { it.readBytes() }
            if (bytes.size > MAX_TEXT) throw IOException("Playlist too large")
            return String(bytes, Charsets.UTF_8)
        } finally {
            c.disconnect()
        }
    }

    fun connect(url: String, pageUrl: String, headers: Map<String, String>, range: LongRange?): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = true
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        if (headers.keys.none { it.equals("Referer", true) } && pageUrl.isNotEmpty()) c.setRequestProperty("Referer", pageUrl)
        CookieManager.getInstance().getCookie(url)?.let { c.setRequestProperty("Cookie", it) }
        if (range != null) c.setRequestProperty("Range", "bytes=${range.first}-${range.last}")
        return c
    }

    /** Read a stream's playlist(s) and list what can be downloaded. Blocking (IO thread). */
    fun inspect(url: String, isDash: Boolean, pageUrl: String, headers: Map<String, String>): StreamInfo {
        val text = text(url, pageUrl, headers)
        return if (isDash || text.trimStart().startsWith("<")) inspectDash(text, url) else inspectHls(text, url, pageUrl, headers)
    }

    private fun inspectHls(text: String, url: String, pageUrl: String, headers: Map<String, String>): StreamInfo {
        if (!Hls.isMaster(text)) {
            val media = Hls.parseMedia(text, url)
            return StreamInfo(
                variants = listOf(StreamVariant(url, null, "Original", 0, null)),
                subPlaylists = emptySet(),
                durationSec = media.durationSec,
                isLive = media.isLive,
                drm = media.drm,
            )
        }
        val variants = Hls.parseMaster(text, url)
        // Every quality has the same length: read one quality's playlist for duration / DRM / live.
        val sample = variants.maxByOrNull { it.bandwidth }
        val media = sample?.let { runCatching { Hls.parseMedia(text(it.url, pageUrl, headers), it.url) }.getOrNull() }
        val duration = media?.durationSec ?: 0.0
        val list = variants
            .sortedByDescending { it.height * 100_000L + it.bandwidth / 1000 }
            .distinctBy { if (it.height > 0) "h${it.height}" else "b${it.bandwidth / 100_000}" }
            .map { v ->
                StreamVariant(
                    id = v.url,
                    audioId = v.audioUrl,
                    label = if (v.height > 0) heightLabel(v.height) else "${v.bandwidth / 1000} kbps",
                    height = v.height,
                    estBytes = if (duration > 0 && v.bandwidth > 0) (v.bandwidth * duration / 8).toLong() else null,
                )
            }
        return StreamInfo(
            variants = list,
            subPlaylists = variants.flatMap { listOfNotNull(it.url, it.audioUrl) }.toSet(),
            durationSec = duration,
            isLive = media?.isLive ?: false,
            drm = media?.drm ?: false,
        )
    }

    private fun inspectDash(text: String, url: String): StreamInfo {
        val m = Dash.parse(text, url)
        val audio = m.audios.firstOrNull()
        val videos = m.videos.distinctBy { if (it.height > 0) it.height.toLong() else it.bandwidth }
        val variants = if (videos.isNotEmpty()) {
            videos.map { v ->
                val bw = v.bandwidth + (audio?.bandwidth ?: 0)
                StreamVariant(
                    id = v.id,
                    audioId = audio?.id,
                    label = if (v.height > 0) heightLabel(v.height) else "${v.bandwidth / 1000} kbps",
                    height = v.height,
                    estBytes = if (m.durationSec > 0 && bw > 0) (bw * m.durationSec / 8).toLong() else null,
                )
            }
        } else {
            listOfNotNull(audio?.let { StreamVariant(it.id, null, "Audio", 0, (it.bandwidth * m.durationSec / 8).toLong()) })
        }
        return StreamInfo(variants, emptySet(), m.durationSec, m.isLive, m.drm)
    }

    fun heightLabel(h: Int): String = if (h >= 2160) "4K" else "${h}p"
}

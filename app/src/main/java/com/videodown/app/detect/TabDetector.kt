package com.videodown.app.detect

import com.videodown.app.data.DetectedVideo
import com.videodown.app.data.QualityOption
import com.videodown.app.stream.StreamInfo
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Collects everything that looks like a video on one tab's current page and turns it into
 * a list of [DetectedVideo]s for the UI.
 *
 * Two inputs:
 *  - network: every request the page makes ([onRequest], called on a WebView background thread)
 *  - page script: <video> elements and video links ([onPageScript], called on the main thread)
 *
 * All state is guarded by one lock because those two callers run on different threads.
 */
class TabDetector {

    private data class NetHit(val url: String, val kind: MediaKind, val headers: Map<String, String>)
    private data class Source(val url: String, val type: String, val label: String)
    private data class DomVideo(
        val sources: List<Source>, val w: Int, val h: Int, val duration: Double, val playing: Boolean, val poster: String,
    )
    private data class Link(val url: String, val text: String)
    private data class Frame(val title: String, val image: String, val videos: List<DomVideo>, val links: List<Link>)
    private data class Probe(val bytes: Long?, val mime: String?)

    private val lock = Any()
    private var pageUrl = ""
    private var pageTitle = ""
    private val network = LinkedHashMap<String, NetHit>()
    private val frames = LinkedHashMap<String, Frame>()   // frame URL → what its script reported
    private val probes = HashMap<String, Probe>()         // url → result of the size/type check
    private val maybeMedia = HashMap<String, Map<String, String>>()  // extensionless requests worth a type check
    private val probeQueue = LinkedHashSet<String>()
    private var probesUsed = 0
    private var lastHeaders: Map<String, String> = emptyMap()
    private val streamInfo = HashMap<String, StreamInfo?>()      // playlist URL → what it contains (null = couldn't read)
    private val streamQueue = LinkedHashSet<String>()
    private val subPlaylists = HashSet<String>()                 // quality/audio playlists of a known stream

    /** A new page started: forget the old page's videos. */
    fun reset(url: String) = synchronized(lock) {
        pageUrl = url
        pageTitle = ""
        network.clear(); frames.clear(); maybeMedia.clear(); probeQueue.clear()
        streamInfo.clear(); streamQueue.clear(); subPlaylists.clear()
        probesUsed = 0
    }

    fun pageUrl(): String = synchronized(lock) { pageUrl }

    /**
     * A request the page made. Returns true if the list may have changed.
     * Cheap on purpose: it runs for every image, script and font too.
     */
    fun onRequest(url: String, headers: Map<String, String>): Boolean {
        if (!MediaUrl.isHttp(url)) return false
        val kind = MediaUrl.kindOf(url)
        synchronized(lock) {
            if (kind == null) {
                // Players fetch media with a Range header; extensionless ones get a type check.
                val hasRange = headers.keys.any { it.equals("Range", ignoreCase = true) }
                if (hasRange && url !in maybeMedia && probesUsed < MAX_PROBES) {
                    maybeMedia[url] = keep(headers)
                    queueProbe(url)
                }
                return false
            }
            if (!kind.isStream && MediaUrl.looksLikeSegment(url)) return false
            if (kind.isStream && url in subPlaylists) return false
            if (network.containsKey(url)) return false
            if (kind.isStream) streamQueue += url
            network[url] = NetHit(url, kind, keep(headers))
            lastHeaders = keep(headers)
            if (!kind.isStream) queueProbe(url)
            return true
        }
    }

    /** JSON from [DetectorScript]. Returns true if the list may have changed. */
    fun onPageScript(json: String): Boolean {
        val frame = runCatching { parseFrame(json) }.getOrNull() ?: return false
        synchronized(lock) {
            val (frameUrl, data) = frame
            if (frames[frameUrl] == data) return false
            frames[frameUrl] = data
            if (frameUrl.substringBefore('#') == pageUrl.substringBefore('#') && data.title.isNotBlank()) {
                pageTitle = data.title
            }
            data.videos.flatMap { it.sources }.forEach { if (!(MediaUrl.kindOf(it.url, it.type)?.isStream ?: false)) queueProbe(it.url) }
            data.links.forEach { if (MediaUrl.kindOf(it.url)?.isStream == false) queueProbe(it.url) }
            return true
        }
    }

    /** Stream playlists that still need reading (each is handed out once). */
    fun takeStreamChecks(): List<String> = synchronized(lock) {
        val out = streamQueue.toList()
        streamQueue.clear()
        out
    }

    /** What a stream's playlist contains. Its quality/audio playlists stop counting as separate videos. */
    fun onStreamInfo(url: String, info: StreamInfo?) = synchronized(lock) {
        streamInfo[url] = info
        if (info != null) {
            subPlaylists += info.subPlaylists
            info.subPlaylists.forEach { network.remove(it) }
        }
    }

    /** URLs that still need a size/type check (each is handed out once). */
    fun takeProbes(): List<String> = synchronized(lock) {
        val out = probeQueue.toList()
        probeQueue.clear()
        out
    }

    fun headersFor(url: String): Map<String, String> = synchronized(lock) {
        network[url]?.headers ?: maybeMedia[url] ?: lastHeaders
    }

    /** Result of a size/type check. Turns a confirmed extensionless request into a video. */
    fun onProbe(url: String, bytes: Long?, mime: String?) = synchronized(lock) {
        probes[url] = Probe(bytes, mime)
        val extensionless = maybeMedia.remove(url)
        if (extensionless != null) {
            val kind = MediaUrl.kindOf(url, mime)
            if (kind != null && mime?.startsWith("video/") == true) network[url] = NetHit(url, kind, extensionless)
        }
    }

    /** The current list, best candidates first. */
    fun snapshot(): List<DetectedVideo> = synchronized(lock) {
        val used = HashSet<String>()
        val scored = ArrayList<Pair<Int, DetectedVideo>>()

        // 1. <video> elements (all frames). They know size and duration.
        frames.values.flatMap { it.videos }.forEachIndexed { i, v ->
            val opts = v.sources
                .filter { it.url !in used && !isRejected(it.url) && kindOf(it.url, it.type) != null }
                .map { s ->
                    used += s.url
                    val singleSource = v.sources.size == 1
                    val label = s.label.takeIf { it.isNotBlank() }?.let(::normalizeLabel)
                        ?: MediaUrl.heightHint(s.url)?.let(::heightLabel)
                        ?: if (singleSource && v.h > 0) heightLabel(v.h) else null
                    option(s.url, label, kindOf(s.url, s.type))
                }
            if (opts.isEmpty()) return@forEachIndexed   // blob: players are caught from the network instead
            val firstSource = v.sources.first { it.url == opts.first().url }
            val kind = kindOf(firstSource.url, firstSource.type) ?: MediaKind.MP4
            val score = 100 + (if (v.playing) 50 else 0) + (v.w * v.h / 20_000).coerceAtMost(40) - i
            scored += score to video(opts, kind, durationLabel(v.duration), poster = v.poster.ifBlank { null })
        }

        // 2. Links to video files ("Download 1080p" buttons on stock sites).
        val links = frames.values.flatMap { it.links }.filter { it.url !in used && !isRejected(it.url) }
            .distinctBy { it.url }
        val directLinks = links.filter { MediaUrl.kindOf(it.url)?.isStream == false }
        if (directLinks.isNotEmpty()) {
            val opts = directLinks.map { l ->
                used += l.url
                val label = linkLabel(l.text, l.url)
                option(l.url, label, MediaUrl.kindOf(l.url))
            }
            scored += 80 to video(opts, MediaUrl.kindOf(opts.first().url) ?: MediaKind.MP4, "")
        }

        // 3. Files and streams seen on the network but not in the page (players that use blob: URLs).
        // If such a blob: player is playing right now, its stream is the page's main video.
        val blobPlayer = frames.values.flatMap { it.videos }.firstOrNull { it.playing && it.sources.isEmpty() }
        val blobPlaying = blobPlayer != null
        val streamScore = if (blobPlaying) 160 else 60
        val seenStreamHosts = HashSet<String>()
        network.values.forEach { hit ->
            if (hit.url in used || isRejected(hit.url)) return@forEach
            used += hit.url
            if (hit.kind.isStream) {
                // The first playlist of a host is the master; later ones are its quality variants (Step 5 lists those).
                val host = MediaUrl.hostOf(hit.url).orEmpty() + hit.kind
                if (!seenStreamHosts.add(host)) return@forEach
                val info = streamInfo[hit.url]
                val options = info?.variants?.takeIf { it.isNotEmpty() }?.map { v ->
                    QualityOption(
                        label = v.label,
                        sizeMb = v.estBytes?.let { b -> (b / 1_048_576).toInt().coerceAtLeast(1) },
                        url = hit.url,
                        variantId = v.id,
                        audioId = v.audioId,
                        approx = true,
                    )
                } ?: listOf(QualityOption("Auto", null, hit.url))
                val fromPlayer = blobPlayer?.let { durationLabel(it.duration) }.orEmpty()
                scored += streamScore to video(
                    options, hit.kind,
                    duration = fromPlayer.ifEmpty { info?.let { durationLabel(it.durationSec) }.orEmpty() },
                    headers = hit.headers,
                    poster = blobPlayer?.poster?.ifBlank { null },
                ).copy(blockedReason = info?.blockedReason)
            } else {
                val label = MediaUrl.heightHint(hit.url)?.let(::heightLabel)
                scored += 40 to video(listOf(option(hit.url, label, hit.kind)), hit.kind, "", hit.headers)
            }
        }

        // Only the top video is "the page's video" and gets the page title as its name;
        // the rest (previews, related clips) are named after their own files.
        val names = HashSet<String>()
        val pageImage = frames.values.firstOrNull { it.image.isNotBlank() }?.image
        scored.sortedByDescending { it.first }.mapIndexed { i, (_, v) ->
            val base = MediaUrl.baseName(if (i == 0) pageTitle.ifBlank { null } else null, v.options.first().url)
            var name = base
            var n = 2
            while (!names.add(name)) name = "$base-${n++}"
            // The page's preview image (og:image) only describes the page's main video.
            v.copy(fileName = name, posterUrl = v.posterUrl ?: if (i == 0) pageImage else null)
        }
    }

    // ---- helpers --------------------------------------------------------------------------

    /** Kind from the URL, the page's type="…", or the checked MIME type. */
    private fun kindOf(url: String, type: String): MediaKind? =
        MediaUrl.kindOf(url, type.ifBlank { probes[url]?.mime })

    private fun queueProbe(url: String) {
        if (url in probes || probesUsed >= MAX_PROBES) return
        if (probeQueue.add(url)) probesUsed++
    }

    /** A checked URL that turned out not to be a video (an HTML page, an image...). */
    private fun isRejected(url: String): Boolean {
        val mime = probes[url]?.mime?.lowercase() ?: return false
        return !(mime.startsWith("video/") || mime.startsWith("application/octet-stream") ||
            "mpegurl" in mime || "dash" in mime || mime.startsWith("binary/"))
    }

    private fun option(url: String, label: String?, kind: MediaKind?): QualityOption {
        val bytes = probes[url]?.bytes
        val mb = bytes?.takeIf { it > 0 }?.let { (it / 1_048_576.0).roundToInt().coerceAtLeast(1) }
        return QualityOption(label ?: (kind?.label ?: "Original"), mb, url)
    }

    private fun video(
        options: List<QualityOption>,
        kind: MediaKind,
        duration: String,
        headers: Map<String, String> = lastHeaders,
        poster: String? = null,
    ): DetectedVideo {
        val sorted = options.sortedByDescending { qualityRank(it.label) }
        val first = sorted.first().url
        return DetectedVideo(
            id = first,
            fileName = "",   // named in snapshot(), once the order is known
            format = kind.label,
            durationLabel = if (kind.isStream && duration.isEmpty()) "Stream" else duration,
            options = sorted,
            thumbColor = THUMBS[abs(first.hashCode()) % THUMBS.size],
            pageUrl = pageUrl,
            headers = headers,
            posterUrl = poster,
        )
    }

    private fun keep(headers: Map<String, String>): Map<String, String> =
        headers.filterKeys { k -> KEEP_HEADERS.any { it.equals(k, ignoreCase = true) } }

    private fun parseFrame(json: String): Pair<String, Frame> {
        val o = JSONObject(json)
        val videos = o.optJSONArray("videos")?.let { arr ->
            (0 until arr.length()).map { i ->
                val v = arr.getJSONObject(i)
                val src = v.optJSONArray("sources")
                DomVideo(
                    sources = (0 until (src?.length() ?: 0)).mapNotNull { j ->
                        val s = src!!.getJSONObject(j)
                        val url = s.optString("url")
                        if (MediaUrl.isHttp(url)) Source(url, s.optString("type"), s.optString("label")) else null
                    },
                    w = v.optInt("w"),
                    h = v.optInt("h"),
                    duration = v.optDouble("duration", 0.0),
                    playing = v.optBoolean("playing"),
                    poster = v.optString("poster").takeIf(MediaUrl::isHttp).orEmpty(),
                )
            }
        }.orEmpty()
        val links = o.optJSONArray("links")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                val l = arr.getJSONObject(i)
                val url = l.optString("url")
                if (MediaUrl.isHttp(url)) Link(url, l.optString("text")) else null
            }
        }.orEmpty()
        val image = o.optString("image").takeIf(MediaUrl::isHttp).orEmpty()
        return o.optString("frame") to Frame(o.optString("title"), image, videos, links)
    }

    companion object {
        private const val MAX_PROBES = 16
        private val KEEP_HEADERS = listOf("User-Agent", "Referer", "Origin")
        private val THUMBS = longArrayOf(0xFF334155, 0xFF134E4A, 0xFF1E1B4B, 0xFF431407, 0xFF3F3F46, 0xFF1E3A5F)

        fun heightLabel(h: Int): String = if (h >= 2160) "4K" else "${h}p"

        /** "Download 1080p" → "1080p", "Original file" → "Original", else the first words (never cut mid-word). */
        private fun linkLabel(text: String, url: String): String? {
            MediaUrl.heightHint("$text $url")?.let { return heightLabel(it) }
            if (text.contains("original", ignoreCase = true)) return "Original"
            val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            var out = ""
            for (w in words) {
                val next = if (out.isEmpty()) w else "$out $w"
                if (next.length > 12) break
                out = next
            }
            return out.ifEmpty { null }
        }

        private fun normalizeLabel(raw: String): String =
            MediaUrl.heightHint(raw)?.let(::heightLabel) ?: raw.trim().take(12)

        /** Higher = better. "4K" > "1080p" > "720p" > other labels. */
        fun qualityRank(label: String): Int = when {
            label == "4K" -> 2160
            label.endsWith("p") -> label.dropLast(1).toIntOrNull() ?: 0
            else -> 0
        }

        fun durationLabel(seconds: Double): String = when {
            seconds < 0 -> "Live"
            seconds <= 0.0 || seconds.isNaN() -> ""
            else -> {
                val s = seconds.toLong()
                val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
                if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
            }
        }
    }
}

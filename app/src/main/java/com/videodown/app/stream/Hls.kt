package com.videodown.app.stream

/**
 * Reads HLS playlists (.m3u8). Two kinds exist:
 *  - master playlist: lists qualities (#EXT-X-STREAM-INF) and alternative audio (#EXT-X-MEDIA)
 *  - media playlist: the list of pieces (#EXTINF + URL) for one quality
 */
object Hls {

    data class Variant(
        val url: String,
        val bandwidth: Long,
        val width: Int,
        val height: Int,
        val audioUrl: String?,     // separate audio playlist, if the video has no sound of its own
    )

    data class Key(val method: String, val uri: String?, val iv: ByteArray?, val keyFormat: String?)

    data class MediaPlaylist(
        val segments: List<Segment>,
        val init: Segment?,        // #EXT-X-MAP: fMP4 header piece
        val durationSec: Double,
        val isLive: Boolean,       // no #EXT-X-ENDLIST: the stream never ends
        val drm: Boolean,          // SAMPLE-AES / Widevine / FairPlay: can't (and won't) be decrypted
    ) {
        val isFmp4: Boolean get() = init != null
    }

    fun isMaster(text: String): Boolean = text.contains("#EXT-X-STREAM-INF")

    fun parseMaster(text: String, baseUrl: String): List<Variant> {
        val lines = text.lines().map { it.trim() }
        // GROUP-ID → audio playlist URL (DEFAULT=YES wins)
        val audioGroups = HashMap<String, String>()
        lines.filter { it.startsWith("#EXT-X-MEDIA:") }.forEach { line ->
            val a = attrs(line.substringAfter(':'))
            if (a["TYPE"] != "AUDIO") return@forEach
            val group = a["GROUP-ID"] ?: return@forEach
            val uri = a["URI"] ?: return@forEach   // no URI = the audio is inside the video pieces
            if (group !in audioGroups || a["DEFAULT"] == "YES") audioGroups[group] = resolve(baseUrl, uri)
        }
        val out = ArrayList<Variant>()
        for (i in lines.indices) {
            val line = lines[i]
            if (!line.startsWith("#EXT-X-STREAM-INF:")) continue
            val uri = lines.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") } ?: continue
            val a = attrs(line.substringAfter(':'))
            val (w, h) = a["RESOLUTION"]?.split('x')?.let { (it.getOrNull(0)?.toIntOrNull() ?: 0) to (it.getOrNull(1)?.toIntOrNull() ?: 0) }
                ?: (0 to 0)
            out += Variant(
                url = resolve(baseUrl, uri),
                bandwidth = a["BANDWIDTH"]?.toLongOrNull() ?: a["AVERAGE-BANDWIDTH"]?.toLongOrNull() ?: 0,
                width = w,
                height = h,
                audioUrl = a["AUDIO"]?.let { audioGroups[it] },
            )
        }
        return out
    }

    fun parseMedia(text: String, baseUrl: String): MediaPlaylist {
        val segments = ArrayList<Segment>()
        var init: Segment? = null
        var key: Key? = null
        var drm = false
        var sequence = 0L
        var nextDuration = 0.0
        var nextRange: Pair<Long, Long?>? = null   // length, offset
        var lastRangeEnd = HashMap<String, Long>()
        var total = 0.0
        var ended = false

        for (raw in text.lines()) {
            val line = raw.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> sequence = line.substringAfter(':').toLongOrNull() ?: 0
                line.startsWith("#EXT-X-ENDLIST") -> ended = true
                line.startsWith("#EXT-X-PLAYLIST-TYPE:") -> if (line.endsWith("VOD")) ended = true
                line.startsWith("#EXTINF:") -> nextDuration = line.substringAfter(':').substringBefore(',').toDoubleOrNull() ?: 0.0
                line.startsWith("#EXT-X-BYTERANGE:") -> nextRange = parseRange(line.substringAfter(':'))
                line.startsWith("#EXT-X-KEY:") -> {
                    val a = attrs(line.substringAfter(':'))
                    val method = a["METHOD"] ?: "NONE"
                    val format = a["KEYFORMAT"]
                    key = when {
                        method == "NONE" -> null
                        method == "AES-128" && (format == null || format == "identity") ->
                            Key(method, a["URI"]?.let { resolve(baseUrl, it) }, a["IV"]?.let(::hex), format)
                        else -> { drm = true; Key(method, null, null, format) }
                    }
                }
                line.startsWith("#EXT-X-MAP:") -> {
                    val a = attrs(line.substringAfter(':'))
                    val uri = a["URI"]
                    if (uri != null) {
                        val r = a["BYTERANGE"]?.let(::parseRange)
                        init = Segment(resolve(baseUrl, uri), r?.second ?: r?.let { 0L }, r?.first, null, -1, 0.0)
                    }
                }
                line.startsWith("#") -> Unit   // other tags we don't need
                else -> {
                    val url = resolve(baseUrl, line)
                    val range = nextRange
                    var start: Long? = null
                    var len: Long? = null
                    if (range != null) {
                        len = range.first
                        start = range.second ?: (lastRangeEnd[url] ?: 0L)
                        lastRangeEnd[url] = start + len
                    }
                    segments += Segment(url, start, len, key, sequence, nextDuration)
                    total += nextDuration
                    sequence++
                    nextDuration = 0.0
                    nextRange = null
                }
            }
        }
        return MediaPlaylist(segments, init, total, isLive = !ended, drm = drm)
    }

    /** `KEY="value",OTHER=123` → map. Quoted values may contain commas. */
    fun attrs(s: String): Map<String, String> =
        attrRegex.findAll(s).associate { it.groupValues[1] to it.groupValues[2].trim().removeSurrounding("\"") }

    private val attrRegex = Regex("""([A-Z0-9-]+)=("[^"]*"|[^,]*)""")

    /** "1000@2000" → (length 1000, offset 2000); "1000" → (1000, null). */
    private fun parseRange(s: String): Pair<Long, Long?>? {
        val clean = s.trim().removeSurrounding("\"")
        val len = clean.substringBefore('@').toLongOrNull() ?: return null
        return len to clean.substringAfter('@', "").toLongOrNull()
    }

    private fun hex(s: String): ByteArray? {
        val h = s.removePrefix("0x").removePrefix("0X")
        if (h.length % 2 != 0) return null
        return runCatching { ByteArray(h.length / 2) { i -> h.substring(i * 2, i * 2 + 2).toInt(16).toByte() } }.getOrNull()
    }
}

/** One piece of a stream (shared by HLS and DASH). */
data class Segment(
    val url: String,
    val byteStart: Long?,      // only part of the file (byte range), or null for the whole file
    val byteLength: Long?,
    val key: Hls.Key?,         // AES-128 key for HLS, else null
    val sequence: Long,        // used as the AES IV when the playlist gives none
    val durationSec: Double,
)

fun resolve(base: String, ref: String): String = runCatching { java.net.URL(java.net.URL(base), ref).toString() }.getOrDefault(ref)

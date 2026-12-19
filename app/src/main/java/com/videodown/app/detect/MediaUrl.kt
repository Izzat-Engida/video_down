package com.videodown.app.detect

import android.net.Uri

enum class MediaKind(val label: String, val isStream: Boolean) {
    MP4("MP4", false),
    WEBM("WEBM", false),
    MOV("MOV", false),
    HLS("HLS", true),
    DASH("DASH", true),
}

/** Small helpers that look at a URL (and maybe its MIME type) and say what it is. */
object MediaUrl {

    /** What kind of video this is, or null if it isn't one we handle. */
    fun kindOf(url: String, mime: String? = null): MediaKind? {
        mime?.lowercase()?.substringBefore(';')?.trim()?.let { m ->
            when {
                "mpegurl" in m -> return MediaKind.HLS
                "dash+xml" in m -> return MediaKind.DASH
                m == "video/webm" -> return MediaKind.WEBM
                m == "video/quicktime" -> return MediaKind.MOV
                m.startsWith("video/") -> return MediaKind.MP4
            }
        }
        val path = pathOf(url) ?: return null
        return when {
            path.endsWith(".m3u8") -> MediaKind.HLS
            path.endsWith(".mpd") -> MediaKind.DASH
            path.endsWith(".mp4") || path.endsWith(".m4v") -> MediaKind.MP4
            path.endsWith(".webm") -> MediaKind.WEBM
            path.endsWith(".mov") -> MediaKind.MOV
            else -> null
        }
    }

    fun isHttp(url: String?): Boolean =
        url != null && (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true))

    /** Pieces of a stream (".../seg-12.mp4", "chunk_3.m4s", "init.mp4") are not whole videos. */
    fun looksLikeSegment(url: String): Boolean {
        val path = pathOf(url) ?: return false
        if (path.endsWith(".ts") || path.endsWith(".m4s") || path.endsWith(".aac")) return true
        val name = path.substringAfterLast('/')
        return segmentName.containsMatchIn(name) || "/segment" in path || "/chunk" in path
    }

    /** "…_1080p.mp4", "…-720.mp4", "1920x1080" → 1080 / 720 / 1080. */
    fun heightHint(text: String): Int? =
        heightRegex.find(text)?.groupValues?.get(1)?.toIntOrNull()

    /** A readable, filesystem-safe base name: page title if there is one, else the URL's file name. */
    fun baseName(title: String?, url: String): String {
        val fromTitle = title?.let(::cleanTitle)?.let(::slug).orEmpty()
        if (fromTitle.length >= 3) return fromTitle
        val last = pathOf(url)?.substringAfterLast('/')?.substringBeforeLast('.').orEmpty()
        return slug(last).ifEmpty { "video" }
    }

    fun hostOf(url: String): String? = runCatching { Uri.parse(url).host }.getOrNull()

    fun withoutFragment(url: String): String = url.substringBefore('#')

    /** "File:Big Buck Bunny 4K.webm - Wikimedia Commons" → "Big Buck Bunny 4K". */
    private fun cleanTitle(title: String): String {
        var t = title.split(" - ", " | ", " – ", " — ").first().trim()
        t = t.removePrefix("File:").trim()
        t = t.replace(Regex("\\.(mp4|m4v|webm|mov|mkv|m3u8|mpd)$", RegexOption.IGNORE_CASE), "")
        return t
    }

    private fun pathOf(url: String): String? = runCatching { Uri.parse(url).path }.getOrNull()?.lowercase()

    private fun slug(s: String): String =
        s.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(60)
            .trimEnd('-')

    private val segmentName = Regex("(^|[_\\-.])(seg|segment|chunk|frag|fragment|init)[-_]?\\d*([_\\-.]|$)", RegexOption.IGNORE_CASE)
    private val heightRegex = Regex("(?<![0-9])(2160|1440|1080|720|540|480|360|240|144)(?=p|[^0-9]|$)", RegexOption.IGNORE_CASE)
}

package com.videodown.app.data

/** One quality the page offers for a video (e.g. 1080p MP4). */
data class QualityOption(
    val label: String,       // "1080p", "720p", "Auto" (streams), "Original"
    val sizeMb: Int?,        // null = not known (yet)
    val url: String = "",    // the file or playlist to download
    val variantId: String? = null,   // streams: which quality inside the playlist
    val audioId: String? = null,     // streams: separate audio track, if any
    val approx: Boolean = false,     // size is an estimate (streams: bitrate × length)
)

/** Everything needed to show a picture of a video: a poster image, or a frame from the file. */
data class ThumbSource(
    val key: String,
    val posterUrl: String?,
    val mediaUrl: String?,
    val isStream: Boolean,
    val pageUrl: String,
    val headers: Map<String, String>,
)

/** A video the browser found on the current page. */
data class DetectedVideo(
    val id: String,
    val fileName: String,
    val format: String,                  // "MP4", "WEBM", "MOV", "HLS", "DASH"
    val durationLabel: String,           // "2:14", "Live", or ""
    val options: List<QualityOption>,    // best quality first
    val thumbColor: Long,                // placeholder thumbnail color
    val pageUrl: String = "",            // sent as Referer when downloading
    val headers: Map<String, String> = emptyMap(),  // User-Agent, Origin… seen on the page's own request
    val posterUrl: String? = null,       // the player's poster or the page's preview image
    val blockedReason: String? = null,   // e.g. "DRM-protected: can't be downloaded"
) {
    val isStream: Boolean get() = format == "HLS" || format == "DASH"

    fun thumbSource() = ThumbSource(id, posterUrl, options.firstOrNull()?.url, isStream, pageUrl, headers)
}

enum class DownloadState { Queued, Running, Paused, Failed, Done }

data class DownloadItem(
    val id: Long,
    val fileName: String,
    val quality: String,
    val totalMb: Float,
    val downloadedMb: Float,
    val speedMbPerSec: Float,
    val state: DownloadState,
    val isStream: Boolean = false,
    val partsTotal: Int = 0,
    val partsDone: Int = 0,
    val savedLabel: String = "",    // "Today", "Dec 16"
    val durationLabel: String = "",
    val thumbColor: Long,
    val thumb: ThumbSource? = null,     // real thumbnail, when the item came from a detected video
    val note: String? = null,           // "Saving to gallery…", "retrying (2/5)…"
    val error: String? = null,          // why it failed
    val savedUri: String? = null,       // where the finished file is (content://…)
    val mime: String? = null,
) {
    val sizeKnown: Boolean get() = totalMb > 0f || partsTotal > 0
    val progress: Float
        get() = when {
            partsTotal > 0 -> (partsDone.toFloat() / partsTotal).coerceIn(0f, 1f)   // streams: by pieces
            totalMb <= 0f -> 0f
            else -> (downloadedMb / totalMb).coerceIn(0f, 1f)
        }
    val percent: Int get() = (progress * 100).toInt()
}

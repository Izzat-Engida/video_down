package com.videodown.app.data

/** One quality the page offers for a video (e.g. 1080p MP4, 124 MB). */
data class QualityOption(
    val label: String,   // "1080p", "720p", "Audio"
    val sizeMb: Int,
)

/** A video the browser found on the current page. Step 3 fills these from real traffic. */
data class DetectedVideo(
    val id: String,
    val fileName: String,
    val format: String,          // "MP4", "HLS"
    val durationLabel: String,   // "2:14"
    val options: List<QualityOption>,
    val thumbColor: Long,        // placeholder thumbnail color until real thumbnails exist
) {
    val isStream: Boolean get() = format == "HLS" || format == "DASH"
}

enum class DownloadState { Running, Paused, Done }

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
    val savedLabel: String = "",    // "Today", "Dec 16"
    val durationLabel: String = "",
    val thumbColor: Long,
) {
    val progress: Float get() = if (totalMb <= 0f) 0f else (downloadedMb / totalMb).coerceIn(0f, 1f)
    val percent: Int get() = (progress * 100).toInt()
    val partsDone: Int get() = (partsTotal * progress).toInt()
}

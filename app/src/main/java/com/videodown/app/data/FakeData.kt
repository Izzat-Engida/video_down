package com.videodown.app.data

/**
 * Step 1 only: stand-in data so every screen can be clicked through.
 * Step 2 replaces the fake page, Step 3 the detected videos, Step 4 the downloads.
 */
object FakeData {
    const val PAGE_URL = "videos.example.com/watch/sunset"
    const val PAGE_HOST = "videos.example.com"
    const val PAGE_TITLE = "Sunset timelapse over the bay"
    const val PAGE_META = "Example Channel · 12K views · 2:14"

    val detectedVideos = listOf(
        DetectedVideo(
            id = "main",
            fileName = "sunset-timelapse",
            format = "MP4",
            durationLabel = "2:14",
            options = listOf(
                QualityOption("1080p", 124),
                QualityOption("720p", 68),
                QualityOption("480p", 31),
                QualityOption("Audio", 3),
            ),
            thumbColor = 0xFF334155,
        ),
        DetectedVideo(
            id = "clip",
            fileName = "sunset-behind-the-scenes",
            format = "MP4",
            durationLabel = "0:48",
            options = listOf(QualityOption("720p", 22)),
            thumbColor = 0xFF475569,
        ),
        DetectedVideo(
            id = "stream",
            fileName = "sunset-live-replay",
            format = "HLS",
            durationLabel = "12:05",
            options = listOf(QualityOption("1080p", 140)),
            thumbColor = 0xFF1E3A5F,
        ),
    )

    val downloads = listOf(
        DownloadItem(
            id = 1, fileName = "sunset-timelapse-1080p.mp4", quality = "1080p",
            totalMb = 124f, downloadedMb = 77f, speedMbPerSec = 4.2f,
            state = DownloadState.Running, durationLabel = "2:14", thumbColor = 0xFF334155,
        ),
        DownloadItem(
            id = 2, fileName = "city-walk-stream.mp4", quality = "1080p",
            totalMb = 214f, downloadedMb = 66f, speedMbPerSec = 0f,
            state = DownloadState.Paused, isStream = true, partsTotal = 214,
            durationLabel = "18:20", thumbColor = 0xFF1E293B,
        ),
        DownloadItem(
            id = 3, fileName = "drone-coastline.mp4", quality = "1080p",
            totalMb = 210f, downloadedMb = 210f, speedMbPerSec = 0f,
            state = DownloadState.Done, savedLabel = "Today", durationLabel = "4:02", thumbColor = 0xFF134E4A,
        ),
        DownloadItem(
            id = 4, fileName = "lecture-03-linear-algebra.mp4", quality = "720p",
            totalMb = 96f, downloadedMb = 96f, speedMbPerSec = 0f,
            state = DownloadState.Done, savedLabel = "Yesterday", durationLabel = "48:10", thumbColor = 0xFF1E1B4B,
        ),
        DownloadItem(
            id = 5, fileName = "pasta-basics.mp4", quality = "1080p",
            totalMb = 152f, downloadedMb = 152f, speedMbPerSec = 0f,
            state = DownloadState.Done, savedLabel = "Dec 16", durationLabel = "9:31", thumbColor = 0xFF431407,
        ),
        DownloadItem(
            id = 6, fileName = "piano-cover.mp4", quality = "480p",
            totalMb = 38f, downloadedMb = 38f, speedMbPerSec = 0f,
            state = DownloadState.Done, savedLabel = "Dec 14", durationLabel = "3:45", thumbColor = 0xFF27272A,
        ),
    )
}

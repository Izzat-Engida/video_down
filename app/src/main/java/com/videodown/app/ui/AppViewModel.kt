package com.videodown.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.videodown.app.data.DetectedVideo
import com.videodown.app.data.DownloadItem
import com.videodown.app.data.DownloadState
import com.videodown.app.data.FakeData
import com.videodown.app.data.QualityOption
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

/** Everything the screens show. One immutable snapshot, like a React state object. */
data class AppUiState(
    val downloads: List<DownloadItem> = FakeData.downloads,
) {
    val active: List<DownloadItem> get() = downloads.filter { it.state != DownloadState.Done }
    val done: List<DownloadItem> get() = downloads.filter { it.state == DownloadState.Done }
    val runningCount: Int get() = downloads.count { it.state == DownloadState.Running }
}

/**
 * Holds the downloads list. Until Step 4 the progress is simulated so the UI feels alive;
 * the file names, qualities and sizes already come from real detected videos.
 * Step 4 swaps the simulation for the real download engine; the screens stay the same.
 */
class AppViewModel : ViewModel() {
    private val _state = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    private var nextId = 100L

    init {
        viewModelScope.launch {
            while (isActive) {
                delay(TICK_MS)
                tick()
            }
        }
    }

    fun startDownload(video: DetectedVideo, option: QualityOption) {
        val ext = if (option.label == "Audio") "m4a" else "mp4"
        val item = DownloadItem(
            id = nextId++,
            fileName = "${video.fileName}-${option.label.lowercase()}.$ext",
            quality = option.label,
            totalMb = (option.sizeMb ?: 50).toFloat(),   // unknown size: simulate 50 MB
            downloadedMb = 0f,
            speedMbPerSec = 3.5f,
            state = DownloadState.Running,
            isStream = video.isStream,
            partsTotal = if (video.isStream) 200 else 0,
            durationLabel = video.durationLabel,
            thumbColor = video.thumbColor,
            thumb = video.thumbSource(),
        )
        _state.update { it.copy(downloads = listOf(item) + it.downloads) }
    }

    fun togglePause(id: Long) = _state.update { s ->
        s.copy(downloads = s.downloads.map { d ->
            if (d.id != id) d
            else when (d.state) {
                DownloadState.Running -> d.copy(state = DownloadState.Paused, speedMbPerSec = 0f)
                DownloadState.Paused -> d.copy(state = DownloadState.Running, speedMbPerSec = 3.5f)
                DownloadState.Done -> d
            }
        })
    }

    private fun tick() = _state.update { s ->
        if (s.runningCount == 0) return@update s
        s.copy(downloads = s.downloads.map { d ->
            if (d.state != DownloadState.Running) return@map d
            val speed = (d.speedMbPerSec + Random.nextFloat() - 0.5f).coerceIn(1.5f, 6f)
            val got = d.downloadedMb + speed * TICK_MS / 1000f
            if (got >= d.totalMb) {
                d.copy(downloadedMb = d.totalMb, speedMbPerSec = 0f, state = DownloadState.Done, savedLabel = "Just now")
            } else {
                d.copy(downloadedMb = got, speedMbPerSec = speed)
            }
        })
    }

    private companion object {
        const val TICK_MS = 500L
    }
}

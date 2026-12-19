package com.videodown.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.videodown.app.data.DetectedVideo
import com.videodown.app.data.DownloadItem
import com.videodown.app.data.DownloadState
import com.videodown.app.data.QualityOption
import com.videodown.app.data.ThumbSource
import com.videodown.app.download.DownloadManager
import com.videodown.app.download.DownloadRecord
import com.videodown.app.download.RecordState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** What the Downloads screen and the bottom bar show. */
data class AppUiState(
    val downloads: List<DownloadItem> = emptyList(),
) {
    val active: List<DownloadItem> get() = downloads.filter { it.state != DownloadState.Done }
    val done: List<DownloadItem> get() = downloads.filter { it.state == DownloadState.Done }
    val runningCount: Int get() = downloads.count { it.state == DownloadState.Running || it.state == DownloadState.Queued }
}

/** Turns the download engine's records into screen-ready items, and forwards button taps to it. */
class AppViewModel : ViewModel() {

    val state: StateFlow<AppUiState> = DownloadManager.records
        .map { list -> AppUiState(list.map(::toItem)) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppUiState(DownloadManager.records.value.map(::toItem)))

    val messages = DownloadManager.events

    /** Starts a download. Returns why it can't start (DRM, live…), or null when it started. */
    fun startDownload(video: DetectedVideo, option: QualityOption): String? {
        video.blockedReason?.let { return it }
        DownloadManager.enqueue(video, option)
        return null
    }

    fun togglePause(id: Long) {
        val item = state.value.downloads.firstOrNull { it.id == id } ?: return
        when (item.state) {
            DownloadState.Running, DownloadState.Queued -> DownloadManager.pause(id)
            DownloadState.Paused, DownloadState.Failed -> DownloadManager.resume(id)
            DownloadState.Done -> Unit
        }
    }

    fun cancel(id: Long) = DownloadManager.cancel(id)
    fun delete(id: Long) = DownloadManager.delete(id)

    private fun toItem(r: DownloadRecord) = DownloadItem(
        id = r.id,
        fileName = r.savedName ?: r.title,
        quality = r.quality,
        totalMb = if (r.totalBytes > 0) r.totalBytes / MB else 0f,
        downloadedMb = r.downloadedBytes / MB,
        speedMbPerSec = r.bytesPerSec / MB,
        state = when (r.state) {
            RecordState.Queued -> DownloadState.Queued
            RecordState.Running -> DownloadState.Running
            RecordState.Paused -> DownloadState.Paused
            RecordState.Failed -> DownloadState.Failed
            RecordState.Done -> DownloadState.Done
        },
        savedLabel = if (r.finishedAt > 0) dayLabel(r.finishedAt) else "",
        isStream = r.isStream,
        partsTotal = if (r.state == RecordState.Done) 0 else r.partsTotal,
        partsDone = r.partsDone,
        durationLabel = r.durationLabel,
        thumbColor = r.thumbColor,
        // Finished files get their thumbnail from the file itself; others from the poster / web.
        thumb = ThumbSource(
            key = r.savedUri ?: r.url,
            posterUrl = r.posterUrl,
            mediaUrl = r.savedUri ?: r.url,
            isStream = r.isStream,
            pageUrl = r.pageUrl,
            headers = r.headers,
        ),
        note = r.note,
        error = r.error,
        savedUri = r.savedUri,
        mime = r.mime,
    )

    private fun dayLabel(millis: Long): String {
        val then = Calendar.getInstance().apply { timeInMillis = millis }
        val now = Calendar.getInstance()
        val days = ((startOfDay(now) - startOfDay(then)) / 86_400_000L).toInt()
        return when (days) {
            0 -> "Today"
            1 -> "Yesterday"
            else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(millis))
        }
    }

    private fun startOfDay(c: Calendar): Long = (c.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private companion object {
        const val MB = 1_048_576f
    }
}

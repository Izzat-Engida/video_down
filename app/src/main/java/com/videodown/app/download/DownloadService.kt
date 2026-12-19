package com.videodown.app.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.videodown.app.MainActivity
import com.videodown.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch

/**
 * Keeps the app alive while downloads run (Android kills background apps otherwise) and
 * shows one progress notification for all of them, plus a "Saved" notification per file.
 * The actual downloading happens in [DownloadManager]; this only watches it.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watcher: Job? = null
    private val announced = HashSet<Long>()   // finished downloads we already showed a notification for

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannels(this)
        // Don't announce downloads that were already finished before this service started.
        DownloadManager.records.value.filter { it.state == RecordState.Done }.forEach { announced += it.id }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(
            this,
            PROGRESS_ID,
            progressNotification(DownloadManager.records.value),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        if (watcher == null) {
            watcher = scope.launch {
                DownloadManager.records.sample(1_000).collect { list -> onRecords(list) }
            }
        }
        return START_NOT_STICKY
    }

    private fun onRecords(list: List<DownloadRecord>) {
        val nm = NotificationManagerCompat.from(this)
        list.filter { it.state == RecordState.Done && announced.add(it.id) }.forEach { done ->
            if (nm.areNotificationsEnabled()) {
                runCatching { nm.notify(done.id.toInt(), doneNotification(done)) }
            }
        }
        if (list.none { it.isActive }) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        } else if (nm.areNotificationsEnabled()) {
            runCatching { nm.notify(PROGRESS_ID, progressNotification(list)) }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun openDownloads(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_DOWNLOADS, true)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun progressNotification(list: List<DownloadRecord>): Notification {
        val active = list.filter { it.isActive }
        val known = active.filter { it.totalBytes > 0 }
        val percent = if (known.isEmpty()) -1
        else (known.sumOf { it.downloadedBytes } * 100 / known.sumOf { it.totalBytes }.coerceAtLeast(1)).toInt()
        val title = when (active.size) {
            0 -> "Finishing downloads…"
            1 -> "Downloading ${active.first().title}"
            else -> "Downloading ${active.size} videos"
        }
        val speed = active.sumOf { it.bytesPerSec }
        val text = buildList {
            if (percent >= 0) add("$percent%")
            if (speed > 0) add("%.1f MB/s".format(speed / 1_048_576.0))
        }.joinToString(" · ")
        return NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(title)
            .setContentText(text.ifEmpty { "Starting…" })
            .setProgress(100, percent.coerceAtLeast(0), percent < 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openDownloads())
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun doneNotification(rec: DownloadRecord): Notification =
        NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle("Saved to Movies/VideoDown")
            .setContentText(rec.savedName ?: rec.title)
            .setAutoCancel(true)
            .setContentIntent(openDownloads())
            .build()

    companion object {
        private const val PROGRESS_ID = 1
        private const val CHANNEL_PROGRESS = "downloads_progress"
        private const val CHANNEL_DONE = "downloads_done"

        fun createChannels(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_PROGRESS, "Download progress", NotificationManager.IMPORTANCE_LOW)
                    .apply { description = "Shows downloads while they run" },
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_DONE, "Finished downloads", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "Tells you when a video is saved" },
            )
        }
    }
}

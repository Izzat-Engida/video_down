package com.videodown.app.download

import android.content.Context
import android.content.Intent
import android.os.StatFs
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import com.videodown.app.data.DetectedVideo
import com.videodown.app.data.QualityOption
import com.videodown.app.stream.Remuxer
import com.videodown.app.stream.StreamDownloader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap

/**
 * The download engine (one per app). Each download runs as a coroutine:
 *   1. GET the file into app-private storage (…/files/partial/<id>.part), resuming with a
 *      Range header if part of it is already there;
 *   2. on network errors retry up to [MAX_RETRIES] times, continuing where it stopped;
 *   3. copy the finished file into Movies/VideoDown (Gallery) and delete the temp file.
 * At most [PARALLEL] run at once; the rest wait as "Queued".
 * The list is saved to disk so it survives the app closing.
 */
object DownloadManager {
    private const val PARALLEL = 3
    private const val MAX_RETRIES = 5
    private const val PROGRESS_EVERY_MS = 500L
    private const val SAVE_EVERY_MS = 5_000L

    private lateinit var appContext: Context
    private lateinit var store: DownloadStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val slots = Semaphore(PARALLEL)
    private val jobs = ConcurrentHashMap<Long, Job>()

    private val _records = MutableStateFlow<List<DownloadRecord>>(emptyList())
    val records: StateFlow<List<DownloadRecord>> = _records.asStateFlow()

    /** Short messages for the UI ("Saved clip.mp4", "Not enough free space"). */
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var lastSave = 0L

    /** Called once from App.onCreate. */
    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        store = DownloadStore(appContext)
        // Anything that was running when the app was closed comes back paused.
        _records.value = store.load().map {
            if (it.isActive) it.copy(state = RecordState.Paused, bytesPerSec = 0, note = null) else it
        }.sortedByDescending { it.createdAt }
    }

    // ---- Public actions ------------------------------------------------------------------

    fun enqueue(video: DetectedVideo, option: QualityOption): Long {
        val id = System.currentTimeMillis()
        val rec = DownloadRecord(
            id = id,
            url = option.url,
            title = video.fileName,
            quality = option.label,
            format = video.format,
            pageUrl = video.pageUrl,
            headers = video.headers,
            posterUrl = video.posterUrl,
            durationLabel = video.durationLabel,
            thumbColor = video.thumbColor,
            state = RecordState.Queued,
            totalBytes = option.sizeMb?.let { it * 1_048_576L } ?: -1,
            isStream = video.isStream,
            variantId = option.variantId,
            audioId = option.audioId,
        )
        _records.update { listOf(rec) + it }
        persist(force = true)
        start(id)
        return id
    }

    fun pause(id: Long) {
        update(id) { if (it.isActive) it.copy(state = RecordState.Paused, bytesPerSec = 0, note = null) else it }
        jobs.remove(id)?.cancel()
        persist(force = true)
    }

    /** Resume a paused download, or retry a failed one. */
    fun resume(id: Long) {
        val rec = find(id) ?: return
        if (rec.state != RecordState.Paused && rec.state != RecordState.Failed) return
        update(id) { it.copy(state = RecordState.Queued, error = null, note = null) }
        persist(force = true)
        start(id)
    }

    /** Stop and forget an unfinished download (deletes the partial file). */
    fun cancel(id: Long) {
        jobs.remove(id)?.cancel()
        partFile(id).delete()
        streamDir(id).deleteRecursively()
        _records.update { list -> list.filter { it.id != id } }
        persist(force = true)
    }

    /** Remove a finished download and delete its file from the gallery. */
    fun delete(id: Long) {
        val rec = find(id) ?: return
        if (rec.state != RecordState.Done) return cancel(id)
        rec.savedUri?.let { GallerySaver.delete(appContext, it) }
        _records.update { list -> list.filter { it.id != id } }
        persist(force = true)
    }

    // ---- Engine --------------------------------------------------------------------------

    private fun start(id: Long) {
        jobs[id]?.cancel()
        jobs[id] = scope.launch {
            slots.withPermit { run(id) }
        }.also { job -> job.invokeOnCompletion { jobs.remove(id, job) } }
        // Keep the process alive (and show progress) while anything is downloading.
        ContextCompat.startForegroundService(appContext, Intent(appContext, DownloadService::class.java))
    }

    private suspend fun run(id: Long) {
        val rec = find(id) ?: return
        update(id) { it.copy(state = RecordState.Running, note = null, error = null) }
        if (rec.isStream) return runStream(rec)
        val part = partFile(id)
        part.parentFile?.mkdirs()

        var attempt = 0
        while (true) {
            try {
                transfer(rec, part)
                break
            } catch (e: CancellationException) {
                throw e                                    // paused or cancelled: leave the state as set
            } catch (e: StopDownload) {
                fail(id, e.message ?: "Download failed")
                return
            } catch (e: IOException) {
                attempt++
                if (attempt > MAX_RETRIES) {
                    fail(id, friendly(e))
                    return
                }
                update(id) { it.copy(bytesPerSec = 0, note = "Connection lost, retrying ($attempt/$MAX_RETRIES)…") }
                delay(2_000L * attempt)
                update(id) { it.copy(note = null) }
            }
        }

        // Finished downloading: move it into the gallery.
        update(id) { it.copy(bytesPerSec = 0, note = "Saving to gallery…") }
        val current = find(id) ?: return
        val mime = current.mime?.takeIf { it.startsWith("video/") || it.startsWith("audio/") } ?: mimeFor(current)
        try {
            val saved = GallerySaver.save(appContext, part, displayName(current, mime), mime)
            part.delete()
            update(id) {
                it.copy(
                    state = RecordState.Done, note = null, bytesPerSec = 0,
                    totalBytes = it.downloadedBytes, mime = mime,
                    savedUri = saved.uri.toString(), savedName = saved.displayName,
                    finishedAt = System.currentTimeMillis(),
                )
            }
            persist(force = true)
            _events.tryEmit("Saved ${saved.displayName}")
        } catch (e: Exception) {
            fail(id, "Couldn't save to the gallery: ${e.message ?: "unknown error"}")
        }
    }

    /** One attempt at downloading (the rest of) the file. Throws on any problem. */
    private suspend fun transfer(rec: DownloadRecord, part: File) {
        val already = if (part.exists()) part.length() else 0L
        val conn = open(rec, already)
        try {
            val code = conn.responseCode
            val append: Boolean
            val total: Long
            when {
                code == 416 && already > 0 -> {
                    // We already have everything.
                    update(rec.id) { it.copy(downloadedBytes = already, totalBytes = already) }
                    return
                }
                code == 206 -> {
                    append = true
                    total = conn.getHeaderField("Content-Range")?.substringAfter('/', "")?.toLongOrNull()
                        ?: (already + conn.contentLengthLong.coerceAtLeast(0))
                }
                code in 200..299 -> {
                    append = false   // server ignored the Range header: start over
                    total = conn.contentLengthLong
                }
                code == 401 || code == 403 -> throw StopDownload("The site refused the download (HTTP $code). Open the page again and retry.")
                code == 404 || code == 410 -> throw StopDownload("The file is gone from the site (HTTP $code).")
                code in 400..499 -> throw StopDownload("The site refused the download (HTTP $code).")
                else -> throw IOException("Server error (HTTP $code)")
            }

            val mime = conn.contentType?.substringBefore(';')?.trim()
            if (mime != null && mime.startsWith("text/")) throw StopDownload("This link is a web page, not a video.")

            val start = if (append) already else 0L
            if (total > 0) ensureSpace(total - start + total)   // the download + the copy into the gallery
            update(rec.id) { it.copy(totalBytes = if (total > 0) total else -1, downloadedBytes = start, mime = mime ?: it.mime) }

            var done = start
            var lastTick = System.currentTimeMillis()
            var bytesAtTick = done
            var speed = 0.0
            val buf = ByteArray(64 * 1024)
            conn.inputStream.use { input ->
                FileOutputStream(part, append).use { out ->
                    while (true) {
                        currentCoroutineContext().ensureActive()   // stops here when paused
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - lastTick >= PROGRESS_EVERY_MS) {
                            val instant = (done - bytesAtTick) * 1000.0 / (now - lastTick)
                            speed = if (speed == 0.0) instant else speed * 0.7 + instant * 0.3   // smoothed
                            lastTick = now
                            bytesAtTick = done
                            val d = done
                            val s = speed.toLong()
                            update(rec.id) { it.copy(downloadedBytes = d, bytesPerSec = s) }
                            persist(force = false)
                        }
                    }
                }
            }
            update(rec.id) { it.copy(downloadedBytes = done) }
            if (total > 0 && done < total) throw IOException("Connection closed early")
        } finally {
            conn.disconnect()
        }
    }

    /**
     * HLS / DASH: download all pieces (resumable), join them, convert to MP4, save to Gallery.
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private suspend fun runStream(rec: DownloadRecord) {
        val id = rec.id
        val dir = streamDir(id).apply { mkdirs() }
        rec.totalBytes.takeIf { it > 0 }?.let { est ->
            try { ensureSpace(est * 3) } catch (e: StopDownload) { return fail(id, e.message ?: "Not enough free space") }
        }
        val downloader = StreamDownloader(
            manifestUrl = rec.url,
            isDash = rec.format == "DASH",
            variantId = rec.variantId,
            audioId = rec.audioId,
            pageUrl = rec.pageUrl,
            headers = rec.headers,
            workDir = dir,
        )
        downloader.onProgress = { bytes, done, total, speed ->
            update(id) { r ->
                // Estimate the final size from the pieces done so far.
                val est = if (done > 0 && total > 0) bytes * total / done else r.totalBytes
                r.copy(downloadedBytes = bytes, partsDone = done, partsTotal = total, bytesPerSec = speed, totalBytes = est)
            }
            persist(force = false)
        }

        val joined = try {
            downloader.run()
        } catch (e: CancellationException) {
            throw e
        } catch (e: StreamDownloader.Blocked) {
            return fail(id, e.message ?: "This stream can't be downloaded.")
        } catch (e: IOException) {
            return fail(id, friendly(e) + " Tap retry to continue where it stopped.")
        } catch (e: Exception) {
            return fail(id, "Couldn't read this stream: ${e.message ?: "unknown error"}")
        }

        // Convert to a normal MP4. If that's impossible, keep the joined file as it is.
        update(id) { it.copy(bytesPerSec = 0, note = "Converting to MP4…") }
        val mp4 = File(dir, "output.mp4")
        var output = mp4
        var mime = "video/mp4"
        try {
            Remuxer.toMp4(appContext, joined.video, joined.audio, mp4) { pct ->
                update(id) { it.copy(note = "Converting to MP4… $pct%") }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (joined.audio != null) return fail(id, "Couldn't merge video and audio: ${e.message ?: "unknown error"}")
            output = joined.video                                   // fMP4 plays as .mp4; TS stays .ts
            mime = if (joined.fmp4) "video/mp4" else "video/mp2t"
        }

        update(id) { it.copy(note = "Saving to gallery…") }
        try {
            val current = find(id) ?: return
            val saved = GallerySaver.save(appContext, output, displayName(current, mime), mime)
            val size = output.length()
            dir.deleteRecursively()
            update(id) {
                it.copy(
                    state = RecordState.Done, note = null, bytesPerSec = 0, mime = mime,
                    totalBytes = size, downloadedBytes = size, partsDone = it.partsTotal,
                    savedUri = saved.uri.toString(), savedName = saved.displayName,
                    finishedAt = System.currentTimeMillis(),
                )
            }
            persist(force = true)
            _events.tryEmit("Saved ${saved.displayName}")
        } catch (e: Exception) {
            fail(id, "Couldn't save to the gallery: ${e.message ?: "unknown error"}")
        }
    }

    private fun open(rec: DownloadRecord, from: Long): HttpURLConnection {
        val c = URL(rec.url).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = true
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        rec.headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        if (rec.headers.keys.none { it.equals("Referer", true) } && rec.pageUrl.isNotEmpty()) {
            c.setRequestProperty("Referer", rec.pageUrl)
        }
        CookieManager.getInstance().getCookie(rec.url)?.let { c.setRequestProperty("Cookie", it) }
        if (from > 0) c.setRequestProperty("Range", "bytes=$from-")
        return c
    }

    private fun ensureSpace(needed: Long) {
        val free = StatFs(appContext.filesDir.path).availableBytes
        if (free < needed) {
            throw StopDownload("Not enough free space (needs ${needed / 1_048_576} MB, ${free / 1_048_576} MB free).")
        }
    }

    // ---- Helpers ---------------------------------------------------------------------------

    private class StopDownload(message: String) : Exception(message)

    private fun fail(id: Long, message: String) {
        update(id) { it.copy(state = RecordState.Failed, error = message, note = null, bytesPerSec = 0) }
        persist(force = true)
        _events.tryEmit(message)
    }

    private fun friendly(e: IOException): String = when (e) {
        is UnknownHostException -> "No internet connection."
        is SocketTimeoutException -> "The site stopped responding."
        else -> "Download failed: ${e.message ?: "network error"}"
    }

    private fun find(id: Long) = _records.value.firstOrNull { it.id == id }

    private fun update(id: Long, change: (DownloadRecord) -> DownloadRecord) =
        _records.update { list -> list.map { if (it.id == id) change(it) else it } }

    private fun persist(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSave < SAVE_EVERY_MS) return
        lastSave = now
        val snapshot = _records.value
        scope.launch { runCatching { store.save(snapshot) } }
    }

    private fun partFile(id: Long) = File(appContext.filesDir, "partial/$id.part")
    private fun streamDir(id: Long) = File(appContext.filesDir, "partial/$id")

    private fun mimeFor(rec: DownloadRecord): String = when (rec.format) {
        "WEBM" -> "video/webm"
        "MOV" -> "video/quicktime"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(
            rec.url.substringBefore('?').substringAfterLast('.', "").lowercase(),
        )?.takeIf { it.startsWith("video/") || it.startsWith("audio/") } ?: "video/mp4"
    }

    private fun displayName(rec: DownloadRecord, mime: String): String {
        val ext = when (mime) {
            "video/mp2t" -> "ts"
            "video/webm" -> "webm"
            "video/quicktime" -> "mov"
            else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "mp4"
        }
        val quality = rec.quality.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val plain = quality.isEmpty() || quality == rec.format.lowercase() || quality == "original" || quality == "auto"
        return if (plain) "${rec.title}.$ext" else "${rec.title}-$quality.$ext"
    }
}

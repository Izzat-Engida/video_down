package com.videodown.app.stream

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Downloads every piece of a stream into [workDir], then joins each track (video, and audio
 * if separate) into one file. Pieces already on disk are skipped, so pausing or a crash
 * never starts over. Returns the joined track files for [Remuxer].
 */
class StreamDownloader(
    private val manifestUrl: String,
    private val isDash: Boolean,
    private val variantId: String?,
    private val audioId: String?,
    private val pageUrl: String,
    private val headers: Map<String, String>,
    private val workDir: File,
) {
    class Blocked(message: String) : Exception(message)

    data class Track(val name: String, val init: Segment?, val segments: List<Segment>, val fmp4: Boolean)
    data class Joined(val video: File, val audio: File?, val fmp4: Boolean)

    /** Called often: bytes so far, pieces done, pieces total, smoothed bytes/second. */
    var onProgress: (bytes: Long, done: Int, total: Int, speed: Long) -> Unit = { _, _, _, _ -> }

    private val keys = ConcurrentHashMap<String, ByteArray>()

    suspend fun run(): Joined {
        val tracks = plan()
        val total = tracks.sumOf { it.segments.size + (if (it.init != null) 1 else 0) }
        val done = AtomicInteger(0)
        val bytes = AtomicLong(0)

        // Count what's already on disk from an earlier attempt (whole joined tracks, or single pieces).
        val todo = tracks.filter { t ->
            if (isJoined(t)) {
                done.addAndGet(t.segments.size + (if (t.init != null) 1 else 0))
                bytes.addAndGet(joinedFile(t).length())
                false
            } else true
        }
        todo.forEach { t ->
            pieceFiles(t).forEach { f -> if (f.exists()) { done.incrementAndGet(); bytes.addAndGet(f.length()) } }
        }

        var lastTick = System.currentTimeMillis()
        var lastBytes = bytes.get()
        var speed = 0.0
        fun report() {
            val now = System.currentTimeMillis()
            if (now - lastTick < 500) return
            val inst = (bytes.get() - lastBytes) * 1000.0 / (now - lastTick)
            speed = if (speed == 0.0) inst else speed * 0.7 + inst * 0.3
            lastTick = now
            lastBytes = bytes.get()
            onProgress(bytes.get(), done.get(), total, speed.toLong())
        }
        onProgress(bytes.get(), done.get(), total, 0)

        val gate = Semaphore(PARALLEL)
        coroutineScope {
            todo.flatMap { t ->
                val pieces = listOfNotNull(t.init) + t.segments
                pieces.zip(pieceFiles(t)).filter { !it.second.exists() }.map { (seg, file) ->
                    async {
                        gate.withPermit {
                            val n = fetchPiece(seg, file)
                            bytes.addAndGet(n)
                            done.incrementAndGet()
                            synchronized(this@StreamDownloader) { report() }
                        }
                    }
                }
            }.awaitAll()
        }
        onProgress(bytes.get(), total, total, 0)

        // Join the pieces of each track into one file, then free the space they used.
        val joined = tracks.map { t -> join(t) }
        return Joined(joined[0], joined.getOrNull(1), tracks[0].fmp4)
    }

    // ---- What to download -----------------------------------------------------------------

    private fun plan(): List<Track> {
        val text = StreamFetch.text(manifestUrl, pageUrl, headers)
        return if (isDash || text.trimStart().startsWith("<")) planDash(text) else planHls(text)
    }

    private fun planHls(text: String): List<Track> {
        var mediaUrl = manifestUrl
        var mediaText = text
        var audioUrl = audioId
        if (Hls.isMaster(text)) {
            val variants = Hls.parseMaster(text, manifestUrl)
            val chosen = variants.firstOrNull { it.url == variantId } ?: variants.maxByOrNull { it.bandwidth }
                ?: throw Blocked("This stream lists no qualities.")
            mediaUrl = chosen.url
            if (audioUrl == null) audioUrl = chosen.audioUrl
            mediaText = StreamFetch.text(mediaUrl, pageUrl, headers)
        }
        val video = Hls.parseMedia(mediaText, mediaUrl).also(::check)
        val tracks = mutableListOf(Track("video", video.init, video.segments, video.isFmp4))
        if (audioUrl != null) {
            val audio = Hls.parseMedia(StreamFetch.text(audioUrl, pageUrl, headers), audioUrl).also(::check)
            tracks += Track("audio", audio.init, audio.segments, audio.isFmp4)
        }
        return tracks
    }

    private fun check(p: Hls.MediaPlaylist) {
        if (p.drm) throw Blocked("This stream is DRM-protected and can't be downloaded.")
        if (p.isLive) throw Blocked("Live streams can't be downloaded.")
        if (p.segments.isEmpty()) throw Blocked("This stream has no pieces to download.")
    }

    private fun planDash(text: String): List<Track> {
        val m = Dash.parse(text, manifestUrl)
        if (m.drm) throw Blocked("This stream is DRM-protected and can't be downloaded.")
        if (m.isLive) throw Blocked("Live streams can't be downloaded.")
        val video = m.representations.firstOrNull { it.id == variantId } ?: m.videos.firstOrNull() ?: m.audios.firstOrNull()
            ?: throw Blocked("This stream lists no qualities.")
        val tracks = mutableListOf(Track("video", video.init, video.segments, fmp4 = true))
        if (video.type == "video") {
            val audio = m.representations.firstOrNull { it.id == audioId } ?: m.audios.firstOrNull()
            if (audio != null) tracks += Track("audio", audio.init, audio.segments, fmp4 = true)
        }
        return tracks
    }

    // ---- Downloading one piece --------------------------------------------------------------

    private fun pieceFiles(t: Track): List<File> {
        val dir = File(workDir, t.name).apply { mkdirs() }
        val init = if (t.init != null) listOf(File(dir, "init.part")) else emptyList()
        return init + t.segments.indices.map { File(dir, "%06d.part".format(it)) }
    }

    /** Download (and decrypt) one piece to [file]. Retries a few times. Returns its size. */
    private suspend fun fetchPiece(seg: Segment, file: File): Long {
        var attempt = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            try {
                val range = seg.byteStart?.let { s -> seg.byteLength?.let { l -> s until s + l } }
                val c = StreamFetch.connect(seg.url, pageUrl, headers, range)
                val tmp = File(file.parentFile, file.name + ".tmp")
                try {
                    val code = c.responseCode
                    if (code == 403 || code == 401) throw Blocked("The site refused a piece of the stream (HTTP $code). Open the page again and retry.")
                    if (code !in 200..299) throw IOException("HTTP $code")
                    if (seg.key != null) {
                        // Encrypted pieces are small: decrypt in memory.
                        val clear = decrypt(c.inputStream.use { it.readBytes() }, seg.key, seg.sequence)
                        tmp.writeBytes(clear)
                    } else {
                        // Stream straight to disk (a DASH "piece" can be a whole multi-GB file).
                        c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it, 256 * 1024) } }
                    }
                } finally {
                    c.disconnect()
                }
                if (!tmp.renameTo(file)) throw IOException("Couldn't save a piece")
                return file.length()
            } catch (e: Blocked) {
                throw e
            } catch (e: IOException) {
                attempt++
                if (attempt > RETRIES) throw e
                delay(1_500L * attempt)
            }
        }
    }

    /** HLS AES-128: CBC with the key from the playlist; IV from the playlist or the piece number. */
    private fun decrypt(data: ByteArray, key: Hls.Key, sequence: Long): ByteArray {
        val keyUrl = key.uri ?: throw Blocked("This stream's key is missing.")
        val keyBytes = keys.getOrPut(keyUrl) {
            val c = StreamFetch.connect(keyUrl, pageUrl, headers, null)
            try {
                if (c.responseCode !in 200..299) throw IOException("Couldn't get the stream key (HTTP ${c.responseCode})")
                c.inputStream.use { it.readBytes() }
            } finally {
                c.disconnect()
            }
        }
        if (keyBytes.size != 16) throw Blocked("This stream uses a key format that can't be read.")
        val iv = key.iv ?: ByteBuffer.allocate(16).putLong(8, sequence).array()
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(data)
    }

    // ---- Joining ------------------------------------------------------------------------------

    private fun joinedFile(t: Track) = File(workDir, "${t.name}.${if (t.fmp4) "mp4" else "ts"}")
    private fun isJoined(t: Track) = File(workDir, "${t.name}.joined").exists() && joinedFile(t).exists()

    private fun join(t: Track): File {
        val out = joinedFile(t)
        val marker = File(workDir, "${t.name}.joined")
        if (isJoined(t)) return out
        out.outputStream().buffered(1 shl 20).use { o ->
            pieceFiles(t).forEach { f -> f.inputStream().use { it.copyTo(o, 256 * 1024) } }
        }
        marker.createNewFile()
        File(workDir, t.name).deleteRecursively()
        return out
    }

    companion object {
        private const val PARALLEL = 4
        private const val RETRIES = 4
    }
}

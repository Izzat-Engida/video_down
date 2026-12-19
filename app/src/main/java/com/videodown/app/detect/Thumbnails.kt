package com.videodown.app.detect

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import android.webkit.CookieManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.videodown.app.data.ThumbSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections

/**
 * Small preview pictures for videos, so two videos with the same name can be told apart.
 * Order of preference: the video's poster image → a frame grabbed ~1 s into the file.
 * Streams (HLS/DASH) can't have a frame grabbed, so they rely on a poster.
 */
object Thumbnails {
    private const val WIDTH = 320
    private const val MAX_IMAGE_BYTES = 6 * 1024 * 1024

    private val cache = LruCache<String, Bitmap>(40)          // ~40 × 230 KB ≈ 9 MB
    private val failed = Collections.synchronizedSet(HashSet<String>())
    private val io = Dispatchers.IO.limitedParallelism(2)      // never more than 2 loads at once
    private var appContext: Context? = null

    fun init(context: Context) { appContext = context.applicationContext }

    fun cached(key: String): Bitmap? = cache.get(key)

    suspend fun load(src: ThumbSource): Bitmap? = withContext(io) {
        cache.get(src.key)?.let { return@withContext it }
        if (src.key in failed) return@withContext null
        val media = src.mediaUrl
        val bmp = when {
            // A finished download: grab a frame from the file on the phone (fast, no network).
            media != null && media.startsWith("content://") -> localFrame(media) ?: src.posterUrl?.let { image(it, src) }
            else -> src.posterUrl?.let { image(it, src) }
                ?: media?.takeIf { !src.isStream && MediaUrl.isHttp(it) }?.let { frame(it, src) }
        }
        if (bmp != null) cache.put(src.key, bmp) else failed += src.key
        bmp
    }

    private fun headersFor(url: String, src: ThumbSource): Map<String, String> {
        val h = HashMap(src.headers)
        if (h.keys.none { it.equals("Referer", true) } && src.pageUrl.isNotEmpty()) h["Referer"] = src.pageUrl
        CookieManager.getInstance().getCookie(url)?.let { h["Cookie"] = it }
        return h
    }

    private fun image(url: String, src: ThumbSource): Bitmap? {
        val c = runCatching { URL(url).openConnection() as HttpURLConnection }.getOrNull() ?: return null
        return try {
            c.connectTimeout = 8_000
            c.readTimeout = 8_000
            headersFor(url, src).forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (c.responseCode !in 200..299) return null
            val bytes = c.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_IMAGE_BYTES) return null
                }
                out.toByteArray()
            }
            decodeSmall(bytes)
        } catch (_: Exception) {
            null
        } finally {
            c.disconnect()
        }
    }

    /** Decode at roughly [WIDTH] px wide instead of full size (saves a lot of memory). */
    private fun decodeSmall(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= WIDTH) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun localFrame(uri: String): Bitmap? {
        val ctx = appContext ?: return null
        return grab { it.setDataSource(ctx, Uri.parse(uri)) }
    }

    /** Reads just enough of the video over the network to decode one frame. */
    private fun frame(url: String, src: ThumbSource): Bitmap? = grab { it.setDataSource(url, headersFor(url, src)) }

    private inline fun grab(open: (MediaMetadataRetriever) -> Unit): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            open(r)
            val atUs = 1_000_000L
            r.getScaledFrameAtTime(atUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, WIDTH, WIDTH * 9 / 16)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { r.release() }
        }
    }
}

/** The thumbnail for [src], loaded in the background; null until ready (or if there is none). */
@Composable
fun rememberThumbnail(src: ThumbSource?): ImageBitmap? {
    val bitmap by produceState(initialValue = src?.let { Thumbnails.cached(it.key) }, src?.key) {
        if (src != null && value == null) value = Thumbnails.load(src)
    }
    return remember(bitmap) { bitmap?.asImageBitmap() }
}

package com.videodown.app.stream

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Turns the joined stream tracks into one normal MP4 with Media3 Transformer.
 * "Transmux" = copy the video/audio as they are into a new container (no re-encoding),
 * which is fast and loses no quality.
 *
 * One track (video with sound inside): try copying everything, then copying the video and
 * re-encoding the audio (some audio formats can't go into MP4 as they are).
 * Separate audio track: the video is copied, the audio is re-encoded to AAC while merging.
 * If it all fails, the caller keeps the joined file as it is.
 */
@UnstableApi
object Remuxer {

    class Failed(message: String, cause: Throwable?) : Exception(message, cause)

    suspend fun toMp4(context: Context, video: File, audio: File?, out: File, onProgress: (Int) -> Unit) {
        val attempts = if (audio == null) listOf(true, false) else listOf(false)
        var last: Exception? = null
        for (copyAudio in attempts) {
            try {
                export(context, video, audio, out, copyAudio, onProgress)
                return
            } catch (e: CancellationException) {
                out.delete()
                throw e
            } catch (e: Exception) {
                out.delete()
                last = e
            }
        }
        throw Failed(last?.message ?: "Couldn't convert to MP4", last)
    }

    private suspend fun export(
        context: Context,
        video: File,
        audio: File?,
        out: File,
        copyAudio: Boolean,
        onProgress: (Int) -> Unit,
    ) = withContext(Dispatchers.Main) {   // Transformer must be driven from a thread with a Looper
        val videoItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(video)))
            .setRemoveAudio(audio != null)          // sound comes from the separate audio track
            .build()
        val sequences = mutableListOf(EditedMediaItemSequence.Builder(videoItem).build())
        if (audio != null) {
            val audioItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(audio)))
                .setRemoveVideo(true)
                .build()
            sequences += EditedMediaItemSequence.Builder(audioItem).build()
        }
        val composition = Composition.Builder(sequences)
            .setTransmuxVideo(true)
            .setTransmuxAudio(copyAudio)
            .build()

        val result = CompletableDeferred<Unit>()
        val transformer = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    result.complete(Unit)
                }

                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    result.completeExceptionally(exportException)
                }
            })
            .build()
        transformer.start(composition, out.absolutePath)

        val holder = ProgressHolder()
        val poller = launch {
            while (true) {
                delay(500)
                if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress)
            }
        }
        try {
            result.await()
        } catch (e: CancellationException) {
            transformer.cancel()     // paused / cancelled while converting
            throw e
        } finally {
            poller.cancel()
        }
    }
}

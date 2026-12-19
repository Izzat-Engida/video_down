package com.videodown.app.download

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File

/**
 * Moves a finished download into the shared "Movies/VideoDown" folder through MediaStore,
 * so it shows up in Gallery. Needs no storage permission on Android 10+.
 * Non-video files (e.g. audio) go to "Download/VideoDown" instead.
 */
object GallerySaver {

    data class Saved(val uri: Uri, val displayName: String)

    fun save(context: Context, file: File, displayName: String, mime: String): Saved {
        val resolver = context.contentResolver
        val isVideo = mime.startsWith("video/")
        val collection = if (isVideo) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val folder = if (isVideo) "${Environment.DIRECTORY_MOVIES}/VideoDown" else "${Environment.DIRECTORY_DOWNLOADS}/VideoDown"

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            put(MediaStore.MediaColumns.IS_PENDING, 1)   // hidden from other apps until fully written
        }
        val uri = resolver.insert(collection, values) ?: error("Couldn't create the file in $folder")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out, 256 * 1024) }
            } ?: error("Couldn't write the file")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }

        // MediaStore renames duplicates ("clip (1).mp4"); read back the real name.
        val finalName = resolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: displayName
        return Saved(uri, finalName)
    }

    fun delete(context: Context, uri: String) {
        runCatching { context.contentResolver.delete(Uri.parse(uri), null, null) }
    }
}

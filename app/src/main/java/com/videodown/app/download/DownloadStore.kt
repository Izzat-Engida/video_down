package com.videodown.app.download

import android.content.Context
import org.json.JSONArray
import java.io.File

/**
 * Keeps the download list in one small JSON file (app-private storage), so the list
 * survives the app being closed. Writes go to a temp file first, then replace the old
 * one, so a crash mid-write can't corrupt the list.
 */
class DownloadStore(context: Context) {
    private val file = File(context.filesDir, "downloads.json")
    private val lock = Any()

    fun load(): List<DownloadRecord> = synchronized(lock) {
        if (!file.exists()) return emptyList()
        runCatching {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).mapNotNull { i -> runCatching { DownloadRecord.fromJson(arr.getJSONObject(i)) }.getOrNull() }
        }.getOrDefault(emptyList())
    }

    fun save(records: List<DownloadRecord>) = synchronized(lock) {
        val arr = JSONArray()
        records.forEach { arr.put(it.toJson()) }
        val tmp = File(file.parentFile, "downloads.json.tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }
}

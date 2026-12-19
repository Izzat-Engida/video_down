package com.videodown.app.download

import org.json.JSONObject

enum class RecordState { Queued, Running, Paused, Failed, Done }

/** One download, as stored on disk and shown in the Downloads screen. */
data class DownloadRecord(
    val id: Long,
    val url: String,
    val title: String,              // base file name, e.g. "going-down-a-curved-highway"
    val quality: String,            // "720p", "Original"…
    val format: String,             // "MP4", "WEBM", "MOV"
    val pageUrl: String,
    val headers: Map<String, String>,
    val posterUrl: String?,
    val durationLabel: String,
    val thumbColor: Long,
    val state: RecordState,
    val totalBytes: Long = -1,      // -1 = server didn't say
    val downloadedBytes: Long = 0,
    val bytesPerSec: Long = 0,
    val note: String? = null,       // "Saving to gallery…", "Connection lost, retrying (2/5)…"
    val error: String? = null,      // why it failed
    val mime: String? = null,
    val savedUri: String? = null,   // content:// uri in MediaStore once done
    val savedName: String? = null,  // final file name (MediaStore may add " (1)")
    val createdAt: Long = System.currentTimeMillis(),
    val finishedAt: Long = 0,
    val isStream: Boolean = false,  // HLS / DASH
    val variantId: String? = null,  // which quality inside the playlist
    val audioId: String? = null,    // separate audio track
    val partsDone: Int = 0,
    val partsTotal: Int = 0,
) {
    val isActive: Boolean get() = state == RecordState.Queued || state == RecordState.Running

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("url", url); put("title", title); put("quality", quality); put("format", format)
        put("pageUrl", pageUrl); put("headers", JSONObject(headers as Map<*, *>)); put("posterUrl", posterUrl ?: "")
        put("durationLabel", durationLabel); put("thumbColor", thumbColor); put("state", state.name)
        put("totalBytes", totalBytes); put("downloadedBytes", downloadedBytes)
        put("error", error ?: ""); put("mime", mime ?: ""); put("savedUri", savedUri ?: ""); put("savedName", savedName ?: "")
        put("createdAt", createdAt); put("finishedAt", finishedAt)
        put("isStream", isStream); put("variantId", variantId ?: ""); put("audioId", audioId ?: "")
        put("partsDone", partsDone); put("partsTotal", partsTotal)
    }

    companion object {
        fun fromJson(o: JSONObject): DownloadRecord {
            val h = o.optJSONObject("headers")
            return DownloadRecord(
                id = o.getLong("id"),
                url = o.getString("url"),
                title = o.optString("title", "video"),
                quality = o.optString("quality"),
                format = o.optString("format", "MP4"),
                pageUrl = o.optString("pageUrl"),
                headers = h?.keys()?.asSequence()?.associateWith { h.optString(it) }.orEmpty(),
                posterUrl = o.optString("posterUrl").ifEmpty { null },
                durationLabel = o.optString("durationLabel"),
                thumbColor = o.optLong("thumbColor", 0xFF334155),
                state = runCatching { RecordState.valueOf(o.optString("state")) }.getOrDefault(RecordState.Paused),
                totalBytes = o.optLong("totalBytes", -1),
                downloadedBytes = o.optLong("downloadedBytes", 0),
                error = o.optString("error").ifEmpty { null },
                mime = o.optString("mime").ifEmpty { null },
                savedUri = o.optString("savedUri").ifEmpty { null },
                savedName = o.optString("savedName").ifEmpty { null },
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                finishedAt = o.optLong("finishedAt", 0),
                isStream = o.optBoolean("isStream"),
                variantId = o.optString("variantId").ifEmpty { null },
                audioId = o.optString("audioId").ifEmpty { null },
                partsDone = o.optInt("partsDone"),
                partsTotal = o.optInt("partsTotal"),
            )
        }
    }
}

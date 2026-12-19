package com.videodown.app.stream

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import kotlin.math.ceil

/**
 * Reads DASH manifests (.mpd, XML). A manifest lists "representations" (one per quality,
 * video and audio separate) and how to build the URLs of their pieces.
 * Only the first period is used (later periods are usually ads).
 */
object Dash {

    data class Representation(
        val id: String,
        val type: String,          // "video" or "audio"
        val bandwidth: Long,
        val width: Int,
        val height: Int,
        val init: Segment?,
        val segments: List<Segment>,
    )

    data class Manifest(
        val representations: List<Representation>,
        val durationSec: Double,
        val isLive: Boolean,
        val drm: Boolean,
    ) {
        val videos get() = representations.filter { it.type == "video" }.sortedByDescending { it.height * 100_000L + it.bandwidth / 1000 }
        val audios get() = representations.filter { it.type == "audio" }.sortedByDescending { it.bandwidth }
    }

    fun parse(text: String, manifestUrl: String): Manifest {
        val root = parseXml(text)
        val mpd = if (root.name == "MPD") root else root.child("MPD") ?: error("Not a DASH manifest")
        val isLive = mpd.attrs["type"] == "dynamic"
        val period = mpd.children("Period").firstOrNull() ?: error("Empty DASH manifest")
        val duration = isoDuration(period.attrs["duration"]) ?: isoDuration(mpd.attrs["mediaPresentationDuration"]) ?: 0.0
        val mpdBase = resolve(manifestUrl, mpd.child("BaseURL")?.text.orEmpty())
        val periodBase = resolve(mpdBase, period.child("BaseURL")?.text.orEmpty())

        var drm = false
        val reps = ArrayList<Representation>()
        for (set in period.children("AdaptationSet")) {
            if (set.child("ContentProtection") != null) drm = true
            val setBase = resolve(periodBase, set.child("BaseURL")?.text.orEmpty())
            val setType = set.attrs["contentType"] ?: set.attrs["mimeType"]?.substringBefore('/')
            for (rep in set.children("Representation")) {
                if (rep.child("ContentProtection") != null) drm = true
                val type = rep.attrs["mimeType"]?.substringBefore('/') ?: setType ?: continue
                if (type != "video" && type != "audio") continue   // subtitles, images
                val base = resolve(setBase, rep.child("BaseURL")?.text.orEmpty())
                val id = rep.attrs["id"] ?: continue
                val bandwidth = rep.attrs["bandwidth"]?.toLongOrNull() ?: 0
                val (init, segments) = buildSegments(set, rep, base, id, bandwidth, duration)
                reps += Representation(
                    id = id,
                    type = type,
                    bandwidth = bandwidth,
                    width = (rep.attrs["width"] ?: set.attrs["width"])?.toIntOrNull() ?: 0,
                    height = (rep.attrs["height"] ?: set.attrs["height"])?.toIntOrNull() ?: 0,
                    init = init,
                    segments = segments,
                )
            }
        }
        return Manifest(reps, duration, isLive, drm)
    }

    private fun buildSegments(
        set: XNode, rep: XNode, base: String, id: String, bandwidth: Long, periodSec: Double,
    ): Pair<Segment?, List<Segment>> {
        // 1. SegmentTemplate (on the representation, the adaptation set, or both: rep values win)
        val setT = set.child("SegmentTemplate")
        val repT = rep.child("SegmentTemplate")
        if (setT != null || repT != null) {
            val a = (setT?.attrs ?: emptyMap()) + (repT?.attrs ?: emptyMap())
            val timeline = repT?.child("SegmentTimeline") ?: setT?.child("SegmentTimeline")
            val media = a["media"] ?: return null to emptyList()
            val startNumber = a["startNumber"]?.toLongOrNull() ?: 1
            val timescale = a["timescale"]?.toLongOrNull() ?: 1
            fun url(tpl: String, number: Long, time: Long) = resolve(base, fill(tpl, id, number, time, bandwidth))
            val init = a["initialization"]?.let { Segment(url(it, startNumber, 0), null, null, null, -1, 0.0) }
            val out = ArrayList<Segment>()
            if (timeline != null) {
                var t = 0L
                var n = startNumber
                val end = (periodSec * timescale).toLong()
                for (s in timeline.children("S")) {
                    s.attrs["t"]?.toLongOrNull()?.let { t = it }
                    val d = s.attrs["d"]?.toLongOrNull() ?: continue
                    var r = s.attrs["r"]?.toLongOrNull() ?: 0
                    if (r < 0) r = (ceil((end - t).toDouble() / d) - 1).toLong().coerceAtLeast(0)
                    repeat((r + 1).toInt()) {
                        out += Segment(url(media, n, t), null, null, null, n, d.toDouble() / timescale)
                        t += d
                        n++
                    }
                }
            } else {
                val d = a["duration"]?.toLongOrNull() ?: return init to emptyList()
                val count = ceil(periodSec * timescale / d).toLong().coerceAtLeast(1)
                for (i in 0 until count) {
                    val n = startNumber + i
                    out += Segment(url(media, n, i * d), null, null, null, n, d.toDouble() / timescale)
                }
            }
            return init to out
        }

        // 2. SegmentList: every piece listed explicitly
        val list = rep.child("SegmentList") ?: set.child("SegmentList")
        if (list != null) {
            val init = list.child("Initialization")?.let { i ->
                val r = i.attrs["range"]?.let(::range)
                Segment(resolve(base, i.attrs["sourceURL"] ?: ""), r?.first, r?.second, null, -1, 0.0)
            }
            val segs = list.children("SegmentURL").mapIndexed { idx, s ->
                val r = s.attrs["mediaRange"]?.let(::range)
                Segment(resolve(base, s.attrs["media"] ?: ""), r?.first, r?.second, null, idx.toLong(), 0.0)
            }
            return init to segs
        }

        // 3. SegmentBase / nothing: the representation is one whole file.
        return null to listOf(Segment(base, null, null, null, 0, periodSec))
    }

    /** $RepresentationID$, $Number$, $Number%05d$, $Time$, $Bandwidth$, $$ */
    private fun fill(tpl: String, id: String, number: Long, time: Long, bandwidth: Long): String =
        tpl.replace(Regex("\\$(RepresentationID|Number|Time|Bandwidth)(%0(\\d+)d)?\\$|\\$\\$")) { m ->
            if (m.value == "$$") return@replace "$"
            val v = when (m.groupValues[1]) {
                "RepresentationID" -> return@replace id
                "Number" -> number
                "Time" -> time
                else -> bandwidth
            }
            val width = m.groupValues[3].toIntOrNull()
            if (width != null) v.toString().padStart(width, '0') else v.toString()
        }

    /** "100-299" → (start 100, length 200) */
    private fun range(s: String): Pair<Long, Long>? {
        val a = s.substringBefore('-').toLongOrNull() ?: return null
        val b = s.substringAfter('-').toLongOrNull() ?: return null
        return a to (b - a + 1)
    }

    /** ISO 8601 durations: "PT1H2M3.5S", "P1DT2H" → seconds. */
    fun isoDuration(s: String?): Double? {
        if (s == null) return null
        val m = Regex("P(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:([\\d.]+)S)?)?").matchEntire(s.trim()) ?: return null
        val (d, h, min, sec) = m.destructured
        return (d.toDoubleOrNull() ?: 0.0) * 86400 + (h.toDoubleOrNull() ?: 0.0) * 3600 +
            (min.toDoubleOrNull() ?: 0.0) * 60 + (sec.toDoubleOrNull() ?: 0.0)
    }

    // ---- A tiny XML tree (MPD files are small) ------------------------------------------------

    class XNode(val name: String, val attrs: Map<String, String>) {
        val kids = ArrayList<XNode>()
        var text = ""
        fun child(n: String) = kids.firstOrNull { it.name == n }
        fun children(n: String) = kids.filter { it.name == n }
    }

    private fun parseXml(text: String): XNode {
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        p.setInput(text.reader())
        val root = XNode("#doc", emptyMap())
        val stack = ArrayDeque<XNode>().apply { addLast(root) }
        while (true) {
            when (p.next()) {
                XmlPullParser.START_TAG -> {
                    val attrs = (0 until p.attributeCount).associate { p.getAttributeName(it).substringAfter(':') to p.getAttributeValue(it) }
                    val node = XNode(p.name.substringAfter(':'), attrs)
                    stack.last().kids += node
                    stack.addLast(node)
                }
                XmlPullParser.TEXT -> stack.last().text += p.text.trim()
                XmlPullParser.END_TAG -> stack.removeLast()
                XmlPullParser.END_DOCUMENT -> break
            }
        }
        return root.kids.firstOrNull() ?: error("Empty XML")
    }
}

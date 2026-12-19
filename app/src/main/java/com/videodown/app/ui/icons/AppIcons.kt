package com.videodown.app.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The app's icon set: 24px outline icons with a 2px round stroke, drawn from the same
 * SVG paths as the design canvas. Color is applied with Icon(tint = ...), so the black
 * stroke here is only a placeholder.
 */
object AppIcons {
    val Back by lazy { outline("Back", "M15 6l-6 6 6 6") }
    val Forward by lazy { outline("Forward", "M9 6l6 6-6 6") }
    val Close by lazy { outline("Close", "M7 7l10 10M17 7L7 17") }
    val Download by lazy { outline("Download", "M12 4v11M7 10l5 5 5-5M5 20h14") }
    val Pause by lazy { outline("Pause", "M9 6v12M15 6v12") }
    val PlayOutline by lazy { outline("PlayOutline", "M8 5v14l11-7z") }
    val Play by lazy { filled("Play", "M8 5v14l11-7z") }
    val Home by lazy { outline("Home", "M4 11l8-7 8 7v9h-5v-6H9v6H4z") }
    val Reload by lazy { outline("Reload", "M20 11a8 8 0 1 0-2.3 5.7", "M20 4v7h-7") }
    val Lock by lazy {
        outline(
            "Lock",
            "M7 11h10a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2z",
            "M8 11V7a4 4 0 0 1 8 0v4",
        )
    }
    val LockOpen by lazy {
        outline(
            "LockOpen",
            "M7 11h10a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2z",
            "M8 11V7a4 4 0 0 1 7.7-1.5",
        )
    }
    val Globe by lazy {
        outline(
            "Globe",
            "M21 12a9 9 0 1 1-18 0a9 9 0 1 1 18 0z",
            "M3 12h18M12 3a14 14 0 0 1 0 18M12 3a14 14 0 0 0 0 18",
        )
    }
    val Share by lazy { outline("Share", "M4 12v7a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-7", "M12 3v12M8 7l4-4 4 4") }
    val More by lazy {
        filled(
            "More",
            "M13.8 5a1.8 1.8 0 1 1-3.6 0a1.8 1.8 0 1 1 3.6 0z",
            "M13.8 12a1.8 1.8 0 1 1-3.6 0a1.8 1.8 0 1 1 3.6 0z",
            "M13.8 19a1.8 1.8 0 1 1-3.6 0a1.8 1.8 0 1 1 3.6 0z",
        )
    }
    val Plus by lazy { outline("Plus", "M12 5v14M5 12h14") }
    val Search by lazy { outline("Search", "M18 11a7 7 0 1 1-14 0a7 7 0 1 1 14 0z", "M20 20l-3.5-3.5") }
    val VideoFile by lazy {
        outline(
            "VideoFile",
            "M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z",
            "M10 9l5 3-5 3z",
        )
    }
    val Settings by lazy {
        outline(
            "Settings",
            "M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12",
            "M18 6a2 2 0 1 1-4 0a2 2 0 1 1 4 0z",
            "M12 12a2 2 0 1 1-4 0a2 2 0 1 1 4 0z",
            "M20 18a2 2 0 1 1-4 0a2 2 0 1 1 4 0z",
        )
    }
    val Folder by lazy { outline("Folder", "M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z") }
    val Wifi by lazy { outline("Wifi", "M5 12.5a10 10 0 0 1 14 0", "M8.5 16a5 5 0 0 1 7 0", "M12 19.5h.01") }
    val Layers by lazy { outline("Layers", "M12 4l8 4-8 4-8-4z", "M4 12l8 4 8-4", "M4 16l8 4 8-4") }
    val Radar by lazy {
        outline(
            "Radar",
            "M21 12a9 9 0 1 1-18 0a9 9 0 1 1 18 0z",
            "M16 12a4 4 0 1 1-8 0a4 4 0 1 1 8 0z",
            "M12 12h.01",
        )
    }
    val Shield by lazy { outline("Shield", "M12 3l8 3v6c0 4.5-3.4 8.3-8 9-4.6-.7-8-4.5-8-9V6z") }
    val Info by lazy { outline("Info", "M21 12a9 9 0 1 1-18 0a9 9 0 1 1 18 0z", "M12 11v5", "M12 8h.01") }
    val Quality by lazy { outline("Quality", "M4 6h16v12H4z", "M8 10v4M8 12h2M10 10v4M14 10h2a1 1 0 0 1 1 1v2a1 1 0 0 1-1 1h-2z") }
}

private fun outline(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { d ->
            addPath(
                pathData = addPathNodes(d),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

private fun filled(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { d -> addPath(pathData = addPathNodes(d), fill = SolidColor(Color.Black)) }
    }.build()

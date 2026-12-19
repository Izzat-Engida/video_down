package com.videodown.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import com.videodown.app.ui.icons.AppIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.videodown.app.ui.theme.VideoDownTheme

/** 48dp round icon button with a filled background (close, pause, search...). */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.surfaceVariant,
    tint: Color = VideoDownTheme.extra.icon,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.size(48.dp),
        colors = IconButtonDefaults.iconButtonColors(containerColor = container, contentColor = tint),
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(24.dp))
    }
}

/** Colored placeholder thumbnail (real thumbnails arrive with real downloads). */
@Composable
fun Thumbnail(
    color: Long,
    modifier: Modifier = Modifier,
    image: ImageBitmap? = null,
    width: Dp = 72.dp,
    height: Dp = 48.dp,
    content: @Composable BoxScope.() -> Unit = {},
) {
    Box(
        modifier
            .size(width, height)
            .clip(MaterialTheme.shapes.small)
            .background(Color(color)),
    ) {
        if (image != null) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        }
        content()
    }
}

/** A thumbnail you can tap to preview the video: picture + a round play badge. */
@Composable
fun PreviewThumbnail(color: Long, image: ImageBitmap?, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Thumbnail(
        color = color,
        image = image,
        modifier = modifier.clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
    ) {
        Box(
            Modifier
                .align(Alignment.Center)
                .size(24.dp)
                .background(Color(0x99000000), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Play, contentDescription = label, tint = Color.White, modifier = Modifier.size(14.dp))
        }
    }
}

/** Small "4:02" label in the corner of a thumbnail. */
@Composable
fun BoxScope.DurationChip(text: String) {
    if (text.isEmpty()) return
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = Color.White,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(4.dp)
            .background(Color(0xBF000000), MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 4.dp),
    )
}

/** Circular progress with the percentage in the middle (design: Downloads screen). */
@Composable
fun ProgressRing(progress: Float, color: Color, label: String, modifier: Modifier = Modifier, showPercent: Boolean = true) {
    val track = MaterialTheme.colorScheme.outline
    Box(
        modifier
            .size(48.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(48.dp)) {
            val stroke = 4.dp.toPx()
            val inset = stroke / 2 + 2.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            drawArc(color, -90f, 360f * progress, false, Offset(inset, inset), arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Text(
            if (showPercent) "${(progress * 100).toInt()}%" else "—",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

/** Lime count badge (e.g. active downloads on the Downloads button). */
@Composable
fun CountBadge(count: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    Box(
        modifier
            .size(20.dp)
            .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
            .padding(1.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            count.coerceAtMost(9).toString(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

/** 18 → "18 MB", 2827 → "2.8 GB". */
fun formatSize(mb: Int): String = if (mb >= 1024) "%.1f GB".format(mb / 1024f) else "$mb MB"

fun formatMb(mb: Float): String = if (mb >= 100f || mb == mb.toInt().toFloat()) "${mb.toInt()}" else "%.1f".format(mb)
